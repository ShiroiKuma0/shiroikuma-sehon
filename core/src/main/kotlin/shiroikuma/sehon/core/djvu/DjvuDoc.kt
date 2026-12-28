// SPDX-License-Identifier: GPL-3.0-or-later
package shiroikuma.sehon.core.djvu

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import shiroikuma.sehon.core.meta.BookMeta
import shiroikuma.sehon.core.meta.FileName
import shiroikuma.sehon.core.meta.Markup
import shiroikuma.sehon.core.pdf.PdfFile
import shiroikuma.sehon.core.pdf.PdfMeta
import shiroikuma.sehon.core.pdf.PdfSource
import shiroikuma.sehon.core.pdf.Xmp

enum class DjvuTrouble { NOT_DJVU, INDIRECT, DAMAGED }

class DjvuProblem(val trouble: DjvuTrouble, message: String) : IOException(message)

/**
 * A DjVu document as far as its metadata needs it: one page in a file, or many parts — pages,
 * what they share, thumbnails — bundled behind a directory. The metadata of the document
 * stands in the part of shared annotations, where "djvused" keeps it; for one page, in the
 * page's own. No picture of a page is opened, and none is changed: a part is copied as it lies.
 */
class DjvuDoc(private val source: PdfSource) {
    /** A part of a bundled document, as the directory names it. */
    class Part(val offset: Long, val size: Int, val flags: Int, val id: String, val name: String?, val title: String?) {
        val shared: Boolean get() = flags and TYPE == SHARED_ANNO
        val page: Boolean get() = flags and TYPE == PAGE
    }

    class Chunk(val id: String, val start: Long, val length: Int)

    /** True for many parts behind a directory; false for one page. */
    val bundle: Boolean
    val parts: List<Part>
    /** Where the directory's chunk ends, and where the first part begins: what lies between — the bookmarks — is kept. */
    private val dirEnd: Long
    private val firstPart: Long

    init {
        val head = source.read(0, 16)
        if (head.size < 16 || text(head, 0, 8) != "AT&TFORM") throw DjvuProblem(DjvuTrouble.NOT_DJVU, "no DjVu document")
        when (text(head, 12, 4)) {
            "DJVU" -> { bundle = false; parts = emptyList(); dirEnd = 0; firstPart = 0 }
            "DJVM" -> {
                bundle = true
                val dirm = source.read(16, 8)
                if (dirm.size < 8 || text(dirm, 0, 4) != "DIRM") throw DjvuProblem(DjvuTrouble.DAMAGED, "the document has no directory")
                val length = int(dirm, 4)
                if (length < 3 || length > 64 * 1024 * 1024) throw DjvuProblem(DjvuTrouble.DAMAGED, "the directory cannot be read")
                val d = source.read(24, length)
                if (d.size < length) throw DjvuProblem(DjvuTrouble.DAMAGED, "the directory is cut off")
                val version = d[0].toInt() and 0x7f
                if (d[0].toInt() and 0x80 == 0) throw DjvuProblem(DjvuTrouble.INDIRECT, "the document's pages are files of their own")
                if (version > 1) throw DjvuProblem(DjvuTrouble.DAMAGED, "a directory of a newer kind")
                val count = ((d[1].toInt() and 0xff) shl 8) or (d[2].toInt() and 0xff)
                var at = 3
                val offsets = LongArray(count)
                val sizes = IntArray(count)
                for (i in 0 until count) {
                    if (at + 4 > length) throw DjvuProblem(DjvuTrouble.DAMAGED, "the directory is cut off")
                    offsets[i] = int(d, at).toLong() and 0xffffffffL
                    at += 4
                    if (version == 0) { sizes[i] = int24(d, at); at += 3 }
                }
                val rest = try { Bzz.decode(d, at, length) } catch (e: Exception) { throw DjvuProblem(DjvuTrouble.DAMAGED, "the directory cannot be unpacked") }
                var p = 0
                if (version > 0) for (i in 0 until count) { if (p + 3 > rest.size) throw DjvuProblem(DjvuTrouble.DAMAGED, "the directory is cut off"); sizes[i] = int24(rest, p); p += 3 }
                if (p + count > rest.size) throw DjvuProblem(DjvuTrouble.DAMAGED, "the directory is cut off")
                val flags = IntArray(count) { rest[p + it].toInt() and 0xff }
                p += count
                // The first kind of directory said less: a page or not, a name, a title.
                if (version == 0) for (i in 0 until count) { val f = flags[i]; flags[i] = (if (f and 1 != 0) PAGE else INCLUDE) or (if (f and 2 != 0) HAS_NAME else 0) or (if (f and 4 != 0) HAS_TITLE else 0) }
                fun string(): String { val start = p; while (p < rest.size && rest[p].toInt() != 0) p++; return String(rest, start, p - start, Charsets.ISO_8859_1).also { p++ } }
                parts = List(count) { i ->
                    if (p >= rest.size) throw DjvuProblem(DjvuTrouble.DAMAGED, "the directory is cut off")
                    val id = string()
                    Part(offsets[i], sizes[i], flags[i], id, if (flags[i] and HAS_NAME != 0) string() else null, if (flags[i] and HAS_TITLE != 0) string() else null)
                }
                parts.forEach { if (it.offset < 24 + length || it.size < 12 || it.offset + it.size > source.length) throw DjvuProblem(DjvuTrouble.DAMAGED, "a part lies outside the file") }
                dirEnd = 24L + length + (length and 1)
                firstPart = parts.minOfOrNull { it.offset } ?: source.length
                if (firstPart < dirEnd) throw DjvuProblem(DjvuTrouble.DAMAGED, "a part lies in the directory")
            }
            else -> throw DjvuProblem(DjvuTrouble.NOT_DJVU, "no DjVu document")
        }
    }

    /** Whether every part is a form that ends where the directory says: asked of a document that was just written. */
    fun sound(): Boolean = parts.all { p ->
        val head = source.read(p.offset, 12)
        head.size == 12 && text(head, 0, 4) == "FORM" && (int(head, 4).toLong() and 0xffffffffL) + 8 == p.size.toLong()
    }

    /** The chunks of the form whose "FORM" stands at [offset], and its kind. */
    private fun chunks(offset: Long, size: Long): Pair<String, List<Chunk>> {
        val head = source.read(offset, 12)
        if (head.size < 12 || text(head, 0, 4) != "FORM") throw DjvuProblem(DjvuTrouble.DAMAGED, "a part is no form")
        val end = minOf(offset + 8 + (int(head, 4).toLong() and 0xffffffffL), offset + size)
        val list = ArrayList<Chunk>()
        var at = offset + 12
        while (at + 8 <= end) {
            val h = source.read(at, 8)
            if (h.size < 8) break
            val length = int(h, 4)
            if (length < 0 || at + 8 + length > end) throw DjvuProblem(DjvuTrouble.DAMAGED, "a chunk runs past its form")
            list.add(Chunk(text(h, 0, 4), at + 8, length))
            at += 8 + length + (length and 1)
        }
        return text(head, 8, 4) to list
    }

    /** The annotations among [chunks], as one text. */
    private fun annotations(chunks: List<Chunk>): String = buildString {
        chunks.forEach { c ->
            if (c.id != "ANTa" && c.id != "ANTz") return@forEach
            val data = source.read(c.start, c.length)
            val plain = if (c.id == "ANTz") try { Bzz.decode(data) } catch (e: Exception) { throw DjvuProblem(DjvuTrouble.DAMAGED, "the annotations cannot be unpacked") } else data
            if (isNotEmpty()) append('\n')
            append(String(plain, Charsets.ISO_8859_1))
        }
    }

    /** Where the document's metadata stands: the shared annotations' part, the page of a document of one page; null where there is no such part yet. */
    private fun home(): Pair<Long, Long>? = if (!bundle) 4L to source.length - 4 else parts.firstOrNull { it.shared }?.let { it.offset to it.size.toLong() }

    /** What the document says of itself; an empty record where it says nothing. */
    fun meta(): BookMeta {
        var found = home()?.let { (offset, size) -> DjvuAnno.read(annotations(chunks(offset, size).second)) }
        // Metadata set on the first page alone stands for the document where the document has none.
        if (bundle && (found == null || (found.entries.isEmpty() && found.xmp == null))) {
            parts.firstOrNull { it.page }?.let { p -> runCatching { DjvuAnno.read(annotations(chunks(p.offset, p.size.toLong()).second)) }.getOrNull() }?.let { if (it.entries.isNotEmpty() || it.xmp != null) found = it }
        }
        val f = found ?: return BookMeta()
        fun key(vararg names: String): String = names.firstNotNullOfOrNull { n -> f.entries.firstOrNull { it.first == n }?.second?.trim()?.takeIf { it.isNotEmpty() } }.orEmpty()
        val base = f.xmp?.let { runCatching { PdfMeta.parseXmp(it) }.getOrNull() } ?: BookMeta()
        val year = base.year ?: Markup.year(key("year", "Year", "date", "CreationDate"))
        return base.copy(
            title = base.title.ifBlank { key("Title", "title", "booktitle") },
            authors = base.authors.ifEmpty { listOf(key("Author", "author")).filter { it.isNotEmpty() } },
            tags = base.tags.ifEmpty { key("Keywords", "keywords").split(',', ';').map { it.trim() }.filter { it.isNotEmpty() } },
            year = year, date = base.date.ifBlank { year?.toString().orEmpty() },
            publisher = base.publisher.ifBlank { key("Publisher", "publisher") },
        )
    }

    /** The annotations in [old] with [meta] as the book's metadata; with [tagsOnly] the tags alone are set. */
    private fun merged(old: String, meta: BookMeta, now: ZonedDateTime, tagsOnly: Boolean): String {
        val found = DjvuAnno.read(old)
        val entries = ArrayList(found.entries)
        // A key stands as the file has it — "Title" as in a PDF, or "title" as in a list of books — and once.
        fun set(upper: String, lower: String, value: String) {
            val at = entries.indexOfFirst { it.first == upper }.let { if (it >= 0) it else entries.indexOfFirst { e -> e.first == lower } }
            if (value.isEmpty()) { entries.removeAll { it.first == upper || it.first == lower }; return }
            if (at < 0) { entries.add(upper to value); return }
            entries[at] = entries[at].first to value
            for (i in entries.indices.reversed()) if (i != at && (entries[i].first == upper || entries[i].first == lower)) entries.removeAt(i)
        }
        if (!tagsOnly) {
            set("Title", "title", FileName.title(meta))
            set("Author", "author", meta.authors.map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" & "))
            // What a list of books keeps beside them follows, where the file has it.
            if (entries.any { it.first == "year" }) set("year", "year", meta.year?.toString().orEmpty())
            if (entries.any { it.first == "publisher" }) set("publisher", "publisher", meta.publisher.trim())
        }
        set("Keywords", "keywords", Xmp.tags(meta).joinToString(", "))
        val stamp = now.format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssxxx"))
        val xmp = (Xmp.merge(found.xmp?.toByteArray(Charsets.UTF_8), meta, stamp, tagsOnly) ?: Xmp.merge(null, meta, stamp, tagsOnly))?.toString(Charsets.UTF_8)
        return DjvuAnno.write(found, entries, xmp)
    }

    /** What is written in place of a part: bytes, or a stretch of the source. */
    private class Piece(val bytes: ByteArray?, val from: Long, val length: Long)

    /** The form at [offset] with its annotations replaced by [text], as pieces; the annotations stand where the first stood, or last. */
    private fun withAnnotations(offset: Long, size: Long, text: String): List<Piece> {
        val (kind, chunks) = chunks(offset, size)
        val packed = Bzz.encode(text.toByteArray(Charsets.ISO_8859_1))
        val body = ArrayList<Piece>()
        var length = 4L
        fun pad() { if (length and 1L != 0L) { body.add(Piece(byteArrayOf(0), 0, 1)); length++ } }
        fun head(id: String, n: Int) { pad(); body.add(Piece(id.toByteArray(Charsets.ISO_8859_1) + be(n), 0, 8)); length += 8 }
        var written = false
        fun mine() { if (written) return; written = true; head("ANTz", packed.size); body.add(Piece(packed, 0, packed.size.toLong())); length += packed.size }
        chunks.forEach { c ->
            if (c.id == "ANTa" || c.id == "ANTz") { mine(); return@forEach }
            head(c.id, c.length)
            body.add(Piece(null, c.start, c.length.toLong()))
            length += c.length
        }
        mine()
        return listOf(Piece("FORM".toByteArray(Charsets.ISO_8859_1) + be(length.toInt()) + kind.toByteArray(Charsets.ISO_8859_1), 0, 12)) + body
    }

    private fun put(out: OutputStream, pieces: List<Piece>) {
        val buffer = ByteArray(1 shl 16)
        pieces.forEach { p ->
            if (p.bytes != null) { out.write(p.bytes); return@forEach }
            var at = p.from
            val end = p.from + p.length
            while (at < end) {
                val got = source.read(at, minOf(buffer.size.toLong(), end - at).toInt())
                if (got.isEmpty()) throw DjvuProblem(DjvuTrouble.DAMAGED, "the file ends too early")
                out.write(got)
                at += got.size
            }
        }
    }

    /**
     * Writes the document to [out] with [meta] as its metadata; with [tagsOnly] the tags alone
     * are set. Every page, and every other part, is copied as it lies; the directory is written
     * anew, since the places of the parts change.
     */
    fun write(out: OutputStream, meta: BookMeta, now: ZonedDateTime, tagsOnly: Boolean = false) {
        if (!bundle) {
            val pieces = withAnnotations(4, source.length - 4, merged(annotations(chunks(4, source.length - 4).second), meta, now, tagsOnly))
            out.write("AT&T".toByteArray(Charsets.ISO_8859_1))
            put(out, pieces)
            return
        }
        val shared = parts.indexOfFirst { it.shared }
        val list = ArrayList<Pair<Part, List<Piece>>>()
        parts.forEach { list.add(it to listOf(Piece(null, it.offset, it.size.toLong()))) }
        if (shared >= 0) {
            val p = parts[shared]
            list[shared] = p to withAnnotations(p.offset, p.size.toLong(), merged(annotations(chunks(p.offset, p.size.toLong()).second), meta, now, tagsOnly))
        } else {
            // A part of its own for the document's annotations, behind the first part, as DjVuLibre places it.
            val packed = Bzz.encode(merged("", meta, now, tagsOnly).toByteArray(Charsets.ISO_8859_1))
            val form = "FORM".toByteArray(Charsets.ISO_8859_1) + be(12 + packed.size) + "DJVIANTz".toByteArray(Charsets.ISO_8859_1) + be(packed.size) + packed
            val taken = parts.flatMap { listOfNotNull(it.id, it.name) }.toSet()
            var id = "shared_anno.iff"
            var n = 0
            while (id in taken) id = "shared_anno_${++n}.iff"
            list.add(minOf(1, list.size), Part(0, form.size, SHARED_ANNO, id, null, null) to listOf(Piece(form, 0, form.size.toLong())))
        }
        val sizes = list.map { (_, pieces) -> pieces.sumOf { it.length } }
        val packed = ByteArrayOutputStream().apply {
            sizes.forEach { write(be(it.toInt()), 1, 3) }
            list.forEach { (p, _) -> write(p.flags) }
            list.forEach { (p, _) ->
                write(p.id.toByteArray(Charsets.ISO_8859_1)); write(0)
                if (p.name != null) { write(p.name.toByteArray(Charsets.ISO_8859_1)); write(0) }
                if (p.title != null) { write(p.title.toByteArray(Charsets.ISO_8859_1)); write(0) }
            }
        }.toByteArray().let(Bzz::encode)
        val dirLength = 3 + 4 * list.size + packed.size
        val between = firstPart - dirEnd
        var at = 24L + dirLength + (dirLength and 1) + between
        val offsets = LongArray(list.size)
        for (i in list.indices) { if (at and 1L != 0L) at++; offsets[i] = at; at += sizes[i] }
        if (at > 0xffffffffL) throw DjvuProblem(DjvuTrouble.DAMAGED, "the document is too large")
        out.write("AT&TFORM".toByteArray(Charsets.ISO_8859_1)); out.write(be((at - 12).toInt())); out.write("DJVMDIRM".toByteArray(Charsets.ISO_8859_1)); out.write(be(dirLength))
        out.write(0x81); out.write(list.size shr 8); out.write(list.size and 0xff)
        offsets.forEach { out.write(be(it.toInt())) }
        out.write(packed)
        if (dirLength and 1 != 0) out.write(0)
        put(out, listOf(Piece(null, dirEnd, between)))
        var written = 24L + dirLength + (dirLength and 1) + between
        for (i in list.indices) {
            if (written and 1L != 0L) { out.write(0); written++ }
            put(out, list[i].second)
            written += sizes[i]
        }
    }

    companion object {
        const val INCLUDE = 0
        const val PAGE = 1
        const val SHARED_ANNO = 3
        const val TYPE = 0x3f
        const val HAS_NAME = 0x80
        const val HAS_TITLE = 0x40

        private fun text(b: ByteArray, at: Int, n: Int): String = String(b, at, n, Charsets.ISO_8859_1)
        private fun int(b: ByteArray, at: Int): Int = ((b[at].toInt() and 0xff) shl 24) or ((b[at + 1].toInt() and 0xff) shl 16) or ((b[at + 2].toInt() and 0xff) shl 8) or (b[at + 3].toInt() and 0xff)
        private fun int24(b: ByteArray, at: Int): Int = ((b[at].toInt() and 0xff) shl 16) or ((b[at + 1].toInt() and 0xff) shl 8) or (b[at + 2].toInt() and 0xff)
        private fun be(v: Int): ByteArray = byteArrayOf((v ushr 24).toByte(), (v ushr 16).toByte(), (v ushr 8).toByte(), v.toByte())

        /** What the DjVu document in [file] says of itself; null where it cannot be read. */
        fun read(file: File): BookMeta? = runCatching { PdfFile(file).use { DjvuDoc(it).meta() } }.getOrNull()

        /** Writes the document in [source] to [target] with [meta] as its metadata. */
        fun write(source: File, target: File, meta: BookMeta, now: ZonedDateTime, tagsOnly: Boolean = false) {
            PdfFile(source).use { s -> target.outputStream().buffered(1 shl 16).use { DjvuDoc(s).write(it, meta, now, tagsOnly) } }
        }
    }
}
