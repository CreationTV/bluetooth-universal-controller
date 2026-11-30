package com.buc.app.di

import android.content.Context
import com.buc.app.data.db.BucDatabase
import com.buc.app.data.prefs.AppPreferences
import com.buc.app.data.repository.ConfigImportResult
import com.buc.app.data.repository.ConfigRepository
import com.buc.app.data.repository.ConnectionHistoryRepository
import com.buc.app.data.repository.ConsoleCommandRepository
import com.buc.app.data.repository.ConsoleRepository
import com.buc.app.data.repository.GamepadLayoutRepository
import com.buc.app.data.repository.LogStore
import com.buc.app.data.repository.MacroRepository
import com.buc.app.data.repository.ProfileRepository
import com.buc.app.core.AutomationEngine
import com.buc.app.core.MacroExecutor
import com.buc.bluetooth.comm.ConnectionManager
import com.buc.bluetooth.control.ControlScheduler
import com.buc.bluetooth.device.BluetoothScanner
import com.buc.protocol.command.CommandMapping
import com.buc.protocol.console.ConsoleCommand
import com.buc.protocol.control.ControlMode
import com.buc.protocol.control.ControlState
import com.buc.protocol.control.JoystickConfig
import com.buc.protocol.automation.AutomationConfig
import com.buc.protocol.layout.GamepadLayout
import com.buc.protocol.macro.Macro
import com.buc.protocol.model.ConnectionState
import com.buc.protocol.profile.DeviceProfile
import com.buc.protocol.profile.ProtocolConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Manual dependency container. Hilt is deliberately avoided: the dependency graph of
 * this app is small, and explicit wiring keeps startup predictable and testable.
 *
 * Everything here is application-scoped. Screens get view models; view models get this
 * container; no screen ever constructs a Bluetooth or database object itself.
 */
class AppContainer(val appContext: Context) {

    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    // --- persistence -------------------------------------------------------------
    val database: BucDatabase = BucDatabase.build(appContext)
    val profileRepository = ProfileRepository(database.profileDao())
    val consoleRepository = ConsoleRepository(database.consoleDao())
    val connectionHistoryRepository = ConnectionHistoryRepository(database.connectionHistoryDao())
    val commandRepository = ConsoleCommandRepository(database.commandDao())
    val layoutRepository = GamepadLayoutRepository(database.layoutDao())
    val macroRepository = MacroRepository(database.macroDao())
    val configRepository =
        ConfigRepository(profileRepository, layoutRepository, commandRepository, macroRepository)
    val preferences = AppPreferences(appContext)

    // --- communication -----------------------------------------------------------
    val connectionManager = ConnectionManager(appContext, applicationScope)
    val scanner = BluetoothScanner(appContext, applicationScope)
    val logStore = LogStore(applicationScope)

    // --- control ----------------------------------------------------------------
    val controlState = ControlState()

    private val _activeProfile = MutableStateFlow(DeviceProfile.DEFAULT)
    val activeProfile: StateFlow<DeviceProfile> = _activeProfile.asStateFlow()

    val macroExecutor = MacroExecutor(
        connectionManager = connectionManager,
        protocolProvider = { _activeProfile.value.protocol },
        commandLookup = { id -> commandRepository.byId(id) },
    )

    val automationEngine = AutomationEngine(
        scope = applicationScope,
        connectionManager = connectionManager,
        profileProvider = { _activeProfile.value },
        commandLookup = { id -> commandRepository.byId(id) },
        macroLookup = { id -> macroRepository.get(id) },
        macroExecutor = macroExecutor,
    )

    val scheduler = ControlScheduler(
        scope = applicationScope,
        state = controlState,
        sender = connectionManager.sender,
        configProvider = { _activeProfile.value.protocol },
        initialMapping = _activeProfile.value.mapping,
    )

    init {
        applicationScope.launch {
            profileRepository.ensureSeeded()
            commandRepository.ensureSeeded()
            layoutRepository.ensureSeeded()
            macroRepository.ensureSeeded()
            val storedId = preferences.selectedProfileId.first()
            val profile = storedId?.let { profileRepository.get(it) } ?: DeviceProfile.DEFAULT
            applyActiveProfile(profile)
        }
        applicationScope.launch {
            connectionManager.logs.collect { logStore.record(it) }
        }
        // Spec M3-7: run the profile's on-connect automation exactly once per connection.
        automationEngine.start()
        // Spec §15.1: a lost link must stop every control task and clear latched state.
        applicationScope.launch {
            connectionManager.state.collect { state ->
                if (state != ConnectionState.CONNECTED) {
                    scheduler.stop()
                    controlState.setMode(ControlMode.IDLE)
                    controlState.setEmergencyStop(false)
                }
            }
        }
    }

    /** Switches the profile the console / gamepad / monitor act on. */
    fun applyActiveProfile(profile: DeviceProfile) {
        _activeProfile.value = profile.sanitized()
        scheduler.updateMapping(profile.mapping)
    }

    suspend fun saveProfile(profile: DeviceProfile) {
        profileRepository.save(profile)
        applyActiveProfile(profile)
    }

    suspend fun selectProfile(id: String) {
        val profile = profileRepository.get(id) ?: return
        applyActiveProfile(profile)
        preferences.setSelectedProfileId(id)
    }

    // --- profile CRUD (spec §13) -------------------------------------------------

    /** Creates a new, empty-ish profile derived from the defaults; returns it. */
    suspend fun createProfile(name: String = "新设备"): DeviceProfile {
        val id = "profile-${System.currentTimeMillis()}"
        val profile = DeviceProfile.DEFAULT.copy(
            id = id,
            name = name,
            transportType = DeviceProfile.DEFAULT.transportType,
        ).sanitized()
        profileRepository.save(profile)
        return profile
    }

    /** Duplicates a profile with every nested configuration intact. */
    suspend fun duplicateProfile(id: String): DeviceProfile? {
        val source = profileRepository.get(id) ?: return null
        val copy = source.copy(
            id = "profile-${System.currentTimeMillis()}",
            name = "${source.name} 副本".take(64),
        ).sanitized()
        profileRepository.save(copy)
        return copy
    }

    suspend fun deleteProfile(id: String) {
        if (id == DeviceProfile.DEFAULT_ID) return
        profileRepository.delete(id)
        if (_activeProfile.value.id == id) {
            val fallback = profileRepository.get(DeviceProfile.DEFAULT_ID) ?: DeviceProfile.DEFAULT
            applyActiveProfile(fallback)
            preferences.setSelectedProfileId(fallback.id)
        }
    }

    // --- nested configuration edits ----------------------------------------------

    suspend fun saveProtocolFields(fields: List<com.buc.protocol.protocol.ProtocolField>) {
        saveProtocolConfig(_activeProfile.value.protocol.copy(fields = fields))
    }

    suspend fun saveAutomation(automation: AutomationConfig) {
        saveProfile(_activeProfile.value.copy(automation = automation.sanitized()))
    }

    suspend fun saveJoystickConfig(joystick: JoystickConfig) {
        saveProfile(_activeProfile.value.copy(joystick = joystick.sanitized()))
    }

    suspend fun saveProtocolConfig(protocol: ProtocolConfig) {
        saveProfile(_activeProfile.value.copy(protocol = protocol.sanitized()))
    }

    suspend fun saveMapping(mapping: CommandMapping) {
        scheduler.updateMapping(mapping)
        saveProfile(_activeProfile.value.copy(mapping = mapping.sanitized()))
    }

    /** Applies a layout to the active profile *and* keeps a copy in the layout library. */
    suspend fun applyLayout(layout: GamepadLayout) {
        val sanitized = layout.sanitized()
        layoutRepository.save(sanitized)
        saveProfile(_activeProfile.value.copy(layout = sanitized))
    }

    suspend fun saveLayoutToLibrary(layout: GamepadLayout) = layoutRepository.save(layout.sanitized())

    suspend fun deleteLayoutFromLibrary(id: String) = layoutRepository.delete(id)

    // --- console commands (spec §8.2) --------------------------------------------

    suspend fun saveCommand(command: ConsoleCommand) = commandRepository.save(command)

    suspend fun deleteCommand(id: String) = commandRepository.delete(id)

    suspend fun toggleFavoriteCommand(command: ConsoleCommand) = commandRepository.toggleFavorite(command)

    // --- macros (spec M3-1) -------------------------------------------------------

    suspend fun saveMacro(macro: Macro) = macroRepository.save(macro)

    suspend fun deleteMacro(id: String) = macroRepository.delete(id)

    fun runMacro(macro: Macro) = macroExecutor.start(macro)

    fun stopMacro() = macroExecutor.stop()

    // --- import / export (spec §13) ----------------------------------------------

    suspend fun exportConfig(): String = configRepository.exportPack()

    suspend fun exportProfiles(): String = configRepository.exportProfiles()

    suspend fun exportCommands(): String = configRepository.exportCommands()

    suspend fun exportMacros(): String = configRepository.exportMacros()

    suspend fun importConfig(text: String): ConfigImportResult {
        val result = configRepository.importPack(text)
        if (result is ConfigImportResult.Success) {
            val refreshed = profileRepository.get(_activeProfile.value.id) ?: DeviceProfile.DEFAULT
            applyActiveProfile(refreshed)
        }
        return result
    }
}
