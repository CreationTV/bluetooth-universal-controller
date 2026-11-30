package com.buc.app.help

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.buc.app.ui.theme.BucBlue
import com.buc.app.ui.theme.BucCyan
import com.buc.app.ui.theme.BucGreen
import com.buc.app.ui.theme.BucOrange
import com.buc.app.ui.theme.BucOutline
import com.buc.app.ui.theme.BucRed
import com.buc.app.ui.theme.BucSurface
import com.buc.app.ui.theme.BucSurfaceVariant
import com.buc.app.ui.theme.BucText
import com.buc.app.ui.theme.BucTextDim
import com.buc.app.ui.theme.BucTextMuted

/** Navigation hooks for the "?" entries. Provided once by [com.buc.app.ui.navigation.BucApp]. */
interface HelpNavigator {
    fun openGuide(page: PageGuideId)
    fun openCenter()
    fun openSearch()
    fun openCourse(courseId: String)
}

val LocalHelpNavigator = compositionLocalOf<HelpNavigator?> { null }

/** The circular "?" entry that lives in the top bar (additional spec §3.1). */
@Composable
fun HelpButton(
    modifier: Modifier = Modifier,
    label: String = "?",
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .size(30.dp)
            .clip(RoundedCornerShape(50))
            .background(BucSurfaceVariant)
            .border(1.dp, BucOutline, RoundedCornerShape(50))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = BucCyan, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

/** Top-bar entry bound to a page guide id. */
@Composable
fun GuideButton(page: PageGuideId) {
    val navigator = LocalHelpNavigator.current ?: return
    HelpButton(onClick = { navigator.openGuide(page) })
}

/** Renders one content block; shared by guides, courses and search results. */
@Composable
fun HelpBlockView(block: HelpBlock) {
    val title = block.title
    when (block.kind) {
        HelpBlockKind.PARAGRAPH -> block.lines.forEach {
            Text(it, color = BucText, fontSize = 13.sp, lineHeight = 19.sp)
            Spacer(Modifier.height(6.dp))
        }

        HelpBlockKind.BULLETS -> {
            title?.let { BlockHeading(it) }
            block.lines.forEach { line ->
                Row(Modifier.padding(vertical = 2.dp)) {
                    Text("•", color = BucCyan, fontSize = 13.sp, modifier = Modifier.width(12.dp))
                    Text(line, color = BucText, fontSize = 13.sp, lineHeight = 19.sp)
                }
            }
        }

        HelpBlockKind.STEPS -> {
            title?.let { BlockHeading(it) }
            block.lines.forEachIndexed { index, line ->
                Row(Modifier.padding(vertical = 3.dp)) {
                    Text(
                        "${index + 1}.",
                        color = BucCyan,
                        fontSize = 12.sp,
                        modifier = Modifier.width(20.dp),
                    )
                    Text(line, color = BucText, fontSize = 13.sp, lineHeight = 19.sp)
                }
            }
        }

        HelpBlockKind.CODE -> {
            title?.let { BlockHeading(it) }
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(BucSurfaceVariant)
                    .border(1.dp, BucOutline, RoundedCornerShape(8.dp))
                    .padding(10.dp),
            ) {
                block.lines.forEach {
                    Text(
                        it,
                        color = BucText,
                        fontSize = 11.5.sp,
                        fontFamily = FontFamily.Monospace,
                        lineHeight = 17.sp,
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        HelpBlockKind.GLOSSARY -> {
            title?.let { BlockHeading(it) }
            block.pairs.forEach { (term, meaning) ->
                Column(Modifier.padding(vertical = 3.dp)) {
                    Text(term, color = BucCyan, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                    Text(meaning, color = BucTextMuted, fontSize = 12.5.sp, lineHeight = 18.sp)
                }
            }
        }

        HelpBlockKind.WARNING -> Callout(
            symbol = "!",
            color = BucOrange,
            lines = block.lines,
        )

        HelpBlockKind.TIP -> Callout(
            symbol = "✓",
            color = BucGreen,
            lines = block.lines,
        )

        HelpBlockKind.NOTE -> Callout(
            symbol = "i",
            color = BucBlue,
            lines = block.lines,
        )
    }
}

@Composable
private fun BlockHeading(text: String) {
    Text(
        text,
        color = BucText,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 2.dp, bottom = 4.dp),
    )
}

@Composable
private fun Callout(symbol: String, color: Color, lines: List<String>) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(color.copy(alpha = 0.10f))
            .border(1.dp, color.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
            .padding(10.dp),
        horizontalArrangement = Arrangement.Start,
    ) {
        Text(symbol, color = color, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(18.dp))
        Column {
            lines.forEach {
                Text(it, color = BucText, fontSize = 12.5.sp, lineHeight = 18.sp)
            }
        }
    }
    Spacer(Modifier.height(6.dp))
}

/** Small "本页指南" style link used inside cards (protocol / safety shortcuts). */
@Composable
fun HelpLink(text: String, onClick: () -> Unit) {
    Text(
        text = text,
        color = BucCyan,
        fontSize = 12.sp,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 3.dp),
    )
}

/** Rounded chip row used for a level switch. */
@Composable
fun HelpLevelChips(current: HelpLevel, onSelect: (HelpLevel) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        HelpLevel.entries.forEach { level ->
            val selected = level == current
            Text(
                text = level.label,
                color = if (selected) BucText else BucTextMuted,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (selected) BucCyan.copy(alpha = 0.18f) else BucSurface)
                    .border(1.dp, if (selected) BucCyan else BucOutline, RoundedCornerShape(50))
                    .clickable { onSelect(level) }
                    .padding(horizontal = 12.dp, vertical = 5.dp),
            )
        }
    }
}

/** Caption shown under a course / guide title. */
@Composable
fun HelpMeta(text: String) {
    Text(text, color = BucTextDim, fontSize = 11.5.sp)
}
