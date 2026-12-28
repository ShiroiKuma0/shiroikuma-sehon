// SPDX-License-Identifier: GPL-3.0-or-later
package shiroikuma.sehon.core.lookup

/**
 * A reader of JSON, as small as the lookup needs it: an object is a Map, an array a List, and
 * a value a String, a Double, a Boolean or null. What is no JSON ends in an exception.
 */
internal class Json private constructor(private val s: String) {
    private var i = 0

    private fun fail(what: String): Nothing = throw IllegalArgumentException("no JSON at $i: $what")
    private fun space() { while (i < s.length && s[i].isWhitespace()) i++ }

    private fun value(depth: Int): Any? {
        if (depth > 64) fail("too deep")
        space()
        if (i >= s.length) fail("the end")
        return when (val c = s[i]) {
            '{' -> {
                i++
                val map = LinkedHashMap<String, Any?>()
                space()
                if (i < s.length && s[i] == '}') { i++; return map }
                while (true) {
                    space()
                    if (i >= s.length || s[i] != '"') fail("a name")
                    val key = string()
                    space()
                    if (i >= s.length || s[i] != ':') fail("a colon")
                    i++
                    map[key] = value(depth + 1)
                    space()
                    if (i < s.length && s[i] == ',') { i++; continue }
                    if (i < s.length && s[i] == '}') { i++; return map }
                    fail("an object's end")
                }
                @Suppress("UNREACHABLE_CODE") map
            }
            '[' -> {
                i++
                val list = ArrayList<Any?>()
                space()
                if (i < s.length && s[i] == ']') { i++; return list }
                while (true) {
                    list.add(value(depth + 1))
                    space()
                    if (i < s.length && s[i] == ',') { i++; continue }
                    if (i < s.length && s[i] == ']') { i++; return list }
                    fail("an array's end")
                }
                @Suppress("UNREACHABLE_CODE") list
            }
            '"' -> string()
            't' -> word("true", true)
            'f' -> word("false", false)
            'n' -> word("null", null)
            else -> {
                val from = i
                while (i < s.length && (s[i].isDigit() || s[i] in "+-.eE")) i++
                if (from == i) fail("'$c'")
                s.substring(from, i).toDoubleOrNull() ?: fail("a number")
            }
        }
    }

    private fun word(word: String, value: Any?): Any? { if (!s.startsWith(word, i)) fail(word); i += word.length; return value }

    private fun string(): String {
        i++
        val out = StringBuilder()
        while (i < s.length) {
            val c = s[i++]
            when (c) {
                '"' -> return out.toString()
                '\\' -> {
                    if (i >= s.length) fail("an escape")
                    when (val e = s[i++]) {
                        'n' -> out.append('\n'); 't' -> out.append('\t'); 'r' -> out.append('\r'); 'b' -> out.append('\b'); 'f' -> out.append('\u000C')
                        'u' -> { if (i + 4 > s.length) fail("an escape"); out.append((s.substring(i, i + 4).toIntOrNull(16) ?: fail("an escape")).toChar()); i += 4 }
                        else -> out.append(e)
                    }
                }
                else -> out.append(c)
            }
        }
        fail("a string's end")
    }

    companion object {
        fun parse(text: String): Any? = Json(text).let { j -> j.value(0).also { j.space(); if (j.i < text.length) j.fail("more after the end") } }

        /** What stands at [path] in [value] — names for objects, numbers for arrays; null where the way ends. */
        fun at(value: Any?, vararg path: Any): Any? {
            var now = value
            for (step in path) now = when (step) { is String -> (now as? Map<*, *>)?.get(step); is Int -> (now as? List<*>)?.getOrNull(step); else -> null }
            return now
        }

        fun text(value: Any?): String = when (value) { is String -> value.trim(); is Double -> if (value == Math.floor(value)) value.toLong().toString() else value.toString(); else -> "" }
        fun list(value: Any?): List<Any?> = value as? List<*> ?: emptyList<Any?>()
    }
}
