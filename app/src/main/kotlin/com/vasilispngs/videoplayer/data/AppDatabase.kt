package com.vasilispngs.videoplayer.data

import android.content.Context
import androidx.room3.AutoMigration
import androidx.room3.ColumnInfo
import androidx.room3.Dao
import androidx.room3.Database
import androidx.room3.DeleteColumn
import androidx.room3.DeleteTable
import androidx.room3.Entity
import androidx.room3.Query
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.room3.Upsert
import androidx.room3.migration.AutoMigrationSpec
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "playback", primaryKeys = ["uri", "size"])
data class Playback(
    val uri: String,
    val size: Long,
    @ColumnInfo(name = "position_ms") val positionMs: Long = 0,
    @ColumnInfo(name = "duration_ms") val durationMs: Long = 0,
    @ColumnInfo(name = "subtitle_delay_ms") val subtitleDelayMs: Long = 0,
    @ColumnInfo(name = "updated_at") val updatedAt: Long = 0,
    @ColumnInfo(name = "watched", defaultValue = "0") val watched: Boolean = false,
    @ColumnInfo(name = "audio_track") val audioTrack: String? = null,
    @ColumnInfo(name = "text_chosen", defaultValue = "0") val textChosen: Boolean = false,
    @ColumnInfo(name = "text_track") val textTrack: String? = null
)

@Dao
interface PlaybackDao {
    @Query("SELECT * FROM playback")
    fun all(): Flow<List<Playback>>

    @Query("SELECT * FROM playback WHERE position_ms > 0 ORDER BY updated_at DESC")
    fun inProgress(): Flow<List<Playback>>

    @Query("SELECT * FROM playback WHERE uri = :uri AND size = :size")
    suspend fun find(uri: String, size: Long): Playback?

    @Upsert
    suspend fun save(playback: Playback)

    @Query("DELETE FROM playback WHERE uri = :uri")
    suspend fun forget(uri: String)
}

@Database(
    entities = [Playback::class],
    version = 4,
    autoMigrations = [
        AutoMigration(from = 1, to = 2, spec = AppDatabase.RemoveComputers::class),
        AutoMigration(from = 2, to = 3, spec = AppDatabase.RemoveTrackChoices::class),
        AutoMigration(from = 3, to = 4)
    ]
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun playback(): PlaybackDao

    @DeleteTable(tableName = "computers")
    class RemoveComputers : AutoMigrationSpec {
        override suspend fun onPostMigrate(connection: SQLiteConnection) {
            connection.execSQL("DELETE FROM playback WHERE uri LIKE 'smb:%'")
        }
    }

    @DeleteColumn(tableName = "playback", columnName = "audio_track")
    @DeleteColumn(tableName = "playback", columnName = "text_chosen")
    @DeleteColumn(tableName = "playback", columnName = "text_track")
    class RemoveTrackChoices : AutoMigrationSpec

    companion object {
        fun create(context: Context): AppDatabase = Room.databaseBuilder<AppDatabase>(context, DATABASE_NAME)
            .setDriver(AndroidSQLiteDriver())
            .allowDataLossOnRecovery(true)
            .build()
    }
}

internal const val DATABASE_NAME = "video-player.db"
