package com.buc.app.data.repository

import com.buc.app.data.db.ConsoleCommandDao
import com.buc.app.data.db.GamepadLayoutDao
import com.buc.app.data.db.entity.ConsoleCommandEntity
import com.buc.app.data.db.entity.GamepadLayoutEntity
import com.buc.protocol.config.ConfigDecodeResult
import com.buc.protocol.config.ConfigPack
import com.buc.protocol.config.ConfigPackCodec
import com.buc.protocol.console.ConsoleCommand
import com.buc.protocol.console.ConsoleCommandFormat
import com.buc.protocol.layout.GamepadLayout
import com.buc.protocol.profile.DeviceProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Console quick commands (spec §8.2). */
class ConsoleCommandRepository(private val dao: ConsoleCommandDao) {

    val commands: Flow<List<ConsoleCommand>> = dao.observeAll().map { rows -> rows.map(::decode) }

    suspend fun all(): List<ConsoleCommand> = dao.listAll().map(::decode)

    suspend fun byId(id: String): ConsoleCommand? = dao.listAll().firstOrNull { it.id == id }?.let(::decode)

    suspend fun save(command: ConsoleCommand) = dao.upsert(encode(command))

    suspend fun delete(id: String) = dao.delete(id)

    suspend fun toggleFavorite(command: ConsoleCommand) = dao.upsert(encode(command.copy(favorite = !command.favorite)))

    /** Seeds the built-in ESP32 debug commands on first launch. */
    suspend fun ensureSeeded() {
        if (dao.count() > 0) return
        dao.upsertAll(ConsoleCommand.defaults().map(::encode))
    }

    suspend fun importAll(commands: List<ConsoleCommand>) {
        dao.upsertAll(commands.map(::encode))
    }

    suspend fun clear() = dao.clear()


    private fun encode(command: ConsoleCommand): ConsoleCommandEntity {
        val sanitized = command.sanitized()
        return ConsoleCommandEntity(
            id = sanitized.id,
            name = sanitized.name,
            content = sanitized.content,
            format = sanitized.format.name,
            appendLineEnding = sanitized.appendLineEnding,
            intervalMs = sanitized.intervalMs,
            category = sanitized.category,
            favorite = sanitized.favorite,
            note = sanitized.note,
            updatedAtMs = System.currentTimeMillis(),
        )
    }

    private fun decode(entity: ConsoleCommandEntity): ConsoleCommand = ConsoleCommand(
        id = entity.id,
        name = entity.name,
        content = entity.content,
        format = runCatching { ConsoleCommandFormat.valueOf(entity.format) }
            .getOrDefault(ConsoleCommandFormat.ASCII),
        appendLineEnding = entity.appendLineEnding,
        intervalMs = entity.intervalMs,
        category = entity.category,
        favorite = entity.favorite,
        note = entity.note,
    )
}

/** Multi-layout library (spec §12.3). */
class GamepadLayoutRepository(private val dao: GamepadLayoutDao) {

    val layouts: Flow<List<GamepadLayout>> = dao.observeAll().map { rows -> rows.map(::decode) }

    suspend fun get(id: String): GamepadLayout? = dao.byId(id)?.let(::decode)

    suspend fun all(): List<GamepadLayout> = dao.listAll().map(::decode)

    suspend fun save(layout: GamepadLayout) = dao.upsert(encode(layout))

    suspend fun delete(id: String) {
        if (id == GamepadLayout.DEFAULT_ID) return
        dao.delete(id)
    }

    suspend fun ensureSeeded() {
        if (dao.count() > 0) return
        dao.upsertAll(listOf(encode(GamepadLayout.DEFAULT), encode(GamepadLayout.MINIMAL)))
    }

    suspend fun importAll(layouts: List<GamepadLayout>) = dao.upsertAll(layouts.map(::encode))

    suspend fun count(): Int = dao.count()

    private fun encode(layout: GamepadLayout): GamepadLayoutEntity {
        val sanitized = layout.sanitized()
        return GamepadLayoutEntity(
            id = sanitized.id,
            name = sanitized.name,
            layoutJson = profileJson.encodeToString(GamepadLayout.serializer(), sanitized),
            updatedAtMs = System.currentTimeMillis(),
        )
    }

    private fun decode(entity: GamepadLayoutEntity): GamepadLayout =
        runCatching { profileJson.decodeFromString(GamepadLayout.serializer(), entity.layoutJson) }
            .getOrDefault(GamepadLayout.DEFAULT)
}

sealed interface ConfigImportResult {
    data class Success(
        val profiles: Int,
        val layouts: Int,
        val commands: Int,
        val macros: Int = 0,
    ) : ConfigImportResult
    data class Failure(val message: String) : ConfigImportResult
}

/**
 * Exports / imports the whole user configuration as one versioned JSON document
 * (spec §13 导入/导出). Profiles keep their embedded layout and mapping, while the
 * layout library and console commands travel separately so they survive re-import.
 */
class ConfigRepository(
    private val profileRepository: ProfileRepository,
    private val layoutRepository: GamepadLayoutRepository,
    private val commandRepository: ConsoleCommandRepository,
    private val macroRepository: MacroRepository,
) {

    suspend fun exportPack(): String {
        val pack = ConfigPack(
            exportedAtMs = System.currentTimeMillis(),
            profiles = profileRepository.all(),
            layouts = layoutRepository.all(),
            commands = commandRepository.all().filter { it.id.isNotEmpty() },
            macros = macroRepository.all().filter { it.id.isNotEmpty() },
        )
        return ConfigPackCodec.encode(pack)
    }

    suspend fun importPack(text: String): ConfigImportResult {
        return when (val decoded = ConfigPackCodec.decode(text)) {
            is ConfigDecodeResult.Failure -> ConfigImportResult.Failure(decoded.message)
            is ConfigDecodeResult.Success -> {
                val pack = decoded.pack
                pack.profiles.forEach { profileRepository.save(it) }
                if (pack.layouts.isNotEmpty()) layoutRepository.importAll(pack.layouts)
                if (pack.commands.isNotEmpty()) commandRepository.importAll(pack.commands)
                if (pack.macros.isNotEmpty()) macroRepository.importAll(pack.macros)
                ConfigImportResult.Success(
                    profiles = pack.profiles.size,
                    layouts = pack.layouts.size,
                    commands = pack.commands.size,
                    macros = pack.macros.size,
                )
            }
        }
    }

    suspend fun exportProfiles(): String = ConfigPackCodec.encode(
        ConfigPack(profiles = profileRepository.all()),
    )

    suspend fun exportLayouts(): String = ConfigPackCodec.encode(
        ConfigPack(layouts = layoutRepository.all()),
    )

    suspend fun exportCommands(): String = ConfigPackCodec.encode(
        ConfigPack(commands = commandRepository.all()),
    )

    suspend fun exportMacros(): String = ConfigPackCodec.encode(
        ConfigPack(macros = macroRepository.all()),
    )

    suspend fun importProfiles(text: String): ConfigImportResult = importPack(text)

    companion object {
        /** Suggests a stable file name for the SAF create-document dialog. */
        fun suggestedFileName(scope: String = "backup"): String {
            val stamp = java.text.SimpleDateFormat("yyyyMMdd-HHmm", java.util.Locale.US)
                .format(java.util.Date())
            return "buc-$scope-$stamp.json"
        }
    }
}
