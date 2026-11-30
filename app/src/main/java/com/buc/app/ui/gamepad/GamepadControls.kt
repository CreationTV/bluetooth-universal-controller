package com.buc.app.ui.gamepad

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.buc.app.ui.theme.BucCyan
import com.buc.app.ui.theme.BucOutline
import com.buc.app.ui.theme.BucSurface
import com.buc.app.ui.theme.BucSurfaceVariant
import com.buc.app.ui.theme.BucText
import kotlin.math.hypot

/**
 * A self-centering analogue stick (spec §9.2).
 *
 * Drag positions are reported as normalised vectors with x right and **y down**, which is
 * what the view model expects; it negates y for the protocol. The knob is drawn at the
 * clamped drag offset so the visual never leaves the base.
 */
@Composable
fun JoystickView(
    modifier: Modifier = Modifier,
    label: String,
    accent: Color = BucCyan,
    returnToCenter: Boolean = true,
    onVector: (x: Float, y: Float) -> Unit,
) {
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var knob by remember { mutableStateOf(Offset.Zero) }
    var active by remember { mutableStateOf(false) }

    fun radius(): Float = (minOf(containerSize.width, containerSize.height) / 2f) * 0.62f

    fun report(position: Offset) {
        val center = Offset(containerSize.width / 2f, containerSize.height / 2f)
        val r = radius().coerceAtLeast(1f)
        var dx = (position.x - center.x) / r
        var dy = (position.y - center.y) / r
        val length = hypot(dx, dy)
        if (length > 1f) {
            dx /= length
            dy /= length
        }
        knob = Offset(dx * r, dy * r)
        onVector(dx, dy)
    }

    Box(
        modifier = modifier
            .onSizeChanged { containerSize = it }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { offset ->
                        active = true
                        report(offset)
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        report(change.position)
                    },
                    onDragEnd = {
                        active = false
                        knob = Offset.Zero
                        if (returnToCenter) onVector(0f, 0f)
                    },
                    onDragCancel = {
                        active = false
                        knob = Offset.Zero
                        if (returnToCenter) onVector(0f, 0f)
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val r = (minOf(size.width, size.height) / 2f) * 0.92f
            drawCircle(color = BucSurfaceVariant, radius = r, center = center)
            drawCircle(color = BucOutline, radius = r, center = center, style = Stroke(width = 2f))
            drawCircle(color = BucOutline.copy(alpha = 0.6f), radius = r * 0.55f, center = center, style = Stroke(width = 1.5f))
            drawLine(
                color = BucOutline.copy(alpha = 0.5f),
                start = Offset(center.x - r * 0.8f, center.y),
                end = Offset(center.x + r * 0.8f, center.y),
            )
            drawLine(
                color = BucOutline.copy(alpha = 0.5f),
                start = Offset(center.x, center.y - r * 0.8f),
                end = Offset(center.x, center.y + r * 0.8f),
            )
            val knobCenter = center + knob
            drawCircle(
                color = if (active) accent.copy(alpha = 0.85f) else accent.copy(alpha = 0.55f),
                radius = r * 0.36f,
                center = knobCenter,
            )
            drawCircle(
                color = accent,
                radius = r * 0.36f,
                center = knobCenter,
                style = Stroke(width = 2f),
            )
        }
        Text(label, color = BucText.copy(alpha = 0.75f), fontSize = 10.sp)
    }
}

/** A round action button that reports press down / release (spec §9.3). */
@Composable
fun ActionButton(
    modifier: Modifier = Modifier,
    label: String,
    color: Color = BucSurfaceVariant,
    accent: Color = BucCyan,
    onPressChange: (Boolean) -> Unit,
) {
    var pressed by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(if (pressed) accent.copy(alpha = 0.35f) else color)
            .border(2.dp, if (pressed) accent else BucOutline, CircleShape)
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        onPressChange(true)
                        try {
                            awaitRelease()
                        } finally {
                            pressed = false
                            onPressChange(false)
                        }
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (pressed) accent else BucText,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/** Four-direction pad (spec §9.3): each arrow is an independent hold button. */
@Composable
fun DpadView(
    modifier: Modifier = Modifier,
    accent: Color = BucCyan,
    onDirection: (up: Boolean, down: Boolean, left: Boolean, right: Boolean) -> Unit,
) {
    var up by remember { mutableStateOf(false) }
    var down by remember { mutableStateOf(false) }
    var left by remember { mutableStateOf(false) }
    var right by remember { mutableStateOf(false) }

    fun notify() = onDirection(up, down, left, right)

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(BucSurface)
            .border(1.dp, BucOutline, RoundedCornerShape(12.dp)),
    ) {
        val arrowModifier = Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(BucSurfaceVariant)

        DpadArrow(
            modifier = arrowModifier.align(Alignment.TopCenter),
            symbol = "▲",
            onPress = {
                up = it
                notify()
            },
        )
        DpadArrow(
            modifier = arrowModifier.align(Alignment.BottomCenter),
            symbol = "▼",
            onPress = {
                down = it
                notify()
            },
        )
        DpadArrow(
            modifier = arrowModifier.align(Alignment.CenterStart),
            symbol = "◀",
            onPress = {
                left = it
                notify()
            },
        )
        DpadArrow(
            modifier = arrowModifier.align(Alignment.CenterEnd),
            symbol = "▶",
            onPress = {
                right = it
                notify()
            },
        )
        Box(
            Modifier
                .size(28.dp)
                .align(Alignment.Center)
                .clip(RoundedCornerShape(6.dp))
                .background(BucOutline.copy(alpha = 0.4f)),
        )
    }
}

@Composable
private fun DpadArrow(
    modifier: Modifier,
    symbol: String,
    onPress: (Boolean) -> Unit,
) {
    var pressed by remember { mutableStateOf(false) }
    Box(
        modifier = modifier.pointerInput(Unit) {
            detectTapGestures(
                onPress = {
                    pressed = true
                    onPress(true)
                    try {
                        awaitRelease()
                    } finally {
                        pressed = false
                        onPress(false)
                    }
                },
            )
        },
        contentAlignment = Alignment.Center,
    ) {
        Text(symbol, color = if (pressed) BucCyan else BucText.copy(alpha = 0.8f), fontSize = 12.sp)
    }
}
