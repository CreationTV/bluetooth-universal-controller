package com.buc.protocol.model

/** Which physical link a connection runs over. */
@kotlinx.serialization.Serializable
enum class TransportType {
    /** Bluetooth Classic SPP (RFCOMM). HC-05/HC-06 and compatible modules. */
    CLASSIC_SPP,

    /** Bluetooth Low Energy GATT. ESP32 / nRF52 / HM-10 compatible peripherals. */
    BLE_GATT,

    /** Wi-Fi TCP client (M3): bridges to a TCP server, e.g. ESP32 WiFiServer. */
    WIFI_TCP,

    /** Wi-Fi UDP datagram link (M3). */
    WIFI_UDP,

    /** USB OTG CDC-ACM serial (M3). */
    USB_SERIAL,

    /** In-app loopback device used for development and automated tests. */
    MOCK,
}

/**
 * Unified connection state (spec §4.2). Every transport reports through this enum so
 * the UI never needs to know which stack it is talking to.
 */
enum class ConnectionState {
    DISCONNECTED,
    SCANNING,
    CONNECTING,
    CONNECTED,
    DISCONNECTING,
    ERROR,
}

/** GATT write modes; only meaningful for [TransportType.BLE_GATT]. */
@kotlinx.serialization.Serializable
enum class BleWriteType {
    /** Write Request: peripheral acknowledges every chunk. Slower, reliable. */
    WITH_RESPONSE,

    /** Write Command: no per-chunk ack. Faster, needs local flow control. */
    WITHOUT_RESPONSE,
}
