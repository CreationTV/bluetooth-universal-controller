package com.buc.protocol.protocol

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Crc16Test {

    @Test
    fun modbus_check_vector_matches_reference() {
        // The canonical CRC-16/MODBUS check value for "123456789" is 0x4B37.
        val crc = Crc16.modbus("123456789".toByteArray(Charsets.US_ASCII))
        assertEquals(0x4B37, crc)
    }

    @Test
    fun crc_is_transmitted_little_endian() {
        val bytes = Crc16.toBytes(0x4B37)
        assertArrayEquals(byteArrayOf(0x37, 0x4B), bytes)
    }

    @Test
    fun offset_and_length_are_respected() {
        val data = byteArrayOf(0x00, 0x01, 0x02, 0x03)
        val first = Crc16.modbus(data, offset = 0, length = 2)
        val second = Crc16.modbus(data, offset = 2, length = 2)
        assertEquals(Crc16.modbus(byteArrayOf(0x00, 0x01)), first)
        assertEquals(Crc16.modbus(byteArrayOf(0x02, 0x03)), second)
    }

    @Test(expected = IllegalArgumentException::class)
    fun invalid_range_is_rejected() {
        Crc16.modbus(byteArrayOf(1, 2), offset = 1, length = 5)
    }
}

class FrameCodecTest {

    private val frame = ProtocolFrame(
        version = FrameCodec.PROTOCOL_VERSION,
        sequence = 0x1234,
        command = DefaultProtocol.CMD_CONTROL_FRAME,
        payload = byteArrayOf(1, 2, 3, 4),
    )

    @Test
    fun encode_decode_round_trip() {
        val encoded = FrameCodec.encode(frame)
        assertEquals(10 + 4, encoded.size)
        assertEquals(0xAA.toByte(), encoded[0])
        assertEquals(0x55.toByte(), encoded[1])
        assertEquals(0x34.toByte(), encoded[3])
        assertEquals(0x12.toByte(), encoded[4])

        val decoded = FrameCodec.decode(encoded)
        assertTrue(decoded is FrameDecodeResult.Success)
        assertEquals(frame, (decoded as FrameDecodeResult.Success).frame)
    }

    @Test
    fun corrupted_crc_is_reported() {
        val encoded = FrameCodec.encode(frame)
        encoded[encoded.size - 1] = (encoded[encoded.size - 1].toInt() xor 0xFF).toByte()
        val decoded = FrameCodec.decode(encoded)
        assertTrue(decoded is FrameDecodeResult.Failure)
        assertTrue((decoded as FrameDecodeResult.Failure).reason.contains("CRC"))
    }

    @Test
    fun wrong_header_is_reported() {
        val encoded = FrameCodec.encode(frame)
        encoded[0] = 0x00
        assertTrue(FrameCodec.decode(encoded) is FrameDecodeResult.Failure)
    }

    @Test
    fun truncated_and_padded_inputs_fail() {
        val encoded = FrameCodec.encode(frame)
        assertTrue(FrameCodec.decode(encoded.copyOfRange(0, encoded.size - 1)) is FrameDecodeResult.Failure)
        assertTrue(FrameCodec.decode(encoded + 0x00) is FrameDecodeResult.Failure)
        assertTrue(FrameCodec.decode(ByteArray(3)) is FrameDecodeResult.Failure)
    }

    @Test
    fun empty_payload_is_valid() {
        val heartbeat = DefaultProtocol.encodeHeartbeat(7)
        val encoded = FrameCodec.encode(heartbeat)
        assertEquals(FrameCodec.OVERHEAD, encoded.size)
        val decoded = FrameCodec.decode(encoded) as FrameDecodeResult.Success
        assertEquals(0, decoded.frame.payload.size)
        assertEquals(DefaultProtocol.CMD_HEARTBEAT, decoded.frame.command)
    }
}
