package shiroikuma.sehon.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatIndentIncrease
import androidx.compose.material.icons.automirrored.rounded.Rule
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.FormatLineSpacing
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.LocalLibrary
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.ShortText
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.VerticalAlignCenter
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.util.Locale
import shiroikuma.sehon.R
import shiroikuma.sehon.core.meta.FileName
import shiroikuma.sehon.core.meta.LanguageCodes
import shiroikuma.sehon.sk.ActionRow
import shiroikuma.sehon.sk.NumberRow
import shiroikuma.sehon.sk.RowNote
import shiroikuma.sehon.sk.SectionHeader
import shiroikuma.sehon.sk.SkBackup
import shiroikuma.sehon.sk.SkDialog
import shiroikuma.sehon.sk.SkPill
import shiroikuma.sehon.sk.SkRole
import shiroikuma.sehon.sk.SkSize
import shiroikuma.sehon.sk.SkTextField
import shiroikuma.sehon.sk.SkUi
import shiroikuma.sehon.sk.SubHeader
import shiroikuma.sehon.sk.ToggleRow
import shiroikuma.sehon.store.SetFlag
import shiroikuma.sehon.store.SetNumber
import shiroikuma.sehon.store.SetText
import shiroikuma.sehon.store.Settings

/**
 * The app's own settings, in the form of the UI page: folding sections, each heading with its icon
 * in the colour of what the section is, pills for what is tapped and explained rows for the rest.
 * Sections: Output, File name, Converted books, Lookup. Every setting travels in Export / Import.
 */
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize().background(SkUi.color(SkRole.GROUND))) {
        TitleBar(stringResource(R.string.set_title), onBack)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Section("set_output", R.string.set_sec_output, Icons.Rounded.Folder, SkRole.SEC_REACH) { OutputSection() }
            Section("set_name", R.string.set_sec_name, Icons.Rounded.DriveFileRenameOutline, SkRole.SEC_WORDS) { NameSection() }
            Section("set_books", R.string.set_sec_books, Icons.Rounded.AutoStories, SkRole.SEC_FRAME) { BooksSection() }
            Section("set_lookup", R.string.set_sec_lookup, Icons.Rounded.TravelExplore, SkRole.SEC_CONTROLS) { LookupSection() }
            Spacer(Modifier.height(SkUi.dp(SkSize.GROUP_SPACING) * 2 + 24.dp))
        }
    }
}

/** A folding section: folded until opened, and remembered with the sections of the UI page. */
@Composable
private fun Section(key: String, title: Int, icon: ImageVector, tint: SkRole, content: @Composable () -> Unit) {
    val open = key in SkUi.openSections
    SectionHeader(stringResource(title), icon, SkUi.color(tint), open) { SkUi.setSectionOpen(key, !open) }
    if (open) content()
}

/** The directories: the library the reader reads from, the export directory, and where the original of a repaired book goes. */
@Composable
private fun OutputSection() {
    DirectoryRow(SetText.LIBRARY_DIR, R.string.set_library_dir, R.string.set_library_dir_note, Icons.Rounded.LocalLibrary, SkRole.PLACE_LIBRARY, main = true)
    DirectoryRow(SetText.EXPORT_DIR, R.string.set_export_dir, R.string.set_export_dir_note, Icons.Rounded.SaveAlt, SkRole.PLACE_EXPORT, main = false)
    DirectoryRow(SetText.BACKUP_DIR, R.string.set_backup_dir, R.string.set_backup_dir_note, Icons.Rounded.Inventory2, SkRole.ICON_SHARE, main = false)
}

/** A directory chosen through the system's picker; the right to it is kept across restarts. Unset, the row's explanation is in the warning's red. */
@Composable
private fun DirectoryRow(setting: SetText, label: Int, note: Int, icon: ImageVector, tint: SkRole, main: Boolean) {
    val context = LocalContext.current
    var again by remember { mutableStateOf(0) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        if (tree == null) return@rememberLauncherForActivityResult
        runCatching { context.contentResolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
        Settings.set(setting, tree.toString())
        again++
    }
    val granted = again.let { Settings.directory(context, setting) }
    val shown = granted?.let { SkBackup.directoryName(it.toString()) } ?: stringResource(R.string.set_dir_unset)
    ActionRow(stringResource(label, shown), icon, tint, description = stringResource(note), descriptionWarns = granted == null, main = main, opens = true, find = stringResource(label, "").trim().trimEnd(':', '：')) {
        runCatching { picker.launch(Settings.value(setting).takeIf { it.isNotEmpty() }?.let(Uri::parse)) }
    }
}

/** File name: what stands before the language's number, how a title is formed, and the language table. */
@Composable
private fun NameSection() {
    var editing by remember { mutableStateOf<String?>(null) }
    RowNote(stringResource(R.string.set_name_intro))
    ActionRow(stringResource(R.string.set_name_prefix, Settings.value(SetText.NAME_PREFIX)), Icons.Rounded.Tag, description = stringResource(R.string.set_name_prefix_note), opens = true,
        find = stringResource(R.string.set_name_prefix, "").trim().trimEnd(':', '：')) { editing = PREFIX }
    ToggleRow(stringResource(R.string.set_name_sentence), Settings.on(SetFlag.SENTENCE_CASE), description = stringResource(R.string.set_name_sentence_note), icon = Icons.Rounded.TextFields, tint = SkRole.FORM_TITLE_ICON) { Settings.set(SetFlag.SENTENCE_CASE, it) }
    ToggleRow(stringResource(R.string.set_name_article), Settings.on(SetFlag.ARTICLE_LAST), description = stringResource(R.string.set_name_article_note), icon = Icons.Rounded.SwapHoriz, tint = SkRole.FORM_TITLE_ICON) { Settings.set(SetFlag.ARTICLE_LAST, it) }

    SubHeader(stringResource(R.string.set_name_languages))
    RowNote(stringResource(R.string.set_name_languages_note), level = 2)
    Settings.languages.forEach { (code, number) ->
        ActionRow(languageName(code) + " (" + code + ") → " + number, Icons.Rounded.Translate, SkRole.FORM_LANGUAGE_ICON, level = 2, opens = true, find = null) { editing = code }
    }
    ActionRow(stringResource(R.string.set_name_otherwise, Settings.value(SetText.NAME_OTHERWISE)), Icons.Rounded.MoreHoriz, description = stringResource(R.string.set_name_otherwise_note), level = 2, opens = true,
        find = stringResource(R.string.set_name_otherwise, "").trim().trimEnd(':', '：', '→', ' ')) { editing = OTHERWISE }
    ActionRow(stringResource(R.string.set_name_add), Icons.Rounded.Add, SkRole.ICON_CALL, level = 2, opens = true) { editing = NEW }
    ActionRow(stringResource(R.string.set_name_reset), Icons.Rounded.RestartAlt, SkRole.ICON_CALL, description = stringResource(R.string.set_name_reset_note), level = 2) {
        Settings.reset(SetText.NAME_LANGUAGES); Settings.reset(SetText.NAME_OTHERWISE); Settings.reset(SetText.NAME_PREFIX)
    }
    editing?.let { NameDialog(it) { editing = null } }
}

private const val PREFIX = "\u0000prefix"
private const val OTHERWISE = "\u0000otherwise"
private const val NEW = "\u0000new"

/** The dialog behind a row of the file name: the prefix, the number of the other languages, a language's number, or a new language. */
@Composable
private fun NameDialog(what: String, onDismiss: () -> Unit) {
    val table = Settings.languages
    var code by remember { mutableStateOf("") }
    var value by remember { mutableStateOf(when (what) { PREFIX -> Settings.value(SetText.NAME_PREFIX); OTHERWISE -> Settings.value(SetText.NAME_OTHERWISE); NEW -> ""; else -> table[what].orEmpty() }) }
    val language = what != PREFIX && what != OTHERWISE
    val iso = LanguageCodes.iso3(code)
    val valid = when {
        what == PREFIX -> true
        what == NEW -> iso.isNotEmpty() && value.isNotBlank()
        else -> value.isNotBlank()
    }
    SkDialog(
        onDismiss = onDismiss,
        title = when (what) { PREFIX -> stringResource(R.string.set_name_prefix_title); OTHERWISE -> stringResource(R.string.set_name_otherwise_title); NEW -> stringResource(R.string.set_name_add); else -> languageName(what) + " (" + what + ")" },
        icon = if (language) Icons.Rounded.Translate else Icons.Rounded.Tag, iconTint = SkUi.color(if (language) SkRole.FORM_LANGUAGE_ICON else SkRole.ICON_VIEW),
        buttons = {
            if (language && what != NEW) SkPill(stringResource(R.string.set_name_remove), icon = Icons.Rounded.DeleteForever, destructive = true) { Settings.storeLanguages(table - what); onDismiss() }
            SkPill(stringResource(R.string.sk_cancel), onClick = onDismiss)
            SkPill(stringResource(R.string.sk_ok), main = true, enabled = valid) {
                when (what) {
                    PREFIX -> Settings.set(SetText.NAME_PREFIX, FileName.clean(value.trim()))
                    OTHERWISE -> Settings.set(SetText.NAME_OTHERWISE, FileName.clean(value.trim()))
                    NEW -> Settings.storeLanguages(table + (iso to FileName.clean(value.trim())))
                    else -> Settings.storeLanguages(table + (what to FileName.clean(value.trim())))
                }
                onDismiss()
            }
        },
    ) {
        if (what == NEW) {
            Text(stringResource(R.string.set_name_code))
            Spacer(Modifier.height(4.dp))
            SkTextField(code, { v -> code = v.filter { it.isLetter() }.take(3).lowercase(Locale.ROOT) }, singleLine = true, hint = "ita")
            if (iso.isNotEmpty()) Text(languageName(iso) + " (" + iso + ")", color = SkUi.color(SkRole.TEXT_NOTE), modifier = Modifier.padding(top = 3.dp))
            Spacer(Modifier.height(10.dp))
        }
        Text(stringResource(when (what) { PREFIX -> R.string.set_name_prefix_ask; else -> R.string.set_name_number_ask }))
        Spacer(Modifier.height(4.dp))
        SkTextField(value, { v -> value = if (what == PREFIX) v.take(40) else v.filter { it.isLetterOrDigit() }.take(8) }, singleLine = true)
    }
}

/** Converted books: the values of the sheet the converter appends, the largest file of a book, and how bright a deliberate colour is made. */
@Composable
private fun BooksSection() {
    RowNote(stringResource(R.string.set_books_intro))
    fun hundredths(value: Int) = String.format(Locale.ROOT, "%.2f", value / 100f)
    NumberSetting(SetNumber.LINE_HEIGHT, R.string.set_books_line_height, R.string.set_books_line_height_note, Icons.Rounded.FormatLineSpacing) { hundredths(it) }
    NumberSetting(SetNumber.PARAGRAPH_GAP, R.string.set_books_gap, R.string.set_books_gap_note, Icons.Rounded.VerticalAlignCenter) { hundredths(it) + " em" }
    NumberSetting(SetNumber.INDENT, R.string.set_books_indent, R.string.set_books_indent_note, Icons.AutoMirrored.Rounded.FormatIndentIncrease) { hundredths(it) + " em" }
    NumberSetting(SetNumber.SPLIT_LIMIT, R.string.set_books_split, R.string.set_books_split_note, Icons.Rounded.ContentCut) { "$it kB" }
    NumberSetting(SetNumber.CONTRAST, R.string.set_books_contrast, R.string.set_books_contrast_note, Icons.Rounded.Contrast) { String.format(Locale.ROOT, "%.1f : 1", it / 100f) }
}

@Composable
private fun NumberSetting(number: SetNumber, label: Int, note: Int, icon: ImageVector, text: (Int) -> String) {
    NumberRow(stringResource(label), Settings.value(number), number.default, number.min, number.max, number.step, text, icon = icon, description = stringResource(note), onReset = { Settings.reset(number) }) { Settings.set(number, it) }
}

/** Lookup: the providers, each a switch. Nothing is looked up by itself: only a tap on "Look up" in the form asks them. */
@Composable
private fun LookupSection() {
    RowNote(stringResource(R.string.set_lookup_intro))
    ToggleRow(stringResource(R.string.set_lookup_open_library), Settings.on(SetFlag.LOOKUP_OPEN_LIBRARY), description = stringResource(R.string.set_lookup_open_library_note), icon = Icons.Rounded.TravelExplore, tint = SkRole.ICON_CALL) { Settings.set(SetFlag.LOOKUP_OPEN_LIBRARY, it) }
    ToggleRow(stringResource(R.string.set_lookup_dnb), Settings.on(SetFlag.LOOKUP_DNB), description = stringResource(R.string.set_lookup_dnb_note), icon = Icons.Rounded.TravelExplore, tint = SkRole.ICON_CALL) { Settings.set(SetFlag.LOOKUP_DNB, it) }
    ToggleRow(stringResource(R.string.set_lookup_ndl), Settings.on(SetFlag.LOOKUP_NDL), description = stringResource(R.string.set_lookup_ndl_note), icon = Icons.Rounded.TravelExplore, tint = SkRole.ICON_CALL) { Settings.set(SetFlag.LOOKUP_NDL, it) }
    ToggleRow(stringResource(R.string.set_lookup_openbd), Settings.on(SetFlag.LOOKUP_OPENBD), description = stringResource(R.string.set_lookup_openbd_note), icon = Icons.Rounded.TravelExplore, tint = SkRole.ICON_CALL) { Settings.set(SetFlag.LOOKUP_OPENBD, it) }
}
