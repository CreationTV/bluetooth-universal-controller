package com.buc.app.core

import com.buc.bluetooth.comm.ConnectionManager
import com.buc.bluetooth.comm.SendPriority
import com.buc.protocol.console.ConsoleCommand
import com.buc.protocol.macro.Macro
import com.buc.protocol.macro.MacroRunner
import com.buc.protocol.macro.MacroSink
import com.buc.protocol.profile.ProtocolConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Snapshot of the macro currently playing, shown on the macro screen. */
data class MacroRunState(
    val macroId: String,
    val name: String,
    val done: Boolean = false,
    val sent: Int = 0,
    val failed: Int = 0,
    val cancelled: Boolean = false,
    val errors: List<String> = emptyList(),
)

/**
 * Runs macros against the active connection (spec M3-1 指令宏).
 *
 * Only one macro runs at a time so a macro cannot fight with the gamepad scheduler for the
 * link. Stopping is cooperative: the coroutine is cancelled and the state records it.
 */
class MacroExecutor(
    private val connectionManager: ConnectionManager,
    private val protocolProvider: () -> ProtocolConfig,
    private val commandLookup: suspend (String) -> ConsoleCommand?,
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _state = MutableStateFlow<MacroRunState?>(null)
    val state: StateFlow<MacroRunState?> = _state.asStateFlow()

    private val _log = MutableStateFlow<List<String>>(emptyList())
    val log: StateFlow<List<String>> = _log.asStateFlow()

    private var job: Job? = null

    private val runner = MacroRunner(
        sink = MacroSink { bytes -> connectionManager.send(bytes, SendPriority.NORMAL) },
        protocolProvider = protocolProvider,
        commandLookup = commandLookup,
    )

    val isRunning: Boolean get() = job?.isActive == true

    fun start(macro: Macro) {
        if (isRunning) return
        _log.value = emptyList()
        _state.value = MacroRunState(macroId = macro.id, name = macro.name)
        job = scope.launch {
            try {
                val result = runner.run(macro) { step, message ->
                    appendLog("${step.type.name}: $message")
                }
                _state.value = MacroRunState(
                    macroId = macro.id,
                    name = macro.name,
                    done = true,
                    sent = result.sent,
                    failed = result.failed,
                    errors = result.errors,
                )
            } catch (e: CancellationException) {
                _state.value = MacroRunState(
                    macroId = macro.id,
                    name = macro.name,
                    done = true,
                    cancelled = true,
                    sent = _state.value?.sent ?: 0,
                )
                throw e
            } catch (e: Exception) {
                appendLog("执行失败：${e.message ?: "未知错误"}")
                _state.value = MacroRunState(
                    macroId = macro.id,
                    name = macro.name,
                    done = true,
                    failed = 1,
                    errors = listOf(e.message ?: "未知错误"),
                )
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
    }

    fun clearLog() {
        _log.value = emptyList()
    }

    private fun appendLog(line: String) {
        _log.value = (_log.value + line).takeLast(80)
    }
}
