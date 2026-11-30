package com.buc.protocol.control

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign

/**
 * Pure math for turning a raw stick deflection into the unified -1000..1000 axis scale
 * (spec §9.2: dead zone, sensitivity, max/min output, inversion, centre calibration).
 *
 * Kept free of Android types so it can be unit tested on the JVM.
 */
object StickMath {

    /**
     * Applies the dead zone and rescales the remaining travel so output still reaches
     * full scale at the rim. Input and output are normalised -1..1.
     */
    fun applyDeadZone(value: Float, deadZone: Float): Float {
        val dz = deadZone.coerceIn(0f, 0.9f)
        val magnitude = abs(value)
        if (magnitude <= dz) return 0f
        val rescaled = (magnitude - dz) / (1f - dz)
        return sign(value) * rescaled.coerceIn(0f, 1f)
    }

    /** Sensitivity curve: exponent < 1 boosts small movements, > 1 softens them. */
    fun applySensitivity(value: Float, sensitivity: Float): Float {
        val s = sensitivity.coerceIn(0.2f, 5f)
        val magnitude = abs(value).pow(1f / s)
        return sign(value) * magnitude.coerceIn(0f, 1f)
    }

    /** Converts a normalised -1..1 value into the output axis scale. */
    fun toOutput(
        normalized: Float,
        maxOutput: Int = ControlFrame.AXIS_MAX,
        minOutput: Int = 0,
    ): Int {
        val clamped = normalized.coerceIn(-1f, 1f)
        if (clamped == 0f) return 0
        val max = maxOutput.coerceIn(1, ControlFrame.AXIS_MAX)
        val min = minOutput.coerceIn(0, max)
        val magnitude = (abs(clamped) * max).roundToInt()
        val effective = if (magnitude < min) min else magnitude
        return (sign(clamped) * effective).roundToInt().coerceIn(-max, max)
    }

    /**
     * Full pipeline used by the gamepad UI.
     *
     * @param rawX raw horizontal deflection, -1..1 (values outside are clamped).
     * @param rawY raw vertical deflection, -1..1, positive is *down* on screen and is
     *   flipped here so the protocol's positive Y means down (spec §6.5 convention).
     */
    fun computeAxis(raw: Float, inverted: Boolean, config: JoystickConfig): Int {
        val deadZoned = applyDeadZone(raw, config.deadZone)
        val curved = applySensitivity(deadZoned, config.sensitivity)
        val signed = if (inverted) -curved else curved
        return toOutput(signed, config.maxOutput, config.minOutput)
    }

    /** Applies centre calibration offsets before the dead zone is applied. */
    fun normalizeWithOffset(raw: Float, centerOffset: Float): Float =
        (raw - centerOffset).coerceIn(-1f, 1f)
}
