package com.buc.app.core

import com.buc.bluetooth.comm.ConnectionManager
import com.buc.bluetooth.comm.SendPriority
import com.buc.protocol.console.ConsoleCommand
import com.buc.protocol.console.ConsoleEncodeResult
import com.buc.protocol.macro.Macro
import com.buc.protocol.model.ConnectionState
import com.buc.protocol.profile.DeviceProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Runs the profile's "on connect" automation (spec M3-7 自动化控制任务).
 *
 * When a link becomes CONNECTED the engine sends the configured console commands once and
 * optionally starts a macro (for example: power on, then blink the LED). It only reacts to
 * the CONNECTED edge, so re-activating another device does not replay the sequence.
 */
class AutomationEngine(
    private val scope: CoroutineScope,
    private val connectionManager: ConnectionManager,
    private val profileProvider: () -> DeviceProfile,
    private val commandLookup: suspend (String) -> ConsoleCommand?,
    private val macroLookup: suspend (String) -> Macro?,
    private val macroExecutor: MacroExecutor,
) {

    private var lastState: ConnectionState = ConnectionState.DISCONNECTED

    fun start() {
        scope.launch {
            connectionManager.state.collect { next ->
                val wasConnected = lastState == ConnectionState.CONNECTED
                lastState = next
                if (next == ConnectionState.CONNECTED && !wasConnected) {
                    runOnConnect()
                }
            }
        }
    }

    private suspend fun runOnConnect() {
        val profile = profileProvider()
        val automation = profile.automation
        if (!automation.enabled || !automation.hasActions) return
        connectionManager.reportInfo("自动化：已连接，执行 ${profile.name} 的自动任务")

        for (id in automation.onConnectCommandIds) {
            val command = commandLookup(id) ?: continue
            when (val encoded = command.encode(profile.protocol)) {
                is ConsoleEncodeResult.Success ->
                    connectionManager.send(encoded.bytes, SendPriority.NORMAL)

                is ConsoleEncodeResult.Failure ->
                    connectionManager.reportError("自动化指令 ${command.name} 编码失败：${encoded.message}")
            }
        }

        val macroId = automation.startMacroId
        if (!macroId.isNullOrBlank()) {
            macroLookup(macroId)?.let { macro ->
                if (!macroExecutor.isRunning) {
                    connectionManager.reportInfo("自动化：启动宏 ${macro.name}")
                    macroExecutor.start(macro)
                }
            }
        }
    }
}
