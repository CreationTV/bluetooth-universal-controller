package com.buc.protocol.control

import kotlinx.serialization.Serializable

/**
 * Per-stick tuning, stored inside a DeviceProfile and editable from the settings UI
 * (spec §9.2 / §9.4).
 *
 * All values are expressed in the unified internal scale: the raw touch value is
 * normalised to -1..1, and the output of a stick is always an int in -1000..1000.
 */
@Serializable
data class JoystickConfig(
    /** Normalised dead zone radius, 0..0.9. Inside it the output is 0. */
    val deadZone: Float = 0.08f,
    /** >1 reaches full output sooner, <1 is softer. 1.0 is linear. */
    val sensitivity: Float = 1.0f,
    /** Output magnitude at full deflection, 1..1000. */
    val maxOutput: Int = 1000,
    /** Minimum output magnitude once outside the dead zone (0 disables). */
    val minOutput: Int = 0,
    val invertX: Boolean = false,
    val invertY: Boolean = false,
    /** Centre calibration offsets in normalised units, e.g. 0.03 for a drifting pot. */
    val centerOffsetX: Float = 0f,
    val centerOffsetY: Float = 0f,
    /** Spring back to centre when the finger is lifted. */
    val returnToCenter: Boolean = true,
    /** Keep tracking the finger outside the stick bounds instead of clamping. */
    val continuousDrag: Boolean = true,
) {
    fun sanitized(): JoystickConfig = copy(
        deadZone = deadZone.coerceIn(0f, 0.9f),
        sensitivity = sensitivity.coerceIn(0.2f, 5f),
        maxOutput = maxOutput.coerceIn(1, ControlFrame.AXIS_MAX),
        minOutput = minOutput.coerceIn(0, maxOutput.coerceIn(1, ControlFrame.AXIS_MAX)),
        centerOffsetX = centerOffsetX.coerceIn(-0.5f, 0.5f),
        centerOffsetY = centerOffsetY.coerceIn(-0.5f, 0.5f),
    )

    companion object {
        val DEFAULT = JoystickConfig()
    }
}
