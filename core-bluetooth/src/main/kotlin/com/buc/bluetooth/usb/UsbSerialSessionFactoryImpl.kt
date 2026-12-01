package com.buc.bluetooth.usb

import android.content.Context
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbManager
import com.buc.protocol.model.UsbFlowControl
import com.buc.protocol.model.UsbParity
import com.buc.protocol.model.UsbSerialConfig
import com.hoho.android.usbserial.driver.SerialTimeoutException
import com.hoho.android.usbserial.driver.UsbSerialPort
import com.hoho.android.usbserial.driver.UsbSerialProber

/**
 * Binds [UsbSerialSession] to `usb-serial-for-android` (MIT, pinned 3.12.0, see NOTICE).
 *
 * Every failure is reported as [UsbSerialException] with a message that can be shown to the
 * user directly (spec M5 U3: configuration failures must close resources and never look like
 * a successful connection).
 */
class UsbSerialSessionFactoryImpl(
    private val context: Context,
    private val prober: UsbSerialProber = UsbSerialProber.getDefaultProber(),
) : UsbSerialSessionFactory {

    override fun create(deviceName: String, portIndex: Int): UsbSerialSession {
        val manager = context.getSystemService(Context.USB_SERVICE) as? UsbManager
            ?: throw UsbSerialException("设备不支持 USB Host")
        val device = manager.deviceList.values.firstOrNull { it.deviceName == deviceName }
            ?: throw UsbSerialException("USB 设备已拔出：$deviceName")
        if (portIndex < 0) throw UsbSerialException("端口序号无效：$portIndex")
        val driver = prober.probeDevice(device)
            ?: throw UsbSerialException("未识别的 USB 串口设备（缺少对应驱动）")
        val ports = driver.ports
        val port = ports.getOrNull(portIndex)
            ?: throw UsbSerialException("端口 $portIndex 不存在（该设备有 ${ports.size} 个端口）")
        return LibrarySession(manager, device, port)
    }

    private class LibrarySession(
        private val manager: UsbManager,
        private val device: UsbDevice,
        private val port: UsbSerialPort,
    ) : UsbSerialSession {

        private var connection: UsbDeviceConnection? = null
        private var opened = false

        override val label: String
            get() {
                val product = device.productName?.takeIf { it.isNotBlank() } ?: device.deviceName
                return "$product（端口 ${port.portNumber}）"
            }

        override fun open(config: UsbSerialConfig) {
            val validation = config.validate()
            if (validation != null) throw UsbSerialException(validation)
            val conn = manager.openDevice(device)
                ?: throw UsbSerialException("打开 USB 设备失败（可能被其他应用占用）")
            try {
                port.open(conn)
                port.setParameters(
                    config.baudRate,
                    dataBitsValue(config.dataBits),
                    stopBitsValue(config.stopBits),
                    parityValue(config.parity),
                )
                val requested = flowControlValue(config.flowControl)
                if (requested != UsbSerialPort.FlowControl.NONE) {
                    val supported = runCatching { port.supportedFlowControl }.getOrNull()
                    if (supported != null && !supported.contains(requested)) {
                        throw UsbSerialException(
                            "该驱动不支持「${config.flowControl.label}」，请改回无流控",
                        )
                    }
                }
                port.setFlowControl(requested)
                port.setDTR(config.dtr)
                port.setRTS(config.rts)
            } catch (e: Exception) {
                runCatching { port.close() }
                runCatching { conn.close() }
                throw if (e is UsbSerialException) e else UsbSerialException(
                    e.message ?: "USB 串口初始化失败",
                    e,
                )
            }
            connection = conn
            opened = true
        }

        override fun read(dest: ByteArray, length: Int, timeoutMs: Int): Int =
            port.read(dest, length, timeoutMs)

        override fun write(data: ByteArray, timeoutMs: Int) {
            try {
                port.write(data, data.size, timeoutMs)
            } catch (e: SerialTimeoutException) {
                throw UsbSerialException(
                    "USB 写入超时（已发送 ${e.bytesTransferred}/${data.size} 字节）",
                    e,
                )
            } catch (e: Exception) {
                throw UsbSerialException("USB 写入失败：${e.message}", e)
            }
        }

        override fun close() {
            if (opened) runCatching { port.close() }
            opened = false
            val conn = connection
            connection = null
            runCatching { conn?.close() }
        }
    }

    private companion object {
        fun dataBitsValue(bits: Int): Int = when (bits) {
            5 -> UsbSerialPort.DATABITS_5
            6 -> UsbSerialPort.DATABITS_6
            7 -> UsbSerialPort.DATABITS_7
            else -> UsbSerialPort.DATABITS_8
        }

        fun stopBitsValue(bits: Int): Int =
            if (bits == 2) UsbSerialPort.STOPBITS_2 else UsbSerialPort.STOPBITS_1

        fun parityValue(parity: UsbParity): Int = when (parity) {
            UsbParity.NONE -> UsbSerialPort.PARITY_NONE
            UsbParity.ODD -> UsbSerialPort.PARITY_ODD
            UsbParity.EVEN -> UsbSerialPort.PARITY_EVEN
            UsbParity.MARK -> UsbSerialPort.PARITY_MARK
            UsbParity.SPACE -> UsbSerialPort.PARITY_SPACE
        }

        fun flowControlValue(flowControl: UsbFlowControl): UsbSerialPort.FlowControl =
            when (flowControl) {
                UsbFlowControl.NONE -> UsbSerialPort.FlowControl.NONE
                UsbFlowControl.RTS_CTS -> UsbSerialPort.FlowControl.RTS_CTS
                UsbFlowControl.DTR_DSR -> UsbSerialPort.FlowControl.DTR_DSR
                UsbFlowControl.XON_XOFF -> UsbSerialPort.FlowControl.XON_XOFF
            }
    }
}
