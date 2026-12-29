package shiroikuma.sehon.core

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import shiroikuma.sehon.core.input.BookKind
import shiroikuma.sehon.core.input.KindleReplica
import shiroikuma.sehon.core.pdf.PdfDocument

/** A made-up print replica: a Kindle book whose text is a table and a PDF. */
class KindleReplicaTest {
    private fun temp(name: String): File = File.createTempFile("replica", name).apply { deleteOnExit() }

    /**
     * A Kindle file around [text], cut into records of [size] bytes. [flags] are the header's
     * extra-data flags; each record then ends as they say. [compression] and [encryption] as in
     * the first record.
     */
    private fun kindle(text: ByteArray, size: Int = 4096, flags: Int = 0, compression: Int = 1, encryption: Int = 0): ByteArray {
        val parts = text.toList().chunked(size).map { it.toByteArray() }.map { part ->
            var p = part
            if (flags and 1 != 0) p += byteArrayOf(0)                // no byte of a letter runs over: (0 & 3) + 1 = 1 byte
            if (flags and 2 != 0) p += byteArrayOf(9, 9, 0x83.toByte())  // an entry of three bytes, its own length last
            p
        }
        val first = ByteBuffer.allocate(0x100)
        first.putShort(0, compression.toShort()); first.putInt(4, text.size); first.putShort(8, parts.size.toShort()); first.putShort(10, size.toShort()); first.putShort(12, encryption.toShort())
        first.position(16); first.put("MOBI".toByteArray()); first.putInt(20, 0xE8); first.putInt(0x24, 8); first.putShort(0xF2, flags.toShort())
        val records = listOf(first.array()) + parts + listOf("after the text".toByteArray())
        val out = ByteArrayOutputStream()
        val head = ByteBuffer.allocate(78 + records.size * 8 + 2)
        head.position(60); head.put("BOOKMOBI".toByteArray()); head.putShort(76, records.size.toShort())
        var at = head.capacity()
        records.forEachIndexed { i, r -> head.putInt(78 + i * 8, at); head.putInt(78 + i * 8 + 4, i * 2); at += r.size }
        out.write(head.array()); records.forEach { out.write(it) }
        return out.toByteArray()
    }

    /** The text of a replica: the mark, [tables] tables of two sections each, the PDF first. */
    private fun replica(pdf: ByteArray, tables: Int = 1): ByteArray {
        val other = "an index of the pages".toByteArray()
        val start = 8 + 4 * tables + 16
        val b = ByteBuffer.allocate(start + pdf.size + other.size)
        b.put("%MOP".toByteArray()); b.putInt(tables)
        repeat(tables) { b.putInt(2) }
        b.putInt(start); b.putInt(pdf.size); b.putInt(start + pdf.size); b.putInt(other.size)
        b.position(start); b.put(pdf); b.put(other)
        return b.array()
    }

    private fun file(bytes: ByteArray): File = temp(".azw4").apply { writeBytes(bytes) }

    @Test
    fun thePdfComesOutAsItWentIn() {
        val pdf = PdfFixtures.classic()
        for ((size, flags) in listOf(4096 to 0, 100 to 0, 333 to 3, 4096 to 2, 7 to 1)) {
            val book = file(kindle(replica(pdf), size, flags))
            assertTrue("size $size flags $flags", KindleReplica.isOne(book))
            val out = temp(".pdf")
            assertTrue("size $size flags $flags", KindleReplica.pdf(book, out))
            assertArrayEquals("size $size flags $flags", pdf, out.readBytes())
            assertTrue(PdfDocument(PdfBytes(out.readBytes())).size > 0)
        }
    }

    @Test
    fun whatIsNoReplicaIsLeftAlone() {
        val pdf = PdfFixtures.classic()
        val out = temp(".pdf")
        // A Kindle book of text, a locked one, a packed one, one of two documents, a cut one, and no Kindle book at all.
        val others = listOf(
            kindle("<html><body><p>A book of text.</p></body></html>".toByteArray()),
            kindle(replica(pdf), encryption = 2),
            kindle(replica(pdf), compression = 2),
            kindle(replica(pdf, tables = 2)),
            kindle(replica(pdf)).copyOf(600),
            pdf,
            ByteArray(10),
        )
        others.forEachIndexed { i, bytes ->
            val book = file(bytes)
            assertFalse("case $i", KindleReplica.isOne(book))
            assertFalse("case $i", KindleReplica.pdf(book, out))
            assertFalse("case $i", out.exists())
        }
        // A replica whose "PDF" is none is not written either.
        val odd = file(kindle(replica("not a PDF at all, only some bytes".toByteArray())))
        assertFalse(KindleReplica.pdf(odd, out))
        assertFalse(out.exists())
    }

    @Test
    fun theNameSaysItsKind() {
        assertEquals(BookKind.AZW4, BookKind.of("A book.azw4"))
        assertEquals("A book", BookKind.stem("A book.azw4"))
        assertEquals("epub", BookKind.AZW4.output)
    }
}
