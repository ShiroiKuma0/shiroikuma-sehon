package shiroikuma.sehon.core.meta

/** Reading text out of XML and HTML without a parser: enough for the few fields of a book's metadata. */
internal object Markup {
    private val ENTITY = Regex("&(#[xX]?[0-9A-Fa-f]+|[A-Za-z]+);")
    private val NAMED = mapOf("amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to "\u00A0")
    private val CDATA = Regex("<!\\[CDATA\\[(.*?)]]>", RegexOption.DOT_MATCHES_ALL)
    private val BREAK = Regex("</p\\s*>|<br\\s*/?>|</div\\s*>|</li\\s*>", RegexOption.IGNORE_CASE)
    private val TAG = Regex("<[^>]*>")
    private val SPACE = Regex("[ \\t\\u00A0\\r\\f]+")
    private val LINES = Regex("\\s*\\n\\s*")

    /** [s] with its character references written out. */
    fun plain(s: String): String = ENTITY.replace(s) { m ->
        val e = m.groupValues[1]
        NAMED[e] ?: if (e.startsWith("#")) runCatching {
            String(Character.toChars(if (e[1] == 'x' || e[1] == 'X') e.drop(2).toInt(16) else e.drop(1).toInt()))
        }.getOrDefault(m.value) else m.value
    }

    /** The text of an element's content on one line: tags gone, references written out, spaces collapsed. */
    fun text(s: String): String = plain(TAG.replace(CDATA.replace(s) { it.groupValues[1] }, " ")).replace(Regex("\\s+"), " ").trim()

    /**
     * A description as a person reads it. Shops put HTML into it, escaped or not: the tags go,
     * and a paragraph's end becomes a line's end.
     */
    fun prose(s: String): String {
        var t = CDATA.replace(s) { it.groupValues[1] }
        // Escaped HTML is HTML after the first round; a second round takes its tags too.
        repeat(2) { t = plain(TAG.replace(BREAK.replace(t, "\n"), " ")) }
        return LINES.replace(SPACE.replace(t, " "), "\n").trim()
    }

    /** The attributes of a start tag, by name. */
    fun attributes(tag: String): Map<String, String> =
        Regex("([A-Za-z_][\\w:.-]*)\\s*=\\s*(\"([^\"]*)\"|'([^']*)')").findAll(tag).associate { m -> m.groupValues[1] to plain(m.groupValues[3].ifEmpty { m.groupValues[4] }) }

    /** The four-digit year [date] begins with or holds; null for none between 1400 and 2100. */
    fun year(date: String): Int? = Regex("(?<!\\d)(\\d{4})(?!\\d)").findAll(date).mapNotNull { it.value.toIntOrNull() }.firstOrNull { it in 1400..2100 }

    /** The ISBN in [text], digits and X only; empty for none of ten or thirteen places. */
    fun isbn(text: String): String {
        val digits = text.uppercase().filter { it.isDigit() || it == 'X' }
        return when {
            // A shop's placeholder: one digit throughout.
            digits.toSet().size < 2 -> ""
            digits.length == 13 && (digits.startsWith("978") || digits.startsWith("979")) && 'X' !in digits -> digits
            digits.length == 10 && 'X' !in digits.dropLast(1) && tenIsValid(digits) -> digits
            else -> ""
        }
    }

    private fun tenIsValid(d: String): Boolean = d.mapIndexed { i, c -> (10 - i) * (if (c == 'X') 10 else c - '0') }.sum() % 11 == 0
}
