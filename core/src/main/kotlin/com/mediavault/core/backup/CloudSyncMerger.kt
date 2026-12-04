package com.mediavault.core.backup

/**
 * Motor puro de fusión bidireccional (no destructiva) entre el estado local del teléfono y el
 * respaldo privado almacenado en Google Drive `appDataFolder`.
 *
 * Garantías:
 * - Jamás borra playlists, pistas ni estadísticas de escucha al sincronizar entre dos dispositivos.
 * - Los eventos de escucha de por vida se deduplican por huella `(trackKey, playedAtMillis)`.
 * - Las playlists virtuales combinan sus pistas preservando orden y `sourceUrl` más reciente.
 */
object CloudSyncMerger {

    fun merge(
        local: VaultBackupPayload,
        remote: VaultBackupPayload,
        mergedAtMillis: Long = maxOf(local.exportedAtMillis, remote.exportedAtMillis)
    ): VaultBackupPayload {
        // 1. Playlists virtuales (unión por tipo favoritas o nombre normalizado)
        val playlistMap = LinkedHashMap<String, BackupPlaylist>()
        for (pl in local.playlists) {
            val key = if (pl.isFavorites) "__FAVORITES__" else pl.name.trim().lowercase()
            playlistMap[key] = pl
        }
        for (rPl in remote.playlists) {
            val key = if (rPl.isFavorites) "__FAVORITES__" else rPl.name.trim().lowercase()
            val existing = playlistMap[key]
            if (existing == null) {
                playlistMap[key] = rPl
            } else {
                val mergedPaths = (existing.trackPaths + rPl.trackPaths).distinct()
                val newerRemote = rPl.lastSyncedAtMillis > existing.lastSyncedAtMillis
                playlistMap[key] = existing.copy(
                    trackPaths = mergedPaths,
                    sourceUrl = if (newerRemote) (rPl.sourceUrl ?: existing.sourceUrl) else (existing.sourceUrl ?: rPl.sourceUrl),
                    lastSyncedAtMillis = maxOf(existing.lastSyncedAtMillis, rPl.lastSyncedAtMillis)
                )
            }
        }

        // 2. Metadatos limpios por filePath (completa campos nulos sin sobrescribir ediciones locales)
        val metaMap = LinkedHashMap<String, BackupTrackMetadata>()
        for (m in remote.trackMetadata) metaMap[m.filePath] = m
        for (m in local.trackMetadata) {
            val prev = metaMap[m.filePath]
            metaMap[m.filePath] = if (prev == null) m else BackupTrackMetadata(
                filePath = m.filePath,
                cleanTitle = m.cleanTitle ?: prev.cleanTitle,
                artist = m.artist ?: prev.artist,
                album = m.album ?: prev.album,
                variantTag = m.variantTag ?: prev.variantTag
            )
        }

        // 3. Letras cacheadas offline por cacheKey (prefiere la que tenga .lrc sincronizado)
        val lyricsMap = LinkedHashMap<String, BackupLyricEntry>()
        for (l in remote.lyrics) lyricsMap[l.cacheKey] = l
        for (l in local.lyrics) {
            val prev = lyricsMap[l.cacheKey]
            lyricsMap[l.cacheKey] = when {
                prev == null -> l
                l.syncedLrc.isNotBlank() -> l
                prev.syncedLrc.isNotBlank() -> prev
                l.plainLyrics.length >= prev.plainLyrics.length -> l
                else -> prev
            }
        }

        // 4. Carpetas mapeadas externas por dirPath
        val mappedMap = LinkedHashMap<String, BackupMappedFolder>()
        for (mf in remote.mappedFolders) mappedMap[mf.dirPath] = mf
        for (mf in local.mappedFolders) mappedMap[mf.dirPath] = mf

        // 5. Estadísticas de escucha de por vida (unión aditiva sin duplicados por trackKey + timestamp)
        val eventMap = LinkedHashMap<String, BackupListeningEvent>()
        for (ev in remote.listeningEvents) {
            eventMap["${ev.trackKey}|${ev.playedAtMillis}"] = ev
        }
        for (ev in local.listeningEvents) {
            eventMap["${ev.trackKey}|${ev.playedAtMillis}"] = ev
        }
        val mergedEvents = eventMap.values.sortedByDescending { it.playedAtMillis }

        // 6. Preferencias: conserva las del dispositivo modificado más recientemente, uniendo carpetas fijadas
        val newerPrefs = if (remote.exportedAtMillis > local.exportedAtMillis) {
            remote.preferences
        } else {
            local.preferences
        }
        val mergedPinned = (local.preferences.pinnedFolders + remote.preferences.pinnedFolders).distinct()

        return VaultBackupPayload(
            schemaVersion = VaultBackupPayload.CURRENT_SCHEMA_VERSION,
            exportedAtMillis = mergedAtMillis,
            appVersion = local.appVersion,
            playlists = playlistMap.values.toList(),
            trackMetadata = metaMap.values.toList(),
            lyrics = lyricsMap.values.toList(),
            mappedFolders = mappedMap.values.toList(),
            listeningEvents = mergedEvents,
            preferences = newerPrefs.copy(pinnedFolders = mergedPinned)
        )
    }
}
