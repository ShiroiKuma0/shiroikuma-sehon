// SPDX-License-Identifier: GPL-3.0-or-later
package shiroikuma.sehon.core.library

/**
 * What 白い熊 書籍閲覧 refuses when it is asked to rename a file, as far as the two names
 * alone show it (plan 4.5.10.2 and 4.5.10.3). The pages that propose renames say so before a
 * run and leave such a line off. The reader stays the judge: a line can still be switched on
 * by hand.
 *
 * The rule goes by the reader's build: up to 1.0.62+022 it read no DjVu and cut a name at
 * "#" and "?"; from [TAKES_MORE] on it takes both. Where its build is not known — it is not
 * installed, or cannot be asked — the older rule is assumed.
 */
object ReaderNames {
    enum class Doubt {
        /** No plain file name, or another ending than the old name's. */
        FORM,
        /** Longer than 255 bytes in UTF-8. */
        LONG,
        /** A kind of file the reader does not read, and so does not rename. */
        KIND,
        /** A "#" or a "?" in the new name: the reader cuts a name there when it looks for the ending. */
        SIGN,
    }

    /**
     * The version code of 白い熊 書籍閲覧 1.0.62+024: DjVu is a book, and "#" and "?" stand in a
     * name. (Its 1.0.62+023, code 660053, had that already but never left the PC.) From this
     * build on it also answers "not_a_book" for a kind it does not read, apart from "bad_name".
     */
    const val TAKES_MORE = 660054

    /** The endings the reader takes for books from [TAKES_MORE] on. */
    private val READ_LATER = setOf("djvu", "djv")

    /** The endings the reader takes for books. */
    private val READ = setOf(
        "epub", "pdf", "txt", "md", "markdown", "html", "htm", "xhtml", "mobi", "azw", "azw3", "prc", "fb2", "cbz", "cbr", "cb7", "cbt",
        "docx", "doc", "dot", "odt", "fodt", "pptx",
    )

    private fun ending(name: String): String = name.substringAfterLast('.', "").lowercase()

    private fun plain(name: String): Boolean =
        name.isNotBlank() && name == name.trim() && !name.startsWith(".") && name.none { it == '/' || it == '\\' || it == '\u0000' || it == '\n' || it == '\r' }

    /**
     * Why the reader would not rename [old] to [new]; null where nothing in the names speaks
     * against it. [reader] is the version code of the reader that is installed, null where it
     * is not known.
     */
    fun doubt(old: String, new: String, reader: Long? = null): Doubt? {
        val more = reader != null && reader >= TAKES_MORE
        return when {
            !plain(old) || !plain(new) || ending(old) != ending(new) -> Doubt.FORM
            old.toByteArray(Charsets.UTF_8).size > 255 || new.toByteArray(Charsets.UTF_8).size > 255 -> Doubt.LONG
            ending(new) !in READ && !(more && ending(new) in READ_LATER) && !new.lowercase().endsWith(".fb2.zip") -> Doubt.KIND
            !more && new.any { it == '#' || it == '?' } -> Doubt.SIGN
            else -> null
        }
    }
}
