package com.mediavault.core.importer

import com.mediavault.core.library.MetadataCleaner
import com.mediavault.core.search.SearchResult
import java.net.URI
import kotlin.math.abs

enum class SpotifyEntityKind(val pathSegment: String) {
    PLAYLIST("playlist"),
    ALBUM("album"),
    TRACK("track")
}

data class SpotifyUrlInfo(
    val kind: SpotifyEntityKind,
    val id: String
) {
    val embedUrl: String get() = "https://open.spotify.com/embed/${kind.pathSegment}/$id"
    val canonicalUrl: String get() = "https://open.spotify.com/${kind.pathSegment}/$id"
}

data class ImportedSourceTrack(
    val index: Int,
    val sourceId: String,
    val rawTitle: String,
    val cleanTitle: String,
    val artists: String,
    val primaryArtist: String,
    val album: String? = null,
    val durationMs: Long = 0L,
    val variantTag: String? = null,
    val coverUrl: String? = null,
    val previewUrl: String? = null
)

data class ImportedPlaylistMetadata(
    val providerName: String = "Spotify",
    val kind: SpotifyEntityKind = SpotifyEntityKind.PLAYLIST,
    val sourceId: String,
    val title: String,
    val coverUrl: String? = null,
    val tracks: List<ImportedSourceTrack> = emptyList(),
    val note: String? = null
)

data class VaultMatchIndexItem(
    val filePath: String,
    val displayTitle: String,
    val cleanTitle: String,
    val artist: String?,
    val variantTag: String?,
    val durationMs: Long
)

enum class ImportMatchConfidence {
    EXACT,
    NEEDS_REVIEW,
    NOT_FOUND
}

data class RankedImportCandidate(
    val candidate: SearchResult,
    val score: Int,
    val reason: String
)

data class TrackMatchResolution(
    val confidence: ImportMatchConfidence,
    val bestCandidate: RankedImportCandidate? = null,
    val alternatives: List<RankedImportCandidate> = emptyList()
)

enum class VersionIteratorMode(val label: String, val querySuffix: String) {
    OFFICIAL("Original / Oficial", "official audio"),
    COVER("Covers", "cover"),
    OTHER_ARTIST("Otros artistas", "version"),
    SLOWED("Slowed / Reverb", "slowed reverb"),
    ACOUSTIC("Acústica", "acoustic"),
    LIVE("En vivo", "live"),
    REMIX("Remix", "remix")
}

/**
 * Parser de URLs de Spotify y motor determinístico de emparejamiento offline-first y sensible
 * a artista + variante (`slowed`, `cover`, `acoustic`, `remix`, `live`) para importar playlists.
 */
object PlaylistImportMatcher {

    const val VAULT_DURATION_TOLERANCE_MS: Long = 7_500L
    const val EXACT_SCORE_THRESHOLD: Int = 62
    const val REVIEW_SCORE_THRESHOLD: Int = 30

    private val unwantedStandardTokens = listOf(
        "cover", "remix", "slowed", "sped up", "speed up", "nightcore",
        "karaoke", "instrumental", "8d", "1 hour", "reaction", "live", "acoustic", "mashup"
    )
    private val unwantedVariantPatterns: List<Pair<String, Regex>> = unwantedStandardTokens.map { token ->
        val patternBody = Regex.escape(token).replace("""\ """, """\s+""")
        token to Regex("""\b$patternBody\b""", RegexOption.IGNORE_CASE)
    }
    private val officialBoostTokens = listOf(
        "official audio", "official video", "official lyric", "vevo", "- topic", "audio oficial"
    )

    fun parseSpotifyUrl(rawUrl: String): SpotifyUrlInfo? {
        val cleaned = rawUrl.trim()
        if (cleaned.isEmpty()) return null
        return runCatching {
            val uri = URI(cleaned)
            val host = uri.host?.lowercase()?.removePrefix("www.")?.removePrefix("m.") ?: return null
            if (host != "open.spotify.com" && host != "play.spotify.com" && host != "spotify.com") {
                return null
            }
            val segments = uri.path.orEmpty().split('/').filter { it.isNotBlank() }
                .filterNot { it.startsWith("intl-", ignoreCase = true) || it.equals("embed", ignoreCase = true) || it.equals("user", ignoreCase = true) }
            val kindIdx = segments.indexOfFirst {
                it.equals("playlist", true) || it.equals("album", true) || it.equals("track", true)
            }
            if (kindIdx < 0 || kindIdx + 1 >= segments.size) return null
            val kind = when (segments[kindIdx].lowercase()) {
                "playlist" -> SpotifyEntityKind.PLAYLIST
                "album" -> SpotifyEntityKind.ALBUM
                "track" -> SpotifyEntityKind.TRACK
                else -> return null
            }
            val id = segments[kindIdx + 1].trim()
            if (id.length < 10) return null
            SpotifyUrlInfo(kind = kind, id = id)
        }.getOrNull()
    }

    fun isSpotifyShortLink(rawUrl: String): Boolean = runCatching {
        val host = URI(rawUrl.trim()).host?.lowercase()?.removePrefix("www.") ?: return false
        host == "spotify.link" || host == "spoti.fi"
    }.getOrDefault(false)

    /**
     * Etapa 2: Búsqueda prioritaria 100 % offline en la Bóveda local para reutilizar canciones
     * existentes con 0 datos descargados y 0 archivos duplicados.
     */
    fun matchInOfflineVault(
        source: ImportedSourceTrack,
        vaultItems: List<VaultMatchIndexItem>
    ): VaultMatchIndexItem? {
        if (vaultItems.isEmpty()) return null
        val srcTitle = MetadataCleaner.normalizeComparisonKey(source.cleanTitle)
        val srcArtist = MetadataCleaner.normalizeComparisonKey(source.primaryArtist)
        val srcVariant = MetadataCleaner.normalizeComparisonKey(source.variantTag.orEmpty())
        if (srcTitle.length < 2) return null

        var bestItem: VaultMatchIndexItem? = null
        var bestScore = 0

        for (item in vaultItems) {
            val itemTitle = MetadataCleaner.normalizeComparisonKey(item.cleanTitle)
            if (itemTitle.isBlank()) continue
            val titleExact = itemTitle == srcTitle
            val titleContains = !titleExact && srcTitle.length >= 5 &&
                (itemTitle.contains(srcTitle) || srcTitle.contains(itemTitle))
            if (!titleExact && !titleContains) continue

            // Respetar siempre la variante (no confundir estándar con slowed/acoustic/cover)
            val itemVariant = MetadataCleaner.normalizeComparisonKey(item.variantTag.orEmpty())
            if (srcVariant != itemVariant) continue

            // Compatibilidad de artista
            val itemArtist = MetadataCleaner.normalizeComparisonKey(item.artist.orEmpty())
            val artistMatches = when {
                srcArtist.isBlank() || itemArtist.isBlank() -> titleExact
                itemArtist == srcArtist || itemArtist.contains(srcArtist) || srcArtist.contains(itemArtist) -> true
                else -> false
            }
            if (!artistMatches) continue

            // Validación de duración ±7.5 s cuando ambas duraciones están disponibles
            val durOk = source.durationMs <= 0L || item.durationMs <= 0L ||
                abs(source.durationMs - item.durationMs) <= VAULT_DURATION_TOLERANCE_MS
            if (!durOk) continue

            val score = (if (titleExact) 60 else 35) +
                (if (itemArtist.isNotBlank() && srcArtist.isNotBlank()) 30 else 10) +
                (if (source.durationMs > 0L && item.durationMs > 0L && abs(source.durationMs - item.durationMs) <= 3_000L) 15 else 0)
            if (score > bestScore) {
                bestScore = score
                bestItem = item
            }
        }
        return if (bestScore >= 60) bestItem else null
    }

    /**
     * Construye la consulta óptima para YouTube respetando artista, título y variante exacta,
     * o relanzando variantes dirigidas desde el iterador ("Covers", "Slowed", "Otros artistas", etc.).
     */
    fun buildSearchQuery(
        source: ImportedSourceTrack,
        iteratorMode: VersionIteratorMode? = null
    ): String {
        val baseTitle = source.cleanTitle.ifBlank { source.rawTitle }.trim()
        val artist = source.primaryArtist.trim()
        return when (iteratorMode) {
            null -> buildString {
                if (artist.isNotBlank()) {
                    append(artist).append(' ')
                }
                append(baseTitle)
                if (!source.variantTag.isNullOrBlank()) {
                    append(' ').append(source.variantTag)
                } else {
                    append(" official audio")
                }
            }.trim()

            VersionIteratorMode.OTHER_ARTIST -> "$baseTitle cover version".trim()
            VersionIteratorMode.COVER -> "$baseTitle cover".trim()
            else -> buildString {
                if (artist.isNotBlank()) {
                    append(artist).append(' ')
                }
                append(baseTitle).append(' ').append(iteratorMode.querySuffix)
            }.trim()
        }
    }

    /**
     * Puntúa un candidato de YouTube contra la pista de Spotify respetando duración, artista y variante.
     */
    fun scoreCandidate(source: ImportedSourceTrack, candidate: SearchResult): RankedImportCandidate {
        val candTitleNorm = MetadataCleaner.normalizeComparisonKey(candidate.title)
        val candChannelNorm = MetadataCleaner.normalizeComparisonKey(candidate.channelName)
        val candCombined = "$candTitleNorm $candChannelNorm"

        val srcTitleNorm = MetadataCleaner.normalizeComparisonKey(source.cleanTitle)
        val srcArtistNorm = MetadataCleaner.normalizeComparisonKey(source.primaryArtist)
        val srcVariantNorm = MetadataCleaner.normalizeComparisonKey(source.variantTag.orEmpty())

        var score = 0
        val reasons = mutableListOf<String>()

        // 1. Coincidencia de título (hasta +40)
        val srcTitleTokens = srcTitleNorm.split(' ').filter { it.length >= 2 }
        if (srcTitleNorm.isNotBlank() && candTitleNorm.contains(srcTitleNorm)) {
            score += 40
            reasons += "título exacto"
        } else if (srcTitleTokens.isNotEmpty()) {
            val matched = srcTitleTokens.count { candTitleNorm.contains(it) }
            val ratio = matched.toDouble() / srcTitleTokens.size.toDouble()
            score += (ratio * 35.0).toInt()
            if (ratio >= 0.7) reasons += "título cercano"
        }

        // 2. Coincidencia de artista (hasta +28)
        if (srcArtistNorm.isNotBlank()) {
            val artistTokens = srcArtistNorm.split(' ').filter { it.length >= 2 }
            val artistInCombined = candCombined.contains(srcArtistNorm) ||
                (artistTokens.isNotEmpty() && artistTokens.all { candCombined.contains(it) })
            if (artistInCombined) {
                score += 28
                reasons += "artista coincide"
            } else if (artistTokens.any { candCombined.contains(it) }) {
                score += 10
            } else {
                score -= 18
            }
        }

        if (candidate.isLive) {
            score -= 60
            reasons += "directo en vivo"
        }

        // 3. Coincidencia de duración (hasta +32; penalización fuerte si difiere > 45 s)
        val candDurationMs = parseDurationLabelMs(candidate.durationLabel)
        if (source.durationMs > 0L && candDurationMs > 0L) {
            val deltaMs = abs(source.durationMs - candDurationMs)
            when {
                deltaMs <= 4_000L -> {
                    score += 32
                    reasons += "duración exacta"
                }
                deltaMs <= 8_000L -> {
                    score += 24
                    reasons += "duración muy cercana"
                }
                deltaMs <= 16_000L -> {
                    score += 10
                }
                deltaMs > 45_000L -> {
                    score -= 40
                    reasons += "duración muy distinta"
                }
                else -> score -= 12
            }
        }

        // 4. Sensibilidad estricta a variantes (`slowed`, `cover`, `acoustic`, `remix`, `live`...)
        val candLower = "${candidate.title} ${candidate.channelName}".lowercase()
        if (srcVariantNorm.isBlank()) {
            if (officialBoostTokens.any { candLower.contains(it) }) {
                score += 16
                reasons += "fuente oficial"
            }
            val unwantedHit = unwantedVariantPatterns.firstOrNull { (_, pattern) ->
                pattern.containsMatchIn(candLower) && !pattern.containsMatchIn(source.rawTitle)
            }?.first
            if (unwantedHit != null) {
                score -= 38
                reasons += "variante no pedida ($unwantedHit)"
            }
        } else {
            val variantWords = srcVariantNorm.split(' ').filter { it.length >= 2 }
            if (variantWords.all { candLower.contains(it) }) {
                score += 30
                reasons += "variante exacta ($srcVariantNorm)"
            } else if (variantWords.any { candLower.contains(it) }) {
                score += 12
            } else {
                score -= 22
                reasons += "falta variante $srcVariantNorm"
            }
        }

        return RankedImportCandidate(
            candidate = candidate,
            score = score,
            reason = reasons.take(3).joinToString(" • ").ifBlank { "coincidencia parcial" }
        )
    }

    fun rankCandidates(source: ImportedSourceTrack, candidates: List<SearchResult>): TrackMatchResolution {
        if (candidates.isEmpty()) {
            return TrackMatchResolution(ImportMatchConfidence.NOT_FOUND)
        }
        val ranked = candidates
            .distinctBy { it.videoId.ifBlank { it.url } }
            .map { scoreCandidate(source, it) }
            .sortedByDescending { it.score }

        val best = ranked.firstOrNull() ?: return TrackMatchResolution(ImportMatchConfidence.NOT_FOUND)
        val confidence = when {
            best.score >= EXACT_SCORE_THRESHOLD -> ImportMatchConfidence.EXACT
            best.score >= REVIEW_SCORE_THRESHOLD -> ImportMatchConfidence.NEEDS_REVIEW
            else -> ImportMatchConfidence.NOT_FOUND
        }
        return TrackMatchResolution(
            confidence = confidence,
            bestCandidate = best,
            alternatives = ranked.take(6)
        )
    }

    fun parseDurationLabelMs(label: String?): Long {
        if (label.isNullOrBlank()) return 0L
        val parts = label.trim().split(':').mapNotNull { it.trim().toLongOrNull() }
        val seconds = when (parts.size) {
            2 -> parts[0] * 60L + parts[1]
            3 -> parts[0] * 3600L + parts[1] * 60L + parts[2]
            else -> 0L
        }
        return (seconds * 1_000L).coerceAtLeast(0L)
    }
}
