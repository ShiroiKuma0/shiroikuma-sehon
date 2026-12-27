package shiroikuma.sehon.core.pdf

import java.io.ByteArrayInputStream
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element
import org.w3c.dom.Node
import shiroikuma.sehon.core.meta.BookMeta
import shiroikuma.sehon.core.meta.FileName
import shiroikuma.sehon.core.meta.LanguageCodes

/**
 * The XMP block of a PDF, written in the vocabulary Calibre uses: Dublin Core for title, authors,
 * tags, publisher, date, language and description, the ISBN as an identifier, and Calibre's own
 * names for the series and the sort forms. What the block already holds and the form does not
 * speak of — the program that made the file, its PDF/A mark, its history — is kept.
 */
object Xmp {
    private const val RDF = "http://www.w3.org/1999/02/22-rdf-syntax-ns#"
    private const val DC = "http://purl.org/dc/elements/1.1/"
    private const val XAP = "http://ns.adobe.com/xap/1.0/"
    private const val XAP_ID = "http://ns.adobe.com/xmp/Identifier/qual/1.0/"
    private const val PRISM = "http://prismstandard.org/namespaces/basic/2.0/"
    private const val PDFX = "http://ns.adobe.com/pdfx/1.3/"
    private const val PDF = "http://ns.adobe.com/pdf/1.3/"
    private const val CALIBRE = "http://calibre-ebook.com/xmp-namespace"
    private const val XMLNS = "http://www.w3.org/2000/xmlns/"
    private const val CALIBRE_SI = "http://calibre-ebook.com/xmp-namespace-series-index"

    /** What the form owns: these are taken out of the old block, and written anew. */
    private val OWNED = setOf(
        DC to "title", DC to "creator", DC to "subject", DC to "publisher", DC to "date", DC to "language", DC to "description",
        XAP to "MetadataDate", XAP to "Identifier", PDF to "Keywords", PRISM to "isbn", PDFX to "isbn",
        CALIBRE to "timestamp", CALIBRE to "title_sort", CALIBRE to "author_sort", CALIBRE to "series",
    )

    /**
     * The block for [meta], as the bytes of the PDF's metadata stream. [old] is the block the file
     * holds now; [stamp] the instant of the change, "2026-12-27T15:30:00+01:00".
     */
    fun merge(old: ByteArray?, meta: BookMeta, stamp: String): ByteArray {
        fun packet(body: String) = ("<?xpacket begin=\"\uFEFF\" id=\"W5M0MpCehiHzreSzNTczkc9d\"?>\n$body\n<?xpacket end=\"w\"?>").toByteArray(Charsets.UTF_8)
        val merged = old?.let { runCatching { keep(it) }.getOrNull() }?.replace(MARK, blocks(meta, stamp))?.let(::packet)
        // What comes out must be XML again; an old block that does not survive the merge is given up.
        if (merged != null && runCatching { parse(merged) }.getOrNull() != null) return merged
        return packet("<x:xmpmeta xmlns:x=\"adobe:ns:meta/\"><rdf:RDF xmlns:rdf=\"$RDF\">\n" + blocks(meta, stamp) + "</rdf:RDF></x:xmpmeta>")
    }

    /** Stands where the new descriptions go, until they are put there. */
    private const val MARK = "\u0000sehon\u0000"

    /** The old block without what the form owns, with [MARK] before the end of its RDF part; null where it has none. */
    private fun keep(old: ByteArray): String? {
        val root = parse(old) ?: return null
        val rdf = if (root.namespaceURI == RDF && root.localName == "RDF") root else firstElement(root, RDF, "RDF") ?: return null
        children(rdf).filter { it.namespaceURI == RDF && it.localName == "Description" }.forEach { description ->
            children(description).filter { (it.namespaceURI to it.localName) in OWNED }.forEach { description.removeChild(it) }
            val attributes = description.attributes
            (0 until attributes.length).map { attributes.item(it) }.filter { (it.namespaceURI to it.localName) in OWNED }.forEach { attributes.removeNamedItemNS(it.namespaceURI, it.localName) }
            // A description that holds nothing any more is dropped.
            val left = (0 until description.attributes.length).map { description.attributes.item(it) }
                .any { it.namespaceURI != XMLNS && it.prefix != "xmlns" && it.nodeName != "xmlns" && !(it.namespaceURI == RDF && it.localName == "about") && it.nodeName != "about" }
            if (!left && children(description).isEmpty()) rdf.removeChild(description)
        }
        val out = StringBuilder()
        write(root, out, rdf)
        return out.toString()
    }

    /** The root element of the XML in [bytes]; null where they hold none. Throws for what is no XML. */
    private fun parse(bytes: ByteArray): Element? {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            isExpandEntityReferences = false
            // A block of metadata has no business naming a document type or anything outside itself.
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        }
        // The block starts at its first "<": what stands before it is a byte-order mark or padding.
        val start = bytes.indexOfFirst { it == '<'.code.toByte() }.takeIf { it >= 0 } ?: return null
        val builder = factory.newDocumentBuilder().apply {
            // A block that is no XML is thrown away without a word on the console.
            setErrorHandler(object : org.xml.sax.ErrorHandler {
                override fun warning(e: org.xml.sax.SAXParseException) = Unit
                override fun error(e: org.xml.sax.SAXParseException) = throw e
                override fun fatalError(e: org.xml.sax.SAXParseException) = throw e
            })
        }
        return builder.parse(ByteArrayInputStream(bytes, start, bytes.size - start)).documentElement
    }

    private fun children(element: Element): List<Element> = (0 until element.childNodes.length).map { element.childNodes.item(it) }.filterIsInstance<Element>()

    private fun firstElement(under: Element, namespace: String, name: String): Element? {
        children(under).forEach { c -> if (c.namespaceURI == namespace && c.localName == name) return c else firstElement(c, namespace, name)?.let { return it } }
        return null
    }

    /**
     * [node] as text; [MARK] goes in before [rdf] closes. Comments and instructions are left out.
     * The namespaces are declared anew from what each element and attribute is, not copied from
     * the declarations that were read: Android's parser does not hand those on. [scope] holds
     * the prefixes declared so far.
     */
    private fun write(node: Node, out: StringBuilder, rdf: Element, scope: Map<String, String> = emptyMap()) {
        when (node.nodeType) {
            Node.ELEMENT_NODE -> {
                val declared = LinkedHashMap<String, String>()
                fun need(prefix: String, uri: String?) { if (uri != null && prefix != "xml" && prefix != "xmlns" && (declared[prefix] ?: scope[prefix]) != uri) declared[prefix] = uri }
                fun name(n: Node): String = (n.localName ?: n.nodeName.substringAfter(':')).let { local -> n.prefix?.takeIf { it.isNotEmpty() }?.let { "$it:$local" } ?: local }
                need(node.prefix.orEmpty(), node.namespaceURI)
                val attributes = (0 until node.attributes.length).map { node.attributes.item(it) }
                    .filter { it.namespaceURI != XMLNS && it.prefix != "xmlns" && it.nodeName != "xmlns" }
                attributes.forEach { if (!it.prefix.isNullOrEmpty()) need(it.prefix, it.namespaceURI) }
                out.append('<').append(name(node))
                declared.forEach { (prefix, uri) -> out.append(if (prefix.isEmpty()) " xmlns" else " xmlns:$prefix").append("=\"").append(escape(uri, true)).append('"') }
                attributes.forEach { out.append(' ').append(name(it)).append("=\"").append(escape(it.nodeValue.orEmpty(), true)).append('"') }
                out.append('>')
                val inner = if (declared.isEmpty()) scope else scope + declared
                for (i in 0 until node.childNodes.length) write(node.childNodes.item(i), out, rdf, inner)
                if (node === rdf) out.append(MARK)
                out.append("</").append(name(node)).append('>')
            }
            Node.TEXT_NODE, Node.CDATA_SECTION_NODE -> out.append(escape(node.nodeValue.orEmpty(), false))
            Node.ENTITY_REFERENCE_NODE -> for (i in 0 until node.childNodes.length) write(node.childNodes.item(i), out, rdf, scope)
        }
    }

    private fun escape(text: String, attribute: Boolean): String = buildString(text.length + 8) {
        text.forEach { c ->
            when {
                c == '&' -> append("&amp;")
                c == '<' -> append("&lt;")
                c == '>' -> append("&gt;")
                c == '"' && attribute -> append("&quot;")
                (c == '\n' || c == '\t' || c == '\r') && attribute -> append("&#").append(c.code).append(';')
                c < ' ' && c != '\n' && c != '\t' && c != '\r' -> Unit
                else -> append(c)
            }
        }
    }

    private fun text(value: String): String = escape(value, false)

    /** The descriptions that say what the form holds. Each names its own namespaces, so that it stands in any block. */
    private fun blocks(meta: BookMeta, stamp: String): String = buildString {
        val title = FileName.title(meta)
        val tags = tags(meta)
        val open = "<rdf:Description xmlns:rdf=\"$RDF\" rdf:about=\"\""
        fun alt(name: String, value: String) { if (value.isNotBlank()) append("<$name><rdf:Alt><rdf:li xml:lang=\"x-default\">${text(value)}</rdf:li></rdf:Alt></$name>\n") }
        fun list(name: String, kind: String, values: List<String>) {
            if (values.isNotEmpty()) append("<$name><rdf:$kind>" + values.joinToString("") { "<rdf:li>${text(it)}</rdf:li>" } + "</rdf:$kind></$name>\n")
        }
        append("$open xmlns:dc=\"$DC\">\n")
        alt("dc:title", title)
        list("dc:creator", "Seq", meta.authors.map { it.trim() }.filter { it.isNotEmpty() })
        alt("dc:description", meta.description.trim())
        list("dc:publisher", "Bag", listOf(meta.publisher.trim()).filter { it.isNotEmpty() })
        list("dc:subject", "Bag", tags)
        list("dc:date", "Seq", listOf(published(meta)).filter { it.isNotEmpty() })
        list("dc:language", "Bag", listOf(LanguageCodes.iso2(meta.language)).filter { it.isNotEmpty() })
        append("</rdf:Description>\n")

        append("$open xmlns:xmp=\"$XAP\" xmlns:xmpidq=\"$XAP_ID\">\n")
        append("<xmp:MetadataDate>${text(stamp)}</xmp:MetadataDate>\n")
        val isbn = meta.isbn.filter { it.isDigit() || it == 'X' || it == 'x' }
        if (isbn.isNotEmpty()) append("<xmp:Identifier><rdf:Bag><rdf:li rdf:parseType=\"Resource\"><xmpidq:Scheme>isbn</xmpidq:Scheme><rdf:value>${text(isbn)}</rdf:value></rdf:li></rdf:Bag></xmp:Identifier>\n")
        append("</rdf:Description>\n")

        // The ISBN once more under the two names other programs look for it, as Calibre writes it.
        if (isbn.isNotEmpty()) append("$open xmlns:prism=\"$PRISM\">\n<prism:isbn>${text(isbn)}</prism:isbn>\n</rdf:Description>\n$open xmlns:pdfx=\"$PDFX\">\n<pdfx:isbn>${text(isbn)}</pdfx:isbn>\n</rdf:Description>\n")

        if (tags.isNotEmpty()) append("$open xmlns:pdf=\"$PDF\">\n<pdf:Keywords>${text(tags.joinToString(", "))}</pdf:Keywords>\n</rdf:Description>\n")

        append("$open xmlns:calibre=\"$CALIBRE\" xmlns:calibreSI=\"$CALIBRE_SI\">\n")
        append("<calibre:timestamp>${text(stamp)}</calibre:timestamp>\n")
        if (title.isNotBlank()) append("<calibre:title_sort>${text(title)}</calibre:title_sort>\n")
        val sorted = meta.authors.map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" & ", transform = ::lastFirst)
        if (sorted.isNotEmpty()) append("<calibre:author_sort>${text(sorted)}</calibre:author_sort>\n")
        if (meta.series.isNotBlank()) {
            val index = meta.seriesIndex.trim().toDoubleOrNull()?.let { "%.2f".format(java.util.Locale.ROOT, it) } ?: "1.00"
            append("<calibre:series rdf:parseType=\"Resource\"><rdf:value>${text(meta.series.trim())}</rdf:value><calibreSI:series_index>$index</calibreSI:series_index></calibre:series>\n")
        }
        append("</rdf:Description>\n")
    }

    /** The tags as they are written everywhere: each once, in the order of the file name. */
    fun tags(meta: BookMeta): List<String> = meta.tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct().sortedWith(FileName.CODE_POINTS)

    /** What is known of the day the book was published: the full date, or the year alone. */
    private fun published(meta: BookMeta): String = when {
        Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(meta.date.trim()) -> meta.date.trim()
        meta.year != null -> "%04d".format(java.util.Locale.ROOT, meta.year)
        else -> ""
    }

    /** "Ann Example" as "Example, Ann": the form authors are sorted by. A name of one word stays. */
    internal fun lastFirst(author: String): String {
        val words = author.trim().split(Regex("\\s+"))
        return if (words.size < 2) author.trim() else words.last() + ", " + words.dropLast(1).joinToString(" ")
    }
}
