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
        val fixes = books.mapNotNull { b -> shiroikuma.sehon.core.meta.NameFix.proposal(b.name)?.let { b.name to it } }
        println("Index renames: ${fixes.size} proposed; exact after=${fixes.count { NameParser.exact(it.second) }}; taken=${fixes.count { it.second in names }}; twice=${fixes.size - fixes.map { it.second }.toSet().size}")
        println("Index findings: $findings; clean=${books.count { shiroikuma.sehon.core.library.LibraryCheck.findings(it, variants).isEmpty() }} spellings=${variants.size} stored=${stored.length / 1024} KiB")
    }
}
