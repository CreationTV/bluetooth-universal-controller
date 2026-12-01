package com.buc.protocol.model

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** M5 U1: serial parameter model and its validation messages. */
class UsbSerialConfigTest {

    @Test
    fun defaults_are_115200_8n1_without_flow_control() {
        val config = UsbSerialConfig()
        assertEquals(115_200, config.baudRate)
        assertEquals(8, config.dataBits)
        assertEquals(1, config.stopBits)
        assertEquals(UsbParity.NONE, config.parity)
        assertEquals(UsbFlowControl.NONE, config.flowControl)
        assertTrue(config.dtr)
        assertTrue(config.rts)
        assertNull(config.validate())
        assertTrue(config.isValid())
        assertEquals("115200 8N1", config.format())
    }

    @Test
    fun format_appends_flow_control_and_parity() {
        val config = UsbSerialConfig(
            baudRate = 9_600,
            dataBits = 7,
            stopBits = 2,
            parity = UsbParity.EVEN,
            flowControl = UsbFlowControl.RTS_CTS,
        )
        assertEquals("9600 7E2 · RTS/CTS", config.format())
        assertNull(config.validate())
    }

    @Test
    fun sanitized_clamps_out_of_range_values() {
        val config = UsbSerialConfig(baudRate = 1, dataBits = 42, stopBits = 9).sanitized()
        assertEquals(UsbBaudRates.MIN, config.baudRate)
        assertEquals(8, config.dataBits)
        assertEquals(2, config.stopBits)
        assertTrue(UsbSerialConfig(baudRate = 99_000_000).sanitized().baudRate <= UsbBaudRates.MAX)
    }

    @Test
    fun validate_reports_chinese_reasons() {
        val baud = UsbSerialConfig(baudRate = 10).validate()
        assertNotNull(baud)
        assertTrue(baud!!.contains("波特率"))

        val dataBits = UsbSerialConfig(dataBits = 9).validate()
        assertNotNull(dataBits)
        assertTrue(dataBits!!.contains("数据位"))

        val stopBits = UsbSerialConfig(stopBits = 3).validate()
        assertNotNull(stopBits)
        assertTrue(stopBits!!.contains("停止位"))
        assertFalse(UsbSerialConfig(stopBits = 3).isValid())
    }

    @Test
    fun xon_xoff_without_parity_is_allowed() {
        val config = UsbSerialConfig(parity = UsbParity.NONE, flowControl = UsbFlowControl.XON_XOFF)
        assertNull(config.validate())
    }

    @Test
    fun serializes_with_profile_json() {
        val config = UsbSerialConfig(baudRate = 460_800, parity = UsbParity.ODD, flowControl = UsbFlowControl.DTR_DSR)
        val text = Json.encodeToString(UsbSerialConfig.serializer(), config)
        assertTrue(text.contains("460800"))
        assertEquals(config, Json.decodeFromString(UsbSerialConfig.serializer(), text))
    }
}
