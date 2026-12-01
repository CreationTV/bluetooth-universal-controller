package com.buc.bluetooth.transport

import com.buc.bluetooth.usb.UsbSerialException
import com.buc.bluetooth.usb.UsbSerialSession
import com.buc.bluetooth.usb.UsbSerialSessionFactory
import com.buc.protocol.model.ConnectionConfig
import com.buc.protocol.model.ConnectionState
import com.buc.protocol.model.SendResult
import com.buc.protocol.model.TransportType
import com.buc.protocol.model.UsbSerialConfig
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * USB OTG serial transport (spec M5 U3, roadmap `User Prompt/USB-TTL/roadmap.md`).
 *
 * The serial parameters come from [ConnectionConfig.usbSerial]; a failure while opening the port
 * closes every acquired resource and leaves the transport in [ConnectionState.ERROR] instead of
 * pretending to be connected.
 */
class UsbSerialTransport(
    private val factory: UsbSerialSessionFactory,
    scope: CoroutineScope,
) : AbstractTransport(scope) {

    override val transportType: TransportType = TransportType.USB_SERIAL

    private var session: UsbSerialSession? = null
    private var readerJob: Job? = null
    private val writeMutex = Mutex()
    private val running = AtomicBoolean(false)

    /** Actual parameters of the current session, for the devices screen (spec M5 U4). */
    @Volatile
    var activeConfig: UsbSerialConfig = UsbSerialConfig()
        private set

    @Volatile
    var activePortLabel: String = ""
        private set

    override fun maxWriteSize(): Int = 512

    override suspend fun connect(config: ConnectionConfig) {
        disconnectInternal(notify = false)
        val validation = config.usbSerial.validate()
        if (validation != null) {
            setState(ConnectionState.ERROR)
            throw TransportException(validation)
        }
        if (config.deviceId.isBlank()) {
            setState(ConnectionState.ERROR)
            throw TransportException("未选择 USB 串口设备")
        }
        setState(ConnectionState.CONNECTING)
        val newSession = try {
            factory.create(config.deviceId, config.usbPort)
        } catch (e: UsbSerialException) {
            setState(ConnectionState.ERROR)
            throw TransportException(e.message ?: "USB 设备不可用", e)
        }
        try {
            withContext(Dispatchers.IO) { newSession.open(config.usbSerial) }
        } catch (e: Exception) {
            runCatching { newSession.close() }
            setState(ConnectionState.ERROR)
            throw TransportException(
                (e as? UsbSerialException)?.message ?: "USB 串口初始化失败：${e.message}",
                e,
            )
        }
        session = newSession
        activeConfig = config.usbSerial
        activePortLabel = newSession.label
        running.set(true)
        setState(ConnectionState.CONNECTED)
        readerJob = scope.launch(Dispatchers.IO) { readLoop(newSession) }
    }

    override suspend fun disconnect() {
        disconnectInternal(notify = true)
    }

    override suspend fun send(data: ByteArray): SendResult {
        val active = session ?: return SendResult.Failure("USB 串口未连接")
        if (!isConnected) return SendResult.Failure("USB 串口未连接")
        if (data.isEmpty()) return SendResult.Failure("发送数据为空")
        return try {
            writeMutex.withLock {
                withContext(Dispatchers.IO) { active.write(data, WRITE_TIMEOUT_MS) }
            }
            SendResult.Success
        } catch (e: Exception) {
            val reason = (e as? UsbSerialException)?.message ?: "USB 发送失败：${e.message}"
            emitError(TransportError.Code.SEND_FAILED, reason)
            SendResult.Failure(reason)
        }
    }

    private suspend fun readLoop(active: UsbSerialSession) {
        val buffer = ByteArray(4_096)
        try {
            while (scope.isActive && running.get()) {
                val read = active.read(buffer, buffer.size, READ_TIMEOUT_MS)
                if (read > 0) emitIncoming(buffer.copyOf(read))
            }
        } catch (e: Exception) {
            if (running.get()) {
                emitError(TransportError.Code.DISCONNECTED, "USB 串口读循环中断：${e.message}")
            }
        } finally {
            if (running.get()) disconnectInternal(notify = true)
        }
    }

    private fun disconnectInternal(notify: Boolean) {
        running.set(false)
        readerJob?.cancel()
        readerJob = null
        val active = session
        session = null
        runCatching { active?.close() }
        activePortLabel = ""
        setState(ConnectionState.DISCONNECTED)
        if (notify) emitError(TransportError.Code.DISCONNECTED, "USB 串口已断开")
    }

    private companion object {
        const val WRITE_TIMEOUT_MS = 2_000
        const val READ_TIMEOUT_MS = 200
    }
}
