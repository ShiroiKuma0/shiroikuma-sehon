package shiroikuma.sehon.core.pdf

/** The text strings of a PDF's Info dictionary: read in whatever coding they came, written in UTF-16. */
object PdfText {
    /** What the bytes 0x80 to 0x9F and 0xA0 mean in the coding a PDF uses where it uses no Unicode. */
    private const val HIGH = "\u2022\u2020\u2021\u2026\u2014\u2013\u0192\u2044\u2039\u203A\u2212\u2030\u201E\u201C\u201D\u2018\u2019\u201A\u2122\uFB01\uFB02\u0141\u0152\u0160\u0178\u017D\u0131\u0142\u0153\u0161\u017E\uFFFD\u20AC"

    fun decode(bytes: ByteArray): String {
        val text = when {
            bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
            bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
            bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte() -> String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
            // Many programs write UTF-8 without saying so.
            bytes.any { it < 0 } && utf8(bytes) -> String(bytes, Charsets.UTF_8)
            else -> buildString(bytes.size) { bytes.forEach { b -> val c = b.toInt() and 0xFF; append(if (c in 0x80..0xA0) HIGH[c - 0x80] else c.toChar()) } }
        }
        // A language mark inside UTF-16 text, "ESC cc ESC", is no text.
        return text.replace(Regex("\u001B[^\u001B]{0,8}\u001B"), "").filter { it >= ' ' && it != '\uFFFD' }.trim()
    }

    /** Whether [bytes] are well-formed UTF-8. */
    private fun utf8(bytes: ByteArray): Boolean {
        var i = 0
        while (i < bytes.size) {
            val c = bytes[i].toInt() and 0xFF
            val more = when { c < 0x80 -> 0; c in 0xC2..0xDF -> 1; c in 0xE0..0xEF -> 2; c in 0xF0..0xF4 -> 3; else -> return false }
            repeat(more) { i++; if (i >= bytes.size || (bytes[i].toInt() and 0xC0) != 0x80) return false }
            i++
        }
        return true
    }

    /** [text] as a text string: UTF-16, big end first, behind its byte-order mark — the only coding of a PDF that holds every script. */
    fun encode(text: String): PdfString = PdfString(byteArrayOf(0xFE.toByte(), 0xFF.toByte()) + text.toByteArray(Charsets.UTF_16BE))
}
