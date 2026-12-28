// SPDX-License-Identifier: GPL-3.0-or-later
package shiroikuma.sehon.core.pdf

import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.time.ZonedDateTime
import shiroikuma.sehon.core.meta.BookMeta

/** The appending did not end as it should. [whole]: the file is, to the byte, what it was before. */
class PdfAppendFailed(message: String, val whole: Boolean) : IOException(message)

/**
 * Metadata added to a PDF where it lies, for a run over many books: the file is read in place
 * and the update — a few kilobytes — is appended to it. Nothing is copied and nothing is
 * written anew, which a save from the form does twice over for safety.
 *
 * What keeps the file safe here: its length is noted first; what was appended is read back
 * and compared; and where anything fails, the file is cut back to that length — it is then to
 * the byte what it was.
 */
object PdfAppend {
    /** What was appended: so many [bytes]; [notes] for the diagnostics. */
    class Done(val bytes: Int, val notes: List<String>)

    /**
     * Appends to the PDF behind [reading] and [writing] — two channels of the one open file —
     * the metadata that [meta] gives when handed what the file says now; null from [meta]
     * means there is nothing to write, and null comes back. With [tagsOnly] the tags alone are
     * written. Throws [PdfProblem] for a file that is refused, before anything is written, and
     * [PdfAppendFailed] where the writing failed.
     */
    fun run(reading: FileChannel, writing: FileChannel, now: ZonedDateTime, tagsOnly: Boolean, meta: (BookMeta) -> BookMeta?): Done? {
        val source = PdfChannel(reading)
        val length = source.length
        val wanted = meta(PdfMeta.of(PdfDocument(source))) ?: return null
        val update = PdfWriter.update(source, wanted, now, tagsOnly)
        val tail = update.tail
        try {
            val buffer = ByteBuffer.wrap(tail)
            var at = length
            while (buffer.hasRemaining()) at += writing.write(buffer, at)
            writing.force(true)
            val back = ByteBuffer.allocate(tail.size)
            var from = length
            while (back.hasRemaining()) { val got = reading.read(back, from); if (got <= 0) break; from += got }
            if (reading.size() != length + tail.size || !back.array().contentEquals(tail)) throw IOException("what was appended does not read back")
        } catch (e: Exception) {
            // The file is cut back to what it was.
            runCatching { writing.truncate(length); writing.force(true) }
            val whole = runCatching { reading.size() == length }.getOrDefault(false)
            throw PdfAppendFailed(e.message ?: e.javaClass.simpleName, whole)
        }
        return Done(tail.size, update.notes)
    }
}
