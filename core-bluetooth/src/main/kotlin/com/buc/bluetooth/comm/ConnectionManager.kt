package com.buc.bluetooth.comm

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import com.buc.bluetooth.transport.BleTransport
import com.buc.bluetooth.transport.BluetoothTransport
import com.buc.bluetooth.transport.MockTransport
import com.buc.bluetooth.transport.SppTransport
import com.buc.bluetooth.transport.TransportError
import com.buc.bluetooth.transport.UsbSerialTransport
import com.buc.bluetooth.transport.WifiTcpTransport
import com.buc.bluetooth.transport.WifiUdpTransport
import com.buc.protocol.model.ConnectionConfig
import com.buc.protocol.model.ConnectionState
import com.buc.protocol.model.SendResult
import com.buc.protocol.model.TransportType
import com.buc.protocol.profile.ProtocolConfig
import com.buc.protocol.profile.ProtocolMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.launch

/** Result of a connect attempt, with a message ready for the UI. */
sealed interface ConnectOutcome {
    data object Connected : ConnectOutcome

    data class Failed(val message: String) : ConnectOutcome
}

/** UI-facing snapshot of one live link (M3 多设备连接扩展). */
data class ConnectionInfo(
    val deviceId: String,
    val label: String,
    val transportType: TransportType,
    val state: ConnectionState,
    val active: Boolean,
    val host: String? = null,
    val port: Int = 0,
    /** Effective USB serial parameters of the live link (spec M5 U4), null for non-USB links. */
    val usbSerial: com.buc.protocol.model.UsbSerialConfig? = null,
)

/**
 * Owns every live transport (spec §5.4, extended by M3 多设备连接).
 *
 * One link is *active* at a time: [sender] and [receiver] are bound to it, so the console,
 * the gamepad and the scheduler keep talking to a single device while other links stay
 * connected in the background and can be switched with [activate].
 */
class ConnectionManager(
    context: Context,
    private val scope: CoroutineScope,
    private val usbSerialFactory: com.buc.bluetooth.usb.UsbSerialSessionFactory =
        com.buc.bluetooth.usb.UsbSerialSessionFactoryImpl(context),
) {

    private class ManagedConnection(
        val config: ConnectionConfig,
        val transport: BluetoothTransport,
        var stateJob: Job?,
        var errorJob: Job?,
    )

    private val appContext = context.applicationContext
    private val adapter: BluetoothAdapter? =
        (appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    private val _state = MutableStateFlow(ConnectionState.DISCONNECTED)
    val state: StateFlow<ConnectionState> = _state.asStateFlow()

    private val _activeTransport = MutableStateFlow<BluetoothTransport?>(null)
    val activeTransport: StateFlow<BluetoothTransport?> = _activeTransport.asStateFlow()

    private val _connections = MutableStateFlow<List<ConnectionInfo>>(emptyList())
    val connections: StateFlow<List<ConnectionInfo>> = _connections.asStateFlow()

    private val _activeDeviceId = MutableStateFlow<String?>(null)
    val activeDeviceId: StateFlow<String?> = _activeDeviceId.asStateFlow()

    private val _logs = MutableSharedFlow<LogEntry>(
        extraBufferCapacity = 512,
        onBufferOverflow = kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST,
    )
    val logs: SharedFlow<LogEntry> = _logs.asSharedFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    /** Live links keyed by `transportType:deviceId`, insertion ordered. */
    private val live = linkedMapOf<String, ManagedConnection>()

    private var protocolModeProvider: () -> ProtocolMode = { ProtocolMode.BINARY_DEFAULT }

    val sender = DataSender(
        scope = scope,
        transportProvider = { _activeTransport.value },
        logSink = { _logs.tryEmit(it) },
    )

    val receiver = DataReceiver(
        scope = scope,
        logSink = { _logs.tryEmit(it) },
    )

    /** Combined counters for the monitor screen (active link only). */
    val stats: StateFlow<CommunicationStats> = combine(sender.stats, receiver.stats) { tx, rx ->
        CommunicationStats(
            packetsSent = tx.packetsSent,
            packetsReceived = rx.chunksReceived,
            bytesSent = tx.bytesSent,
            bytesReceived = rx.bytesReceived,
            framesDecoded = rx.framesDecoded,
            crcErrors = rx.crcErrors,
            sendFailures = tx.sendFailures,
            lastError = tx.lastError,
            lastSendAtMs = tx.lastSendAtMs,
            lastReceiveAtMs = rx.lastReceiveAtMs,
            txRatePerSec = tx.txRatePerSec,
            rxRatePerSec = rx.rxRatePerSec,
        )
    }.stateIn(scope, SharingStarted.Eagerly, CommunicationStats())

    init {
        sender.start()
    }

    val isBluetoothSupported: Boolean get() = adapter != null

    val isBluetoothEnabled: Boolean
        get() = runCatching { adapter?.isEnabled == true }.getOrDefault(false)

    /** Mock transport instance, if the active session is a mock one. */
    fun mockTransport(): MockTransport? = _activeTransport.value as? MockTransport

    suspend fun connect(
        config: ConnectionConfig,
        protocol: ProtocolConfig = ProtocolConfig.DEFAULT,
        activateWhenConnected: Boolean = true,
    ): ConnectOutcome {
        protocolModeProvider = { protocol.mode }
        if (requiresBluetooth(config.transportType)) {
            if (adapter == null) return ConnectOutcome.Failed("此设备不支持蓝牙")
            if (!isBluetoothEnabled) return ConnectOutcome.Failed("请先开启蓝牙")
        }

        val key = keyOf(config)
        // Replace an existing link with the same identity instead of stacking duplicates.
        live[key]?.let { existing -> closeManaged(key, existing) }

        val transport = try {
            createTransport(config)
        } catch (e: Exception) {
            return ConnectOutcome.Failed("无法创建链路：${e.message ?: "未知错误"}")
        }

        val managed = ManagedConnection(config, transport, null, null)
        observe(key, managed)
        _logs.tryEmit(
            LogEntry(
                timestampMs = System.currentTimeMillis(),
                direction = LogDirection.INFO,
                message = "开始连接 ${config.deviceId}（${config.transportType}）",
                transportLabel = config.transportType.name,
            ),
        )

        return try {
            transport.connect(config)
            if (transport.state.value == ConnectionState.CONNECTED) {
                live[key] = managed
                if (activateWhenConnected) {
                    bindActive(key, managed)
                } else {
                    publishConnections()
                }
                _logs.tryEmit(
                    LogEntry(
                        timestampMs = System.currentTimeMillis(),
                        direction = LogDirection.INFO,
                        message = "连接成功 ${connectionLabel(config, (transport as? UsbSerialTransport)?.activeConfig)}",
                        transportLabel = config.transportType.name,
                    ),
                )
                ConnectOutcome.Connected
            } else {
                closeManaged(key, managed)
                val message = _lastError.value ?: "连接未成功（${transport.state.value}）"
                ConnectOutcome.Failed(message)
            }
        } catch (e: Exception) {
            closeManaged(key, managed)
            val message = e.message ?: "连接失败"
            _lastError.value = message
            _logs.tryEmit(
                LogEntry(
                    timestampMs = System.currentTimeMillis(),
                    direction = LogDirection.ERROR,
                    message = message,
                    transportLabel = config.transportType.name,
                ),
            )
            ConnectOutcome.Failed(message)
        }
    }

    /** Makes an already connected link the one used by console/gamepad/scheduler. */
    fun activate(deviceId: String): Boolean {
        val entry = live.entries.firstOrNull { it.value.config.deviceId == deviceId } ?: return false
        bindActive(entry.key, entry.value)
        return true
    }

    /** Disconnects one link by device id; falls back to another link when it was active. */
    suspend fun disconnect(deviceId: String) {
        val entry = live.entries.firstOrNull { it.value.config.deviceId == deviceId } ?: return
        val wasActive = _activeDeviceId.value == deviceId
        closeManaged(entry.key, entry.value)
        if (wasActive) {
            val next = live.entries.lastOrNull()
            if (next != null) bindActive(next.key, next.value) else clearActive()
        }
        _logs.tryEmit(
            LogEntry(
                timestampMs = System.currentTimeMillis(),
                direction = LogDirection.INFO,
                message = "已断开 $deviceId",
            ),
        )
    }

    suspend fun send(bytes: ByteArray, priority: SendPriority = SendPriority.NORMAL): SendResult =
        sender.send(bytes, priority)

    /** Disconnects every link (back-compat entry point used by "全部断开"). */
    suspend fun disconnect() {
        val snapshot = live.entries.toList()
        for ((key, managed) in snapshot) {
            closeManaged(key, managed)
        }
        clearActive()
        _logs.tryEmit(
            LogEntry(
                timestampMs = System.currentTimeMillis(),
                direction = LogDirection.INFO,
                message = "已断开连接",
            ),
        )
    }

    private fun bindActive(key: String, managed: ManagedConnection) {
        _activeDeviceId.value = managed.config.deviceId
        _activeTransport.value = managed.transport
        receiver.start(managed.transport, { protocolModeProvider() })
        _state.value = managed.transport.state.value
        publishConnections()
    }

    private fun clearActive() {
        receiver.stop()
        _activeTransport.value = null
        _activeDeviceId.value = null
        _state.value = ConnectionState.DISCONNECTED
        publishConnections()
    }

    private suspend fun closeManaged(key: String, managed: ManagedConnection) {
        managed.stateJob?.cancel()
        managed.stateJob = null
        managed.errorJob?.cancel()
        managed.errorJob = null
        // Queued bytes belong to the link being closed: never replay them on another session.
        sender.cancelPending()
        runCatching { managed.transport.disconnect() }
        live.remove(key)
        if (_activeTransport.value === managed.transport) {
            _activeTransport.value = null
            _activeDeviceId.value = null
            _state.value = ConnectionState.DISCONNECTED
        }
        publishConnections()
    }

    private fun publishConnections() {
        _connections.value = live.entries.map { (_, managed) ->
            val usbParams = (managed.transport as? UsbSerialTransport)?.activeConfig
                ?: managed.config.usbSerial.takeIf { managed.config.transportType == TransportType.USB_SERIAL }
            ConnectionInfo(
                deviceId = managed.config.deviceId,
                label = connectionLabel(managed.config, usbParams),
                transportType = managed.config.transportType,
                state = managed.transport.state.value,
                active = _activeDeviceId.value == managed.config.deviceId,
                host = managed.config.host,
                port = managed.config.port,
                usbSerial = usbParams,
            )
        }
    }

    private fun observe(key: String, managed: ManagedConnection) {
        managed.stateJob = scope.launch {
            managed.transport.state.collect { next ->
                if (_activeTransport.value === managed.transport) _state.value = next
                publishConnections()
                if (next == ConnectionState.DISCONNECTED || next == ConnectionState.ERROR) {
                    // The link died on its own: drop it so the UI list stays truthful.
                    if (live[key] === managed && _activeDeviceId.value == managed.config.deviceId) {
                        live.remove(key)
                        _activeTransport.value = null
                        _activeDeviceId.value = null
                        _state.value = next
                        publishConnections()
                    }
                }
            }
        }
        managed.errorJob = scope.launch {
            managed.transport.errors.collect { error ->
                _lastError.value = error.message
                _logs.tryEmit(
                    LogEntry(
                        timestampMs = System.currentTimeMillis(),
                        direction = LogDirection.ERROR,
                        message = error.message,
                        transportLabel = managed.transport.transportType.name,
                    ),
                )
            }
        }
    }

    private fun connectionLabel(
        config: ConnectionConfig,
        usbParams: com.buc.protocol.model.UsbSerialConfig?,
    ): String = when (config.transportType) {
        TransportType.WIFI_TCP, TransportType.WIFI_UDP ->
            "${config.host ?: "?"}:${config.port}"
        TransportType.USB_SERIAL ->
            if (usbParams != null) "${config.deviceId} · ${usbParams.format()}" else config.deviceId
        else -> config.deviceId
    }

    private fun keyOf(config: ConnectionConfig): String =
        "${config.transportType.name}:${config.deviceId}"

    private fun requiresBluetooth(type: TransportType): Boolean = when (type) {
        TransportType.CLASSIC_SPP, TransportType.BLE_GATT -> true
        else -> false
    }

    private fun createTransport(config: ConnectionConfig): BluetoothTransport = when (config.transportType) {
        TransportType.MOCK -> MockTransport(scope)
        TransportType.CLASSIC_SPP -> {
            val a = adapter ?: throw IllegalStateException("蓝牙适配器不可用")
            SppTransport(scope, a)
        }

        TransportType.BLE_GATT -> {
            val a = adapter ?: throw IllegalStateException("蓝牙适配器不可用")
            BleTransport(appContext, scope, a)
        }

        TransportType.WIFI_TCP -> WifiTcpTransport(scope)
        TransportType.WIFI_UDP -> WifiUdpTransport(scope)
        TransportType.USB_SERIAL -> createUsbTransport(config)
    }

    private fun createUsbTransport(config: ConnectionConfig): BluetoothTransport {
        if (config.deviceId.isBlank()) throw IllegalStateException("未选择 USB 串口设备")
        return UsbSerialTransport(usbSerialFactory, scope)
    }

    /** Sends the protocol's stop command, used on screen exit and emergency stop. */
    suspend fun sendStopCommand(frame: com.buc.protocol.protocol.ProtocolFrame): SendResult =
        send(com.buc.protocol.protocol.FrameCodec.encode(frame), SendPriority.CONTROL)

    fun reportError(message: String) {
        _lastError.value = message
        _logs.tryEmit(
            LogEntry(
                timestampMs = System.currentTimeMillis(),
                direction = LogDirection.ERROR,
                message = message,
            ),
        )
    }

    /** Emits an INFO log line (automation, macros) so it shows up in the monitor. */
    fun reportInfo(message: String) {
        _logs.tryEmit(
            LogEntry(
                timestampMs = System.currentTimeMillis(),
                direction = LogDirection.INFO,
                message = message,
            ),
        )
    }

    fun clearError() {
        _lastError.value = null
    }
}
