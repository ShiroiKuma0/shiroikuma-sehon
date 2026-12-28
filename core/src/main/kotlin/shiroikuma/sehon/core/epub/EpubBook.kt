package shiroikuma.sehon.core.epub

import java.io.Closeable
import java.io.File
import java.nio.charset.Charset
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import shiroikuma.sehon.core.xhtml.Doc
import shiroikuma.sehon.core.xhtml.Entities
import shiroikuma.sehon.core.xhtml.Kind

/** Why an EPUB is not worked on. */
enum class EpubTrouble { NOT_AN_EPUB, DRM_ADOBE, DRM_LCP, DRM_APPLE, DRM_OTHER, DRM_LIT, DRM_KINDLE, PASSWORD }

class EpubProblem(val trouble: EpubTrouble, message: String) : Exception(message)

/** A file of the book as its package names it: [path] is its place in the archive, [attrs] everything the package says of it. */
class Item(val id: String, val href: String, val path: String, val mediaType: String, val attrs: Map<String, String>) {
    val properties: Set<String> get() = attrs["properties"].orEmpty().split(Regex("\\s+")).filter { it.isNotEmpty() }.toSet()
    val xhtml: Boolean get() = mediaType == "application/xhtml+xml" || mediaType == "text/html" || mediaType == "text/x-oeb1-document" || Regex("(?i)\\.x?html?$").containsMatchIn(path)
    val css: Boolean get() = mediaType == "text/css" || path.endsWith(".css", ignoreCase = true)
    val font: Boolean get() = mediaType.startsWith("font/") || "font" in mediaType || "opentype" in mediaType || "truetype" in mediaType || Regex("(?i)\\.(ttf|otf|woff2?|ttc)$").containsMatchIn(path)
    val image: Boolean get() = mediaType.startsWith("image/")
}

/** An entry of the table of contents: where it leads — a file of the book, and a place in it — and what stands under it. */
class TocEntry(val title: String, val path: String?, val fragment: String?, val children: MutableList<TocEntry> = ArrayList()) {
    fun all(): Sequence<TocEntry> = sequenceOf(this) + children.asSequence().flatMap { it.all() }
}

/** A place of the book with a role: the cover, the contents, where the text begins. */
class Landmark(val type: String, val title: String, val path: String, val fragment: String?)

/** Paths inside an archive, and the links between its files. */
object Paths {
    fun dir(path: String): String = path.substringBeforeLast('/', "")

    fun decode(s: String): String = if ('%' !in s) s else runCatching {
        val out = java.io.ByteArrayOutputStream()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '%' && i + 2 < s.length + 0 && s.substring(i + 1, minOf(s.length, i + 3)).let { it.length == 2 && it.all { h -> h.isDigit() || h.lowercaseChar() in 'a'..'f' } }) { out.write(s.substring(i + 1, i + 3).toInt(16)); i += 3 }
            else { out.write(c.toString().toByteArray()); i++ }
        }
        out.toString("UTF-8")
    }.getOrDefault(s)

    fun encode(s: String): String = buildString {
        s.forEach { c ->
            when {
                c.isLetterOrDigit() || c in "-._~/!$&'()*+,;=:@" -> append(c)
                else -> c.toString().toByteArray().forEach { b -> append('%').append("%02X".format(b.toInt() and 0xFF)) }
            }
        }
    }

    /** The path a link [href] written in a file of the directory [dir] leads to; null for a link out of the book. [href] carries no fragment. */
    fun resolve(dir: String, href: String): String? {
        if (href.isEmpty()) return null
        if (Regex("^[A-Za-z][A-Za-z0-9+.-]*:").containsMatchIn(href) || href.startsWith("//")) return null
        val parts = ArrayList<String>()
        if (!href.startsWith("/")) dir.split('/').filterTo(parts) { it.isNotEmpty() }
        decode(href.substringBefore('?')).split('/').forEach { p ->
            when (p) { "", "." -> Unit; ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.size - 1); else -> parts.add(p) }
        }
        return parts.joinToString("/")
    }

    /** The link that leads from a file of the directory [dir] to [path]. */
    fun relative(dir: String, path: String): String {
        val from = dir.split('/').filter { it.isNotEmpty() }
        val to = path.split('/').filter { it.isNotEmpty() }
        var same = 0
        while (same < from.size && same < to.size - 1 && from[same] == to[same]) same++
        return encode((List(from.size - same) { ".." } + to.drop(same)).joinToString("/"))
    }

    /** A link cut into what names the file and what names the place in it. Space around a link — a tab, a new line — is no part of it. */
    fun split(href: String): Pair<String, String?> = href.trim().let { h -> h.indexOf('#').let { if (it < 0) h to null else h.substring(0, it) to h.substring(it + 1) } }
}

/**
 * An EPUB opened for reading: its package file, the files the package names, the order they are
 * read in, and its table of contents. Nothing of the file is changed.
 */
class EpubBook(file: File) : Closeable {
    private val zip: ZipFile = try { ZipFile(file) } catch (e: Exception) { throw EpubProblem(EpubTrouble.NOT_AN_EPUB, "no archive: ${e.message}") }
    private val entries: Map<String, ZipEntry> = LinkedHashMap<String, ZipEntry>().apply { zip.entries().asSequence().filter { !it.isDirectory }.forEach { putIfAbsent(it.name, it) } }
    private val lower: Map<String, String> by lazy { entries.keys.associateBy { it.lowercase() } }

    /** The names of every file in the archive. */
    val names: Set<String> get() = entries.keys

    val opfPath: String
    val opfDir: String
    val opf: Doc
    val version: String
    val items: List<Item>
    /** The files in the order they are read, each with what the package says of its place. */
    val spine: List<Pair<Item, Map<String, String>>>
    val spineAttrs: Map<String, String>
    val guide: List<Landmark>
    val uniqueId: String
    val navItem: Item?
    val ncxItem: Item?
    val toc: List<TocEntry>
    val landmarks: List<Landmark>
    val pages: List<TocEntry>

    init {
        val container = bytes("META-INF/container.xml")?.let(::decode)
        val named = container?.let { Regex("full-path\\s*=\\s*[\"']([^\"']+)[\"']").find(it)?.groupValues?.get(1) }
        opfPath = named?.let(::entry) ?: entries.keys.firstOrNull { it.endsWith(".opf", ignoreCase = true) } ?: throw EpubProblem(EpubTrouble.NOT_AN_EPUB, "no package file")
        opfDir = Paths.dir(opfPath)
        opf = Doc(Entities.numeric(text(opfPath)!!) ?: text(opfPath)!!, xml = true)
        fun local(i: Int) = opf.tokens[i].name.substringAfter(':')
        fun attrs(i: Int): Map<String, String> = LinkedHashMap<String, String>().apply { opf.tokens[i].attrs.forEach { a -> put(a.name, shiroikuma.sehon.core.meta.Markup.plain(a.raw.orEmpty())) } }
        val opens = opf.tokens.indices.filter { opf.tokens[it].kind == Kind.OPEN }
        val pkg = opens.firstOrNull { local(it) == "package" }
        version = pkg?.let { opf.attr(it, "version") } ?: "2.0"
        items = opens.filter { local(it) == "item" }.mapNotNull { i ->
            val a = attrs(i)
            val href = a["href"] ?: return@mapNotNull null
            val path = Paths.resolve(opfDir, Paths.split(href).first) ?: return@mapNotNull null
            Item(a["id"].orEmpty(), href, entry(path) ?: path, a["media-type"].orEmpty().trim().lowercase(), a)
        }
        val byId = items.associateBy { it.id }
        spine = opens.filter { local(it) == "itemref" }.mapNotNull { i -> val a = attrs(i); byId[a["idref"]]?.let { it to a } }
        spineAttrs = opens.firstOrNull { local(it) == "spine" }?.let(::attrs).orEmpty()
        guide = opens.filter { local(it) == "reference" }.mapNotNull { i ->
            val a = attrs(i)
            val (p, f) = Paths.split(a["href"] ?: return@mapNotNull null)
            Landmark(a["type"].orEmpty(), a["title"].orEmpty(), Paths.resolve(opfDir, p)?.let { entry(it) ?: it } ?: return@mapNotNull null, f)
        }
        val uid = pkg?.let { opf.attr(it, "unique-identifier") }
        uniqueId = opens.filter { local(it) == "identifier" }.let { ids -> ids.firstOrNull { opf.attr(it, "id") == uid } ?: ids.firstOrNull() }?.let { text(opf, it) }.orEmpty()
        navItem = items.firstOrNull { "nav" in it.properties }
        ncxItem = byId[spineAttrs["toc"]] ?: items.firstOrNull { it.mediaType == "application/x-dtbncx+xml" || it.path.endsWith(".ncx", true) }

        var entriesOfToc: List<TocEntry> = emptyList()
        var marks: List<Landmark> = emptyList()
        var pageList: List<TocEntry> = emptyList()
        navItem?.let { item -> runCatching { text(item.path)?.let { Doc(Entities.numeric(it) ?: it) } }.getOrNull()?.let { nav ->
            val dir = Paths.dir(item.path)
            nav.tokens.indices.filter { nav.tokens[it].kind == Kind.OPEN && nav.tokens[it].name == "nav" }.forEach { n ->
                val types = (nav.attr(n, "epub:type") ?: nav.attr(n, "role").orEmpty()).lowercase().split(Regex("\\s+"))
                val list = children(nav, n).firstOrNull { nav.tokens[it].name == "ol" || nav.tokens[it].name == "ul" } ?: return@forEach
                when {
                    "toc" in types || "doc-toc" in types -> if (entriesOfToc.isEmpty()) entriesOfToc = navList(nav, list, dir)
                    "landmarks" in types -> marks = navList(nav, list, dir, typed = true).mapNotNull { e -> e.path?.let { Landmark(e.children.firstOrNull()?.title.orEmpty(), e.title, it, e.fragment) } }
                    "page-list" in types -> pageList = navList(nav, list, dir).filter { it.path != null }
                }
            }
        } }
        if (entriesOfToc.isEmpty() || pageList.isEmpty()) ncxItem?.let { item -> runCatching { text(item.path)?.let { Doc(Entities.numeric(it) ?: it, xml = true) } }.getOrNull()?.let { ncx ->
            val dir = Paths.dir(item.path)
            fun label(i: Int): String = descendants(ncx, i).firstOrNull { ncx.tokens[it].name.substringAfter(':') == "text" }?.let { text(ncx, it) }.orEmpty()
            fun target(i: Int): Pair<String?, String?> {
                val src = children(ncx, i).firstOrNull { ncx.tokens[it].name.substringAfter(':') == "content" }?.let { ncx.attr(it, "src") } ?: return null to null
                val (p, f) = Paths.split(src)
                return Paths.resolve(dir, p)?.let { entry(it) ?: it } to f
            }
            fun points(i: Int): MutableList<TocEntry> = children(ncx, i).filter { ncx.tokens[it].name.substringAfter(':') == "navpoint" }.map { p ->
                val (path, fragment) = target(p)
                TocEntry(label(children(ncx, p).firstOrNull { ncx.tokens[it].name.substringAfter(':') == "navlabel" } ?: p), path, fragment, points(p))
            }.toMutableList()
            val opensOfNcx = ncx.tokens.indices.filter { ncx.tokens[it].kind == Kind.OPEN }
            if (entriesOfToc.isEmpty()) opensOfNcx.firstOrNull { ncx.tokens[it].name.substringAfter(':') == "navmap" }?.let { entriesOfToc = points(it) }
            if (pageList.isEmpty()) pageList = opensOfNcx.filter { ncx.tokens[it].name.substringAfter(':') == "pagetarget" }.mapNotNull { p ->
                val (path, fragment) = target(p)
                path?.let { TocEntry(label(p), it, fragment) }
            }
        } }
        toc = entriesOfToc
        landmarks = marks
        pages = pageList
    }

    /** The list of a navigation element as entries; with [typed], an entry's first child carries the role of its link as its title. */
    private fun navList(nav: Doc, list: Int, dir: String, typed: Boolean = false): MutableList<TocEntry> = children(nav, list).filter { nav.tokens[it].name == "li" }.mapNotNull { li ->
        val kids = children(nav, li)
        val link = kids.firstOrNull { nav.tokens[it].name == "a" || nav.tokens[it].name == "span" } ?: return@mapNotNull null
        val href = nav.attr(link, "href")
        val (p, f) = if (href == null) null to null else Paths.split(href).let { (p, f) -> (if (p.isEmpty()) navItem?.path else Paths.resolve(dir, p)?.let { entry(it) ?: it }) to f }
        val under = kids.firstOrNull { nav.tokens[it].name == "ol" || nav.tokens[it].name == "ul" }?.let { navList(nav, it, dir, typed) } ?: ArrayList()
        if (typed) under.add(0, TocEntry(nav.attr(link, "epub:type").orEmpty(), null, null))
        TocEntry(text(nav, link), p, f, under)
    }.toMutableList()

    /** The name the archive has for [path]: as it is, with its escapes written out, or in other capitals. */
    fun entry(path: String): String? = when {
        path in entries -> path
        Paths.decode(path) in entries -> Paths.decode(path)
        else -> lower[path.lowercase()] ?: lower[Paths.decode(path).lowercase()]
    }

    fun bytes(path: String): ByteArray? = entry(path)?.let { name -> zip.getInputStream(entries.getValue(name)).use { it.readBytes() } }

    /** The picture the package names as the book's cover; null where it names none. */
    val coverItem: Item? by lazy {
        items.firstOrNull { "cover-image" in it.properties && it.image } ?: opf.tokens.indices
            .firstOrNull { opf.tokens[it].kind == Kind.OPEN && opf.tokens[it].name.substringAfter(':') == "meta" && opf.attr(it, "name") == "cover" }
            ?.let { opf.attr(it, "content") }?.let { id -> items.firstOrNull { it.id == id && it.image } }
    }

    fun size(path: String): Long = entry(path)?.let { entries.getValue(it).size } ?: -1L

    /** The file at [path] as text, in whatever encoding it says it is written. */
    fun text(path: String): String? = bytes(path)?.let(::decode)

    override fun close() = zip.close()

    companion object {
        private val DECLARED = Regex("encoding\\s*=\\s*[\"']([A-Za-z0-9._-]+)[\"']")

        /** [bytes] as text: by its byte order mark, by the encoding its first line names, or as UTF-8. */
        fun decode(bytes: ByteArray): String {
            fun at(i: Int) = if (i < bytes.size) bytes[i].toInt() and 0xFF else -1
            return when {
                at(0) == 0xEF && at(1) == 0xBB && at(2) == 0xBF -> String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
                at(0) == 0xFE && at(1) == 0xFF -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
                at(0) == 0xFF && at(1) == 0xFE -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
                else -> {
                    val head = String(bytes, 0, minOf(bytes.size, 200), Charsets.ISO_8859_1)
                    val charset = head.substringBefore("?>", "").let { DECLARED.find(it)?.groupValues?.get(1) }?.let { runCatching { Charset.forName(it) }.getOrNull() } ?: Charsets.UTF_8
                    String(bytes, charset)
                }
            }
        }

        /** The elements that stand directly in the element at [open]. */
        fun children(doc: Doc, open: Int): List<Int> {
            val out = ArrayList<Int>()
            var j = open + 1
            val to = doc.contentEnd(open)
            while (j < to) { if (doc.tokens[j].kind == Kind.OPEN) { out.add(j); j = maxOf(j + 1, doc.end[j]) } else j++ }
            return out
        }

        /** Every element inside the element at [open]. */
        fun descendants(doc: Doc, open: Int): List<Int> = (open + 1 until doc.contentEnd(open)).filter { doc.tokens[it].kind == Kind.OPEN }

        /** The text inside the element at [open], on one line. */
        fun text(doc: Doc, open: Int): String = buildString {
            for (j in open + 1 until doc.contentEnd(open)) {
                val t = doc.tokens[j]
                if (t.kind == Kind.TEXT) append(Entities.decode(doc.src.substring(t.start, t.end)))
                else if (t.kind == Kind.CDATA) append(doc.src.substring(t.start + 9, maxOf(t.start + 9, t.end - 3)))
            }
        }.replace(Regex("\\s+"), " ").trim()
    }
}
