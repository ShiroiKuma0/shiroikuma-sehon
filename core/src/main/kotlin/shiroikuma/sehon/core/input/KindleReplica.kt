package shiroikuma.sehon.core.input

import java.io.File
import java.io.OutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer

/**
 * A Kindle "print replica" (AZW4): a Kindle book whose text is no text but a PDF, wrapped whole.
 * The PDF is taken out as it lies there — no byte of it is changed — and is from then on a PDF
 * like any other. Only a book that is not locked is one: a locked book's records cannot be read,
 * so it is never told as a replica and is refused where every locked Kindle book is.
 */
object KindleReplica {
    private const val MAGIC = "%MOP"

    /** The records of a Kindle book: where each begins and ends, and what the first one says of the text. */
    private class Book(val raf: RandomAccessFile, val starts: LongArray, val textRecords: Int, val trailers: Int, val overlap: Boolean) {
        /** The text bytes of record [n]: the record without what is appended behind its text. */
        fun text(n: Int): ByteArray {
            val length = starts[n + 1] - starts[n]
            if (length <= 0 || length > Int.MAX_VALUE) return ByteArray(0)
            val data = ByteArray(length.toInt())
            raf.seek(starts[n]); raf.readFully(data)
            var end = data.size
            repeat(trailers) {
                var size = 0
                for (i in maxOf(0, end - 4) until end) { val v = data[i].toInt(); if (v and 0x80 != 0) size = 0; size = (size shl 7) or (v and 0x7F) }
                end = (end - size).coerceAtLeast(0)
            }
            if (overlap && end > 0) end = (end - ((data[end - 1].toInt() and 3) + 1)).coerceAtLeast(0)
            return if (end == data.size) data else data.copyOf(end)
        }
    }

    private fun <T> open(file: File, work: (Book) -> T?): T? = runCatching {
        RandomAccessFile(file, "r").use { raf ->
            if (raf.length() < 86) return@use null
            val head = ByteArray(78).also { raf.readFully(it) }
            if (String(head, 60, 8, Charsets.ISO_8859_1) != "BOOKMOBI") return@use null
            val count = ByteBuffer.wrap(head, 76, 2).short.toInt() and 0xFFFF
            if (count < 2 || 78L + count * 8L > raf.length()) return@use null
            val list = ByteArray(count * 8).also { raf.readFully(it) }
            val starts = LongArray(count + 1) { if (it < count) ByteBuffer.wrap(list, it * 8, 4).int.toLong() and 0xFFFFFFFFL else raf.length() }
            for (i in 0 until count) if (starts[i] > starts[i + 1] || starts[i] > raf.length()) return@use null
            val first = ByteArray(minOf(starts[1] - starts[0], 0x100L).toInt())
            raf.seek(starts[0]); raf.readFully(first)
            if (first.size < 16) return@use null
            val b = ByteBuffer.wrap(first)
            // Stored as it is (1), and not locked (0): anything else is no replica that can be read.
            if (b.getShort(0).toInt() != 1 || b.getShort(12).toInt() != 0) return@use null
            val textRecords = b.getShort(8).toInt() and 0xFFFF
            if (textRecords < 1 || textRecords >= count) return@use null
            var flags = 0
            if (first.size >= 0xF4 && String(first, 16, 4, Charsets.ISO_8859_1) == "MOBI" && b.getInt(20) >= 0xE4 && b.getInt(0x24) >= 5) flags = b.getShort(0xF2).toInt() and 0xFFFF
            work(Book(raf, starts, textRecords, Integer.bitCount(flags shr 1), flags and 1 != 0))
        }
    }.getOrNull()

    /** The first [most] bytes of the book's text. */
    private fun Book.head(most: Int): ByteArray {
        var got = ByteArray(0)
        var n = 1
        while (got.size < most && n <= textRecords) got += text(n++)
        return got
    }

    /** Where the PDF lies in the text, and how long it is; null where the text is no replica with one PDF. */
    private fun Book.place(): Pair<Long, Long>? {
        val head = head(64)
        if (head.size < 20 || String(head, 0, 4, Charsets.ISO_8859_1) != MAGIC) return null
        val b = ByteBuffer.wrap(head)
        // One table, whose first section is the PDF. A replica of several documents is left alone.
        if (b.getInt(4) != 1 || b.getInt(8) < 1) return null
        val offset = b.getInt(12).toLong() and 0xFFFFFFFFL
        val length = b.getInt(16).toLong() and 0xFFFFFFFFL
        return if (length < 8) null else offset to length
    }

    /** Whether [file] is a print replica this app can take the PDF out of. */
    fun isOne(file: File): Boolean = open(file) { it.place() != null } == true

    /**
     * Writes the PDF that [file] wraps into [target]. True when all of it was written and it
     * begins as a PDF does; [target] is deleted otherwise. [file] is only read.
     */
    fun pdf(file: File, target: File): Boolean {
        val done = open(file) { book ->
            val (offset, length) = book.place() ?: return@open false
            target.outputStream().buffered(1 shl 16).use { out -> book.copy(offset, length, out) }
        } == true
        val good = done && runCatching { target.inputStream().use { s -> String(ByteArray(5).also { s.read(it) }, Charsets.ISO_8859_1) == "%PDF-" } }.getOrDefault(false)
        if (!good) target.delete()
        return good
    }

    /** Copies [length] bytes of the text from [offset] on into [out]; false where the text ends before. */
    private fun Book.copy(offset: Long, length: Long, out: OutputStream): Boolean {
        var at = 0L
        var left = length
        var n = 1
        while (left > 0 && n <= textRecords) {
            val data = text(n++)
            val from = (offset - at).coerceIn(0, data.size.toLong()).toInt()
            val take = minOf((data.size - from).toLong(), left).toInt()
            if (take > 0 && at + data.size > offset) { out.write(data, from, take); left -= take }
            at += data.size
        }
        return left == 0L
    }
}
