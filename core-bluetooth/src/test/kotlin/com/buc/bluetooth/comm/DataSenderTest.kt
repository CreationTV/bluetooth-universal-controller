package com.buc.bluetooth.comm

import com.buc.bluetooth.transport.AbstractTransport
import com.buc.bluetooth.transport.MockTransport
import com.buc.protocol.model.ConnectionConfig
import com.buc.protocol.model.ConnectionState
import com.buc.protocol.model.SendResult
import com.buc.protocol.model.TransportType
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests for the single send path (spec §7.1). They run on the JVM: [MockTransport] and
 * [DataSender] contain no Android types, so no emulator or Robolectric is needed.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DataSenderTest {

    @Test
    fun send_hands_bytes_to_transport_and_counts_them() = runTest {
        val transport = connectedMock(this)
        val sender = DataSender(this, transportProvider = { transport })
        sender.start()

        val result = sender.send(byteArrayOf(0x01, 0x02, 0x03))

        assertTrue(result is SendResult.Success)
        assertEquals(1, transport.sentPackets().size)
        assertEquals(3, transport.sentPackets().first().size)
        assertEquals(1, sender.stats.value.packetsSent)
        assertEquals(3, sender.stats.value.bytesSent)
        sender.stop()
    }

    @Test
    fun send_fails_without_connection() = runTest {
        val sender = DataSender(this, transportProvider = { null })
        sender.start()
        val result = sender.send(byteArrayOf(1))
        assertTrue(result is SendResult.Failure)
        sender.stop()
    }

    @Test
    fun send_fails_when_transport_is_disconnected() = runTest {
        val transport = MockTransport(this, echo = false) // never connected
        val sender = DataSender(this, transportProvider = { transport })
        sender.start()
        val result = sender.send(byteArrayOf(1))
        assertTrue(result is SendResult.Failure)
        assertEquals(ConnectionState.DISCONNECTED, transport.state.value)
        sender.stop()
    }

    @Test
    fun empty_payload_is_rejected() = runTest {
        val transport = connectedMock(this)
        val sender = DataSender(this, transportProvider = { transport })
        sender.start()
        val result = sender.send(ByteArray(0))
        assertTrue(result is SendResult.Failure)
        assertTrue(transport.sentPackets().isEmpty())
        sender.stop()
    }

    @Test
    fun control_packet_overtakes_queued_normal_packet() = runTest {
        val transport = GatedTransport(this)
        transport.connect(ConnectionConfig("MOCK-GATE", TransportType.MOCK))
        val sender = DataSender(this, transportProvider = { transport })
        sender.start()

        // First normal packet occupies the transport and blocks there.
        launch { sender.send(byteArrayOf(0x02), SendPriority.NORMAL) }
        runCurrent()
        assertEquals(1, transport.sent.size)

        // While it is blocked, a normal then a control packet queue up.
        launch { sender.send(byteArrayOf(0x02), SendPriority.NORMAL) }
        runCurrent()
        launch { sender.send(byteArrayOf(0x01), SendPriority.CONTROL) }
        runCurrent()

        transport.release()
        advanceUntilIdle()

        assertEquals(3, transport.sent.size)
        assertEquals(0x01.toByte(), transport.sent[1][0])
        assertEquals(0x02.toByte(), transport.sent[2][0])
        sender.stop()
    }

    private suspend fun connectedMock(scope: CoroutineScope): MockTransport {
        val transport = MockTransport(scope, echo = false)
        transport.connect(ConnectionConfig(deviceId = "MOCK-TEST", transportType = TransportType.MOCK))
        return transport
    }
}

/** Transport whose writes block until [release] is called, to observe queue ordering. */
private class GatedTransport(scope: CoroutineScope) : AbstractTransport(scope) {

    override val transportType: TransportType = TransportType.MOCK
    val sent = mutableListOf<ByteArray>()
    private val gate = CompletableDeferred<Unit>()

    fun release() = gate.complete(Unit)

    override suspend fun connect(config: ConnectionConfig) {
        setState(ConnectionState.CONNECTED)
    }

    override suspend fun disconnect() {
        setState(ConnectionState.DISCONNECTED)
    }

    override suspend fun send(data: ByteArray): SendResult {
        sent += data.copyOf()
        gate.await()
        return SendResult.Success
    }

    override fun maxWriteSize(): Int = 512
}
