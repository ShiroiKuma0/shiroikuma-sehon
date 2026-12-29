package shiroikuma.sehon.core

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import shiroikuma.sehon.core.input.BookKind
import shiroikuma.sehon.core.meta.BookMeta
import shiroikuma.sehon.core.meta.FileName
import shiroikuma.sehon.core.meta.NameParser
import shiroikuma.sehon.core.meta.Prefill
import shiroikuma.sehon.core.meta.Vocabulary
import shiroikuma.sehon.core.pdf.PdfFile
import shiroikuma.sehon.core.pdf.PdfJoined
import shiroikuma.sehon.core.pdf.PdfDocument
import shiroikuma.sehon.core.pdf.PdfMeta
import shiroikuma.sehon.core.pdf.PdfProblem
import shiroikuma.sehon.core.pdf.PdfTrouble
import shiroikuma.sehon.core.pdf.PdfWriter

/**
 * Against real books, where "local.properties" names them; skipped otherwise. Nothing of a book
 * is printed but counts.
 */
class RealBooksTest {
    private fun directory(key: String): File? = System.getProperty(key)?.let(::File)?.takeIf { it.isDirectory }

    @Test fun theLibrarysNames() {
        val library = directory("sehon.library.dir")
        assumeTrue(library != null)
        val names = library!!.walkTopDown().maxDepth(2).filter { it.isFile && BookKind.of(it.name) != null }.map { it.name }.toList()
        assumeTrue(names.isNotEmpty())
        val parsed = names.mapNotNull { name -> NameParser.template(name)?.let { name to it } }
        // A name parsed and written again is the same name — where its number names a language.
        val same = parsed.count { (name, book) -> FileName.of(book, name.substringAfterLast('.')) == name }
        val v = Vocabulary.of(names.asSequence())
        println("library: ${names.size} books, ${parsed.size} in the library's form, $same written again the same; ${v.tags.size} tags, ${v.authors.size} authors")
        assertTrue(parsed.size >= names.size * 0.98)
        assertTrue(same >= parsed.size * 0.95)
    }

    @Test fun theSamplesAreFilledIn() {
        val samples = directory("sehon.samples.dir")
        assumeTrue(samples != null)
        val books = samples!!.listFiles().orEmpty().filter { it.isFile && BookKind.of(it.name) != null }
        assumeTrue(books.isNotEmpty())
        var titles = 0; var authors = 0; var languages = 0
        books.forEach { file ->
            val book = Prefill.of(file, file.name, BookKind.of(file.name)!!)
            if (book.title.isNotBlank()) titles++
            if (book.authors.isNotEmpty()) authors++
            if (book.language.isNotEmpty()) languages++
        }
        println("samples: ${books.size} books; with a title $titles, with authors $authors, with a language $languages")
        assertTrue(titles == books.size)
        assertTrue(authors >= books.size - 1)
    }

    /**
     * Every PDF of the library, and of the directory "pdfs.dir" names (PDFs as they were bought,
     * before any program rewrote them), gets its update — which the writer reads back itself — without a
     * byte being written anywhere: how many are written, how many refused, and why. With
     * "sehon.pdf.out" set, some of the smaller ones are written out whole, numbered, with the
     * path of their original beside them, for a look with other programs.
     */
    /**
     * Every Kindle print replica (AZW4) of the library and of "pdfs.dir": the PDF is taken out,
     * must lie in the Kindle file byte for byte, and must take the metadata like any PDF.
     */
    @Test fun theLibrarysPrintReplicas() {
        val files = listOfNotNull(directory("sehon.library.dir"), directory("sehon.pdfs.dir"))
            .flatMap { it.walkTopDown().maxDepth(4).filter { f -> f.isFile && BookKind.of(f.name) == BookKind.AZW4 }.sortedBy { f -> f.path }.toList() }
        assumeTrue(files.isNotEmpty())
        val meta = BookMeta(title = "Tichý přístav, the", authors = listOf("Ann Example"), tags = listOf("history"), language = "ces", year = 2024)
        val now = java.time.ZonedDateTime.parse("2026-12-29T22:30:00+01:00")
        val out = File.createTempFile("sehon", ".pdf")
        val counts = java.util.TreeMap<String, Int>()
        try {
            files.forEach { file ->
                val outcome = try {
                    when {
                        !shiroikuma.sehon.core.input.KindleReplica.isOne(file) -> "no replica that can be read"
                        !shiroikuma.sehon.core.input.KindleReplica.pdf(file, out) -> "not taken out"
                        else -> PdfFile(out).use { source ->
                            val update = PdfWriter.update(source, meta, now)
                            val after = PdfMeta.of(PdfDocument(PdfJoined(source, update.tail)))
                            if (after.title == meta.title && after.authors == meta.authors) "taken out and written" else "written, not read back"
                        }
                    }
                } catch (e: PdfProblem) { "pdf " + e.trouble.name.lowercase() } catch (e: Throwable) { "crash: " + e.javaClass.simpleName }
                counts.merge(outcome, 1, Int::plus)
            }
        } finally { out.delete() }
        println("print replicas: ${files.size}; $counts")
        assertTrue(counts.keys.none { it.startsWith("crash") || it == "not taken out" || it == "written, not read back" })
    }

    /**
     * Every PDF of the library and of "pdfs.dir" takes a cover, in front of its first page and in
     * its place — or says why not. A file with its maker's restrictions must be refused. With
     * "sehon.pdf.out" a few results are written out whole, for other programs to open.
     */
    @Test fun theLibrarysPdfsTakeACover() {
        val files = listOfNotNull(directory("sehon.library.dir"), directory("sehon.pdfs.dir"))
            .flatMap { it.walkTopDown().maxDepth(4).filter { f -> f.isFile && f.length() > 0 && f.name.endsWith(".pdf", ignoreCase = true) }.sortedBy { f -> f.path }.toList() }
        assumeTrue(files.isNotEmpty())
        val picture = java.io.ByteArrayOutputStream().also { out ->
            val image = java.awt.image.BufferedImage(600, 900, java.awt.image.BufferedImage.TYPE_INT_RGB)
            for (x in 0 until 600) for (y in 0 until 900) image.setRGB(x, y, if (y < 300) 0x224466 else if ((x / 50 + y / 50) % 2 == 0) 0xDDCCBB else 0x886644)
            javax.imageio.ImageIO.write(image, "jpg", out)
        }.toByteArray()
        val meta = BookMeta(title = "Tichý přístav", authors = listOf("Ann Example"), language = "ces", year = 2024)
        val now = java.time.ZonedDateTime.parse("2026-12-29T23:30:00+01:00")
        val out = System.getProperty("sehon.pdf.out")?.let(::File)?.also { it.mkdirs() }
        val counts = java.util.TreeMap<String, Int>()
        val reasons = java.util.TreeMap<String, Int>()
        var copies = 0
        val started = System.currentTimeMillis()
        files.forEachIndexed { n, file ->
            for (replace in listOf(false, true)) {
                val how = if (replace) "in place" else "in front"
                val outcome = try {
                    PdfFile(file).use { source ->
                        val restricted = runCatching { PdfDocument(source).restricted }.getOrDefault(false)
                        try {
                            val update = PdfWriter.update(source, meta, now, cover = shiroikuma.sehon.core.pdf.PdfCover(picture, replace))
                            if (restricted) "RESTRICTED BUT WRITTEN" else {
                                if (out != null && file.length() < 6_000_000 && n % 40 == 0 && copies < 60) {
                                    copies++
                                    File(out, "real-cover-$copies.pdf").outputStream().use { o -> file.inputStream().use { it.copyTo(o) }; o.write(update.tail) }
                                }
                                "written"
                            }
                        } catch (e: PdfProblem) {
                            if (e.trouble == PdfTrouble.DAMAGED) reasons.merge(e.message.orEmpty().replace(Regex("\\d+"), "N").take(70), 1, Int::plus)
                            e.trouble.name.lowercase()
                        }
                    }
                } catch (e: Throwable) {
                    reasons.merge("crash: " + e.javaClass.simpleName, 1, Int::plus)
                    "crashed"
                }
                counts.merge("$how: $outcome", 1, Int::plus)
            }
        }
        println("PDF covers: ${files.size} files in ${(System.currentTimeMillis() - started) / 1000} s; $counts; written out $copies")
        if (reasons.isNotEmpty()) println("PDF covers, why not: $reasons")
        assertTrue(counts.keys.none { it.endsWith("crashed") || it.endsWith("RESTRICTED BUT WRITTEN") })
    }

    @Test fun theLibrarysPdfs() {
        val files = listOfNotNull(directory("sehon.library.dir"), directory("sehon.pdfs.dir"))
            .flatMap { it.walkTopDown().maxDepth(4).filter { f -> f.isFile && f.length() > 0 && f.name.endsWith(".pdf", ignoreCase = true) }.sortedBy { f -> f.path }.toList() }
        assumeTrue(files.isNotEmpty())
        val meta = BookMeta(title = "Tichý přístav, the", subtitle = "polní zápisky 静かな港", authors = listOf("Ann Example"), tags = listOf("history", "čeština"), language = "ces", year = 2024, isbn = "9788000000008")
        val now = java.time.ZonedDateTime.parse("2026-12-27T15:30:00+01:00")
        val out = System.getProperty("sehon.pdf.out")?.let(::File)?.also { it.mkdirs() }
        val counts = java.util.TreeMap<String, Int>()
        val reasons = java.util.TreeMap<String, Int>()
        val kinds = HashMap<String, Int>()
        var copies = 0
        val started = System.currentTimeMillis()
        files.forEach { file ->
            val outcome = try {
                PdfFile(file).use { source ->
                    val update = PdfWriter.update(source, meta, now)
                    val kind = update.notes.joinToString(" ").let { n -> (if ("xref=stream" in n) "stream" else "table") + (if ("catalog=true" in n) "+catalog" else "") + (if ("info=true" in n) "+info" else "") + (Regex("strings=(\\w+)").find(n)?.let { "+" + it.groupValues[1].lowercase() } ?: "") }
                    counts.merge("written $kind", 1, Int::plus)
                    // A few of every kind are written out whole — and every restricted one, whatever its size.
                    val restricted = "restricted=true" in update.notes.last()
                    if (out != null && (restricted || (file.length() < 12_000_000 && kinds.merge(kind, 1, Int::plus)!! <= 8))) {
                        copies++
                        File(out, "real-$copies.pdf").outputStream().use { o -> file.inputStream().use { it.copyTo(o) }; o.write(update.tail) }
                        File(out, "real-$copies.txt").writeText(file.path)
                    }
                    "written"
                }
            } catch (e: PdfProblem) {
                if (e.trouble == PdfTrouble.DAMAGED) reasons.merge(e.message.orEmpty().replace(Regex("\\d+"), "N").take(60), 1, Int::plus)
                e.trouble.name.lowercase()
            } catch (e: Throwable) {
                reasons.merge("crash: " + e.javaClass.simpleName, 1, Int::plus)
                "crashed"
            }
            counts.merge(outcome, 1, Int::plus)
        }
        println("PDFs: ${files.size} in ${(System.currentTimeMillis() - started) / 1000} s; $counts")

        // The tags alone, as a run over many books adds them: the update is made and read back, and the rest of what the file says must stand as it was.
        val tagged = java.util.TreeMap<String, Int>()
        val begun = System.currentTimeMillis()
        files.forEach { file ->
            val outcome = try {
                PdfFile(file).use { source ->
                    val before = PdfMeta.of(PdfDocument(source))
                    val update = PdfWriter.update(source, BookMeta(tags = before.tags + "sehon-added"), now, tagsOnly = true)
                    val after = PdfMeta.of(PdfDocument(PdfJoined(source, update.tail)))
                    val kept = before.copy(tags = emptyList()) == after.copy(tags = emptyList())
                    // A block that was no XML and held text no reader could take reads better once it is set right: that is no change of what the file says.
                    fun garbled(m: BookMeta) = (listOf(m.title, m.publisher, m.description) + m.authors).any { t -> t.any { it == '\uFFFD' || it < ' ' && it != '\n' && it != '\t' } }
                    val tags = after.tags.map { it.lowercase() }.toSet() == (before.tags + "sehon-added").map { it.lowercase() }.toSet()
                    if (!kept && garbled(before) && !garbled(after)) "written, garbled text set right" else if (!kept) "the rest changed" else if (!tags) "the tags differ" else "written"
                }
            } catch (e: PdfProblem) {
                if (e.trouble == PdfTrouble.DAMAGED) "refused: " + e.message.orEmpty().replace(Regex("\\d+"), "N").take(60) else e.trouble.name.lowercase()
            } catch (e: Throwable) { "crash: " + e.javaClass.simpleName }
            tagged.merge(outcome, 1, Int::plus)
        }
        println("PDFs, the tags alone: ${files.size} in ${(System.currentTimeMillis() - begun) / 1000} s; $tagged")
        assertTrue(tagged.keys.none { it.startsWith("crash") || it == "the rest changed" || it == "the tags differ" })
        println("PDFs refused as damaged, by reason: $reasons")
        assertTrue((counts["crashed"] ?: 0) == 0)
    }

    /** The whole library read as the index reads it: how long it takes, and what is found. Counts only. */
    @Test fun theLibrarysIndex() {
        val files = directory("sehon.library.dir")?.listFiles()?.filter { it.isFile }?.sortedBy { it.name }.orEmpty()
        assumeTrue(files.isNotEmpty())
        val started = System.currentTimeMillis()
        val books = files.map { file ->
            val book = shiroikuma.sehon.core.library.LibraryBook.of(file.name, file.length(), file.lastModified(), shiroikuma.sehon.core.meta.LanguageCodes.DEFAULTS)
            val reading = PdfFile(file).use { shiroikuma.sehon.core.library.BookReader.read(book.kind, it) }
            book.copy(inner = shiroikuma.sehon.core.library.LibraryBook.kept(reading.meta), state = reading.state, restricted = reading.restricted)
        }
        val seconds = (System.currentTimeMillis() - started) / 1000
        val variants = shiroikuma.sehon.core.library.LibraryCheck.variants(books)
        val states = java.util.TreeMap<String, Int>()
        val findings = java.util.TreeMap<String, Int>()
        books.forEach { b ->
            states.merge("${b.kind?.label ?: "?"} ${b.state.name.lowercase()}", 1, Int::plus)
            shiroikuma.sehon.core.library.LibraryCheck.findings(b, variants).forEach { findings.merge(it.name.lowercase() + (if (b.kind == shiroikuma.sehon.core.input.BookKind.PDF) " pdf" else " other"), 1, Int::plus) }
        }
        val stored = books.joinToString("\n") { it.encode() }
        // The stored lines give the same books back; a difference is counted, never printed.
        assertTrue(stored.lines().map { shiroikuma.sehon.core.library.LibraryBook.decode(it, shiroikuma.sehon.core.meta.LanguageCodes.DEFAULTS) }.zip(books).count { (a, b) -> a != b } == 0)
        println("Index: ${books.size} books in $seconds s; $states")
        // The names the app would correct: how many, how many are in order after, and how many would meet a name that is taken.
        val names = books.mapTo(HashSet()) { it.name }
        val fixed = books.mapNotNull { b -> shiroikuma.sehon.core.meta.NameFix.fix(b.name)?.let { b.name to it } }
        val fixes = fixed.map { it.first to it.second.name }
        println("Index renames: ${fixes.size} proposed; without the article ${books.count { shiroikuma.sehon.core.meta.NameFix.proposal(it.name, articleLast = false) != null }}; not sure ${fixed.count { !it.second.sure }}; with a subtitle made ${fixes.count { "; " in it.second && "; " !in it.first }}; exact after=${fixes.count { NameParser.exact(it.second) }}; taken=${fixes.count { it.second in names }}; twice=${fixes.size - fixes.map { it.second }.toSet().size}")
        // What a run over many books would propose, for the books whose name names nobody and for those whose name and metadata differ.
        val nobody = books.filter { shiroikuma.sehon.core.library.Finding.NOBODY in shiroikuma.sehon.core.library.LibraryCheck.findings(it, variants) }
        val differing = books.filter { shiroikuma.sehon.core.library.Finding.DIFFERS in shiroikuma.sehon.core.library.LibraryCheck.findings(it, variants) }
        fun proposals(of: List<shiroikuma.sehon.core.library.LibraryBook>): String {
            val made = of.map { it to shiroikuma.sehon.core.library.BookFix.propose(it) }
            val renamed = made.map { (b, m) -> b.name to shiroikuma.sehon.core.library.BookFix.name(b.name, m) }.filter { it.first != it.second }
            val twice = renamed.groupingBy { it.second }.eachCount()
            return "${of.size} books: renamed ${renamed.size}, of them to a name that is taken ${renamed.count { it.second in names || (twice[it.second] ?: 0) > 1 }}; " +
                "an author found ${made.count { (b, m) -> shiroikuma.sehon.core.library.BookFix.nobody(b.named?.authors.orEmpty()) && !shiroikuma.sehon.core.library.BookFix.nobody(m.authors) }}; " +
                "still nobody ${made.count { (_, m) -> shiroikuma.sehon.core.library.BookFix.nobody(m.authors) }}; several authors ${made.count { (b, m) -> shiroikuma.sehon.core.library.BookFix.nobody(b.named?.authors.orEmpty()) && m.authors.size > 1 }}; " +
                "another year ${made.count { (b, m) -> b.named?.year != m.year }}; metadata to write ${made.count { (b, m) -> b.state == shiroikuma.sehon.core.library.Inner.READ && shiroikuma.sehon.core.library.BookFix.differs(b.inner, m) }}; " +
                "in the template after ${renamed.count { shiroikuma.sehon.core.meta.NameParser.exact(it.second) }}"
        }
        println("Index fixes, author unknown: ${proposals(nobody)}")
        println("Index fixes, name differs: ${proposals(differing)}")
        println("Index findings: $findings; clean=${books.count { shiroikuma.sehon.core.library.LibraryCheck.findings(it, variants).isEmpty() }} spellings=${variants.size} stored=${stored.length / 1024} KiB")
    }

    /**
     * Every DjVu of the library, written anew with metadata into a scratch file: the metadata
     * reads back, and every part that was there is there to the byte. "SEHON_DJVU_CHECK" names
     * a program that opens a document with DjVuLibre itself — the second opinion; it is handed
     * the file and the title, and says "title-as-given 1" and "errors 0" for a sound one.
     */
    @Test fun theLibrarysDjvus() {
        val dir = directory("sehon.library.dir")
        assumeTrue(dir != null)
        val check = System.getProperty("sehon.djvu.check")?.let(::File)?.takeIf { it.canExecute() }
        fun said(vararg a: String): String = ProcessBuilder(*a).redirectErrorStream(true).start().let { p -> p.inputStream.bufferedReader().readText().trim().also { p.waitFor() } }
        fun sha(s: PdfFile, from: Long, n: Int): String {
            val md = java.security.MessageDigest.getInstance("SHA-1")
            var at = from
            while (at < from + n) { val b = s.read(at, minOf(1 shl 20, (from + n - at).toInt())); md.update(b); at += b.size }
            return md.digest().joinToString("") { "%02x".format(it) }
        }
        val meta = BookMeta(title = "Proba ĚŠČ 題名", authors = listOf("Anna One", "Bořek Two"), tags = listOf("tag one", "心理学"), language = "eng", year = 2001, date = "2001", publisher = "Vzor")
        val out = File.createTempFile("sehon", ".djvu")
        var n = 0; var bad = 0; var had = 0; var shared = 0; var single = 0; var checked = 0
        try {
            dir!!.listFiles().orEmpty().filter { BookKind.of(it.name) == BookKind.DJVU }.sortedBy { it.length() }.forEach { f ->
                n++
                val problems = ArrayList<String>()
                try {
                    val before = PdfFile(f).use { s ->
                        val d = shiroikuma.sehon.core.djvu.DjvuDoc(s)
                        if (!d.bundle) single++
                        if (d.parts.any { it.shared }) shared++
                        val m = d.meta()
                        if (m.title.isNotBlank() || m.authors.isNotEmpty()) had++
                        d.parts.map { Triple(it.id, it.shared, sha(s, it.offset, it.size)) }
                    }
                    shiroikuma.sehon.core.djvu.DjvuDoc.write(f, out, meta, java.time.ZonedDateTime.now())
                    PdfFile(out).use { s ->
                        val d = shiroikuma.sehon.core.djvu.DjvuDoc(s)
                        val m = d.meta()
                        if (m.title != meta.title || m.authors != meta.authors || m.tags.toSet() != meta.tags.toSet() || m.year != 2001 || m.language != "eng" || m.publisher != "Vzor") problems.add("the metadata does not read back")
                        if (!d.sound()) problems.add("a part does not end where the directory says")
                        val after = d.parts.associate { it.id to sha(s, it.offset, it.size) }
                        if (before.any { !it.second && after[it.first] != it.third }) problems.add("a part has changed")
                    }
                    if (check != null) {
                        checked++
                        val a = said(check.path, f.path).substringAfter("xmp").substringAfter(" | ")
                        val whole = said(check.path, out.path, meta.title)
                        if (a != whole.substringAfter("xmp").substringAfter(" | ")) problems.add("DjVuLibre sees other pages")
                        if (!whole.contains("title-as-given 1") || whole.contains("xmp -1") || !whole.endsWith("errors 0")) problems.add("DjVuLibre does not read the metadata")
                    }
                } catch (e: Throwable) { problems.add(e.toString()) }
                if (problems.isNotEmpty()) { bad++; println("DjVu $n (${f.length() / 1024}k): " + problems.joinToString("; ")) }
            }
        } finally { out.delete() }
        println("DjVu: books $n, of one page $single, with shared annotations $shared, with a title or an author $had, opened by DjVuLibre $checked, problems $bad")
        assertTrue(bad == 0)
    }
}
