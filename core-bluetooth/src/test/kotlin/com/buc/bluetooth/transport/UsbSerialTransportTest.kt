package com.buc.bluetooth.transport

import com.buc.bluetooth.usb.UsbSerialException
import com.buc.bluetooth.usb.UsbSerialSession
import com.buc.bluetooth.usb.UsbSerialSessionFactory
import com.buc.protocol.model.ConnectionConfig
import com.buc.protocol.model.ConnectionState
import com.buc.protocol.model.SendResult
import com.buc.protocol.model.TransportType
import com.buc.protocol.model.UsbSerialConfig
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** M5 U3: open/close, parameter application, write path and session switching. */
class UsbSerialTransportTest {

    private fun scope() = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private fun config(
        deviceId: String = "usb-1",
        port: Int = 0,
        serial: UsbSerialConfig = UsbSerialConfig(),
    ) = ConnectionConfig(
        deviceId = deviceId,
        transportType = TransportType.USB_SERIAL,
        usbPort = port,
        usbSerial = serial,
    )

    private class FakeSession(override val label: String) : UsbSerialSession {
        var openedWith: UsbSerialConfig? = null
        var openError: Exception? = null
        var writeError: Exception? = null
        val written = CopyOnWriteArrayList<ByteArray>()
        val readChunks = CopyOnWriteArrayList<ByteArray>()
        @Volatile var closed = false

        override fun open(config: UsbSerialConfig) {
            openError?.let { throw it }
            openedWith = config
        }

        override fun read(dest: ByteArray, length: Int, timeoutMs: Int): Int {
            val chunk = readChunks.removeFirstOrNull() ?: run {
                Thread.sleep(5)
                return -1
            }
            val count = minOf(chunk.size, length)
            chunk.copyInto(dest, 0, 0, count)
            return count
        }

        override fun write(data: ByteArray, timeoutMs: Int) {
            writeError?.let { throw it }
            written += data.copyOf()
        }

        override fun close() {
            closed = true
        }
    }

    private class FakeFactory : UsbSerialSessionFactory {
        val sessions = mutableMapOf<String, FakeSession>()
        val created = CopyOnWriteArrayList<String>()

        override fun create(deviceName: String, portIndex: Int): UsbSerialSession {
            created += "$deviceName#$portIndex"
            return sessions.getOrPut(deviceName) { FakeSession("$deviceName 端口 $portIndex") }
        }
    }

    private fun awaitState(transport: UsbSerialTransport, expected: ConnectionState, timeoutMs: Long = 2_000) =
        runBlocking {
            withTimeout(timeoutMs) {
                transport.state.first { it == expected }
            }
        }

    @Test
    fun connect_opens_session_with_requested_parameters() = runBlocking {
        val factory = FakeFactory()
        val transport = UsbSerialTransport(factory, scope())
        val params = UsbSerialConfig(baudRate = 9_600, dataBits = 7, stopBits = 2, parity = com.buc.protocol.model.UsbParity.EVEN)

        transport.connect(config(port = 1, serial = params))

        val session = factory.sessions.getValue("usb-1")
        assertEquals(params, session.openedWith)
        assertEquals(ConnectionState.CONNECTED, transport.state.value)
        assertEquals("usb-1#1", factory.created.single())
        assertEquals(params, transport.activeConfig)
        assertTrue(transport.activePortLabel.contains("端口 1"))
        transport.disconnect()
        assertTrue(session.closed)
        assertEquals(ConnectionState.DISCONNECTED, transport.state.value)
    }

    @Test
    fun open_failure_closes_session_and_reports_error() = runBlocking {
        val factory = FakeFactory()
        factory.sessions["usb-1"] = FakeSession("usb-1").apply {
            openError = UsbSerialException("串口被占用")
        }
        val transport = UsbSerialTransport(factory, scope())

        val error = runCatching { transport.connect(config()) }.exceptionOrNull()

        assertTrue(error is TransportException)
        assertTrue(error!!.message!!.contains("串口被占用"))
        assertEquals(ConnectionState.ERROR, transport.state.value)
        assertTrue(factory.sessions.getValue("usb-1").closed)
    }

    @Test
    fun invalid_parameters_are_rejected_before_open() = runBlocking {
        val factory = FakeFactory()
        val transport = UsbSerialTransport(factory, scope())

        val error = runCatching {
            transport.connect(config(serial = UsbSerialConfig(baudRate = 10)))
        }.exceptionOrNull()

        assertTrue(error is TransportException)
        assertTrue(error!!.message!!.contains("波特率"))
        assertTrue(factory.created.isEmpty())
        assertEquals(ConnectionState.ERROR, transport.state.value)
    }

    @Test
    fun send_writes_bytes_and_surfaces_write_errors() = runBlocking {
        val factory = FakeFactory()
        val transport = UsbSerialTransport(factory, scope())
        transport.connect(config())
        val session = factory.sessions.getValue("usb-1")

        assertEquals(SendResult.Success, transport.send(byteArrayOf(1, 2, 3)))
        assertArrayEquals(byteArrayOf(1, 2, 3), session.written.single())

        session.writeError = UsbSerialException("USB 写入超时")
        val failure = transport.send(byteArrayOf(4))
        assertTrue(failure is SendResult.Failure)
        assertTrue((failure as SendResult.Failure).reason.contains("超时"))
        transport.disconnect()
    }

    @Test
    fun incoming_bytes_are_forwarded_to_subscribers() = runBlocking {
        val factory = FakeFactory()
        val transport = UsbSerialTransport(factory, scope())
        factory.sessions["usb-1"] = FakeSession("usb-1").apply {
            readChunks += byteArrayOf(0x41, 0x42)
        }

        val received = async { withTimeout(3_000) { transport.incomingData.first() } }
        transport.connect(config())
        val bytes = received.await()

        assertArrayEquals(byteArrayOf(0x41, 0x42), bytes)
        transport.disconnect()
    }

    @Test
    fun connecting_another_device_closes_the_previous_session() = runBlocking {
        val factory = FakeFactory()
        val transport = UsbSerialTransport(factory, scope())

        transport.connect(config(deviceId = "usb-1"))
        val first = factory.sessions.getValue("usb-1")
        transport.connect(config(deviceId = "usb-2"))

        assertTrue(first.closed)
        assertFalse(factory.sessions.getValue("usb-2").closed)
        assertEquals("usb-2#0", factory.created.last())
        transport.disconnect()
        assertTrue(factory.sessions.getValue("usb-2").closed)
    }

    @Test
    fun blank_device_is_rejected() = runBlocking {
        val factory = FakeFactory()
        val transport = UsbSerialTransport(factory, scope())
        val error = runCatching { transport.connect(config(deviceId = "")) }.exceptionOrNull()
        assertTrue(error is TransportException)
        assertTrue(factory.created.isEmpty())
        delay(10)
        transport.disconnect()
    }
}
