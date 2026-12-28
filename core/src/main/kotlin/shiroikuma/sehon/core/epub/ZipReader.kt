package shiroikuma.sehon.core.epub

import java.io.ByteArrayOutputStream
import java.util.zip.Inflater
import shiroikuma.sehon.core.pdf.PdfSource

/**
 * A ZIP archive read at any place: its list of files, which stands at the archive's end, and
 * single files out of it. An EPUB of the library is read this way — a few thousand bytes of it,
 * not the book.
 */
class ZipReader(private val source: PdfSource) {
    private class Entry(val method: Int, val packed: Long, val size: Long, val header: Long)

    private val entries = LinkedHashMap<String, Entry>()

    /** The names of the files in the archive, in the order of its list. */
    val names: Set<String> get() = entries.keys

    /** How large the file called [name] is once unpacked, as the archive's list says; -1 where there is none. */
    fun size(name: String): Long = entries[name]?.size ?: -1

    init {
        val tailSize = minOf(source.length, 65_557L + 20).toInt()
        val tailAt = source.length - tailSize
        val tail = source.read(tailAt, tailSize)
        var end = tail.size - 22
        while (end >= 0 && int(tail, end) != 0x06054b50L) end--
        if (end < 0) throw IllegalArgumentException("no list of files")
        var count = short(tail, end + 10).toLong()
        var size = int(tail, end + 12)
        var offset = int(tail, end + 16)
        // An archive too large for these fields names a second record, with wider ones.
        if (offset == 0xFFFFFFFFL || size == 0xFFFFFFFFL || count == 0xFFFFL) {
            val locator = end - 20
            if (locator >= 0 && int(tail, locator) == 0x07064b50L) {
                val record = source.read(long(tail, locator + 8), 56)
                if (record.size == 56 && int(record, 0) == 0x06064b50L) { count = long(record, 32); size = long(record, 40); offset = long(record, 48) }
            }
        }
        if (size < 0 || size > (1L shl 28) || offset < 0 || offset + size > source.length) throw IllegalArgumentException("a list of files that does not fit the archive")
        val list = source.read(offset, size.toInt())
        var at = 0
        var n = 0L
        while (at + 46 <= list.size && n < count && int(list, at) == 0x02014b50L) {
            val nameLength = short(list, at + 28)
            val extraLength = short(list, at + 30)
            val commentLength = short(list, at + 32)
            if (at + 46 + nameLength > list.size) break
            var packed = int(list, at + 20)
            var unpacked = int(list, at + 24)
            var header = int(list, at + 42)
            // The wide values of a large file stand in an extra field, in this order.
            var extra = at + 46 + nameLength
            val extraEnd = minOf(list.size, extra + extraLength)
            while (extra + 4 <= extraEnd) {
                val id = short(list, extra)
                val length = short(list, extra + 2)
                if (id == 1) {
                    var p = extra + 4
                    if (unpacked == 0xFFFFFFFFL && p + 8 <= extraEnd) { unpacked = long(list, p); p += 8 }
                    if (packed == 0xFFFFFFFFL && p + 8 <= extraEnd) { packed = long(list, p); p += 8 }
                    if (header == 0xFFFFFFFFL && p + 8 <= extraEnd) header = long(list, p)
                }
                extra += 4 + length
            }
            entries.putIfAbsent(String(list, at + 46, nameLength, Charsets.UTF_8), Entry(short(list, at + 10), packed, unpacked, header))
            at += 46 + nameLength + extraLength + commentLength
            n++
        }
    }

    /** The file called [name], unpacked; null where the archive has none, or one larger than [limit]. */
    fun read(name: String, limit: Int = 1 shl 23): ByteArray? {
        val entry = entries[name] ?: return null
        if (entry.size > limit || entry.packed > limit) return null
        val head = source.read(entry.header, 30)
        if (head.size < 30 || int(head, 0) != 0x04034b50L) return null
        val data = source.read(entry.header + 30 + short(head, 26) + short(head, 28), entry.packed.toInt())
        return when (entry.method) {
            0 -> data
            8 -> {
                val inflater = Inflater(true)
                val out = ByteArrayOutputStream(maxOf(32, entry.size.toInt()))
                try {
                    inflater.setInput(data)
                    val buffer = ByteArray(1 shl 14)
                    while (!inflater.finished()) {
                        val got = inflater.inflate(buffer)
                        if (got == 0 && (inflater.needsInput() || inflater.needsDictionary())) break
                        out.write(buffer, 0, got)
                        if (out.size() > limit) return null
                    }
                } finally { inflater.end() }
                out.toByteArray()
            }
            else -> null
        }
    }

    private companion object {
        fun short(b: ByteArray, at: Int): Int = (b[at].toInt() and 0xFF) or ((b[at + 1].toInt() and 0xFF) shl 8)
        fun int(b: ByteArray, at: Int): Long = short(b, at).toLong() or (short(b, at + 2).toLong() shl 16)
        fun long(b: ByteArray, at: Int): Long = int(b, at) or (int(b, at + 4) shl 32)
    }
}
