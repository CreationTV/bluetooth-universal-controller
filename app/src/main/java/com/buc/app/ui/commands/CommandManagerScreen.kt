package com.buc.app.ui.commands

import com.buc.app.help.PageGuideId
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.buc.app.ui.common.BucCard
import com.buc.app.ui.common.BucScreen
import com.buc.app.ui.common.EmptyHint
import com.buc.app.ui.common.FileIo
import com.buc.app.ui.common.SectionTitle
import com.buc.app.ui.common.Tag
import com.buc.app.ui.common.exportFileName
import com.buc.app.ui.theme.BucMonoSmallStyle
import com.buc.app.ui.theme.BucText
import com.buc.app.ui.theme.BucTextDim
import com.buc.app.ui.theme.BucTextMuted
import com.buc.protocol.console.ConsoleCommand
import com.buc.protocol.console.ConsoleCommandFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Console command library management (spec §8.2). */
@Composable
fun CommandManagerScreen(
    viewModel: CommandManagerViewModel,
    onBack: () -> Unit,
) {
    val commands by viewModel.commands.collectAsState()
    val draft by viewModel.draft.collectAsState()
    val toast by viewModel.toast.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var categoryFilter by remember { mutableStateOf<String?>(null) }
    var favoritesOnly by remember { mutableStateOf(false) }
    var pendingExport by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(toast) {
        val message = toast ?: return@LaunchedEffect
        snackbar.showSnackbar(message)
        viewModel.consumeToast()
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        val text = pendingExport
        pendingExport = null
        if (uri != null && text != null) {
            val ok = FileIo.writeText(context, uri, text)
            scope.launch {
                snackbar.showSnackbar(if (ok) "指令已导出" else "写入失败，请换个位置重试")
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val text = withContext(Dispatchers.IO) { FileIo.readText(context, uri) }
            if (text == null) snackbar.showSnackbar("读取失败") else viewModel.importText(text)
        }
    }

    val categories = commands.map { it.category }.distinct().sorted()
    val visible = commands.filter { command ->
        (categoryFilter == null || command.category == categoryFilter) && (!favoritesOnly || command.favorite)
    }

    BucScreen(
        guide = PageGuideId.COMMANDS,
        title = "常用指令",
        subtitle = "共 ${commands.size} 条 · 支持分类 / 收藏 / 导入导出",
        actions = {
            TextButton(onClick = {
                scope.launch {
                    pendingExport = viewModel.exportText()
                    exportLauncher.launch(exportFileName("buc-commands"))
                }
            }) { Text("导出", color = BucTextMuted) }
            TextButton(onClick = { importLauncher.launch(arrayOf("application/json", "text/plain")) }) {
                Text("导入", color = BucTextMuted)
            }
        },
        bottomBar = {
            Button(
                onClick = { viewModel.newCommand() },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            ) { Text("新建指令") }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(horizontal = 16.dp),
        ) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = categoryFilter == null && !favoritesOnly,
                        onClick = {
                            categoryFilter = null
                            favoritesOnly = false
                        },
                        label = { Text("全部") },
                    )
                }
                item {
                    FilterChip(
                        selected = favoritesOnly,
                        onClick = { favoritesOnly = !favoritesOnly },
                        label = { Text("★ 收藏") },
                    )
                }
                items(categories) { category ->
                    FilterChip(
                        selected = categoryFilter == category,
                        onClick = { categoryFilter = if (categoryFilter == category) null else category },
                        label = { Text(category) },
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            if (visible.isEmpty()) {
                EmptyHint("还没有指令，点下方「新建指令」")
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(visible, key = { it.id }) { command ->
                        CommandRow(
                            command = command,
                            onSend = { viewModel.send(command) },
                            onEdit = { viewModel.edit(command) },
                            onFavorite = { viewModel.toggleFavorite(command) },
                            onDelete = { viewModel.delete(command) },
                        )
                    }
                    item { Spacer(Modifier.height(8.dp)) }
                }
            }
        }
    }

    val editing = draft
    if (editing != null) {
        CommandEditDialog(
            command = editing,
            onChange = viewModel::updateDraft,
            onDismiss = viewModel::dismissDraft,
            onSave = viewModel::saveDraft,
        )
    }
}

@Composable
private fun CommandRow(
    command: ConsoleCommand,
    onSend: () -> Unit,
    onEdit: () -> Unit,
    onFavorite: () -> Unit,
    onDelete: () -> Unit,
) {
    BucCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(command.name, color = BucText, fontWeight = FontWeight.Medium)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Tag(command.format.name, if (command.format == ConsoleCommandFormat.HEX) BucText else BucTextMuted)
                Tag(command.category)
            }
        }
        if (command.content.isNotBlank()) {
            Text(
                command.content,
                style = BucMonoSmallStyle,
                color = BucTextMuted,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        if (command.note.isNotBlank()) {
            Text(command.note, color = BucTextDim, fontSize = 11.sp, modifier = Modifier.padding(top = 2.dp))
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
            horizontalArrangement = Arrangement.End,
        ) {
            TextButton(onClick = onFavorite) {
                Text(if (command.favorite) "★" else "☆", color = BucTextMuted)
            }
            TextButton(onClick = onSend) { Text("发送") }
            TextButton(onClick = onEdit) { Text("编辑") }
            TextButton(onClick = onDelete) { Text("删除", color = BucTextDim) }
        }
    }
}

@Composable
private fun CommandEditDialog(
    command: ConsoleCommand,
    onChange: ((ConsoleCommand) -> ConsoleCommand) -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("编辑指令", color = BucText) },
        text = {
            Column {
                OutlinedTextField(
                    value = command.name,
                    onValueChange = { value -> onChange { it.copy(name = value) } },
                    label = { Text("名称") },
                    singleLine = true,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = command.content,
                    onValueChange = { value -> onChange { it.copy(content = value) } },
                    label = { Text(if (command.format == ConsoleCommandFormat.HEX) "内容（HEX）" else "内容（ASCII）") },
                    minLines = 2,
                    maxLines = 4,
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = command.format == ConsoleCommandFormat.ASCII,
                        onClick = { onChange { it.copy(format = ConsoleCommandFormat.ASCII) } },
                        label = { Text("ASCII") },
                    )
                    FilterChip(
                        selected = command.format == ConsoleCommandFormat.HEX,
                        onClick = { onChange { it.copy(format = ConsoleCommandFormat.HEX) } },
                        label = { Text("HEX") },
                    )
                }
                OutlinedTextField(
                    value = command.category,
                    onValueChange = { value -> onChange { it.copy(category = value) } },
                    label = { Text("分类") },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = command.intervalMs.toString(),
                    onValueChange = { value ->
                        value.toIntOrNull()?.let { interval -> onChange { it.copy(intervalMs = interval) } }
                    },
                    label = { Text("自动发送间隔（ms，0=不自动）") },
                    singleLine = true,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(
                        checked = command.appendLineEnding,
                        onCheckedChange = { value -> onChange { it.copy(appendLineEnding = value) } },
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("追加行尾", color = BucTextMuted, fontSize = 13.sp)
                }
                OutlinedTextField(
                    value = command.note,
                    onValueChange = { value -> onChange { it.copy(note = value) } },
                    label = { Text("备注") },
                    singleLine = true,
                )
            }
        },
        confirmButton = { TextButton(onClick = onSave) { Text("保存") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消", color = BucTextMuted) } },
    )
}
