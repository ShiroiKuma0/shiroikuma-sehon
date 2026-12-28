package shiroikuma.sehon.core.pdf

import java.io.File
import java.io.RandomAccessFile
import shiroikuma.sehon.core.meta.BookMeta
import shiroikuma.sehon.core.meta.LanguageCodes
import shiroikuma.sehon.core.meta.Markup

/**
 * What a PDF says of itself, for filling in the form: the block of XMP its catalog names, and
 * where that names no title, the title, the author and the keywords of its Info dictionary. A
 * file whose table of objects cannot be read, or that is encrypted, is searched instead: its last
 * block of XMP, and what looks like a title and an author near its end.
 */
object PdfMeta {
    private const val CHUNK = 1 shl 20
    private const val PACKET = 1 shl 20
    private val OPEN = "<x:xmpmeta".toByteArray(Charsets.ISO_8859_1)

    fun read(file: File): BookMeta? = runCatching { PdfFile(file).use(::parsed) }.getOrNull() ?: searched(file)

    /** What the file says where it is read properly; null for a file that is not. */
    private fun parsed(source: PdfSource): BookMeta? {
        val document = PdfDocument(source)
        if (document.encryption() != null) return null
        return of(document)
    }

    /** What the opened [document] says of itself: its block of XMP first, then its Info dictionary. */
    fun of(document: PdfDocument): BookMeta {
        val xmp = document.xmp()?.let { parseXmp(it.decodeToString()) }
        val info = document.info()?.second
        fun text(key: String): String = (document.resolve(info?.get(key)) as? PdfString)?.let { PdfText.decode(it.bytes) }.orEmpty()
        val title = text("Title")
        val author = text("Author")
        val keywords = text("Keywords").split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }
        val base = xmp ?: BookMeta()
        return base.copy(
            title = base.title.ifBlank { title },
            authors = base.authors.ifEmpty { listOf(author).filter { it.isNotEmpty() } },
            tags = base.tags.ifEmpty { keywords },
        )
    }

    private fun searched(file: File): BookMeta? = runCatching {
        RandomAccessFile(file, "r").use { raf ->
            val xmp = lastPacket(raf)?.let(::parseXmp)
            if (xmp != null && xmp.title.isNotBlank()) return@use xmp
            val tail = ByteArray(minOf(raf.length(), CHUNK.toLong()).toInt()).also { raf.seek(raf.length() - it.size); raf.readFully(it) }
            val info = String(tail, Charsets.ISO_8859_1)
            // An encrypted file's strings are not text.
            if ("/Encrypt" in info) return@use xmp
            val title = entry(info, "Title")
            val author = entry(info, "Author")
            if (title.isEmpty() && author.isEmpty()) return@use xmp
            (xmp ?: BookMeta()).let { m -> m.copy(title = title, authors = m.authors.ifEmpty { listOf(author).filter { it.isNotEmpty() } }) }
        }
    }.getOrNull()

    /** The last block of XMP in the file, as text; null for none. A PDF updated in place keeps the older ones before it. */
    private fun lastPacket(raf: RandomAccessFile): String? {
        var found = -1L
        val buffer = ByteArray(CHUNK + OPEN.size)
        var position = 0L
        while (position < raf.length()) {
            raf.seek(position)
            val read = raf.read(buffer)
            if (read <= 0) break
            var i = 0
            while (i <= read - OPEN.size) {
                if (buffer[i] == OPEN[0] && OPEN.indices.all { buffer[i + it] == OPEN[it] }) { found = position + i; i += OPEN.size } else i++
            }
            position += CHUNK
        }
        if (found < 0) return null
        val packet = ByteArray(minOf(raf.length() - found, PACKET.toLong()).toInt())
        raf.seek(found); raf.readFully(packet)
        val text = packet.decodeToString()
        val end = text.indexOf("</x:xmpmeta>")
        return if (end < 0) null else text.substring(0, end)
    }

    /** What a block of XMP says, in the form Calibre writes: Dublin Core, and Calibre's own series. */
    fun parseXmp(xml: String): BookMeta {
        fun items(name: String): List<String> {
            val body = Regex("<$name\\b[^>]*>(.*?)</$name\\s*>", RegexOption.DOT_MATCHES_ALL).find(xml)?.groupValues?.get(1) ?: return emptyList()
            val li = Regex("<rdf:li\\b[^>]*>(.*?)</rdf:li\\s*>", RegexOption.DOT_MATCHES_ALL).findAll(body).map { Markup.text(it.groupValues[1]) }.filter { it.isNotEmpty() }.toList()
            return if (li.isNotEmpty() || '<' in body) li else listOf(Markup.text(body)).filter { it.isNotEmpty() }
        }
        val published = items("dc:date").firstOrNull().orEmpty()
        val seriesBlock = Regex("<calibre:series\\b[^>]*>(.*?)</calibre:series\\s*>", RegexOption.DOT_MATCHES_ALL).find(xml)?.groupValues?.get(1).orEmpty()
        val series = Regex("<rdf:value\\b[^>]*>(.*?)</rdf:value\\s*>", RegexOption.DOT_MATCHES_ALL).find(seriesBlock)?.groupValues?.get(1)?.let(Markup::text).orEmpty()
        val index = Regex("<calibreSI:series_index\\b[^>]*>(.*?)</calibreSI:series_index\\s*>", RegexOption.DOT_MATCHES_ALL).find(seriesBlock)?.groupValues?.get(1)?.let(Markup::text).orEmpty()
        val isbn = Regex("<xmpidq:Scheme\\b[^>]*>\\s*isbn\\s*</xmpidq:Scheme\\s*>\\s*<rdf:value\\b[^>]*>(.*?)</rdf:value\\s*>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
            .find(xml)?.groupValues?.get(1)?.let { Markup.isbn(Markup.text(it)) }.orEmpty()
        return BookMeta(
            title = items("dc:title").firstOrNull().orEmpty(),
            authors = items("dc:creator"),
            tags = items("dc:subject"),
            language = LanguageCodes.iso3(items("dc:language").firstOrNull().orEmpty()),
            year = Markup.year(published),
            date = published.take(10),
            publisher = items("dc:publisher").firstOrNull().orEmpty(),
            series = series,
            seriesIndex = if (series.isEmpty()) "" else index.removeSuffix(".00").removeSuffix(".0"),
            isbn = isbn,
            description = Regex("<dc:description\\b[^>]*>(.*?)</dc:description\\s*>", RegexOption.DOT_MATCHES_ALL).find(xml)?.groupValues?.get(1)
                ?.let { d -> Regex("<rdf:li\\b[^>]*>(.*?)</rdf:li\\s*>", RegexOption.DOT_MATCHES_ALL).find(d)?.groupValues?.get(1) ?: d }?.let(Markup::prose).orEmpty(),
        )
    }

    /** The last `/Name (…)` or `/Name <…>` in [pdf], as text; empty for none. */
    private fun entry(pdf: String, name: String): String {
        val at = Regex("/$name\\s*(?=[(<])").findAll(pdf).lastOrNull() ?: return ""
        var i = at.range.last + 1
        val bytes = ArrayList<Byte>()
        if (pdf[i] == '<') {
            if (i + 1 < pdf.length && pdf[i + 1] == '<') return ""
            val hex = pdf.substring(i + 1, pdf.indexOf('>', i).takeIf { it > 0 } ?: return "").filter { !it.isWhitespace() }
            hex.chunked(2).forEach { c -> c.padEnd(2, '0').toIntOrNull(16)?.let { bytes.add(it.toByte()) } }
        } else {
            var depth = 0
            while (i < pdf.length) {
                val c = pdf[i++]
                when {
                    c == '\\' && i < pdf.length -> {
                        val e = pdf[i++]
                        when (e) {
                            'n' -> bytes.add('\n'.code.toByte()); 'r' -> bytes.add('\r'.code.toByte()); 't' -> bytes.add('\t'.code.toByte())
                            'b' -> bytes.add(8); 'f' -> bytes.add(12); '\n' -> Unit
                            '\r' -> if (i < pdf.length && pdf[i] == '\n') i++
                            in '0'..'7' -> {
                                var v = e - '0'; var n = 1
                                while (n < 3 && i < pdf.length && pdf[i] in '0'..'7') { v = v * 8 + (pdf[i++] - '0'); n++ }
                                bytes.add(v.toByte())
                            }
                            else -> bytes.add(e.code.toByte())
                        }
                    }
                    c == '(' -> { if (depth++ > 0) bytes.add(c.code.toByte()) }
                    c == ')' -> { if (--depth == 0) break; bytes.add(c.code.toByte()) }
                    else -> bytes.add(c.code.toByte())
                }
                if (bytes.size > 4096) break
            }
        }
        val raw = bytes.toByteArray()
        val text = when {
            raw.size >= 2 && raw[0] == 0xFE.toByte() && raw[1] == 0xFF.toByte() -> String(raw, 2, raw.size - 2, Charsets.UTF_16BE)
            raw.size >= 3 && raw[0] == 0xEF.toByte() && raw[1] == 0xBB.toByte() && raw[2] == 0xBF.toByte() -> String(raw, 3, raw.size - 3, Charsets.UTF_8)
            else -> String(raw, Charsets.ISO_8859_1)
        }
        return text.filter { it >= ' ' }.trim()
    }
}
