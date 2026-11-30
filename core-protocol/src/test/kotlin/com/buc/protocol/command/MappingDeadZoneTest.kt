package com.buc.protocol.command

import com.buc.protocol.control.ControlState
import org.junit.Assert.assertEquals
import org.junit.Test

class MappingDeadZoneTest {

    private val rule = MappingRule(
        id = "left-x-servo",
        name = "左摇杆 X",
        source = MappingSource.LEFT_X,
        payloadType = PayloadType.INT16,
        command = 0x20,
        inputMin = -1000f,
        inputMax = 1000f,
        outputMin = -1000,
        outputMax = 1000,
        deadZone = 0.2f,
    )

    private fun leftXPayload(value: Int): Int {
        val state = ControlState()
        state.setLeftStick(value, 0)
        val mapping = CommandMapping(rules = listOf(rule))
        val frame = CommandMapper(mapping).frames(state.current(), sequence = 1).single()
        val low = frame.payload[0].toInt() and 0xFF
        val high = frame.payload[1].toInt() and 0xFF
        return (low or (high shl 8)).toShort().toInt()
    }

    @Test
    fun inside_dead_zone_outputs_zero() {
        assertEquals(0, leftXPayload(100))
        assertEquals(0, leftXPayload(-150))
        assertEquals(0, leftXPayload(0))
    }

    @Test
    fun outside_dead_zone_rescales_to_full_range() {
        assertEquals(375, leftXPayload(500))
        assertEquals(-375, leftXPayload(-500))
        assertEquals(1000, leftXPayload(1000))
        assertEquals(-1000, leftXPayload(-1000))
    }
}
