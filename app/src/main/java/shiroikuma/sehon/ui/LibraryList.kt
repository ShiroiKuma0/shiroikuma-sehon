package shiroikuma.sehon.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Difference
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.PersonOff
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Plagiarism
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.NewLabel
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
import shiroikuma.sehon.core.library.BookFix
import shiroikuma.sehon.core.library.Finding
import shiroikuma.sehon.core.library.LibraryBook
import shiroikuma.sehon.core.library.LibraryCheck
import shiroikuma.sehon.core.library.ReaderNames
import shiroikuma.sehon.core.library.Inner
import shiroikuma.sehon.core.meta.BookMeta
import shiroikuma.sehon.core.meta.FileName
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
import shiroikuma.sehon.sk.SkTextField
import shiroikuma.sehon.sk.SkToast
import shiroikuma.sehon.sk.SkUi
import shiroikuma.sehon.sk.labelSp
import shiroikuma.sehon.sk.noteSp
import shiroikuma.sehon.store.LibraryIndex
import shiroikuma.sehon.store.Place
import shiroikuma.sehon.store.SetFlag
import shiroikuma.sehon.store.SetText
import shiroikuma.sehon.store.Settings

/** How a finding is shown: its name, what it means (said on a long hold), its colour and its icon. */
private class FindingLook(val label: Int, val note: Int, val role: SkRole, val icon: ImageVector)

private fun look(finding: Finding): FindingLook = when (finding) {
    Finding.DIFFERS -> FindingLook(R.string.find_differs, R.string.find_differs_note, SkRole.FIND_DIFFERS, Icons.Rounded.Difference)
    Finding.NOBODY -> FindingLook(R.string.find_nobody, R.string.find_nobody_note, SkRole.FIND_NOBODY, Icons.Rounded.PersonOff)
    Finding.TAGS -> FindingLook(R.string.find_tags, R.string.find_tags_note, SkRole.FIND_TAGS, Icons.Rounded.Sell)
    Finding.VARIANT -> FindingLook(R.string.find_variant, R.string.find_variant_note, SkRole.FIND_VARIANT, Icons.Rounded.People)
    Finding.RESTRICTED -> FindingLook(R.string.find_restricted, R.string.find_restricted_note, SkRole.FIND_RESTRICTED, Icons.Rounded.Lock)
    Finding.LOCKED -> FindingLook(R.string.find_locked, R.string.find_locked_note, SkRole.FIND_LOCKED, Icons.Rounded.Key)
    Finding.UNREADABLE -> FindingLook(R.string.find_unreadable, R.string.find_unreadable_note, SkRole.FIND_UNREADABLE, Icons.Rounded.BrokenImage)
    Finding.LOOSE -> FindingLook(R.string.find_loose, R.string.find_loose_note, SkRole.FIND_LOOSE, Icons.Rounded.DriveFileRenameOutline)
    Finding.OVERSIZED -> FindingLook(R.string.find_oversized, R.string.find_oversized_note, SkRole.LIBRARY_OVERSIZED, Icons.Rounded.ContentCut)
}

private fun kindKey(kind: BookKind?): String = when (kind) { BookKind.PDF -> "pdf"; BookKind.EPUB -> "epub"; BookKind.DJVU -> "djvu"; else -> "other" }

/**
 * The library: every book of the Library directory, from its name — narrowed by words, by the
 * kind of file, and by what is worth a look. "Read metadata" opens the books and reads the
 * metadata they carry; after it, the list knows where a file and its name disagree. A tap opens
 * a book for editing. The search field stays in place; the chips and the pills are the head of
 * the list and give way to the books. A chip or a pill, held, says what it is for.
 *
 * "Select", or a long hold on a book, starts choosing: a tap then marks a book, and a line that
 * stays in place above the list says how many are marked and deletes them — after a question
 * that names every file.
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
    val unread = remember(rows) { rows.count { LibraryIndex.unread(it.book) } }
    // The names the app would correct, among the books shown; the question about them, once asked for.
    val proposals = remember(found) { found.mapNotNull { r -> r.proposal?.let { r.book.name to it } } }
    var renaming by remember { mutableStateOf(false) }
    // The PDFs, among the books shown, whose name carries tags their metadata lacks; the question about them.
    val untagged = remember(found) { found.filter { it.tags.isNotEmpty() } }
    var tagging by remember { mutableStateOf(false) }
    // Choosing books: the names marked, and the question before they are deleted. A name that has left the list is no longer marked.
    var selecting by rememberSaveable { mutableStateOf(false) }
    var marked by remember { mutableStateOf(emptySet<String>()) }
    var deleting by remember { mutableStateOf(false) }
    val picked = remember(marked, rows) { if (marked.isEmpty()) emptyList() else rows.map { it.book.name }.filter { it in marked } }
    BackHandler(selecting) { selecting = false; marked = emptySet() }
    // Setting many books right at once: the books marked, or — where the list is narrowed — the books shown.
    var fixing by remember { mutableStateOf(false) }
    val narrowed = finding != null || kind != null || words.isNotEmpty()
    val fixRows = remember(selecting, marked, found, rows) { if (selecting) rows.filter { it.book.name in marked } else found }
    val fixMany = stringResource(R.string.library_fix_many, FIX_LIMIT)
    val fixNote = stringResource(R.string.library_fix_note)
    // Repairing EPUBs: the ones marked, or — where the chip of the oversized pages is on — the ones shown.
    var repairing by remember { mutableStateOf(false) }
    val repairRows = remember(selecting, marked, found, rows) { (if (selecting) rows.filter { it.book.name in marked } else found).filter { it.book.kind == BookKind.EPUB } }
    val repairNote = stringResource(R.string.library_repair_note)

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
                FilterState("djvu", stringResource(R.string.kind_djvu), SkUi.color(SkRole.KIND_DJVU), Icons.Rounded.Collections, worded.count { it.book.kind == BookKind.DJVU }),
                FilterState("other", stringResource(R.string.kind_other), SkUi.color(SkRole.KIND_OTHER), Icons.Rounded.Book, worded.count { kindKey(it.book.kind) == "other" }),
            ).filter { it.count > 0 || it.key != "djvu" },
            kind, { kind = it }, Modifier.padding(top = 4.dp),
        )
        // While books are chosen, this line stays in place above the list: how many, and what is done with them.
        if (selecting) FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val deleteNote = stringResource(R.string.library_delete_note)
            val allNote = stringResource(R.string.library_select_all_note)
            Text(stringResource(R.string.library_selected, picked.size), color = SkUi.color(SkRole.TEXT_BODY), fontSize = labelSp(), fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.CenterVertically))
            SkPill(stringResource(R.string.library_delete, picked.size), icon = Icons.Rounded.DeleteForever, destructive = true, enabled = picked.isNotEmpty() && progress == null && LibraryIndex.listed,
                onLongClick = { SkToast.show(deleteNote, long = true) }) { deleting = true }
            SkPill(stringResource(R.string.library_fix, picked.size), opens = true, icon = Icons.Rounded.AutoFixHigh, iconTint = SkUi.color(SkRole.LIBRARY_FIX_ICON), enabled = picked.isNotEmpty() && progress == null && LibraryIndex.listed,
                onLongClick = { SkToast.show(fixNote, long = true) }) { if (picked.size > FIX_LIMIT) SkToast.show(fixMany, long = true) else fixing = true }
            if (repairRows.isNotEmpty()) SkPill(stringResource(R.string.library_repair, repairRows.size), opens = true, icon = Icons.Rounded.ContentCut, iconTint = SkUi.color(SkRole.LIBRARY_OVERSIZED), enabled = progress == null && LibraryIndex.listed,
                onLongClick = { SkToast.show(repairNote, long = true) }) { if (repairRows.size > FIX_LIMIT) SkToast.show(fixMany, long = true) else repairing = true }
            SkPill(stringResource(R.string.library_select_all, found.size), icon = Icons.Rounded.Checklist, iconTint = SkUi.color(SkRole.LIBRARY_SELECT_ICON), enabled = found.isNotEmpty(),
                onLongClick = { SkToast.show(allNote, long = true) }) { marked = marked + found.map { it.book.name } }
            SkPill(stringResource(R.string.library_select_end)) { selecting = false; marked = emptySet() }
        }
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
                            FilterChip(stringResource(l.label), SkUi.color(l.role), finding == f.name, { finding = if (finding == f.name) null else f.name }, icon = l.icon, count = count, wraps = true,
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
                            if (untagged.isNotEmpty() && LibraryIndex.listed) {
                                val tagsNote = stringResource(R.string.library_tags_note)
                                SkPill(stringResource(R.string.library_tags, untagged.size), opens = true, icon = Icons.Rounded.NewLabel, iconTint = SkUi.color(SkRole.FIND_TAGS),
                                    onLongClick = { SkToast.show(tagsNote, long = true) }) { tagging = true }
                            }
                            if (!selecting) {
                                val selectNote = stringResource(R.string.library_select_note)
                                SkPill(stringResource(R.string.library_select), icon = Icons.Rounded.Checklist, iconTint = SkUi.color(SkRole.LIBRARY_SELECT_ICON),
                                    onLongClick = { SkToast.show(selectNote, long = true) }) { selecting = true }
                            }
                            if (!selecting && narrowed && found.isNotEmpty() && LibraryIndex.listed) {
                                SkPill(stringResource(R.string.library_fix, found.size), opens = true, icon = Icons.Rounded.AutoFixHigh, iconTint = SkUi.color(SkRole.LIBRARY_FIX_ICON),
                                    onLongClick = { SkToast.show(fixNote, long = true) }) { if (found.size > FIX_LIMIT) SkToast.show(fixMany, long = true) else fixing = true }
                            }
                            if (!selecting && finding == Finding.OVERSIZED.name && repairRows.isNotEmpty() && LibraryIndex.listed) {
                                SkPill(stringResource(R.string.library_repair, repairRows.size), opens = true, icon = Icons.Rounded.ContentCut, iconTint = SkUi.color(SkRole.LIBRARY_OVERSIZED),
                                    onLongClick = { SkToast.show(repairNote, long = true) }) { if (repairRows.size > FIX_LIMIT) SkToast.show(fixMany, long = true) else repairing = true }
                            }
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
                else -> items(found, key = { it.book.name }) { row ->
                    val name = row.book.name
                    LibraryRow(row, if (selecting) name in marked else null, { marked = if (name in marked) marked - name else marked + name }) { selecting = true; marked = marked + name }
                    SkDivider()
                }
            }
        }
    }

    if (progress != null && progress.run != LibraryIndex.Run.LISTING && LibraryIndex.window) RunWindow(progress)

    if (renaming) RenameQuestion(proposals, remember(rows) { rows.mapTo(HashSet()) { it.book.name } }, { renaming = false }) { chosen -> renaming = false; LibraryIndex.rename(context, chosen) }
    LibraryIndex.renamed?.let { RenameReport(it) { LibraryIndex.renamed = null } }
    if (fixing) FixQuestion(fixRows, remember(rows) { rows.mapTo(HashSet()) { it.book.name } }, remember(rows) { LibraryCheck.spellings(rows.map { it.book }) }, { fixing = false }) { items -> fixing = false; selecting = false; marked = emptySet(); LibraryIndex.fix(context, items) }
    LibraryIndex.fixed?.let { FixReport(it) { LibraryIndex.fixed = null } }
    if (repairing) RepairQuestion(repairRows, { repairing = false }) { chosen -> repairing = false; selecting = false; marked = emptySet(); LibraryIndex.repair(context, chosen) }
    LibraryIndex.repaired?.let { RepairReport(it) { LibraryIndex.repaired = null } }
    if (tagging) TagsQuestion(untagged, { tagging = false }) { chosen -> tagging = false; LibraryIndex.addTags(context, chosen) }
    LibraryIndex.tagged?.let { TagsReport(it) { LibraryIndex.tagged = null } }

    if (deleting) DeleteQuestion(picked, { deleting = false }) { deleting = false; selecting = false; marked = emptySet(); LibraryIndex.delete(context, picked) }
    // How a deletion ended: a word where every file is gone, a window where the directory kept some.
    val deleted = LibraryIndex.deleted
    val deletedSaid = deleted?.takeIf { it.failed.isEmpty() }?.let { stringResource(R.string.library_deleted, it.done.size) }
    LaunchedEffect(deleted) { if (deletedSaid != null) { SkToast.show(deletedSaid, long = true); LibraryIndex.deleted = null } }
    deleted?.takeIf { it.failed.isNotEmpty() }?.let { d ->
        SkDialog(
            onDismiss = { LibraryIndex.deleted = null }, title = stringResource(R.string.delete_failed_title, d.failed.size), icon = Icons.Rounded.DeleteForever, warns = true,
            buttons = { SkPill(stringResource(R.string.sk_ok), main = true) { LibraryIndex.deleted = null } },
        ) {
            Text(stringResource(R.string.delete_failed_text))
            Spacer(Modifier.height(8.dp))
            d.failed.forEach { Text(it, fontFamily = FontFamily.Monospace, fontSize = noteSp(), modifier = Modifier.padding(bottom = 6.dp)) }
            if (d.done.isNotEmpty()) Text(stringResource(R.string.library_deleted, d.done.size), color = SkUi.color(SkRole.TEXT_NOTE), fontSize = noteSp())
        }
    }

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

/**
 * The question before files are deleted: how many, what that means for the reader, and every
 * name. "Cancel" is the thick pill; the files go only on the red one.
 */
@Composable
private fun DeleteQuestion(names: List<String>, onDismiss: () -> Unit, onGo: () -> Unit) {
    SkDialog(
        onDismiss = onDismiss, title = stringResource(R.string.delete_title, names.size), icon = Icons.Rounded.DeleteForever, warns = true, wide = true,
        pinned = {
            Text(stringResource(R.string.delete_text))
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.delete_reader), color = SkUi.color(SkRole.TEXT_NOTE), fontSize = noteSp())
            Spacer(Modifier.height(8.dp))
            SkDivider()
        },
        buttons = {
            SkPill(stringResource(R.string.delete_go, names.size), icon = Icons.Rounded.DeleteForever, destructive = true, enabled = names.isNotEmpty(), onClick = onGo)
            SkPill(stringResource(R.string.sk_cancel), main = true, onClick = onDismiss)
        },
    ) {
        names.forEach { Text(it, fontFamily = FontFamily.Monospace, fontSize = noteSp(), modifier = Modifier.padding(vertical = 6.dp)); SkDivider() }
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

/** The longest run of letters two texts share in order: for each text, which of its letters are part of it. */
private fun shared(a: String, b: String): Pair<BooleanArray, BooleanArray> {
    val inA = BooleanArray(a.length); val inB = BooleanArray(b.length)
    if (a.isEmpty() || b.isEmpty() || a.length.toLong() * b.length > 90_000L) return inA to inB
    val table = Array(a.length + 1) { IntArray(b.length + 1) }
    for (i in a.length - 1 downTo 0) for (j in b.length - 1 downTo 0) table[i][j] = if (a[i] == b[j]) table[i + 1][j + 1] + 1 else maxOf(table[i + 1][j], table[i][j + 1])
    var i = 0; var j = 0
    while (i < a.length && j < b.length) when {
        a[i] == b[j] -> { inA[i] = true; inB[j] = true; i++; j++ }
        table[i + 1][j] >= table[i][j + 1] -> i++
        else -> j++
    }
    return inA to inB
}

/**
 * A rename in one line, "old ⇒ new": what changes is bold, and a long stretch that stays the
 * same — the authors and numbers behind a title, the title before the numbers — is cut short,
 * so that the line can be taken in at a glance. The whole names are flashed on a long hold.
 */
@Composable
private fun renameLine(old: String, new: String): AnnotatedString {
    val rest = SpanStyle(color = SkUi.color(SkRole.LIST_SECONDARY))
    val part = SpanStyle(color = SkUi.color(SkRole.LIST_PRIMARY), fontWeight = FontWeight.Bold)
    val arrow = SpanStyle(color = SkUi.color(SkRole.ACCENT), fontWeight = FontWeight.Bold)
    return remember(old, new, rest, part, arrow) {
        val from = old.commonPrefixWith(new).length
        val to = minOf(old.commonSuffixWith(new).length, old.length - from, new.length - from)
        val head = old.substring(0, from)
        val tail = old.substring(old.length - to)
        val (inOld, inNew) = shared(old.substring(from, old.length - to), new.substring(from, new.length - to))
        val tailShown = if (tail.length > 14) tail.take(12) + "…" else tail
        buildAnnotatedString {
            fun side(name: String, kept: BooleanArray, headShown: String) {
                withStyle(rest) { append(headShown) }
                kept.forEachIndexed { k, same -> withStyle(if (same) rest else part) { append(name[from + k]) } }
                withStyle(rest) { append(tailShown) }
            }
            side(old, inOld, if (head.length > 28) head.take(18) + "…" + head.takeLast(8) else head)
            withStyle(arrow) { append("  ⇒  ") }
            side(new, inNew, if (head.length > 12) "…" + head.takeLast(8) else head)
        }
    }
}

/**
 * The question before a run of renames, the size of the page: every proposed change in one
 * line, "old ⇒ new" with what changes in bold, each with its switch — all on at first (白い熊,
 * 2026-12-28: "each book in one line with old name => new name (changes in bold) so we can leaf
 * through all of them quickly … All should be preselected."). What 白い熊 is not sure of is
 * switched off, and only the rest is passed on to the reader. A new name that is taken cannot
 * be chosen.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RenameQuestion(proposals: List<Pair<String, String>>, names: Set<String>, onDismiss: () -> Unit, onGo: (List<Pair<String, String>>) -> Unit) {
    // A name is taken where a file has it already, or where two files would get it.
    val taken = remember(proposals, names) { val twice = proposals.groupingBy { it.second }.eachCount(); proposals.filter { it.second in names || (twice[it.second] ?: 0) > 1 }.mapTo(HashSet()) { it.first } }
    var off by remember { mutableStateOf(emptySet<String>()) }
    // What 白い熊 書籍閲覧 would refuse is off, and is tried only where 白い熊 switches it on.
    val reader = LocalContext.current.let { context -> remember { LibraryIndex.readerBuild(context) } }
    val doubts = remember(proposals) { proposals.mapNotNull { (old, new) -> ReaderNames.doubt(old, new, reader)?.let { old to it } }.toMap() }
    var forced by remember { mutableStateOf(emptySet<String>()) }
    fun on(old: String) = old !in taken && if (old in doubts) old in forced else old !in off
    val chosen = proposals.filter { on(it.first) }
    SkDialog(
        onDismiss = onDismiss, title = stringResource(R.string.rename_title, chosen.size, proposals.size), icon = Icons.Rounded.DriveFileRenameOutline, iconTint = SkUi.color(SkRole.LIBRARY_RENAME_ICON), page = true,
        buttons = {
            SkPill(stringResource(R.string.rename_all)) { off = emptySet() }
            SkPill(stringResource(R.string.rename_none)) { off = proposals.mapTo(HashSet()) { it.first }; forced = emptySet() }
            SkPill(stringResource(R.string.rename_go, chosen.size), main = true, enabled = chosen.isNotEmpty(), icon = Icons.Rounded.DriveFileRenameOutline, iconTint = SkUi.color(SkRole.LIBRARY_RENAME_ICON)) { onGo(chosen) }
            SkPill(stringResource(R.string.sk_cancel), onClick = onDismiss)
        },
    ) {
        // What the run does is said once, above the list, and goes up with it.
        Text(stringResource(R.string.rename_text), color = SkUi.color(SkRole.TEXT_NOTE), fontSize = noteSp())
        Text(stringResource(R.string.rename_open) + " " + stringResource(R.string.rename_hold), color = SkUi.color(SkRole.TEXT_NOTE), fontSize = noteSp())
        Spacer(Modifier.height(6.dp))
        SkDivider()
        proposals.forEach { (old, new) ->
            val free = old !in taken
            Row(
                Modifier.fillMaxWidth().combinedClickable(enabled = free, role = Role.Switch, onLongClick = { SkToast.show("$old\n⇒ $new", long = true) }) {
                    if (old in doubts) forced = if (old in forced) forced - old else forced + old else off = if (old in off) off - old else off + old
                }.padding(vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SkSwitch(on(old), null, enabled = free, small = true)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(renameLine(old, new), fontSize = noteSp(), fontFamily = FontFamily.Monospace)
                    if (!free) Text(stringResource(R.string.rename_taken), color = SkUi.color(SkRole.TEXT_UNSET), fontSize = noteSp())
                    else doubts[old]?.let { Text(doubtNote(it) + " " + stringResource(R.string.rename_d_try), color = SkUi.color(SkRole.TEXT_UNSET), fontSize = noteSp()) }
                }
            }
            SkDivider()
        }
    }
}

/**
 * The question before tags are added to many PDFs, the size of the page: each book in one line —
 * its title and authors, the tags its metadata has, and after "⇒ +" the tags of its name that
 * are added, in bold. All are switched on at first; only those left on are written.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TagsQuestion(rows: List<LibraryIndex.Row>, onDismiss: () -> Unit, onGo: (List<String>) -> Unit) {
    var off by remember { mutableStateOf(emptySet<String>()) }
    val chosen = rows.map { it.book.name }.filter { it !in off }
    val rest = SpanStyle(color = SkUi.color(SkRole.LIST_SECONDARY))
    val part = SpanStyle(color = SkUi.color(SkRole.LIST_PRIMARY), fontWeight = FontWeight.Bold)
    val arrow = SpanStyle(color = SkUi.color(SkRole.ACCENT), fontWeight = FontWeight.Bold)
    SkDialog(
        onDismiss = onDismiss, title = stringResource(R.string.tags_title, chosen.size, rows.size), icon = Icons.Rounded.NewLabel, iconTint = SkUi.color(SkRole.FIND_TAGS), page = true,
        buttons = {
            SkPill(stringResource(R.string.rename_all)) { off = emptySet() }
            SkPill(stringResource(R.string.rename_none)) { off = rows.mapTo(HashSet()) { it.book.name } }
            SkPill(stringResource(R.string.tags_go, chosen.size), main = true, enabled = chosen.isNotEmpty(), icon = Icons.Rounded.NewLabel, iconTint = SkUi.color(SkRole.FIND_TAGS)) { onGo(chosen) }
            SkPill(stringResource(R.string.sk_cancel), onClick = onDismiss)
        },
    ) {
        Text(stringResource(R.string.tags_text), color = SkUi.color(SkRole.TEXT_NOTE), fontSize = noteSp())
        Text(stringResource(R.string.tags_open) + " " + stringResource(R.string.tags_hold), color = SkUi.color(SkRole.TEXT_NOTE), fontSize = noteSp())
        Spacer(Modifier.height(6.dp))
        SkDivider()
        rows.forEach { row ->
            val name = row.book.name
            val named = row.book.named
            val head = listOfNotNull(named?.title?.takeIf { it.isNotBlank() }, named?.authors?.takeIf { it.isNotEmpty() }?.joinToString(" & ")?.let { "($it)" }).joinToString(" ").ifEmpty { name }
            Row(
                Modifier.fillMaxWidth().combinedClickable(role = Role.Switch, onLongClick = { SkToast.show(name, long = true) }) { off = if (name in off) off - name else off + name }.padding(vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SkSwitch(name !in off, null, small = true)
                Spacer(Modifier.width(10.dp))
                Text(buildAnnotatedString {
                    withStyle(part.copy(fontWeight = FontWeight.Normal)) { append(if (head.length > 44) head.take(43) + "…" else head) }
                    withStyle(rest) { append("  " + (row.book.inner?.tags?.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: "—")) }
                    withStyle(arrow) { append("  ⇒ + ") }
                    withStyle(part) { append(row.tags.joinToString(", ")) }
                }, fontSize = noteSp(), modifier = Modifier.weight(1f))
            }
            SkDivider()
        }
    }
}

/** The most books one page of fixes takes: every line is laid out at once. */
private const val FIX_LIMIT = 600

/** One line of the page of fixes: the book, what is proposed for it, the name that gives, and whether its metadata would be written. */
private class FixLine(val row: LibraryIndex.Row, val meta: BookMeta, val name: String, val write: Boolean, val writable: Boolean)

/** A proposal in a few words: "Title; Subtitle (Authors) year tags". */
private fun said(meta: BookMeta): String =
    (FileName.title(meta).ifEmpty { "—" } + " (" + meta.authors.joinToString(" & ").ifEmpty { "—" } + ") " + (meta.year?.toString() ?: "—") + " " + meta.tags.joinToString(", ")).trim()

/**
 * The question before many books are set right, the size of the page: each book in one line —
 * "old name ⇒ new name" with what changes in bold, or, where the name stays, the name and the
 * metadata that goes into the file. Every line that changes something is switched on at first.
 * A tap on a line opens its proposal for editing — title, authors, year, tags — and the line
 * shows what the edit gives (白い熊, 2026-12-28: "a bulk rename dialog where we can also click
 * individual lines and fix the metadata"); the switch leaves a book out. Only what is left on
 * is done: the metadata is written into the file, then the reader renames it.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FixQuestion(rows: List<LibraryIndex.Row>, names: Set<String>, spellings: List<LibraryCheck.Spelling>, onDismiss: () -> Unit, onGo: (List<LibraryIndex.FixItem>) -> Unit) {
    val prefix = Settings.value(SetText.NAME_PREFIX)
    val table = Settings.languages
    val otherwise = Settings.value(SetText.NAME_OTHERWISE)
    val articleLast = Settings.on(SetFlag.ARTICLE_LAST)
    val lower = Settings.on(SetFlag.SENTENCE_CASE)
    var edits by remember { mutableStateOf(emptyMap<String, BookMeta>()) }
    var off by remember { mutableStateOf(emptySet<String>()) }
    var editing by remember { mutableStateOf<String?>(null) }
    // The lines 白い熊 has edited one by one, the lines that are off by themselves and were switched on by hand, and the dialog that sets a value for all.
    var byHand by remember { mutableStateOf(emptySet<String>()) }
    var forced by remember { mutableStateOf(emptySet<String>()) }
    var settingAll by remember { mutableStateOf(false) }
    // The authors of this page that the library writes in several ways, and the one form chosen for each: null is what is plainly the same name alone.
    val mine = remember(rows, spellings) { val written = rows.flatMapTo(HashSet()) { it.book.named?.authors.orEmpty() }; spellings.filter { s -> s.forms.any { it.first in written } } }
    var forms by remember { mutableStateOf(emptyMap<Int, String>()) }
    var spelling by remember { mutableStateOf(false) }
    val spelled = remember(mine, forms) { mine.withIndex().flatMap { (i, s) -> forms[i]?.let { one -> s.forms.map { it.first to one } } ?: s.standard.map { it.key to it.value } }.toMap() }
    fun named(old: String, meta: BookMeta) = BookFix.name(old, meta, prefix, table, otherwise, articleLast)
    val lines = remember(rows, edits, spelled) {
        rows.map { r ->
            val meta = edits[r.book.name] ?: BookFix.propose(r.book, articleLast, lower, spelled)
            val writable = (r.book.kind?.keeps == true || r.book.kind == BookKind.EPUB) && r.book.state == Inner.READ
            FixLine(r, meta, named(r.book.name, meta), writable && BookFix.differs(r.book.inner, meta), writable)
        }
    }
    // A name is taken where another file has it, or where two books of the page would get it.
    val taken = remember(lines, names) {
        val moving = lines.filter { it.name != it.row.book.name }
        val twice = moving.groupingBy { it.name }.eachCount()
        moving.filter { it.name in names || (twice[it.name] ?: 0) > 1 }.mapTo(HashSet()) { it.row.book.name }
    }
    // A book whose author is still unknown is never proposed (白い熊, 2026-12-28: "definitely never propose to 'Fix' with author 'Unknown'"):
    // its line is off, and goes on only where 白い熊 has edited it or switches it on — the rest is then fixed, and no stand-in is written.
    fun nameless(l: FixLine) = BookFix.nobody(l.meta.authors) && l.row.book.name !in byHand
    // A new name 白い熊 書籍閲覧 would refuse is off as well, and tried only on 白い熊's word.
    val reader = LocalContext.current.let { context -> remember { LibraryIndex.readerBuild(context) } }
    val doubts = remember(lines) { lines.mapNotNull { l -> l.row.book.name.let { old -> if (l.name != old) ReaderNames.doubt(old, l.name, reader)?.let { old to it } else null } }.toMap() }
    fun shy(l: FixLine) = nameless(l) || l.row.book.name in doubts
    fun open(l: FixLine) = (l.name != l.row.book.name || l.write) && l.row.book.name !in taken
    fun on(l: FixLine) = open(l) && l.row.book.name.let { if (shy(l)) it in forced else it !in off }
    val chosen = lines.filter(::on)
    val rest = SpanStyle(color = SkUi.color(SkRole.LIST_SECONDARY))
    val part = SpanStyle(color = SkUi.color(SkRole.LIST_PRIMARY), fontWeight = FontWeight.Bold)
    val arrow = SpanStyle(color = SkUi.color(SkRole.ACCENT), fontWeight = FontWeight.Bold)
    val metadata = stringResource(R.string.fix_metadata)
    val holdWrite = stringResource(R.string.fix_hold_write)
    val holdKeep = stringResource(R.string.fix_hold_keep)
    SkDialog(
        onDismiss = onDismiss, title = stringResource(R.string.fix_title, chosen.size, lines.size), icon = Icons.Rounded.AutoFixHigh, iconTint = SkUi.color(SkRole.LIBRARY_FIX_ICON), page = true,
        buttons = {
            SkPill(stringResource(R.string.rename_all)) { off = emptySet() }
            SkPill(stringResource(R.string.rename_none)) { off = lines.mapTo(HashSet()) { it.row.book.name }; forced = emptySet() }
            SkPill(stringResource(R.string.fix_go, chosen.size), main = true, enabled = chosen.isNotEmpty(), icon = Icons.Rounded.AutoFixHigh, iconTint = SkUi.color(SkRole.LIBRARY_FIX_ICON)) {
                onGo(chosen.map { LibraryIndex.FixItem(it.row.book.name, it.row.book.kind, it.meta, it.name, it.write) })
            }
            SkPill(stringResource(R.string.sk_cancel), onClick = onDismiss)
        },
    ) {
        Text(stringResource(R.string.fix_text), color = SkUi.color(SkRole.TEXT_NOTE), fontSize = noteSp())
        Text(stringResource(R.string.fix_tap) + " " + stringResource(R.string.rename_open), color = SkUi.color(SkRole.TEXT_NOTE), fontSize = noteSp())
        Spacer(Modifier.height(8.dp))
        val setAllNote = stringResource(R.string.fix_set_all_text)
        val spellNote = stringResource(R.string.fix_spellings_text)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SkPill(stringResource(R.string.fix_set_all), opens = true, icon = Icons.Rounded.Checklist, iconTint = SkUi.color(SkRole.LIBRARY_FIX_ICON), onLongClick = { SkToast.show(setAllNote, long = true) }) { settingAll = true }
            if (mine.isNotEmpty()) SkPill(stringResource(R.string.fix_spellings, mine.size), opens = true, icon = Icons.Rounded.People, iconTint = SkUi.color(SkRole.FIND_VARIANT), onLongClick = { SkToast.show(spellNote, long = true) }) { spelling = true }
        }
        Spacer(Modifier.height(8.dp))
        SkDivider()
        lines.forEach { l ->
            val old = l.row.book.name
            val can = open(l)
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                SkSwitch(on(l), { if (shy(l)) forced = if (old in forced) forced - old else forced + old else off = if (old in off) off - old else off + old }, enabled = can, small = true)
                Spacer(Modifier.width(10.dp))
                Column(
                    Modifier.weight(1f).combinedClickable(
                        onLongClick = { SkToast.show(old + (if (l.name != old) "\n⇒ " + l.name else "") + "\n" + (if (l.write) holdWrite.format(said(l.meta)) else holdKeep), long = true) },
                    ) { editing = old }.padding(vertical = 4.dp),
                ) {
                    when {
                        l.name != old -> Text(renameLine(old, l.name), fontSize = noteSp(), fontFamily = FontFamily.Monospace)
                        l.write -> Text(buildAnnotatedString {
                            withStyle(rest) { append(if (old.length > 46) old.take(30) + "…" + old.takeLast(14) else old) }
                            withStyle(arrow) { append("  ⇒  ") }
                            withStyle(rest) { append("$metadata ") }
                            withStyle(part) { append(said(l.meta)) }
                        }, fontSize = noteSp(), fontFamily = FontFamily.Monospace)
                        else -> Text(old, color = SkUi.color(SkRole.LIST_SECONDARY), fontSize = noteSp(), fontFamily = FontFamily.Monospace)
                    }
                    val note = when {
                        old in taken -> stringResource(R.string.rename_taken)
                        nameless(l) -> stringResource(R.string.fix_no_author) + if (can) " " + stringResource(R.string.fix_shy_on) else ""
                        old in doubts -> doubtNote(doubts.getValue(old)) + " " + stringResource(R.string.rename_d_try)
                        l.name == old && !l.write -> stringResource(R.string.fix_nothing)
                        l.name != old && !l.writable -> stringResource(R.string.fix_name_only)
                        l.name != old && l.write -> stringResource(R.string.fix_and_metadata)
                        else -> null
                    }
                    if (note != null) Text(note, color = SkUi.color(if (old in taken || (can && shy(l))) SkRole.TEXT_UNSET else SkRole.TEXT_NOTE), fontSize = noteSp())
                }
            }
            SkDivider()
        }
    }
    editing?.let { name ->
        val line = lines.firstOrNull { it.row.book.name == name }
        if (line == null) editing = null
        else FixEdit(line, { named(name, it) }, { BookFix.propose(line.row.book, articleLast, lower, spelled) }, { editing = null }) { meta -> edits = edits + (name to meta); byHand = byHand + name; off = off - name; editing = null }
    }
    if (spelling) FixSpellings(mine, forms, { spelling = false }) { forms = it; spelling = false }
    if (settingAll) FixSetAll(lines.size, { settingAll = false }) { authors, year, tags ->
        // Only what was entered is set; the title of each line stays as it is.
        val set = BookFix.of(BookFix.Fields("-", authors, year, tags), "")
        edits = edits + lines.associate { l ->
            l.row.book.name to l.meta.copy(
                authors = if (authors.isBlank()) l.meta.authors else set.authors, tags = if (tags.isBlank()) l.meta.tags else set.tags,
                year = set.year ?: l.meta.year, date = if (set.year != null) set.year.toString() else l.meta.date,
            )
        }
        settingAll = false
    }
}

/**
 * One value for every line of the page of fixes: the authors, the year, the tags. What is
 * left empty changes nothing. For the books that name no person anywhere — the issues of a
 * periodical, a series — where 白い熊 says once who stands as the author.
 */
@Composable
private fun FixSetAll(count: Int, onDismiss: () -> Unit, onDone: (authors: String, year: String, tags: String) -> Unit) {
    var authors by remember { mutableStateOf("") }
    var year by remember { mutableStateOf("") }
    var tags by remember { mutableStateOf("") }
    SkDialog(
        onDismiss = onDismiss, title = stringResource(R.string.fix_set_all_title, count), icon = Icons.Rounded.Checklist, iconTint = SkUi.color(SkRole.LIBRARY_FIX_ICON), wide = true,
        buttons = {
            SkPill(stringResource(R.string.sk_ok), main = true, enabled = authors.isNotBlank() || year.isNotBlank() || tags.isNotBlank()) { onDone(authors, year, tags) }
            SkPill(stringResource(R.string.sk_cancel), onClick = onDismiss)
        },
    ) {
        Text(stringResource(R.string.fix_set_all_text), color = SkUi.color(SkRole.TEXT_NOTE), fontSize = noteSp())
        @Composable fun field(label: Int, value: String, onChange: (String) -> Unit) {
            Text(stringResource(label), color = SkUi.color(SkRole.TEXT_NOTE), fontSize = noteSp(), modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
            SkTextField(value, onChange, singleLine = true)
        }
        field(R.string.fix_f_authors, authors) { authors = it }
        field(R.string.fix_f_year, year) { v -> year = v.filter { it.isDigit() }.take(4) }
        field(R.string.fix_f_tags, tags) { tags = it }
    }
}

/**
 * The authors of the page that the library writes in several ways, each with its forms and the
 * number of books of each. A tap on a form makes it the one every book of that author gets;
 * "Plain cases only" — which is how the page starts — joins what is plainly the same name and
 * leaves apart a form that differs by an initial or a word: that may be another person.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FixSpellings(spellings: List<LibraryCheck.Spelling>, chosen: Map<Int, String>, onDismiss: () -> Unit, onDone: (Map<Int, String>) -> Unit) {
    var forms by remember { mutableStateOf(chosen) }
    SkDialog(
        onDismiss = onDismiss, title = stringResource(R.string.fix_spellings_title, spellings.size), icon = Icons.Rounded.People, iconTint = SkUi.color(SkRole.FIND_VARIANT), page = true,
        buttons = {
            SkPill(stringResource(R.string.sk_ok), main = true) { onDone(forms) }
            SkPill(stringResource(R.string.sk_cancel), onClick = onDismiss)
        },
    ) {
        Text(stringResource(R.string.fix_spellings_text), color = SkUi.color(SkRole.TEXT_NOTE), fontSize = noteSp())
        Spacer(Modifier.height(6.dp))
        SkDivider()
        spellings.forEachIndexed { i, s ->
            val one = forms[i]
            FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                s.forms.forEach { (form, count) -> SkPill("$form — $count", main = one == form) { forms = forms + (i to form) } }
                SkPill(stringResource(R.string.fix_spellings_plain), main = one == null) { forms = forms - i }
            }
            // What the choice does, form by form.
            val becomes = s.forms.mapNotNull { (form, _) -> (one ?: s.standard[form])?.takeIf { it != form }?.let { "$form ⇒ $it" } }
            val stays = s.forms.map { it.first }.filter { (one ?: s.standard[it] ?: it) == it }
            Text(
                (becomes + if (stays.isEmpty()) emptyList() else listOf(stringResource(R.string.fix_spellings_stays, stays.joinToString(", ")))).joinToString("  ·  "),
                color = SkUi.color(SkRole.TEXT_NOTE), fontSize = noteSp(), modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
            )
            SkDivider()
        }
    }
}

/** Why 白い熊 書籍閲覧 would not take a new name, in the app's words. */
@Composable
private fun doubtNote(doubt: ReaderNames.Doubt): String = stringResource(when (doubt) {
    ReaderNames.Doubt.FORM -> R.string.rename_d_form
    ReaderNames.Doubt.LONG -> R.string.rename_d_long
    ReaderNames.Doubt.KIND -> R.string.rename_d_kind
    ReaderNames.Doubt.SIGN -> R.string.rename_d_sign
})

/**
 * One line of the page of fixes, opened: the title with its subtitle, the authors, the year
 * and the tags, each to be written as it should be, with the name they give shown as they
 * change. The three pills fill the fields from the app's proposal, from the file name as it
 * is, or from the metadata the file carries.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FixEdit(line: FixLine, name: (BookMeta) -> String, proposal: () -> BookMeta, onDismiss: () -> Unit, onDone: (BookMeta) -> Unit) {
    val book = line.row.book
    val start = remember(line) { BookFix.fields(line.meta) }
    var title by remember { mutableStateOf(start.title) }
    var authors by remember { mutableStateOf(start.authors) }
    var year by remember { mutableStateOf(start.year) }
    var tags by remember { mutableStateOf(start.tags) }
    fun fill(meta: BookMeta) { val f = BookFix.fields(meta); title = f.title; authors = f.authors; year = f.year; tags = f.tags }
    val now = BookFix.of(BookFix.Fields(title, authors, year, tags), line.meta.language)
    SkDialog(
        onDismiss = onDismiss, title = stringResource(R.string.fix_edit_title), icon = Icons.Rounded.AutoFixHigh, iconTint = SkUi.color(SkRole.LIBRARY_FIX_ICON), wide = true,
        buttons = {
            SkPill(stringResource(R.string.sk_ok), main = true, enabled = now.title.isNotBlank()) { onDone(now) }
            SkPill(stringResource(R.string.sk_cancel), onClick = onDismiss)
        },
    ) {
        Text(book.name, color = SkUi.color(SkRole.LIST_SECONDARY), fontSize = noteSp(), fontFamily = FontFamily.Monospace)
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SkPill(stringResource(R.string.fix_from_proposal)) { fill(proposal()) }
            book.named?.let { named -> SkPill(stringResource(R.string.fix_from_name)) { fill(named) } }
            book.inner?.let { inner -> SkPill(stringResource(R.string.fix_from_meta)) { fill(inner) } }
        }
        @Composable fun field(label: Int, value: String, onChange: (String) -> Unit) {
            Text(stringResource(label), color = SkUi.color(SkRole.TEXT_NOTE), fontSize = noteSp(), modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
            SkTextField(value, onChange, singleLine = true)
        }
        field(R.string.fix_f_title, title) { title = it }
        field(R.string.fix_f_authors, authors) { authors = it }
        field(R.string.fix_f_year, year) { v -> year = v.filter { it.isDigit() }.take(4) }
        field(R.string.fix_f_tags, tags) { tags = it }
        Text(stringResource(R.string.fix_new_name), color = SkUi.color(SkRole.TEXT_NOTE), fontSize = noteSp(), modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
        Text(name(now), color = SkUi.color(SkRole.LIST_PRIMARY), fontSize = noteSp(), fontFamily = FontFamily.Monospace)
        if (!line.writable) Text(stringResource(R.string.fix_name_only), color = SkUi.color(SkRole.TEXT_NOTE), fontSize = noteSp(), modifier = Modifier.padding(top = 8.dp))
    }
}

/**
 * The question before EPUBs are repaired, the size of the page: what a repair does, where the
 * originals go, and each book in one line with the size of its largest page. All are switched
 * on at first — but a book the app has made already, which gains nothing. Without a backup
 * directory outside the library nothing is repaired.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RepairQuestion(rows: List<LibraryIndex.Row>, onDismiss: () -> Unit, onGo: (List<String>) -> Unit) {
    val context = LocalContext.current
    val store = remember { LibraryIndex.backup(context) }
    val inside = remember { LibraryIndex.backupInside(context) }
    var off by remember { mutableStateOf(emptySet<String>()) }
    var forced by remember { mutableStateOf(emptySet<String>()) }
    fun on(book: LibraryBook) = if (book.made) book.name in forced else book.name !in off
    val chosen = rows.filter { on(it.book) }.map { it.book.name }
    val tint = SkUi.color(SkRole.LIBRARY_OVERSIZED)
    SkDialog(
        onDismiss = onDismiss, title = stringResource(R.string.repair_title, chosen.size, rows.size), icon = Icons.Rounded.ContentCut, iconTint = tint, page = true, warns = store == null,
        buttons = {
            SkPill(stringResource(R.string.rename_all)) { off = emptySet() }
            SkPill(stringResource(R.string.rename_none)) { off = rows.mapTo(HashSet()) { it.book.name }; forced = emptySet() }
            SkPill(stringResource(R.string.repair_go, chosen.size), main = true, enabled = chosen.isNotEmpty() && store != null, icon = Icons.Rounded.ContentCut, iconTint = tint) { onGo(chosen) }
            SkPill(stringResource(R.string.sk_cancel), onClick = onDismiss)
        },
    ) {
        if (store == null) Text(stringResource(if (inside) R.string.repair_backup_inside else R.string.repair_backup_unset), color = SkUi.color(SkRole.TEXT_UNSET), fontWeight = FontWeight.Bold)
        Text(stringResource(R.string.repair_text), color = SkUi.color(SkRole.TEXT_NOTE), fontSize = noteSp())
        Text(stringResource(R.string.repair_warning), color = SkUi.color(SkRole.TEXT_UNSET), fontSize = noteSp())
        Spacer(Modifier.height(6.dp))
        SkDivider()
        rows.forEach { row ->
            val book = row.book
            Row(
                Modifier.fillMaxWidth().combinedClickable(role = Role.Switch, onLongClick = { SkToast.show(book.name, long = true) }) {
                    if (book.made) forced = if (book.name in forced) forced - book.name else forced + book.name else off = if (book.name in off) off - book.name else off + book.name
                }.padding(vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SkSwitch(on(book), null, small = true)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(book.name, fontSize = noteSp(), fontFamily = FontFamily.Monospace)
                    val line = when {
                        book.largest < 0 -> stringResource(R.string.repair_l_unread)
                        else -> stringResource(R.string.repair_l_largest, humanSize(book.largest))
                    } + if (book.made) " · " + stringResource(R.string.repair_l_made) else ""
                    Text(line, color = SkUi.color(if (book.largest > LibraryCheck.OVERSIZE && !book.made) SkRole.LIBRARY_OVERSIZED else SkRole.TEXT_NOTE), fontSize = noteSp(), fontWeight = if (book.largest > LibraryCheck.OVERSIZE) FontWeight.Bold else FontWeight.Normal)
                }
            }
            SkDivider()
        }
    }
}

/** Why a book was not repaired, in the app's words. */
@Composable
private fun repairReason(reason: String): String = when {
    reason == LibraryIndex.STOPPED -> stringResource(R.string.batch_r_stopped)
    reason == LibraryIndex.TEXT_LOST -> stringResource(R.string.repair_r_text)
    reason == LibraryIndex.NO_META -> stringResource(R.string.repair_r_meta)
    reason == "memory" -> stringResource(R.string.batch_r_memory)
    reason.startsWith("locked:") -> stringResource(R.string.batch_r_locked)
    reason.startsWith("backup:") -> stringResource(R.string.repair_r_backup, reason.substringAfter(':'))
    else -> tagsReason(reason)
}

/** How a repair ended: first the books that were left as they are, each with why; then the books written, each with what it gained and the name of its original in the backup directory. */
@Composable
private fun RepairReport(all: List<LibraryIndex.Repaired>, onDismiss: () -> Unit) {
    val left = all.filter { it.reason != null }
    val done = all.filter { it.reason == null }
    SkDialog(
        onDismiss = onDismiss, title = stringResource(R.string.repair_done, done.size, left.size), icon = Icons.Rounded.ContentCut, iconTint = SkUi.color(SkRole.LIBRARY_OVERSIZED),
        page = true, warns = left.isNotEmpty(),
        buttons = { SkPill(stringResource(R.string.sk_ok), main = true, onClick = onDismiss) },
    ) {
        val timed = all.filter { it.millis > 0 }
        if (timed.isNotEmpty()) {
            val total = timed.sumOf { it.millis }
            Text(stringResource(R.string.run_took, total / 60000, total / 1000 % 60, String.format(java.util.Locale.ROOT, "%.1f", total / 1000.0 / timed.size)), color = SkUi.color(SkRole.TEXT_NOTE), fontSize = noteSp())
        }
        if (done.isNotEmpty()) Text(stringResource(R.string.repair_done_text), color = SkUi.color(SkRole.TEXT_NOTE), fontSize = noteSp())
        SkDivider()
        left.forEach { r ->
            Text(r.name, color = SkUi.color(SkRole.LIST_PRIMARY), fontSize = noteSp(), fontFamily = FontFamily.Monospace, modifier = Modifier.padding(top = 8.dp))
            Text(stringResource(R.string.repair_r_left) + " " + repairReason(r.reason.orEmpty()), color = SkUi.color(SkRole.TEXT_UNSET), fontSize = noteSp(), modifier = Modifier.padding(bottom = 8.dp))
            SkDivider()
        }
        done.forEach { r ->
            Text(r.name, color = SkUi.color(SkRole.LIST_PRIMARY), fontSize = noteSp(), fontFamily = FontFamily.Monospace, modifier = Modifier.padding(top = 8.dp))
            Text(stringResource(R.string.repair_d_line, humanSize(r.largestBefore.toLong()), humanSize(r.largestAfter.toLong()), r.filesBefore, r.filesAfter), color = SkUi.color(SkRole.LIBRARY_IN_ORDER), fontSize = noteSp())
            if (r.backup != r.name) Text(stringResource(R.string.repair_d_backup, r.backup), color = SkUi.color(SkRole.TEXT_NOTE), fontSize = noteSp())
            Spacer(Modifier.height(8.dp))
            SkDivider()
        }
    }
}

/** How a bulk fix ended: first the books where something was not done, each with why; then how many were written and renamed. */
@Composable
private fun FixReport(all: List<LibraryIndex.Fixed>, onDismiss: () -> Unit) {
    val faulty = all.filter { it.skipped || it.writeReason != null || it.renameReason != null }
    SkDialog(
        onDismiss = onDismiss, title = stringResource(R.string.fix_done, all.size - faulty.size, faulty.size), icon = Icons.Rounded.AutoFixHigh, iconTint = SkUi.color(SkRole.LIBRARY_FIX_ICON),
        wide = true, warns = faulty.isNotEmpty(),
        buttons = { SkPill(stringResource(R.string.sk_ok), main = true, onClick = onDismiss) },
    ) {
        Text(stringResource(R.string.fix_done_text, all.count { it.wrote }, all.count { it.renamed }), color = SkUi.color(SkRole.TEXT_NOTE), fontSize = noteSp())
        val timed = all.filter { it.millis > 0 }
        if (timed.isNotEmpty()) {
            val total = timed.sumOf { it.millis }
            Text(stringResource(R.string.run_took, total / 60000, total / 1000 % 60, String.format(java.util.Locale.ROOT, "%.1f", total / 1000.0 / timed.size)), color = SkUi.color(SkRole.TEXT_NOTE), fontSize = noteSp())
        }
        SkDivider()
        faulty.forEach { r ->
            Text(r.old, color = SkUi.color(SkRole.LIST_PRIMARY), fontSize = noteSp(), fontFamily = FontFamily.Monospace, modifier = Modifier.padding(top = 8.dp))
            val why = when {
                r.skipped -> renameReason(r.renameReason.orEmpty())
                r.writeReason != null -> stringResource(R.string.fix_r_write) + " " + tagsReason(r.writeReason)
                else -> stringResource(if (r.wrote) R.string.fix_r_rename_wrote else R.string.fix_r_rename) + " " + renameReason(r.renameReason.orEmpty())
            }
            Text(why, color = SkUi.color(SkRole.TEXT_UNSET), fontSize = noteSp(), modifier = Modifier.padding(bottom = 8.dp))
            SkDivider()
        }
    }
}

/** Why the tags were not written into a file, in the app's words. */
@Composable
private fun tagsReason(reason: String): String = when {
    reason == LibraryIndex.STOPPED -> stringResource(R.string.rename_r_stopped)
    reason == "block" -> stringResource(R.string.tags_r_block)
    reason == "refused:encrypted" -> stringResource(R.string.pdf_refused_encrypted)
    reason == "refused:drm" -> stringResource(R.string.pdf_refused_drm)
    reason.startsWith("refused:") -> stringResource(R.string.pdf_refused_damaged)
    reason.startsWith("half:") -> stringResource(R.string.tags_r_half, reason.removePrefix("half:"))
    else -> stringResource(R.string.tags_r_failed, reason.removePrefix("failed:"))
}

/** How a run of adding tags ended: first the files that were not written, each with why; then how many were. */
@Composable
private fun TagsReport(all: List<LibraryIndex.Tagged>, onDismiss: () -> Unit) {
    val failed = all.filter { it.reason != null }
    val done = all.filter { it.reason == null }
    SkDialog(
        onDismiss = onDismiss, title = stringResource(R.string.tags_done, done.size, failed.size), icon = Icons.Rounded.NewLabel, iconTint = SkUi.color(SkRole.FIND_TAGS),
        wide = true, warns = failed.isNotEmpty(),
        buttons = { SkPill(stringResource(R.string.sk_ok), main = true, onClick = onDismiss) },
    ) {
        failed.forEach { r ->
            Text(r.name, color = SkUi.color(SkRole.LIST_PRIMARY), fontSize = noteSp(), fontFamily = FontFamily.Monospace, modifier = Modifier.padding(top = 8.dp))
            Text(tagsReason(r.reason.orEmpty()), color = SkUi.color(SkRole.TEXT_UNSET), fontSize = noteSp(), modifier = Modifier.padding(bottom = 8.dp))
            SkDivider()
        }
        if (done.isNotEmpty()) Text(stringResource(R.string.tags_done_text), color = SkUi.color(SkRole.TEXT_NOTE), fontSize = noteSp(), modifier = Modifier.padding(top = 8.dp))
        val total = all.sumOf { it.millis }
        if (total > 0) Text(stringResource(R.string.run_took, total / 60000, total / 1000 % 60, String.format(java.util.Locale.ROOT, "%.1f", total / 1000.0 / all.count { it.millis > 0 })), color = SkUi.color(SkRole.TEXT_NOTE), fontSize = noteSp())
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
    reason == "not_a_book" -> stringResource(R.string.rename_r_not_a_book)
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
        // How long the reader took: the whole run, and a file on average.
        val asked = all.filter { it.millis > 0 }
        if (asked.isNotEmpty()) {
            val total = asked.sumOf { it.millis }
            Text(stringResource(R.string.run_took, total / 60000, total / 1000 % 60, String.format(java.util.Locale.ROOT, "%.1f", total / 1000.0 / asked.size)), color = SkUi.color(SkRole.TEXT_NOTE), fontSize = noteSp())
            SkDivider()
        }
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
    LibraryIndex.Run.TAGGING -> R.string.library_run_tagging
    LibraryIndex.Run.FIXING -> R.string.library_run_fixing
    LibraryIndex.Run.REPAIRING -> R.string.library_run_repairing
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
 * metadata where that is not what the name says. A tap opens the book for editing; while books
 * are chosen ([marked] is not null) it marks the book, and a switch in front shows it. A long
 * hold starts the choosing with this book ([onHold]).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LibraryRow(row: LibraryIndex.Row, marked: Boolean?, onMark: () -> Unit, onHold: () -> Unit) {
    val context = LocalContext.current
    val book = row.book
    val named = book.named
    val gone = stringResource(R.string.made_gone, placeName(Place.LIBRARY))
    Row(Modifier.fillMaxWidth().combinedClickable(role = if (marked != null) Role.Switch else Role.Button, onLongClick = { if (marked == null) onHold() else onMark() }) {
        if (marked != null) onMark()
        else {
            val address = LibraryIndex.uri(book.name)
            if (address == null) SkToast.show(gone, long = true) else Incoming.take(context, address, origin = Place.LIBRARY)
        }
    }.padding(vertical = 6.dp)) {
        if (marked != null) { SkSwitch(marked, null, small = true, modifier = Modifier.padding(top = 4.dp)); Spacer(Modifier.width(10.dp)) }
        when (book.kind) {
            BookKind.PDF -> RowIcon(Icons.Rounded.PictureAsPdf, SkUi.color(SkRole.KIND_PDF))
            BookKind.EPUB -> RowIcon(Icons.AutoMirrored.Rounded.MenuBook, SkUi.color(SkRole.KIND_EPUB))
            BookKind.DJVU -> RowIcon(Icons.Rounded.Collections, SkUi.color(SkRole.KIND_DJVU))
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
