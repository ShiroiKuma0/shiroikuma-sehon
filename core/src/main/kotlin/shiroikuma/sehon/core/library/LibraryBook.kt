package shiroikuma.sehon.core.library

import shiroikuma.sehon.core.input.BookKind
import shiroikuma.sehon.core.meta.BookMeta
import shiroikuma.sehon.core.meta.NameParser

/** How far a book of the library has been read. */
enum class Inner {
    /** Not opened yet: only its name is known. */
    UNREAD,
    /** Opened, and what it says of itself is known. */
    READ,
    /** Opened, but it cannot be read: damaged, or built in a way the app does not know. */
    UNREADABLE,
    /** A PDF that needs a password. */
    PASSWORD,
    /** A PDF locked by a rights handler. */
    DRM,
    /** A kind of file whose inside the index does not read. */
    OTHER,
}

/**
 * A book of the library as the index keeps it: the file, what its name says ([named]; null for a
 * name that has nothing of the library's form), and the metadata the file carries ([inner]) once
 * it has been read. [restricted] marks a PDF that carries restrictions of its maker. Of an EPUB
 * the index also keeps the size of its largest page ([largest], in bytes; -1 where an earlier
 * build read the book and did not look) and whether this app made it ([made]).
 */
data class LibraryBook(
    val name: String,
    val size: Long,
    val modified: Long,
    val named: BookMeta?,
    val inner: BookMeta? = null,
    val state: Inner = Inner.UNREAD,
    val restricted: Boolean = false,
    val largest: Long = -1,
    val made: Boolean = false,
) {
    val kind: BookKind? get() = BookKind.of(name)

    /** Whether the name is in the library's form to the letter; a name read only in part is not. */
    val exact: Boolean = named != null && NameParser.exact(name)

    /** The line the index stores for this book. What the name says is not stored: it is read from the name again. */
    fun encode(): String = listOf(
        name, size.toString(), modified.toString(), state.name, if (restricted) "1" else "0",
        inner?.title.orEmpty(), inner?.subtitle.orEmpty(), inner?.authors.orEmpty().joinToString(LIST), inner?.tags.orEmpty().joinToString(LIST),
        inner?.language.orEmpty(), inner?.year?.toString().orEmpty(), inner?.date.orEmpty(),
        largest.toString(), if (made) "1" else "0",
    ).joinToString("\t") { escape(it) }

    companion object {
        private const val LIST = "\u001F"

        /** [meta] with what the index keeps of it: the fields a name has too. The rest is read from the file when it is needed. */
        fun kept(meta: BookMeta?): BookMeta? = meta?.let { BookMeta(title = it.title, subtitle = it.subtitle, authors = it.authors, tags = it.tags, language = it.language, year = it.year, date = it.date) }

        /** A book of which only the file is known. */
        fun of(name: String, size: Long, modified: Long, table: Map<String, String>): LibraryBook = LibraryBook(name, size, modified, NameParser.template(name, table))

        /** The book of a stored [line]; null for a line that is none. */
        fun decode(line: String, table: Map<String, String>): LibraryBook? {
            val f = line.split('\t').map(::unescape)
            // A line of another shape is none: the book is listed and read again. Twelve fields are an earlier build's line, which knew no size of a page.
            if ((f.size != 12 && f.size != 14) || f[0].isEmpty()) return null
            val state = Inner.entries.firstOrNull { it.name == f[3] } ?: return null
            fun list(text: String) = text.split(LIST).filter { it.isNotEmpty() }
            val inner = if (state == Inner.READ) BookMeta(title = f[5], subtitle = f[6], authors = list(f[7]), tags = list(f[8]), language = f[9], year = f[10].toIntOrNull(), date = f[11]) else null
            return LibraryBook(f[0], f[1].toLongOrNull() ?: return null, f[2].toLongOrNull() ?: return null, NameParser.template(f[0], table), inner, state, f[4] == "1", f.getOrNull(12)?.toLongOrNull() ?: -1, f.getOrNull(13) == "1")
        }

        private fun escape(text: String): String = text.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n").replace("\r", "")

        private fun unescape(text: String): String {
            if ('\\' !in text) return text
            val out = StringBuilder(text.length)
            var i = 0
            while (i < text.length) {
                val c = text[i]
                if (c == '\\' && i + 1 < text.length) { out.append(when (text[i + 1]) { 't' -> '\t'; 'n' -> '\n'; else -> text[i + 1] }); i += 2 } else { out.append(c); i++ }
            }
            return out.toString()
        }
    }
}
