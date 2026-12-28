package shiroikuma.sehon.core

import java.io.ByteArrayInputStream
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.xml.sax.ErrorHandler
import org.xml.sax.InputSource
import org.xml.sax.SAXException
import org.xml.sax.SAXParseException
import shiroikuma.sehon.core.epub.EpubWriter

/** Made-up EPUBs for the tests: no book of the library stands in the repository. */
object EpubFixtures {
    const val CSS = """@font-face { font-family: "Body Serif"; src: url(fonts/body.ttf); }
@font-face { font-family: "Display"; src: url(fonts/display.ttf); }
body { font-family: "Body Serif", serif; font-size: 12pt; color: #000000; background-color: #ffffff; margin: 2em; line-height: 1.4; }
p { text-align: justify; text-indent: 1em; margin: 0; font-family: "Body Serif", serif !important; }
h1 { font-family: "Display", sans-serif; font-size: 24pt; color: #1a1a1a; text-align: center; }
.box { background-color: #dde6f0; font-family: "Display"; padding: 1em; }
.warn { color: #8b0000; }
.small { font-size: 9pt; }
.drop { float: left; font-size: 3em; font-family: "Display"; }
"""

    private fun chapter(title: String, body: String): String = """<?xml version="1.0" encoding="iso-8859-1"?>
<!DOCTYPE html PUBLIC "-//W3C//DTD XHTML 1.1//EN" "http://www.w3.org/TR/xhtml11/DTD/xhtml11.dtd">
<html xmlns="http://www.w3.org/1999/xhtml"><head><title>$title</title><link rel="stylesheet" type="text/css" href="style.css"/></head>
<body bgcolor="#ffffff">
$body
</body></html>
"""

    private const val SENTENCE = "The quick brown fox jumps over the lazy dog near the old mill&nbsp;by the river, and nothing else happens at all. "

    /** A paragraph of about [bytes] bytes. */
    private val parsers = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = true
        isValidating = false
        setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false)
        setFeature("http://xml.org/sax/features/external-general-entities", false)
        setFeature("http://xml.org/sax/features/external-parameter-entities", false)
    }

    /**
     * Whether [bytes] are XML as a strict program reads it — Calibre, for one. The code under
     * test reads tolerantly and would take its own broken output back without a word.
     */
    fun wellFormed(bytes: ByteArray): Boolean = try {
        parsers.newDocumentBuilder().apply {
            setEntityResolver { _, _ -> InputSource(ByteArrayInputStream(ByteArray(0))) }
            setErrorHandler(object : ErrorHandler {
                override fun warning(e: SAXParseException) = Unit
                override fun error(e: SAXParseException) = Unit
                override fun fatalError(e: SAXParseException) { throw e }
            })
        }.parse(ByteArrayInputStream(bytes))
        true
    } catch (e: SAXException) { false }

    fun paragraph(bytes: Int, more: String = ""): String = "<p>" + more + SENTENCE.repeat(maxOf(1, bytes / SENTENCE.length)).trim() + "</p>\n"

    /**
     * A book of version 2 — or, with [three], of version 3 — with a flat table of contents: a first chapter with a note and its call,
     * a second one of about [large] bytes with three headings the contents lead to, and fonts, a
     * cover and a sheet that does everything the normaliser undoes.
     */
    fun book(file: File, large: Int = 150_000, locked: Boolean = false, three: Boolean = false): File {
        val one = chapter("One", """<h1 id="c1">Chapter one</h1>
<p><span class="drop">O</span>nce there was a call<a id="r1" href="one.xhtml#n1"><sup>1</sup></a> in a sentence.</p>
<div style="font-family: 'Body Serif'; text-align: justify">A paragraph that is a division, <font color="#000000" face="Arial">with old markup</font> in it.</div>
<div class="box"><p class="warn">A warning in a box.</p></div>
<p class="small">Small print.</p>
<a id="empty"/>
<hr/>
<hr class="rule"> </hr>
<p>A line<br></br>and the next.</p>
<table><col width="10"> </col><col width="20"><tr><td>A cell</td></tr></col></table>
<p id="n1"><a href="#r1">1</a> The note itself, short enough.</p>""")
        val part = large / 3
        val two = chapter("Two", buildString {
            for (k in 1..3) {
                append("<h1 id=\"s$k\">Section $k</h1>\n")
                var done = 0
                while (done < part) { append(paragraph(1800)); done += 1800 }
            }
            append("<p><a href=\"one.xhtml#c1\">Back to the start</a> and <a href=\"#s2\">to the second section</a>.</p>\n")
        })
        val opf = """<?xml version="1.0" encoding="UTF-8"?>
<package xmlns="http://www.idpf.org/2007/opf" version="2.0" unique-identifier="uid">
<metadata xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:opf="http://www.idpf.org/2007/opf">
<dc:title>An Old Title</dc:title><dc:creator opf:role="aut">Somebody Else</dc:creator><dc:language>en</dc:language>
<dc:identifier id="uid">urn:uuid:00000000-0000-4000-8000-000000000001</dc:identifier><dc:rights>Kept as it is</dc:rights>
<meta name="cover" content="cover-image"/>
</metadata>
<manifest>
<item id="ncx" href="toc.ncx" media-type="application/x-dtbncx+xml"/>
<item id="css" href="style.css" media-type="text/css"/>
<item id="one" href="one.xhtml" media-type="application/xhtml+xml"/>
<item id="two" href="two.xhtml" media-type="application/xhtml+xml"/>
<item id="cover-image" href="cover.jpg" media-type="image/jpeg"/>
<item id="f1" href="fonts/body.ttf" media-type="application/x-font-ttf"/>
<item id="f2" href="fonts/display.ttf" media-type="application/x-font-ttf"/>
</manifest>
<spine toc="ncx"><itemref idref="one"/><itemref idref="two"/></spine>
</package>
"""
        // A package of version 3 as Calibre writes it: what is said of an entry stands in a "meta" with content.
        val opf3 = opf.replace("version=\"2.0\"", "version=\"3.0\" prefix=\"calibre: https://calibre-ebook.com\"").replace(
            Regex("<dc:title>.*<dc:language>en</dc:language>"),
            "<dc:title id=\"t1\">An Old Title</dc:title><dc:creator id=\"c1\">Somebody Else</dc:creator><dc:contributor id=\"ed\">An Editor</dc:contributor><dc:language>en</dc:language>",
        ).replace("<meta name=\"cover\"", """<meta refines="#t1" property="title-type">main</meta>
<meta property="role" refines="#c1" scheme="marc:relators">aut</meta>
<meta property="file-as" refines="#c1">Else, Somebody</meta>
<meta property="role" refines="#ed" scheme="marc:relators">edt</meta>
<meta property="dcterms:modified">2020-01-01T00:00:00Z</meta>
<meta property="belongs-to-collection" id="col">An Old Series</meta>
<meta refines="#col" property="group-position">7</meta>
<meta property="calibre:user_metadata">{"#kept": {"value": 1}}</meta>
<meta name="cover"""")
        val ncx = """<?xml version="1.0" encoding="UTF-8"?>
<ncx xmlns="http://www.daisy.org/z3986/2005/ncx/" version="2005-1"><head><meta name="dtb:uid" content="x"/></head><docTitle><text>An Old Title</text></docTitle>
<navMap>
<navPoint id="a" playOrder="1"><navLabel><text>Chapter one</text></navLabel><content src="one.xhtml#c1"/></navPoint>
<navPoint id="b" playOrder="2"><navLabel><text>Section 1</text></navLabel><content src="two.xhtml#s1"/></navPoint>
<navPoint id="c" playOrder="3"><navLabel><text>Section 2</text></navLabel><content src="two.xhtml#s2"/></navPoint>
<navPoint id="d" playOrder="4"><navLabel><text>Section 3</text></navLabel><content src="two.xhtml#s3"/></navPoint>
</navMap></ncx>
"""
        EpubWriter(file).use { w ->
            w.put("META-INF/container.xml", EpubWriter.container("OEBPS/content.opf"))
            if (locked) w.put("META-INF/encryption.xml", """<encryption xmlns="urn:oasis:names:tc:opendocument:xmlns:container" xmlns:enc="http://www.w3.org/2001/04/xmlenc#">
<enc:EncryptedData><enc:EncryptionMethod Algorithm="http://www.w3.org/2001/04/xmlenc#aes128-cbc"/><enc:CipherData><enc:CipherReference URI="OEBPS/one.xhtml"/></enc:CipherData></enc:EncryptedData></encryption>""")
            w.put("OEBPS/content.opf", if (three) opf3 else opf)
            w.put("OEBPS/toc.ncx", ncx)
            w.put("OEBPS/style.css", CSS)
            w.put("OEBPS/one.xhtml", one)
            w.put("OEBPS/two.xhtml", two)
            w.put("OEBPS/cover.jpg", byteArrayOf(-1, -40, -1, -32, 0, 16, 74, 70, 73, 70, 0, 1, -1, -39))
            w.put("OEBPS/fonts/body.ttf", ByteArray(64) { it.toByte() })
            w.put("OEBPS/fonts/display.ttf", ByteArray(64) { (it * 3).toByte() })
        }
        return file
    }
}
