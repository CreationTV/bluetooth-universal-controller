package com.buc.app.ui.console

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.buc.app.di.AppContainer
import com.buc.bluetooth.comm.LogDirection
import com.buc.bluetooth.comm.LogEntry
import com.buc.bluetooth.comm.SendPriority
import com.buc.protocol.console.ConsoleCommand
import com.buc.protocol.console.ConsoleEncodeResult
import com.buc.protocol.model.ConnectionState
import com.buc.protocol.model.SendResult
import com.buc.protocol.profile.DeviceProfile
import com.buc.protocol.profile.ProtocolMode
import com.buc.protocol.protocol.AsciiCodec
import com.buc.protocol.protocol.HexCodec
import com.buc.protocol.protocol.HexParseResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Input format of the console (spec §8.2). */
enum class ConsoleMode(val label: String) { ASCII("ASCII"), HEX("HEX") }

/**
 * Console screen logic (spec §8): send ASCII text or HEX bytes through the active
 * transport and show the TX/RX traffic. The console deliberately sends raw bytes — the
 * default binary protocol frames are produced by the gamepad path, so a user can still
 * drive a device that speaks its own text protocol.
 */
class ConsoleViewModel(private val container: AppContainer) : ViewModel() {

    private val manager = container.connectionManager

    val connectionState: StateFlow<ConnectionState> = manager.state
    val activeProfile: StateFlow<DeviceProfile> = container.activeProfile

    val logEntries: StateFlow<List<LogEntry>> = container.logStore.entries
        .map { entries -> entries.filter { it.direction == LogDirection.TX || it.direction == LogDirection.RX } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _input = MutableStateFlow("")
    val input: StateFlow<String> = _input.asStateFlow()

    private val _mode = MutableStateFlow(ConsoleMode.ASCII)
    val mode: StateFlow<ConsoleMode> = _mode.asStateFlow()

    private val _appendLineEnding = MutableStateFlow(true)
    val appendLineEnding: StateFlow<Boolean> = _appendLineEnding.asStateFlow()

    private val _toast = MutableStateFlow<String?>(null)
    val toast: StateFlow<String?> = _toast.asStateFlow()

    private val _sending = MutableStateFlow(false)
    val sending: StateFlow<Boolean> = _sending.asStateFlow()

    /** Reusable quick-send commands (spec §8.2). */
    val commands: StateFlow<List<ConsoleCommand>> = container.commandRepository.commands
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _commandCategory = MutableStateFlow<String?>(null)
    val commandCategory: StateFlow<String?> = _commandCategory.asStateFlow()

    val categories: StateFlow<List<String>> = container.commandRepository.commands
        .map { list -> list.map { it.category }.distinct().sorted() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Non-null while a command is being sent periodically; the UI shows a stop button. */
    private val _autoSendId = MutableStateFlow<String?>(null)
    val autoSendId: StateFlow<String?> = _autoSendId.asStateFlow()
    private var autoSendJob: Job? = null

    init {
        viewModelScope.launch {
            val stored = container.preferences.consoleMode.first()
            _mode.value = if (stored == ConsoleMode.HEX.name) ConsoleMode.HEX else ConsoleMode.ASCII
            _appendLineEnding.value = container.preferences.appendLineEnding.first()
        }
        // Spec §8.2 / §15: auto-send must stop when the link drops.
        viewModelScope.launch {
            connectionState.collect { state ->
                if (state != ConnectionState.CONNECTED) stopAutoSend()
            }
        }
    }

    fun setCommandCategory(category: String?) {
        _commandCategory.value = category
    }

    /** Sends a library command immediately, encoded with the active profile protocol. */
    fun sendCommand(command: ConsoleCommand) {
        if (connectionState.value != ConnectionState.CONNECTED) {
            _toast.value = "请先连接设备"
            return
        }
        viewModelScope.launch { transmit(command) }
    }

    /** Starts/stops periodic sending of [command] (its own interval, at least 20 ms). */
    fun toggleAutoSend(command: ConsoleCommand) {
        if (_autoSendId.value == command.id) {
            stopAutoSend()
            return
        }
        if (connectionState.value != ConnectionState.CONNECTED) {
            _toast.value = "请先连接设备"
            return
        }
        stopAutoSend()
        _autoSendId.value = command.id
        autoSendJob = viewModelScope.launch {
            val interval = command.intervalMs.coerceIn(20, 60_000).toLong()
            while (connectionState.value == ConnectionState.CONNECTED) {
                transmit(command, quiet = true)
                delay(interval)
            }
            _autoSendId.value = null
        }
    }

    fun stopAutoSend() {
        autoSendJob?.cancel()
        autoSendJob = null
        _autoSendId.value = null
    }

    private suspend fun transmit(command: ConsoleCommand, quiet: Boolean = false) {
        when (val encoded = command.encode(activeProfile.value.protocol)) {
            is ConsoleEncodeResult.Failure -> if (!quiet) _toast.value = encoded.message
            is ConsoleEncodeResult.Success -> {
                val result = manager.send(encoded.bytes, SendPriority.NORMAL)
                if (result is SendResult.Failure && !quiet) _toast.value = result.reason
                if (result is SendResult.Success) {
                    container.consoleRepository.record(
                        text = command.content,
                        mode = command.format.name,
                        sent = true,
                        deviceId = manager.activeTransport.value?.let { "active" },
                    )
                }
            }
        }
    }

    override fun onCleared() {
        stopAutoSend()
        super.onCleared()
    }


    fun setInput(text: String) {
        _input.value = text
    }

    fun setMode(mode: ConsoleMode) {
        _mode.value = mode
        viewModelScope.launch { container.preferences.setConsoleMode(mode.name) }
    }

    fun toggleLineEnding(enabled: Boolean) {
        _appendLineEnding.value = enabled
        viewModelScope.launch { container.preferences.setAppendLineEnding(enabled) }
    }

    fun send() {
        val text = _input.value
        if (text.isBlank()) {
            _toast.value = "请输入要发送的内容"
            return
        }
        if (connectionState.value != ConnectionState.CONNECTED) {
            _toast.value = "请先连接设备"
            return
        }
        val bytes = encode(text)
        if (bytes == null) return // encode() already set the toast
        viewModelScope.launch {
            _sending.value = true
            val result = manager.send(bytes, SendPriority.NORMAL)
            _sending.value = false
            if (result is com.buc.protocol.model.SendResult.Failure) {
                _toast.value = result.reason
            } else {
                container.consoleRepository.record(
                    text = text,
                    mode = _mode.value.name,
                    sent = true,
                    deviceId = manager.activeTransport.value?.let { "active" },
                )
                _input.value = ""
            }
        }
    }

    fun clearLog() {
        container.logStore.clear()
    }

    fun consumeToast() {
        _toast.value = null
    }

    private fun encode(text: String): ByteArray? = when (_mode.value) {
        ConsoleMode.HEX -> when (val parsed = HexCodec.parse(text)) {
            is HexParseResult.Success -> parsed.bytes
            is HexParseResult.Invalid -> {
                _toast.value = parsed.message
                null
            }
        }

        ConsoleMode.ASCII -> {
            val profile = activeProfile.value
            val ending = if (_appendLineEnding.value && profile.protocol.mode == ProtocolMode.ASCII) {
                profile.protocol.asciiLineEnding
            } else {
                com.buc.protocol.protocol.LineEnding.NONE
            }
            AsciiCodec.encode(text, ending)
        }
    }

    /** Formats one entry for display, never throwing on partial UTF-8. */
    fun format(entry: LogEntry): String = when (entry.direction) {
        LogDirection.TX -> "TX  " + HexCodec.formatCompact(entry.bytes)
        LogDirection.RX -> "RX  " + if (_mode.value == ConsoleMode.HEX) {
            HexCodec.formatCompact(entry.bytes)
        } else {
            AsciiCodec.toDisplayString(entry.bytes)
        }

        else -> entry.message
    }
}
