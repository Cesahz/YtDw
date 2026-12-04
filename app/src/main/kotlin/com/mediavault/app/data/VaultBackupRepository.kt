package com.mediavault.app.data

import android.content.Context
import android.net.Uri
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
                val raw = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                    it.readText()
                } ?: throw IllegalStateException("No se pudo leer el archivo de respaldo")

                val payload = VaultBackupCodec.decode(raw)
                    ?: throw IllegalArgumentException("El archivo seleccionado no es un respaldo .ytdw-backup válido")

                restorePayload(payload)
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
        for (folder in p.pinnedFolders) {
            if (folder !in currentPinned) configRepo.togglePinnedFolder(folder)
        }

        // 2. Carpetas vinculadas (solo si existen o para mantener registro)
        var mappedRestored = 0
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
        var metaRestored = 0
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
        var lyricsRestored = 0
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
        var playlistsRestored = 0
        val existingPlaylists = playlistDao.getPlaylistsOnce()
        for (pl in payload.playlists) {
            val targetId = if (pl.isFavorites) {
                existingPlaylists.firstOrNull { it.isFavorites }?.id ?: playlistDao.insertPlaylist(
                    UserPlaylistEntity(
                        name = "Favoritas",
                        isFavorites = true,
                        sortMode = pl.sortMode,
                        createdAtMillis = now,
                        updatedAtMillis = now
                    )
                )
            } else {
                existingPlaylists.firstOrNull { !it.isFavorites && it.name.equals(pl.name, ignoreCase = true) }?.id
                    ?: playlistDao.insertPlaylist(
                        UserPlaylistEntity(
                            name = pl.name,
                            isFavorites = false,
                            sortMode = pl.sortMode,
                            sourceUrl = pl.sourceUrl,
                            lastSyncedAtMillis = pl.lastSyncedAtMillis,
                            createdAtMillis = now,
                            updatedAtMillis = now
                        )
                    )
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
        var eventsRestored = 0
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

        return BackupRestoreSummary(
            playlistsRestored = playlistsRestored,
            metadataRestored = metaRestored,
            lyricsRestored = lyricsRestored,
            mappedFoldersRestored = mappedRestored,
            listeningEventsRestored = eventsRestored
        )
    }
}
