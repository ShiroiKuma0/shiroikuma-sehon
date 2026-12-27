package shiroikuma.sehon.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Label
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Sell
import androidx.compose.material.icons.rounded.ShortText
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.util.Locale
import shiroikuma.sehon.Opened
import shiroikuma.sehon.R
import shiroikuma.sehon.core.input.BookKind
import shiroikuma.sehon.core.meta.BookMeta
import shiroikuma.sehon.core.meta.FileName
import shiroikuma.sehon.core.meta.Vocabulary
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
import shiroikuma.sehon.store.Library
import shiroikuma.sehon.store.SetText
import shiroikuma.sehon.store.Settings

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
 * other kind; "Look up" and "Cover" are thin pills beside it.
 *
 * In this build the form opens and is filled in, and nothing is saved yet.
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

    val meta = BookMeta(title, subtitle, authors, tags, language, year.toIntOrNull(), year, publisher, series, seriesIndex, isbn, description)
    val name = FileName.of(meta, kind.output, Settings.value(SetText.NAME_PREFIX), Settings.languages, Settings.value(SetText.NAME_OTHERWISE))
    val later = stringResource(R.string.form_later)

    Column(Modifier.fillMaxSize().background(SkUi.color(SkRole.GROUND))) {
        TitleBar(stringResource(R.string.form_title), onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            // What was opened, and what the app does with a file of its kind.
            Field(stringResource(R.string.form_source), if (kind == BookKind.PDF) Icons.Rounded.PictureAsPdf else Icons.AutoMirrored.Rounded.MenuBook,
                if (kind == BookKind.PDF) SkRole.KIND_PDF else SkRole.FORM_SOURCE_ICON, tag = opened.name, qualifier = kind.label + " · " + humanSize(opened.bytes),
                note = stringResource(if (kind == BookKind.PDF) R.string.form_source_pdf else R.string.form_source_other))

            Field(stringResource(R.string.form_field_title), Icons.Rounded.Title, SkRole.FORM_TITLE_ICON) { SkTextField(title, { title = it }, singleLine = true) }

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
                        SkPill(languageName(code), main = language == code, textSize = noteSp()) { language = if (language == code) "" else code }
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
            Spacer(Modifier.height(12.dp))
        }
        SkDivider()
        // The actions: the one the form is for, thick; the others thin. None of them works in this build: held or tapped, each says so.
        FlowRow(Modifier.fillMaxWidth().padding(horizontal = SK_EDGE, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SkPill(stringResource(R.string.form_lookup), icon = Icons.Rounded.TravelExplore, iconTint = SkUi.color(SkRole.FORM_LOOKUP_ICON), enabled = false, onLongClick = { SkToast.show(later, long = true) }) {}
            SkPill(stringResource(R.string.form_cover), opens = true, icon = Icons.Rounded.Image, iconTint = SkUi.color(SkRole.FORM_COVER_ICON), enabled = false, onLongClick = { SkToast.show(later, long = true) }) {}
            SkPill(stringResource(if (kind == BookKind.PDF) R.string.form_save else R.string.form_convert), main = true, icon = if (kind == BookKind.PDF) Icons.Rounded.Save else Icons.Rounded.AutoStories,
                iconTint = SkUi.color(if (kind == BookKind.PDF) SkRole.KIND_PDF else SkRole.KIND_EPUB), enabled = false, onLongClick = { SkToast.show(later, long = true) }) {}
        }
        Text(later, color = SkUi.color(SkRole.TEXT_NOTE), fontSize = noteSp(), modifier = Modifier.padding(start = SK_EDGE, end = SK_EDGE, bottom = 8.dp))
    }
    if (moreTags) TagsDialog(vocabulary, tags, { tags = it }) { moreTags = false }
}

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
