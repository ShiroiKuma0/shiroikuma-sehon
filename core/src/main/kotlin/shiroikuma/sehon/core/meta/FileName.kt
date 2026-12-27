package shiroikuma.sehon.core.meta

/**
 * The name a book is saved under, as the Calibre template made it:
 *
 *     {title} ({authors}) -- [06][607][{language number}] ({year}) {tags}.{ext}
 *
 * Authors are joined with " & ", tags with ", " in code-point order. The name is final at the
 * first save: renaming a file of the library loses its reading position in the reader.
 */
object FileName {
    /** What stands before the language's number, in a new install. */
    const val DEFAULT_PREFIX = "[06][607]"

    /** The longest name, in UTF-8 bytes, extension included. */
    const val LIMIT = 254

    /** Each of these, and every control character, becomes "_". */
    private const val FORBIDDEN = "\\|?*<\":>+/"

    fun of(
        meta: BookMeta, extension: String, prefix: String = DEFAULT_PREFIX,
        table: Map<String, String> = LanguageCodes.DEFAULTS, otherwise: String = LanguageCodes.OTHERWISE,
    ): String {
        val authors = meta.authors.map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" & ")
        val tags = meta.tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct().sortedWith(CODE_POINTS).joinToString(", ")
        val number = LanguageCodes.number(meta.language, table, otherwise)
        val stem = (title(meta) + " (" + authors + ") -- " + prefix + "[" + number + "] (" + (meta.year?.toString() ?: "") + ") " + tags).trim()
        return shorten(clean(stem), "." + clean(extension.trim().lowercase()))
    }

    /** A title that ends with its article, moved there from its start: "Quiet harbour at dusk, the". */
    private val ARTICLE_LAST = Regex(", (?:the|a|an|der|die|das|ein|eine)$", RegexOption.IGNORE_CASE)

    /**
     * The title as the file name carries it: the title, and after ", " the subtitle with a capital
     * first letter — a ": " there would become "_ " in the name. After a title that ends with its
     * article the subtitle follows a "; ": "Collection, the; 12 short walks".
     */
    fun title(meta: BookMeta): String {
        val title = meta.title.trim()
        val subtitle = meta.subtitle.trim().replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
        return when {
            subtitle.isEmpty() -> title
            title.isEmpty() -> subtitle
            else -> title.trimEnd(',', ':', ';', '.', ' ', '–', '—', '-').let { it + (if (ARTICLE_LAST.containsMatchIn(it)) "; " else ", ") + subtitle }
        }
    }

    /** [text] with every character a file name must not hold replaced by "_". */
    fun clean(text: String): String = buildString(text.length) {
        text.forEach { c -> append(if (c in FORBIDDEN || c.isISOControl()) '_' else c) }
    }

    /** [stem] and [tail] together, cut in the middle of the stem where they are longer than [LIMIT] bytes. */
    internal fun shorten(stem: String, tail: String): String {
        if ((stem + tail).toByteArray().size <= LIMIT) return stem + tail
        val points = stem.codePoints().toArray()
        var cut = 1
        while (cut < points.size) {
            // What is left of the stem after [cut] code points are taken out of its middle.
            val head = (points.size - cut) / 2
            val kept = String(points, 0, head) + String(points, head + cut, points.size - head - cut)
            if ((kept + tail).toByteArray().size <= LIMIT) return kept + tail
            cut++
        }
        return tail.trimStart('.').ifEmpty { "_" }
    }

    /** By code point, not by UTF-16 unit: a character outside the basic plane sorts after every one inside it. */
    internal val CODE_POINTS = Comparator<String> { a, b ->
        val x = a.codePoints().iterator()
        val y = b.codePoints().iterator()
        while (x.hasNext() && y.hasNext()) {
            val d = x.nextInt().compareTo(y.nextInt())
            if (d != 0) return@Comparator d
        }
        x.hasNext().compareTo(y.hasNext())
    }
}
