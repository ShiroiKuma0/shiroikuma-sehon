package shiroikuma.sehon.core.meta

import shiroikuma.sehon.core.input.BookKind

/**
 * The correction of a name that is nearly in the library's form: what its file should be called.
 * Only what is plainly a slip is corrected; the rest of the name stays to the letter.
 */
object NameFix {
    /** The name's head with ` -- `, the numbers in their brackets, what follows them, and ` (year) tags`. */
    private val PARTS = Regex("^(.* -- )((?:\\[[^\\]]*\\])+)([^()]*?)( \\(\\d{0,4}\\)(?: .*)?)$")
    private val CODE = Regex("^,\\s*([A-Za-z]{3})$")
    private val UNCLOSED = Regex("\\[([^\\[\\]]*)\\[")
    private val LAST = Regex("\\[[^\\[\\]]*\\]$")

    /**
     * The name [name] should have; null where there is nothing to correct, or nothing the app
     * can be sure of. [table] gives each language's number.
     */
    fun proposal(name: String, table: Map<String, String> = LanguageCodes.DEFAULTS): String? {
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
