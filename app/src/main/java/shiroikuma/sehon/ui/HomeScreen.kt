package shiroikuma.sehon.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.LibraryBooks
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Summarize
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import shiroikuma.sehon.Incoming
import shiroikuma.sehon.R
import shiroikuma.sehon.core.input.BookKind
import shiroikuma.sehon.sk.FilterShareBar
import shiroikuma.sehon.sk.FilterState
import shiroikuma.sehon.sk.RowIcon
import shiroikuma.sehon.sk.SK_EDGE
import shiroikuma.sehon.sk.SkDialog
import shiroikuma.sehon.sk.SkDivider
import shiroikuma.sehon.sk.SkMenu
import shiroikuma.sehon.sk.SkMenuItem
import shiroikuma.sehon.sk.SkPill
import shiroikuma.sehon.sk.SkRole
import shiroikuma.sehon.sk.SkSize
import shiroikuma.sehon.sk.SkToast
import shiroikuma.sehon.sk.SkUi
import shiroikuma.sehon.sk.labelSp
import shiroikuma.sehon.sk.noteSp
import shiroikuma.sehon.sk.rowIconGutter
import shiroikuma.sehon.sk.skFold
import shiroikuma.sehon.sk.skIconFrame
import shiroikuma.sehon.store.LibraryIndex
import shiroikuma.sehon.store.MadeBook
import shiroikuma.sehon.store.MadeBooks
import shiroikuma.sehon.store.Output
import shiroikuma.sehon.store.Place
import shiroikuma.sehon.store.SetText
import shiroikuma.sehon.store.Settings

/** The kinds of file the app takes, as the home screen and the refusal name them. */
/** What a made book is, for the lists: a PDF and a DjVu kept their pages, everything else became an EPUB. */
private fun madeKind(book: MadeBook): String = if (book.pdf) "pdf" else if (book.name.endsWith(".djvu", ignoreCase = true)) "djvu" else "epub"

internal fun kindsLine(): String = BookKind.entries.joinToString(", ") { it.label }

/**
 * The head of the home screen — "Open a book", its note, the two pills — which gives way to the
 * list under it: as the list is pushed up, the head goes first and the list takes its room; as
 * the list is pulled down past its top, the head comes back.
 */
private class Head(start: Float = 0f) {
    var height by mutableIntStateOf(0)
    var offset by mutableFloatStateOf(start)

    private fun move(by: Float): Offset {
        val old = offset
        offset = (offset + by).coerceIn(-height.toFloat(), 0f)
        return Offset(0f, offset - old)
    }

    val connection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset = if (available.y < 0) move(available.y) else Offset.Zero
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset = if (available.y > 0) move(available.y) else Offset.Zero
    }
}

/**
 * Home: the title with the ⋮ menu, the main pill "Open a book", and under the house tab bar the
 * two lists — the books the app has made, and the library. The title, the tabs and a list's
 * search field stay in place; everything else scrolls away with the list.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(onOpenSettings: () -> Unit, onOpenUi: () -> Unit) {
    val context = LocalContext.current
    var tab by rememberSaveable { mutableStateOf(0) }
    var menu by remember { mutableStateOf(false) }
    // How far the head was pushed away is kept with the rest of the screen.
    val head = rememberSaveable(saver = androidx.compose.runtime.saveable.Saver<Head, Float>({ it.offset }, { Head(it) })) { Head() }
    // The app's own picker: any file, because a file manager knows an ebook by many types or by none.
    // One book goes to its form; several picked together are a batch.
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris -> if (uris.size == 1) Incoming.take(context, uris[0]) else if (uris.size > 1) shiroikuma.sehon.store.Batch.take(context, uris) }

    Column(Modifier.fillMaxSize().background(SkUi.color(SkRole.GROUND)).nestedScroll(head.connection)) {
        Row(Modifier.fillMaxWidth().background(SkUi.color(SkRole.BAR_TOP_GROUND)).padding(start = SK_EDGE, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.app_name), color = SkUi.color(SkRole.BAR_TOP_TITLE), fontSize = (SkUi.size(SkSize.HEADING_SIZE) + 2).sp,
                fontWeight = FontWeight(SkUi.size(SkSize.HEADING_WEIGHT)), maxLines = 1, modifier = Modifier.weight(1f))
            Box {
                // A tap opens the menu; held, the button leads straight to the UI page.
                Icon(Icons.Rounded.MoreVert, stringResource(R.string.home_menu), tint = SkUi.color(SkRole.ICON_BUTTON),
                    modifier = Modifier.skIconFrame().clip(CircleShape).combinedClickable(onLongClick = onOpenUi) { menu = true }.padding(10.dp).size(24.dp))
                SkMenu(menu, { menu = false }) {
                    SkMenuItem(stringResource(R.string.home_settings), { menu = false; onOpenSettings() }, icon = Icons.Rounded.Settings, tint = SkRole.HOME_SETTINGS_ICON, opens = true)
                    SkMenuItem(stringResource(R.string.sk_ui_title), { menu = false; onOpenUi() }, icon = Icons.Rounded.Palette, tint = SkRole.HOME_UI_ICON, opens = true)
                }
            }
        }
        Column(
            Modifier.clipToBounds().layout { measurable, constraints ->
                // The head keeps its own height and is moved up out of the room it is given.
                val placed = measurable.measure(constraints)
                head.height = placed.height
                val shown = (placed.height + head.offset).roundToInt().coerceIn(0, placed.height)
                layout(placed.width, shown) { placed.place(0, shown - placed.height) }
            }.padding(start = SK_EDGE, end = SK_EDGE, top = 6.dp, bottom = 10.dp),
        ) {
            SkPill(stringResource(R.string.home_open), main = true, opens = true, icon = Icons.Rounded.FileOpen, iconTint = SkUi.color(SkRole.HOME_OPEN_ICON)) {
                runCatching { picker.launch(arrayOf("*/*")) }
            }
            Text(stringResource(R.string.home_open_note, kindsLine()), color = SkUi.color(SkRole.TEXT_NOTE), fontSize = noteSp(), modifier = Modifier.padding(start = 16.dp + rowIconGutter(), top = 3.dp))
            Incoming.reading?.let { name ->
                Text(stringResource(R.string.home_reading, name), color = SkUi.color(SkRole.TEXT_BODY), fontSize = noteSp(), modifier = Modifier.padding(top = 8.dp))
            }
            if (Place.entries.all { it.tree(context) == null }) {
                Text(stringResource(R.string.home_no_output), color = SkUi.color(SkRole.TEXT_UNSET), fontSize = noteSp(), modifier = Modifier.padding(top = 8.dp))
            }
            // The two pages behind the menu, in plain sight as well: the page has the room.
            FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SkPill(stringResource(R.string.home_settings), opens = true, icon = Icons.Rounded.Settings, iconTint = SkUi.color(SkRole.HOME_SETTINGS_ICON), onClick = onOpenSettings)
                SkPill(stringResource(R.string.sk_ui_title), opens = true, icon = Icons.Rounded.Palette, iconTint = SkUi.color(SkRole.HOME_UI_ICON), onClick = onOpenUi)
            }
        }
        HouseTabBar(
            listOf(
                HouseTab(stringResource(R.string.tab_made), Icons.Rounded.AutoStories, SkRole.TAB_ICON_MADE, MadeBooks.all.size.takeIf { it > 0 }),
                HouseTab(stringResource(R.string.tab_library), Icons.AutoMirrored.Rounded.LibraryBooks, SkRole.TAB_ICON_LIBRARY, LibraryIndex.rows.size.takeIf { it > 0 }),
            ),
            tab,
        ) { tab = it }
        if (tab == 0) MadeList() else LibraryList()
    }

    Incoming.refused?.let { file ->
        SkDialog(
            onDismiss = { Incoming.refused = null }, title = stringResource(R.string.refused_title), icon = Icons.Rounded.Warning, warns = true,
            buttons = { SkPill(stringResource(R.string.sk_ok), main = true) { Incoming.refused = null } },
        ) {
            Text(file.name, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.refused_text, kindsLine()))
        }
    }
}

/** The books the app has made, newest first: narrowed by words, and by what was made — a PDF or an EPUB. */
@Composable
private fun MadeList() {
    val all = MadeBooks.all
    var query by rememberSaveable { mutableStateOf("") }
    var state by rememberSaveable { mutableStateOf<String?>(null) }
    val words = remember(query) { skFold(query).split(' ').filter { it.isNotBlank() } }
    val worded = remember(all, words) { all.filter { b -> val text = skFold(b.title + " " + b.authors + " " + b.name + " " + b.source); words.all { it in text } } }
    val found = worded.filter { state == null || madeKind(it) == state }
    Column(Modifier.fillMaxSize().padding(horizontal = SK_EDGE)) {
        Spacer(Modifier.height(8.dp))
        ListSearchField(query, { query = it }, found.size, all.size, stringResource(R.string.made_search))
        // The share bar counts what the words leave: a tap on a part shows that part alone.
        FilterShareBar(
            listOf(
                FilterState("pdf", stringResource(R.string.kind_pdf), SkUi.color(SkRole.KIND_PDF), Icons.Rounded.PictureAsPdf, worded.count { it.pdf }),
                FilterState("epub", stringResource(R.string.kind_epub), SkUi.color(SkRole.KIND_EPUB), Icons.AutoMirrored.Rounded.MenuBook, worded.count { madeKind(it) == "epub" }),
            ) + (worded.count { madeKind(it) == "djvu" }.takeIf { it > 0 }?.let { listOf(FilterState("djvu", stringResource(R.string.kind_djvu), SkUi.color(SkRole.KIND_DJVU), Icons.Rounded.Collections, it)) } ?: emptyList()),
            state, { state = it }, Modifier.padding(top = 4.dp),
        )
        // A word in place of the books is a part of the list too: so the head above comes back with a pull.
        LazyColumn(Modifier.fillMaxSize()) {
            if (all.isEmpty()) item { ListNote(stringResource(R.string.made_none)) }
            else if (found.isEmpty()) item { ListNote(stringResource(R.string.list_nothing_found)) }
            else items(found, key = { it.at.toString() + it.name }) { book -> MadeRow(book); SkDivider() }
        }
    }
}

private val STAMP = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT)

/**
 * A book made: its icon in the colour of its kind, the title, the authors, the name it was saved
 * under, then when it was made, from what, and into which directory. A tap opens the book again
 * for editing — where it still lies there; it may have been moved or deleted since.
 */
@Composable
private fun MadeRow(book: MadeBook) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val place = Place.of(book.place)
    val gone = stringResource(R.string.made_gone, place?.let { placeName(it) } ?: stringResource(R.string.place_either))
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button) {
        scope.launch {
            val found = withContext(Dispatchers.IO) { Output.find(context.applicationContext, book) }
            if (found == null) SkToast.show(gone, long = true) else Incoming.take(context, found.second, origin = found.first)
        }
    }.padding(vertical = 6.dp)) {
        when (madeKind(book)) {
            "pdf" -> RowIcon(Icons.Rounded.PictureAsPdf, SkUi.color(SkRole.KIND_PDF))
            "djvu" -> RowIcon(Icons.Rounded.Collections, SkUi.color(SkRole.KIND_DJVU))
            else -> RowIcon(Icons.AutoMirrored.Rounded.MenuBook, SkUi.color(SkRole.KIND_EPUB))
        }
        Column(Modifier.weight(1f)) {
            Text(book.title.ifBlank { book.name }, color = SkUi.color(SkRole.LIST_PRIMARY), fontSize = labelSp(), fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (book.authors.isNotBlank()) Text(book.authors, color = SkUi.color(SkRole.LIST_SECONDARY), fontSize = noteSp(), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(book.name, color = SkUi.color(SkRole.LIST_SECONDARY), fontSize = noteSp(), fontFamily = FontFamily.Monospace, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Event, null, tint = SkUi.color(SkRole.MADE_DATE_ICON), modifier = Modifier.size(14.dp))
                Text(" " + STAMP.format(Date(book.at)) + "  ·  " + (book.source.takeIf { it.length <= 10 } ?: stringResource(when (madeKind(book)) { "pdf" -> R.string.kind_pdf; "djvu" -> R.string.kind_djvu; else -> R.string.kind_epub })), color = SkUi.color(SkRole.LIST_SECONDARY), fontSize = noteSp(), maxLines = 1)
                // Where it was saved: the directory's icon in its colour, and its name.
                if (place != null) {
                    Text("  ·  ", color = SkUi.color(SkRole.LIST_SECONDARY), fontSize = noteSp())
                    Icon(placeIcon(place), null, tint = SkUi.color(placeRole(place)), modifier = Modifier.size(14.dp))
                    Text(" " + placeName(place), color = SkUi.color(SkRole.LIST_PRIMARY), fontSize = noteSp(), fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
            // What a conversion changed, in a line.
            val changed = if (book.report.isBlank()) null else reportLine(book.report)
            if (changed != null) Row {
                Icon(Icons.Rounded.Summarize, null, tint = SkUi.color(SkRole.MADE_REPORT_ICON), modifier = Modifier.padding(top = 2.dp).size(14.dp))
                Text(" $changed", color = SkUi.color(SkRole.LIST_SECONDARY), fontSize = noteSp())
            }
        }
    }
}

