package shiroikuma.sehon.core.meta

/**
 * What the form holds about a book, whatever the file it came from. The same values go into the
 * book's own metadata and into its file name.
 */
data class BookMeta(
    val title: String = "",
    /** What follows the title: in the file name after ", ", with a capital first letter. */
    val subtitle: String = "",
    val authors: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    /** The language as an ISO 639-2 code of three letters ("ces", "eng"); empty while it is not known. */
    val language: String = "",
    /** The year the book was published; null while it is not known. */
    val year: Int? = null,
    /** The full date of publication, "yyyy-MM-dd", where one is known; the year alone otherwise. */
    val date: String = "",
    val publisher: String = "",
    val series: String = "",
    /** The book's place in its series, as it is written: "3", "2.5". */
    val seriesIndex: String = "",
    val isbn: String = "",
    val description: String = "",
)
