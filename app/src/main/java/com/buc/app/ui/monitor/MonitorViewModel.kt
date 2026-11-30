package com.buc.app.ui.monitor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.buc.app.data.db.entity.ConnectionHistoryEntity
import com.buc.app.di.AppContainer
import com.buc.bluetooth.comm.CommunicationStats
import com.buc.bluetooth.comm.LogDirection
import com.buc.bluetooth.comm.LogEntry
import com.buc.protocol.model.ConnectionState
import com.buc.protocol.protocol.AsciiCodec
import com.buc.protocol.protocol.HexCodec
import com.buc.protocol.protocol.ParsedField
import com.buc.protocol.protocol.ProtocolFieldParser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Raw traffic rendering mode (spec §14: both HEX and ASCII views are required). */
enum class MonitorViewMode(val label: String) { HEX("HEX"), ASCII("ASCII") }

/** Communication monitor: counters, raw log stream and recent connection attempts. */
class MonitorViewModel(private val container: AppContainer) : ViewModel() {

    private val manager = container.connectionManager

    val connectionState: StateFlow<ConnectionState> = manager.state
    val stats: StateFlow<CommunicationStats> = manager.stats
    val logEntries: StateFlow<List<LogEntry>> = container.logStore.entries
    val history: StateFlow<List<ConnectionHistoryEntity>> = container.connectionHistoryRepository
        .recent(50)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _viewMode = MutableStateFlow(MonitorViewMode.HEX)
    val viewMode: StateFlow<MonitorViewMode> = _viewMode.asStateFlow()

    /** M3-2 实时数据曲线: recent numeric samples decoded from the incoming payload. */
    private val _chart = MutableStateFlow<List<Float>>(emptyList())
    val chart: StateFlow<List<Float>> = _chart.asStateFlow()

    /** M3-3 高级协议编辑器: the latest payload decoded with the profile's field map. */
    private val _decodedFields = MutableStateFlow<List<ParsedField>>(emptyList())
    val decodedFields: StateFlow<List<ParsedField>> = _decodedFields.asStateFlow()

    init {
        viewModelScope.launch {
            manager.receiver.rawChunks.collect { chunk ->
                val configured = container.activeProfile.value.protocol.fields
                val parsed = if (configured.isEmpty()) {
                    emptyList()
                } else {
                    ProtocolFieldParser.parse(chunk, configured)
                }
                _decodedFields.value = parsed
                val value: Float = parsed.firstOrNull { it.value.isFinite() }?.value?.toFloat()
                    ?: (chunk.firstOrNull()?.toInt()?.and(0xFF) ?: 0).toFloat()
                _chart.value = (_chart.value + value).takeLast(120)
            }
        }
    }

    fun clearChart() {
        _chart.value = emptyList()
    }

    fun setViewMode(mode: MonitorViewMode) {
        _viewMode.value = mode
    }

    fun clearLog() {
        container.logStore.clear()
    }

    fun resetStats() {
        manager.sender.resetStats()
        manager.receiver.resetStats()
    }

    fun clearHistory() {
        viewModelScope.launch { container.connectionHistoryRepository.clear() }
    }

    /** One log entry rendered for the currently selected view mode (spec §14). */
    fun render(entry: LogEntry): String = when (entry.direction) {
        LogDirection.TX, LogDirection.RX -> when (_viewMode.value) {
            MonitorViewMode.HEX -> HexCodec.formatCompact(entry.bytes)
            MonitorViewMode.ASCII -> AsciiCodec.toDisplayString(entry.bytes)
        }

        LogDirection.INFO, LogDirection.ERROR -> entry.message
    }

    /** Full dump for 导出 (spec §14): header + every entry with both representations. */
    fun buildExport(): String {
        val timeFormat = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
        val builder = StringBuilder()
        builder.appendLine("# 蓝牙通用控制终端 通信日志导出")
        builder.appendLine("# 时间: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())}")
        builder.appendLine("# Profile: ${container.activeProfile.value.name}")
        builder.appendLine("# 连接: ${manager.state.value}")
        val stats = manager.stats.value
        builder.appendLine("# 发送 ${stats.bytesSent}B / ${stats.packetsSent} 包，接收 ${stats.bytesReceived}B / ${stats.packetsReceived} 包")
        builder.appendLine()
        container.logStore.entries.value.reversed().forEach { entry ->
            val time = timeFormat.format(Date(entry.timestampMs))
            val label = when (entry.direction) {
                LogDirection.TX -> "TX"
                LogDirection.RX -> "RX"
                LogDirection.INFO -> "INFO"
                LogDirection.ERROR -> "ERROR"
            }
            val body = when (entry.direction) {
                LogDirection.TX, LogDirection.RX ->
                    "${HexCodec.formatCompact(entry.bytes)}  |  ${AsciiCodec.toDisplayString(entry.bytes)}"

                LogDirection.INFO, LogDirection.ERROR -> entry.message
            }
            builder.appendLine("$time  $label  $body")
        }
        return builder.toString()
    }
}
