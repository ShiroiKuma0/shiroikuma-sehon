package shiroikuma.sehon.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import shiroikuma.sehon.core.epub.OpfMeta
import shiroikuma.sehon.core.input.BookKind
import shiroikuma.sehon.core.input.Fb2Meta
import shiroikuma.sehon.core.meta.BookMeta
import shiroikuma.sehon.core.meta.FileName
import shiroikuma.sehon.core.meta.Markup
import shiroikuma.sehon.core.meta.TitleForm
import shiroikuma.sehon.core.meta.NameParser
import shiroikuma.sehon.core.meta.Prefill
import shiroikuma.sehon.core.meta.Vocabulary
import shiroikuma.sehon.core.pdf.PdfMeta

class PrefillTest {
    @Test fun aNameOfTheLibrary() {
        val book = NameParser.template("Quiet harbour at dusk, the (Ann Example & Bob Sample) -- [06][607][007] (2024) Essays, history.epub")!!
        assertEquals("Quiet harbour at dusk, the", book.title)
        assertEquals(listOf("Ann Example", "Bob Sample"), book.authors)
        assertEquals(listOf("Essays", "history"), book.tags)
        assertEquals("eng", book.language)
        assertEquals(2024, book.year)
        // What was parsed makes the same name again.
        assertEquals("Quiet harbour at dusk, the (Ann Example & Bob Sample) -- [06][607][007] (2024) Essays, history.epub", FileName.of(book, "epub"))
    }

    @Test fun aNameOfTheLibraryWithOddParts() {
        // A bracket inside the authors, no tags, no year, a number that is no language's, a mistyped prefix.
        assertEquals(listOf("Ann Example (ed.)"), NameParser.template("A book (Ann Example (ed.)) -- [06][607][677] (2020) t.pdf")!!.authors)
        assertEquals(emptyList<String>(), NameParser.template("A book (Ann) -- [06][607][677] (2020).pdf")!!.tags)
        assertNull(NameParser.template("A book (Ann) -- [06][607][677] () t.pdf")!!.year)
        assertEquals("", NameParser.template("A book (Ann) -- [06][607][000] (2020) t.pdf")!!.language)
        assertEquals("ces", NameParser.template("A book (Ann) -- [06[607][677] (2020) t.pdf")!!.language)
        assertNull(NameParser.template("A book (Ann).pdf"))
        // A part the form does not have is passed over, and the rest is read.
        val second = NameParser.template("A book (Ann Example) -- [06][607][007],jpn (2020) history, essays.epub")!!
        assertEquals("A book", second.title)
        assertEquals(listOf("Ann Example"), second.authors)
        assertEquals("eng", second.language)
        assertEquals(2020, second.year)
        assertEquals(listOf("history", "essays"), second.tags)
        val untitled = NameParser.template("(Ann Example & Bob Sample) -- [06][607][677] (2019) history.pdf")!!
        assertEquals("", untitled.title)
        assertEquals(listOf("Ann Example", "Bob Sample"), untitled.authors)
        assertEquals(2019, untitled.year)
        assertTrue(NameParser.exact("A book (Ann Example) -- [06][607][007] (2020) history.epub"))
        assertTrue(NameParser.exact("A book (Ann) -- [06][607][677] (2020).pdf"))
        assertFalse(NameParser.exact("A book (Ann Example) -- [06][607][007],jpn (2020) history.epub"))
        assertFalse(NameParser.exact("(Ann Example) -- [06][607][677] (2019) history.pdf"))
        assertFalse(NameParser.exact("A book (Ann).pdf"))
        // What is plainly a slip is corrected, and nothing else of the name.
        assertEquals("One book (Ann Example) -- [06][607][227] (2020) history, essays.epub", shiroikuma.sehon.core.meta.NameFix.proposal("One book (Ann Example) -- [06][607][007],jpn (2020) history, essays.epub"))
        assertEquals("One book (Ann) -- [06][607][007] (2020) t.fb2.zip", shiroikuma.sehon.core.meta.NameFix.proposal("One book (Ann) -- [06][607][227],eng (2020) t.fb2.zip"))
        assertEquals("One book (Ann) -- [06][607][677] (2020) t.pdf", shiroikuma.sehon.core.meta.NameFix.proposal("One book (Ann) -- [06[607][677] (2020) t.pdf"))
        assertEquals("(Ann) -- [06][607][842] () t.pdf", shiroikuma.sehon.core.meta.NameFix.proposal("(Ann) -- [06[607][007],FRA () t.pdf"))
        assertTrue(NameParser.exact(shiroikuma.sehon.core.meta.NameFix.proposal("A - b -- c (Ann) -- [06[607][007],deu (2020) t.pdf")!!))
        // A code that is no language's, a name in order, and a name of no form are left alone.
        assertNull(shiroikuma.sehon.core.meta.NameFix.proposal("One book (Ann) -- [06][607][007],xyz (2020) t.pdf"))
        assertNull(shiroikuma.sehon.core.meta.NameFix.proposal("One book (Ann) -- [06][607][007] (2020) t.pdf"))
        assertNull(shiroikuma.sehon.core.meta.NameFix.proposal("One book (Ann).pdf"))
        // A title that begins with its article, by the language of the name's number: the name carries it at the title's end.
        val fix = shiroikuma.sehon.core.meta.NameFix
        assertEquals("Quiet harbour, the (Ann Example) -- [06][607][007] (2020) essays.epub", fix.proposal("The quiet harbour (Ann Example) -- [06][607][007] (2020) essays.epub"))
        assertEquals("Stille Hafen, der (Ann) -- [06][607][107] (2020) t.pdf", fix.proposal("Der stille Hafen (Ann) -- [06][607][107] (2020) t.pdf"))
        assertEquals("Harbour, the; A tale (Ann) -- [06][607][007] (2020) t.pdf", fix.proposal("The harbour - a tale (Ann) -- [06][607][007] (2020) t.pdf"))
        assertEquals("Quiet harbour, the (Ann) -- [06][607][007] (2020) t.pdf", fix.proposal("The quiet harbour (Ann) -- [06[607][227],eng (2020) t.pdf"))
        assertTrue(fix.fix("The quiet harbour (Ann) -- [06][607][007] (2020) t.pdf")!!.sure)
        // "A" and "An" may be a letter or a word of the title: proposed, but not as sure.
        assertEquals("Book, a (Ann) -- [06][607][007] (2020) t.pdf", fix.proposal("A book (Ann) -- [06][607][007] (2020) t.pdf"))
        assertFalse(fix.fix("A book (Ann) -- [06][607][007] (2020) t.pdf")!!.sure)
        assertFalse(fix.fix("An hour (Ann) -- [06][607][007] (2020) t.pdf")!!.sure)
        // Another language's article, an article at the end already, and the setting switched off leave the name alone.
        assertNull(fix.proposal("The quiet harbour (Ann) -- [06][607][107] (2020) t.pdf"))
        assertNull(fix.proposal("Die hard (Ann) -- [06][607][007] (2020) t.pdf"))
        assertNull(fix.proposal("Quiet harbour, the (Ann) -- [06][607][007] (2020) t.pdf"))
        assertNull(fix.proposal("The quiet harbour (Ann) -- [06][607][007] (2020) t.pdf", articleLast = false))
        // The name the form makes of the corrected one is that name again.
        val again = "Quiet harbour, the (Ann Example) -- [06][607][007] (2020) essays.epub"
        assertNull(fix.proposal(again))
    }

    @Test fun aNameFromASite() {
        val book = NameParser.loose("A Long Title An Essay (Ann Example, Bob Sample) (z-library.sk, 1lib.sk, z-lib.sk).epub")
        assertEquals("A Long Title An Essay", book.title)
        assertEquals(listOf("Ann Example", "Bob Sample"), book.authors)
        assertEquals(listOf("Ann Example"), NameParser.loose("Stories (Ann Example (ed.)) (z-library.sk).lit").authors)
        assertEquals("some-slug", NameParser.loose("some-slug.epub").title)
        assertEquals("Some Book Name", NameParser.loose("Some_Book_Name.fb2.zip").title)
        // A bracket with a year is no list of authors.
        assertEquals("A book (2nd edition 2020)", NameParser.loose("A book (2nd edition 2020).pdf").title)
    }

    @Test fun theSubtitleInTheName() {
        assertEquals("Quiet harbour; Field notes", FileName.title(BookMeta(title = "Quiet harbour", subtitle = "field notes")))
        assertEquals("Quiet harbour; Field notes", FileName.title(BookMeta(title = "Quiet harbour:", subtitle = "Field notes")))
        assertEquals("Quiet harbour", FileName.title(BookMeta(title = "Quiet harbour", subtitle = " ")))
        // After a title that ends with its article, a semicolon.
        assertEquals("Old lighthouse keeper, the; 12 short walks", FileName.title(BookMeta(title = "Old lighthouse keeper, the", subtitle = "12 short walks")))
        assertEquals("Stiller Hafen, ein; Eine Erinnerung", FileName.title(BookMeta(title = "Stiller Hafen, ein", subtitle = "eine Erinnerung")))
    }

    @Test fun theVocabulary() {
        val v = Vocabulary.of(sequenceOf(
            "A (Ann Example) -- [06][607][007] (2020) one, two.epub", "B (Ann Example & Bób Sample) -- [06][607][677] (2021) two.pdf",
            "not a library name.epub", "metadata.json",
        ))
        assertEquals(2, v.books)
        assertEquals(listOf("two", "one"), v.tagsByUse)
        assertEquals(mapOf("Ann Example" to 2, "Bób Sample" to 1), v.authors)
        assertEquals(listOf("Bób Sample"), v.authorsLike("bob", 5))
        assertEquals(listOf("one"), v.tagsLike("ON"))
        // Two vocabularies together: what both hold counts for both.
        val both = v + Vocabulary.of(sequenceOf("C (Cy New) -- [06][607][007] (2022) two, three.epub"))
        assertEquals(mapOf("one" to 1, "two" to 3, "three" to 1), both.tags); assertEquals(3, both.books)
        assertEquals(listOf("two", "one", "three"), both.tagsByUse)
        val again = Vocabulary.decode(v.encode())
        assertEquals(v.tags, again.tags); assertEquals(v.authors, again.authors); assertEquals(2, again.books)
    }

    @Test fun anEpubsPackage() {
        val opf = """<?xml version="1.0"?><package xmlns="http://www.idpf.org/2007/opf" version="3.0"><metadata xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:opf="http://www.idpf.org/2007/opf">
            <dc:title id="t1">A Book</dc:title><meta refines="#t1" property="title-type">main</meta>
            <dc:title id="t2">Its second line</dc:title><meta refines="#t2" property="title-type">subtitle</meta>
            <dc:creator opf:role="aut" opf:file-as="Example, Ann">Ann Example</dc:creator><dc:creator opf:role="trl">Tom Translator</dc:creator>
            <dc:language>cs-CZ</dc:language><dc:date>2019-05-04T00:00:00+00:00</dc:date><dc:publisher>A &amp; B</dc:publisher>
            <dc:identifier opf:scheme="ISBN">978-80-8203-739-8</dc:identifier><dc:identifier>uuid:1234</dc:identifier>
            <dc:subject>one</dc:subject><dc:subject>Shop / Category</dc:subject>
            <dc:description>&lt;div&gt;&lt;p style="color: #fff"&gt;First.&lt;/p&gt;&lt;p&gt;Second &amp;amp; last.&lt;/p&gt;&lt;/div&gt;</dc:description>
            <meta name="calibre:series" content="A Series"/><meta content="2.0" name="calibre:series_index"/>
            </metadata></package>"""
        val book = OpfMeta.parse(opf)
        assertEquals("A Book", book.title); assertEquals("Its second line", book.subtitle)
        assertEquals(listOf("Ann Example"), book.authors)
        assertEquals("ces", book.language); assertEquals(2019, book.year); assertEquals("A & B", book.publisher)
        assertEquals("9788082037398", book.isbn)
        assertEquals("First.\nSecond & last.", book.description)
        assertEquals("A Series", book.series); assertEquals("2", book.seriesIndex)
        // Of the file's subjects only a tag of the library stays.
        assertEquals(listOf("one"), Prefill.clean(book, setOf("one", "two")).tags)
    }

    @Test fun anFb2Description() {
        val xml = """<?xml version="1.0" encoding="utf-8"?><FictionBook><description><title-info><genre>sci_psychology</genre>
            <author><first-name>Ann</first-name><middle-name>B.</middle-name><last-name>Example</last-name></author>
            <book-title>A Book</book-title><annotation><p>One.</p><p>Two.</p></annotation><date>2013</date><lang>ru</lang>
            <sequence name="A Series" number="3"/></title-info>
            <publish-info><publisher>A House</publisher><year>2012</year><isbn>978-5-91657-382-4</isbn></publish-info></description><body><section><p>Text</p></section></body></FictionBook>"""
        val book = Fb2Meta.parse(xml)!!
        assertEquals("A Book", book.title); assertEquals(listOf("Ann B. Example"), book.authors)
        assertEquals("rus", book.language); assertEquals(2012, book.year); assertEquals("A House", book.publisher)
        assertEquals("9785916573824", book.isbn); assertEquals("One.\nTwo.", book.description)
        assertEquals("A Series", book.series); assertEquals("3", book.seriesIndex)
    }

    @Test fun aPdfsXmp() {
        val xmp = """<x:xmpmeta xmlns:x="adobe:ns:meta/"><rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#"><rdf:Description rdf:about="" xmlns:dc="http://purl.org/dc/elements/1.1/">
            <dc:title><rdf:Alt><rdf:li xml:lang="x-default">A Book</rdf:li></rdf:Alt></dc:title><dc:creator><rdf:Seq><rdf:li>Ann Example</rdf:li><rdf:li>Bob Sample</rdf:li></rdf:Seq></dc:creator>
            <dc:subject><rdf:Bag><rdf:li>one</rdf:li></rdf:Bag></dc:subject><dc:language><rdf:Bag><rdf:li>cs</rdf:li></rdf:Bag></dc:language>
            <dc:date><rdf:Seq><rdf:li>2020-01-02T00:00:00+00:00</rdf:li></rdf:Seq></dc:date></rdf:Description></rdf:RDF>"""
        val book = PdfMeta.parseXmp(xmp)
        assertEquals("A Book", book.title); assertEquals(listOf("Ann Example", "Bob Sample"), book.authors)
        assertEquals(listOf("one"), book.tags); assertEquals("ces", book.language); assertEquals(2020, book.year)
    }

    @Test fun whoIsNamed() {
        assertEquals(listOf("Ann Example"), Prefill.people("Example, Ann"))
        assertEquals(listOf("Ann Example", "Bob Sample"), Prefill.people("Ann Example, Bob Sample"))
        assertEquals(listOf("Ann Example", "Bob Sample"), Prefill.people("Ann Example; Bob Sample"))
        assertEquals(listOf("Ann Example"), Prefill.people("Ann Example"))
    }

    @Test fun whatIsNoWordAboutTheBook() {
        val cleaned = Prefill.clean(BookMeta(title = "Microsoft Word - draft3.doc", authors = listOf("Administrator", "Ann Example")), emptySet())
        assertEquals("", cleaned.title); assertEquals(listOf("Ann Example"), cleaned.authors)
        assertEquals("A Book" to "And more", Prefill.split(BookMeta(title = "A Book: And more")).let { it.title to it.subtitle })
        assertEquals("Well-known" to "", Prefill.split(BookMeta(title = "Well-known")).let { it.title to it.subtitle })
        // "Title; Subtitle" is the app's own form, with an article at the title's end or without: it comes apart again.
        assertEquals("Stará atletika" to "Zrození hry", Prefill.split(BookMeta(title = "Stará atletika; Zrození hry")).let { it.title to it.subtitle })
        assertEquals("Harbour, the" to "A tale", Prefill.split(BookMeta(title = "Harbour, the; A tale")).let { it.title to it.subtitle })
        assertEquals("Stará atletika; Zrození hry (Ann) -- [06][607][677] (2024) t.pdf", FileName.of(Prefill.of(null, "Stará atletika; Zrození hry (Ann) -- [06][607][677] (2024) t.pdf", shiroikuma.sehon.core.input.BookKind.PDF), "pdf"))
    }

    @Test fun anIsbn() {
        assertEquals("9788082037398", Markup.isbn("ISBN 978-80-8203-739-8"))
        assertEquals("535300308X", Markup.isbn("5-353-00308-X"))
        assertEquals("", Markup.isbn("1234567890"))
        assertTrue(BookKind.of("a.lit") == BookKind.LIT)
    }

    @Test fun theTitlesForm() {
        // The article moves by the book's language, and only where the title has more than it.
        assertEquals("Old lighthouse, the", TitleForm.articleLast("The old lighthouse", "eng"))
        assertEquals("Old Lighthouse, a", TitleForm.articleLast("A Old Lighthouse", "en"))
        assertEquals("Stiller Hafen, ein", TitleForm.articleLast("Ein stiller Hafen", "deu"))
        assertEquals("A v noci", TitleForm.articleLast("A v noci", "ces"))
        assertEquals("The", TitleForm.articleLast("The", "eng"))
        assertEquals("Old lighthouse, the", TitleForm.articleLast("Old lighthouse, the", "eng"))
        // Sentence case keeps what is written in capitals, names of the authors, and what the text capitalises.
        assertEquals("The quiet harbour of AI and Ann", TitleForm.sentenceCase("The Quiet Harbour Of AI And Ann", "eng", emptySet(), listOf("Ann Example")))
        assertEquals("Walks in Lisbon", TitleForm.sentenceCase("Walks In Lisbon", "eng", setOf("lisbon")))
        // Where the text was not read, every word keeps its capitals.
        assertEquals("The Quiet Harbour", TitleForm.sentenceCase("The Quiet Harbour", "eng", null))
        assertEquals("Tichý Přístav", TitleForm.sentenceCase("Tichý Přístav", "ces", emptySet()))
        // The title of the publication keeps its article in front; the name alone moves it.
        val proposed = TitleForm.propose(BookMeta(title = "The Quiet Harbour", language = "eng"), sentence = true, article = true, capitalised = emptySet())
        assertEquals("The quiet harbour", proposed.title)
        assertEquals("Quiet harbour, the", FileName.nameTitle(proposed))
        assertEquals("The quiet harbour", FileName.title(proposed))
        assertEquals("The quiet harbour", FileName.nameTitle(proposed, articleLast = false))
        assertEquals("Quiet harbour, the; 12 short walks", FileName.nameTitle(proposed.copy(subtitle = "12 short walks")))
        assertEquals("The quiet harbour; 12 short walks", FileName.title(proposed.copy(subtitle = "12 short walks")))
        assertTrue(FileName.of(proposed.copy(authors = listOf("Ann Example"), year = 2024), "epub").startsWith("Quiet harbour, the (Ann Example) -- "))
        assertTrue(FileName.of(proposed.copy(language = ""), "epub").startsWith("The quiet harbour ("))
        // The way back: a title that came in the name's form is set upright.
        assertEquals("The old lighthouse", TitleForm.articleFirst("Old lighthouse, the", "eng"))
        assertEquals("The Old lighthouse", TitleForm.articleFirst("Old lighthouse, the", "eng", lower = false))
        assertEquals("The AI of tomorrow", TitleForm.articleFirst("AI of tomorrow, the", "eng"))
        assertEquals("The Lisbon walks", TitleForm.articleFirst("Lisbon walks, the", "eng", capitalised = setOf("lisbon")))
        assertEquals("The Example papers", TitleForm.articleFirst("Example papers, the", "eng", authors = listOf("Ann Example")))
        assertEquals("Ein Stiller Hafen", TitleForm.articleFirst("Stiller Hafen, ein", "deu"))
        assertEquals("Ein stiller Hafen", TitleForm.articleFirst("Stiller Hafen, ein", "deu", capitalised = setOf("hafen")))
        assertEquals("Old lighthouse, the", TitleForm.articleFirst("Old lighthouse, the", "ces"))
        assertEquals("Walks, long and short", TitleForm.articleFirst("Walks, long and short", "eng"))
        assertEquals("The quiet harbour", TitleForm.propose(BookMeta(title = "Quiet harbour, the", language = "eng"), sentence = true, article = true, capitalised = emptySet()).title)
        assertEquals("Quiet harbour, the", TitleForm.propose(BookMeta(title = "Quiet harbour, the", language = "eng"), sentence = true, article = false, capitalised = emptySet()).title)
    }

    @Test fun theArticleMovesWhenAFileIsOpened() {
        // A name that is not of the library's form: the title is split, and its article moves.
        val loose = Prefill.of(null, "The Quiet Harbour - Field Notes (Ann Example).pdf", BookKind.PDF, sentence = true, article = true)
        assertEquals("The Quiet Harbour", Prefill.of(null, "The Quiet Harbour - Field Notes (Ann Example).pdf", BookKind.PDF).title)
        // Without a language nothing is known of the article.
        assertEquals("The Quiet Harbour", loose.title)
        // A name of the library's form is not put into sentence case anew.
        val named = Prefill.of(null, "The quiet harbour (Ann Example) -- [06][607][007] (2024) Essays.pdf", BookKind.PDF, sentence = true, article = true)
        assertEquals("The quiet harbour", named.title)
        // A name of the library carries the article at the end: the title comes back with it in front, and makes the same name again.
        val name = "Old lighthouse keeper, the; 12 short walks (Ann Example) -- [06][607][007] (2024) Essays.pdf"
        val back = Prefill.of(null, name, BookKind.PDF, sentence = true, article = true)
        assertEquals("The old lighthouse keeper", back.title)
        assertEquals("12 short walks", back.subtitle)
        assertEquals(name, FileName.of(back, "pdf"))
        // With the switch off, the name is taken as it stands.
        assertEquals("Old lighthouse keeper, the", Prefill.of(null, name, BookKind.PDF, sentence = true, article = false).title)
    }
}
