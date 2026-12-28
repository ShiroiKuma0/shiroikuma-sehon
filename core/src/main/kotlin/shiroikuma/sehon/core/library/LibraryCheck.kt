package shiroikuma.sehon.core.library

import shiroikuma.sehon.core.meta.BookMeta
import shiroikuma.sehon.core.meta.Vocabulary

/** What is worth a look in a book of the library. */
enum class Finding {
    /** The name is not what the file's metadata would give: the title or the authors differ, or the name has a part the library's form does not have. */
    DIFFERS,
    /** Tags of the name are missing in the file's metadata. */
    TAGS,
    /** An author of the book is written in more than one way across the library. */
    VARIANT,
    /** The file carries restrictions of its maker. */
    RESTRICTED,
    /** The file needs a password, or is locked by a rights handler. */
    LOCKED,
    /** The file cannot be read. */
    UNREADABLE,
    /** The name has nothing of the library's form. */
    LOOSE,
}

/**
 * The comparison of what a book's name says with the metadata the file carries. The name is taken
 * as the truth: it is what the library was ordered by.
 */
object LibraryCheck {
    private val ARTICLES = setOf("the", "a", "an", "der", "die", "das", "ein", "eine")
    private val NOBODY = setOf("unknown", "unknown author", "neznamy", "anonymous")

    /** The words of [text], folded: lower case, no accents, letters and digits only. */
    private fun words(text: String): List<String> = Vocabulary.fold(text).map { if (it.isLetterOrDigit()) it else ' ' }.joinToString("").split(' ').filter { it.isNotEmpty() }

    /** A title for comparing: its words without an article at either end. */
    internal fun titleKey(title: String): String {
        var w = words(title)
        if (w.size > 1 && w.first() in ARTICLES) w = w.drop(1)
        if (w.size > 1 && w.last() in ARTICLES) w = w.dropLast(1)
        return w.joinToString("")
    }

    /**
     * An author for comparing: the words of the name in order of the alphabet, without initials —
     * so that "Smith, Ann B." and "Ann Smith" are one. A name of one word keeps what it has.
     */
    fun authorKey(author: String): String {
        val w = words(author)
        val full = w.filter { it.length > 1 }
        return (if (full.size >= 2) full else w).sorted().joinToString(" ")
    }

    /**
     * The authors of a book for comparing: the words of all their names together, without
     * initials. A file often keeps several authors in one line, joined in its own way.
     */
    private fun authors(meta: BookMeta): Set<String> =
        meta.authors.filter { Vocabulary.fold(it) !in NOBODY }.flatMap(::words).filter { it.length > 1 && it != "and" }.toSet()

    private fun sameTitle(a: String, b: String): Boolean {
        val x = titleKey(a)
        val y = titleKey(b)
        if (x.isEmpty() || y.isEmpty()) return false
        // A name is often cut short, and a file often adds its subtitle: one that starts with the other is the same title.
        return x == y || (minOf(x.length, y.length) >= 4 && (x.startsWith(y) || y.startsWith(x)))
    }

    /** What is worth a look in [book]. [variants] are the authors written in more than one way: see [variants]. */
    fun findings(book: LibraryBook, variants: Set<String> = emptySet()): Set<Finding> {
        val out = LinkedHashSet<Finding>()
        val named = book.named
        if (named == null) out.add(Finding.LOOSE)
        // A name read only in part differs from what the form would give, whatever the file says.
        if (named != null && !book.exact) out.add(Finding.DIFFERS)
        if (named != null && named.authors.any { it in variants }) out.add(Finding.VARIANT)
        when (book.state) {
            Inner.UNREADABLE -> out.add(Finding.UNREADABLE)
            Inner.PASSWORD, Inner.DRM -> out.add(Finding.LOCKED)
            else -> Unit
        }
        if (book.restricted) out.add(Finding.RESTRICTED)
        val inner = book.inner
        if (named != null && inner != null && book.state == Inner.READ) {
            val people = authors(named)
            if (!sameTitle(named.title, listOf(inner.title, inner.subtitle).filter { it.isNotBlank() }.joinToString(" ")) && !sameTitle(named.title, inner.title)) out.add(Finding.DIFFERS)
            else if (people.isNotEmpty() && people != authors(inner)) out.add(Finding.DIFFERS)
            val has = inner.tags.map(Vocabulary::fold).toSet()
            if (named.tags.any { Vocabulary.fold(it) !in has }) out.add(Finding.TAGS)
        }
        return out
    }

    /** The authors, as the names write them, that are written in more than one way across [books]. */
    fun variants(books: Collection<LibraryBook>): Set<String> {
        val byKey = HashMap<String, MutableSet<String>>()
        books.forEach { b -> b.named?.authors?.forEach { a -> val k = authorKey(a); if (k.isNotEmpty() && k !in NOBODY) byKey.getOrPut(k) { HashSet() }.add(a) } }
        return byKey.values.filter { it.size > 1 }.flatten().toSet()
    }
}
