package com.buc.protocol.control

import com.buc.protocol.command.ButtonBits

/**
 * A complete, immutable controller snapshot that a single protocol payload can carry
 * (spec §10.2). Every control on screen is merged into this one frame, so a joystick
 * move can never overwrite a button that is being held.
 */
data class ControlFrame(
    val leftX: Int = 0,
    val leftY: Int = 0,
    val rightX: Int = 0,
    val rightY: Int = 0,
    val buttons: Int = 0,
    val dpad: Int = 0,
    val emergencyStop: Boolean = false,
) {
    fun clamped(): ControlFrame = copy(
        leftX = leftX.coerceIn(AXIS_MIN, AXIS_MAX),
        leftY = leftY.coerceIn(AXIS_MIN, AXIS_MAX),
        rightX = rightX.coerceIn(AXIS_MIN, AXIS_MAX),
        rightY = rightY.coerceIn(AXIS_MIN, AXIS_MAX),
        buttons = buttons and 0xFFFF,
        dpad = dpad and 0xFF,
    )

    fun isNeutral(): Boolean =
        leftX == 0 && leftY == 0 && rightX == 0 && rightY == 0 &&
            buttons == 0 && dpad == 0 && !emergencyStop

    val dpadUp: Boolean get() = dpad and ButtonBits.DPAD_UP != 0
    val dpadDown: Boolean get() = dpad and ButtonBits.DPAD_DOWN != 0
    val dpadLeft: Boolean get() = dpad and ButtonBits.DPAD_LEFT != 0
    val dpadRight: Boolean get() = dpad and ButtonBits.DPAD_RIGHT != 0

    companion object {
        const val AXIS_MIN = -1000
        const val AXIS_MAX = 1000
        val NEUTRAL = ControlFrame()
    }
}
