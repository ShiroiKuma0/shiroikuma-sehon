package shiroikuma.sehon.core.drm

import shiroikuma.sehon.core.epub.EpubBook
import shiroikuma.sehon.core.epub.EpubTrouble

/**
 * Tells a book that is locked to a reader program or an account. Such a book is refused with the
 * reason; nothing is ever circumvented. Fonts that are only scrambled so that they cannot be
 * lifted out of the book are no lock: the book reads everywhere.
 */
object DrmDetector {
    /** The two ways of scrambling a font. */
    private val FONT_ONLY = setOf("http://www.idpf.org/2008/embedding", "http://ns.adobe.com/pdf/enc#RC")
    private val ALGORITHM = Regex("<(?:[A-Za-z]+:)?EncryptionMethod\\b[^>]*\\bAlgorithm\\s*=\\s*[\"']([^\"']+)[\"']")

    /** Why [book] cannot be worked on; null for a book that is free. */
    fun check(book: EpubBook): EpubTrouble? {
        val names = book.names
        if (names.any { it.equals("META-INF/license.lcpl", true) }) return EpubTrouble.DRM_LCP
        if (names.any { it.equals("META-INF/rights.xml", true) }) return EpubTrouble.DRM_ADOBE
        if (names.any { it.equals("META-INF/sinf.xml", true) }) return EpubTrouble.DRM_APPLE
        val encryption = book.text("META-INF/encryption.xml") ?: return null
        return if (ALGORITHM.findAll(encryption).any { it.groupValues[1] !in FONT_ONLY }) EpubTrouble.DRM_OTHER else null
    }
}
