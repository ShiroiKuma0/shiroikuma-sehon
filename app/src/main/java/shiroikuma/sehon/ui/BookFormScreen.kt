package shiroikuma.sehon.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Label
import androidx.compose.material.icons.rounded.LocalLibrary
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Sell
import androidx.compose.material.icons.rounded.ShortText
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import shiroikuma.sehon.Opened
import shiroikuma.sehon.R
import shiroikuma.sehon.core.epub.EpubMetaWriter
import shiroikuma.sehon.core.epub.EpubProblem
import shiroikuma.sehon.core.epub.EpubTrouble
import shiroikuma.sehon.core.input.BookKind
import shiroikuma.sehon.core.meta.BookMeta
import shiroikuma.sehon.core.meta.FileName
import shiroikuma.sehon.core.meta.NameParser
import shiroikuma.sehon.core.meta.Vocabulary
import shiroikuma.sehon.core.pdf.PdfTrouble
import shiroikuma.sehon.sk.RowIcon
import shiroikuma.sehon.sk.Ruled
import shiroikuma.sehon.sk.SK_EDGE
import shiroikuma.sehon.sk.SkDialog
import shiroikuma.sehon.sk.SkDivider
import shiroikuma.sehon.sk.SkPill
import shiroikuma.sehon.sk.SkRole
import shiroikuma.sehon.sk.SkSize
import shiroikuma.sehon.sk.SkTextField
import shiroikuma.sehon.sk.SkToast
import shiroikuma.sehon.sk.SkUi
import shiroikuma.sehon.sk.labelSp
import shiroikuma.sehon.sk.noteSp
import shiroikuma.sehon.sk.rowIconGutter
import shiroikuma.sehon.sk.skFold
import shiroikuma.sehon.store.Convert
import shiroikuma.sehon.store.Converted
import shiroikuma.sehon.store.Library
import shiroikuma.sehon.store.LibraryIndex
import shiroikuma.sehon.store.MadeBook
import shiroikuma.sehon.store.MadeBooks
import shiroikuma.sehon.store.Output
import shiroikuma.sehon.store.Place
import shiroikuma.sehon.store.SetFlag
import shiroikuma.sehon.store.SetText
import shiroikuma.sehon.store.Settings

/** The reader the books are made for. */
internal const val READER = "shiroikuma.shosekietsuran"

/** The name of a directory books are saved into, as a sentence carries it: "Export directory". */
@Composable
internal fun placeName(place: Place): String = stringResource(if (place == Place.LIBRARY) R.string.place_library else R.string.place_export)

internal fun placeIcon(place: Place): ImageVector = if (place == Place.LIBRARY) Icons.Rounded.LocalLibrary else Icons.Rounded.SaveAlt

internal fun placeRole(place: Place): SkRole = if (place == Place.LIBRARY) SkRole.PLACE_LIBRARY else SkRole.PLACE_EXPORT

/** A list of words that survives the screen being made anew. */
private val WORDS = listSaver<List<String>, String>({ it }, { it })

/** The name of the language [code] (ISO 639-2) in the language the app is shown in; the code itself where there is none. */
@Composable
internal fun languageName(code: String): String {
    val shown = LocalConfiguration.current.locales[0]
    return runCatching { Locale.forLanguageTag(code).getDisplayLanguage(shown) }.getOrNull()?.takeIf { it.isNotBlank() && it != code }
        ?.replaceFirstChar { if (it.isLowerCase()) it.titlecase(shown) else it.toString() } ?: code
}

/**
 * The book form: what the opened file is, and every field of its metadata — title, authors and
 * tags as chips, the language as pills, year, publisher, series, ISBN, description — with the name
 * the book will be saved under, live. The main pill is "Save" for a PDF and "Convert" for every
 * other kind; "Look up" is a thin pill beside it. An EPUB's cover stands under the file, and a
 * tap on it chooses another.
 *
 * A PDF is saved from here, into the library directory or the export directory: its metadata is
 * written and it lands there under the name shown. An EPUB is converted first and shown in the
 * preview, with what was changed, and saved from there. An EPUB that was opened again from one
 * of the two directories is a book already made: only its metadata is written anew, and every
 * other byte of it stays — so that the place the reader keeps in it holds. The other kinds come
 * with the next builds.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BookFormScreen(opened: Opened, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val kind = opened.kind ?: return
    val key = opened.uri.toString()
    // The form opens filled in with what the file and its name say about the book.
    val found = opened.meta
    var title by rememberSaveable(key) { mutableStateOf(found.title) }
    var subtitle by rememberSaveable(key) { mutableStateOf(found.subtitle) }
    var authors by rememberSaveable(key, stateSaver = WORDS) { mutableStateOf(found.authors) }
    var tags by rememberSaveable(key, stateSaver = WORDS) { mutableStateOf(found.tags) }
    var language by rememberSaveable(key) { mutableStateOf(found.language) }
    var year by rememberSaveable(key) { mutableStateOf(found.year?.toString().orEmpty()) }
    var publisher by rememberSaveable(key) { mutableStateOf(found.publisher) }
    var series by rememberSaveable(key) { mutableStateOf(found.series) }
    var seriesIndex by rememberSaveable(key) { mutableStateOf(found.seriesIndex) }
    var isbn by rememberSaveable(key) { mutableStateOf(found.isbn) }
    var description by rememberSaveable(key) { mutableStateOf(found.description) }
    var moreTags by rememberSaveable { mutableStateOf(false) }
    val vocabulary = Library.vocabulary
    val context = LocalContext.current

    // The day of publication the file named is kept as long as the year in the form is still its year.
    val date = if (year.length == 4 && found.date.startsWith(year)) found.date else year
    val meta = BookMeta(title, subtitle, authors, tags, language, year.toIntOrNull(), date, publisher, series, seriesIndex, isbn, description)
    // The name carries the title with its article at the end; the title itself, in the form and in the book, keeps it in front.
    val articleLast = Settings.on(SetFlag.ARTICLE_LAST)
    val name = FileName.of(meta, kind.output, Settings.value(SetText.NAME_PREFIX), Settings.languages, Settings.value(SetText.NAME_OTHERWISE), articleLast)
    val lookupNote = stringResource(R.string.form_lookup_note)
    val runBusy = stringResource(R.string.run_busy)
    // "Look up": the providers are asked on this tap alone.
    var looking by remember { mutableStateOf(false) }
    val epub = kind == BookKind.EPUB
    // The kinds that are converted to an EPUB; the others come with later stages.
    val converts = kind in Convert.KINDS
    // An EPUB opened again from one of the directories: its metadata alone is written.
    val again = epub && opened.origin != null
    // A picture chosen as the cover: a JPEG in the app's cache, by its path.
    var coverPath by rememberSaveable(key) { mutableStateOf<String?>(null) }
    // A PDF's cover is its first page: the picture goes in front of it, or takes its place.
    val pdf = kind == BookKind.PDF
    var coverReplace by rememberSaveable(key) { mutableStateOf(false) }
    // A PDF with its maker's restrictions keeps its pages: it gets no cover. Found once, off the main thread.
    var coverLocked by remember(key) { mutableStateOf(false) }
    LaunchedEffect(key) { if (pdf) opened.file?.let { file -> coverLocked = withContext(Dispatchers.IO) { Convert.restricted(file) } } }
    // The conversion: running, done and waiting in the preview, or failed.
    var converting by remember { mutableStateOf(false) }
    var converted by remember { mutableStateOf<Converted?>(null) }
    var failure by remember { mutableStateOf<Throwable?>(null) }

    // What lies in the two directories, read once: the form warns of a book that is there already.
    val trees = remember { Place.entries.associateWith { it.tree(context) } }
    var there by remember { mutableStateOf<Map<Place, List<String>>>(emptyMap()) }
    // The library's names come from the kept list where there is one: listing thousands of files takes seconds.
    LaunchedEffect(trees) { there = withContext(Dispatchers.IO) { trees.mapValues { (place, tree) -> if (tree == null) emptyList() else if (place == Place.LIBRARY && LibraryIndex.listedFor(tree)) LibraryIndex.names() else Output.entries(context, tree).map { it.name } } } }
    val table = Settings.languages
    val known = remember(there, table) {
        there.mapValues { (_, names) -> names.mapNotNull { n -> NameParser.template(n, table)?.let { Triple(n, skFold(it.title), it.authors.map(::skFold).toSet()) } } }
    }
    // The book this one would stand beside, in each directory: one of the same title and authors.
    val same = remember(known, title, subtitle, authors, language, articleLast) {
        val mine = skFold(FileName.nameTitle(meta, articleLast)); val people = authors.map(::skFold).toSet()
        if (mine.isBlank()) emptyMap() else known.mapNotNull { (place, books) -> books.firstOrNull { it.second == mine && it.third == people }?.let { place to it.first } }.toMap()
    }
    // The save: where to, running, or how it ended.
    var target by remember { mutableStateOf(Place.LIBRARY) }
    var saving by remember { mutableStateOf(false) }
    var outcome by remember { mutableStateOf<Output.Outcome?>(null) }
    // A book opened again from the directory it is saved into, under another name: what becomes of the old file is asked first.
    var renamed by remember { mutableStateOf(false) }
    // A book opened again from the directory it is saved into, under its own name: the save writes into that file, and is asked for first.
    var into by remember { mutableStateOf<Place?>(null) }
    val scope = rememberCoroutineScope()

    /** Writes the book as [target] into [tree]: a PDF with its new metadata, an EPUB as it was converted — or, opened again, with its new metadata alone. */
    fun write(app: Context, source: File, target: String, tree: Uri, replace: Boolean, remove: Uri?, find: ((String) -> Uri?)? = null): Output.Outcome {
        if (kind == BookKind.PDF) {
            val picture = coverPath?.takeUnless { coverLocked }?.let { runCatching { File(it).readBytes() }.getOrNull() }
            return Output.savePdf(app, source, meta, target, tree, replace, remove, find = find, cover = picture?.let { shiroikuma.sehon.core.pdf.PdfCover(it, coverReplace) })
        }
        if (kind == BookKind.DJVU) return Output.saveDjvu(app, source, meta, target, tree, replace, remove, find = find)
        val done = converted
        val picture = coverPath?.let { runCatching { File(it).readBytes() }.getOrNull() }
        return Output.saveEpub(app, target, tree, replace, remove, find) { out -> if (done != null) done.file.copyTo(out, overwrite = true) else EpubMetaWriter.rewrite(source, out, meta, cover = picture) }
    }
    val report = converted?.report?.encode().orEmpty()

    fun convert() {
        if (shiroikuma.sehon.work.Runs.on) { SkToast.show(runBusy, long = true); return }
        val source = opened.file
        if (source == null || converting) return
        converting = true
        val picture = coverPath
        scope.launch {
            val app = context.applicationContext
            val result = withContext(Dispatchers.IO) { runCatching { Convert.run(app, source, kind, meta, picture?.let { runCatching { File(it).readBytes() }.getOrNull() }) } }
            converting = false
            result.onSuccess { converted = it }.onFailure { failure = it }
        }
    }

    fun save(place: Place, replace: Boolean = false, removeOld: Boolean? = null, confirmed: Boolean = false, oldName: Boolean = false) {
        if (shiroikuma.sehon.work.Runs.on) { SkToast.show(runBusy, long = true); return }
        val source = opened.file
        val tree = trees[place]
        if (tree == null || source == null || saving) return
        target = place
        if (opened.origin == place && opened.name != name && removeOld == null && !oldName) { renamed = true; return }
        // "Keep the old name": the new metadata goes into the file as it is called, and nothing is renamed.
        val name = if (oldName) opened.name else name
        // A book saved again where it was opened from, under its own name, is that very file: the save writes into it,
        // and never without a word (白い熊, 2026-12-28: "So it overwrites the file without warning? Wrong.").
        val own = opened.origin == place && opened.name == name
        if (own && !confirmed && !oldName) { into = place; return }
        saving = true
        // Where a name lies is known without listing the directory: it is the file that was opened, or the library's kept list says.
        val find: ((String) -> Uri?)? = when {
            own -> { n -> opened.uri.takeIf { n == opened.name } }
            place == Place.LIBRARY && LibraryIndex.listedFor(tree) -> LibraryIndex::uri
            else -> null
        }
        scope.launch {
            val result = withContext(Dispatchers.IO) { write(context.applicationContext, source, name, tree, replace || own, opened.uri.takeIf { removeOld == true }, find) }
            saving = false
            if (result is Output.Outcome.Saved) {
                MadeBooks.add(
                    MadeBook(result.name, FileName.title(meta), authors.joinToString(" & "), kind.label, kind == BookKind.PDF, System.currentTimeMillis(), report, place.key, result.uri.toString()),
                    gone = setOfNotNull(result.name, opened.name.takeIf { removeOld == true }),
                )
                there = there + (place to (there[place].orEmpty() - setOfNotNull(opened.name.takeIf { removeOld == true }) + result.name))
                if (place == Place.LIBRARY) LibraryIndex.saved(context, result.name, result.uri)
            }
            outcome = result
        }
    }

    /**
     * A book of the library whose name changes with its metadata: the metadata is written into
     * the file under its old name first, and then 白い熊 書籍閲覧 gives the file its new name — the
     * reader alone can carry the book's place, highlights and notes over. Where the reader does
     * not rename it, the book stays under its old name, with its new metadata.
     */
    fun saveRenamed() {
        val source = opened.file
        val tree = trees[Place.LIBRARY]
        if (tree == null || source == null || saving) return
        saving = true
        scope.launch {
            val app = context.applicationContext
            val result = withContext(Dispatchers.IO) {
                val saved = write(app, source, opened.name, tree, replace = true, remove = null, find = { n -> opened.uri.takeIf { n == opened.name } })
                if (saved !is Output.Outcome.Saved) return@withContext saved
                val answer = LibraryIndex.renameOne(app, opened.name, name)
                val reason = answer.reason ?: return@withContext Output.Outcome.Saved(name, LibraryIndex.uri(name) ?: Output.entries(app, tree).firstOrNull { it.name == name }?.uri ?: saved.uri)
                Output.Outcome.Unrenamed(saved.name, saved.uri, reason)
            }
            saving = false
            val final = when (result) { is Output.Outcome.Saved -> result.name to result.uri; is Output.Outcome.Unrenamed -> result.name to result.uri; else -> null }
            if (final != null) {
                MadeBooks.add(
                    MadeBook(final.first, FileName.title(meta), authors.joinToString(" & "), kind.label, kind == BookKind.PDF, System.currentTimeMillis(), report, Place.LIBRARY.key, final.second.toString()),
                    gone = setOf(final.first, opened.name),
                )
                there = there + (Place.LIBRARY to (there[Place.LIBRARY].orEmpty() - opened.name + final.first))
                LibraryIndex.saved(context, final.first, final.second)
            }
            outcome = result
        }
    }

    if (looking) LookupDialog(meta, opened.file, kind, coverable = (converts && !again) || (pdf && !coverLocked), onDismiss = { looking = false }) { taken, cover ->
        looking = false
        title = taken.title; subtitle = taken.subtitle; authors = taken.authors; language = taken.language; year = taken.year?.toString().orEmpty()
        publisher = taken.publisher; series = taken.series; seriesIndex = taken.seriesIndex; isbn = taken.isbn; description = taken.description
        if (cover != null) coverPath = cover
    }
    val made = converted
    if (made != null) PreviewScreen(made, name, saving, target, ready = { trees[it] != null }, onSave = { save(it) }, onBack = { if (!saving) converted = null })
    else Column(Modifier.fillMaxSize().background(SkUi.color(SkRole.GROUND))) {
        TitleBar(stringResource(R.string.form_title), onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            // What was opened, and what the app does with a file of its kind.
            Field(stringResource(R.string.form_source), when (kind) { BookKind.PDF -> Icons.Rounded.PictureAsPdf; BookKind.DJVU -> Icons.Rounded.Collections; else -> Icons.AutoMirrored.Rounded.MenuBook },
                when (kind) { BookKind.PDF -> SkRole.KIND_PDF; BookKind.DJVU -> SkRole.KIND_DJVU; else -> SkRole.FORM_SOURCE_ICON }, tag = opened.name, qualifier = kind.label + " · " + humanSize(opened.bytes),
                note = when {
                    opened.replica -> stringResource(R.string.form_source_replica)
                    kind == BookKind.PDF && opened.origin != null -> stringResource(R.string.form_source_pdf_again, placeName(opened.origin))
                    kind == BookKind.PDF -> stringResource(R.string.form_source_pdf)
                    kind == BookKind.DJVU && opened.origin != null -> stringResource(R.string.form_source_djvu_again, placeName(opened.origin))
                    kind == BookKind.DJVU -> stringResource(R.string.form_source_djvu)
                    again -> stringResource(R.string.form_source_again, placeName(opened.origin))
                    converts -> stringResource(R.string.form_source_epub)
                    else -> stringResource(R.string.form_source_other)
                })

            // The cover, where it is seen: the book's own, or the picture chosen in its place. A tap on it chooses another.
            if (converts) CoverField(opened.file, kind, coverPath) { coverPath = it }
            else if (pdf) CoverField(opened.file, kind, coverPath, replace = coverReplace, onReplace = { coverReplace = it }, locked = coverLocked) { coverPath = it }

            // Where the name carries the title otherwise than the book does — its article at the end — the field says so.
            Field(stringResource(R.string.form_field_title), Icons.Rounded.Title, SkRole.FORM_TITLE_ICON,
                note = if (FileName.nameTitle(meta, articleLast) != FileName.title(meta)) stringResource(R.string.form_title_note) else null) { SkTextField(title, { title = it }, singleLine = true) }

            Field(stringResource(R.string.form_field_subtitle), Icons.Rounded.ShortText, SkRole.FORM_TITLE_ICON, note = stringResource(R.string.form_subtitle_note)) { SkTextField(subtitle, { subtitle = it }, singleLine = true) }

            Field(stringResource(R.string.form_field_authors), Icons.Rounded.Person, SkRole.FORM_AUTHOR_ICON, note = stringResource(R.string.form_authors_note)) {
                Chosen(authors) { authors = authors - it }
                // What is typed is looked up among the authors of the books made before: a tap on one takes it.
                AddField(stringResource(R.string.form_add_author), { vocabulary.authorsLike(it, 8).filter { a -> a !in authors } }) { if (it !in authors) authors = authors + it }
            }
            Field(stringResource(R.string.form_field_tags), Icons.Rounded.Label, SkRole.FORM_TAG_ICON, note = stringResource(R.string.form_tags_note)) {
                // What the book carries, thick and with its ✕ …
                Chosen(tags) { tags = tags - it }
                // … and, apart from it, what the library uses most: two lines of dim proposals, each taken by a tap.
                Caption(stringResource(R.string.form_tags_proposed))
                FlowRow(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), maxLines = 2) {
                    vocabulary.tagsByUse.asSequence().filter { it !in tags }.take(40).forEach { tag -> Proposal(tag) { tags = tags + tag } }
                }
                SkPill(stringResource(R.string.form_more_tags), opens = true, icon = Icons.Rounded.Sell, iconTint = SkUi.color(SkRole.FORM_TAG_ICON), textSize = noteSp()) { moreTags = true }
            }

            Field(stringResource(R.string.form_field_language), Icons.Rounded.Translate, SkRole.FORM_LANGUAGE_ICON, note = stringResource(R.string.form_language_note)) {
                // The languages of the file-name table, as pills: the chosen one is the thick one; a tap on it takes the choice back.
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Settings.languages.keys.forEach { code ->
                        SkPill(languageName(code), main = language == code, textSize = noteSp()) {
                            language = if (language == code) "" else code
                        }
                    }
                }
            }

            Field(stringResource(R.string.form_field_published), Icons.Rounded.Event, SkRole.FORM_DATE_ICON, note = stringResource(R.string.form_published_note)) {
                SkTextField(year, { v -> year = v.filter { it.isDigit() }.take(4) }, Modifier.width(120.dp), singleLine = true)
            }
            Field(stringResource(R.string.form_field_publisher), Icons.Rounded.Business, SkRole.FORM_PUBLISHER_ICON) { SkTextField(publisher, { publisher = it }, singleLine = true) }
            Field(stringResource(R.string.form_field_series), Icons.Rounded.CollectionsBookmark, SkRole.FORM_SERIES_ICON, note = stringResource(R.string.form_series_note)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SkTextField(series, { series = it }, Modifier.weight(1f), singleLine = true)
                    Spacer(Modifier.width(8.dp))
                    SkTextField(seriesIndex, { v -> seriesIndex = v.filter { it.isDigit() || it == '.' }.take(6) }, Modifier.width(72.dp), singleLine = true, hint = "#")
                }
            }
            Field(stringResource(R.string.form_field_isbn), Icons.Rounded.QrCode2, SkRole.FORM_ISBN_ICON) {
                SkTextField(isbn, { v -> isbn = v.filter { it.isDigit() || it == 'x' || it == 'X' || it == '-' }.take(17) }, singleLine = true)
            }
            Field(stringResource(R.string.form_field_description), Icons.AutoMirrored.Rounded.Notes, SkRole.FORM_DESCRIPTION_ICON) { SkTextField(description, { description = it }) }

            // The name the book is saved under, as it comes out of the fields above.
            Field(stringResource(R.string.form_field_name), Icons.Rounded.DriveFileRenameOutline, SkRole.FORM_NAME_ICON, tag = name, tagRole = SkRole.FORM_NAME_TEXT,
                note = stringResource(R.string.form_name_note))
            same.forEach { (place, other) ->
                Text(if (other == name) stringResource(R.string.form_exists_name, placeName(place)) else stringResource(R.string.form_exists_book, placeName(place), other),
                    color = SkUi.color(SkRole.TEXT_UNSET), fontSize = noteSp(), modifier = Modifier.padding(start = SK_EDGE + rowIconGutter(), end = SK_EDGE, top = 4.dp))
            }
            Spacer(Modifier.height(12.dp))
        }
        SkDivider()
        // The actions: the one the form is for, thick; the others thin. What does not work yet says so, held or tapped.
        FlowRow(Modifier.fillMaxWidth().padding(horizontal = SK_EDGE, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SkPill(stringResource(R.string.form_lookup), icon = Icons.Rounded.TravelExplore, iconTint = SkUi.color(SkRole.FORM_LOOKUP_ICON), enabled = !saving && !converting && (title.isNotBlank() || isbn.isNotBlank()), onLongClick = { SkToast.show(lookupNote, long = true) }) { looking = true }
            if (kind.keeps || again) {
                // One pill for each directory; the library, which the app is for, is the thick one.
                val ready = !saving && opened.file != null && FileName.title(meta).isNotBlank()
                Place.entries.forEach { place ->
                    val unset = stringResource(R.string.place_unset, placeName(place))
                    // Where the save would write into the very file that was opened, the pill says so.
                    val own = opened.origin == place && opened.name == name
                    SkPill(
                        stringResource(if (saving && target == place) R.string.form_saving else if (own) R.string.form_save_into else if (place == Place.LIBRARY) R.string.form_save_library else R.string.form_save_export),
                        main = place == Place.LIBRARY, icon = placeIcon(place), iconTint = SkUi.color(placeRole(place)), enabled = ready && trees[place] != null,
                        onLongClick = { if (trees[place] == null) SkToast.show(unset, long = true) },
                    ) { save(place) }
                }
            } else {
                val convertNote = stringResource(R.string.form_convert_note)
                SkPill(stringResource(if (converting) R.string.form_converting else R.string.form_convert), main = true, icon = Icons.Rounded.AutoStories, iconTint = SkUi.color(SkRole.KIND_EPUB),
                    enabled = !converting && opened.file != null && FileName.title(meta).isNotBlank(), onLongClick = { SkToast.show(convertNote, long = true) }) { convert() }
            }
        }
        when {
            trees.values.all { it == null } -> Text(stringResource(R.string.home_no_output), color = SkUi.color(SkRole.TEXT_UNSET), fontSize = noteSp(), modifier = Modifier.padding(start = SK_EDGE, end = SK_EDGE, bottom = 8.dp))
            opened.file == null -> Text(stringResource(R.string.form_unread), color = SkUi.color(SkRole.TEXT_UNSET), fontSize = noteSp(), modifier = Modifier.padding(start = SK_EDGE, end = SK_EDGE, bottom = 8.dp))
            // A book of the library is written to where it lies: the reader should not have it open meanwhile.
            opened.origin == Place.LIBRARY -> Text(stringResource(R.string.form_library_open), color = SkUi.color(SkRole.TEXT_NOTE), fontSize = noteSp(), modifier = Modifier.padding(start = SK_EDGE, end = SK_EDGE, bottom = 8.dp))
        }
    }
    if (moreTags) TagsDialog(vocabulary, tags, { tags = it }) { moreTags = false }
    failure?.let { e ->
        val locked = (e as? EpubProblem)?.trouble
        SkDialog(
            onDismiss = { failure = null }, title = stringResource(if (locked != null) R.string.epub_refused_title else R.string.convert_failed_title), icon = if (locked != null) Icons.Rounded.Lock else Icons.Rounded.Warning, warns = true,
            buttons = { SkPill(stringResource(R.string.sk_ok), main = true) { failure = null } },
        ) {
            if (locked != null) Text(lockedText(locked))
            // A book whose text does not fit into the memory the phone gives the app: said in plain words, not as a fault.
            else if (e is OutOfMemoryError) Text(stringResource(R.string.convert_failed_memory, humanSize(opened.bytes)))
            else { Text(stringResource(R.string.convert_failed_text)); Spacer(Modifier.height(8.dp)); Text(e.message ?: e.javaClass.simpleName, fontFamily = FontFamily.Monospace, fontSize = noteSp()) }
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.nothing_saved))
        }
    }
    when (val o = outcome) {
        is Output.Outcome.Saved -> {
            // The reader the books are made for is brought to the front on a tap; it is sent no file, which would make it a second copy.
            val reader = remember { runCatching { context.packageManager.getLaunchIntentForPackage(READER) }.getOrNull() }
            SkDialog(
                onDismiss = { outcome = null; onBack() }, title = stringResource(R.string.saved_title), icon = Icons.Rounded.CheckCircle, iconTint = SkUi.color(SkRole.ICON_CALL),
                buttons = {
                    if (reader != null) SkPill(stringResource(R.string.saved_open_reader), icon = Icons.AutoMirrored.Rounded.MenuBook, iconTint = SkUi.color(SkRole.KIND_EPUB)) {
                        outcome = null; onBack(); runCatching { context.startActivity(reader) }
                    }
                    SkPill(stringResource(R.string.sk_ok), main = true) { outcome = null; onBack() }
                },
            ) {
                Text(o.name, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = noteSp())
                Spacer(Modifier.height(8.dp))
                Text(stringResource(when { o.name != name -> R.string.saved_renamed_text; kind == BookKind.PDF -> R.string.saved_pdf_text; kind == BookKind.DJVU -> R.string.saved_djvu_text; again -> R.string.saved_again_text; else -> R.string.saved_epub_text }, placeName(target)))
            }
        }
        is Output.Outcome.Unrenamed -> SkDialog(
            onDismiss = { outcome = null; onBack() }, title = stringResource(R.string.unrenamed_title), icon = Icons.Rounded.Warning, warns = true,
            buttons = { SkPill(stringResource(R.string.sk_ok), main = true) { outcome = null; onBack() } },
        ) {
            Text(stringResource(R.string.unrenamed_text))
            Spacer(Modifier.height(8.dp))
            Text(o.name, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = noteSp())
            Spacer(Modifier.height(8.dp))
            Text(renameReason(o.reason))
        }
        is Output.Outcome.Half -> SkDialog(
            onDismiss = { outcome = null }, title = stringResource(R.string.half_title), icon = Icons.Rounded.Warning, warns = true,
            buttons = { SkPill(stringResource(R.string.sk_ok), main = true) { outcome = null } },
        ) {
            Text(stringResource(R.string.half_text, placeName(target)))
            Spacer(Modifier.height(8.dp))
            Text(o.part, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = noteSp())
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.half_do, o.name))
        }
        is Output.Outcome.Exists -> SkDialog(
            onDismiss = { outcome = null }, title = stringResource(R.string.exists_title), icon = Icons.Rounded.Warning, warns = true,
            buttons = {
                SkPill(stringResource(R.string.exists_replace), icon = Icons.Rounded.DeleteForever, destructive = true) { outcome = null; save(target, replace = true, removeOld = false) }
                SkPill(stringResource(R.string.sk_cancel), main = true) { outcome = null }
            },
        ) {
            Text(o.name, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = noteSp())
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.exists_text, placeName(target)))
        }
        is Output.Outcome.Refused -> SkDialog(
            onDismiss = { outcome = null }, title = stringResource(R.string.pdf_refused_title), icon = Icons.Rounded.Warning, warns = true,
            buttons = { SkPill(stringResource(R.string.sk_ok), main = true) { outcome = null } },
        ) {
            Text(stringResource(when (o.trouble) { PdfTrouble.ENCRYPTED -> R.string.pdf_refused_encrypted; PdfTrouble.DRM -> R.string.pdf_refused_drm; PdfTrouble.DAMAGED -> R.string.pdf_refused_damaged; PdfTrouble.RESTRICTED -> R.string.pdf_refused_restricted }))
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.nothing_saved))
        }
        is Output.Outcome.Locked -> SkDialog(
            onDismiss = { outcome = null }, title = stringResource(R.string.epub_refused_title), icon = Icons.Rounded.Lock, warns = true,
            buttons = { SkPill(stringResource(R.string.sk_ok), main = true) { outcome = null } },
        ) {
            Text(lockedText(o.trouble))
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.nothing_saved))
        }
        is Output.Outcome.Failed -> SkDialog(
            onDismiss = { outcome = null }, title = stringResource(R.string.save_failed_title), icon = Icons.Rounded.Warning, warns = true,
            buttons = { SkPill(stringResource(R.string.sk_ok), main = true) { outcome = null } },
        ) {
            Text(stringResource(R.string.save_failed_text, placeName(target)))
            Spacer(Modifier.height(8.dp))
            Text(o.reason, fontFamily = FontFamily.Monospace, fontSize = noteSp())
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.nothing_saved))
        }
        null -> Unit
    }
    into?.let { place ->
        SkDialog(
            onDismiss = { into = null }, title = stringResource(R.string.into_title), icon = placeIcon(place), iconTint = SkUi.color(placeRole(place)),
            buttons = {
                SkPill(stringResource(R.string.into_go), main = true, icon = Icons.Rounded.Save, iconTint = SkUi.color(placeRole(place))) { into = null; save(place, confirmed = true) }
                SkPill(stringResource(R.string.sk_cancel)) { into = null }
            },
        ) {
            Text(stringResource(R.string.into_text, placeName(place)))
            Spacer(Modifier.height(8.dp))
            Text(opened.name, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = noteSp())
            Spacer(Modifier.height(8.dp))
            Text(stringResource(when (kind) { BookKind.PDF -> R.string.into_pdf; BookKind.DJVU -> R.string.into_djvu; else -> R.string.into_epub }))
            if (place == Place.LIBRARY) { Spacer(Modifier.height(8.dp)); Text(stringResource(R.string.form_library_open), color = SkUi.color(SkRole.TEXT_NOTE), fontSize = noteSp()) }
        }
    }
    if (renamed) SkDialog(
        onDismiss = { renamed = false }, title = stringResource(R.string.renamed_title), icon = Icons.Rounded.DriveFileRenameOutline, iconTint = SkUi.color(SkRole.FORM_NAME_ICON),
        buttons = {
            // In the library the reader does the renaming, and nothing it keeps for the book is lost; elsewhere the old file can simply go.
            if (target == Place.LIBRARY) SkPill(stringResource(R.string.renamed_go), main = true, icon = Icons.Rounded.DriveFileRenameOutline, iconTint = SkUi.color(SkRole.FORM_NAME_ICON)) { renamed = false; saveRenamed() }
            else SkPill(stringResource(R.string.renamed_remove), icon = Icons.Rounded.DeleteForever, destructive = true) { renamed = false; save(target, removeOld = true) }
            SkPill(stringResource(R.string.renamed_old), icon = Icons.Rounded.Save, iconTint = SkUi.color(placeRole(target))) { renamed = false; save(target, oldName = true) }
            SkPill(stringResource(R.string.renamed_keep)) { renamed = false; save(target, removeOld = false) }
            SkPill(stringResource(R.string.sk_cancel), main = target != Place.LIBRARY) { renamed = false }
        },
    ) {
        Text(stringResource(R.string.renamed_text, placeName(target)))
        Spacer(Modifier.height(8.dp))
        Text(opened.name, fontFamily = FontFamily.Monospace, fontSize = noteSp())
        Text("⇒ $name", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = noteSp())
        if (target == Place.LIBRARY) { Spacer(Modifier.height(8.dp)); Text(stringResource(R.string.renamed_reader)) }
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.renamed_old_note))
    }
}

/** Why an EPUB is not converted, in a sentence. Nothing is done about a lock: the book stays as it is. */
@Composable
private fun lockedText(trouble: EpubTrouble): String = stringResource(when (trouble) {
    EpubTrouble.NOT_AN_EPUB -> R.string.epub_refused_none
    EpubTrouble.DRM_ADOBE -> R.string.epub_refused_adobe
    EpubTrouble.DRM_LCP -> R.string.epub_refused_lcp
    EpubTrouble.DRM_APPLE -> R.string.epub_refused_apple
    EpubTrouble.DRM_OTHER -> R.string.epub_refused_other
    EpubTrouble.DRM_LIT -> R.string.epub_refused_lit
    EpubTrouble.DRM_KINDLE -> R.string.epub_refused_kindle
    EpubTrouble.PASSWORD -> R.string.epub_refused_password
})

/**
 * The cover, as a field of the form: the one the book carries, or a picture of the phone chosen
 * in its place — shown, so that it is seen without asking for it. A tap on the picture shows it
 * as large as the screen ([CoverView]); the pill beneath it opens the phone's pictures. A PDF's
 * cover is its first page, drawn by the phone; a picture chosen for it goes in front of that page
 * or takes its place ([replace], [onReplace]) — unless the PDF is [locked] by its maker's
 * restrictions, whose pages stay as they are. The picture is turned upright, made no larger
 * than a cover needs and kept as a JPEG in the app's cache; it goes into the book when the book
 * is converted or saved.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CoverField(source: File?, kind: BookKind, chosen: String?, replace: Boolean = false, onReplace: ((Boolean) -> Unit)? = null, locked: Boolean = false, onChosen: (String?) -> Unit) {
    val pdf = kind == BookKind.PDF
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var none by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var large by remember { mutableStateOf(false) }
    LaunchedEffect(source, chosen) {
        val picture = withContext(Dispatchers.IO) {
            val picked = chosen?.let { runCatching { File(it).readBytes() }.getOrNull() }
            if (picked == null && pdf) return@withContext source?.let { Convert.firstPage(it) }
            val bytes = picked ?: source?.let { Convert.ownCover(context, it, kind) } ?: return@withContext null
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 900) sample *= 2
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            }.getOrNull()
        }
        shown = picture
        none = picture == null
    }
    val failed = stringResource(R.string.cover_failed)
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            val path = withContext(Dispatchers.IO) {
                val bytes = Convert.picture(context.applicationContext, uri) ?: return@withContext null
                runCatching { File(File(context.cacheDir, "incoming").apply { mkdirs() }, "cover-" + System.currentTimeMillis() + ".jpg").apply { writeBytes(bytes) }.path }.getOrNull()
            }
            busy = false
            if (path != null) onChosen(path) else SkToast.show(failed, long = true)
        }
    }
    val choose: () -> Unit = { if (!busy && source != null && !locked) runCatching { pick.launch("image/*") }.onFailure { SkToast.show(failed, long = true) } }
    val label = stringResource(R.string.cover_choose)
    Field(stringResource(R.string.form_cover), Icons.Rounded.Image, SkRole.FORM_COVER_ICON, note = stringResource(if (!pdf) R.string.form_cover_note else if (locked) R.string.form_cover_note_locked else R.string.form_cover_note_pdf)) {
        Caption(stringResource(when {
            chosen != null -> R.string.cover_is_chosen
            none -> if (pdf) R.string.cover_pdf_none else R.string.cover_is_none
            else -> if (pdf) R.string.cover_is_first_page else R.string.cover_is_own
        }), strong = true)
        shown?.let { picture ->
            val shape = RoundedCornerShape(6.dp)
            Image(
                picture.asImageBitmap(), label, contentScale = ContentScale.Fit,
                modifier = Modifier.padding(bottom = 8.dp).height(COVER_HEIGHT).aspectRatio(picture.width.toFloat() / picture.height.coerceAtLeast(1), matchHeightConstraintsFirst = true)
                    .clip(shape).border(SkUi.dp(SkSize.PILL_REGULAR), SkUi.color(SkRole.FIELD_FRAME), shape).clickable { large = true },
            )
            if (large) CoverView(picture, label = stringResource(R.string.form_cover)) { large = false }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SkPill(label, opens = true, icon = Icons.Rounded.AddPhotoAlternate, iconTint = SkUi.color(SkRole.FORM_COVER_ICON), textSize = noteSp(), enabled = !busy && source != null && !locked) { choose() }
            if (chosen != null) SkPill(stringResource(if (pdf) R.string.cover_pdf_leave else R.string.cover_own), icon = Icons.AutoMirrored.Rounded.Undo, textSize = noteSp(), enabled = !busy) { onChosen(null) }
        }
        // A picture for a PDF: before the first page, or in its place. The one that holds stands out.
        if (pdf && chosen != null && onReplace != null) {
            Spacer(Modifier.height(10.dp))
            Caption(stringResource(R.string.cover_pdf_where), strong = true)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SkPill(stringResource(R.string.cover_pdf_front), main = !replace, textSize = noteSp()) { onReplace(false) }
                SkPill(stringResource(R.string.cover_pdf_replace), main = replace, textSize = noteSp()) { onReplace(true) }
            }
        }
    }
}

/** The cover as large as the screen, on the app's ground; a tap anywhere, or "back", closes it. */
@Composable
private fun CoverView(picture: android.graphics.Bitmap, label: String, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Image(
            picture.asImageBitmap(), label, contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize().background(SkUi.color(SkRole.GROUND)).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDismiss() },
        )
    }
}

/** How high the cover stands in the form. */
private val COVER_HEIGHT = 220.dp

/**
 * A field of the form, as an explained row: its icon in the colour of what the field is, the label
 * bold, a tag line in monospace where the field has one (a file's name), then what is filled in,
 * and the explanation in the note's colour — all behind the row's left rule.
 */
@Composable
private fun Field(label: String, icon: ImageVector, tint: SkRole, tag: String? = null, qualifier: String? = null, tagRole: SkRole = SkRole.TEXT_BODY, note: String? = null, content: (@Composable () -> Unit)? = null) {
    Ruled(1) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RowIcon(icon, SkUi.color(tint))
            Text(label, color = SkUi.color(SkRole.LIST_PRIMARY), fontSize = labelSp(), fontWeight = FontWeight.Bold)
        }
        Column(Modifier.padding(start = rowIconGutter(), top = 2.dp)) {
            if (tag != null) Text(tag, color = SkUi.color(tagRole), fontSize = noteSp(), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
            if (qualifier != null) Text(qualifier, color = SkUi.color(SkRole.TEXT_NOTE), fontSize = noteSp())
            if (content != null) { Spacer(Modifier.height(2.dp)); content() }
            if (note != null) Text(note, color = SkUi.color(SkRole.TEXT_NOTE), fontSize = noteSp(), modifier = Modifier.padding(top = 3.dp))
        }
    }
}

/** A small heading over a group of chips: what the group is. */
@Composable
private fun Caption(text: String, strong: Boolean = false) {
    Text(text, color = SkUi.color(if (strong) SkRole.LIST_PRIMARY else SkRole.TEXT_NOTE), fontSize = noteSp(), fontWeight = if (strong) FontWeight.Bold else null, modifier = Modifier.padding(bottom = 4.dp))
}

/**
 * The authors or the tags the book carries, under the word "Chosen": each a chip with a thick
 * frame, bold, and its ✕ — unmistakably not one of the proposals below it. Without any, it says so.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Chosen(items: List<String>, onRemove: (String) -> Unit) {
    Caption(stringResource(R.string.form_chosen), strong = true)
    if (items.isEmpty()) { Text(stringResource(R.string.form_chosen_none), color = SkUi.color(SkRole.TEXT_NOTE), fontSize = noteSp(), modifier = Modifier.padding(bottom = 10.dp)); return }
    FlowRow(Modifier.padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items.forEach { item ->
            Row(
                Modifier.clip(CircleShape).border(SkUi.dp(SkSize.PILL_MAIN), SkUi.color(SkRole.FORM_CHIP_FRAME), CircleShape).padding(start = 12.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(item, color = SkUi.color(SkRole.FORM_CHIP_TEXT), fontSize = noteSp(), fontWeight = FontWeight.Bold, maxLines = 1)
                Icon(Icons.Rounded.Close, stringResource(R.string.form_remove, item), tint = SkUi.color(SkRole.FORM_CHIP_TEXT),
                    modifier = Modifier.padding(start = 4.dp).clip(CircleShape).clickable { onRemove(item) }.padding(3.dp).size(16.dp))
            }
        }
    }
}

/** A tag or an author that is only offered: a thin, dim chip with a "+", taken by a tap. [count] is how many books of the library carry it. */
@Composable
private fun Proposal(label: String, count: Int? = null, onTake: () -> Unit) {
    val ink = SkUi.color(SkRole.FORM_PROPOSAL_TEXT)
    Row(
        Modifier.clip(CircleShape).border(SkUi.dp(SkSize.PILL_REGULAR), SkUi.color(SkRole.FORM_PROPOSAL_FRAME), CircleShape).clickable(role = Role.Button, onClick = onTake)
            .padding(start = 6.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Add, stringResource(R.string.form_add), tint = ink, modifier = Modifier.padding(end = 2.dp).size(16.dp))
        Text(label, color = ink, fontSize = noteSp(), maxLines = 1)
        if (count != null) Text("  $count", color = SkUi.color(SkRole.FORM_PROPOSAL_FRAME), fontSize = noteSp(), maxLines = 1)
    }
}

/** A field with "Add" that makes an entry of what is written; under it, what [suggest] finds for the text, each a pill that is taken by a tap. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddField(hint: String, suggest: (String) -> List<String>, onAdd: (String) -> Unit) {
    var draft by rememberSaveable { mutableStateOf("") }
    Row(verticalAlignment = Alignment.CenterVertically) {
        SkTextField(draft, { draft = it }, Modifier.weight(1f), singleLine = true, hint = hint)
        Spacer(Modifier.width(8.dp))
        SkPill(stringResource(R.string.form_add), icon = Icons.Rounded.Add, iconTint = SkUi.color(SkRole.ICON_CALL), enabled = draft.isNotBlank(), textSize = noteSp()) {
            draft.trim().takeIf { it.isNotEmpty() }?.let(onAdd); draft = ""
        }
    }
    val offered = if (draft.trim().length < 2) emptyList() else suggest(draft)
    if (offered.isNotEmpty()) FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), maxLines = 2) {
        offered.forEach { name -> Proposal(name) { onAdd(name); draft = "" } }
    }
}

/**
 * Every tag of the library, the most used first, each with the number of books that carry it.
 * The chosen ones stand at the top, apart from the rest; a tap on one of the rest takes it. The
 * field narrows the list, and what is typed and is no tag yet can be added as a new one.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagsDialog(vocabulary: Vocabulary, chosen: List<String>, onChange: (List<String>) -> Unit, onDismiss: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val all = vocabulary.tagsByUse
    val found = vocabulary.tagsLike(query)
    val fresh = query.trim()
    SkDialog(
        onDismiss = onDismiss, title = stringResource(R.string.form_field_tags), icon = Icons.Rounded.Sell, iconTint = SkUi.color(SkRole.FORM_TAG_ICON), wide = true,
        pinned = {
            ListSearchField(query, { query = it }, found.size, all.size, stringResource(R.string.form_tags_search))
            Spacer(Modifier.height(10.dp))
            Chosen(chosen) { onChange(chosen - it) }
            Caption(stringResource(R.string.form_tags_all))
        },
        buttons = { SkPill(stringResource(R.string.sk_ok), main = true, onClick = onDismiss) },
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (fresh.isNotEmpty() && fresh !in all && fresh !in chosen) {
                SkPill(stringResource(R.string.form_tag_new, fresh), icon = Icons.Rounded.Add, iconTint = SkUi.color(SkRole.ICON_CALL), textSize = noteSp()) { onChange(chosen + fresh); query = "" }
            }
            found.filter { it !in chosen }.forEach { tag -> Proposal(tag, vocabulary.tags[tag]) { onChange(chosen + tag) } }
        }
    }
}
