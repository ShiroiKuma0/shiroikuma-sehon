package shiroikuma.sehon.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import shiroikuma.sehon.R
import shiroikuma.sehon.core.input.BookKind
import shiroikuma.sehon.core.library.BookFix
import shiroikuma.sehon.core.meta.BookMeta
import shiroikuma.sehon.sk.SK_EDGE
import shiroikuma.sehon.sk.SkDialog
import shiroikuma.sehon.sk.SkDivider
import shiroikuma.sehon.sk.SkPill
import shiroikuma.sehon.sk.SkRole
import shiroikuma.sehon.sk.SkSwitch
import shiroikuma.sehon.sk.SkTextField
import shiroikuma.sehon.sk.SkToast
import shiroikuma.sehon.sk.SkUi
import shiroikuma.sehon.sk.labelSp
import shiroikuma.sehon.sk.noteSp
import shiroikuma.sehon.store.Batch
import shiroikuma.sehon.store.Place
import shiroikuma.sehon.store.Settings

/** Why a book of the batch was not saved, in the user's words. */
@Composable
private fun batchReason(item: Batch.Item): String = when {
    item.state == Batch.State.EXISTS -> stringResource(R.string.batch_s_exists)
    item.reason == Batch.NO_KIND -> stringResource(R.string.refused_title)
    item.reason == Batch.NO_COPY -> stringResource(R.string.batch_r_copy)
    item.reason == Batch.NO_TITLE -> stringResource(R.string.batch_r_title)
    item.reason == Batch.TEXT_LOST -> stringResource(R.string.batch_r_text)
    item.reason == Batch.STOPPED -> stringResource(R.string.batch_r_stopped)
    item.reason == "memory" -> stringResource(R.string.batch_r_memory)
    item.reason.startsWith("locked:") -> stringResource(R.string.batch_r_locked)
    item.reason.startsWith("pdf:") -> stringResource(R.string.batch_r_pdf, item.reason.substringAfter(':').lowercase())
    else -> stringResource(R.string.lookup_failed, item.reason)
}

/**
 * The batch: every book that came in together, in one line each — the file, the name it will
 * be saved under, and how it fared once the run is through. A tap on a line sets its metadata
 * right; its switch leaves it out. "Set for all" adds tags to every book and gives them a
 * language. The two save pills start the run; it goes on behind a notice while the window is
 * closed.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun BatchScreen() {
    val context = LocalContext.current
    val items = Batch.items
    val reading = Batch.reading
    val running = Batch.running
    val busy = reading != null || running != null
    var editing by remember { mutableStateOf<Int?>(null) }
    var forAll by remember { mutableStateOf(false) }
    val waitNote = stringResource(R.string.batch_wait)
    fun leave() { if (running != null) SkToast.show(waitNote, long = true) else Batch.close(context) }
    BackHandler(onBack = ::leave)
    val ready = items.filter { it.on && it.state == Batch.State.READY && it.file != null }
    val trees = remember { Place.entries.associateWith { it.tree(context) } }
    val reader = remember { runCatching { context.packageManager.getLaunchIntentForPackage(READER) }.getOrNull() }
    Column(Modifier.fillMaxSize().background(SkUi.color(SkRole.GROUND))) {
        TitleBar(stringResource(R.string.batch_title, items.size), ::leave)
        Column(Modifier.padding(horizontal = SK_EDGE)) {
            Text(stringResource(R.string.batch_note), color = SkUi.color(SkRole.TEXT_NOTE), fontSize = noteSp(), modifier = Modifier.padding(top = 6.dp))
            FlowRow(Modifier.padding(top = 8.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    reading != null -> {
                        Text(stringResource(R.string.batch_reading, reading.first, reading.second), color = SkUi.color(SkRole.TEXT_BODY), fontSize = labelSp(), fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.CenterVertically))
                        SkPill(stringResource(R.string.library_stop), icon = Icons.Rounded.Stop, iconTint = SkUi.color(SkRole.WARNING)) { Batch.stop() }
                    }
                    running != null -> {
                        val at = items.count { it.state != Batch.State.READY && it.state != Batch.State.WORKING && it.on }
                        Text(stringResource(R.string.batch_running, at, items.count { it.on && it.file != null }), color = SkUi.color(SkRole.TEXT_BODY), fontSize = labelSp(), fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.CenterVertically))
                        SkPill(stringResource(R.string.library_stop), icon = Icons.Rounded.Stop, iconTint = SkUi.color(SkRole.WARNING)) { Batch.stop() }
                    }
                    else -> {
                        if (Batch.done) Text(stringResource(R.string.batch_done, items.count { it.state == Batch.State.SAVED }, items.count { it.state != Batch.State.SAVED && it.state != Batch.State.READY }),
                            color = SkUi.color(SkRole.TEXT_BODY), fontSize = labelSp(), fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.CenterVertically))
                        Place.entries.forEach { place ->
                            val unset = stringResource(R.string.place_unset, placeName(place))
                            SkPill(stringResource(if (place == Place.LIBRARY) R.string.batch_save_library else R.string.batch_save_export, ready.size), main = place == Place.LIBRARY && !Batch.done,
                                icon = placeIcon(place), iconTint = SkUi.color(placeRole(place)), enabled = ready.isNotEmpty() && trees[place] != null,
                                onLongClick = { if (trees[place] == null) SkToast.show(unset, long = true) }) { Batch.run(context, place) }
                        }
                        SkPill(stringResource(R.string.fix_set_all), opens = true, icon = Icons.Rounded.Checklist, iconTint = SkUi.color(SkRole.LIBRARY_SELECT_ICON), enabled = ready.isNotEmpty()) { forAll = true }
                        // After a run the reader the books are made for is brought to the front on a tap; it is sent no file, which would make it a second copy.
                        if (Batch.done && reader != null && items.any { it.state == Batch.State.SAVED }) SkPill(stringResource(R.string.saved_open_reader), icon = Icons.AutoMirrored.Rounded.MenuBook, iconTint = SkUi.color(SkRole.KIND_EPUB)) {
                            Batch.close(context); runCatching { context.startActivity(reader) }
                        }
                        SkPill(stringResource(R.string.batch_close), main = Batch.done) { Batch.close(context) }
                    }
                }
            }
            SkDivider()
        }
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = SK_EDGE)) {
            items(items, key = { it.id }) { item ->
                val waits = item.state == Batch.State.READY && item.file != null
                val whole = item.name + "\n⇒ " + (if (item.kind != null) Batch.name(item) else "—")
                Row(
                    Modifier.fillMaxWidth().combinedClickable(enabled = waits && !busy, role = Role.Button, onLongClick = { SkToast.show(whole, long = true) }) { editing = item.id }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SkSwitch(item.on && item.file != null, if (waits && !busy) ({ _ -> Batch.toggle(item.id) }) else null, enabled = waits && !busy, small = true)
                    Spacer(Modifier.width(10.dp))
                    val (icon, role) = when (item.state) {
                        Batch.State.SAVED -> Icons.Rounded.CheckCircle to SkRole.LIBRARY_IN_ORDER
                        Batch.State.WORKING -> Icons.Rounded.HourglassTop to SkRole.TEXT_BODY
                        Batch.State.EXISTS, Batch.State.REFUSED, Batch.State.FAILED -> Icons.Rounded.Warning to SkRole.WARNING
                        Batch.State.READY -> when (item.kind) { BookKind.PDF -> Icons.Rounded.PictureAsPdf to SkRole.KIND_PDF; BookKind.DJVU -> Icons.Rounded.Collections to SkRole.KIND_DJVU; else -> Icons.AutoMirrored.Rounded.MenuBook to SkRole.KIND_EPUB }
                    }
                    Icon(icon, null, tint = SkUi.color(role), modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(item.name, color = SkUi.color(SkRole.LIST_SECONDARY), fontSize = noteSp(), fontFamily = FontFamily.Monospace)
                        if (item.kind != null && item.file != null) Text("⇒ " + (item.saved.ifEmpty { Batch.name(item) }), color = SkUi.color(SkRole.LIST_PRIMARY), fontSize = noteSp(), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                        val line = when (item.state) {
                            Batch.State.READY -> (item.kind?.label ?: "?") + " · " + humanSize(item.bytes)
                            Batch.State.WORKING -> stringResource(R.string.batch_s_working)
                            Batch.State.SAVED -> stringResource(R.string.saved_title)
                            else -> batchReason(item)
                        }
                        Text(line, color = SkUi.color(if (item.state == Batch.State.REFUSED || item.state == Batch.State.FAILED || item.state == Batch.State.EXISTS) SkRole.TEXT_UNSET else SkRole.TEXT_NOTE), fontSize = noteSp())
                    }
                    if (waits && !busy) Icon(Icons.Rounded.Edit, null, tint = SkUi.color(SkRole.LIST_SECONDARY), modifier = Modifier.size(18.dp))
                }
                SkDivider()
            }
        }
    }
    editing?.let { id -> items.firstOrNull { it.id == id }?.let { item -> BatchEdit(item, { editing = null }) { meta -> editing = null; Batch.edit(id, meta) } } }
    if (forAll) BatchForAll(ready.size, { forAll = false }) { tags, language -> forAll = false; Batch.forAll(tags, language) }
}

/** The language of the file-name table, as pills; the chosen one is the thick one, and a tap on it takes the choice back. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LanguagePills(chosen: String, onChoose: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        (Settings.languages.keys + listOfNotNull(chosen.takeIf { it.isNotEmpty() })).distinct().forEach { code ->
            SkPill(code, main = code == chosen, textSize = noteSp()) { onChoose(if (code == chosen) "" else code) }
        }
    }
}

@Composable
private fun EditField(label: Int, value: String, onChange: (String) -> Unit) {
    Text(stringResource(label), color = SkUi.color(SkRole.TEXT_NOTE), fontSize = noteSp(), modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
    SkTextField(value, onChange, singleLine = true)
}

/** One book of the batch, opened: title with subtitle, authors, year, tags and language, with the name they give. What else the file says of itself stays. */
@Composable
private fun BatchEdit(item: Batch.Item, onDismiss: () -> Unit, onDone: (BookMeta) -> Unit) {
    val start = remember(item.id) { BookFix.fields(item.meta) }
    var title by remember { mutableStateOf(start.title) }
    var authors by remember { mutableStateOf(start.authors) }
    var year by remember { mutableStateOf(start.year) }
    var tags by remember { mutableStateOf(start.tags) }
    var language by remember { mutableStateOf(item.meta.language) }
    val edited = BookFix.of(BookFix.Fields(title, authors, year, tags), language)
    val now = item.meta.copy(title = edited.title, subtitle = edited.subtitle, authors = edited.authors, tags = edited.tags, language = language, year = edited.year, date = if (edited.year == item.meta.year) item.meta.date else edited.date)
    SkDialog(
        onDismiss = onDismiss, title = stringResource(R.string.batch_edit_title), icon = Icons.Rounded.Edit, wide = true,
        buttons = {
            SkPill(stringResource(R.string.sk_ok), main = true, enabled = now.title.isNotBlank()) { onDone(now) }
            SkPill(stringResource(R.string.sk_cancel), onClick = onDismiss)
        },
    ) {
        Text(item.name, color = SkUi.color(SkRole.LIST_SECONDARY), fontSize = noteSp(), fontFamily = FontFamily.Monospace)
        EditField(R.string.fix_f_title, title) { title = it }
        EditField(R.string.fix_f_authors, authors) { authors = it }
        EditField(R.string.fix_f_year, year) { v -> year = v.filter { it.isDigit() }.take(4) }
        EditField(R.string.fix_f_tags, tags) { tags = it }
        Text(stringResource(R.string.form_field_language), color = SkUi.color(SkRole.TEXT_NOTE), fontSize = noteSp(), modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
        LanguagePills(language) { language = it }
        Text(stringResource(R.string.fix_new_name), color = SkUi.color(SkRole.TEXT_NOTE), fontSize = noteSp(), modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
        Text(Batch.name(item.copy(meta = now)), color = SkUi.color(SkRole.LIST_PRIMARY), fontSize = noteSp(), fontFamily = FontFamily.Monospace)
    }
}

/** Tags and a language for every book of the batch that waits. */
@Composable
private fun BatchForAll(count: Int, onDismiss: () -> Unit, onDone: (List<String>, String) -> Unit) {
    var tags by remember { mutableStateOf("") }
    var language by remember { mutableStateOf("") }
    val list = tags.split(',', '、').map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    SkDialog(
        onDismiss = onDismiss, title = stringResource(R.string.batch_for_all_title, count), icon = Icons.Rounded.Checklist, iconTint = SkUi.color(SkRole.LIBRARY_SELECT_ICON), wide = true,
        buttons = {
            SkPill(stringResource(R.string.sk_ok), main = true, enabled = list.isNotEmpty() || language.isNotEmpty()) { onDone(list, language) }
            SkPill(stringResource(R.string.sk_cancel), onClick = onDismiss)
        },
    ) {
        Text(stringResource(R.string.batch_for_all_text), color = SkUi.color(SkRole.TEXT_NOTE), fontSize = noteSp())
        EditField(R.string.fix_f_tags, tags) { tags = it }
        Text(stringResource(R.string.form_field_language), color = SkUi.color(SkRole.TEXT_NOTE), fontSize = noteSp(), modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
        LanguagePills(language) { language = it }
    }
}
