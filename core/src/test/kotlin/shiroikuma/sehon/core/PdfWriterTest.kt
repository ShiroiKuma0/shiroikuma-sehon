package shiroikuma.sehon.core

import java.io.File
import java.time.ZonedDateTime
import org.junit.Test
import shiroikuma.sehon.core.meta.BookMeta
import shiroikuma.sehon.core.pdf.PdfAppend
import shiroikuma.sehon.core.pdf.PdfAppendFailed
import shiroikuma.sehon.core.pdf.PdfDocument
import shiroikuma.sehon.core.pdf.PdfJoined
import shiroikuma.sehon.core.pdf.PdfMeta
import shiroikuma.sehon.core.pdf.PdfProblem
import shiroikuma.sehon.core.pdf.PdfString
import shiroikuma.sehon.core.pdf.PdfText
import shiroikuma.sehon.core.pdf.PdfTrouble
import shiroikuma.sehon.core.pdf.PdfWriter
import shiroikuma.sehon.core.pdf.Xmp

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

    /** The tags alone: the title, the authors and the rest of what the file says stay to the letter, in the dictionary and in the block. */
    @Test
    fun theTagsAloneLeaveTheRestOfTheMetadata() {
        for ((name, pdf) in listOf("classic" to PdfFixtures.classic(), "streamed" to PdfFixtures.streamed(), "with a block" to PdfFixtures.classic(xmp = true))) {
            // The book is written once with everything, as a form would; then tags are added to it.
            val first = pdf + PdfWriter.update(PdfBytes(pdf), book, now).tail
            val later = now.plusDays(3)
            val second = first + PdfWriter.update(PdfBytes(first), BookMeta(tags = listOf("history", "Essays", "čeština", "静か")), later, tagsOnly = true).tail
            assertTrue(second.copyOf(first.size).contentEquals(first))
            val document = PdfDocument(PdfBytes(second))
            val info = document.info()!!.second
            fun text(key: String) = (info[key] as? PdfString)?.let { PdfText.decode(it.bytes) }
            assertEquals("Tichý přístav, the; Polní zápisky 静かな港", text("Title"), name)
            assertEquals("Ann Example & Bořek Vzorný", text("Author"), name)
            assertEquals("Essays, history, čeština, 静か", text("Keywords"), name)
            assertEquals("D:20261230153000+01'00'", text("ModDate"), name)
            val read = PdfMeta.parseXmp(document.xmp()!!.decodeToString())
            assertEquals("Tichý přístav, the; Polní zápisky 静かな港", read.title, name)
            assertEquals(book.authors, read.authors, name)
            assertEquals(listOf("Essays", "history", "čeština", "静か"), read.tags, name)
            assertEquals("ces", read.language, name); assertEquals("Vzor & syn", read.publisher, name); assertEquals("Přístavy", read.series, name); assertEquals("9788000000008", read.isbn, name)
        }
        // A file that has said nothing of itself yet gets its tags, and no title.
        val bare = PdfFixtures.classic(info = false)
        val tagged = bare + PdfWriter.update(PdfBytes(bare), BookMeta(tags = listOf("history")), now, tagsOnly = true).tail
        val document = PdfDocument(PdfBytes(tagged))
        assertEquals("history", (document.info()!!.second["Keywords"] as PdfString).let { PdfText.decode(it.bytes) })
        assertEquals(null, document.info()!!.second["Title"])
        assertEquals(listOf("history"), PdfMeta.parseXmp(document.xmp()!!.decodeToString()).tags)
        assertEquals("", PdfMeta.parseXmp(document.xmp()!!.decodeToString()).title)
    }

    /** Tags appended to a file where it lies: the file keeps its bytes and gets the update behind them; a file that cannot be written is, to the byte, what it was. */
    @Test
    fun tagsAreAppendedInPlace() {
        for ((name, pdf) in listOf("classic" to PdfFixtures.classic(), "streamed" to PdfFixtures.streamed(), "hybrid" to PdfFixtures.hybrid(), "linearised" to PdfFixtures.linearised()) + listOf("rc4-40", "rc4-128", "aes-128", "aes-256", "aes-256-packed").map { "restricted-$it" to javaClass.getResourceAsStream("/pdf/restricted-$it.pdf")!!.readBytes() }) {
            val file = File.createTempFile("sehon-append", ".pdf")
            try {
                file.writeBytes(pdf)
                val before = PdfMeta.of(PdfDocument(PdfBytes(pdf)))
                java.io.RandomAccessFile(file, "rw").use { raf ->
                    val done = PdfAppend.run(raf.channel, raf.channel, now, tagsOnly = true) { has -> assertEquals(before.tags, has.tags, name); BookMeta(tags = has.tags + listOf("history", "静か")) }
                    assertEquals(pdf.size + done!!.bytes, file.length().toInt(), name)
                }
                val whole = file.readBytes()
                assertTrue(whole.copyOf(pdf.size).contentEquals(pdf))
                val after = PdfMeta.of(PdfDocument(PdfBytes(whole)))
                assertEquals((before.tags + listOf("history", "静か")).map { it.lowercase() }.toSet(), after.tags.map { it.lowercase() }.toSet(), name)
                assertEquals(before.title, after.title, name); assertEquals(before.authors, after.authors, name)

                // Nothing to add: nothing is written.
                java.io.RandomAccessFile(file, "rw").use { raf -> assertEquals(null, PdfAppend.run(raf.channel, raf.channel, now, tagsOnly = true) { null }) }
                assertTrue(file.readBytes().contentEquals(whole))

                // A file that cannot be written to: the failure says that the file is whole, and it is.
                java.io.FileInputStream(file).use { input ->
                    val failed = runCatching { PdfAppend.run(input.channel, input.channel, now, tagsOnly = true) { BookMeta(tags = listOf("more")) } }.exceptionOrNull()
                    assertTrue(failed is PdfAppendFailed && failed.whole)
                }
                assertTrue(file.readBytes().contentEquals(whole))

                // A writing that breaks off halfway: the file is cut back to what it was.
                java.io.RandomAccessFile(file, "rw").use { raf ->
                    val failed = runCatching { PdfAppend.run(raf.channel, Halfway(raf.channel), now, tagsOnly = true) { BookMeta(tags = listOf("more")) } }.exceptionOrNull()
                    assertTrue(failed is PdfAppendFailed && failed.whole)
                }
                assertTrue(file.readBytes().contentEquals(whole))
            } finally { file.delete() }
        }
        // A file that needs a password is refused before anything is written.
        val locked = File.createTempFile("sehon-append", ".pdf")
        try {
            locked.writeBytes(PdfFixtures.encrypted())
            java.io.RandomAccessFile(locked, "rw").use { raf ->
                assertTrue(runCatching { PdfAppend.run(raf.channel, raf.channel, now, tagsOnly = true) { BookMeta(tags = listOf("more")) } }.exceptionOrNull() is PdfProblem)
            }
            assertTrue(locked.readBytes().contentEquals(PdfFixtures.encrypted()))
        } finally { locked.delete() }
    }

    /** A block that is no XML for a known slip of its writer is set right and kept: nothing it says is given up, for the tags alone or for a save from the form. */
    @Test
    fun aFaultyBlockIsSetRightAndKept() {
        val stamp = "2026-12-27T15:30:00+01:00"
        fun block(inner: String, behind: ByteArray = ByteArray(0)) =
            ("<?xpacket begin=\"\uFEFF\" id=\"W5M0MpCehiHzreSzNTczkc9d\"?>\n<x:xmpmeta xmlns:x=\"adobe:ns:meta/\"><rdf:RDF xmlns:rdf=\"http://www.w3.org/1999/02/22-rdf-syntax-ns#\">\n$inner\n</rdf:RDF></x:xmpmeta>\n").toByteArray(Charsets.UTF_8) + behind
        val unbound = block("<rdf:Description rdf:about=\"\" xmlns:xap=\"http://ns.adobe.com/xap/1.0/\" xmlns:dc=\"http://purl.org/dc/elements/1.1/\"><xmp:CreatorTool>Sázecí stroj 3</xmp:CreatorTool><dc:title><rdf:Alt><rdf:li xml:lang=\"x-default\">Tichý přístav</rdf:li></rdf:Alt></dc:title><stEvt:when>2020</stEvt:when></rdf:Description>")
        val whole = "<rdf:Description rdf:about=\"\" xmlns:xmp=\"http://ns.adobe.com/xap/1.0/\" xmlns:dc=\"http://purl.org/dc/elements/1.1/\"><xmp:CreatorTool>Sázecí stroj 3</xmp:CreatorTool><dc:title><rdf:Alt><rdf:li xml:lang=\"x-default\">Tichý přístav</rdf:li></rdf:Alt></dc:title></rdf:Description>"
        val padded = block(whole, "          ".toByteArray() + byteArrayOf(0xA0.toByte()) + "<?xpacket end=\"w\"?>".toByteArray())
        val trailing = block(whole, "<?xpacket end=\"w\"?>".toByteArray() + ByteArray(300) + byteArrayOf(0x2D, 0x37, 0xF0.toByte(), 0x9D.toByte(), 0x58))
        // A byte that is no UTF-8 in front of a name: the half of a byte-order mark.
        val stray = block(whole).let { b -> val at = String(b, Charsets.ISO_8859_1).indexOf("S\u00C3\u00A1zec"); b.copyOf(at) + byteArrayOf(0xFE.toByte()) + b.copyOfRange(at, b.size) }
        for ((name, old) in listOf("unbound" to unbound, "padded" to padded, "trailing" to trailing, "stray" to stray)) {
            // As it stands, the block is no XML.
            assertTrue(runCatching { EpubFixtures.wellFormed(old.copyOfRange(old.indexOfFirst { it == '<'.code.toByte() }, old.size)) }.getOrDefault(false) != true)
            val tagged = Xmp.merge(old, BookMeta(tags = listOf("history")), stamp, tagsOnly = true)
            assertTrue(tagged != null)
            val text = tagged!!.decodeToString()
            assertTrue("Sázecí stroj 3" in text)
            assertEquals("Tichý přístav", PdfMeta.parseXmp(text).title, name)
            assertEquals(listOf("history"), PdfMeta.parseXmp(text).tags, name)
            // A save from the form keeps what it does not own, too.
            val saved = Xmp.merge(old, book, stamp)!!.decodeToString()
            assertTrue("Sázecí stroj 3" in saved)
            assertEquals(book.authors, PdfMeta.parseXmp(saved).authors, name)
        }
        // References to signs that XML does not have, behind a stray byte — a string in UTF-16 that its writer did not understand: they go, the letters stay.
        val zeros = block(whole).let { b -> val at = String(b, Charsets.ISO_8859_1).indexOf("S\u00C3\u00A1zec"); b.copyOf(at) + byteArrayOf(0xFE.toByte()) + "&#0;&#0;&#1;&#x0;&#38;".toByteArray() + b.copyOfRange(at, b.size) }
        val read = Xmp.merge(zeros, BookMeta(tags = listOf("history")), stamp, tagsOnly = true)!!.decodeToString()
        val tool = Regex("<xmp:CreatorTool[^>]*>(.*?)</xmp:CreatorTool>").find(read)!!.groupValues[1]
        assertEquals("þ&amp;Sázecí stroj 3", tool.replace("&#38;", "&amp;"))
        assertEquals("Tichý přístav", PdfMeta.parseXmp(read).title)
        // A name that is no ASCII, which Android's reader refuses: it goes through as a stand-in and comes out as it was.
        val named = block("<rdf:Description rdf:about=\"\" xmlns:pdfx=\"http://ns.adobe.com/pdfx/1.3/\"><pdfx:Vzorↂ002CSyn>ano ↂ</pdfx:Vzorↂ002CSyn></rdf:Description>")
        val standIn = Xmp.mended(named)!!.decodeToString()
        assertTrue("<pdfx:Vzor_skU2182_002CSyn>ano ↂ</pdfx:Vzor_skU2182_002CSyn>" in standIn)
        assertTrue(Regex("<pdfx:Vzorↂ002CSyn[^>]*>ano ↂ</pdfx:Vzorↂ002CSyn>").containsMatchIn(Xmp.merge(named, BookMeta(tags = listOf("history")), stamp, tagsOnly = true)!!.decodeToString()))
        assertTrue("2020" in Xmp.merge(unbound, BookMeta(tags = listOf("history")), stamp, tagsOnly = true)!!.decodeToString())
        // A prefix nobody knows cannot be set right: the tags alone are then not written, and the form writes its block anew.
        val unknown = block("<rdf:Description rdf:about=\"\"><zzz:thing>1</zzz:thing></rdf:Description>")
        assertEquals(null, Xmp.merge(unknown, BookMeta(tags = listOf("history")), stamp, tagsOnly = true))
        assertTrue(Xmp.merge(unknown, book, stamp) != null)
    }

    /** A channel that writes forty bytes of what it is given and then fails, as a full disk would; everything else is the [real] channel's. */
    private class Halfway(private val real: java.nio.channels.FileChannel) : java.nio.channels.FileChannel() {
        override fun write(src: java.nio.ByteBuffer, position: Long): Int {
            val part = src.duplicate().apply { limit(position() + 40) }
            real.write(part, position)
            throw java.io.IOException("no space left")
        }
        override fun truncate(size: Long): java.nio.channels.FileChannel { real.truncate(size); return this }
        override fun force(metaData: Boolean) = real.force(metaData)
        override fun size(): Long = real.size()
        override fun read(dst: java.nio.ByteBuffer, position: Long): Int = real.read(dst, position)
        override fun read(dst: java.nio.ByteBuffer): Int = throw UnsupportedOperationException()
        override fun read(dsts: Array<out java.nio.ByteBuffer>, offset: Int, length: Int): Long = throw UnsupportedOperationException()
        override fun write(src: java.nio.ByteBuffer): Int = throw UnsupportedOperationException()
        override fun write(srcs: Array<out java.nio.ByteBuffer>, offset: Int, length: Int): Long = throw UnsupportedOperationException()
        override fun position(): Long = real.position()
        override fun position(newPosition: Long): java.nio.channels.FileChannel = throw UnsupportedOperationException()
        override fun transferTo(position: Long, count: Long, target: java.nio.channels.WritableByteChannel): Long = throw UnsupportedOperationException()
        override fun transferFrom(src: java.nio.channels.ReadableByteChannel, position: Long, count: Long): Long = throw UnsupportedOperationException()
        override fun map(mode: MapMode, position: Long, size: Long): java.nio.MappedByteBuffer = throw UnsupportedOperationException()
        override fun lock(position: Long, size: Long, shared: Boolean): java.nio.channels.FileLock = throw UnsupportedOperationException()
        override fun tryLock(position: Long, size: Long, shared: Boolean): java.nio.channels.FileLock = throw UnsupportedOperationException()
        override fun implCloseChannel() {}
    }
}
