package shiroikuma.sehon.core.meta

import shiroikuma.sehon.core.input.BookKind

/**
 * The correction of a name that is nearly in the library's form: what its file should be called.
 * Only what is plainly a slip is corrected; the rest of the name stays to the letter. A title
 * that begins with its article is such a slip too: the name carries the article at the title's
 * end ([FileName.nameTitle]).
 */
object NameFix {
    /** The name's head with ` -- `, the numbers in their brackets, what follows them, and ` (year) tags`. */
    private val PARTS = Regex("^(.* -- )((?:\\[[^\\]]*\\])+)([^()]*?)( \\(\\d{0,4}\\)(?: .*)?)$")
    private val CODE = Regex("^,\\s*([A-Za-z]{3})$")
    private val UNCLOSED = Regex("\\[([^\\[\\]]*)\\[")
    private val LAST = Regex("\\[[^\\[\\]]*\\]$")

    /** A name as it should be. [sure] is false where the change may be none: an English title that begins with "A" or "An", which may be a letter or a word of the title and no article. */
    class Fix(val name: String, val sure: Boolean)

    /**
     * The name [name] should have; null where there is nothing to correct, or nothing the app
     * can be sure of. [table] gives each language's number; with [articleLast] a title's leading
     * article is moved to its end, as the form does when it makes a name.
     */
    fun fix(name: String, table: Map<String, String> = LanguageCodes.DEFAULTS, articleLast: Boolean = true): Fix? {
        val slips = slips(name, table)
        val moved = if (articleLast) article(slips ?: name, table) else null
        return Fix(moved?.first ?: slips ?: return null, moved?.second ?: true)
    }

    /** The name of [fix] alone. */
    fun proposal(name: String, table: Map<String, String> = LanguageCodes.DEFAULTS, articleLast: Boolean = true): String? = fix(name, table, articleLast)?.name

    /**
     * [name] with the leading article of its title at the title's end, and whether that is sure;
     * null where the title has none in front, by the language the name's number says. The title
     * is made as the form makes it from a name: "The harbour - a tale" is "Harbour, the; A tale".
     */
    private fun article(name: String, table: Map<String, String>): Pair<String, Boolean>? {
        val named = NameParser.template(name, table) ?: return null
        if (named.title.isEmpty() || !name.startsWith(named.title + " (")) return null
        val titled = Prefill.split(BookMeta(title = named.title, language = named.language))
        if (TitleForm.articleLast(titled.title, named.language) == titled.title) return null
        val fixed = FileName.clean(FileName.nameTitle(titled)) + name.substring(named.title.length)
        if (fixed == name || fixed.toByteArray().size > FileName.LIMIT) return null
        val word = titled.title.substringBefore(' ').lowercase()
        return fixed to (word != "a" && word != "an")
    }

    /** [name] without its slips in the numbers: a bracket that was not closed, a language's code behind the number. */
    private fun slips(name: String, table: Map<String, String>): String? {
        val stem = BookKind.stem(name)
        val m = PARTS.matchEntire(stem) ?: return null
        val head = m.groupValues[1]
        var block = m.groupValues[2]
        var extra = m.groupValues[3]
        // A bracket that was not closed: "[06[607]" is "[06][607]".
        while (true) {
            val next = UNCLOSED.replace(block) { "[" + it.groupValues[1] + "][" }
            if (next == block) break
            block = next
        }
        // A language's code behind the number says the number: "[007],jpn" is "[227]".
        CODE.matchEntire(extra)?.let { code ->
            table[code.groupValues[1].lowercase()]?.let { number -> block = LAST.replace(block) { "[$number]" }; extra = "" }
        }
        val fixed = head + block + extra + m.groupValues[4] + name.substring(stem.length)
        return fixed.takeIf { it != name }
    }
}
