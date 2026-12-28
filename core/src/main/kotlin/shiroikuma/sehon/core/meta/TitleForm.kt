package shiroikuma.sehon.core.meta

/**
 * The two forms of a title. The title of the publication, which the form shows and the book's
 * metadata carries, is proposed in sentence case — only its first word and names capitalised —
 * with its article where it belongs: "The art of war". The file name alone carries the title
 * with a leading article moved to its end in lowercase, "Art of war, the" (白い熊, 2026-12-28:
 * "Only the filename should be modified … the title of the publications must stay"). Both are
 * done for English and German titles alone, by the book's language; every other title is left
 * as it came.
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
     * [title] with an article of [language] that stands at its end ("Art of war, the") set back
     * to its start: "The art of war" — the way back from a file name, or from metadata that was
     * written in the name's form. With [lower], the word that stood first loses its capital,
     * unless it is written in capitals throughout, is part of an author's name, or is one the
     * book's text capitalises ([capitalised]); where the text was not read, an English word loses
     * it and a German one — which may well be a noun — keeps it.
     */
    fun articleFirst(title: String, language: String, lower: Boolean = true, capitalised: Set<String>? = null, authors: List<String> = emptyList()): String {
        val code = LanguageCodes.iso3(language)
        val articles = ARTICLES[code] ?: return title
        val trimmed = title.trim()
        val at = trimmed.lastIndexOf(", ")
        if (at <= 0) return title
        val article = trimmed.substring(at + 2)
        val rest = trimmed.substring(0, at).trim()
        if (article.lowercase() !in articles || rest.isEmpty()) return title
        val word = Regex("^[\\p{L}\\p{N}'’]+").find(rest)?.value.orEmpty()
        val names = authors.flatMap { it.split(Regex("[\\s.,]+")) }.filter { it.length > 1 }.map { it.lowercase() }.toSet()
        val keeps = !lower || word.isEmpty() || (word.length > 1 && word.none { it.isLowerCase() }) || word.lowercase() in names ||
            (if (capitalised != null) word.lowercase() in capitalised else code != "eng")
        return article.lowercase().replaceFirstChar { it.titlecase() } + " " + (if (keeps) rest else rest.replaceFirstChar { it.lowercase() })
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

    /**
     * [meta] with its title as the title of the publication is proposed; [sentence] and [article]
     * are the two switches of the settings. With [article] — the file name moves the article to
     * the end — a title that came in the name's form is set upright; the name is made from it.
     */
    fun propose(meta: BookMeta, sentence: Boolean, article: Boolean, capitalised: Set<String>? = null): BookMeta {
        if (!applies(meta.language) || meta.title.isBlank()) return meta
        var title = meta.title
        if (article) title = articleFirst(title, meta.language, sentence, capitalised, meta.authors)
        if (sentence) title = sentenceCase(title, meta.language, capitalised, meta.authors)
        return meta.copy(title = title)
    }
}
