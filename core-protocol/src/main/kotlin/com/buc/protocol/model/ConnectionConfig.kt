package com.buc.protocol.model

/** Serialisable description of a BLE GATT peripheral layout. */
@kotlinx.serialization.Serializable
data class BleGattConfig(
    val serviceUuid: String,
    val writeCharacteristicUuid: String,
    val notifyCharacteristicUuid: String,
    val writeType: BleWriteType = BleWriteType.WITH_RESPONSE,
    /** Requested ATT MTU. The negotiated value can be lower. */
    val requestedMtu: Int = 247,
)

/**
 * Everything a transport needs in order to connect (spec §5.1).
 *
 * @param deviceId transport specific identifier: a MAC address for SPP, a MAC address
 *   for BLE when available, or the stable device key stored in the profile database.
 *   BLE peripherals may use random addresses, so this id is never treated as a
 *   permanent identity by the UI layer.
 */
data class ConnectionConfig(
    val deviceId: String,
    val transportType: TransportType,
    val serviceUuid: String? = null,
    val writeCharacteristicUuid: String? = null,
    val notifyCharacteristicUuid: String? = null,
    val writeType: BleWriteType = BleWriteType.WITH_RESPONSE,
    val connectTimeoutMs: Long = 15_000L,
    /** M3: Wi-Fi endpoint host (IP or hostname); unused by Bluetooth transports. */
    val host: String? = null,
    /** M3: Wi-Fi endpoint port (TCP server or UDP peer). */
    val port: Int = 0,
    /** U1: USB serial port index inside the device (multi-port adapters); unused elsewhere. */
    val usbPort: Int = 0,
    /** U1: line parameters for [TransportType.USB_SERIAL]; ignored by other transports. */
    val usbSerial: UsbSerialConfig = UsbSerialConfig(),
) {
    fun toGattConfigOrNull(): BleGattConfig? {
        val service = serviceUuid ?: return null
        val write = writeCharacteristicUuid ?: return null
        val notify = notifyCharacteristicUuid ?: return null
        return BleGattConfig(
            serviceUuid = service,
            writeCharacteristicUuid = write,
            notifyCharacteristicUuid = notify,
            writeType = writeType,
        )
    }

    /** True when [host] and [port] describe a usable Wi-Fi endpoint. */
    fun hasWifiEndpoint(): Boolean = !host.isNullOrBlank() && port in 1..65_535
}

/** Unified result of a send attempt (spec §5.1). */
sealed interface SendResult {
    data object Success : SendResult

    data class Failure(val reason: String) : SendResult

    data object Cancelled : SendResult
}

/** A scan result, normalised across Classic discovery and BLE scanning. */
data class DiscoveredDevice(
    val deviceId: String,
    val name: String?,
    val transportType: TransportType,
    val rssi: Int? = null,
    val bonded: Boolean = false,
    val lastSeenElapsedMs: Long = 0L,
)
