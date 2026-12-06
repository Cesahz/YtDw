package com.mediavault.app.data

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VaultDatabaseMigrationTest {

    @Test
    fun runsAllSequentialMigrationsFromV1ToV5PreservingData() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_test_${System.nanoTime()}.db"
        context.deleteDatabase(dbName)

        val callback = object : SupportSQLiteOpenHelper.Callback(1) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `download_records` (
                        `id` TEXT NOT NULL,
                        `url` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `mode` TEXT NOT NULL,
                        `folderName` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `errorMessage` TEXT,
                        `createdAtMillis` INTEGER NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(callback)
                .build()
        )

        helper.use {
            val db = it.writableDatabase
            db.execSQL(
                "INSERT INTO `download_records` VALUES ('d1','https://youtu.be/x','Test','AUDIO','General','COMPLETED',NULL,100,100)"
            )

            VaultDatabase.MIGRATION_1_2.migrate(db)
            VaultDatabase.MIGRATION_2_3.migrate(db)
            VaultDatabase.MIGRATION_3_4.migrate(db)
            VaultDatabase.MIGRATION_4_5.migrate(db)

            val tables = mutableSetOf<String>()
            db.query("SELECT name FROM sqlite_master WHERE type='table'").use { cursor ->
                while (cursor.moveToNext()) tables += cursor.getString(0)
            }
            assertTrue("downloaded_media_index" in tables)
            assertTrue("local_media_metadata" in tables)
            assertTrue("user_playlists" in tables)
            assertTrue("playlist_entries" in tables)
            assertTrue("mapped_folders" in tables)
            assertTrue("lyrics_cache" in tables)
            assertTrue("listening_events" in tables)

            db.query("SELECT sourceUrl, lastSyncedAtMillis FROM user_playlists").use { cursor ->
                assertEquals(2, cursor.columnCount)
            }
            db.query("SELECT title FROM download_records WHERE id='d1'").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("Test", cursor.getString(0))
            }
        }
        context.deleteDatabase(dbName)
    }
}
