package com.buc.app.ui.settings

import com.buc.app.help.PageGuideId
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.buc.app.ui.common.BucCard
import com.buc.app.ui.common.BucScreen
import com.buc.app.ui.common.FileIo
import com.buc.app.ui.common.SectionTitle
import com.buc.app.ui.common.exportFileName
import androidx.compose.foundation.shape.RoundedCornerShape
import com.buc.app.help.HelpLevelChips
import com.buc.app.help.LocalHelpNavigator
import com.buc.app.ui.theme.BucCyan
import com.buc.app.ui.theme.BucOrange
import com.buc.app.ui.theme.BucRed
import com.buc.app.ui.theme.BucText
import com.buc.app.ui.theme.BucTextMuted
import com.buc.protocol.model.BleWriteType
import com.buc.protocol.model.TransportType
import com.buc.protocol.model.UsbBaudRates
import com.buc.protocol.model.UsbFlowControl
import com.buc.protocol.model.UsbParity
import com.buc.protocol.model.UsbSerialConfig
import com.buc.protocol.profile.ProtocolMode
import com.buc.protocol.protocol.LineEnding
import com.buc.protocol.protocol.ProtocolFieldType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Profile, protocol, joystick and import/export configuration (spec §9.2 / §13 / §17). */
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onOpenLayoutEditor: () -> Unit = {},
    onOpenMappingEditor: () -> Unit = {},
    onOpenCommands: () -> Unit = {},
    onOpenHelpCenter: () -> Unit = {},
    onOpenHelpSearch: () -> Unit = {},
) {
    val profiles by viewModel.profiles.collectAsState()
    val helpLevel by viewModel.helpLevel.collectAsState()
    val draft by viewModel.draft.collectAsState()
    val toast by viewModel.toast.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val helpNavigator = LocalHelpNavigator.current

    var name by remember(draft.id) { mutableStateOf(draft.name) }
    var serviceUuid by remember(draft.id) { mutableStateOf(draft.serviceUuid) }
    var writeUuid by remember(draft.id) { mutableStateOf(draft.writeCharacteristicUuid) }
    var notifyUuid by remember(draft.id) { mutableStateOf(draft.notifyCharacteristicUuid) }
    var periodText by remember(draft.id) { mutableStateOf(draft.protocol.periodicIntervalMs.toString()) }
    var heartbeatText by remember(draft.id) { mutableStateOf(draft.protocol.heartbeatIntervalMs.toString()) }
    var safetyText by remember(draft.id) { mutableStateOf(draft.protocol.safetyTimeoutMs.toString()) }
    var headerHex by remember(draft.id) { mutableStateOf(draft.protocol.customHeaderHex) }
    var pendingExport by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(toast) {
        if (toast != null) {
            kotlinx.coroutines.delay(2_500)
            viewModel.consumeToast()
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        val text = pendingExport
        pendingExport = null
        if (uri != null && text != null) {
            val ok = FileIo.writeText(context, uri, text)
            scope.launch { viewModel.showToast(if (ok) "已导出" else "写入失败") }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val text = withContext(Dispatchers.IO) { FileIo.readText(context, uri) }
            if (text == null) viewModel.showToast("读取失败") else viewModel.importText(text)
        }
    }

    BucScreen(
        guide = PageGuideId.SETTINGS,
        title = "设置",
        subtitle = "Profile · 摇杆 · 协议 · 导入导出",
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            // --- profiles -------------------------------------------------------
            SectionTitle("设备 Profile", badge = "${profiles.size} 个")
            profiles.forEach { profile ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            profile.name + "  ·  " + profile.transportType.name,
                            color = if (profile.id == draft.id) BucCyan else BucText,
                            fontSize = 13.sp,
                        )
                        Text(profile.id, color = BucTextMuted, fontSize = 10.sp)
                    }
                    TextButton(onClick = { viewModel.selectProfile(profile.id) }) { Text("选用") }
                    TextButton(onClick = { viewModel.duplicateProfile(profile.id) }) { Text("复制") }
                    TextButton(
                        onClick = { viewModel.deleteProfile(profile.id) },
                        enabled = profile.id != draft.id,
                    ) { Text("删", color = BucTextMuted) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { viewModel.createProfile() }) { Text("新建 Profile") }
                OutlinedButton(onClick = { viewModel.resetDraft() }) { Text("还原修改") }
            }

            Spacer(Modifier.height(12.dp))
            SectionTitle("基本信息")
            BucCard {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        viewModel.update { p -> p.copy(name = it) }
                    },
                    label = { Text("名称") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                Spacer(Modifier.height(8.dp))
                Text("传输方式", color = BucTextMuted, fontSize = 11.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TransportType.entries.forEach { type ->
                        FilterChip(
                            selected = draft.transportType == type,
                            onClick = { viewModel.update { p -> p.copy(transportType = type) } },
                            label = { Text(type.name, fontSize = 10.sp) },
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            SectionTitle("BLE 参数", badge = "仅 BLE 生效")
            BucCard {
                OutlinedTextField(
                    value = serviceUuid,
                    onValueChange = {
                        serviceUuid = it
                        viewModel.update { p -> p.copy(serviceUuid = it.trim()) }
                    },
                    label = { Text("Service UUID") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = writeUuid,
                    onValueChange = {
                        writeUuid = it
                        viewModel.update { p -> p.copy(writeCharacteristicUuid = it.trim()) }
                    },
                    label = { Text("Write 特征 UUID") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = notifyUuid,
                    onValueChange = {
                        notifyUuid = it
                        viewModel.update { p -> p.copy(notifyCharacteristicUuid = it.trim()) }
                    },
                    label = { Text("Notify 特征 UUID") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                )
                Spacer(Modifier.height(8.dp))
                Text("写入方式", color = BucTextMuted, fontSize = 11.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    BleWriteType.entries.forEach { type ->
                        FilterChip(
                            selected = draft.writeType == type,
                            onClick = { viewModel.update { p -> p.copy(writeType = type) } },
                            label = { Text(type.name, fontSize = 10.sp) },
                        )
                    }
                }
                Text(
                    "留空时连接会自动尝试 NUS → HM-10 特征值。",
                    color = BucTextMuted,
                    fontSize = 10.sp,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }

            if (draft.transportType == TransportType.USB_SERIAL) {
                Spacer(Modifier.height(12.dp))
                SectionTitle("USB 串口参数", badge = "M5 · OTG")
                BucCard {
                    var baudText by remember(draft.id, draft.transportType) {
                        mutableStateOf(draft.usbSerial.baudRate.toString())
                    }
                    OutlinedTextField(
                        value = baudText,
                        onValueChange = { input ->
                            val digits = input.filter { it.isDigit() }.take(7)
                            baudText = digits
                            digits.toIntOrNull()?.let { value ->
                                viewModel.update { p ->
                                    p.copy(usbSerial = p.usbSerial.copy(baudRate = value))
                                }
                            }
                        },
                        label = { Text("波特率（50–3000000）") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                        ),
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        UsbBaudRates.COMMON.forEach { rate ->
                            FilterChip(
                                selected = draft.usbSerial.baudRate == rate,
                                onClick = {
                                    baudText = rate.toString()
                                    viewModel.update { p -> p.copy(usbSerial = p.usbSerial.copy(baudRate = rate)) }
                                },
                                label = { Text(rate.toString(), fontSize = 10.sp) },
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("数据位", color = BucTextMuted, fontSize = 11.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(5, 6, 7, 8).forEach { bits ->
                            FilterChip(
                                selected = draft.usbSerial.dataBits == bits,
                                onClick = { viewModel.update { p -> p.copy(usbSerial = p.usbSerial.copy(dataBits = bits)) } },
                                label = { Text(bits.toString(), fontSize = 10.sp) },
                            )
                        }
                    }
                    Text("停止位", color = BucTextMuted, fontSize = 11.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(1, 2).forEach { bits ->
                            FilterChip(
                                selected = draft.usbSerial.stopBits == bits,
                                onClick = { viewModel.update { p -> p.copy(usbSerial = p.usbSerial.copy(stopBits = bits)) } },
                                label = { Text(bits.toString(), fontSize = 10.sp) },
                            )
                        }
                    }
                    Text("校验", color = BucTextMuted, fontSize = 11.sp)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        UsbParity.entries.forEach { parity ->
                            FilterChip(
                                selected = draft.usbSerial.parity == parity,
                                onClick = { viewModel.update { p -> p.copy(usbSerial = p.usbSerial.copy(parity = parity)) } },
                                label = { Text(parity.label, fontSize = 10.sp) },
                            )
                        }
                    }
                    Text("流控", color = BucTextMuted, fontSize = 11.sp)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        UsbFlowControl.entries.forEach { flow ->
                            FilterChip(
                                selected = draft.usbSerial.flowControl == flow,
                                onClick = { viewModel.update { p -> p.copy(usbSerial = p.usbSerial.copy(flowControl = flow)) } },
                                label = { Text(flow.label, fontSize = 10.sp) },
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text("DTR", color = BucText, fontSize = 12.sp)
                            Text("连接后拉高（部分板子用它进下载模式）", color = BucTextMuted, fontSize = 10.sp)
                        }
                        Switch(
                            checked = draft.usbSerial.dtr,
                            onCheckedChange = { on ->
                                viewModel.update { p -> p.copy(usbSerial = p.usbSerial.copy(dtr = on)) }
                            },
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text("RTS", color = BucText, fontSize = 12.sp)
                            Text("连接后拉高", color = BucTextMuted, fontSize = 10.sp)
                        }
                        Switch(
                            checked = draft.usbSerial.rts,
                            onCheckedChange = { on ->
                                viewModel.update { p -> p.copy(usbSerial = p.usbSerial.copy(rts = on)) }
                            },
                        )
                    }
                    val validateMessage = draft.usbSerial.validate()
                    Text(
                        if (validateMessage == null) {
                            "当前参数：${draft.usbSerial.format()}（连接后生效，切换 Profile 需重新连接）"
                        } else {
                            validateMessage
                        },
                        color = if (validateMessage == null) BucTextMuted else BucRed,
                        fontSize = 10.sp,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            SectionTitle("协议与发送", badge = "周期 / 心跳 / 安全")
            BucCard {
                Text("协议模式", color = BucTextMuted, fontSize = 11.sp)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    ProtocolMode.entries.forEach { mode ->
                        FilterChip(
                            selected = draft.protocol.mode == mode,
                            onClick = { viewModel.update { p -> p.copy(protocol = p.protocol.copy(mode = mode)) } },
                            label = { Text(mode.name, fontSize = 10.sp) },
                        )
                    }
                }
                if (draft.protocol.mode == ProtocolMode.ASCII) {
                    Text("ASCII 行尾", color = BucTextMuted, fontSize = 11.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        LineEnding.entries.forEach { ending ->
                            FilterChip(
                                selected = draft.protocol.asciiLineEnding == ending,
                                onClick = {
                                    viewModel.update { p ->
                                        p.copy(protocol = p.protocol.copy(asciiLineEnding = ending))
                                    }
                                },
                                label = { Text(ending.name, fontSize = 10.sp) },
                            )
                        }
                    }
                }
                if (draft.protocol.mode == ProtocolMode.CUSTOM_BINARY) {
                    OutlinedTextField(
                        value = headerHex,
                        onValueChange = {
                            headerHex = it
                            viewModel.update { p ->
                                p.copy(protocol = p.protocol.copy(customHeaderHex = it))
                            }
                        },
                        label = { Text("自定义帧头（HEX）") },
                        singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = periodText,
                        onValueChange = { text ->
                            periodText = text
                            text.toIntOrNull()?.let { value ->
                                viewModel.update { p -> p.copy(protocol = p.protocol.copy(periodicIntervalMs = value)) }
                            }
                        },
                        label = { Text("周期 ms") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = heartbeatText,
                        onValueChange = { text ->
                            heartbeatText = text
                            text.toIntOrNull()?.let { value ->
                                viewModel.update { p -> p.copy(protocol = p.protocol.copy(heartbeatIntervalMs = value)) }
                            }
                        },
                        label = { Text("心跳 ms") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                OutlinedTextField(
                    value = safetyText,
                    onValueChange = { text ->
                        safetyText = text
                        text.toIntOrNull()?.let { value ->
                            viewModel.update { p -> p.copy(protocol = p.protocol.copy(safetyTimeoutMs = value)) }
                        }
                    },
                    label = { Text("安全超时 ms（100–5000）") },
                    singleLine = true,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(
                        checked = draft.protocol.changeOnlySending,
                        onCheckedChange = { value ->
                            viewModel.update { p -> p.copy(protocol = p.protocol.copy(changeOnlySending = value)) }
                        },
                    )
                    Spacer(Modifier.padding(horizontal = 4.dp))
                    Text("仅变化时发送", color = BucTextMuted, fontSize = 12.sp)
                }
                Text(
                    "周期建议 20–50 ms（20–50 Hz）；实际频率受传输带宽限制。",
                    color = BucTextMuted,
                    fontSize = 10.sp,
                )
            }

            Spacer(Modifier.height(12.dp))
            SectionTitle("高级协议字段", badge = "M3 · 帧解析与曲线")
            BucCard {
                Text(
                    "为收到的 payload 定义偏移、类型与缩放，监视器会按此解析并画出实时曲线。",
                    color = BucTextMuted,
                    fontSize = 11.sp,
                )
                Spacer(Modifier.height(6.dp))
                val commands by viewModel.commands.collectAsState()
                val macros by viewModel.macros.collectAsState()
                draft.protocol.fields.forEachIndexed { index, field ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = field.name,
                                onValueChange = { value ->
                                    viewModel.updateField(index) { it.copy(name = value) }
                                },
                                label = { Text("名称") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { viewModel.deleteField(index) }) {
                                Text("删除", color = BucRed, fontSize = 11.sp)
                            }
                        }
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                            ProtocolFieldType.entries.forEach { type ->
                                FilterChip(
                                    selected = field.type == type,
                                    onClick = {
                                        viewModel.updateField(index) { it.copy(type = type) }
                                    },
                                    label = { Text(type.name, fontSize = 9.sp) },
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(
                                value = field.offset.toString(),
                                onValueChange = { text ->
                                    text.toIntOrNull()?.let { value ->
                                        viewModel.updateField(index) { it.copy(offset = value) }
                                    }
                                },
                                label = { Text("偏移") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = field.scale.toString(),
                                onValueChange = { text ->
                                    text.toFloatOrNull()?.let { value ->
                                        viewModel.updateField(index) { it.copy(scale = value) }
                                    }
                                },
                                label = { Text("缩放") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = field.unit,
                                onValueChange = { value ->
                                    viewModel.updateField(index) { it.copy(unit = value) }
                                },
                                label = { Text("单位") },
                                singleLine = true,
                                modifier = Modifier.weight(0.8f),
                            )
                        }
                    }
                }
                OutlinedButton(
                    onClick = { viewModel.addField() },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("添加字段") }

                Spacer(Modifier.height(14.dp))
                SectionTitle("自动化", badge = "M3 · 连接后执行")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(
                        checked = draft.automation.enabled,
                        onCheckedChange = { value ->
                            viewModel.update { p -> p.copy(automation = p.automation.copy(enabled = value)) }
                        },
                    )
                    Spacer(Modifier.padding(horizontal = 4.dp))
                    Text("连接成功后自动发送指令", color = BucTextMuted, fontSize = 12.sp)
                }
                Text("连接后发送的指令", color = BucTextMuted, fontSize = 11.sp)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    commands.forEach { command ->
                        FilterChip(
                            selected = command.id in draft.automation.onConnectCommandIds,
                            onClick = { viewModel.toggleAutomationCommand(command.id) },
                            label = { Text(command.name, fontSize = 10.sp) },
                        )
                    }
                }
                Text("连接后启动的宏", color = BucTextMuted, fontSize = 11.sp)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    FilterChip(
                        selected = draft.automation.startMacroId == null,
                        onClick = { viewModel.setAutomationMacro(null) },
                        label = { Text("不启动", fontSize = 10.sp) },
                    )
                    macros.forEach { macro ->
                        FilterChip(
                            selected = draft.automation.startMacroId == macro.id,
                            onClick = { viewModel.setAutomationMacro(macro.id) },
                            label = { Text(macro.name, fontSize = 10.sp) },
                        )
                    }
                }
                if (macros.isEmpty()) {
                    Text("还没有宏，可在「指令宏」页新建。", color = BucTextMuted, fontSize = 10.sp)
                }
            }

            Spacer(Modifier.height(12.dp))
            SectionTitle("摇杆参数", badge = "左右摇杆共用")
            BucCard {
                Text("死区 ${(draft.joystick.deadZone * 100).toInt()}%", color = BucTextMuted, fontSize = 11.sp)
                Slider(
                    value = draft.joystick.deadZone,
                    onValueChange = { value ->
                        viewModel.update { p -> p.copy(joystick = p.joystick.copy(deadZone = value)) }
                    },
                    valueRange = 0f..0.4f,
                )
                Text("灵敏度 ${"%.2f".format(draft.joystick.sensitivity)}", color = BucTextMuted, fontSize = 11.sp)
                Slider(
                    value = draft.joystick.sensitivity,
                    onValueChange = { value ->
                        viewModel.update { p -> p.copy(joystick = p.joystick.copy(sensitivity = value)) }
                    },
                    valueRange = 0.4f..2.5f,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = draft.joystick.maxOutput.toString(),
                        onValueChange = { text ->
                            text.toIntOrNull()?.let { value ->
                                viewModel.update { p -> p.copy(joystick = p.joystick.copy(maxOutput = value)) }
                            }
                        },
                        label = { Text("最大输出") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = draft.joystick.minOutput.toString(),
                        onValueChange = { text ->
                            text.toIntOrNull()?.let { value ->
                                viewModel.update { p -> p.copy(joystick = p.joystick.copy(minOutput = value)) }
                            }
                        },
                        label = { Text("最小输出") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(
                        checked = draft.joystick.invertX,
                        onCheckedChange = { value ->
                            viewModel.update { p -> p.copy(joystick = p.joystick.copy(invertX = value)) }
                        },
                    )
                    Text("X 反向", color = BucTextMuted, fontSize = 12.sp)
                    Spacer(Modifier.padding(horizontal = 4.dp))
                    Switch(
                        checked = draft.joystick.invertY,
                        onCheckedChange = { value ->
                            viewModel.update { p -> p.copy(joystick = p.joystick.copy(invertY = value)) }
                        },
                    )
                    Text("Y 反向", color = BucTextMuted, fontSize = 12.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(
                        checked = draft.joystick.returnToCenter,
                        onCheckedChange = { value ->
                            viewModel.update { p -> p.copy(joystick = p.joystick.copy(returnToCenter = value)) }
                        },
                    )
                    Text("松手回中", color = BucTextMuted, fontSize = 12.sp)
                    Spacer(Modifier.padding(horizontal = 4.dp))
                    Switch(
                        checked = draft.joystick.continuousDrag,
                        onCheckedChange = { value ->
                            viewModel.update { p -> p.copy(joystick = p.joystick.copy(continuousDrag = value)) }
                        },
                    )
                    Text("持续拖动", color = BucTextMuted, fontSize = 12.sp)
                }
            }

            Spacer(Modifier.height(12.dp))
            SectionTitle("布局与映射", badge = "M2")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onOpenLayoutEditor) { Text("布局编辑器") }
                OutlinedButton(onClick = onOpenMappingEditor) { Text("指令映射") }
                OutlinedButton(onClick = onOpenCommands) { Text("常用指令") }
            }

            Spacer(Modifier.height(12.dp))
            SectionTitle("帮助与学习", badge = "M4")
            BucCard {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onOpenHelpCenter) { Text("学习中心") }
                    OutlinedButton(onClick = onOpenHelpSearch) { Text("搜索帮助") }
                    OutlinedButton(onClick = { helpNavigator?.openGuide(PageGuideId.SAFETY) }) { Text("安全指南") }
                    OutlinedButton(onClick = { helpNavigator?.openGuide(PageGuideId.PROTOCOL) }) {
                        Text("协议指南")
                    }
                }
                Spacer(Modifier.height(6.dp))
                HelpLevelChips(current = helpLevel, onSelect = { viewModel.setHelpLevel(it) })
                Text(
                    "页面右上角的「?」随时打开当前页指南。新手模式会解释术语，专业模式直接给数据格式。",
                    color = BucTextMuted,
                    fontSize = 11.sp,
                )
            }

            Spacer(Modifier.height(12.dp))
            SectionTitle("导入导出", badge = "JSON")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    scope.launch {
                        pendingExport = viewModel.exportAll()
                        exportLauncher.launch(exportFileName("buc-config"))
                    }
                }) { Text("全部导出") }
                OutlinedButton(onClick = {
                    scope.launch {
                        pendingExport = viewModel.exportProfilesOnly()
                        exportLauncher.launch(exportFileName("buc-profiles"))
                    }
                }) { Text("仅 Profile") }
                OutlinedButton(onClick = {
                    scope.launch {
                        pendingExport = viewModel.exportCommandsOnly()
                        exportLauncher.launch(exportFileName("buc-commands"))
                    }
                }) { Text("仅指令") }
            }
            OutlinedButton(
                onClick = { importLauncher.launch(arrayOf("application/json", "text/plain")) },
                modifier = Modifier.padding(top = 8.dp),
            ) { Text("导入配置") }

            Spacer(Modifier.height(12.dp))
            TextButton(
                onClick = { viewModel.save() },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("保存当前 Profile", color = BucCyan, fontSize = 14.sp) }

            Spacer(Modifier.height(16.dp))
            Text(
                if (toast != null) toast ?: "" else "未在 Android 端连接真实 BLE 硬件验证；ESP32 调试固件已实测。",
                color = if (toast != null) BucOrange else BucTextMuted,
                fontSize = 11.sp,
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}
