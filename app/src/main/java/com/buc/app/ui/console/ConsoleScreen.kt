package com.buc.app.ui.console

import com.buc.app.help.PageGuideId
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.buc.app.ui.common.BucScreen
import com.buc.app.ui.common.ConnectionBadge
import com.buc.app.ui.common.EmptyHint
import com.buc.app.ui.theme.BucCyan
import com.buc.app.ui.theme.BucGreen
import com.buc.app.ui.theme.BucOrange
import com.buc.app.ui.theme.BucOutline
import com.buc.app.ui.theme.BucRed
import com.buc.app.ui.theme.BucSurface
import com.buc.app.ui.theme.BucText
import com.buc.app.ui.theme.BucTextMuted
import com.buc.bluetooth.comm.LogDirection
import com.buc.bluetooth.comm.LogEntry
import com.buc.protocol.model.ConnectionState
import com.buc.protocol.profile.ProtocolMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Serial console (spec §8): ASCII / HEX sending plus TX/RX traffic. */
@Composable
fun ConsoleScreen(
    viewModel: ConsoleViewModel,
    onManageCommands: () -> Unit = {},
) {
    val connectionState by viewModel.connectionState.collectAsState()
    val activeProfile by viewModel.activeProfile.collectAsState()
    val logs by viewModel.logEntries.collectAsState()
    val input by viewModel.input.collectAsState()
    val mode by viewModel.mode.collectAsState()
    val appendLineEnding by viewModel.appendLineEnding.collectAsState()
    val sending by viewModel.sending.collectAsState()
    val toast by viewModel.toast.collectAsState()
    val commands by viewModel.commands.collectAsState()
    val categories by viewModel.categories.collectAsState()
    val commandCategory by viewModel.commandCategory.collectAsState()
    val autoSendId by viewModel.autoSendId.collectAsState()
    val focusManager = LocalFocusManager.current

    LaunchedEffect(toast) {
        if (toast != null) {
            kotlinx.coroutines.delay(2_500)
            viewModel.consumeToast()
        }
    }

    BucScreen(
        guide = PageGuideId.CONSOLE,
        title = "串口控制台",
        subtitle = "${activeProfile.name} · 协议 ${activeProfile.protocol.mode}",
        actions = {
            TextButton(onClick = onManageCommands) { Text("指令库", color = BucTextMuted) }
            TextButton(onClick = { viewModel.clearLog() }) { Text("清空", color = BucTextMuted) }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ConnectionBadge(connectionState)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(
                        selected = mode == ConsoleMode.ASCII,
                        onClick = { viewModel.setMode(ConsoleMode.ASCII) },
                        label = { Text("ASCII", fontSize = 12.sp) },
                    )
                    Spacer(Modifier.width(8.dp))
                    FilterChip(
                        selected = mode == ConsoleMode.HEX,
                        onClick = { viewModel.setMode(ConsoleMode.HEX) },
                        label = { Text("HEX", fontSize = 12.sp) },
                    )
                    Spacer(Modifier.width(12.dp))
                    Text("行尾", color = BucTextMuted, fontSize = 11.sp)
                    Switch(
                        checked = appendLineEnding,
                        onCheckedChange = { viewModel.toggleLineEnding(it) },
                        enabled = mode == ConsoleMode.ASCII,
                    )
                }
            }

            if (mode == ConsoleMode.HEX) {
                Text(
                    "HEX 模式示例：AA 55 01 00 00 10 0A 00 …（分隔符可用空格、逗号或冒号）",
                    color = BucTextMuted,
                    fontSize = 10.sp,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            } else if (activeProfile.protocol.mode != ProtocolMode.ASCII) {
                Text(
                    "当前 Profile 的协议模式不是 ASCII：控制台发送的是原始文本字节，仅用于文本设备调试，不加协议帧。",
                    color = BucOrange,
                    fontSize = 10.sp,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("常用指令", color = BucText, fontSize = 13.sp)
                if (autoSendId != null) {
                    TextButton(onClick = { viewModel.stopAutoSend() }) {
                        Text("停止自动发送", color = BucRed, fontSize = 11.sp)
                    }
                } else {
                    Text("${commands.size} 条", color = BucTextMuted, fontSize = 11.sp)
                }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = commandCategory == null,
                        onClick = { viewModel.setCommandCategory(null) },
                        label = { Text("全部", fontSize = 11.sp) },
                    )
                }
                items(categories) { category ->
                    FilterChip(
                        selected = commandCategory == category,
                        onClick = { viewModel.setCommandCategory(category) },
                        label = { Text(category, fontSize = 11.sp) },
                    )
                }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                items(
                    commands.filter { commandCategory == null || it.category == commandCategory },
                    key = { it.id },
                ) { command ->
                    val auto = autoSendId == command.id
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FilterChip(
                            selected = auto,
                            onClick = {
                                if (auto) viewModel.stopAutoSend() else viewModel.sendCommand(command)
                            },
                            label = { Text(command.name, fontSize = 11.sp) },
                            enabled = connectionState == ConnectionState.CONNECTED,
                        )
                        TextButton(onClick = { viewModel.toggleAutoSend(command) }) {
                            Text(
                                if (auto) "停" else "∞",
                                color = if (auto) BucRed else BucTextMuted,
                                fontSize = 12.sp,
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = viewModel::setInput,
                    modifier = Modifier.weight(1f),
                    label = { Text(if (mode == ConsoleMode.HEX) "HEX 字节" else "文本命令") },
                    singleLine = false,
                    maxLines = 3,
                    textStyle = androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp),
                )
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        focusManager.clearFocus()
                        viewModel.send()
                    },
                    enabled = !sending && connectionState == ConnectionState.CONNECTED,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = BucCyan),
                    modifier = Modifier.height(56.dp),
                ) {
                    Text("发送", color = androidx.compose.ui.graphics.Color(0xFF0A0E12))
                }
            }

            if (toast != null) {
                Text(toast ?: "", color = BucOrange, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
            }

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("通信记录", color = BucText, fontSize = 13.sp)
                Text("${logs.size} 条", color = BucTextMuted, fontSize = 11.sp)
            }
            Spacer(Modifier.height(4.dp))

            if (logs.isEmpty()) {
                EmptyHint("还没有通信记录。连接设备后发送命令，TX 会出现在这里。")
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(BucSurface),
                    contentPadding = PaddingValues(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(logs.asReversed(), key = { "${it.timestampMs}-${it.direction}-${it.bytes.size}-${it.message.hashCode()}" }) { entry ->
                        LogLine(entry, viewModel)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun LogLine(entry: LogEntry, viewModel: ConsoleViewModel) {
    val color = when (entry.direction) {
        LogDirection.TX -> BucCyan
        LogDirection.RX -> BucGreen
        LogDirection.ERROR -> BucRed
        else -> BucTextMuted
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        Row {
            Text(
                timeFormat.format(Date(entry.timestampMs)),
                color = BucOutline,
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                when (entry.direction) {
                    LogDirection.TX -> "TX"
                    LogDirection.RX -> "RX"
                    LogDirection.ERROR -> "ERR"
                    else -> "INFO"
                },
                color = color,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
            )
        }
        Text(
            viewModel.format(entry),
            color = BucText,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
        )
    }
}

private val timeFormat = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
