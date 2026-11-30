package com.buc.bluetooth.comm

import com.buc.bluetooth.transport.BluetoothTransport
import com.buc.protocol.profile.ProtocolMode
import com.buc.protocol.protocol.PacketAssembler
import com.buc.protocol.protocol.ProtocolFrame
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Receive-side counters (spec §14). */
data class ReceiverStats(
    val bytesReceived: Long = 0,
    val chunksReceived: Long = 0,
    val framesDecoded: Long = 0,
    val crcErrors: Long = 0,
    val droppedBytes: Long = 0,
    val lastFrameAtMs: Long? = null,
    val lastReceiveAtMs: Long = 0L,
    val rxRatePerSec: Double = 0.0,
)

/**
 * Owns the receive path (spec §7.2): subscribes to a transport, publishes raw chunks
 * for the ASCII/HEX views and, for the binary protocol, feeds a streaming
 * [PacketAssembler] that emits complete frames.
 *
 * A transport that switches (profile change, reconnect) is simply started again; the
 * assembler is reset so bytes from an old link can never leak into a new frame.
 */
class DataReceiver(
    private val scope: CoroutineScope,
    private val logSink: (LogEntry) -> Unit = {},
) {

    private val assembler = PacketAssembler()
    private var job: Job? = null

    private val _rawChunks = MutableSharedFlow<ByteArray>(
        extraBufferCapacity = 128,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val rawChunks: SharedFlow<ByteArray> = _rawChunks.asSharedFlow()

    private val _frames = MutableSharedFlow<ProtocolFrame>(
        extraBufferCapacity = 128,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val frames: SharedFlow<ProtocolFrame> = _frames.asSharedFlow()

    private val _stats = MutableStateFlow(ReceiverStats())
    val stats: StateFlow<ReceiverStats> = _stats.asStateFlow()

    private val rateWindow = RateWindow()

    fun start(transport: BluetoothTransport, modeProvider: () -> ProtocolMode) {
        stop()
        assembler.reset()
        assembler.resetStatistics()
        job = scope.launch {
            transport.incomingData.collect { chunk ->
                handleChunk(chunk, transport.transportType.name, modeProvider())
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
    }

    private fun handleChunk(chunk: ByteArray, label: String, mode: ProtocolMode) {
        val current = _stats.value
        var framesThisChunk = 0
        if (mode == ProtocolMode.BINARY_DEFAULT) {
            val decoded = assembler.feed(chunk)
            framesThisChunk = decoded.size
            decoded.forEach { _frames.tryEmit(it) }
        }
        _rawChunks.tryEmit(chunk)
        logSink(
            LogEntry(
                timestampMs = System.currentTimeMillis(),
                direction = LogDirection.RX,
                bytes = chunk,
                transportLabel = label,
            ),
        )
        val now = System.currentTimeMillis()
        val rate = rateWindow.record(now, chunk.size)
        _stats.value = current.copy(
            bytesReceived = current.bytesReceived + chunk.size,
            lastReceiveAtMs = now,
            rxRatePerSec = rate.eventsPerSecond,
            chunksReceived = current.chunksReceived + 1,
            framesDecoded = assembler.framesDecoded.toLong(),
            crcErrors = assembler.crcErrors.toLong(),
            droppedBytes = assembler.droppedBytes.toLong(),
            lastFrameAtMs = if (framesThisChunk > 0) System.currentTimeMillis() else current.lastFrameAtMs,
        )
    }

    fun resetStats() {
        assembler.resetStatistics()
        rateWindow.clear()
        _stats.value = ReceiverStats()
    }
}
