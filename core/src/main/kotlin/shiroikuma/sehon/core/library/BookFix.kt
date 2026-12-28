// SPDX-License-Identifier: GPL-3.0-or-later
package shiroikuma.sehon.core.library

import shiroikuma.sehon.core.input.BookKind
import shiroikuma.sehon.core.meta.BookMeta
import shiroikuma.sehon.core.meta.FileName
import shiroikuma.sehon.core.meta.LanguageCodes
import shiroikuma.sehon.core.meta.NameParser
import shiroikuma.sehon.core.meta.Prefill
import shiroikuma.sehon.core.meta.TitleForm
import shiroikuma.sehon.core.meta.Vocabulary

/**
 * What a run over many books of the library proposes for one of them: the title, the authors,
 * the year and the tags — which give both the name and the metadata of the file. The page
 * shows every proposal before anything is done, and each can be edited there.
 *
 * A proposal starts from the name, which is what the library goes by. Two things it takes
 * from the metadata, because many names of the library were made from a file whose title was
 * "2002 Title, Author" and say "(Unknown)" and a stand-in year: the year that stands before
 * the title, and — where the name names nobody — the author behind the title's last comma.
 */
object BookFix {
    /**
     * A year, or a span of years, before a title: "2002 Title", "1933.Title", "2010-2011 Title".
     * Groups: the first year, the last of a span, the title. A date ("2015-08-12 …", "2019-03 …")
     * is no year before a title: it says which issue of a periodical this is, and stays.
     */
    private val YEAR_FIRST = Regex("^((?:1[4-9]|20)\\d{2})(?!-\\d{2}(?!\\d))(?:\\s*[-–—]\\s*((?:1[4-9]|20)\\d{2}))?[\\s._,;:–—-]+(\\S.*)$")
    /** The year such a match gives: of a span the last (白い熊, 2026-12-28: "Last."). */
    private fun yearOf(m: MatchResult): Int = m.groupValues[2].ifEmpty { m.groupValues[1] }.toInt()
    /** What follows the last name where more people made the book than are named. */
    private val AND_OTHERS = Regex("\\s+(?:et al\\.?|a kol\\.?|u\\. ?a\\.)$|\\s*(?:他|ほか)$")
    /** The year a name of the library carries where none was known when the file came in. */
    const val STAND_IN_YEAR = 1999
    /** Words a name may hold in lower case. */
    private val PARTICLES = setOf("de", "da", "di", "del", "della", "der", "den", "van", "von", "le", "la", "du", "dos", "das", "bin", "ibn", "al", "el", "y", "e", "af", "av", "ter", "ten", "zu", "zur", "jr", "sr")
    /** Words that end a title, not a name. */
    private val NO_NAME = setOf(
        "a", "an", "the", "novel", "edition", "volume", "vol", "book", "part", "stories", "story", "guide", "history", "introduction", "memoir", "essays", "revised",
        "complete", "illustrated", "second", "third", "new", "and", "of", "in", "for", "to", "with", "poems", "plays", "tales", "letters", "notes", "selected", "collected",
    )

    private fun key(text: String): String = Vocabulary.fold(text).filter { it.isLetterOrDigit() }

    /**
     * Whether [authors] name nobody: none at all, or "Unknown" and its like. "Anonymous" is no
     * stand-in: it is what such a book says of itself.
     */
    fun nobody(authors: List<String>): Boolean = authors.all { Vocabulary.fold(it).trim().let { a -> a in LibraryCheck.NOBODY && a != "anonymous" } }

    /**
     * What is proposed for [book]. [upright] sets a title that carries its article at the end,
     * as a name does, back upright ("The art of war"); [lower] then takes the capital from the
     * word that stood first. [spelled] gives, for an author as a name writes it, the form it
     * is to be written as (see [LibraryCheck.spellings]).
     */
    fun propose(book: LibraryBook, upright: Boolean = true, lower: Boolean = true, spelled: Map<String, String> = emptyMap()): BookMeta {
        val named = book.named ?: NameParser.loose(book.name)
        val inner = book.inner?.takeIf { book.state == Inner.READ }
        val language = named.language.ifEmpty { inner?.language.orEmpty() }
        var year = named.year ?: inner?.year
        // The title: the file's wording where it says the same as the name; the name's otherwise, set upright.
        var raw = named.title
        var subtitle = ""
        var own = false
        if (inner != null) {
            val said = Prefill.split(inner.copy(language = language))
            val first = YEAR_FIRST.matchEntire(inner.title.trim())
            when {
                named.title.isEmpty() -> { raw = said.title; subtitle = said.subtitle; own = true }
                said.title.isNotEmpty() && key(FileName.nameTitle(said)) == key(named.title) -> { raw = said.title; subtitle = said.subtitle; own = true }
                first != null && first.groupValues[3].let { rest -> key(rest) == key(named.title) || key(FileName.nameTitle(BookMeta(title = rest, language = language))) == key(named.title) } -> {
                    year = yearOf(first)
                    raw = first.groupValues[3].trim()
                    own = true
                }
            }
        }
        var authors = named.authors
        val standIn = nobody(authors)
        // Whether the name was made from "2002 Title, Author": then one word behind the last comma is the author too.
        var built = inner != null && YEAR_FIRST.matches(inner.title.trim())
        // A name that names nobody was made from "2002 Title, Author": the year before its title is the book's — where the name's own is a stand-in too.
        if (standIn && subtitle.isEmpty()) YEAR_FIRST.matchEntire(raw.trim())?.let { m ->
            raw = m.groupValues[3].trim()
            if (named.year == null || named.year == STAND_IN_YEAR) year = yearOf(m)
            built = true
        }
        if (standIn && inner != null && !nobody(inner.authors)) authors = inner.authors.flatMap(Prefill::people)
        // Nobody named: the people behind the title's last comma, where what stands there are names.
        if (nobody(authors) && subtitle.isEmpty()) people(raw, built)?.let { (title, names) -> raw = title; authors = names }
        val titled = if (subtitle.isEmpty()) Prefill.split(BookMeta(title = raw, language = language)) else BookMeta(title = raw, subtitle = subtitle, language = language)
        val title = if (upright && !own) TitleForm.articleFirst(titled.title, language, lower, null, authors) else titled.title
        // An author the library writes in several ways is written the one way chosen for it.
        if (spelled.isNotEmpty()) authors = authors.map { spelled[it] ?: it }.distinct()
        return BookMeta(title = title.trim(), subtitle = titled.subtitle.trim(), authors = authors, tags = named.tags, language = language, year = year, date = year?.toString().orEmpty())
    }

    /**
     * [title] without the people named behind its last comma, and those people: "Title, Ann
     * Example", "Title, 山田花子 & 鈴木一郎", "Title, Ann Example, Bořek Vzorný", "Title, Ann
     * Example et al.". Null where what stands there is no name. With [built] — the name is
     * known to have been made from "Year Title, Author" — one word, or a name of two Chinese
     * characters, behind the last comma is a person too ("Title, Platón"), and two names in
     * Chinese characters with a space between are two people.
     */
    internal fun people(title: String, built: Boolean = false): Pair<String, List<String>>? {
        var rest = title.trim()
        val found = ArrayList<String>()
        var first = true
        while (found.size < 4) {
            val cut = listOf(", ", "、", "，").map { it to rest.lastIndexOf(it) }.maxByOrNull { it.second }?.takeIf { it.second > 0 } ?: break
            val before = rest.substring(0, cut.second).trim()
            val said = rest.substring(cut.second + cut.first.length).trim().let { if (first) it.replace(AND_OTHERS, "") else it }
            val names = said.split(" & ", "＆", " and ").map { it.trim() }.flatMap { name ->
                when {
                    isPerson(name) -> listOf(name)
                    built && first && isPerson(name, lone = true) -> listOf(name)
                    // Two people with a space between: each a whole name in Chinese characters.
                    built -> name.split(' ', '　').filter { it.isNotEmpty() }.takeIf { parts -> parts.size == 2 && parts.all { it.length >= 3 && isPerson(it) } } ?: listOf("")
                    else -> listOf("")
                }
            }
            if (before.isEmpty() || names.any { it.isEmpty() }) break
            found.addAll(0, names)
            rest = before
            // A single word is taken once, behind the last comma, and nothing before it.
            if (names.any { !isPerson(it) }) break
            first = false
        }
        return if (found.isEmpty()) null else rest to found
    }

    /**
     * Whether [name] reads as one person's name: two to five words with capitals, initials
     * among them, or a name in Chinese characters. With [lone], one capitalised word or two
     * Chinese characters are a name as well.
     */
    internal fun isPerson(name: String, lone: Boolean = false): Boolean {
        if (name.isEmpty() || name.any { it.isDigit() }) return false
        val signs = name.filter { it != ' ' && it != '　' }
        fun han(c: Char) = Character.UnicodeScript.of(c.code) == Character.UnicodeScript.HAN || c == '々'
        // A name in Chinese characters, with kana at most between them: three to six signs, or family name and given name apart.
        if (signs.all { han(it) || Character.UnicodeScript.of(it.code) == Character.UnicodeScript.HIRAGANA }) {
            val parts = name.split(' ', '　').filter { it.isNotEmpty() }
            if (lone && parts.size == 1 && signs.length == 2 && signs.all(::han)) return true
            return signs.count(::han) >= 2 && parts.size <= 2 && (signs.length in 3..6 || (parts.size == 2 && signs.length in 2..7))
        }
        if (signs.any { Character.UnicodeScript.of(it.code).let { s -> s == Character.UnicodeScript.HAN || s == Character.UnicodeScript.HIRAGANA || s == Character.UnicodeScript.KATAKANA } }) return false
        val words = name.split(' ').filter { it.isNotEmpty() }
        if (lone && words.size == 1) {
            val word = words[0]
            return word.length >= 3 && word.all { it.isLetter() } && word.first().isUpperCase() && word.drop(1).any { it.isLowerCase() } && word.lowercase().let { it !in NO_NAME && it !in PARTICLES }
        }
        if (words.size !in 2..5) return false
        val fits = words.all { w ->
            val plain = w.trim('.', ',').lowercase()
            // "A." is an initial, not an article.
            (w.length == 2 && w[0].isUpperCase() && w[1] == '.') || (plain !in NO_NAME && (plain in PARTICLES || w.first().isUpperCase()))
        }
        return fits && words.last().first().isUpperCase() && words.last().trim('.').length > 1
    }

    /** [title] without the person named behind its last comma, and that person; null where what stands there is no name. */
    internal fun person(title: String): Pair<String, String>? = people(title)?.takeIf { it.second.size == 1 }?.let { it.first to it.second[0] }

    /**
     * The name [old] would get for [meta]: the template's, with the file's own ending. The old
     * name where [meta] has no title to make one from.
     */
    fun name(old: String, meta: BookMeta, prefix: String = FileName.DEFAULT_PREFIX, table: Map<String, String> = LanguageCodes.DEFAULTS, otherwise: String = LanguageCodes.OTHERWISE, articleLast: Boolean = true): String {
        if (meta.title.isBlank()) return old
        val ending = old.removePrefix(BookKind.stem(old)).trimStart('.')
        return FileName.of(meta, ending, prefix, table, otherwise, articleLast)
    }

    /** Whether the file's metadata [inner] does not say what [meta] says: another title, other authors, another year, or a tag missing. */
    fun differs(inner: BookMeta?, meta: BookMeta): Boolean {
        if (inner == null) return true
        val has = inner.tags.map(Vocabulary::fold).toSet()
        return FileName.title(inner).trim() != FileName.title(meta).trim() || (!nobody(meta.authors) && inner.authors.map { it.trim() } != meta.authors.map { it.trim() }) ||
            (meta.year != null && inner.year != meta.year) || meta.tags.any { Vocabulary.fold(it) !in has }
    }

    /**
     * What is written into a file that says [has]: the title, the authors, the tags and the
     * year of [meta]; everything else as the file has it. A stand-in for the author is never
     * written: where [meta] names nobody, the file keeps the authors it has.
     */
    fun merged(has: BookMeta, meta: BookMeta): BookMeta = has.copy(
        title = meta.title, subtitle = meta.subtitle, authors = if (nobody(meta.authors)) has.authors else meta.authors, tags = meta.tags, language = meta.language.ifEmpty { has.language },
        year = meta.year ?: has.year, date = if (meta.year != null && meta.year != has.year) meta.year.toString() else has.date,
    )

    /** The four fields of a proposal as 白い熊 edits them: "Title; Subtitle", the authors joined by " & ", the year, the tags with commas. */
    class Fields(val title: String, val authors: String, val year: String, val tags: String)

    fun fields(meta: BookMeta): Fields = Fields(FileName.title(meta), meta.authors.joinToString(" & "), meta.year?.toString().orEmpty(), meta.tags.joinToString(", "))

    /** The proposal the edited [fields] make; the [language] is the one the book had. */
    fun of(fields: Fields, language: String): BookMeta {
        val year = fields.year.trim().toIntOrNull()
        val titled = Prefill.split(BookMeta(title = fields.title.trim()))
        return BookMeta(
            title = titled.title, subtitle = titled.subtitle,
            authors = fields.authors.split(" & ", "&", ";").map { it.trim() }.filter { it.isNotEmpty() },
            tags = fields.tags.split(',', '、').map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
            language = language, year = year, date = year?.toString().orEmpty(),
        )
    }
}
