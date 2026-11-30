package com.buc.app.data.repository

import com.buc.app.data.db.ConnectionHistoryDao
import com.buc.app.data.db.ConsoleHistoryDao
import com.buc.app.data.db.DeviceProfileDao
import com.buc.app.data.db.entity.ConnectionHistoryEntity
import com.buc.app.data.db.entity.ConsoleHistoryEntity
import com.buc.app.data.db.entity.DeviceProfileEntity
import com.buc.protocol.profile.DeviceProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

/** JSON settings shared by every profile row. */
internal val profileJson = Json {
    encodeDefaults = true
    ignoreUnknownKeys = true
    explicitNulls = false
}

/**
 * Owns DeviceProfile persistence (spec §17): the repository is the only place that
 * knows a profile is a JSON document inside a Room row.
 */
class ProfileRepository(private val dao: DeviceProfileDao) {

    val profiles: Flow<List<DeviceProfile>> =
        dao.observeAll().map { rows -> rows.mapNotNull { decode(it) } }

    fun observeProfile(id: String): Flow<DeviceProfile?> =
        dao.observeById(id).map { it?.let(::decode) }

    suspend fun get(id: String): DeviceProfile? = dao.byId(id)?.let(::decode)

    suspend fun all(): List<DeviceProfile> = dao.listAll().mapNotNull(::decode)

    suspend fun save(profile: DeviceProfile) {
        val sanitized = profile.sanitized().copy(updatedAtMs = System.currentTimeMillis())
        dao.upsert(
            DeviceProfileEntity(
                id = sanitized.id,
                name = sanitized.name,
                transportType = sanitized.transportType.name,
                profileJson = profileJson.encodeToString(DeviceProfile.serializer(), sanitized),
                updatedAtMs = sanitized.updatedAtMs,
            ),
        )
    }

    suspend fun delete(id: String) {
        if (id == DeviceProfile.DEFAULT_ID) return // the default profile is never removed
        dao.delete(id)
    }

    /** Ensures the default and BLE presets exist on first launch. */
    suspend fun ensureSeeded() {
        if (dao.count() > 0) return
        save(DeviceProfile.DEFAULT)
        save(DeviceProfile.BLE_HM10)
        save(DeviceProfile.BLE_NUS)
    }

    private fun decode(entity: DeviceProfileEntity): DeviceProfile? = runCatching {
        profileJson.decodeFromString(DeviceProfile.serializer(), entity.profileJson)
    }.getOrNull()
}

/** Console command history (spec §8.3). */
class ConsoleRepository(private val dao: ConsoleHistoryDao) {

    fun recent(limit: Int = 200): Flow<List<ConsoleHistoryEntity>> = dao.observeRecent(limit)

    suspend fun record(text: String, mode: String, sent: Boolean, deviceId: String?) {
        if (text.isBlank()) return
        dao.insert(
            ConsoleHistoryEntity(
                text = text,
                mode = mode,
                isSent = sent,
                deviceId = deviceId,
                timestampMs = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun clear() = dao.clear()
}

/** Connection attempts, shown on the monitor screen (spec §14). */
class ConnectionHistoryRepository(private val dao: ConnectionHistoryDao) {

    fun recent(limit: Int = 50): Flow<List<ConnectionHistoryEntity>> = dao.observeRecent(limit)

    suspend fun record(
        deviceId: String,
        deviceName: String?,
        transportType: String,
        success: Boolean,
        message: String?,
    ) {
        dao.insert(
            ConnectionHistoryEntity(
                deviceId = deviceId,
                deviceName = deviceName,
                transportType = transportType,
                success = success,
                message = message,
                connectedAtMs = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun clear() = dao.clear()
}
