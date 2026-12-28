package shiroikuma.sehon.core.css

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

/** A colour as a book writes it; [a] is how opaque it is, from 0 to 1. */
data class Rgb(val r: Int, val g: Int, val b: Int, val a: Double = 1.0)

/**
 * What the app does with a book's colours, which were chosen for a white page and are read on a
 * black one. A neutral colour — grey, black, white — is no choice of the book's and gives way to
 * the reader's own. A deliberate colour keeps its hue and is lightened until it can be read.
 */
object Colour {
    private val HEX = Regex("^#([0-9a-fA-F]{3,8})$")
    private val FUNCTION = Regex("^(rgba?|hsla?)\\(([^)]*)\\)$", RegexOption.IGNORE_CASE)

    private const val NAMES = "aliceblue=f0f8ff antiquewhite=faebd7 aqua=00ffff aquamarine=7fffd4 azure=f0ffff beige=f5f5dc bisque=ffe4c4 black=000000 blanchedalmond=ffebcd " +
        "blue=0000ff blueviolet=8a2be2 brown=a52a2a burlywood=deb887 cadetblue=5f9ea0 chartreuse=7fff00 chocolate=d2691e coral=ff7f50 cornflowerblue=6495ed cornsilk=fff8dc " +
        "crimson=dc143c cyan=00ffff darkblue=00008b darkcyan=008b8b darkgoldenrod=b8860b darkgray=a9a9a9 darkgreen=006400 darkgrey=a9a9a9 darkkhaki=bdb76b darkmagenta=8b008b " +
        "darkolivegreen=556b2f darkorange=ff8c00 darkorchid=9932cc darkred=8b0000 darksalmon=e9967a darkseagreen=8fbc8f darkslateblue=483d8b darkslategray=2f4f4f " +
        "darkslategrey=2f4f4f darkturquoise=00ced1 darkviolet=9400d3 deeppink=ff1493 deepskyblue=00bfff dimgray=696969 dimgrey=696969 dodgerblue=1e90ff firebrick=b22222 " +
        "floralwhite=fffaf0 forestgreen=228b22 fuchsia=ff00ff gainsboro=dcdcdc ghostwhite=f8f8ff gold=ffd700 goldenrod=daa520 gray=808080 green=008000 greenyellow=adff2f " +
        "grey=808080 honeydew=f0fff0 hotpink=ff69b4 indianred=cd5c5c indigo=4b0082 ivory=fffff0 khaki=f0e68c lavender=e6e6fa lavenderblush=fff0f5 lawngreen=7cfc00 " +
        "lemonchiffon=fffacd lightblue=add8e6 lightcoral=f08080 lightcyan=e0ffff lightgoldenrodyellow=fafad2 lightgray=d3d3d3 lightgreen=90ee90 lightgrey=d3d3d3 " +
        "lightpink=ffb6c1 lightsalmon=ffa07a lightseagreen=20b2aa lightskyblue=87cefa lightslategray=778899 lightslategrey=778899 lightsteelblue=b0c4de lightyellow=ffffe0 " +
        "lime=00ff00 limegreen=32cd32 linen=faf0e6 magenta=ff00ff maroon=800000 mediumaquamarine=66cdaa mediumblue=0000cd mediumorchid=ba55d3 mediumpurple=9370db " +
        "mediumseagreen=3cb371 mediumslateblue=7b68ee mediumspringgreen=00fa9a mediumturquoise=48d1cc mediumvioletred=c71585 midnightblue=191970 mintcream=f5fffa " +
        "mistyrose=ffe4e1 moccasin=ffe4b5 navajowhite=ffdead navy=000080 oldlace=fdf5e6 olive=808000 olivedrab=6b8e23 orange=ffa500 orangered=ff4500 orchid=da70d6 " +
        "palegoldenrod=eee8aa palegreen=98fb98 paleturquoise=afeeee palevioletred=db7093 papayawhip=ffefd5 peachpuff=ffdab9 peru=cd853f pink=ffc0cb plum=dda0dd " +
        "powderblue=b0e0e6 purple=800080 rebeccapurple=663399 red=ff0000 rosybrown=bc8f8f royalblue=4169e1 saddlebrown=8b4513 salmon=fa8072 sandybrown=f4a460 " +
        "seagreen=2e8b57 seashell=fff5ee sienna=a0522d silver=c0c0c0 skyblue=87ceeb slateblue=6a5acd slategray=708090 slategrey=708090 snow=fffafa springgreen=00ff7f " +
        "steelblue=4682b4 tan=d2b48c teal=008080 thistle=d8bfd8 tomato=ff6347 turquoise=40e0d0 violet=ee82ee wheat=f5deb3 white=ffffff whitesmoke=f5f5f5 yellow=ffff00 " +
        "yellowgreen=9acd32"

    private val NAMED: Map<String, Int> = NAMES.split(' ').associate { it.substringBefore('=') to it.substringAfter('=').toInt(16) }

    /** Words that stand where a colour stands and are none to judge. */
    val KEYWORDS = setOf("transparent", "currentcolor", "inherit", "initial", "unset", "revert", "none")

    /** The colour [text] names; null for what is none, a keyword included. */
    fun parse(text: String): Rgb? {
        val t = text.trim().lowercase()
        NAMED[t]?.let { return Rgb(it shr 16 and 255, it shr 8 and 255, it and 255) }
        HEX.matchEntire(t)?.let { m ->
            val h = m.groupValues[1]
            fun two(i: Int) = h.substring(i, i + 2).toInt(16)
            fun one(i: Int) = h[i].digitToInt(16) * 17
            return when (h.length) {
                3 -> Rgb(one(0), one(1), one(2))
                4 -> Rgb(one(0), one(1), one(2), one(3) / 255.0)
                6 -> Rgb(two(0), two(2), two(4))
                8 -> Rgb(two(0), two(2), two(4), two(6) / 255.0)
                else -> null
            }
        }
        FUNCTION.matchEntire(t)?.let { m ->
            val parts = m.groupValues[2].split(',', '/', ' ').map { it.trim() }.filter { it.isNotEmpty() }
            if (parts.size < 3) return null
            fun number(s: String, full: Double): Double? = if (s.endsWith("%")) s.dropLast(1).toDoubleOrNull()?.let { it / 100 * full } else s.toDoubleOrNull()
            val alpha = if (parts.size > 3) (number(parts[3], 1.0) ?: return null).coerceIn(0.0, 1.0) else 1.0
            return if (m.groupValues[1].startsWith("rgb")) {
                val c = parts.take(3).map { (number(it, 255.0) ?: return null).roundToInt().coerceIn(0, 255) }
                Rgb(c[0], c[1], c[2], alpha)
            } else {
                val h = parts[0].removeSuffix("deg").toDoubleOrNull() ?: return null
                val s = number(parts[1], 1.0) ?: return null
                val l = number(parts[2], 1.0) ?: return null
                fromHsl(h, if (parts[1].endsWith("%")) s else s / 100, if (parts[2].endsWith("%")) l else l / 100, alpha)
            }
        }
        return null
    }

    /** Hue in degrees, saturation and lightness from 0 to 1. */
    fun hsl(c: Rgb): Triple<Double, Double, Double> {
        val r = c.r / 255.0; val g = c.g / 255.0; val b = c.b / 255.0
        val max = maxOf(r, g, b); val min = minOf(r, g, b)
        val l = (max + min) / 2
        if (max == min) return Triple(0.0, 0.0, l)
        val d = max - min
        val s = d / (1 - abs(2 * l - 1))
        val h = when (max) { r -> ((g - b) / d).mod(6.0); g -> (b - r) / d + 2; else -> (r - g) / d + 4 } * 60
        return Triple(h, s.coerceIn(0.0, 1.0), l)
    }

    fun fromHsl(h: Double, s: Double, l: Double, a: Double = 1.0): Rgb {
        val c = (1 - abs(2 * l - 1)) * s
        val x = c * (1 - abs((h.mod(360.0) / 60).mod(2.0) - 1))
        val m = l - c / 2
        val (r, g, b) = when ((h.mod(360.0) / 60).toInt()) { 0 -> Triple(c, x, 0.0); 1 -> Triple(x, c, 0.0); 2 -> Triple(0.0, c, x); 3 -> Triple(0.0, x, c); 4 -> Triple(x, 0.0, c); else -> Triple(c, 0.0, x) }
        fun v(d: Double) = ((d + m) * 255).roundToInt().coerceIn(0, 255)
        return Rgb(v(r), v(g), v(b), a)
    }

    /** Grey, black, white, or so dark that it was meant as black: no choice of colour. */
    fun neutral(c: Rgb): Boolean { val (_, s, l) = hsl(c); return l < 0.2 || s < 0.24 }

    fun luminance(c: Rgb): Double {
        fun v(i: Int): Double { val d = i / 255.0; return if (d <= 0.03928) d / 12.92 else ((d + 0.055) / 1.055).pow(2.4) }
        return 0.2126 * v(c.r) + 0.7152 * v(c.g) + 0.0722 * v(c.b)
    }

    /** How well [c] is read on black, from 1 to 21. */
    fun contrast(c: Rgb): Double = (luminance(c) + 0.05) / 0.05

    /** [c], lightened where it must be so that it stands out from black by [target]; its hue stays. */
    fun readable(c: Rgb, target: Double): Rgb {
        if (contrast(c) >= target) return c
        val (h, s, l) = hsl(c)
        var low = l; var high = 1.0
        repeat(20) { val mid = (low + high) / 2; if (contrast(fromHsl(h, s, mid, c.a)) >= target) high = mid else low = mid }
        return fromHsl(h, s, high, c.a)
    }

    fun css(c: Rgb): String = if (c.a >= 0.999) "#%02x%02x%02x".format(c.r, c.g, c.b) else "rgba(${c.r}, ${c.g}, ${c.b}, ${"%.2f".format(java.util.Locale.ROOT, c.a)})"
}
