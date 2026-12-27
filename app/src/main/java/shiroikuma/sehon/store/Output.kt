package shiroikuma.sehon.store

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import java.io.File
import java.time.ZonedDateTime
import shiroikuma.sehon.core.meta.BookMeta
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
 * book is written under a temporary name that no reader takes for a book, and gets its own name
 * only when it is complete. The source is only ever read.
 */
object Output {
    /** What a temporary name ends in. */
    private const val PART = ".sehon-part"

    /** How a save ended. */
    sealed interface Outcome {
        /** The book lies in the directory as [name], at [uri]. */
        class Saved(val name: String, val uri: Uri) : Outcome
        /** A file called [name] is there already; nothing was written. */
        class Exists(val name: String) : Outcome
        /** The PDF is one the app does not write to. */
        class Refused(val trouble: PdfTrouble) : Outcome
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
     * With [replace], a file of that name is deleted once the new one is complete; so is [remove],
     * the file the book was opened from for editing, where it is to give way to the new one.
     */
    fun savePdf(context: Context, source: File, meta: BookMeta, name: String, tree: Uri, replace: Boolean, remove: Uri? = null): Outcome {
        fun note(line: String) = Diag.note(context, DiagKind.PDF, line)
        val resolver = context.contentResolver
        val old = entries(context, tree).filter { it.name == name }
        if (old.isNotEmpty() && !replace) return Outcome.Exists(name)
        val update = try {
            PdfFile(source).use { PdfWriter.update(it, meta, ZonedDateTime.now()) }
        } catch (e: PdfProblem) {
            note("refused ${e.trouble.name.lowercase()}: ${e.message}")
            return Outcome.Refused(e.trouble)
        } catch (e: Exception) {
            note("failed reading: ${e.javaClass.simpleName} ${e.message}")
            return Outcome.Failed(e.message ?: e.javaClass.simpleName)
        }
        update.notes.forEach(::note)
        var part: Uri? = null
        return try {
            val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            part = DocumentsContract.createDocument(resolver, parent, "application/octet-stream", "sehon-" + System.currentTimeMillis() + PART) ?: throw java.io.IOException("the directory takes no new file")
            resolver.openOutputStream(part, "w")!!.use { out ->
                source.inputStream().use { it.copyTo(out, 1 shl 16) }
                out.write(update.tail)
                out.flush()
            }
            val written = size(context, part)
            if (written >= 0 && written != source.length() + update.tail.size) throw java.io.IOException("$written bytes arrived of ${source.length() + update.tail.size}")
            // The book is complete: what it replaces goes, and it gets its name.
            old.forEach { runCatching { DocumentsContract.deleteDocument(resolver, it.uri) } }
            if (remove != null && old.none { it.uri == remove }) runCatching { DocumentsContract.deleteDocument(resolver, remove) }
            val named = DocumentsContract.renameDocument(resolver, part, name) ?: part
            val final = name(context, named) ?: name
            part = null
            note("saved bytes=${source.length() + update.tail.size} replaced=${old.size} removed=${remove != null} renamed=${final == name}")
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
