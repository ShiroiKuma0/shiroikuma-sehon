package shiroikuma.sehon.core.library

import shiroikuma.sehon.core.epub.OpfMeta
import shiroikuma.sehon.core.input.BookKind
import shiroikuma.sehon.core.meta.BookMeta
import shiroikuma.sehon.core.pdf.PdfDocument
import shiroikuma.sehon.core.pdf.PdfMeta
import shiroikuma.sehon.core.pdf.PdfSource
import shiroikuma.sehon.core.pdf.PdfTrouble

/** Reads what a book of the library says of itself, without reading the book: a few places of the file are enough. */
object BookReader {
    class Reading(val meta: BookMeta?, val state: Inner, val restricted: Boolean = false)

    fun read(kind: BookKind?, source: PdfSource): Reading = when (kind) {
        BookKind.PDF -> pdf(source)
        BookKind.EPUB -> try { OpfMeta.read(source)?.let { Reading(it, Inner.READ) } ?: Reading(null, Inner.UNREADABLE) } catch (e: Exception) { Reading(null, Inner.UNREADABLE) }
        else -> Reading(null, Inner.OTHER)
    }

    private fun pdf(source: PdfSource): Reading = try {
        val document = PdfDocument(source)
        when (document.encryption()) {
            PdfTrouble.DRM -> Reading(null, Inner.DRM)
            null -> Reading(PdfMeta.of(document), Inner.READ, document.restricted)
            else -> Reading(null, Inner.PASSWORD)
        }
    } catch (e: Exception) {
        Reading(null, Inner.UNREADABLE)
    }
}
