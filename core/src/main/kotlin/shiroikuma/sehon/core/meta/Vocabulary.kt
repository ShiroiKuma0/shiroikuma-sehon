package shiroikuma.sehon.core.meta

import java.text.Normalizer
import java.util.Locale

/**
 * The tags and the authors in use, with how many books carry each: learned from the names of
 * files in the library's form.
 */
class Vocabulary(val tags: Map<String, Int>, val authors: Map<String, Int>, val books: Int) {
    /** The tags, the most used first; equally used ones by code point. */
    val tagsByUse: List<String> by lazy { tags.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).map { it.key } }

    private val foldedAuthors: List<Pair<String, String>> by lazy {
        authors.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).map { fold(it.key) to it.key }
    }

    /** The tags that hold every word of [query], the most used first; all of them for an empty query. */
    fun tagsLike(query: String): List<String> {
        val words = fold(query).split(' ').filter { it.isNotEmpty() }
        return if (words.isEmpty()) tagsByUse else tagsByUse.filter { tag -> val f = fold(tag); words.all { it in f } }
    }

    /** At most [limit] authors that hold every word of [query], the most used first; none for an empty query. */
    fun authorsLike(query: String, limit: Int): List<String> {
        val words = fold(query).split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        return foldedAuthors.asSequence().filter { (f, _) -> words.all { it in f } }.map { it.second }.take(limit).toList()
    }

    /** This vocabulary and [other] together: a tag or an author of both counts for both. */
    operator fun plus(other: Vocabulary): Vocabulary {
        if (other.tags.isEmpty() && other.authors.isEmpty()) return this
        val t = LinkedHashMap(tags); other.tags.forEach { (k, v) -> t.merge(k, v, Int::plus) }
        val a = LinkedHashMap(authors); other.authors.forEach { (k, v) -> a.merge(k, v, Int::plus) }
        return Vocabulary(t, a, books + other.books)
    }

    /** The vocabulary as lines: "books<TAB>n", then "t<TAB>count<TAB>tag" and "a<TAB>count<TAB>author". */
    fun encode(): String = buildString {
        append("books\t").append(books).append('\n')
        tags.forEach { (k, v) -> append("t\t").append(v).append('\t').append(k).append('\n') }
        authors.forEach { (k, v) -> append("a\t").append(v).append('\t').append(k).append('\n') }
    }

    companion object {
        val EMPTY = Vocabulary(emptyMap(), emptyMap(), 0)

        /** What the [names] of the library's files say; names of another form are passed over. */
        fun of(names: Sequence<String>, table: Map<String, String> = LanguageCodes.DEFAULTS): Vocabulary {
            val tags = HashMap<String, Int>()
            val authors = HashMap<String, Int>()
            var books = 0
            names.forEach { name ->
                val book = NameParser.template(name, table) ?: return@forEach
                books++
                book.tags.forEach { tags.merge(it, 1, Int::plus) }
                book.authors.forEach { authors.merge(it, 1, Int::plus) }
            }
            return Vocabulary(tags, authors, books)
        }

        fun decode(stored: String): Vocabulary {
            val tags = LinkedHashMap<String, Int>()
            val authors = LinkedHashMap<String, Int>()
            var books = 0
            stored.lineSequence().forEach { line ->
                val parts = line.split('\t', limit = 3)
                when {
                    parts.size == 2 && parts[0] == "books" -> books = parts[1].toIntOrNull() ?: 0
                    parts.size == 3 && parts[0] == "t" -> tags[parts[2]] = parts[1].toIntOrNull() ?: 1
                    parts.size == 3 && parts[0] == "a" -> authors[parts[2]] = parts[1].toIntOrNull() ?: 1
                }
            }
            return Vocabulary(tags, authors, books)
        }

        /** [text] for comparing: lower case, without accents. */
        fun fold(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFD).filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }.lowercase(Locale.ROOT).trim()
    }
}
