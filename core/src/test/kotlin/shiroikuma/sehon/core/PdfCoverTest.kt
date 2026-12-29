package shiroikuma.sehon.core

import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.ZonedDateTime
import javax.imageio.ImageIO
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import shiroikuma.sehon.core.meta.BookMeta
import shiroikuma.sehon.core.pdf.PdfArray
import shiroikuma.sehon.core.pdf.PdfCover
import shiroikuma.sehon.core.pdf.PdfDict
import shiroikuma.sehon.core.pdf.PdfDocument
import shiroikuma.sehon.core.pdf.PdfName
import shiroikuma.sehon.core.pdf.PdfNumber
import shiroikuma.sehon.core.pdf.PdfProblem
import shiroikuma.sehon.core.pdf.PdfRef
import shiroikuma.sehon.core.pdf.PdfString
import shiroikuma.sehon.core.pdf.PdfTrouble
import shiroikuma.sehon.core.pdf.PdfWriter

/** A picture as the first page of a PDF: before the first page, or in its place. */
class PdfCoverTest {
    private val now = ZonedDateTime.parse("2026-12-29T23:00:00+01:00")
    private val book = BookMeta(title = "Tichý přístav", authors = listOf("Ann Example"), language = "ces", year = 2024)

    /** A picture of [width] by [height] dots, in colours or in grey, as a JPEG. */
    private fun jpeg(width: Int = 60, height: Int = 90, grey: Boolean = false): ByteArray {
        val image = BufferedImage(width, height, if (grey) BufferedImage.TYPE_BYTE_GRAY else BufferedImage.TYPE_INT_RGB)
        for (x in 0 until width) for (y in 0 until height) image.setRGB(x, y, if ((x / 10 + y / 10) % 2 == 0) 0x336699 else 0xEEDDCC)
        return ByteArrayOutputStream().also { ImageIO.write(image, "jpg", it) }.toByteArray()
    }

    private fun numbers(value: Any?): List<String> = (value as PdfArray).items.map { (it as PdfNumber).text }

    /** The pages of [document] in their order, by their numbers. */
    private fun pages(document: PdfDocument): List<Int> {
        val out = ArrayList<Int>()
        fun walk(ref: PdfRef) {
            val dict = document.load(ref.number)!!.dict!!
            val kids = document.resolve(dict["Kids"]) as? PdfArray
            if (kids == null) out.add(ref.number) else kids.items.forEach { walk(it as PdfRef) }
        }
        walk(document.catalog().second["Pages"] as PdfRef)
        return out
    }

    private fun made(pdf: ByteArray, cover: PdfCover, name: String): PdfDocument {
        val update = PdfWriter.update(PdfBytes(pdf), book, now, cover = cover)
        val whole = pdf + update.tail
        System.getProperty("sehon.pdf.out")?.let { File(it).apply { mkdirs() }.resolve("cover-$name.pdf").writeBytes(whole) }
        return PdfDocument(PdfBytes(whole))
    }

    @Test fun theShapeOfAJpeg() {
        PdfCover.shape(jpeg())!!.let { assertEquals(60, it.width); assertEquals(90, it.height); assertEquals(3, it.components) }
        PdfCover.shape(jpeg(31, 17, grey = true))!!.let { assertEquals(31, it.width); assertEquals(17, it.height); assertEquals(1, it.components) }
        assertNull(PdfCover.shape(ByteArray(40)))
        assertNull(PdfCover.shape(jpeg().copyOf(12)))
        assertNull(PdfCover.shape("%PDF-1.4 and so on, no picture".toByteArray()))
    }

    @Test fun aCoverInFront() {
        val picture = jpeg()
        val files = listOf("classic" to PdfFixtures.classic(), "xmp" to PdfFixtures.classic(xmp = true), "bare" to PdfFixtures.classic(info = false), "streamed" to PdfFixtures.streamed(), "hybrid" to PdfFixtures.hybrid(), "shifted" to PdfFixtures.shifted())
        for ((name, pdf) in files) {
            val before = pages(PdfDocument(PdfBytes(pdf)))
            val document = made(pdf, PdfCover(picture, replace = false), "front-$name")
            val after = pages(document)
            assertEquals(name, before, after.drop(1))
            val root = document.load((document.catalog().second["Pages"] as PdfRef).number)!!.dict!!
            assertEquals(name, "2", (root["Count"] as PdfNumber).text)
            val page = document.load(after[0])!!.dict!!
            // As wide as the first page, as high as the picture's shape asks.
            assertEquals(name, listOf("0", "0", "200", "300"), numbers(page["MediaBox"]))
            assertEquals(name, listOf("0", "0", "200", "300"), numbers(page["CropBox"]))
            val image = ((page["Resources"] as PdfDict)["XObject"] as PdfDict)["SkCover"] as PdfRef
            val stored = document.load(image.number)!!
            assertEquals(name, "DCTDecode", (stored.dict!!["Filter"] as PdfName).name)
            assertEquals(name, picture.size.toString(), (stored.dict!!["Length"] as PdfNumber).text)
            assertEquals(name, "q 200 0 0 300 0 0 cm /SkCover Do Q", String(document.data(document.load((page["Contents"] as PdfRef).number)!!), Charsets.ISO_8859_1))
            // The metadata went in with it.
            assertEquals(name, "Tichý přístav", shiroikuma.sehon.core.pdf.PdfMeta.of(document).title)
        }
    }

    @Test fun aCoverInPlaceOfTheFirstPage() {
        val picture = jpeg(100, 80, grey = true)
        for ((name, pdf) in listOf("classic" to PdfFixtures.classic(), "streamed" to PdfFixtures.streamed(), "hybrid" to PdfFixtures.hybrid(), "nested" to PdfFixtures.nested())) {
            val before = pages(PdfDocument(PdfBytes(pdf)))
            val document = made(pdf, PdfCover(picture, replace = true), "place-$name")
            // The same pages under the same numbers: whatever names the first page still finds one.
            assertEquals(name, before, pages(document))
            val page = document.load(before[0])!!.dict!!
            assertEquals(name, listOf("0", "0", "200", "160"), numbers(page["MediaBox"]))
            assertEquals(name, "0", (page["Rotate"] as PdfNumber).text)
            val image = ((page["Resources"] as PdfDict)["XObject"] as PdfDict)["SkCover"] as PdfRef
            assertEquals(name, "DeviceGray", (document.load(image.number)!!.dict!!["ColorSpace"] as PdfName).name)
        }
    }

    @Test fun theNodesAboveAndTheLabels() {
        val pdf = PdfFixtures.nested()
        val document = made(pdf, PdfCover(jpeg(), replace = false), "front-nested")
        val all = pages(document)
        assertEquals(listOf(3, 6, 7), all.drop(1))
        val root = document.load(2)!!.dict!!
        assertEquals("4", (root["Count"] as PdfNumber).text)
        // The first page lay on its side in a box of 400 by 200: it shows 200 wide.
        val page = document.load(all[0])!!.dict!!
        assertEquals(listOf("0", "0", "200", "300"), numbers(page["MediaBox"]))
        assertEquals(PdfRef(2, 0), page["Parent"])
        // Every label stays with its page; the cover has one of its own.
        val nums = ((document.catalog().second["PageLabels"] as PdfDict)["Nums"] as PdfArray).items
        assertEquals(listOf("0", "1", "3"), listOf(nums[0], nums[2], nums[4]).map { (it as PdfNumber).text })
        assertEquals("Cover", String(((nums[1] as PdfDict)["P"] as PdfString).bytes, Charsets.ISO_8859_1))
        assertEquals("r", ((nums[3] as PdfDict)["S"] as PdfName).name)
        assertEquals("D", ((nums[5] as PdfDict)["S"] as PdfName).name)
    }

    @Test fun twiceOver() {
        // A cover put in front of a book that got one before: the update reads the file as it then is.
        val first = PdfFixtures.classic().let { it + PdfWriter.update(PdfBytes(it), book, now, cover = PdfCover(jpeg(), replace = false)).tail }
        val second = first + PdfWriter.update(PdfBytes(first), book, now, cover = PdfCover(jpeg(40, 40), replace = true)).tail
        val document = PdfDocument(PdfBytes(second))
        val all = pages(document)
        assertEquals(2, all.size)
        assertEquals(listOf("0", "0", "200", "200"), numbers(document.load(all[0])!!.dict!!["MediaBox"]))
        val third = second + PdfWriter.update(PdfBytes(second), book, now).tail
        assertArrayEquals(all.toIntArray(), pages(PdfDocument(PdfBytes(third))).toIntArray())
    }

    @Test fun whatGetsNoCover() {
        // A file with its maker's restrictions keeps its pages; its metadata is still written.
        val restricted = javaClass.getResourceAsStream("/pdf/restricted-aes-128.pdf")!!.readBytes()
        val refused = runCatching { PdfWriter.update(PdfBytes(restricted), book, now, cover = PdfCover(jpeg(), replace = false)) }.exceptionOrNull()
        assertTrue(refused is PdfProblem && refused.trouble == PdfTrouble.RESTRICTED)
        assertTrue(PdfWriter.update(PdfBytes(restricted), book, now).tail.isNotEmpty())
        // What is no JPEG is no cover.
        val odd = runCatching { PdfWriter.update(PdfBytes(PdfFixtures.classic()), book, now, cover = PdfCover(ByteArray(64), replace = true)) }.exceptionOrNull()
        assertTrue(odd is PdfProblem)
    }
}
