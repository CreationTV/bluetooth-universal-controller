package com.buc.app.ui.commands

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.buc.app.di.AppContainer
import com.buc.bluetooth.comm.SendPriority
import com.buc.protocol.console.ConsoleCommand
import com.buc.protocol.console.ConsoleEncodeResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Owns the reusable console command library (spec §8.2): CRUD, categories, favourites
 * and import/export. Deliberately independent from [com.buc.app.ui.console.ConsoleViewModel]
 * so the manager screen can be opened without touching the live console stream.
 */
class CommandManagerViewModel(private val container: AppContainer) : ViewModel() {

    val commands: StateFlow<List<ConsoleCommand>> = container.commandRepository.commands
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _draft = MutableStateFlow<ConsoleCommand?>(null)
    val draft: StateFlow<ConsoleCommand?> = _draft.asStateFlow()

    private val _toast = MutableStateFlow<String?>(null)
    val toast: StateFlow<String?> = _toast.asStateFlow()

    fun newCommand() {
        _draft.value = ConsoleCommand(
            id = "cmd-${UUID.randomUUID().toString().take(8)}",
            name = "新指令",
            content = "",
        )
    }

    fun edit(command: ConsoleCommand) {
        _draft.value = command
    }

    fun dismissDraft() {
        _draft.value = null
    }

    fun updateDraft(transform: (ConsoleCommand) -> ConsoleCommand) {
        val current = _draft.value ?: return
        _draft.value = transform(current)
    }

    fun saveDraft() {
        val draft = _draft.value ?: return
        if (draft.name.isBlank()) {
            _toast.value = "指令名称不能为空"
            return
        }
        viewModelScope.launch {
            container.saveCommand(draft)
            _draft.value = null
            _toast.value = "已保存「${draft.name}」"
        }
    }

    fun delete(command: ConsoleCommand) {
        viewModelScope.launch {
            container.deleteCommand(command.id)
            _toast.value = "已删除「${command.name}」"
        }
    }

    fun toggleFavorite(command: ConsoleCommand) {
        viewModelScope.launch { container.toggleFavoriteCommand(command) }
    }

    /** Sends a command immediately using the active profile protocol (spec §8.2 快速发送). */
    fun send(command: ConsoleCommand) {
        viewModelScope.launch {
            when (val encoded = command.encode(container.activeProfile.value.protocol)) {
                is ConsoleEncodeResult.Failure -> _toast.value = encoded.message
                is ConsoleEncodeResult.Success -> {
                    val result = container.connectionManager.send(encoded.bytes, SendPriority.NORMAL)
                    _toast.value = when (result) {
                        is com.buc.protocol.model.SendResult.Success -> "已发送「${command.name}」"
                        is com.buc.protocol.model.SendResult.Failure -> result.reason
                        com.buc.protocol.model.SendResult.Cancelled -> "发送已取消"
                    }
                    if (result is com.buc.protocol.model.SendResult.Success) {
                        container.consoleRepository.record(
                            text = command.content,
                            mode = command.format.name,
                            sent = true,
                            deviceId = container.activeProfile.value.lastConnectedDeviceId,
                        )
                    }
                }
            }
        }
    }

    suspend fun exportText(): String = container.exportCommands()

    fun importText(text: String) {
        viewModelScope.launch {
            when (val result = container.importConfig(text)) {
                is com.buc.app.data.repository.ConfigImportResult.Success ->
                    _toast.value = "已导入 ${result.commands} 条指令"
                is com.buc.app.data.repository.ConfigImportResult.Failure -> _toast.value = result.message
            }
        }
    }

    fun consumeToast() {
        _toast.value = null
    }
}
