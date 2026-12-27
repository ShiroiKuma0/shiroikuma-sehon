package shiroikuma.sehon.core.tool

import java.io.File
import shiroikuma.sehon.core.input.BookKind
import shiroikuma.sehon.core.meta.Vocabulary

/**
 * Writes the list of tags the app carries: the tags in the names of the library's books, each
 * with the number of books that carry it, the most used first. Run on the PC by the Gradle task
 * ":core:updateTags" — `main(library directory, file to write)`. Only tags are written: no title
 * and no author leaves the library.
 */
object TagList {
    @JvmStatic
    fun main(args: Array<String>) {
        val library = File(args[0])
        val out = File(args[1])
        require(library.isDirectory) { "no such directory: $library" }
        val names = library.walkTopDown().maxDepth(2).filter { it.isFile && BookKind.of(it.name) != null }.map { it.name }
        val learned = Vocabulary.of(names)
        val tags = Vocabulary(learned.tagsByUse.associateWith { learned.tags.getValue(it) }, emptyMap(), learned.books)
        out.parentFile.mkdirs()
        out.writeText(tags.encode())
        println("${tags.tags.size} tags from ${tags.books} books -> $out")
    }
}
