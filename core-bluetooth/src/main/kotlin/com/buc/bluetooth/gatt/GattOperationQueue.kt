package com.buc.bluetooth.gatt

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout

/**
 * Serialises every asynchronous GATT operation (spec §5.3 "BLE 操作队列").
 *
 * Android's GATT API allows only one operation at a time per connection; issuing a
 * second one before the callback of the first silently drops it. This queue coroutine-
 * -style API makes that guarantee explicit:
 *
 * - [execute] takes the mutex, starts the operation and suspends until the matching
 *   GATT callback completes it, or the timeout expires;
 * - [complete] / [fail] are called from the [android.bluetooth.BluetoothGattCallback]
 *   with the same connection.
 *
 * A timed out operation is reported as [BleTimeoutException] so the sender can decide
 * whether a write was submitted or definitely failed.
 */
class GattOperationQueue(private val scope: CoroutineScope) {

    private val mutex = Mutex()

    @Volatile
    private var pending: CompletableDeferred<Any?>? = null

    @Volatile
    private var pendingName: String = ""

    val isBusy: Boolean get() = pending != null

    val currentOperation: String get() = pendingName

    /**
     * Runs [start] and waits for [complete] to be called, with [timeoutMs].
     *
     * @throws BleOperationException when the callback reports a failure.
     * @throws BleTimeoutException when no callback arrives in time.
     */
    suspend fun <T> execute(
        name: String,
        timeoutMs: Long,
        start: (CompletableDeferred<T>) -> Unit,
    ): T = mutex.withLock {
        @Suppress("UNCHECKED_CAST")
        val deferred = CompletableDeferred<Any?>() as CompletableDeferred<T>
        pending = deferred as CompletableDeferred<Any?>
        pendingName = name
        try {
            try {
                start(deferred)
            } catch (e: SecurityException) {
                throw BleOperationException(name, "缺少蓝牙权限：${e.message}")
            }
            withTimeout(timeoutMs) { deferred.await() }
        } catch (e: TimeoutCancellationException) {
            throw BleTimeoutException(name, timeoutMs)
        } finally {
            pending = null
            pendingName = ""
        }
    }

    /** Called from a GATT callback for the operation currently in flight. */
    fun complete(value: Any? = Unit) {
        pending?.complete(value)
    }

    /** Called from a GATT callback when the operation failed. */
    fun fail(message: String) {
        pending?.completeExceptionally(BleOperationException(pendingName, message))
    }

    /** Cancels the in-flight operation, e.g. when the connection drops. */
    fun cancel(message: String) {
        pending?.completeExceptionally(BleOperationException(pendingName, message))
        pending = null
    }

    /** Runs a fire-and-forget block outside the queue, e.g. closing the GATT. */
    fun launchDetached(block: suspend () -> Unit) {
        scope.launch { block() }
    }
}

/** A GATT operation failed with a status or a permission problem. */
class BleOperationException(operation: String, message: String) : Exception("$operation 失败：$message")

/** A GATT callback never arrived within the timeout. */
class BleTimeoutException(operation: String, timeoutMs: Long) :
    Exception("$operation 超时（${timeoutMs}ms 内未收到回调）")
