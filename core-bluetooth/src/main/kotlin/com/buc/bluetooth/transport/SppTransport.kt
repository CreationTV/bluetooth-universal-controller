package com.buc.bluetooth.transport

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothSocket
import com.buc.protocol.model.ConnectionConfig
import com.buc.protocol.model.ConnectionState
import com.buc.protocol.model.SendResult
import com.buc.protocol.model.TransportType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID

/**
 * Bluetooth Classic SPP (RFCOMM) transport, used by HC-05/HC-06 class modules
 * (spec §5.2).
 *
 * The socket is a plain byte stream: no message boundaries exist, so callers must run
 * the bytes through the frame assembler. Reads happen on a background coroutine and are
 * forwarded unchanged.
 */
class SppTransport(
    scope: CoroutineScope,
    private val adapter: BluetoothAdapter,
) : AbstractTransport(scope) {

    override val transportType: TransportType = TransportType.CLASSIC_SPP

    private var socket: BluetoothSocket? = null
    private var readJob: Job? = null
    private val writeMutex = Mutex()

    override suspend fun connect(config: ConnectionConfig) = withContext(Dispatchers.IO) {
        if (socket?.isConnected == true) disconnect()
        setState(ConnectionState.CONNECTING)
        adapter.cancelDiscovery()

        val device = try {
            adapter.getRemoteDevice(config.deviceId)
        } catch (e: IllegalArgumentException) {
            setState(ConnectionState.ERROR)
            throw TransportException("设备地址无效：${config.deviceId}", e)
        }

        val newSocket = try {
            device.createRfcommSocketToServiceRecord(SPP_UUID)
        } catch (e: SecurityException) {
            setState(ConnectionState.ERROR)
            throw TransportException("缺少蓝牙连接权限", e)
        }

        try {
            newSocket.connect()
        } catch (e: IOException) {
            runCatching { newSocket.close() }
            setState(ConnectionState.ERROR)
            throw TransportException("SPP 连接失败：${e.message ?: "IO 错误"}", e)
        } catch (e: SecurityException) {
            runCatching { newSocket.close() }
            setState(ConnectionState.ERROR)
            throw TransportException("缺少蓝牙连接权限", e)
        }

        socket = newSocket
        setState(ConnectionState.CONNECTED)
        readJob = scope.launch(Dispatchers.IO) { readLoop(newSocket) }
    }

    private suspend fun readLoop(activeSocket: BluetoothSocket) {
        val buffer = ByteArray(READ_BUFFER_SIZE)
        try {
            val input = activeSocket.inputStream
            while (isConnected) {
                val read = input.read(buffer)
                if (read < 0) break
                if (read > 0) emitIncoming(buffer.copyOfRange(0, read))
            }
        } catch (e: IOException) {
            if (isConnected) emitError(TransportError.Code.DISCONNECTED, "SPP 读取中断：${e.message}")
        } finally {
            if (isConnected) {
                setState(ConnectionState.DISCONNECTED)
                emitError(TransportError.Code.DISCONNECTED, "SPP 连接已断开")
            }
        }
    }

    override suspend fun disconnect() {
        readJob?.cancel()
        readJob = null
        withContext(Dispatchers.IO) {
            runCatching { socket?.close() }
        }
        socket = null
        setState(ConnectionState.DISCONNECTED)
    }

    override suspend fun send(data: ByteArray): SendResult {
        val active = socket ?: return SendResult.Failure("SPP 未连接")
        if (data.isEmpty()) return SendResult.Failure("发送内容为空")
        val result = withContext(Dispatchers.IO) {
            runCatching {
                writeMutex.withLock {
                    active.outputStream.write(data)
                    active.outputStream.flush()
                }
            }
        }
        return result.fold(
            onSuccess = { SendResult.Success },
            onFailure = { e ->
                emitError(TransportError.Code.SEND_FAILED, "SPP 发送失败：${e.message}")
                SendResult.Failure("SPP 发送失败：${e.message ?: "IO 错误"}")
            },
        )
    }

    /** SPP has no MTU limit; 512 keeps a single write inside a safe RFCOMM buffer. */
    override fun maxWriteSize(): Int = 512

    companion object {
        const val READ_BUFFER_SIZE = 16 * 1024

        /** Standard Serial Port Profile UUID used by every SPP module. */
        val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    }
}
