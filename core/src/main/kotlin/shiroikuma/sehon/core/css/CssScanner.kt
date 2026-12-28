package shiroikuma.sehon.core.css

/** One declaration of a rule: "name: value", with or without "!important". */
class Declaration(val name: String, val value: String, val important: Boolean = false)

/** A piece of a style sheet. */
sealed class Node

/** What stands between rules, and every rule the app does not look into: written back as it stood. */
class RawNode(val text: String) : Node()

/**
 * A rule with declarations: a style rule, or "@font-face" and "@page" ([at] names which). While
 * it is not [changed] it is written back as it stood, comments and all.
 */
class Rule(val source: String, var prelude: String, val at: String?, var declarations: List<Declaration>) : Node() {
    var changed = false

    /** Dropped altogether. */
    var gone = false

    /** A second rule cut off this one: some of its selectors, with declarations of their own. */
    var twin: Rule? = null
}

/** A rule that holds rules: "@media", "@supports". */
class Group(val source: String, val prelude: String, val children: List<Node>) : Node()

class Sheet(val nodes: List<Node>) {
    fun render(): String = buildString { nodes.forEach { render(it, this) } }

    /** Every rule with declarations, the ones inside groups too. */
    fun rules(): Sequence<Rule> = sequence { walk(nodes) }

    private suspend fun SequenceScope<Rule>.walk(list: List<Node>) {
        list.forEach { n -> when (n) { is Rule -> { yield(n); n.twin?.let { yield(it) } }; is Group -> walk(n.children); else -> Unit } }
    }

    private fun touched(n: Node): Boolean = when (n) { is Rule -> n.changed || n.gone || n.twin != null; is Group -> n.children.any(::touched); else -> false }

    private fun render(n: Node, out: StringBuilder) {
        when (n) {
            is RawNode -> out.append(n.text)
            is Rule -> {
                if (!n.gone) {
                    if (!n.changed) out.append(n.source)
                    else if (n.declarations.isNotEmpty()) {
                        out.append(n.prelude.trim()).append(" {\n")
                        n.declarations.forEach { d -> out.append("  ").append(d.name).append(": ").append(d.value).append(if (d.important) " !important" else "").append(";\n") }
                        out.append('}')
                    }
                }
                n.twin?.let { out.append('\n'); render(it, out) }
            }
            is Group -> {
                if (!touched(n)) out.append(n.source)
                else {
                    val inner = StringBuilder()
                    n.children.forEach { render(it, inner) }
                    if (inner.isNotBlank()) out.append(n.prelude.trim()).append(" {").append(inner).append('}')
                }
            }
        }
    }
}

/**
 * Reads a style sheet into its rules without judging it: what it does not know stays as it
 * stands. Only rules with declarations are opened.
 */
object CssScanner {
    private val GROUPS = setOf("@media", "@supports", "@document", "@-moz-document", "@layer", "@container")
    private val BLOCKS = setOf("@font-face", "@page")
    private val AT = Regex("^@[A-Za-z-]+")
    private val IMPORTANT = Regex("!\\s*important\\s*$", RegexOption.IGNORE_CASE)
    private val COMMENT = Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL)

    fun parse(css: String): Sheet = Sheet(nodes(css))

    private fun nodes(s: String): List<Node> {
        val out = ArrayList<Node>()
        val n = s.length
        var i = 0
        while (i < n) {
            val start = i
            while (i < n) {
                when {
                    s[i].isWhitespace() || s[i] == '}' -> i++
                    s.startsWith("/*", i) -> i = s.indexOf("*/", i + 2).let { if (it < 0) n else it + 2 }
                    s.startsWith("<!--", i) -> i += 4
                    s.startsWith("-->", i) -> i += 3
                    else -> break
                }
            }
            if (i > start) out.add(RawNode(s.substring(start, i)))
            if (i >= n) break
            val stop = top(s, i, n, '{', ';')
            if (stop < 0) { out.add(RawNode(s.substring(i))); break }
            if (s[stop] == ';') { out.add(RawNode(s.substring(i, stop + 1))); i = stop + 1; continue }
            val close = brace(s, stop)
            val prelude = s.substring(i, stop)
            val inner = s.substring(stop + 1, minOf(close, n))
            val source = s.substring(i, minOf(close + 1, n))
            val at = AT.find(prelude.trimStart())?.value?.lowercase()
            out.add(
                when {
                    at == null -> Rule(source, prelude, null, declarations(inner))
                    at in GROUPS -> Group(source, prelude, nodes(inner))
                    at in BLOCKS -> Rule(source, prelude, at, declarations(inner))
                    else -> RawNode(source)
                },
            )
            i = close + 1
        }
        return out
    }

    /** The declarations of a block, or of a style attribute. */
    fun declarations(block: String): List<Declaration> {
        val out = ArrayList<Declaration>()
        var i = 0
        val n = block.length
        while (i < n) {
            val stop = top(block, i, n, ';', ';').let { if (it < 0) n else it }
            val chunk = COMMENT.replace(block.substring(i, stop), " ").trim()
            i = stop + 1
            val colon = top(chunk, 0, chunk.length, ':', ':')
            if (colon <= 0) continue
            val name = chunk.substring(0, colon).trim().lowercase()
            var value = chunk.substring(colon + 1).trim()
            if (name.isEmpty() || name.any { it.isWhitespace() }) continue
            val important = IMPORTANT.containsMatchIn(value)
            if (important) value = IMPORTANT.replace(value, "").trim()
            out.add(Declaration(name, value, important))
        }
        return out
    }

    /** Declarations as a style attribute holds them. */
    fun inline(declarations: List<Declaration>): String = declarations.joinToString("; ") { it.name + ": " + it.value + if (it.important) " !important" else "" }

    /** [value] cut at the spaces that stand outside quotes and brackets. */
    fun words(value: String): List<String> {
        val out = ArrayList<String>()
        var i = 0
        val n = value.length
        var from = -1
        while (i <= n) {
            val c = if (i < n) value[i] else ' '
            if (c.isWhitespace()) { if (from >= 0) { out.add(value.substring(from, i)); from = -1 }; i++; continue }
            if (from < 0) from = i
            i = when (c) { '"', '\'' -> string(value, i); '(' -> paren(value, i); else -> i + 1 }
        }
        return out
    }

    /** [value] cut at the commas that stand outside quotes and brackets. */
    fun list(value: String): List<String> {
        val out = ArrayList<String>()
        var i = 0
        var from = 0
        while (true) {
            val stop = top(value, i, value.length, ',', ',')
            if (stop < 0) { out.add(value.substring(from)); break }
            out.add(value.substring(from, stop)); from = stop + 1; i = from
        }
        return out.map { it.trim() }.filter { it.isNotEmpty() }
    }

    /** The first place from [from] where [a] or [b] stands outside strings, comments and brackets; -1 for none. */
    private fun top(s: String, from: Int, to: Int, a: Char, b: Char): Int {
        var i = from
        while (i < to) {
            val c = s[i]
            when {
                c == a || c == b -> return i
                c == '"' || c == '\'' -> i = string(s, i)
                c == '(' -> i = paren(s, i)
                c == '[' -> i = s.indexOf(']', i + 1).let { if (it < 0) to else it + 1 }
                c == '\\' -> i += 2
                c == '/' && i + 1 < to && s[i + 1] == '*' -> i = s.indexOf("*/", i + 2).let { if (it < 0) to else it + 2 }
                else -> i++
            }
        }
        return -1
    }

    /** The place after the string that begins at [i]. */
    private fun string(s: String, i: Int): Int {
        val q = s[i]
        var j = i + 1
        while (j < s.length && s[j] != q) { if (s[j] == '\\') j++; if (j < s.length && s[j] == '\n') return j; j++ }
        return minOf(s.length, j + 1)
    }

    /** The place after the bracket that opens at [i]. */
    private fun paren(s: String, i: Int): Int {
        var depth = 0
        var j = i
        while (j < s.length) {
            when (s[j]) {
                '(' -> depth++
                ')' -> { depth--; if (depth == 0) return j + 1 }
                '"', '\'' -> { j = string(s, j); continue }
            }
            j++
        }
        return s.length
    }

    /** The "}" that closes the "{" at [open]; the text's length where there is none. */
    private fun brace(s: String, open: Int): Int {
        var depth = 0
        var i = open
        val n = s.length
        while (i < n) {
            val c = s[i]
            when {
                c == '{' -> { depth++; i++ }
                c == '}' -> { depth--; if (depth == 0) return i; i++ }
                c == '"' || c == '\'' -> i = string(s, i)
                c == '\\' -> i += 2
                c == '/' && i + 1 < n && s[i + 1] == '*' -> i = s.indexOf("*/", i + 2).let { if (it < 0) n else it + 2 }
                else -> i++
            }
        }
        return n
    }
}

/** One step of a selector: an element, with classes and ids, and whatever else narrows it. */
class Compound(val element: String?, val classes: List<String>, val ids: List<String>, val attribute: Boolean, val pseudo: List<String>) {
    /** Nothing but an element's name, or "*". */
    val bare: Boolean get() = classes.isEmpty() && ids.isEmpty() && !attribute && pseudo.isEmpty()
}

/** A selector as its steps, the subject last. */
class Selector(val text: String, val compounds: List<Compound>) {
    val subject: Compound get() = compounds.last()

    companion object {
        /** The selectors of a rule's head. */
        fun all(prelude: String): List<Selector> = CssScanner.list(prelude).map(::parse)

        fun parse(text: String): Selector {
            val out = ArrayList<Compound>()
            var element: String? = null
            val classes = ArrayList<String>(); val ids = ArrayList<String>(); val pseudo = ArrayList<String>()
            var attribute = false
            var any = false
            fun close() {
                if (any) out.add(Compound(element, classes.toList(), ids.toList(), attribute, pseudo.toList()))
                element = null; classes.clear(); ids.clear(); pseudo.clear(); attribute = false; any = false
            }
            val n = text.length
            var i = 0
            fun ident(): String {
                val from = i
                while (i < n && (text[i].isLetterOrDigit() || text[i] == '-' || text[i] == '_' || text[i] == '\\' || text[i].code > 127)) { if (text[i] == '\\') i++; i++ }
                return text.substring(from, minOf(i, n)).replace("\\", "")
            }
            while (i < n) {
                val c = text[i]
                when {
                    c.isWhitespace() || c == '>' || c == '+' || c == '~' -> { close(); i++ }
                    c == '*' -> { any = true; i++ }
                    c == '.' -> { i++; classes.add(ident()); any = true }
                    c == '#' -> { i++; ids.add(ident()); any = true }
                    c == '[' -> { i = text.indexOf(']', i).let { if (it < 0) n else it + 1 }; attribute = true; any = true }
                    c == ':' -> {
                        while (i < n && text[i] == ':') i++
                        pseudo.add(ident().lowercase()); any = true
                        if (i < n && text[i] == '(') { var depth = 0; while (i < n) { if (text[i] == '(') depth++ else if (text[i] == ')') { depth--; if (depth == 0) { i++; break } }; i++ } }
                    }
                    c == '|' -> { element = null; i++ }
                    c.isLetter() || c == '_' || c == '-' || c == '\\' || c.code > 127 -> { element = ident().lowercase(); any = true }
                    else -> i++
                }
            }
            close()
            if (out.isEmpty()) out.add(Compound(null, emptyList(), emptyList(), false, listOf("?")))
            return Selector(text.trim(), out)
        }
    }
}
