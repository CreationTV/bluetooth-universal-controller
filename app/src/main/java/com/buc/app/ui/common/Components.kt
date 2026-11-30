package com.buc.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.buc.app.ui.theme.BucBlue
import com.buc.app.ui.theme.BucGreen
import com.buc.app.ui.theme.BucOrange
import com.buc.app.ui.theme.BucOutline
import com.buc.app.ui.theme.BucRed
import com.buc.app.ui.theme.BucSurface
import com.buc.app.ui.theme.BucSurfaceVariant
import com.buc.app.ui.theme.BucText
import com.buc.app.ui.theme.BucTextMuted
import com.buc.app.help.GuideButton
import com.buc.app.help.PageGuideId
import com.buc.protocol.model.ConnectionState

/** Shared scaffolding so every screen has the same header and background. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BucScreen(
    title: String,
    subtitle: String? = null,
    guide: PageGuideId? = null,
    actions: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(title, color = BucText, fontWeight = FontWeight.SemiBold)
                        if (subtitle != null) {
                            Text(subtitle, color = BucTextMuted, fontSize = 12.sp)
                        }
                    }
                },
                actions = {
                    actions()
                    if (guide != null) {
                        GuideButton(guide)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        bottomBar = bottomBar,
        content = content,
    )
}

/** A rounded card used by every settings / status block. */
@Composable
fun BucCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(BucSurface)
            .border(1.dp, BucOutline, RoundedCornerShape(14.dp))
            .padding(14.dp),
        content = content,
    )
}

/** Section heading with an optional trailing badge. */
@Composable
fun SectionTitle(text: String, badge: String? = null) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, color = BucText, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        if (badge != null) {
            Text(badge, color = BucTextMuted, fontSize = 12.sp)
        }
    }
    Spacer(Modifier.height(8.dp))
}

/** Coloured dot + label describing the unified connection state. */
@Composable
fun ConnectionBadge(state: ConnectionState, transport: String? = null) {
    val (color, label) = when (state) {
        ConnectionState.CONNECTED -> BucGreen to "已连接"
        ConnectionState.CONNECTING -> BucOrange to "连接中"
        ConnectionState.SCANNING -> BucBlue to "扫描中"
        ConnectionState.DISCONNECTING -> BucOrange to "断开中"
        ConnectionState.ERROR -> BucRed to "错误"
        ConnectionState.DISCONNECTED -> BucTextMuted to "未连接"
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(9.dp)
                .clip(RoundedCornerShape(50))
                .background(color),
        )
        Spacer(Modifier.width(7.dp))
        Text(label, color = color, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        if (transport != null) {
            Spacer(Modifier.width(8.dp))
            Text(transport, color = BucTextMuted, fontSize = 12.sp)
        }
    }
}

/** Key/value line used by the monitor and settings screens. */
@Composable
fun KeyValueRow(key: String, value: String, valueColor: Color = BucText) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(key, color = BucTextMuted, fontSize = 13.sp)
        Text(value, color = valueColor, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

/** Placeholder shown when a list has no entries yet. */
@Composable
fun EmptyHint(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = BucTextMuted, fontSize = 13.sp)
    }
}

/** Small tag chip, e.g. "SPP", "BLE", "已配对". */
@Composable
fun Tag(text: String, color: Color = BucTextMuted) {
    Text(
        text = text,
        color = color,
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(BucSurfaceVariant)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/** Full screen background used by previews and error states. */
@Composable
fun FullScreenBox(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center,
    ) { content() }
}
