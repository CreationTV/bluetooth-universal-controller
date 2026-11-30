package com.buc.app.data.db

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import android.content.Context
import com.buc.app.data.db.entity.ConnectionHistoryEntity
import com.buc.app.data.db.entity.ConsoleCommandEntity
import com.buc.app.data.db.entity.ConsoleHistoryEntity
import com.buc.app.data.db.entity.DeviceProfileEntity
import com.buc.app.data.db.entity.GamepadLayoutEntity
import com.buc.app.data.db.entity.MacroEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DeviceProfileDao {

    @Query("SELECT * FROM device_profile ORDER BY updatedAtMs DESC")
    fun observeAll(): Flow<List<DeviceProfileEntity>>

    @Query("SELECT * FROM device_profile ORDER BY updatedAtMs DESC")
    suspend fun listAll(): List<DeviceProfileEntity>

    @Query("SELECT * FROM device_profile WHERE id = :id LIMIT 1")
    suspend fun byId(id: String): DeviceProfileEntity?

    @Query("SELECT * FROM device_profile WHERE id = :id LIMIT 1")
    fun observeById(id: String): Flow<DeviceProfileEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DeviceProfileEntity)

    @Query("DELETE FROM device_profile WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT COUNT(*) FROM device_profile")
    suspend fun count(): Int
}

@Dao
interface ConsoleHistoryDao {

    @Query("SELECT * FROM console_history ORDER BY timestampMs DESC LIMIT :limit")
    fun observeRecent(limit: Int = 200): Flow<List<ConsoleHistoryEntity>>

    @Insert
    suspend fun insert(entity: ConsoleHistoryEntity)

    @Query("DELETE FROM console_history")
    suspend fun clear()
}

@Dao
interface ConnectionHistoryDao {

    @Query("SELECT * FROM connection_history ORDER BY connectedAtMs DESC LIMIT :limit")
    fun observeRecent(limit: Int = 50): Flow<List<ConnectionHistoryEntity>>

    @Insert
    suspend fun insert(entity: ConnectionHistoryEntity)

    @Query("DELETE FROM connection_history")
    suspend fun clear()
}

@Dao
interface ConsoleCommandDao {

    @Query("SELECT * FROM console_command ORDER BY favorite DESC, category ASC, name ASC")
    fun observeAll(): Flow<List<ConsoleCommandEntity>>

    @Query("SELECT * FROM console_command ORDER BY favorite DESC, category ASC, name ASC")
    suspend fun listAll(): List<ConsoleCommandEntity>

    @Query("SELECT COUNT(*) FROM console_command")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ConsoleCommandEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<ConsoleCommandEntity>)

    @Query("DELETE FROM console_command WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM console_command")
    suspend fun clear()
}

@Dao
interface GamepadLayoutDao {

    @Query("SELECT * FROM gamepad_layout ORDER BY updatedAtMs DESC")
    fun observeAll(): Flow<List<GamepadLayoutEntity>>

    @Query("SELECT * FROM gamepad_layout ORDER BY updatedAtMs DESC")
    suspend fun listAll(): List<GamepadLayoutEntity>

    @Query("SELECT * FROM gamepad_layout WHERE id = :id LIMIT 1")
    suspend fun byId(id: String): GamepadLayoutEntity?

    @Query("SELECT COUNT(*) FROM gamepad_layout")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: GamepadLayoutEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<GamepadLayoutEntity>)

    @Query("DELETE FROM gamepad_layout WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface MacroDao {

    @Query("SELECT * FROM macro ORDER BY updatedAtMs DESC")
    fun observeAll(): Flow<List<MacroEntity>>

    @Query("SELECT * FROM macro ORDER BY updatedAtMs DESC")
    suspend fun listAll(): List<MacroEntity>

    @Query("SELECT * FROM macro WHERE id = :id LIMIT 1")
    suspend fun byId(id: String): MacroEntity?

    @Query("SELECT COUNT(*) FROM macro")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: MacroEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<MacroEntity>)

    @Query("DELETE FROM macro WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM macro")
    suspend fun clear()
}

@Database(
    entities = [
        DeviceProfileEntity::class,
        ConsoleHistoryEntity::class,
        ConnectionHistoryEntity::class,
        ConsoleCommandEntity::class,
        GamepadLayoutEntity::class,
        MacroEntity::class,
    ],
    version = 3,
    exportSchema = true,
)
abstract class BucDatabase : RoomDatabase() {

    abstract fun profileDao(): DeviceProfileDao

    abstract fun consoleDao(): ConsoleHistoryDao

    abstract fun connectionHistoryDao(): ConnectionHistoryDao

    abstract fun commandDao(): ConsoleCommandDao

    abstract fun layoutDao(): GamepadLayoutDao

    abstract fun macroDao(): MacroDao

    companion object {
        private const val NAME = "buc.db"

        /**
         * v1 -> v2 (M2): adds the command library and layout library tables. The old data
         * (profiles / console history / connection history) is preserved.
         */
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `console_command` (" +
                        "`id` TEXT NOT NULL, `name` TEXT NOT NULL, `content` TEXT NOT NULL, " +
                        "`format` TEXT NOT NULL, `appendLineEnding` INTEGER NOT NULL, " +
                        "`intervalMs` INTEGER NOT NULL, `category` TEXT NOT NULL, " +
                        "`favorite` INTEGER NOT NULL, `note` TEXT NOT NULL, " +
                        "`updatedAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `gamepad_layout` (" +
                        "`id` TEXT NOT NULL, `name` TEXT NOT NULL, `layoutJson` TEXT NOT NULL, " +
                        "`updatedAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                )
            }
        }

        /**
         * v2 -> v3 (M3): adds the instruction macro table.
         */
        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `macro` (" +
                        "`id` TEXT NOT NULL, `name` TEXT NOT NULL, `category` TEXT NOT NULL, " +
                        "`macroJson` TEXT NOT NULL, `updatedAtMs` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`id`))",
                )
            }
        }

        fun build(context: Context): BucDatabase =
            Room.databaseBuilder(context.applicationContext, BucDatabase::class.java, NAME)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
    }
}
