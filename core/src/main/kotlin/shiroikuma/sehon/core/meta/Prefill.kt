package shiroikuma.sehon.core.meta

import java.io.File
import shiroikuma.sehon.core.epub.OpfMeta
import shiroikuma.sehon.core.input.BookKind
import shiroikuma.sehon.core.input.Fb2Meta
import shiroikuma.sehon.core.input.MobiMeta
import shiroikuma.sehon.core.pdf.PdfMeta

/**
 * What the form is filled with when a book is opened: what the file says of itself, and what its
 * name says, weighed against each other.
 *
 * A name in the library's own form is the word of the one who named it: title, authors, tags,
 * language and year are taken from it, and the file adds what a name cannot hold. Any other name
 * only fills what the file leaves empty.
 */
object Prefill {
    /** A title that is the name of a manuscript's file, or nothing at all. */
    private val JUNK_TITLE = Regex("(?i)^(unknown|untitled|no title|title|null|none|-+)$|\\.(docx?|rtf|indd|qxd|pdf|pmd|txt|odt|pages)$")
    private val JUNK_AUTHOR = Regex("(?i)^(unknown|unknown author|anonymous|calibre|administrator|admin|user|owner|author|null|none|-+)$")
    private val WORD_PREFIX = Regex("(?i)^microsoft word - ")
    private val SUBTITLE = Regex("^(.{2,}?)(?:: | – | — | - )(.{2,})$")

    /**
     * The book in [file] (null where it could not be read), named [name], of [kind]. [knownTags]
     * are the tags of the library: a subject of the file becomes a tag only when it is one of them.
     * [sentence] and [article] are the two switches of the title's form ([TitleForm]); a name of
     * the library's own form is never reshaped. [capitalised] are the words the book's own text
     * writes with a capital in mid-sentence, where the text was read: only then does the title
     * lose capitals.
     */
    fun of(
        file: File?, name: String, kind: BookKind, table: Map<String, String> = LanguageCodes.DEFAULTS, knownTags: Set<String> = emptySet(),
        sentence: Boolean = false, article: Boolean = false, capitalised: Set<String>? = null,
    ): BookMeta {
        val own = file?.let { embedded(it, kind) }?.let { clean(it, knownTags) } ?: BookMeta()
        NameParser.template(name, table)?.let { named ->
            return own.copy(
                title = named.title.ifEmpty { own.title }, subtitle = if (named.title.isEmpty()) own.subtitle else "", authors = named.authors.ifEmpty { own.authors }, tags = named.tags,
                language = named.language.ifEmpty { own.language }, year = named.year ?: own.year, date = if (named.year != null && named.year != own.year) named.year.toString() else own.date,
            )
        }
        val named = NameParser.loose(name)
        val filled = own.copy(title = own.title.ifEmpty { named.title }, authors = own.authors.ifEmpty { named.authors })
        // Where the text of the book was not read, the words keep their capitals, and only the article moves.
        return TitleForm.propose(if (filled.subtitle.isNotEmpty()) filled else split(filled), sentence, article, capitalised)
    }

    /** What the file says of itself; null for a kind that says nothing, or a file that cannot be read. */
    fun embedded(file: File, kind: BookKind): BookMeta? = when (kind) {
        BookKind.EPUB -> OpfMeta.read(file)
        BookKind.FB2 -> Fb2Meta.read(file, zipped = false)
        BookKind.FB2_ZIP -> Fb2Meta.read(file, zipped = true)
        BookKind.MOBI, BookKind.AZW3 -> MobiMeta.read(file)
        BookKind.PDF -> PdfMeta.read(file)
        else -> null
    }

    /** [meta] without what is no word about the book: a manuscript's file name for a title, a program for an author, a shop's subjects for tags. */
    internal fun clean(meta: BookMeta, knownTags: Set<String>): BookMeta {
        val title = WORD_PREFIX.replace(meta.title.trim(), "").trim()
        return meta.copy(
            title = if (JUNK_TITLE.containsMatchIn(title)) "" else title,
            subtitle = meta.subtitle.trim(),
            authors = meta.authors.flatMap(::people).filter { !JUNK_AUTHOR.matches(it) }.distinct(),
            tags = meta.tags.map { it.trim() }.filter { it in knownTags }.distinct(),
            publisher = meta.publisher.trim(),
        )
    }

    /**
     * The people one entry names. "Last, First" is one person, written the other way round; a
     * comma between two full names, a semicolon or an "&" separates several.
     */
    internal fun people(entry: String): List<String> {
        val parts = entry.split(Regex("\\s*(?:;| & )\\s*")).map { it.trim() }.filter { it.isNotEmpty() }
        return parts.flatMap { part ->
            val sides = part.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            when {
                sides.size == 2 && ' ' !in sides[0] && sides[1].count { it == ' ' } <= 2 -> listOf(sides[1] + " " + sides[0])
                sides.size >= 2 && sides.all { ' ' in it } -> sides
                else -> listOf(part)
            }
        }
    }

    /** [meta] with what stands after ": " or a dash in its title moved into the subtitle. */
    internal fun split(meta: BookMeta): BookMeta {
        val m = SUBTITLE.matchEntire(meta.title) ?: return meta
        return meta.copy(title = m.groupValues[1].trim(), subtitle = m.groupValues[2].trim())
    }
}
