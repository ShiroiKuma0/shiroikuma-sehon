package shiroikuma.sehon.core.epub

import java.io.Closeable
import java.io.File
import java.io.IOException
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * Writes an EPUB's archive: the file that names its kind first and unpacked, as every reader
 * expects it, then the rest — and reads the archive back when it is complete, so that a book
 * that does not unpack to what was put into it is never handed on.
 *
 * Every file is packed at one and the same level. The level is never changed between two files:
 * on Android that gave packed data that could not be unpacked again (a picture packed quickly
 * after a text packed tightly, found on the phone with 0.0.0+013; the PC's library does not
 * show it). A picture gains next to nothing from tighter packing, and a text little.
 */
class EpubWriter(private val file: File) : Closeable {
    private val out = ZipOutputStream(file.outputStream().buffered(1 shl 16))
    /** What was put in, by name: its check sum and its length. */
    private val written = LinkedHashMap<String, Pair<Long, Long>>()

    init { stored("mimetype", "application/epub+zip".toByteArray(Charsets.US_ASCII)) }

    /** Puts [bytes] into the archive as [name], packed. A name is written once. */
    fun put(name: String, bytes: ByteArray) {
        if (name in written) return
        written[name] = sum(bytes) to bytes.size.toLong()
        out.putNextEntry(ZipEntry(name))
        out.write(bytes)
        out.closeEntry()
    }

    fun put(name: String, text: String) = put(name, text.toByteArray(Charsets.UTF_8))

    private fun stored(name: String, bytes: ByteArray) {
        if (name in written) return
        val entry = ZipEntry(name)
        entry.method = ZipEntry.STORED
        entry.size = bytes.size.toLong()
        entry.compressedSize = bytes.size.toLong()
        entry.crc = sum(bytes)
        written[name] = entry.crc to bytes.size.toLong()
        out.putNextEntry(entry)
        out.write(bytes)
        out.closeEntry()
    }

    /** Ends the archive and reads it back: an [IOException] where a file of it is not what was put in. */
    override fun close() {
        out.close()
        val wrong = unreadable(file, written)
        if (wrong > 0) throw IOException("the book was written, but $wrong of its ${written.size} files cannot be read back")
    }

    companion object {
        private fun sum(bytes: ByteArray): Long = CRC32().apply { update(bytes) }.value

        /** How many of the files in [expected] — name to check sum and length — the archive in [file] lacks or does not unpack to. */
        fun unreadable(file: File, expected: Map<String, Pair<Long, Long>>): Int = try {
            ZipFile(file).use { zip ->
                val buffer = ByteArray(1 shl 16)
                expected.count { (name, was) ->
                    val entry = zip.getEntry(name) ?: return@count true
                    try {
                        val crc = CRC32()
                        var length = 0L
                        zip.getInputStream(entry).use { input -> while (true) { val got = input.read(buffer); if (got <= 0) break; crc.update(buffer, 0, got); length += got } }
                        crc.value != was.first || length != was.second
                    } catch (e: IOException) { true }
                }
            }
        } catch (e: IOException) { expected.size }

        /** The file every EPUB carries to say where its package file lies. */
        fun container(opfPath: String): String = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<container version=\"1.0\" xmlns=\"urn:oasis:names:tc:opendocument:xmlns:container\">\n" +
            "  <rootfiles>\n    <rootfile full-path=\"${OpfWriter.xml(opfPath)}\" media-type=\"application/oebps-package+xml\"/>\n  </rootfiles>\n</container>\n"
    }
}
