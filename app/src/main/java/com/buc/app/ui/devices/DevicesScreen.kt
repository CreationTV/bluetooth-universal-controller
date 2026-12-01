package com.buc.app.ui.devices

import com.buc.app.help.PageGuideId
import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.buc.app.ui.common.BucCard
import com.buc.app.ui.common.BucScreen
import com.buc.app.ui.common.ConnectionBadge
import com.buc.app.ui.common.EmptyHint
import com.buc.app.ui.common.SectionTitle
import com.buc.app.ui.common.Tag
import com.buc.app.ui.theme.BucCyan
import com.buc.app.ui.theme.BucGreen
import com.buc.app.ui.theme.BucOrange
import com.buc.app.ui.theme.BucRed
import com.buc.app.ui.theme.BucText
import com.buc.app.ui.theme.BucTextDim
import com.buc.app.ui.theme.BucTextMuted
import com.buc.bluetooth.device.BluetoothPermissions
import com.buc.protocol.model.ConnectionState
import com.buc.protocol.model.DiscoveredDevice
import com.buc.protocol.model.TransportType
import com.buc.protocol.profile.DeviceProfile

/** Device management screen (spec §4): scan, connect, saved profiles. */
@Composable
fun DevicesScreen(
    viewModel: DevicesViewModel,
    onOpenConsole: () -> Unit,
) {
    val context = LocalContext.current
    val connectionState by viewModel.connectionState.collectAsState()
    val devices by viewModel.devices.collectAsState()
    val isScanning by viewModel.isScanning.collectAsState()
    val scanError by viewModel.scanError.collectAsState()
    val lastError by viewModel.lastError.collectAsState()
    val activeProfile by viewModel.activeProfile.collectAsState()
    val profiles by viewModel.profiles.collectAsState()
    val activeDevice by viewModel.activeDevice.collectAsState()
    val toast by viewModel.toast.collectAsState()
    val connections by viewModel.connections.collectAsState()
    val activeDeviceId by viewModel.activeDeviceId.collectAsState()
    val wifiHost by viewModel.wifiHost.collectAsState()
    val wifiPort by viewModel.wifiPort.collectAsState()
    val wifiUdp by viewModel.wifiUdp.collectAsState()
    val usbDevices by viewModel.usbDevices.collectAsState()

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        if (result.values.all { it }) viewModel.startScan()
    }

    fun scanWithPermission() {
        val missing = BluetoothPermissions.missingForScanning(context)
        if (missing.isEmpty()) {
            viewModel.startScan()
        } else {
            permissionLauncher.launch(missing.toTypedArray())
        }
    }

    LaunchedEffect(Unit) {
        if (connectionState == ConnectionState.DISCONNECTED) scanWithPermission()
    }

    LaunchedEffect(toast) {
        if (toast != null) {
            kotlinx.coroutines.delay(2_500)
            viewModel.consumeToast()
        }
    }

    BucScreen(
        guide = PageGuideId.DEVICES,
        title = "蓝牙通用控制终端",
        subtitle = "M1 · 统一 SPP / BLE 控制链路",
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(it),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (toast != null) {
                item {
                    Text(
                        toast ?: "",
                        color = BucCyan,
                        fontSize = 13.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                    )
                }
            }
            item {
                BucCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ConnectionBadge(
                            state = connectionState,
                            transport = activeDevice?.transportType?.name,
                        )
                        if (connectionState == ConnectionState.CONNECTED) {
                            OutlinedButton(onClick = { viewModel.disconnect() }) { Text("断开") }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        activeDevice?.let { "当前设备：${it.name ?: it.deviceId}" }
                            ?: "未连接任何设备",
                        color = BucText,
                        fontSize = 14.sp,
                    )
                    Text(
                        "Profile：${activeProfile.name} · ${activeProfile.transportType.name}",
                        color = BucTextMuted,
                        fontSize = 12.sp,
                    )
                    if (activeProfile.serviceUuid.isBlank()) {
                        Text(
                            "BLE：Profile 未填 UUID，连接时自动尝试 NUS → HM-10 特征值",
                            color = BucTextDim,
                            fontSize = 11.sp,
                        )
                    }
                    if (lastError != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(lastError ?: "", color = BucOrange, fontSize = 12.sp)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { scanWithPermission() }) {
                            Text(if (isScanning) "重新扫描" else "扫描设备")
                        }
                        OutlinedButton(
                            onClick = {
                                if (connectionState == ConnectionState.CONNECTED) viewModel.disconnect()
                                else viewModel.connectMock()
                            },
                        ) { Text("Mock 设备") }
                        if (connectionState == ConnectionState.CONNECTED) {
                            TextButton(onClick = onOpenConsole) { Text("进入控制台", color = BucCyan) }
                        }
                    }
                    if (isScanning) {
                        Spacer(Modifier.height(8.dp))
                        Text("正在扫描，请保持蓝牙开启…", color = BucCyan, fontSize = 12.sp)
                    }
                    if (scanError != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(scanError ?: "", color = BucOrange, fontSize = 12.sp)
                    }
                }
            }

            item { SectionTitle("发现的设备", badge = "${devices.size} 台") }
            if (devices.isEmpty()) {
                item { EmptyHint("还没有发现设备。点击「扫描设备」开始。") }
            } else {
                items(devices, key = { it.transportType.name + it.deviceId }) { device ->
                    DeviceRow(
                        device = device,
                        connecting = connectionState == ConnectionState.CONNECTING,
                        onConnect = { viewModel.connect(device) },
                    )
                }
            }

            item {
                BucCard {
                    SectionTitle("Wi-Fi 直连（TCP / UDP）", "M3")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = wifiHost,
                            onValueChange = viewModel::setWifiHost,
                            label = { Text("主机 / IP") },
                            singleLine = true,
                            modifier = Modifier.weight(1.4f),
                        )
                        OutlinedTextField(
                            value = wifiPort,
                            onValueChange = viewModel::setWifiPort,
                            label = { Text("端口") },
                            singleLine = true,
                            modifier = Modifier.weight(0.8f),
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FilterChip(
                            selected = !wifiUdp,
                            onClick = { viewModel.setWifiUdp(false) },
                            label = { Text("TCP", fontSize = 11.sp) },
                        )
                        Spacer(Modifier.width(6.dp))
                        FilterChip(
                            selected = wifiUdp,
                            onClick = { viewModel.setWifiUdp(true) },
                            label = { Text("UDP", fontSize = 11.sp) },
                        )
                        Spacer(Modifier.weight(1f))
                        Button(
                            onClick = { viewModel.connectWifi() },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = BucCyan),
                        ) { Text("连接", color = androidx.compose.ui.graphics.Color(0xFF0A0E12)) }
                    }
                    Text(
                        "ESP32 默认热点示例：192.168.4.1:3333（需固件开启 TCP 服务）",
                        color = BucTextDim,
                        fontSize = 11.sp,
                    )
                }
            }

            item {
                BucCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SectionTitle("USB 串口（OTG）", "${usbDevices.size} 台设备")
                        TextButton(onClick = { viewModel.refreshUsbDevices() }) {
                            Text("刷新", color = BucTextMuted, fontSize = 11.sp)
                        }
                    }
                    if (usbDevices.isEmpty()) {
                        Text(
                            "未发现 USB 串口设备（用 OTG 线连接 CH340 / CP2102 / FTDI 后授权 USB 权限）",
                            color = BucTextMuted,
                            fontSize = 11.sp,
                        )
                    } else {
                        usbDevices.forEach { info ->
                            var selectedPort by remember(info.deviceName) { mutableStateOf(0) }
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(info.title, color = BucText, fontSize = 13.sp)
                                        Text(info.subtitle, color = BucTextMuted, fontSize = 10.sp)
                                        Text(
                                            "${info.vidPid} · ${info.driverName ?: "未识别"} · ${info.portCount} 端口",
                                            color = if (info.supported) BucGreen else BucOrange,
                                            fontSize = 10.sp,
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { viewModel.connectUsb(info, selectedPort) },
                                        shape = RoundedCornerShape(10.dp),
                                        enabled = info.supported,
                                    ) { Text(if (info.supported) "连接" else "不支持", fontSize = 12.sp) }
                                }
                                if (info.portCount > 1) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        repeat(info.portCount) { index ->
                                            FilterChip(
                                                selected = selectedPort == index,
                                                onClick = { selectedPort = index },
                                                label = { Text(info.portLabel(index), fontSize = 10.sp) },
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                            }
                        }
                    }
                }
            }

            if (connections.isNotEmpty()) {
                item { SectionTitle("活动连接", badge = "${connections.size} 条") }
                items(connections, key = { it.transportType.name + it.deviceId }) { info ->
                    BucCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(info.label, color = BucText, fontSize = 13.sp)
                                Text(
                                    "${info.transportType.name} · ${info.state}" +
                                        if (info.active) " · 当前活动" else "",
                                    color = if (info.active) BucCyan else BucTextMuted,
                                    fontSize = 11.sp,
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (!info.active) {
                                    OutlinedButton(
                                        onClick = { viewModel.activate(info.deviceId) },
                                        shape = RoundedCornerShape(10.dp),
                                    ) { Text("切换", fontSize = 12.sp) }
                                }
                                OutlinedButton(
                                    onClick = { viewModel.disconnect(info.deviceId) },
                                    shape = RoundedCornerShape(10.dp),
                                ) { Text("断开", fontSize = 12.sp, color = BucRed) }
                            }
                        }
                    }
                }
            }

            item {
                Spacer(Modifier.height(4.dp))
                ProfileSelector(
                    profiles = profiles,
                    selectedId = activeProfile.id,
                    onSelect = { id ->
                        if (id == activeProfile.id) return@ProfileSelector
                        viewModel.selectProfile(id)
                    },
                )
            }
            item { SectionTitle("已保存的 Profile", badge = "${profiles.size} 个") }
            if (profiles.isEmpty()) {
                item { EmptyHint("暂无 Profile") }
            } else {
                items(profiles, key = { it.id }) { profile ->
                    ProfileRow(
                        profile = profile,
                        isActive = profile.id == activeProfile.id,
                        onSelect = { viewModel.selectProfile(profile.id) },
                        onConnect = { viewModel.connectProfile(profile) },
                    )
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (toast != null) {
        LaunchedEffect(toast) {
            viewModel.consumeToast()
        }
    }
}

@Composable
private fun DeviceRow(
    device: DiscoveredDevice,
    connecting: Boolean,
    onConnect: () -> Unit,
) {
    val transportLabel = when (device.transportType) {
        TransportType.CLASSIC_SPP -> "SPP"
        TransportType.BLE_GATT -> "BLE"
        TransportType.MOCK -> "MOCK"
        TransportType.WIFI_TCP -> "TCP"
        TransportType.WIFI_UDP -> "UDP"
        TransportType.USB_SERIAL -> "USB"
    }
    BucCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        device.name ?: "未命名设备",
                        color = BucText,
                        fontWeight = FontWeight.Medium,
                        fontSize = 14.sp,
                    )
                    Spacer(Modifier.width(8.dp))
                    Tag(transportLabel, if (device.transportType == TransportType.BLE_GATT) BucCyan else BucGreen)
                    if (device.bonded) {
                        Spacer(Modifier.width(6.dp))
                        Tag("已配对")
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    device.deviceId + (device.rssi?.let { rssi -> "  RSSI ${rssi}dBm" } ?: ""),
                    color = BucTextMuted,
                    fontSize = 12.sp,
                )
            }
            Button(
                onClick = onConnect,
                enabled = !connecting,
                colors = ButtonDefaults.buttonColors(containerColor = BucCyan),
                shape = RoundedCornerShape(10.dp),
            ) { Text("连接", color = androidx.compose.ui.graphics.Color(0xFF0A0E12)) }
        }
    }
}

@Composable
private fun ProfileSelector(
    profiles: List<DeviceProfile>,
    selectedId: String,
    onSelect: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    BucCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text("当前 Profile", color = BucTextMuted, fontSize = 12.sp)
                Text(
                    profiles.firstOrNull { it.id == selectedId }?.name ?: "默认设备",
                    color = BucText,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            androidx.compose.foundation.layout.Box {
                OutlinedButton(onClick = { expanded = true }) { Text("切换") }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    profiles.forEach { profile ->
                        DropdownMenuItem(
                            text = { Text("${profile.name}（${profile.transportType.name}）") },
                            onClick = {
                                expanded = false
                                onSelect(profile.id)
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileRow(
    profile: DeviceProfile,
    isActive: Boolean,
    onSelect: () -> Unit,
    onConnect: () -> Unit,
) {
    BucCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(profile.name, color = BucText, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    if (isActive) {
                        Spacer(Modifier.width(8.dp))
                        Tag("使用中", BucCyan)
                    }
                }
                Text(
                    profile.transportType.name +
                        if (profile.lastConnectedDeviceName != null) " · 上次：${profile.lastConnectedDeviceName}" else " · 未连接过",
                    color = BucTextMuted,
                    fontSize = 12.sp,
                )
            }
            Row {
                TextButton(onClick = onSelect) { Text("选用") }
                TextButton(onClick = onConnect) { Text("连接") }
            }
        }
    }
}
