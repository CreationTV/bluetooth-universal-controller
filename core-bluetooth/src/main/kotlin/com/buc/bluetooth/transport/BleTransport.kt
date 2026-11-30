package com.buc.bluetooth.transport

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import android.os.Build
import com.buc.bluetooth.gatt.BleOperationException
import com.buc.bluetooth.gatt.BleTimeoutException
import com.buc.bluetooth.gatt.GattOperationQueue
import com.buc.protocol.model.BleGattConfig
import com.buc.protocol.model.BleWriteType
import com.buc.protocol.model.ConnectionConfig
import com.buc.protocol.model.ConnectionState
import com.buc.protocol.model.SendResult
import com.buc.protocol.model.TransportType
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.util.UUID

/**
 * BLE GATT transport (spec §5.3).
 *
 * Responsibilities beyond a raw GATT wrapper:
 * - one operation at a time through [GattOperationQueue];
 * - MTU negotiation and chunking at mtu-3 bytes;
 * - three distinct write outcomes: submitted, write-completed, and (for
 *   WriteWithoutResponse) flow-controlled fire-and-forget;
 * - notification subscription before the transport reports CONNECTED, so a caller that
 *   sees CONNECTED can rely on the receive path being live.
 */
@SuppressLint("MissingPermission")
class BleTransport(
    private val context: Context,
    scope: CoroutineScope,
    private val adapter: BluetoothAdapter,
) : AbstractTransport(scope) {

    override val transportType: TransportType = TransportType.BLE_GATT

    private val queue = GattOperationQueue(scope)

    private var gatt: BluetoothGatt? = null
    private var gattConfig: BleGattConfig? = null
    private var writeCharacteristic: BluetoothGattCharacteristic? = null
    private var notifyCharacteristic: BluetoothGattCharacteristic? = null
    private var writeType: BleWriteType = BleWriteType.WITH_RESPONSE
    private var negotiatedMtu: Int = DEFAULT_MTU
    private var connectDeferred: CompletableDeferred<Unit>? = null

    private val callback = object : BluetoothGattCallback() {

        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                failSession("GATT 连接失败，状态码 $status")
                return
            }
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    val started = runCatching { g.discoverServices() }.getOrDefault(false)
                    if (!started) failSession("无法启动服务发现")
                }

                BluetoothProfile.STATE_DISCONNECTED -> {
                    val wasConnected = state.value == ConnectionState.CONNECTED
                    runCatching { g.close() }
                    gatt = null
                    setState(ConnectionState.DISCONNECTED)
                    queue.cancel("GATT 已断开")
                    if (wasConnected) {
                        emitError(TransportError.Code.DISCONNECTED, "BLE 连接已断开")
                    } else {
                        failSession("BLE 连接失败：设备主动断开")
                    }
                }
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                failSession("服务发现失败，状态码 $status")
                return
            }
            scope.launch(Dispatchers.IO) { completeSetup(g) }
        }

        override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) negotiatedMtu = mtu
            queue.complete(Unit)
        }

        override fun onDescriptorWrite(
            g: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int,
        ) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                queue.complete(Unit)
            } else {
                queue.fail("描述符写入状态码 $status")
            }
        }

        override fun onCharacteristicWrite(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int,
        ) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                queue.complete(Unit)
            } else {
                queue.fail("写入状态码 $status")
            }
        }

        @Deprecated("Deprecated in API 33, still the callback used below 33")
        override fun onCharacteristicChanged(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
        ) {
            @Suppress("DEPRECATION")
            val value = characteristic.value ?: return
            if (value.isNotEmpty()) emitIncoming(value.copyOf())
        }

        override fun onCharacteristicChanged(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
        ) {
            if (value.isNotEmpty()) emitIncoming(value.copyOf())
        }
    }

    override suspend fun connect(config: ConnectionConfig) = withContext(Dispatchers.IO) {
        val gattConfig = config.toGattConfigOrNull()
            ?: throw TransportException(
                "BLE 连接缺少特征值配置：请改用「设置 → Profile」里的 NUS / HM-10，或手动填写 Service、写入、通知三个 UUID",
            )
        if (!adapter.isEnabled) {
            setState(ConnectionState.ERROR)
            throw TransportException("蓝牙未开启")
        }
        disconnectInternal()
        setState(ConnectionState.CONNECTING)
        this@BleTransport.gattConfig = gattConfig
        writeType = gattConfig.writeType
        negotiatedMtu = DEFAULT_MTU

        val device = try {
            adapter.getRemoteDevice(config.deviceId)
        } catch (e: IllegalArgumentException) {
            setState(ConnectionState.ERROR)
            throw TransportException("设备地址无效：${config.deviceId}", e)
        }

        val deferred = CompletableDeferred<Unit>()
        connectDeferred = deferred

        val newGatt = try {
            device.connectGatt(context, false, callback, BluetoothDeviceTransport.LE)
        } catch (e: SecurityException) {
            setState(ConnectionState.ERROR)
            throw TransportException("缺少蓝牙连接权限", e)
        }
        if (newGatt == null) {
            setState(ConnectionState.ERROR)
            throw TransportException("无法创建 GATT 连接")
        }
        gatt = newGatt

        try {
            withTimeout(config.connectTimeoutMs) { deferred.await() }
        } catch (e: Exception) {
            failSession("BLE 连接超时或失败：${e.message ?: "未知错误"}")
            throw if (e is TransportException) e else TransportException("BLE 连接失败：${e.message}", e)
        }
    }

    private suspend fun completeSetup(activeGatt: BluetoothGatt) {
        val config = gattConfig ?: return failSession("缺少 GATT 配置")
        try {
            val service = activeGatt.getService(UUID.fromString(config.serviceUuid))
                ?: return failSession("未找到 Service ${config.serviceUuid}")
            writeCharacteristic = service.getCharacteristic(UUID.fromString(config.writeCharacteristicUuid))
                ?: return failSession("未找到写入特征值 ${config.writeCharacteristicUuid}")
            notifyCharacteristic = service.getCharacteristic(UUID.fromString(config.notifyCharacteristicUuid))
                ?: return failSession("未找到通知特征值 ${config.notifyCharacteristicUuid}")

            negotiateMtu(activeGatt, config.requestedMtu)
            enableNotifications(activeGatt, notifyCharacteristic!!)

            setState(ConnectionState.CONNECTED)
            connectDeferred?.complete(Unit)
        } catch (e: BleTimeoutException) {
            failSession(e.message ?: "GATT 操作超时")
        } catch (e: BleOperationException) {
            failSession(e.message ?: "GATT 操作失败")
        } catch (e: SecurityException) {
            failSession("缺少蓝牙权限：${e.message}")
        } catch (e: Exception) {
            failSession("BLE 初始化失败：${e.message}")
        }
    }

    private suspend fun negotiateMtu(g: BluetoothGatt, requested: Int) {
        if (requested <= DEFAULT_MTU) return
        try {
            queue.execute<Unit>("协商 MTU", MTU_TIMEOUT_MS) {
                if (!g.requestMtu(requested)) it.complete(Unit)
            }
        } catch (e: BleTimeoutException) {
            // Many peripherals never answer; the default MTU stays usable.
            negotiatedMtu = DEFAULT_MTU
        }
    }

    private suspend fun enableNotifications(
        g: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
    ) {
        queue.execute<Unit>("开启通知", NOTIFY_TIMEOUT_MS) { deferred ->
            if (!g.setCharacteristicNotification(characteristic, true)) {
                deferred.completeExceptionally(BleOperationException("开启通知", "setCharacteristicNotification 返回 false"))
                return@execute
            }
            val descriptor = characteristic.getDescriptor(CCCD_UUID)
            if (descriptor == null) {
                deferred.complete(Unit)
                return@execute
            }
            val started = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                g.writeDescriptor(descriptor, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) ==
                    BluetoothStatusCodes.SUCCESS
            } else {
                @Suppress("DEPRECATION")
                descriptor.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                @Suppress("DEPRECATION")
                g.writeDescriptor(descriptor)
            }
            if (!started) {
                deferred.completeExceptionally(BleOperationException("开启通知", "写入 CCCD 被拒绝"))
            }
        }
    }

    override suspend fun disconnect() {
        disconnectInternal()
        setState(ConnectionState.DISCONNECTED)
    }

    private suspend fun disconnectInternal() {
        queue.cancel("连接已关闭")
        val active = gatt
        gatt = null
        writeCharacteristic = null
        notifyCharacteristic = null
        if (active != null) {
            withContext(Dispatchers.IO) {
                runCatching { active.disconnect() }
                runCatching { active.close() }
            }
        }
        connectDeferred = null
    }

    override suspend fun send(data: ByteArray): SendResult {
        val activeGatt = gatt ?: return SendResult.Failure("BLE 未连接")
        val characteristic = writeCharacteristic ?: return SendResult.Failure("未找到写入特征值")
        if (data.isEmpty()) return SendResult.Failure("发送内容为空")

        val chunkSize = maxWriteSize()
        var offset = 0
        while (offset < data.size) {
            val length = minOf(chunkSize, data.size - offset)
            val chunk = data.copyOfRange(offset, offset + length)
            val result = writeChunk(activeGatt, characteristic, chunk)
            if (result is SendResult.Failure) return result
            offset += length
        }
        return SendResult.Success
    }

    private suspend fun writeChunk(
        g: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
        chunk: ByteArray,
    ): SendResult {
        return try {
            queue.execute<Unit>("写入 ${chunk.size}B", writeTimeoutMs()) { deferred ->
                val started = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    g.writeCharacteristic(characteristic, chunk, writeType.toGattWriteType()) ==
                        BluetoothStatusCodes.SUCCESS
                } else {
                    @Suppress("DEPRECATION")
                    characteristic.writeType = writeType.toGattWriteType()
                    @Suppress("DEPRECATION")
                    characteristic.value = chunk
                    @Suppress("DEPRECATION")
                    g.writeCharacteristic(characteristic)
                }
                if (!started) {
                    deferred.completeExceptionally(
                        BleOperationException("写入", "GATT 拒绝写入（链路忙或已断开）"),
                    )
                }
            }
            SendResult.Success
        } catch (e: BleTimeoutException) {
            if (writeType == BleWriteType.WITHOUT_RESPONSE) {
                // Submitted to the stack; there is no per-packet acknowledgement to await.
                SendResult.Success
            } else {
                emitError(TransportError.Code.TIMEOUT, "BLE 写入超时")
                SendResult.Failure("BLE 写入超时（设备未确认）")
            }
        } catch (e: BleOperationException) {
            emitError(TransportError.Code.SEND_FAILED, e.message ?: "BLE 写入失败")
            SendResult.Failure(e.message ?: "BLE 写入失败")
        } catch (e: SecurityException) {
            emitError(TransportError.Code.PERMISSION, "缺少蓝牙权限")
            SendResult.Failure("缺少蓝牙权限")
        }
    }

    private fun writeTimeoutMs(): Long =
        if (writeType == BleWriteType.WITHOUT_RESPONSE) WRITE_NO_RESPONSE_TIMEOUT_MS else WRITE_TIMEOUT_MS

    private fun BleWriteType.toGattWriteType(): Int =
        if (this == BleWriteType.WITHOUT_RESPONSE) {
            BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        } else {
            BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        }

    override fun maxWriteSize(): Int = (negotiatedMtu - ATT_OVERHEAD).coerceIn(MIN_WRITE_SIZE, MAX_WRITE_SIZE)

    private fun failSession(message: String) {
        setState(ConnectionState.ERROR)
        emitError(TransportError.Code.GATT_ERROR, message)
        queue.cancel(message)
        val deferred = connectDeferred
        connectDeferred = null
        if (deferred != null && !deferred.isCompleted) {
            deferred.completeExceptionally(TransportException(message))
        }
        val active = gatt
        gatt = null
        if (active != null) runCatching { active.close() }
    }

    companion object {
        val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805F9B34FB")

        const val DEFAULT_MTU = 23
        const val ATT_OVERHEAD = 3
        const val MIN_WRITE_SIZE = 20
        const val MAX_WRITE_SIZE = 512
        const val MTU_TIMEOUT_MS = 2_000L
        const val NOTIFY_TIMEOUT_MS = 3_000L
        const val WRITE_TIMEOUT_MS = 3_000L
        const val WRITE_NO_RESPONSE_TIMEOUT_MS = 300L
    }
}

/** Transport flag constant, kept private to avoid importing the deprecated symbol. */
private object BluetoothDeviceTransport {
    const val LE = 2 // BluetoothDevice.TRANSPORT_LE
}
