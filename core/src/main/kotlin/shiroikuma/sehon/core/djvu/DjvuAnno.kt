// SPDX-License-Identifier: GPL-3.0-or-later
package shiroikuma.sehon.core.djvu

import java.io.ByteArrayOutputStream

/**
 * The annotations of a DjVu document, which are text: lists in brackets, one after another.
 * Two of them are a book's metadata — `(metadata (Title "…") (Author "…") …)` and
 * `(xmp "…")` — as "djvused" writes and reads them. Everything else there (the page's
 * ground, its links) is left as it stands, byte for byte.
 *
 * The text is handled as bytes, each as one sign, so that nothing is lost of what is not
 * understood.
 */
object DjvuAnno {
    class Found(val entries: List<Pair<String, String>>, val xmp: String?, internal val rest: String)

    /** Where the list that opens at [open] of [text] closes: the place behind its bracket. */
    private fun close(text: String, open: Int): Int {
        var depth = 0
        var i = open
        while (i < text.length) {
            when (text[i]) {
                '"' -> { i++; while (i < text.length && text[i] != '"') { if (text[i] == '\\') i++; i++ } }
                '(' -> depth++
                ')' -> { depth--; if (depth == 0) return i + 1 }
            }
            i++
        }
        return text.length
    }

    /** A word of the text from [from] on: a name or a number. */
    private fun word(text: String, from: Int): String {
        var i = from
        while (i < text.length && text[i].isWhitespace()) i++
        val start = i
        while (i < text.length && !text[i].isWhitespace() && text[i] != '(' && text[i] != ')' && text[i] != '"') i++
        return text.substring(start, i)
    }

    /** The string that opens at the quote at [open], as text, and the place behind it. */
    private fun string(text: String, open: Int): Pair<String, Int> {
        val bytes = ByteArrayOutputStream()
        fun put(code: Int) { if (code < 0x80) bytes.write(code) else bytes.write(String(Character.toChars(code)).toByteArray(Charsets.UTF_8)) }
        var i = open + 1
        while (i < text.length && text[i] != '"') {
            val c = text[i]
            if (c != '\\' || i + 1 >= text.length) { bytes.write(c.code and 0xff); i++; continue }
            val e = text[i + 1]
            i += 2
            when (e) {
                'n' -> bytes.write(10); 't' -> bytes.write(9); 'r' -> bytes.write(13); 'b' -> bytes.write(8)
                'f' -> bytes.write(12); 'a' -> bytes.write(7); 'v' -> bytes.write(11)
                in '0'..'7' -> {
                    var v = e - '0'
                    var n = 1
                    while (n < 3 && i < text.length && text[i] in '0'..'7') { v = v * 8 + (text[i] - '0'); i++; n++ }
                    bytes.write(v and 0xff)
                }
                'x', 'u', 'U' -> {
                    val most = when (e) { 'x' -> 2; 'u' -> 4; else -> 8 }
                    var v = 0
                    var n = 0
                    while (n < most && i < text.length && Character.digit(text[i], 16) >= 0) { v = v * 16 + Character.digit(text[i], 16); i++; n++ }
                    if (n == 0) bytes.write(e.code) else if (e == 'x') bytes.write(v and 0xff) else if (v in 0..0x10FFFF) put(v)
                }
                else -> bytes.write(e.code and 0xff)
            }
        }
        return String(bytes.toByteArray(), Charsets.UTF_8) to minOf(text.length, i + 1)
    }

    /** [value] as a string of the annotations: in seven bits, whatever it holds. */
    private fun quoted(value: String): String = buildString {
        append('"')
        for (b in value.toByteArray(Charsets.UTF_8)) {
            val c = b.toInt() and 0xff
            when {
                c == '"'.code -> append("\\\"")
                c == '\\'.code -> append("\\\\")
                c < 0x20 || c >= 0x7f -> append('\\').append(c.toString(8).padStart(3, '0'))
                else -> append(c.toChar())
            }
        }
        append('"')
    }

    /** What the annotations in [text] say of the book, and what else they hold. */
    fun read(text: String): Found {
        val entries = ArrayList<Pair<String, String>>()
        var xmp: String? = null
        val rest = StringBuilder()
        var i = 0
        while (i < text.length) {
            val open = text.indexOf('(', i).let { if (it < 0) text.length else it }
            // A string between the lists would be read wrongly by the search for a bracket: none stands there in a document.
            rest.append(text, i, open)
            if (open >= text.length) break
            val end = close(text, open)
            when (word(text, open + 1)) {
                "metadata" -> {
                    var k = text.indexOf('(', open + 1)
                    while (k in 0 until end - 1) {
                        val stop = close(text, k)
                        val key = word(text, k + 1)
                        val at = text.indexOf(key, k + 1) + key.length
                        val quote = text.indexOf('"', at)
                        val value = if (quote in at until stop) string(text, quote).first else text.substring(at, maxOf(at, stop - 1)).trim()
                        if (key.isNotEmpty()) entries.add(key to value)
                        k = text.indexOf('(', stop)
                    }
                }
                "xmp" -> { val quote = text.indexOf('"', open + 1); if (quote in open until end) xmp = string(text, quote).first }
                else -> rest.append(text, open, end)
            }
            i = end
        }
        return Found(entries, xmp, rest.toString())
    }

    /** The annotations of [found] with [entries] and [xmp] as the book's metadata. */
    fun write(found: Found, entries: List<Pair<String, String>>, xmp: String?): String = buildString {
        val rest = found.rest.trim { it.isWhitespace() || it == '\u0000' }
        if (rest.isNotEmpty()) append(rest).append('\n')
        if (entries.isNotEmpty()) {
            append("(metadata")
            entries.forEach { (key, value) -> append("\n\t(").append(key).append(' ').append(quoted(value)).append(')') }
            append(")\n")
        }
        if (!xmp.isNullOrEmpty()) append("(xmp ").append(quoted(xmp)).append(")\n")
    }
}
