package com.buc.app.ui.gamepad

import com.buc.app.help.PageGuideId
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.buc.app.ui.common.BucScreen
import com.buc.app.ui.common.ConnectionBadge
import com.buc.app.ui.theme.BucCyan
import com.buc.app.ui.theme.BucGreen
import com.buc.app.ui.theme.BucOrange
import com.buc.app.ui.theme.BucRed
import com.buc.app.ui.theme.BucSurface
import com.buc.app.ui.theme.BucText
import com.buc.app.ui.theme.BucTextMuted
import com.buc.protocol.layout.ControlElement
import com.buc.protocol.layout.ControlElementType
import com.buc.protocol.model.ConnectionState
import com.buc.protocol.protocol.HexCodec
import kotlin.math.min

/**
 * Layout-driven virtual gamepad (spec §9 / §12): every control is positioned by the
 * active [com.buc.protocol.layout.GamepadLayout] in normalised coordinates, so the M2
 * layout editor only has to edit that document.
 */
@Composable
fun GamepadScreen(
    viewModel: GamepadViewModel,
    onEditLayout: () -> Unit = {},
    onEditMapping: () -> Unit = {},
) {
    val connectionState by viewModel.connectionState.collectAsState()
    val layout by viewModel.layout.collectAsState()
    val snapshot by viewModel.snapshot.collectAsState()
    val running by viewModel.schedulerRunning.collectAsState()
    val toast by viewModel.toast.collectAsState()

    DisposableEffect(Unit) {
        viewModel.onEnter()
        onDispose { viewModel.onExit() }
    }

    LaunchedEffect(toast) {
        if (toast != null) {
            kotlinx.coroutines.delay(2_500)
            viewModel.consumeToast()
        }
    }

    val emergency = snapshot.frame.emergencyStop

    BucScreen(
        guide = PageGuideId.GAMEPAD,
        title = "虚拟手柄",
        subtitle = if (running) "周期发送中 · ${layout.name}" else "已暂停 · ${layout.name}",
        actions = {
            TextButton(onClick = onEditLayout) { Text("布局", color = BucTextMuted) }
            TextButton(onClick = onEditMapping) { Text("映射", color = BucTextMuted) }
            TextButton(onClick = { viewModel.emergencyStop() }) {
                Text("急停", color = BucRed, fontWeight = FontWeight.Bold)
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ConnectionBadge(connectionState)
                Row {
                    Text(
                        "LX ${snapshot.frame.leftX}  LY ${snapshot.frame.leftY}  " +
                            "RX ${snapshot.frame.rightX}  RY ${snapshot.frame.rightY}",
                        color = BucTextMuted,
                        fontSize = 11.sp,
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "BTN 0x${HexCodec.formatCompact(byteArrayOf((snapshot.frame.buttons and 0xFF).toByte()))}" +
                        " · DPAD ${snapshot.frame.dpad}",
                    color = BucTextMuted,
                    fontSize = 11.sp,
                )
                if (emergency) {
                    TextButton(onClick = { viewModel.releaseEmergencyStop() }) {
                        Text("解除急停", color = BucGreen, fontSize = 12.sp)
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(8.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(BucSurface),
            ) {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val minSide = min(maxWidth.value, maxHeight.value)
                    layout.elements.forEach { element ->
                        ElementView(
                            element = element,
                            minSide = minSide,
                            maxWidthValue = maxWidth.value,
                            maxHeightValue = maxHeight.value,
                            viewModel = viewModel,
                        )
                    }
                }

                if (connectionState != ConnectionState.CONNECTED) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "未连接设备。手柄输入会在这里生成控制状态，但只有连接后才会发送。",
                            color = BucOrange,
                            fontSize = 12.sp,
                        )
                    }
                }

                if (emergency) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0x33EF4444)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "急停已锁存",
                            color = BucRed,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            if (toast != null) {
                Text(
                    toast ?: "",
                    color = BucOrange,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    "点「布局」编辑控件、点「映射」编辑指令规则；退出本页会自动停止发送。",
                    color = BucTextMuted,
                    fontSize = 10.sp,
                )
                Text(
                    if (connectionState == ConnectionState.CONNECTED) "已就绪" else "离线",
                    color = if (connectionState == ConnectionState.CONNECTED) BucGreen else BucTextMuted,
                    fontSize = 10.sp,
                )
            }
        }
    }
}

@Composable
private fun ElementView(
    element: ControlElement,
    minSide: Float,
    maxWidthValue: Float,
    maxHeightValue: Float,
    viewModel: GamepadViewModel,
) {
    val sizeDp = (element.width * minSide).dp
    val x = (element.x * maxWidthValue).dp - sizeDp / 2
    val y = (element.y * maxHeightValue).dp - sizeDp / 2
    val modifier = Modifier
        .offset(x = x, y = y)
        .size(sizeDp)

    when (element.type) {
        ControlElementType.LEFT_STICK -> JoystickView(
            modifier = modifier,
            label = element.label,
            accent = BucCyan,
            onVector = { dx, dy -> viewModel.onLeftStick(dx, dy) },
        )

        ControlElementType.RIGHT_STICK -> JoystickView(
            modifier = modifier,
            label = element.label,
            accent = Color(0xFFA78BFA),
            onVector = { dx, dy -> viewModel.onRightStick(dx, dy) },
        )

        ControlElementType.BUTTON, ControlElementType.TOGGLE_BUTTON -> ActionButton(
            modifier = modifier,
            label = element.label,
            accent = Color(element.colorArgb ?: 0xFF22D3EE),
            onPressChange = { pressed ->
                if (pressed) viewModel.onElementDown(element) else viewModel.onElementUp(element)
            },
        )

        ControlElementType.EMERGENCY_STOP -> ActionButton(
            modifier = modifier,
            label = element.label.ifBlank { "急停" },
            accent = Color(0xFFEF4444),
            onPressChange = { pressed -> if (pressed) viewModel.onElementDown(element) },
        )

        ControlElementType.STATUS -> {
            val snapshot by viewModel.snapshot.collectAsState()
            val connection by viewModel.connectionState.collectAsState()
            Box(
                modifier = modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0x3322D3EE)),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        if (connection == ConnectionState.CONNECTED) "已连接" else "未连接",
                        color = if (connection == ConnectionState.CONNECTED) BucGreen else BucOrange,
                        fontSize = 10.sp,
                    )
                    Text(
                        "${snapshot.frame.leftX},${snapshot.frame.leftY}",
                        color = BucTextMuted,
                        fontSize = 9.sp,
                    )
                }
            }
        }

        ControlElementType.DPAD -> DpadView(
            modifier = modifier,
            onDirection = { up, down, left, right ->
                viewModel.onDpad(viewModel.dpadBit("up"), up)
                viewModel.onDpad(viewModel.dpadBit("down"), down)
                viewModel.onDpad(viewModel.dpadBit("left"), left)
                viewModel.onDpad(viewModel.dpadBit("right"), right)
            },
        )

        ControlElementType.LABEL -> Box(
            modifier = Modifier
                .offset(x = x, y = y)
                .height(20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(element.label, color = BucText.copy(alpha = 0.7f), fontSize = 10.sp)
        }
    }
}
