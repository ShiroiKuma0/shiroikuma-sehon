package shiroikuma.sehon.core

import java.io.File
import java.time.ZonedDateTime
import org.junit.Test
import shiroikuma.sehon.core.meta.BookMeta
import shiroikuma.sehon.core.pdf.PdfDocument
import shiroikuma.sehon.core.pdf.PdfJoined
import shiroikuma.sehon.core.pdf.PdfMeta
import shiroikuma.sehon.core.pdf.PdfProblem
import shiroikuma.sehon.core.pdf.PdfString
import shiroikuma.sehon.core.pdf.PdfText
import shiroikuma.sehon.core.pdf.PdfTrouble
import shiroikuma.sehon.core.pdf.PdfWriter

private fun <T> assertEquals(expected: T, actual: T, message: String? = null) = org.junit.Assert.assertEquals(message, expected, actual)
private fun assertTrue(value: Boolean) = org.junit.Assert.assertTrue(value)
private fun assertFalse(value: Boolean) = org.junit.Assert.assertFalse(value)
private inline fun <reified E : Throwable> assertFailsWith(block: () -> Unit): E {
    try { block() } catch (e: Throwable) { if (e is E) return e else throw e }
    throw AssertionError("nothing was thrown")
}

class PdfWriterTest {
    private val now = ZonedDateTime.parse("2026-12-27T15:30:00+01:00")
    private val book = BookMeta(
        title = "Tichý přístav, the", subtitle = "polní zápisky 静かな港", authors = listOf("Ann Example", "Bořek Vzorný"), tags = listOf("history", "Essays", "čeština"),
        language = "ces", year = 2024, date = "2024-05-17", publisher = "Vzor & syn", series = "Přístavy", seriesIndex = "2", isbn = "978-80-00-00000-8",
        description = "First line.\nSecond line & “more”.",
    )

    /** Writes [book] into [pdf], reads the result back, and hands out the whole new file. */
    private fun roundTrip(pdf: ByteArray, name: String, stream: Boolean): ByteArray {
        val source = PdfBytes(pdf)
        val update = PdfWriter.update(source, book, now)
        val whole = pdf + update.tail
        // The result starts with the original bytes.
        assertTrue(whole.copyOf(pdf.size).contentEquals(pdf))
        System.getProperty("sehon.pdf.out")?.let { File(it).apply { mkdirs() }.resolve("$name.pdf").writeBytes(whole) }

        val document = PdfDocument(PdfBytes(whole))
        assertEquals(stream, document.streamStyle, name)
        val info = document.info()!!.second
        fun text(key: String) = (info[key] as? PdfString)?.let { PdfText.decode(it.bytes) }
        assertEquals("Tichý přístav, the; Polní zápisky 静かな港", text("Title"), name)
        assertEquals("Ann Example & Bořek Vzorný", text("Author"), name)
        assertEquals("Essays, history, čeština", text("Keywords"), name)
        assertEquals("D:20261227153000+01'00'", text("ModDate"), name)

        val read = PdfMeta.parseXmp(document.xmp()!!.decodeToString())
        assertEquals("Tichý přístav, the; Polní zápisky 静かな港", read.title, name)
        assertEquals(book.authors, read.authors, name)
        assertEquals(listOf("Essays", "history", "čeština"), read.tags, name)
        assertEquals("ces", read.language, name)
        assertEquals(2024, read.year, name)
        assertEquals("2024-05-17", read.date, name)
        assertEquals("Vzor & syn", read.publisher, name)
        assertEquals("Přístavy", read.series, name)
        assertEquals("2", read.seriesIndex, name)
        assertEquals("9788000000008", read.isbn, name)
        assertEquals("First line.\nSecond line & “more”.", read.description, name)
        // The pages are still found.
        assertEquals("Pages", (document.resolve(document.catalog().second["Pages"]) as shiroikuma.sehon.core.pdf.PdfDict).let { (it["Type"] as shiroikuma.sehon.core.pdf.PdfName).name }, name)
        return whole
    }

    @Test
    fun classicTable() {
        val whole = roundTrip(PdfFixtures.classic(), "classic", stream = false)
        val document = PdfDocument(PdfBytes(whole))
        // What the form does not speak of stays.
        assertEquals("The maker 1.0", PdfText.decode((document.info()!!.second["Producer"] as PdfString).bytes))
        // The first half of the identifier stays, the second is new.
        val id = (document.trailer["ID"] as shiroikuma.sehon.core.pdf.PdfArray).items.map { (it as PdfString).bytes.toList() }
        assertEquals((1..16).map { it.toByte() }, id[0])
        assertFalse(id[1] == id[0])
    }

    @Test
    fun withoutInfo() { roundTrip(PdfFixtures.classic(info = false), "no-info", stream = false) }

    @Test
    fun withoutFinalNewline() { roundTrip(PdfFixtures.classic(newlineAtEnd = false), "no-newline", stream = false) }

    @Test
    fun bytesBeforeTheHeader() { roundTrip(PdfFixtures.shifted(), "shifted", stream = false) }

    @Test
    fun tableThatIsAStream() { roundTrip(PdfFixtures.streamed(), "stream", stream = true) }

    @Test
    fun bothTables() { roundTrip(PdfFixtures.hybrid(), "hybrid", stream = false) }

    @Test
    fun laidOutForTheWeb() { roundTrip(PdfFixtures.linearised(), "linearised", stream = false) }

    @Test
    fun anOldBlockIsKept() {
        val whole = roundTrip(PdfFixtures.classic(xmp = true), "old-xmp", stream = false)
        val xmp = PdfDocument(PdfBytes(whole)).xmp()!!.decodeToString()
        // What the maker wrote about the file stays; what the form owns is there once, and new.
        assertTrue("pdf:Producer=\"The maker 1.0\"" in xmp)
        assertTrue(Regex("<pdfaid:part xmlns:pdfaid=\"http://www.aiim.org/pdfa/ns/id/\">1</pdfaid:part>").containsMatchIn(xmp))
        assertTrue(">application/pdf</dc:format>" in xmp)
        assertFalse("An old title" in xmp)
        assertFalse("2020-01-01" in xmp)
        assertFalse("pdf:Keywords=\"old\"" in xmp)
        assertEquals(1, Regex("<dc:title>").findAll(xmp).count())
        assertEquals(1, Regex("MetadataDate").findAll(xmp).count() / 2)
    }

    @Test
    fun aSecondUpdateOnTheFirst() {
        listOf(PdfFixtures.classic(), PdfFixtures.streamed(), PdfFixtures.hybrid(), PdfFixtures.linearised()).forEachIndexed { i, pdf ->
            val once = roundTrip(pdf, "twice-a-$i", stream = i == 1)
            val twice = roundTrip(once, "twice-b-$i", stream = i == 1)
            // The second update reuses the numbers of the first: the file grows by no object but the new table, where that is one.
            assertEquals(PdfDocument(PdfBytes(once)).size + (if (i == 1) 1 else 0), PdfDocument(PdfBytes(twice)).size)
        }
    }

    @Test
    fun emptyFieldsAreLeftOut() {
        val pdf = PdfFixtures.classic()
        val update = PdfWriter.update(PdfBytes(pdf), BookMeta(title = "Only a title"), now)
        val document = PdfDocument(PdfJoined(PdfBytes(pdf), update.tail))
        val info = document.info()!!.second
        assertEquals("Only a title", PdfText.decode((info["Title"] as PdfString).bytes))
        assertEquals(null, info["Author"])
        assertEquals(null, info["Keywords"])
        val read = PdfMeta.parseXmp(document.xmp()!!.decodeToString())
        assertEquals(emptyList(), read.authors)
        assertEquals(null, read.year)
    }

    /** Files encrypted by another program, with restrictions and no password: read, written to, and still encrypted after. */
    @Test
    fun restrictedFiles() {
        listOf("rc4-40", "rc4-128", "aes-128", "aes-256", "aes-256-packed").forEach { name ->
            val pdf = javaClass.getResourceAsStream("/pdf/restricted-$name.pdf")!!.readBytes()
            val before = PdfDocument(PdfBytes(pdf))
            assertTrue(before.restricted)
            assertEquals(null, before.encryption(), name)
            assertEquals("Old harbour", (before.info()!!.second["Title"] as PdfString).let { PdfText.decode(it.bytes) }, name)
            assertEquals("Old harbour", PdfMeta.parseXmp(before.xmp()!!.decodeToString()).title, name)
            val whole = roundTrip(pdf, "restricted-$name", stream = false)
            val after = PdfDocument(PdfBytes(whole))
            assertTrue(after.restricted)
            // What was written is not readable as it lies in the file.
            assertFalse(String(whole, pdf.size, whole.size - pdf.size, Charsets.ISO_8859_1).contains("Ann Example"))
            // What the file kept beside the title is still there.
            assertEquals("fixture", (after.info()!!.second["Producer"] as PdfString).let { PdfText.decode(it.bytes) }, name)
        }
    }

    /** A file that needs a password is refused, and nothing is read from it. */
    @Test
    fun aPasswordIsNotGuessed() {
        val pdf = javaClass.getResourceAsStream("/pdf/restricted-password.pdf")!!.readBytes()
        val document = PdfDocument(PdfBytes(pdf))
        assertFalse(document.restricted)
        assertEquals(PdfTrouble.ENCRYPTED, document.encryption())
        assertEquals(PdfTrouble.ENCRYPTED, assertFailsWith<PdfProblem> { PdfWriter.update(PdfBytes(pdf), book, now) }.trouble)
    }

    @Test
    fun refused() {
        assertEquals(PdfTrouble.ENCRYPTED, assertFailsWith<PdfProblem> { PdfWriter.update(PdfBytes(PdfFixtures.encrypted()), book, now) }.trouble)
        assertEquals(PdfTrouble.DRM, assertFailsWith<PdfProblem> { PdfWriter.update(PdfBytes(PdfFixtures.locked()), book, now) }.trouble)
        assertEquals(PdfTrouble.DAMAGED, assertFailsWith<PdfProblem> { PdfWriter.update(PdfBytes("no PDF at all".toByteArray()), book, now) }.trouble)
        // A table that is not where the file says.
        val broken = String(PdfFixtures.classic(), Charsets.ISO_8859_1).replace(Regex("startxref\n\\d+"), "startxref\n12").toByteArray(Charsets.ISO_8859_1)
        assertEquals(PdfTrouble.DAMAGED, assertFailsWith<PdfProblem> { PdfWriter.update(PdfBytes(broken), book, now) }.trouble)
    }

    @Test
    fun readForTheForm() {
        val file = File.createTempFile("sehon", ".pdf")
        try {
            file.writeBytes(PdfFixtures.streamed())
            val read = PdfMeta.read(file)!!
            assertEquals("An old title", read.title)
            assertEquals(listOf("Somebody"), read.authors)
        } finally { file.delete() }
    }
}
