package com.buc.protocol.console

import com.buc.protocol.profile.ProtocolConfig
import com.buc.protocol.protocol.LineEnding
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConsoleCommandTest {

    private val asciiProtocol = ProtocolConfig(asciiLineEnding = LineEnding.LF)

    @Test
    fun ascii_command_appends_configured_line_ending() {
        val command = ConsoleCommand(id = "p", name = "PING", content = "PING", appendLineEnding = true)
        val result = command.encode(asciiProtocol)
        assertTrue(result is ConsoleEncodeResult.Success)
        assertArrayEquals("PING\n".toByteArray(), (result as ConsoleEncodeResult.Success).bytes)
    }

    @Test
    fun ascii_command_can_skip_line_ending() {
        val command = ConsoleCommand(id = "p", name = "PING", content = "PING", appendLineEnding = false)
        val result = command.encode(asciiProtocol) as ConsoleEncodeResult.Success
        assertArrayEquals("PING".toByteArray(), result.bytes)
    }

    @Test
    fun hex_command_parses_separators_and_keeps_bytes() {
        val command = ConsoleCommand(
            id = "hb",
            name = "心跳",
            content = "AA 55 01 07 00 01 00 00 E5 CA",
            format = ConsoleCommandFormat.HEX,
            appendLineEnding = false,
        )
        val result = command.encode(asciiProtocol) as ConsoleEncodeResult.Success
        assertEquals(10, result.bytes.size)
        assertEquals(0xAA, result.bytes[0].toInt() and 0xFF)
        assertEquals(0xCA, result.bytes[9].toInt() and 0xFF)
    }

    @Test
    fun invalid_hex_returns_failure_message() {
        val command = ConsoleCommand(id = "bad", name = "bad", content = "AA5", format = ConsoleCommandFormat.HEX)
        val result = command.encode(asciiProtocol)
        assertTrue(result is ConsoleEncodeResult.Failure)
        assertTrue((result as ConsoleEncodeResult.Failure).message.contains("HEX"))
    }

    @Test
    fun sanitized_clamps_name_interval_and_category() {
        val command = ConsoleCommand(
            id = "x",
            name = "  ",
            content = "PING",
            intervalMs = 999_999,
            category = "",
        ).sanitized()
        assertEquals("未命名指令", command.name)
        assertEquals(60_000, command.intervalMs)
        assertEquals(ConsoleCommand.DEFAULT_CATEGORY, command.category)
    }

    @Test
    fun default_commands_cover_esp32_bridge() {
        val ids = ConsoleCommand.defaults().map { it.name }
        assertTrue(ids.contains("PING"))
        assertTrue(ids.contains("STOP 停止"))
        assertTrue(ids.contains("心跳帧 (HEX)"))
        assertEquals(2, ConsoleCommand.defaults().count { it.category == "安全" })
    }
}
