package shiroikuma.sehon.core

import java.io.ByteArrayOutputStream
import java.util.zip.Deflater
import shiroikuma.sehon.core.pdf.PdfSource

/** A PDF held in memory. */
class PdfBytes(val bytes: ByteArray) : PdfSource {
    override val length: Long = bytes.size.toLong()
    override fun read(position: Long, count: Int): ByteArray =
        if (position >= bytes.size || count <= 0) ByteArray(0) else bytes.copyOfRange(position.toInt(), minOf(bytes.size.toLong(), position + count).toInt())
}

/**
 * Small PDFs of one empty page, made for the tests in each of the ways a file can list its
 * objects. Nothing in them comes from a real book.
 */
object PdfFixtures {
    private const val CATALOG = "<< /Type /Catalog /Pages 2 0 R >>"
    private const val PAGES = "<< /Type /Pages /Kids [3 0 R] /Count 1 >>"
    private const val PAGE = "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 200 200] >>"
    const val INFO = "<< /Title (An old title) /Author (Somebody) /Producer (The maker 1.0) /CreationDate (D:20200101000000Z) >>"
    const val OLD_XMP = "<?xpacket begin=\"\" id=\"W5M0MpCehiHzreSzNTczkc9d\"?>\n<x:xmpmeta xmlns:x=\"adobe:ns:meta/\"><rdf:RDF xmlns:rdf=\"http://www.w3.org/1999/02/22-rdf-syntax-ns#\">" +
        "<rdf:Description rdf:about=\"\" xmlns:pdf=\"http://ns.adobe.com/pdf/1.3/\" xmlns:xmp=\"http://ns.adobe.com/xap/1.0/\" pdf:Producer=\"The maker 1.0\" xmp:MetadataDate=\"2020-01-01T00:00:00Z\" pdf:Keywords=\"old\"/>" +
        "<rdf:Description rdf:about=\"\" xmlns:dc=\"http://purl.org/dc/elements/1.1/\"><dc:format>application/pdf</dc:format><dc:title><rdf:Alt><rdf:li xml:lang=\"x-default\">An old title</rdf:li></rdf:Alt></dc:title></rdf:Description>" +
        "<rdf:Description rdf:about=\"\" xmlns:pdfaid=\"http://www.aiim.org/pdfa/ns/id/\"><pdfaid:part>1</pdfaid:part></rdf:Description>" +
        "</rdf:RDF></x:xmpmeta>\n                    \n<?xpacket end=\"w\"?>"

    private class Builder {
        val out = ByteArrayOutputStream()
        val offsets = LinkedHashMap<Int, Int>()
        fun text(s: String) { out.write(s.toByteArray(Charsets.ISO_8859_1)) }
        fun obj(number: Int, body: String) { offsets[number] = out.size(); text("$number 0 obj\n$body\nendobj\n") }
        fun stream(number: Int, dict: String, data: ByteArray) {
            offsets[number] = out.size()
            text("$number 0 obj\n<< $dict /Length ${data.size} >>\nstream\n"); out.write(data); text("\nendstream\nendobj\n")
        }
        /** A classic table of [numbers] (and the free head), then its trailer. Returns where the table starts. */
        fun table(numbers: List<Int>, trailer: String, withHead: Boolean = true): Int {
            val at = out.size()
            text("xref\n")
            if (withHead) text("0 1\n0000000000 65535 f \n")
            numbers.sorted().forEach { n -> text("$n 1\n" + "%010d 00000 n \n".format(offsets.getValue(n))) }
            text("trailer\n<< $trailer >>\n")
            return at
        }
        fun end(startXref: Int) { text("startxref\n$startXref\n%%EOF\n") }
    }

    private fun deflate(data: ByteArray): ByteArray {
        val d = Deflater()
        d.setInput(data); d.finish()
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        while (!d.finished()) out.write(buffer, 0, d.deflate(buffer))
        d.end()
        return out.toByteArray()
    }

    /** A classic table. [info] and [xmp] say whether the file has an Info dictionary and a block of XMP. */
    fun classic(info: Boolean = true, xmp: Boolean = false, newlineAtEnd: Boolean = true): ByteArray = Builder().run {
        text("%PDF-1.4\n%\u00E2\u00E3\u00CF\u00D3\n")
        obj(1, if (xmp) CATALOG.replace(" >>", " /Metadata 5 0 R >>") else CATALOG); obj(2, PAGES); obj(3, PAGE)
        if (info) obj(4, INFO)
        if (xmp) stream(5, "/Type /Metadata /Subtype /XML", OLD_XMP.toByteArray())
        val size = if (xmp) 6 else if (info) 5 else 4
        val at = table(offsets.keys.toList(), "/Size $size /Root 1 0 R" + (if (info) " /Info 4 0 R" else "") + " /ID [<0102030405060708090A0B0C0D0E0F10> <0102030405060708090A0B0C0D0E0F10>]")
        end(at)
        out.toByteArray().let { if (newlineAtEnd) it else it.copyOf(it.size - 1) }
    }

    /**
     * Three pages under two nodes: the first two take their box and a quarter turn from the node
     * above them, and the catalog labels the pages through a tree of its own.
     */
    fun nested(): ByteArray = Builder().run {
        text("%PDF-1.4\n")
        obj(1, "<< /Type /Catalog /Pages 2 0 R /PageLabels << /Kids [8 0 R] >> >>")
        obj(2, "<< /Type /Pages /Kids [5 0 R 7 0 R] /Count 3 >>")
        obj(5, "<< /Type /Pages /Parent 2 0 R /Kids [3 0 R 6 0 R] /Count 2 /MediaBox [0 0 400 200] /Rotate 90 >>")
        obj(3, "<< /Type /Page /Parent 5 0 R >>")
        obj(6, "<< /Type /Page /Parent 5 0 R >>")
        obj(7, "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 200 200] >>")
        obj(4, INFO)
        obj(8, "<< /Nums [0 << /S /r >> 2 << /S /D /St 1 >>] >>")
        val at = table(offsets.keys.toList(), "/Size 9 /Root 1 0 R /Info 4 0 R")
        end(at)
        out.toByteArray()
    }

    /** A classic file with [junk] bytes before its header, which its offsets do not count. */
    fun shifted(junk: Int = 37): ByteArray = ByteArray(junk) { 'x'.code.toByte() } + classic()

    /**
     * A table that is a stream, packed with the row predictor: the catalog and the Info dictionary
     * lie in an object stream.
     */
    fun streamed(): ByteArray = Builder().run {
        text("%PDF-1.5\n")
        obj(2, PAGES); obj(3, PAGE)
        val bodies = listOf(1 to CATALOG, 4 to INFO)
        val head = StringBuilder(); val body = StringBuilder()
        bodies.forEach { (n, b) -> head.append("$n ${body.length} "); body.append(b).append('\n') }
        stream(5, "/Type /ObjStm /N 2 /First ${head.length} /Filter /FlateDecode", deflate((head.toString() + body).toByteArray()))
        val at = out.size()
        // Rows of one type byte, three offset bytes and one byte of generation or index.
        val rows = listOf(
            intArrayOf(0, 0, 0, 0, 255), intArrayOf(2, 0, 0, 5, 0), row(1, offsets.getValue(2), 0), row(1, offsets.getValue(3), 0),
            intArrayOf(2, 0, 0, 5, 1), row(1, offsets.getValue(5), 0), row(1, at, 0),
        )
        val packed = ByteArrayOutputStream()
        var before = IntArray(5)
        rows.forEach { r -> packed.write(2); for (i in 0 until 5) packed.write((r[i] - before[i]) and 0xFF); before = r }
        val data = deflate(packed.toByteArray())
        text("6 0 obj\n<< /Type /XRef /Size 7 /W [1 3 1] /Root 1 0 R /Info 4 0 R /Filter /FlateDecode /DecodeParms << /Predictor 12 /Columns 5 >> /Length ${data.size} >>\nstream\n")
        out.write(data); text("\nendstream\nendobj\n")
        end(at)
        out.toByteArray()
    }

    private fun row(type: Int, offset: Int, last: Int) = intArrayOf(type, (offset shr 16) and 0xFF, (offset shr 8) and 0xFF, offset and 0xFF, last)

    /** A classic table that names a second one, a stream: the Info dictionary lies in an object stream that only the second lists. */
    fun hybrid(): ByteArray = Builder().run {
        text("%PDF-1.5\n")
        obj(1, CATALOG); obj(2, PAGES); obj(3, PAGE)
        val body = INFO + "\n"
        stream(5, "/Type /ObjStm /N 1 /First 4", ("4 0 " + body).toByteArray())
        val streamAt = out.size()
        val rows = ByteArrayOutputStream()
        intArrayOf(2, 0, 0, 5, 0).forEach { rows.write(it) }
        text("6 0 obj\n<< /Type /XRef /Size 7 /Index [4 1] /W [1 3 1] /Root 1 0 R /Info 4 0 R /Length 5 >>\nstream\n"); out.write(rows.toByteArray()); text("\nendstream\nendobj\n")
        offsets[6] = streamAt
        val at = table(listOf(1, 2, 3, 5, 6), "/Size 7 /Root 1 0 R /Info 4 0 R /XRefStm $streamAt")
        end(at)
        out.toByteArray()
    }

    /**
     * A file laid out as one for the web is: a first table near the start, which names the main
     * one further on, and "startxref" at the end pointing at the first.
     */
    fun linearised(): ByteArray = Builder().run {
        text("%PDF-1.4\n")
        obj(1, CATALOG); obj(3, PAGE)
        // The first table names the main one before the main one is written: its place is filled in afterwards.
        val firstAt = out.size()
        text("xref\n1 1\n" + "%010d 00000 n \n".format(offsets.getValue(1)) + "3 1\n" + "%010d 00000 n \n".format(offsets.getValue(3)))
        text("trailer\n<< /Size 5 /Root 1 0 R /Info 4 0 R /Prev ")
        val hole = out.size()
        text("0000000000 >>\nstartxref\n0\n%%EOF\n")
        obj(2, PAGES); obj(4, INFO)
        val mainAt = out.size()
        text("xref\n0 1\n0000000000 65535 f \n2 1\n" + "%010d 00000 n \n".format(offsets.getValue(2)) + "4 1\n" + "%010d 00000 n \n".format(offsets.getValue(4)))
        text("trailer\n<< /Size 5 >>\n")
        end(firstAt)
        out.toByteArray().also { bytes -> "%010d".format(mainAt).forEachIndexed { i, c -> bytes[hole + i] = c.code.toByte() } }
    }

    /** A file that says it is encrypted with a password. */
    fun encrypted(): ByteArray = Builder().run {
        text("%PDF-1.4\n")
        obj(1, CATALOG); obj(2, PAGES); obj(3, PAGE); obj(4, "<< /Filter /Standard /V 1 /R 2 /O <00> /U <00> /P -44 >>")
        end(table(listOf(1, 2, 3, 4), "/Size 5 /Root 1 0 R /Encrypt 4 0 R"))
        out.toByteArray()
    }

    /** A file locked by a rights handler. */
    fun locked(): ByteArray = String(encrypted(), Charsets.ISO_8859_1).replace("/Filter /Standard", "/Filter /EBX_HANDL").toByteArray(Charsets.ISO_8859_1)
}
