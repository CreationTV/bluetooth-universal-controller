package com.buc.bluetooth.transport

import com.buc.protocol.model.ConnectionConfig
import com.buc.protocol.model.ConnectionState
import com.buc.protocol.model.SendResult
import com.buc.protocol.model.TransportType
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Wi-Fi UDP transport (M3 §21 item 4).
 *
 * The socket is "connected" to the configured peer so `receive` only returns datagrams
 * from that peer. Datagram boundaries are not preserved upwards: the protocol layer still
 * reassembles frames from the byte stream it sees.
 */
class WifiUdpTransport(
    scope: CoroutineScope,
    private val localPort: Int = 0,
) : AbstractTransport(scope) {

    override val transportType: TransportType = TransportType.WIFI_UDP

    private var socket: DatagramSocket? = null
    private var peer: InetAddress? = null
    private var peerPort: Int = 0
    private var readerJob: Job? = null
    private val writeMutex = Mutex()
    private val running = AtomicBoolean(false)

    override fun maxWriteSize(): Int = 1_472

    override suspend fun connect(config: ConnectionConfig) {
        disconnectInternal(notify = false)
        if (!config.hasWifiEndpoint()) {
            setState(ConnectionState.ERROR)
            throw TransportException("Wi-Fi UDP 连接需要主机地址与端口")
        }
        setState(ConnectionState.CONNECTING)
        try {
            val address = InetAddress.getByName(config.host)
            val udp = DatagramSocket(localPort)
            udp.connect(address, config.port)
            socket = udp
            peer = address
            peerPort = config.port
            running.set(true)
            setState(ConnectionState.CONNECTED)
            readerJob = scope.launch(Dispatchers.IO) { readLoop(udp) }
        } catch (e: IOException) {
            setState(ConnectionState.ERROR)
            emitError(TransportError.Code.CONNECT_FAILED, "Wi-Fi UDP 连接失败：${e.message}")
            throw TransportException("Wi-Fi UDP 连接失败：${e.message}", e)
        }
    }

    override suspend fun disconnect() {
        disconnectInternal(notify = true)
    }

    override suspend fun send(data: ByteArray): SendResult {
        val udp = socket ?: return SendResult.Failure("Wi-Fi UDP 未连接")
        if (!isConnected) return SendResult.Failure("Wi-Fi UDP 未连接")
        if (data.isEmpty()) return SendResult.Failure("发送数据为空")
        if (data.size > maxWriteSize()) {
            return SendResult.Failure("UDP 单包超过 ${maxWriteSize()} 字节")
        }
        return try {
            writeMutex.withLock {
                udp.send(DatagramPacket(data, data.size, peer, peerPort))
            }
            SendResult.Success
        } catch (e: IOException) {
            emitError(TransportError.Code.SEND_FAILED, "UDP 发送失败：${e.message}")
            SendResult.Failure("UDP 发送失败：${e.message}")
        }
    }

    private suspend fun readLoop(udp: DatagramSocket) {
        val buffer = ByteArray(2_048)
        try {
            while (scope.isActive && running.get()) {
                val packet = DatagramPacket(buffer, buffer.size)
                udp.receive(packet)
                if (packet.length > 0) emitIncoming(buffer.copyOf(packet.length))
            }
        } catch (e: IOException) {
            if (running.get()) emitError(TransportError.Code.DISCONNECTED, "UDP 接收中断：${e.message}")
        } finally {
            if (running.get()) disconnectInternal(notify = true)
        }
    }

    private fun disconnectInternal(notify: Boolean) {
        running.set(false)
        readerJob?.cancel()
        readerJob = null
        runCatching { socket?.close() }
        socket = null
        setState(ConnectionState.DISCONNECTED)
        if (notify) emitError(TransportError.Code.DISCONNECTED, "UDP 链路已断开")
    }
}
