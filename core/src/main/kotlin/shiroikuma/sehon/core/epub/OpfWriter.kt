package shiroikuma.sehon.core.epub

import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import shiroikuma.sehon.core.meta.BookMeta
import shiroikuma.sehon.core.meta.FileName
import shiroikuma.sehon.core.meta.LanguageCodes
import shiroikuma.sehon.core.pdf.Xmp
import shiroikuma.sehon.core.xhtml.Doc
import shiroikuma.sehon.core.xhtml.Kind
import shiroikuma.sehon.core.xhtml.Tag

/**
 * Writes what the form holds into an EPUB's package file, in the vocabulary Calibre uses: each
 * author a creator of its own with role and sorting form, each tag a subject of its own, the
 * series both ways, the day the book came into the library, and the app as the one that made the
 * file. What the form does not hold — identifiers, rights, the people who are no authors, a
 * shop's own entries — stays as it stood.
 */
object OpfWriter {
    private const val DC = "http://purl.org/dc/elements/1.1/"
    private const val OPF = "http://www.idpf.org/2007/opf"

    /** What the app writes of itself begins with this. */
    const val MAKER = "白い熊 製本"

    /** The elements the form fills: what stood there gives way. */
    private val OWNED = setOf("title", "subject", "publisher", "description")
    private val OWNED_METAS = setOf("calibre:series", "calibre:series_index", "calibre:title_sort", "calibre:author_link_map")
    private val OWNED_PROPERTIES = setOf("dcterms:modified", "belongs-to-collection", "calibre:author_link_map")

    fun xml(s: String): String = buildString(s.length + 16) {
        s.forEach { c ->
            when {
                c == '&' -> append("&amp;"); c == '<' -> append("&lt;"); c == '>' -> append("&gt;"); c == '"' -> append("&quot;")
                c < ' ' && c != '\n' && c != '\t' -> Unit
                else -> append(c)
            }
        }
    }

    private fun stamp(now: ZonedDateTime): String = now.withZoneSameInstant(ZoneOffset.UTC).format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")) + "+00:00"

    private fun published(meta: BookMeta): String = when {
        Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(meta.date.trim()) -> meta.date.trim()
        meta.year != null -> "%04d".format(java.util.Locale.ROOT, meta.year)
        else -> ""
    }

    /**
     * The metadata element of [opf] with [meta] written into it, for a package of version 3
     * ([three]) or 2. [cover] is the id of the picture that is the cover, null to leave what the
     * package says of it. [strip] takes the attributes of version 2 off what stays, for a package
     * that is raised to version 3.
     */
    fun metadata(opf: Doc, meta: BookMeta, three: Boolean, maker: String, now: ZonedDateTime, cover: String? = null, strip: Boolean = false): String {
        fun local(i: Int) = opf.tokens[i].name.substringAfter(':')
        val opens = opf.tokens.indices.filter { opf.tokens[it].kind == Kind.OPEN }
        val pkg = opens.firstOrNull { local(it) == "package" }
        val block = opens.firstOrNull { local(it) == "metadata" }
        val uid = pkg?.let { opf.attr(it, "unique-identifier") }
        val isbn = meta.isbn.filter { it.isDigit() || it == 'X' || it == 'x' }.uppercase()
        // The old kinds of package wrap their entries once more: what stands in the wrappers is taken as the entries.
        val children = ArrayList<Int>()
        fun gather(of: Int) { EpubBook.children(opf, of).forEach { c -> if (local(c) == "dc-metadata" || local(c) == "x-metadata") gather(c) else children.add(c) } }
        if (block != null) gather(block)

        fun refined(id: String?, property: String): String? =
            id?.let { children.firstOrNull { c -> local(c) == "meta" && opf.attr(c, "refines") == "#$it" && opf.attr(c, "property") == property }?.let { c -> EpubBook.text(opf, c) } }
        val gone = HashSet<String>()
        var stamped = false
        val kept = ArrayList<Int>()
        children.forEach { c ->
            val name = local(c)
            val id = opf.attr(c, "id")
            val keep = when (name) {
                in OWNED -> false
                "language" -> meta.language.isEmpty()
                "creator" -> (opf.attr(c, "opf:role") ?: opf.attr(c, "role") ?: refined(id, "role")).let { it != null && it != "aut" }
                "contributor" -> !(EpubBook.text(opf, c).startsWith(MAKER) || EpubBook.text(opf, c).startsWith("calibre (") || opf.attr(c, "opf:role") == "bkp")
                "date" -> opf.attr(c, "opf:event").let { it != null && "publication" !in it }
                "identifier" -> {
                    val text = EpubBook.text(opf, c)
                    val says = (opf.attr(c, "opf:scheme") ?: opf.attr(c, "scheme")).equals("isbn", true) || text.startsWith("urn:isbn:", true) || text.startsWith("isbn:", true)
                    !says || id == uid
                }
                "meta" -> {
                    val named = opf.attr(c, "name")
                    val property = opf.attr(c, "property")
                    if (named == "calibre:timestamp" || property == "calibre:timestamp") stamped = true
                    when {
                        named != null && named in OWNED_METAS -> false
                        named == "cover" && cover != null -> false
                        property != null && property in OWNED_PROPERTIES -> false
                        else -> true
                    }
                }
                else -> true
            }
            if (keep) kept.add(c) else id?.let { gone.add(it) }
        }
        // What only says something of an entry that is gone goes with it.
        var again = true
        while (again) {
            again = false
            kept.removeAll { c -> (opf.attr(c, "refines")?.removePrefix("#") in gone).also { if (it) { opf.attr(c, "id")?.let(gone::add); again = true } } }
        }

        val out = StringBuilder()
        val head = block?.let { opf.tag(it) } ?: Tag("metadata", ArrayList(), false)
        val packageSays = pkg?.let { p -> opf.tokens[p].attrs.map { it.name } }.orEmpty()
        if (!head.has("xmlns:dc") && "xmlns:dc" !in packageSays) head["xmlns:dc"] = DC
        if (!head.has("xmlns:opf") && "xmlns:opf" !in packageSays) head["xmlns:opf"] = OPF
        out.append("  ").append(head.render()).append('\n')
        fun line(s: String) { out.append("    ").append(s).append('\n') }
        fun refine(id: String, property: String, value: String, scheme: String? = null) = line("<meta refines=\"#$id\" property=\"$property\"" + (scheme?.let { " scheme=\"$it\"" } ?: "") + ">${xml(value)}</meta>")

        val title = FileName.title(meta).trim()
        line("<dc:title>${xml(title)}</dc:title>")
        meta.authors.map { it.trim() }.filter { it.isNotEmpty() }.forEachIndexed { n, author ->
            val sort = Xmp.lastFirst(author)
            if (three) { line("<dc:creator id=\"sk-creator-${n + 1}\">${xml(author)}</dc:creator>"); refine("sk-creator-${n + 1}", "role", "aut", "marc:relators"); refine("sk-creator-${n + 1}", "file-as", sort) }
            else line("<dc:creator opf:role=\"aut\" opf:file-as=\"${xml(sort)}\">${xml(author)}</dc:creator>")
        }
        if (three) { line("<dc:contributor id=\"sk-maker\">${xml(maker)}</dc:contributor>"); refine("sk-maker", "role", "bkp", "marc:relators") }
        else line("<dc:contributor opf:role=\"bkp\">${xml(maker)}</dc:contributor>")
        Xmp.tags(meta).forEach { line("<dc:subject>${xml(it)}</dc:subject>") }
        LanguageCodes.iso2(meta.language).takeIf { it.isNotEmpty() }?.let { line("<dc:language>$it</dc:language>") }
        published(meta).takeIf { it.isNotEmpty() }?.let { line("<dc:date>$it</dc:date>") }
        meta.publisher.trim().takeIf { it.isNotEmpty() }?.let { line("<dc:publisher>${xml(it)}</dc:publisher>") }
        meta.description.trim().takeIf { it.isNotEmpty() }?.let { line("<dc:description>${xml(it)}</dc:description>") }
        val uniqueIsIsbn = kept.any { local(it) == "identifier" && EpubBook.text(opf, it).filter { c -> c.isDigit() || c == 'X' || c == 'x' }.uppercase() == isbn }
        if (isbn.isNotEmpty() && !uniqueIsIsbn) line(if (three) "<dc:identifier>urn:isbn:$isbn</dc:identifier>" else "<dc:identifier opf:scheme=\"ISBN\">$isbn</dc:identifier>")
        if (meta.series.isNotBlank()) {
            val index = meta.seriesIndex.trim().ifEmpty { "1" }
            if (three) { line("<meta property=\"belongs-to-collection\" id=\"sk-series\">${xml(meta.series.trim())}</meta>"); refine("sk-series", "collection-type", "series"); refine("sk-series", "group-position", index) }
            line("<meta name=\"calibre:series\" content=\"${xml(meta.series.trim())}\"/>")
            line("<meta name=\"calibre:series_index\" content=\"${xml(index)}\"/>")
        }
        // The sort entry is the title as the file name carries it, the article at its end; the title itself keeps it in front.
        if (title.isNotEmpty()) line("<meta name=\"calibre:title_sort\" content=\"${xml(FileName.nameTitle(meta).trim())}\"/>")
        if (!stamped) line("<meta name=\"calibre:timestamp\" content=\"${stamp(now)}\"/>")
        if (three) line("<meta property=\"dcterms:modified\">${now.withZoneSameInstant(ZoneOffset.UTC).format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'"))}</meta>")
        if (cover != null) line("<meta name=\"cover\" content=\"${xml(cover)}\"/>")
        kept.forEach { c ->
            if (strip) opf.tokens[c].attrs.map { it.name }.filter { it.startsWith("opf:") }.forEach { opf.tag(c).remove(it) }
            val text = StringBuilder()
            opf.render(c, opf.end[c], text)
            line(text.toString().trim())
        }
        out.append("  </").append(head.name).append('>')
        return out.toString()
    }

    /**
     * The package file [opf] with only its metadata written anew; everything else stays byte for
     * byte. [coverId] and [extraItem] are for a cover that was chosen anew: the id it is named by,
     * and the line of the list of files that names it where the book had none.
     */
    fun withMetadata(opf: Doc, meta: BookMeta, maker: String, now: ZonedDateTime, coverId: String? = null, extraItem: String? = null): String {
        fun local(i: Int) = opf.tokens[i].name.substringAfter(':')
        val opens = opf.tokens.indices.filter { opf.tokens[it].kind == Kind.OPEN }
        val block = opens.firstOrNull { local(it) == "metadata" } ?: throw EpubProblem(EpubTrouble.NOT_AN_EPUB, "a package file without metadata")
        val version = opens.firstOrNull { local(it) == "package" }?.let { opf.attr(it, "version") } ?: "2.0"
        val written = metadata(opf, meta, version.startsWith("3"), maker, now, coverId)
        val out = StringBuilder()
        opf.render(0, block, out)
        // What stood before the element on its line is its indent: ours brings its own.
        while (out.isNotEmpty() && (out.last() == ' ' || out.last() == '\t')) out.setLength(out.length - 1)
        out.append(written)
        val manifestEnd = opens.firstOrNull { local(it) == "manifest" }?.let { opf.closer[it] } ?: -1
        if (extraItem != null && manifestEnd >= 0) {
            opf.render(opf.end[block], manifestEnd, out)
            out.append("  ").append(extraItem).append("\n  ")
            opf.render(manifestEnd, opf.tokens.size, out)
        } else opf.render(opf.end[block], opf.tokens.size, out)
        return out.toString()
    }
}
