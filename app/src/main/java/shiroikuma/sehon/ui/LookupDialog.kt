package shiroikuma.sehon.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import shiroikuma.sehon.R
import shiroikuma.sehon.core.epub.EpubBook
import shiroikuma.sehon.core.input.BookKind
import shiroikuma.sehon.core.lookup.Answer
import shiroikuma.sehon.core.lookup.Found
import shiroikuma.sehon.core.lookup.Isbn
import shiroikuma.sehon.core.lookup.Lookup
import shiroikuma.sehon.core.lookup.Query
import shiroikuma.sehon.core.lookup.Source
import shiroikuma.sehon.core.meta.BookMeta
import shiroikuma.sehon.diag.Diag
import shiroikuma.sehon.diag.DiagKind
import shiroikuma.sehon.sk.SkDialog
import shiroikuma.sehon.sk.SkDivider
import shiroikuma.sehon.sk.SkPill
import shiroikuma.sehon.sk.SkRole
import shiroikuma.sehon.sk.SkSwitch
import shiroikuma.sehon.sk.SkToast
import shiroikuma.sehon.sk.SkUi
import shiroikuma.sehon.sk.noteSp
import shiroikuma.sehon.store.Convert
import shiroikuma.sehon.store.SetFlag
import shiroikuma.sehon.store.Settings

/** The catalogues that are switched on in the settings. */
internal fun lookupSources(): List<Source> = listOfNotNull(
    Source.OPEN_LIBRARY.takeIf { Settings.on(SetFlag.LOOKUP_OPEN_LIBRARY) }, Source.DNB.takeIf { Settings.on(SetFlag.LOOKUP_DNB) }, Source.NDL.takeIf { Settings.on(SetFlag.LOOKUP_NDL) },
    Source.OPENBD.takeIf { Settings.on(SetFlag.LOOKUP_OPENBD) },
)

@Composable
private fun sourceName(source: Source): String = stringResource(when (source) {
    Source.OPEN_LIBRARY -> R.string.set_lookup_open_library
    Source.DNB -> R.string.set_lookup_dnb
    Source.NDL -> R.string.set_lookup_ndl
    Source.OPENBD -> R.string.set_lookup_openbd
})

@Composable
private fun troubleText(trouble: String): String = when {
    trouble.isEmpty() -> stringResource(R.string.lookup_nothing)
    trouble == "timeout" -> stringResource(R.string.lookup_timeout)
    trouble == "no network" -> stringResource(R.string.lookup_no_network)
    trouble == "unreadable" -> stringResource(R.string.lookup_unreadable)
    trouble == Lookup.NEEDS_ISBN -> stringResource(R.string.lookup_needs_isbn)
    trouble.startsWith("http ") -> stringResource(R.string.lookup_http, trouble.removePrefix("http "))
    else -> stringResource(R.string.lookup_failed, trouble)
}

/** The number an EPUB names on its first and last pages; empty for none, and for every other kind of book. */
private fun isbnInBook(file: File?, kind: BookKind): String {
    if (file == null || kind != BookKind.EPUB) return ""
    return runCatching {
        EpubBook(file).use { book ->
            val pages = book.spine.map { it.first.path }
            (pages.take(6) + pages.takeLast(3)).distinct().asSequence().map { p -> Isbn.find(book.text(p).orEmpty().replace(Regex("<[^>]*>"), " ")) }.firstOrNull { it.isNotEmpty() }.orEmpty()
        }
    }.getOrDefault("")
}

/** One field a catalogue's book would change: what the form has, what the catalogue says. */
private class Change(val key: String, val label: Int, val has: String, val found: String)

private fun changes(now: BookMeta, found: Found, coverable: Boolean): List<Change> {
    val f = found.meta
    return listOf(
        Change("title", R.string.form_field_title, now.title, f.title), Change("subtitle", R.string.form_field_subtitle, now.subtitle, f.subtitle),
        Change("authors", R.string.form_field_authors, now.authors.joinToString(" & "), f.authors.joinToString(" & ")), Change("year", R.string.form_field_published, now.year?.toString().orEmpty(), f.year?.toString().orEmpty()),
        Change("publisher", R.string.form_field_publisher, now.publisher, f.publisher), Change("language", R.string.form_field_language, now.language, f.language),
        Change("series", R.string.form_field_series, listOf(now.series, now.seriesIndex).filter { it.isNotEmpty() }.joinToString(" "), listOf(f.series, f.seriesIndex).filter { it.isNotEmpty() }.joinToString(" ")),
        Change("isbn", R.string.form_field_isbn, now.isbn, f.isbn), Change("description", R.string.form_field_description, now.description, f.description),
    ).filter { it.found.isNotEmpty() && it.found != it.has } + (if (coverable && found.cover.isNotEmpty()) listOf(Change("cover", R.string.form_cover, "", found.cover)) else emptyList())
}

/**
 * "Look up": the catalogues that are switched on are asked for the book — by its number, or by
 * its title and first author — and what they know is shown. A tap on a book opens its fields,
 * each with a switch: what the form lacks is on, what the form says otherwise is off until
 * 白い熊 switches it on. Nothing is sent but the number, the title and the author.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LookupDialog(now: BookMeta, file: File?, kind: BookKind, coverable: Boolean, onDismiss: () -> Unit, onTake: (BookMeta, String?) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sources = remember { lookupSources() }
    var answers by remember { mutableStateOf<List<Answer>?>(null) }
    var asked by remember { mutableStateOf("") }
    var picked by remember { mutableStateOf<Found?>(null) }
    var on by remember { mutableStateOf(emptySet<String>()) }
    var taking by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (sources.isEmpty()) { answers = emptyList(); return@LaunchedEffect }
        val app = context.applicationContext
        answers = withContext(Dispatchers.IO) {
            val number = Isbn.thirteen(now.isbn).ifEmpty { isbnInBook(file, kind) }
            val query = Query(number, now.title, now.authors.firstOrNull().orEmpty())
            asked = listOfNotNull(query.isbn.takeIf { it.isNotEmpty() }?.let { "ISBN $it" }, listOf(query.title, query.author).filter { it.isNotEmpty() }.joinToString(" — ").takeIf { it.isNotEmpty() }).joinToString(" · ")
            Lookup.run(query, sources) { Diag.note(app, DiagKind.LOOKUP, it) }
        }
    }
    val icon = Icons.Rounded.TravelExplore
    val tint = SkUi.color(SkRole.FORM_LOOKUP_ICON)
    val book = picked
    if (book == null) SkDialog(
        onDismiss = onDismiss, title = stringResource(R.string.form_lookup), icon = icon, iconTint = tint, page = true,
        buttons = { SkPill(stringResource(R.string.sk_cancel), main = true, onClick = onDismiss) },
    ) {
        val all = answers
        when {
            sources.isEmpty() -> Text(stringResource(R.string.lookup_none_on), color = SkUi.color(SkRole.TEXT_UNSET))
            all == null -> Text(stringResource(R.string.lookup_asking), color = SkUi.color(SkRole.TEXT_BODY))
            else -> {
                if (asked.isNotEmpty()) Text(stringResource(R.string.lookup_asked, asked), color = SkUi.color(SkRole.TEXT_NOTE), fontSize = noteSp())
                if (all.any { it.found.isNotEmpty() }) Text(stringResource(R.string.lookup_pick), color = SkUi.color(SkRole.TEXT_NOTE), fontSize = noteSp())
                all.forEach { answer ->
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(sourceName(answer.source), fontWeight = FontWeight.Bold, color = SkUi.color(SkRole.TEXT_BODY), modifier = Modifier.weight(1f))
                        if (answer.found.isEmpty()) Text(troubleText(answer.trouble), color = SkUi.color(if (answer.trouble.isEmpty()) SkRole.TEXT_NOTE else SkRole.TEXT_UNSET), fontSize = noteSp())
                    }
                    SkDivider()
                    answer.found.forEach { f ->
                        val m = f.meta
                        val line = listOfNotNull(m.authors.joinToString(" & ").takeIf { it.isNotEmpty() }, m.year?.toString(), m.publisher.takeIf { it.isNotEmpty() }, m.language.takeIf { it.isNotEmpty() }, m.isbn.takeIf { it.isNotEmpty() }).joinToString(" · ")
                        val whole = listOf(m.title, m.subtitle, line).filter { it.isNotEmpty() }.joinToString("\n")
                        Column(Modifier.fillMaxWidth().combinedClickable(role = Role.Button, onLongClick = { SkToast.show(whole, long = true) }) {
                            picked = f
                            on = changes(now, f, coverable).filter { it.has.isEmpty() && it.key != "cover" }.mapTo(HashSet()) { it.key }
                        }.padding(vertical = 6.dp)) {
                            Text(listOf(m.title, m.subtitle).filter { it.isNotEmpty() }.joinToString(": "), color = SkUi.color(SkRole.LIST_PRIMARY), fontWeight = FontWeight.Bold)
                            if (line.isNotEmpty()) Text(line, color = SkUi.color(SkRole.LIST_SECONDARY), fontSize = noteSp())
                        }
                        SkDivider()
                    }
                }
            }
        }
    } else {
        val list = remember(book) { changes(now, book, coverable) }
        val failed = stringResource(R.string.cover_failed)
        SkDialog(
            onDismiss = { if (!taking) picked = null }, title = stringResource(R.string.lookup_fields_title), icon = icon, iconTint = tint, page = true,
            buttons = {
                SkPill(stringResource(R.string.lookup_back), enabled = !taking) { picked = null }
                SkPill(stringResource(if (taking) R.string.lookup_taking else R.string.lookup_take, on.size), main = true, icon = icon, iconTint = tint, enabled = on.isNotEmpty() && !taking) {
                    val f = book.meta
                    val merged = now.copy(
                        title = if ("title" in on) f.title else now.title, subtitle = if ("subtitle" in on) f.subtitle else now.subtitle, authors = if ("authors" in on) f.authors else now.authors,
                        year = if ("year" in on) f.year else now.year, date = if ("year" in on) f.date else now.date, publisher = if ("publisher" in on) f.publisher else now.publisher,
                        language = if ("language" in on) f.language else now.language, series = if ("series" in on) f.series else now.series, seriesIndex = if ("series" in on) f.seriesIndex else now.seriesIndex,
                        isbn = if ("isbn" in on) f.isbn else now.isbn, description = if ("description" in on) f.description else now.description,
                    )
                    if ("cover" !in on) onTake(merged, null) else {
                        taking = true
                        val app = context.applicationContext
                        scope.launch {
                            // The cover is fetched now, on this tap, and made a cover as a chosen picture is.
                            val path = withContext(Dispatchers.IO) {
                                runCatching {
                                    val reply = Lookup.get(book.cover)
                                    Diag.note(app, DiagKind.LOOKUP, "cover status=${reply.status} bytes=${reply.body.size}")
                                    if (reply.status !in 200..299 || reply.body.size < 512) return@runCatching null
                                    val dir = File(app.cacheDir, "incoming").apply { mkdirs() }
                                    val raw = File(dir, "lookup-cover.bin").apply { writeBytes(reply.body) }
                                    val bytes = try { Convert.picture(app, android.net.Uri.fromFile(raw)) } finally { raw.delete() }
                                    bytes?.let { File(dir, "cover-" + System.currentTimeMillis() + ".jpg").apply { writeBytes(it) }.path }
                                }.getOrNull()
                            }
                            taking = false
                            if (path == null) SkToast.show(failed, long = true)
                            onTake(merged, path)
                        }
                    }
                }
                SkPill(stringResource(R.string.sk_cancel), enabled = !taking, onClick = onDismiss)
            },
        ) {
            Text(sourceName(book.source) + (if (book.page.isNotEmpty()) " — " + book.page else ""), color = SkUi.color(SkRole.TEXT_NOTE), fontSize = noteSp())
            Text(stringResource(R.string.lookup_fields_note), color = SkUi.color(SkRole.TEXT_NOTE), fontSize = noteSp())
            Spacer(Modifier.height(6.dp))
            SkDivider()
            if (list.isEmpty()) Text(stringResource(R.string.lookup_same), color = SkUi.color(SkRole.TEXT_BODY), modifier = Modifier.padding(vertical = 8.dp))
            list.forEach { c ->
                Row(Modifier.fillMaxWidth().clickable(enabled = !taking, role = Role.Switch) { on = if (c.key in on) on - c.key else on + c.key }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    SkSwitch(c.key in on, null, small = true)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(c.label), color = SkUi.color(SkRole.TEXT_NOTE), fontSize = noteSp())
                        if (c.key == "cover") Text(stringResource(R.string.lookup_cover_note), color = SkUi.color(SkRole.LIST_PRIMARY))
                        else {
                            if (c.has.isNotEmpty()) Text(c.has.take(300), color = SkUi.color(SkRole.LIST_SECONDARY), fontSize = noteSp())
                            Text((if (c.has.isNotEmpty()) "⇒ " else "") + c.found.take(600), color = SkUi.color(SkRole.LIST_PRIMARY), fontWeight = FontWeight.Bold)
                        }
                    }
                }
                SkDivider()
            }
        }
    }
}
