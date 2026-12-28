package shiroikuma.sehon.ui

import android.annotation.SuppressLint
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.NavigateBefore
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.rounded.Summarize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import shiroikuma.sehon.R
import shiroikuma.sehon.core.report.ChangeReport
import shiroikuma.sehon.sk.SK_EDGE
import shiroikuma.sehon.sk.SkDivider
import shiroikuma.sehon.sk.SkPill
import shiroikuma.sehon.sk.SkRole
import shiroikuma.sehon.sk.SkSize
import shiroikuma.sehon.sk.SkToast
import shiroikuma.sehon.sk.SkUi
import shiroikuma.sehon.sk.labelSp
import shiroikuma.sehon.sk.noteSp
import shiroikuma.sehon.store.Convert
import shiroikuma.sehon.store.Converted
import shiroikuma.sehon.store.Place

/**
 * What a conversion made, before it is saved: a page of the book on the theme's ground and in
 * its text colour, as the reader will show it — with a step to the page before and after — and
 * the list of what was changed. From here the book is saved into one of the two directories;
 * Back leads to the form again, and nothing is saved.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PreviewScreen(book: Converted, name: String, saving: Boolean, target: Place, ready: (Place) -> Boolean, onSave: (Place) -> Unit, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    var report by rememberSaveable { mutableStateOf(false) }
    var page by rememberSaveable(book.file.lastModified()) { mutableStateOf(book.start) }
    Column(Modifier.fillMaxSize().background(SkUi.color(SkRole.GROUND))) {
        TitleBar(stringResource(R.string.preview_title), onBack)
        Text(name, color = SkUi.color(SkRole.FORM_NAME_TEXT), fontSize = noteSp(), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = SK_EDGE, vertical = 6.dp))
        // The two views: the page, and what was changed. The one shown is the thick one.
        FlowRow(Modifier.fillMaxWidth().padding(horizontal = SK_EDGE), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SkPill(stringResource(R.string.preview_page), main = !report, icon = Icons.AutoMirrored.Rounded.MenuBook, iconTint = SkUi.color(SkRole.KIND_EPUB), textSize = noteSp()) { report = false }
            SkPill(stringResource(R.string.preview_report), main = report, icon = Icons.Rounded.Summarize, iconTint = SkUi.color(SkRole.MADE_REPORT_ICON), textSize = noteSp()) { report = true }
        }
        if (!book.report.textKept || book.report.brokenAfter > book.report.brokenBefore) {
            Text(stringResource(R.string.preview_check_failed), color = SkUi.color(SkRole.TEXT_UNSET), fontSize = noteSp(), fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = SK_EDGE, vertical = 6.dp))
        }
        Box(Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp)) {
            if (report) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = SK_EDGE)) { ReportRows(book.report) }
            else Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = SK_EDGE), verticalAlignment = Alignment.CenterVertically) {
                    val before = stringResource(R.string.preview_before); val after = stringResource(R.string.preview_after)
                    SkPill(before, icon = Icons.AutoMirrored.Rounded.NavigateBefore, enabled = page > 0, textSize = noteSp(), onLongClick = { SkToast.show(before) }) { page-- }
                    Text(stringResource(R.string.preview_position, page + 1, book.pages.size), color = SkUi.color(SkRole.TEXT_NOTE), fontSize = noteSp(), modifier = Modifier.padding(horizontal = 10.dp).weight(1f))
                    SkPill(after, icon = Icons.AutoMirrored.Rounded.NavigateNext, enabled = page < book.pages.size - 1, textSize = noteSp(), onLongClick = { SkToast.show(after) }) { page++ }
                }
                Spacer(Modifier.padding(top = 6.dp))
                Page(book, page.coerceIn(0, maxOf(0, book.pages.size - 1)), Modifier.weight(1f).fillMaxWidth().padding(horizontal = SK_EDGE).border(SkUi.dp(SkSize.PILL_REGULAR), SkUi.color(SkRole.LIST_DIVIDER)))
            }
        }
        SkDivider()
        FlowRow(Modifier.fillMaxWidth().padding(horizontal = SK_EDGE, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Place.entries.forEach { place ->
                val unset = stringResource(R.string.place_unset, placeName(place))
                SkPill(
                    stringResource(if (saving && target == place) R.string.form_saving else if (place == Place.LIBRARY) R.string.form_save_library else R.string.form_save_export),
                    main = place == Place.LIBRARY, icon = placeIcon(place), iconTint = SkUi.color(placeRole(place)), enabled = !saving && ready(place),
                    onLongClick = { if (!ready(place)) SkToast.show(unset, long = true) },
                ) { onSave(place) }
            }
        }
        Text(stringResource(R.string.preview_note), color = SkUi.color(SkRole.TEXT_NOTE), fontSize = noteSp(), modifier = Modifier.padding(start = SK_EDGE, end = SK_EDGE, bottom = 8.dp))
    }
}

/** One page of the converted book, drawn by the system's web view from the unpacked file. It runs no script and reaches no network. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun Page(book: Converted, index: Int, modifier: Modifier) {
    val ground = SkUi.argb(SkRole.GROUND); val text = SkUi.argb(SkRole.TEXT_BODY); val link = SkUi.argb(SkRole.ACCENT)
    val file by produceState<java.io.File?>(null, book, index, ground, text) { value = withContext(Dispatchers.IO) { Convert.page(book, index, ground, text, link) } }
    val url = file?.let { Uri.fromFile(it).toString() }
    Box(modifier.background(SkUi.color(SkRole.GROUND))) {
        if (book.pages.isEmpty()) Text(stringResource(R.string.preview_no_page), color = SkUi.color(SkRole.TEXT_NOTE), fontSize = noteSp(), modifier = Modifier.padding(12.dp))
        else AndroidView(
            factory = { context ->
                WebView(context).apply {
                    settings.javaScriptEnabled = false
                    settings.allowFileAccess = true
                    settings.allowContentAccess = false
                    settings.blockNetworkLoads = true
                    setBackgroundColor(ground)
                    // A link leads nowhere here: the page is looked at, not read through.
                    webViewClient = object : WebViewClient() { override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = true }
                }
            },
            update = { view -> if (url != null && view.tag != url) { view.tag = url; view.setBackgroundColor(ground); view.loadUrl(url) } },
            modifier = Modifier.fillMaxSize().padding(1.dp),
        )
    }
}

/** What was changed, a line for each kind of change that happened, and the two checks last. */
@Composable
private fun ReportRows(r: ChangeReport) {
    @Composable fun row(label: Int, value: String, warn: Boolean = false) {
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
            Text(stringResource(label), color = SkUi.color(if (warn) SkRole.TEXT_UNSET else SkRole.LIST_PRIMARY), fontSize = labelSp(), modifier = Modifier.weight(1f))
            Spacer(Modifier.width(12.dp))
            Text(value, color = SkUi.color(if (warn) SkRole.TEXT_UNSET else SkRole.LIST_PRIMARY), fontSize = labelSp(), fontWeight = FontWeight.Bold)
        }
        SkDivider()
    }
    @Composable fun count(label: Int, n: Int) { if (n > 0) row(label, "%,d".format(n)) }
    val arrow = " → "
    row(R.string.report_files, "%,d".format(r.filesBefore) + arrow + "%,d".format(r.filesAfter))
    row(R.string.report_largest, humanSize(r.largestBefore.toLong()) + arrow + humanSize(r.largestAfter.toLong()))
    if (r.oversize > 0) row(R.string.report_oversize, "%,d".format(r.oversize), warn = true)
    count(R.string.report_fonts, r.fonts)
    count(R.string.report_font_files, r.fontFiles)
    count(R.string.report_sizes, r.sizes)
    count(R.string.report_colours_removed, r.coloursRemoved)
    count(R.string.report_colours_adjusted, r.coloursAdjusted)
    count(R.string.report_backgrounds, r.backgrounds)
    count(R.string.report_frames, r.frames)
    count(R.string.report_line_heights, r.lineHeights)
    count(R.string.report_justified, r.justified)
    count(R.string.report_important, r.important)
    count(R.string.report_layout, r.layout)
    count(R.string.report_spacing, r.spacing)
    count(R.string.report_inline, r.inlineStyles)
    count(R.string.report_old_markup, r.oldMarkup)
    count(R.string.report_paragraphs, r.paragraphs)
    count(R.string.report_empty_tags, r.emptyTags)
    count(R.string.report_notes, r.notes)
    row(R.string.report_toc, "%,d".format(r.tocEntries))
    count(R.string.report_toc_nested, r.tocNested)
    count(R.string.report_data_images, r.dataImages)
    count(R.string.report_flattened, r.flattened)
    row(R.string.report_cover, stringResource(when (r.cover) { 2 -> R.string.report_cover_new; 1 -> R.string.report_cover_own; else -> R.string.report_cover_none }))
    row(R.string.report_size, humanSize(r.bytesBefore) + arrow + humanSize(r.bytesAfter))
    if (r.textKept) row(R.string.report_text, stringResource(R.string.report_text_kept, "%,d".format(r.textAfter)))
    else row(R.string.report_text, "%,d".format(r.textBefore) + arrow + "%,d".format(r.textAfter), warn = true)
    row(R.string.report_links, "%,d".format(r.brokenBefore) + arrow + "%,d".format(r.brokenAfter), warn = r.brokenAfter > r.brokenBefore)
}

/** The one line the list of made books shows for a conversion. */
@Composable
internal fun reportLine(encoded: String): String? {
    val r = ChangeReport.decode(encoded) ?: return null
    return stringResource(R.string.made_report, r.filesBefore, r.filesAfter, r.notes, r.coloursRemoved + r.coloursAdjusted + r.backgrounds, r.fonts)
}
