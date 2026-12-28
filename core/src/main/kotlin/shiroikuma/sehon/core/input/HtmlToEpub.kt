// SPDX-License-Identifier: GPL-3.0-or-later
package shiroikuma.sehon.core.input

import java.io.File
import java.io.IOException
import java.net.URLDecoder
import java.nio.charset.Charset
import java.util.zip.ZipFile
import shiroikuma.sehon.core.meta.BookMeta
import shiroikuma.sehon.core.meta.LanguageCodes
import shiroikuma.sehon.core.xhtml.Entities
import shiroikuma.sehon.core.xhtml.Kind
import shiroikuma.sehon.core.xhtml.Token
import shiroikuma.sehon.core.xhtml.XhtmlScanner

/**
 * A page of HTML (".html", ".htm", ".xhtml") or a zipped one with its pictures (".htmlz") as a
 * plain EPUB. HTML is seldom XML: tags are left open, attributes stand without quotes. The
 * page is read with the scanner that takes what it finds and written anew as XML — every
 * element closed, every attribute quoted — with its text as it stands.
 *
 * What cannot be in a book is left out: scripts, forms, frames, and a picture that is not in
 * the file itself. A page on its own has no pictures beside it — the app is handed one file —
 * so only the pictures written into the page (`data:`) stay; a ".htmlz" brings its own.
 * An anchor of the old kind (`<a name>`) becomes an `id`, so that the links to it hold.
 */
object HtmlToEpub {
    private val VOID = setOf("area", "base", "br", "col", "embed", "hr", "img", "input", "link", "meta", "param", "source", "track", "wbr")
    /** Left out with all they hold. */
    private val GONE = setOf("script", "noscript", "iframe", "object", "applet", "frameset", "noframes", "template", "select", "textarea", "button", "canvas", "audio", "video", "map", "svg", "math")
    /** Their tags are left out; what they hold stays. */
    private val BARE = setOf("html", "body", "form", "label", "fieldset", "legend", "input", "base", "param", "embed", "source", "track", "frame", "nobr")
    private val BLOCK = setOf(
        "address", "article", "aside", "blockquote", "center", "details", "div", "dl", "fieldset", "figcaption", "figure", "footer", "form", "h1", "h2", "h3", "h4", "h5", "h6",
        "header", "hr", "main", "nav", "ol", "p", "pre", "section", "table", "ul", "li", "dd", "dt",
    )
    private val NAME = Regex("[a-z][a-z0-9]*")
    private val ATTRIBUTE = Regex("[a-z_][a-z0-9_.-]*")
    private val NAMED = Regex("(?:charset|encoding)\\s*=\\s*[\"']?\\s*([A-Za-z0-9_.:-]+)")

    private class Read(val text: String, val entries: Map<String, ByteArray>, val base: String, val opf: String?)

    private fun charset(bytes: ByteArray): Charset? =
        NAMED.find(String(bytes, 0, minOf(bytes.size, 4096), Charsets.ISO_8859_1))?.groupValues?.get(1)?.let { runCatching { Charset.forName(it) }.getOrNull() }

    private fun read(source: File, zipped: Boolean): Read {
        if (!zipped) { val bytes = source.readBytes(); return Read(TextCharset.text(bytes, charset(bytes)), emptyMap(), "", null) }
        ZipFile(source).use { zip ->
            val all = zip.entries().asSequence().filter { !it.isDirectory }.toList()
            val pages = all.filter { e -> listOf(".html", ".htm", ".xhtml").any { e.name.endsWith(it, ignoreCase = true) } }
            val page = pages.firstOrNull { it.name.substringAfterLast('/').equals("index.html", true) } ?: pages.minByOrNull { it.name.count { c -> c == '/' } * 1000 + it.name.length } ?: throw IOException("no page in the archive")
            val bytes = zip.getInputStream(page).use { it.readBytes() }
            // The pictures and sheets beside the page; a book's worth, no more.
            var total = 0L
            val entries = HashMap<String, ByteArray>()
            all.forEach { e ->
                if (e === page || PlainEpub.type(e.name) == "application/octet-stream") return@forEach
                val data = zip.getInputStream(e).use { it.readBytes() }
                total += data.size
                if (total > 512L * 1024 * 1024) throw IOException("the archive holds too much")
                entries[e.name] = data
            }
            val opf = all.firstOrNull { it.name.endsWith(".opf", true) }?.let { e -> zip.getInputStream(e).use { String(it.readBytes(), Charsets.UTF_8) } }
            return Read(TextCharset.text(bytes, charset(bytes)), entries, page.name.substringBeforeLast('/', ""), opf)
        }
    }

    private fun attribute(text: String): String = PlainEpub.escape(Entities.decode(text))

    private class Work(val read: Read) {
        val tokens: List<Token> = XhtmlScanner.scan(read.text)
        val out = StringBuilder(read.text.length + 1024)
        val open = ArrayList<String>()
        val css = StringBuilder()
        val files = LinkedHashMap<String, ByteArray>()
        val placed = HashMap<String, String>()
        val contents = ArrayList<Pair<String, String>>()
        val ids = HashSet<String>()
        var title = ""
        var author = ""
        var language = ""

        private fun source(t: Token) = read.text.substring(t.start, t.end)
        private fun value(t: Token, name: String): String? = t.attrs.firstOrNull { it.name.equals(name, true) }?.raw?.let(Entities::decode)

        /** Closes what is open down to the element at [index] of the open ones, that one too. */
        private fun closeFrom(index: Int) { while (open.size > index) out.append("</").append(open.removeAt(open.size - 1)).append('>') }

        /** The open element nearest the top that is one of [names], unless one of [walls] stands above it. */
        private fun nearest(names: Set<String>, walls: Set<String>): Int {
            for (i in open.indices.reversed()) { if (open[i] in names) return i; if (open[i] in walls) return -1 }
            return -1
        }

        /** The entry of the archive that [address] names, seen from the page. */
        private fun entry(address: String): String? {
            val plain = address.substringBefore('#').substringBefore('?').trim()
            if (plain.isEmpty() || plain.contains("://") || plain.startsWith("//")) return null
            val decoded = runCatching { URLDecoder.decode(plain.replace("+", "%2B"), "UTF-8") }.getOrDefault(plain)
            val parts = ArrayList<String>()
            (if (decoded.startsWith("/")) decoded else (if (read.base.isEmpty()) "" else read.base + "/") + decoded).split('/').forEach { when (it) { "", "." -> Unit; ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.size - 1); else -> parts.add(it) } }
            val path = parts.joinToString("/")
            return read.entries.keys.firstOrNull { it == path } ?: read.entries.keys.firstOrNull { it.equals(path, ignoreCase = true) }
        }

        /** The address a picture of the page gets in the book; null where the book cannot hold it. */
        private fun picture(address: String): String? {
            if (address.trimStart().startsWith("data:", ignoreCase = true)) return address.trim()
            val name = entry(address) ?: return null
            if (!PlainEpub.type(name).startsWith("image/")) return null
            return placed.getOrPut(name) { "images/img%04d.%s".format(files.size + 1, name.substringAfterLast('.').lowercase()).also { files[it] = read.entries.getValue(name) } }
        }

        private fun tag(t: Token, name: String, extra: String = "") {
            out.append('<').append(name)
            val seen = HashSet<String>()
            // An anchor of the old kind, <a name="…">, is where links lead to: it is written as an id, which is what a book knows.
            val anchor = name == "a" && t.attrs.none { it.name.equals("id", true) }
            t.attrs.forEach { a ->
                var key = a.name.lowercase()
                if (anchor && key == "name" && a.raw != null && Entities.decode(a.raw).let { it.isNotEmpty() && it.none(Char::isWhitespace) && it !in ids }) key = "id"
                val kept = key == "xml:lang" || (ATTRIBUTE.matches(key) && !key.startsWith("on") && !key.startsWith("xmlns"))
                if (!kept || !seen.add(key)) return@forEach
                var text = a.raw ?: key
                if (key == "src" && name == "img") text = picture(Entities.decode(text)) ?: return@forEach
                if ((key == "href" || key == "src") && Entities.decode(text).trim().startsWith("javascript:", ignoreCase = true)) return@forEach
                if (key == "id") ids.add(Entities.decode(text))
                out.append(' ').append(key).append("=\"").append(attribute(text)).append('"')
            }
            out.append(extra).append(if (name in VOID || t.empty) "/>" else ">")
        }

        /** Where the element that opens at [i] closes: the token of its end tag, or the last token. */
        private fun end(i: Int): Int {
            val name = tokens[i].name
            var depth = 0
            for (k in i + 1 until tokens.size) {
                val t = tokens[k]
                if (t.name != name) continue
                if (t.kind == Kind.OPEN && !t.empty) depth++
                else if (t.kind == Kind.CLOSE) { if (depth == 0) return k; depth-- }
            }
            return tokens.size - 1
        }

        private fun words(from: Int, to: Int): String = buildString { for (k in from until to) if (tokens[k].kind == Kind.TEXT) append(Entities.decode(source(tokens[k]))) }.replace(Regex("\\s+"), " ").trim()

        fun run() {
            var i = 0
            var head = false
            while (i < tokens.size) {
                val t = tokens[i]
                when (t.kind) {
                    Kind.TEXT -> if (!head) out.append(PlainEpub.escape(Entities.decode(source(t))))
                    Kind.CDATA -> if (!head) out.append(PlainEpub.escape(source(t).removePrefix("<![CDATA[").removeSuffix("]]>")))
                    Kind.CLOSE -> when (t.name) {
                        "head" -> head = false
                        else -> if (!head && t.name !in BARE && t.name !in VOID) { val at = open.lastIndexOf(t.name); if (at >= 0) closeFrom(at) }
                    }
                    Kind.OPEN -> {
                        val name = t.name
                        when {
                            name == "head" -> head = true
                            name == "body" -> { head = false; if (language.isEmpty()) language = value(t, "lang") ?: value(t, "xml:lang") ?: "" }
                            name == "html" -> language = value(t, "lang") ?: value(t, "xml:lang") ?: language
                            name == "title" && !t.empty -> { val e = end(i); if (title.isEmpty()) title = words(i + 1, e); i = e }
                            name == "meta" -> if (value(t, "name").equals("author", true)) author = value(t, "content").orEmpty().trim()
                            name == "style" && !t.empty -> { val e = end(i); for (k in i + 1 until e) css.append(source(tokens[k]).replace("<!--", "").replace("-->", "")).append('\n'); i = e }
                            name == "link" -> if (value(t, "rel").orEmpty().contains("stylesheet", true)) value(t, "href")?.let(::entry)?.takeIf { it.endsWith(".css", true) }?.let { css.append(String(read.entries.getValue(it), Charsets.UTF_8)).append('\n') }
                            name in GONE -> if (!t.empty) i = end(i)
                            head || name in BARE || !NAME.matches(name) -> Unit
                            name == "img" -> if (t.attrs.any { it.name.equals("src", true) && it.raw != null && picture(Entities.decode(it.raw)) != null }) tag(t, name)
                            else -> {
                                // What HTML closes without a word.
                                if (name in BLOCK) nearest(setOf("p"), setOf("table", "td", "th", "caption", "li", "dd", "dt", "blockquote", "div", "section", "article")).let { if (it >= 0) closeFrom(it) }
                                when (name) {
                                    "li" -> nearest(setOf("li"), setOf("ul", "ol", "table")).let { if (it >= 0) closeFrom(it) }
                                    "dt", "dd" -> nearest(setOf("dt", "dd"), setOf("dl", "table")).let { if (it >= 0) closeFrom(it) }
                                    "tr" -> nearest(setOf("tr"), setOf("table")).let { if (it >= 0) closeFrom(it) }
                                    "td", "th" -> nearest(setOf("td", "th"), setOf("tr", "table")).let { if (it >= 0) closeFrom(it) }
                                    "thead", "tbody", "tfoot" -> nearest(setOf("thead", "tbody", "tfoot"), setOf("table")).let { if (it >= 0) closeFrom(it) }
                                    "p" -> Unit
                                }
                                var extra = ""
                                if (name == "h1" || name == "h2" || name == "h3") {
                                    val label = if (t.empty) "" else words(i + 1, end(i))
                                    if (label.isNotEmpty()) {
                                        val id = value(t, "id")?.takeIf { it.isNotBlank() && it.none(Char::isWhitespace) } ?: ("skh" + (contents.size + 1)).also { extra = " id=\"$it\"" }
                                        contents.add(label to PlainEpub.escape(id))
                                    }
                                }
                                tag(t, name, extra)
                                if (name !in VOID && !t.empty) open.add(name)
                            }
                        }
                    }
                    else -> Unit
                }
                i++
            }
            closeFrom(0)
        }
    }

    private fun opfValue(opf: String?, name: String): List<String> =
        if (opf == null) emptyList() else Regex("<dc:$name\\b[^>]*>([^<]*)</dc:$name>").findAll(opf).map { Entities.decode(it.groupValues[1]).trim() }.filter { it.isNotEmpty() }.toList()

    fun convert(source: File, zipped: Boolean, target: File) {
        val read = read(source, zipped)
        val work = Work(read)
        work.run()
        if (work.out.isBlank()) throw IOException("the page holds no text")
        val book = PlainEpub(opfValue(read.opf, "title").firstOrNull() ?: work.title.ifEmpty { source.name.substringBeforeLast('.') }, opfValue(read.opf, "language").firstOrNull() ?: work.language)
        book.authors = opfValue(read.opf, "creator").ifEmpty { listOf(work.author).filter { it.isNotEmpty() } }
        book.css = work.css.toString()
        book.files.putAll(work.files)
        // A zipped page brings its cover as a file of that name.
        read.entries.keys.firstOrNull { it.substringBeforeLast('.').equals("cover", true) && PlainEpub.type(it).startsWith("image/") }?.let { name ->
            val path = "images/cover." + name.substringAfterLast('.').lowercase()
            book.files[path] = read.entries.getValue(name)
            book.cover = path
        }
        book.contents.addAll(work.contents)
        book.write(target, work.out.append('\n').toString())
    }

    /** What the page says of itself — its title, its author, its language; null where it cannot be read. */
    fun meta(source: File, zipped: Boolean): BookMeta? = runCatching {
        val read = read(source, zipped)
        val work = Work(read)
        work.run()
        BookMeta(
            title = opfValue(read.opf, "title").firstOrNull() ?: work.title,
            authors = opfValue(read.opf, "creator").ifEmpty { listOf(work.author).filter { it.isNotEmpty() } },
            language = LanguageCodes.iso3(opfValue(read.opf, "language").firstOrNull() ?: work.language),
            tags = opfValue(read.opf, "subject"), publisher = opfValue(read.opf, "publisher").firstOrNull().orEmpty(),
        )
    }.getOrNull()
}
