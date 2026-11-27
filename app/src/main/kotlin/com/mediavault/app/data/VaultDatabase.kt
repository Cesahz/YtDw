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

@Dao
interface DownloadRecordDao {
    @Query("SELECT * FROM download_records ORDER BY updatedAtMillis DESC LIMIT 200")
    fun observeRecent(): Flow<List<DownloadRecordEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: DownloadRecordEntity)

    @Query("DELETE FROM download_records WHERE status IN ('COMPLETED', 'FAILED', 'CANCELLED')")
    suspend fun clearFinished()
}

@Database(
    entities = [DownloadRecordEntity::class],
    version = 1,
    exportSchema = false
)
abstract class VaultDatabase : RoomDatabase() {
    abstract fun downloadRecordDao(): DownloadRecordDao

    companion object {
        fun build(context: Context): VaultDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                VaultDatabase::class.java,
                "media_vault.db"
            ).build()
    }
}
