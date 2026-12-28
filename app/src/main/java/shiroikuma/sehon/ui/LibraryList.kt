package shiroikuma.sehon.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.Difference
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Plagiarism
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sell
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import shiroikuma.sehon.Incoming
import shiroikuma.sehon.R
import shiroikuma.sehon.core.input.BookKind
import shiroikuma.sehon.core.library.Finding
import shiroikuma.sehon.core.library.Inner
import shiroikuma.sehon.core.meta.Vocabulary
import shiroikuma.sehon.sk.FilterChip
import shiroikuma.sehon.sk.FilterShareBar
import shiroikuma.sehon.sk.FilterState
import shiroikuma.sehon.sk.RowIcon
import shiroikuma.sehon.sk.SK_EDGE
import shiroikuma.sehon.sk.SkDialog
import shiroikuma.sehon.sk.SkDivider
import shiroikuma.sehon.sk.SkPill
import shiroikuma.sehon.sk.SkRole
import shiroikuma.sehon.sk.SkSize
import shiroikuma.sehon.sk.SkSwitch
import shiroikuma.sehon.sk.SkToast
import shiroikuma.sehon.sk.SkUi
import shiroikuma.sehon.sk.labelSp
import shiroikuma.sehon.sk.noteSp
import shiroikuma.sehon.store.LibraryIndex
import shiroikuma.sehon.store.Place

/** How a finding is shown: its name, what it means (said on a long hold), its colour and its icon. */
private class FindingLook(val label: Int, val note: Int, val role: SkRole, val icon: ImageVector)

private fun look(finding: Finding): FindingLook = when (finding) {
    Finding.DIFFERS -> FindingLook(R.string.find_differs, R.string.find_differs_note, SkRole.FIND_DIFFERS, Icons.Rounded.Difference)
    Finding.TAGS -> FindingLook(R.string.find_tags, R.string.find_tags_note, SkRole.FIND_TAGS, Icons.Rounded.Sell)
    Finding.VARIANT -> FindingLook(R.string.find_variant, R.string.find_variant_note, SkRole.FIND_VARIANT, Icons.Rounded.People)
    Finding.RESTRICTED -> FindingLook(R.string.find_restricted, R.string.find_restricted_note, SkRole.FIND_RESTRICTED, Icons.Rounded.Lock)
    Finding.LOCKED -> FindingLook(R.string.find_locked, R.string.find_locked_note, SkRole.FIND_LOCKED, Icons.Rounded.Key)
    Finding.UNREADABLE -> FindingLook(R.string.find_unreadable, R.string.find_unreadable_note, SkRole.FIND_UNREADABLE, Icons.Rounded.BrokenImage)
    Finding.LOOSE -> FindingLook(R.string.find_loose, R.string.find_loose_note, SkRole.FIND_LOOSE, Icons.Rounded.DriveFileRenameOutline)
}

private fun kindKey(kind: BookKind?): String = when (kind) { BookKind.PDF -> "pdf"; BookKind.EPUB -> "epub"; else -> "other" }

/**
 * The library: every book of the Library directory, from its name — narrowed by words, by the
 * kind of file, and by what is worth a look. "Read metadata" opens the books and reads the
 * metadata they carry; after it, the list knows where a file and its name disagree. A tap opens
 * a book for editing. The search field stays in place; the chips and the pills are the head of
 * the list and give way to the books. A chip or a pill, held, says what it is for.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LibraryList() {
    val context = LocalContext.current
    val set = remember { Place.LIBRARY.tree(context) != null }
    val rows = LibraryIndex.rows
    val progress = LibraryIndex.progress
    // The list kept from before is shown at once; the directory is listed only where there is none, and on 白い熊's word.
    LaunchedEffect(LibraryIndex.loaded) { if (LibraryIndex.loaded) LibraryIndex.open(context) }
    var query by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableStateOf<String?>(null) }
    var finding by rememberSaveable { mutableStateOf<String?>(null) }
    // The question before a reading: null — not asked; otherwise whether every book is read again.
    var ask by remember { mutableStateOf<Boolean?>(null) }
    val words = remember(query) { Vocabulary.fold(query).split(' ').filter { it.isNotBlank() } }
    val worded = remember(rows, words) { if (words.isEmpty()) rows else rows.filter { r -> words.all { it in r.text } } }
    val kinded = remember(worded, kind) { if (kind == null) worded else worded.filter { kindKey(it.book.kind) == kind } }
    val found = remember(kinded, finding) { Finding.entries.firstOrNull { it.name == finding }?.let { f -> kinded.filter { f in it.findings } } ?: kinded }
    val unread = remember(rows) { rows.count { it.book.state == Inner.UNREAD } }
    // The names the app would correct, among the books shown; the question about them, once asked for.
    val proposals = remember(found) { found.mapNotNull { r -> r.proposal?.let { r.book.name to it } } }
    var renaming by remember { mutableStateOf(false) }

    // How a reading ended is said once.
    val result = LibraryIndex.result
    val said = result?.let { r -> stringResource(R.string.library_read_done, r.done).let { if (r.stopped) stringResource(R.string.library_stopped) + " " + it else it } }
    LaunchedEffect(result) { if (said != null) { SkToast.show(said, long = true); LibraryIndex.result = null } }

    Column(Modifier.fillMaxSize().padding(horizontal = SK_EDGE)) {
        Spacer(Modifier.height(8.dp))
        ListSearchField(query, { query = it }, found.size, rows.size, stringResource(R.string.library_search))
        // The share bar counts what the words leave, by the kind of file.
        FilterShareBar(
            listOf(
                FilterState("pdf", stringResource(R.string.kind_pdf), SkUi.color(SkRole.KIND_PDF), Icons.Rounded.PictureAsPdf, worded.count { it.book.kind == BookKind.PDF }),
                FilterState("epub", stringResource(R.string.kind_epub), SkUi.color(SkRole.KIND_EPUB), Icons.AutoMirrored.Rounded.MenuBook, worded.count { it.book.kind == BookKind.EPUB }),
                FilterState("other", stringResource(R.string.kind_other), SkUi.color(SkRole.KIND_OTHER), Icons.Rounded.Book, worded.count { kindKey(it.book.kind) == "other" }),
            ),
            kind, { kind = it }, Modifier.padding(top = 4.dp),
        )
        val counts = remember(kinded) { Finding.entries.associateWith { f -> kinded.count { f in it.findings } } }
        LazyColumn(Modifier.fillMaxSize()) {
            item(key = "\u0000head") {
                Column {
                    // What is worth a look, each with the number of books it holds; a tap shows those alone.
                    if (counts.values.any { it > 0 } || finding != null) FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Finding.entries.forEach { f ->
                            val count = counts[f] ?: 0
                            if (count == 0 && finding != f.name) return@forEach
                            val l = look(f)
                            val note = stringResource(l.note)
                            FilterChip(stringResource(l.label), SkUi.color(l.role), finding == f.name, { finding = if (finding == f.name) null else f.name }, icon = l.icon, count = count,
                                onLongClick = { SkToast.show(note, long = true) })
                        }
                    }
                    FlowRow(Modifier.padding(top = 8.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val readNote = stringResource(R.string.library_read_note)
                        val stopNote = stringResource(R.string.library_stop_note)
                        if (progress != null) {
                            // A run under way: what it is, and how far. A listing has no window; a reading and a run of renames have one, and the way back to it.
                            val reading = progress.run != LibraryIndex.Run.LISTING
                            Text(runTitle(progress.run) + (if (progress.total > 0) ": ${progress.done} / ${progress.total}" else " …"),
                                color = SkUi.color(SkRole.TEXT_BODY), fontSize = labelSp(), fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.CenterVertically))
                            if (reading) {
                                val showNote = stringResource(R.string.library_show_note)
                                SkPill(stringResource(R.string.library_show), opens = true, icon = Icons.Rounded.Plagiarism, iconTint = SkUi.color(SkRole.LIBRARY_READ_ICON),
                                    onLongClick = { SkToast.show(showNote, long = true) }) { LibraryIndex.window = true }
                            }
                            SkPill(stringResource(R.string.library_stop), icon = Icons.Rounded.Stop, iconTint = SkUi.color(SkRole.WARNING), onLongClick = { SkToast.show(stopNote, long = true) }) { LibraryIndex.stop() }
                        } else if (set && !LibraryIndex.listed) {
                            // The listing was called off, or failed: it is started again by hand.
                            val listNote = stringResource(R.string.library_list_note)
                            SkPill(stringResource(R.string.library_list), main = true, icon = Icons.Rounded.Plagiarism, iconTint = SkUi.color(SkRole.LIBRARY_READ_ICON),
                                onLongClick = { SkToast.show(listNote, long = true) }) { LibraryIndex.refresh(context) }
                        } else if (rows.isNotEmpty()) {
                            if (unread > 0) SkPill(stringResource(R.string.library_read, unread), main = true, icon = Icons.Rounded.Plagiarism, iconTint = SkUi.color(SkRole.LIBRARY_READ_ICON),
                                onLongClick = { SkToast.show(readNote, long = true) }) { ask = false }
                            else SkPill(stringResource(R.string.library_read_again), icon = Icons.Rounded.Plagiarism, iconTint = SkUi.color(SkRole.LIBRARY_READ_ICON),
                                onLongClick = { SkToast.show(readNote, long = true) }) { ask = true }
                            // The directory is listed again on a tap alone: after files were added, removed or renamed outside the app.
                            val listedAt = LibraryIndex.listedAt
                            val relistNote = stringResource(R.string.library_relist_note, if (listedAt > 0) remember(listedAt) { java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.ROOT).format(java.util.Date(listedAt)) } else "—")
                            SkPill(stringResource(R.string.library_relist), icon = Icons.Rounded.Refresh, iconTint = SkUi.color(SkRole.LIBRARY_READ_ICON),
                                onLongClick = { SkToast.show(relistNote, long = true) }) { LibraryIndex.refresh(context) }
                            if (proposals.isNotEmpty() && LibraryIndex.listed) {
                                val renameNote = stringResource(R.string.library_rename_note)
                                SkPill(stringResource(R.string.library_rename, proposals.size), opens = true, icon = Icons.Rounded.DriveFileRenameOutline, iconTint = SkUi.color(SkRole.LIBRARY_RENAME_ICON),
                                    onLongClick = { SkToast.show(renameNote, long = true) }) { renaming = true }
                            }
                        }
                    }
                }
            }
            // A word in place of the books is a part of the list too: so the head above comes back with a pull.
            when {
                !set -> item { ListNote(stringResource(R.string.place_unset, placeName(Place.LIBRARY)), warn = true) }
                rows.isEmpty() && LibraryIndex.listing -> item { ListNote(stringResource(R.string.library_listing)) }
                rows.isEmpty() && !LibraryIndex.listed -> item { ListNote(stringResource(R.string.library_unlisted)) }
                rows.isEmpty() -> item { ListNote(stringResource(R.string.library_empty)) }
                found.isEmpty() -> item { ListNote(stringResource(R.string.list_nothing_found)) }
                else -> items(found, key = { it.book.name }) { row -> LibraryRow(row); SkDivider() }
            }
        }
    }

    if (progress != null && progress.run != LibraryIndex.Run.LISTING && LibraryIndex.window) RunWindow(progress)

    if (renaming) RenameQuestion(proposals, remember(rows) { rows.mapTo(HashSet()) { it.book.name } }, { renaming = false }) { chosen -> renaming = false; LibraryIndex.rename(context, chosen) }
    LibraryIndex.renamed?.let { RenameReport(it) { LibraryIndex.renamed = null } }

    ask?.let { again ->
        SkDialog(
            onDismiss = { ask = null }, title = stringResource(R.string.library_read_title, if (again) rows.size else unread), icon = Icons.Rounded.Plagiarism, iconTint = SkUi.color(SkRole.LIBRARY_READ_ICON),
            buttons = {
                SkPill(stringResource(R.string.library_read_go), main = true, icon = Icons.Rounded.Plagiarism, iconTint = SkUi.color(SkRole.LIBRARY_READ_ICON)) { ask = null; LibraryIndex.read(context, again) }
                SkPill(stringResource(R.string.sk_cancel)) { ask = null }
            },
        ) { Text(stringResource(R.string.library_read_note)) }
    }
}

/** A name with the part that changes set off from the part that stays: [from] letters at its start and [to] at its end are the same in the old name and the new. */
@Composable
private fun changed(name: String, from: Int, to: Int): AnnotatedString = buildAnnotatedString {
    val rest = SpanStyle(color = SkUi.color(SkRole.LIST_SECONDARY))
    val part = SpanStyle(color = SkUi.color(SkRole.LIST_PRIMARY), fontWeight = FontWeight.Bold)
    val end = maxOf(from, name.length - to)
    withStyle(rest) { append(name.substring(0, from)) }
    withStyle(part) { append(name.substring(from, end)) }
    withStyle(rest) { append(name.substring(end)) }
}

/**
 * The question before a run of renames: every proposed change as "old name ⇒ new name", each
 * with its switch — all on at first; what 白い熊 is not sure of is switched off, and only the
 * rest is passed on to the reader. A new name that is taken cannot be chosen.
 */
@Composable
private fun RenameQuestion(proposals: List<Pair<String, String>>, names: Set<String>, onDismiss: () -> Unit, onGo: (List<Pair<String, String>>) -> Unit) {
    // A name is taken where a file has it already, or where two files would get it.
    val taken = remember(proposals, names) { val twice = proposals.groupingBy { it.second }.eachCount(); proposals.filter { it.second in names || (twice[it.second] ?: 0) > 1 }.mapTo(HashSet()) { it.first } }
    var off by remember { mutableStateOf(emptySet<String>()) }
    val chosen = proposals.filter { it.first !in taken && it.first !in off }
    SkDialog(
        onDismiss = onDismiss, title = stringResource(R.string.rename_title, chosen.size, proposals.size), icon = Icons.Rounded.DriveFileRenameOutline, iconTint = SkUi.color(SkRole.LIBRARY_RENAME_ICON), wide = true,
        pinned = {
            Text(stringResource(R.string.rename_text))
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.rename_open), color = SkUi.color(SkRole.TEXT_NOTE), fontSize = noteSp())
            Row(Modifier.padding(top = 8.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SkPill(stringResource(R.string.rename_all)) { off = emptySet() }
                SkPill(stringResource(R.string.rename_none)) { off = proposals.mapTo(HashSet()) { it.first } }
            }
            SkDivider()
        },
        buttons = {
            SkPill(stringResource(R.string.rename_go, chosen.size), main = true, enabled = chosen.isNotEmpty(), icon = Icons.Rounded.DriveFileRenameOutline, iconTint = SkUi.color(SkRole.LIBRARY_RENAME_ICON)) { onGo(chosen) }
            SkPill(stringResource(R.string.sk_cancel), onClick = onDismiss)
        },
    ) {
        proposals.forEach { (old, new) ->
            val free = old !in taken
            val from = old.commonPrefixWith(new).length
            val to = minOf(old.commonSuffixWith(new).length, old.length - from, new.length - from)
            Row(Modifier.fillMaxWidth().clickable(enabled = free, role = Role.Switch) { off = if (old in off) off - old else off + old }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                SkSwitch(free && old !in off, null, enabled = free, small = true)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(changed(old, from, to), fontSize = noteSp(), fontFamily = FontFamily.Monospace)
                    Text(buildAnnotatedString { withStyle(SpanStyle(color = SkUi.color(SkRole.ACCENT), fontWeight = FontWeight.Bold)) { append("⇒ ") }; append(changed(new, from, to)) }, fontSize = noteSp(), fontFamily = FontFamily.Monospace)
                    if (!free) Text(stringResource(R.string.rename_taken), color = SkUi.color(SkRole.TEXT_UNSET), fontSize = noteSp())
                }
            }
            SkDivider()
        }
    }
}

/** Why the reader did not rename a file, in the app's words. */
@Composable
internal fun renameReason(reason: String): String = when {
    reason == LibraryIndex.SILENT -> stringResource(R.string.rename_r_silent)
    reason == LibraryIndex.STOPPED -> stringResource(R.string.rename_r_stopped)
    reason == "automation disabled" -> stringResource(R.string.rename_r_disabled)
    reason.startsWith("caller") -> stringResource(R.string.rename_r_caller)
    reason == "bad_name" -> stringResource(R.string.rename_r_bad_name)
    reason == "not_found" -> stringResource(R.string.rename_r_not_found)
    reason == "exists" -> stringResource(R.string.rename_r_exists)
    reason == "listed" -> stringResource(R.string.rename_r_listed)
    reason == "open" -> stringResource(R.string.rename_r_open)
    reason == "busy" -> stringResource(R.string.rename_r_busy)
    else -> stringResource(R.string.rename_r_failed, reason.removePrefix("failed:"))
}

/** How a run of renames ended, file by file: first what was not renamed, and why; then what was, with what the reader carried over. */
@Composable
private fun RenameReport(all: List<LibraryIndex.Renamed>, onDismiss: () -> Unit) {
    val failed = all.filter { it.reason != null }
    val done = all.filter { it.reason == null }
    SkDialog(
        onDismiss = onDismiss, title = stringResource(R.string.rename_done, done.size, failed.size), icon = Icons.Rounded.DriveFileRenameOutline, iconTint = SkUi.color(SkRole.LIBRARY_RENAME_ICON),
        wide = true, warns = failed.isNotEmpty(),
        buttons = { SkPill(stringResource(R.string.sk_ok), main = true, onClick = onDismiss) },
    ) {
        failed.forEach { r ->
            Text(r.old, color = SkUi.color(SkRole.LIST_PRIMARY), fontSize = noteSp(), fontFamily = FontFamily.Monospace, modifier = Modifier.padding(top = 8.dp))
            Text(renameReason(r.reason.orEmpty()), color = SkUi.color(SkRole.TEXT_UNSET), fontSize = noteSp(), modifier = Modifier.padding(bottom = 8.dp))
            SkDivider()
        }
        done.forEach { r ->
            val from = r.old.commonPrefixWith(r.new).length
            val to = minOf(r.old.commonSuffixWith(r.new).length, r.old.length - from, r.new.length - from)
            Text(changed(r.old, from, to), fontSize = noteSp(), fontFamily = FontFamily.Monospace, modifier = Modifier.padding(top = 8.dp))
            Text(buildAnnotatedString { withStyle(SpanStyle(color = SkUi.color(SkRole.ACCENT), fontWeight = FontWeight.Bold)) { append("⇒ ") }; append(changed(r.new, from, to)) }, fontSize = noteSp(), fontFamily = FontFamily.Monospace)
            val said = when {
                r.late -> stringResource(R.string.rename_late)
                !r.known -> stringResource(R.string.rename_nothing_kept)
                else -> stringResource(R.string.rename_carried, r.moved.joinToString(", ").ifEmpty { "—" })
            }
            Text(said, color = SkUi.color(SkRole.TEXT_NOTE), fontSize = noteSp(), modifier = Modifier.padding(bottom = 8.dp))
            SkDivider()
        }
    }
}

/** What a run is called: the listing, the reading, the renaming. */
@Composable
private fun runTitle(run: LibraryIndex.Run): String = stringResource(when (run) {
    LibraryIndex.Run.LISTING -> R.string.library_run_listing
    LibraryIndex.Run.READING -> R.string.library_run_reading
    LibraryIndex.Run.RENAMING -> R.string.library_run_renaming
})

/**
 * The window of a reading or of a run of renames under way: the book it is at, how many are done
 * of how many, and how long it has taken. "Cancel" stops the run after the book it is at; "Hide"
 * closes the window and lets it go on.
 */
@Composable
private fun RunWindow(progress: LibraryIndex.Progress) {
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(progress.started) { while (true) { now = System.currentTimeMillis(); delay(500) } }
    val seconds = maxOf(0L, (now - progress.started) / 1000)
    val naming = progress.run == LibraryIndex.Run.RENAMING
    SkDialog(
        onDismiss = { LibraryIndex.window = false }, title = runTitle(progress.run),
        icon = if (naming) Icons.Rounded.DriveFileRenameOutline else Icons.Rounded.Plagiarism, iconTint = SkUi.color(if (naming) SkRole.LIBRARY_RENAME_ICON else SkRole.LIBRARY_READ_ICON),
        buttons = {
            SkPill(stringResource(R.string.sk_cancel), icon = Icons.Rounded.Stop, iconTint = SkUi.color(SkRole.WARNING)) { LibraryIndex.stop() }
            SkPill(stringResource(R.string.library_hide), main = true) { LibraryIndex.window = false }
        },
    ) {
        Text("${progress.done} / ${progress.total}", fontSize = (SkUi.size(SkSize.LABEL_SIZE) + 4).sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        // The bar: the part done in the accent, inside a frame of the field's colour.
        val shape = RoundedCornerShape(50)
        Box(Modifier.fillMaxWidth().height(10.dp).border(SkUi.dp(SkSize.PILL_REGULAR), SkUi.color(SkRole.FIELD_FRAME), shape).clip(shape)) {
            Box(Modifier.fillMaxWidth((progress.done.toFloat() / maxOf(1, progress.total)).coerceIn(0f, 1f)).height(10.dp).background(SkUi.color(SkRole.ACCENT)))
        }
        Spacer(Modifier.height(8.dp))
        // The book the reading is at; the height is kept, so that the window does not jump from name to name.
        Text(progress.name, fontSize = noteSp(), fontFamily = FontFamily.Monospace, minLines = 3, maxLines = 3, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.library_run_time, seconds / 60, seconds % 60), color = SkUi.color(SkRole.TEXT_NOTE), fontSize = noteSp())
        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.library_run_note), color = SkUi.color(SkRole.TEXT_NOTE), fontSize = noteSp())
    }
}

/**
 * A book of the library: its icon in the colour of its kind, the title and the authors of its
 * name, the tags and the year, and under them what is worth a look — with the file's own
 * metadata where that is not what the name says.
 */
@Composable
private fun LibraryRow(row: LibraryIndex.Row) {
    val context = LocalContext.current
    val book = row.book
    val named = book.named
    val gone = stringResource(R.string.made_gone, placeName(Place.LIBRARY))
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button) {
        val address = LibraryIndex.uri(book.name)
        if (address == null) SkToast.show(gone, long = true) else Incoming.take(context, address, origin = Place.LIBRARY)
    }.padding(vertical = 6.dp)) {
        when (book.kind) {
            BookKind.PDF -> RowIcon(Icons.Rounded.PictureAsPdf, SkUi.color(SkRole.KIND_PDF))
            BookKind.EPUB -> RowIcon(Icons.AutoMirrored.Rounded.MenuBook, SkUi.color(SkRole.KIND_EPUB))
            else -> RowIcon(Icons.Rounded.Book, SkUi.color(SkRole.KIND_OTHER))
        }
        Column(Modifier.weight(1f)) {
            Text(named?.title?.takeIf { it.isNotBlank() } ?: book.name, color = SkUi.color(SkRole.LIST_PRIMARY), fontSize = labelSp(), fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (named != null && named.authors.isNotEmpty()) Text(named.authors.joinToString(" & "), color = SkUi.color(SkRole.LIST_SECONDARY), fontSize = noteSp(), maxLines = 2, overflow = TextOverflow.Ellipsis)
            val line = listOfNotNull(named?.year?.toString(), named?.tags?.takeIf { it.isNotEmpty() }?.joinToString(", "), book.kind?.label?.takeIf { book.kind != BookKind.PDF && book.kind != BookKind.EPUB }).joinToString("  ·  ")
            if (line.isNotEmpty()) Text(line, color = SkUi.color(SkRole.LIST_SECONDARY), fontSize = noteSp(), maxLines = 2, overflow = TextOverflow.Ellipsis)
            row.findings.forEach { f ->
                val l = look(f)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(l.icon, null, tint = SkUi.color(l.role), modifier = Modifier.size(14.dp))
                    Text(" " + stringResource(l.label), color = SkUi.color(l.role), fontSize = noteSp(), fontWeight = FontWeight.Bold)
                }
                // The file's own metadata where the name says something else.
                val inner = book.inner
                val inside = when {
                    inner == null -> null
                    f == Finding.DIFFERS -> listOf(inner.title.ifBlank { "—" }, inner.authors.joinToString(" & ").ifBlank { "—" }).joinToString("  ·  ")
                    f == Finding.TAGS -> inner.tags.joinToString(", ").ifBlank { "—" }
                    else -> null
                }
                if (inside != null) Text(stringResource(R.string.library_inside, inside), color = SkUi.color(SkRole.LIST_SECONDARY), fontSize = noteSp(), maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** A word in place of a list that has nothing to show, or above one. */
@Composable
internal fun ListNote(text: String, warn: Boolean = false) {
    Text(text, color = SkUi.color(if (warn) SkRole.TEXT_UNSET else SkRole.TEXT_NOTE), fontSize = noteSp(), modifier = Modifier.padding(top = 10.dp))
}
