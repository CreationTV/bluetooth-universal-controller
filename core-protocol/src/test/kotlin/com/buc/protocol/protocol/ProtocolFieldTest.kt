package com.buc.protocol.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtocolFieldTest {

    private fun bytes(vararg values: Int): ByteArray = ByteArray(values.size) { values[it].toByte() }

    @Test
    fun parses_signed_and_unsigned_integers() {
        val payload = bytes(0xFE, 0x18, 0x18, 0xFC, 0x7F) // -2, +24, -1000, 127
        val fields = listOf(
            ProtocolField(name = "a", type = ProtocolFieldType.INT8, offset = 0),
            ProtocolField(name = "b", type = ProtocolFieldType.UINT8, offset = 1),
            ProtocolField(name = "c", type = ProtocolFieldType.INT16_LE, offset = 2),
            ProtocolField(name = "d", type = ProtocolFieldType.UINT8, offset = 4),
        )
        val parsed = ProtocolFieldParser.parse(payload, fields)
        assertEquals(listOf(-2.0, 24.0, -1000.0, 127.0), parsed.map { it.raw })
    }

    @Test
    fun applies_scale_and_bias() {
        // 235 raw at offset 0 -> 23.5 °C
        val payload = bytes(0xEB, 0x00)
        val field = ProtocolField(
            name = "温度",
            type = ProtocolFieldType.UINT16_LE,
            offset = 0,
            scale = 0.1f,
            bias = 0f,
            unit = "°C",
        )
        val parsed = ProtocolFieldParser.parse(payload, listOf(field)).single()
        assertEquals(235.0, parsed.raw, 0.001)
        assertEquals(23.5, parsed.value, 0.001)
        assertEquals("°C", parsed.unit)
    }

    @Test
    fun decodes_float32_and_bool() {
        val payload = bytes(0x00, 0x00, 0xC0, 0x3F, 0x01) // 1.5f, true
        val fields = listOf(
            ProtocolField(name = "f", type = ProtocolFieldType.FLOAT32_LE, offset = 0),
            ProtocolField(name = "flag", type = ProtocolFieldType.BOOL, offset = 4),
        )
        val parsed = ProtocolFieldParser.parse(payload, fields)
        assertEquals(1.5, parsed[0].value, 0.0001)
        assertEquals(1.0, parsed[1].value, 0.0001)
    }

    @Test
    fun skips_fields_outside_payload() {
        val payload = bytes(0x01, 0x02)
        val fields = listOf(
            ProtocolField(name = "ok", type = ProtocolFieldType.INT16_LE, offset = 0),
            ProtocolField(name = "past-end", type = ProtocolFieldType.INT32_LE, offset = 2),
        )
        val parsed = ProtocolFieldParser.parse(payload, fields)
        assertEquals(1, parsed.size)
        assertEquals("ok", parsed.single().name)
    }

    @Test
    fun sanitize_clamps_offset_and_fixes_zero_scale() {
        val field = ProtocolField(name = "  ", type = ProtocolFieldType.INT8, offset = -5, scale = 0f, unit = "°Celsius")
        val safe = field.sanitized()
        assertEquals(0, safe.offset)
        assertEquals(1f, safe.scale, 0.0001f)
        assertEquals("字段", safe.name)
        assertTrue(safe.unit.length <= 8)
    }

    @Test
    fun formats_values_for_display() {
        assertEquals("24", ProtocolFieldParser.format(24.0))
        assertEquals("23.500", ProtocolFieldParser.format(23.5))
        assertEquals("—", ProtocolFieldParser.format(Double.NaN))
    }

    @Test
    fun payload_numbers_are_little_endian() {
        val payload = bytes(0x01, 0x00, 0x00, 0x00)
        assertEquals(1, PayloadNumbers.uint16Le(payload, 0))
        assertEquals(1L, PayloadNumbers.uint32Le(payload, 0))
        assertEquals(null, PayloadNumbers.int16Le(payload, 5))
    }
}
