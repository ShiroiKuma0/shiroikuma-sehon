package shiroikuma.sehon.store

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import shiroikuma.sehon.core.input.BookKind

/**
 * A book the app has made: what it was saved as, what it came from, when, and what was changed.
 * [place] is the directory it was saved into ([Place.key]; empty for a book of a build that had
 * one directory only), [uri] its address there.
 */
data class MadeBook(val name: String, val title: String, val authors: String, val source: String, val pdf: Boolean, val at: Long, val report: String, val place: String = "", val uri: String = "")

/**
 * The list of the books the app has made, newest first, kept in "made.json" in the app's own
 * files. Only the app writes it; a book of the list that was since moved or deleted stays a line.
 */
object MadeBooks {
    private const val FILE = "made.json"

    var all by mutableStateOf<List<MadeBook>>(emptyList())
        private set

    private var file: File? = null

    fun init(context: Context) {
        if (file != null) return
        val f = File(context.applicationContext.filesDir, FILE)
        file = f
        all = runCatching {
            val list = JSONArray(f.readText())
            (0 until list.length()).mapNotNull { i ->
                val o = list.optJSONObject(i) ?: return@mapNotNull null
                MadeBook(o.optString("name"), o.optString("title"), o.optString("authors"), o.optString("source"), o.optBoolean("pdf"), o.optLong("at"), o.optString("report"), o.optString("place"), o.optString("uri"))
            }
        }.getOrDefault(emptyList())
    }

    /**
     * Puts [book] at the head of the list and writes the list: under a part name first, so that a
     * half-written list is never read. A line for the file this one took the place of — [gone],
     * a name in the same directory — leaves the list.
     */
    @Synchronized
    fun add(book: MadeBook, gone: Set<String> = emptySet()) {
        val next = listOf(book) + all.filter { !(it.place == book.place && it.name in gone) }
        all = next
        val f = file ?: return
        runCatching {
            val part = File(f.parentFile, "$FILE.part")
            part.writeText(JSONArray().apply {
                next.forEach { b -> put(JSONObject().put("name", b.name).put("title", b.title).put("authors", b.authors).put("source", b.source).put("pdf", b.pdf).put("at", b.at).put("report", b.report).put("place", b.place).put("uri", b.uri)) }
            }.toString())
            part.renameTo(f)
        }
    }

    /** Takes the lines of the files [names] of the directory [place] out of the list: they were deleted there. */
    @Synchronized
    fun forget(place: String, names: Set<String>) {
        val next = all.filter { !(it.place == place && it.name in names) }
        if (next.size == all.size) return
        all = next
        val f = file ?: return
        runCatching {
            val part = File(f.parentFile, "$FILE.part")
            part.writeText(JSONArray().apply {
                next.forEach { b -> put(JSONObject().put("name", b.name).put("title", b.title).put("authors", b.authors).put("source", b.source).put("pdf", b.pdf).put("at", b.at).put("report", b.report).put("place", b.place).put("uri", b.uri)) }
            }.toString())
            part.renameTo(f)
        }
    }

    /** The source's kind as the list shows it: "FB2", "PDF". */
    fun sourceLabel(kind: BookKind): String = kind.label
}
