package com.buc.protocol.macro

import com.buc.protocol.console.ConsoleCommand
import com.buc.protocol.console.ConsoleEncodeResult
import com.buc.protocol.control.ControlFrame
import com.buc.protocol.model.SendResult
import com.buc.protocol.profile.ProtocolConfig
import com.buc.protocol.protocol.HexCodec
import com.buc.protocol.protocol.HexParseResult
import com.buc.protocol.protocol.ProtocolEncoder
import kotlinx.coroutines.delay

/** Anything that can carry an already encoded byte array to the device. */
fun interface MacroSink {
    suspend fun send(bytes: ByteArray): SendResult
}

/** Outcome of one macro run; [errors] keeps human readable reasons for the UI toast. */
data class MacroRunResult(
    val sent: Int = 0,
    val failed: Int = 0,
    val skipped: Int = 0,
    val errors: List<String> = emptyList(),
) {
    val total: Int get() = sent + failed + skipped
}

/**
 * Executes [Macro]s without depending on Android (M3 §21 item 1), which keeps the whole
 * sequencing rule set unit-testable: loops, inter-step delays, HEX validation and the
 * per-step command resolution all live here.
 */
class MacroRunner(
    private val sink: MacroSink,
    private val protocolProvider: () -> ProtocolConfig,
    private val commandLookup: suspend (String) -> ConsoleCommand?,
) {
    private var sequence = 0

    suspend fun run(
        macro: Macro,
        onStep: ((MacroStep, String) -> Unit)? = null,
    ): MacroRunResult {
        val safe = macro.sanitized()
        if (safe.isEmpty) return MacroRunResult(errors = listOf("宏没有可执行的步骤"))

        var sent = 0
        var failed = 0
        var skipped = 0
        val errors = mutableListOf<String>()

        repeat(safe.loopCount) { round ->
            for (step in safe.steps) {
                if (step.delayBeforeMs > 0) delay(step.delayBeforeMs.toLong())

                val label = "第 ${round + 1} 轮 · ${step.type.label}"
                when (step.type) {
                    MacroStepType.DELAY -> {
                        skipped += 0
                        onStep?.invoke(step, "$label（${step.delayBeforeMs} ms）")
                    }

                    MacroStepType.RAW_BYTES -> {
                        when (val parsed = HexCodec.parse(step.rawHex)) {
                            is HexParseResult.Success -> {
                                when (val result = sink.send(parsed.bytes)) {
                                    is SendResult.Success -> sent++
                                    else -> {
                                        failed++
                                        errors += "$label：${failureReason(result)}"
                                    }
                                }
                                onStep?.invoke(step, "$label：${HexCodec.formatCompact(parsed.bytes)}")
                            }
                            is HexParseResult.Invalid -> {
                                failed++
                                errors += "$label：HEX 无效（${parsed.message}）"
                                onStep?.invoke(step, "$label：HEX 无效")
                            }
                        }
                    }

                    MacroStepType.SEND_COMMAND -> {
                        val command = commandLookup(step.commandId)
                        if (command == null) {
                            failed++
                            errors += "$label：找不到指令 ${step.commandId.ifBlank { "(未选择)" }}"
                            onStep?.invoke(step, "$label：指令不存在")
                            continue
                        }
                        when (val encoded = command.encode(protocolProvider())) {
                            is ConsoleEncodeResult.Success -> {
                                when (val result = sink.send(encoded.bytes)) {
                                    is SendResult.Success -> sent++
                                    else -> {
                                        failed++
                                        errors += "$label：${failureReason(result)}"
                                    }
                                }
                                onStep?.invoke(step, "$label：${command.name}")
                            }
                            is ConsoleEncodeResult.Failure -> {
                                failed++
                                errors += "$label：${encoded.message}"
                                onStep?.invoke(step, "$label：编码失败")
                            }
                        }
                    }

                    MacroStepType.CONTROL_FRAME -> {
                        val frame = ControlFrame(
                            leftX = step.leftX,
                            leftY = step.leftY,
                            rightX = step.rightX,
                            rightY = step.rightY,
                            buttons = step.buttons,
                        ).clamped()
                        val bytes = ProtocolEncoder.encodeControl(frame, nextSequence(), protocolProvider())
                        when (val result = sink.send(bytes)) {
                            is SendResult.Success -> sent++
                            else -> {
                                failed++
                                errors += "$label：${failureReason(result)}"
                            }
                        }
                        onStep?.invoke(step, "$label：L(${step.leftX},${step.leftY}) R(${step.rightX},${step.rightY})")
                    }
                }
            }

            if (round < safe.loopCount - 1 && safe.loopDelayMs > 0) {
                delay(safe.loopDelayMs.toLong())
            }
        }

        return MacroRunResult(sent = sent, failed = failed, skipped = skipped, errors = errors)
    }

    private fun nextSequence(): Int {
        sequence = (sequence + 1) and 0xFFFF
        return sequence
    }

    private fun failureReason(result: SendResult): String = when (result) {
        is SendResult.Success -> "成功"
        is SendResult.Failure -> result.reason
        SendResult.Cancelled -> "已取消"
    }
}
