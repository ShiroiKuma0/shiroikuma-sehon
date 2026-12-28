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
    /** [largest] is the size of an EPUB's largest page in bytes, -1 where it is not known; [made] whether the EPUB carries this app's sheet. */
    class Reading(val meta: BookMeta?, val state: Inner, val restricted: Boolean = false, val largest: Long = -1, val made: Boolean = false)

    private val PAGE = Regex("\\.x?html?$", RegexOption.IGNORE_CASE)

    /** The sheet the normaliser puts into every book it makes. */
    private const val SHEET = "shiroikuma-sehon.css"

    private fun epub(source: PdfSource): Reading {
        val zip = shiroikuma.sehon.core.epub.ZipReader(source)
        val meta = OpfMeta.read(zip) ?: return Reading(null, Inner.UNREADABLE)
        // The archive's list says how large each page is: no page is unpacked for it.
        val largest = zip.names.filter { PAGE.containsMatchIn(it) }.maxOfOrNull { zip.size(it) } ?: 0L
        return Reading(meta, Inner.READ, largest = largest, made = zip.names.any { it == SHEET || it.endsWith("/$SHEET") })
    }

    fun read(kind: BookKind?, source: PdfSource): Reading = when (kind) {
        BookKind.PDF -> pdf(source)
        BookKind.DJVU -> try { Reading(shiroikuma.sehon.core.djvu.DjvuDoc(source).meta(), Inner.READ) } catch (e: Exception) { Reading(null, Inner.UNREADABLE) }
        BookKind.EPUB -> try { epub(source) } catch (e: Exception) { Reading(null, Inner.UNREADABLE) }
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
