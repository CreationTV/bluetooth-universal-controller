package com.buc.bluetooth.device

/**
 * One USB serial device found on the OTG bus (U2). Pure data so it is unit-testable on the JVM.
 *
 * @param deviceName stable per-port path (`/dev/bus/usb/001/002`); never a product name, so two
 *   identical VID/PID adapters are distinguishable.
 * @param driverName friendly driver family (`CH34x`, `CP21xx`, `FTDI`, `PL2303`, `CDC-ACM`) or
 *   `null` when neither the prober nor the CDC fallback recognises the device.
 * @param portCount number of serial ports exposed by the adapter (1 for most boards, 2+ for
 *   FT2232/CP2105 style dual-port parts).
 */
data class UsbSerialDeviceInfo(
    val deviceName: String,
    val vendorId: Int,
    val productId: Int,
    val manufacturer: String? = null,
    val product: String? = null,
    val driverName: String? = null,
    val portCount: Int = 1,
) {
    val supported: Boolean get() = driverName != null && portCount > 0

    val vidPid: String get() = "VID:%04X PID:%04X".format(vendorId, productId)

    /** Human title used by the device list. */
    val title: String
        get() = product?.takeIf { it.isNotBlank() }
            ?: manufacturer?.takeIf { it.isNotBlank() }
            ?: "USB 串口"

    /** Second line used by the device list. */
    val subtitle: String
        get() = buildString {
            append(vidPid)
            append(" · ")
            append(driverName ?: "未识别")
            if (portCount > 1) append(" · $portCount 端口")
            append(" · ")
            append(deviceName.substringAfterLast('/'))
        }

    fun portLabel(index: Int): String =
        if (portCount <= 1) "端口 0" else "端口 $index"
}

/**
 * VID/PID → chip and driver-class → driver family mapping (U2).
 *
 * The library's prober is authoritative for "can we open it"; this catalog supplies the labels
 * and the fallback recognition for boards whose VID/PID is not in the prober's list.
 */
object UsbSerialCatalog {

    /** Known CH340/CH341 style adapters. */
    private val CH34X = setOf(0x1A86 to 0x7523, 0x1A86 to 0x5523, 0x1A86 to 0x7522)

    /** Silicon Labs CP210x family. */
    private val CP21XX = setOf(
        0x10C4 to 0xEA60, // CP2102
        0x10C4 to 0xEA70, // CP2105 dual
        0x10C4 to 0xEA71, // CP2108 quad
        0x10C4 to 0xEA63, // CP2103
    )

    /** FTDI FT232/FT2232/FT4232/FT232H. */
    private val FTDI = setOf(
        0x0403 to 0x6001, // FT232R
        0x0403 to 0x6010, // FT2232H
        0x0403 to 0x6011, // FT4232H
        0x0403 to 0x6014, // FT232H
        0x0403 to 0x6015, // FT231X
    )

    /** Prolific PL2303 family. */
    private val PROLIFIC = setOf(0x067B to 0x2303, 0x067B to 0x23A3, 0x067B to 0x23B3)

    private val CDC_ACM = "CDC-ACM"

    /** Known chip name for the vendor/product pair, or `null` when the catalog has no entry. */
    fun knownChip(vendorId: Int, productId: Int): String? {
        val key = vendorId to productId
        return when {
            key in CH34X -> "CH340"
            key in CP21XX -> "CP210x"
            key in FTDI -> "FTDI"
            key in PROLIFIC -> "PL2303"
            else -> null
        }
    }

    /** Friendly driver family derived from the library driver class name. */
    fun driverLabelFromClassName(className: String?): String? {
        val simple = className?.substringAfterLast('.')?.removeSuffix("\$Device") ?: return null
        return when {
            simple.startsWith("Ch34x") -> "CH34x"
            simple.startsWith("Cp21xx") -> "CP21xx"
            simple.startsWith("Ftdi") -> "FTDI"
            simple.startsWith("Prolific") -> "PL2303"
            simple.startsWith("CdcAcm") -> CDC_ACM
            simple.startsWith("ChromeCcd") -> "CCD"
            simple.startsWith("GsmModem") -> "GSM"
            simple.isBlank() -> null
            else -> simple.removeSuffix("SerialDriver")
        }
    }

    /**
     * Fallback driver family for devices the prober does not return, using the catalog table or
     * the CDC interface classes. Returns `null` when the adapter is unsupported.
     */
    fun fallbackDriver(vendorId: Int, productId: Int, hasCdcInterface: Boolean): String? =
        knownChip(vendorId, productId) ?: CDC_ACM.takeIf { hasCdcInterface }

    /** Best-effort chip label for the settings/help text. */
    fun chipLabel(info: UsbSerialDeviceInfo): String =
        info.driverName ?: knownChip(info.vendorId, info.productId) ?: "未知芯片"
}
