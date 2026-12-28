// SPDX-License-Identifier: GPL-3.0-or-later
package shiroikuma.sehon.core

import java.io.ByteArrayOutputStream
import java.io.File
import java.time.ZonedDateTime
import java.util.Random
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import shiroikuma.sehon.core.djvu.Bzz
import shiroikuma.sehon.core.djvu.DjvuAnno
import shiroikuma.sehon.core.djvu.DjvuDoc
import shiroikuma.sehon.core.meta.BookMeta
import shiroikuma.sehon.core.pdf.PdfFile

/** DjVu: the packing of its texts, its annotations, and a document's metadata written without a page being touched. All documents here are made up. */
class DjvuTest {
    private fun be(v: Int) = byteArrayOf((v ushr 24).toByte(), (v ushr 16).toByte(), (v ushr 8).toByte(), v.toByte())
    private fun chunk(id: String, data: ByteArray) = id.toByteArray(Charsets.ISO_8859_1) + be(data.size) + data + (if (data.size % 2 == 1) byteArrayOf(0) else byteArrayOf())
    /** A form of [chunks]; the padding behind its last chunk is no part of it. */
    private fun form(kind: String, vararg chunks: ByteArray): ByteArray {
        val body = kind.toByteArray(Charsets.ISO_8859_1) + chunks.fold(byteArrayOf()) { a, b -> a + b }
        val last = chunks.lastOrNull()
        val odd = last != null && (((last[4].toInt() and 0xff) shl 24) or ((last[5].toInt() and 0xff) shl 16) or ((last[6].toInt() and 0xff) shl 8) or (last[7].toInt() and 0xff)) % 2 == 1
        val length = if (odd) body.size - 1 else body.size
        return "FORM".toByteArray(Charsets.ISO_8859_1) + be(length) + body.copyOf(length)
    }
    private fun page(n: Int, vararg more: ByteArray) = form("DJVU", chunk("INFO", ByteArray(10) { (it + n).toByte() }), *more, chunk("Sjbz", ByteArray(5 + n) { (it * 7 + n).toByte() }))

    private fun bundle(parts: List<Triple<String, Int, ByteArray>>, nav: ByteArray?): ByteArray {
        val packed = ByteArrayOutputStream().apply {
            parts.forEach { write(be(it.third.size), 1, 3) }
            parts.forEach { write(it.second) }
            parts.forEach { write(it.first.toByteArray()); write(0) }
        }.toByteArray().let(Bzz::encode)
        val dirLength = 3 + 4 * parts.size + packed.size
        val navChunk = nav?.let { chunk("NAVM", it) } ?: byteArrayOf()
        var at = 24 + dirLength + (dirLength and 1) + navChunk.size
        val offsets = parts.map { p -> if (at % 2 == 1) at++; at.also { at += p.third.size } }
        val out = ByteArrayOutputStream()
        out.write("AT&TFORM".toByteArray()); out.write(be(at - 12)); out.write("DJVMDIRM".toByteArray()); out.write(be(dirLength))
        out.write(0x81); out.write(0); out.write(parts.size)
        offsets.forEach { out.write(be(it)) }
        out.write(packed)
        if (dirLength % 2 == 1) out.write(0)
        out.write(navChunk)
        parts.forEach { p -> if (out.size() % 2 == 1) out.write(0); out.write(p.third) }
        return out.toByteArray()
    }

    private fun <T> withFiles(bytes: ByteArray, block: (File, File, File) -> T): T {
        val a = File.createTempFile("sehon", ".djvu"); val b = File.createTempFile("sehon", ".djvu"); val c = File.createTempFile("sehon", ".djvu")
        try { a.writeBytes(bytes); return block(a, b, c) } finally { a.delete(); b.delete(); c.delete() }
    }

    private fun parts(file: File): List<Pair<String, ByteArray>> = PdfFile(file).use { s -> DjvuDoc(s).parts.map { it.id to s.read(it.offset, it.size) } }

    private val meta = BookMeta(title = "Kniha na zkoušku 題名", authors = listOf("Anna Vzorná", "見本 太郎"), tags = listOf("zkouška", "心理学"), language = "ces", year = 2001, date = "2001", publisher = "Vzor")

    @Test fun thePackingOfTexts() {
        val random = Random(7)
        val samples = listOf(
            ByteArray(0), byteArrayOf(65), ByteArray(300) { 97 }, ByteArray(4000) { (it % 3).toByte() },
            "(metadata\n\t(Title \"Kniha\")\n\t(Author \"Anna\"))\n".repeat(40).toByteArray(),
            ByteArray(130_000) { if (it % 5 == 0) random.nextInt(256).toByte() else (it % 91).toByte() },
            ByteArray(9000).also { random.nextBytes(it) },
        )
        samples.forEach { plain -> assertArrayEquals(plain, Bzz.decode(Bzz.encode(plain))) }
        // What repeats is packed small.
        assertTrue(Bzz.encode(samples[4]).size < samples[4].size / 8)
    }

    @Test fun theAnnotations() {
        val text = "(background #FFFFFF)\n(metadata (title \"A \\\"quoted\\\" \\\\ one\") (year \"1999\") (note \"K\\305\\231\"))\n(maparea \"http://example.org/(x)\" \"\" (rect 1 2 3 4) (xor))\n(xmp \"<x/>\")"
        val found = DjvuAnno.read(text)
        assertEquals(listOf("title" to "A \"quoted\" \\ one", "year" to "1999", "note" to "Kř"), found.entries)
        assertEquals("<x/>", found.xmp)
        val written = DjvuAnno.write(found, listOf("Title" to "Nová „kniha“\n題", "Keywords" to "a, b"), "<y a=\"1\"/>")
        // What is no metadata stands as it stood, the bracket in a string included; the text is in seven bits.
        assertTrue(written.contains("(background #FFFFFF)") && written.contains("(maparea \"http://example.org/(x)\" \"\" (rect 1 2 3 4) (xor))"))
        assertTrue(written.all { it.code < 0x7f })
        assertFalse(written.contains("1999"))
        val again = DjvuAnno.read(written)
        assertEquals(listOf("Title" to "Nová „kniha“\n題", "Keywords" to "a, b"), again.entries)
        assertEquals("<y a=\"1\"/>", again.xmp)
    }

    private fun same(a: BookMeta, b: BookMeta) {
        assertEquals(a.title, b.title); assertEquals(a.authors, b.authors); assertEquals(a.tags.toSet(), b.tags.toSet())
        assertEquals(a.language, b.language); assertEquals(a.year, b.year); assertEquals(a.publisher, b.publisher)
    }

    @Test fun aDocumentOfOnePage() = withFiles("AT&T".toByteArray() + page(1)) { source, first, second ->
        assertEquals(BookMeta(), DjvuDoc.read(source))
        DjvuDoc.write(source, first, meta, ZonedDateTime.now())
        same(meta, DjvuDoc.read(first)!!)
        // The page's own chunks are there to the byte, in their order, with the annotations behind them.
        val bytes = first.readBytes()
        val text = String(bytes, Charsets.ISO_8859_1)
        assertTrue(text.indexOf("INFO") in 1 until text.indexOf("Sjbz") && text.indexOf("Sjbz") < text.indexOf("ANTz"))
        assertTrue(text.contains(String(ByteArray(6) { (it * 7 + 1).toByte() }, Charsets.ISO_8859_1)))
        // The tags alone, over what is there.
        DjvuDoc.write(first, second, BookMeta(title = "Jiný", tags = listOf("jen štítek")), ZonedDateTime.now(), tagsOnly = true)
        val after = DjvuDoc.read(second)!!
        assertEquals(meta.title, after.title); assertEquals(meta.authors, after.authors); assertEquals(listOf("jen štítek"), after.tags)
        assertEquals(1, Regex("ANTz").findAll(String(second.readBytes(), Charsets.ISO_8859_1)).count())
    }

    @Test fun aBundledDocument() {
        val pages = listOf(Triple("p0001.djvu", 1, page(1)), Triple("dict.iff", 0, form("DJVI", chunk("Djbz", ByteArray(7) { 9 }))), Triple("p0002.djvu", 1, page(2, chunk("INCL", "dict.iff".toByteArray()))))
        withFiles(bundle(pages, ByteArray(13) { 5 })) { source, first, second ->
            assertEquals(BookMeta(), DjvuDoc.read(source))
            DjvuDoc.write(source, first, meta, ZonedDateTime.now())
            same(meta, DjvuDoc.read(first)!!)
            // One part more, behind the first, for the document's annotations; every other part to the byte, the bookmarks too.
            val before = parts(source)
            val after = parts(first)
            assertEquals(listOf("p0001.djvu", "shared_anno.iff", "dict.iff", "p0002.djvu"), after.map { it.first })
            before.forEach { (id, bytes) -> assertArrayEquals(id, bytes, after.first { it.first == id }.second) }
            assertTrue(PdfFile(first).use { DjvuDoc(it).sound() })
            assertTrue(String(first.readBytes(), Charsets.ISO_8859_1).contains("NAVM" + String(be(13), Charsets.ISO_8859_1) + String(ByteArray(13) { 5 }, Charsets.ISO_8859_1)))
            // Written again, the part is there: it alone changes.
            val next = meta.copy(title = "Druhé vydání", authors = listOf("Bořek Druhý"), year = 2010, date = "2010")
            DjvuDoc.write(first, second, next, ZonedDateTime.now())
            same(next, DjvuDoc.read(second)!!)
            val last = parts(second)
            assertEquals(after.map { it.first }, last.map { it.first })
            before.forEach { (id, bytes) -> assertArrayEquals(id, bytes, last.first { it.first == id }.second) }
        }
    }

    @Test fun metadataOfAnotherHand() {
        // A document whose shared annotations hold a list of books' keys and something that is no metadata.
        val anno = "(background #000000)\n(metadata\n\t(title \"Old\")\n\t(author \"Somebody\")\n\t(year \"1990\")\n\t(producer \"a scanner\"))\n"
        val pages = listOf(Triple("a.djvu", 1, page(1)), Triple("anno.iff", 3, form("DJVI", chunk("ANTz", Bzz.encode(anno.toByteArray())))))
        withFiles(bundle(pages, null)) { source, first, _ ->
            val had = DjvuDoc.read(source)!!
            assertEquals("Old", had.title); assertEquals(listOf("Somebody"), had.authors); assertEquals(1990, had.year)
            DjvuDoc.write(source, first, meta, ZonedDateTime.now())
            same(meta, DjvuDoc.read(first)!!)
            assertEquals(listOf("a.djvu", "anno.iff"), parts(first).map { it.first })
            val text = PdfFile(first).use { s -> val p = DjvuDoc(s).parts[1]; String(Bzz.decode(s.read(p.offset + 20, p.size - 20)), Charsets.ISO_8859_1) }
            // The keys stay as the file had them, each once; what the app does not set stays; what is no metadata stays.
            assertTrue(text.contains("(background #000000)") && text.contains("(producer \"a scanner\")") && text.contains("(year \"2001\")"))
            assertTrue(text.contains("(title \"") && !text.contains("(Title ") && !text.contains("Old") && !text.contains("1990"))
        }
        // A page that names its metadata itself, in a document without shared annotations: read as the document's.
        val own = listOf(Triple("a.djvu", 1, page(1, chunk("ANTa", "(metadata (Title \"On the page\"))".toByteArray()))))
        withFiles(bundle(own, null)) { source, _, _ -> assertEquals("On the page", DjvuDoc.read(source)!!.title) }
        // What is no DjVu, and a document whose pages are files of their own, are not opened.
        withFiles("%PDF-1.4".toByteArray() + ByteArray(40)) { source, _, _ -> assertEquals(null, DjvuDoc.read(source)) }
    }
}
