package com.buc.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.buc.app.di.AppContainer
import com.buc.app.help.HelpLevel
import com.buc.protocol.console.ConsoleCommand
import com.buc.protocol.macro.Macro
import com.buc.protocol.profile.DeviceProfile
import com.buc.protocol.protocol.ProtocolField
import com.buc.protocol.protocol.ProtocolFieldType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Profile + protocol configuration editing (spec §13 / §17).
 *
 * Edits go to a [draft] copy; nothing touches the running scheduler until the user
 * saves, so a half-typed UUID can never be used for a connection attempt.
 */
class SettingsViewModel(private val container: AppContainer) : ViewModel() {

    val profiles: StateFlow<List<DeviceProfile>> = container.profileRepository.profiles
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val activeProfile: StateFlow<DeviceProfile> = container.activeProfile

    private val _draft = MutableStateFlow(container.activeProfile.value)
    val draft: StateFlow<DeviceProfile> = _draft.asStateFlow()

    private val _toast = MutableStateFlow<String?>(null)
    val toast: StateFlow<String?> = _toast.asStateFlow()

    private val _saved = MutableStateFlow(false)
    val saved: StateFlow<Boolean> = _saved.asStateFlow()

    /** Selected command ids for the on-connect automation (M3-7). */
    val commands: StateFlow<List<ConsoleCommand>> = container.commandRepository.commands
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val macros: StateFlow<List<Macro>> = container.macroRepository.macros
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Help detail level, persisted so the guide remembers the last choice (§9). */
    val helpLevel: StateFlow<HelpLevel> = container.preferences.helpMode
        .map { HelpLevel.fromStorage(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HelpLevel.NOVICE)

    fun setHelpLevel(level: HelpLevel) {
        viewModelScope.launch { container.preferences.setHelpMode(level.storageKey) }
    }

    // --- advanced protocol fields (M3-3) -----------------------------------------

    fun addField(type: ProtocolFieldType = ProtocolFieldType.INT16_LE) {
        update { profile ->
            val fields = profile.protocol.fields
            if (fields.size >= 32) return@update profile
            val nextOffset = fields.maxOfOrNull { it.offset + it.type.size } ?: 0
            profile.copy(
                protocol = profile.protocol.copy(
                    fields = fields + ProtocolField(
                        name = "字段${fields.size + 1}",
                        type = type,
                        offset = nextOffset.coerceAtMost(4095),
                    ),
                ),
            )
        }
    }

    fun updateField(index: Int, transform: (ProtocolField) -> ProtocolField) {
        update { profile ->
            val fields = profile.protocol.fields
            if (index !in fields.indices) return@update profile
            val updated = fields.toMutableList()
            updated[index] = transform(updated[index])
            profile.copy(protocol = profile.protocol.copy(fields = updated))
        }
    }

    fun deleteField(index: Int) {
        update { profile ->
            val fields = profile.protocol.fields
            if (index !in fields.indices) return@update profile
            profile.copy(
                protocol = profile.protocol.copy(
                    fields = fields.filterIndexed { i, _ -> i != index },
                ),
            )
        }
    }

    // --- automation (M3-7) -------------------------------------------------------

    fun toggleAutomationCommand(id: String) {
        update { profile ->
            val current = profile.automation.onConnectCommandIds
            val next = if (id in current) current - id else (current + id).take(16)
            profile.copy(automation = profile.automation.copy(onConnectCommandIds = next))
        }
    }

    fun setAutomationMacro(id: String?) {
        update { profile -> profile.copy(automation = profile.automation.copy(startMacroId = id)) }
    }

    fun selectProfile(id: String) {
        viewModelScope.launch {
            container.selectProfile(id)
            _draft.value = container.activeProfile.value
            _saved.value = false
        }
    }

    fun update(transform: (DeviceProfile) -> DeviceProfile) {
        _draft.value = transform(_draft.value)
        _saved.value = false
    }

    fun save() {
        viewModelScope.launch {
            container.saveProfile(_draft.value)
            _draft.value = container.activeProfile.value
            _saved.value = true
            _toast.value = "已保存 Profile「${_draft.value.name}」"
        }
    }

    fun resetDraft() {
        _draft.value = container.activeProfile.value
        _saved.value = false
    }

    // --- profile CRUD (spec §13) -------------------------------------------------

    fun createProfile() {
        viewModelScope.launch {
            val created = container.createProfile()
            container.selectProfile(created.id)
            _draft.value = container.activeProfile.value
            _toast.value = "已创建「${created.name}」"
        }
    }

    fun duplicateProfile(id: String) {
        viewModelScope.launch {
            val copy = container.duplicateProfile(id)
            if (copy == null) {
                _toast.value = "源 Profile 已不存在"
            } else {
                container.selectProfile(copy.id)
                _draft.value = container.activeProfile.value
                _toast.value = "已复制为「${copy.name}」"
            }
        }
    }

    fun deleteProfile(id: String) {
        viewModelScope.launch {
            container.deleteProfile(id)
            _draft.value = container.activeProfile.value
            _toast.value = "已删除 Profile"
        }
    }

    // --- import / export (spec §13) ----------------------------------------------

    suspend fun exportAll(): String = container.exportConfig()

    suspend fun exportProfilesOnly(): String = container.exportProfiles()

    suspend fun exportCommandsOnly(): String = container.exportCommands()

    suspend fun exportMacrosOnly(): String = container.exportMacros()

    suspend fun importText(text: String): String {
        return when (val result = container.importConfig(text)) {
            is com.buc.app.data.repository.ConfigImportResult.Success ->
                "已导入 ${result.profiles} 个 Profile、${result.layouts} 套布局、${result.commands} 条指令、${result.macros} 个宏"

            is com.buc.app.data.repository.ConfigImportResult.Failure -> result.message
        }.also { _toast.value = it }
    }

    fun consumeToast() {
        _toast.value = null
    }

    /** Shows a transient message from the screen (e.g. file write failures). */
    fun showToast(message: String) {
        _toast.value = message
    }
}
