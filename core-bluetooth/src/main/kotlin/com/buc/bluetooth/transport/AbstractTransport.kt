package com.buc.bluetooth.transport

import com.buc.protocol.model.ConnectionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Shared plumbing for every transport: state machine, incoming byte stream and error
 * reporting. Keeps the concrete transports focused on their own stack.
 */
abstract class AbstractTransport(protected val scope: CoroutineScope) : BluetoothTransport {

    private val _state = MutableStateFlow(ConnectionState.DISCONNECTED)
    final override val state: StateFlow<ConnectionState> = _state.asStateFlow()

    // Raw bytes are hot; a slow collector may drop older chunks, never block the stack.
    private val _incomingData = MutableSharedFlow<ByteArray>(
        extraBufferCapacity = 256,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    final override val incomingData: SharedFlow<ByteArray> = _incomingData.asSharedFlow()

    private val _errors = MutableSharedFlow<TransportError>(
        extraBufferCapacity = 32,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    final override val errors: SharedFlow<TransportError> = _errors.asSharedFlow()

    protected fun setState(next: ConnectionState) {
        _state.value = next
    }

    protected fun emitIncoming(bytes: ByteArray) {
        if (bytes.isNotEmpty()) _incomingData.tryEmit(bytes)
    }

    protected fun emitError(code: TransportError.Code, message: String) {
        _errors.tryEmit(TransportError(code, message))
    }

    protected val isConnected: Boolean
        get() = _state.value == ConnectionState.CONNECTED
}
