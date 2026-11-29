package com.mediavault.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "download_records")
data class DownloadRecordEntity(
    @PrimaryKey val id: String,
    val url: String,
    val title: String,
    val mode: String,
    val folderName: String,
    val status: String,
    val errorMessage: String?,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
)

@Entity(
    tableName = "downloaded_media_index",
    primaryKeys = ["videoId", "mode", "isClip"]
)
data class DownloadedMediaEntity(
    val videoId: String,
    val mode: String,
    val isClip: Boolean = false,
    val title: String,
    val folderName: String,
    val filePath: String,
    val updatedAtMillis: Long
)

@Dao
interface DownloadRecordDao {
    @Query("SELECT * FROM download_records ORDER BY updatedAtMillis DESC LIMIT 200")
    fun observeRecent(): Flow<List<DownloadRecordEntity>>

    @Query("SELECT * FROM download_records WHERE status = 'COMPLETED' ORDER BY updatedAtMillis DESC LIMIT 500")
    suspend fun getCompletedOnce(): List<DownloadRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: DownloadRecordEntity)

    @Query("DELETE FROM download_records WHERE status IN ('COMPLETED', 'FAILED', 'CANCELLED')")
    suspend fun clearFinished()
}

@Dao
interface DownloadedMediaDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: DownloadedMediaEntity)

    @Query("SELECT * FROM downloaded_media_index")
    suspend fun getAll(): List<DownloadedMediaEntity>

    @Query("SELECT * FROM downloaded_media_index WHERE videoId = :videoId AND mode = :mode AND isClip = 0 LIMIT 1")
    suspend fun findByVideoIdAndMode(videoId: String, mode: String): DownloadedMediaEntity?

    @Query("DELETE FROM downloaded_media_index WHERE filePath = :filePath")
    suspend fun deleteByPath(filePath: String)

    @Query(
        "UPDATE downloaded_media_index SET folderName = :newFolder, filePath = :newPath, updatedAtMillis = :updatedAt WHERE filePath = :oldPath"
    )
    suspend fun updateLocation(oldPath: String, newFolder: String, newPath: String, updatedAt: Long)

    @Query(
        "UPDATE downloaded_media_index SET filePath = REPLACE(filePath, :oldPrefix, :newPrefix) WHERE filePath LIKE :oldPrefix || '%'"
    )
    suspend fun migrateRootPrefix(oldPrefix: String, newPrefix: String)
}

@Database(
    entities = [DownloadRecordEntity::class, DownloadedMediaEntity::class],
    version = 2,
    exportSchema = false
)
abstract class VaultDatabase : RoomDatabase() {
    abstract fun downloadRecordDao(): DownloadRecordDao
    abstract fun downloadedMediaDao(): DownloadedMediaDao

    companion object {
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `downloaded_media_index` (
                        `videoId` TEXT NOT NULL,
                        `mode` TEXT NOT NULL,
                        `isClip` INTEGER NOT NULL,
                        `title` TEXT NOT NULL,
                        `folderName` TEXT NOT NULL,
                        `filePath` TEXT NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`videoId`, `mode`, `isClip`)
                    )
                    """.trimIndent()
                )
            }
        }

        fun build(context: Context): VaultDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                VaultDatabase::class.java,
                "media_vault.db"
            )
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
