package com.mediavault.app.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.mediavault.core.backup.BackupListeningEvent
import com.mediavault.core.backup.BackupLyricEntry
import com.mediavault.core.backup.BackupMappedFolder
import com.mediavault.core.backup.BackupPlaylist
import com.mediavault.core.backup.BackupPreferences
import com.mediavault.core.backup.BackupTrackMetadata
import com.mediavault.core.backup.VaultBackupCodec
import com.mediavault.core.backup.VaultBackupPayload
import com.mediavault.core.model.AudioBitrate
import com.mediavault.core.model.AudioFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

data class BackupExportSummary(
    val playlistCount: Int,
    val metadataCount: Int,
    val lyricsCount: Int,
    val mappedFolderCount: Int,
    val listeningEventsCount: Int = 0
)

data class BackupRestoreSummary(
    val playlistsRestored: Int,
    val metadataRestored: Int,
    val lyricsRestored: Int,
    val mappedFoldersRestored: Int,
    val listeningEventsRestored: Int = 0
)

/**
 * Exporta e importa respaldos portables `.ytdw-backup` (JSON versionado) para migrar de dispositivo
 * conservando playlists virtuales, orden manual, favoritas, metadatos, letras, carpetas y ajustes.
 */
class VaultBackupRepository(
    private val context: Context,
    private val database: VaultDatabase,
    private val configRepo: ConfigRepository
) {

    suspend fun exportToUri(uri: Uri, appVersion: String): Result<BackupExportSummary> =
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = buildCurrentPayload(appVersion)
                val encoded = VaultBackupCodec.encode(payload)
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(encoded.toByteArray(Charsets.UTF_8))
                    out.flush()
                } ?: throw IllegalStateException("No se pudo abrir el archivo destino para escribir el respaldo")

                BackupExportSummary(
                    playlistCount = payload.playlists.size,
                    metadataCount = payload.trackMetadata.size,
                    lyricsCount = payload.lyrics.size,
                    mappedFolderCount = payload.mappedFolders.size,
                    listeningEventsCount = payload.listeningEvents.size
                )
            }
        }

    suspend fun importFromUri(uri: Uri): Result<BackupRestoreSummary> =
        withContext(Dispatchers.IO) {
            runCatching {
                val raw = readTextBounded(uri)

                val payload = VaultBackupCodec.decode(raw)
                    ?: throw IllegalArgumentException("El archivo seleccionado no es un respaldo .ytdw-backup válido")

                restorePayload(payload)
            }
        }

    private fun readTextBounded(uri: Uri, maxBytes: Long = MAX_BACKUP_BYTES): String {
        val stream = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("No se pudo leer el archivo de respaldo")
        return stream.use { input ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            var total = 0L
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                total += read
                if (total > maxBytes) {
                    throw IllegalArgumentException("El archivo de respaldo supera el límite permitido (20 MB)")
                }
                out.write(buffer, 0, read)
            }
            out.toByteArray().toString(Charsets.UTF_8)
        }
    }

    suspend fun buildCurrentPayload(appVersion: String): VaultBackupPayload {
        val playlistDao = database.userPlaylistDao()
        val playlists = playlistDao.getPlaylistsOnce().map { pl ->
            val entries = playlistDao.getEntriesForPlaylistOnce(pl.id).sortedBy { it.position }
            BackupPlaylist(
                name = pl.name,
                isFavorites = pl.isFavorites,
                sortMode = pl.sortMode,
                trackPaths = entries.map { it.filePath },
                sourceUrl = pl.sourceUrl,
                lastSyncedAtMillis = pl.lastSyncedAtMillis
            )
        }

        val trackMeta = database.localMediaMetadataDao().getAllOnce().map { m ->
            BackupTrackMetadata(
                filePath = m.filePath,
                cleanTitle = m.cleanTitle,
                artist = m.artist,
                album = m.album,
                variantTag = m.variantTag
            )
        }

        val lyrics = database.lyricsCacheDao().getAllOnce().map { l ->
            BackupLyricEntry(
                cacheKey = l.cacheKey,
                filePath = l.filePath,
                plainLyrics = l.plainLyrics,
                syncedLrc = l.syncedLrc,
                source = l.source
            )
        }

        val mapped = database.mappedFolderDao().getAllOnce().map { mf ->
            BackupMappedFolder(
                dirPath = mf.dirPath,
                displayName = mf.displayName,
                includeAudio = mf.includeAudio,
                includeVideo = mf.includeVideo
            )
        }

        val listeningEvents = database.listeningEventDao().getAllOnce().map { ev ->
            BackupListeningEvent(
                trackKey = ev.trackKey,
                title = ev.title,
                artist = ev.artist,
                album = ev.album,
                durationMs = ev.durationMs,
                listenedMs = ev.listenedMs,
                isVideo = ev.isVideo,
                playedAtMillis = ev.playedAtMillis
            )
        }

        val cfg = configRepo.configFlow.first()
        val theme = configRepo.themeModeFlow.first()
        val accent = configRepo.accentColorArgbFlow.first()
        val bg = configRepo.backgroundStyleFlow.first()
        val origCover = configRepo.useOriginalCoverAspectFlow.first()
        val minDur = configRepo.minMappedAudioDurationSecFlow.first()
        val excludeNoisy = configRepo.excludeNoisyFoldersFlow.first()
        val pinned = configRepo.pinnedFoldersFlow.first().toList()

        return VaultBackupPayload(
            schemaVersion = VaultBackupPayload.CURRENT_SCHEMA_VERSION,
            exportedAtMillis = System.currentTimeMillis(),
            appVersion = appVersion,
            playlists = playlists,
            trackMetadata = trackMeta,
            lyrics = lyrics,
            mappedFolders = mapped,
            listeningEvents = listeningEvents,
            preferences = BackupPreferences(
                themeMode = theme.name,
                accentColorArgb = accent,
                backgroundStyle = bg.name,
                useOriginalCoverAspect = origCover,
                minMappedAudioDurationSec = minDur,
                excludeNoisyFolders = excludeNoisy,
                audioFormat = cfg.audioFormat.name,
                audioBitrateKbps = cfg.audioBitrate.kbps,
                pinnedFolders = pinned
            )
        )
    }

    suspend fun restorePayload(payload: VaultBackupPayload): BackupRestoreSummary {
        val now = System.currentTimeMillis()
        val playlistDao = database.userPlaylistDao()
        val metaDao = database.localMediaMetadataDao()
        val lyricsDao = database.lyricsCacheDao()
        val mappedDao = database.mappedFolderDao()

        // 1. Preferencias de apariencia, audio y escudo anti-basura
        val p = payload.preferences
        runCatching { ThemeMode.valueOf(p.themeMode) }.getOrNull()?.let { configRepo.saveThemeMode(it) }
        configRepo.saveAccentColorArgb(p.accentColorArgb)
        runCatching { BackgroundStyle.valueOf(p.backgroundStyle) }.getOrNull()?.let { configRepo.saveBackgroundStyle(it) }
        configRepo.saveUseOriginalCoverAspect(p.useOriginalCoverAspect)
        configRepo.saveMinMappedAudioDurationSec(p.minMappedAudioDurationSec)
        configRepo.saveExcludeNoisyFolders(p.excludeNoisyFolders)
        val currentCfg = configRepo.configFlow.first()
        val restoredFormat = runCatching { AudioFormat.valueOf(p.audioFormat) }.getOrDefault(currentCfg.audioFormat)
        val restoredBitrate = AudioBitrate.entries.firstOrNull { it.kbps == p.audioBitrateKbps } ?: currentCfg.audioBitrate
        configRepo.save(currentCfg.copy(audioFormat = restoredFormat, audioBitrate = restoredBitrate))
        val currentPinned = configRepo.pinnedFoldersFlow.first()
        for (folder in p.pinnedFolders.distinct()) {
            if (folder.isNotBlank() && folder !in currentPinned) configRepo.togglePinnedFolder(folder)
        }

        var mappedRestored = 0
        var metaRestored = 0
        var lyricsRestored = 0
        var playlistsRestored = 0
        var eventsRestored = 0

        database.withTransaction {
            // 2. Carpetas vinculadas (solo si existen o para mantener registro)
            for (mf in payload.mappedFolders) {
                if (mf.dirPath.isNotBlank()) {
                    mappedDao.upsert(
                        MappedFolderEntity(
                            dirPath = mf.dirPath,
                            displayName = mf.displayName,
                            includeAudio = mf.includeAudio,
                            includeVideo = mf.includeVideo,
                            addedAtMillis = now
                        )
                    )
                    mappedRestored++
                }
            }

            // 3. Metadatos limpios y variantes
            for (m in payload.trackMetadata) {
                val existing = metaDao.getByPath(m.filePath)
                val file = File(m.filePath)
                metaDao.upsert(
                    LocalMediaMetadataEntity(
                        filePath = m.filePath,
                        fileSizeBytes = existing?.fileSizeBytes ?: if (file.isFile) file.length() else 0L,
                        lastModifiedMillis = existing?.lastModifiedMillis ?: if (file.isFile) file.lastModified() else 0L,
                        durationMs = existing?.durationMs ?: 0L,
                        artist = m.artist ?: existing?.artist,
                        album = m.album ?: existing?.album,
                        cleanTitle = m.cleanTitle ?: existing?.cleanTitle,
                        variantTag = m.variantTag ?: existing?.variantTag,
                        customCoverPath = existing?.customCoverPath,
                        mimeType = existing?.mimeType,
                        sourceType = existing?.sourceType ?: LocalMediaMetadataEntity.SOURCE_VAULT,
                        isHidden = existing?.isHidden ?: false,
                        indexedAtMillis = existing?.indexedAtMillis?.takeIf { it > 0L } ?: now
                    )
                )
                metaRestored++
            }

            // 4. Letras cacheadas offline
            for (l in payload.lyrics) {
                lyricsDao.upsert(
                    LyricsCacheEntity(
                        cacheKey = l.cacheKey,
                        filePath = l.filePath,
                        plainLyrics = l.plainLyrics,
                        syncedLrc = l.syncedLrc,
                        source = l.source,
                        updatedAtMillis = now
                    )
                )
                lyricsRestored++
            }

            // 5. Playlists virtuales y orden manual persistente
            val knownPlaylists = playlistDao.getPlaylistsOnce().toMutableList()
            for (pl in payload.playlists) {
                val targetId = if (pl.isFavorites) {
                    knownPlaylists.firstOrNull { it.isFavorites }?.id ?: run {
                        val newEntity = UserPlaylistEntity(
                            name = "Favoritas",
                            isFavorites = true,
                            sortMode = pl.sortMode,
                            createdAtMillis = now,
                            updatedAtMillis = now
                        )
                        val newId = playlistDao.insertPlaylist(newEntity)
                        knownPlaylists.add(newEntity.copy(id = newId))
                        newId
                    }
                } else {
                    knownPlaylists.firstOrNull { !it.isFavorites && it.name.equals(pl.name, ignoreCase = true) }?.id
                        ?: run {
                            val newEntity = UserPlaylistEntity(
                                name = pl.name,
                                isFavorites = false,
                                sortMode = pl.sortMode,
                                sourceUrl = pl.sourceUrl,
                                lastSyncedAtMillis = pl.lastSyncedAtMillis,
                                createdAtMillis = now,
                                updatedAtMillis = now
                            )
                            val newId = playlistDao.insertPlaylist(newEntity)
                            knownPlaylists.add(newEntity.copy(id = newId))
                            newId
                        }
                }
                if (!pl.isFavorites && !pl.sourceUrl.isNullOrBlank()) {
                    playlistDao.updateSyncSource(targetId, pl.sourceUrl, pl.lastSyncedAtMillis.takeIf { it > 0L } ?: now)
                }
                if (pl.trackPaths.isNotEmpty()) {
                    val existingEntries = playlistDao.getEntriesForPlaylistOnce(targetId).map { it.filePath }
                    val mergedOrdered = (existingEntries + pl.trackPaths).distinct()
                    playlistDao.replaceOrder(targetId, mergedOrdered, now)
                }
                playlistsRestored++
            }

            // 6. Historial de escuchas de por vida (unión aditiva sin duplicar eventos existentes)
            if (payload.listeningEvents.isNotEmpty()) {
                val eventDao = database.listeningEventDao()
                val existingFingerprints = eventDao.getAllOnce()
                    .map { "${it.trackKey}|${it.playedAtMillis}" }
                    .toHashSet()
                val toInsert = payload.listeningEvents
                    .filter { "${it.trackKey}|${it.playedAtMillis}" !in existingFingerprints }
                    .map { ev ->
                        ListeningEventEntity(
                            trackKey = ev.trackKey,
                            title = ev.title,
                            artist = ev.artist,
                            album = ev.album,
                            durationMs = ev.durationMs,
                            listenedMs = ev.listenedMs,
                            isVideo = ev.isVideo,
                            playedAtMillis = ev.playedAtMillis
                        )
                    }
                if (toInsert.isNotEmpty()) {
                    eventDao.insertAll(toInsert)
                    eventsRestored = toInsert.size
                }
            }
        }

        return BackupRestoreSummary(
            playlistsRestored = playlistsRestored,
            metadataRestored = metaRestored,
            lyricsRestored = lyricsRestored,
            mappedFoldersRestored = mappedRestored,
            listeningEventsRestored = eventsRestored
        )
    }

    companion object {
        private const val MAX_BACKUP_BYTES = 20L * 1024L * 1024L
    }
}
