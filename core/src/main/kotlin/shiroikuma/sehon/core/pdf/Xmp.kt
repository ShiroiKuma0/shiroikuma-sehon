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

    /** What a writing of the tags alone owns: the tags under their two names, and the date of the change. */
    private val OWNED_TAGS = setOf(DC to "subject", PDF to "Keywords", XAP to "MetadataDate")

    /**
     * The block for [meta], as the bytes of the PDF's metadata stream. [old] is the block the file
     * holds now; [stamp] the instant of the change, "2026-12-27T15:30:00+01:00". With [tagsOnly]
     * nothing but the tags of [meta] is written, and everything else the old block says stays.
     * Null where the tags alone are to be written and the old block cannot be kept: what it
     * says is then not given up for them.
     */
    fun merge(old: ByteArray?, meta: BookMeta, stamp: String, tagsOnly: Boolean = false): ByteArray? {
        fun packet(body: String) = ("<?xpacket begin=\"\uFEFF\" id=\"W5M0MpCehiHzreSzNTczkc9d\"?>\n$body\n<?xpacket end=\"w\"?>").toByteArray(Charsets.UTF_8)
        val new = if (tagsOnly) tagBlocks(meta, stamp) else blocks(meta, stamp)
        val owned = if (tagsOnly) OWNED_TAGS else OWNED
        // A block that is no XML as it stands is set right first, where its fault is a known one: what it says is not given up for a slip of the program that wrote it.
        val kept = old?.let { o -> runCatching { keep(o, owned) }.getOrNull() ?: mended(o)?.let { m -> runCatching { keep(m, owned) }.getOrNull() } }
        val merged = kept?.replace(MARK, new)?.let(::packet)
        // What comes out must be XML again; an old block that does not survive the merge is given up.
        // (It is read with the stand-ins of [ascii] still in its names, and gets its own names back after.)
        if (kept != null && merged != null && runCatching { parse(merged) }.getOrNull() != null) return packet(named(kept).replace(MARK, new))
        if (tagsOnly && old != null) return null
        return packet("<x:xmpmeta xmlns:x=\"adobe:ns:meta/\"><rdf:RDF xmlns:rdf=\"$RDF\">\n" + new + "</rdf:RDF></x:xmpmeta>")
    }

    /** The descriptions that say the tags of [meta] and nothing else. */
    private fun tagBlocks(meta: BookMeta, stamp: String): String = buildString {
        val tags = tags(meta)
        val open = "<rdf:Description xmlns:rdf=\"$RDF\" rdf:about=\"\""
        if (tags.isNotEmpty()) append("$open xmlns:dc=\"$DC\">\n<dc:subject><rdf:Bag>" + tags.joinToString("") { "<rdf:li>${text(it)}</rdf:li>" } + "</rdf:Bag></dc:subject>\n</rdf:Description>\n")
        append("$open xmlns:xmp=\"$XAP\">\n<xmp:MetadataDate>${text(stamp)}</xmp:MetadataDate>\n</rdf:Description>\n")
        if (tags.isNotEmpty()) append("$open xmlns:pdf=\"$PDF\">\n<pdf:Keywords>${text(tags.joinToString(", "))}</pdf:Keywords>\n</rdf:Description>\n")
    }

    /** Stands where the new descriptions go, until they are put there. */
    private const val MARK = "\u0000sehon\u0000"

    /** The prefixes the programs that write PDFs use, with what they stand for: a block that uses one without saying so means this. */
    private val KNOWN = mapOf(
        "x" to "adobe:ns:meta/", "rdf" to RDF, "dc" to DC, "xmp" to XAP, "xap" to XAP, "pdf" to PDF, "pdfx" to PDFX,
        "xmpMM" to "http://ns.adobe.com/xap/1.0/mm/", "xapMM" to "http://ns.adobe.com/xap/1.0/mm/",
        "xmpRights" to "http://ns.adobe.com/xap/1.0/rights/", "xapRights" to "http://ns.adobe.com/xap/1.0/rights/",
        "xmpTPg" to "http://ns.adobe.com/xap/1.0/t/pg/", "xmpidq" to XAP_ID,
        "stEvt" to "http://ns.adobe.com/xap/1.0/sType/ResourceEvent#", "stRef" to "http://ns.adobe.com/xap/1.0/sType/ResourceRef#",
        "photoshop" to "http://ns.adobe.com/photoshop/1.0/", "tiff" to "http://ns.adobe.com/tiff/1.0/", "exif" to "http://ns.adobe.com/exif/1.0/",
        "pdfaid" to "http://www.aiim.org/pdfa/ns/id/", "pdfxid" to "http://www.npes.org/pdfx/ns/id/", "prism" to PRISM,
        "calibre" to CALIBRE, "calibreSI" to CALIBRE_SI,
    )

    /**
     * The block [old], which is no XML as it stands, set right where its fault is one of those
     * found in real files: bytes that stand behind its end — padding that is no white space,
     * or the rest of something longer — a well-known prefix that is used without being
     * declared, references to signs that XML does not have, bytes that are no UTF-8, and — on
     * Android alone — a name that is not ASCII ([ascii]). Every element and every letter the
     * block holds is kept. Null where the block
     * has no beginning and end to go by.
     */
    internal fun mended(old: ByteArray): ByteArray? {
        // Read byte by byte: nothing is decoded here, and so nothing can be decoded wrongly.
        val text = String(old, Charsets.ISO_8859_1)
        val open = listOf("<x:xmpmeta", "<x:xapmeta", "<rdf:RDF").map { text.indexOf(it) }.filter { it >= 0 }.minOrNull() ?: return null
        val root = text.substring(open + 1).takeWhile { !it.isWhitespace() && it != '>' && it != '/' }
        val close = text.lastIndexOf("</$root").takeIf { it > open } ?: return null
        val end = text.indexOf('>', close).takeIf { it >= 0 } ?: return null
        // The block is its root element: what stands before and behind it is the wrapper, which is written anew anyway.
        var body = text.substring(open, end + 1)
        val head = body.substring(0, body.indexOf('>'))
        val used = Regex("[<\\s]([A-Za-z_][\\w.-]*):[A-Za-z_]").findAll(body).map { it.groupValues[1] }.toSet()
        val missing = used.filter { it in KNOWN && !Regex("xmlns:" + Regex.escape(it) + "\\s*=").containsMatchIn(head) }
        // Declared on the root, a prefix means this wherever nothing nearer says otherwise.
        if (missing.isNotEmpty()) body = body.substring(0, 1 + root.length) + missing.joinToString("") { " xmlns:$it=\"${KNOWN[it]}\"" } + body.substring(1 + root.length)
        val bytes = utf8(allowed(body).toByteArray(Charsets.ISO_8859_1))
        return ascii(String(bytes, Charsets.UTF_8))?.toByteArray(Charsets.UTF_8) ?: bytes
    }

    private const val TOKEN = "_skU"
    private val TAG = Regex("<[^<>]*>")
    private val TOKENS = Regex("_skU([0-9A-F]{4})_")

    /**
     * [text] with every sign that is no ASCII, inside a tag, written as a stand-in of plain
     * letters. Android's reader of XML takes a name of ASCII letters only, and refuses a block
     * for a name XML allows — a property a program named after a company, with the sign the
     * standard uses for a comma in a name. [named] gives the names back. Null where the
     * stand-in's own letters occur in the block already.
     */
    private fun ascii(text: String): String? {
        if (TOKEN in text) return null
        return TAG.replace(text) { tag ->
            if (tag.value.all { it.code < 0x80 }) tag.value
            else buildString { tag.value.forEach { c -> if (c.code < 0x80) append(c) else append(TOKEN).append("%04X".format(java.util.Locale.ROOT, c.code)).append('_') } }
        }
    }

    /** [text] with the stand-ins of [ascii] turned back into the signs they stand for. */
    private fun named(text: String): String = if (TOKEN !in text) text else TOKENS.replace(text) { it.groupValues[1].toInt(16).toChar().toString() }

    private val REFERENCE = Regex("&#(?:(\\d{1,7})|x([0-9A-Fa-f]{1,6}));")

    /**
     * [body] without the references to signs that XML does not have — "&#0;" and its like, which
     * a program wrote from the zero bytes of a string it did not understand. No XML can hold
     * them, and so no reader of XML could take the block; every other reference stays.
     */
    private fun allowed(body: String): String = REFERENCE.replace(body) { found ->
        val code = found.groupValues[1].toIntOrNull() ?: found.groupValues[2].toIntOrNull(16) ?: return@replace found.value
        val fine = code == 9 || code == 10 || code == 13 || code in 0x20..0xD7FF || code in 0xE000..0xFFFD || code in 0x10000..0x10FFFF
        if (fine) found.value else ""
    }

    /**
     * [bytes] as UTF-8 that a strict reader takes. What is UTF-8 stays to the byte; a byte that
     * is none — the half of a byte-order mark in front of a name, a letter in an older
     * encoding — is read as the letter Latin-1 gives it, so that nothing is dropped.
     */
    private fun utf8(bytes: ByteArray): ByteArray {
        val decoder = Charsets.UTF_8.newDecoder().onMalformedInput(java.nio.charset.CodingErrorAction.REPORT).onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
        val input = java.nio.ByteBuffer.wrap(bytes)
        val out = java.nio.CharBuffer.allocate(bytes.size + 1)
        var strict = true
        while (true) {
            val result = decoder.decode(input, out, true)
            if (!result.isError) break
            strict = false
            repeat(result.length()) { out.put((input.get().toInt() and 0xFF).toChar()) }
        }
        if (strict) return bytes
        decoder.flush(out)
        out.flip()
        return out.toString().toByteArray(Charsets.UTF_8)
    }

    /** The old block without what is written anew ([owned]), with [MARK] before the end of its RDF part; null where it has none. */
    private fun keep(old: ByteArray, owned: Set<Pair<String, String>> = OWNED): String? {
        val root = parse(old) ?: return null
        val rdf = if (root.namespaceURI == RDF && root.localName == "RDF") root else firstElement(root, RDF, "RDF") ?: return null
        children(rdf).filter { it.namespaceURI == RDF && it.localName == "Description" }.forEach { description ->
            children(description).filter { (it.namespaceURI to it.localName) in owned }.forEach { description.removeChild(it) }
            val attributes = description.attributes
            (0 until attributes.length).map { attributes.item(it) }.filter { (it.namespaceURI to it.localName) in owned }.forEach { attributes.removeNamedItemNS(it.namespaceURI, it.localName) }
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
        if (title.isNotBlank()) append("<calibre:title_sort>${text(FileName.nameTitle(meta))}</calibre:title_sort>\n")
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
