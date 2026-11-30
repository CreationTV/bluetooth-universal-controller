package com.buc.protocol.command

import com.buc.protocol.control.ControlFrame
import com.buc.protocol.control.ControlSnapshot
import com.buc.protocol.protocol.DefaultProtocol
import com.buc.protocol.protocol.ProtocolFrame
import kotlinx.serialization.Serializable

/** Where a mapping rule reads its value from. */
@Serializable
enum class MappingSource {
    /** The merged 10-byte control payload (default protocol). */
    CONTROL_FRAME,
    LEFT_X, LEFT_Y, RIGHT_X, RIGHT_Y,
    DPAD,
    BUTTON,
}

/** How a single value is written into the payload. */
@Serializable
enum class PayloadType { CONTROL_FRAME, INT16, UINT16, INT8, UINT8, BOOL }

/** When a rule is allowed to emit. */
@Serializable
enum class TriggerMode {
    /** Every change of the driver state, rate limited by the scheduler. */
    ON_CHANGE,

    /** Only on the rising edge of a button / dpad bit. */
    ON_PRESS,
}

@Serializable
data class MappingRule(
    val id: String,
    val name: String,
    val enabled: Boolean = true,
    val source: MappingSource = MappingSource.CONTROL_FRAME,
    /** Button index or dpad bit index, depending on [source]. */
    val buttonIndex: Int = 0,
    val command: Int = DefaultProtocol.CMD_CONTROL_FRAME,
    val payloadType: PayloadType = PayloadType.CONTROL_FRAME,
    val inputMin: Float = -1000f,
    val inputMax: Float = 1000f,
    val outputMin: Int = ControlFrame.AXIS_MIN,
    val outputMax: Int = ControlFrame.AXIS_MAX,
    val invert: Boolean = false,
    val trigger: TriggerMode = TriggerMode.ON_CHANGE,
    /** Normalised dead zone for axis sources, 0..0.9 (spec §11: 死区). */
    val deadZone: Float = 0f,
) {
    fun sanitized(): MappingRule {
        val inMin = minOf(inputMin, inputMax)
        val inMax = maxOf(inputMin, inputMax)
        val outA = outputMin.coerceIn(-32768, 65535)
        val outB = outputMax.coerceIn(-32768, 65535)
        return copy(
            inputMin = inMin,
            inputMax = if (inMax == inMin) inMin + 1f else inMax,
            outputMin = minOf(outA, outB),
            outputMax = maxOf(outA, outB),
            deadZone = deadZone.coerceIn(0f, 0.9f),
        )
    }
}

/**
 * The whole mapping set for one DeviceProfile (spec §11).
 *
 * A profile may carry several rules, all evaluated per frame: for example the default
 * control frame plus one discrete command per button. Rules never know about the UI.
 */
@Serializable
data class CommandMapping(
    val id: String = DEFAULT_ID,
    val name: String = "默认映射",
    val rules: List<MappingRule> = DEFAULT_RULES,
) {
    fun sanitized(): CommandMapping = copy(rules = rules.map { it.sanitized() })

    companion object {
        const val DEFAULT_ID = "default"

        val DEFAULT_RULES: List<MappingRule> = listOf(
            MappingRule(
                id = "control-frame",
                name = "控制帧",
                source = MappingSource.CONTROL_FRAME,
                command = DefaultProtocol.CMD_CONTROL_FRAME,
                payloadType = PayloadType.CONTROL_FRAME,
            ),
        )

        val DEFAULT = CommandMapping()
    }
}

/**
 * Turns a [ControlSnapshot] into one or more [ProtocolFrame]s (spec §10.2 pipeline:
 * ControlState → ControlFrame → CommandMapper → ProtocolEncoder).
 *
 * [sequence] is supplied by the sender so mapping stays deterministic and testable.
 */
class CommandMapper(
    private val mapping: CommandMapping = CommandMapping.DEFAULT,
) {

    fun frames(snapshot: ControlSnapshot, sequence: Int): List<ProtocolFrame> {
        val frames = ArrayList<ProtocolFrame>(mapping.rules.size)
        for (rawRule in mapping.rules) {
            if (!rawRule.enabled) continue
            val rule = rawRule.sanitized()
            if (rule.payloadType == PayloadType.CONTROL_FRAME) {
                frames.add(DefaultProtocol.encodeControlFrame(snapshot.frame, sequence))
                continue
            }
            val rawSource = when (rule.source) {
                MappingSource.LEFT_X -> snapshot.frame.leftX.toFloat()
                MappingSource.LEFT_Y -> snapshot.frame.leftY.toFloat()
                MappingSource.RIGHT_X -> snapshot.frame.rightX.toFloat()
                MappingSource.RIGHT_Y -> snapshot.frame.rightY.toFloat()
                MappingSource.DPAD -> if (snapshot.frame.dpad and (1 shl rule.buttonIndex) != 0) 1f else 0f
                MappingSource.BUTTON -> if (snapshot.frame.buttons and (1 shl rule.buttonIndex) != 0) 1f else 0f
                MappingSource.CONTROL_FRAME -> 0f
            }
            val sourceValue = applyDeadZone(rawSource, rule)
            if (rule.trigger == TriggerMode.ON_PRESS && sourceValue <= 0f) continue
            frames.add(
                ProtocolFrame(
                    version = DefaultProtocol.VERSION,
                    sequence = sequence,
                    command = rule.command,
                    payload = encodePayload(rule, sourceValue),
                ),
            )
        }
        return frames
    }

    private fun encodePayload(rule: MappingRule, sourceValue: Float): ByteArray {
        val scaled = scale(sourceValue, rule)
        return when (rule.payloadType) {
            PayloadType.INT16 -> int16(scaled)
            PayloadType.UINT16 -> uint16(scaled)
            PayloadType.INT8 -> byteArrayOf(scaled.coerceIn(-128, 127).toByte())
            PayloadType.UINT8 -> byteArrayOf(scaled.coerceIn(0, 255).toByte())
            PayloadType.BOOL -> byteArrayOf(if (sourceValue > 0f) 1 else 0)
            PayloadType.CONTROL_FRAME -> ByteArray(0)
        }
    }

    private fun applyDeadZone(value: Float, rule: MappingRule): Float {
        val deadZone = rule.deadZone
        val isAxis = rule.source == MappingSource.LEFT_X || rule.source == MappingSource.LEFT_Y ||
            rule.source == MappingSource.RIGHT_X || rule.source == MappingSource.RIGHT_Y
        if (!isAxis || deadZone <= 0f || value == 0f) return value
        val magnitude = kotlin.math.abs(value)
        val threshold = deadZone * 1000f
        if (magnitude <= threshold) return 0f
        val rescaled = ((magnitude - threshold) / (1f - deadZone)).coerceIn(0f, 1000f)
        return if (value < 0f) -rescaled else rescaled
    }

    private fun scale(value: Float, rule: MappingRule): Int {
        val inverted = if (rule.invert) -value else value
        val ratio = ((inverted - rule.inputMin) / (rule.inputMax - rule.inputMin)).coerceIn(0f, 1f)
        val span = (rule.outputMax - rule.outputMin).toFloat()
        return (rule.outputMin + ratio * span).toInt()
    }

    private fun int16(value: Int): ByteArray {
        val v = value.coerceIn(-32768, 32767)
        return byteArrayOf((v and 0xFF).toByte(), ((v shr 8) and 0xFF).toByte())
    }

    private fun uint16(value: Int): ByteArray {
        val v = value.coerceIn(0, 65535)
        return byteArrayOf((v and 0xFF).toByte(), ((v shr 8) and 0xFF).toByte())
    }
}
