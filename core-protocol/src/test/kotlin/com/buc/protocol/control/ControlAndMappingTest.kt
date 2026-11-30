package com.buc.protocol.control

import com.buc.protocol.command.ButtonBits
import com.buc.protocol.command.CommandMapper
import com.buc.protocol.command.CommandMapping
import com.buc.protocol.command.MappingRule
import com.buc.protocol.command.MappingSource
import com.buc.protocol.command.PayloadType
import com.buc.protocol.command.TriggerMode
import com.buc.protocol.profile.DeviceProfile
import com.buc.protocol.protocol.DefaultProtocol
import com.buc.protocol.protocol.HexCodec
import com.buc.protocol.protocol.ProtocolFrame
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StickMathTest {

    @Test
    fun inside_dead_zone_is_zero() {
        assertEquals(0f, StickMath.applyDeadZone(0.05f, 0.1f), 0f)
        assertEquals(0f, StickMath.applyDeadZone(-0.1f, 0.1f), 0f)
    }

    @Test
    fun outside_dead_zone_is_rescaled_to_the_rim() {
        assertEquals(0f, StickMath.applyDeadZone(0.1f, 0.1f), 0.0001f)
        assertEquals(1f, StickMath.applyDeadZone(1f, 0.1f), 0.0001f)
        assertEquals(0.5f, StickMath.applyDeadZone(0.55f, 0.1f), 0.0001f)
        assertEquals(-0.5f, StickMath.applyDeadZone(-0.55f, 0.1f), 0.0001f)
    }

    @Test
    fun output_is_clamped_to_axis_scale() {
        assertEquals(0, StickMath.toOutput(0f))
        assertEquals(1000, StickMath.toOutput(1.7f))
        assertEquals(-1000, StickMath.toOutput(-3f))
        assertEquals(500, StickMath.toOutput(0.5f))
    }

    @Test
    fun min_output_is_respected_outside_the_centre() {
        assertEquals(120, StickMath.toOutput(0.001f, maxOutput = 1000, minOutput = 120))
        assertEquals(-120, StickMath.toOutput(-0.001f, maxOutput = 1000, minOutput = 120))
        assertEquals(0, StickMath.toOutput(0f, maxOutput = 1000, minOutput = 120))
    }

    @Test
    fun compute_axis_applies_inversion_and_config() {
        val config = JoystickConfig(deadZone = 0f, sensitivity = 1f)
        assertEquals(1000, StickMath.computeAxis(1f, inverted = false, config = config))
        assertEquals(-1000, StickMath.computeAxis(1f, inverted = true, config = config))
        assertEquals(0, StickMath.computeAxis(0.05f, inverted = false, config = JoystickConfig(deadZone = 0.1f)))
    }
}

class ControlStateTest {

    @Test
    fun sticks_buttons_and_dpad_are_merged_into_one_frame() {
        val state = ControlState(clock = { 42L })
        state.setLeftStick(500, -250)
        state.setRightStick(-1000, 1000)
        state.setButton(3, true)
        state.setDpad(ButtonBits.DPAD_UP or ButtonBits.DPAD_LEFT)

        val frame = state.current().frame
        assertEquals(500, frame.leftX)
        assertEquals(-250, frame.leftY)
        assertEquals(-1000, frame.rightX)
        assertEquals(1000, frame.rightY)
        assertTrue(ButtonBits.isSet(frame.buttons, 3))
        assertTrue(frame.dpadUp)
        assertTrue(frame.dpadLeft)
        assertFalse(frame.dpadDown)
    }

    @Test
    fun revision_increments_only_on_real_changes() {
        val state = ControlState()
        val before = state.current().revision
        state.setLeftStick(100, 0)
        val afterChange = state.current().revision
        assertTrue(afterChange > before)
        state.setLeftStick(100, 0)
        assertEquals(afterChange, state.current().revision)
    }

    @Test
    fun axis_values_are_clamped() {
        val state = ControlState()
        state.setLeftStick(5000, -5000)
        assertEquals(ControlFrame.AXIS_MAX, state.current().frame.leftX)
        assertEquals(ControlFrame.AXIS_MIN, state.current().frame.leftY)
    }

    @Test
    fun emergency_stop_latches_and_blocks_input_until_released() {
        val state = ControlState()
        state.setLeftStick(700, 0)
        state.setEmergencyStop(true)
        assertEquals(ControlMode.ESTOP, state.current().mode)
        assertTrue(state.current().frame.emergencyStop)
        assertEquals(0, state.current().frame.leftX)

        state.setLeftStick(900, 900)
        assertEquals(0, state.current().frame.leftX)

        state.setEmergencyStop(false)
        assertEquals(ControlMode.IDLE, state.current().mode)
        assertFalse(state.current().frame.emergencyStop)
        state.setLeftStick(900, 0)
        assertEquals(900, state.current().frame.leftX)
    }

    @Test
    fun reset_to_neutral_clears_everything() {
        val state = ControlState()
        state.setLeftStick(100, 200)
        state.setButton(1, true)
        state.resetToNeutral()
        assertTrue(state.current().frame.isNeutral())
        assertEquals(ControlMode.IDLE, state.current().mode)
    }
}

class CommandMapperTest {

    @Test
    fun default_mapping_emits_the_control_frame() {
        val state = ControlState()
        state.setLeftStick(400, -400)
        state.setButton(2, true)

        val frames = CommandMapper().frames(state.current(), sequence = 7)
        assertEquals(1, frames.size)
        assertEquals(DefaultProtocol.CMD_CONTROL_FRAME, frames[0].command)
        assertEquals(7, frames[0].sequence)
        assertEquals(DefaultProtocol.CONTROL_PAYLOAD_SIZE, frames[0].payload.size)

        val decoded = DefaultProtocol.decodeControlPayload(frames[0].payload)
        requireNotNull(decoded)
        assertEquals(400, decoded.leftX)
        assertEquals(-400, decoded.leftY)
        assertTrue(ButtonBits.isSet(decoded.buttons, 2))
    }

    @Test
    fun discrete_button_rule_only_fires_on_press_trigger() {
        val mapping = CommandMapping(
            id = "test",
            rules = listOf(
                MappingRule(
                    id = "a-button",
                    name = "A 键",
                    source = MappingSource.BUTTON,
                    buttonIndex = 0,
                    command = 0x21,
                    payloadType = PayloadType.INT8,
                    trigger = TriggerMode.ON_PRESS,
                ),
            ),
        )
        val state = ControlState()
        val mapper = CommandMapper(mapping)

        assertEquals(0, mapper.frames(state.current(), 1).size)

        state.setButton(0, true)
        val frames = mapper.frames(state.current(), 2)
        assertEquals(1, frames.size)
        assertEquals(0x21, frames[0].command)
        assertEquals(1, frames[0].payload[0].toInt())
    }

    @Test
    fun axis_mapping_scales_between_configured_ranges() {
        val mapping = CommandMapping(
            id = "axis",
            rules = listOf(
                MappingRule(
                    id = "left-x-uint8",
                    name = "左摇杆 X 映射 0..255",
                    source = MappingSource.LEFT_X,
                    command = 0x22,
                    payloadType = PayloadType.UINT8,
                    inputMin = -1000f,
                    inputMax = 1000f,
                    outputMin = 0,
                    outputMax = 255,
                ),
            ),
        )
        val state = ControlState()
        state.setLeftStick(0, 0)
        val mid = CommandMapper(mapping).frames(state.current(), 1).single()
        assertEquals(127, mid.payload[0].toInt() and 0xFF)

        state.setLeftStick(1000, 0)
        val max = CommandMapper(mapping).frames(state.current(), 2).single()
        assertEquals(255, max.payload[0].toInt() and 0xFF)
    }

    @Test
    fun disabled_rule_is_skipped() {
        val mapping = CommandMapping(
            rules = CommandMapping.DEFAULT_RULES.map { it.copy(enabled = false) },
        )
        assertEquals(0, CommandMapper(mapping).frames(ControlState().current(), 1).size)
    }
}

class DeviceProfileSerializationTest {

    private val json = Json { encodeDefaults = true }

    @Test
    fun default_profile_round_trips_through_json() {
        val profile = DeviceProfile.DEFAULT
        val encoded = json.encodeToString(DeviceProfile.serializer(), profile)
        val decoded = json.decodeFromString(DeviceProfile.serializer(), encoded)
        assertEquals(profile.id, decoded.id)
        assertEquals(profile.transportType, decoded.transportType)
        assertEquals(profile.layout.elements.size, decoded.layout.elements.size)
        assertEquals(profile.protocol.periodicIntervalMs, decoded.protocol.periodicIntervalMs)
        assertEquals(profile.mapping.rules.size, decoded.mapping.rules.size)
    }

    @Test
    fun ble_profile_round_trips_with_all_uuids() {
        val profile = DeviceProfile.BLE_NUS
        val decoded = json.decodeFromString(
            DeviceProfile.serializer(),
            json.encodeToString(DeviceProfile.serializer(), profile),
        )
        assertEquals(profile.serviceUuid, decoded.serviceUuid)
        assertEquals(profile.writeCharacteristicUuid, decoded.writeCharacteristicUuid)
        assertEquals(profile.notifyCharacteristicUuid, decoded.notifyCharacteristicUuid)
        assertEquals(profile.writeType, decoded.writeType)
    }

    @Test
    fun protocol_config_is_clamped_by_sanitize() {
        val config = DeviceProfile.DEFAULT.copy(
            protocol = DeviceProfile.DEFAULT.protocol.copy(periodicIntervalMs = 1, heartbeatIntervalMs = 999_999),
            name = "   ",
        ).sanitized()
        assertEquals(20, config.protocol.periodicIntervalMs)
        assertEquals(60_000, config.protocol.heartbeatIntervalMs)
        assertEquals("未命名设备", config.name)
    }
}

/** Sanity check that a hand written frame matches the documented example. */
class ProtocolFrameExampleTest {

    @Test
    fun control_frame_bytes_match_the_documented_layout() {
        val frame = ProtocolFrame(
            version = 1,
            sequence = 0x0102,
            command = DefaultProtocol.CMD_CONTROL_FRAME,
            payload = ByteArray(DefaultProtocol.CONTROL_PAYLOAD_SIZE),
        )
        val bytes = com.buc.protocol.protocol.FrameCodec.encode(frame)

        assertEquals(20, bytes.size)
        assertEquals(0xAA, bytes[0].toInt() and 0xFF)
        assertEquals(0x55, bytes[1].toInt() and 0xFF)
        assertEquals(1, bytes[2].toInt())
        assertEquals(0x02, bytes[3].toInt())
        assertEquals(0x01, bytes[4].toInt())
        assertEquals(DefaultProtocol.CMD_CONTROL_FRAME, bytes[5].toInt())
        assertEquals(10, bytes[6].toInt())
        assertEquals(0, bytes[7].toInt())

        val crc = com.buc.protocol.protocol.Crc16.modbus(bytes, offset = 2, length = 16)
        assertEquals(crc and 0xFF, bytes[18].toInt() and 0xFF)
        assertEquals((crc ushr 8) and 0xFF, bytes[19].toInt() and 0xFF)
        assertEquals(
            "AA55010201100A00" + "00000000000000000000" + HexCodec.formatCompact(bytes.copyOfRange(18, 20)),
            HexCodec.formatCompact(bytes),
        )
    }
}
