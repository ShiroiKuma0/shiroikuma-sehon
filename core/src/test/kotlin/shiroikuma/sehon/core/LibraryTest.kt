package shiroikuma.sehon.core

import shiroikuma.sehon.core.library.BookFix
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
import shiroikuma.sehon.core.library.ReaderNames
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
        // A line with one field more is no line.
        assertNull(LibraryBook.decode(one.encode() + "\tx", table))
        // The size of the largest page and the app's own mark go along …
        val three = book(inner).copy(largest = 612_345, made = true)
        assertEquals(three, LibraryBook.decode(three.encode(), table))
        // … and a line of an earlier build, which had neither, is still a line: the size is not known.
        val earlier = LibraryBook.decode(three.encode().split('\t').take(12).joinToString("\t"), table)!!
        assertEquals(-1L, earlier.largest)
        assertEquals(false, earlier.made)
        assertEquals(three.inner, earlier.inner)
        // A page over the limit is worth a look; one under it, or one not measured, is not.
        assertEquals(listOf(true, false, false), listOf(LibraryCheck.OVERSIZE + 1, LibraryCheck.OVERSIZE, -1L).map { Finding.OVERSIZED in LibraryCheck.findings(book(inner).copy(largest = it)) })
    }

    private fun epub(opfAt: String, stored: Boolean = false, sheet: Boolean = false): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            if (stored) zip.setLevel(0)
            fun put(name: String, text: String) { zip.putNextEntry(ZipEntry(name)); zip.write(text.toByteArray()); zip.closeEntry() }
            put("mimetype", "application/epub+zip")
            put("META-INF/container.xml", "<container><rootfiles><rootfile full-path=\"$opfAt\" media-type=\"application/oebps-package+xml\"/></rootfiles></container>")
            put(opfAt, "<package><metadata xmlns:dc=\"http://purl.org/dc/elements/1.1/\"><dc:title>Tichý přístav</dc:title><dc:creator>Ann Example</dc:creator><dc:subject>history</dc:subject><dc:language>cs</dc:language><dc:date>2024-05-17</dc:date></metadata></package>")
            put("OEBPS/text.xhtml", "<html><body>" + "<p>Quiet harbour.</p>".repeat(4000) + "</body></html>")
            put("OEBPS/short.html", "<html><body><p>Short.</p></body></html>")
            // Larger than any page, and no page: it does not count.
            put("OEBPS/picture.svg", "<svg>" + "<g/>".repeat(40000) + "</svg>")
            if (sheet) put("OEBPS/shiroikuma-sehon.css", "p { margin: 0 }")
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
            // The largest page, as the archive's list has it, and no mark of the app.
            assertEquals(4000L * 21 + 26, reading.largest)
            assertEquals(false, reading.made)
        }
        assertEquals(true, BookReader.read(BookKind.EPUB, PdfBytes(epub("OEBPS/content.opf", sheet = true))).made)
        val zip = ZipReader(PdfBytes(epub("OEBPS/content.opf")))
        assertEquals(listOf("mimetype", "META-INF/container.xml", "OEBPS/content.opf", "OEBPS/text.xhtml", "OEBPS/short.html", "OEBPS/picture.svg"), zip.names.toList())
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

    /** What a run over many books proposes: the year before the title and the author behind its last comma, for a name that says "Unknown". */
    @Test
    fun proposalsOfABulkFix() {
        fun book(name: String, inner: BookMeta?) = LibraryBook.of(name, 1, 1, LanguageCodes.DEFAULTS).copy(inner = inner, state = if (inner == null) Inner.OTHER else Inner.READ)
        // A stand-in name, and metadata that carries the year before the title.
        val standIn = book("Vzorná mluvnice, Bořek Vzorný (Unknown) -- [06][607][007] (1999) 小説.pdf", BookMeta(title = "2002 Vzorná mluvnice, Bořek Vzorný", authors = listOf("Unknown")))
        assertTrue(Finding.NOBODY in LibraryCheck.findings(standIn))
        val fixed = BookFix.propose(standIn)
        assertEquals("Vzorná mluvnice", fixed.title); assertEquals(listOf("Bořek Vzorný"), fixed.authors); assertEquals(2002, fixed.year); assertEquals(listOf("小説"), fixed.tags)
        assertEquals("Vzorná mluvnice (Bořek Vzorný) -- [06][607][007] (2002) 小説.pdf", BookFix.name(standIn.name, fixed))
        assertTrue(BookFix.differs(standIn.inner, fixed))
        // Several commas: the name is behind the last one. No file read: the name alone gives it.
        val volumes = book("A study of patterns, volume 2, The range of forms, Ann Joseph Example (Unknown) -- [06][607][007] (1999) 小説.djvu", null)
        val split = BookFix.propose(volumes)
        assertEquals(listOf("Ann Joseph Example"), split.authors); assertEquals("A study of patterns, volume 2, The range of forms", split.title); assertEquals(1999, split.year)
        assertEquals("Study of patterns, volume 2, The range of forms, a (Ann Joseph Example) -- [06][607][007] (1999) 小説.djvu", BookFix.name(volumes.name, split))
        // What stands behind the comma is no name: nothing is taken for the author.
        for (title in listOf("Collected walks, a novel", "Walks, 1950", "Walks, Second Edition", "Walks, and other stories", "Walks, Plato")) assertNull(title, BookFix.person(title))
        assertEquals("Walks" to "Jan van der Vzor", BookFix.person("Walks, Jan van der Vzor"))
        // A name that begins with the year, and with a span of years; people in Chinese characters, two of them; a subtitle behind a colon.
        val yearInName = book("1933.Vzor bez vlastností, Vol. 2, Ann Example (Unknown) -- [06][607][007] (1999) 小説.pdf", BookMeta(title = "1933.Vzor bez vlastností, Vol. 2, Ann Example", authors = listOf("Unknown")))
        val one = BookFix.propose(yearInName)
        assertEquals("Vzor bez vlastností, Vol. 2", one.title); assertEquals(listOf("Ann Example"), one.authors); assertEquals(1933, one.year)
        val span = book("2010-2011 見本語まとめN1文法, 見本仁子 & 山川紀子 (Unknown) -- [06][607][227] (2012) 小説.pdf", BookMeta(title = "2010-2011 見本語まとめN1文法, 見本仁子 & 山川紀子", authors = listOf("Unknown")))
        val two = BookFix.propose(span)
        assertEquals("見本語まとめN1文法", two.title); assertEquals(listOf("見本仁子", "山川紀子"), two.authors); assertEquals(2012, two.year)
        assertEquals("見本語まとめN1文法 (見本仁子 & 山川紀子) -- [06][607][227] (2012) 小説.pdf", BookFix.name(span.name, two))
        // Of a span the last year; a date in front is no year and stays in the title.
        assertEquals(2011, BookFix.propose(book(span.name.replace("(2012)", "(1999)"), null)).year)
        val issue = BookFix.propose(book("2019-03 Vzorový věstník (Unknown) -- [06][607][007] (2019) 小説.pdf", null))
        assertEquals("2019-03 Vzorový věstník", issue.title); assertEquals(2019, issue.year)
        // Made from "Year Title, Author": one word, two Chinese characters, initials, "et al.", two names with a space between.
        fun made(title: String) = BookFix.propose(book("$title (Unknown) -- [06][607][007] (1999) 小説.pdf", BookMeta(title = "2005 $title", authors = listOf("Unknown"))))
        made("Rozprava, Vzoros").let { assertEquals("Rozprava", it.title); assertEquals(listOf("Vzoros"), it.authors); assertEquals(2005, it.year) }
        made("兄弟の話, 見本").let { assertEquals("兄弟の話", it.title); assertEquals(listOf("見本"), it.authors) }
        made("Using words, A. E. Example").let { assertEquals("Using words", it.title); assertEquals(listOf("A. E. Example"), it.authors) }
        made("Sources I, from early times, Ann de Example et al.").let { assertEquals("Sources I, from early times", it.title); assertEquals(listOf("Ann de Example"), it.authors) }
        made("見本初心集、見本寺友山 山川史校").let { assertEquals("見本初心集", it.title); assertEquals(listOf("見本寺友山", "山川史校"), it.authors) }
        // One word behind a comma is no author where nothing says the name was made that way, and never a word of a title.
        assertTrue(BookFix.nobody(BookFix.propose(book("Rozprava, Vzoros (Unknown) -- [06][607][007] (2004) 小説.pdf", null)).authors))
        assertTrue(BookFix.nobody(made("Brain, how it works").authors)); assertTrue(BookFix.nobody(made("Walks, Stories").authors)); assertTrue(BookFix.nobody(made("Walks, The").authors))
        // "Anonymous" is what a book says of itself; a stand-in is never written into a file.
        assertFalse(BookFix.nobody(listOf("Anonymous"))); assertTrue(BookFix.nobody(listOf("Unknown"))); assertTrue(BookFix.nobody(emptyList()))
        assertEquals(listOf("Ann Example"), BookFix.merged(BookMeta(title = "x", authors = listOf("Ann Example")), BookMeta(title = "Walks", authors = listOf("Unknown"))).authors)
        assertFalse(BookFix.differs(BookMeta(title = "Walks", authors = listOf("Ann Example")), BookMeta(title = "Walks", authors = listOf("Unknown"))))
        // What 白い熊 書籍閲覧 refuses, from the names alone.
        assertEquals(null, ReaderNames.doubt("a (Ann) -- [06 (2020) x.epub", "a (Ann) -- [06] (2020) x.epub"))
        assertEquals(ReaderNames.Doubt.KIND, ReaderNames.doubt("a.djvu", "b.djvu")); assertEquals(ReaderNames.Doubt.SIGN, ReaderNames.doubt("a #9.epub", "b #9.epub"))
        assertEquals(null, ReaderNames.doubt("a #9.epub", "a 9.epub")); assertEquals(ReaderNames.Doubt.SIGN, ReaderNames.doubt("a.pdf", "why?.pdf"))
        assertEquals(ReaderNames.Doubt.LONG, ReaderNames.doubt("a.pdf", "見".repeat(84) + ".pdf")); assertEquals(null, ReaderNames.doubt("a.pdf", "見".repeat(83) + ".pdf"))
        // The ways an author is written: the same words are one name and get one form; an initial more may be another person.
        val shelf = listOf(
            "A (Ann Example) -- [06][607][007] (2001) x.pdf", "B (Ann Example) -- [06][607][007] (2002) x.pdf", "C (Example, Ann) -- [06][607][007] (2003) x.pdf",
            "D (Ann B. Example) -- [06][607][007] (2004) x.pdf", "E (Bořek Vzorný) -- [06][607][007] (2005) x.pdf", "F (Borek Vzorny) -- [06][607][007] (2006) x.pdf",
            "G (VZORNÝ BOŘEK) -- [06][607][007] (2007) x.pdf", "H (Cyril Sample) -- [06][607][007] (2008) x.pdf",
        ).map { book(it, null) }
        val spellings = LibraryCheck.spellings(shelf)
        assertEquals(2, spellings.size)
        assertEquals(listOf("Ann Example" to 2, "Ann B. Example" to 1, "Example, Ann" to 1), spellings[0].forms)
        assertEquals(mapOf("Ann Example" to "Ann Example", "Example, Ann" to "Ann Example"), spellings[0].standard)
        assertEquals(setOf("Bořek Vzorný"), spellings[1].standard.values.toSet()); assertEquals(3, spellings[1].standard.size)
        val spelled = spellings.flatMap { it.standard.entries }.associate { it.key to it.value }
        assertEquals(listOf("Ann Example"), BookFix.propose(shelf[2], spelled = spelled).authors); assertEquals(listOf("Ann B. Example"), BookFix.propose(shelf[3], spelled = spelled).authors)
        assertEquals("C (Ann Example) -- [06][607][007] (2003) x.pdf", BookFix.name(shelf[2].name, BookFix.propose(shelf[2], spelled = spelled)))
        assertEquals(listOf("Bořek Vzorný"), BookFix.propose(shelf[6], spelled = spelled).authors)
        // From its build 1.0.62+024 on the reader takes DjVu, "#" and "?"; an older one, or none that is known, does not.
        val later = ReaderNames.TAKES_MORE.toLong()
        assertEquals(null, ReaderNames.doubt("a.djvu", "b.djvu", later)); assertEquals(null, ReaderNames.doubt("a.DJV", "b.DJV", later)); assertEquals(null, ReaderNames.doubt("a.epub", "b #9?.epub", later + 7))
        assertEquals(ReaderNames.Doubt.KIND, ReaderNames.doubt("a.djvu", "b.djvu", later - 1)); assertEquals(ReaderNames.Doubt.SIGN, ReaderNames.doubt("a.epub", "b #9.epub", later - 1))
        assertEquals(ReaderNames.Doubt.KIND, ReaderNames.doubt("a.chm", "b.chm", later)); assertEquals(ReaderNames.Doubt.LONG, ReaderNames.doubt("a.djvu", "見".repeat(84) + ".djvu", later))
        assertEquals(ReaderNames.Doubt.FORM, ReaderNames.doubt("a.pdf", "a.epub")); assertEquals(null, ReaderNames.doubt("a.fb2.zip", "b.fb2.zip"))
        val colon = BookFix.propose(book("2006 Walks: twelve ways, Ann Example (Unknown) -- [06][607][007] (1999) 小説.pdf", null))
        assertEquals("Walks", colon.title); assertEquals("twelve ways", colon.subtitle); assertEquals(listOf("Ann Example"), colon.authors); assertEquals(2006, colon.year)
        assertEquals("Walks" to listOf("Ann Example", "Bořek Vzorný"), BookFix.people("Walks, Ann Example, Bořek Vzorný"))
        for (name in listOf("見本仁子", "山川 紀子", "森見本", "宮川みゆき")) assertTrue(name, BookFix.isPerson(name))
        for (name in listOf("文法", "聴解・スクリプト", "スクリプト", "N1文法", "見本語のまとめ方と使い方")) assertFalse(name, BookFix.isPerson(name))
        // Nobody found: the proposal still names nobody, and the page then proposes nothing.
        assertTrue(BookFix.nobody(BookFix.propose(book("Walks (Unknown) -- [06][607][007] (1999) 小説.pdf", BookMeta(title = "Walks", authors = listOf("Unknown")))).authors))
        // A year the name has already; the metadata's title loses it.
        val dated = book("Tichý přístav (Ann Example) -- [06][607][007] (1987) 歴史.pdf", BookMeta(title = "1987 Tichý přístav", authors = listOf("Ann Example"), tags = listOf("歴史"), year = 1987))
        val plain = BookFix.propose(dated)
        assertEquals("Tichý přístav", plain.title); assertEquals(1987, plain.year)
        assertEquals(dated.name, BookFix.name(dated.name, plain)); assertTrue(BookFix.differs(dated.inner, plain))
        // A book in order: the same name, and nothing to write.
        val fine = book("Art of walking, the; Twelve short ways (Ann Example) -- [06][607][007] (2011) 歴史.epub", BookMeta(title = "The art of walking", subtitle = "Twelve short ways", authors = listOf("Ann Example"), tags = listOf("歴史", "more"), year = 2011))
        val same = BookFix.propose(fine)
        assertEquals(fine.name, BookFix.name(fine.name, same)); assertFalse(BookFix.differs(fine.inner, same)); assertFalse(Finding.NOBODY in LibraryCheck.findings(fine))
        // A name without a title takes the file's.
        val untitled = book("(Ann Example) -- [06][607][007] (2019) 歴史.epub", BookMeta(title = "1941", subtitle = "The year of walks", authors = listOf("Ann Example")))
        assertEquals("1941; The year of walks (Ann Example) -- [06][607][007] (2019) 歴史.epub", BookFix.name(untitled.name, BookFix.propose(untitled)))
        // What is written keeps the rest of what the file says; the fields go there and back.
        val written = BookFix.merged(BookMeta(title = "x", publisher = "Vzor & syn", description = "d", year = 1999, date = "1999-05-01", isbn = "9788000000008"), fixed)
        assertEquals("Vzor & syn", written.publisher); assertEquals("d", written.description); assertEquals("9788000000008", written.isbn); assertEquals("2002", written.date); assertEquals("Vzorná mluvnice", written.title)
        val edited = BookFix.of(BookFix.Fields("The art of walking; twelve short ways", "Ann Example & Bořek Vzorný", " 2011 ", "歴史, more, 歴史"), "eng")
        assertEquals("The art of walking", edited.title); assertEquals("twelve short ways", edited.subtitle); assertEquals(2, edited.authors.size); assertEquals(listOf("歴史", "more"), edited.tags)
        assertEquals("The art of walking; Twelve short ways", BookFix.fields(edited).title)
    }
}
