package com.buc.protocol.macro

import kotlinx.serialization.Serializable

/** What a single macro step does (M3 §21 item 1 指令宏). */
@Serializable
enum class MacroStepType(val label: String) {
    /** Send a saved console command (resolved by id at run time). */
    SEND_COMMAND("发送指令"),

    /** Send raw bytes typed as HEX. */
    RAW_BYTES("发送 HEX"),

    /** Send one control frame built from the given axes/buttons. */
    CONTROL_FRAME("控制帧"),

    /** Only wait; useful to insert pauses between actions. */
    DELAY("延时"),
}

/**
 * One step of a macro.
 *
 * @param commandId id of a [com.buc.protocol.console.ConsoleCommand]; empty means skipped.
 * @param rawHex bytes for [MacroStepType.RAW_BYTES], e.g. `"01 02 FF"`.
 * @param delayBeforeMs pause inserted before executing this step, 0–60000 ms.
 */
@Serializable
data class MacroStep(
    val id: String = "step",
    val type: MacroStepType = MacroStepType.SEND_COMMAND,
    val commandId: String = "",
    val rawHex: String = "",
    val delayBeforeMs: Int = 0,
    val leftX: Int = 0,
    val leftY: Int = 0,
    val rightX: Int = 0,
    val rightY: Int = 0,
    val buttons: Int = 0,
) {
    fun sanitized(): MacroStep = copy(
        delayBeforeMs = delayBeforeMs.coerceIn(0, 60_000),
        leftX = leftX.coerceIn(-1000, 1000),
        leftY = leftY.coerceIn(-1000, 1000),
        rightX = rightX.coerceIn(-1000, 1000),
        rightY = rightY.coerceIn(-1000, 1000),
        buttons = buttons and 0xFFFF,
    )
}

/**
 * An ordered list of steps with optional looping (M3 自动化基础单元).
 *
 * @param loopCount how many times the whole sequence runs, 1–100.
 * @param loopDelayMs pause between repetitions, 0–60000 ms.
 */
@Serializable
data class Macro(
    val id: String = "macro",
    val name: String = "新宏",
    val category: String = "通用",
    val description: String = "",
    val steps: List<MacroStep> = emptyList(),
    val loopCount: Int = 1,
    val loopDelayMs: Int = 200,
) {
    fun sanitized(): Macro = copy(
        name = name.trim().ifBlank { "未命名宏" }.take(48),
        category = category.trim().ifBlank { "通用" }.take(24),
        description = description.take(200),
        steps = steps.take(64).map { it.sanitized() },
        loopCount = loopCount.coerceIn(1, 100),
        loopDelayMs = loopDelayMs.coerceIn(0, 60_000),
    )

    val isEmpty: Boolean get() = steps.isEmpty()

    companion object {
        fun sampleBlink(): Macro = Macro(
            id = "macro-sample-blink",
            name = "点灯两次",
            category = "示例",
            description = "发送两次 HEX 后等待，演示延时与控制帧",
            steps = listOf(
                MacroStep(id = "s1", type = MacroStepType.RAW_BYTES, rawHex = "01 01 FF"),
                MacroStep(id = "s2", type = MacroStepType.DELAY, delayBeforeMs = 300),
                MacroStep(id = "s3", type = MacroStepType.RAW_BYTES, rawHex = "01 00 FF"),
            ),
            loopCount = 2,
            loopDelayMs = 300,
        )
    }
}
