package shiroikuma.sehon.core.input

import java.io.File
import java.io.InputStream
import java.nio.charset.Charset
import java.util.zip.ZipFile
import shiroikuma.sehon.core.meta.BookMeta
import shiroikuma.sehon.core.meta.LanguageCodes
import shiroikuma.sehon.core.meta.Markup

/** What an FB2 book says of itself in its `description`. Only the head of the file is read. */
object Fb2Meta {
    /** A description, the annotation included, is far shorter than this; the pictures come after it. */
    private const val HEAD = 1 shl 20

    fun read(file: File, zipped: Boolean): BookMeta? = runCatching {
        if (!zipped) file.inputStream().use { parse(head(it)) }
        else ZipFile(file).use { zip ->
            val entry = zip.entries().asSequence().firstOrNull { it.name.endsWith(".fb2", ignoreCase = true) } ?: return@use null
            zip.getInputStream(entry).use { parse(head(it)) }
        }
    }.getOrNull()

    /** The first megabyte as text, in the encoding the file names for itself. */
    private fun head(stream: InputStream): String {
        val bytes = stream.readNBytes(HEAD)
        val charset = when {
            bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() -> Charsets.UTF_16LE
            bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() -> Charsets.UTF_16BE
            else -> Regex("encoding\\s*=\\s*[\"']([^\"']+)[\"']").find(String(bytes, 0, minOf(bytes.size, 200), Charsets.ISO_8859_1))?.groupValues?.get(1)
                ?.let { runCatching { Charset.forName(it) }.getOrNull() } ?: Charsets.UTF_8
        }
        return String(bytes, charset)
    }

    fun parse(xml: String): BookMeta? {
        val description = block(xml, "description") ?: return null
        val info = block(description, "title-info") ?: description
        val publish = block(description, "publish-info").orEmpty()
        fun field(source: String, name: String): String = block(source, name)?.let(Markup::text).orEmpty()
        val authors = Regex("<author\\b[^>]*>(.*?)</author\\s*>", RegexOption.DOT_MATCHES_ALL).findAll(info).map { a ->
            val body = a.groupValues[1]
            listOf(field(body, "first-name"), field(body, "middle-name"), field(body, "last-name")).filter { it.isNotEmpty() }.joinToString(" ").ifEmpty { field(body, "nickname") }
        }.filter { it.isNotEmpty() }.toList()
        val sequence = Regex("<sequence\\b([^>]*)>").find(info)?.groupValues?.get(1)?.let(Markup::attributes).orEmpty()
        val year = Markup.year(field(publish, "year")) ?: Markup.year(field(info, "date"))
        return BookMeta(
            title = field(info, "book-title"),
            authors = authors,
            tags = Regex("<genre\\b[^>]*>(.*?)</genre\\s*>", RegexOption.DOT_MATCHES_ALL).findAll(info).map { Markup.text(it.groupValues[1]) }.filter { it.isNotEmpty() }.toList(),
            language = LanguageCodes.iso3(field(info, "lang")),
            year = year,
            date = year?.toString().orEmpty(),
            publisher = field(publish, "publisher"),
            series = sequence["name"].orEmpty().trim(),
            seriesIndex = if (sequence["name"].isNullOrBlank()) "" else sequence["number"].orEmpty().trim(),
            isbn = Markup.isbn(field(publish, "isbn")),
            description = block(info, "annotation")?.let(Markup::prose).orEmpty(),
        )
    }

    /** The content of the first element [name] in [xml]; null for none. */
    private fun block(xml: String, name: String): String? = Regex("<$name\\b[^>]*>(.*?)</$name\\s*>", RegexOption.DOT_MATCHES_ALL).find(xml)?.groupValues?.get(1)
}
