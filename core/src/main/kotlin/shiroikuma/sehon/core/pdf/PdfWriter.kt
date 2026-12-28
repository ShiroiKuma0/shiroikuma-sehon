package shiroikuma.sehon.core.pdf

import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import shiroikuma.sehon.core.meta.BookMeta
import shiroikuma.sehon.core.meta.FileName

/**
 * Writes a book's metadata into a PDF without touching what the file holds: an update is appended
 * to the file — a new Info dictionary, a new block of XMP, the catalog again where it did not name
 * one, and a table that points at them and back at the old one. The result starts with the
 * original bytes, and every reader that follows the newest table sees the new metadata.
 *
 * A file that carries restrictions of its maker and opens without a password is written to like
 * any other: what is added is encrypted with the file's own key, and the encryption and the
 * restrictions stay as they are. A file that needs a password is refused.
 */
object PdfWriter {
    /** The bytes to append to the file, and what was done, for the diagnostics. */
    class Update(val tail: ByteArray, val notes: List<String>)

    /** Why the tags alone are not written into a file whose block of metadata cannot be taken over as it is. */
    const val BLOCK = "the block of metadata cannot be read, and is not given up for the tags"

    /**
     * The update that puts [meta] into the PDF in [source], stamped [now]. Throws [PdfProblem]
     * for a file that is refused. The update is read back before it is handed out: a file the app
     * itself could not read again is never written.
     *
     * With [tagsOnly] the tags of [meta] are written and nothing else: the title, the authors
     * and all other metadata of the file stay to the letter — for adding tags to many books at
     * once, where no form was looked at.
     */
    fun update(source: PdfSource, meta: BookMeta, now: ZonedDateTime, tagsOnly: Boolean = false): Update {
        val document = PdfDocument(source)
        document.encryption()?.let { throw PdfProblem(it, if (it == PdfTrouble.DRM) "locked by a rights handler" else "needs a password") }
        val crypt = document.crypt
        val (catalogRef, catalog) = document.catalog()
        val oldInfo = document.info()
        val oldXmp = catalog["Metadata"] as? PdfRef
        var next = document.size
        val infoNumber = oldInfo?.first?.number ?: next++
        val xmpNumber = oldXmp?.number ?: next++

        val title = FileName.title(meta)
        val authors = meta.authors.map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" & ")
        val tags = Xmp.tags(meta).joinToString(", ")
        val info = (oldInfo?.second ?: PdfDict()).copy()
        fun put(key: String, text: String) { if (text.isEmpty()) info.entries.remove(key) else info[key] = PdfText.encode(text) }
        if (!tagsOnly) { put("Title", title); put("Author", authors) }
        put("Keywords", tags)
        // The two dates of the change name the same instant: a reader that weighs the Info dictionary against the XMP finds them equal.
        info["ModDate"] = PdfString(("D:" + now.format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss")) + now.format(DateTimeFormatter.ofPattern("xxx")).replace(":", "'") + "'").toByteArray(Charsets.ISO_8859_1))
        val xmp = Xmp.merge(runCatching { document.xmp() }.getOrNull(), meta, now.format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssxxx")), tagsOnly)
            ?: throw PdfProblem(PdfTrouble.DAMAGED, BLOCK)

        // Every object of the update: its number, its generation, and its body. In an encrypted
        // file the strings and the block are encrypted with the key of the object they belong to.
        val objects = ArrayList<Triple<Int, Int, ByteArray>>()
        fun dictionary(dict: PdfDict, number: Int, generation: Int) {
            val sealed = crypt?.values(dict, number, generation, encrypt = true) ?: dict
            objects.add(Triple(number, generation, ByteArrayOutputStream().also { sealed.write(it) }.toByteArray()))
        }
        dictionary(info, infoNumber, if (oldInfo != null) document.generation(infoNumber, oldInfo.first.generation) else 0)
        val xmpGeneration = if (oldXmp != null) document.generation(xmpNumber, oldXmp.generation) else 0
        val block = if (crypt != null && crypt.metadata) crypt.stream(xmp, xmpNumber, xmpGeneration, encrypt = true) else xmp
        objects.add(Triple(xmpNumber, xmpGeneration, ByteArrayOutputStream().also {
            it.ascii("<< /Type /Metadata /Subtype /XML /Length ${block.size} >>\nstream\n"); it.write(block); it.ascii("\nendstream")
        }.toByteArray()))
        if (oldXmp == null) {
            // The catalog names no metadata yet: it is written again, whole, with the name of the new block.
            dictionary(catalog.copy().also { it["Metadata"] = PdfRef(xmpNumber, 0) }, catalogRef.number, document.generation(catalogRef.number, catalogRef.generation))
        }
        objects.sortBy { it.first }

        val out = ByteArrayOutputStream()
        val base = source.length - document.shift
        // The update starts on a line of its own.
        val last = source.read(source.length - 1, 1).firstOrNull()
        if (last != '\n'.code.toByte() && last != '\r'.code.toByte()) out.write('\n'.code)
        val offsets = LinkedHashMap<Int, Pair<Long, Int>>()
        objects.forEach { (number, generation, body) ->
            offsets[number] = (base + out.size()) to generation
            out.ascii("$number $generation obj\n"); out.write(body); out.ascii("\nendobj\n")
        }

        val trailer = PdfDict()
        trailer["Root"] = PdfRef(catalogRef.number, offsets[catalogRef.number]?.second ?: catalogRef.generation)
        trailer["Info"] = PdfRef(infoNumber, offsets.getValue(infoNumber).second)
        newId(document.trailer["ID"], xmp)?.let { trailer["ID"] = it }
        // The newest table is the one a reader takes the encryption from.
        document.trailer["Encrypt"]?.let { trailer["Encrypt"] = it }
        trailer["Prev"] = PdfNumber(document.startXref.toString())
        val tableAt = base + out.size()
        if (document.streamStyle) {
            // A file whose table is a stream gets one again; the table is an object itself and lists itself.
            val number = next++
            offsets[number] = tableAt to 0
            val wide = if (tableAt > 0xFFFFFFFFL) 8 else 4
            val rows = ByteArrayOutputStream()
            val index = ArrayList<PdfValue>()
            val numbers = offsets.keys.sorted()
            var i = 0
            while (i < numbers.size) {
                var j = i
                while (j + 1 < numbers.size && numbers[j + 1] == numbers[j] + 1) j++
                index.add(PdfNumber(numbers[i].toString())); index.add(PdfNumber((j - i + 1).toString()))
                for (k in i..j) {
                    val (at, generation) = offsets.getValue(numbers[k])
                    rows.write(1)
                    for (b in wide - 1 downTo 0) rows.write(((at shr (8 * b)) and 0xFF).toInt())
                    rows.write((generation shr 8) and 0xFF); rows.write(generation and 0xFF)
                }
                i = j + 1
            }
            val dict = PdfDict()
            dict["Type"] = PdfName("XRef")
            dict["Size"] = PdfNumber(next.toString())
            dict["Index"] = PdfArray(index)
            dict["W"] = PdfArray(listOf(PdfNumber("1"), PdfNumber(wide.toString()), PdfNumber("2")))
            trailer.entries.forEach { (k, v) -> dict[k] = v }
            dict["Length"] = PdfNumber(rows.size().toString())
            out.ascii("$number 0 obj\n"); dict.write(out); out.ascii("\nstream\n"); out.write(rows.toByteArray()); out.ascii("\nendstream\nendobj\n")
        } else {
            out.ascii("xref\n")
            offsets.keys.sorted().forEach { number ->
                val (at, generation) = offsets.getValue(number)
                out.ascii("$number 1\n" + "%010d %05d n \n".format(Locale.ROOT, at, generation))
            }
            val dict = PdfDict()
            dict["Size"] = PdfNumber(next.toString())
            trailer.entries.forEach { (k, v) -> dict[k] = v }
            out.ascii("trailer\n"); dict.write(out); out.ascii("\n")
        }
        out.ascii("startxref\n$tableAt\n%%EOF\n")
        val tail = out.toByteArray()

        // The file as it will be is read once more, by the same code that reads any PDF.
        val check = runCatching { PdfDocument(PdfJoined(source, tail)) }.getOrElse { throw PdfProblem(PdfTrouble.DAMAGED, "the update cannot be read back: ${it.message}") }
        // What is looked for is what was written: the title — or, where the tags alone were written, the tags.
        val key = if (tagsOnly) "Keywords" else "Title"
        val written = runCatching { (check.info()?.second?.get(key) as? PdfString)?.let { PdfText.decode(it.bytes) }.orEmpty() }.getOrDefault("\u0000")
        val read = runCatching { check.xmp() }.getOrNull()
        if (written != (if (tagsOnly) tags else title).filter { it >= ' ' }.trim() || read == null || !read.contentEquals(xmp)) throw PdfProblem(PdfTrouble.DAMAGED, "the update does not read back as written")
        return Update(tail, document.notes + "written=${offsets.keys.sorted()} catalog=${oldXmp == null} info=${oldInfo == null} restricted=${crypt != null} bytes=${tail.size}")
    }

    /** The file's identifier with its second half made new, as an update should; the first half, which the file is known by, stays. */
    private fun newId(old: PdfValue?, salt: ByteArray): PdfValue? {
        val items = (old as? PdfArray)?.items ?: return old
        val first = items.getOrNull(0) as? PdfString ?: return old
        val second = MessageDigest.getInstance("MD5").digest(first.bytes + salt)
        return PdfArray(listOf(first, PdfString(second)))
    }
}
