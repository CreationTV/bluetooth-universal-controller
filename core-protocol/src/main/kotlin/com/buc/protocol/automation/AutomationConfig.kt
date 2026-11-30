package com.buc.protocol.automation

import kotlinx.serialization.Serializable

/**
 * Per-profile automation rules (M3 §21 item 7 自动化控制任务).
 *
 * Rules intentionally stay declarative and tiny: they are evaluated by the app layer on
 * every successful connection, so no background service or persistent schedule is needed.
 *
 * @param onConnectCommandIds console command ids sent in order right after connecting.
 * @param startMacroId macro executed after the on-connect commands, `null` disables it.
 */
@Serializable
data class AutomationConfig(
    val enabled: Boolean = false,
    val onConnectCommandIds: List<String> = emptyList(),
    val startMacroId: String? = null,
) {
    fun sanitized(): AutomationConfig = copy(
        onConnectCommandIds = onConnectCommandIds.filter { it.isNotBlank() }.distinct().take(16),
        startMacroId = startMacroId?.takeIf { it.isNotBlank() },
    )

    val hasActions: Boolean get() = onConnectCommandIds.isNotEmpty() || startMacroId != null
}
