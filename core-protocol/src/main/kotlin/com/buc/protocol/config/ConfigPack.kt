package com.buc.protocol.config

import com.buc.protocol.console.ConsoleCommand
import com.buc.protocol.layout.GamepadLayout
import com.buc.protocol.macro.Macro
import com.buc.protocol.profile.DeviceProfile
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * One versioned export file holding every user-created configuration object (spec §13 导入/导出).
 *
 * The format is a single JSON document so users can back it up, share it, or hand-edit it.
 * [version] gates compatibility: the importer rejects newer files instead of silently
 * dropping fields it does not understand.
 */
@Serializable
data class ConfigPack(
    val version: Int = CURRENT_VERSION,
    val exportedAtMs: Long = 0L,
    val profiles: List<DeviceProfile> = emptyList(),
    val layouts: List<GamepadLayout> = emptyList(),
    val commands: List<ConsoleCommand> = emptyList(),
    /** M3: instruction macros, exported together with the other user objects. */
    val macros: List<Macro> = emptyList(),
) {
    fun sanitized(): ConfigPack = copy(
        profiles = profiles.map { it.sanitized() },
        layouts = layouts.map { it.sanitized() },
        commands = commands.map { it.sanitized() },
        macros = macros.map { it.sanitized() },
    )

    companion object {
        /** 1: M2 objects, 2: macros added. Old files still import. */
        const val CURRENT_VERSION = 2
    }
}

sealed interface ConfigDecodeResult {
    data class Success(val pack: ConfigPack) : ConfigDecodeResult
    data class Failure(val message: String) : ConfigDecodeResult
}

/** JSON codec + validation for [ConfigPack] (spec §13 导入时格式验证和错误提示). */
object ConfigPackCodec {

    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    fun encode(pack: ConfigPack): String = json.encodeToString(ConfigPack.serializer(), pack.sanitized())

    fun decode(text: String): ConfigDecodeResult {
        if (text.isBlank()) return ConfigDecodeResult.Failure("文件为空")
        val pack = try {
            json.decodeFromString(ConfigPack.serializer(), text)
        } catch (e: Exception) {
            return ConfigDecodeResult.Failure("JSON 解析失败：${e.message?.take(160) ?: "未知错误"}")
        }
        if (pack.version > ConfigPack.CURRENT_VERSION) {
            return ConfigDecodeResult.Failure(
                "配置文件版本 ${pack.version} 高于当前支持的 ${ConfigPack.CURRENT_VERSION}，请升级 App",
            )
        }
        if (pack.profiles.isEmpty() && pack.layouts.isEmpty() && pack.commands.isEmpty() && pack.macros.isEmpty()) {
            return ConfigDecodeResult.Failure("文件里没有任何可导入的配置")
        }
        val duplicateProfile = pack.profiles.groupingBy { it.id }.eachCount().filterValues { it > 1 }
        if (duplicateProfile.isNotEmpty()) {
            return ConfigDecodeResult.Failure("Profile ID 重复：${duplicateProfile.keys.joinToString()}")
        }
        if (pack.profiles.any { it.id.isBlank() }) return ConfigDecodeResult.Failure("存在 ID 为空的 Profile")
        if (pack.layouts.any { it.id.isBlank() }) return ConfigDecodeResult.Failure("存在 ID 为空的布局")
        if (pack.commands.any { it.id.isBlank() }) return ConfigDecodeResult.Failure("存在 ID 为空的指令")
        return ConfigDecodeResult.Success(pack.sanitized())
    }
}
