package com.buc.protocol.profile

import com.buc.protocol.automation.AutomationConfig
import com.buc.protocol.command.CommandMapping
import com.buc.protocol.control.JoystickConfig
import com.buc.protocol.layout.GamepadLayout
import com.buc.protocol.model.BleWriteType
import com.buc.protocol.model.TransportType
import com.buc.protocol.model.UsbSerialConfig
import com.buc.protocol.protocol.LineEnding
import com.buc.protocol.protocol.ProtocolField
import kotlinx.serialization.Serializable

/** How outgoing user data is framed (spec §6.1–§6.3). */
@Serializable
enum class ProtocolMode {
    /** The built-in 0xAA55 binary frame (see DefaultProtocol). */
    BINARY_DEFAULT,

    /** Plain ASCII text, optionally terminated per [ProtocolConfig.asciiLineEnding]. */
    ASCII,

    /** Raw bytes typed as HEX, no framing at all. */
    HEX,

    /** M2: user supplied frame template with payload injection point. */
    CUSTOM_BINARY,
}

/**
 * Per-profile protocol behaviour (spec §13). Kept separate from the transport config so
 * the same device can be driven with a different protocol without re-pairing.
 */
@Serializable
data class ProtocolConfig(
    val mode: ProtocolMode = ProtocolMode.BINARY_DEFAULT,
    val asciiLineEnding: LineEnding = LineEnding.LF,
    /** Compact HEX display separator, empty means no separators. */
    val hexSeparator: String = " ",
    /** Only used by [ProtocolMode.CUSTOM_BINARY]; hex string prefix. */
    val customHeaderHex: String = "AA55",
    /** Only used by [ProtocolMode.CUSTOM_BINARY]; append CRC16 when true. */
    val customIncludeCrc: Boolean = true,
    /** Periodic control frame interval, 20–1000 ms (spec §10.3: 20–50 Hz). */
    val periodicIntervalMs: Int = 33,
    /** Heartbeat interval; 0 disables it (spec §15.2). */
    val heartbeatIntervalMs: Int = 5_000,
    /** Send only when the snapshot changed instead of every tick (spec §10.3). */
    val changeOnlySending: Boolean = true,
    /** Append the emergency stop flag to the stop command. */
    val stopOnDisconnect: Boolean = true,
    /**
     * MCU-side control timeout in ms (spec §15.2: 300–500 recommended). The App cannot
     * enforce this, it is written into the profile so the MCU side can be configured to match.
     */
    val safetyTimeoutMs: Int = 400,
    /** M3: decoded payload layout shown by the monitor and the advanced protocol editor. */
    val fields: List<ProtocolField> = emptyList(),
) {
    fun sanitized(): ProtocolConfig = copy(
        periodicIntervalMs = periodicIntervalMs.coerceIn(20, 1_000),
        heartbeatIntervalMs = heartbeatIntervalMs.coerceIn(0, 60_000),
        hexSeparator = hexSeparator.take(4),
        customHeaderHex = customHeaderHex.take(64),
        safetyTimeoutMs = safetyTimeoutMs.coerceIn(100, 5_000),
        fields = fields.take(32).map { it.sanitized() },
    )

    companion object {
        val DEFAULT = ProtocolConfig()
    }
}

/**
 * A reusable device configuration (spec §13): transport, protocol, layout, mapping and
 * joystick tuning all in one serialisable object that maps 1:1 to a Room row.
 */
@Serializable
data class DeviceProfile(
    val id: String = DEFAULT_ID,
    val name: String = "默认设备",
    val transportType: TransportType = TransportType.MOCK,
    val serviceUuid: String = "",
    val writeCharacteristicUuid: String = "",
    val notifyCharacteristicUuid: String = "",
    val writeType: BleWriteType = BleWriteType.WITH_RESPONSE,
    /** M3: Wi-Fi TCP/UDP endpoint. */
    val host: String = "",
    val port: Int = 0,
    /** U1: USB OTG serial line parameters (baud rate, framing, flow control, DTR/RTS). */
    val usbSerial: UsbSerialConfig = UsbSerialConfig(),
    val protocol: ProtocolConfig = ProtocolConfig.DEFAULT,
    val joystick: JoystickConfig = JoystickConfig.DEFAULT,
    val layout: GamepadLayout = GamepadLayout.DEFAULT,
    val mapping: CommandMapping = CommandMapping.DEFAULT,
    val automation: AutomationConfig = AutomationConfig(),
    val lastConnectedDeviceId: String? = null,
    val lastConnectedDeviceName: String? = null,
    val updatedAtMs: Long = 0L,
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
) {
    fun sanitized(): DeviceProfile = copy(
        protocol = protocol.sanitized(),
        joystick = joystick.sanitized(),
        layout = layout.sanitized(),
        mapping = mapping.sanitized(),
        name = name.take(64).ifBlank { "未命名设备" },
        host = host.trim().take(64),
        port = port.coerceIn(0, 65_535),
        usbSerial = usbSerial.sanitized(),
        automation = automation.sanitized(),
        serviceUuid = serviceUuid.trim(),
        writeCharacteristicUuid = writeCharacteristicUuid.trim(),
        notifyCharacteristicUuid = notifyCharacteristicUuid.trim(),
    )

    companion object {
        const val DEFAULT_ID = "default"
        const val CURRENT_SCHEMA_VERSION = 1

        /** Profile used before any user configuration exists. */
        val DEFAULT = DeviceProfile()

        /** BLE defaults for the widely used HM-10 style module (service FFE0). */
        val BLE_HM10 = DeviceProfile(
            id = "ble-hm10",
            name = "HM-10 / FFE0",
            transportType = TransportType.BLE_GATT,
            serviceUuid = "0000FFE0-0000-1000-8000-00805F9B34FB",
            writeCharacteristicUuid = "0000FFE1-0000-1000-8000-00805F9B34FB",
            notifyCharacteristicUuid = "0000FFE1-0000-1000-8000-00805F9B34FB",
            writeType = BleWriteType.WITH_RESPONSE,
        )

        /** Nordic UART Service defaults for ESP32 / nRF52 boards. */
        val BLE_NUS = DeviceProfile(
            id = "ble-nus",
            name = "Nordic UART (NUS)",
            transportType = TransportType.BLE_GATT,
            serviceUuid = "6E400001-B5A3-F393-E0A9-E50E24DCCA9E",
            writeCharacteristicUuid = "6E400002-B5A3-F393-E0A9-E50E24DCCA9E",
            notifyCharacteristicUuid = "6E400003-B5A3-F393-E0A9-E50E24DCCA9E",
            writeType = BleWriteType.WITHOUT_RESPONSE,
        )

        /** M3: ESP32 soft-AP style Wi-Fi TCP endpoint (adjust host/port in settings). */
        val WIFI_ESP32 = DeviceProfile(
            id = "wifi-esp32",
            name = "ESP32 Wi-Fi (TCP)",
            transportType = TransportType.WIFI_TCP,
            host = "192.168.4.1",
            port = 3333,
        )
    }
}
