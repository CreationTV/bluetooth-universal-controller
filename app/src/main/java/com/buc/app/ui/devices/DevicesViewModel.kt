package com.buc.app.ui.devices

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.buc.app.di.AppContainer
import com.buc.bluetooth.comm.ConnectOutcome
import com.buc.bluetooth.comm.ConnectionInfo
import com.buc.bluetooth.device.UsbSerialDeviceInfo
import com.buc.bluetooth.device.UsbSerialProbe
import com.buc.protocol.model.ConnectionConfig
import com.buc.protocol.model.ConnectionState
import com.buc.protocol.model.DiscoveredDevice
import com.buc.protocol.model.TransportType
import com.buc.protocol.profile.BleEndpoint
import com.buc.protocol.profile.BleEndpointResolver
import com.buc.protocol.profile.DeviceProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Drives the device discovery / connection screen (spec §4, extended by M3 Wi-Fi/USB/multi-device). */
class DevicesViewModel(private val container: AppContainer) : ViewModel() {

    private val manager = container.connectionManager
    private val scanner = container.scanner

    val connectionState: StateFlow<ConnectionState> = manager.state
    val devices: StateFlow<List<DiscoveredDevice>> = scanner.devices
    val isScanning: StateFlow<Boolean> = scanner.isScanning
    val scanError: StateFlow<String?> = scanner.error
    val lastError: StateFlow<String?> = manager.lastError
    val activeProfile: StateFlow<DeviceProfile> = container.activeProfile

    /** Every live link, for the M3 multi-device list. */
    val connections: StateFlow<List<ConnectionInfo>> = manager.connections

    val activeDeviceId: StateFlow<String?> = manager.activeDeviceId

    val profiles: StateFlow<List<DeviceProfile>> = container.profileRepository.profiles
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _activeDevice = MutableStateFlow<DiscoveredDevice?>(null)
    val activeDevice: StateFlow<DiscoveredDevice?> = _activeDevice.asStateFlow()

    private val _toast = MutableStateFlow<String?>(null)
    val toast: StateFlow<String?> = _toast.asStateFlow()

    // --- M3 Wi-Fi / USB serial connection fields ---------------------------------

    private val _wifiHost = MutableStateFlow("192.168.4.1")
    val wifiHost: StateFlow<String> = _wifiHost.asStateFlow()

    private val _wifiPort = MutableStateFlow("3333")
    val wifiPort: StateFlow<String> = _wifiPort.asStateFlow()

    private val _wifiUdp = MutableStateFlow(false)
    val wifiUdp: StateFlow<Boolean> = _wifiUdp.asStateFlow()

    private val _usbDevices = MutableStateFlow<List<UsbSerialDeviceInfo>>(emptyList())
    val usbDevices: StateFlow<List<UsbSerialDeviceInfo>> = _usbDevices.asStateFlow()

    init {
        manager.lastError
        refreshUsbDevices()
        viewModelScope.launch {
            UsbSerialProbe.observe(container.appContext).collect { _usbDevices.value = it }
        }
    }

    fun setWifiHost(value: String) {
        _wifiHost.value = value
    }

    fun setWifiPort(value: String) {
        _wifiPort.value = value
    }

    fun setWifiUdp(value: Boolean) {
        _wifiUdp.value = value
    }

    /** Connects over Wi-Fi TCP/UDP (M3-4). */
    fun connectWifi() {
        val host = _wifiHost.value.trim()
        val port = _wifiPort.value.toIntOrNull()
        if (host.isEmpty() || port == null || port !in 1..65_535) {
            _toast.value = "请填写有效的 IP 和端口（1–65535）"
            return
        }
        val type = if (_wifiUdp.value) TransportType.WIFI_UDP else TransportType.WIFI_TCP
        val deviceId = "$host:$port"
        viewModelScope.launch {
            val profile = container.activeProfile.value
            val config = ConnectionConfig(
                deviceId = deviceId,
                transportType = type,
                host = host,
                port = port,
            )
            val outcome = manager.connect(config, profile.protocol)
            _toast.value = when (outcome) {
                ConnectOutcome.Connected -> "已连接 $deviceId（${if (type == TransportType.WIFI_UDP) "UDP" else "TCP"}）"
                is ConnectOutcome.Failed -> outcome.message
            }
            container.connectionHistoryRepository.record(
                deviceId = deviceId,
                deviceName = "Wi-Fi ${if (type == TransportType.WIFI_UDP) "UDP" else "TCP"}",
                transportType = type.name,
                success = outcome is ConnectOutcome.Connected,
                message = (outcome as? ConnectOutcome.Failed)?.message,
            )
        }
    }

    /** Re-reads attached USB serial devices (M5 U2). */
    fun refreshUsbDevices() {
        _usbDevices.value = UsbSerialProbe.listDevices(container.appContext)
    }

    /** Requests permission and connects one USB serial device + port (M5 U2/U4). */
    fun connectUsb(info: UsbSerialDeviceInfo, portIndex: Int = 0) {
        refreshUsbDevices()
        val context = container.appContext
        val device = UsbSerialProbe.deviceByName(context, info.deviceName)
        if (device == null) {
            _toast.value = "USB 设备已拔出"
            return
        }
        if (!UsbSerialProbe.hasPermission(context, device)) {
            UsbSerialProbe.requestPermission(context, device) { granted ->
                if (granted) {
                    connectUsbNow(info, portIndex)
                } else {
                    _toast.value = "USB 权限被拒绝"
                }
            }
            return
        }
        connectUsbNow(info, portIndex)
    }

    private fun connectUsbNow(info: UsbSerialDeviceInfo, portIndex: Int) {
        viewModelScope.launch {
            val profile = container.activeProfile.value
            val config = ConnectionConfig(
                deviceId = info.deviceName,
                transportType = TransportType.USB_SERIAL,
                usbPort = portIndex,
                usbSerial = profile.usbSerial,
            )
            val outcome = manager.connect(config, profile.protocol)
            _toast.value = when (outcome) {
                ConnectOutcome.Connected -> "已连接 ${info.title}（${profile.usbSerial.format()}）"
                is ConnectOutcome.Failed -> outcome.message
            }
            container.connectionHistoryRepository.record(
                deviceId = info.deviceName,
                deviceName = info.title,
                transportType = TransportType.USB_SERIAL.name,
                success = outcome is ConnectOutcome.Connected,
                message = (outcome as? ConnectOutcome.Failed)?.message,
            )
        }
    }

    /** Switches the active link without disconnecting the others. */
    fun activate(deviceId: String) {
        if (manager.activate(deviceId)) {
            _toast.value = "已切换活动链路：$deviceId"
        }
    }

    /** Disconnects one link; the active one falls back to another live link. */
    fun disconnect(deviceId: String) {
        viewModelScope.launch {
            manager.disconnect(deviceId)
            _toast.value = "已断开 $deviceId"
        }
    }

    fun startScan() {
        scanner.start()
    }

    fun stopScan() {
        scanner.stop()
    }

    fun refreshScan() {
        scanner.clear()
        scanner.start()
    }

    fun connect(device: DiscoveredDevice) {
        viewModelScope.launch {
            val profile = container.activeProfile.value
            var outcome: ConnectOutcome = ConnectOutcome.Failed("未尝试连接")
            var endpointUsed: BleEndpoint? = null
            for (endpoint in BleEndpointResolver.attemptOrder(profile)) {
                outcome = manager.connect(buildConfig(device, endpoint), profile.protocol)
                if (outcome is ConnectOutcome.Connected) {
                    endpointUsed = endpoint
                    break
                }
            }
            when (outcome) {
                ConnectOutcome.Connected -> {
                    _activeDevice.value = device
                    container.preferences.setLastDevice(device.deviceId, device.transportType.name)
                    container.connectionHistoryRepository.record(
                        deviceId = device.deviceId,
                        deviceName = device.name,
                        transportType = device.transportType.name,
                        success = true,
                        message = endpointUsed?.label?.let { "特征值使用 $it" },
                    )
                    _toast.value = if (endpointUsed?.label != null) {
                        "已连接 ${device.name ?: device.deviceId}（特征值：${endpointUsed.label}）"
                    } else {
                        "已连接 ${device.name ?: device.deviceId}"
                    }
                }

                is ConnectOutcome.Failed -> {
                    val message = if (device.transportType == TransportType.BLE_GATT) {
                        outcome.message + "\n提示：在「设置 → Profile」里选用 Nordic UART (NUS) 或 HM-10 / FFE0，或手动填写三个 UUID"
                    } else {
                        outcome.message
                    }
                    _toast.value = message
                    container.connectionHistoryRepository.record(
                        deviceId = device.deviceId,
                        deviceName = device.name,
                        transportType = device.transportType.name,
                        success = false,
                        message = message,
                    )
                }
            }
        }
    }

    /** Starts the in-app loopback device (spec §19) without any hardware. */
    fun connectMock() {
        connect(
            DiscoveredDevice(
                deviceId = "MOCK-0001",
                name = "Mock 回环设备",
                transportType = TransportType.MOCK,
                bonded = false,
            ),
        )
    }

    /** Reconnects to the last device of a saved profile. */
    fun connectProfile(profile: DeviceProfile) {
        val deviceId = profile.lastConnectedDeviceId
        if (deviceId == null) {
            _toast.value = "该 Profile 还没有连接记录，请先扫描并连接一次"
            return
        }
        connect(
            DiscoveredDevice(
                deviceId = deviceId,
                name = profile.lastConnectedDeviceName,
                transportType = profile.transportType,
            ),
        )
    }

    fun disconnect() {
        viewModelScope.launch {
            manager.disconnect()
            _activeDevice.value = null
            _toast.value = "已断开"
        }
    }

    fun selectProfile(id: String) {
        viewModelScope.launch { container.selectProfile(id) }
    }

    fun consumeToast() {
        _toast.value = null
    }

    fun clearError() {
        manager.clearError()
    }

    private fun buildConfig(device: DiscoveredDevice, endpoint: BleEndpoint): ConnectionConfig {
        val isBle = device.transportType == TransportType.BLE_GATT
        return ConnectionConfig(
            deviceId = device.deviceId,
            transportType = device.transportType,
            serviceUuid = endpoint.serviceUuid.takeIf { isBle },
            writeCharacteristicUuid = endpoint.writeCharacteristicUuid.takeIf { isBle },
            notifyCharacteristicUuid = endpoint.notifyCharacteristicUuid.takeIf { isBle },
            writeType = endpoint.writeType,
        )
    }
}
