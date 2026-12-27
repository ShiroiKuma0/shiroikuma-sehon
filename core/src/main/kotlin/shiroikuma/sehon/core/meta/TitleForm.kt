package shiroikuma.sehon.core.meta

/**
 * The form a title is proposed in: in sentence case — only its first word and names capitalised —
 * and with a leading article moved to its end in lowercase, "The War" as "War, the". Both are
 * done for English and German titles alone, by the book's language; every other title is left as
 * it came.
 */
object TitleForm {
    private val ARTICLES = mapOf("eng" to setOf("the", "a", "an"), "deu" to setOf("der", "die", "das", "ein", "eine"))

    /** Whether titles in [language] are reshaped at all. */
    fun applies(language: String): Boolean = LanguageCodes.iso3(language) in ARTICLES

    /** [title] with its leading article, where it has one of [language], moved to its end. */
    fun articleLast(title: String, language: String): String {
        val articles = ARTICLES[LanguageCodes.iso3(language)] ?: return title
        val trimmed = title.trim()
        val first = trimmed.substringBefore(' ')
        val rest = trimmed.substringAfter(' ', "").trim()
        if (first.lowercase() !in articles || rest.isEmpty()) return title
        return rest.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() } + ", " + first.lowercase()
    }

    /**
     * [title] in sentence case. A word stays as it is when it is written in capitals throughout
     * ("AI"), when it is part of an author's name, or when the book's own text writes it with a
     * capital in the middle of a sentence — [capitalised] holds those words, in lowercase. Where
     * the text could not be read, [capitalised] is null, and every word keeps the capitals it
     * came with.
     */
    fun sentenceCase(title: String, language: String, capitalised: Set<String>?, authors: List<String> = emptyList()): String {
        if (!applies(language) || capitalised == null) return title
        val names = authors.flatMap { it.split(Regex("[\\s.,]+")) }.filter { it.length > 1 }.map { it.lowercase() }.toSet()
        var first = true
        return Regex("[\\p{L}\\p{N}'’]+").replace(title) { m ->
            val word = m.value
            val head = first
            first = false
            when {
                word.length > 1 && word.none { it.isLowerCase() } && word.any { it.isLetter() } -> word
                head -> word.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
                word.lowercase() in names || word.lowercase() in capitalised -> word
                else -> word.lowercase()
            }
        }
    }

    /** [meta] with its title in the proposed form; [sentence] and [article] are the two switches of the settings. */
    fun propose(meta: BookMeta, sentence: Boolean, article: Boolean, capitalised: Set<String>? = null): BookMeta {
        if (!applies(meta.language) || meta.title.isBlank()) return meta
        var title = meta.title
        if (sentence) title = sentenceCase(title, meta.language, capitalised, meta.authors)
        if (article) title = articleLast(title, meta.language)
        return meta.copy(title = title)
    }
}
