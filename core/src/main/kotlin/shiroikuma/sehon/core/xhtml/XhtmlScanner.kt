package shiroikuma.sehon.core.xhtml

import shiroikuma.sehon.core.meta.Markup

/** What a piece of a document is. */
enum class Kind { TEXT, RAW, OPEN, CLOSE, COMMENT, CDATA, DOCTYPE, PI }

/** One attribute of a start tag as it stands in the source: [raw] is what stands between its quotes, null for a bare name. */
class Attr(val name: String, val raw: String?, val start: Int, val end: Int)

/**
 * A piece of a document: text, a tag, a comment. [start] and [end] are its place in the source;
 * [name] is a tag's name in lowercase; [empty] says that a start tag closes itself.
 */
class Token(val kind: Kind, val start: Int, val end: Int, val name: String = "", val attrs: List<Attr> = emptyList(), val empty: Boolean = false)

/**
 * Cuts an XHTML or HTML document into its pieces without building a tree and without minding
 * whether it is well formed: whatever is no tag is text, and every piece knows its place, so that
 * a document is written back byte for byte where nothing was changed.
 */
object XhtmlScanner {
    /** Elements whose content is not markup. */
    private val RAW = setOf("script", "style")

    fun scan(s: String): ArrayList<Token> {
        val out = ArrayList<Token>(s.length / 24 + 16)
        val n = s.length
        var i = 0
        var text = 0
        fun flush(upTo: Int) { if (upTo > text) out.add(Token(Kind.TEXT, text, upTo)) }
        fun whole(kind: Kind, from: Int, to: Int) { flush(from); out.add(Token(kind, from, to)); i = to; text = to }
        while (i < n) {
            val lt = s.indexOf('<', i)
            if (lt < 0 || lt + 1 >= n) break
            val next = s[lt + 1]
            when {
                s.startsWith("<!--", lt) -> whole(Kind.COMMENT, lt, s.indexOf("-->", lt + 4).let { if (it < 0) n else it + 3 })
                s.startsWith("<![CDATA[", lt) -> whole(Kind.CDATA, lt, s.indexOf("]]>", lt + 9).let { if (it < 0) n else it + 3 })
                next == '?' -> whole(Kind.PI, lt, s.indexOf("?>", lt + 2).let { if (it < 0) n else it + 2 })
                next == '!' -> {
                    // A document type may hold a part in square brackets, with ">" inside it.
                    var j = lt + 2
                    var depth = 0
                    while (j < n && !(s[j] == '>' && depth == 0)) { if (s[j] == '[') depth++ else if (s[j] == ']') depth--; j++ }
                    whole(Kind.DOCTYPE, lt, minOf(n, j + 1))
                }
                next == '/' -> {
                    var j = lt + 2
                    while (j < n && nameChar(s[j])) j++
                    val gt = if (j > lt + 2) s.indexOf('>', j) else -1
                    if (gt < 0) i = lt + 1
                    else { flush(lt); out.add(Token(Kind.CLOSE, lt, gt + 1, s.substring(lt + 2, j).lowercase())); i = gt + 1; text = i }
                }
                next.isLetter() || next == '_' -> {
                    val tag = open(s, lt)
                    if (tag == null) i = lt + 1
                    else {
                        flush(lt); out.add(tag); i = tag.end; text = i
                        if (!tag.empty && tag.name in RAW) {
                            var close = indexOfIgnoreCase(s, "</" + tag.name, i)
                            if (close < 0) close = n
                            if (close > i) out.add(Token(Kind.RAW, i, close))
                            i = close; text = i
                        }
                    }
                }
                else -> i = lt + 1
            }
        }
        flush(n)
        return out
    }

    private fun nameChar(c: Char): Boolean = c.isLetterOrDigit() || c == '_' || c == ':' || c == '-' || c == '.'

    private fun indexOfIgnoreCase(s: String, what: String, from: Int): Int {
        var i = from
        while (i + what.length <= s.length) { if (s.regionMatches(i, what, 0, what.length, ignoreCase = true)) return i; i++ }
        return -1
    }

    /** The start tag that begins at [lt]; null where what stands there is no tag. */
    private fun open(s: String, lt: Int): Token? {
        val n = s.length
        var j = lt + 1
        while (j < n && nameChar(s[j])) j++
        val name = s.substring(lt + 1, j).lowercase()
        val attrs = ArrayList<Attr>(4)
        while (true) {
            while (j < n && s[j].isWhitespace()) j++
            if (j >= n) return null
            val c = s[j]
            if (c == '>') return Token(Kind.OPEN, lt, j + 1, name, attrs, false)
            if (c == '/') { if (j + 1 < n && s[j + 1] == '>') return Token(Kind.OPEN, lt, j + 2, name, attrs, true); j++; continue }
            if (c == '<') return null
            val from = j
            while (j < n && !s[j].isWhitespace() && s[j] != '=' && s[j] != '>' && s[j] != '/') j++
            if (j == from) { j++; continue }
            val attribute = s.substring(from, j)
            var k = j
            while (k < n && s[k].isWhitespace()) k++
            if (k < n && s[k] == '=') {
                k++
                while (k < n && s[k].isWhitespace()) k++
                if (k < n && (s[k] == '"' || s[k] == '\'')) {
                    val close = s.indexOf(s[k], k + 1)
                    if (close < 0) return null
                    attrs.add(Attr(attribute, s.substring(k + 1, close), from, close + 1)); j = close + 1
                } else {
                    val v = k
                    while (k < n && !s[k].isWhitespace() && s[k] != '>') k++
                    // "<br clear=all/>": the slash closes the tag, it is not of the value.
                    val cut = if (k < n && s[k] == '>' && k > v && s[k - 1] == '/') k - 1 else k
                    attrs.add(Attr(attribute, s.substring(v, cut), from, cut)); j = cut
                }
            } else attrs.add(Attr(attribute, null, from, j))
        }
    }
}

/** A start tag that is being changed: its attributes keep their own text until one is set. */
class Tag(var name: String, val attrs: ArrayList<Att>, var empty: Boolean) {
    class Att(val name: String, var value: String?, var source: String?)

    private fun find(name: String): Att? = attrs.firstOrNull { it.name.equals(name, ignoreCase = true) }

    operator fun get(name: String): String? = find(name)?.value
    fun has(name: String): Boolean = find(name) != null

    operator fun set(name: String, value: String) {
        val a = find(name)
        if (a == null) attrs.add(Att(name, value, null)) else if (a.value != value) { a.value = value; a.source = null }
    }

    fun remove(name: String): Boolean = attrs.removeAll { it.name.equals(name, ignoreCase = true) }

    fun render(): String = buildString {
        append('<').append(name)
        attrs.forEach { a -> append(' ').append(a.source ?: (a.name + (a.value?.let { "=\"" + escape(it) + "\"" } ?: ""))) }
        append(if (empty) "/>" else ">")
    }

    companion object {
        private val REFERENCE = Regex("^&(#[0-9]+|#[xX][0-9A-Fa-f]+|[A-Za-z][A-Za-z0-9]*);")

        /** [value] as an attribute's value is written; a reference that stands in it stays one. */
        fun escape(value: String): String = buildString(value.length + 8) {
            value.forEachIndexed { i, c ->
                when (c) {
                    '&' -> if (REFERENCE.containsMatchIn(value.subSequence(i, minOf(value.length, i + 12)))) append('&') else append("&amp;")
                    '<' -> append("&lt;")
                    '"' -> append("&quot;")
                    else -> append(c)
                }
            }
        }
    }
}

/**
 * A document cut into its pieces, with what element each piece lies in, and with the changes made
 * to it: a changed tag, a piece replaced, text put before a piece. What was not changed is
 * written back as it stood.
 *
 * A page of a book is read as HTML, where `meta`, `link`, `br` and their like never have
 * content. A package file or an NCX is XML ([xml]): there a `meta` may well have content — a
 * package of version 3 writes `<meta property="…">value</meta>` — and an element is empty only
 * where it is written so, or, for those names, where no end tag of its own follows its text.
 */
class Doc(val src: String, xml: Boolean = false) {
    val tokens: List<Token> = XhtmlScanner.scan(src)

    /** For every piece, the start tag of the element it lies in; -1 at the top. */
    val parent = IntArray(tokens.size) { -1 }

    /** For a start tag, the first piece after its element. */
    val end = IntArray(tokens.size)

    /** For a start tag, its end tag; -1 for an element that has none. */
    val closer = IntArray(tokens.size) { -1 }

    var html = -1; private set
    var head = -1; private set
    var body = -1; private set

    private val tags = HashMap<Int, Tag>()
    private val replaced = HashMap<Int, String>()
    private val before = HashMap<Int, StringBuilder>()
    private val after = HashMap<Int, String>()

    init {
        val stack = ArrayList<Int>()
        tokens.forEachIndexed { i, t ->
            parent[i] = stack.lastOrNull() ?: -1
            end[i] = i + 1
            when (t.kind) {
                Kind.OPEN -> {
                    when (t.name) { "html" -> if (html < 0) html = i; "head" -> if (head < 0) head = i; "body" -> if (body < 0) body = i }
                    if (!t.empty && (t.name !in VOID || (xml && closedBehind(i)))) stack.add(i)
                }
                Kind.CLOSE -> {
                    val at = stack.indexOfLast { tokens[it].name == t.name }
                    if (at >= 0) {
                        // What was left open inside it ends here.
                        for (k in stack.size - 1 downTo at + 1) end[stack[k]] = i
                        val opener = stack[at]
                        closer[opener] = i; end[opener] = i + 1; parent[i] = parent[opener]
                        while (stack.size > at) stack.removeAt(stack.size - 1)
                    }
                }
                else -> Unit
            }
        }
        stack.forEach { end[it] = tokens.size }
    }

    /** Whether the start tag at [i] is followed by an end tag of its own with nothing but text between: an element with content, whatever its name. */
    private fun closedBehind(i: Int): Boolean {
        var j = i + 1
        while (j < tokens.size && tokens[j].kind != Kind.OPEN && tokens[j].kind != Kind.CLOSE) j++
        return j < tokens.size && tokens[j].kind == Kind.CLOSE && tokens[j].name == tokens[i].name
    }

    /** The first piece inside the body, and the piece its content ends before; both -1 for a document without a body. */
    val bodyStart: Int get() = if (body < 0) -1 else body + 1
    val bodyEnd: Int get() = if (body < 0) -1 else if (closer[body] >= 0) closer[body] else end[body]

    /** The first piece after the content of the element that starts at [open]. */
    fun contentEnd(open: Int): Int = if (closer[open] >= 0) closer[open] else end[open]

    fun source(i: Int): String = src.substring(tokens[i].start, tokens[i].end)

    /** An attribute's value as it reads: references written out. */
    fun attr(i: Int, name: String): String? {
        tags[i]?.let { return it[name] }
        return tokens[i].attrs.firstOrNull { it.name.equals(name, ignoreCase = true) }?.raw?.let(Markup::plain)
    }

    /** The start tag at [i], to be changed. */
    fun tag(i: Int): Tag = tags.getOrPut(i) {
        val t = tokens[i]
        Tag(t.name.let { n -> src.substring(t.start + 1, t.start + 1 + n.length) }, ArrayList(t.attrs.map { Tag.Att(it.name, it.raw?.let(Markup::plain), src.substring(it.start, it.end)) }), t.empty)
    }

    /** The name of the element at [i] as it is written now, in lowercase. */
    fun name(i: Int): String = tags[i]?.name?.lowercase() ?: tokens[i].name

    fun replace(i: Int, text: String) { replaced[i] = text }
    fun insertBefore(i: Int, text: String) { before.getOrPut(i) { StringBuilder() }.append(text) }

    /** Puts [text] right behind the piece [i]: it belongs to the piece, and goes where the piece goes. */
    fun append(i: Int, text: String) { after[i] = after[i].orEmpty() + text }

    /** The piece [i] as it is written now, without what was put before it. A piece that was taken out leaves nothing, not even what was put behind it. */
    fun text(i: Int): String = (replaced[i] ?: tags[i]?.render() ?: source(i)).let { t -> if (replaced[i]?.isEmpty() == true) t else after[i]?.let { t + it } ?: t }

    /** The start tag at [i] once more, for an element that goes on in the next file: without its id, which stays with the first. */
    fun reopened(i: Int): String {
        val t = tag(i)
        val copy = Tag(t.name, ArrayList(t.attrs.filter { !it.name.equals("id", true) && !it.name.equals("name", true) }.map { Tag.Att(it.name, it.value, it.source) }), false)
        return copy.render()
    }

    fun render(from: Int, to: Int, out: StringBuilder) {
        for (i in from until to) {
            before[i]?.let { out.append(it) }
            out.append(text(i))
        }
    }

    /** What is to stand before the piece [i], which is not there: at the end of the document. */
    fun inserted(i: Int): String = before[i]?.toString().orEmpty()

    /** How many bytes the pieces from [from] up to [to] take when written. */
    fun bytes(from: Int, to: Int): Int {
        var n = 0
        for (i in from until to) {
            before[i]?.let { n += utf8(it) }
            val r = replaced[i]
            val t = tags[i]
            n += if (r != null) utf8(r) else if (t != null) utf8(t.render()) else utf8(src, tokens[i].start, tokens[i].end)
            if (r == null || r.isNotEmpty()) after[i]?.let { n += utf8(it) }
        }
        return n
    }

    /** The elements that are open where the piece [i] stands, the outermost first, up to but without [top]. */
    fun ancestors(i: Int, top: Int): List<Int> {
        val out = ArrayList<Int>()
        var p = if (i < tokens.size) parent[i] else -1
        while (p >= 0 && p != top) { out.add(p); p = parent[p] }
        out.reverse()
        return out
    }

    /** Whether the text piece [i] holds nothing but space. */
    fun blank(i: Int): Boolean { val t = tokens[i]; for (k in t.start until t.end) if (!src[k].isWhitespace()) return false; return true }

    companion object {
        /** Elements that never have content. */
        val VOID = setOf("area", "base", "basefont", "br", "col", "embed", "hr", "img", "input", "link", "meta", "param", "source", "track", "wbr")

        /** Elements that stand as blocks of their own. */
        val BLOCK = setOf(
            "address", "article", "aside", "blockquote", "body", "center", "dd", "details", "dir", "div", "dl", "dt", "fieldset", "figcaption", "figure", "footer",
            "form", "h1", "h2", "h3", "h4", "h5", "h6", "header", "hgroup", "hr", "li", "main", "nav", "ol", "p", "pre", "section", "table", "ul", "tr", "td", "th",
            "thead", "tbody", "tfoot", "caption",
        )

        fun utf8(s: CharSequence, from: Int = 0, to: Int = s.length): Int {
            var n = 0
            var i = from
            while (i < to) {
                val c = s[i]
                n += when {
                    c.code < 0x80 -> 1
                    c.code < 0x800 -> 2
                    c.isHighSurrogate() && i + 1 < to -> { i++; 4 }
                    else -> 3
                }
                i++
            }
            return n
        }
    }
}
