package com.buc.app.ui.layout

import com.buc.app.help.PageGuideId
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.buc.app.ui.common.BucCard
import com.buc.app.ui.common.BucScreen
import com.buc.app.ui.common.SectionTitle
import com.buc.app.ui.common.Tag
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
import com.buc.protocol.command.ButtonEventType
import com.buc.protocol.layout.ControlElement
import com.buc.protocol.layout.ControlElementType
import com.buc.protocol.layout.ElementShape
import kotlin.math.min

/** Layout editor (spec §12): edit mode only; the running profile changes on 应用. */
@Composable
fun LayoutEditorScreen(
    viewModel: LayoutEditorViewModel,
    onBack: () -> Unit,
) {
    val layout by viewModel.draft.collectAsState()
    val selectedId by viewModel.selectedId.collectAsState()
    val savedLayouts by viewModel.savedLayouts.collectAsState()
    val toast by viewModel.toast.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    var showLibrary by remember { mutableStateOf(false) }

    LaunchedEffect(toast) {
        val message = toast ?: return@LaunchedEffect
        snackbar.showSnackbar(message)
        viewModel.consumeToast()
    }

    BucScreen(
        guide = PageGuideId.LAYOUT_EDITOR,
        title = "布局编辑器",
        subtitle = "${layout.name} · ${layout.elements.size} 个控件",
        actions = {
            TextButton(onClick = { showLibrary = true }) { Text("布局库", color = BucTextMuted) }
            TextButton(onClick = { viewModel.applyToProfile() }) { Text("应用") }
        },
        bottomBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = viewModel::resetToDefault,
                    modifier = Modifier.weight(1f),
                ) { Text("重置") }
                OutlinedButton(
                    onClick = viewModel::saveToLibrary,
                    modifier = Modifier.weight(1f),
                ) { Text("存到库") }
                Button(
                    onClick = viewModel::applyToProfile,
                    modifier = Modifier.weight(1f),
                ) { Text("应用布局") }
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            SnackbarHost(snackbar)
            // --- canvas ---------------------------------------------------------
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 12.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(BucSurface)
                    .border(1.dp, BucOutline, RoundedCornerShape(12.dp)),
            ) {
                val density = LocalDensity.current
                val widthPx = with(density) { maxWidth.toPx() }
                val heightPx = with(density) { maxHeight.toPx() }
                layout.elements.forEach { element ->
                    val w = maxWidth * element.width
                    val h = maxHeight * element.height
                    Box(
                        modifier = Modifier
                            .offset(x = maxWidth * element.x - w / 2, y = maxHeight * element.y - h / 2)
                            .width(w)
                            .height(h)
                            .clip(
                                when (element.shape) {
                                    ElementShape.CIRCLE -> CircleShape
                                    ElementShape.SQUARE -> RoundedCornerShape(4.dp)
                                    ElementShape.ROUNDED -> RoundedCornerShape(10.dp)
                                },
                            )
                            .background(elementColor(element).copy(alpha = 0.18f))
                            .border(
                                width = if (element.id == selectedId) 2.dp else 1.dp,
                                color = if (element.id == selectedId) BucCyan else elementColor(element),
                                shape = when (element.shape) {
                                    ElementShape.CIRCLE -> CircleShape
                                    ElementShape.SQUARE -> RoundedCornerShape(4.dp)
                                    ElementShape.ROUNDED -> RoundedCornerShape(10.dp)
                                },
                            )
                            .pointerInput(element.id) {
                                detectDragGestures(
                                    onDragStart = { viewModel.select(element.id) },
                                ) { _, drag ->
                                    viewModel.moveSelectedBy(drag.x / widthPx, drag.y / heightPx)
                                }
                            }
                            .pointerInput(element.id) {
                                detectTapGestures {
                                    viewModel.select(element.id)
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = element.label.ifBlank { element.type.name.take(4) },
                            color = BucText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = if (element.type == ControlElementType.BUTTON) "#${element.buttonIndex}" else "",
                            color = BucTextDim,
                            fontSize = 9.sp,
                            modifier = Modifier.align(Alignment.BottomCenter),
                        )
                    }
                }
            }

            // --- add row --------------------------------------------------------
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SecondaryAction("+ 摇杆") { viewModel.addElement(ControlElementType.LEFT_STICK) }
                SecondaryAction("+ 按键") { viewModel.addElement(ControlElementType.BUTTON) }
                SecondaryAction("+ 开关") { viewModel.addElement(ControlElementType.TOGGLE_BUTTON) }
                SecondaryAction("+ 方向键") { viewModel.addElement(ControlElementType.DPAD) }
                SecondaryAction("+ 急停") { viewModel.addElement(ControlElementType.EMERGENCY_STOP) }
                SecondaryAction("+ 状态") { viewModel.addElement(ControlElementType.STATUS) }
            }

            // --- property panel -------------------------------------------------
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1.2f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp),
            ) {
                val element = selectedId?.let { id -> layout.elements.firstOrNull { it.id == id } }
                if (element == null) {
                    BucCard {
                        Text("点选画布上的控件编辑属性，或用上面的按钮添加控件", color = BucTextMuted, fontSize = 13.sp)
                    }
                } else {
                    ElementEditor(
                        element = element,
                        onChange = viewModel::updateElement,
                        onDelete = viewModel::deleteSelected,
                        onDuplicate = viewModel::duplicateSelected,
                        onFront = viewModel::bringToFront,
                        onBack = viewModel::sendToBack,
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (showLibrary) {
        AlertDialog(
            onDismissRequest = { showLibrary = false },
            title = { Text("布局库", color = BucText) },
            text = {
                Column {
                    if (savedLayouts.isEmpty()) {
                        Text("布局库为空", color = BucTextMuted)
                    }
                    savedLayouts.take(8).forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text(item.name, color = BucText)
                                Text("${item.elements.size} 个控件", color = BucTextDim, fontSize = 11.sp)
                            }
                            Row {
                                TextButton(onClick = {
                                    viewModel.loadFromLibrary(item.id)
                                    showLibrary = false
                                }) { Text("加载") }
                                TextButton(onClick = { viewModel.deleteFromLibrary(item.id) }) {
                                    Text("删除", color = BucTextDim)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showLibrary = false }) { Text("关闭") } },
        )
    }
}

@Composable
private fun SecondaryAction(label: String, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick) { Text(label, fontSize = 12.sp) }
}

@Composable
private fun ElementEditor(
    element: ControlElement,
    onChange: (ControlElement) -> Unit,
    onDelete: () -> Unit,
    onDuplicate: () -> Unit,
    onFront: () -> Unit,
    onBack: () -> Unit,
) {
    BucCard {
        SectionTitle(element.type.name, "#${element.buttonIndex}")
        OutlinedTextField(
            value = element.label,
            onValueChange = { onChange(element.copy(label = it.take(12))) },
            label = { Text("显示文字") },
            singleLine = true,
        )
        Spacer(Modifier.height(6.dp))
        Text("尺寸 · 宽 ${(element.width * 100).toInt()}%", color = BucTextMuted, fontSize = 12.sp)
        Slider(
            value = element.width,
            onValueChange = { onChange(element.copy(width = it)) },
            valueRange = 0.06f..0.6f,
        )
        Text("高度 ${(element.height * 100).toInt()}%", color = BucTextMuted, fontSize = 12.sp)
        Slider(
            value = element.height,
            onValueChange = { onChange(element.copy(height = it)) },
            valueRange = 0.06f..0.6f,
        )
        Text("形状", color = BucTextMuted, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ElementShape.entries.forEach { shape ->
                FilterChip(
                    selected = element.shape == shape,
                    onClick = { onChange(element.copy(shape = shape)) },
                    label = { Text(shapeLabel(shape), fontSize = 11.sp) },
                )
            }
        }
        if (element.type == ControlElementType.BUTTON || element.type == ControlElementType.TOGGLE_BUTTON) {
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = element.buttonIndex.toString(),
                onValueChange = { value ->
                    value.toIntOrNull()?.let { index -> onChange(element.copy(buttonIndex = index.coerceIn(0, 15))) }
                },
                label = { Text("按键位 0–15") },
                singleLine = true,
            )
            Text("触发事件", color = BucTextMuted, fontSize = 12.sp)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ButtonEventType.entries.forEach { event ->
                    FilterChip(
                        selected = element.event == event,
                        onClick = { onChange(element.copy(event = event)) },
                        label = { Text(event.label, fontSize = 11.sp) },
                    )
                }
            }
            if (element.event == ButtonEventType.LONG_PRESS) {
                OutlinedTextField(
                    value = element.longPressMs.toString(),
                    onValueChange = { value ->
                        value.toIntOrNull()?.let { ms -> onChange(element.copy(longPressMs = ms)) }
                    },
                    label = { Text("长按阈值（ms）") },
                    singleLine = true,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = element.command?.toString().orEmpty(),
            onValueChange = { value ->
                onChange(element.copy(command = value.toIntOrNull()?.coerceIn(0, 255)))
            },
            label = { Text("附加命令字（0–255，可空）") },
            singleLine = true,
        )
        Spacer(Modifier.height(6.dp))
        Text("颜色", color = BucTextMuted, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PaletteColor.entries.forEach { palette ->
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(palette.color)
                        .border(
                            width = if (element.colorArgb == palette.argb) 2.dp else 1.dp,
                            color = if (element.colorArgb == palette.argb) BucText else BucOutline,
                            shape = CircleShape,
                        )
                        .pointerInput(palette) {
                            detectTapGestures {
                                onChange(element.copy(colorArgb = palette.argb))
                            }
                        },
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TextButton(onClick = onDuplicate) { Text("复制") }
            TextButton(onClick = onBack) { Text("置底") }
            TextButton(onClick = onFront) { Text("置顶") }
            TextButton(onClick = onDelete) { Text("删除", color = BucTextDim) }
        }
    }
}

private enum class PaletteColor(val argb: Long) {
    CYAN(0xFF22D3EE), BLUE(0xFF0EA5E9), GREEN(0xFF34D399),
    ORANGE(0xFFF59E0B), RED(0xFFEF4444), GREY(0xFF8B98A5);

    val color: Color
        get() = Color(argb)
}

private fun elementColor(element: ControlElement): Color {
    val palette = PaletteColor.entries.firstOrNull { it.argb == element.colorArgb }
    if (palette != null) return palette.color
    return when (element.type) {
        ControlElementType.EMERGENCY_STOP -> BucRed
        ControlElementType.TOGGLE_BUTTON -> BucOrange
        ControlElementType.STATUS -> BucGreen
        ControlElementType.DPAD -> BucTextMuted
        else -> BucCyan
    }
}

private fun shapeLabel(shape: ElementShape): String = when (shape) {
    ElementShape.CIRCLE -> "圆"
    ElementShape.SQUARE -> "方"
    ElementShape.ROUNDED -> "圆角"
}

@Suppress("unused")
private fun minDimension(a: androidx.compose.ui.unit.Dp, b: androidx.compose.ui.unit.Dp) = min(a.value, b.value)
