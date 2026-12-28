package shiroikuma.sehon.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import shiroikuma.sehon.core.lookup.Isbn
import shiroikuma.sehon.core.lookup.Lookup
import shiroikuma.sehon.core.lookup.Query
import shiroikuma.sehon.core.lookup.Reply
import shiroikuma.sehon.core.lookup.Source

/** The lookup, with answers made up in the shapes the catalogues give. No test here uses the network. */
class LookupTest {
    @Test fun theNumberOfABook() {
        assertTrue(Isbn.valid("978-0-306-40615-7") && Isbn.valid("0-306-40615-2") && Isbn.valid("080442957X"))
        assertFalse(Isbn.valid("978-0-306-40615-8") || Isbn.valid("0-306-40615-3") || Isbn.valid("1111111111") || Isbn.valid("12345"))
        assertEquals("9780306406157", Isbn.thirteen("0-306-40615-2"))
        assertEquals("9780306406157", Isbn.thirteen("ISBN 978-0-306-40615-7"))
        assertEquals("", Isbn.thirteen("978-0-306-40615-8"))
        // In a text: the number of thirteen places before the one of ten, and none that is no ISBN.
        assertEquals("9780306406157", Isbn.find("Tel. 0123456789, © 2001. ISBN 0-306-40615-2 (hbk), ISBN 978-0-306-40615-7 (pbk). Printed 1 2 3 4 5 6 7 8 9 10"))
        assertEquals("9780306406157", Isbn.find("eISBN: 0-306-40615-2"))
        assertEquals("", Isbn.find("Call 0123-456-788 or 978-0-306-40615-8."))
    }

    @Test fun peopleAsTheFormHasThem() {
        assertEquals("Anna Vzorná", Lookup.person("Vzorná, Anna, 1875-1955"))
        assertEquals("Anna Vzorná", Lookup.person("Vzorná, Anna"))
        assertEquals("Anna Vzorná", Lookup.person("Anna Vzorná"))
        assertEquals("見本太郎", Lookup.person("見本, 太郎, 1867-1916"))
        assertEquals("見本太郎", Lookup.person("見本太郎 著"))
        assertEquals("見本太郎", Lookup.person("見本太郎 [著]"))
        assertEquals("見本太郎", Lookup.person("見本太郎著"))
        assertEquals("見本次郎", Lookup.person("見本次郎 訳"))
        // A given name may end in a sign that is also a role: it goes only where it stands apart.
        assertEquals("見本博文", Lookup.person("見本博文"))
        assertEquals("見本博文", Lookup.person("見本博文 文"))
        assertEquals("見本耕作", Lookup.person("見本, 耕作, 1901-1980"))
    }

    private val byNumber = """{"ISBN:9780306406157": {"bib_key": "ISBN:9780306406157", "info_url": "http://openlibrary.org/books/OL1M/A_made_up_book", "details": {"title": "A made-up book", "subtitle": "and its sequel",
        "authors": [{"key": "/authors/OL1A", "name": "Anna Vzorná"}], "publish_date": "March 3, 2003", "publishers": ["Vzor Press"], "isbn_10": ["0306406152"], "series": ["Made-up classics"],
        "languages": [{"key": "/languages/cze"}], "description": {"type": "/type/text", "value": "A book that \"is\" not.\nTwo lines."}, "covers": [123456]}}}"""
    private val bySearch = """{"numFound": 2, "docs": [{"author_name": ["Anna Vzorná", "Bořek Vzorný"], "cover_i": 77, "first_publish_year": 1999, "isbn": ["9780306406157"], "key": "/works/OL1W", "language": ["eng"],
        "publisher": ["Vzor Press", "Other"], "title": "A made-up book"}, {"key": "/works/OL2W", "title": "Another", "language": ["eng", "ger"]}]}"""
    private val marc = """<?xml version="1.0" encoding="UTF-8"?><searchRetrieveResponse xmlns="http://www.loc.gov/zing/srw/"><numberOfRecords>1</numberOfRecords><records><record><recordData>
        <record xmlns="http://www.loc.gov/MARC21/slim" type="Bibliographic"><controlfield tag="001">1234567890</controlfield>
        <datafield tag="020" ind1=" " ind2=" "><subfield code="a">3-16-148410-X</subfield></datafield><datafield tag="020" ind1=" " ind2=" "><subfield code="a">9783161484100</subfield><subfield code="c">EUR 18.00</subfield></datafield>
        <datafield tag="041" ind1=" " ind2=" "><subfield code="a">ger</subfield></datafield>
        <datafield tag="100" ind1="1" ind2=" "><subfield code="a">Muster, Erika</subfield><subfield code="d">1875-1955</subfield><subfield code="4">aut</subfield></datafield>
        <datafield tag="245" ind1="1" ind2="0"><subfield code="a">&#152;Das&#156; erfundene Buch</subfield><subfield code="b">Roman &amp; Nachwort</subfield><subfield code="c">Erika Muster</subfield></datafield>
        <datafield tag="264" ind1=" " ind2="1"><subfield code="a">München</subfield><subfield code="b">Musterverlag</subfield><subfield code="c">[2019]</subfield></datafield>
        <datafield tag="490" ind1="0" ind2=" "><subfield code="a">Musterreihe</subfield><subfield code="v">Band 12</subfield></datafield>
        <datafield tag="700" ind1="1" ind2=" "><subfield code="a">Beispiel, Hans</subfield><subfield code="4">trl</subfield></datafield>
        <datafield tag="700" ind1="1" ind2=" "><subfield code="a">Zweite, Vera</subfield><subfield code="4">aut</subfield></datafield></record></recordData></record></records></searchRetrieveResponse>"""
    private val rss = """<?xml version="1.0" encoding="UTF-8"?><rss version="2.0" xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:dcndl="http://ndl.go.jp/dcndl/terms/" xmlns:dcterms="http://purl.org/dc/terms/" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance">
        <channel><title>見本 - 国立国会図書館サーチ OpenSearch</title><item><title>見本の本</title><link>https://ndlsearch.ndl.go.jp/books/R100000002-I000000000001</link><author>見本太郎 著</author>
        <description><![CDATA[<p>見本社,2004.3</p><ul><li>タイトル： 見本の本</li><li>著者： 見本太郎 著</li></ul>]]></description>
        <dc:title>見本の本</dc:title><dcndl:titleTranscription>ミホン ノ ホン</dcndl:titleTranscription><dc:creator>見本, 太郎, 1867-1916</dc:creator><dc:creator>見本次郎 訳</dc:creator><dc:creator>見本三郎 [絵]</dc:creator><dcndl:creatorTranscription>ミホン, タロウ</dcndl:creatorTranscription><dcndl:seriesTitle>見本文庫</dcndl:seriesTitle>
        <dc:publisher>見本社</dc:publisher><dcterms:issued xsi:type="dcterms:W3CDTF">2004.3</dcterms:issued><dc:identifier xsi:type="dcndl:JPNO">20000001</dc:identifier><dc:identifier xsi:type="dcndl:ISBN">4-00-310101-4</dc:identifier></item></channel></rss>"""

    @Test fun theAnswersOfTheCatalogues() {
        val a = Lookup.parse(Source.OPEN_LIBRARY, byNumber).single()
        assertEquals("A made-up book", a.meta.title); assertEquals("and its sequel", a.meta.subtitle); assertEquals(listOf("Anna Vzorná"), a.meta.authors)
        assertEquals(2003, a.meta.year); assertEquals("Vzor Press", a.meta.publisher); assertEquals("ces", a.meta.language); assertEquals("9780306406157", a.meta.isbn)
        assertEquals("Made-up classics", a.meta.series); assertTrue(a.meta.description.startsWith("A book that \"is\" not."))
        assertEquals("https://covers.openlibrary.org/b/id/123456-L.jpg", a.cover); assertEquals("https://openlibrary.org/books/OL1M/A_made_up_book", a.page)
        val s = Lookup.parse(Source.OPEN_LIBRARY, bySearch)
        assertEquals(2, s.size); assertEquals(listOf("Anna Vzorná", "Bořek Vzorný"), s[0].meta.authors); assertEquals(1999, s[0].meta.year); assertEquals("eng", s[0].meta.language)
        assertEquals("", s[1].meta.language); assertEquals("https://covers.openlibrary.org/b/id/77-L.jpg", s[0].cover)
        val d = Lookup.parse(Source.DNB, marc).single()
        assertEquals("Das erfundene Buch", d.meta.title); assertEquals("Roman & Nachwort", d.meta.subtitle); assertEquals(listOf("Erika Muster", "Vera Zweite"), d.meta.authors)
        assertEquals(2019, d.meta.year); assertEquals("Musterverlag", d.meta.publisher); assertEquals("deu", d.meta.language); assertEquals("9783161484100", d.meta.isbn)
        assertEquals("Musterreihe", d.meta.series); assertEquals("12", d.meta.seriesIndex); assertEquals("https://d-nb.info/1234567890", d.page)
        val n = Lookup.parse(Source.NDL, rss).single()
        assertEquals("見本の本", n.meta.title); assertEquals(listOf("見本太郎"), n.meta.authors); assertEquals("見本社", n.meta.publisher); assertEquals(2004, n.meta.year)
        assertEquals("見本文庫", n.meta.series); assertEquals("9784003101018", n.meta.isbn); assertTrue(n.page.startsWith("https://ndlsearch.ndl.go.jp/books/"))
        // Who translated or drew is no author, and the feed's own summary of the record is no description of the book.
        assertEquals("", n.meta.description)
        val o = Lookup.parse(Source.OPENBD, onix)
        assertEquals(2, o.size)
        assertEquals("見本の本", o[0].meta.title); assertEquals("副題つき", o[0].meta.subtitle); assertEquals(listOf("見本太郎"), o[0].meta.authors); assertEquals("見本社", o[0].meta.publisher)
        assertEquals(2004, o[0].meta.year); assertEquals("2004-03-05", o[0].meta.date); assertEquals("見本文庫", o[0].meta.series); assertEquals("9784003101018", o[0].meta.isbn); assertEquals("jpn", o[0].meta.language)
        assertEquals("出版社による長い紹介。", o[0].meta.description); assertEquals("https://cover.openbd.jp/9784003101018.jpg", o[0].cover)
        // A record that says little: the summary stands in, and one name alone is the author whatever the role.
        assertEquals("もう一冊", o[1].meta.title); assertEquals("その続き", o[1].meta.subtitle); assertEquals(listOf("見本花子"), o[1].meta.authors); assertEquals(1999, o[1].meta.year); assertEquals("", o[1].cover)
        // A number openBD does not know comes back as "null".
        assertTrue(Lookup.parse(Source.OPENBD, "[null]").isEmpty())
        assertTrue(Lookup.parse(Source.DNB, "<searchRetrieveResponse><numberOfRecords>0</numberOfRecords><records/></searchRetrieveResponse>").isEmpty())
    }

    private val onix = """[{"onix": {"RecordReference": "9784003101018", "DescriptiveDetail": {"TitleDetail": {"TitleType": "01", "TitleElement": {"TitleElementLevel": "01",
        "TitleText": {"collationkey": "ミホン ノ ホン", "content": "見本の本"}, "Subtitle": {"collationkey": "", "content": "副題つき"}}},
        "Contributor": [{"SequenceNumber": "1", "ContributorRole": ["A01"], "PersonName": {"content": "見本, 太郎, 1867-1916", "collationkey": "ミホン, タロウ"}},
        {"SequenceNumber": "2", "ContributorRole": ["B06"], "PersonName": {"content": "見本 次郎"}}], "Language": [{"LanguageRole": "01", "LanguageCode": "jpn"}],
        "Collection": {"CollectionType": "10", "TitleDetail": {"TitleType": "01", "TitleElement": [{"TitleElementLevel": "02", "TitleText": {"collationkey": "", "content": "見本文庫"}}]}}},
        "CollateralDetail": {"TextContent": [{"TextType": "02", "Text": "短い紹介。"}, {"TextType": "03", "Text": "出版社による長い紹介。"}, {"TextType": "04", "Text": "目次"}]},
        "PublishingDetail": {"Imprint": {"ImprintName": "見本社"}, "PublishingDate": [{"PublishingDateRole": "01", "Date": "20040305"}]}},
        "summary": {"isbn": "9784003101018", "title": "見本の本", "volume": "", "series": "見本文庫", "publisher": "見本社", "pubdate": "20040305", "cover": "https://cover.openbd.jp/9784003101018.jpg", "author": "見本太郎／著"}},
        null,
        {"onix": {"DescriptiveDetail": {"Contributor": {"ContributorRole": ["B01"], "PersonName": {"content": "見本, 花子"}}}}, "summary": {"isbn": "9784003101025", "title": "もう一冊 : その続き", "pubdate": "1999", "cover": "", "author": ""}}]"""

    @Test fun whatIsAskedAndHowItEnds() {
        val asked = java.util.Collections.synchronizedList(ArrayList<String>())
        val answers = Lookup.run(Query("0-306-40615-2", "A made-up book", "Anna Vzorná"), Source.entries, get = { url ->
            asked.add(url)
            when {
                "api/books" in url -> Reply(200, "{}".toByteArray())          // the number is not known: the title is asked next
                "search.json" in url -> Reply(200, bySearch.toByteArray())
                "dnb" in url -> Reply(503, ByteArray(0))
                else -> Reply(0, ByteArray(0), "timeout")
            }
        })
        assertEquals(Source.entries, answers.map { it.source })
        assertEquals(2, answers[0].found.size); assertEquals("", answers[0].trouble)
        assertTrue(answers[1].found.isEmpty()); assertEquals("http 503", answers[1].trouble)
        assertEquals("timeout", answers[2].trouble)
        assertTrue(asked.any { it == "https://api.openbd.jp/v1/get?isbn=9780306406157" })
        // openBD knows a book by its number alone: without one it is not asked, and says why.
        val unnumbered = Lookup.run(Query("", "A made-up book", ""), listOf(Source.OPENBD), get = { error("nothing is asked") })
        assertEquals(Lookup.NEEDS_ISBN, unnumbered.single().trouble)
        // Nothing goes out but the number, the title and the author.
        assertTrue(asked.any { it == "https://openlibrary.org/api/books?bibkeys=ISBN:9780306406157&format=json&jscmd=details" })
        assertTrue(asked.any { it.startsWith("https://openlibrary.org/search.json?title=A%20made-up%20book&author=Anna%20Vzorn%C3%A1&") })
        assertTrue(asked.any { it.endsWith("query=num%3D9780306406157") } && asked.any { it.contains("query=tit%3D%22A%20made-up%20book%22%20and%20per%3D%22Anna%20Vzorn%C3%A1%22") })
        assertTrue(asked.any { it == "https://ndlsearch.ndl.go.jp/api/opensearch?cnt=5&isbn=9780306406157" })
        assertTrue(Lookup.run(Query("", "", "Anna"), Source.entries, get = { error("nothing is asked") }).isEmpty())
    }
}
