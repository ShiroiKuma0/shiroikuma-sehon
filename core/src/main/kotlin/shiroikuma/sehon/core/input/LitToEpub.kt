// SPDX-License-Identifier: GPL-3.0-or-later
package shiroikuma.sehon.core.input

import java.io.File
import shiroikuma.sehon.core.epub.EpubProblem
import shiroikuma.sehon.core.epub.EpubTrouble
import shiroikuma.sehon.core.input.lit.LitEpub
import shiroikuma.sehon.core.input.lit.LitFile
import shiroikuma.sehon.core.meta.BookMeta
import shiroikuma.sehon.core.meta.LanguageCodes
import shiroikuma.sehon.core.meta.Markup

/**
 * A Microsoft Reader book (".lit") as a plain EPUB, which the normaliser then works on like any
 * other. The reader of the container, its LZX and its binary HTML are 白い熊 読書's
 * (`input/lit`, after Calibre).
 *
 * A book that Reader locked to its owner's activation ("owner exclusive", level 5) is refused:
 * nothing is circumvented. A book that is only sealed, or sealed and inscribed with a name
 * (levels 1 and 3), carries what opens it in itself and reads in every program, as Calibre has
 * it; it is converted.
 */
object LitToEpub {
    fun convert(source: File, target: File) {
        target.delete()
        try {
            LitEpub.convert(source, target)
        } catch (e: LitFile.DrmException) {
            throw EpubProblem(EpubTrouble.DRM_LIT, "the book is locked to its owner")
        }
        if (!target.isFile || target.length() == 0L) throw java.io.IOException("the book gave nothing")
    }

    /** What the book says of itself; null where it cannot be read. */
    fun meta(source: File): BookMeta? = runCatching {
        val m = LitEpub.meta(source, false)
        val year = Markup.year(m.date.orEmpty())
        BookMeta(
            title = m.title.orEmpty().trim(), authors = m.authors.map { it.trim() }.filter { it.isNotEmpty() },
            tags = m.subject.orEmpty().split(',', ';').map { it.trim() }.filter { it.isNotEmpty() },
            language = LanguageCodes.iso3(m.language.orEmpty()), year = year, date = year?.toString().orEmpty(),
            publisher = m.publisher.orEmpty().trim(), description = m.description.orEmpty().trim(),
        )
    }.getOrNull()
}
