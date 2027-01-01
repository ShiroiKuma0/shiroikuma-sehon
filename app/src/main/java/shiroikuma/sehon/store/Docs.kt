package shiroikuma.sehon.store

import android.content.Context
import android.net.Uri
import android.os.CancellationSignal
import android.os.OperationCanceledException
import android.provider.DocumentsContract
import java.io.File
import java.io.IOException
import shiroikuma.sehon.sk.SkFiles

/**
 * The files of a directory books lie in, whichever form its address has ([SkFiles]): a real path, as the app's own file
 * dialog gives it, or a tree address of Android's picker. A file has an id in its directory — its path in the one form, the
 * document's id in the other — which ends in its name in both, wherever the system keeps its files by path.
 */
object Docs {
    /** What a listing says of a file. */
    class Item(val id: String, val name: String, val directory: Boolean, val size: Long, val modified: Long)

    /** The address of the file with the [id] in the directory [tree]. */
    fun uri(tree: Uri, id: String): Uri = if (SkFiles.isPath(tree)) Uri.fromFile(File(id)) else DocumentsContract.buildDocumentUriUsingTree(tree, id)

    /** The id of the file at [at]. */
    fun id(at: Uri): String = if (SkFiles.isPath(at)) at.path!! else DocumentsContract.getDocumentId(at)

    /**
     * What lies in the directory [tree] itself. [each] is told of every entry as it is read: how many there were, of how
     * many. Throws where the directory cannot be listed, and where [signal] calls it off.
     */
    fun list(context: Context, tree: Uri, signal: CancellationSignal? = null, each: (Int, Int, String) -> Unit = { _, _, _ -> }): List<Item> {
        if (SkFiles.isPath(tree)) {
            val files = File(tree.path!!).listFiles() ?: throw IOException("the directory cannot be listed")
            return files.mapIndexed { i, f ->
                signal?.throwIfCanceled()
                each(i + 1, files.size, f.name)
                val directory = f.isDirectory
                Item(f.path, f.name, directory, if (directory) -1 else f.length(), f.lastModified())
            }
        }
        val out = ArrayList<Item>()
        // The system hands its list out whole: until it does, nothing is known of how far it is.
        context.contentResolver.query(
            DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree)),
            arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_SIZE, DocumentsContract.Document.COLUMN_LAST_MODIFIED), null, null, null, signal,
        )?.use { c ->
            var at = 0
            while (c.moveToNext()) {
                if (signal?.isCanceled == true) throw OperationCanceledException()
                at++
                val name = c.getString(1) ?: continue
                each(at, c.count, name)
                out.add(Item(c.getString(0), name, c.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR, if (c.isNull(3)) -1 else c.getLong(3), if (c.isNull(4)) 0 else c.getLong(4)))
            }
        } ?: throw IOException("the directory cannot be listed")
        return out
    }

    /** Makes an empty file called [name] in the directory [tree]. */
    fun create(context: Context, tree: Uri, name: String): Uri = SkFiles.create(context, SkFiles.root(tree), "application/octet-stream", name)

    /** Gives [file] the name [name]; one that is taken gets a number, as the system does it: nothing is written over. Null where it did not go. */
    fun rename(context: Context, file: Uri, name: String): Uri? = if (SkFiles.isPath(file)) SkFiles.rename(context, file, name) else DocumentsContract.renameDocument(context.contentResolver, file, name)

    /** Deletes [file]; false where it is still there. */
    fun delete(context: Context, file: Uri): Boolean =
        if (SkFiles.isPath(file)) File(file.path!!).delete() else runCatching { DocumentsContract.deleteDocument(context.contentResolver, file) }.getOrDefault(false)

    /** Whether there is a file at [at]. Where that cannot be told, there is: a file is never reported gone on a guess. */
    fun exists(context: Context, at: Uri): Boolean = try {
        if (SkFiles.isPath(at)) File(at.path!!).exists()
        else context.contentResolver.query(at, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID), null, null, null)?.use { it.moveToFirst() } ?: true
    } catch (e: Exception) {
        // The system says a file is missing with this exception, on its own or inside another.
        !(e is java.io.FileNotFoundException || e.cause is java.io.FileNotFoundException || e.message.orEmpty().contains("FileNotFoundException"))
    }

    /** The size and the time of change of the file at [at]; -1 and 0 for what is not known. */
    fun facts(context: Context, at: Uri): Pair<Long, Long> = if (SkFiles.isPath(at)) File(at.path!!).let { if (it.isFile) it.length() to it.lastModified() else -1L to 0L } else
        context.contentResolver.query(at, arrayOf(DocumentsContract.Document.COLUMN_SIZE, DocumentsContract.Document.COLUMN_LAST_MODIFIED), null, null, null)
            ?.use { c -> if (c.moveToFirst()) (if (c.isNull(0)) -1L else c.getLong(0)) to (if (c.isNull(1)) 0L else c.getLong(1)) else null } ?: (-1L to 0L)

    /** The name of the file at [at]; null where there is none. */
    fun name(context: Context, at: Uri): String? = if (SkFiles.isPath(at)) File(at.path!!).takeIf { it.isFile }?.name else SkFiles.name(context, at)

    /** Whether the directory [inner] is the directory [outer], or lies in it — also where one is a path and the other a tree address. */
    fun inside(inner: Uri, outer: Uri): Boolean {
        val a = SkFiles.directory(inner); val b = SkFiles.directory(outer)
        if (a != null && b != null) return inside(a.path, b.path)
        // Two places of one provider that keeps no paths: told by the ids. A path and such a place have nothing in common.
        if (a != null || b != null) return false
        return runCatching {
            val x = DocumentsContract.getTreeDocumentId(inner); val y = DocumentsContract.getTreeDocumentId(outer)
            inner.authority == outer.authority && (x == y || x.startsWith(y.trimEnd('/') + "/") || (y.endsWith(":") && x.startsWith(y)))
        }.getOrDefault(true)
    }

    /** The phone's storage does not tell capital from small letters in a path. */
    internal fun inside(inner: String, outer: String): Boolean = (inner.trimEnd('/') + "/").startsWith(outer.trimEnd('/') + "/", ignoreCase = true)
}
