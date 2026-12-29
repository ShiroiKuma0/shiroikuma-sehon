package shiroikuma.sehon.core

import java.io.File
import java.util.zip.ZipFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import shiroikuma.sehon.core.css.CssScanner
import shiroikuma.sehon.core.epub.EpubBook
import shiroikuma.sehon.core.epub.EpubMetaWriter
import shiroikuma.sehon.core.epub.EpubProblem
import shiroikuma.sehon.core.epub.NormaliseOptions
import shiroikuma.sehon.core.epub.Normaliser
import shiroikuma.sehon.core.epub.OpfMeta
import shiroikuma.sehon.core.input.BookKind
import shiroikuma.sehon.core.meta.Prefill
import shiroikuma.sehon.core.report.ChangeReport

/**
 * The normaliser against real EPUBs, where "local.properties" names them; skipped otherwise.
 * Nothing of a book is printed but numbers.
 */
class RealEpubsTest {
    private fun directory(key: String): File? = System.getProperty(key)?.let(::File)?.takeIf { it.isDirectory }
    private val keep: File? = System.getProperty("sehon.epub.out")?.let(::File)?.also { it.mkdirs() }

    private class Checked(val report: ChangeReport, val problems: List<String>)

    /** Normalises [source] and looks at what came out: a valid archive, the text as it was, no link lost, nothing left that was to go. */
    private fun check(source: File, n: Int, limit: Int = 55 * 1024, own: Boolean = false): Checked? {
        // A repair gives the book the metadata it carries; a conversion, what the form would hold.
        val meta = if (own) OpfMeta.read(source) ?: return null else Prefill.of(source, source.name, BookKind.EPUB)
        val out = keep?.let { File(it, "%04d.epub".format(n)) } ?: File.createTempFile("sehon", ".epub")
        var over = false
        try {
            val report = try { Normaliser.run(source, out, meta.copy(title = meta.title.ifBlank { "Untitled" }), NormaliseOptions(limit = limit, note = { if (System.getProperty("sehon.epub.notes") != null) println("      $it") })) } catch (e: EpubProblem) { println("  $n: refused ${e.trouble}"); return null }
            val problems = ArrayList<String>()
            if (!report.textKept) problems.add("text ${report.textBefore}→${report.textAfter}")
            if (report.brokenAfter > report.brokenBefore) problems.add("links broken ${report.brokenBefore}→${report.brokenAfter}")
            ZipFile(out).use { zip ->
                val names = zip.entries().asSequence().map { it.name }.toList()
                if (names.firstOrNull() != "mimetype") problems.add("mimetype is not first")
                names.filter { it.endsWith(".css") }.forEach { name ->
                    val css = zip.getInputStream(zip.getEntry(name)).use { it.readBytes().decodeToString() }
                    if (name.endsWith(Normaliser.SHEET)) return@forEach
                    CssScanner.parse(css).rules().filter { it.at == null }.forEach { rule ->
                        rule.declarations.forEach { d ->
                            if (d.important) problems.add("!important left")
                            if (d.name.startsWith("background")) problems.add("background left")
                            if (d.name == "text-align" && d.value.equals("justify", true)) problems.add("justify left")
                        }
                    }
                }
            }
            // A strict reader — Calibre, for one — must be able to take the package: the app's own reader would take anything.
            val pagesBefore = EpubBook(source).use { b -> b.spine.count { (item, _) -> b.text(item.path)?.let { t -> !EpubFixtures.wellFormed((shiroikuma.sehon.core.xhtml.Entities.numeric(t) ?: t).toByteArray()) } ?: false } }
            EpubBook(out).use { book ->
                if (!EpubFixtures.wellFormed(book.bytes("META-INF/container.xml") ?: ByteArray(0))) problems.add("container.xml is no XML")
                if (!EpubFixtures.wellFormed(book.bytes(book.opfPath) ?: ByteArray(0))) problems.add("the package file is no XML")
                book.ncxItem?.let { if (!EpubFixtures.wellFormed(book.bytes(it.path) ?: ByteArray(0))) problems.add("the NCX is no XML") }
                book.navItem?.let { if (!EpubFixtures.wellFormed(book.bytes(it.path) ?: ByteArray(0))) problems.add("the nav is no XML") }
                val pagesAfter = book.spine.count { (item, _) -> book.bytes(item.path)?.let { !EpubFixtures.wellFormed(it) } ?: false }
                if (pagesBefore == 0 && pagesAfter > 0) problems.add("$pagesAfter pages are no XML any more")
                if (book.version != "3.0") problems.add("version ${book.version}")
                if (book.navItem == null || book.ncxItem == null) problems.add("a table of contents is missing")
                if (book.toc.isEmpty()) problems.add("empty contents")
                // A book may list a file it never had; none may be missing that was there.
                val lackedBefore = EpubBook(source).use { b -> b.items.filter { b.entry(it.path) == null }.map { it.path }.toSet() }
                if (book.items.any { book.entry(it.path) == null && it.path !in lackedBefore }) problems.add("a file of the list is missing")
                val dead = book.toc.asSequence().flatMap { it.all() }.count { e -> e.path != null && book.entry(e.path) == null }
                val was = EpubBook(source).use { b -> b.toc.asSequence().flatMap { it.all() }.count { e -> e.path != null && b.entry(e.path) == null } }
                if (dead > was) problems.add("entries of the contents that lead nowhere $was→$dead")
                if (report.oversize > 0) over = true
                if (report.oversize > 0) println("      $n: over the limit ${book.spine.map { book.size(it.first.path) }.filter { it > limit }}")
            }
            val read = OpfMeta.read(out)
            if (read == null || read.title.isBlank()) problems.add("no title read back")
            return Checked(report, problems.distinct())
        } finally { if (keep == null || (n >= 1000 && !over)) out.delete() }
    }

    private fun line(n: Int, r: ChangeReport, problems: List<String>): String =
        "  %4d: files %d→%d largest %dk→%dk over %d | fonts %d faces %d files %d sizes %d | colours −%d ~%d grounds %d frames %d | lh %d just %d imp %d layout %d space %d | inline %d old %d div-p %d empty %d | notes %d toc %d nested %d | cover %d%s data %d | %dk→%dk%s".format(
            n, r.filesBefore, r.filesAfter, r.largestBefore / 1024, r.largestAfter / 1024, r.oversize, r.fonts, r.fontFaces, r.fontFiles, r.sizes, r.coloursRemoved, r.coloursAdjusted, r.backgrounds, r.frames,
            r.lineHeights, r.justified, r.important, r.layout, r.spacing, r.inlineStyles, r.oldMarkup, r.paragraphs, r.emptyTags, r.notes, r.tocEntries, r.tocNested, r.cover, if (r.coverPage) "p" else "", r.dataImages,
            r.bytesBefore / 1024, r.bytesAfter / 1024, if (problems.isEmpty()) "" else "  !! " + problems.joinToString("; "),
        )

    @Test fun theSamplesAreNormalised() {
        val samples = directory("sehon.samples.dir")
        assumeTrue(samples != null)
        val books = samples!!.listFiles().orEmpty().filter { it.isFile && it.name.endsWith(".epub", true) }.sortedBy { it.length() }
        assumeTrue(books.isNotEmpty())
        var bad = 0
        books.forEachIndexed { n, file ->
            val c = check(file, n) ?: return@forEachIndexed
            println(line(n, c.report, c.problems))
            if (c.problems.isNotEmpty()) bad++
        }
        assertEquals(0, bad)
    }

    /**
     * The books that are no EPUB — FictionBook and Microsoft Reader among the samples — made
     * into one and normalised. A Kindle book is made into an EPUB by libmobi, which is native:
     * "SEHON_KINDLE_EPUBS" names a directory of such EPUBs, made on the PC by the same bridge.
     * "SEHON_DOCUMENTS" names a directory of office documents, pages and texts to convert —
     * made from a sample with Calibre and LibreOffice, since the library holds next to none.
     * What the library does hold of these kinds is converted too.
     */
    @Test fun theOtherKindsAreConverted() {
        val samples = directory("sehon.samples.dir")
        val kindle = directory("sehon.kindle.epubs")
        val documents = directory("sehon.documents")
        val library = directory("sehon.library.dir")
        assumeTrue(samples != null || kindle != null || documents != null || library != null)
        var bad = 0
        var n = 2000
        fun look(kind: String, made: File, millis: Long) {
            val c = check(made, n++)
            if (c == null) { println("  $kind: refused"); bad++; return }
            println("  $kind in $millis ms, letters ${c.report.textAfter}:" + line(n, c.report, c.problems).substringAfter(':'))
            if (c.problems.isNotEmpty()) bad++
        }
        (samples?.listFiles().orEmpty().toList() + documents?.listFiles().orEmpty().toList() + library?.listFiles().orEmpty().toList()).filter { it.isFile }.sortedBy { it.length() }.forEach { file ->
            val kind = BookKind.of(file.name) ?: return@forEach
            if (kind == BookKind.EPUB || kind == BookKind.MOBI || kind == BookKind.AZW3 || kind == BookKind.AZW4 || kind.keeps) return@forEach
            val made = File.createTempFile("sehon-kind", ".epub")
            try {
                val started = System.nanoTime()
                try {
                    when (kind) {
                        BookKind.LIT -> shiroikuma.sehon.core.input.LitToEpub.convert(file, made)
                        BookKind.FB2, BookKind.FB2_ZIP -> shiroikuma.sehon.core.input.Fb2ToEpub.convert(file, kind == BookKind.FB2_ZIP, made)
                        BookKind.HTML, BookKind.HTMLZ -> shiroikuma.sehon.core.input.HtmlToEpub.convert(file, kind == BookKind.HTMLZ, made)
                        BookKind.TXT -> shiroikuma.sehon.core.input.TextToEpub.convert(file, made)
                        else -> shiroikuma.sehon.core.input.OfficeToEpub.convert(kind, file, made)
                    }
                } catch (e: Exception) { println("  ${kind.label}: not converted — ${e.javaClass.simpleName}: ${e.message}"); bad++; return@forEach }
                System.getProperty("sehon.epub.out")?.let { made.copyTo(File(it, "plain-${kind.label}.epub"), overwrite = true) }
                look(kind.label, made, (System.nanoTime() - started) / 1_000_000)
            } finally { made.delete() }
        }
        kindle?.listFiles().orEmpty().filter { it.isFile && it.name.endsWith(".epub") }.sortedBy { it.name }.forEach { look("Kindle", it, 0) }
        assertEquals(0, bad)
    }

    @Test fun theLibrarysEpubsAreNormalised() {
        val library = directory("sehon.library.dir")
        assumeTrue(library != null)
        val all = library!!.walkTopDown().maxDepth(2).filter { it.isFile && it.name.endsWith(".epub", true) }.sortedBy { it.name }.toList()
        assumeTrue(all.isNotEmpty())
        val wanted = System.getProperty("sehon.epub.count")?.toIntOrNull() ?: 150
        val step = maxOf(1, all.size / wanted)
        var done = 0; var refused = 0; var failed = 0; var bad = 0; var over = 0; var notes = 0; var nested = 0
        val started = System.currentTimeMillis()
        all.filterIndexed { i, _ -> i % step == 0 }.forEachIndexed { n, file ->
            val c = try { check(file, 1000 + n) } catch (e: Exception) { failed++; println("  ${1000 + n}: failed ${e.javaClass.simpleName} at ${e.stackTrace.firstOrNull { it.className.startsWith("shiroikuma") }}"); return@forEachIndexed }
            if (c == null) { refused++; return@forEachIndexed }
            done++
            if (c.report.oversize > 0) over++
            if (c.report.notes > 0) notes++
            if (c.report.tocNested > 0) nested++
            if (c.problems.isNotEmpty()) { bad++; println(line(1000 + n, c.report, c.problems)) }
        }
        println("library EPUBs: $done normalised in ${(System.currentTimeMillis() - started) / 1000} s, $refused refused, $failed failed, $bad with problems; with a file over the limit $over, with notes marked $notes, with a second level made $nested")
        assertEquals(0, failed)
        assertTrue(bad <= done / 50)
    }

    /**
     * The repair of the library: every EPUB is looked at as the index looks at it — the size of
     * its largest page, from the archive's list — and those with a page over the limit are made
     * anew with their own metadata, as "Repair" does. "SEHON_REPAIR_COUNT" says how many.
     */
    @Test fun theLibrarysOversizedBooksAreRepaired() {
        val library = directory("sehon.library.dir")
        assumeTrue(library != null)
        val all = library!!.walkTopDown().maxDepth(2).filter { it.isFile && it.name.endsWith(".epub", true) }.sortedBy { it.name }.toList()
        assumeTrue(all.isNotEmpty())
        var unreadable = 0; var made = 0
        val began = System.currentTimeMillis()
        val large = all.filter { file ->
            val reading = java.io.RandomAccessFile(file, "r").use { shiroikuma.sehon.core.library.BookReader.read(BookKind.EPUB, shiroikuma.sehon.core.pdf.PdfChannel(it.channel)) }
            if (reading.state != shiroikuma.sehon.core.library.Inner.READ) unreadable++
            if (reading.made) made++
            reading.largest > shiroikuma.sehon.core.library.LibraryCheck.OVERSIZE
        }
        println("library: ${all.size} EPUBs looked at in ${(System.currentTimeMillis() - began) / 1000} s; with a page over 500 KB ${large.size}, made by the app $made, unreadable $unreadable")
        val wanted = System.getProperty("sehon.repair.count")?.toIntOrNull() ?: 12
        val step = maxOf(1, large.size / maxOf(1, wanted))
        var done = 0; var refused = 0; var failed = 0; var bad = 0; var still = 0; var kept = 0
        val started = System.currentTimeMillis()
        large.filterIndexed { i, _ -> i % step == 0 }.forEachIndexed { n, file ->
            val c = try { check(file, 3000 + n, own = true) } catch (e: Exception) { failed++; println("  ${3000 + n}: failed ${e.javaClass.simpleName} at ${e.stackTrace.firstOrNull { it.className.startsWith("shiroikuma") }}"); return@forEachIndexed }
            if (c == null) { refused++; return@forEachIndexed }
            done++
            // What "Repair" asks before it writes: every letter kept, no link broken that was whole.
            if (c.report.textKept && c.report.brokenAfter <= c.report.brokenBefore) kept++
            if (c.report.largestAfter > shiroikuma.sehon.core.library.LibraryCheck.OVERSIZE) still++
            if (c.problems.isNotEmpty()) { bad++; println(line(3000 + n, c.report, c.problems)) }
        }
        println("library repair: $done made anew in ${(System.currentTimeMillis() - started) / 1000} s, $refused refused, $failed failed, $bad with problems; would be written $kept, still with a page over 500 KB $still")
        assertEquals(0, failed)
    }

    /** New metadata alone: every other file of the book comes out byte for byte. */
    @Test fun metadataAloneLeavesTheBook() {
        val samples = directory("sehon.samples.dir")
        assumeTrue(samples != null)
        val books = samples!!.listFiles().orEmpty().filter { it.isFile && it.name.endsWith(".epub", true) }
        assumeTrue(books.isNotEmpty())
        books.forEach { file ->
            val meta = Prefill.of(file, file.name, BookKind.EPUB).copy(tags = listOf("history", "essay"), series = "A series", seriesIndex = "2")
            val out = File.createTempFile("sehon", ".epub")
            try {
                EpubMetaWriter.rewrite(file, out, meta)
                ZipFile(file).use { a -> ZipFile(out).use { b ->
                    val opf = EpubBook(file).use { it.opfPath }
                    a.entries().asSequence().filter { !it.isDirectory && it.name != opf }.forEach { e ->
                        val other = b.getEntry(e.name)
                        assertTrue(other != null && a.getInputStream(e).use { it.readBytes() }.contentEquals(b.getInputStream(other).use { it.readBytes() }))
                    }
                } }
                val wasXml = EpubBook(file).use { EpubFixtures.wellFormed(it.bytes(it.opfPath)!!) }
                if (wasXml) assertTrue(EpubBook(out).use { EpubFixtures.wellFormed(it.bytes(it.opfPath)!!) })
                val read = OpfMeta.read(out)!!
                assertEquals(listOf("essay", "history"), read.tags)
                assertEquals("A series", read.series)
                assertEquals(meta.authors, read.authors)
            } finally { out.delete() }
        }
        println("metadata alone: ${books.size} books, every other file unchanged")
    }
}
