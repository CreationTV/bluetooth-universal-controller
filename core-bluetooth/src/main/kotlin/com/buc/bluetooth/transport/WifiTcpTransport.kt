package com.buc.bluetooth.transport

import com.buc.protocol.model.ConnectionConfig
import com.buc.protocol.model.ConnectionState
import com.buc.protocol.model.SendResult
import com.buc.protocol.model.TransportType
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Wi-Fi TCP client transport (M3 §21 item 4).
 *
 * Talks to any TCP server, typically an ESP32 `WiFiServer` bridge that forwards the same
 * byte stream as a serial link. Framing stays in the protocol layer, so the transport is
 * intentionally a thin socket wrapper.
 */
class WifiTcpTransport(
    scope: CoroutineScope,
    private val connectTimeoutMs: Int = 8_000,
) : AbstractTransport(scope) {

    override val transportType: TransportType = TransportType.WIFI_TCP

    private var socket: Socket? = null
    private var readerJob: Job? = null
    private val writeMutex = Mutex()
    private val running = AtomicBoolean(false)

    override fun maxWriteSize(): Int = 4_096

    override suspend fun connect(config: ConnectionConfig) {
        disconnectInternal(notify = false)
        if (!config.hasWifiEndpoint()) {
            setState(ConnectionState.ERROR)
            throw TransportException("Wi-Fi 连接需要主机地址与端口")
        }
        setState(ConnectionState.CONNECTING)
        val target = Socket()
        try {
            target.tcpNoDelay = true
            target.connect(InetSocketAddress(config.host, config.port), connectTimeoutMs)
            socket = target
            running.set(true)
            setState(ConnectionState.CONNECTED)
            readerJob = scope.launch(Dispatchers.IO) { readLoop(target) }
        } catch (e: IOException) {
            runCatching { target.close() }
            setState(ConnectionState.ERROR)
            emitError(TransportError.Code.CONNECT_FAILED, "Wi-Fi TCP 连接失败：${e.message}")
            throw TransportException("Wi-Fi TCP 连接失败：${e.message}", e)
        }
    }

    override suspend fun disconnect() {
        disconnectInternal(notify = true)
    }

    override suspend fun send(data: ByteArray): SendResult {
        val target = socket ?: return SendResult.Failure("Wi-Fi 未连接")
        if (!isConnected) return SendResult.Failure("Wi-Fi 未连接")
        if (data.isEmpty()) return SendResult.Failure("发送数据为空")
        return try {
            writeMutex.withLock {
                target.getOutputStream().write(data)
                target.getOutputStream().flush()
            }
            SendResult.Success
        } catch (e: IOException) {
            emitError(TransportError.Code.SEND_FAILED, "Wi-Fi 发送失败：${e.message}")
            SendResult.Failure("Wi-Fi 发送失败：${e.message}")
        }
    }

    private suspend fun readLoop(target: Socket) {
        val buffer = ByteArray(16 * 1024)
        try {
            val input = target.getInputStream()
            while (scope.isActive && running.get()) {
                val read = input.read(buffer)
                if (read < 0) break
                if (read > 0) emitIncoming(buffer.copyOf(read))
            }
        } catch (e: IOException) {
            if (running.get()) emitError(TransportError.Code.DISCONNECTED, "Wi-Fi 读循环中断：${e.message}")
        } finally {
            if (running.get()) {
                disconnectInternal(notify = true)
            }
        }
    }

    private fun disconnectInternal(notify: Boolean) {
        val wasRunning = running.getAndSet(false)
        readerJob?.cancel()
        readerJob = null
        runCatching { socket?.close() }
        socket = null
        if (wasRunning || notify) {
            setState(if (notify) ConnectionState.DISCONNECTED else ConnectionState.DISCONNECTED)
        }
    }
}
