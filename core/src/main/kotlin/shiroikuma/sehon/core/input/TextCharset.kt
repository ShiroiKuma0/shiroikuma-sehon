// SPDX-License-Identifier: GPL-3.0-or-later
package shiroikuma.sehon.core.input

import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/**
 * The encoding of a text that does not name it — a ".txt", an HTML page without a `charset`.
 * A mark at its start says it; text that is sound UTF-8 is UTF-8; what is left is a guess among
 * the encodings 白い熊's books come in: Japanese (Shift_JIS, EUC-JP), Cyrillic (windows-1251,
 * KOI8-R), Central European (windows-1250) and Western (windows-1252). The preview shows the
 * book before anything is saved, so a wrong guess is seen.
 */
object TextCharset {
    private fun decodes(bytes: ByteArray, charset: Charset): String? = try {
        charset.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString()
    } catch (e: Exception) { null }

    /** The encoding a mark at the start of [bytes] names, and how long the mark is; null for none. */
    fun mark(bytes: ByteArray): Pair<Charset, Int>? = when {
        bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte() -> Charsets.UTF_8 to 3
        bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() -> Charsets.UTF_16LE to 2
        bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() -> Charsets.UTF_16BE to 2
        else -> null
    }

    fun of(bytes: ByteArray): Charset {
        mark(bytes)?.let { return it.first }
        // Text of two bytes a sign without a mark: every other byte is nought, as in no other encoding.
        val span = minOf(bytes.size, 4000)
        val half = span / 2
        val even = (0 until span step 2).count { bytes[it].toInt() == 0 }
        val odd = (1 until span step 2).count { bytes[it].toInt() == 0 }
        if (half > 8 && odd > half * 0.6 && even < half * 0.1) return Charsets.UTF_16LE
        if (half > 8 && even > half * 0.6 && odd < half * 0.1) return Charsets.UTF_16BE
        val high = bytes.count { it < 0 }
        if (high == 0) return Charsets.UTF_8
        if (decodes(bytes, Charsets.UTF_8) != null) return Charsets.UTF_8
        // Japanese: both encodings are strict enough that other text seldom passes, and what passes must be kana and kanji.
        fun japanese(name: String): Int {
            val text = decodes(bytes, runCatching { Charset.forName(name) }.getOrNull() ?: return -1) ?: return -1
            val beyond = text.count { it.code > 0x7f }
            val kana = text.count { it in '\u3040'..'\u30ff' }
            val known = text.count { it in '\u3000'..'\u30ff' || it in '\u4e00'..'\u9fff' || it in '\uff00'..'\uffef' }
            return if (beyond > 0 && known >= beyond * 0.9 && kana >= beyond * 0.1) kana else -1
        }
        val sjis = japanese("Shift_JIS")
        val euc = japanese("EUC-JP")
        if (sjis >= 0 || euc >= 0) return Charset.forName(if (sjis >= euc) "Shift_JIS" else "EUC-JP")
        val count = IntArray(256)
        bytes.forEach { count[it.toInt() and 0xff]++ }
        fun sum(vararg codes: Int) = codes.sumOf { count[it] }
        val upper = (0xC0..0xDF).sumOf { count[it] }
        val lower = (0xE0..0xFF).sumOf { count[it] }
        // Cyrillic text is letters above 0xC0 nearly throughout, and a good part of all its bytes.
        if (upper + lower >= high * 0.9 && high >= bytes.size * 0.25) return Charset.forName(if (lower >= upper) "windows-1251" else "KOI8-R")
        // ě ř ů ť ň ď, ł ą ż ś ź — against à ê û, which stand at codes that are letters in both.
        val central = sum(0xEC, 0xF8, 0xF9, 0x9D, 0xF2, 0xEF, 0xCC, 0xD8, 0xD9, 0x8D, 0xD2, 0xCF) + sum(0xB3, 0xB9, 0xBF, 0x9C, 0x9F, 0xA3, 0xA5, 0xAF)
        val western = sum(0xE0, 0xEA, 0xFB, 0xC0, 0xCA, 0xDB)
        return Charset.forName(if (central > western) "windows-1250" else "windows-1252")
    }

    /** [bytes] as text, in the encoding [named] or the one found. */
    fun text(bytes: ByteArray, named: Charset? = null): String {
        val mark = mark(bytes)
        val charset = mark?.first ?: named ?: of(bytes)
        return String(bytes, mark?.second ?: 0, bytes.size - (mark?.second ?: 0), charset)
    }
}
