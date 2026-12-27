package shiroikuma.sehon.core

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import shiroikuma.sehon.core.input.BookKind
import shiroikuma.sehon.core.meta.FileName
import shiroikuma.sehon.core.meta.NameParser
import shiroikuma.sehon.core.meta.Prefill
import shiroikuma.sehon.core.meta.Vocabulary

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
}
