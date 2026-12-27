package shiroikuma.sehon.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import shiroikuma.sehon.R
import shiroikuma.sehon.sk.SkRole
import shiroikuma.sehon.sk.SkSize
import shiroikuma.sehon.sk.SkUi
import shiroikuma.sehon.sk.skIconFrame
import shiroikuma.sehon.sk.skIconSize

/** The title bar of a screen that is left by Back: the arrow in its round frame, then the title. */
@Composable
internal fun TitleBar(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().background(SkUi.color(SkRole.BAR_TOP_GROUND)).padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.sk_back), tint = SkUi.color(SkRole.ICON_BUTTON),
            modifier = Modifier.skIconFrame().clip(CircleShape).clickable(onClick = onBack).padding(10.dp).size(24.dp))
        Spacer(Modifier.width(6.dp))
        Text(title, color = SkUi.color(SkRole.BAR_TOP_TITLE), fontSize = (SkUi.size(SkSize.HEADING_SIZE) + 2).sp, fontWeight = FontWeight(SkUi.size(SkSize.HEADING_WEIGHT)), maxLines = 1)
    }
}

/**
 * The search field of a list that is narrowed: always in sight, a magnifier at its left, and inside
 * it at the right the ✕ that empties the text — and nothing else — and the count, the found ones
 * bold and the total dim.
 */
@Composable
internal fun ListSearchField(query: String, onChange: (String) -> Unit, found: Int, total: Int, hint: String, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(10.dp)
    val size = SkUi.size(SkSize.LABEL_SIZE).sp
    Row(
        modifier.fillMaxWidth().border(SkUi.dp(SkSize.PILL_REGULAR), SkUi.color(SkRole.FIELD_FRAME), shape).padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Search, null, tint = SkUi.color(SkRole.ICON_VIEW), modifier = Modifier.size(skIconSize(size)))
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) Text(hint, color = SkUi.color(SkRole.TEXT_NOTE), fontSize = size, maxLines = 1)
            BasicTextField(query, onChange, Modifier.fillMaxWidth(), singleLine = true,
                textStyle = TextStyle(color = SkUi.color(SkRole.FIELD_TEXT), fontSize = size), cursorBrush = SolidColor(SkUi.color(SkRole.FIELD_CURSOR)))
        }
        if (query.isNotEmpty()) {
            Icon(Icons.Rounded.Close, stringResource(R.string.sk_ui_search_clear), tint = SkUi.color(SkRole.ICON_BUTTON),
                modifier = Modifier.padding(start = 6.dp).clip(CircleShape).clickable { onChange("") }.padding(4.dp).size(skIconSize(size)))
        }
        Spacer(Modifier.width(8.dp))
        Text(found.toString(), color = SkUi.color(SkRole.FILTER_COUNT), fontSize = SkUi.size(SkSize.NOTE_SIZE).sp, fontWeight = FontWeight.Bold)
        Text(" / $total", color = SkUi.color(SkRole.TEXT_NOTE), fontSize = SkUi.size(SkSize.NOTE_SIZE).sp)
    }
}

/** How large a file is, as a person reads it; "?" where the size is not known. */
internal fun humanSize(bytes: Long): String = if (bytes < 0) "?" else shiroikuma.sehon.sk.SkBackup.humanSize(bytes)
