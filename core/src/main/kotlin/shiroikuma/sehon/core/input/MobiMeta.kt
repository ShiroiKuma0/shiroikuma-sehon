package shiroikuma.sehon.core.input

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.charset.Charset
import shiroikuma.sehon.core.meta.BookMeta
import shiroikuma.sehon.core.meta.LanguageCodes
import shiroikuma.sehon.core.meta.Markup

/** What a Kindle book (MOBI, AZW3) says of itself in the head of its first record. */
object MobiMeta {
    /** The first record holds the headers and the title; more of it is never needed. */
    private const val MOST = 1 shl 20

    /** The primary languages of the header's locale field, where the book names no language otherwise. */
    private val LOCALES = mapOf(5 to "ces", 6 to "dan", 7 to "deu", 9 to "eng", 10 to "spa", 12 to "fra", 16 to "ita", 17 to "jpn", 19 to "nld", 21 to "pol", 25 to "rus", 27 to "slk", 29 to "swe", 34 to "ukr")

    fun read(file: File): BookMeta? = runCatching {
        RandomAccessFile(file, "r").use { raf ->
            val head = ByteArray(86).also { raf.readFully(it) }
            if (String(head, 60, 8, Charsets.ISO_8859_1) != "BOOKMOBI") return@use null
            val records = ByteBuffer.wrap(head, 76, 2).short.toInt() and 0xFFFF
            val first = ByteBuffer.wrap(head, 78, 4).int.toLong() and 0xFFFFFFFFL
            val end = if (records > 1) { raf.seek(86); raf.readInt().toLong() and 0xFFFFFFFFL } else raf.length()
            val record = ByteArray(minOf(end - first, MOST.toLong(), raf.length() - first).toInt().coerceAtLeast(0))
            raf.seek(first); raf.readFully(record)
            parse(record)
        }
    }.getOrNull()

    /** The metadata in the first record [r] of a MOBI file; null where it holds no MOBI header. */
    fun parse(r: ByteArray): BookMeta? {
        if (r.size < 0x60 || String(r, 16, 4, Charsets.ISO_8859_1) != "MOBI") return null
        val b = ByteBuffer.wrap(r)
        val headerLength = b.getInt(20)
        val charset: Charset = if (b.getInt(28) == 65001) Charsets.UTF_8 else Charset.forName("windows-1252")
        fun text(offset: Int, length: Int): String = if (offset < 0 || length <= 0 || offset + length > r.size) "" else String(r, offset, length, charset).trim { it <= ' ' }
        val fields = HashMap<Int, MutableList<String>>()
        val exth = 16 + headerLength
        if (r.size > 0x84 && b.getInt(0x80) and 0x40 != 0 && exth + 12 <= r.size && String(r, exth, 4, Charsets.ISO_8859_1) == "EXTH") {
            var p = exth + 12
            repeat(b.getInt(exth + 8).coerceIn(0, 4096)) {
                if (p + 8 > r.size) return@repeat
                val type = b.getInt(p)
                val length = b.getInt(p + 4)
                if (length < 8 || p + length > r.size) return@repeat
                fields.getOrPut(type) { ArrayList() }.add(text(p + 8, length - 8))
                p += length
            }
        }
        fun one(type: Int): String = fields[type]?.firstOrNull { it.isNotEmpty() }.orEmpty()
        val published = one(106)
        return BookMeta(
            title = one(503).ifEmpty { text(b.getInt(0x54), b.getInt(0x58)) },
            authors = fields[100].orEmpty().filter { it.isNotEmpty() },
            tags = fields[105].orEmpty().filter { it.isNotEmpty() },
            language = LanguageCodes.iso3(one(524)).ifEmpty { LOCALES[b.getInt(0x5C) and 0xFF].orEmpty() },
            year = Markup.year(published),
            date = published.take(10),
            publisher = one(101),
            isbn = Markup.isbn(one(104)),
            description = Markup.prose(one(103)),
        )
    }
}
