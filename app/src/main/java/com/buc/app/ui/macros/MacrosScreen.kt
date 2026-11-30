package com.buc.app.ui.macros

import com.buc.app.help.PageGuideId
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.buc.app.ui.common.BucCard
import com.buc.app.ui.common.BucScreen
import com.buc.app.ui.common.EmptyHint
import com.buc.app.ui.common.SectionTitle
import com.buc.app.ui.common.Tag
import com.buc.app.ui.theme.BucCyan
import com.buc.app.ui.theme.BucGreen
import com.buc.app.ui.theme.BucOrange
import com.buc.app.ui.theme.BucRed
import com.buc.app.ui.theme.BucText
import com.buc.app.ui.theme.BucTextDim
import com.buc.app.ui.theme.BucTextMuted
import com.buc.protocol.console.ConsoleCommand
import com.buc.protocol.macro.Macro
import com.buc.protocol.macro.MacroStep
import com.buc.protocol.macro.MacroStepType

/** Macro library: run / edit / delete instruction macros (spec M3-1). */
@Composable
fun MacrosScreen(viewModel: MacrosViewModel) {
    val macros by viewModel.macros.collectAsState()
    val commands by viewModel.commands.collectAsState()
    val draft by viewModel.draft.collectAsState()
    val runState by viewModel.runState.collectAsState()
    val runLog by viewModel.runLog.collectAsState()
    val toast by viewModel.toast.collectAsState()

    BucScreen(
        guide = PageGuideId.MACROS,
        title = "指令宏",
        subtitle = "多个指令 / 延时 / 控制帧按顺序执行",
        actions = {
            TextButton(onClick = viewModel::newMacro) { Text("新建", color = BucCyan) }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .padding(padding)
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                BucCard {
                    SectionTitle("运行状态", runState?.name ?: "空闲")
                    Text(
                        text = when {
                            runState == null -> "选择下面的宏并点「运行」。"
                            runState!!.done && runState!!.cancelled -> "已停止（已发送 ${runState!!.sent}）"
                            runState!!.done -> "完成：发送 ${runState!!.sent}，失败 ${runState!!.failed}"
                            else -> "运行中…"
                        },
                        color = BucTextMuted,
                        fontSize = 12.sp,
                    )
                    if (runState != null && !runState!!.done) {
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = viewModel::stop,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = BucRed),
                        ) { Text("停止") }
                    }
                    runState?.errors?.takeIf { it.isNotEmpty() }?.let { errors ->
                        Spacer(Modifier.height(6.dp))
                        Text(errors.joinToString("\n"), color = BucOrange, fontSize = 11.sp)
                    }
                    if (runLog.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text("步骤日志", color = BucText, fontSize = 12.sp)
                        runLog.takeLast(6).forEach { line ->
                            Text(line, color = BucTextMuted, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            }

            if (toast != null) {
                item { Text(toast ?: "", color = BucOrange, fontSize = 12.sp) }
            }

            itemsIndexed(macros, key = { _, m -> m.id }) { _, macro ->
                BucCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(macro.name, color = BucText, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${macro.steps.size} 步 · ${macro.category} · 循环 ${macro.loopCount}",
                                color = BucTextMuted,
                                fontSize = 11.sp,
                            )
                        }
                        Tag(if (macro.loopCount > 1) "循环" else "单次", BucCyan)
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { viewModel.run(macro) },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = BucGreen),
                        ) { Text("运行", color = Color(0xFF0A0E12)) }
                        OutlinedButton(onClick = { viewModel.edit(macro) }, shape = RoundedCornerShape(10.dp)) {
                            Text("编辑")
                        }
                        OutlinedButton(onClick = { viewModel.delete(macro) }, shape = RoundedCornerShape(10.dp)) {
                            Text("删除", color = BucRed)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        macro.steps.joinToString(" → ") { it.type.label },
                        color = BucTextDim,
                        fontSize = 11.sp,
                    )
                }
            }

            if (macros.isEmpty()) {
                item { EmptyHint("还没有宏，点右上角「新建」。") }
            }
        }
    }

    val editing = draft
    if (editing != null) {
        MacroEditorDialog(
            macro = editing,
            commands = commands,
            onUpdate = viewModel::updateDraft,
            onAddStep = viewModel::addStep,
            onUpdateStep = viewModel::updateStep,
            onDeleteStep = viewModel::deleteStep,
            onMoveStep = viewModel::moveStep,
            onDismiss = viewModel::dismissDraft,
            onSave = viewModel::saveDraft,
        )
    }
}

@Composable
private fun MacroEditorDialog(
    macro: Macro,
    commands: List<ConsoleCommand>,
    onUpdate: ((Macro) -> Macro) -> Unit,
    onAddStep: (MacroStepType) -> Unit,
    onUpdateStep: (Int, (MacroStep) -> MacroStep) -> Unit,
    onDeleteStep: (Int) -> Unit,
    onMoveStep: (Int, Int) -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
) {
    var commandPickerIndex by remember { mutableStateOf<Int?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onSave) { Text("保存") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
        title = { Text("编辑宏") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = macro.name,
                    onValueChange = { value -> onUpdate { it.copy(name = value) } },
                    label = { Text("名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = macro.category,
                    onValueChange = { value -> onUpdate { it.copy(category = value) } },
                    label = { Text("分类") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = macro.loopCount.toString(),
                        onValueChange = { value ->
                            onUpdate { it.copy(loopCount = value.toIntOrNull() ?: it.loopCount) }
                        },
                        label = { Text("循环次数") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = macro.loopDelayMs.toString(),
                        onValueChange = { value ->
                            onUpdate { it.copy(loopDelayMs = value.toIntOrNull() ?: it.loopDelayMs) }
                        },
                        label = { Text("轮间延时 ms") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(10.dp))
                SectionTitle("步骤", "${macro.steps.size} / 64")
                macro.steps.forEachIndexed { index, step ->
                    BucCard(modifier = Modifier.padding(bottom = 8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("${index + 1}. ${step.type.label}", color = BucText, fontSize = 13.sp)
                            Row {
                                TextButton(onClick = { onMoveStep(index, -1) }) { Text("↑") }
                                TextButton(onClick = { onMoveStep(index, 1) }) { Text("↓") }
                                TextButton(onClick = { onDeleteStep(index) }) { Text("✕", color = BucRed) }
                            }
                        }
                        OutlinedTextField(
                            value = step.delayBeforeMs.toString(),
                            onValueChange = { value ->
                                onUpdateStep(index) { it.copy(delayBeforeMs = value.toIntOrNull() ?: it.delayBeforeMs) }
                            },
                            label = { Text("之前延时 ms") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        when (step.type) {
                            MacroStepType.SEND_COMMAND -> {
                                Spacer(Modifier.height(6.dp))
                                val selectedCommand = commands.firstOrNull { it.id == step.commandId }
                                OutlinedButton(
                                    onClick = { commandPickerIndex = index },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(selectedCommand?.let { "指令：${it.name}" } ?: "选择指令")
                                }
                            }

                            MacroStepType.RAW_BYTES -> {
                                Spacer(Modifier.height(6.dp))
                                OutlinedTextField(
                                    value = step.rawHex,
                                    onValueChange = { value -> onUpdateStep(index) { it.copy(rawHex = value) } },
                                    label = { Text("HEX 字节") },
                                    textStyle = androidx.compose.ui.text.TextStyle(
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 12.sp,
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }

                            MacroStepType.CONTROL_FRAME -> {
                                Spacer(Modifier.height(6.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    AxisField("LX", step.leftX) { v -> onUpdateStep(index) { it.copy(leftX = v) } }
                                    AxisField("LY", step.leftY) { v -> onUpdateStep(index) { it.copy(leftY = v) } }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    AxisField("RX", step.rightX) { v -> onUpdateStep(index) { it.copy(rightX = v) } }
                                    AxisField("RY", step.rightY) { v -> onUpdateStep(index) { it.copy(rightY = v) } }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedTextField(
                                        value = step.buttons.toString(),
                                        onValueChange = { value ->
                                            onUpdateStep(index) { it.copy(buttons = value.toIntOrNull() ?: it.buttons) }
                                        },
                                        label = { Text("按钮位图") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }

                            MacroStepType.DELAY -> Unit
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MacroStepType.entries.forEach { type ->
                        FilterChip(
                            selected = false,
                            onClick = { onAddStep(type) },
                            label = { Text("+ ${type.label}", fontSize = 11.sp) },
                        )
                    }
                }
            }
        },
    )

    val picker = commandPickerIndex
    if (picker != null) {
        AlertDialog(
            onDismissRequest = { commandPickerIndex = null },
            confirmButton = {
                TextButton(onClick = { commandPickerIndex = null }) { Text("关闭") }
            },
            title = { Text("选择指令") },
            text = {
                LazyColumn {
                    itemsIndexed(commands, key = { _, c -> c.id }) { _, command ->
                        TextButton(
                            onClick = {
                                onUpdateStep(picker) { it.copy(commandId = command.id) }
                                commandPickerIndex = null
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("${command.name}  ·  ${command.content.take(24)}", fontSize = 12.sp)
                        }
                    }
                }
            },
        )
    }
}

@Composable
private fun RowScope.AxisField(label: String, value: Int, onChange: (Int) -> Unit) {
    OutlinedTextField(
        value = value.toString(),
        onValueChange = { text -> onChange(text.toIntOrNull()?.coerceIn(-1000, 1000) ?: value) },
        label = { Text(label, fontSize = 10.sp) },
        singleLine = true,
        modifier = Modifier.weight(1f),
    )
}
