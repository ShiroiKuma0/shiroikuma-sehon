package shiroikuma.sehon.core.input

import java.util.Locale

/**
 * The kinds of file the app takes. A PDF keeps its bytes and gets its metadata; every other kind
 * is converted to an EPUB. An AZW4 is a Kindle book that wraps a PDF ([KindleReplica]): the PDF
 * is taken out when the book is opened, and the book is a PDF from then on.
 */
enum class BookKind(val label: String, private val endings: List<String>, private val types: List<String>) {
    PDF("PDF", listOf(".pdf"), listOf("application/pdf")),
    DJVU("DjVu", listOf(".djvu", ".djv"), listOf("image/vnd.djvu", "image/x-djvu", "image/x.djvu", "image/djvu")),
    EPUB("EPUB", listOf(".epub"), listOf("application/epub+zip")),
    FB2_ZIP("FB2.ZIP", listOf(".fb2.zip", ".fbz"), listOf("application/x-zip-compressed-fb2")),
    FB2("FB2", listOf(".fb2"), listOf("application/x-fictionbook+xml", "application/x-fictionbook", "text/fb2+xml")),
    AZW3("AZW3", listOf(".azw3", ".azw", ".kf8"), listOf("application/vnd.amazon.mobi8-ebook", "application/vnd.amazon.ebook", "application/x-mobi8-ebook")),
    AZW4("AZW4", listOf(".azw4"), emptyList()),
    MOBI("MOBI", listOf(".mobi", ".prc"), listOf("application/x-mobipocket-ebook")),
    LIT("LIT", listOf(".lit"), listOf("application/x-ms-reader")),
    DOCX("DOCX", listOf(".docx"), listOf("application/vnd.openxmlformats-officedocument.wordprocessingml.document")),
    ODT("ODT", listOf(".odt"), listOf("application/vnd.oasis.opendocument.text")),
    RTF("RTF", listOf(".rtf"), listOf("application/rtf", "text/rtf")),
    DOC("DOC", listOf(".doc"), listOf("application/msword")),
    HTMLZ("HTMLZ", listOf(".htmlz"), emptyList()),
    HTML("HTML", listOf(".html", ".htm", ".xhtml"), listOf("text/html", "application/xhtml+xml")),
    TXT("TXT", listOf(".txt"), listOf("text/plain"));

    /** The extension of what the app saves for this kind. */
    val output: String get() = when (this) { PDF -> "pdf"; DJVU -> "djvu"; else -> "epub" }

    /** A book of pages, which stay as they are: its metadata alone is written. */
    val keeps: Boolean get() = this == PDF || this == DJVU

    companion object {
        /**
         * The kind of a file by its [name], and by its [type] where the name says nothing; null
         * for a file that is none of them. The name comes first: a file manager often hands an
         * ebook over as "application/octet-stream" or "application/zip".
         */
        fun of(name: String, type: String? = null): BookKind? {
            val lower = name.lowercase(Locale.ROOT)
            entries.firstOrNull { kind -> kind.endings.any { lower.endsWith(it) } }?.let { return it }
            val mime = type?.lowercase(Locale.ROOT)?.substringBefore(';')?.trim().orEmpty()
            return entries.firstOrNull { mime in it.types }
        }

        /** [name] without the ending that names its kind: what a title is first taken from. */
        fun stem(name: String): String {
            val lower = name.lowercase(Locale.ROOT)
            val ending = entries.flatMap { it.endings }.filter { lower.endsWith(it) }.maxByOrNull { it.length } ?: return name.substringBeforeLast('.', name)
            return name.dropLast(ending.length)
        }
    }
}
