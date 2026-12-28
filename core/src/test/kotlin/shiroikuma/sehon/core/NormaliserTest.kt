package shiroikuma.sehon.core

import java.io.File
import java.util.zip.ZipFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import shiroikuma.sehon.core.css.Colour
import shiroikuma.sehon.core.css.CssScanner
import shiroikuma.sehon.core.css.Declaration
import shiroikuma.sehon.core.css.DeclarationFilter
import shiroikuma.sehon.core.css.StyleSettings
import shiroikuma.sehon.core.css.Subject
import shiroikuma.sehon.core.css.Tally
import shiroikuma.sehon.core.epub.EpubBook
import shiroikuma.sehon.core.epub.EpubMetaWriter
import shiroikuma.sehon.core.epub.EpubProblem
import shiroikuma.sehon.core.epub.EpubTrouble
import shiroikuma.sehon.core.epub.EpubWriter
import shiroikuma.sehon.core.epub.NormaliseOptions
import shiroikuma.sehon.core.epub.Normaliser
import shiroikuma.sehon.core.epub.OpfMeta
import shiroikuma.sehon.core.meta.BookMeta
import shiroikuma.sehon.core.report.ChangeReport
import shiroikuma.sehon.core.xhtml.Capitals
import shiroikuma.sehon.core.xhtml.Doc
import shiroikuma.sehon.core.xhtml.Entities
import shiroikuma.sehon.core.xhtml.Kind
import shiroikuma.sehon.core.xhtml.Splitter

class NormaliserTest {
    @get:Rule val dir = TemporaryFolder()

    private val meta = BookMeta(
        title = "A new title", subtitle = "with more", authors = listOf("Ann Author", "Ben Writer"), tags = listOf("essay", "history"), language = "eng",
        year = 1999, publisher = "A press", series = "A series", seriesIndex = "2", isbn = "9780000000002", description = "What it is about.",
    )

    private fun entries(file: File): Map<String, String> = ZipFile(file).use { zip -> zip.entries().asSequence().associate { it.name to zip.getInputStream(it).use { s -> s.readBytes().decodeToString() } } }

    private fun made(large: Int = 150_000, o: NormaliseOptions = NormaliseOptions()): Triple<ChangeReport, Map<String, String>, File> {
        val source = EpubFixtures.book(dir.newFile("in-${System.nanoTime()}.epub"), large)
        val out = File(dir.root, "out-${System.nanoTime()}.epub")
        return Triple(Normaliser.run(source, out, meta, o), entries(out), out)
    }

    @Test fun theTextStaysAndNoLinkIsLost() {
        val (report, files) = made()
        assertTrue(report.textKept)
        assertEquals(report.textBefore, report.textAfter)
        assertEquals(0, report.brokenAfter)
        assertEquals("mimetype", files.keys.first())
        assertEquals("application/epub+zip", files["mimetype"])
    }

    @Test fun theBaseTextLosesItsDressAndTheRestKeepsIt() {
        val (report, files) = made()
        val css = files.getValue("OEBPS/style.css")
        val rules = CssScanner.parse(css).rules().associateBy { it.prelude.trim() }
        fun names(selector: String) = rules[selector]?.declarations.orEmpty().map { it.name }.toSet()
        // The base text: no font, no size, no colour, no ground, no margins, no line height, not justified.
        assertTrue(names("body").none { it in setOf("font-family", "font-size", "color", "background-color", "margin", "line-height") })
        assertTrue(names("p").none { it in setOf("font-family", "text-align", "text-indent", "margin") })
        assertFalse(css.contains("!important"))
        assertFalse(css.contains("justify"))
        assertFalse(css.contains("background"))
        // A heading keeps its font, and its size becomes a share of the base text's: 24pt over 12pt.
        assertTrue(rules.getValue("h1").declarations.any { it.name == "font-family" && it.value.contains("Display") })
        assertEquals("2em", rules.getValue("h1").declarations.first { it.name == "font-size" }.value)
        // A black that was meant as black goes; a red that was chosen stays, readable on black.
        assertTrue(names("h1").none { it == "color" })
        val red = Colour.parse(rules.getValue(".warn").declarations.first { it.name == "color" }.value)!!
        assertTrue(Colour.contrast(red) >= 4.5)
        // A box that lost its ground gets a frame, so that it is still a box.
        assertTrue(rules.getValue(".box").declarations.any { it.name == "border" })
        // The first letter keeps its font and its size and loses its float.
        assertTrue(names(".drop").containsAll(setOf("font-size", "font-family")))
        assertFalse("float" in names(".drop"))
        // The base text's font file goes with its rule; the other one stays.
        assertFalse(files.containsKey("OEBPS/fonts/body.ttf"))
        assertTrue(files.containsKey("OEBPS/fonts/display.ttf"))
        assertFalse(css.contains("Body Serif"))
        assertEquals(1, report.fontFiles)
        assertTrue(report.justified > 0 && report.backgrounds > 0 && report.important > 0 && report.lineHeights > 0)
    }

    @Test fun theAppsSheetStandsFirstAndIsWeak() {
        val (_, files) = made(o = NormaliseOptions(lineHeight = 1.0, gap = 0.5, indent = 1.5))
        val sheet = files.getValue("OEBPS/${Normaliser.SHEET}")
        assertTrue(sheet.contains("line-height: 1"))
        assertFalse(sheet.contains("!important"))
        assertFalse(sheet.contains("#"))
        val one = files.getValue("OEBPS/one.xhtml")
        assertTrue(one.indexOf(Normaliser.SHEET) in 0 until one.indexOf("style.css"))
        val opf = files.getValue("OEBPS/content.opf")
        assertTrue(opf.indexOf(Normaliser.SHEET) in 0 until opf.indexOf("style.css"))
    }

    @Test fun theMarkupIsMadePlain() {
        val (report, files) = made()
        val one = files.getValue("OEBPS/one.xhtml")
        assertTrue(one.contains("<!DOCTYPE html>"))
        assertFalse(one.contains("iso-8859-1"))
        assertFalse(one.contains("<font"))
        assertFalse(one.contains("bgcolor"))
        assertFalse(one.contains("&nbsp;"))
        assertTrue(one.contains("<a id=\"empty\"></a>"))
        assertTrue(one.contains("<hr/>"))
        assertTrue(one.contains("class=\"${Normaliser.PARAGRAPH}\""))
        assertTrue(report.paragraphs >= 1 && report.oldMarkup >= 1 && report.emptyTags >= 1 && report.inlineStyles >= 1)
        val two = files.getValue("OEBPS/two.xhtml")
        assertFalse(two.contains("&nbsp;"))
        assertTrue(two.contains("&#160;"))
    }

    @Test fun aLargeFileIsCutAtTheContentsAndBySize() {
        val limit = 20 * 1024
        val (report, files) = made(150_000, NormaliseOptions(limit = limit))
        val texts = files.filterKeys { it.endsWith(".xhtml") && !it.endsWith("nav.xhtml") }
        assertTrue(texts.size > 5)
        assertEquals(0, report.oversize)
        texts.forEach { (name, text) -> assertTrue("$name is ${text.toByteArray().size}", text.toByteArray().size <= limit) }
        assertEquals(2, report.filesBefore)
        assertEquals(texts.size, report.filesAfter)
        // Every section begins a file of its own, and the links follow.
        val nav = files.getValue("OEBPS/nav.xhtml")
        val starts = Regex("href=\"(two[^\"#]*)#s(\\d)\"").findAll(nav).map { it.groupValues[1] }.toList()
        assertEquals(3, starts.size)
        assertEquals(3, starts.distinct().size)
        starts.forEachIndexed { k, name -> assertTrue(files.getValue("OEBPS/$name").substringAfter("<body").trimStart().substringAfter('>').trimStart().startsWith("<h1 id=\"s${k + 1}\"")) }
        assertTrue(texts.values.any { it.contains("href=\"${starts[1]}#s2\"") || it.contains("href=\"#s2\"") })
        assertEquals(0, report.brokenAfter)
        assertTrue(report.textKept)
    }

    @Test fun aNoteAndItsCallAreMarked() {
        val (report, files) = made()
        val one = files.getValue("OEBPS/one.xhtml")
        assertEquals(1, report.notes)
        assertTrue(Regex("<a [^>]*epub:type=\"noteref\"[^>]*>").containsMatchIn(one))
        assertTrue(Regex("<p [^>]*epub:type=\"footnote\"[^>]*>").containsMatchIn(one))
        assertTrue(one.contains("xmlns:epub=\"http://www.idpf.org/2007/ops\""))
    }

    @Test fun thePackageIsOfVersionThreeWithBothContents() {
        val (report, files, out) = made()
        val opf = files.getValue("OEBPS/content.opf")
        assertTrue(opf.contains("version=\"3.0\""))
        assertTrue(opf.contains("properties=\"nav\""))
        assertTrue(opf.contains("properties=\"cover-image\""))
        assertTrue(opf.contains("Kept as it is"))
        assertTrue(opf.contains("urn:uuid:00000000-0000-4000-8000-000000000001"))
        assertFalse(opf.contains("An Old Title"))
        assertFalse(opf.contains("Somebody Else"))
        assertTrue(files.containsKey("OEBPS/toc.ncx") && files.containsKey("OEBPS/nav.xhtml"))
        assertEquals(4, report.tocEntries)
        EpubBook(out).use { book ->
            assertEquals("3.0", book.version)
            assertEquals(4, book.toc.sumOf { it.all().count() })
            book.items.forEach { assertNotNull(it.path, book.entry(it.path)) }
        }
        val read = OpfMeta.read(out)!!
        assertEquals("A new title; With more", read.title)
        assertEquals(meta.authors, read.authors)
        assertEquals(meta.tags, read.tags)
        assertEquals("eng", read.language)
        assertEquals(1999, read.year)
        assertEquals("A series", read.series)
        assertEquals("2", read.seriesIndex)
        assertEquals("9780000000002", read.isbn)
    }

    @Test fun everyFileOfThePackageIsXmlToAStrictReader() {
        val (_, files, _) = made()
        files.filterKeys { it.endsWith(".opf") || it.endsWith(".ncx") || it.endsWith(".xhtml") || it.endsWith(".xml") }.forEach { (name, text) -> assertTrue(name, EpubFixtures.wellFormed(text.toByteArray())) }
    }

    @Test fun aPackageOfVersionThreeKeepsItsEntriesWhole() {
        val source = EpubFixtures.book(dir.newFile("three.epub"), 20_000, three = true)
        assertTrue(EpubFixtures.wellFormed(entries(source).getValue("OEBPS/content.opf").toByteArray()))
        val converted = File(dir.root, "three-out.epub")
        Normaliser.run(source, converted, meta)
        val rewritten = File(dir.root, "three-meta.epub")
        EpubMetaWriter.rewrite(source, rewritten, meta)
        listOf(converted, rewritten).forEach { out ->
            val opf = entries(out).getValue("OEBPS/content.opf")
            assertTrue(opf, EpubFixtures.wellFormed(opf.toByteArray()))
            // The author the book named gives way, with what was said of it; the editor stays, with what is said of it.
            assertFalse(opf.contains("Somebody Else"))
            assertFalse(opf.contains("Else, Somebody"))
            assertFalse(opf.contains("#c1"))
            assertTrue(opf.contains("An Editor"))
            assertTrue(Regex("<meta property=\"role\" refines=\"#ed\" scheme=\"marc:relators\">edt</meta>").containsMatchIn(opf))
            assertTrue(opf.contains("{\"#kept\": {\"value\": 1}}</meta>"))
            // The series of the form takes the place of the book's own, with its number.
            assertFalse(opf.contains("An Old Series"))
            assertFalse(opf.contains("#col"))
            assertEquals(1, Regex("dcterms:modified").findAll(opf).count())
            val read = OpfMeta.read(out)!!
            assertEquals(meta.authors, read.authors)
            assertEquals("A series", read.series)
            assertEquals("2", read.seriesIndex)
        }
    }

    @Test fun aPieceTakenOutLeavesNothingBehind() {
        val doc = Doc("<p><a id=\"x\"/>text</p>")
        val a = doc.tokens.indexOfFirst { it.kind == Kind.OPEN && it.name == "a" }
        doc.tag(a).empty = false
        doc.append(a, "</a>")
        assertEquals("<p><a id=\"x\"></a>text</p>", StringBuilder().also { doc.render(0, doc.tokens.size, it) }.toString())
        doc.replace(a, "")
        assertEquals("<p>text</p>", StringBuilder().also { doc.render(0, doc.tokens.size, it) }.toString())
        assertEquals("<p>text</p>".length, doc.bytes(0, doc.tokens.size))
    }

    @Test fun aNewCoverTakesThePlaceOfTheOld() {
        val cover = byteArrayOf(-1, -40, -1, -32, 1, 2, 3, 4, 5, -1, -39)
        val source = EpubFixtures.book(dir.newFile("c.epub"), 20_000)
        val out = File(dir.root, "c-out.epub")
        val report = Normaliser.run(source, out, meta, NormaliseOptions(cover = cover))
        assertEquals(2, report.cover)
        ZipFile(out).use { zip -> assertTrue(zip.getInputStream(zip.getEntry("OEBPS/cover.jpg")).use { it.readBytes() }.contentEquals(cover)) }
    }

    @Test fun aLockedBookIsRefused() {
        val source = EpubFixtures.book(dir.newFile("l.epub"), 20_000, locked = true)
        val out = File(dir.root, "l-out.epub")
        try { Normaliser.run(source, out, meta); fail("a locked book was converted") } catch (e: EpubProblem) { assertEquals(EpubTrouble.DRM_OTHER, e.trouble) }
        try { EpubMetaWriter.rewrite(source, out, meta); fail("a locked book was rewritten") } catch (e: EpubProblem) { assertEquals(EpubTrouble.DRM_OTHER, e.trouble) }
    }

    @Test fun metadataAloneLeavesEveryOtherByte() {
        val source = EpubFixtures.book(dir.newFile("m.epub"), 20_000)
        val out = File(dir.root, "m-out.epub")
        EpubMetaWriter.rewrite(source, out, meta)
        ZipFile(source).use { a -> ZipFile(out).use { b ->
            a.entries().asSequence().filter { it.name != "OEBPS/content.opf" }.forEach { e -> assertTrue(e.name, a.getInputStream(e).use { it.readBytes() }.contentEquals(b.getInputStream(b.getEntry(e.name)).use { it.readBytes() })) }
        } }
        val read = OpfMeta.read(out)!!
        assertEquals("A new title; With more", read.title)
        assertEquals(meta.authors, read.authors)
        assertEquals(meta.tags, read.tags)
        assertTrue(entries(out).getValue("OEBPS/content.opf").contains("version=\"2.0\""))
    }

    @Test fun aBookThatDoesNotReadBackIsFound() {
        val file = dir.newFile("written.epub")
        val text = (1..4000).joinToString(" ") { "word$it" }.toByteArray()
        val picture = ByteArray(6000) { (it * 31 + it / 7).toByte() }
        EpubWriter(file).use { it.put("text.xhtml", text); it.put("picture.jpg", picture); it.put("more.xhtml", text) }
        fun sum(b: ByteArray) = java.util.zip.CRC32().apply { update(b) }.value to b.size.toLong()
        val expected = mapOf("text.xhtml" to sum(text), "picture.jpg" to sum(picture), "more.xhtml" to sum(text))
        assertEquals(0, EpubWriter.unreadable(file, expected))
        assertEquals(1, EpubWriter.unreadable(file, expected + ("absent.xhtml" to sum(text))))
        // One byte of the packed data is damaged: the file it belongs to no longer reads back.
        val bytes = file.readBytes()
        val at = bytes.size / 2
        bytes[at] = (bytes[at].toInt() xor 0x55).toByte()
        file.writeBytes(bytes)
        assertEquals(1, EpubWriter.unreadable(file, expected))
    }

    @Test fun theReportGoesIntoALineAndBack() {
        val (report, _) = made(20_000)
        assertEquals(report, ChangeReport.decode(report.encode()))
        assertNull(ChangeReport.decode("nothing"))
    }

    @Test fun coloursAreJudgedOnBlack() {
        assertTrue(Colour.neutral(Colour.parse("#000")!!))
        assertTrue(Colour.neutral(Colour.parse("#333333")!!))
        assertTrue(Colour.neutral(Colour.parse("gray")!!))
        assertFalse(Colour.neutral(Colour.parse("#c00000")!!))
        assertFalse(Colour.neutral(Colour.parse("rgb(0, 90, 200)")!!))
        val blue = Colour.readable(Colour.parse("#00008b")!!, 4.5)
        assertTrue(Colour.contrast(blue) >= 4.5)
        // The hue stays: still more blue than anything else.
        assertTrue(blue.b > blue.r && blue.b > blue.g)
        val bright = Colour.parse("#ffcc00")!!
        assertEquals(bright.r to bright.g, Colour.readable(bright, 4.5).let { it.r to it.g })
    }

    @Test fun theFilterKnowsTheBaseTextFromTheRest() {
        val set = StyleSettings(contrast = 4.5, basePx = 16.0)
        fun run(css: String, subject: Subject): Map<String, String> = DeclarationFilter.filter(CssScanner.declarations(css), subject, set, Tally()).associate { it.name to it.value }
        val body = run("font-family: Georgia; font-size: 16px; line-height: 1.5; text-align: justify; color: black; margin: 0 0 1em 0; font-style: italic", Subject(body = true, paragraph = true, block = true))
        assertEquals(setOf("font-style"), body.keys)
        val quote = run("font-family: Georgia; font-size: 20px; line-height: 1.5; text-align: justify; margin-left: 2em; background: #eee", Subject(block = true))
        assertEquals("Georgia", quote["font-family"])
        assertEquals("1.25em", quote["font-size"])
        assertEquals("2em", quote["margin-left"])
        assertFalse(quote.containsKey("line-height") || quote.containsKey("text-align") || quote.containsKey("background"))
        assertEquals(listOf(Declaration("color", "red", false).value), listOf(run("color: red !important", Subject()).getValue("color")))
    }

    @Test fun theSplitterCutsBetweenBlocksAndBehindLineBreaks() {
        fun pieces(body: String, limit: Int): List<Int> {
            val d = Doc("<html><head><title>t</title></head><body>$body</body></html>")
            val cuts = Splitter.cuts(d, emptyList(), limit, 60)
            cuts.forEach { assertTrue(d.tokens[it].kind == Kind.OPEN || d.tokens[it].kind == Kind.TEXT) }
            return (listOf(d.bodyStart) + cuts + listOf(d.bodyEnd)).zipWithNext { a, b -> d.bytes(a, b) }
        }
        val paragraphs = pieces((1..40).joinToString("") { EpubFixtures.paragraph(1500) }, 16 * 1024)
        assertTrue(paragraphs.size >= 4 && paragraphs.all { it <= 16 * 1024 })
        // Everything in one wrapper inside another: cut inside both.
        val wrapped = pieces("<div><span>" + (1..40).joinToString("") { EpubFixtures.paragraph(1500) } + "</span></div>", 16 * 1024)
        assertTrue(wrapped.size >= 4 && wrapped.all { it <= 16 * 1024 })
        // Lines parted by breaks alone: cut where a line begins.
        val lines = pieces("<div>" + (1..60).joinToString("") { "A line of some length that ends in a break, number $it, and then goes on a little further still.<br/>\n".repeat(8) } + "</div>", 16 * 1024)
        assertTrue(lines.size >= 3 && lines.all { it <= 16 * 1024 })
        // One paragraph larger than the limit stays whole.
        assertEquals(1, pieces(EpubFixtures.paragraph(40_000), 16 * 1024).size)
    }

    @Test fun namedEntitiesBecomeNumbers() {
        assertEquals("a&#160;b &#8212; c &amp; d &lt; e", Entities.numeric("a&nbsp;b &mdash; c &amp; d &lt; e"))
        assertNull(Entities.numeric("nothing to do &amp; &#160;"))
    }

    @Test fun capitalsAreReadFromMidSentence() {
        val found = Capitals.of(sequenceOf("The road to Paris was long. In Paris it rained, and Anna said that the road was long. Paris, said Anna, is a city."))
        assertTrue("paris" in found && "anna" in found)
        assertFalse("the" in found || "road" in found || "in" in found)
    }
}
