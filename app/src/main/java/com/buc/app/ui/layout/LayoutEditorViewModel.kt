package com.buc.app.ui.layout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.buc.app.di.AppContainer
import com.buc.protocol.command.ButtonEventType
import com.buc.protocol.layout.ControlElement
import com.buc.protocol.layout.ControlElementType
import com.buc.protocol.layout.ElementShape
import com.buc.protocol.layout.GamepadLayout
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Layout editor (spec §12). Edits happen on a local draft, so the running gamepad keeps
 * the layout it started with until the user presses 保存；the draft can also be stored in
 * the layout library and re-applied to any profile.
 */
class LayoutEditorViewModel(private val container: AppContainer) : ViewModel() {

    private val _draft = MutableStateFlow(container.activeProfile.value.layout)
    val draft: StateFlow<GamepadLayout> = _draft.asStateFlow()

    private val _selectedId = MutableStateFlow<String?>(null)
    val selectedId: StateFlow<String?> = _selectedId.asStateFlow()

    private val _toast = MutableStateFlow<String?>(null)
    val toast: StateFlow<String?> = _toast.asStateFlow()

    val savedLayouts: StateFlow<List<GamepadLayout>> = container.layoutRepository.layouts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val selected: ControlElement?
        get() = _selectedId.value?.let { _draft.value.elementById(it) }

    fun select(id: String?) {
        _selectedId.value = id
    }

    /** Adds a new element of [type] in the centre area of the screen. */
    fun addElement(type: ControlElementType) {
        val layout = _draft.value
        val count = layout.elements.count { it.type == type } + 1
        val element = ControlElement(
            id = "$type-${UUID.randomUUID().toString().take(6)}".lowercase(),
            type = type,
            label = when (type) {
                ControlElementType.BUTTON, ControlElementType.TOGGLE_BUTTON -> "键$count"
                ControlElementType.EMERGENCY_STOP -> "急停"
                ControlElementType.STATUS -> "状态"
                else -> ""
            },
            x = 0.5f,
            y = 0.5f,
            width = if (type == ControlElementType.STATUS) 0.36f else 0.18f,
            height = if (type == ControlElementType.STATUS) 0.10f else 0.18f,
            buttonIndex = if (type == ControlElementType.BUTTON || type == ControlElementType.TOGGLE_BUTTON) {
                nextFreeButtonIndex(layout)
            } else 0,
            shape = when (type) {
                ControlElementType.STATUS -> ElementShape.ROUNDED
                ControlElementType.EMERGENCY_STOP -> ElementShape.CIRCLE
                else -> ElementShape.CIRCLE
            },
            event = if (type == ControlElementType.TOGGLE_BUTTON) ButtonEventType.TOGGLE else ButtonEventType.PRESS,
        )
        _draft.value = layout.copy(elements = layout.elements + element)
        _selectedId.value = element.id
    }

    fun deleteSelected() {
        val id = _selectedId.value ?: return
        val layout = _draft.value
        _draft.value = layout.copy(elements = layout.elements.filterNot { it.id == id })
        _selectedId.value = null
    }

    fun duplicateSelected() {
        val element = selected ?: return
        val layout = _draft.value
        val copy = element.copy(
            id = "${element.type}-${UUID.randomUUID().toString().take(6)}".lowercase(),
            x = (element.x + 0.04f).coerceIn(0f, 1f),
            y = (element.y + 0.04f).coerceIn(0f, 1f),
        )
        _draft.value = layout.copy(elements = layout.elements + copy)
        _selectedId.value = copy.id
    }

    /** Moves the selected element by a normalised delta (dragging inside the canvas). */
    fun moveSelectedBy(dx: Float, dy: Float) {
        val element = selected ?: return
        updateElement(element.copy(x = element.x + dx, y = element.y + dy))
    }

    fun updateElement(element: ControlElement) {
        val layout = _draft.value
        val index = layout.elements.indexOfFirst { it.id == element.id }
        if (index < 0) return
        val updated = layout.elements.toMutableList()
        updated[index] = element.copy(
            x = element.x.coerceIn(0.02f, 0.98f),
            y = element.y.coerceIn(0.02f, 0.98f),
            width = element.width.coerceIn(0.06f, 0.6f),
            height = element.height.coerceIn(0.06f, 0.6f),
            longPressMs = element.longPressMs.coerceIn(100, 3_000),
        )
        _draft.value = layout.copy(elements = updated)
    }

    fun bringToFront() {
        val id = _selectedId.value ?: return
        val layout = _draft.value
        val element = layout.elementById(id) ?: return
        _draft.value = layout.copy(elements = layout.elements.filterNot { it.id == id } + element)
    }

    fun sendToBack() {
        val id = _selectedId.value ?: return
        val layout = _draft.value
        val element = layout.elementById(id) ?: return
        _draft.value = layout.copy(elements = listOf(element) + layout.elements.filterNot { it.id == id })
    }

    fun setShowLabels(show: Boolean) {
        _draft.value = _draft.value.copy(showLabels = show)
    }

    fun rename(name: String) {
        _draft.value = _draft.value.copy(name = name.take(64))
    }

    fun resetToDefault() {
        _draft.value = GamepadLayout.DEFAULT
        _selectedId.value = null
    }

    /** Applies the draft to the active profile (and keeps a copy in the library). */
    fun applyToProfile() {
        viewModelScope.launch {
            container.applyLayout(_draft.value)
            _toast.value = "布局已应用到「${container.activeProfile.value.name}」"
        }
    }

    /** Saves the draft into the layout library only, without touching the active profile. */
    fun saveToLibrary() {
        viewModelScope.launch {
            container.saveLayoutToLibrary(_draft.value)
            _toast.value = "已保存到布局库"
        }
    }

    fun loadFromLibrary(id: String) {
        viewModelScope.launch {
            val layout = container.layoutRepository.get(id)
            if (layout == null) {
                _toast.value = "布局不存在"
            } else {
                _draft.value = layout
                _selectedId.value = null
            }
        }
    }

    fun deleteFromLibrary(id: String) {
        viewModelScope.launch {
            container.deleteLayoutFromLibrary(id)
            _toast.value = "已从布局库删除"
        }
    }

    fun consumeToast() {
        _toast.value = null
    }

    private fun nextFreeButtonIndex(layout: GamepadLayout): Int {
        val used = layout.elements.filter { it.type == ControlElementType.BUTTON }.map { it.buttonIndex }.toSet()
        return (0 until 16).firstOrNull { it !in used } ?: 0
    }
}
