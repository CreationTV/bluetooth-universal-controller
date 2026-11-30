package com.buc.bluetooth.transport

import android.content.Context
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import com.buc.protocol.model.ConnectionConfig
import com.buc.protocol.model.ConnectionState
import com.buc.protocol.model.SendResult
import com.buc.protocol.model.TransportType
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * USB OTG CDC-ACM serial transport (M3 §21 item 5).
 *
 * Implements just enough of the CDC class specification to move a byte stream:
 * SET_LINE_CODING (115200 8N1) and SET_CONTROL_LINE_STATE (DTR/RTS), then bulk transfers
 * on the data interface. No third-party serial library is needed.
 */
class UsbCdcAcmTransport(
    private val context: Context,
    scope: CoroutineScope,
    private val device: UsbDevice,
    private val baudRate: Int = 115_200,
) : AbstractTransport(scope) {

    override val transportType: TransportType = TransportType.USB_SERIAL

    private var connection: UsbDeviceConnection? = null
    private var dataInterface: UsbInterface? = null
    private var endpointIn: UsbEndpoint? = null
    private var endpointOut: UsbEndpoint? = null
    private var readerJob: Job? = null
    private val writeMutex = Mutex()
    private val running = AtomicBoolean(false)

    override fun maxWriteSize(): Int = endpointOut?.maxPacketSize?.takeIf { it > 0 }?.coerceAtMost(512) ?: 64

    override suspend fun connect(config: ConnectionConfig) {
        disconnectInternal(notify = false)
        val usb = context.getSystemService(Context.USB_SERVICE) as? UsbManager
            ?: throw TransportException("设备不支持 USB Host")
        if (!usb.hasPermission(device)) {
            setState(ConnectionState.ERROR)
            throw TransportException("没有 USB 权限，请先授予访问权限")
        }
        val opened = usb.openDevice(device)
            ?: run {
                setState(ConnectionState.ERROR)
                throw TransportException("打开 USB 设备失败")
            }
        val target = findDataInterface(device)
            ?: run {
                opened.close()
                setState(ConnectionState.ERROR)
                throw TransportException("未找到 CDC 数据接口")
            }
        val (input, output) = findEndpoints(target)
            ?: run {
                opened.close()
                setState(ConnectionState.ERROR)
                throw TransportException("未找到 CDC 批量端点")
            }
        if (!opened.claimInterface(target, true)) {
            opened.close()
            setState(ConnectionState.ERROR)
            throw TransportException("无法声明 USB 数据接口（可能被其他应用占用）")
        }
        setState(ConnectionState.CONNECTING)
        connection = opened
        dataInterface = target
        endpointIn = input
        endpointOut = output
        configureLine(opened, target)
        running.set(true)
        setState(ConnectionState.CONNECTED)
        readerJob = scope.launch(Dispatchers.IO) { readLoop() }
    }

    override suspend fun disconnect() {
        disconnectInternal(notify = true)
    }

    override suspend fun send(data: ByteArray): SendResult {
        val opened = connection ?: return SendResult.Failure("USB 串口未连接")
        val out = endpointOut ?: return SendResult.Failure("USB 写端点缺失")
        if (!isConnected) return SendResult.Failure("USB 串口未连接")
        if (data.isEmpty()) return SendResult.Failure("发送数据为空")
        return try {
            writeMutex.withLock {
                var offset = 0
                while (offset < data.size) {
                    val chunk = minOf(maxWriteSize(), data.size - offset)
                    val written = opened.bulkTransfer(out, data, offset, chunk, WRITE_TIMEOUT_MS)
                    if (written <= 0) {
                        return SendResult.Failure("USB 写入失败（$written）")
                    }
                    offset += written
                }
            }
            SendResult.Success
        } catch (e: Exception) {
            emitError(TransportError.Code.SEND_FAILED, "USB 发送失败：${e.message}")
            SendResult.Failure("USB 发送失败：${e.message}")
        }
    }

    private suspend fun readLoop() {
        val buffer = ByteArray(4_096)
        val input = endpointIn ?: return
        val opened = connection ?: return
        try {
            while (scope.isActive && running.get()) {
                val read = opened.bulkTransfer(input, buffer, buffer.size, READ_TIMEOUT_MS)
                if (read > 0) emitIncoming(buffer.copyOf(read))
            }
        } catch (e: Exception) {
            if (running.get()) emitError(TransportError.Code.DISCONNECTED, "USB 读循环中断：${e.message}")
        } finally {
            if (running.get()) disconnectInternal(notify = true)
        }
    }

    private fun configureLine(opened: UsbDeviceConnection, iface: UsbInterface) {
        // CDC SET_LINE_CODING: baud(4 LE) stop(1) parity(1) data-bits(1)
        val coding = ByteArray(7)
        coding[0] = (baudRate and 0xFF).toByte()
        coding[1] = ((baudRate shr 8) and 0xFF).toByte()
        coding[2] = ((baudRate shr 16) and 0xFF).toByte()
        coding[3] = ((baudRate shr 24) and 0xFF).toByte()
        coding[4] = 0 // 1 stop bit
        coding[5] = 0 // no parity
        coding[6] = 8 // 8 data bits
        opened.controlTransfer(
            UsbConstants.USB_DIR_OUT or UsbConstants.USB_TYPE_CLASS or 0x21,
            CDC_SET_LINE_CODING,
            0,
            iface.id,
            coding,
            coding.size,
            CONTROL_TIMEOUT_MS,
        )
        // DTR | RTS so boards using the line state to reset/enable do not stall.
        opened.controlTransfer(
            UsbConstants.USB_DIR_OUT or UsbConstants.USB_TYPE_CLASS or 0x21,
            CDC_SET_CONTROL_LINE_STATE,
            0x03,
            iface.id,
            null,
            0,
            CONTROL_TIMEOUT_MS,
        )
    }

    private fun findDataInterface(device: UsbDevice): UsbInterface? {
        for (index in 0 until device.interfaceCount) {
            val iface = device.getInterface(index)
            if (iface.interfaceClass == UsbConstants.USB_CLASS_CDC_DATA) return iface
        }
        // Some bridges (CH340/CP210x in CDC mode) expose both endpoints on interface 0.
        for (index in 0 until device.interfaceCount) {
            val iface = device.getInterface(index)
            if (iface.endpointCount >= 2) return iface
        }
        return null
    }

    private fun findEndpoints(iface: UsbInterface): Pair<UsbEndpoint, UsbEndpoint>? {
        var input: UsbEndpoint? = null
        var output: UsbEndpoint? = null
        for (index in 0 until iface.endpointCount) {
            val endpoint = iface.getEndpoint(index)
            if (endpoint.type != UsbConstants.USB_ENDPOINT_XFER_BULK) continue
            if (endpoint.direction == UsbConstants.USB_DIR_IN) input = endpoint else output = endpoint
        }
        val i = input ?: return null
        val o = output ?: return null
        return i to o
    }

    private fun disconnectInternal(notify: Boolean) {
        running.set(false)
        readerJob?.cancel()
        readerJob = null
        val opened = connection
        connection = null
        dataInterface?.let { iface -> runCatching { opened?.releaseInterface(iface) } }
        dataInterface = null
        runCatching { opened?.close() }
        endpointIn = null
        endpointOut = null
        setState(ConnectionState.DISCONNECTED)
        if (notify) emitError(TransportError.Code.DISCONNECTED, "USB 串口已断开")
    }

    private companion object {
        const val CDC_SET_LINE_CODING = 0x20
        const val CDC_SET_CONTROL_LINE_STATE = 0x22
        const val CONTROL_TIMEOUT_MS = 500
        const val WRITE_TIMEOUT_MS = 2_000
        const val READ_TIMEOUT_MS = 200
    }
}
