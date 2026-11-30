package com.buc.app.ui.macros

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.buc.app.core.MacroRunState
import com.buc.app.di.AppContainer
import com.buc.protocol.console.ConsoleCommand
import com.buc.protocol.macro.Macro
import com.buc.protocol.macro.MacroStep
import com.buc.protocol.macro.MacroStepType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

/** Drives the macro list / editor / runner (spec M3-1 指令宏). */
class MacrosViewModel(private val container: AppContainer) : ViewModel() {

    val macros: StateFlow<List<Macro>> = container.macroRepository.macros
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val commands: StateFlow<List<ConsoleCommand>> = container.commandRepository.commands
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val runState: StateFlow<MacroRunState?> = container.macroExecutor.state
    val runLog: StateFlow<List<String>> = container.macroExecutor.log

    private val _draft = MutableStateFlow<Macro?>(null)
    val draft: StateFlow<Macro?> = _draft.asStateFlow()

    private val _toast = MutableStateFlow<String?>(null)
    val toast: StateFlow<String?> = _toast.asStateFlow()

    fun newMacro() {
        _draft.value = Macro(
            id = "macro-${UUID.randomUUID().toString().take(8)}",
            name = "新宏",
            steps = listOf(
                MacroStep(
                    id = "step-${UUID.randomUUID().toString().take(8)}",
                    type = MacroStepType.SEND_COMMAND,
                    commandId = commands.value.firstOrNull()?.id.orEmpty(),
                ),
            ),
        )
    }

    fun edit(macro: Macro) {
        _draft.value = macro
    }

    fun dismissDraft() {
        _draft.value = null
    }

    fun updateDraft(transform: (Macro) -> Macro) {
        _draft.value = _draft.value?.let(transform)
    }

    fun addStep(type: MacroStepType) {
        updateDraft { macro ->
            if (macro.steps.size >= 64) return@updateDraft macro
            macro.copy(
                steps = macro.steps + MacroStep(
                    id = "step-${UUID.randomUUID().toString().take(8)}",
                    type = type,
                    commandId = commands.value.firstOrNull()?.id.orEmpty(),
                ),
            )
        }
    }

    fun updateStep(index: Int, transform: (MacroStep) -> MacroStep) {
        updateDraft { macro ->
            if (index !in macro.steps.indices) return@updateDraft macro
            val steps = macro.steps.toMutableList()
            steps[index] = transform(steps[index])
            macro.copy(steps = steps)
        }
    }

    fun deleteStep(index: Int) {
        updateDraft { macro ->
            if (index !in macro.steps.indices) return@updateDraft macro
            macro.copy(steps = macro.steps.filterIndexed { i, _ -> i != index })
        }
    }

    fun moveStep(index: Int, delta: Int) {
        updateDraft { macro ->
            val target = index + delta
            if (index !in macro.steps.indices || target !in macro.steps.indices) return@updateDraft macro
            val steps = macro.steps.toMutableList()
            val item = steps.removeAt(index)
            steps.add(target, item)
            macro.copy(steps = steps)
        }
    }

    fun saveDraft() {
        val macro = _draft.value ?: return
        if (macro.name.isBlank()) {
            _toast.value = "请填写宏名称"
            return
        }
        if (macro.steps.isEmpty()) {
            _toast.value = "宏至少需要一个步骤"
            return
        }
        viewModelScope.launch {
            container.saveMacro(macro)
            _draft.value = null
            _toast.value = "已保存宏「${macro.name}」"
        }
    }

    fun delete(macro: Macro) {
        viewModelScope.launch {
            container.deleteMacro(macro.id)
            if (_draft.value?.id == macro.id) _draft.value = null
            _toast.value = "已删除宏「${macro.name}」"
        }
    }

    fun run(macro: Macro) {
        if (container.connectionManager.state.value != com.buc.protocol.model.ConnectionState.CONNECTED) {
            _toast.value = "请先连接设备再运行宏"
            return
        }
        container.runMacro(macro)
    }

    fun stop() {
        container.stopMacro()
    }

    fun consumeToast() {
        _toast.value = null
    }
}
