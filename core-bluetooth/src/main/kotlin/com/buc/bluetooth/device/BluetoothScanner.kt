package com.buc.bluetooth.device

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.SystemClock
import com.buc.protocol.model.DiscoveredDevice
import com.buc.protocol.model.TransportType
import com.buc.protocol.protocol.AsciiCodec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

/**
 * Discovers both Classic and BLE devices and merges them into one list (spec §4.1).
 *
 * Classic and BLE are separate stacks with separate discovery APIs; the same physical
 * board may appear twice (once per transport), so results are keyed by MAC + transport
 * and the UI lets the user pick the link type.
 */
class BluetoothScanner(
    context: Context,
    private val scope: CoroutineScope,
) {

    enum class ScanMode { CLASSIC, BLE, BOTH }

    private val appContext = context.applicationContext
    private val adapter: BluetoothAdapter? =
        (appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    private val found = ConcurrentHashMap<String, DiscoveredDevice>()

    private val _devices = MutableStateFlow<List<DiscoveredDevice>>(emptyList())
    val devices: StateFlow<List<DiscoveredDevice>> = _devices.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private var receiverRegistered = false
    private var mode: ScanMode = ScanMode.BOTH

    private val classicReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                BluetoothDevice.ACTION_FOUND -> {
                    @Suppress("DEPRECATION")
                    val device: BluetoothDevice? = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                    val rssi = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE).toInt()
                    if (device != null) addClassic(device, rssi)
                }

                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                    if (mode == ScanMode.CLASSIC) finishScanning()
                }
            }
        }
    }

    private val bleCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            addBle(result)
        }

        override fun onBatchScanResults(results: MutableList<ScanResult>) {
            results.forEach { addBle(it) }
        }

        override fun onScanFailed(errorCode: Int) {
            _error.value = "BLE 扫描失败，错误码 $errorCode"
            finishScanning()
        }
    }

    val isBluetoothAvailable: Boolean get() = adapter != null

    fun start(scanMode: ScanMode = ScanMode.BOTH) {
        val bluetooth = adapter ?: run {
            _error.value = "此设备不支持蓝牙"
            return
        }
        if (!runCatching { bluetooth.isEnabled }.getOrDefault(false)) {
            _error.value = "请先开启蓝牙"
            return
        }
        stop()
        mode = scanMode
        _error.value = null
        _devices.value = emptyList()
        found.clear()
        _isScanning.value = true
        val missing = BluetoothPermissions.missingForScanning(appContext)
        if (missing.isNotEmpty()) {
            _error.value = "缺少蓝牙扫描权限"
            _isScanning.value = false
            return
        }
        try {
            if (scanMode == ScanMode.CLASSIC || scanMode == ScanMode.BOTH) startClassic(bluetooth)
            if (scanMode == ScanMode.BLE || scanMode == ScanMode.BOTH) startBle(bluetooth)
        } catch (e: SecurityException) {
            _error.value = "缺少蓝牙扫描权限"
            finishScanning()
        }
    }

    private fun startClassic(bluetooth: BluetoothAdapter) {
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            appContext.registerReceiver(classicReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            appContext.registerReceiver(classicReceiver, filter)
        }
        receiverRegistered = true
        if (bluetooth.isDiscovering) bluetooth.cancelDiscovery()
        bluetooth.startDiscovery()
    }

    private fun startBle(bluetooth: BluetoothAdapter) {
        val scanner = bluetooth.bluetoothLeScanner ?: run {
            _error.value = "BLE 扫描器不可用"
            return
        }
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()
        scanner.startScan(null, settings, bleCallback)
    }

    fun stop() {
        val bluetooth = adapter
        if (bluetooth != null) {
            runCatching { if (bluetooth.isDiscovering) bluetooth.cancelDiscovery() }
            runCatching { bluetooth.bluetoothLeScanner?.stopScan(bleCallback) }
        }
        if (receiverRegistered) {
            runCatching { appContext.unregisterReceiver(classicReceiver) }
            receiverRegistered = false
        }
        finishScanning()
    }

    /** Cancels a running scan and forgets previous results. */
    fun clear() {
        stop()
        found.clear()
        _devices.value = emptyList()
        _error.value = null
    }

    private fun finishScanning() {
        _isScanning.value = false
        publish()
    }

    @SuppressLint("MissingPermission")
    private fun addClassic(device: BluetoothDevice, rssi: Int) {
        val key = "spp:${device.address}"
        val name = runCatching { device.name }.getOrNull()
        found[key] = DiscoveredDevice(
            deviceId = device.address,
            name = name?.let { AsciiCodec.sanitizeForDisplay(it) }?.ifBlank { null },
            transportType = TransportType.CLASSIC_SPP,
            rssi = rssi.takeIf { it != Short.MIN_VALUE.toInt() },
            bonded = runCatching { device.bondState == BluetoothDevice.BOND_BONDED }.getOrDefault(false),
            lastSeenElapsedMs = SystemClock.elapsedRealtime(),
        )
        publish()
    }

    @SuppressLint("MissingPermission")
    private fun addBle(result: ScanResult) {
        val device = result.device
        val key = "ble:${device.address}"
        val record = result.scanRecord
        val name = record?.deviceName
            ?: runCatching { device.name }.getOrNull()
        found[key] = DiscoveredDevice(
            deviceId = device.address,
            name = name?.let { AsciiCodec.sanitizeForDisplay(it) }?.ifBlank { null },
            transportType = TransportType.BLE_GATT,
            rssi = result.rssi,
            bonded = runCatching { device.bondState == BluetoothDevice.BOND_BONDED }.getOrDefault(false),
            lastSeenElapsedMs = SystemClock.elapsedRealtime(),
        )
        publish()
    }

    private fun publish() {
        _devices.value = found.values.sortedWith(
            compareByDescending<DiscoveredDevice> { it.bonded }
                .thenByDescending { it.rssi ?: Int.MIN_VALUE }
                .thenBy { it.name ?: "\uFFFF" },
        )
    }
}
