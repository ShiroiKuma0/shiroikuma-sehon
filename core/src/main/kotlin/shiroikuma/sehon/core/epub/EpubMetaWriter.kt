package shiroikuma.sehon.core.epub

import java.io.File
import java.time.ZonedDateTime
import shiroikuma.sehon.core.drm.DrmDetector
import shiroikuma.sehon.core.meta.BookMeta
import shiroikuma.sehon.core.xhtml.Kind

/**
 * Writes new metadata into an EPUB and changes nothing else: every other file of the book comes
 * out byte for byte as it was, so that a place kept in a reader stays where it is. For a book
 * that is in the library already.
 */
object EpubMetaWriter {
    /**
     * Writes the book in [source] with [meta] to [target]. [cover] is a new cover as a JPEG; it
     * takes the place of the book's own where that is a JPEG, and is added beside it otherwise.
     */
    fun rewrite(source: File, target: File, meta: BookMeta, maker: String = OpfWriter.MAKER, now: ZonedDateTime = ZonedDateTime.now(), cover: ByteArray? = null) {
        EpubBook(source).use { book ->
            DrmDetector.check(book)?.let { throw EpubProblem(it, "the book is locked") }
            val opf = book.opf
            var coverId: String? = null
            var extra: String? = null
            var replace: String? = null
            var add: String? = null
            if (cover != null) {
                val named = opf.tokens.indices.firstOrNull { opf.tokens[it].kind == Kind.OPEN && opf.tokens[it].name.substringAfter(':') == "meta" && opf.attr(it, "name") == "cover" }?.let { opf.attr(it, "content") }
                val old = book.items.firstOrNull { "cover-image" in it.properties && it.image } ?: named?.let { c -> book.items.firstOrNull { it.id == c && it.image } }
                if (old != null && (old.mediaType == "image/jpeg" || old.mediaType == "image/jpg")) { replace = old.path; coverId = old.id }
                else {
                    val dir = old?.let { Paths.dir(it.path) } ?: book.opfDir
                    var path = (if (dir.isEmpty()) "" else "$dir/") + "sk-cover.jpg"
                    var n = 2
                    while (book.entry(path) != null) { path = (if (dir.isEmpty()) "" else "$dir/") + "sk-cover-$n.jpg"; n++ }
                    var id = "sk-cover"
                    while (book.items.any { it.id == id }) id += "-new"
                    val three = book.version.startsWith("3")
                    // The old picture is the cover no longer.
                    if (old != null && three) opf.tokens.indices.firstOrNull { opf.tokens[it].kind == Kind.OPEN && opf.attr(it, "id") == old.id && opf.tokens[it].name.substringAfter(':') == "item" }?.let { i ->
                        val left = old.properties - "cover-image"
                        if (left.isEmpty()) opf.tag(i).remove("properties") else opf.tag(i)["properties"] = left.joinToString(" ")
                    }
                    extra = "<item id=\"$id\" href=\"${OpfWriter.xml(Paths.relative(book.opfDir, path))}\" media-type=\"image/jpeg\"" + (if (three) " properties=\"cover-image\"" else "") + "/>"
                    coverId = id
                    add = path
                }
            }
            val written = OpfWriter.withMetadata(opf, meta, maker, now, coverId, extra)
            EpubWriter(target).use { w ->
                book.names.forEach { name ->
                    when (name) {
                        "mimetype" -> Unit
                        book.opfPath -> w.put(name, written)
                        replace -> w.put(name, cover!!)
                        else -> book.bytes(name)?.let { w.put(name, it) }
                    }
                }
                if (add != null) w.put(add, cover!!)
            }
        }
    }
}
