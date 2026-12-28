// SPDX-License-Identifier: GPL-3.0-or-later
package shiroikuma.sehon.core.lookup

/** A book's number: checked, brought to thirteen places, found in a text. */
object Isbn {
    private val CANDIDATE = Regex("(?<![0-9A-Za-z])[0-9][0-9\\-. \u2013\u2010]{8,20}[0-9xX](?![0-9A-Za-z])")

    private fun digits(text: String): String = text.uppercase().filter { it.isDigit() || it == 'X' }

    /** Whether [text] is an ISBN of ten or thirteen places whose check digit is right. */
    fun valid(text: String): Boolean {
        val d = digits(text)
        return when (d.length) {
            10 -> 'X' !in d.dropLast(1) && d.mapIndexed { i, c -> (10 - i) * (if (c == 'X') 10 else c - '0') }.sum() % 11 == 0 && d.toSet().size > 1
            13 -> 'X' !in d && (d.startsWith("978") || d.startsWith("979")) && d.mapIndexed { i, c -> (c - '0') * (if (i % 2 == 0) 1 else 3) }.sum() % 10 == 0
            else -> false
        }
    }

    /** [text] as an ISBN of thirteen places; empty for what is no ISBN. */
    fun thirteen(text: String): String {
        val d = digits(text)
        if (!valid(d)) return ""
        if (d.length == 13) return d
        val body = "978" + d.take(9)
        val check = (10 - body.mapIndexed { i, c -> (c - '0') * (if (i % 2 == 0) 1 else 3) }.sum() % 10) % 10
        return body + check
    }

    /**
     * The ISBN a book's [text] names — its first pages, without markup: a number of thirteen
     * places before one of ten, and one that follows the word "ISBN" before any other.
     */
    fun find(text: String): String {
        val all = CANDIDATE.findAll(text).filter { valid(it.value) }.toList()
        if (all.isEmpty()) return ""
        fun named(m: MatchResult) = text.substring(maxOf(0, m.range.first - 24), m.range.first).contains("ISBN", ignoreCase = true)
        val best = all.sortedWith(compareByDescending<MatchResult> { named(it) }.thenByDescending { digits(it.value).length }).first()
        return thirteen(best.value)
    }
}
