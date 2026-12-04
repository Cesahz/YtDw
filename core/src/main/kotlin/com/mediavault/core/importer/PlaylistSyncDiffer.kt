package com.mediavault.core.importer

/**
 * Instantánea ligera de una pista local dentro de una playlist virtual para comparar cambios
 * durante una sincronización no destructiva.
 */
data class LocalPlaylistTrackSnapshot(
    val filePath: String,
    val displayTitle: String,
    val cleanTitle: String,
    val artist: String?,
    val variantTag: String?,
    val durationMs: Long
)

/**
 * Resultado del diff no destructivo entre una playlist virtual local y una fuente remota/CSV:
 * - [newTracks]: canciones agregadas en origen que todavía no están en la playlist local.
 * - [matchedLocalPaths]: rutas locales que coinciden con pistas todavía presentes en origen.
 * - [missingOnRemote]: canciones locales que desaparecieron en origen; JAMÁS se eliminan
 *   automáticamente, solo se informan al usuario para que decida si conservarlas.
 */
data class PlaylistSyncDiff(
    val newTracks: List<ImportedSourceTrack>,
    val matchedLocalPaths: List<String>,
    val missingOnRemote: List<LocalPlaylistTrackSnapshot>
)

object PlaylistSyncDiffer {

    fun computeDiff(
        localTracks: List<LocalPlaylistTrackSnapshot>,
        remoteTracks: List<ImportedSourceTrack>
    ): PlaylistSyncDiff {
        val localIndex = localTracks.map {
            VaultMatchIndexItem(
                filePath = it.filePath,
                displayTitle = it.displayTitle,
                cleanTitle = it.cleanTitle,
                artist = it.artist,
                variantTag = it.variantTag,
                durationMs = it.durationMs
            )
        }

        val matchedPaths = LinkedHashSet<String>()
        val newTracks = ArrayList<ImportedSourceTrack>()

        for (remote in remoteTracks) {
            val hit = PlaylistImportMatcher.matchInOfflineVault(remote, localIndex)
            if (hit != null) {
                matchedPaths += hit.filePath
            } else {
                newTracks += remote
            }
        }

        val missingOnRemote = localTracks.filter { it.filePath !in matchedPaths }
        return PlaylistSyncDiff(
            newTracks = newTracks,
            matchedLocalPaths = matchedPaths.toList(),
            missingOnRemote = missingOnRemote
        )
    }
}
