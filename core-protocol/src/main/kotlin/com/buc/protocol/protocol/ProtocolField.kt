package com.buc.protocol.protocol

import kotlinx.serialization.Serializable

/**
 * Field types understood by the advanced protocol editor (M3 §21 item 3).
 *
 * The type fixes the byte width; the offset is relative to the payload start (the bytes
 * between the length field and the CRC of the default frame).
 */
@Serializable
enum class ProtocolFieldType(val label: String, val size: Int) {
    INT8("int8", 1),
    UINT8("uint8", 1),
    BOOL("bool", 1),
    INT16_LE("int16 LE", 2),
    UINT16_LE("uint16 LE", 2),
    INT32_LE("int32 LE", 4),
    UINT32_LE("uint32 LE", 4),
    FLOAT32_LE("float32 LE", 4),
}

/**
 * One named field inside a payload.
 *
 * @param scale multiplying factor applied to the raw value (`value = raw * scale + bias`).
 * @param bias additive offset, e.g. 0.1 for a temperature sensor reporting tenths.
 */
@Serializable
data class ProtocolField(
    val name: String = "字段",
    val type: ProtocolFieldType = ProtocolFieldType.INT16_LE,
    val offset: Int = 0,
    val scale: Float = 1f,
    val bias: Float = 0f,
    val unit: String = "",
) {
    fun sanitized(): ProtocolField = copy(
        name = name.trim().ifBlank { "字段" }.take(24),
        offset = offset.coerceIn(0, 4095),
        scale = if (scale == 0f) 1f else scale,
        bias = if (bias.isNaN() || bias.isInfinite()) 0f else bias,
        unit = unit.trim().take(8),
    )
}

/** A decoded field value; [raw] is the on-wire number before scale/bias. */
data class ParsedField(
    val name: String,
    val raw: Double,
    val value: Double,
    val unit: String,
)

/** Decodes [fields] out of one payload; fields that do not fit are skipped. */
object ProtocolFieldParser {

    fun parse(payload: ByteArray, fields: List<ProtocolField>): List<ParsedField> =
        fields.mapNotNull { field -> parseOne(payload, field.sanitized()) }

    private fun parseOne(payload: ByteArray, field: ProtocolField): ParsedField? {
        val raw: Double = when (field.type) {
            ProtocolFieldType.INT8 -> PayloadNumbers.int8(payload, field.offset)?.toDouble()
            ProtocolFieldType.UINT8 -> PayloadNumbers.uint8(payload, field.offset)?.toDouble()
            ProtocolFieldType.BOOL -> PayloadNumbers.uint8(payload, field.offset)?.let { if (it != 0) 1.0 else 0.0 }
            ProtocolFieldType.INT16_LE -> PayloadNumbers.int16Le(payload, field.offset)?.toDouble()
            ProtocolFieldType.UINT16_LE -> PayloadNumbers.uint16Le(payload, field.offset)?.toDouble()
            ProtocolFieldType.INT32_LE -> PayloadNumbers.int32Le(payload, field.offset)?.toDouble()
            ProtocolFieldType.UINT32_LE -> PayloadNumbers.uint32Le(payload, field.offset)?.toDouble()
            ProtocolFieldType.FLOAT32_LE -> PayloadNumbers.float32Le(payload, field.offset)?.toDouble()
        } ?: return null
        val value = raw * field.scale + field.bias
        return ParsedField(field.name, raw, value, field.unit)
    }

    /** Formats a parsed value for the monitor: integers stay integral, floats get 3 decimals. */
    fun format(value: Double): String {
        if (value.isNaN() || value.isInfinite()) return "—"
        val rounded = kotlin.math.round(value)
        return if (kotlin.math.abs(value - rounded) < 1e-6) rounded.toLong().toString()
        else String.format(java.util.Locale.US, "%.3f", value)
    }

    /** Human readable `AA 55 …` hex dump used next to the decoded fields. */
    fun hexDump(payload: ByteArray, limit: Int = 64): String {
        val slice = if (payload.size <= limit) payload else payload.copyOf(limit)
        return HexCodec.formatCompact(slice) + if (payload.size > limit) " …" else ""
    }
}
