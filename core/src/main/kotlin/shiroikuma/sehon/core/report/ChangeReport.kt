package shiroikuma.sehon.core.report

/**
 * What the conversion changed in a book, in numbers: shown before the book is saved, and kept
 * with the list of the books made.
 */
data class ChangeReport(
    /** Font families taken off the base text. */
    val fonts: Int = 0,
    /** "@font-face" rules that nothing names any more. */
    val fontFaces: Int = 0,
    /** Font files that went with them. */
    val fontFiles: Int = 0,
    /** Font sizes taken off the base text, or written as a share of it. */
    val sizes: Int = 0,
    val coloursRemoved: Int = 0,
    val coloursAdjusted: Int = 0,
    val backgrounds: Int = 0,
    val lineHeights: Int = 0,
    val justified: Int = 0,
    val important: Int = 0,
    /** Placement, floats on text, columns, flexible layout, fixed widths. */
    val layout: Int = 0,
    /** Margins, paddings and indents of the base text. */
    val spacing: Int = 0,
    /** Boxes that got a thin frame for the ground they lost. */
    val frames: Int = 0,
    /** Style attributes that were changed. */
    val inlineStyles: Int = 0,
    /** "font" elements and colour attributes of old HTML. */
    val oldMarkup: Int = 0,
    /** "div"s that are paragraphs and are treated as such. */
    val paragraphs: Int = 0,
    /** Empty elements written out with an end tag, so that an HTML reader does not take them for open ones. */
    val emptyTags: Int = 0,
    val filesBefore: Int = 0,
    val filesAfter: Int = 0,
    /** The largest text file, in bytes. */
    val largestBefore: Int = 0,
    val largestAfter: Int = 0,
    /** Files that are still over the limit: a single block that cannot be cut. */
    val oversize: Int = 0,
    val notes: Int = 0,
    val tocEntries: Int = 0,
    /** Entries of the contents that were put under another one. */
    val tocNested: Int = 0,
    /** Pictures that stood inside the text files and are files of their own now. */
    val dataImages: Int = 0,
    /** Dark pictures with a clear ground that got a white one. */
    val flattened: Int = 0,
    /** 0 none, 1 the book's own, 2 a new one. */
    val cover: Int = 0,
    /** The cover page was a drawing that wrapped the picture, and is a plain picture now. */
    val coverPage: Boolean = false,
    /** The letters of the book before and after: the text is never changed. */
    val textBefore: Long = 0,
    val textAfter: Long = 0,
    /** Links inside the book that lead nowhere, before and after. */
    val brokenBefore: Int = 0,
    val brokenAfter: Int = 0,
    val bytesBefore: Long = 0,
    val bytesAfter: Long = 0,
) {
    /** The text came through unchanged. */
    val textKept: Boolean get() = textBefore == textAfter

    fun encode(): String = listOf(
        fonts, fontFaces, fontFiles, sizes, coloursRemoved, coloursAdjusted, backgrounds, lineHeights, justified, important, layout, spacing, frames, inlineStyles, oldMarkup,
        paragraphs, emptyTags, filesBefore, filesAfter, largestBefore, largestAfter, oversize, notes, tocEntries, tocNested, dataImages, flattened, cover, if (coverPage) 1 else 0,
        textBefore, textAfter, brokenBefore, brokenAfter, bytesBefore, bytesAfter,
    ).joinToString(",", prefix = "r1:")

    companion object {
        /** The report [text] holds; null for what is none. */
        fun decode(text: String): ChangeReport? {
            if (!text.startsWith("r1:")) return null
            val f = text.removePrefix("r1:").split(',').map { it.toLongOrNull() ?: return null }
            if (f.size != 35) return null
            fun i(k: Int) = f[k].toInt()
            return ChangeReport(
                i(0), i(1), i(2), i(3), i(4), i(5), i(6), i(7), i(8), i(9), i(10), i(11), i(12), i(13), i(14), i(15), i(16), i(17), i(18), i(19), i(20), i(21), i(22), i(23), i(24),
                i(25), i(26), i(27), f[28] == 1L, f[29], f[30], i(31), i(32), f[33], f[34],
            )
        }
    }
}
