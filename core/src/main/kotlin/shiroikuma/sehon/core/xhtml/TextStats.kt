package shiroikuma.sehon.core.xhtml

import shiroikuma.sehon.core.css.Compound
import shiroikuma.sehon.core.css.Selector
import shiroikuma.sehon.core.css.Subject

/**
 * How much of a book's text each element, class, id and style attribute carries. The base text
 * of a book is found by this weight alone: shops name their classes after their own layout
 * styles, and no list of names would find it.
 */
class TextStats {
    /** The letters of the whole book. */
    var total = 0L
        private set

    private val weight = HashMap<String, Long>()
    private val classOn = HashMap<String, HashMap<String, Int>>()

    /** Counts the text of [doc]'s body. */
    fun add(doc: Doc) {
        if (doc.body < 0) return
        val open = ArrayList<Pair<Int, List<String>>>()
        val count = HashMap<String, Int>()
        val to = doc.bodyEnd
        var i = doc.body
        while (i < to) {
            while (open.isNotEmpty() && i >= doc.end[open.last().first]) open.removeAt(open.size - 1).second.forEach { k -> count[k] = (count[k] ?: 1) - 1 }
            val t = doc.tokens[i]
            when (t.kind) {
                Kind.OPEN -> {
                    val keys = ArrayList<String>(4)
                    keys.add("e:" + t.name)
                    doc.attr(i, "class")?.split(Regex("\\s+"))?.filter { it.isNotEmpty() }?.forEach { c ->
                        keys.add("c:$c")
                        classOn.getOrPut(c) { HashMap() }.merge(t.name, 1, Int::plus)
                    }
                    doc.attr(i, "id")?.takeIf { it.isNotEmpty() }?.let { keys.add("i:$it") }
                    doc.attr(i, "style")?.trim()?.takeIf { it.isNotEmpty() }?.let { keys.add("s:$it") }
                    if (!t.empty && t.name !in Doc.VOID) { keys.forEach { k -> count.merge(k, 1, Int::plus) }; open.add(i to keys) }
                }
                Kind.TEXT, Kind.CDATA -> {
                    var letters = 0
                    for (k in t.start until t.end) if (!doc.src[k].isWhitespace()) letters++
                    if (letters > 0) {
                        total += letters
                        count.forEach { (k, n) -> if (n > 0) weight.merge(k, letters.toLong(), Long::plus) }
                    }
                }
                else -> Unit
            }
            i++
        }
    }

    /** The share of the book's text that lies in what [key] names: "e:p", "c:name", "i:id", "s:style". */
    fun share(key: String): Double = if (total == 0L) 0.0 else (weight[key] ?: 0L) / total.toDouble()

    private fun share(c: Compound): Double {
        var w = 1.0
        c.element?.let { if (it != "html" && it != "*") w = minOf(w, share("e:$it")) }
        c.classes.forEach { w = minOf(w, share("c:$it")) }
        c.ids.forEach { w = minOf(w, share("i:$it")) }
        return w
    }

    /** The share of the book's text a rule with [selector] can reach at most. */
    fun share(selector: Selector): Double = selector.compounds.minOf(::share)

    /** The elements [c] can stand for, each with how often. */
    private fun elements(c: Compound): Map<String, Int> {
        c.element?.let { return mapOf(it to 1) }
        val out = HashMap<String, Int>()
        c.classes.forEach { cls -> classOn[cls]?.forEach { (e, n) -> out.merge(e, n, Int::plus) } }
        return out
    }

    /**
     * What a rule with [selector] is for. It is a rule of the base text when its subject carries
     * [SHARE] of the book's text or more, or is a bare html, body, p, div, span, li or td under
     * nothing that sets it apart; a heading never is, and nothing with a pseudo-class.
     */
    fun subject(selector: Selector): Subject {
        val s = selector.subject
        val root = s.element == "html" || s.element == "body"
        val body = root || (s.pseudo.isEmpty() && s.element !in HEADINGS &&
            (selector.compounds.minOf(::share) >= SHARE || (bare(s) && selector.compounds.dropLast(1).all { share(it) >= SHARE || bare(it) })))
        val on = elements(s)
        val uses = on.values.sum()
        fun all(set: Set<String>) = on.isNotEmpty() && on.keys.all { it in set }
        fun most(set: Set<String>) = uses > 0 && on.filterKeys { it in set }.values.sum() * 2 > uses
        return Subject(
            body = body, root = root, image = all(IMAGE), inline = most(INLINE), tablePart = most(TABLE), script = all(SCRIPT), line = all(LINE),
            paragraph = most(PARAGRAPHS), block = most(Doc.BLOCK),
        )
    }

    /** What the style attribute [style] of an element [element] is for. */
    fun subject(element: String, style: String): Subject {
        val root = element == "html" || element == "body"
        return Subject(
            body = root || (element !in HEADINGS && share("s:" + style.trim()) >= SHARE), root = root, image = element in IMAGE, inline = element in INLINE,
            tablePart = element in TABLE, script = element in SCRIPT, line = element in LINE, paragraph = element in PARAGRAPHS, block = element in Doc.BLOCK,
        )
    }

    /** Whether everything of the classes [classes] is base text: none of them sets a few passages apart. */
    fun common(classes: List<String>): Boolean = classes.all { share("c:$it") >= SHARE }

    private fun bare(c: Compound): Boolean = c.bare && (c.element == null || c.element == "*" || c.element in BARE)

    companion object {
        /** The share of a book's text from which on something is its base text. */
        const val SHARE = 0.05
        private val BARE = setOf("html", "body", "p", "div", "span", "li", "td")
        private val HEADINGS = setOf("h1", "h2", "h3", "h4", "h5", "h6")
        private val IMAGE = setOf("img", "svg", "image", "video", "object", "embed", "canvas", "iframe", "picture", "audio")
        private val INLINE = setOf("span", "a", "em", "i", "b", "strong", "sup", "sub", "code", "small", "big", "font", "u", "s", "mark", "abbr", "cite", "q", "tt", "kbd", "var", "samp", "ins", "del", "label")
        private val TABLE = setOf("table", "tr", "td", "th", "thead", "tbody", "tfoot", "col", "colgroup", "caption")
        private val SCRIPT = setOf("sup", "sub")
        private val LINE = setOf("hr")
        private val PARAGRAPHS = setOf("p", "div")
    }
}
