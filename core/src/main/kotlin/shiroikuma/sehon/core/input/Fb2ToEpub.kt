// SPDX-License-Identifier: GPL-3.0-or-later
package shiroikuma.sehon.core.input

import java.io.File
import java.io.IOException
import java.nio.charset.Charset
import java.util.Base64
import java.util.zip.ZipFile
import shiroikuma.sehon.core.epub.EpubWriter
import shiroikuma.sehon.core.xhtml.Entities
import shiroikuma.sehon.core.xhtml.Kind
import shiroikuma.sehon.core.xhtml.Token
import shiroikuma.sehon.core.xhtml.XhtmlScanner

/**
 * A FictionBook (".fb2", ".fb2.zip") as a plain EPUB, which the normaliser then works on like
 * any other book.
 *
 * The book is cut where it is cut itself: a section starts a file of its own, so no file of
 * the EPUB is the whole book. Titles become headings by their depth; epigraphs, cites, poems
 * and tables keep their shape; the pictures, which a FictionBook carries as text at its end,
 * become files; the body of notes becomes notes the reader shows where they are called.
 *
 * Nothing of the text is changed. The file is read with a scanner that takes what it finds —
 * many a FictionBook is not quite XML — and what is written is XML.
 */
object Fb2ToEpub {
    /** A file is ended at the next section once it holds this much of the book's text. */
    private const val ENOUGH = 12 * 1024

    private const val CSS = """.subtitle { text-align: center; font-weight: bold; margin: 1em 0; text-indent: 0; }
.epigraph { margin: 1em 0 1em 30%; font-style: italic; }
.annotation { margin: 1em 0; font-style: italic; }
.poem { margin: 1em 0 1em 2em; }
.stanza { margin: 1em 0; }
.v { margin: 0; text-indent: 0; }
.text-author { text-align: right; font-style: italic; text-indent: 0; }
.date { text-align: right; text-indent: 0; }
.image { text-align: center; margin: 1em 0; text-indent: 0; }
.note-title { font-weight: bold; text-indent: 0; }
blockquote { margin: 1em 2em; }
"""

    private val UTF16 = setOf(Charsets.UTF_16, Charsets.UTF_16LE, Charsets.UTF_16BE)
    private val STYLE = Regex("<(/?)style\\b")
    private val BARE_AMP = Regex("&(?!#[0-9]+;|#[xX][0-9A-Fa-f]+;|[A-Za-z][A-Za-z0-9]*;)")
    private val LINK = Regex("\u0001([^\u0001]*)\u0001")

    private class Picture(val id: String, val type: String, val bytes: ByteArray) { var path = "" }
    private class Page(val name: String) { val text = StringBuilder(); var weight = 0; var title = "" }
    private class Entry(val depth: Int, val title: String, val page: Page, val anchor: String)

    fun convert(source: File, zipped: Boolean, target: File) {
        val bytes = if (!zipped) source.readBytes() else ZipFile(source).use { zip ->
            val entry = zip.entries().asSequence().firstOrNull { !it.isDirectory && it.name.endsWith(".fb2", ignoreCase = true) } ?: throw IOException("no FictionBook in the archive")
            zip.getInputStream(entry).use { it.readBytes() }
        }
        val charset = charset(bytes)
        val pictures = ArrayList<Picture>()
        val text = STYLE.replace(if (charset in UTF16) cutText(String(bytes, charset), pictures) else cutBytes(bytes, charset, pictures)) { "<${it.groupValues[1]}fbstyle" }
        Work(text, pictures).run(target)
    }

    /** The encoding the file names for itself; UTF-8 where it names none. */
    internal fun charset(bytes: ByteArray): Charset = when {
        bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() -> Charsets.UTF_16LE
        bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() -> Charsets.UTF_16BE
        else -> Regex("encoding\\s*=\\s*[\"']([^\"']+)[\"']").find(String(bytes, 0, minOf(bytes.size, 200), Charsets.ISO_8859_1))?.groupValues?.get(1)
            ?.let { runCatching { Charset.forName(it) }.getOrNull() } ?: Charsets.UTF_8
    }

    private fun attribute(tag: String, name: String): String? = Regex("\\b$name\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)')").find(tag)?.let { it.groupValues[1].ifEmpty { it.groupValues[2] } }

    private fun picture(tag: String, data: ByteArray, into: MutableList<Picture>) {
        val id = attribute(tag, "id") ?: return
        val decoded = runCatching { Base64.getMimeDecoder().decode(data) }.getOrNull() ?: return
        if (decoded.isNotEmpty()) into.add(Picture(Entities.decode(id), attribute(tag, "content-type").orEmpty().lowercase(), decoded))
    }

    /** The text of the file without its pictures, which go [into] the list: they are most of its bytes, and are never made into text. */
    private fun cutBytes(bytes: ByteArray, charset: Charset, into: MutableList<Picture>): String {
        val open = "<binary".toByteArray(Charsets.US_ASCII)
        val close = "</binary>".toByteArray(Charsets.US_ASCII)
        fun find(what: ByteArray, from: Int): Int {
            var i = from
            val last = bytes.size - what.size
            outer@ while (i <= last) {
                if (bytes[i] == what[0]) { for (k in 1 until what.size) if (bytes[i + k] != what[k]) { i++; continue@outer }; return i }
                i++
            }
            return -1
        }
        val out = StringBuilder()
        var at = 0
        while (true) {
            val start = find(open, at)
            if (start < 0) break
            var gt = start
            while (gt < bytes.size && bytes[gt] != '>'.code.toByte()) gt++
            if (gt >= bytes.size) break
            val tag = String(bytes, start, gt + 1 - start, Charsets.ISO_8859_1)
            out.append(String(bytes, at, start - at, charset))
            if (tag.endsWith("/>")) { at = gt + 1; continue }
            val end = find(close, gt + 1).let { if (it < 0) bytes.size else it }
            picture(tag, bytes.copyOfRange(gt + 1, end), into)
            at = minOf(bytes.size, end + close.size)
        }
        out.append(String(bytes, at, bytes.size - at, charset))
        return out.toString()
    }

    private fun cutText(text: String, into: MutableList<Picture>): String {
        val out = StringBuilder()
        var at = 0
        while (true) {
            val start = text.indexOf("<binary", at)
            if (start < 0) break
            val gt = text.indexOf('>', start)
            if (gt < 0) break
            out.append(text, at, start)
            val tag = text.substring(start, gt + 1)
            if (tag.endsWith("/>")) { at = gt + 1; continue }
            val end = text.indexOf("</binary>", gt + 1).let { if (it < 0) text.length else it }
            picture(tag, text.substring(gt + 1, end).toByteArray(Charsets.ISO_8859_1), into)
            at = minOf(text.length, end + 9)
        }
        out.append(text, at, text.length)
        return out.toString()
    }

    private fun escape(text: String): String = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private class Work(val src: String, val pictures: List<Picture>) {
        val tokens: List<Token> = XhtmlScanner.scan(src)
        /** For a start tag, its end tag; -1 where it has none. */
        val closer = IntArray(tokens.size) { -1 }
        val pages = ArrayList<Page>()
        val contents = ArrayList<Entry>()
        /** Where an id of the book lies: the page, and the id as it is written there. */
        val places = HashMap<String, Pair<Page, String>>()
        val ids = HashMap<String, String>()
        val used = HashSet<String>()
        val byId = HashMap<String, Picture>()
        var page = Page("")
        var made = 0
        var language = ""
        var bookTitle = ""
        val authors = ArrayList<String>()
        var cover: Picture? = null
        var notes = false

        init {
            val stack = ArrayList<Int>()
            tokens.forEachIndexed { i, t ->
                when (t.kind) {
                    Kind.OPEN -> if (!t.empty) stack.add(i)
                    Kind.CLOSE -> {
                        val at = stack.indexOfLast { tokens[it].name == t.name }
                        if (at >= 0) { closer[stack[at]] = i; while (stack.size > at) stack.removeAt(stack.size - 1) }
                    }
                    else -> Unit
                }
            }
            // The ids there are, so that a link is written only where it leads somewhere.
            tokens.forEach { t -> if (t.kind == Kind.OPEN) value(t, "id")?.let { id -> if (id !in ids) ids[id] = unique(id) } }
            pictures.forEachIndexed { n, p ->
                val ending = when { "png" in p.type -> "png"; "gif" in p.type -> "gif"; "svg" in p.type -> "svg"; "webp" in p.type -> "webp"; else -> sniff(p.bytes) }
                p.path = "images/img%04d.%s".format(n + 1, ending)
                byId.putIfAbsent(p.id, p)
            }
        }

        private fun sniff(b: ByteArray): String = when {
            b.size > 3 && b[0] == 0x89.toByte() && b[1] == 'P'.code.toByte() -> "png"
            b.size > 3 && b[0] == 'G'.code.toByte() && b[1] == 'I'.code.toByte() -> "gif"
            else -> "jpg"
        }

        private fun unique(id: String): String {
            var name = id.map { if (it.isLetterOrDigit() || it == '_' || it == '-' || it == '.') it else '_' }.joinToString("")
            if (name.isEmpty() || !(name[0].isLetter() || name[0] == '_')) name = "id_$name"
            var out = name
            var n = 2
            while (!used.add(out)) out = name + "_" + n++
            return out
        }

        private fun fresh(): String { made++; return unique("sk$made") }

        private fun value(t: Token, name: String): String? = t.attrs.firstOrNull { it.name.equals(name, true) }?.raw?.let(Entities::decode)

        /** The address a picture or a link names: `l:href`, `xlink:href`, whatever the prefix. */
        private fun href(t: Token): String? = t.attrs.firstOrNull { it.name.equals("href", true) || it.name.endsWith(":href", true) }?.raw?.let(Entities::decode)

        private fun textOf(i: Int): String = BARE_AMP.replace(src.substring(tokens[i].start, tokens[i].end), "&amp;")

        private fun plain(from: Int, to: Int): String = buildString {
            // The lines of a title are paragraphs: a space stands between them.
            for (i in from until to) if (tokens[i].kind == Kind.TEXT) append(Entities.decode(src.substring(tokens[i].start, tokens[i].end))) else if (tokens[i].kind == Kind.CLOSE && tokens[i].name == "p") append(' ')
        }.replace(Regex("\\s+"), " ").trim()

        private fun newPage(prefix: String = "part") {
            if (page.name.isNotEmpty() && page.text.isBlank() && page.name.startsWith("text/$prefix")) return
            page = Page("text/%s%04d.xhtml".format(prefix, pages.count { it.name.startsWith("text/$prefix") } + 1))
            pages.add(page)
        }

        /** An id for the element being written: the book's own, set down where it now lies, or a new one where [needed]. */
        private fun place(t: Token, needed: Boolean = false): String? {
            val own = value(t, "id")
            val id = own?.let { ids[it] } ?: if (needed) fresh() else return null
            if (own != null) places.putIfAbsent(own, page to id)
            return id
        }

        private fun idAttr(id: String?): String = if (id == null) "" else " id=\"$id\""

        /** What stands in a paragraph: text and its marks. */
        private fun inline(from: Int, to: Int, out: StringBuilder) {
            var i = from
            while (i < to) {
                val t = tokens[i]
                when (t.kind) {
                    Kind.TEXT, Kind.RAW -> { out.append(textOf(i)); page.weight += t.end - t.start }
                    Kind.CDATA -> out.append(escape(src.substring(t.start + 9, maxOf(t.start + 9, t.end - 3))))
                    Kind.OPEN -> {
                        val end = if (t.empty) i else closer[i]
                        if (t.name == "image") { image(t, out, block = false); i = if (end > i) end else i }
                        else if (end > i) {
                            val (open, close) = when (t.name) {
                                "strong" -> "<strong>" to "</strong>"
                                "emphasis" -> "<em>" to "</em>"
                                "strikethrough" -> "<s>" to "</s>"
                                "sub" -> "<sub>" to "</sub>"
                                "sup" -> "<sup>" to "</sup>"
                                "code" -> "<code>" to "</code>"
                                "fbstyle" -> "<span${idAttr(place(t))}>" to "</span>"
                                "a" -> link(t)
                                else -> "" to ""
                            }
                            out.append(open); inline(i + 1, end, out); out.append(close)
                            i = end
                        }
                    }
                    else -> Unit
                }
                i++
            }
        }

        /** The two halves of a link; nothing where it leads nowhere. */
        private fun link(t: Token): Pair<String, String> {
            val to = href(t)?.trim().orEmpty()
            val note = value(t, "type").equals("note", true)
            val id = idAttr(place(t))
            return when {
                to.startsWith("#") && to.drop(1) in ids -> "<a$id href=\"\u0001${to.drop(1)}\u0001\"${if (note) " epub:type=\"noteref\"" else ""}>" to "</a>"
                to.isEmpty() || to.startsWith("#") -> (if (id.isEmpty()) "" else "<span$id>") to (if (id.isEmpty()) "" else "</span>")
                else -> "<a$id href=\"${escape(to)}\">" to "</a>"
            }
        }

        private fun image(t: Token, out: StringBuilder, block: Boolean) {
            val picture = href(t)?.trim()?.removePrefix("#")?.let { byId[it] } ?: return
            val alt = escape(value(t, "alt") ?: value(t, "title") ?: "")
            val img = "<img${idAttr(place(t))} src=\"../${picture.path}\" alt=\"$alt\"/>"
            out.append(if (block) "<div class=\"image\">$img</div>\n" else img)
        }

        /**
         * A title's lines, each a paragraph of the book, as one element [tag]. With a [level] it
         * is a heading of the contents. [extra] is the id of what the title heads — its section.
         */
        private fun heading(i: Int, level: Int, tag: String, attrs: String, extra: String?) {
            val end = closer[i]
            val t = tokens[i]
            val out = page.text
            val own = place(t)
            val id = own ?: extra ?: if (level > 0) fresh() else null
            val before = out.length
            out.append("<$tag$attrs${idAttr(id)}>")
            if (own != null && extra != null) out.append("<a id=\"$extra\"></a>")
            var first = true
            var k = i + 1
            while (k < end) {
                val c = tokens[k]
                if (c.kind == Kind.OPEN && c.name == "p" && closer[k] > k) {
                    if (!first) out.append("<br/>")
                    place(c)?.let { out.append("<a id=\"$it\"></a>") }
                    inline(k + 1, closer[k], out); first = false; k = closer[k]
                } else if (c.kind == Kind.TEXT && src.substring(c.start, c.end).isNotBlank()) { if (!first) out.append(' '); out.append(textOf(k)); first = false }
                k++
            }
            if (first) { out.setLength(before); listOfNotNull(own, extra).forEach { out.append("<div id=\"$it\"></div>\n") } } else out.append("</$tag>\n")
            if (level > 0 && !first && id != null) contents.add(Entry(level, plain(i + 1, end), page, id))
        }

        private fun wrapped(i: Int, open: String, close: String, depth: Int) {
            page.text.append(open).append('\n')
            blocks(i + 1, closer[i], depth, false)
            page.text.append(close).append('\n')
        }

        /** What stands between paragraphs, from [from] up to [to]: [depth] is that of the section it lies in. */
        private fun blocks(from: Int, to: Int, depth: Int, sections: Boolean) {
            var i = from
            while (i < to) {
                val t = tokens[i]
                if (t.kind == Kind.TEXT && src.substring(t.start, t.end).isNotBlank()) { page.text.append("<p>").append(textOf(i)).append("</p>\n"); page.weight += t.end - t.start }
                if (t.kind != Kind.OPEN) { i++; continue }
                val end = if (t.empty) i else closer[i]
                if (end < 0) { i++; continue }
                when (t.name) {
                    "section" -> if (sections) section(i, depth + 1) else blocks(i + 1, end, depth, false)
                    "p" -> { page.text.append("<p${idAttr(place(t))}>"); inline(i + 1, end, page.text); page.text.append("</p>\n") }
                    "v" -> { page.text.append("<p class=\"v\"${idAttr(place(t))}>"); inline(i + 1, end, page.text); page.text.append("</p>\n") }
                    "subtitle" -> { page.text.append("<p class=\"subtitle\"${idAttr(place(t))}>"); inline(i + 1, end, page.text); page.text.append("</p>\n") }
                    "text-author" -> { page.text.append("<p class=\"text-author\"${idAttr(place(t))}>"); inline(i + 1, end, page.text); page.text.append("</p>\n") }
                    "date" -> { page.text.append("<p class=\"date\">"); inline(i + 1, end, page.text); page.text.append("</p>\n") }
                    "empty-line" -> page.text.append("<p class=\"empty-line\">&#160;</p>\n")
                    // A title inside a poem, a cite or an epigraph is a line in bold, no heading of the book.
                    "title" -> heading(i, 0, "p", " class=\"subtitle\"", null)
                    "epigraph" -> wrapped(i, "<div class=\"epigraph\"${idAttr(place(t))}>", "</div>", depth)
                    "annotation" -> wrapped(i, "<div class=\"annotation\"${idAttr(place(t))}>", "</div>", depth)
                    "cite" -> wrapped(i, "<blockquote${idAttr(place(t))}>", "</blockquote>", depth)
                    "poem" -> wrapped(i, "<div class=\"poem\"${idAttr(place(t))}>", "</div>", depth)
                    "stanza" -> wrapped(i, "<div class=\"stanza\">", "</div>", depth)
                    "image" -> image(t, page.text, block = true)
                    "table" -> table(i)
                    else -> if (end > i) blocks(i + 1, end, depth, sections)
                }
                i = end + 1
            }
        }

        private fun table(i: Int) {
            val out = page.text
            out.append("<table${idAttr(place(tokens[i]))}>\n")
            var k = i + 1
            val end = closer[i]
            while (k < end) {
                val row = tokens[k]
                if (row.kind == Kind.OPEN && row.name == "tr" && closer[k] > k) {
                    out.append("<tr>")
                    var c = k + 1
                    while (c < closer[k]) {
                        val cell = tokens[c]
                        if (cell.kind == Kind.OPEN && (cell.name == "td" || cell.name == "th") && closer[c] > c) {
                            val span = listOf("colspan", "rowspan").mapNotNull { n -> value(cell, n)?.toIntOrNull()?.takeIf { it > 1 }?.let { " $n=\"$it\"" } }.joinToString("")
                            out.append("<${cell.name}$span${idAttr(place(cell))}>"); inline(c + 1, closer[c], out); out.append("</${cell.name}>")
                            c = closer[c]
                        }
                        c++
                    }
                    out.append("</tr>\n")
                    k = closer[k]
                }
                k++
            }
            out.append("</table>\n")
        }

        /** A section of the book: a file of its own where it is a chapter, and a heading by its depth. */
        private fun section(i: Int, depth: Int) {
            val end = closer[i]
            if (depth == 1 || page.weight > ENOUGH) newPage(if (notes) "notes" else "part")
            val t = tokens[i]
            // The section's own id is set on its heading; without one the heading gets one, for the contents.
            var anchor: String? = place(t, needed = true)
            var k = i + 1
            // What comes first: the title.
            while (k < end && !(tokens[k].kind == Kind.OPEN) && !(tokens[k].kind == Kind.TEXT && src.substring(tokens[k].start, tokens[k].end).isNotBlank())) k++
            if (k < end && tokens[k].kind == Kind.OPEN && tokens[k].name == "title" && closer[k] > k) {
                heading(k, depth, "h" + minOf(depth, 6), "", anchor)
                anchor = null
                k = closer[k] + 1
            }
            if (anchor != null) page.text.append("<div${idAttr(anchor)}></div>\n")
            blocks(k, end, depth, true)
        }

        /** One note of the notes: what a link to it shows. */
        private fun note(i: Int) {
            val end = closer[i]
            val t = tokens[i]
            if (page.weight > ENOUGH) newPage("notes")
            // A section of notes that holds sections is a group of them.
            if ((i + 1 until end).any { tokens[it].kind == Kind.OPEN && tokens[it].name == "section" && closer[it] > it }) {
                var k = i + 1
                while (k < end) {
                    val c = tokens[k]
                    if (c.kind == Kind.OPEN && closer[k] > k) {
                        if (c.name == "section") note(k) else if (c.name == "title") heading(k, 0, "h2", "", place(t))
                        k = closer[k]
                    }
                    k++
                }
                return
            }
            val id = place(t, needed = true)
            page.text.append("<aside epub:type=\"footnote\" class=\"footnote\"${idAttr(id)}>\n")
            var k = i + 1
            while (k < end && tokens[k].kind != Kind.OPEN) k++
            if (k < end && tokens[k].name == "title" && closer[k] > k) { heading(k, 0, "p", " class=\"note-title\"", null); k = closer[k] + 1 }
            blocks(k, end, 1, false)
            page.text.append("</aside>\n")
        }

        private fun body(i: Int) {
            val end = closer[i]
            val name = value(tokens[i], "name").orEmpty().lowercase()
            notes = name.isNotEmpty() && name != "main"
            page = Page("")
            newPage(if (notes) "notes" else "part")
            var k = i + 1
            while (k < end) {
                val t = tokens[k]
                if (t.kind == Kind.OPEN && (t.empty || closer[k] > k)) {
                    val close = if (t.empty) k else closer[k]
                    when (t.name) {
                        "title" -> heading(k, 1, "h1", "", null)
                        "section" -> if (notes) note(k) else section(k, 1)
                        "image" -> image(t, page.text, block = true)
                        "epigraph" -> wrapped(k, "<div class=\"epigraph\"${idAttr(place(t))}>", "</div>", 0)
                        else -> blocks(k, close + 1, 0, false)
                    }
                    k = close
                }
                k++
            }
        }

        private fun description(i: Int) {
            val end = closer[i]
            fun first(name: String, from: Int = i, to: Int = end): Int = (from + 1 until to).firstOrNull { tokens[it].kind == Kind.OPEN && tokens[it].name == name && closer[it] > it } ?: -1
            val info = first("title-info").takeIf { it >= 0 } ?: i
            val infoEnd = closer[info]
            first("book-title", info, infoEnd).takeIf { it >= 0 }?.let { bookTitle = plain(it + 1, closer[it]) }
            first("lang", info, infoEnd).takeIf { it >= 0 }?.let { language = plain(it + 1, closer[it]) }
            (info + 1 until infoEnd).filter { tokens[it].kind == Kind.OPEN && tokens[it].name == "author" && closer[it] > it }.forEach { a ->
                fun part(name: String) = first(name, a, closer[a]).takeIf { it >= 0 }?.let { plain(it + 1, closer[it]) }.orEmpty()
                listOf(part("first-name"), part("middle-name"), part("last-name")).filter { it.isNotEmpty() }.joinToString(" ").ifEmpty { part("nickname") }.takeIf { it.isNotEmpty() }?.let(authors::add)
            }
            first("coverpage", info, infoEnd).takeIf { it >= 0 }?.let { c ->
                (c + 1 until closer[c]).firstOrNull { tokens[it].kind == Kind.OPEN && tokens[it].name == "image" }?.let { cover = href(tokens[it])?.trim()?.removePrefix("#")?.let { id -> byId[id] } }
            }
        }

        fun run(target: File) {
            var i = 0
            var bodies = 0
            while (i < tokens.size) {
                val t = tokens[i]
                if (t.kind == Kind.OPEN && closer[i] > i) {
                    when (t.name) {
                        "description" -> { description(i); i = closer[i] }
                        "body" -> { body(i); bodies++; i = closer[i] }
                        "stylesheet" -> i = closer[i]
                    }
                }
                i++
            }
            if (bodies == 0) throw IOException("the file holds no book")
            val kept = pages.filter { it.text.isNotBlank() }
            if (kept.isEmpty()) throw IOException("the book holds no text")
            val names = kept.map { it.name }.toSet()
            fun resolve(text: String, from: Page): String = LINK.replace(text) { m ->
                val place = places[m.groupValues[1]]
                if (place == null || place.first.name !in names) "#" else (if (place.first === from) "" else place.first.name.substringAfter('/')) + "#" + place.second
            }
            val lang = language.trim().ifEmpty { "und" }
            EpubWriter(target).use { out ->
                out.put("META-INF/container.xml", EpubWriter.container("content.opf"))
                val title = escape(bookTitle.ifEmpty { "Untitled" })
                kept.forEach { p ->
                    val body = resolve(p.text.toString(), p)
                    val doc = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<html xmlns=\"http://www.w3.org/1999/xhtml\" xmlns:epub=\"http://www.idpf.org/2007/ops\" xml:lang=\"${escape(lang)}\">\n" +
                        "<head><title>$title</title><link rel=\"stylesheet\" type=\"text/css\" href=\"../fb2.css\"/></head>\n<body>\n$body</body>\n</html>\n"
                    out.put(p.name, Entities.numeric(doc) ?: doc)
                }
                out.put("fb2.css", CSS)
                val shown = pictures.filter { it.path.isNotEmpty() }
                shown.forEach { out.put(it.path, it.bytes) }
                val entries = contents.filter { it.page.name in names && it.title.isNotEmpty() }
                out.put("toc.ncx", ncx(title, entries))
                out.put("content.opf", opf(title, lang, kept, shown))
            }
        }

        private fun type(path: String): String = when (path.substringAfterLast('.')) { "png" -> "image/png"; "gif" -> "image/gif"; "svg" -> "image/svg+xml"; "webp" -> "image/webp"; else -> "image/jpeg" }

        private fun opf(title: String, lang: String, kept: List<Page>, shown: List<Picture>): String = buildString {
            append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<package xmlns=\"http://www.idpf.org/2007/opf\" version=\"2.0\" unique-identifier=\"id\">\n")
            append("<metadata xmlns:dc=\"http://purl.org/dc/elements/1.1/\" xmlns:opf=\"http://www.idpf.org/2007/opf\">\n")
            append("<dc:identifier id=\"id\">urn:uuid:${java.util.UUID.randomUUID()}</dc:identifier>\n<dc:title>$title</dc:title>\n<dc:language>${escape(lang)}</dc:language>\n")
            authors.forEach { append("<dc:creator opf:role=\"aut\">${escape(it)}</dc:creator>\n") }
            val coverAt = cover?.let { shown.indexOf(it) } ?: -1
            if (coverAt >= 0) append("<meta name=\"cover\" content=\"img${coverAt + 1}\"/>\n")
            append("</metadata>\n<manifest>\n<item id=\"ncx\" href=\"toc.ncx\" media-type=\"application/x-dtbncx+xml\"/>\n<item id=\"css\" href=\"fb2.css\" media-type=\"text/css\"/>\n")
            kept.forEachIndexed { n, p -> append("<item id=\"p${n + 1}\" href=\"${p.name}\" media-type=\"application/xhtml+xml\"/>\n") }
            shown.forEachIndexed { n, p -> append("<item id=\"img${n + 1}\" href=\"${p.path}\" media-type=\"${type(p.path)}\"/>\n") }
            append("</manifest>\n<spine toc=\"ncx\">\n")
            kept.forEachIndexed { n, _ -> append("<itemref idref=\"p${n + 1}\"/>\n") }
            append("</spine>\n</package>\n")
        }

        private fun ncx(title: String, entries: List<Entry>): String = buildString {
            append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<ncx xmlns=\"http://www.daisy.org/z3986/2005/ncx/\" version=\"2005-1\">\n<head><meta name=\"dtb:uid\" content=\"id\"/></head>\n")
            append("<docTitle><text>$title</text></docTitle>\n<navMap>\n")
            var order = 0
            val open = ArrayList<Int>()
            val list = entries.ifEmpty { emptyList() }
            list.forEach { e ->
                while (open.isNotEmpty() && open.last() >= e.depth) { append("</navPoint>\n"); open.removeAt(open.size - 1) }
                order++
                append("<navPoint id=\"n$order\" playOrder=\"$order\"><navLabel><text>${escape(e.title)}</text></navLabel><content src=\"${e.page.name}#${e.anchor}\"/>\n")
                open.add(e.depth)
            }
            repeat(open.size) { append("</navPoint>\n") }
            if (list.isEmpty()) append("<navPoint id=\"n1\" playOrder=\"1\"><navLabel><text>$title</text></navLabel><content src=\"${pages.first { it.text.isNotBlank() }.name}\"/></navPoint>\n")
            append("</navMap>\n</ncx>\n")
        }
    }
}
