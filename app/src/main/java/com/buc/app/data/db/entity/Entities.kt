package com.buc.app.data.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * A DeviceProfile stored as one JSON document (spec §17).
 *
 * The profile's nested parts (protocol, layout, mapping, joystick) evolve together with
 * the protocol module, so storing the whole serialised object avoids a migration for
 * every field and keeps one source of truth. Columns that the UI filters on are kept
 * outside the JSON.
 */
@Entity(tableName = "device_profile")
data class DeviceProfileEntity(
    @PrimaryKey val id: String,
    val name: String,
    val transportType: String,
    val profileJson: String,
    val updatedAtMs: Long,
)

@Entity(tableName = "console_history")
data class ConsoleHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val text: String,
    val mode: String,
    val isSent: Boolean,
    val deviceId: String?,
    val timestampMs: Long,
)

@Entity(tableName = "connection_history")
data class ConnectionHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val deviceId: String,
    val deviceName: String?,
    val transportType: String,
    val success: Boolean,
    val message: String?,
    val connectedAtMs: Long,
)

/**
 * A console quick command (spec §8.2). The `content` column is the raw user text: for HEX
 * commands it stays a hex string so it round-trips through export without loss.
 */
@Entity(tableName = "console_command")
data class ConsoleCommandEntity(
    @PrimaryKey val id: String,
    val name: String,
    val content: String,
    val format: String,
    val appendLineEnding: Boolean,
    val intervalMs: Int,
    val category: String,
    val favorite: Boolean,
    val note: String,
    val updatedAtMs: Long,
)

/** A saved gamepad layout library entry (spec §12.3 多套布局), stored as one JSON document. */
@Entity(tableName = "gamepad_layout")
data class GamepadLayoutEntity(
    @PrimaryKey val id: String,
    val name: String,
    val layoutJson: String,
    val updatedAtMs: Long,
)

/** An instruction macro (spec §M3 指令宏), stored as one JSON document. */
@Entity(tableName = "macro")
data class MacroEntity(
    @PrimaryKey val id: String,
    val name: String,
    val category: String,
    val macroJson: String,
    val updatedAtMs: Long,
)
