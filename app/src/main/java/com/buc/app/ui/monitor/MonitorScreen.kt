package com.buc.app.ui.monitor

import com.buc.app.help.PageGuideId
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.buc.app.ui.common.BucCard
import com.buc.app.ui.common.BucScreen
import com.buc.app.ui.common.ConnectionBadge
import com.buc.app.ui.common.EmptyHint
import com.buc.app.ui.common.FileIo
import com.buc.app.ui.common.KeyValueRow
import com.buc.app.ui.common.SectionTitle
import com.buc.app.ui.common.exportFileName
import com.buc.app.ui.theme.BucCyan
import com.buc.app.ui.theme.BucGreen
import com.buc.app.ui.theme.BucOutline
import com.buc.app.ui.theme.BucRed
import com.buc.app.ui.theme.BucSurface
import com.buc.app.ui.theme.BucText
import com.buc.app.ui.theme.BucTextMuted
import com.buc.bluetooth.comm.LogDirection
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Communication monitor (spec §14): counters, rates, log stream, history and export. */
@Composable
fun MonitorScreen(viewModel: MonitorViewModel) {
    val connectionState by viewModel.connectionState.collectAsState()
    val stats by viewModel.stats.collectAsState()
    val logs by viewModel.logEntries.collectAsState()
    val history by viewModel.history.collectAsState()
    val viewMode by viewModel.viewMode.collectAsState()
    val context = LocalContext.current
    val pendingExport = remember { mutableListOf<String>() }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        val text = pendingExport.firstOrNull()
        pendingExport.clear()
        if (uri != null && text != null) {
            FileIo.writeText(context, uri, text)
        }
    }

    BucScreen(
        guide = PageGuideId.MONITOR,
        title = "通信监视器",
        subtitle = "统一 Transport 实时统计",
        actions = {
            TextButton(onClick = {
                pendingExport.add(viewModel.buildExport())
                exportLauncher.launch(exportFileName("buc-log", "txt"))
            }) { Text("导出", color = BucTextMuted) }
            TextButton(onClick = { viewModel.clearLog() }) { Text("清空日志", color = BucTextMuted) }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                BucCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ConnectionBadge(connectionState)
                        TextButton(onClick = { viewModel.resetStats() }) {
                            Text("重置统计", color = BucTextMuted, fontSize = 12.sp)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    KeyValueRow("发送包数 / 字节", "${stats.packetsSent} / ${stats.bytesSent}")
                    KeyValueRow("接收包数 / 字节", "${stats.packetsReceived} / ${stats.bytesReceived}")
                    KeyValueRow("解码帧数", "${stats.framesDecoded}")
                    KeyValueRow(
                        "发送 / 接收频率",
                        "%.1f / %.1f 包每秒".format(stats.txRatePerSec, stats.rxRatePerSec),
                    )
                    KeyValueRow(
                        "最近发送 / 接收",
                        "${stampOf(stats.lastSendAtMs)} / ${stampOf(stats.lastReceiveAtMs)}",
                    )
                    KeyValueRow(
                        "CRC 错误 / 发送失败",
                        "${stats.crcErrors} / ${stats.sendFailures}",
                        if (stats.crcErrors > 0 || stats.sendFailures > 0) BucRed else BucText,
                    )
                    if (stats.lastError != null) {
                        Text(stats.lastError ?: "", color = BucRed, fontSize = 11.sp)
                    }
                }
            }

            item {
                val chart by viewModel.chart.collectAsState()
                BucCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SectionTitle("实时曲线", "${chart.size} 点")
                        TextButton(onClick = { viewModel.clearChart() }) {
                            Text("清空", color = BucTextMuted, fontSize = 11.sp)
                        }
                    }
                    if (chart.size < 2) {
                        EmptyHint("收到数据后显示最近 120 个采样值")
                    } else {
                        Sparkline(chart, modifier = Modifier.fillMaxWidth().height(90.dp))
                        Text(
                            "最近值 %.3f".format(chart.last()),
                            color = BucCyan,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }
            }

            item {
                val fields by viewModel.decodedFields.collectAsState()
                BucCard {
                    SectionTitle("帧解析", if (fields.isEmpty()) "未配置字段" else "${fields.size} 个字段")
                    if (fields.isEmpty()) {
                        Text("在「设置 → 协议字段」里定义偏移与类型后，这里会显示解出的数值。", color = BucTextMuted, fontSize = 11.sp)
                    } else {
                        fields.forEach { field ->
                            KeyValueRow(
                                "${field.name}  @${field.raw}",
                                "${"%.3f".format(field.value)}${field.unit}",
                            )
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("通信日志 · ${logs.size} 条", color = BucText, fontSize = 13.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MonitorViewMode.entries.forEach { option ->
                            FilterChip(
                                selected = viewMode == option,
                                onClick = { viewModel.setViewMode(option) },
                                label = { Text(option.label, fontSize = 11.sp) },
                            )
                        }
                    }
                }
            }
            if (logs.isEmpty()) {
                item { EmptyHint("暂无日志") }
            } else {
                items(logs.take(200), key = { "${it.timestampMs}-${it.direction}-${it.bytes.size}-${it.message.hashCode()}" }) { entry ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(BucSurface)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Text(
                            timeFormat.format(Date(entry.timestampMs)),
                            color = BucOutline,
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace,
                        )
                        Spacer(Modifier.width(6.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                directionLabel(entry.direction),
                                color = directionColor(entry.direction),
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                            )
                            Text(
                                viewModel.render(entry),
                                color = BucText,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                            )
                        }
                    }
                }
            }

            item {
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SectionTitle("连接历史", badge = "${history.size} 条")
                    TextButton(onClick = { viewModel.clearHistory() }) {
                        Text("清空", color = BucTextMuted, fontSize = 11.sp)
                    }
                }
            }
            if (history.isEmpty()) {
                item { EmptyHint("暂无连接记录") }
            } else {
                items(history, key = { it.id }) { record ->
                    BucCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column {
                                Text(
                                    record.deviceName ?: record.deviceId,
                                    color = BucText,
                                    fontSize = 13.sp,
                                )
                                Text(
                                    "${record.transportType} · ${timeFormat.format(Date(record.connectedAtMs))}",
                                    color = BucTextMuted,
                                    fontSize = 11.sp,
                                )
                            }
                            Text(
                                if (record.success) "成功" else "失败",
                                color = if (record.success) BucGreen else BucRed,
                                fontSize = 12.sp,
                            )
                        }
                        if (record.message != null) {
                            Text(record.message, color = BucTextMuted, fontSize = 11.sp)
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(20.dp)) }
        }
    }
}

private fun directionLabel(direction: LogDirection): String = when (direction) {
    LogDirection.TX -> "TX →"
    LogDirection.RX -> "RX ←"
    LogDirection.ERROR -> "ERROR"
    LogDirection.INFO -> "INFO"
}

private fun directionColor(direction: LogDirection) = when (direction) {
    LogDirection.TX -> BucCyan
    LogDirection.RX -> BucGreen
    LogDirection.ERROR -> BucRed
    LogDirection.INFO -> BucTextMuted
}

private val timeFormat = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

private fun stampOf(epochMs: Long): String = if (epochMs <= 0L) "—" else timeFormat.format(Date(epochMs))

/** Minimal line chart for the live data curve (M3-2). */
@Composable
private fun Sparkline(values: List<Float>, modifier: Modifier = Modifier) {
    val accent = BucCyan
    val min = values.minOrNull() ?: 0f
    val max = values.maxOrNull() ?: 0f
    val span = (max - min).takeIf { it > 1e-6f } ?: 1f
    Canvas(modifier = modifier) {
        val stepX = size.width / (values.size - 1).coerceAtLeast(1)
        val path = androidx.compose.ui.graphics.Path()
        values.forEachIndexed { index, value ->
            val ratio = ((value - min) / span).coerceIn(0f, 1f)
            val x = stepX * index
            val y = size.height - ratio * size.height
            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path = path,
            color = accent,
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.5f),
        )
    }
}
