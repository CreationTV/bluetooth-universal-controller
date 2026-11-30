package com.buc.protocol.protocol

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PacketAssemblerTest {

    private val assembler = PacketAssembler()

    private fun frame(sequence: Int, payload: ByteArray = byteArrayOf(1, 2, 3)): ByteArray =
        FrameCodec.encode(
            ProtocolFrame(
                version = FrameCodec.PROTOCOL_VERSION,
                sequence = sequence,
                command = DefaultProtocol.CMD_CONTROL_FRAME,
                payload = payload,
            ),
        )

    @Test
    fun two_frames_in_one_chunk() {
        val data = frame(1) + frame(2)
        val frames = assembler.feed(data)
        assertEquals(2, frames.size)
        assertEquals(1, frames[0].sequence)
        assertEquals(2, frames[1].sequence)
        assertEquals(2, assembler.framesDecoded)
        assertEquals(0, assembler.pendingSize)
    }

    @Test
    fun frame_split_across_chunks_is_reassembled() {
        val data = frame(42)
        var frames = assembler.feed(data.copyOfRange(0, 3))
        assertEquals(0, frames.size)
        frames = assembler.feed(data.copyOfRange(3, 7))
        assertEquals(0, frames.size)
        frames = assembler.feed(data.copyOfRange(7, data.size))
        assertEquals(1, frames.size)
        assertEquals(42, frames[0].sequence)
    }

    @Test
    fun garbage_before_header_is_dropped() {
        val garbage = byteArrayOf(0x00, 0x11, 0x22, 0x55, 0x33)
        val frames = assembler.feed(garbage + frame(9))
        assertEquals(1, frames.size)
        assertEquals(9, frames[0].sequence)
        assertTrue(assembler.droppedBytes >= garbage.size)
    }

    @Test
    fun trailing_header_byte_is_kept_for_the_next_chunk() {
        val data = frame(5)
        val frames = assembler.feed(data.copyOfRange(0, data.size) + byteArrayOf(0xAA.toByte()))
        assertEquals(1, frames.size)
        assertEquals(1, assembler.pendingSize)
        assertArrayEquals(byteArrayOf(0xAA.toByte()), assembler.pendingBytes())
    }

    @Test
    fun corrupted_frame_does_not_swallow_the_next_one() {
        val broken = frame(1).also { it[it.size - 1] = (it[it.size - 1].toInt() xor 0x7F).toByte() }
        val valid = frame(2)
        val frames = assembler.feed(broken + valid)
        assertEquals(1, frames.size)
        assertEquals(2, frames[0].sequence)
        assertEquals(1, assembler.crcErrors)
    }

    @Test
    fun oversized_length_field_is_treated_as_false_header() {
        val fake = byteArrayOf(
            0xAA.toByte(), 0x55.toByte(), 0x01, 0x00, 0x00, 0x10,
            0xFF.toByte(), 0x7F, // length 32767 > 4096
            0x00, 0x00,
        )
        val frames = assembler.feed(fake + frame(3))
        assertEquals(1, frames.size)
        assertEquals(3, frames[0].sequence)
        assertTrue(assembler.lengthErrors >= 1)
    }

    @Test
    fun reset_clears_pending_bytes_but_not_statistics_until_reset_statistics() {
        assembler.feed(byteArrayOf(0xAA.toByte()))
        assertEquals(1, assembler.pendingSize)
        assembler.reset()
        assertEquals(0, assembler.pendingSize)
        assembler.resetStatistics()
        assertEquals(0, assembler.droppedBytes)
        assertEquals(0, assembler.framesDecoded)
    }

    @Test
    fun many_frames_in_one_chunk_are_all_decoded() {
        var data = ByteArray(0)
        repeat(64) { data += frame(it) }
        val frames = assembler.feed(data)
        assertEquals(64, frames.size)
        assertEquals(63, frames.last().sequence)
    }
}

class CodecTest {

    @Test
    fun hex_parse_accepts_separated_and_compact_input() {
        val a = HexCodec.parse("AA 55 01") as HexParseResult.Success
        val b = HexCodec.parse("aa5501") as HexParseResult.Success
        assertArrayEquals(byteArrayOf(0xAA.toByte(), 0x55, 0x01), a.bytes)
        assertArrayEquals(a.bytes, b.bytes)
        assertEquals("AA 55 01", HexCodec.format(a.bytes))
        assertEquals("AA5501", HexCodec.formatCompact(a.bytes))
    }

    @Test
    fun hex_parse_rejects_odd_and_illegal_input() {
        assertTrue(HexCodec.parse("AAA") is HexParseResult.Invalid)
        assertTrue(HexCodec.parse("ZZ") is HexParseResult.Invalid)
        assertTrue(HexCodec.parse("   ") is HexParseResult.Invalid)
    }

    @Test
    fun ascii_encode_appends_line_ending() {
        assertArrayEquals("abc".toByteArray(), AsciiCodec.encode("abc", LineEnding.NONE))
        assertArrayEquals("abc\n".toByteArray(), AsciiCodec.encode("abc", LineEnding.LF))
        assertArrayEquals("abc\r\n".toByteArray(), AsciiCodec.encode("abc", LineEnding.CRLF))
    }

    @Test
    fun ascii_display_escapes_control_characters() {
        val text = AsciiCodec.toDisplayString(byteArrayOf(0x41, 0x0A, 0x00, 0x42))
        assertEquals("A\\n\\x00B", text)
    }

    @Test
    fun ascii_decode_keeps_utf8() {
        val bytes = AsciiCodec.encode("中文 ok")
        assertEquals("中文 ok", AsciiCodec.decode(bytes))
    }

    @Test
    fun sanitize_for_display_replaces_control_chars() {
        assertEquals("ab", AsciiCodec.sanitizeForDisplay("\u0001ab\u0002"))
    }
}
