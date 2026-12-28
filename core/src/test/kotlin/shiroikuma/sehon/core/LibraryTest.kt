package shiroikuma.sehon.core

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import shiroikuma.sehon.core.epub.ZipReader
import shiroikuma.sehon.core.input.BookKind
import shiroikuma.sehon.core.library.BookReader
import shiroikuma.sehon.core.library.Finding
import shiroikuma.sehon.core.library.Inner
import shiroikuma.sehon.core.library.LibraryBook
import shiroikuma.sehon.core.library.LibraryCheck
import shiroikuma.sehon.core.meta.BookMeta
import shiroikuma.sehon.core.meta.LanguageCodes

class LibraryTest {
    private val table = LanguageCodes.DEFAULTS
    private val name = "Quiet harbour, the (Ann Example & Bořek Vzorný) -- [06][607][007] (2024) history, essays.pdf"

    private fun book(inner: BookMeta?, state: Inner = Inner.READ, file: String = name) = LibraryBook.of(file, 10, 20, table).copy(inner = inner, state = state)

    @Test
    fun aNameAndAFileThatAgree() {
        val same = book(BookMeta(title = "The Quiet Harbour: Field Notes", authors = listOf("Example, Ann", "Vzorný, Bořek"), tags = listOf("History", "essays", "more")))
        assertEquals(emptySet<Finding>(), LibraryCheck.findings(same))
        // Several authors in one line are the same authors.
        assertEquals(emptySet<Finding>(), LibraryCheck.findings(book(BookMeta(title = "Quiet harbour", authors = listOf("Ann B. Example and Bořek Vzorný"), tags = listOf("history", "essays")))))
    }

    @Test
    fun whatIsWorthALook() {
        assertEquals(setOf(Finding.DIFFERS, Finding.TAGS), LibraryCheck.findings(book(BookMeta(title = "Microsoft Word - harbour.doc"))))
        assertEquals(setOf(Finding.DIFFERS), LibraryCheck.findings(book(BookMeta(title = "Quiet harbour, the", authors = listOf("Someone Else"), tags = listOf("history", "essays")))))
        assertEquals(setOf(Finding.TAGS), LibraryCheck.findings(book(BookMeta(title = "Quiet harbour, the", authors = listOf("Ann Example", "Bořek Vzorný"), tags = listOf("history")))))
        assertEquals(setOf(Finding.LOCKED), LibraryCheck.findings(book(null, Inner.PASSWORD)))
        assertEquals(setOf(Finding.UNREADABLE), LibraryCheck.findings(book(null, Inner.UNREADABLE)))
        assertEquals(setOf(Finding.LOOSE), LibraryCheck.findings(book(null, Inner.UNREAD, "Some_file_from_a_shop.epub")))
        assertEquals(emptySet<Finding>(), LibraryCheck.findings(book(null, Inner.UNREAD)))
        // A name read only in part differs before the file has been opened, and after.
        val second = name.replace("[007]", "[007],jpn")
        assertEquals("Quiet harbour, the", book(null, Inner.UNREAD, second).named!!.title)
        assertEquals(setOf(Finding.DIFFERS), LibraryCheck.findings(book(null, Inner.UNREAD, second)))
        assertEquals(setOf(Finding.DIFFERS), LibraryCheck.findings(book(BookMeta(title = "Quiet harbour, the", authors = listOf("Ann Example", "Bořek Vzorný"), tags = listOf("history", "essays")), file = second)))
        assertEquals(setOf(Finding.DIFFERS), LibraryCheck.findings(book(null, Inner.UNREAD, "(Ann Example) -- [06][607][007] (2019) history.epub")))
    }

    @Test
    fun anAuthorWrittenInTwoWays() {
        val books = listOf(
            book(null, Inner.UNREAD),
            book(null, Inner.UNREAD, "Other book (Ann B. Example) -- [06][607][007] (2020) history.epub"),
            book(null, Inner.UNREAD, "Third book (Example, Ann;) -- [06][607][007] (2021) history.epub"),
            book(null, Inner.UNREAD, "Fourth book (Cyril Jiný) -- [06][607][007] (2021) history.epub"),
        )
        val variants = LibraryCheck.variants(books)
        assertEquals(setOf("Ann Example", "Ann B. Example", "Example, Ann;"), variants)
        assertEquals(listOf(true, true, true, false), books.map { Finding.VARIANT in LibraryCheck.findings(it, variants) })
    }

    @Test
    fun theStoredLine() {
        val inner = BookMeta(title = "A\ttab\\slash", subtitle = "s", authors = listOf("Ann Example", "Bořek Vzorný"), tags = listOf("history", "静か"), language = "ces", year = 2024, date = "2024-05-17")
        val one = book(inner).copy(restricted = true)
        assertEquals(one, LibraryBook.decode(one.encode(), table))
        val two = book(null, Inner.PASSWORD)
        assertEquals(two, LibraryBook.decode(two.encode(), table))
        assertNull(LibraryBook.decode("broken", table))
        // A line with one field more — as an older build wrote it — is no line.
        assertNull(LibraryBook.decode(one.encode() + "\tx", table))
    }

    private fun epub(opfAt: String, stored: Boolean = false): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            if (stored) zip.setLevel(0)
            fun put(name: String, text: String) { zip.putNextEntry(ZipEntry(name)); zip.write(text.toByteArray()); zip.closeEntry() }
            put("mimetype", "application/epub+zip")
            put("META-INF/container.xml", "<container><rootfiles><rootfile full-path=\"$opfAt\" media-type=\"application/oebps-package+xml\"/></rootfiles></container>")
            put(opfAt, "<package><metadata xmlns:dc=\"http://purl.org/dc/elements/1.1/\"><dc:title>Tichý přístav</dc:title><dc:creator>Ann Example</dc:creator><dc:subject>history</dc:subject><dc:language>cs</dc:language><dc:date>2024-05-17</dc:date></metadata></package>")
            put("OEBPS/text.xhtml", "<html><body>" + "<p>Quiet harbour.</p>".repeat(4000) + "</body></html>")
        }
        return out.toByteArray()
    }

    @Test
    fun anEpubIsReadFromItsEnd() {
        listOf(epub("OEBPS/content.opf"), epub("content.opf", stored = true), ByteArray(300) { 'x'.code.toByte() } + epub("OEBPS/content.opf")).forEachIndexed { i, bytes ->
            val reading = BookReader.read(BookKind.EPUB, PdfBytes(bytes))
            // Bytes before the archive move every offset: such a file is not read, and says so.
            if (i == 2) { assertEquals(Inner.UNREADABLE, reading.state); return@forEachIndexed }
            assertEquals(Inner.READ, reading.state)
            assertEquals("Tichý přístav", reading.meta!!.title)
            assertEquals(listOf("Ann Example"), reading.meta!!.authors)
            assertEquals(listOf("history"), reading.meta!!.tags)
            assertEquals("ces", reading.meta!!.language)
            assertEquals(2024, reading.meta!!.year)
        }
        val zip = ZipReader(PdfBytes(epub("OEBPS/content.opf")))
        assertEquals(listOf("mimetype", "META-INF/container.xml", "OEBPS/content.opf", "OEBPS/text.xhtml"), zip.names.toList())
        assertEquals("application/epub+zip", zip.read("mimetype")!!.decodeToString())
        assertEquals(4000 * 21 + 26, zip.read("OEBPS/text.xhtml")!!.size)
        assertEquals(Inner.UNREADABLE, BookReader.read(BookKind.EPUB, PdfBytes("no archive at all".toByteArray())).state)
        assertEquals(Inner.OTHER, BookReader.read(BookKind.MOBI, PdfBytes(ByteArray(10))).state)
    }

    @Test
    fun aPdfIsReadForTheIndex() {
        fun pdf(name: String) = javaClass.getResourceAsStream("/pdf/restricted-$name.pdf")!!.readBytes()
        val restricted = BookReader.read(BookKind.PDF, PdfBytes(pdf("aes-128")))
        assertEquals(Inner.READ, restricted.state)
        assertTrue(restricted.restricted)
        assertEquals("Old harbour", restricted.meta!!.title)
        assertEquals(Inner.PASSWORD, BookReader.read(BookKind.PDF, PdfBytes(pdf("password"))).state)
        assertEquals(Inner.DRM, BookReader.read(BookKind.PDF, PdfBytes(PdfFixtures.locked())).state)
        assertEquals(Inner.UNREADABLE, BookReader.read(BookKind.PDF, PdfBytes("%PDF-1.4 and nothing".toByteArray())).state)
        val plain = BookReader.read(BookKind.PDF, PdfBytes(PdfFixtures.classic()))
        assertEquals(Inner.READ, plain.state)
        assertFalse(plain.restricted)
    }
}
