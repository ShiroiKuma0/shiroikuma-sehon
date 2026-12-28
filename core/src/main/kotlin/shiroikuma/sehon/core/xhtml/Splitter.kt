package shiroikuma.sehon.core.xhtml

/**
 * Finds where a document is cut into several files. First at the places the table of contents
 * leads to, so that every entry opens a file at its start; then, where a piece is still larger
 * than the limit, between blocks — before a heading where one is near, inside a wrapper where
 * everything sits in one, between the rows of a table, and behind a line break where a text
 * has no paragraphs. A single paragraph that is larger than the limit stays whole. The text
 * itself is never cut: a cut stands before a block, or where a new line begins.
 */
object Splitter {
    /** No piece is made smaller than this, in bytes. */
    const val LEAST = 5 * 1024

    /** Elements that hold blocks and can be cut inside. */
    private val WRAPPERS = setOf("div", "section", "article", "main", "blockquote", "center", "form", "table", "tbody", "tfoot", "ul", "ol", "dl", "aside", "details", "figure")
    private val HEADINGS = setOf("h1", "h2", "h3", "h4", "h5", "h6")

    /** Elements that are never cut inside, whatever they hold. */
    private val WHOLE = HEADINGS + setOf(
        "pre", "svg", "math", "a", "thead", "caption", "select", "ruby", "button", "label", "summary", "object", "video", "audio", "canvas", "script", "style",
        "textarea", "dt", "figcaption", "colgroup", "head", "title",
    )

    private fun children(doc: Doc, open: Int): List<Int> {
        val out = ArrayList<Int>()
        var i = open + 1
        val to = doc.contentEnd(open)
        while (i < to) { if (doc.tokens[i].kind == Kind.OPEN) { out.add(i); i = maxOf(i + 1, doc.end[i]) } else i++ }
        return out
    }

    /**
     * Whether the element at [j] can be cut inside: a wrapper; or anything else that holds blocks
     * or line breaks — a paragraph around a table, a list item around a list. A row of a table
     * only where it has one cell: the cells of a row belong side by side.
     */
    private fun opens(doc: Doc, j: Int): Boolean {
        val name = doc.tokens[j].name
        if (name in WRAPPERS) return true
        if (name in WHOLE || ':' in name) return false
        val kids = children(doc, j)
        if (name == "tr") return kids.count { doc.tokens[it].name == "td" || doc.tokens[it].name == "th" } == 1
        // Or it holds nothing but one such element: a wrapper around the wrapper.
        return kids.any { doc.tokens[it].name in Doc.BLOCK || doc.tokens[it].name == "br" } || kids.any { !doc.tokens[it].empty && opens(doc, it) }
    }

    /** Whether a new line begins at [j]: a line break or the end of a block stands before it. */
    private fun fresh(doc: Doc, j: Int, from: Int): Boolean {
        var i = j - 1
        while (i >= from) {
            val t = doc.tokens[i]
            when {
                t.kind == Kind.COMMENT || (t.kind == Kind.TEXT && doc.blank(i)) -> i--
                t.name == "br" && (t.kind == Kind.OPEN || t.kind == Kind.CLOSE) -> return true
                t.kind == Kind.CLOSE -> return t.name in Doc.BLOCK
                else -> return false
            }
        }
        return false
    }

    private class Atom(val start: Int, var size: Int, val heading: Boolean, val cuttable: Boolean)

    /** The first piece of the body that is an element or text. */
    fun first(doc: Doc): Int {
        var i = doc.bodyStart
        val to = doc.bodyEnd
        while (i < to) { val t = doc.tokens[i]; if (t.kind == Kind.OPEN || ((t.kind == Kind.TEXT || t.kind == Kind.CDATA) && !doc.blank(i))) return i; i++ }
        return to
    }

    private fun firstIn(doc: Doc, open: Int): Int {
        var i = open + 1
        val to = doc.contentEnd(open)
        while (i < to) { val t = doc.tokens[i]; if (t.kind == Kind.OPEN || ((t.kind == Kind.TEXT || t.kind == Kind.CDATA) && !doc.blank(i))) return i; i++ }
        return -1
    }

    /**
     * Where the file is cut for an entry of the contents that leads to the element at [target]:
     * before the outermost block that begins with it.
     */
    fun before(doc: Doc, target: Int): Int {
        var e = target
        while (true) {
            val p = doc.parent[e]
            if (p < 0 || p == doc.body) break
            if (firstIn(doc, p) == e || doc.tokens[e].name !in Doc.BLOCK) e = p else break
        }
        return e
    }

    /**
     * The places [doc] is cut at: each the start tag a new file begins with. [targets] are the
     * elements the contents lead to (-1 for the document itself); [limit] is the largest file,
     * in bytes, and [overhead] what every file carries besides its share of the body. [extra]
     * says for each piece how many bytes it may still grow by: a link grows when the file it leads
     * to gets a longer name.
     */
    fun cuts(doc: Doc, targets: List<Int>, limit: Int, overhead: Int, extra: IntArray? = null): List<Int> {
        if (doc.body < 0) return emptyList()
        val from = doc.bodyStart
        val to = doc.bodyEnd
        val start = first(doc)
        val places = targets.map { if (it < 0) start else before(doc, it) }.filter { it in from until to }.distinct().sorted()
        val cuts = java.util.TreeSet<Int>()
        // With one entry there is nothing to part; with two or more, every one gets its own file.
        if (places.size >= 2) places.filterTo(cuts) { it > start }
        val budget = maxOf(limit / 2, limit - overhead - 256)
        val bounds = listOf(from) + cuts.toList() + listOf(to)
        // What a piece takes up to each place, added up once.
        val sums = IntArray(doc.tokens.size + 1)
        for (i in doc.tokens.indices) sums[i + 1] = sums[i] + doc.bytes(i, i + 1) + (extra?.get(i) ?: 0)
        for (k in 0 until bounds.size - 1) {
            // A piece that begins or ends inside wrappers carries them too: opened again at its start, closed at its end.
            val lead = if (bounds[k] > from) doc.ancestors(bounds[k], doc.body).sumOf { doc.bytes(it, it + 1) } else 0
            val trail = if (bounds[k + 1] < to) doc.ancestors(bounds[k + 1], doc.body).sumOf { doc.tokens[it].name.length + 3 } else 0
            bySize(doc, sums, bounds[k], bounds[k + 1], maxOf(budget * 3 / 4, budget - lead - trail), cuts)
        }
        return cuts.toList()
    }

    private fun bySize(doc: Doc, sums: IntArray, from: Int, to: Int, budget: Int, cuts: MutableSet<Int>) {
        fun bytes(a: Int, b: Int): Int = sums[b] - sums[a]
        if (bytes(from, to) <= budget) return
        val atoms = ArrayList<Atom>()
        fun add(start: Int, size: Int, heading: Boolean, cuttable: Boolean) {
            if (!cuttable && atoms.isNotEmpty()) atoms.last().size += size else atoms.add(Atom(start, size, heading, cuttable))
        }
        // What the files of a cut inside wrappers carry besides: the wrappers opened again, and closed.
        var nest = 0
        var deepest = 0
        fun collect(a: Int, b: Int, firstChild: Boolean) {
            var j = a
            var first = firstChild
            while (j < b) {
                val t = doc.tokens[j]
                if (t.kind != Kind.OPEN) {
                    // A text that begins a new line can begin a new file.
                    val line = !first && (t.kind == Kind.TEXT || t.kind == Kind.CDATA) && !doc.blank(j) && fresh(doc, j, a)
                    if (line || ((t.kind == Kind.TEXT || t.kind == Kind.CDATA) && !doc.blank(j))) first = false
                    add(j, bytes(j, j + 1), false, line)
                    j++
                    continue
                }
                val whole = maxOf(j + 1, doc.end[j])
                val e = minOf(whole, b)
                val size = bytes(j, e)
                // The first thing in a wrapper stays with the wrapper's start: a cut there would leave an empty wrapper behind.
                // And a cut stands before a block or at the start of a line, never inside a sentence.
                val cuttable = !first && (t.name in Doc.BLOCK || fresh(doc, j, a))
                first = false
                // A large wrapper is opened even where it would fit by itself: what stands before it may not leave it the room.
                if (!t.empty && (size > budget / 4 || whole > b) && opens(doc, j)) {
                    add(j, bytes(j, j + 1), false, cuttable)
                    val inner = minOf(doc.contentEnd(j), b)
                    val cost = bytes(j, j + 1) + t.name.length + 3
                    nest += cost
                    deepest = maxOf(deepest, nest)
                    collect(j + 1, inner, true)
                    nest -= cost
                    if (e > inner) add(inner, bytes(inner, e), false, false)
                } else add(j, size, t.name in HEADINGS, cuttable)
                j = e
            }
        }
        collect(from, to, true)
        @Suppress("NAME_SHADOWING") val budget = maxOf(budget * 3 / 4, budget - deepest)
        var piece = 0
        var acc = 0
        var heading = -1
        val made = ArrayList<Int>()
        for (k in atoms.indices) {
            val a = atoms[k]
            if (k > piece && a.cuttable && acc + a.size > budget && acc >= LEAST) {
                var at = k
                if (heading > piece) { val until = (piece until heading).sumOf { atoms[it].size }; if (until >= maxOf(LEAST, budget / 2)) at = heading }
                made.add(atoms[at].start)
                acc = (at until k).sumOf { atoms[it].size }
                piece = at
                heading = -1
            }
            if (a.heading && a.cuttable && k > piece) heading = k
            acc += a.size
        }
        // A last piece that came out too small takes some of the one before it: the cut moves back to where both are large enough.
        if (made.isNotEmpty() && acc < LEAST) {
            val at = atoms.indexOfFirst { it.start == made.last() }
            val floor = if (made.size > 1) atoms.indexOfFirst { it.start == made[made.size - 2] } else 0
            var tail = acc
            var j = at - 1
            while (j > floor) {
                tail += atoms[j].size
                if (tail >= LEAST && atoms[j].cuttable) {
                    if ((floor until j).sumOf { atoms[it].size } >= LEAST) made[made.size - 1] = atoms[j].start
                    break
                }
                j--
            }
        }
        cuts.addAll(made)
    }
}
