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
 *
 * A cover ([PdfCover]) is the one thing that changes what the pages are: a page that shows the
 * picture is added to the update, before the first page or in its place. No page of the file is
 * touched for it either — the first page that gives way stays in the file, only named no longer.
 * A file with restrictions gets no cover: changing its pages is what they forbid.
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
     *
     * With [cover] the picture becomes the first page: see [PdfCover]. The page is as wide as the
     * first page was and as high as the picture's shape asks, so that the picture fills it.
     */
    fun update(source: PdfSource, meta: BookMeta, now: ZonedDateTime, tagsOnly: Boolean = false, cover: PdfCover? = null): Update {
        val document = PdfDocument(source)
        document.encryption()?.let { throw PdfProblem(it, if (it == PdfTrouble.DRM) "locked by a rights handler" else "needs a password") }
        val crypt = document.crypt
        val (catalogRef, catalog) = document.catalog()
        val oldInfo = document.info()
        val oldXmp = catalog["Metadata"] as? PdfRef
        var next = document.size
        val infoNumber = oldInfo?.first?.number ?: next++
        val xmpNumber = oldXmp?.number ?: next++
        // The cover: the picture, the page that shows it, and what must name that page.
        val shape = cover?.let { PdfCover.shape(it.jpeg) ?: throw PdfProblem(PdfTrouble.DAMAGED, "the cover is no JPEG a PDF takes") }
        if (cover != null && crypt != null) throw PdfProblem(PdfTrouble.RESTRICTED, "a file with restrictions gets no cover")
        val first = if (cover != null) PdfPages.first(document) else null
        val pagesBefore = first?.let { PdfPages.count(document, it.rootDict) }
        val imageNumber = if (cover != null) next++ else -1
        val drawingNumber = if (cover != null) next++ else -1
        val coverNumber = when { cover == null -> -1; cover.replace -> first!!.page.number; else -> next++ }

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
        var newCatalog: PdfDict? = null
        // The catalog names no metadata yet: it is written again, whole, with the name of the new block.
        if (oldXmp == null) newCatalog = catalog.copy().also { it["Metadata"] = PdfRef(xmpNumber, 0) }
        if (cover != null && shape != null && first != null) {
            fun raw(number: Int, generation: Int, head: String, data: ByteArray) = objects.add(Triple(number, generation, ByteArrayOutputStream().also {
                it.ascii("<< $head /Length ${data.size} >>\nstream\n"); it.write(data); it.ascii("\nendstream")
            }.toByteArray()))
            // As wide as the first page shows, and as high as the picture's shape asks; never beyond what a page may measure.
            var width = (first.width ?: 595.0).coerceIn(72.0, 14400.0)
            var height = width * shape.height / shape.width
            if (height > 14400.0) { width *= 14400.0 / height; height = 14400.0 }
            val w = PdfPages.plain(width); val h = PdfPages.plain(height)
            raw(imageNumber, 0, "/Type /XObject /Subtype /Image /Width ${shape.width} /Height ${shape.height} /ColorSpace ${if (shape.components == 1) "/DeviceGray" else "/DeviceRGB"} /BitsPerComponent 8 /Filter /DCTDecode", cover.jpeg)
            raw(drawingNumber, 0, "", "q $w 0 0 $h 0 0 cm /SkCover Do Q".toByteArray(Charsets.ISO_8859_1))
            // The page says everything itself: nothing of the node above it — a box, a turn — is to reach it.
            val page = PdfDict()
            page["Type"] = PdfName("Page")
            page["Parent"] = if (cover.replace) first.parent else first.root
            val box = PdfArray(listOf(PdfNumber("0"), PdfNumber("0"), PdfNumber(w), PdfNumber(h)))
            page["MediaBox"] = box
            page["CropBox"] = box
            page["Rotate"] = PdfNumber("0")
            page["Resources"] = PdfDict().also { r -> r["XObject"] = PdfDict().also { x -> x["SkCover"] = PdfRef(imageNumber, 0) } }
            page["Contents"] = PdfRef(drawingNumber, 0)
            val coverGeneration = if (cover.replace) document.generation(coverNumber, first.page.generation) else 0
            dictionary(page, coverNumber, coverGeneration)
            if (!cover.replace) {
                // The tree's root lists the new page first and counts one more.
                val kids = (document.resolve(first.rootDict["Kids"]) as? PdfArray)?.items ?: throw PdfProblem(PdfTrouble.DAMAGED, "the pages cannot be followed: the tree lists none")
                val count = pagesBefore ?: throw PdfProblem(PdfTrouble.DAMAGED, "the pages cannot be followed: the tree does not count them")
                val root = first.rootDict.copy()
                root["Kids"] = PdfArray(listOf<PdfValue>(PdfRef(coverNumber, 0)) + kids)
                root["Count"] = PdfNumber((count + 1).toString())
                dictionary(root, first.root.number, document.generation(first.root.number, first.root.generation))
                // Where the book labels its pages, every label stays with its page: the cover gets one of its own before them.
                PdfPages.labels(document, catalog)?.let { labels ->
                    val nums = ArrayList<PdfValue>()
                    nums.add(PdfNumber("0")); nums.add(PdfDict().also { it["P"] = PdfString(PdfCover.LABEL.toByteArray(Charsets.ISO_8859_1)) })
                    labels.forEach { (index, label) -> nums.add(PdfNumber((index + 1).toString())); nums.add(label) }
                    newCatalog = (newCatalog ?: catalog.copy()).also { it["PageLabels"] = PdfDict().also { d -> d["Nums"] = PdfArray(nums) } }
                }
            }
        }
        newCatalog?.let { dictionary(it, catalogRef.number, document.generation(catalogRef.number, catalogRef.generation)) }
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
        if (cover != null) {
            // The cover is read back as well: the first page must be the new one, show the picture as it was given, and the count must be right.
            val good = runCatching {
                val front = PdfPages.first(check)
                val drawing = front.pageDict["Contents"] as? PdfRef
                val picture = check.load(imageNumber)
                front.page.number == coverNumber && drawing?.number == drawingNumber && picture != null && check.raw(picture).contentEquals(cover.jpeg) &&
                    PdfPages.count(check, front.rootDict) == pagesBefore?.plus(if (cover.replace) 0 else 1)
            }.getOrDefault(false)
            if (!good) throw PdfProblem(PdfTrouble.DAMAGED, "the cover does not read back as written")
        }
        return Update(tail, document.notes + "written=${offsets.keys.sorted()} catalog=${newCatalog != null} info=${oldInfo == null} restricted=${crypt != null} cover=${if (cover == null) "none" else if (cover.replace) "replaced" else "in front"} bytes=${tail.size}")
    }

    /** The file's identifier with its second half made new, as an update should; the first half, which the file is known by, stays. */
    private fun newId(old: PdfValue?, salt: ByteArray): PdfValue? {
        val items = (old as? PdfArray)?.items ?: return old
        val first = items.getOrNull(0) as? PdfString ?: return old
        val second = MessageDigest.getInstance("MD5").digest(first.bytes + salt)
        return PdfArray(listOf(first, PdfString(second)))
    }
}
