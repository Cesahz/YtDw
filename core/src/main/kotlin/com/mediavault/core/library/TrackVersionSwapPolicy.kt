package com.mediavault.core.library

import com.mediavault.core.importer.ImportedSourceTrack
import com.mediavault.core.importer.PlaylistImportMatcher
import com.mediavault.core.importer.VersionIteratorMode
import com.mediavault.core.storage.VaultPathPolicy
import com.mediavault.core.url.UrlExtractor

/**
 * Reglas puras y deterministas para buscar, elegir y reemplazar la versión de audio
 * de una pista local preservando playlists virtuales, metadatos y extensiones reales.
 */
object TrackVersionSwapPolicy {

    /**
     * Construye el descriptor de búsqueda base a partir de los metadatos actuales de una pista local.
     */
    fun buildSourceTrack(
        displayTitle: String,
        rawFileName: String,
        artist: String?,
        durationMs: Long,
        variantTag: String?
    ): ImportedSourceTrack {
        val fallbackParsed = MetadataCleaner.clean(rawFileName = rawFileName, embeddedArtist = artist)
        val cleanTitle = displayTitle.trim().ifBlank { fallbackParsed.cleanTitle }
        val cleanArtist = artist?.trim()?.takeIf { it.isNotBlank() } ?: fallbackParsed.artist.orEmpty()
        return ImportedSourceTrack(
            index = 0,
            sourceId = "local_${MetadataCleaner.normalizeComparisonKey(cleanTitle)}",
            rawTitle = rawFileName,
            cleanTitle = cleanTitle,
            artists = cleanArtist,
            primaryArtist = cleanArtist,
            durationMs = durationMs.coerceAtLeast(0L),
            variantTag = variantTag?.trim()?.takeIf { it.isNotBlank() } ?: fallbackParsed.variantTag
        )
    }

    /**
     * Calcula la consulta por defecto mostrada al usuario en la caja de búsqueda.
     */
    fun defaultEditableQuery(source: ImportedSourceTrack): String {
        return listOf(source.primaryArtist, source.cleanTitle)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString(" ")
    }

    /**
     * Construye la consulta real de búsqueda para YouTube respetando tanto texto manual,
     * enlaces directos de YouTube como los modos rápidos de variante (`VersionIteratorMode`).
     */
    fun buildSearchQuery(
        source: ImportedSourceTrack,
        customQuery: String,
        mode: VersionIteratorMode,
        applyModeSuffix: Boolean
    ): String {
        val trimmed = customQuery.trim()
        if (trimmed.isNotEmpty() && UrlExtractor.extractYouTubeVideoId(trimmed) != null) {
            return trimmed
        }
        if (!applyModeSuffix && trimmed.isNotEmpty()) {
            return trimmed
        }
        val base = trimmed.ifBlank { defaultEditableQuery(source) }
        if (base.isBlank()) return mode.querySuffix
        val suffix = mode.querySuffix.trim()
        if (suffix.isEmpty()) return base
        val lowerBase = base.lowercase()
        val suffixTokens = suffix.lowercase().split(Regex("\\s+")).filter { it.length >= 3 }
        val alreadyContainsSuffix = suffixTokens.isNotEmpty() && suffixTokens.all { lowerBase.contains(it) }
        return if (alreadyContainsSuffix) {
            base
        } else if (trimmed.isBlank()) {
            PlaylistImportMatcher.buildSearchQuery(source, mode)
        } else {
            "$base $suffix".trim()
        }
    }

    /**
     * Determina la etiqueta de variante resultante tras el reemplazo según el modo elegido
     * y el título del candidato seleccionado.
     */
    fun resolveVariantTag(
        mode: VersionIteratorMode,
        candidateTitle: String,
        originalVariantTag: String?,
        keepOriginalMetadata: Boolean
    ): String? {
        val parsedCandidate = MetadataCleaner.clean(rawFileName = candidateTitle)
        return when (mode) {
            VersionIteratorMode.OFFICIAL -> parsedCandidate.variantTag
            VersionIteratorMode.COVER -> "Cover"
            VersionIteratorMode.SLOWED -> "Slowed"
            VersionIteratorMode.ACOUSTIC -> "Acoustic"
            VersionIteratorMode.LIVE -> "Live"
            VersionIteratorMode.REMIX -> "Remix"
            VersionIteratorMode.OTHER_ARTIST -> parsedCandidate.variantTag
                ?: if (keepOriginalMetadata) originalVariantTag else null
        }
    }

    /**
     * Planifica el nombre de archivo final en la carpeta destino preservando siempre
     * la extensión real del archivo recién descargado y evitando colisiones con otros archivos.
     */
    fun planReplacementFileName(
        oldFileName: String,
        stagedFileName: String,
        keepOriginalMetadata: Boolean,
        preferredTitle: String?,
        existingSiblingNames: Set<String>
    ): String {
        val newExt = stagedFileName.substringAfterLast('.', "").lowercase().ifBlank { "m4a" }
        val rawBase = if (keepOriginalMetadata) {
            oldFileName.substringBeforeLast('.').trim()
                .ifBlank { preferredTitle.orEmpty().trim() }
        } else {
            preferredTitle.orEmpty().trim()
                .ifBlank { stagedFileName.substringBeforeLast('.').trim() }
        }
        val safeBase = VaultPathPolicy.sanitizeFolderName(rawBase)
            ?.take(120)
            ?.ifBlank { null }
            ?: "track"
        val desiredName = "$safeBase.$newExt"
        // El archivo original será sustituido atómicamente, por lo que su nombre previo queda libre
        val otherSiblingsLower = existingSiblingNames
            .filterNot { it.equals(oldFileName, ignoreCase = true) }
            .map { it.lowercase() }
            .toSet()
        return FolderDuplicatePolicy.nextUniqueFilename(otherSiblingsLower, desiredName)
    }

    fun isCurrentVersion(currentVideoId: String?, candidateVideoId: String): Boolean {
        val current = currentVideoId?.trim().orEmpty()
        val candidate = candidateVideoId.trim()
        return current.isNotEmpty() && candidate.isNotEmpty() && current.equals(candidate, ignoreCase = true)
    }
}
