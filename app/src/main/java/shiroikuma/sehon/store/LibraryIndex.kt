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
 * right one by one, in the form — but for the runs 白い熊 starts from the list and confirms on
 * a page that names every file: [addTags], which writes the missing tags into PDFs and nothing
 * else, and [delete] (白い熊, 2026-12-28: "we need to be able to select these and delete.";
 * "We need bulk-edits and renames where they make sense").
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
    class Row(val book: LibraryBook, val findings: Set<Finding>, val text: String, val proposal: String?, val tags: List<String> = emptyList())

    /** What a long run is doing. */
    enum class Run { LISTING, READING, RENAMING, TAGGING, FIXING, REPAIRING }

    /**
     * How the repair of one book ended: [reason] is null where the book was written, [backup]
     * the name its original has in the backup directory, [largestBefore] and [largestAfter]
     * the size of its largest page in bytes, [filesBefore] and [filesAfter] how many pages it has.
     */
    class Repaired(val name: String, val reason: String?, val backup: String = "", val largestBefore: Int = 0, val largestAfter: Int = 0, val filesBefore: Int = 0, val filesAfter: Int = 0, val millis: Long = 0)

    /** One book of a bulk fix: the [meta] proposed for it — and, with [write], written into the file — and the name it is to get. */
    class FixItem(val name: String, val kind: BookKind?, val meta: shiroikuma.sehon.core.meta.BookMeta, val newName: String, val write: Boolean)

    /**
     * How the fix of one book ended. [wrote]: its metadata is in the file. [writeReason]: why
     * not, in the words of [Tagged.reason]; the file was then not renamed either.
     * [renameReason]: why the reader did not rename it, in the words of [Renamed.reason].
     * [skipped]: nothing was tried, for [renameReason].
     */
    class Fixed(val old: String, val new: String, val wrote: Boolean, val writeReason: String?, val renameReason: String?, val skipped: Boolean, val renamed: Boolean, val millis: Long)

    /**
     * How the writing of tags into one file ended: [added] are the tags that went in; [reason] is
     * null where they are in the file — otherwise why not: "refused:<trouble>", "block", "half:<part>",
     * "failed:<what the system said>" or [STOPPED].
     */
    class Tagged(val name: String, val added: List<String>, val reason: String?, val millis: Long = 0)

    /**
     * How the rename of one file ended. [reason] is null where the reader renamed it — the
     * reader's own word otherwise, or [SILENT] or [STOPPED]. [late]: renamed, the book's data
     * follows at the reader's next scan. [known]: whether the reader had kept anything for the
     * book; [moved] is what it carried over.
     */
    class Renamed(val old: String, val new: String, val reason: String?, val late: Boolean = false, val known: Boolean = true, val moved: List<String> = emptyList()) {
        /** How long the reader took over it, in milliseconds; 0 where it was not asked. */
        var millis: Long = 0
    }

    /** How a deletion ended: the names that are gone, and those the directory did not delete. */
    class Deleted(val done: List<String>, val failed: List<String>)

    /** The reader gave no answer: it is not installed, or its build knows no renaming. */
    const val SILENT = "silent"

    /** Not tried: the run was stopped before this file's turn. */
    const val STOPPED = "stopped"

    private const val READER = "content://shiroikuma.shosekietsuran.automation"
    private const val READER_PACKAGE = "shiroikuma.shosekietsuran"

    /** The version code of 白い熊 書籍閲覧 as it is installed; null where it is not, or cannot be asked. What it takes for a name goes by it. */
    fun readerBuild(context: Context): Long? = runCatching {
        androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(context.packageManager.getPackageInfo(READER_PACKAGE, 0))
    }.getOrNull()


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

    /** How the last run of adding tags ended, file by file; null once it has been shown. */
    var tagged by mutableStateOf<List<Tagged>?>(null)

    /** How the last bulk fix ended, book by book; null once it has been shown. */
    var fixed by mutableStateOf<List<Fixed>?>(null)

    /** How the last repair of books ended, a line a book; null once it has been shown. */
    var repaired by mutableStateOf<List<Repaired>?>(null)

    /** How the last deletion ended; null once it has been shown. */
    var deleted by mutableStateOf<Deleted?>(null)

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
    /** Whether the kept list is the list of the directory [root]: then a name's address can be asked of it in place of a listing. */
    fun listedFor(root: Uri?): Boolean = listed && root != null && root == tree

    /** The names of the files in the kept list. */
    fun names(): List<String> = synchronized(lock) { books.map { it.name } }

    fun uri(name: String): Uri? {
        val root = tree ?: return null
        return ids[name]?.let { DocumentsContract.buildDocumentUriUsingTree(root, it) }
    }

    /** Whether [book] is still to be opened: not read yet, or of a kind an earlier build did not read. */
    fun unread(book: LibraryBook): Boolean = book.state == Inner.UNREAD || (book.state == Inner.OTHER && book.kind == BookKind.DJVU) ||
        // An EPUB an earlier build read: the size of its largest page was not looked at then.
        (book.state == Inner.READ && book.kind == BookKind.EPUB && book.largest < 0)

    /** Reads the metadata of every book that has not been read — with [again], of every book. */
    fun read(context: Context, again: Boolean = false) {
        if (progress != null || !listed) return
        val app = context.applicationContext
        val todo = synchronized(lock) { books }.filter { again || unread(it) }.map { it.name }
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
                    BookKind.PDF, BookKind.EPUB, BookKind.DJVU -> runCatching { open(app, name) { BookReader.read(book.kind, PdfChannel(it)) } }.getOrNull()
                    else -> BookReader.Reading(null, Inner.OTHER)
                }
                // A book the system does not hand out stays unread: that says nothing about the book.
                if (reading == null) { failed++; done++; continue }
                if (reading.state == Inner.UNREADABLE) failed++
                changed[name] = book.copy(inner = LibraryBook.kept(reading.meta), state = reading.state, restricted = reading.restricted, largest = reading.largest, made = reading.made)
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
                val began = System.currentTimeMillis()
                val answer = renameOne(app, old, new, keep = false)
                answer.millis = System.currentTimeMillis() - began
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
     * Deletes the files [names] from the Library directory — only ever those 白い熊 chose in the
     * list and confirmed by name — and takes them out of the index, the addresses and the list
     * of books made. A file that was gone already counts as deleted. The reader finds the names
     * missing at its next scan and drops what it kept for them, which is what a deletion means.
     */
    fun delete(context: Context, names: List<String>) {
        if (progress != null || !listed || names.isEmpty()) return
        val app = context.applicationContext
        scope.launch {
            val done = ArrayList<String>()
            val failed = ArrayList<String>()
            for (name in names) {
                val address = uri(name)
                val gone = address != null && (runCatching { DocumentsContract.deleteDocument(app.contentResolver, address) }.getOrDefault(false) || !exists(app, address))
                (if (gone) done else failed).add(name)
            }
            if (done.isNotEmpty()) {
                val out = done.toHashSet()
                synchronized(lock) { books = books.filter { it.name !in out } }
                done.forEach { ids.remove(it) }
                save(app); publish()
                MadeBooks.forget(Place.LIBRARY.key, out)
            }
            Diag.note(app, DiagKind.PDF, "library delete: ${done.size} deleted of ${names.size}, ${failed.size} not deleted")
            deleted = Deleted(done, failed)
        }
    }

    /** Whether the directory still holds a file at [address]. Where that cannot be told, it does: a file is never reported deleted on a guess. */
    private fun exists(context: Context, address: Uri): Boolean = try {
        context.contentResolver.query(address, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID), null, null, null)?.use { it.moveToFirst() } ?: true
    } catch (e: Exception) {
        // The system says a file is missing with this exception, on its own or inside another.
        !(e is java.io.FileNotFoundException || e.cause is java.io.FileNotFoundException || e.message.orEmpty().contains("FileNotFoundException"))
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
        scope.launch { runCatching { entered(app, name, address); if (root == tree) { save(app); publish() } } }
    }

    /** Reads the file [name] at [address] — its size, its date, its metadata — and puts it into the list in place of what the list held under that name. */
    private fun entered(app: Context, name: String, address: Uri) {
        ids[name] = DocumentsContract.getDocumentId(address)
        val (size, modified) = app.contentResolver.query(address, arrayOf(DocumentsContract.Document.COLUMN_SIZE, DocumentsContract.Document.COLUMN_LAST_MODIFIED), null, null, null)
            ?.use { c -> if (c.moveToFirst()) (if (c.isNull(0)) -1L else c.getLong(0)) to (if (c.isNull(1)) 0L else c.getLong(1)) else null } ?: (-1L to 0L)
        var book = LibraryBook.of(name, size, modified, Settings.languages)
        val reading = when (book.kind) {
            BookKind.PDF, BookKind.EPUB, BookKind.DJVU -> runCatching { open(app, name) { BookReader.read(book.kind, PdfChannel(it)) } }.getOrNull()
            else -> BookReader.Reading(null, Inner.OTHER)
        }
        if (reading != null) book = book.copy(inner = LibraryBook.kept(reading.meta), state = reading.state, restricted = reading.restricted, largest = reading.largest, made = reading.made)
        synchronized(lock) { books = (books.filter { it.name != name } + book).sortedBy { Vocabulary.fold(it.name) } }
    }

    /**
     * Sets many books right, one after another: the metadata of [FixItem.meta] goes into the
     * file where the item says so — title, authors, year and tags; everything else the file
     * says stays — and then 白い熊 書籍閲覧 is asked to give the file its new name, where it gets
     * one. The metadata first, under the old name, then the rename: so nothing the reader
     * keeps for the book is lost. A file whose metadata could not be written keeps its name.
     * A PDF is written where it lies; an EPUB is written anew with every other entry as it was.
     */
    fun fix(context: Context, items: List<FixItem>) {
        if (progress != null || !listed || items.isEmpty()) return
        val app = context.applicationContext
        val root = tree ?: return
        val started = System.currentTimeMillis()
        progress = Progress(Run.FIXING, 0, items.size, started = started)
        window = true
        job = scope.launch {
            val out = ArrayList<Fixed>()
            var halt: String? = null
            val work = File(app.cacheDir, "outgoing").apply { mkdirs() }
            val pdf = File(work, "fixing.pdf")
            val epub = File(work, "fixing.epub")
            val djvu = File(work, "fixing.djvu")
            for (item in items) {
                if (halt != null || !isActive) { out.add(Fixed(item.name, item.newName, false, null, halt ?: STOPPED, skipped = true, renamed = false, millis = 0)); continue }
                progress = Progress(Run.FIXING, out.size, items.size, item.name, started)
                val began = System.currentTimeMillis()
                var wrote = false
                val writeReason: String? = if (!item.write) null else try {
                    val address = uri(item.name) ?: throw java.io.FileNotFoundException("the file is not in the list of addresses")
                    val o: Output.Outcome? = when (item.kind) {
                        BookKind.PDF -> {
                            var r = Output.appendPdf(app, item.name, address, tagsOnly = false) { has -> shiroikuma.sehon.core.library.BookFix.merged(has, item.meta) }
                            if (r is Output.Outcome.Failed && r.reason == Output.NO_ACCESS) {
                                app.contentResolver.openInputStream(address)!!.use { input -> pdf.outputStream().use { input.copyTo(it, 1 shl 16) } }
                                val has = shiroikuma.sehon.core.pdf.PdfMeta.read(pdf) ?: shiroikuma.sehon.core.meta.BookMeta()
                                r = Output.savePdf(app, pdf, shiroikuma.sehon.core.library.BookFix.merged(has, item.meta), item.name, root, replace = true, find = { address })
                            }
                            r
                        }
                        BookKind.DJVU -> {
                            // A DjVu's directory stands at its start: the document is written anew, its pages as they lie, and takes the file's place.
                            app.contentResolver.openInputStream(address)!!.use { input -> djvu.outputStream().use { input.copyTo(it, 1 shl 16) } }
                            val has = shiroikuma.sehon.core.djvu.DjvuDoc.read(djvu) ?: throw IOException("the book's own metadata cannot be read")
                            Output.saveDjvu(app, djvu, shiroikuma.sehon.core.library.BookFix.merged(has, item.meta), item.name, root, replace = true, find = { address })
                        }
                        BookKind.EPUB -> {
                            app.contentResolver.openInputStream(address)!!.use { input -> epub.outputStream().use { input.copyTo(it, 1 shl 16) } }
                            val has = shiroikuma.sehon.core.epub.OpfMeta.read(epub) ?: throw IOException("the book's own metadata cannot be read")
                            Output.saveEpub(app, item.name, root, replace = true, find = { address }) { target -> shiroikuma.sehon.core.epub.EpubMetaWriter.rewrite(epub, target, shiroikuma.sehon.core.library.BookFix.merged(has, item.meta)) }
                        }
                        else -> null
                    }
                    when (o) {
                        null -> null
                        is Output.Outcome.Saved -> { entered(app, item.name, o.uri); wrote = true; null }
                        is Output.Outcome.Refused -> "refused:" + o.trouble.name.lowercase()
                        is Output.Outcome.Locked -> "locked:" + o.trouble.name.lowercase()
                        is Output.Outcome.Half -> "half:" + o.part
                        is Output.Outcome.Failed -> if (o.reason == Output.BLOCK) Output.BLOCK else "failed:" + o.reason
                        else -> "failed:" + o.javaClass.simpleName
                    }
                } catch (e: Exception) { "failed:" + (e.message ?: e.javaClass.simpleName) }
                var renameReason: String? = null
                var renamed = false
                if (writeReason == null && item.newName != item.name) {
                    val answer = renameOne(app, item.name, item.newName, keep = false)
                    renameReason = answer.reason
                    renamed = answer.reason == null
                    val reason = answer.reason
                    if (reason != null && (reason == SILENT || reason == "automation disabled" || reason.startsWith("caller"))) halt = reason
                }
                out.add(Fixed(item.name, item.newName, wrote, writeReason, renameReason, skipped = false, renamed = renamed, millis = System.currentTimeMillis() - began))
            }
            pdf.delete(); epub.delete()
            save(app); publish()
            Diag.note(app, DiagKind.PDF, "library fix: ${items.size} books; written ${out.count { it.wrote }}, renamed ${out.count { it.renamed }}, not written ${out.count { it.writeReason != null }}, not renamed ${out.count { !it.skipped && it.renameReason != null }}, not tried ${out.count { it.skipped }}")
            fixed = out
            progress = null
        }
    }

    /** Why a book was not repaired, in words the screen knows. */
    const val TEXT_LOST = "text"
    const val NO_META = "meta"

    /**
     * Where the originals of repaired books go: the backup directory of the settings, where it
     * is set, this install may write there, and it lies outside the library. A copy inside the
     * library would be a second book to the reader.
     */
    fun backup(context: Context): Uri? {
        val dir = Settings.directory(context, SetText.BACKUP_DIR) ?: return null
        return if (backupInside(context)) null else dir
    }

    /** Whether the backup directory that is set is the Library directory, or lies in it. */
    fun backupInside(context: Context): Boolean {
        val dir = Settings.directory(context, SetText.BACKUP_DIR) ?: return false
        val root = Settings.directory(context, SetText.LIBRARY_DIR) ?: return false
        return runCatching {
            val a = DocumentsContract.getTreeDocumentId(dir)
            val b = DocumentsContract.getTreeDocumentId(root)
            dir.authority == root.authority && (a == b || a.startsWith(b.trimEnd('/') + "/") || (b.endsWith(":") && a.startsWith(b)))
        }.getOrDefault(true)
    }

    /**
     * Repairs each EPUB of [names]: the book is made anew by the normaliser — its text to the
     * letter, its own metadata, its pages cut where they are too large — and written into the
     * file where it lies, under its unchanged name. Before that, the original is copied into
     * the backup directory, where nothing is written over; a book whose copy does not get there
     * is left as it is. So is a book whose new form does not keep every letter, or breaks a
     * link that was whole. The place 白い熊 書籍閲覧 keeps for the book may shift: its pages are
     * cut anew.
     */
    fun repair(context: Context, names: List<String>) {
        if (progress != null || !listed || names.isEmpty() || Batch.running != null) return
        val app = context.applicationContext
        val root = tree ?: return
        val store = backup(app) ?: return
        val started = System.currentTimeMillis()
        progress = Progress(Run.REPAIRING, 0, names.size, started = started)
        window = true
        shiroikuma.sehon.work.Runs.begin(app, shiroikuma.sehon.sk.SkLanguage.words(app).getString(shiroikuma.sehon.R.string.repair_notice), names.size) { stop() }
        job = scope.launch {
            val out = ArrayList<Repaired>()
            val original = File(File(app.cacheDir, "outgoing").apply { mkdirs() }, "repairing.epub")
            try {
                for (name in names) {
                    if (!isActive) { out.add(Repaired(name, STOPPED)); continue }
                    progress = Progress(Run.REPAIRING, out.size, names.size, name, started)
                    shiroikuma.sehon.work.Runs.update(app, out.size, names.size, name)
                    val began = System.currentTimeMillis()
                    val one = try { repairOne(app, root, store, name, original) }
                    catch (e: shiroikuma.sehon.core.epub.EpubProblem) { Repaired(name, "locked:" + e.trouble.name.lowercase()) }
                    catch (e: OutOfMemoryError) { Repaired(name, "memory") }
                    catch (e: Exception) { Repaired(name, "failed:" + (e.message ?: e.javaClass.simpleName)) }
                    out.add(Repaired(one.name, one.reason, one.backup, one.largestBefore, one.largestAfter, one.filesBefore, one.filesAfter, System.currentTimeMillis() - began))
                }
            } finally {
                original.delete()
                runCatching { save(app); publish() }
                Diag.note(app, DiagKind.CONVERSION, "library repair: ${names.size} books; written ${out.count { it.reason == null }}, left ${out.count { it.reason != null && it.reason != STOPPED }}, not tried ${names.size - out.count { it.reason != STOPPED }}")
                shiroikuma.sehon.work.Runs.end(app)
                repaired = out
                progress = null
            }
        }
    }

    private fun repairOne(app: Context, root: Uri, store: Uri, name: String, original: File): Repaired {
        val address = uri(name) ?: return Repaired(name, "failed:the file is not in the list of addresses")
        app.contentResolver.openInputStream(address)!!.use { input -> original.outputStream().use { input.copyTo(it, 1 shl 16) } }
        // The book keeps what it says of itself: the normaliser gets the metadata the file carries.
        val meta = shiroikuma.sehon.core.epub.OpfMeta.read(original)?.takeIf { it.title.isNotBlank() } ?: return Repaired(name, NO_META)
        val (made, changes) = Convert.make(app, original, BookKind.EPUB, meta, null)
        try {
            if (!changes.textKept || changes.brokenAfter > changes.brokenBefore) return Repaired(name, TEXT_LOST, largestBefore = changes.largestBefore, filesBefore = changes.filesBefore)
            // The original first: into the backup directory, under its name — or, where a file of that name lies there, with the time behind it.
            var kept = name
            var copy = Output.saveEpub(app, kept, store, replace = false) { target -> original.copyTo(target, overwrite = true) }
            if (copy is Output.Outcome.Exists) {
                kept = name.substringBeforeLast('.') + " — " + java.text.SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", java.util.Locale.ROOT).format(java.util.Date()) + ".epub"
                copy = Output.saveEpub(app, kept, store, replace = false) { target -> original.copyTo(target, overwrite = true) }
            }
            if (copy !is Output.Outcome.Saved) return Repaired(name, "backup:" + ((copy as? Output.Outcome.Failed)?.reason ?: copy.javaClass.simpleName))
            return when (val o = Output.saveEpub(app, name, root, replace = true, find = { address }) { target -> made.copyTo(target, overwrite = true) }) {
                is Output.Outcome.Saved -> {
                    entered(app, name, o.uri)
                    MadeBooks.add(MadeBook(name, shiroikuma.sehon.core.meta.FileName.title(meta), meta.authors.joinToString(" & "), BookKind.EPUB.label, false, System.currentTimeMillis(), changes.encode(), Place.LIBRARY.key, o.uri.toString()), gone = setOf(name))
                    Repaired(name, null, copy.name, changes.largestBefore, changes.largestAfter, changes.filesBefore, changes.filesAfter)
                }
                is Output.Outcome.Half -> Repaired(name, "half:" + o.part, copy.name)
                is Output.Outcome.Failed -> Repaired(name, if (o.reason == Output.BLOCK) Output.BLOCK else "failed:" + o.reason, copy.name)
                else -> Repaired(name, "failed:" + o.javaClass.simpleName, copy.name)
            }
        } finally { made.delete() }
    }

    /**
     * Writes into each PDF of [names] the tags its file name carries and its metadata lacks —
     * the tags alone: the title, the authors and everything else the file says stay to the
     * letter, the pages are not touched, and the name does not change, so that the reader keeps
     * all it has for the book. What the file says now is read from the file itself, not from
     * the list. Each file is written as a save writes it: complete beside the file first, then
     * into the file where it lies.
     */
    fun addTags(context: Context, names: List<String>) {
        if (progress != null || !listed || names.isEmpty()) return
        val app = context.applicationContext
        val root = tree ?: return
        val started = System.currentTimeMillis()
        progress = Progress(Run.TAGGING, 0, names.size, started = started)
        window = true
        job = scope.launch {
            val out = ArrayList<Tagged>()
            val copy = File(File(app.cacheDir, "outgoing").apply { mkdirs() }, "tagging.pdf")
            for (name in names) {
                if (!isActive) { out.add(Tagged(name, emptyList(), STOPPED)); continue }
                progress = Progress(Run.TAGGING, out.size, names.size, name, started)
                var added = emptyList<String>()
                val began = System.currentTimeMillis()
                val reason: String? = try {
                    val wanted = NameParser.template(name, Settings.languages)?.tags.orEmpty()
                    val address = uri(name) ?: throw java.io.FileNotFoundException("the file is not in the list of addresses")
                    val isDjvu = BookKind.of(name) == BookKind.DJVU
                    // The short way: the tags are appended to the file where it lies. A DjVu has none: it is written anew, as a save writes it.
                    var o = if (isDjvu) {
                        app.contentResolver.openInputStream(address)!!.use { input -> copy.outputStream().use { input.copyTo(it, 1 shl 16) } }
                        val has = (shiroikuma.sehon.core.djvu.DjvuDoc.read(copy) ?: throw IOException("the book's own metadata cannot be read")).tags
                        added = LibraryCheck.missing(wanted, has)
                        if (added.isEmpty()) null else Output.saveDjvu(app, copy, shiroikuma.sehon.core.meta.BookMeta(tags = has + added), name, root, replace = true, tagsOnly = true, find = { address })
                    } else Output.appendPdf(app, name, address, tagsOnly = true) { now ->
                        added = LibraryCheck.missing(wanted, now.tags)
                        if (added.isEmpty()) null else shiroikuma.sehon.core.meta.BookMeta(tags = now.tags + added)
                    }
                    // The long way, where the directory does not hand the file out for reading and writing at once: as a save writes it.
                    if (!isDjvu && o is Output.Outcome.Failed && o.reason == Output.NO_ACCESS) {
                        app.contentResolver.openInputStream(address)!!.use { input -> copy.outputStream().use { input.copyTo(it, 1 shl 16) } }
                        val has = shiroikuma.sehon.core.pdf.PdfMeta.read(copy)?.tags.orEmpty()
                        added = LibraryCheck.missing(wanted, has)
                        o = if (added.isEmpty()) null else Output.savePdf(app, copy, shiroikuma.sehon.core.meta.BookMeta(tags = has + added), name, root, replace = true, tagsOnly = true, find = { address })
                    }
                    when (o) {
                        null -> null
                        is Output.Outcome.Saved -> { entered(app, name, o.uri); null }
                        is Output.Outcome.Refused -> "refused:" + o.trouble.name.lowercase()
                        is Output.Outcome.Half -> "half:" + o.part
                        is Output.Outcome.Failed -> if (o.reason == Output.BLOCK) Output.BLOCK else "failed:" + o.reason
                        else -> "failed:" + o.javaClass.simpleName
                    }
                } catch (e: Exception) { "failed:" + (e.message ?: e.javaClass.simpleName) }
                out.add(Tagged(name, added, reason, System.currentTimeMillis() - began))
            }
            copy.delete()
            save(app); publish()
            Diag.note(app, DiagKind.PDF, "library tags: ${out.count { it.reason == null }} written of ${names.size}; not written: ${out.mapNotNull { it.reason?.substringBefore(':') }.groupingBy { it }.eachCount()}")
            tagged = out
            progress = null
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
        val article = Settings.on(SetFlag.ARTICLE_LAST)
        val shown = now.map { b ->
            Row(
                b, LibraryCheck.findings(b, variants), Vocabulary.fold(b.name + " " + b.inner?.title.orEmpty() + " " + b.inner?.authors.orEmpty().joinToString(" ")), NameFix.proposal(b.name, table, article),
                // The tags the app can add by itself: into a PDF, where the tags alone can be written.
                if (b.kind?.keeps == true) LibraryCheck.missingTags(b) else emptyList(),
            )
        }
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
