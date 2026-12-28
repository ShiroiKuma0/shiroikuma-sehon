package shiroikuma.sehon.core.epub

import shiroikuma.sehon.core.epub.OpfWriter.xml

/**
 * Writes the two tables of contents an EPUB carries for old and new readers alike: the
 * navigation document of version 3 and the NCX of version 2. Both say the same.
 */
object NavWriter {
    /** A link from the directory [dir] to the place [path] and [fragment] name. */
    private fun href(dir: String, path: String, fragment: String?): String = xml(Paths.relative(dir, path) + (fragment?.takeIf { it.isNotEmpty() }?.let { "#$it" } ?: ""))

    fun nav(dir: String, title: String, language: String, toc: List<TocEntry>, landmarks: List<Landmark>, pages: List<TocEntry>): String = buildString {
        val lang = language.ifEmpty { "en" }
        append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<!DOCTYPE html>\n<html xmlns=\"http://www.w3.org/1999/xhtml\" xmlns:epub=\"http://www.idpf.org/2007/ops\" lang=\"$lang\" xml:lang=\"$lang\">\n")
        append("<head>\n<meta charset=\"utf-8\"/>\n<title>${xml(title)}</title>\n</head>\n<body>\n<nav epub:type=\"toc\" id=\"toc\">\n<h1>${xml(title)}</h1>\n")
        fun list(entries: List<TocEntry>, depth: Int) {
            val pad = "  ".repeat(depth)
            append(pad).append("<ol>\n")
            entries.forEach { e ->
                val label = xml(e.title.ifBlank { "—" })
                append(pad).append("  <li>").append(if (e.path != null) "<a href=\"${href(dir, e.path, e.fragment)}\">$label</a>" else "<span>$label</span>")
                if (e.children.isNotEmpty()) { append('\n'); list(e.children, depth + 2); append(pad).append("  ") }
                append("</li>\n")
            }
            append(pad).append("</ol>\n")
        }
        list(toc, 0)
        append("</nav>\n")
        if (landmarks.isNotEmpty()) {
            append("<nav epub:type=\"landmarks\" id=\"landmarks\" hidden=\"hidden\">\n<ol>\n")
            landmarks.forEach { m -> append("  <li><a epub:type=\"${xml(m.type)}\" href=\"${href(dir, m.path, m.fragment)}\">${xml(m.title.ifBlank { m.type })}</a></li>\n") }
            append("</ol>\n</nav>\n")
        }
        if (pages.isNotEmpty()) {
            append("<nav epub:type=\"page-list\" id=\"page-list\" hidden=\"hidden\">\n<ol>\n")
            pages.forEach { p -> append("  <li><a href=\"${href(dir, p.path!!, p.fragment)}\">${xml(p.title)}</a></li>\n") }
            append("</ol>\n</nav>\n")
        }
        append("</body>\n</html>\n")
    }

    fun ncx(dir: String, title: String, language: String, uid: String, toc: List<TocEntry>, pages: List<TocEntry>): String = buildString {
        fun depth(entries: List<TocEntry>): Int = if (entries.isEmpty()) 0 else 1 + entries.maxOf { depth(it.children) }
        append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<ncx xmlns=\"http://www.daisy.org/z3986/2005/ncx/\" version=\"2005-1\"" + (if (language.isNotEmpty()) " xml:lang=\"$language\"" else "") + ">\n")
        append("<head>\n  <meta name=\"dtb:uid\" content=\"${xml(uid)}\"/>\n  <meta name=\"dtb:depth\" content=\"${maxOf(1, depth(toc))}\"/>\n")
        append("  <meta name=\"dtb:totalPageCount\" content=\"${pages.size}\"/>\n  <meta name=\"dtb:maxPageNumber\" content=\"${pages.size}\"/>\n</head>\n")
        append("<docTitle><text>${xml(title)}</text></docTitle>\n<navMap>\n")
        var order = 0
        // An entry that leads nowhere itself leads where the first one under it leads.
        fun target(e: TocEntry): TocEntry? = if (e.path != null) e else e.children.firstNotNullOfOrNull { target(it) }
        fun points(entries: List<TocEntry>, level: Int) {
            entries.forEach { e ->
                val to = target(e) ?: return@forEach
                order++
                val pad = "  ".repeat(level)
                append(pad).append("<navPoint id=\"np$order\" playOrder=\"$order\">\n").append(pad).append("  <navLabel><text>${xml(e.title.ifBlank { "—" })}</text></navLabel>\n")
                append(pad).append("  <content src=\"${href(dir, to.path!!, to.fragment)}\"/>\n")
                points(e.children, level + 1)
                append(pad).append("</navPoint>\n")
            }
        }
        points(toc, 1)
        append("</navMap>\n")
        if (pages.isNotEmpty()) {
            append("<pageList>\n")
            pages.forEachIndexed { n, p ->
                order++
                append("  <pageTarget id=\"pt${n + 1}\" type=\"normal\" value=\"${n + 1}\" playOrder=\"$order\"><navLabel><text>${xml(p.title)}</text></navLabel><content src=\"${href(dir, p.path!!, p.fragment)}\"/></pageTarget>\n")
            }
            append("</pageList>\n")
        }
        append("</ncx>\n")
    }
}
