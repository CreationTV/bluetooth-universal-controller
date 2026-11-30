package com.buc.app.data.repository

import com.buc.app.data.db.MacroDao
import com.buc.app.data.db.entity.MacroEntity
import com.buc.protocol.macro.Macro
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Instruction macros (spec M3-1 指令宏).
 *
 * A macro is a short script of steps (send command / raw hex / control frame / delay) that
 * runs over whichever transport is currently active. The steps live in the JSON column so
 * new step kinds do not need a schema change.
 */
class MacroRepository(private val dao: MacroDao) {

    val macros: Flow<List<Macro>> = dao.observeAll().map { rows -> rows.map(::decode) }

    suspend fun all(): List<Macro> = dao.listAll().map(::decode)

    suspend fun get(id: String): Macro? = dao.byId(id)?.let(::decode)

    suspend fun save(macro: Macro) = dao.upsert(encode(macro))

    suspend fun delete(id: String) = dao.delete(id)

    suspend fun count(): Int = dao.count()

    suspend fun ensureSeeded() {
        if (dao.count() > 0) return
        dao.upsert(encode(Macro.sampleBlink()))
    }

    suspend fun importAll(macros: List<Macro>) = dao.upsertAll(macros.map(::encode))

    suspend fun clear() = dao.clear()

    private fun encode(macro: Macro): MacroEntity {
        val sanitized = macro.sanitized()
        return MacroEntity(
            id = sanitized.id,
            name = sanitized.name,
            category = sanitized.category,
            macroJson = profileJson.encodeToString(Macro.serializer(), sanitized),
            updatedAtMs = System.currentTimeMillis(),
        )
    }

    private fun decode(entity: MacroEntity): Macro =
        runCatching { profileJson.decodeFromString(Macro.serializer(), entity.macroJson) }
            .getOrDefault(Macro.sampleBlink().copy(id = entity.id, name = entity.name))
}
