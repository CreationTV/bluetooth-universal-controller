package com.buc.bluetooth.device

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** M5 U2: driver family mapping and the device row labels. */
class UsbSerialCatalogTest {

    @Test
    fun known_chips_map_common_adapters() {
        assertEquals("CH340", UsbSerialCatalog.knownChip(0x1A86, 0x7523))
        assertEquals("CH340", UsbSerialCatalog.knownChip(0x1A86, 0x5523))
        assertEquals("CP210x", UsbSerialCatalog.knownChip(0x10C4, 0xEA60))
        assertEquals("FTDI", UsbSerialCatalog.knownChip(0x0403, 0x6001))
        assertEquals("FTDI", UsbSerialCatalog.knownChip(0x0403, 0x6010))
        assertEquals("PL2303", UsbSerialCatalog.knownChip(0x067B, 0x2303))
        assertNull(UsbSerialCatalog.knownChip(0x1234, 0x5678))
    }

    @Test
    fun driver_class_names_become_friendly_labels() {
        assertEquals("CH34x", UsbSerialCatalog.driverLabelFromClassName("com.hoho.android.usbserial.driver.Ch34xSerialDriver"))
        assertEquals("CP21xx", UsbSerialCatalog.driverLabelFromClassName("com.hoho.android.usbserial.driver.Cp21xxSerialDriver"))
        assertEquals("FTDI", UsbSerialCatalog.driverLabelFromClassName("com.hoho.android.usbserial.driver.FtdiSerialDriver"))
        assertEquals("PL2303", UsbSerialCatalog.driverLabelFromClassName("com.hoho.android.usbserial.driver.ProlificSerialDriver"))
        assertEquals("CDC-ACM", UsbSerialCatalog.driverLabelFromClassName("com.hoho.android.usbserial.driver.CdcAcmSerialDriver"))
        assertNull(UsbSerialCatalog.driverLabelFromClassName(null))
    }

    @Test
    fun fallback_uses_catalog_or_cdc_interface() {
        assertEquals("CH340", UsbSerialCatalog.fallbackDriver(0x1A86, 0x7523, hasCdcInterface = false))
        assertEquals("CDC-ACM", UsbSerialCatalog.fallbackDriver(0x1234, 0x5678, hasCdcInterface = true))
        assertNull(UsbSerialCatalog.fallbackDriver(0x1234, 0x5678, hasCdcInterface = false))
    }

    @Test
    fun device_info_labels_are_stable() {
        val info = UsbSerialDeviceInfo(
            deviceName = "/dev/bus/usb/001/002",
            vendorId = 0x1A86,
            productId = 0x7523,
            product = "USB Serial",
            driverName = "CH34x",
            portCount = 1,
        )
        assertEquals("VID:1A86 PID:7523", info.vidPid)
        assertEquals("USB Serial", info.title)
        assertTrue(info.subtitle.contains("CH34x"))
        assertTrue(info.subtitle.contains("002"))
        assertTrue(info.supported)
        assertEquals("端口 0", info.portLabel(0))

        val dual = info.copy(portCount = 2)
        assertEquals("端口 1", dual.portLabel(1))

        val unknown = UsbSerialDeviceInfo(
            deviceName = "/dev/bus/usb/001/009",
            vendorId = 0x9999,
            productId = 0x0001,
        )
        assertEquals("USB 串口", unknown.title)
        assertTrue(unknown.subtitle.contains("未识别"))
        assertTrue(!unknown.supported)
        assertEquals("未知芯片", UsbSerialCatalog.chipLabel(unknown))
    }
}
