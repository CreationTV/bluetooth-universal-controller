package com.buc.bluetooth.usb

import com.buc.protocol.model.UsbSerialConfig

/**
 * One opened USB serial port (spec M5 U3).
 *
 * The interface keeps Android's USB classes and the `usb-serial-for-android` types out of the
 * transport, so the transport's open/close/write/read behaviour can be unit-tested on the JVM
 * with a fake session. Implementations live in [UsbSerialSessionFactoryImpl].
 */
interface UsbSerialSession {

    /** Human readable identification, e.g. `CH340 (port 0)`. */
    val label: String

    /**
     * Opens the port and applies [config].
     *
     * Implementations must release every resource they acquired when this method throws: an
     * open failure must never leave a claimed interface or an open device connection behind.
     */
    fun open(config: UsbSerialConfig)

    /**
     * Reads up to [length] bytes into [dest].
     *
     * @return number of bytes read, or `-1` when no data arrived before [timeoutMs].
     */
    fun read(dest: ByteArray, length: Int, timeoutMs: Int): Int

    /** Writes [data]; throws [UsbSerialException] on timeout or I/O error. */
    fun write(data: ByteArray, timeoutMs: Int)

    /** Releases the port and the device connection. Safe to call more than once. */
    fun close()
}

/** Creates a session for a USB device name + port index; throws [UsbSerialException] when unavailable. */
interface UsbSerialSessionFactory {
    fun create(deviceName: String, portIndex: Int): UsbSerialSession
}

/** User-facing USB serial failure with a Chinese message (spec M5 U1/U3). */
class UsbSerialException(message: String, cause: Throwable? = null) : Exception(message, cause)
