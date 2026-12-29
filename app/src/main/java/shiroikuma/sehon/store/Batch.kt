package shiroikuma.sehon.store

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import shiroikuma.sehon.R
import shiroikuma.sehon.core.epub.EpubProblem
import shiroikuma.sehon.core.input.BookKind
import shiroikuma.sehon.core.meta.BookMeta
import shiroikuma.sehon.core.meta.FileName
import shiroikuma.sehon.core.meta.Prefill
import shiroikuma.sehon.core.xhtml.Capitals
import shiroikuma.sehon.diag.Diag
import shiroikuma.sehon.diag.DiagKind
import shiroikuma.sehon.sk.SkLanguage
import shiroikuma.sehon.work.Runs

/**
 * Several books at once: shared to the app together, or picked together. Each is read in as a
 * single book is — its own copy in the app's cache, what it and its name say as its metadata —
 * and stands in a list with the name it will get. One run then saves them all into one of the
 * two directories: a PDF or a DjVu with its metadata, every other kind converted. Nothing
 * that is there already is written over, and a book whose conversion does not keep every
 * letter is not saved.
 */
object Batch {
    enum class State {
        /** Waits for the run. */
        READY,
        /** The run is at this book. */
        WORKING,
        SAVED,
        /** A file of its name is there already; nothing was written. */
        EXISTS,
        /** Locked, or a kind the app does not take: [Item.reason] says which. */
        REFUSED,
        FAILED,
    }

    /** One book of the batch. [file] is the app's copy of it; [on] whether the run takes it; [saved] the name it was saved under. */
    data class Item(
        val id: Int, val name: String, val bytes: Long, val kind: BookKind?, val file: File?, val meta: BookMeta,
        val on: Boolean = true, val state: State = State.READY, val saved: String = "", val reason: String = "",
    )

    /** Why a book was not saved, in words the screen knows. */
    const val NO_KIND = "kind"
    const val NO_COPY = "copy"
    const val NO_TITLE = "title"
    const val TEXT_LOST = "text"
    const val STOPPED = "stopped"

    var items by mutableStateOf<List<Item>>(emptyList())
        private set

    /** The batch's screen is up. */
    var open by mutableStateOf(false)
        private set

    /** Books are being read in: how many are done, of how many. */
    var reading by mutableStateOf<Pair<Int, Int>?>(null)
        private set

    /** A run is under way: where it saves to. */
    var running by mutableStateOf<Place?>(null)
        private set

    /** A run has ended; the list shows how each book fared. */
    var done by mutableStateOf(false)
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private val lock = Any()

    private fun change(id: Int, block: (Item) -> Item) = synchronized(lock) { items = items.map { if (it.id == id) block(it) else it } }

    fun name(item: Item): String {
        val kind = item.kind ?: return item.name
        return FileName.of(item.meta, kind.output, Settings.value(SetText.NAME_PREFIX), Settings.languages, Settings.value(SetText.NAME_OTHERWISE), Settings.on(SetFlag.ARTICLE_LAST))
    }

    /** Takes the files at [uris] as a batch and opens its screen. */
    fun take(context: Context, uris: List<Uri>) {
        if (uris.isEmpty() || running != null || reading != null) return
        val app = context.applicationContext
        val table = Settings.languages
        val known = Library.vocabulary.tags.keys.toSet()
        val sentence = Settings.on(SetFlag.SENTENCE_CASE)
        val article = Settings.on(SetFlag.ARTICLE_LAST)
        synchronized(lock) { items = emptyList() }
        done = false
        open = true
        reading = 0 to uris.size
        job = scope.launch {
            val dir = File(app.cacheDir, "batch").apply { deleteRecursively(); mkdirs() }
            uris.forEachIndexed { n, uri ->
                if (!isActive) return@forEachIndexed
                var name = uri.lastPathSegment?.substringAfterLast('/').orEmpty()
                var bytes = -1L
                runCatching {
                    app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                        if (c.moveToFirst()) {
                            c.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 && !c.isNull(it) }?.let { name = c.getString(it) }
                            c.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 && !c.isNull(it) }?.let { bytes = c.getLong(it) }
                        }
                    }
                }
                val kind = BookKind.of(name, runCatching { app.contentResolver.getType(uri) }.getOrNull())
                val item = if (kind == null) Item(n, name, bytes, null, null, BookMeta(), on = false, state = State.REFUSED, reason = NO_KIND) else {
                    val copy = runCatching {
                        val target = File(dir, "$n." + (name.substringAfterLast('.', "").filter { it.isLetterOrDigit() }.take(8).ifEmpty { "bin" }))
                        app.contentResolver.openInputStream(uri)!!.use { input -> target.outputStream().use { input.copyTo(it, 1 shl 16) } }
                        target
                    }.getOrNull()?.let { Convert.unwrapped(app, it, kind) }
                    if (copy == null) Item(n, name, bytes, kind, null, BookMeta(), on = false, state = State.FAILED, reason = NO_COPY) else {
                        // A print replica is the PDF it wraps from here on.
                        val (file, kind) = copy
                        val capitals = if (sentence && kind == BookKind.EPUB) Capitals.ofEpub(file) else null
                        val meta = runCatching { Prefill.of(file, name, kind, table, known, sentence, article, capitals) }.getOrElse { BookMeta(title = BookKind.stem(name)) }
                        Item(n, name, file.length(), kind, file, meta)
                    }
                }
                synchronized(lock) { items = items + item }
                reading = (n + 1) to uris.size
            }
            Diag.note(app, DiagKind.CONVERSION, "batch taken: ${uris.size} files, ${items.count { it.kind != null }} books")
            reading = null
        }
    }

    fun toggle(id: Int) = change(id) { if (it.state == State.READY && it.file != null) it.copy(on = !it.on) else it }
    fun edit(id: Int, meta: BookMeta) = change(id) { it.copy(meta = meta) }

    /** Adds [tags] to every book that waits, and sets [language] for it where one is given. */
    fun forAll(tags: List<String>, language: String) = synchronized(lock) {
        items = items.map { i -> if (i.state != State.READY) i else i.copy(meta = i.meta.copy(tags = (i.meta.tags + tags).distinct(), language = language.ifEmpty { i.meta.language })) }
    }

    /** Saves every book that is switched on into [place], one after another. */
    fun run(context: Context, place: Place) {
        if (running != null || reading != null || LibraryIndex.progress != null) return
        val app = context.applicationContext
        val tree = place.tree(app) ?: return
        val todo = items.filter { it.on && it.state == State.READY && it.file != null && it.kind != null }
        if (todo.isEmpty()) return
        running = place
        Runs.begin(app, SkLanguage.words(app).getString(R.string.batch_notice), todo.size) { stop() }
        job = scope.launch {
            val find: ((String) -> Uri?)? = if (place == Place.LIBRARY && LibraryIndex.listedFor(tree)) LibraryIndex::uri else null
            var at = 0
            try { for (item in todo) {
                if (!isActive) { change(item.id) { it.copy(state = State.FAILED, reason = STOPPED) }; continue }
                val kind = item.kind!!
                val source = item.file!!
                val name = name(item)
                change(item.id) { it.copy(state = State.WORKING) }
                Runs.update(app, at, todo.size, name)
                var report = ""
                val outcome: Output.Outcome = try {
                    when {
                        FileName.title(item.meta).isBlank() -> Output.Outcome.Failed(NO_TITLE)
                        kind == BookKind.PDF -> Output.savePdf(app, source, item.meta, name, tree, replace = false, find = find)
                        kind == BookKind.DJVU -> Output.saveDjvu(app, source, item.meta, name, tree, replace = false, find = find)
                        else -> {
                            val (made, changes) = Convert.make(app, source, kind, item.meta, null)
                            report = changes.encode()
                            // What every conversion is checked for: no letter lost, no link broken that was whole.
                            if (!changes.textKept || changes.brokenAfter > changes.brokenBefore) { made.delete(); Output.Outcome.Failed(TEXT_LOST) }
                            else try { Output.saveEpub(app, name, tree, replace = false, find = find) { out -> made.copyTo(out, overwrite = true) } } finally { made.delete() }
                        }
                    }
                } catch (e: EpubProblem) { Output.Outcome.Locked(e.trouble)
                } catch (e: OutOfMemoryError) { Output.Outcome.Failed("memory")
                } catch (e: Exception) { Output.Outcome.Failed(e.message ?: e.javaClass.simpleName) }
                when (outcome) {
                    is Output.Outcome.Saved -> {
                        MadeBooks.add(MadeBook(outcome.name, FileName.title(item.meta), item.meta.authors.joinToString(" & "), kind.label, kind == BookKind.PDF, System.currentTimeMillis(), report, place.key, outcome.uri.toString()), gone = setOf(outcome.name))
                        if (place == Place.LIBRARY) LibraryIndex.saved(app, outcome.name, outcome.uri)
                        change(item.id) { it.copy(state = State.SAVED, saved = outcome.name) }
                    }
                    is Output.Outcome.Exists -> change(item.id) { it.copy(state = State.EXISTS, saved = outcome.name) }
                    is Output.Outcome.Locked -> change(item.id) { it.copy(state = State.REFUSED, reason = "locked:" + outcome.trouble.name) }
                    is Output.Outcome.Refused -> change(item.id) { it.copy(state = State.REFUSED, reason = "pdf:" + outcome.trouble.name) }
                    is Output.Outcome.Failed -> change(item.id) { it.copy(state = State.FAILED, reason = outcome.reason) }
                    else -> change(item.id) { it.copy(state = State.FAILED, reason = outcome.javaClass.simpleName) }
                }
                at++
            } } finally {
            Diag.note(app, DiagKind.CONVERSION, "batch run: ${todo.size} books into ${place.key}; saved ${items.count { it.state == State.SAVED }}, there already ${items.count { it.state == State.EXISTS }}, refused ${items.count { it.state == State.REFUSED }}, failed ${items.count { it.state == State.FAILED }}")
            Runs.end(app)
            running = null
            done = true
            }
        }
    }

    /** Stops the reading-in, or the run after the book it is at. */
    fun stop() { job?.cancel(); reading = null }

    /** Ends the batch: its copies are thrown away. The books that were saved stay where they are. */
    fun close(context: Context) {
        if (running != null) return
        job?.cancel()
        reading = null
        open = false
        done = false
        synchronized(lock) { items = emptyList() }
        val app = context.applicationContext
        scope.launch { File(app.cacheDir, "batch").deleteRecursively() }
    }
}
