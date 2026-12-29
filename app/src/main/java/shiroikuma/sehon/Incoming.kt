package shiroikuma.sehon

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.IntentCompat
import java.io.File
import kotlin.concurrent.thread
import shiroikuma.sehon.core.input.BookKind
import shiroikuma.sehon.core.meta.BookMeta
import shiroikuma.sehon.core.meta.Prefill
import shiroikuma.sehon.core.xhtml.Capitals
import shiroikuma.sehon.diag.Diag
import shiroikuma.sehon.diag.DiagKind
import shiroikuma.sehon.store.Library
import shiroikuma.sehon.store.Place
import shiroikuma.sehon.store.SetFlag
import shiroikuma.sehon.store.Settings

/**
 * A file handed to the app: where it is, what it is called, how large it is, and what kind of
 * book it is — null for none the app takes. [file] is the app's own copy of it, which the form
 * and the conversion read; [meta] is what the file and its name say about the book. [origin] is
 * the directory a book the app made was opened from again, for editing; null for any other file.
 * [replica]: the file is a Kindle print replica, and [file] and [kind] are the PDF taken out of it.
 */
class Opened(val uri: Uri, val name: String, val bytes: Long, val type: String?, val kind: BookKind?, val file: File? = null, val meta: BookMeta = BookMeta(), val origin: Place? = null, val replica: Boolean = false)

/**
 * What was opened last — through the app's own picker, shared to it, or opened with it — and waits
 * for its form. The source is only ever read.
 */
object Incoming {
    var book by mutableStateOf<Opened?>(null)
        private set

    /** The name of a book that is being read in, until its form opens. */
    var reading by mutableStateOf<String?>(null)
        private set

    private val main = Handler(Looper.getMainLooper())
    private var turn = 0

    /** A file that is no book the app takes: the home screen says so once. */
    var refused by mutableStateOf<Opened?>(null)

    fun clear() { book = null; turn++; reading = null }

    /** Takes the file an intent brings — shared (SEND) or opened with the app (VIEW). True when there was one. */
    fun take(context: Context, intent: Intent?): Boolean {
        intent ?: return false
        // Several books shared at once are a batch; one alone goes to its form.
        if (intent.action == Intent.ACTION_SEND_MULTIPLE) {
            val all = IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
            if (all.isEmpty()) return false
            if (all.size == 1) take(context, all[0], null) else shiroikuma.sehon.store.Batch.take(context, all)
            return true
        }
        val uri = when (intent.action) {
            Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            Intent.ACTION_VIEW -> intent.data
            else -> null
        } ?: return false
        take(context, uri, intent.type)
        return true
    }

    /** Takes [uri]: reads its name and size, and tells its kind by the name first. [origin]: see [Opened.origin]. */
    fun take(context: Context, uri: Uri, type: String? = null, origin: Place? = null) {
        var name = uri.lastPathSegment?.substringAfterLast('/').orEmpty()
        var bytes = -1L
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    c.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 && !c.isNull(it) }?.let { name = c.getString(it) }
                    c.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 && !c.isNull(it) }?.let { bytes = c.getLong(it) }
                }
            }
        }
        val mime = type?.takeIf { it.isNotBlank() && it != "*/*" } ?: runCatching { context.contentResolver.getType(uri) }.getOrNull()
        val kind = BookKind.of(name, mime)
        Diag.note(context, if (kind?.keeps == true) DiagKind.PDF else DiagKind.CONVERSION, "opened kind=${kind?.label ?: "none"} type=$mime bytes=$bytes")
        if (kind == null) { refused = Opened(uri, name, bytes, mime, null); return }
        // The book is copied into the app's own cache and read there: what it says of itself fills the form.
        val app = context.applicationContext
        val mine = ++turn
        val named: BookKind = kind
        val table = Settings.languages
        val known = Library.vocabulary.tags.keys.toSet()
        val sentence = Settings.on(SetFlag.SENTENCE_CASE)
        val article = Settings.on(SetFlag.ARTICLE_LAST)
        reading = name
        thread(name = "sehon-open", isDaemon = true) {
            val copy = runCatching {
                val dir = File(app.cacheDir, "incoming").apply { deleteRecursively(); mkdirs() }
                val target = File(dir, "book." + (name.substringAfterLast('.', "").filter { it.isLetterOrDigit() }.take(8).ifEmpty { "bin" }))
                app.contentResolver.openInputStream(uri)!!.use { input -> target.outputStream().use { input.copyTo(it, 1 shl 16) } }
                target
            }.getOrNull()?.let { shiroikuma.sehon.store.Convert.unwrapped(app, it, named) }
            // A print replica is the PDF it wraps from here on. It is a new book wherever it is saved: the Kindle file is no file to write into or to rename.
            val file = copy?.first
            val kind = copy?.second ?: named
            val replica = kind != named
            // An EPUB's own text says which words of the title are names: only with it does a title lose capitals.
            val capitals = if (sentence && kind == BookKind.EPUB && file != null) Capitals.ofEpub(file) else null
            val meta = runCatching { Prefill.of(file, name, kind, table, known, sentence, article, capitals) }.getOrElse { BookMeta(title = BookKind.stem(name)) }
            main.post {
                if (mine != turn) return@post
                reading = null
                book = Opened(uri, name, file?.length() ?: bytes, mime, kind, file, meta, origin.takeUnless { replica }, replica)
            }
        }
    }
}
