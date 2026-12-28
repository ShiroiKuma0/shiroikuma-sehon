package shiroikuma.sehon.store

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.nio.channels.FileChannel
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import shiroikuma.sehon.core.input.BookKind
import shiroikuma.sehon.core.library.BookReader
import shiroikuma.sehon.core.library.Finding
import shiroikuma.sehon.core.library.Inner
import shiroikuma.sehon.core.library.LibraryBook
import shiroikuma.sehon.core.library.LibraryCheck
import shiroikuma.sehon.core.meta.NameFix
import shiroikuma.sehon.core.meta.NameParser
import shiroikuma.sehon.core.meta.Vocabulary
import shiroikuma.sehon.core.pdf.PdfChannel
import shiroikuma.sehon.diag.Diag
import shiroikuma.sehon.diag.DiagKind

/**
 * The index of the library: every file of the Library directory, what its name says, and — once
 * "Read metadata" has run — the metadata the file carries. The directory is listed once, and
 * again only when 白い熊 asks for it: the list and the files' addresses are kept in the app's own
 * files and shown at once, and what the app itself saves or has renamed is entered as it
 * happens. A book is opened only by the reading, and only once: a file whose size and date have
 * not changed keeps what was read. Nothing here changes a file of the library: a book is set
 * right one by one, in the form.
 *
 * A file is renamed by 白い熊 書籍閲覧 alone: the reader knows a book by its file name, and only it
 * can carry the book's place, highlights and notes over to a new one. The app asks the reader
 * for each rename and changes nothing itself; without the reader's "OK" a name stays as it is.
 */
object LibraryIndex {
    private const val FILE = "library-index.tsv"

    /** The files' addresses: the directory in the first line, then a name and its document id in each. */
    private const val ADDRESSES = "library-addresses.tsv"

    /** A book as the list shows it: with what is worth a look in it, its text for the search, and the name it should have where its own has a slip. */
    class Row(val book: LibraryBook, val findings: Set<Finding>, val text: String, val proposal: String?)

    /** What a long run is doing. */
    enum class Run { LISTING, READING, RENAMING }

    /**
     * How the rename of one file ended. [reason] is null where the reader renamed it — the
     * reader's own word otherwise, or [SILENT] or [STOPPED]. [late]: renamed, the book's data
     * follows at the reader's next scan. [known]: whether the reader had kept anything for the
     * book; [moved] is what it carried over.
     */
    class Renamed(val old: String, val new: String, val reason: String?, val late: Boolean = false, val known: Boolean = true, val moved: List<String> = emptyList())

    /** The reader gave no answer: it is not installed, or its build knows no renaming. */
    const val SILENT = "silent"

    /** Not tried: the run was stopped before this file's turn. */
    const val STOPPED = "stopped"

    private const val READER = "content://shiroikuma.shosekietsuran.automation"


    /**
     * A run under way: what it does, how many books are done, of how many, the book it is at, and
     * when it started. While the system has not handed out its list of the directory, [total] is 0.
     */
    class Progress(val run: Run, val done: Int, val total: Int, val name: String = "", val started: Long = System.currentTimeMillis())

    /** How a reading ended. */
    class Result(val done: Int, val failed: Int, val stopped: Boolean)

    var rows by mutableStateOf<List<Row>>(emptyList())
        private set

    /** The tags and the authors of the library's names. */
    var vocabulary by mutableStateOf(Vocabulary.EMPTY)
        private set

    /** Whether the directory is being listed. */
    var listing by mutableStateOf(false)
        private set

    /** Whether the files' addresses are known — from a listing, or kept from an earlier one: only then can a book be opened. */
    var listed by mutableStateOf(false)
        private set

    /** Whether what was kept has been read in: before that, the tab does not know whether a listing is needed. */
    var loaded by mutableStateOf(false)
        private set

    /** When the directory was last listed; 0 where it never was. */
    var listedAt by mutableStateOf(0L)
        private set

    var progress by mutableStateOf<Progress?>(null)
        private set

    var result by mutableStateOf<Result?>(null)

    /** How the last run of renames ended, file by file; null once it has been shown. */
    var renamed by mutableStateOf<List<Renamed>?>(null)

    /** Whether the progress of a reading or of a run of renames is shown in a window of its own; "Hide" closes the window, not the run. A listing has no window: it shows as a line in the tab. */
    var window by mutableStateOf(false)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    @Volatile private var asking: android.os.CancellationSignal? = null
    private val lock = Any()
    private var books: List<LibraryBook> = emptyList()
    private val ids = ConcurrentHashMap<String, String>()
    @Volatile private var tree: Uri? = null

    /** Reads the stored index and the stored addresses, so that the list is there, and its books can be opened, without a listing. */
    fun init(context: Context) {
        val app = context.applicationContext
        scope.launch {
            val table = Settings.languages
            val stored = runCatching { File(app.filesDir, FILE).takeIf { it.isFile }?.readLines().orEmpty().mapNotNull { LibraryBook.decode(it, table) } }.getOrDefault(emptyList())
            synchronized(lock) { if (books.isEmpty()) books = stored }
            // The addresses hold for the directory they were listed in, and for no other.
            runCatching {
                val file = File(app.filesDir, ADDRESSES)
                val lines = file.takeIf { it.isFile }?.readLines().orEmpty()
                val root = Place.LIBRARY.tree(app)
                if (stored.isNotEmpty() && root != null && lines.firstOrNull() == root.toString() && !listed) {
                    lines.drop(1).forEach { line -> val at = line.indexOf('\t'); if (at > 0) ids[line.substring(0, at)] = line.substring(at + 1) }
                    tree = root
                    listedAt = file.lastModified()
                    listed = ids.isNotEmpty()
                }
            }
            publish()
            loaded = true
        }
    }

    /** What the tab does when it opens: the directory is listed only where no list of it is kept, or where another directory was chosen since. */
    fun open(context: Context) {
        val root = Place.LIBRARY.tree(context.applicationContext)
        if (root == null || !listed || root != tree) refresh(context)
    }

    /** Lists the Library directory and brings the index in line with it; nothing is opened. */
    fun refresh(context: Context) {
        val app = context.applicationContext
        val root = Place.LIBRARY.tree(app)
        if (root == null) { synchronized(lock) { books = emptyList() }; ids.clear(); tree = null; listed = false; scope.launch { publish() }; return }
        if (listing || progress != null) return
        listing = true
        val started = System.currentTimeMillis()
        progress = Progress(Run.LISTING, 0, 0, started = started)
        val signal = android.os.CancellationSignal()
        asking = signal
        job = scope.launch {
            try {
                val table = Settings.languages
                val found = ArrayList<LibraryBook>()
                val seen = HashMap<String, String>()
                // The system hands its list out whole: until it does, nothing is known of how far it is.
                app.contentResolver.query(
                    DocumentsContract.buildChildDocumentsUriUsingTree(root, DocumentsContract.getTreeDocumentId(root)),
                    arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE,
                        DocumentsContract.Document.COLUMN_SIZE, DocumentsContract.Document.COLUMN_LAST_MODIFIED), null, null, null, signal,
                )?.use { c ->
                    val total = c.count
                    val asked = System.currentTimeMillis() - started
                    var at = 0
                    while (c.moveToNext()) {
                        if (!isActive) throw android.os.OperationCanceledException()
                        at++
                        val name = c.getString(1) ?: continue
                        if (at % 25 == 0 || at == total) progress = Progress(Run.LISTING, at, total, name, started)
                        if (c.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR || name.startsWith(".") || name.endsWith(Output.PART)) continue
                        seen[name] = c.getString(0)
                        found.add(LibraryBook.of(name, if (c.isNull(3)) -1 else c.getLong(3), if (c.isNull(4)) 0 else c.getLong(4), table))
                    }
                    Diag.note(app, DiagKind.PDF, "library listing: $total entries, the system's list after $asked ms, read in ${System.currentTimeMillis() - started - asked} ms")
                } ?: throw IOException("the directory cannot be listed")
                val old = synchronized(lock) { books }.associateBy { it.name }
                // A file that is as it was keeps what was read from it.
                val next = found.map { f -> old[f.name]?.takeIf { it.size == f.size && it.modified == f.modified }?.copy(named = f.named) ?: f }.sortedBy { Vocabulary.fold(it.name) }
                ids.clear(); ids.putAll(seen); tree = root
                synchronized(lock) { books = next }
                listedAt = System.currentTimeMillis()
                save(app)
                publish()
                listed = true
            } catch (e: android.os.OperationCanceledException) {
                Diag.note(app, DiagKind.PDF, "library listing stopped after ${System.currentTimeMillis() - started} ms")
            } catch (e: Exception) {
                Diag.note(app, DiagKind.PDF, "library listing failed: ${e.javaClass.simpleName} ${e.message}")
            } finally {
                asking = null
                listing = false
                progress = null
            }
        }
    }

    /** The address of the book called [name]; null while the directory has not been listed, or for a book that is gone. */
    fun uri(name: String): Uri? {
        val root = tree ?: return null
        return ids[name]?.let { DocumentsContract.buildDocumentUriUsingTree(root, it) }
    }

    /** Reads the metadata of every book that has not been read — with [again], of every book. */
    fun read(context: Context, again: Boolean = false) {
        if (progress != null || !listed) return
        val app = context.applicationContext
        val todo = synchronized(lock) { books }.filter { again || it.state == Inner.UNREAD }.map { it.name }
        if (todo.isEmpty()) return
        val started = System.currentTimeMillis()
        progress = Progress(Run.READING, 0, todo.size, started = started)
        window = true
        job = scope.launch {
            var done = 0
            var failed = 0
            val changed = HashMap<String, LibraryBook>()
            val byName = synchronized(lock) { books }.associateBy { it.name }
            fun flush() { if (changed.isNotEmpty()) { apply(changed); changed.clear() } }
            for (name in todo) {
                if (!isActive) break
                val book = byName[name] ?: continue
                progress = Progress(Run.READING, done, todo.size, name, started)
                val reading = when (book.kind) {
                    BookKind.PDF, BookKind.EPUB -> runCatching { open(app, name) { BookReader.read(book.kind, PdfChannel(it)) } }.getOrNull()
                    else -> BookReader.Reading(null, Inner.OTHER)
                }
                // A book the system does not hand out stays unread: that says nothing about the book.
                if (reading == null) { failed++; done++; continue }
                if (reading.state == Inner.UNREADABLE) failed++
                changed[name] = book.copy(inner = LibraryBook.kept(reading.meta), state = reading.state, restricted = reading.restricted)
                done++
                if (done % 200 == 0) { flush(); publish() }
                if (done % 2000 == 0) save(app)
            }
            flush(); save(app); publish()
            Diag.note(app, DiagKind.PDF, "library read: $done of ${todo.size} in ${(System.currentTimeMillis() - started) / 1000} s, unreadable $failed")
            result = Result(done, failed, done < todo.size)
            progress = null
        }
    }

    /**
     * Asks 白い熊 書籍閲覧 to rename each file of [pairs], old name to new name, one after another.
     * The app renames nothing itself. A run stops where the reader does not answer or does not
     * admit the app; a book the reader is busy with is tried again a few times.
     */
    fun rename(context: Context, pairs: List<Pair<String, String>>) {
        if (progress != null || !listed || pairs.isEmpty()) return
        val app = context.applicationContext
        val started = System.currentTimeMillis()
        progress = Progress(Run.RENAMING, 0, pairs.size, started = started)
        window = true
        job = scope.launch {
            val out = ArrayList<Renamed>()
            var halt: String? = null
            var lost = false
            for ((old, new) in pairs) {
                if (halt != null || !isActive) { out.add(Renamed(old, new, halt ?: STOPPED)); continue }
                progress = Progress(Run.RENAMING, out.size, pairs.size, old, started)
                val answer = renameOne(app, old, new, keep = false)
                out.add(answer)
                val reason = answer.reason
                if (reason == null) { if (uri(new) == null) lost = true }
                else if (reason == SILENT || reason == "automation disabled" || reason.startsWith("caller")) halt = reason
            }
            save(app); publish()
            Diag.note(app, DiagKind.PDF, "library rename: ${out.count { it.reason == null }} renamed of ${pairs.size}; not renamed: ${out.mapNotNull { it.reason }.groupingBy { it }.eachCount()}")
            renamed = out
            progress = null
            // Where a renamed file's new address could not be worked out, the directory is listed again.
            if (lost) refresh(app)
        }
    }

    /**
     * Asks 白い熊 書籍閲覧 to rename one file, and waits for its answer: this blocks, and is called
     * off the main thread. A book the reader is busy with is tried again a few times. Where the
     * reader renamed the file, the index follows; with [keep] it is stored and shown at once.
     */
    fun renameOne(context: Context, old: String, new: String, keep: Boolean = true): Renamed {
        var answer = ask(context, old, new)
        var tries = 0
        // A scan of the reader's is under way: it is over soon. The thread waits; nothing else runs on it.
        while (answer.reason == "busy" && tries < 5) { Thread.sleep(3000); tries++; answer = ask(context, old, new) }
        if (answer.reason == null) {
            val table = Settings.languages
            // The book keeps what was read of it, under its new name.
            synchronized(lock) { books = books.map { if (it.name == old) LibraryBook(new, it.size, it.modified, NameParser.template(new, table), it.inner, it.state, it.restricted) else it }.sortedBy { Vocabulary.fold(it.name) } }
            // A file's address ends in its name wherever the system keeps its files by path: the new address is the old one with the new name.
            ids.remove(old)?.let { id -> if (id.endsWith("/$old")) ids[new] = id.dropLast(old.length) + new }
            if (keep) { save(context); publish() }
        }
        return answer
    }

    /**
     * Enters a book the app has just saved into the Library directory as [name], at [address]:
     * its size, its date and its metadata are read from the file, so that the list is right
     * without a new listing.
     */
    fun saved(context: Context, name: String, address: Uri) {
        val app = context.applicationContext
        val root = tree ?: return
        scope.launch {
            runCatching {
                ids[name] = DocumentsContract.getDocumentId(address)
                val (size, modified) = app.contentResolver.query(address, arrayOf(DocumentsContract.Document.COLUMN_SIZE, DocumentsContract.Document.COLUMN_LAST_MODIFIED), null, null, null)
                    ?.use { c -> if (c.moveToFirst()) (if (c.isNull(0)) -1L else c.getLong(0)) to (if (c.isNull(1)) 0L else c.getLong(1)) else null } ?: (-1L to 0L)
                var book = LibraryBook.of(name, size, modified, Settings.languages)
                val reading = when (book.kind) {
                    BookKind.PDF, BookKind.EPUB -> runCatching { open(app, name) { BookReader.read(book.kind, PdfChannel(it)) } }.getOrNull()
                    else -> BookReader.Reading(null, Inner.OTHER)
                }
                if (reading != null) book = book.copy(inner = LibraryBook.kept(reading.meta), state = reading.state, restricted = reading.restricted)
                synchronized(lock) { books = (books.filter { it.name != name } + book).sortedBy { Vocabulary.fold(it.name) } }
                if (root == tree) { save(app); publish() }
            }
        }
    }

    /** One rename, asked of the reader; the call returns when the reader is done with it. */
    private fun ask(context: Context, old: String, new: String): Renamed {
        val answer = runCatching { context.contentResolver.call(Uri.parse(READER), "rename_book", null, Bundle().apply { putString("old", old); putString("new", new) }) }.getOrNull()
        val result = answer?.getString("result") ?: return Renamed(old, new, SILENT)
        if (result == "OK") return Renamed(old, new, null, known = answer.getBoolean("known", true), moved = answer.getStringArrayList("moved").orEmpty())
        val reason = result.removePrefix("ERROR:")
        // The file has its new name, and the reader carries the data over at its next scan.
        if (reason.endsWith(";renamed")) return Renamed(old, new, null, late = true)
        return Renamed(old, new, reason)
    }

    /** Stops the run after the book it is at; a listing the system has not answered yet is called off. */
    fun stop() { asking?.cancel(); job?.cancel() }

    /** Opens the book called [name] for reading and runs [block] on it; null where it does not open. The system's descriptor is closed after; the channel is its view. */
    private fun <T> open(context: Context, name: String, block: (FileChannel) -> T): T? {
        val address = uri(name) ?: return null
        val descriptor = runCatching { context.contentResolver.openFileDescriptor(address, "r") }.getOrNull() ?: return null
        return descriptor.use { pfd -> block(FileInputStream(pfd.fileDescriptor).channel) }
    }

    private fun apply(changed: Map<String, LibraryBook>) = synchronized(lock) { books = books.map { changed[it.name] ?: it } }

    /** Works out what the list shows — off the main thread: the comparison of nine thousand books takes a moment. */
    private fun publish() {
        val now = synchronized(lock) { books }
        val variants = LibraryCheck.variants(now)
        val table = Settings.languages
        val shown = now.map { b -> Row(b, LibraryCheck.findings(b, variants), Vocabulary.fold(b.name + " " + b.inner?.title.orEmpty() + " " + b.inner?.authors.orEmpty().joinToString(" ")), NameFix.proposal(b.name, table)) }
        val words = Vocabulary.of(now.asSequence().map { it.name }, table)
        rows = shown
        vocabulary = words
    }

    private fun save(context: Context) {
        val now = synchronized(lock) { books }
        runCatching {
            val part = File(context.filesDir, "$FILE.part")
            part.bufferedWriter().use { w -> now.forEach { w.write(it.encode()); w.write("\n") } }
            if (!part.renameTo(File(context.filesDir, FILE))) part.delete()
        }
        // The addresses go with the list: with them a book can be opened without a new listing.
        val root = tree ?: return
        runCatching {
            val part = File(context.filesDir, "$ADDRESSES.part")
            part.bufferedWriter().use { w -> w.write(root.toString()); w.write("\n"); ids.forEach { (name, id) -> if ('\n' !in name && '\t' !in name) { w.write(name); w.write("\t"); w.write(id); w.write("\n") } } }
            val file = File(context.filesDir, ADDRESSES)
            if (!part.renameTo(file)) part.delete() else if (listedAt > 0) file.setLastModified(listedAt)
        }
    }
}
