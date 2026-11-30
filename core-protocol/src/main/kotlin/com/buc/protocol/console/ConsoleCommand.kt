package com.buc.protocol.console

import com.buc.protocol.profile.ProtocolConfig
import com.buc.protocol.protocol.AsciiCodec
import com.buc.protocol.protocol.HexCodec
import com.buc.protocol.protocol.HexParseResult
import com.buc.protocol.protocol.LineEnding
import kotlinx.serialization.Serializable

/** How a quick command's [ConsoleCommand.content] is interpreted (spec §8.2 数据格式). */
@Serializable
enum class ConsoleCommandFormat(val label: String) { ASCII("ASCII"), HEX("HEX") }

sealed interface ConsoleEncodeResult {
    data class Success(val bytes: ByteArray) : ConsoleEncodeResult
    data class Failure(val message: String) : ConsoleEncodeResult
}

/**
 * A reusable console command (spec §8.2 常用指令管理).
 *
 * Auto send is modelled by [intervalMs] but never started implicitly: the UI has to show an
 * explicit running state, and the task must stop on page exit / disconnect (spec §8.2).
 */
@Serializable
data class ConsoleCommand(
    val id: String,
    val name: String,
    val content: String,
    val format: ConsoleCommandFormat = ConsoleCommandFormat.ASCII,
    val appendLineEnding: Boolean = true,
    /** Auto-send interval in ms; 0 means manual only. */
    val intervalMs: Int = 0,
    val category: String = DEFAULT_CATEGORY,
    val favorite: Boolean = false,
    val note: String = "",
) {
    fun sanitized(): ConsoleCommand = copy(
        name = name.take(48).ifBlank { "未命名指令" },
        content = content.take(512),
        intervalMs = intervalMs.coerceIn(0, 60_000),
        category = category.take(24).ifBlank { DEFAULT_CATEGORY },
        note = note.take(200),
    )

    /** Encodes [content] for the given profile protocol (spec §8.2 自动换行设置). */
    fun encode(protocol: ProtocolConfig): ConsoleEncodeResult {
        val ending = if (appendLineEnding) protocol.asciiLineEnding else LineEnding.NONE
        return when (format) {
            ConsoleCommandFormat.ASCII -> ConsoleEncodeResult.Success(AsciiCodec.encode(content, ending))
            ConsoleCommandFormat.HEX -> when (val parsed = HexCodec.parse(content)) {
                is HexParseResult.Success -> ConsoleEncodeResult.Success(
                    if (appendLineEnding) parsed.bytes + AsciiCodec.encode("", ending) else parsed.bytes,
                )
                is HexParseResult.Invalid -> ConsoleEncodeResult.Failure("HEX 格式错误：${parsed.message}")
            }
        }
    }

    companion object {
        const val DEFAULT_CATEGORY = "通用"

        /** Seed set for the built-in ESP32 debug bridge (firmware/esp32-debug-bridge). */
        fun defaults(): List<ConsoleCommand> = listOf(
            ConsoleCommand(
                id = "cmd-ping",
                name = "PING",
                content = "PING",
                category = "调试",
                favorite = true,
                note = "链路连通性检查，返回 PONG",
            ),
            ConsoleCommand(
                id = "cmd-stat",
                name = "STAT 状态",
                content = "STAT",
                category = "调试",
                favorite = true,
                note = "运行时长、堆、帧数、CRC 错误数",
            ),
            ConsoleCommand(
                id = "cmd-help",
                name = "HELP",
                content = "HELP",
                category = "调试",
                note = "打印固件支持的文本命令",
            ),
            ConsoleCommand(
                id = "cmd-led-on",
                name = "LED 开",
                content = "LED 1",
                category = "外设",
                note = "板载 LED 常亮",
            ),
            ConsoleCommand(
                id = "cmd-led-off",
                name = "LED 关",
                content = "LED 0",
                category = "外设",
                note = "板载 LED 熄灭",
            ),
            ConsoleCommand(
                id = "cmd-stop",
                name = "STOP 停止",
                content = "STOP",
                category = "安全",
                favorite = true,
                note = "锁存输出、拒绝后续控制帧，直到 RELEASE",
            ),
            ConsoleCommand(
                id = "cmd-release",
                name = "RELEASE 解除",
                content = "RELEASE",
                category = "安全",
                note = "解除 STOP 锁存",
            ),
            ConsoleCommand(
                id = "cmd-frame-hb",
                name = "心跳帧 (HEX)",
                content = "AA 55 01 07 00 01 00 00 E5 CA",
                format = ConsoleCommandFormat.HEX,
                category = "协议",
                note = "默认协议的二进制心跳帧，用来确认组包正确",
            ),
        )
    }
}
