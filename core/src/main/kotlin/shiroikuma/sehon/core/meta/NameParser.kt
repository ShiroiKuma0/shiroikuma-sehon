package shiroikuma.sehon.core.meta

import shiroikuma.sehon.core.input.BookKind

/**
 * What a file's name says about the book. A name of the library's own form ([FileName]) says
 * nearly everything; a name as a shop or a site gives it says a title and, often, the authors.
 */
object NameParser {
    /**
     * `{title} ({authors}) -- [..][..][{number}] ({year}) {tags}`; the authors may hold one pair of
     * brackets. The name is read leniently: the title may be missing, and whatever stands between
     * the number and the year — a second language as ",jpn", say — is passed over.
     */
    private val TEMPLATE = Regex("^(?:(.*) )?\\(([^()]*(?:\\([^()]*\\)[^()]*)*)\\) -- (?:\\[[^\\]]*\\])+\\[([^\\]]*)\\]([^()]*?) \\((\\d{0,4})\\)(?: (.*))?$")

    /** A bracket at a name's end that names where the file came from, not the book. */
    private val SOURCE = Regex("\\s*[\\[(][^\\[\\]()]*(?:z-lib|zlib|1lib|z-library|libgen|lib\\.rus|flibusta|litres|anna.?s.archive|epub|pdf|mobi|fb2|retail)[^\\[\\]()]*[\\])]\\s*$", RegexOption.IGNORE_CASE)
    private val TRAILING = Regex("^(.*\\S)\\s*\\(([^()]*(?:\\([^()]*\\)[^()]*)*)\\)$")
    private val EDITOR = Regex("\\s*\\((?:ed|eds|editor|editors|red|hrsg)\\.?\\)", RegexOption.IGNORE_CASE)

    /**
     * The book of a name in the library's form; null for a name that has none of it. A part the
     * form does not have is passed over, and what can be read is read: see [exact]. The language
     * is the code that has the name's number in [table] — none where the number is no language's.
     */
    fun template(name: String, table: Map<String, String> = LanguageCodes.DEFAULTS): BookMeta? {
        val m = TEMPLATE.matchEntire(BookKind.stem(name)) ?: return null
        val (title, authors, number, _, year, tags) = m.destructured
        return BookMeta(
            title = title.trim(),
            authors = authors.split(" & ").map { it.trim() }.filter { it.isNotEmpty() },
            tags = tags.split(',').map { it.trim() }.filter { it.isNotEmpty() },
            language = table.entries.firstOrNull { it.value == number }?.key.orEmpty(),
            year = year.toIntOrNull(),
            date = year,
        )
    }

    /** Whether [name] is in the library's form to the letter: with its title, and with nothing the form does not have. */
    fun exact(name: String): Boolean {
        val m = TEMPLATE.matchEntire(BookKind.stem(name)) ?: return false
        return m.groupValues[1].isNotBlank() && m.groupValues[4].isEmpty()
    }

    /**
     * The book of any other name: "Title (Author, Author) (site)" gives a title and authors;
     * everything else is a title. A name without spaces has its underscores read as spaces.
     */
    fun loose(name: String): BookMeta {
        var stem = BookKind.stem(name).trim()
        while (true) { val cut = SOURCE.replace(stem, ""); if (cut == stem || cut.isBlank()) break; stem = cut.trim() }
        if (' ' !in stem && '_' in stem) stem = stem.replace('_', ' ').trim()
        val m = TRAILING.matchEntire(stem)
        val inside = m?.groupValues?.get(2).orEmpty()
        // A bracket holding a year or a number is no list of authors.
        if (m == null || inside.isBlank() || inside.any { it.isDigit() }) return BookMeta(title = stem)
        val authors = EDITOR.replace(inside, "").split(Regex("\\s*(?:,|;| & | and )\\s*")).map { it.trim() }.filter { it.isNotEmpty() }
        return BookMeta(title = m.groupValues[1].trim(), authors = authors)
    }
}
