package com.buc.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.buc.app.di.AppContainer
import com.buc.app.help.HelpViewModel
import com.buc.app.ui.commands.CommandManagerViewModel
import com.buc.app.ui.console.ConsoleViewModel
import com.buc.app.ui.devices.DevicesViewModel
import com.buc.app.ui.gamepad.GamepadViewModel
import com.buc.app.ui.layout.LayoutEditorViewModel
import com.buc.app.ui.mapping.MappingEditorViewModel
import com.buc.app.ui.macros.MacrosViewModel
import com.buc.app.ui.monitor.MonitorViewModel
import com.buc.app.ui.settings.SettingsViewModel

/** Constructs view models with the application container; no reflection, no DI framework. */
class AppViewModelFactory(private val container: AppContainer) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = when {
        modelClass.isAssignableFrom(DevicesViewModel::class.java) -> DevicesViewModel(container)
        modelClass.isAssignableFrom(ConsoleViewModel::class.java) -> ConsoleViewModel(container)
        modelClass.isAssignableFrom(GamepadViewModel::class.java) -> GamepadViewModel(container)
        modelClass.isAssignableFrom(MonitorViewModel::class.java) -> MonitorViewModel(container)
        modelClass.isAssignableFrom(SettingsViewModel::class.java) -> SettingsViewModel(container)
        modelClass.isAssignableFrom(CommandManagerViewModel::class.java) -> CommandManagerViewModel(container)
        modelClass.isAssignableFrom(LayoutEditorViewModel::class.java) -> LayoutEditorViewModel(container)
        modelClass.isAssignableFrom(MappingEditorViewModel::class.java) -> MappingEditorViewModel(container)
        modelClass.isAssignableFrom(MacrosViewModel::class.java) -> MacrosViewModel(container)
        modelClass.isAssignableFrom(HelpViewModel::class.java) -> HelpViewModel(container)
        else -> error("未知的 ViewModel: ${modelClass.name}")
    } as T
}
