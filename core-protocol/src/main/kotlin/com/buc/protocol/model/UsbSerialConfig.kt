package com.buc.protocol.model

import kotlinx.serialization.Serializable

/** Parity bit mode for a USB serial port (U1, roadmap §U1). */
@Serializable
enum class UsbParity(val label: String, val letter: Char) {
    NONE("无校验", 'N'),
    ODD("奇校验", 'O'),
    EVEN("偶校验", 'E'),
    MARK("标记校验", 'M'),
    SPACE("空格校验", 'S'),
}

/** Hardware or software flow control for a USB serial port. */
@Serializable
enum class UsbFlowControl(val label: String) {
    NONE("无流控"),
    RTS_CTS("RTS/CTS"),
    DTR_DSR("DTR/DSR"),
    XON_XOFF("XON/XOFF"),
}

/** Accepted baud-rate limits and the values shown as quick picks. */
object UsbBaudRates {
    const val MIN = 50
    const val MAX = 3_000_000

    /** Common MCU-friendly rates shown as chips before the custom input. */
    val COMMON = listOf(9_600, 19_200, 38_400, 57_600, 115_200, 230_400, 460_800, 921_600)
}

/**
 * Serial line parameters for the USB OTG serial transport (U1).
 *
 * Defaults match the firmware examples in `docs/mcu/`: **115200 8N1, no flow control,
 * DTR/RTS asserted** so boards that reset from the line state boot normally.
 */
@Serializable
data class UsbSerialConfig(
    val baudRate: Int = 115_200,
    val dataBits: Int = 8,
    val stopBits: Int = 1,
    val parity: UsbParity = UsbParity.NONE,
    val flowControl: UsbFlowControl = UsbFlowControl.NONE,
    val dtr: Boolean = true,
    val rts: Boolean = true,
) {
    /** Clamps every field into a representable range; never throws. */
    fun sanitized(): UsbSerialConfig = copy(
        baudRate = baudRate.coerceIn(UsbBaudRates.MIN, UsbBaudRates.MAX),
        dataBits = dataBits.coerceIn(5, 8),
        stopBits = stopBits.coerceIn(1, 2),
    )

    /**
     * Returns a Chinese validation message when the values cannot be used to open a port,
     * or `null` when they are valid. Raw values are checked (not clamped), so an out-of-range
     * edit is rejected before connecting (roadmap §U1).
     */
    fun validate(): String? {
        if (baudRate !in UsbBaudRates.MIN..UsbBaudRates.MAX) {
            return "波特率需在 ${UsbBaudRates.MIN}–${UsbBaudRates.MAX} 之间"
        }
        if (dataBits !in 5..8) return "数据位只能是 5、6、7 或 8"
        if (stopBits !in 1..2) return "停止位只能是 1 或 2"
        return null
    }

    fun isValid(): Boolean = validate() == null

    /** Compact label such as `115200 8N1` or `9600 8E2 · RTS/CTS`. */
    fun format(): String {
        val base = "$baudRate $dataBits${parity.letter}$stopBits"
        return if (flowControl == UsbFlowControl.NONE) base else "$base · ${flowControl.label}"
    }

    companion object {
        val DEFAULT = UsbSerialConfig()

        /** Helpful for UIs that need to show a preset list next to a custom baud field. */
        val QUICK_PICKS = UsbBaudRates.COMMON
    }
}
