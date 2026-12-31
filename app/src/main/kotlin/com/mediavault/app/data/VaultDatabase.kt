package com.mediavault.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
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

/**
 * Índice evolutivo de metadatos locales (`v3`, migración estrictamente aditiva).
 * Guarda huella de archivo (`fileSizeBytes`, `lastModifiedMillis`) para evitar re-lecturas de
 * `MediaMetadataRetriever` y preservar ediciones manuales y campos futuros (`variantTag`).
 */
@Entity(tableName = "local_media_metadata")
data class LocalMediaMetadataEntity(
    @PrimaryKey val filePath: String,
    val fileSizeBytes: Long,
    val lastModifiedMillis: Long,
    val durationMs: Long,
    val artist: String? = null,
    val album: String? = null,
    val cleanTitle: String? = null,
    val variantTag: String? = null,
    val customCoverPath: String? = null,
    val mimeType: String? = null,
    val sourceType: String = SOURCE_VAULT,
    val isHidden: Boolean = false,
    val indexedAtMillis: Long = 0L
) {
    companion object {
        const val SOURCE_VAULT: String = "VAULT"
        const val SOURCE_MAPPED_EXTERNAL: String = "MAPPED_EXTERNAL"
    }
}

/**
 * Playlist virtual que referencia archivos sin duplicar un solo byte en disco.
 * Incluye la lista fija de Favoritas (`isFavorites = true`) y listas personalizadas con orden persistente.
 */
@Entity(tableName = "user_playlists")
data class UserPlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val isFavorites: Boolean = false,
    val sortMode: String = SORT_CUSTOM,
    val coverPath: String? = null,
    val sourceUrl: String? = null,
    val lastSyncedAtMillis: Long = 0L,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
) {
    companion object {
        const val SORT_CUSTOM: String = "CUSTOM"
        const val SORT_RECENT: String = "RECENT"
        const val SORT_TITLE: String = "TITLE"
        const val SORT_DURATION: String = "DURATION"
    }
}

/**
 * Relación ordenada entre una playlist virtual y cada archivo multimedia (`position` persistente).
 */
@Entity(
    tableName = "playlist_entries",
    primaryKeys = ["playlistId", "filePath"],
    indices = [Index(value = ["playlistId"])]
)
data class PlaylistEntryEntity(
    val playlistId: Long,
    val filePath: String,
    val position: Int,
    val addedAtMillis: Long
)

/**
 * Carpeta externa local del teléfono vinculada/mapeada sin copiar ni mover archivos manualmente.
 */
@Entity(tableName = "mapped_folders")
data class MappedFolderEntity(
    @PrimaryKey val dirPath: String,
    val displayName: String,
    val includeAudio: Boolean = true,
    val includeVideo: Boolean = false,
    val addedAtMillis: Long
)

/**
 * Caché local evolutiva de letras (`v4`, migración estrictamente aditiva).
 * Guarda letras sincronizadas `.lrc` o texto plano asociadas a `cacheKey` y ruta opcional.
 */
@Entity(tableName = "lyrics_cache")
data class LyricsCacheEntity(
    @PrimaryKey val cacheKey: String,
    val filePath: String? = null,
    val plainLyrics: String = "",
    val syncedLrc: String = "",
    val source: String = SOURCE_LOCAL_LRC,
    val updatedAtMillis: Long = 0L
) {
    companion object {
        const val SOURCE_LOCAL_LRC: String = "LOCAL_LRC"
        const val SOURCE_ONLINE_LRCLIB: String = "ONLINE_LRCLIB"
        const val SOURCE_MANUAL: String = "MANUAL"
    }
}

/**
 * Historial perpetuo y compacto de escuchas reales (`v5`, migración estrictamente aditiva).
 * Diseñado para acumular décadas de estadísticas personales sin degradar rendimiento ni depender de nube.
 */
@Entity(
    tableName = "listening_events",
    indices = [
        Index(value = ["playedAtMillis"]),
        Index(value = ["trackKey"])
    ]
)
data class ListeningEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val trackKey: String,
    val title: String,
    val artist: String = "",
    val album: String? = null,
    val durationMs: Long = 0L,
    val listenedMs: Long = 0L,
    val isVideo: Boolean = false,
    val playedAtMillis: Long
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

    @Query("SELECT * FROM downloaded_media_index WHERE videoId = :videoId AND mode = :mode AND isClip = :isClip LIMIT 1")
    suspend fun findByKey(videoId: String, mode: String, isClip: Boolean): DownloadedMediaEntity?

    @Query("DELETE FROM downloaded_media_index WHERE filePath = :filePath")
    suspend fun deleteByPath(filePath: String)

    @Query("DELETE FROM downloaded_media_index WHERE filePath = :filePath AND videoId != :videoId")
    suspend fun deleteConflictingPathOwners(filePath: String, videoId: String)

    @Query("DELETE FROM downloaded_media_index WHERE videoId = :videoId AND mode = :mode AND isClip = :isClip")
    suspend fun deleteByKey(videoId: String, mode: String, isClip: Boolean)

    @Query(
        "UPDATE downloaded_media_index SET folderName = :newFolder, filePath = :newPath, updatedAtMillis = :updatedAt WHERE filePath = :oldPath"
    )
    suspend fun updateLocation(oldPath: String, newFolder: String, newPath: String, updatedAt: Long)

    @Query(
        "UPDATE downloaded_media_index SET filePath = REPLACE(filePath, :oldPrefix, :newPrefix) WHERE filePath LIKE :oldPrefix || '%'"
    )
    suspend fun migrateRootPrefix(oldPrefix: String, newPrefix: String)
}

@Dao
interface LocalMediaMetadataDao {
    @Query("SELECT * FROM local_media_metadata")
    fun observeAll(): Flow<List<LocalMediaMetadataEntity>>

    @Query("SELECT * FROM local_media_metadata")
    suspend fun getAllOnce(): List<LocalMediaMetadataEntity>

    @Query("SELECT * FROM local_media_metadata WHERE filePath = :filePath LIMIT 1")
    suspend fun getByPath(filePath: String): LocalMediaMetadataEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: LocalMediaMetadataEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<LocalMediaMetadataEntity>)

    @Query("DELETE FROM local_media_metadata WHERE filePath = :filePath")
    suspend fun deleteByPath(filePath: String)

    @Query("UPDATE OR IGNORE local_media_metadata SET filePath = :newPath WHERE filePath = :oldPath")
    suspend fun updateFilePath(oldPath: String, newPath: String)

    @Transaction
    suspend fun updateFilePathReplacingConflict(oldPath: String, newPath: String) {
        if (oldPath == newPath) return
        val existingOld = getByPath(oldPath) ?: return
        deleteByPath(newPath)
        deleteByPath(oldPath)
        upsert(existingOld.copy(filePath = newPath))
    }
}

@Dao
interface UserPlaylistDao {
    @Query("SELECT * FROM user_playlists ORDER BY isFavorites DESC, updatedAtMillis DESC, name ASC")
    fun observePlaylists(): Flow<List<UserPlaylistEntity>>

    @Query("SELECT * FROM user_playlists ORDER BY isFavorites DESC, updatedAtMillis DESC, name ASC")
    suspend fun getPlaylistsOnce(): List<UserPlaylistEntity>

    @Query("SELECT * FROM user_playlists WHERE isFavorites = 1 LIMIT 1")
    suspend fun getFavoritesPlaylistOnce(): UserPlaylistEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: UserPlaylistEntity): Long

    @Query("UPDATE user_playlists SET name = :name, updatedAtMillis = :updatedAt WHERE id = :playlistId")
    suspend fun renamePlaylist(playlistId: Long, name: String, updatedAt: Long)

    @Query("UPDATE user_playlists SET sortMode = :sortMode, updatedAtMillis = :updatedAt WHERE id = :playlistId")
    suspend fun updateSortMode(playlistId: Long, sortMode: String, updatedAt: Long)

    @Query("UPDATE user_playlists SET updatedAtMillis = :updatedAt WHERE id = :playlistId")
    suspend fun touchPlaylist(playlistId: Long, updatedAt: Long)

    @Query("UPDATE user_playlists SET sourceUrl = :sourceUrl, lastSyncedAtMillis = :syncedAt, updatedAtMillis = :syncedAt WHERE id = :playlistId")
    suspend fun updateSyncSource(playlistId: Long, sourceUrl: String?, syncedAt: Long)

    @Query("DELETE FROM user_playlists WHERE id = :playlistId AND isFavorites = 0")
    suspend fun deletePlaylist(playlistId: Long): Int

    @Transaction
    suspend fun deleteNonFavoritesPlaylist(playlistId: Long): Boolean {
        val deleted = deletePlaylist(playlistId)
        if (deleted > 0) {
            deleteAllEntriesForPlaylist(playlistId)
            return true
        }
        return false
    }

    @Transaction
    suspend fun getOrCreateFavoritesPlaylist(name: String, now: Long): Long {
        val existing = getFavoritesPlaylistOnce()
        if (existing != null) return existing.id
        return insertPlaylist(
            UserPlaylistEntity(
                name = name,
                isFavorites = true,
                sortMode = UserPlaylistEntity.SORT_CUSTOM,
                createdAtMillis = now,
                updatedAtMillis = now
            )
        )
    }

    @Query("SELECT * FROM playlist_entries ORDER BY playlistId ASC, position ASC, addedAtMillis ASC")
    fun observeAllEntries(): Flow<List<PlaylistEntryEntity>>

    @Query("SELECT * FROM playlist_entries WHERE playlistId = :playlistId ORDER BY position ASC, addedAtMillis ASC")
    suspend fun getEntriesForPlaylistOnce(playlistId: Long): List<PlaylistEntryEntity>

    @Query("SELECT COALESCE(MAX(position), -1) FROM playlist_entries WHERE playlistId = :playlistId")
    suspend fun getMaxPosition(playlistId: Long): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertEntryIgnore(entry: PlaylistEntryEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEntries(entries: List<PlaylistEntryEntity>)

    @Query("DELETE FROM playlist_entries WHERE playlistId = :playlistId AND filePath = :filePath")
    suspend fun deleteEntry(playlistId: Long, filePath: String)

    @Query("DELETE FROM playlist_entries WHERE playlistId = :playlistId")
    suspend fun deleteAllEntriesForPlaylist(playlistId: Long)

    @Query("DELETE FROM playlist_entries WHERE filePath = :filePath")
    suspend fun deletePathFromAllPlaylists(filePath: String)

    @Query("UPDATE OR IGNORE playlist_entries SET filePath = :newPath WHERE filePath = :oldPath")
    suspend fun updateFilePathInEntries(oldPath: String, newPath: String)

    @Transaction
    suspend fun replaceOrder(playlistId: Long, orderedPaths: List<String>, now: Long) {
        val existingByPath = getEntriesForPlaylistOnce(playlistId).associateBy { it.filePath }
        deleteAllEntriesForPlaylist(playlistId)
        val rebuilt = orderedPaths.distinct().mapIndexed { index, path ->
            PlaylistEntryEntity(
                playlistId = playlistId,
                filePath = path,
                position = index,
                addedAtMillis = existingByPath[path]?.addedAtMillis ?: now
            )
        }
        if (rebuilt.isNotEmpty()) {
            upsertEntries(rebuilt)
        }
        updateSortMode(playlistId, UserPlaylistEntity.SORT_CUSTOM, now)
    }
}

@Dao
interface MappedFolderDao {
    @Query("SELECT * FROM mapped_folders ORDER BY displayName ASC")
    fun observeAll(): Flow<List<MappedFolderEntity>>

    @Query("SELECT * FROM mapped_folders ORDER BY displayName ASC")
    suspend fun getAllOnce(): List<MappedFolderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(folder: MappedFolderEntity)

    @Query("DELETE FROM mapped_folders WHERE dirPath = :dirPath")
    suspend fun deleteByPath(dirPath: String)
}

@Dao
interface LyricsCacheDao {
    @Query("SELECT * FROM lyrics_cache")
    suspend fun getAllOnce(): List<LyricsCacheEntity>

    @Query("DELETE FROM lyrics_cache WHERE filePath = :filePath")
    suspend fun deleteByFilePath(filePath: String)

    @Query("SELECT * FROM lyrics_cache WHERE cacheKey = :cacheKey LIMIT 1")
    suspend fun getByKey(cacheKey: String): LyricsCacheEntity?

    @Query("SELECT * FROM lyrics_cache WHERE filePath = :filePath LIMIT 1")
    suspend fun getByFilePath(filePath: String): LyricsCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: LyricsCacheEntity)

    @Query("UPDATE lyrics_cache SET filePath = :newPath WHERE filePath = :oldPath")
    suspend fun updateFilePath(oldPath: String, newPath: String)

    @Query("DELETE FROM lyrics_cache WHERE cacheKey = :cacheKey")
    suspend fun deleteByKey(cacheKey: String)
}

@Dao
interface ListeningEventDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(event: ListeningEventEntity): Long

    @Query("UPDATE listening_events SET listenedMs = :listenedMs WHERE id = :eventId")
    suspend fun updateListenedMs(eventId: Long, listenedMs: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(events: List<ListeningEventEntity>)

    @Query("SELECT * FROM listening_events ORDER BY playedAtMillis DESC")
    suspend fun getAllOnce(): List<ListeningEventEntity>

    @Query("SELECT * FROM listening_events ORDER BY playedAtMillis DESC")
    fun observeAll(): Flow<List<ListeningEventEntity>>

    @Query("SELECT COUNT(*) FROM listening_events")
    suspend fun countAll(): Int

    @Query("DELETE FROM listening_events")
    suspend fun clearAll()
}

@Database(
    entities = [
        DownloadRecordEntity::class,
        DownloadedMediaEntity::class,
        LocalMediaMetadataEntity::class,
        UserPlaylistEntity::class,
        PlaylistEntryEntity::class,
        MappedFolderEntity::class,
        LyricsCacheEntity::class,
        ListeningEventEntity::class
    ],
    version = 5,
    exportSchema = true
)
abstract class VaultDatabase : RoomDatabase() {
    abstract fun downloadRecordDao(): DownloadRecordDao
    abstract fun downloadedMediaDao(): DownloadedMediaDao
    abstract fun localMediaMetadataDao(): LocalMediaMetadataDao
    abstract fun userPlaylistDao(): UserPlaylistDao
    abstract fun mappedFolderDao(): MappedFolderDao
    abstract fun lyricsCacheDao(): LyricsCacheDao
    abstract fun listeningEventDao(): ListeningEventDao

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

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `local_media_metadata` (
                        `filePath` TEXT NOT NULL,
                        `fileSizeBytes` INTEGER NOT NULL,
                        `lastModifiedMillis` INTEGER NOT NULL,
                        `durationMs` INTEGER NOT NULL,
                        `artist` TEXT,
                        `album` TEXT,
                        `cleanTitle` TEXT,
                        `variantTag` TEXT,
                        `customCoverPath` TEXT,
                        `mimeType` TEXT,
                        `sourceType` TEXT NOT NULL,
                        `isHidden` INTEGER NOT NULL,
                        `indexedAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`filePath`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `user_playlists` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `isFavorites` INTEGER NOT NULL,
                        `sortMode` TEXT NOT NULL,
                        `coverPath` TEXT,
                        `createdAtMillis` INTEGER NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `playlist_entries` (
                        `playlistId` INTEGER NOT NULL,
                        `filePath` TEXT NOT NULL,
                        `position` INTEGER NOT NULL,
                        `addedAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`playlistId`, `filePath`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_playlist_entries_playlistId` ON `playlist_entries` (`playlistId`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `mapped_folders` (
                        `dirPath` TEXT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `includeAudio` INTEGER NOT NULL,
                        `includeVideo` INTEGER NOT NULL,
                        `addedAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`dirPath`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `lyrics_cache` (
                        `cacheKey` TEXT NOT NULL,
                        `filePath` TEXT,
                        `plainLyrics` TEXT NOT NULL,
                        `syncedLrc` TEXT NOT NULL,
                        `source` TEXT NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`cacheKey`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_4_5: Migration = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `user_playlists` ADD COLUMN `sourceUrl` TEXT")
                db.execSQL("ALTER TABLE `user_playlists` ADD COLUMN `lastSyncedAtMillis` INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `listening_events` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `trackKey` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `artist` TEXT NOT NULL,
                        `album` TEXT,
                        `durationMs` INTEGER NOT NULL,
                        `listenedMs` INTEGER NOT NULL,
                        `isVideo` INTEGER NOT NULL,
                        `playedAtMillis` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_listening_events_playedAtMillis` ON `listening_events` (`playedAtMillis`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_listening_events_trackKey` ON `listening_events` (`trackKey`)")
            }
        }

        fun build(context: Context): VaultDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                VaultDatabase::class.java,
                "media_vault.db"
            )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                .build()
    }
}
