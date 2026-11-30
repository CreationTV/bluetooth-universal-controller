package com.buc.app.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "buc_prefs")

/**
 * Small, non relational preferences (spec §17): which profile is selected, the last
 * device, and UI choices. Everything that needs relations or history lives in Room.
 */
class AppPreferences(private val context: Context) {

    private object Keys {
        val selectedProfileId = stringPreferencesKey("selected_profile_id")
        val lastDeviceId = stringPreferencesKey("last_device_id")
        val lastTransport = stringPreferencesKey("last_transport")
        val consoleMode = stringPreferencesKey("console_mode")
        val appendLineEnding = booleanPreferencesKey("console_append_line_ending")
        val autoReconnect = booleanPreferencesKey("auto_reconnect")

        // Help system (additional spec §9): remember the last level, favourites and course progress.
        val helpMode = stringPreferencesKey("help_mode")
        val helpFavorites = stringSetPreferencesKey("help_favorites")
        val helpCourseProgress = stringSetPreferencesKey("help_course_progress")
    }

    val selectedProfileId: Flow<String?> =
        context.dataStore.data.map { it[Keys.selectedProfileId] }

    val lastDeviceId: Flow<String?> = context.dataStore.data.map { it[Keys.lastDeviceId] }

    val lastTransport: Flow<String?> = context.dataStore.data.map { it[Keys.lastTransport] }

    val consoleMode: Flow<String> =
        context.dataStore.data.map { it[Keys.consoleMode] ?: "ASCII" }

    val appendLineEnding: Flow<Boolean> =
        context.dataStore.data.map { it[Keys.appendLineEnding] ?: true }

    /** "novice" (default) or "pro"; the help screen remembers the last choice (spec §9.2). */
    val helpMode: Flow<String> =
        context.dataStore.data.map { it[Keys.helpMode] ?: "novice" }

    val helpFavorites: Flow<Set<String>> =
        context.dataStore.data.map { it[Keys.helpFavorites] ?: emptySet() }

    val helpCourseProgress: Flow<Set<String>> =
        context.dataStore.data.map { it[Keys.helpCourseProgress] ?: emptySet() }

    suspend fun setSelectedProfileId(id: String?) {
        context.dataStore.edit { prefs ->
            if (id == null) prefs.remove(Keys.selectedProfileId) else prefs[Keys.selectedProfileId] = id
        }
    }

    suspend fun setLastDevice(deviceId: String?, transport: String?) {
        context.dataStore.edit { prefs ->
            if (deviceId == null) prefs.remove(Keys.lastDeviceId) else prefs[Keys.lastDeviceId] = deviceId
            if (transport == null) prefs.remove(Keys.lastTransport) else prefs[Keys.lastTransport] = transport
        }
    }

    suspend fun setConsoleMode(mode: String) {
        context.dataStore.edit { it[Keys.consoleMode] = mode }
    }

    suspend fun setAppendLineEnding(append: Boolean) {
        context.dataStore.edit { it[Keys.appendLineEnding] = append }
    }

    suspend fun setAutoReconnect(enabled: Boolean) {
        context.dataStore.edit { it[Keys.autoReconnect] = enabled }
    }

    suspend fun setHelpMode(mode: String) {
        context.dataStore.edit { it[Keys.helpMode] = mode }
    }

    suspend fun toggleHelpFavorite(id: String) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.helpFavorites] ?: emptySet()
            prefs[Keys.helpFavorites] = if (id in current) current - id else current + id
        }
    }

    suspend fun setCourseDone(id: String, done: Boolean) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.helpCourseProgress] ?: emptySet()
            prefs[Keys.helpCourseProgress] = if (done) current + id else current - id
        }
    }

    suspend fun markAllCoursesDone(ids: Collection<String>) {
        context.dataStore.edit { it[Keys.helpCourseProgress] = ids.toSet() }
    }
}
