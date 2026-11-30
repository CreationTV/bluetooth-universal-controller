package com.buc.bluetooth.comm

import com.buc.bluetooth.control.ControlScheduler
import com.buc.bluetooth.transport.MockTransport
import com.buc.protocol.command.CommandMapping
import com.buc.protocol.control.ControlMode
import com.buc.protocol.control.ControlState
import com.buc.protocol.model.ConnectionConfig
import com.buc.protocol.model.TransportType
import com.buc.protocol.profile.ProtocolConfig
import com.buc.protocol.protocol.DefaultProtocol
import com.buc.protocol.protocol.FrameCodec
import com.buc.protocol.protocol.FrameDecodeResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * End-to-end check of the periodic control path (spec §10.3): state change -> mapper ->
 * frame codec -> DataSender -> transport. Uses the virtual clock, so 30 Hz ticks cost
 * no real time.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ControlSchedulerTest {

    private suspend fun senderOverMock(scope: kotlinx.coroutines.CoroutineScope): Pair<DataSender, MockTransport> {
        val transport = MockTransport(scope, echo = false)
        transport.connect(ConnectionConfig("MOCK-CTRL", TransportType.MOCK))
        val sender = DataSender(scope, transportProvider = { transport })
        sender.start()
        return sender to transport
    }

    @Test
    fun sends_a_control_frame_for_the_first_state_change() = runTest {
        val (sender, transport) = senderOverMock(this)
        val state = ControlState()
        val scheduler = ControlScheduler(
            scope = this,
            state = state,
            sender = sender,
            configProvider = { ProtocolConfig.DEFAULT },
            initialMapping = CommandMapping.DEFAULT,
        )
        scheduler.start()
        state.setMode(ControlMode.GAMEPAD)
        state.setLeftStick(1000, -1000)
        runCurrent()
        advanceTimeBy(40)
        runCurrent()
        scheduler.stop()
        sender.stop()

        val packets = transport.sentPackets()
        assertTrue("至少应发送一帧控制帧", packets.isNotEmpty())
        val decoded = FrameCodec.decode(packets.first())
        assertTrue(decoded is FrameDecodeResult.Success)
        val frame = (decoded as FrameDecodeResult.Success).frame
        assertEquals(DefaultProtocol.CMD_CONTROL_FRAME, frame.command)
        val control = DefaultProtocol.decodeControlPayload(frame.payload)
        assertEquals(1000, control!!.leftX)
        assertEquals(-1000, control.leftY)
        assertTrue(scheduler.framesSent.value >= 1)
    }

    @Test
    fun change_only_mode_stops_sending_when_state_is_stable() = runTest {
        val (sender, transport) = senderOverMock(this)
        val state = ControlState()
        val config = ProtocolConfig.DEFAULT.copy(changeOnlySending = true, heartbeatIntervalMs = 0)
        val scheduler = ControlScheduler(this, state, sender, { config }, CommandMapping.DEFAULT)
        scheduler.start()
        state.setMode(ControlMode.GAMEPAD)
        runCurrent()
        advanceTimeBy(40)
        runCurrent()
        val afterFirst = transport.sentPackets().size
        advanceTimeBy(200)
        runCurrent()
        val afterIdle = transport.sentPackets().size
        scheduler.stop()
        sender.stop()
        assertEquals("状态不变时不应继续发送", afterFirst, afterIdle)
    }

    @Test
    fun emergency_stop_changes_state_and_sends_stop_command() = runTest {
        val (sender, transport) = senderOverMock(this)
        val state = ControlState()
        val scheduler = ControlScheduler(this, state, sender, { ProtocolConfig.DEFAULT }, CommandMapping.DEFAULT)
        scheduler.start()
        state.setMode(ControlMode.GAMEPAD)
        state.setLeftStick(500, 500)
        runCurrent()
        advanceTimeBy(40)
        runCurrent()

        // Mirrors GamepadViewModel: latch the local state first, then emit the stop frame.
        state.setEmergencyStop(true)
        runCurrent()
        val before = transport.sentPackets().size
        scheduler.sendStop(reason = 3)
        runCurrent()
        val after = transport.sentPackets().size
        scheduler.stop()
        sender.stop()

        assertTrue(after > before)
        val last = FrameCodec.decode(transport.sentPackets().last())
        assertTrue(last is FrameDecodeResult.Success)
        val stopFrame = (last as FrameDecodeResult.Success).frame
        assertEquals(DefaultProtocol.CMD_STOP, stopFrame.command)
        assertEquals(3, stopFrame.payload[0].toInt())
        assertTrue(state.current().frame.emergencyStop)
    }
}
