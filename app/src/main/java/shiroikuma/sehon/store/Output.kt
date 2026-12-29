package shiroikuma.sehon.store

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import java.io.File
import java.time.ZonedDateTime
import shiroikuma.sehon.core.epub.EpubProblem
import shiroikuma.sehon.core.epub.EpubTrouble
import shiroikuma.sehon.core.meta.BookMeta
import shiroikuma.sehon.core.pdf.PdfAppend
import shiroikuma.sehon.core.pdf.PdfAppendFailed
import shiroikuma.sehon.core.pdf.PdfFile
import shiroikuma.sehon.core.pdf.PdfProblem
import shiroikuma.sehon.core.pdf.PdfTrouble
import shiroikuma.sehon.core.pdf.PdfWriter
import shiroikuma.sehon.diag.Diag
import shiroikuma.sehon.diag.DiagKind

/** A directory books are saved into. */
enum class Place(val key: String, val setting: SetText) {
    /** Any directory of 白い熊's choice. */
    EXPORT("export", SetText.EXPORT_DIR),
    /** The directory the reader reads its books from. */
    LIBRARY("library", SetText.LIBRARY_DIR);

    /** The directory itself, where it is set and this install may write there. */
    fun tree(context: Context): Uri? = Settings.directory(context, setting)

    companion object {
        fun of(key: String): Place? = entries.firstOrNull { it.key == key }
    }
}

/**
 * The directories books are saved into: what lies in one, and the saving of a book into it. A
 * book is written under a temporary name that no reader takes for a book — it begins with a dot,
 * which every scan of 白い熊 書籍閲覧 passes over — and gets its own name only when it is complete.
 * A book that is there already under that name is never deleted to make room: the new bytes are
 * written into the file where it lies, so that its name is never gone from the directory — a
 * reader that found the name missing would take the book for deleted, with all it kept for it.
 */
object Output {
    /** What a temporary name ends in. */
    internal const val PART = ".sehon-part"

    /** How a save ended. */
    sealed interface Outcome {
        /** The book lies in the directory as [name], at [uri]. */
        class Saved(val name: String, val uri: Uri) : Outcome
        /** The book lies in the directory as [name], with its new metadata, but the reader did not give it its new name; [reason] is the reader's word. */
        class Unrenamed(val name: String, val uri: Uri, val reason: String) : Outcome
        /** A file called [name] is there already; nothing was written. */
        class Exists(val name: String) : Outcome
        /** Writing into the file [name] failed halfway; the complete book lies beside it as [part]. */
        class Half(val name: String, val part: String) : Outcome
        /** The PDF is one the app does not write to. */
        class Refused(val trouble: PdfTrouble) : Outcome
        /** The EPUB is locked, or is none: the app does not convert it. */
        class Locked(val trouble: EpubTrouble) : Outcome
        /** Writing failed; [reason] is what the system said. */
        class Failed(val reason: String) : Outcome
    }

    /** A file of a directory: its name, and its address. */
    class Entry(val name: String, val uri: Uri)

    /** The files that lie in the directory [tree] itself; empty where it cannot be read. */
    fun entries(context: Context, tree: Uri): List<Entry> = runCatching {
        val parent = DocumentsContract.getTreeDocumentId(tree)
        val out = ArrayList<Entry>()
        context.contentResolver.query(
            DocumentsContract.buildChildDocumentsUriUsingTree(tree, parent),
            arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE), null, null, null,
        )?.use { c ->
            while (c.moveToNext()) {
                if (c.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR) continue
                out.add(Entry(c.getString(1) ?: continue, DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0))))
            }
        }
        out
    }.getOrDefault(emptyList())

    /**
     * Saves the PDF in [source] with [meta] written into it as [name] in the directory [tree].
     * The pages are not touched: the file is copied as it is, and the new metadata is appended.
     * With [replace], a file of that name takes the new bytes where it lies, once the book is
     * complete beside it. [remove] is the file the book was opened from for editing, where it is
     * to give way to the new one: it is deleted once the new one is there. [find]: see [existing].
     * With [cover], a picture becomes the first page: the one thing that changes what the pages are.
     */
    fun savePdf(context: Context, source: File, meta: BookMeta, name: String, tree: Uri, replace: Boolean, remove: Uri? = null, tagsOnly: Boolean = false, find: ((String) -> Uri?)? = null, cover: shiroikuma.sehon.core.pdf.PdfCover? = null): Outcome {
        fun note(line: String) = Diag.note(context, DiagKind.PDF, line)
        if (!replace && existing(context, tree, name, find) != null) return Outcome.Exists(name)
        val update = try {
            PdfFile(source).use { PdfWriter.update(it, meta, ZonedDateTime.now(), tagsOnly, cover) }
        } catch (e: PdfProblem) {
            note("refused ${e.trouble.name.lowercase()}: ${e.message}")
            return Outcome.Refused(e.trouble)
        } catch (e: Exception) {
            note("failed reading: ${e.javaClass.simpleName} ${e.message}")
            return Outcome.Failed(e.message ?: e.javaClass.simpleName)
        }
        update.notes.forEach(::note)
        return put(context, DiagKind.PDF, name, tree, replace, remove, source.length() + update.tail.size, find) { out ->
            source.inputStream().use { it.copyTo(out, 1 shl 16) }
            out.write(update.tail)
        }
    }

    /**
     * Saves the DjVu document in [source] with [meta] as its metadata as [name] in the directory
     * [tree]. The pages are not touched: every part of the document is copied as it lies, and
     * the metadata goes into the part of shared annotations, where "djvused" keeps it. The
     * document is written whole into the app's cache and read again before it takes the place
     * of anything. [replace], [remove] and [find] as for a PDF; with [tagsOnly] the tags alone.
     */
    fun saveDjvu(context: Context, source: File, meta: BookMeta, name: String, tree: Uri, replace: Boolean, remove: Uri? = null, tagsOnly: Boolean = false, find: ((String) -> Uri?)? = null): Outcome {
        fun note(line: String) = Diag.note(context, DiagKind.PDF, line)
        if (!replace && existing(context, tree, name, find) != null) return Outcome.Exists(name)
        val book = File(File(context.cacheDir, "outgoing").apply { mkdirs() }, "save.djvu")
        try {
            book.delete()
            shiroikuma.sehon.core.djvu.DjvuDoc.write(source, book, meta, ZonedDateTime.now(), tagsOnly)
            val (pages, sound) = PdfFile(book).use { val d = shiroikuma.sehon.core.djvu.DjvuDoc(it); d.parts.count { p -> p.page } to d.sound() }
            val before = PdfFile(source).use { shiroikuma.sehon.core.djvu.DjvuDoc(it).parts.count { p -> p.page } }
            if (!sound || pages != before) throw java.io.IOException("the written document does not read back as the one that was opened")
        } catch (e: Exception) {
            note("failed making DjVu: ${e.javaClass.simpleName} ${e.message}")
            book.delete()
            return Outcome.Failed(e.message ?: e.javaClass.simpleName)
        }
        note("DjVu written: ${source.length()} → ${book.length()} bytes${if (tagsOnly) ", tags only" else ""}")
        return try { put(context, DiagKind.PDF, name, tree, replace, remove, book.length(), find) { out -> book.inputStream().use { it.copyTo(out, 1 shl 16) } } } finally { book.delete() }
    }

    /**
     * The file called [name] in the directory [tree], where there is one. [find] says where a
     * name lies when the caller knows — the file that was opened, or the kept list of the
     * library; without it the directory is listed, which takes seconds in one of thousands of
     * files.
     */
    private fun existing(context: Context, tree: Uri, name: String, find: ((String) -> Uri?)?): Entry? =
        if (find != null) find(name)?.let { Entry(name, it) } else entries(context, tree).firstOrNull { it.name == name }

    /** The reason of a [Outcome.Failed] where the tags alone were to be written and the file's block of metadata cannot be taken over. */
    const val BLOCK = "block"

    /** The reason of a [Outcome.Failed] where the file could not be opened for reading and writing at once: the caller then takes the long way. */
    const val NO_ACCESS = "the file does not open for reading and writing"

    /**
     * Adds metadata to the PDF at [address] where it lies, for a run over many books: the file
     * is read in place, and the update — a few kilobytes — is appended to it; nothing is
     * listed, copied or written anew. [meta] is handed what the file says now and gives what
     * is to be written; null from it means there is nothing to write, and null comes back.
     * With [tagsOnly] the tags alone are written.
     *
     * The file's length is noted first. Where the appending does not end as it should, or does
     * not read back, the file is cut back to that length: it is then to the byte what it was.
     */
    fun appendPdf(context: Context, name: String, address: Uri, tagsOnly: Boolean, meta: (BookMeta) -> BookMeta?): Outcome? {
        fun note(line: String) = Diag.note(context, DiagKind.PDF, line)
        val descriptor = runCatching { context.contentResolver.openFileDescriptor(address, "rw") }.getOrNull() ?: return Outcome.Failed(NO_ACCESS)
        return descriptor.use { pfd ->
            try {
                // Two channels of the one open file: neither owns it, and closing the descriptor ends both.
                val done = PdfAppend.run(java.io.FileInputStream(pfd.fileDescriptor).channel, java.io.FileOutputStream(pfd.fileDescriptor).channel, ZonedDateTime.now(), tagsOnly, meta) ?: return@use null
                done.notes.forEach(::note)
                note("appended bytes=${done.bytes} tagsOnly=$tagsOnly")
                Outcome.Saved(name, address)
            } catch (e: PdfProblem) {
                note("refused ${e.trouble.name.lowercase()}: ${e.message}")
                if (e.message == PdfWriter.BLOCK) Outcome.Failed(BLOCK) else Outcome.Refused(e.trouble)
            } catch (e: PdfAppendFailed) {
                note("failed appending: ${e.message}; set back=${e.whole}")
                Outcome.Failed(e.message.orEmpty() + if (e.whole) "" else " — the file could not be set back and may carry a part of the addition at its end")
            } catch (e: Exception) {
                note("failed reading: ${e.javaClass.simpleName} ${e.message}")
                Outcome.Failed(e.message ?: e.javaClass.simpleName)
            }
        }
    }

    /**
     * Saves an EPUB as [name] in the directory [tree]. [make] writes the complete book into the
     * file it is handed, in the app's own cache: the conversion's result, or the book as it was
     * with new metadata. [replace], [remove] and [find] as for a PDF.
     */
    fun saveEpub(context: Context, name: String, tree: Uri, replace: Boolean, remove: Uri? = null, find: ((String) -> Uri?)? = null, make: (File) -> Unit): Outcome {
        fun note(line: String) = Diag.note(context, DiagKind.CONVERSION, line)
        if (!replace && existing(context, tree, name, find) != null) return Outcome.Exists(name)
        val book = File(File(context.cacheDir, "outgoing").apply { mkdirs() }, "save.epub")
        try {
            book.delete()
            make(book)
        } catch (e: EpubProblem) {
            note("refused ${e.trouble.name.lowercase()}: ${e.message}")
            book.delete()
            return Outcome.Locked(e.trouble)
        } catch (e: Exception) {
            note("failed making: ${e.javaClass.simpleName} ${e.message}")
            book.delete()
            return Outcome.Failed(e.message ?: e.javaClass.simpleName)
        }
        return try { put(context, DiagKind.CONVERSION, name, tree, replace, remove, book.length(), find) { out -> book.inputStream().use { it.copyTo(out, 1 shl 16) } } } finally { book.delete() }
    }

    /**
     * Writes a complete book of [total] bytes, which [write] puts out, as [name] into the
     * directory [tree]: under a temporary name first, then under its own — or, where a file of
     * that name is there and [replace] is set, into that file where it lies.
     */
    private fun put(context: Context, kind: DiagKind, name: String, tree: Uri, replace: Boolean, remove: Uri?, total: Long, find: ((String) -> Uri?)?, write: (java.io.OutputStream) -> Unit): Outcome {
        fun note(line: String) = Diag.note(context, kind, line)
        val resolver = context.contentResolver
        val old = listOfNotNull(existing(context, tree, name, find))
        if (old.isNotEmpty() && !replace) return Outcome.Exists(name)
        var part: Uri? = null
        return try {
            val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            val partName = ".sehon-" + System.currentTimeMillis() + PART
            part = DocumentsContract.createDocument(resolver, parent, "application/octet-stream", partName) ?: throw java.io.IOException("the directory takes no new file")
            resolver.openOutputStream(part, "w")!!.use { out -> write(out); out.flush() }
            val written = size(context, part)
            if (written >= 0 && written != total) throw java.io.IOException("$written bytes arrived of $total")
            val existing = old.firstOrNull()
            if (existing != null) {
                // The book is complete beside the file it replaces: its bytes go into that file where it lies, and the name is never gone.
                fun inPlace() {
                    resolver.openOutputStream(existing.uri, "wt")!!.use { out -> write(out); out.flush() }
                    val arrived = size(context, existing.uri)
                    if (arrived >= 0 && arrived != total) throw java.io.IOException("$arrived bytes arrived of $total")
                }
                val put = runCatching { inPlace() }.recoverCatching { note("writing in place failed, once more: ${it.javaClass.simpleName} ${it.message}"); inPlace() }
                if (put.isFailure) {
                    // The file may be cut short; the complete book stays beside it, under its temporary name.
                    note("failed writing in place: ${put.exceptionOrNull()?.javaClass?.simpleName} ${put.exceptionOrNull()?.message}; the book is kept as its part")
                    part = null
                    return Outcome.Half(name, partName)
                }
                runCatching { DocumentsContract.deleteDocument(resolver, part) }
                part = null
                if (remove != null && remove != existing.uri) runCatching { DocumentsContract.deleteDocument(resolver, remove) }
                note("saved in place bytes=$total removed=${remove != null}")
                return Outcome.Saved(name, existing.uri)
            }
            // A new name in the directory: the book is complete, and gets its name.
            if (remove != null) runCatching { DocumentsContract.deleteDocument(resolver, remove) }
            val named = DocumentsContract.renameDocument(resolver, part, name) ?: part
            val final = name(context, named) ?: name
            part = null
            note("saved bytes=$total removed=${remove != null} renamed=${final == name}")
            Outcome.Saved(final, named)
        } catch (e: Exception) {
            note("failed writing: ${e.javaClass.simpleName} ${e.message}")
            part?.let { runCatching { DocumentsContract.deleteDocument(resolver, it) } }
            Outcome.Failed(e.message ?: e.javaClass.simpleName)
        }
    }

    /**
     * Where [book] lies now: at its own address while it is still there, else under its name in
     * the directory it was saved into — or, for a book of a build that had one directory, in
     * either. Null with the place for a book that is gone.
     */
    fun find(context: Context, book: MadeBook): Pair<Place, Uri>? {
        val places = Place.of(book.place)?.let(::listOf) ?: Place.entries
        if (book.uri.isNotEmpty()) runCatching { Uri.parse(book.uri) }.getOrNull()?.let { uri -> if (name(context, uri) != null) return places.first() to uri }
        places.forEach { place ->
            val tree = place.tree(context) ?: return@forEach
            entries(context, tree).firstOrNull { it.name == book.name }?.let { return place to it.uri }
        }
        return null
    }

    private fun size(context: Context, document: Uri): Long = runCatching {
        context.contentResolver.query(document, arrayOf(DocumentsContract.Document.COLUMN_SIZE), null, null, null)?.use { c -> if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else -1L } ?: -1L
    }.getOrDefault(-1L)

    private fun name(context: Context, document: Uri): String? = runCatching {
        context.contentResolver.query(document, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }.getOrNull()
}
