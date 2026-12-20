package com.vasilispngs.videoplayer.data

import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class AppDatabaseTest {
    private val context = RuntimeEnvironment.getApplication()
    private val path = context.getDatabasePath(DATABASE_NAME)

    @Test
    fun `keeps the USB progress and drops the computers when it upgrades from the first version`() = runTest {
        path.parentFile?.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(path, null).use { db ->
            db.execSQL("CREATE TABLE IF NOT EXISTS `computers` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `host` TEXT NOT NULL, `share` TEXT NOT NULL, `user` TEXT NOT NULL, `password` BLOB NOT NULL)")
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_computers_host_share` ON `computers` (`host`, `share`)")
            db.execSQL("CREATE TABLE IF NOT EXISTS `playback` (`uri` TEXT NOT NULL, `size` INTEGER NOT NULL, `position_ms` INTEGER NOT NULL, `duration_ms` INTEGER NOT NULL, `audio_track` TEXT, `text_chosen` INTEGER NOT NULL, `text_track` TEXT, `subtitle_delay_ms` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`uri`, `size`))")
            db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
            db.execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, 'ddc6d6bd191571de8617559612396c42')")
            db.execSQL("INSERT INTO computers (host, share, user, password) VALUES ('192.168.2.2', 'Downloads', 'tv', x'00')")
            db.execSQL("INSERT INTO playback VALUES ('$USB_MOVIE', 1, 60000, 7200000, NULL, 0, NULL, 0, 2)")
            db.execSQL("INSERT INTO playback VALUES ('smb://192.168.2.2/Downloads/Movie.mp4', 2, 60000, 9960000, NULL, 0, NULL, 0, 1)")
            db.version = 1
        }

        val database = AppDatabase.create(context)
        try {
            assertEquals(listOf(USB_MOVIE), database.playback().inProgress().first().map(Playback::uri))
        } finally {
            database.close()
        }

        SQLiteDatabase.openDatabase(path.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            assertEquals(4, db.version)
            db.rawQuery("SELECT name FROM sqlite_master WHERE name = 'computers'", null).use { assertEquals(0, it.count) }
        }
    }

    @Test
    fun `keeps the progress and subtitle delay and upgrades cleanly from the second version`() = runTest {
        path.parentFile?.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(path, null).use { db ->
            db.execSQL("CREATE TABLE IF NOT EXISTS `playback` (`uri` TEXT NOT NULL, `size` INTEGER NOT NULL, `position_ms` INTEGER NOT NULL, `duration_ms` INTEGER NOT NULL, `audio_track` TEXT, `text_chosen` INTEGER NOT NULL, `text_track` TEXT, `subtitle_delay_ms` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`uri`, `size`))")
            db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
            db.execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '7b8696b7e1772335b83fac5fcd91c775')")
            db.execSQL("INSERT INTO playback VALUES ('$USB_MOVIE', 1, 60000, 7200000, '0:2', 1, '1:0', -400, 2)")
            db.version = 2
        }

        val database = AppDatabase.create(context)
        try {
            assertEquals(listOf(Playback(USB_MOVIE, 1, 60_000, 7_200_000, -400, 2)), database.playback().inProgress().first())
        } finally {
            database.close()
        }

        SQLiteDatabase.openDatabase(path.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            assertEquals(4, db.version)
            db.rawQuery("SELECT name FROM pragma_table_info('playback')", null).use { cursor ->
                val columns = buildList { while (cursor.moveToNext()) add(cursor.getString(0)) }
                assertEquals(
                    listOf("uri", "size", "position_ms", "duration_ms", "subtitle_delay_ms", "updated_at", "watched", "audio_track", "text_chosen", "text_track"),
                    columns
                )
            }
        }
    }

    @Test
    fun `adds watched and remembered track columns with defaults when upgrading from the third version`() = runTest {
        path.parentFile?.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(path, null).use { db ->
            db.execSQL("CREATE TABLE IF NOT EXISTS `playback` (`uri` TEXT NOT NULL, `size` INTEGER NOT NULL, `position_ms` INTEGER NOT NULL, `duration_ms` INTEGER NOT NULL, `subtitle_delay_ms` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`uri`, `size`))")
            db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
            db.execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, 'ee493409a2f99ed0337425866202296e')")
            db.execSQL("INSERT INTO playback VALUES ('$USB_MOVIE', 1, 60000, 7200000, -400, 2)")
            db.version = 3
        }

        val database = AppDatabase.create(context)
        try {
            assertEquals(listOf(Playback(USB_MOVIE, 1, 60_000, 7_200_000, -400, 2)), database.playback().inProgress().first())
        } finally {
            database.close()
        }

        SQLiteDatabase.openDatabase(path.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            assertEquals(4, db.version)
        }
    }

    @Test
    fun `forgets every saved position of a removed video`() = runTest {
        val database = AppDatabase.create(context)
        try {
            val playback = database.playback()
            playback.save(Playback(USB_MOVIE, 1, positionMs = 60_000, updatedAt = 3))
            playback.save(Playback(USB_MOVIE, 2, positionMs = 30_000, updatedAt = 2))
            playback.save(Playback(USB_EPISODE, 1, positionMs = 10_000, updatedAt = 1))

            playback.forget(USB_MOVIE)

            assertEquals(listOf(USB_EPISODE), playback.inProgress().first().map(Playback::uri))
        } finally {
            database.close()
        }
    }

    private companion object {
        const val USB_MOVIE = "file:///storage/1234-5678/Movie.mkv"
        const val USB_EPISODE = "file:///storage/1234-5678/Series/S01E01.mkv"
    }
}
