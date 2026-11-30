package com.buc.bluetooth.transport

import com.buc.protocol.model.ConnectionConfig
import com.buc.protocol.model.ConnectionState
import com.buc.protocol.model.SendResult
import com.buc.protocol.model.TransportType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicLong

/**
 * Loopback transport used for development, automated tests and demos when no real
 * hardware is available (spec §19).
 *
 * It behaves like a real link: bytes pass through the same [send] path, arrive as
 * [incomingData], and connection state transitions are observable. With [echo] enabled
 * the peripheral answers every write, which exercises the receive path end to end.
 */
class MockTransport(
    scope: CoroutineScope,
    private val echo: Boolean = true,
    private val latencyMs: Long = 0L,
    private val maxWriteSize: Int = 244,
) : AbstractTransport(scope) {

    override val transportType: TransportType = TransportType.MOCK

    private val sentBytesTotal = AtomicLong(0)
    private val receivedBytesTotal = AtomicLong(0)
    private val sentHistory = CopyOnWriteArrayList<ByteArray>()

    override suspend fun connect(config: ConnectionConfig) {
        setState(ConnectionState.CONNECTING)
        if (latencyMs > 0) delay(latencyMs)
        setState(ConnectionState.CONNECTED)
    }

    override suspend fun disconnect() {
        setState(ConnectionState.DISCONNECTING)
        if (latencyMs > 0) delay(latencyMs)
        setState(ConnectionState.DISCONNECTED)
    }

    override suspend fun send(data: ByteArray): SendResult {
        if (!isConnected) return SendResult.Failure("Mock 设备未连接")
        if (data.isEmpty()) return SendResult.Failure("发送内容为空")
        if (latencyMs > 0) delay(latencyMs)
        sentBytesTotal.addAndGet(data.size.toLong())
        sentHistory.add(data.copyOf())
        if (echo) {
            scope.launch {
                if (latencyMs > 0) delay(latencyMs)
                receivedBytesTotal.addAndGet(data.size.toLong())
                emitIncoming(data.copyOf())
            }
        }
        return SendResult.Success
    }

    override fun maxWriteSize(): Int = maxWriteSize

    val sentBytes: Long get() = sentBytesTotal.get()

    val receivedBytes: Long get() = receivedBytesTotal.get()

    /** Snapshot of every payload the transport accepted, in order. */
    fun sentPackets(): List<ByteArray> = sentHistory.map { it.copyOf() }

    fun clearHistory() = sentHistory.clear()
}
