package com.buc.protocol.macro

import com.buc.protocol.console.ConsoleCommand
import com.buc.protocol.console.ConsoleCommandFormat
import com.buc.protocol.model.SendResult
import com.buc.protocol.profile.ProtocolConfig
import com.buc.protocol.profile.ProtocolMode
import com.buc.protocol.protocol.FrameCodec
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MacroRunnerTest {

    private class RecordingSink(private val failOn: Byte = -1) : MacroSink {
        val sent = mutableListOf<ByteArray>()

        override suspend fun send(bytes: ByteArray): SendResult {
            if (bytes.isNotEmpty() && bytes.first() == failOn) {
                return SendResult.Failure("测试失败")
            }
            sent += bytes
            return SendResult.Success
        }
    }

    private val protocol = ProtocolConfig.DEFAULT
    private val commands = listOf(
        ConsoleCommand(
            id = "ping",
            name = "PING",
            content = "PING",
            format = ConsoleCommandFormat.ASCII,
            appendLineEnding = true,
        ),
        ConsoleCommand(
            id = "led-on",
            name = "LED 开",
            content = "01 01",
            format = ConsoleCommandFormat.HEX,
            appendLineEnding = false,
        ),
    )

    private fun runner(sink: MacroSink, protocolProvider: () -> ProtocolConfig = { protocol }): MacroRunner =
        MacroRunner(
            sink = sink,
            protocolProvider = protocolProvider,
            commandLookup = { id -> commands.firstOrNull { it.id == id } },
        )

    @Test
    fun sends_console_commands_with_protocol_encoding() = runTest {
        val sink = RecordingSink()
        val macro = Macro(
            id = "m1",
            name = "开灯",
            steps = listOf(
                MacroStep(id = "a", type = MacroStepType.SEND_COMMAND, commandId = "ping"),
                MacroStep(id = "b", type = MacroStepType.SEND_COMMAND, commandId = "led-on"),
            ),
        )
        val result = runner(sink).run(macro)
        assertEquals(2, result.sent)
        assertEquals(0, result.failed)
        assertEquals("PING\n", String(sink.sent[0]))
        assertEquals(listOf<Byte>(0x01, 0x01), sink.sent[1].toList())
    }

    @Test
    fun raw_hex_and_delay_steps_are_executed() = runTest {
        val sink = RecordingSink()
        val macro = Macro(
            steps = listOf(
                MacroStep(id = "a", type = MacroStepType.RAW_BYTES, rawHex = "AA 55 01", delayBeforeMs = 10),
                MacroStep(id = "b", type = MacroStepType.DELAY, delayBeforeMs = 5),
            ),
        )
        val result = runner(sink).run(macro)
        assertEquals(1, result.sent)
        assertEquals(listOf<Byte>(0xAA.toByte(), 0x55, 0x01), sink.sent.single().toList())
    }

    @Test
    fun loops_repeat_the_whole_sequence() = runTest {
        val sink = RecordingSink()
        val macro = Macro(
            steps = listOf(MacroStep(type = MacroStepType.RAW_BYTES, rawHex = "0F")),
            loopCount = 3,
            loopDelayMs = 1,
        )
        val result = runner(sink).run(macro)
        assertEquals(3, result.sent)
        assertTrue(sink.sent.all { it.toList() == listOf<Byte>(0x0F) })
    }

    @Test
    fun missing_command_is_counted_as_failure() = runTest {
        val sink = RecordingSink()
        val macro = Macro(steps = listOf(MacroStep(type = MacroStepType.SEND_COMMAND, commandId = "nope")))
        val result = runner(sink).run(macro)
        assertEquals(1, result.failed)
        assertTrue(result.errors.single().contains("找不到指令"))
    }

    @Test
    fun invalid_hex_is_reported() = runTest {
        val sink = RecordingSink()
        val macro = Macro(steps = listOf(MacroStep(type = MacroStepType.RAW_BYTES, rawHex = "ZZ")))
        val result = runner(sink).run(macro)
        assertEquals(1, result.failed)
        assertTrue(result.errors.single().contains("HEX 无效"))
    }

    @Test
    fun control_frame_step_uses_binary_encoder() = runTest {
        val sink = RecordingSink()
        val macro = Macro(
            steps = listOf(
                MacroStep(type = MacroStepType.CONTROL_FRAME, leftX = 1000, rightY = -1000, buttons = 0x5),
            ),
        )
        val result = runner(sink).run(macro)
        assertEquals(1, result.sent)
        val frame = FrameCodec.decode(sink.sent.single())
        assertTrue(frame is com.buc.protocol.protocol.FrameDecodeResult.Success)
        val decoded = (frame as com.buc.protocol.protocol.FrameDecodeResult.Success).frame
        assertEquals(0x10, decoded.command)
        val control = com.buc.protocol.protocol.DefaultProtocol.decodeControlPayload(decoded.payload)
        assertNotNull(control)
        assertEquals(1000, control!!.leftX)
        assertEquals(-1000, control.rightY)
    }

    @Test
    fun ascii_protocol_changes_command_encoding() = runTest {
        val sink = RecordingSink()
        val macro = Macro(steps = listOf(MacroStep(type = MacroStepType.RAW_BYTES, rawHex = "41 42")))
        runner(sink) { ProtocolConfig(mode = ProtocolMode.ASCII) }.run(macro)
        assertEquals(listOf<Byte>(0x41, 0x42), sink.sent.single().toList())
    }

    @Test
    fun empty_macro_returns_error() = runTest {
        val sink = RecordingSink()
        val result = runner(sink).run(Macro())
        assertEquals(0, result.total)
        assertTrue(result.errors.isNotEmpty())
    }

    @Test
    fun sanitize_clamps_loop_and_delays() {
        val macro = Macro(loopCount = 9999, loopDelayMs = 999_999, steps = listOf(MacroStep(delayBeforeMs = -5)))
        val safe = macro.sanitized()
        assertEquals(100, safe.loopCount)
        assertEquals(60_000, safe.loopDelayMs)
        assertEquals(0, safe.steps.single().delayBeforeMs)
    }
}
