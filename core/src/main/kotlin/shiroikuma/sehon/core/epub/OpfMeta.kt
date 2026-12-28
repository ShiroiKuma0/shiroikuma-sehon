package shiroikuma.sehon.core.epub

import java.io.File
import java.util.zip.ZipFile
import shiroikuma.sehon.core.meta.BookMeta
import shiroikuma.sehon.core.meta.LanguageCodes
import shiroikuma.sehon.core.meta.Markup
import shiroikuma.sehon.core.pdf.PdfSource

/** What an EPUB says of itself in its package file. The book is only read. */
object OpfMeta {
    private val ROOT = Regex("full-path\\s*=\\s*[\"']([^\"']+)[\"']")

    fun read(file: File): BookMeta? = runCatching {
        ZipFile(file).use { zip ->
            val container = zip.getEntry("META-INF/container.xml")?.let { zip.getInputStream(it).use { s -> s.readBytes().decodeToString() } }
            val path = container?.let { ROOT.find(it)?.groupValues?.get(1) }
            val entry = path?.let { zip.getEntry(it) } ?: zip.entries().asSequence().firstOrNull { it.name.endsWith(".opf", ignoreCase = true) }
            entry?.let { parse(zip.getInputStream(it).use { s -> s.readBytes().decodeToString() }) }
        }
    }.getOrNull()

    /** What the EPUB in [source] says of itself; null for one without a package file. Throws for a file that is no archive. */
    fun read(source: PdfSource): BookMeta? = read(ZipReader(source))

    /** What the EPUB opened as [zip] says of itself; null for one without a package file. */
    fun read(zip: ZipReader): BookMeta? {
        val container = zip.read("META-INF/container.xml")?.decodeToString()
        val path = container?.let { ROOT.find(it)?.groupValues?.get(1) }?.let { p -> p.takeIf { it in zip.names } ?: runCatching { java.net.URLDecoder.decode(p, "UTF-8") }.getOrNull() }
        val entry = path?.takeIf { it in zip.names } ?: zip.names.firstOrNull { it.endsWith(".opf", ignoreCase = true) }
        return entry?.let { zip.read(it) }?.let { parse(it.decodeToString()) }
    }

    private class Element(val attributes: Map<String, String>, val text: String)

    /** The metadata of the package file [opf]. */
    fun parse(opf: String): BookMeta {
        fun elements(name: String): List<Element> =
            Regex("<(?:[A-Za-z]+:)?$name\\b([^>]*)>(.*?)</(?:[A-Za-z]+:)?$name\\s*>", RegexOption.DOT_MATCHES_ALL).findAll(opf)
                .map { Element(Markup.attributes(it.groupValues[1]), it.groupValues[2]) }.toList()
        val metas = Regex("<(?:opf:)?meta\\b([^>]*?)(?:/>|>(.*?)</(?:opf:)?meta\\s*>)", RegexOption.DOT_MATCHES_ALL).findAll(opf)
            .map { Element(Markup.attributes(it.groupValues[1]), it.groupValues[2]) }.toList()
        // EPUB 3 says of an element what it is in a <meta refines="#id" property="…">.
        fun refined(id: String?, property: String): String? =
            id?.let { metas.firstOrNull { m -> m.attributes["refines"] == "#$it" && m.attributes["property"] == property }?.text?.let(Markup::text) }
        fun named(name: String): String = metas.firstOrNull { it.attributes["name"] == name }?.attributes?.get("content").orEmpty().trim()

        val titles = elements("title")
        val main = titles.firstOrNull { refined(it.attributes["id"], "title-type") == "main" } ?: titles.firstOrNull()
        val subtitle = titles.firstOrNull { it !== main && refined(it.attributes["id"], "title-type") == "subtitle" }

        val creators = elements("creator").map { c -> (c.attributes["opf:role"] ?: c.attributes["role"] ?: refined(c.attributes["id"], "role")) to Markup.text(c.text) }.filter { it.second.isNotEmpty() }
        val authors = (creators.filter { it.first == "aut" }.ifEmpty { creators.filter { it.first == null } }.ifEmpty { creators }).map { it.second }

        val dates = elements("date")
        val published = (dates.firstOrNull { it.attributes["opf:event"]?.contains("publication") == true } ?: dates.firstOrNull())?.text?.let(Markup::text).orEmpty()

        val isbn = elements("identifier").map { Markup.text(it.text) to (it.attributes["opf:scheme"] ?: it.attributes["scheme"]).orEmpty() }
            .firstNotNullOfOrNull { (text, scheme) ->
                val says = scheme.equals("isbn", true) || text.contains("isbn", true)
                Markup.isbn(text.substringAfterLast(':')).takeIf { it.isNotEmpty() && (says || it.length == 13) }
            }.orEmpty()

        val collection = metas.firstOrNull { it.attributes["property"] == "belongs-to-collection" }
        val series = named("calibre:series").ifEmpty { collection?.text?.let(Markup::text).orEmpty() }
        val index = named("calibre:series_index").ifEmpty { refined(collection?.attributes?.get("id"), "group-position").orEmpty() }

        return BookMeta(
            title = main?.text?.let(Markup::text).orEmpty(),
            subtitle = subtitle?.text?.let(Markup::text).orEmpty(),
            authors = authors,
            tags = elements("subject").map { Markup.text(it.text) }.filter { it.isNotEmpty() },
            language = LanguageCodes.iso3(elements("language").firstOrNull()?.text?.let(Markup::text).orEmpty()),
            year = Markup.year(published),
            date = published.take(10),
            publisher = elements("publisher").firstOrNull()?.text?.let(Markup::text).orEmpty(),
            series = series,
            seriesIndex = if (series.isEmpty()) "" else index.removeSuffix(".0").removeSuffix(".00"),
            isbn = isbn,
            description = elements("description").firstOrNull()?.text?.let(Markup::prose).orEmpty(),
        )
    }
}
