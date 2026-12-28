package shiroikuma.sehon.core.library

import shiroikuma.sehon.core.meta.BookMeta
import shiroikuma.sehon.core.meta.Vocabulary

/** What is worth a look in a book of the library. */
enum class Finding {
    /** The name is not what the file's metadata would give: the title or the authors differ, or the name has a part the library's form does not have. */
    DIFFERS,
    /** The name names nobody as the author: none, or "Unknown" — a stand-in from the time the file came into the library. */
    NOBODY,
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
    /** An EPUB that holds a page too large to turn well: over [LibraryCheck.OVERSIZE] bytes. */
    OVERSIZED,
}

/**
 * The comparison of what a book's name says with the metadata the file carries. The name is taken
 * as the truth: it is what the library was ordered by.
 */
object LibraryCheck {
    private val ARTICLES = setOf("the", "a", "an", "der", "die", "das", "ein", "eine")
    internal val NOBODY = setOf("unknown", "unknown author", "neznamy", "anonymous")

    /** A page of an EPUB above this many bytes makes the book worth a repair. */
    const val OVERSIZE = 500L * 1024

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
        if (named != null && BookFix.nobody(named.authors)) out.add(Finding.NOBODY)
        if (named != null && named.authors.any { it in variants }) out.add(Finding.VARIANT)
        when (book.state) {
            Inner.UNREADABLE -> out.add(Finding.UNREADABLE)
            Inner.PASSWORD, Inner.DRM -> out.add(Finding.LOCKED)
            else -> Unit
        }
        if (book.restricted) out.add(Finding.RESTRICTED)
        if (book.largest > OVERSIZE) out.add(Finding.OVERSIZED)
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

    /** The tags of the book's name that the metadata of its file lacks, as the name writes them; none where the file was not read, or the name has no form. */
    fun missingTags(book: LibraryBook): List<String> {
        val named = book.named ?: return emptyList()
        val inner = book.inner?.takeIf { book.state == Inner.READ } ?: return emptyList()
        return missing(named.tags, inner.tags)
    }

    /** Those of [wanted] that [has] lacks, case and accents aside. */
    fun missing(wanted: List<String>, has: List<String>): List<String> {
        val there = has.map(Vocabulary::fold).toSet()
        return wanted.map { it.trim() }.filter { it.isNotEmpty() && Vocabulary.fold(it) !in there }.distinct()
    }

    /**
     * One author as the names of the library write them: the [forms] with the number of books
     * of each, the most used first, and [standard] — for every form that is plainly the same
     * name as another (the words in another order, a comma, other accents or capitals, other
     * dots and spaces), the one form they are all to be written as. A form that differs by an
     * initial or a word ("Ann Example", "Ann B. Example") may be another person: it has no
     * entry there, and stays as it is until 白い熊 says they are one.
     */
    class Spelling(val forms: List<Pair<String, Int>>, val standard: Map<String, String>)

    /** Whether [form] is written as a name stands in a file name: no comma, not all capitals, no stray dot at its end. */
    private fun clean(form: String): Boolean {
        val letters = form.filter { it.isLetter() }
        val last = form.trim().substringAfterLast(' ')
        return ',' !in form && ';' !in form && !(letters.length >= 4 && letters.all { it.isUpperCase() }) && !(last.endsWith('.') && last.length > 4)
    }

    /** The authors written in more than one way across [books], each with its forms; in the order of the alphabet. */
    fun spellings(books: Collection<LibraryBook>): List<Spelling> {
        val byKey = HashMap<String, HashMap<String, Int>>()
        books.forEach { b -> b.named?.authors?.forEach { a -> val k = authorKey(a); if (k.isNotEmpty() && k !in NOBODY) byKey.getOrPut(k) { HashMap() }.merge(a, 1, Int::plus) } }
        return byKey.values.filter { it.size > 1 }.map { counted ->
            val forms = counted.entries.map { it.key to it.value }.sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first })
            val standard = HashMap<String, String>()
            // The same words, initials included, are the same name whatever their order.
            forms.groupBy { words(it.first).sorted().joinToString(" ") }.values.filter { it.size > 1 }.forEach { same ->
                val best = same.maxWith(compareBy<Pair<String, Int>>({ clean(it.first) }, { it.second }, { f -> f.first.count { it.code > 127 } }, { -it.first.length }))
                same.forEach { standard[it.first] = best.first }
            }
            Spelling(forms, standard)
        }.sortedBy { Vocabulary.fold(it.forms[0].first) }
    }

    /** The authors, as the names write them, that are written in more than one way across [books]. */
    fun variants(books: Collection<LibraryBook>): Set<String> {
        val byKey = HashMap<String, MutableSet<String>>()
        books.forEach { b -> b.named?.authors?.forEach { a -> val k = authorKey(a); if (k.isNotEmpty() && k !in NOBODY) byKey.getOrPut(k) { HashSet() }.add(a) } }
        return byKey.values.filter { it.size > 1 }.flatten().toSet()
    }
}
