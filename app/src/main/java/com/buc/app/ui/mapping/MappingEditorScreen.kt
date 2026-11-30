package com.buc.app.ui.mapping

import com.buc.app.help.PageGuideId
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.buc.app.ui.common.BucCard
import com.buc.app.ui.common.BucScreen
import com.buc.app.ui.common.EmptyHint
import com.buc.app.ui.common.SectionTitle
import com.buc.app.ui.common.Tag
import com.buc.app.ui.theme.BucText
import com.buc.app.ui.theme.BucTextDim
import com.buc.app.ui.theme.BucTextMuted
import com.buc.protocol.command.MappingRule
import com.buc.protocol.command.MappingSource
import com.buc.protocol.command.PayloadType
import com.buc.protocol.command.TriggerMode

/** Mapping rule editor (spec §11): user-definable rules without touching source. */
@Composable
fun MappingEditorScreen(
    viewModel: MappingEditorViewModel,
    onBack: () -> Unit,
) {
    val mapping by viewModel.draft.collectAsState()
    val toast by viewModel.toast.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    var editing by remember { mutableStateOf<MappingRule?>(null) }

    LaunchedEffect(toast) {
        val message = toast ?: return@LaunchedEffect
        snackbar.showSnackbar(message)
        viewModel.consumeToast()
    }

    BucScreen(
        guide = PageGuideId.MAPPING_EDITOR,
        title = "指令映射",
        subtitle = "${mapping.name} · ${mapping.rules.size} 条规则",
        actions = {
            TextButton(onClick = viewModel::resetToDefault) { Text("默认", color = BucTextMuted) }
            TextButton(onClick = viewModel::save) { Text("保存") }
        },
        bottomBar = {
            Button(
                onClick = { viewModel.addRule() },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            ) { Text("新增规则") }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(horizontal = 16.dp),
        ) {
            SnackbarHost(snackbar)
            if (mapping.rules.isEmpty()) {
                EmptyHint("还没有映射规则")
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(mapping.rules, key = { it.id }) { rule ->
                        RuleCard(
                            rule = rule,
                            onEnabledChange = { enabled -> viewModel.updateRule(rule.copy(enabled = enabled)) },
                            onEdit = { editing = rule },
                            onUp = { viewModel.moveRule(rule.id, up = true) },
                            onDown = { viewModel.moveRule(rule.id, up = false) },
                            onDelete = { viewModel.deleteRule(rule.id) },
                        )
                    }
                    item { Spacer(Modifier.height(8.dp)) }
                }
            }
        }
    }

    val current = editing
    if (current != null) {
        RuleEditDialog(
            rule = current,
            onChange = { updated ->
                viewModel.updateRule(updated)
                editing = updated
            },
            onDismiss = { editing = null },
        )
    }
}

@Composable
private fun RuleCard(
    rule: MappingRule,
    onEnabledChange: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onUp: () -> Unit,
    onDown: () -> Unit,
    onDelete: () -> Unit,
) {
    BucCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(rule.name, color = BucText, fontWeight = FontWeight.Medium)
            Switch(checked = rule.enabled, onCheckedChange = onEnabledChange)
        }
        Text(
            "${sourceLabel(rule.source)} → ${rule.payloadType.name} · 命令 0x%02X · ${triggerLabel(rule.trigger)}".format(rule.command),
            color = BucTextMuted,
            fontSize = 12.sp,
            modifier = Modifier.padding(top = 4.dp),
        )
        Text(
            "输入 ${rule.inputMin.toInt()}…${rule.inputMax.toInt()} / 输出 ${rule.outputMin}…${rule.outputMax}" +
                if (rule.deadZone > 0f) " / 死区 ${(rule.deadZone * 100).toInt()}%" else "",
            color = BucTextDim,
            fontSize = 11.sp,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
            horizontalArrangement = Arrangement.End,
        ) {
            TextButton(onClick = onUp) { Text("↑", color = BucTextMuted) }
            TextButton(onClick = onDown) { Text("↓", color = BucTextMuted) }
            TextButton(onClick = onEdit) { Text("编辑") }
            TextButton(onClick = onDelete) { Text("删除", color = BucTextDim) }
        }
    }
}

@Composable
private fun RuleEditDialog(
    rule: MappingRule,
    onChange: (MappingRule) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("映射规则", color = BucText) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                OutlinedTextField(
                    value = rule.name,
                    onValueChange = { onChange(rule.copy(name = it.take(32))) },
                    label = { Text("名称") },
                    singleLine = true,
                )
                Spacer(Modifier.height(6.dp))
                Text("输入来源", color = BucTextMuted, fontSize = 12.sp)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    MappingSource.entries.forEach { source ->
                        FilterChip(
                            selected = rule.source == source,
                            onClick = { onChange(rule.copy(source = source)) },
                            label = { Text(sourceLabel(source), fontSize = 11.sp) },
                        )
                    }
                }
                if (rule.source == MappingSource.BUTTON) {
                    OutlinedTextField(
                        value = rule.buttonIndex.toString(),
                        onValueChange = { value ->
                            value.toIntOrNull()?.let { onChange(rule.copy(buttonIndex = it.coerceIn(0, 15))) }
                        },
                        label = { Text("按键序号 0–15") },
                        singleLine = true,
                    )
                }
                Text("输出类型", color = BucTextMuted, fontSize = 12.sp)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    PayloadType.entries.forEach { type ->
                        FilterChip(
                            selected = rule.payloadType == type,
                            onClick = { onChange(rule.copy(payloadType = type)) },
                            label = { Text(type.name, fontSize = 11.sp) },
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("仅变化时发送", color = BucTextMuted, fontSize = 12.sp)
                    Spacer(Modifier.width(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TriggerMode.entries.forEach { trigger ->
                            FilterChip(
                                selected = rule.trigger == trigger,
                                onClick = { onChange(rule.copy(trigger = trigger)) },
                                label = { Text(triggerLabel(trigger), fontSize = 11.sp) },
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = "0x%02X".format(rule.command),
                    onValueChange = { value ->
                        val parsed = value.trim().removePrefix("0x").removePrefix("0X").toIntOrNull(16)
                        if (parsed != null) onChange(rule.copy(command = parsed.coerceIn(0, 255)))
                    },
                    label = { Text("命令字（HEX）") },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = rule.inputMin.toInt().toString(),
                    onValueChange = { value ->
                        value.toFloatOrNull()?.let { onChange(rule.copy(inputMin = it)) }
                    },
                    label = { Text("输入最小值") },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = rule.inputMax.toInt().toString(),
                    onValueChange = { value ->
                        value.toFloatOrNull()?.let { onChange(rule.copy(inputMax = it)) }
                    },
                    label = { Text("输入最大值") },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = rule.outputMin.toString(),
                    onValueChange = { value ->
                        value.toIntOrNull()?.let { onChange(rule.copy(outputMin = it)) }
                    },
                    label = { Text("输出最小值") },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = rule.outputMax.toString(),
                    onValueChange = { value ->
                        value.toIntOrNull()?.let { onChange(rule.copy(outputMax = it)) }
                    },
                    label = { Text("输出最大值") },
                    singleLine = true,
                )
                Text("轴死区 ${(rule.deadZone * 100).toInt()}%", color = BucTextMuted, fontSize = 12.sp)
                Slider(
                    value = rule.deadZone,
                    onValueChange = { onChange(rule.copy(deadZone = it)) },
                    valueRange = 0f..0.9f,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = rule.invert, onCheckedChange = { onChange(rule.copy(invert = it)) })
                    Spacer(Modifier.width(8.dp))
                    Text("反向输出", color = BucTextMuted, fontSize = 12.sp)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("完成") } },
    )
}

private fun sourceLabel(source: MappingSource): String = when (source) {
    MappingSource.CONTROL_FRAME -> "整帧"
    MappingSource.LEFT_X -> "左摇杆 X"
    MappingSource.LEFT_Y -> "左摇杆 Y"
    MappingSource.RIGHT_X -> "右摇杆 X"
    MappingSource.RIGHT_Y -> "右摇杆 Y"
    MappingSource.DPAD -> "方向键"
    MappingSource.BUTTON -> "按键"
}

private fun triggerLabel(trigger: TriggerMode): String = when (trigger) {
    TriggerMode.ON_CHANGE -> "变化触发"
    TriggerMode.ON_PRESS -> "按下触发"
}
