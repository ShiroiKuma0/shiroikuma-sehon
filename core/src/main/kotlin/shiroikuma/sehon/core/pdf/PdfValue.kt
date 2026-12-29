package shiroikuma.sehon.core.pdf

import java.io.ByteArrayOutputStream

/** Why a PDF is not written to. */
enum class PdfTrouble {
    /** The file's table of objects cannot be read: the file is damaged, or built in a way the app does not know. */
    DAMAGED,
    /** The file is encrypted and needs a password to be opened. One that carries restrictions only, and opens without a password, is written to. */
    ENCRYPTED,
    /** The file is locked to a reader program or an account. */
    DRM,
    /** The file carries restrictions of its maker: its metadata is written, its pages are not changed. */
    RESTRICTED,
}

/** A PDF the app refuses, with the reason for the diagnostics. */
class PdfProblem(val trouble: PdfTrouble, detail: String) : Exception(detail)

/** The window a value was read from ended inside the value: more of the file is needed. */
internal class PdfShort : Exception() {
    override fun fillInStackTrace(): Throwable = this
}

/** A value of a PDF: what stands in an object, a dictionary or an array. */
sealed interface PdfValue {
    /** The value as it is written into a file. */
    fun write(out: ByteArrayOutputStream)
}

data object PdfNull : PdfValue {
    override fun write(out: ByteArrayOutputStream) = out.ascii("null")
}

data class PdfBool(val value: Boolean) : PdfValue {
    override fun write(out: ByteArrayOutputStream) = out.ascii(value.toString())
}

/** A number, kept as it was written, so that it is written back the same. */
data class PdfNumber(val text: String) : PdfValue {
    val long: Long? get() = text.toLongOrNull() ?: text.toDoubleOrNull()?.toLong()
    override fun write(out: ByteArrayOutputStream) = out.ascii(text)
}

/** A name, without its slash and with its "#xx" escapes resolved. */
data class PdfName(val name: String) : PdfValue {
    override fun write(out: ByteArrayOutputStream) = out.ascii(escaped(name))

    companion object {
        fun escaped(name: String): String = buildString(name.length + 1) {
            append('/')
            name.forEach { c -> if (c in '!'..'~' && c !in "#()<>[]{}/%") append(c) else append('#').append("%02X".format(c.code and 0xFF)) }
        }
    }
}

/** A string: its bytes, whatever they mean. It is written back in hexadecimal, which needs no escapes. */
class PdfString(val bytes: ByteArray) : PdfValue {
    override fun write(out: ByteArrayOutputStream) {
        out.write('<'.code)
        bytes.forEach { b -> out.write(HEX[(b.toInt() shr 4) and 15].code); out.write(HEX[b.toInt() and 15].code) }
        out.write('>'.code)
    }

    private companion object { const val HEX = "0123456789ABCDEF" }
}

class PdfArray(val items: List<PdfValue>) : PdfValue {
    override fun write(out: ByteArrayOutputStream) {
        out.write('['.code)
        items.forEachIndexed { i, v -> if (i > 0) out.write(' '.code); v.write(out) }
        out.write(']'.code)
    }
}

/** A dictionary, its keys in the order they were written. */
class PdfDict(val entries: LinkedHashMap<String, PdfValue> = LinkedHashMap()) : PdfValue {
    operator fun get(key: String): PdfValue? = entries[key]
    operator fun set(key: String, value: PdfValue) { entries[key] = value }
    fun copy(): PdfDict = PdfDict(LinkedHashMap(entries))

    override fun write(out: ByteArrayOutputStream) {
        out.ascii("<<")
        entries.forEach { (k, v) -> out.write(' '.code); out.ascii(PdfName.escaped(k)); out.write(' '.code); v.write(out) }
        out.ascii(" >>")
    }
}

/** A reference to an object of the file: "12 0 R". */
data class PdfRef(val number: Int, val generation: Int) : PdfValue {
    override fun write(out: ByteArrayOutputStream) = out.ascii("$number $generation R")
}

/** A word that is no value: "obj", "stream", "xref", "trailer", "n", "f". */
internal data class PdfWord(val word: String) : PdfValue {
    override fun write(out: ByteArrayOutputStream) = out.ascii(word)
}

internal fun ByteArrayOutputStream.ascii(text: String) { text.forEach { write(it.code) } }

/**
 * Reads values out of [bytes] from [position] on. [whole] says that [bytes] reach to the end of
 * the file: where they do not, a value that touches their end is not trusted, and [PdfShort] asks
 * for more.
 */
internal class PdfParser(private val bytes: ByteArray, var position: Int = 0, private val whole: Boolean = true) {
    private fun short(): Nothing = if (whole) throw PdfProblem(PdfTrouble.DAMAGED, "the file ends inside a value") else throw PdfShort()

    private fun peek(): Int = if (position < bytes.size) bytes[position].toInt() and 0xFF else -1

    fun skipSpace() {
        while (position < bytes.size) {
            val c = bytes[position].toInt() and 0xFF
            if (c == '%'.code) { while (position < bytes.size && bytes[position] != '\n'.code.toByte() && bytes[position] != '\r'.code.toByte()) position++ }
            else if (isSpace(c)) position++ else return
        }
    }

    /** The next value; a [PdfWord] for a word that is none. */
    fun value(depth: Int = 0): PdfValue {
        if (depth > 64) throw PdfProblem(PdfTrouble.DAMAGED, "values nested too deep")
        skipSpace()
        val c = peek()
        return when {
            c < 0 -> short()
            c == '/'.code -> { position++; PdfName(name()) }
            c == '('.code -> literal()
            c == '<'.code -> if (position + 1 < bytes.size && bytes[position + 1] == '<'.code.toByte()) dictionary(depth) else if (position + 1 >= bytes.size) short() else hex()
            c == '['.code -> {
                position++
                val items = ArrayList<PdfValue>()
                while (true) {
                    skipSpace()
                    if (peek() < 0) short()
                    if (peek() == ']'.code) { position++; break }
                    items.add(value(depth + 1))
                }
                PdfArray(items)
            }
            c == '+'.code || c == '-'.code || c == '.'.code || c in '0'.code..'9'.code -> number()
            c == ')'.code || c == '>'.code || c == ']'.code || c == '{'.code || c == '}'.code -> throw PdfProblem(PdfTrouble.DAMAGED, "a stray '${c.toChar()}'")
            else -> when (val word = word()) { "true" -> PdfBool(true); "false" -> PdfBool(false); "null" -> PdfNull; else -> PdfWord(word) }
        }
    }

    private fun word(): String {
        val start = position
        while (position < bytes.size && !isSpace(bytes[position].toInt() and 0xFF) && !isDelimiter(bytes[position].toInt() and 0xFF)) position++
        if (position >= bytes.size && !whole) short()
        if (position == start) throw PdfProblem(PdfTrouble.DAMAGED, "an unreadable byte")
        return String(bytes, start, position - start, Charsets.ISO_8859_1)
    }

    private fun name(): String {
        val out = StringBuilder()
        while (position < bytes.size) {
            val c = bytes[position].toInt() and 0xFF
            if (isSpace(c) || isDelimiter(c)) break
            if (c == '#'.code && position + 2 < bytes.size) {
                val v = String(bytes, position + 1, 2, Charsets.ISO_8859_1).toIntOrNull(16)
                if (v != null) { out.append(v.toChar()); position += 3; continue }
            }
            out.append(c.toChar()); position++
        }
        if (position >= bytes.size && !whole) short()
        return out.toString()
    }

    /** A number, or a reference where two whole numbers and an "R" follow each other. */
    private fun number(): PdfValue {
        val first = word()
        if (first.toDoubleOrNull() == null) {
            // "0000000016-00000" and the like: read as much of it as is a number.
            val head = first.takeWhile { it.isDigit() || it == '.' || it == '-' || it == '+' }.let { h -> h.take(1) + h.drop(1).takeWhile { it.isDigit() || it == '.' } }
            if (head.toDoubleOrNull() == null) throw PdfProblem(PdfTrouble.DAMAGED, "no number: $first")
            position -= first.length - head.length
            return PdfNumber(head)
        }
        if (first.any { !it.isDigit() }) return PdfNumber(first)
        val back = position
        run {
            skipSpace()
            if (peek() in '0'.code..'9'.code) {
                val second = word()
                if (second.all { it.isDigit() }) {
                    skipSpace()
                    if (peek() == 'R'.code) {
                        val after = position + 1
                        if (after >= bytes.size && !whole) short()
                        if (after >= bytes.size || isSpace(bytes[after].toInt() and 0xFF) || isDelimiter(bytes[after].toInt() and 0xFF)) {
                            position = after
                            return PdfRef(first.toIntOrNull() ?: throw PdfProblem(PdfTrouble.DAMAGED, "no object number: $first"), second.toIntOrNull() ?: 0)
                        }
                    } else if (peek() < 0 && !whole) short()
                }
            } else if (peek() < 0 && !whole) short()
        }
        position = back
        return PdfNumber(first)
    }

    private fun literal(): PdfString {
        position++
        val out = ByteArrayOutputStream()
        var depth = 1
        while (true) {
            if (position >= bytes.size) short()
            val c = bytes[position++].toInt() and 0xFF
            when (c) {
                '\\'.code -> {
                    if (position >= bytes.size) short()
                    val e = bytes[position++].toInt() and 0xFF
                    when (e) {
                        'n'.code -> out.write('\n'.code); 'r'.code -> out.write('\r'.code); 't'.code -> out.write('\t'.code)
                        'b'.code -> out.write(8); 'f'.code -> out.write(12)
                        '\n'.code -> Unit
                        '\r'.code -> if (peek() == '\n'.code) position++
                        in '0'.code..'7'.code -> {
                            var v = e - '0'.code
                            var n = 1
                            while (n < 3 && peek() in '0'.code..'7'.code) { v = v * 8 + (peek() - '0'.code); position++; n++ }
                            out.write(v and 0xFF)
                        }
                        else -> out.write(e)
                    }
                }
                '('.code -> { depth++; out.write(c) }
                ')'.code -> { if (--depth == 0) return PdfString(out.toByteArray()); out.write(c) }
                // An end of line inside a string is a line feed, however it is written.
                '\r'.code -> { if (peek() == '\n'.code) position++; out.write('\n'.code) }
                else -> out.write(c)
            }
        }
    }

    private fun hex(): PdfString {
        position++
        val out = ByteArrayOutputStream()
        var high = -1
        while (true) {
            if (position >= bytes.size) short()
            val c = bytes[position++].toInt() and 0xFF
            if (c == '>'.code) break
            val v = Character.digit(c, 16)
            if (v < 0) continue
            if (high < 0) high = v else { out.write(high * 16 + v); high = -1 }
        }
        if (high >= 0) out.write(high * 16)
        return PdfString(out.toByteArray())
    }

    private fun dictionary(depth: Int): PdfDict {
        position += 2
        val dict = PdfDict()
        while (true) {
            skipSpace()
            val c = peek()
            if (c < 0) short()
            if (c == '>'.code) {
                if (position + 1 >= bytes.size) short()
                if (bytes[position + 1] != '>'.code.toByte()) throw PdfProblem(PdfTrouble.DAMAGED, "a dictionary that does not close")
                position += 2
                return dict
            }
            if (c != '/'.code) throw PdfProblem(PdfTrouble.DAMAGED, "a dictionary key that is no name")
            position++
            val key = name()
            val value = value(depth + 1)
            if (value is PdfWord) throw PdfProblem(PdfTrouble.DAMAGED, "a dictionary value that is none: ${value.word}")
            // The first of two equal keys is the one readers take.
            if (key !in dict.entries) dict[key] = value
        }
    }

    companion object {
        fun isSpace(c: Int): Boolean = c == 0 || c == 9 || c == 10 || c == 12 || c == 13 || c == 32
        fun isDelimiter(c: Int): Boolean = c == '('.code || c == ')'.code || c == '<'.code || c == '>'.code || c == '['.code || c == ']'.code ||
            c == '{'.code || c == '}'.code || c == '/'.code || c == '%'.code
    }
}
