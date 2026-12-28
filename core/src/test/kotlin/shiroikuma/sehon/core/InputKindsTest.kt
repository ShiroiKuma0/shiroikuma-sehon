// SPDX-License-Identifier: GPL-3.0-or-later
package shiroikuma.sehon.core

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import shiroikuma.sehon.core.epub.Normaliser
import shiroikuma.sehon.core.input.BookKind
import shiroikuma.sehon.core.input.Fb2ToEpub
import shiroikuma.sehon.core.meta.BookMeta

/** The books that are no EPUB, made into one: here the FictionBook, from a book made up for the test. */
class InputKindsTest {
    private val png = "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg=="

    private fun book(encoding: String) = """<?xml version="1.0" encoding="$encoding"?>
<FictionBook xmlns="http://www.gribuser.ru/xml/fictionbook/2.0" xmlns:l="http://www.w3.org/1999/xlink">
<stylesheet type="text/css">p { color: red }</stylesheet>
<description><title-info><genre>prose</genre>
<author><first-name>Вера</first-name><last-name>Проба</last-name></author>
<book-title>Книга для пробы</book-title><annotation><p>О чём эта книга.</p></annotation>
<coverpage><image l:href="#cover.png"/></coverpage><lang>ru</lang></title-info></description>
<body>
<title><p>Книга для пробы</p></title>
<epigraph><p>Слова в начале.</p><text-author>Некто</text-author></epigraph>
<section id="one"><title><p>Глава первая</p><p>Начало</p></title>
<p>Первый абзац, в нём <emphasis>курсив</emphasis>, <strong>жирный</strong> и <style name="x">своё</style>.</p>
<p>Вопросы & ответы: сноска<a l:href="#n1" type="note">[1]</a> и вторая<a l:href="#n2" type="note">[2]</a>.</p>
<subtitle>* * *</subtitle><empty-line/>
<p>Ссылка <a l:href="#two">на вторую главу</a>, ссылка <a l:href="#nowhere">в никуда</a>, ссылка <a l:href="https://example.org/a?b=1&amp;c=2">наружу</a>.</p>
<poem><title><p>Стих</p></title><stanza><v>Строка первая,</v><v>строка вторая.</v></stanza><text-author>Поэт</text-author></poem>
<cite><p>Чужие слова.</p></cite>
<image l:href="#pic.png"/>
<section><title><p>Часть в главе</p></title><p>Внутри, с картинкой <image l:href="#pic.png"/> в строке.</p>
<table><tr><th>А</th><th>Б</th></tr><tr><td colspan="2">Вместе</td></tr></table></section>
</section>
<section id="two"><title><p>Глава вторая</p></title><p>Второй текст.</p></section>
<section><p>Глава без названия.</p></section>
</body>
<body name="notes"><title><p>Примечания</p></title>
<section id="n1"><title><p>1</p></title><p>Первая сноска.</p></section>
<section id="n2"><title><p>2</p></title><p>Вторая сноска.</p></section>
</body>
<binary id="cover.png" content-type="image/png">$png</binary>
<binary id="pic.png" content-type="image/png">${png.chunked(20).joinToString("\n")}</binary>
</FictionBook>
"""

    private fun entries(epub: File): Map<String, ByteArray> = ZipFile(epub).use { zip -> zip.entries().asSequence().associate { it.name to zip.getInputStream(it).readBytes() } }

    private fun look(source: File, zipped: Boolean) {
        val made = File.createTempFile("sehon-fb2", ".epub")
        val out = File.createTempFile("sehon-fb2", ".epub")
        try {
            Fb2ToEpub.convert(source, zipped, made)
            val files = entries(made)
            files.filterKeys { it.endsWith(".xhtml") || it.endsWith(".opf") || it.endsWith(".ncx") || it.endsWith(".xml") }.forEach { (name, bytes) -> assertTrue(name, EpubFixtures.wellFormed(bytes)) }
            val pages = files.filterKeys { it.startsWith("text/") }.mapValues { String(it.value, Charsets.UTF_8) }
            val text = pages.toSortedMap().values.joinToString("\n")
            // A chapter is a file; the notes have theirs.
            assertEquals(setOf("text/part0001.xhtml", "text/part0002.xhtml", "text/part0003.xhtml", "text/part0004.xhtml", "text/notes0001.xhtml"), pages.keys)
            // Titles are headings by their depth, their lines kept apart.
            assertTrue(text.contains("<h1") && text.contains(">Глава первая<br/>Начало</h1>") && text.contains("<h2") && text.contains("Часть в главе</h2>"))
            // The marks of the text, and a sign that is no XML set right; nothing of the description in the text.
            assertTrue(text.contains("<em>курсив</em>") && text.contains("<strong>жирный</strong>") && text.contains("<span>своё</span>") && text.contains("Вопросы &amp; ответы"))
            assertFalse(text.contains("color: red") || text.contains("О чём эта книга"))
            // A note is called where it stands and shown by the reader; a link leads to where its target now lies.
            assertTrue(text.contains("href=\"notes0001.xhtml#n1\" epub:type=\"noteref\">[1]</a>") && text.contains("href=\"notes0001.xhtml#n2\" epub:type=\"noteref\""))
            assertTrue(pages.getValue("text/notes0001.xhtml").let { it.contains("<aside epub:type=\"footnote\" class=\"footnote\" id=\"n1\">") && it.contains("Первая сноска.") })
            assertTrue(text.contains("href=\"part0003.xhtml#two\">на вторую главу</a>") && text.contains("href=\"https://example.org/a?b=1&amp;c=2\">наружу</a>"))
            // A link that leads nowhere is no link; its words stay.
            assertTrue(text.contains("ссылка в никуда,") && !text.contains("nowhere"))
            assertTrue(text.contains("<div class=\"poem\">") && text.contains("<p class=\"v\">Строка первая,</p>") && text.contains("<blockquote>") && text.contains("<td colspan=\"2\">Вместе</td>"))
            // The pictures are files, byte for byte, and the first is the cover.
            val picture = java.util.Base64.getDecoder().decode(png)
            assertArrayEquals(picture, files.getValue("images/img0001.png"))
            assertArrayEquals(picture, files.getValue("images/img0002.png"))
            assertTrue(text.contains("<div class=\"image\"><img src=\"../images/img0002.png\" alt=\"\"/></div>"))
            val opf = String(files.getValue("content.opf"), Charsets.UTF_8)
            assertTrue(opf.contains("<meta name=\"cover\" content=\"img1\"/>") && opf.contains("<dc:language>ru</dc:language>") && opf.contains(">Вера Проба</dc:creator>"))
            // The contents: the book, its chapters, one inside another, and the notes as a whole; no single note.
            val ncx = String(files.getValue("toc.ncx"), Charsets.UTF_8)
            assertEquals(5, Regex("<navPoint ").findAll(ncx).count())
            assertTrue(ncx.contains("<text>Глава первая Начало</text>") && ncx.contains("part0003.xhtml#two"))
            // And it goes through the normaliser like any EPUB: no letter lost, no link dead.
            val report = Normaliser.run(made, out, BookMeta(title = "Книга для пробы", authors = listOf("Вера Проба"), language = "rus"))
            assertTrue(report.textKept)
            assertEquals(0, report.brokenAfter)
        } finally { made.delete(); out.delete() }
    }

    @Test fun aFictionBookBecomesAnEpub() {
        val file = File.createTempFile("sehon", ".fb2")
        try {
            file.writeText(book("UTF-8"))
            look(file, false)
            // In the encoding many such books have.
            file.writeBytes(book("windows-1251").toByteArray(charset("windows-1251")))
            look(file, false)
            file.writeBytes(byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + book("UTF-16").toByteArray(Charsets.UTF_16LE))
            look(file, false)
        } finally { file.delete() }
    }

    @Test fun aFictionBookInAnArchive() {
        val file = File.createTempFile("sehon", ".fb2.zip")
        try {
            ZipOutputStream(file.outputStream()).use { zip -> zip.putNextEntry(ZipEntry("book.fb2")); zip.write(book("UTF-8").toByteArray()); zip.closeEntry() }
            look(file, true)
        } finally { file.delete() }
    }

    private fun page(epub: File): String = String(entries(epub).getValue("index.xhtml"), Charsets.UTF_8)

    private fun <T> made(name: String, bytes: ByteArray, block: (File, File) -> T): T {
        val source = File.createTempFile("sehon", name)
        val target = File.createTempFile("sehon", ".epub")
        try { source.writeBytes(bytes); return block(source, target) } finally { source.delete(); target.delete() }
    }

    private fun zip(vararg files: Pair<String, ByteArray>): ByteArray = java.io.ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { z -> files.forEach { (name, bytes) -> z.putNextEntry(ZipEntry(name)); z.write(bytes); z.closeEntry() } }
    }.toByteArray()

    /** The made book is XML throughout, and goes through the normaliser with every letter kept. */
    private fun sound(epub: File) {
        entries(epub).filterKeys { it.endsWith(".xhtml") || it.endsWith(".opf") || it.endsWith(".ncx") || it.endsWith(".xml") }.forEach { (name, bytes) -> assertTrue(name, EpubFixtures.wellFormed(bytes)) }
        val out = File.createTempFile("sehon", ".epub")
        try {
            val report = Normaliser.run(epub, out, BookMeta(title = "Zkouška"))
            assertTrue(report.textKept)
            assertEquals(0, report.brokenAfter)
        } finally { out.delete() }
    }

    @Test fun theEncodingOfAText() {
        val czech = "Příliš žluťoučký kůň úpěl ďábelské ódy. Řeřicha, čtvrtek, měsíc."
        val russian = "Съешь же ещё этих мягких французских булок, да выпей чаю."
        val japanese = "これは日本語の文章です。ひらがなとカタカナ、そして漢字が入っています。"
        val french = "Où est passée la tête du château ? À côté, bien sûr, répondit-elle gênée."
        fun found(text: String, name: String) = assertEquals(text, shiroikuma.sehon.core.input.TextCharset.text(text.toByteArray(charset(name))))
        found(czech, "UTF-8"); found(czech, "windows-1250"); found(russian, "windows-1251"); found(russian, "KOI8-R")
        found(japanese, "Shift_JIS"); found(japanese, "EUC-JP"); found(french, "windows-1252"); found("Plain words.", "US-ASCII")
        assertEquals(czech, shiroikuma.sehon.core.input.TextCharset.text(byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + czech.toByteArray(Charsets.UTF_16LE)))
        assertEquals(czech, shiroikuma.sehon.core.input.TextCharset.text(czech.toByteArray(Charsets.UTF_16LE)))
    }

    @Test fun aTextBecomesAnEpub() {
        // Lines cut short, paragraphs apart by an empty line; a heading.
        val wrapped = "Kapitola první\n\nPrvní odstavec začíná zde\na pokračuje na druhém řádku,\naž skončí.\n\nDruhý odstavec & jeho <znaky>.\n\n\nKapitola druhá\n\nTřetí.\n"
        made(".txt", wrapped.toByteArray(charset("windows-1250"))) { source, target ->
            shiroikuma.sehon.core.input.TextToEpub.convert(source, target)
            val text = page(target)
            assertTrue(text.contains("<h2 id=\"skh1\">Kapitola první</h2>") && text.contains("<h2 id=\"skh2\">Kapitola druhá</h2>"))
            assertTrue(text.contains("<p>První odstavec začíná zde a pokračuje na druhém řádku, až skončí.</p>") && text.contains("<p>Druhý odstavec &amp; jeho &lt;znaky&gt;.</p>"))
            assertEquals(2, Regex("<navPoint ").findAll(String(entries(target).getValue("toc.ncx"))).count())
            sound(target)
        }
        // Paragraphs set in, no empty line between them; Japanese lines are joined without a space.
        val indented = "　これは最初の段落で、\n二行に分かれています。\n　次の段落です。\n" + "　三つ目。\n".repeat(3)
        made(".txt", indented.toByteArray(charset("Shift_JIS"))) { source, target ->
            shiroikuma.sehon.core.input.TextToEpub.convert(source, target)
            val text = page(target)
            assertTrue(text.contains("<p>これは最初の段落で、二行に分かれています。</p>") && text.contains("<p>次の段落です。</p>"))
            assertEquals(5, Regex("<p>").findAll(text).count())
        }
        // Long lines: a line is a paragraph.
        val long = (1..6).joinToString("\n") { "Odstavec $it. " + "Slova jdou dál a dál bez konce řádku. ".repeat(6) }
        made(".txt", long.toByteArray()) { source, target ->
            shiroikuma.sehon.core.input.TextToEpub.convert(source, target)
            assertEquals(6, Regex("<p>").findAll(page(target)).count())
        }
    }

    @Test fun aPageBecomesAnEpub() {
        val soup = """<HTML lang=cs><HEAD><TITLE>Stránka &amp; kniha</TITLE><META NAME=author CONTENT="Anna Vzorná"><style><!-- p{margin:0} --></style><script>alert("<p>")</script></HEAD>
<BODY BGCOLOR=white onload="x()"><H1>Nadpis</H1><P>První odstavec<BR>s řádkem&nbsp;a & znakem <B>tučně<I>obojí</B> dál
<P align=center>Druhý <o:p>slovo</o:p> <img src="http://example.org/a.png"> <img src="data:image/png;base64,$png" alt=obr> <a href="javascript:x()" name=k>odkaz</a> a < b
<ul><li>jedna<li>dvě</ul><table><tr><td>a<td>b<tr><td>c</table><form><input type=text>text ve formuláři</form><h2 id="dva">Druhý nadpis</h2><p>konec</BODY></HTML>"""
        made(".html", soup.toByteArray(charset("windows-1250"))) { source, target ->
            shiroikuma.sehon.core.input.HtmlToEpub.convert(source, false, target)
            val text = page(target)
            assertTrue(text.contains("<h1 id=\"skh1\">Nadpis</h1>") && text.contains("<h2 id=\"dva\">Druhý nadpis</h2>"))
            assertTrue(text.contains("První odstavec<br/>s řádkem") && text.contains("a &amp; znakem <b>tučně<i>obojí</i></b> dál") && text.contains("a &lt; b"))
            assertTrue(text.contains("<p align=\"center\">Druhý slovo") && text.contains("<ul><li>jedna</li><li>dvě</li></ul>") && text.contains("<table><tr><td>a</td><td>b</td></tr><tr><td>c</td></tr></table>"))
            assertTrue(text.contains("<img src=\"data:image/png;base64,$png\" alt=\"obr\"/>") && text.contains("<a id=\"k\">odkaz</a>") && text.contains("text ve formuláři"))
            assertFalse(text.contains("alert") || text.contains("onload") || text.contains("example.org") || text.contains("javascript") || text.contains("<input") || text.contains("o:p"))
            assertTrue(String(entries(target).getValue("plain.css")).contains("p{margin:0}"))
            val opf = String(entries(target).getValue("content.opf"), Charsets.UTF_8)
            assertTrue(opf.contains("<dc:title>Stránka &amp; kniha</dc:title>") && opf.contains(">Anna Vzorná</dc:creator>") && opf.contains("<dc:language>cs</dc:language>"))
            val meta = shiroikuma.sehon.core.input.HtmlToEpub.meta(source, false)!!
            assertEquals("Stránka & kniha", meta.title); assertEquals(listOf("Anna Vzorná"), meta.authors); assertEquals("ces", meta.language)
            sound(target)
        }
        // A zipped page brings its pictures, its sheet, its metadata and its cover.
        val picture = java.util.Base64.getDecoder().decode(png)
        val archive = zip(
            "index.html" to "<html><head><link rel=\"stylesheet\" href=\"style.css\"></head><body><p>Text <img src=\"images/a%20b.png\"> a <img src=\"missing.png\"></p></body></html>".toByteArray(),
            "images/a b.png" to picture, "style.css" to "p { text-indent: 1em }".toByteArray(), "cover.jpg" to byteArrayOf(1, 2, 3),
            "metadata.opf" to "<package><metadata><dc:title>Zipped &amp; titled</dc:title><dc:creator opf:role=\"aut\">Bořek Vzorný</dc:creator><dc:language>ces</dc:language></metadata></package>".toByteArray(),
        )
        made(".htmlz", archive) { source, target ->
            shiroikuma.sehon.core.input.HtmlToEpub.convert(source, true, target)
            val files = entries(target)
            assertTrue(page(target).contains("<p>Text <img src=\"images/img0001.png\"/> a </p>"))
            assertArrayEquals(picture, files.getValue("images/img0001.png"))
            assertArrayEquals(byteArrayOf(1, 2, 3), files.getValue("images/cover.jpg"))
            val opf = String(files.getValue("content.opf"), Charsets.UTF_8)
            assertTrue(opf.contains("<dc:title>Zipped &amp; titled</dc:title>") && opf.contains("<meta name=\"cover\" content=\"f2\"/>") && String(files.getValue("plain.css")).contains("text-indent"))
            assertEquals("Zipped & titled", shiroikuma.sehon.core.input.HtmlToEpub.meta(source, true)!!.title)
        }
    }

    @Test fun officeDocumentsBecomeEpubs() {
        fun words(epub: File): String = entries(epub).filterKeys { it.endsWith(".xhtml") || it.endsWith(".html") }.toSortedMap().values.joinToString(" ") { String(it, Charsets.UTF_8).replace(Regex("<[^>]+>"), " ") }
        val w = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\""
        val docx = zip(
            "[Content_Types].xml" to "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"xml\" ContentType=\"application/xml\"/></Types>".toByteArray(),
            "word/document.xml" to "<?xml version=\"1.0\" encoding=\"UTF-8\"?><w:document $w><w:body><w:p><w:pPr><w:pStyle w:val=\"Heading1\"/></w:pPr><w:r><w:t>Kapitola první</w:t></w:r></w:p><w:p><w:r><w:t xml:space=\"preserve\">Text odstavce &amp; </w:t></w:r><w:r><w:rPr><w:b/></w:rPr><w:t>tučně</w:t></w:r></w:p></w:body></w:document>".toByteArray(),
        )
        made(".docx", docx) { source, target ->
            shiroikuma.sehon.core.input.OfficeToEpub.convert(BookKind.DOCX, source, target)
            assertTrue(words(target).let { it.contains("Kapitola první") && it.contains("Text odstavce &amp;") && it.contains("tučně") })
            sound(target)
        }
        val rtf = "{\\rtf1\\ansi\\ansicpg1250\\deff0{\\fonttbl{\\f0 Times New Roman;}}\\pard Prvn\\'ed odstavec.\\par Druh\\'fd \\b tu\\'e8n\\'ec\\b0  konec.\\par}"
        made(".rtf", rtf.toByteArray(Charsets.ISO_8859_1)) { source, target ->
            shiroikuma.sehon.core.input.OfficeToEpub.convert(BookKind.RTF, source, target)
            assertTrue(words(target).let { it.contains("První odstavec.") && it.contains("Druhý") && it.contains("tučně") })
            sound(target)
        }
        // A ".doc" that is RTF is read as what it is.
        made(".doc", rtf.toByteArray(Charsets.ISO_8859_1)) { source, target ->
            shiroikuma.sehon.core.input.OfficeToEpub.convert(BookKind.DOC, source, target)
            assertTrue(words(target).contains("První odstavec."))
        }
        val o = "xmlns:office=\"urn:oasis:names:tc:opendocument:xmlns:office:1.0\" xmlns:text=\"urn:oasis:names:tc:opendocument:xmlns:text:1.0\""
        val odt = zip(
            "mimetype" to "application/vnd.oasis.opendocument.text".toByteArray(),
            "content.xml" to "<?xml version=\"1.0\" encoding=\"UTF-8\"?><office:document-content $o><office:body><office:text><text:h text:outline-level=\"1\">Nadpis</text:h><text:p>Odstavec první.</text:p><text:p>Druhý <text:span>s rozpětím</text:span>.</text:p></office:text></office:body></office:document-content>".toByteArray(),
        )
        made(".odt", odt) { source, target ->
            shiroikuma.sehon.core.input.OfficeToEpub.convert(BookKind.ODT, source, target)
            assertTrue(words(target).let { it.contains("Nadpis") && it.contains("Odstavec první.") && it.contains("s rozpětím") })
            sound(target)
        }
        // What is no document is refused.
        made(".docx", "not a document".toByteArray()) { source, target ->
            assertTrue(runCatching { shiroikuma.sehon.core.input.OfficeToEpub.convert(BookKind.DOCX, source, target) }.isFailure)
        }
    }
}
