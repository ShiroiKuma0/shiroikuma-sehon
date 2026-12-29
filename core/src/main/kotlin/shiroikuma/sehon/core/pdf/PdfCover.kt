package shiroikuma.sehon.core.pdf

import java.util.Locale

/**
 * A picture for the front of a PDF, whose cover is its first page: a JPEG, which goes into the
 * file as it is. With [replace] it takes the place of the first page; otherwise it becomes a page
 * of its own before it, and every page of the book stands one further back.
 */
class PdfCover(val jpeg: ByteArray, val replace: Boolean) {
    /** What a JPEG says of itself: its size in dots, and how many colours a dot has. */
    class Shape(val width: Int, val height: Int, val components: Int)

    companion object {
        /** The label of the page a cover put in front becomes, where the book labels its pages. */
        const val LABEL = "Cover"

        /** The shape of [jpeg]; null for what is no JPEG a PDF takes as it is (eight bits, grey or three colours). */
        fun shape(jpeg: ByteArray): Shape? {
            fun at(i: Int) = jpeg[i].toInt() and 0xFF
            if (jpeg.size < 4 || at(0) != 0xFF || at(1) != 0xD8) return null
            var p = 2
            while (p + 4 <= jpeg.size) {
                if (at(p) != 0xFF) return null
                val marker = at(p + 1)
                if (marker == 0xFF) { p++; continue }
                if (marker == 0xD8 || marker == 0x01 || marker in 0xD0..0xD7) { p += 2; continue }
                val length = (at(p + 2) shl 8) or at(p + 3)
                // A frame header: every SOF but the tables that share its range of numbers.
                if (marker in 0xC0..0xCF && marker != 0xC4 && marker != 0xC8 && marker != 0xCC) {
                    if (p + 10 > jpeg.size || at(p + 4) != 8) return null
                    val height = (at(p + 5) shl 8) or at(p + 6)
                    val width = (at(p + 7) shl 8) or at(p + 8)
                    val components = at(p + 9)
                    return if (width > 0 && height > 0 && (components == 1 || components == 3)) Shape(width, height, components) else null
                }
                if (marker == 0xDA || length < 2) return null
                p += 2 + length
            }
            return null
        }
    }
}

/** The first page of a document, as the tree of pages leads to it. */
internal class FirstPage(
    /** The node the catalog names: the root of the tree. */
    val root: PdfRef, val rootDict: PdfDict,
    /** The first page itself, and the node that lists it. */
    val page: PdfRef, val pageDict: PdfDict, val parent: PdfRef,
    /** How wide and high the page shows, in points, turned as the page is turned; null where the file does not say. */
    val width: Double?, val height: Double?,
)

internal object PdfPages {
    private fun PdfDocument.number(value: PdfValue?): Double? = (resolve(value) as? PdfNumber)?.text?.toDoubleOrNull()

    private fun PdfDocument.box(value: PdfValue?): DoubleArray? {
        val items = (resolve(value) as? PdfArray)?.items ?: return null
        if (items.size != 4) return null
        return DoubleArray(4) { number(items[it]) ?: return null }
    }

    /** Follows the first child from the catalog's tree of pages down to a page. Throws [PdfProblem] where the tree cannot be followed. */
    fun first(document: PdfDocument): FirstPage {
        fun lost(why: String): Nothing = throw PdfProblem(PdfTrouble.DAMAGED, "the pages cannot be followed: $why")
        val root = document.catalog().second["Pages"] as? PdfRef ?: lost("the catalog names no tree")
        val rootDict = document.load(root.number)?.dict ?: lost("the tree is missing")
        var ref = root
        var dict = rootDict
        var parent = root
        var media: DoubleArray? = null
        var crop: DoubleArray? = null
        var rotate = 0.0
        val seen = HashSet<Int>()
        while (true) {
            if (!seen.add(ref.number) || seen.size > 64) lost("it turns back on itself")
            document.box(dict["MediaBox"])?.let { media = it }
            document.box(dict["CropBox"])?.let { crop = it }
            document.number(dict["Rotate"])?.let { rotate = it }
            val kids = (document.resolve(dict["Kids"]) as? PdfArray)?.items
            val type = (document.resolve(dict["Type"]) as? PdfName)?.name
            if (kids == null || type == "Page") break
            val next = kids.firstOrNull() as? PdfRef ?: lost("a node lists no page")
            parent = ref
            ref = next
            dict = document.load(next.number)?.dict ?: lost("a page is missing")
        }
        if (ref == root) lost("the tree is a page itself")
        val box = crop ?: media
        var width = box?.let { kotlin.math.abs(it[2] - it[0]) }?.takeIf { it >= 1 }
        var height = box?.let { kotlin.math.abs(it[3] - it[1]) }?.takeIf { it >= 1 }
        if (((rotate / 90).toInt() % 2) != 0) width = height.also { height = width }
        return FirstPage(root, rootDict, ref, dict, parent, width, height)
    }

    /** How many pages the tree says it has; null where it does not say. */
    fun count(document: PdfDocument, root: PdfDict): Int? = document.number(root["Count"])?.toInt()

    /**
     * The labels of the pages, as pairs of a page's index and its label, in the order of the
     * tree; null where the catalog has none, or the tree of them cannot be read whole.
     */
    fun labels(document: PdfDocument, catalog: PdfDict): List<Pair<Int, PdfValue>>? {
        val top = document.resolve(catalog["PageLabels"]) as? PdfDict ?: return null
        val out = ArrayList<Pair<Int, PdfValue>>()
        var nodes = 0
        fun walk(node: PdfDict, depth: Int): Boolean {
            if (depth > 16 || ++nodes > 4096) return false
            (document.resolve(node["Nums"]) as? PdfArray)?.items?.let { nums ->
                if (nums.size % 2 != 0) return false
                for (i in nums.indices step 2) out.add((document.number(nums[i])?.toInt() ?: return false) to nums[i + 1])
            }
            (document.resolve(node["Kids"]) as? PdfArray)?.items?.forEach { kid -> if (!walk(document.resolve(kid) as? PdfDict ?: return false, depth + 1)) return false }
            return true
        }
        return if (walk(top, 0) && out.isNotEmpty()) out.sortedBy { it.first } else null
    }

    /** A number as a PDF writes it: no exponent, no more than two places. */
    fun plain(value: Double): String = String.format(Locale.ROOT, "%.2f", value).trimEnd('0').trimEnd('.')
}
