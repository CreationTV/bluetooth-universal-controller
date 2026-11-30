package com.buc.protocol.layout

import com.buc.protocol.command.ButtonBits
import com.buc.protocol.command.ButtonEventType
import com.buc.protocol.command.TriggerMode
import com.buc.protocol.control.JoystickConfig
import com.buc.protocol.protocol.DefaultProtocol
import kotlinx.serialization.Serializable

/** Which interactive control an element paints (spec §9.1 / §12.2). */
@Serializable
enum class ControlElementType {
    LEFT_STICK,
    RIGHT_STICK,
    BUTTON,
    DPAD,
    LABEL,

    /** Latching button: one tap flips the bound control bit (spec §9.3 toggle). */
    TOGGLE_BUTTON,

    /** Emergency stop button; always sends at CONTROL priority (spec §15.4). */
    EMERGENCY_STOP,

    /** Read-only status readout (spec §12.2 状态显示组件). */
    STATUS,
}

@Serializable
enum class ElementShape { CIRCLE, SQUARE, ROUNDED }

/**
 * One element of a virtual gamepad layout.
 *
 * Geometry is normalised to the layout area (0..1, origin top-left) so the same layout
 * renders correctly in portrait and landscape: x/y are the *centre*, width/height the
 * fraction of the shorter/longer side respectively.
 */
@Serializable
data class ControlElement(
    val id: String,
    val type: ControlElementType,
    val label: String = "",
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    val width: Float = 0.2f,
    val height: Float = 0.2f,
    /** Button index 0..15 (spec §6.5 button mask). */
    val buttonIndex: Int = 0,
    /** Optional command sent as an extra discrete frame while pressed. */
    val command: Int? = null,
    val colorArgb: Long? = null,
    val shape: ElementShape = ElementShape.CIRCLE,
    val trigger: TriggerMode = TriggerMode.ON_CHANGE,
    /** Which press semantics the button uses (spec §9.3). */
    val event: ButtonEventType = ButtonEventType.PRESS,
    /** Long press threshold for [ButtonEventType.LONG_PRESS]. */
    val longPressMs: Int = 500,
) {
    fun sanitized(): ControlElement {
        val w = width.coerceIn(0.05f, 1f)
        val h = height.coerceIn(0.05f, 1f)
        return copy(
            x = x.coerceIn(0f, 1f),
            y = y.coerceIn(0f, 1f),
            width = w,
            height = h,
            buttonIndex = buttonIndex.coerceIn(0, ButtonBits.MAX_BUTTONS - 1),
            longPressMs = longPressMs.coerceIn(100, 3_000),
        )
    }
}

/** A complete, editable gamepad layout (spec §12). Stored per profile as JSON. */
@Serializable
data class GamepadLayout(
    val id: String = DEFAULT_ID,
    val name: String = "默认布局",
    val elements: List<ControlElement> = DEFAULT_ELEMENTS,
    val joystick: JoystickConfig = JoystickConfig.DEFAULT,
    val backgroundColorArgb: Long = 0xFF0A0E12,
    val showLabels: Boolean = true,
    val hapticFeedback: Boolean = true,
) {
    fun sanitized(): GamepadLayout = copy(
        elements = elements.map { it.sanitized() },
        joystick = joystick.sanitized(),
    )

    fun elementById(id: String): ControlElement? = elements.firstOrNull { it.id == id }

    fun replace(element: ControlElement): GamepadLayout =
        copy(elements = elements.map { if (it.id == element.id) element else it })

    fun remove(id: String): GamepadLayout = copy(elements = elements.filterNot { it.id == id })

    fun add(element: ControlElement): GamepadLayout = copy(elements = elements + element)

    companion object {
        const val DEFAULT_ID = "default"

        val DEFAULT_ELEMENTS: List<ControlElement> = listOf(
            ControlElement(
                id = "left-stick",
                type = ControlElementType.LEFT_STICK,
                label = "左摇杆",
                x = 0.20f,
                y = 0.70f,
                width = 0.30f,
                height = 0.30f,
            ),
            ControlElement(
                id = "right-stick",
                type = ControlElementType.RIGHT_STICK,
                label = "右摇杆",
                x = 0.80f,
                y = 0.70f,
                width = 0.30f,
                height = 0.30f,
            ),
            ControlElement(
                id = "btn-0",
                type = ControlElementType.BUTTON,
                label = "A",
                x = 0.86f,
                y = 0.40f,
                width = 0.13f,
                height = 0.13f,
                buttonIndex = 0,
                colorArgb = 0xFF34D399,
            ),
            ControlElement(
                id = "btn-1",
                type = ControlElementType.BUTTON,
                label = "B",
                x = 0.72f,
                y = 0.52f,
                width = 0.13f,
                height = 0.13f,
                buttonIndex = 1,
                colorArgb = 0xFFEF4444,
            ),
            ControlElement(
                id = "btn-2",
                type = ControlElementType.BUTTON,
                label = "X",
                x = 0.68f,
                y = 0.28f,
                width = 0.13f,
                height = 0.13f,
                buttonIndex = 2,
                colorArgb = 0xFF0EA5E9,
            ),
            ControlElement(
                id = "btn-3",
                type = ControlElementType.BUTTON,
                label = "Y",
                x = 0.54f,
                y = 0.40f,
                width = 0.13f,
                height = 0.13f,
                buttonIndex = 3,
                colorArgb = 0xFFF59E0B,
            ),
            ControlElement(
                id = "dpad",
                type = ControlElementType.DPAD,
                label = "方向键",
                x = 0.20f,
                y = 0.28f,
                width = 0.24f,
                height = 0.24f,
            ),
            ControlElement(
                id = "btn-l1",
                type = ControlElementType.BUTTON,
                label = "L1",
                x = 0.10f,
                y = 0.08f,
                width = 0.14f,
                height = 0.08f,
                buttonIndex = 4,
                shape = ElementShape.ROUNDED,
            ),
            ControlElement(
                id = "btn-r1",
                type = ControlElementType.BUTTON,
                label = "R1",
                x = 0.90f,
                y = 0.08f,
                width = 0.14f,
                height = 0.08f,
                buttonIndex = 5,
                shape = ElementShape.ROUNDED,
            ),
        )

        /** A layout that only holds the raw control frame, useful as a debug view. */
        val MINIMAL: GamepadLayout = GamepadLayout(
            id = "minimal",
            name = "极简布局",
            elements = DEFAULT_ELEMENTS.filter {
                it.type == ControlElementType.LEFT_STICK || it.type == ControlElementType.RIGHT_STICK
            },
        )

        val DEFAULT = GamepadLayout()

        /** Sensible default for a discrete command button (spec §11). */
        fun discreteCommand(index: Int): Int = DefaultProtocol.CMD_CONTROL_FRAME + 0x20 + index
    }
}
