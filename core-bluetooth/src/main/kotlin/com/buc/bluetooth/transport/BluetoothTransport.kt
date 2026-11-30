package com.buc.bluetooth.transport

import com.buc.protocol.model.ConnectionConfig
import com.buc.protocol.model.ConnectionState
import com.buc.protocol.model.SendResult
import com.buc.protocol.model.TransportType
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The single abstraction the rest of the app talks to (spec §5.1).
 *
 * Implementations: [SppTransport], [BleTransport], [MockTransport]. Callers never see
 * sockets or GATT objects, which is what makes the mock device and the protocol tests
 * possible without hardware.
 */
interface BluetoothTransport {

    val transportType: TransportType

    /** Unified connection state, updated from the transport's own callbacks. */
    val state: StateFlow<ConnectionState>

    /** Raw bytes as they arrive. Framing is not applied here. */
    val incomingData: SharedFlow<ByteArray>

    /** Human readable error reports for the log / monitor screen. */
    val errors: SharedFlow<TransportError>

    /** Connects or throws a [TransportException]; [state] ends CONNECTED or ERROR. */
    suspend fun connect(config: ConnectionConfig)

    suspend fun disconnect()

    /** Sends one already encoded message; may split it for BLE MTU. */
    suspend fun send(data: ByteArray): SendResult

    /** Negotiated payload size per write, or a conservative default before connect. */
    fun maxWriteSize(): Int
}

/** A transport failure that carries a user-visible Chinese message. */
class TransportException(
    override val message: String,
    override val cause: Throwable? = null,
) : Exception(message, cause)

/** Report of a transport level problem; shown in the communication monitor. */
data class TransportError(
    val code: Code,
    val message: String,
) {
    enum class Code { CONNECT_FAILED, DISCONNECTED, SEND_FAILED, GATT_ERROR, TIMEOUT, PERMISSION }
}
