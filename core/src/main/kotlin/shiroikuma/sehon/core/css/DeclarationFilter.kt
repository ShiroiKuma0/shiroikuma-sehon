package shiroikuma.sehon.core.css

import java.util.Locale

/**
 * What a block of declarations is for: the base text ([body]), the page itself ([root]), a
 * picture, a piece of a line, a part of a table, a raised or lowered figure, a rule across the page.
 */
class Subject(
    val body: Boolean = false, val root: Boolean = false, val image: Boolean = false, val inline: Boolean = false,
    val tablePart: Boolean = false, val script: Boolean = false, val line: Boolean = false,
    /** A paragraph: what the app's own sheet gives its gap and its indent. */
    val paragraph: Boolean = false,
    /** Known to stand as a block of its own. */
    val block: Boolean = false,
)

/**
 * The values the filter works with: the least contrast on black, and what the book's base text
 * is set in — its size in pixels ([basePx]), its size as a share of what surrounds it ([scale]),
 * its font families ([families]), and its margins and indent ([spacing], by property). What
 * another rule says in the very same words is no choice of its own: it follows the base text.
 */
class StyleSettings(
    val contrast: Double = 4.5, val basePx: Double = 16.0, val scale: Double = 1.0,
    val families: Set<String> = emptySet(), val spacing: Map<String, Set<String>> = emptyMap(),
)

/** What the filter took out or changed, counted by declaration. */
class Tally {
    var fonts = 0; var sizes = 0; var coloursRemoved = 0; var coloursAdjusted = 0; var backgrounds = 0; var lineHeights = 0
    var justified = 0; var important = 0; var layout = 0; var spacing = 0; var frames = 0

    fun add(o: Tally) {
        fonts += o.fonts; sizes += o.sizes; coloursRemoved += o.coloursRemoved; coloursAdjusted += o.coloursAdjusted; backgrounds += o.backgrounds
        lineHeights += o.lineHeights; justified += o.justified; important += o.important; layout += o.layout; spacing += o.spacing; frames += o.frames
    }
}

/**
 * Takes out of a block of declarations what a book must not decide on a black page in 白い熊's
 * reader, and leaves the rest as it stands. Everywhere: backgrounds, line heights, justified
 * text, "!important", placement, floats on text, columns and flexible layout, fixed widths.
 * On the base text besides: the font, its size, the colour, margins and the indent. A colour that
 * was chosen stays, lightened until it can be read; a neutral one gives way to the reader's.
 * Nothing is ever written that the book did not have, but an indent of nought for centred lines
 * and a thin frame for a box that lost its ground.
 */
object DeclarationFilter {
    private val PLACEMENT = setOf("position", "top", "right", "bottom", "left", "z-index", "inset")
    private val FLEXIBLE = setOf("flex", "inline-flex", "grid", "inline-grid", "-webkit-box", "-webkit-flex", "-ms-flexbox", "-webkit-inline-box")
    private val ALIGNING = setOf("justify-content", "align-items", "align-self", "align-content", "justify-items", "justify-self", "place-items", "place-content", "order", "gap", "row-gap")
    private val SIDES = setOf("margin-left", "margin-right", "padding-left", "padding-right", "margin-inline-start", "margin-inline-end", "padding-inline-start", "padding-inline-end", "margin-inline", "padding-inline")
    private val ABOVE_BELOW = setOf("margin-top", "margin-bottom", "margin-block-start", "margin-block-end", "margin-block")
    private val LINED = Regex("^(border|outline|text-decoration)(-(top|right|bottom|left|block|inline|block-start|block-end|inline-start|inline-end))?(-color)?$")
    private val LENGTH = Regex("^(-?[0-9]*\\.?[0-9]+)(px|pt|pc|in|cm|mm|q)$")
    private val SIZE_WORDS = mapOf("xx-small" to 9.0, "x-small" to 10.0, "small" to 13.0, "medium" to 16.0, "large" to 18.0, "x-large" to 24.0, "xx-large" to 32.0, "xxx-large" to 48.0)
    private val PX = mapOf("px" to 1.0, "pt" to 4.0 / 3, "pc" to 16.0, "in" to 96.0, "cm" to 96 / 2.54, "mm" to 96 / 25.4, "q" to 96 / 101.6)
    private val SIZE_TOKEN = Regex("^([0-9]*\\.?[0-9]+(px|pt|pc|in|cm|mm|q|em|rem|ex|ch|%|vw|vh)?|xx-small|x-small|small|medium|large|x-large|xx-large|xxx-large|smaller|larger)(/.*)?$")
    private val WEIGHTS = setOf("bold", "bolder", "lighter", "100", "200", "300", "400", "500", "600", "700", "800", "900")
    private val WIDE = setOf("inherit", "initial", "unset", "revert")
    private val FOUR = listOf("margin-top", "margin-right", "margin-bottom", "margin-left")

    /** The size [value] names, in pixels; null for one that is not fixed. */
    fun pixels(value: String): Double? {
        val low = value.trim().lowercase()
        SIZE_WORDS[low]?.let { return it }
        val m = LENGTH.matchEntire(low) ?: return null
        return (m.groupValues[1].toDoubleOrNull() ?: return null) * PX.getValue(m.groupValues[2])
    }

    private val RELATIVE = Regex("^([0-9]*\\.?[0-9]+)(em|rem|%)$")

    /** A size that is a share of what surrounds it, as that share; null for any other. */
    fun share(value: String): Double? {
        val m = RELATIVE.matchEntire(value.trim().lowercase()) ?: return null
        val n = m.groupValues[1].toDoubleOrNull() ?: return null
        return if (m.groupValues[2] == "%") n / 100 else n
    }

    private fun written(ratio: Double): String = if (ratio > 0.97 && ratio < 1.03) "1em" else String.format(Locale.ROOT, "%.3f", ratio).trimEnd('0').trimEnd('.') + "em"

    /**
     * A font size as a share of the base text's: a fixed one always, and one that is a share
     * already where the base text itself was set smaller or larger than what surrounds it — but
     * not inside a line, where the share is of the line. Null for a size that stays as it is.
     */
    private fun em(value: String, set: StyleSettings, s: Subject): String? {
        val scale = if (s.inline) 1.0 else set.scale
        pixels(value)?.let { return written(it / (set.basePx * scale)) }
        if (scale == 1.0) return null
        return share(value)?.let { written(it / scale) }
    }

    /** A length as it is compared: nought is nought in any unit. */
    fun plain(value: String): String = value.trim().lowercase().let { if (zero(it)) "0" else it }

    private fun zero(value: String): Boolean = value.trim().let { it == "0" || it.toDoubleOrNull() == 0.0 || Regex("^0+(\\.0+)?[a-z%]*$").matches(it.lowercase()) }
    private fun positive(value: String): Boolean = value.trim().let { !it.startsWith("-") && !zero(it) && it.firstOrNull()?.let { c -> c.isDigit() || c == '.' } == true }

    /** The value a four-sided shorthand gives the side [k]: 0 above, 1 right, 2 below, 3 left. */
    fun side(value: String, k: Int): String {
        val w = CssScanner.words(value)
        return when (w.size) { 0 -> "0"; 1 -> w[0]; 2 -> w[k % 2]; 3 -> if (k == 3) w[1] else w[k]; else -> w[k] }
    }

    /** Whether a background declaration paints a ground that is seen: a colour that is neither clear nor white. */
    private fun paints(value: String): Boolean = CssScanner.words(value).any { w -> Colour.parse(w)?.let { it.a > 0.05 && Colour.luminance(it) < 0.9 } == true }

    fun same(a: List<Declaration>, b: List<Declaration>): Boolean =
        a.size == b.size && a.indices.all { a[it].name == b[it].name && a[it].value == b[it].value && a[it].important == b[it].important }

    fun filter(input: List<Declaration>, s: Subject, set: StyleSettings, t: Tally): List<Declaration> {
        val out = ArrayList<Declaration>(input.size)
        // A hanging indent — a negative indent with a left margin to match — is the shape of a list or a verse and stays.
        val hanging = input.any { it.name == "text-indent" && it.value.trim().startsWith("-") } &&
            input.any { (it.name == "margin-left" || it.name == "padding-left") && positive(it.value) || (it.name == "margin" || it.name == "padding") && positive(side(it.value, 3)) }
        var ground = false
        var painted = false
        for (d0 in input) {
            val d = if (d0.important) { t.important++; Declaration(d0.name, d0.value) } else d0
            val name = d.name
            val value = d.value.trim()
            val low = value.lowercase()
            when {
                name.startsWith("--") -> out.add(d)
                name == "background" || name.startsWith("background-") -> { ground = true; if ((name == "background" || name == "background-color") && paints(value)) painted = true }
                name == "line-height" -> if (s.script) out.add(d) else t.lineHeights++
                name == "text-align" && low == "justify" -> t.justified++
                name == "text-align-last" || name == "text-justify" -> Unit
                name in PLACEMENT || name.startsWith("inset-") -> t.layout++
                name == "float" -> if (s.image || low == "none") out.add(d) else t.layout++
                name == "columns" || name.startsWith("column-") -> t.layout++
                name == "display" && low in FLEXIBLE -> t.layout++
                name.startsWith("flex") || name.startsWith("grid") || name in ALIGNING -> t.layout++
                s.root && (name == "width" || name == "max-width" || name == "min-width" || name == "height" || name == "min-height" || name == "max-height") -> t.layout++
                (name == "width" || name == "min-width" || name == "height") && !s.image && !s.inline && !s.line && LENGTH.matches(low) && !zero(low) -> t.layout++
                name == "text-shadow" || name == "box-shadow" -> t.coloursRemoved++
                // The base text's own font is no special font, wherever else it is named.
                name == "font-family" -> if (low !in WIDE && (s.body || CssScanner.list(value).firstOrNull()?.let(::family) in set.families)) t.fonts++ else out.add(d)
                name == "font-size" -> when {
                    s.body && low !in WIDE -> t.sizes++
                    else -> em(low, set, s)?.let { if (it != "1em") out.add(Declaration(name, it)); t.sizes++ } ?: out.add(d)
                }
                name == "font" -> font(d, s, set, t, out)
                name == "color" -> {
                    val c = Colour.parse(low)
                    when {
                        low in Colour.KEYWORDS -> out.add(d)
                        s.body || c == null || Colour.neutral(c) -> t.coloursRemoved++
                        else -> Colour.readable(c, set.contrast).let { r -> if (r == c) out.add(d) else { out.add(Declaration(name, Colour.css(r))); t.coloursAdjusted++ } }
                    }
                }
                LINED.matches(name) -> out.add(lined(d, set, t))
                s.root && (name.startsWith("margin") || name.startsWith("padding")) -> t.spacing++
                s.body && name in SIDES -> if (hanging && name.endsWith("-left")) out.add(d) else t.spacing++
                s.body && name in ABOVE_BELOW -> t.spacing++
                s.body && name == "margin" -> { if (hanging && positive(side(value, 3))) out.add(Declaration("margin-left", side(value, 3))); t.spacing++ }
                s.body && name == "padding" -> {
                    val above = side(value, 0); val below = side(value, 2); val left = side(value, 3)
                    if (zero(side(value, 1)) && zero(left)) out.add(d)
                    else {
                        if (!zero(above)) out.add(Declaration("padding-top", above))
                        if (!zero(below)) out.add(Declaration("padding-bottom", below))
                        if (hanging && positive(left)) out.add(Declaration("padding-left", left))
                        t.spacing++
                    }
                }
                s.body && name == "text-indent" -> if (hanging) out.add(d) else t.spacing++
                // A paragraph of another kind that is spaced exactly as the base text follows the base text.
                s.paragraph && !hanging && (name == "text-indent" || name in SIDES || name in ABOVE_BELOW) && plain(value) in set.spacing[name].orEmpty() -> t.spacing++
                s.paragraph && !hanging && name == "margin" && FOUR.indices.any { plain(side(value, it)) in set.spacing[FOUR[it]].orEmpty() } -> {
                    FOUR.indices.forEach { k -> side(value, k).let { v -> if (plain(v) !in set.spacing[FOUR[k]].orEmpty()) out.add(Declaration(FOUR[k], v)) } }
                    t.spacing++
                }
                else -> out.add(d)
            }
        }
        if (ground) t.backgrounds++
        // Lines that are centred or set to the right must not be pushed aside by the indent of a paragraph.
        val align = out.lastOrNull { it.name == "text-align" }?.value?.trim()?.lowercase()
        if ((align == "center" || align == "right" || align == "end") && out.none { it.name == "text-indent" }) out.add(Declaration("text-indent", "0"))
        // A box that was set apart by its ground alone is set apart by a thin frame.
        if (painted && !s.body && s.block && !s.tablePart && out.none { it.name.startsWith("border") }) { out.add(Declaration("border", "1px solid currentColor")); t.frames++ }
        return out
    }

    /** A border, an outline or an underline: its colours are judged like any other; a neutral one becomes the text's own. */
    private fun lined(d: Declaration, set: StyleSettings, t: Tally): Declaration {
        var changed = false
        val words = CssScanner.words(d.value).map { w ->
            val c = Colour.parse(w)
            when {
                c == null || c.a < 0.05 -> w
                Colour.neutral(c) -> { changed = true; t.coloursRemoved++; "currentColor" }
                else -> Colour.readable(c, set.contrast).let { r -> if (r == c) w else { changed = true; t.coloursAdjusted++; Colour.css(r) } }
            }
        }
        return if (changed) Declaration(d.name, words.joinToString(" ")) else d
    }

    /** The "font" shorthand, taken apart: its line height goes, and for the base text its family and size too. */
    private fun font(d: Declaration, s: Subject, set: StyleSettings, t: Tally, out: MutableList<Declaration>) {
        val low = d.value.trim().lowercase()
        if (low in WIDE) { out.add(d); return }
        val words = CssScanner.words(d.value.trim())
        val at = words.indexOfFirst { SIZE_TOKEN.matches(it.lowercase()) }
        if (at < 0) { t.fonts++; return }
        words.take(at).forEach { w ->
            when (val l = w.lowercase()) {
                "italic", "oblique" -> out.add(Declaration("font-style", l))
                "small-caps" -> out.add(Declaration("font-variant", l))
                in WEIGHTS -> out.add(Declaration("font-weight", l))
                else -> Unit
            }
        }
        val size = words[at].substringBefore('/')
        var rest = words.drop(at + 1)
        var height = '/' in words[at]
        if (rest.firstOrNull()?.startsWith("/") == true) { height = true; rest = rest.drop(if (rest[0] == "/") 2 else 1) }
        if (height && !s.script) t.lineHeights++
        val family = rest.joinToString(" ")
        if (s.body) { t.fonts++; t.sizes++; return }
        (em(size, set, s)?.also { t.sizes++ } ?: size).let { if (it != "1em") out.add(Declaration("font-size", it)) }
        if (family.isNotBlank()) { if (CssScanner.list(family).firstOrNull()?.let(::family) in set.families) t.fonts++ else out.add(Declaration("font-family", family)) }
    }

    /** The font families [declarations] name, in lowercase and without quotes. */
    fun families(declarations: List<Declaration>): List<String> = declarations.filter { it.name == "font-family" }.flatMap { d -> CssScanner.list(d.value).map(::family) }

    fun family(name: String): String = name.trim().trim('"', '\'').trim().lowercase()
}
