package com.buc.bluetooth.comm

import com.buc.bluetooth.transport.BluetoothTransport
import com.buc.protocol.model.SendResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Outgoing packet priority (spec §7.1). */
enum class SendPriority { CONTROL, NORMAL }

/**
 * Single send path for the whole app (spec §7.1).
 *
 * Everything that writes to the transport goes through here so that:
 * - only one write is in flight at a time;
 * - control frames jump ahead of console text;
 * - byte / packet / failure counters are kept in one place.
 *
 * The queue is bounded: in NORMAL mode the oldest pending packet is dropped when the
 * backlog exceeds [MAX_QUEUE_SIZE], which keeps a stalled link from growing memory.
 */
class DataSender(
    private val scope: CoroutineScope,
    private val transportProvider: () -> BluetoothTransport?,
    private val logSink: (LogEntry) -> Unit = {},
) {

    private data class QueuedPacket(
        val data: ByteArray,
        val priority: SendPriority,
        val result: CompletableDeferred<SendResult>,
    )

    private val mutex = kotlinx.coroutines.sync.Mutex()
    private val controlQueue = ArrayDeque<QueuedPacket>()
    private val normalQueue = ArrayDeque<QueuedPacket>()
    private val signal = Channel<Unit>(Channel.CONFLATED)

    private val _stats = MutableStateFlow(CommunicationStats())
    val stats: StateFlow<CommunicationStats> = _stats.asStateFlow()

    private val rateWindow = RateWindow()

    private var pumpJob: Job? = null

    fun start() {
        if (pumpJob?.isActive == true) return
        pumpJob = scope.launch { pump() }
    }

    fun stop() {
        pumpJob?.cancel()
        pumpJob = null
        val failure = SendResult.Failure("发送队列已停止")
        synchronized(this) {
            controlQueue.forEach { it.result.complete(failure) }
            normalQueue.forEach { it.result.complete(failure) }
            controlQueue.clear()
            normalQueue.clear()
        }
    }

    /**
     * Drops every queued packet and completes its caller with [SendResult.Cancelled].
     *
     * Used when a link is closed or replaced: queued bytes belong to the old session and must
     * never be handed to a new transport (spec M5 U3, total roadmap T02).
     */
    fun cancelPending() {
        synchronized(this) {
            controlQueue.forEach { it.result.complete(SendResult.Cancelled) }
            normalQueue.forEach { it.result.complete(SendResult.Cancelled) }
            controlQueue.clear()
            normalQueue.clear()
        }
    }

    /** Enqueues [data] and suspends until it has been handed to the transport. */
    suspend fun send(data: ByteArray, priority: SendPriority = SendPriority.NORMAL): SendResult {        if (data.isEmpty()) return SendResult.Failure("发送内容为空")
        val transport = transportProvider() ?: return SendResult.Failure("未连接设备")
        if (transport.state.value != com.buc.protocol.model.ConnectionState.CONNECTED) {
            return SendResult.Failure("设备未连接")
        }
        val packet = QueuedPacket(data.copyOf(), priority, CompletableDeferred())
        synchronized(this) {
            val queue = if (priority == SendPriority.CONTROL) controlQueue else normalQueue
            if (queue.size >= MAX_QUEUE_SIZE) queue.removeFirst()
            queue.addLast(packet)
        }
        signal.trySend(Unit)
        return packet.result.await()
    }

    /** Fire-and-forget variant for periodic control frames. */
    fun offer(data: ByteArray, priority: SendPriority = SendPriority.CONTROL) {
        val transport = transportProvider() ?: return
        if (transport.state.value != com.buc.protocol.model.ConnectionState.CONNECTED) return
        val packet = QueuedPacket(data.copyOf(), priority, CompletableDeferred())
        synchronized(this) {
            val queue = if (priority == SendPriority.CONTROL) controlQueue else normalQueue
            if (queue.size >= MAX_QUEUE_SIZE) queue.removeFirst()
            queue.addLast(packet)
        }
        signal.trySend(Unit)
    }

    private suspend fun pump() {
        while (true) {
            signal.receive()
            while (true) {
                val next = synchronized(this) {
                    if (controlQueue.isNotEmpty()) controlQueue.removeFirst()
                    else normalQueue.removeFirstOrNull()
                } ?: break
                deliver(next)
            }
        }
    }

    private suspend fun deliver(packet: QueuedPacket) {
        val transport = transportProvider()
        if (transport == null) {
            recordFailure("未连接设备")
            packet.result.complete(SendResult.Failure("未连接设备"))
            return
        }
        val result = try {
            transport.send(packet.data)
        } catch (e: Exception) {
            SendResult.Failure(e.message ?: "发送异常")
        }
        when (result) {
            is SendResult.Success -> {
                val now = System.currentTimeMillis()
                val rate = rateWindow.record(now, packet.data.size)
                _stats.value = _stats.value.copy(
                    packetsSent = _stats.value.packetsSent + 1,
                    bytesSent = _stats.value.bytesSent + packet.data.size,
                    lastSendAtMs = now,
                    txRatePerSec = rate.eventsPerSecond,
                )
                logSink(
                    LogEntry(
                        timestampMs = System.currentTimeMillis(),
                        direction = LogDirection.TX,
                        bytes = packet.data,
                        transportLabel = transport.transportType.name,
                    ),
                )
            }

            is SendResult.Failure -> {
                recordFailure(result.reason)
                logSink(
                    LogEntry(
                        timestampMs = System.currentTimeMillis(),
                        direction = LogDirection.ERROR,
                        message = result.reason,
                        transportLabel = transport.transportType.name,
                    ),
                )
            }

            SendResult.Cancelled -> recordFailure("发送已取消")
        }
        packet.result.complete(result)
    }

    private fun recordFailure(reason: String) {
        _stats.value = _stats.value.copy(
            sendFailures = _stats.value.sendFailures + 1,
            lastError = reason,
        )
    }

    fun resetStats() {
        rateWindow.clear()
        _stats.value = CommunicationStats()
    }

    /** Used by the receiver side to publish shared counters. */
    fun updateStats(transform: (CommunicationStats) -> CommunicationStats) {
        _stats.value = transform(_stats.value)
    }

    companion object {
        const val MAX_QUEUE_SIZE = 128
    }
}
