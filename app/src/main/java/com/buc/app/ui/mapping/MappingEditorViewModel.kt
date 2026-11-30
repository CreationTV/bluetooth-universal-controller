package com.buc.app.ui.mapping

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.buc.app.di.AppContainer
import com.buc.protocol.command.CommandMapping
import com.buc.protocol.command.MappingRule
import com.buc.protocol.command.MappingSource
import com.buc.protocol.command.PayloadType
import com.buc.protocol.command.TriggerMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Editor for command mapping rules (spec §11). The draft is only pushed to the running
 * scheduler on save, so an invalid half-filled rule never reaches the transport.
 */
class MappingEditorViewModel(private val container: AppContainer) : ViewModel() {

    private val _draft = MutableStateFlow(container.activeProfile.value.mapping)
    val draft: StateFlow<CommandMapping> = _draft.asStateFlow()

    private val _toast = MutableStateFlow<String?>(null)
    val toast: StateFlow<String?> = _toast.asStateFlow()

    fun addRule() {
        val mapping = _draft.value
        val index = mapping.rules.size
        val rule = MappingRule(
            id = "rule-${UUID.randomUUID().toString().take(6)}",
            name = "规则 ${index + 1}",
            source = MappingSource.BUTTON,
            buttonIndex = 0,
            payloadType = PayloadType.UINT8,
            trigger = TriggerMode.ON_PRESS,
        )
        _draft.value = mapping.copy(rules = mapping.rules + rule)
    }

    fun updateRule(rule: MappingRule) {
        val mapping = _draft.value
        val index = mapping.rules.indexOfFirst { it.id == rule.id }
        if (index < 0) return
        val updated = mapping.rules.toMutableList()
        updated[index] = rule
        _draft.value = mapping.copy(rules = updated)
    }

    fun deleteRule(id: String) {
        val mapping = _draft.value
        _draft.value = mapping.copy(rules = mapping.rules.filterNot { it.id == id })
    }

    fun moveRule(id: String, up: Boolean) {
        val mapping = _draft.value
        val index = mapping.rules.indexOfFirst { it.id == id }
        if (index < 0) return
        val target = if (up) index - 1 else index + 1
        if (target !in mapping.rules.indices) return
        val updated = mapping.rules.toMutableList()
        val rule = updated.removeAt(index)
        updated.add(target, rule)
        _draft.value = mapping.copy(rules = updated)
    }

    fun resetToDefault() {
        _draft.value = CommandMapping.DEFAULT
    }

    fun save() {
        val mapping = _draft.value
        if (mapping.rules.isEmpty()) {
            _toast.value = "至少保留一条规则"
            return
        }
        viewModelScope.launch {
            container.saveMapping(mapping)
            _toast.value = "映射已保存（${mapping.rules.size} 条规则）"
        }
    }

    fun consumeToast() {
        _toast.value = null
    }
}
