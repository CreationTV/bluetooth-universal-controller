package com.buc.protocol.protocol

import com.buc.protocol.control.ControlFrame
import com.buc.protocol.profile.ProtocolConfig
import com.buc.protocol.profile.ProtocolMode
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtocolEncoderTest {

    private val frame = ControlFrame(leftX = 1000, leftY = -1000, rightX = 500, rightY = 0, buttons = 0b101)

    @Test
    fun binary_default_matches_frame_codec() {
        val config = ProtocolConfig(mode = ProtocolMode.BINARY_DEFAULT)
        val bytes = ProtocolEncoder.encodeControl(frame, sequence = 7, config = config)
        val expected = FrameCodec.encode(DefaultProtocol.encodeControlFrame(frame, 7))
        assertArrayEquals(expected, bytes)
    }

    @Test
    fun ascii_mode_emits_comma_separated_values_with_line_ending() {
        val config = ProtocolConfig(mode = ProtocolMode.ASCII, asciiLineEnding = LineEnding.CRLF)
        val text = String(ProtocolEncoder.encodeControl(frame, sequence = 1, config = config))
        assertEquals("C,1000,-1000,500,0,5\r\n", text)
    }

    @Test
    fun ascii_heartbeat_and_stop_are_human_readable() {
        val config = ProtocolConfig(mode = ProtocolMode.ASCII, asciiLineEnding = LineEnding.LF)
        assertEquals("0x01,\n", String(ProtocolEncoder.encodeHeartbeat(1, config)))
        val stop = String(ProtocolEncoder.encodeStop(2, reason = 3, config = config))
        assertTrue(stop.startsWith("0x11,"))
    }

    @Test
    fun hex_mode_sends_raw_payload_without_framing() {
        val config = ProtocolConfig(mode = ProtocolMode.HEX)
        val bytes = ProtocolEncoder.encodeControl(frame, sequence = 1, config = config)
        assertEquals(DefaultProtocol.CONTROL_PAYLOAD_SIZE, bytes.size)
        assertArrayEquals(DefaultProtocol.controlPayload(frame), bytes)
        assertEquals(0, ProtocolEncoder.encodeHeartbeat(1, config).size)
    }

    @Test
    fun custom_binary_honours_header_and_crc() {
        val config = ProtocolConfig(mode = ProtocolMode.CUSTOM_BINARY, customHeaderHex = "55 AA", customIncludeCrc = true)
        val bytes = ProtocolEncoder.encodeControl(frame, sequence = 0x1234, config = config)
        assertEquals(0x55, bytes[0].toInt() and 0xFF)
        assertEquals(0xAA, bytes[1].toInt() and 0xFF)
        assertEquals(1, bytes[2].toInt()) // version
        assertEquals(0x34, bytes[3].toInt()) // seq low
        assertEquals(0x12, bytes[4].toInt()) // seq high
        assertEquals(DefaultProtocol.CMD_CONTROL_FRAME, bytes[5].toInt() and 0xFF)
        assertEquals(10, bytes[6].toInt())
        assertEquals(0, bytes[7].toInt())
        val crcOffset = bytes.size - 2
        val crc = Crc16.modbus(bytes, 2, crcOffset - 2)
        assertArrayEquals(Crc16.toBytes(crc), bytes.copyOfRange(crcOffset, bytes.size))
    }

    @Test
    fun custom_binary_without_crc_and_bad_header_falls_back_to_aa55() {
        val config = ProtocolConfig(mode = ProtocolMode.CUSTOM_BINARY, customHeaderHex = "zz", customIncludeCrc = false)
        val bytes = ProtocolEncoder.encodeControl(frame, sequence = 1, config = config)
        assertEquals(0xAA, bytes[0].toInt() and 0xFF)
        assertEquals(0x55, bytes[1].toInt() and 0xFF)
        assertEquals(2 + 1 + 2 + 1 + 2 + 10, bytes.size)
    }

    @Test
    fun ascii_control_values_keep_signs() {
        val config = ProtocolConfig(mode = ProtocolMode.ASCII)
        val text = String(ProtocolEncoder.encodeControl(ControlFrame.NEUTRAL, sequence = 0, config = config))
        assertTrue(text.startsWith("C,0,0,0,0,0"))
    }
}
