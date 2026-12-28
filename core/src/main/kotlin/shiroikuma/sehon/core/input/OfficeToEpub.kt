// SPDX-License-Identifier: GPL-3.0-or-later
package shiroikuma.sehon.core.input

import java.io.File
import java.io.IOException
import java.util.zip.ZipFile
import shiroikuma.sehon.core.epub.EpubProblem
import shiroikuma.sehon.core.epub.EpubTrouble
import shiroikuma.sehon.core.input.office.DocToEpub
import shiroikuma.sehon.core.input.office.DocxToEpub
import shiroikuma.sehon.core.input.office.OdtToEpub
import shiroikuma.sehon.core.input.office.Office
import shiroikuma.sehon.core.input.office.RtfToEpub

/**
 * A document of an office program — Word's ".docx" and ".doc", OpenDocument's ".odt", ".rtf" —
 * as a plain EPUB, through the converters taken from 白い熊 読書. A file is taken for what it
 * is, not for what its name says: many a ".doc" is RTF, or a ".docx" under the older name.
 * A document locked with a password is refused; the app opens no lock.
 */
object OfficeToEpub {
    fun convert(kind: BookKind, source: File, target: File) {
        target.delete()
        Office.last()
        val head = ByteArray(8).also { h -> source.inputStream().use { it.read(h) } }
        val isRtf = RtfToEpub.isRtf(head)
        val isZip = head[0] == 'P'.code.toByte() && head[1] == 'K'.code.toByte()
        val locked = if (isZip) runCatching { ZipFile(source).use { zip -> zip.getEntry("META-INF/manifest.xml")?.let { e -> zip.getInputStream(e).use { String(it.readBytes(), Charsets.UTF_8) }.contains("encryption-data") } } }.getOrNull() == true
        else !isRtf && Office.locked(source.path)
        if (locked) throw EpubProblem(EpubTrouble.PASSWORD, "the document is locked with a password")
        val done = when {
            isRtf -> RtfToEpub.convert(source.path, target)
            isZip && (kind == BookKind.ODT || OdtToEpub.isOpenDocument(source.path)) -> OdtToEpub.convert(source.path, target)
            isZip -> DocxToEpub.convert(source.path, target)
            kind == BookKind.DOC || DocToEpub.isDoc(source.path) -> DocToEpub.convert(source.path, target)
            else -> false
        }
        if (!done || target.length() == 0L) {
            target.delete()
            throw IOException(Office.last() ?: "the document could not be read")
        }
    }
}
