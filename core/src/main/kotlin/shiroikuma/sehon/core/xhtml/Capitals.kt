package shiroikuma.sehon.core.xhtml

import java.io.File
import shiroikuma.sehon.core.epub.EpubBook

/**
 * The words a book's own text writes with a capital in the middle of a sentence: names, and in
 * German the nouns. A title in sentence case keeps the capital of such a word.
 */
object Capitals {
    private val WORD = Regex("\\p{L}[\\p{L}'’]*")

    /** How much text is read at most, in characters. */
    private const val ENOUGH = 1_500_000

    /** The words, in lowercase, that [texts] write capitalised in mid-sentence more often than not. */
    fun of(texts: Sequence<String>): Set<String> {
        val upper = HashMap<String, Int>()
        val lower = HashMap<String, Int>()
        var read = 0
        for (text in texts) {
            WORD.findAll(text).forEach { m ->
                val w = m.value
                if (w.length < 2) return@forEach
                if (w[0].isLowerCase()) { lower.merge(w.lowercase(), 1, Int::plus); return@forEach }
                if (!w[0].isUpperCase() || w.none { it.isLowerCase() }) return@forEach
                // In mid-sentence: a letter, a figure or a comma stands before it.
                var k = m.range.first - 1
                while (k >= 0 && text[k] == ' ') k--
                if (k >= 0 && (text[k].isLetterOrDigit() || text[k] == ',' || text[k] == ';')) upper.merge(w.lowercase(), 1, Int::plus)
            }
            read += text.length
            if (read > ENOUGH) break
        }
        return upper.filter { (w, n) -> n > (lower[w] ?: 0) }.keys
    }

    /** The same for the EPUB in [file]; null for a file that cannot be read. */
    fun ofEpub(file: File): Set<String>? = runCatching {
        EpubBook(file).use { book ->
            of(book.spine.asSequence().mapNotNull { (item, _) -> book.text(item.path) }.flatMap { text ->
                val doc = Doc(text)
                if (doc.body < 0) emptySequence() else (doc.bodyStart until doc.bodyEnd).asSequence().filter { doc.tokens[it].kind == Kind.TEXT }.map { Entities.decode(doc.source(it)) }
            })
        }
    }.getOrNull()
}
