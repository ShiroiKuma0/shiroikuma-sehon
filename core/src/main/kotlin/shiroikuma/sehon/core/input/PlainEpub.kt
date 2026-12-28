// SPDX-License-Identifier: GPL-3.0-or-later
package shiroikuma.sehon.core.input

import java.io.File
import java.util.UUID
import shiroikuma.sehon.core.epub.EpubWriter
import shiroikuma.sehon.core.xhtml.Entities

/**
 * A plain EPUB of one page of text, as the converters of text and HTML make it: the page, a
 * sheet, the pictures and the contents. It is no book to read yet — the normaliser cuts the
 * page into files and gives the book its form.
 */
internal class PlainEpub(private val title: String, private val language: String) {
    /** The contents: what an entry says, and the id on the page it leads to. */
    val contents = ArrayList<Pair<String, String>>()
    /** Pictures and other files, by their name in the book. */
    val files = LinkedHashMap<String, ByteArray>()
    var css = ""
    var authors: List<String> = emptyList()
    /** The cover, by its name among [files]; null for none. */
    var cover: String? = null

    fun write(target: File, body: String) {
        val lang = language.trim().ifEmpty { "und" }
        val name = escape(title.trim().ifEmpty { "Untitled" })
        EpubWriter(target).use { out ->
            out.put("META-INF/container.xml", EpubWriter.container("content.opf"))
            val page = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<html xmlns=\"http://www.w3.org/1999/xhtml\" xmlns:epub=\"http://www.idpf.org/2007/ops\" xml:lang=\"${escape(lang)}\">\n" +
                "<head><title>$name</title><link rel=\"stylesheet\" type=\"text/css\" href=\"plain.css\"/></head>\n<body>\n$body</body>\n</html>\n"
            out.put("index.xhtml", Entities.numeric(page) ?: page)
            out.put("plain.css", css)
            files.forEach { (path, bytes) -> out.put(path, bytes) }
            out.put("toc.ncx", buildString {
                append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<ncx xmlns=\"http://www.daisy.org/z3986/2005/ncx/\" version=\"2005-1\">\n<head><meta name=\"dtb:uid\" content=\"id\"/></head>\n<docTitle><text>$name</text></docTitle>\n<navMap>\n")
                val list = contents.filter { it.first.isNotBlank() }
                list.forEachIndexed { n, (label, id) -> append("<navPoint id=\"n${n + 1}\" playOrder=\"${n + 1}\"><navLabel><text>${escape(label)}</text></navLabel><content src=\"index.xhtml#$id\"/></navPoint>\n") }
                if (list.isEmpty()) append("<navPoint id=\"n1\" playOrder=\"1\"><navLabel><text>$name</text></navLabel><content src=\"index.xhtml\"/></navPoint>\n")
                append("</navMap>\n</ncx>\n")
            })
            out.put("content.opf", buildString {
                append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<package xmlns=\"http://www.idpf.org/2007/opf\" version=\"2.0\" unique-identifier=\"id\">\n<metadata xmlns:dc=\"http://purl.org/dc/elements/1.1/\" xmlns:opf=\"http://www.idpf.org/2007/opf\">\n")
                append("<dc:identifier id=\"id\">urn:uuid:${UUID.randomUUID()}</dc:identifier>\n<dc:title>$name</dc:title>\n<dc:language>${escape(lang)}</dc:language>\n")
                authors.forEach { append("<dc:creator opf:role=\"aut\">${escape(it)}</dc:creator>\n") }
                files.keys.indexOf(cover).let { if (it >= 0) append("<meta name=\"cover\" content=\"f${it + 1}\"/>\n") }
                append("</metadata>\n<manifest>\n<item id=\"ncx\" href=\"toc.ncx\" media-type=\"application/x-dtbncx+xml\"/>\n<item id=\"css\" href=\"plain.css\" media-type=\"text/css\"/>\n<item id=\"page\" href=\"index.xhtml\" media-type=\"application/xhtml+xml\"/>\n")
                files.keys.forEachIndexed { n, path -> append("<item id=\"f${n + 1}\" href=\"${escape(path)}\" media-type=\"${type(path)}\"/>\n") }
                append("</manifest>\n<spine toc=\"ncx\">\n<itemref idref=\"page\"/>\n</spine>\n</package>\n")
            })
        }
    }

    companion object {
        fun escape(text: String): String = buildString(text.length + 16) {
            for (c in text) when {
                c == '&' -> append("&amp;"); c == '<' -> append("&lt;"); c == '>' -> append("&gt;"); c == '"' -> append("&quot;")
                // What XML does not allow is left out: the signs below a space but for the tab and the ends of lines.
                c < ' ' && c != '\t' && c != '\n' && c != '\r' -> Unit
                c == '\uFFFE' || c == '\uFFFF' -> Unit
                else -> append(c)
            }
        }

        fun type(path: String): String = when (path.substringAfterLast('.').lowercase()) {
            "png" -> "image/png"; "gif" -> "image/gif"; "svg" -> "image/svg+xml"; "webp" -> "image/webp"; "jpg", "jpeg" -> "image/jpeg"
            "css" -> "text/css"; "ttf" -> "font/ttf"; "otf" -> "font/otf"; "woff" -> "font/woff"; "woff2" -> "font/woff2"
            else -> "application/octet-stream"
        }
    }
}
