package com.mediavault.core.library

import java.text.Normalizer
import java.util.Locale

/**
 * Guardián puro de integridad entre archivos físicos y metadatos/portadas cacheados.
 * Normaliza acentos Unicode, filtra ruido genérico de YouTube (`official`, `video`, `audio`, etc.)
 * y evita asociar títulos o portadas de una canción a otro archivo físico.
 */
object MetadataIntegrityGuard {

    private val diacriticsRegex = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val nonWordRegex = Regex("[^\\p{L}\\p{N}]+")

    private val noiseStopWords = setOf(
        "the", "and", "for", "with", "from", "feat", "featuring", "prod",
        "official", "video", "audio", "music", "lyric", "lyrics", "letra",
        "oficial", "videoclip", "clip", "visualizer", "hd", "hq", "4k",
        "1080p", "720p", "remaster", "remastered", "version", "edit",
        "remix", "mix", "live", "vivo", "cover", "topic", "full", "song",
        "cancion", "track", "pista", "original", "album", "single", "radio",
        "explicit", "clean", "sub", "espanol", "english", "subtitulado",
        "traducido", "slowed", "reverb", "sped", "nightcore", "acoustic",
        "acustico", "instrumental", "karaoke", "deluxe", "bonus", "extended",
        "del", "las", "los", "una", "uno", "con", "por", "para", "que"
    )

    /**
     * Extrae tokens significativos (sin tildes, sin palabras de relleno de YouTube/música).
     * Permite tokens Unicode de >= 2 caracteres para soportar títulos cortos y escritura CJK/cirílica.
     */
    fun extractMeaningfulTokens(raw: String?): Set<String> {
        if (raw.isNullOrBlank()) return emptySet()
        val normalized = Normalizer.normalize(raw, Normalizer.Form.NFD)
            .replace(diacriticsRegex, "")
            .lowercase(Locale.ROOT)
        val rawTokens = normalized.split(nonWordRegex).filter { it.isNotBlank() }
        val filtered = rawTokens.filter { token ->
            val hasNonAsciiLetter = token.any { it.code > 127 && Character.isLetter(it) }
            val minLen = if (hasNonAsciiLetter) 2 else 3
            token.length >= minLen && token !in noiseStopWords
        }
        if (filtered.isNotEmpty()) return filtered.toSet()
        // Respaldo solo para títulos muy cortos (p. ej. "UP", "GO", "99") cuando no quedó ningún token >= 3
        return rawTokens.filter { it.length >= 2 && it !in noiseStopWords }.toSet()
    }

    /**
     * Cuenta cuántos tokens significativos coinciden entre [expectedText] y [candidateFileName].
     */
    fun tokenOverlapCount(expectedText: String?, candidateFileName: String?): Int {
        val left = extractMeaningfulTokens(expectedText)
        val right = extractMeaningfulTokens(candidateFileName)
        if (left.isEmpty() || right.isEmpty()) return 0
        return left.intersect(right).size
    }

    /**
     * Verifica si un título indexado (de descarga o importación) es compatible con un nombre de archivo físico.
     * Nunca retorna `true` si uno de los lados está vacío o solo contiene palabras genéricas.
     */
    fun areTitlesCompatible(indexedTitle: String?, fileBaseName: String?): Boolean {
        val left = extractMeaningfulTokens(indexedTitle)
        val right = extractMeaningfulTokens(fileBaseName)
        if (left.isEmpty() || right.isEmpty()) return false
        return left.intersect(right).isNotEmpty()
    }

    /**
     * Evalúa si una entrada de `local_media_metadata` fue claramente cruzada con otra canción distinta.
     * Reglas conservadoras anti-falsos-positivos:
     * - Jamás marca archivos sin nombre identificable (`AUD-2026...`, `track01`, etc.).
     * - Jamás marca entradas con portada elegida manualmente por el usuario (`custom_...`).
     * - Solo marca cuando el nombre real en disco (y tags embebidos si existen) tienen 0 tokens en común
     *   con el título/artista almacenados en Room, y además existe señal de atribución automática
     *   (portada `sp_`/`hd_`, índice de descarga cruzado, o tags embebidos que contradicen lo guardado).
     */
    fun isMetadataClearlyCrossed(
        rawFileBaseName: String,
        embeddedTitle: String?,
        embeddedArtist: String?,
        storedCleanTitle: String?,
        storedArtist: String?,
        storedCoverPath: String?,
        hasCrossedDownloadIndex: Boolean
    ): Boolean {
        if (MetadataCleaner.isRawOrUnidentifiedName(rawFileBaseName)) return false
        val coverName = storedCoverPath
            ?.replace('\\', '/')
            ?.substringAfterLast('/')
            .orEmpty()
        if (coverName.startsWith("custom_", ignoreCase = true)) return false

        val storedTokens = extractMeaningfulTokens(listOfNotNull(storedCleanTitle, storedArtist).joinToString(" "))
        if (storedTokens.isEmpty()) return false

        val realFileTokens = extractMeaningfulTokens(
            listOfNotNull(rawFileBaseName, embeddedTitle, embeddedArtist).joinToString(" ")
        )
        if (realFileTokens.isEmpty()) return false

        if (storedTokens.intersect(realFileTokens).isNotEmpty()) return false

        val hasAutoAssignedCover = coverName.startsWith("sp_", ignoreCase = true) ||
            coverName.startsWith("hd_", ignoreCase = true)
        val embeddedTokens = extractMeaningfulTokens(listOfNotNull(embeddedTitle, embeddedArtist).joinToString(" "))
        val embeddedContradictsStored = embeddedTokens.isNotEmpty() &&
            storedTokens.intersect(embeddedTokens).isEmpty()

        return hasAutoAssignedCover || hasCrossedDownloadIndex || embeddedContradictsStored
    }

    /**
     * Valida que un resultado de portada de iTunes realmente corresponda a la canción solicitada
     * antes de asignar su carátula HD.
     */
    fun isItunesResultMatch(
        queryTitle: String,
        queryArtist: String?,
        resultTrackName: String?,
        resultArtistName: String?
    ): Boolean {
        val qTitleTokens = extractMeaningfulTokens(queryTitle)
        val rTitleTokens = extractMeaningfulTokens(resultTrackName)
        if (qTitleTokens.isEmpty() || rTitleTokens.isEmpty()) return false
        val titleOverlap = qTitleTokens.intersect(rTitleTokens).size
        if (titleOverlap == 0) return false
        // Si el título buscado tiene >= 3 tokens significativos, exigir al menos ~50 % o 2 tokens coincidentes
        if (qTitleTokens.size >= 3 && titleOverlap < 2) return false

        val qArtistTokens = extractMeaningfulTokens(queryArtist)
        if (qArtistTokens.isNotEmpty()) {
            val rArtistTokens = extractMeaningfulTokens(resultArtistName)
            val rCombined = rArtistTokens + rTitleTokens
            if (qArtistTokens.intersect(rCombined).isEmpty()) return false
        }
        return true
    }
}
