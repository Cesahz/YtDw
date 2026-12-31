package com.mediavault.app.data

import com.mediavault.core.importer.ImportedPlaylistMetadata
import com.mediavault.core.importer.ImportedSourceTrack
import com.mediavault.core.importer.PlaylistImportMatcher
import com.mediavault.core.importer.SpotifyEntityKind
import com.mediavault.core.library.MetadataCleaner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest

/**
 * Extractor real de metadatos públicos de Spotify sin cuenta ni API keys:
 * - Resuelve enlaces cortos (`spotify.link`, `spoti.fi`) y rutas regionales (`/intl-es/...`).
 * - Extrae `__NEXT_DATA__` desde `open.spotify.com/embed/{playlist|album|track}/{id}` con títulos
 *   oficiales, artistas, duración exacta en ms, portada y preescucha oficial de 30 s (`audioPreview.url`).
 * - Consulta portadas oficiales cuadradas en HD (640x640) vía `open.spotify.com/oembed`.
 */
class SpotifyPlaylistRepository {

    private val nextDataRegex = Regex(
        pattern = "<script\\s+id=\"__NEXT_DATA__\"\\s+type=\"application/json\"[^>]*>(.*?)</script>",
        options = setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    )

    suspend fun fetchPublicPlaylistOrTrack(rawUrl: String): Result<ImportedPlaylistMetadata> =
        withContext(Dispatchers.IO) {
            runCatching {
                val resolvedUrl = if (PlaylistImportMatcher.isSpotifyShortLink(rawUrl)) {
                    resolveRedirectUrl(rawUrl) ?: rawUrl
                } else {
                    rawUrl
                }

                val urlInfo = PlaylistImportMatcher.parseSpotifyUrl(resolvedUrl)
                    ?: throw IllegalArgumentException("Enlace de Spotify no reconocido. Usa un enlace público de playlist, álbum o canción.")

                val html = httpGet(urlInfo.embedUrl)
                    ?: throw IllegalStateException("No se pudo conectar con Spotify. Verifica que la playlist sea pública y tengas conexión.")

                val match = nextDataRegex.find(html)
                    ?: throw IllegalStateException("Spotify no devolvió metadatos públicos para este enlace (puede ser una playlist privada).")

                val root = JSONObject(match.groupValues[1])
                val entity = root
                    .optJSONObject("props")
                    ?.optJSONObject("pageProps")
                    ?.optJSONObject("state")
                    ?.optJSONObject("data")
                    ?.optJSONObject("entity")
                    ?: throw IllegalStateException("No se encontraron pistas públicas en este enlace de Spotify.")

                val playlistTitle = entity.optString("name", "").replace('\u00A0', ' ').trim()
                    .ifBlank { entity.optString("title", "").replace('\u00A0', ' ').trim() }
                    .ifBlank { "Playlist de Spotify" }

                val coverUrl = extractEntityCoverUrl(entity)
                val tracks = ArrayList<ImportedSourceTrack>()

                val trackList = entity.optJSONArray("trackList")
                // Solo en álbumes las pistas comparten la misma portada; en playlists nunca propagar
                // el collage 2x2 de la playlist como portada individual de cada canción.
                val perTrackFallbackCover = if (urlInfo.kind == SpotifyEntityKind.ALBUM) coverUrl else null
                if (trackList != null && trackList.length() > 0) {
                    for (i in 0 until trackList.length()) {
                        val obj = trackList.optJSONObject(i) ?: continue
                        val parsed = parseTrackObject(obj, index = i, fallbackCover = perTrackFallbackCover)
                        if (parsed != null) tracks += parsed
                    }
                } else if (urlInfo.kind == SpotifyEntityKind.TRACK) {
                    // Enlace de canción individual
                    val artists = extractArtistsArray(entity.optJSONArray("artists"))
                        .ifBlank { entity.optString("subtitle", "").replace('\u00A0', ' ').trim() }
                    val primaryArtist = artists.split(',').firstOrNull()?.trim().orEmpty()
                    val cleaned = MetadataCleaner.clean(
                        rawFileName = playlistTitle,
                        embeddedTitle = playlistTitle,
                        embeddedArtist = primaryArtist.takeIf { it.isNotBlank() }
                    )
                    val previewUrl = entity.optJSONObject("audioPreview")?.optString("url", "")?.takeIf { it.startsWith("http") }
                    tracks += ImportedSourceTrack(
                        index = 0,
                        sourceId = urlInfo.id,
                        rawTitle = playlistTitle,
                        cleanTitle = cleaned.cleanTitle.ifBlank { playlistTitle },
                        artists = artists,
                        primaryArtist = primaryArtist,
                        durationMs = entity.optLong("duration", 0L).coerceAtLeast(0L),
                        variantTag = cleaned.variantTag,
                        coverUrl = upgradeSpotifyCoverToHd(coverUrl),
                        previewUrl = previewUrl
                    )
                }

                if (tracks.isEmpty()) {
                    throw IllegalStateException("La playlist parece estar vacía o configurada como privada en Spotify.")
                }

                val note = if (urlInfo.kind == SpotifyEntityKind.PLAYLIST && tracks.size >= 100) {
                    "Spotify limita los enlaces públicos a 100 pistas. Si tu playlist tiene más, impórtala completa vía Exportify (.csv)."
                } else {
                    null
                }

                ImportedPlaylistMetadata(
                    providerName = "Spotify",
                    kind = urlInfo.kind,
                    sourceId = urlInfo.id,
                    title = playlistTitle,
                    coverUrl = upgradeSpotifyCoverToHd(coverUrl),
                    tracks = tracks,
                    note = note
                )
            }
        }

    /**
     * Obtiene la portada oficial cuadrada en alta resolución (640x640) de una canción de Spotify
     * mediante su endpoint público `oembed` (sin API key).
     */
    suspend fun fetchOfficialTrackCoverUrl(trackId: String): String? = withContext(Dispatchers.IO) {
        if (trackId.isBlank()) return@withContext null
        val trackUrl = "https://open.spotify.com/track/$trackId"
        val body = httpGet("https://open.spotify.com/oembed?url=${URLEncoder.encode(trackUrl, "UTF-8")}")
            ?: return@withContext null
        runCatching {
            val rawUrl = JSONObject(body).optString("thumbnail_url", "").trim()
            upgradeSpotifyCoverToHd(rawUrl.takeIf { it.startsWith("http") })
        }.getOrNull()
    }

    private fun parseTrackObject(
        obj: JSONObject,
        index: Int,
        fallbackCover: String?
    ): ImportedSourceTrack? {
        val rawTitle = obj.optString("title", "").replace('\u00A0', ' ').trim()
        if (rawTitle.isBlank()) return null
        val artists = obj.optString("subtitle", "").replace('\u00A0', ' ').trim()
        val primaryArtist = artists.split(',').firstOrNull()?.trim().orEmpty()
        val uri = obj.optString("uri", "")
        val trackId = uri.substringAfterLast(':').takeIf { it.isNotBlank() && it != uri }
            ?: stableTrackHashId(rawTitle, artists, obj.optLong("duration", 0L))
        val durationMs = obj.optLong("duration", 0L).coerceAtLeast(0L)
        val previewUrl = obj.optJSONObject("audioPreview")
            ?.optString("url", "")
            ?.trim()
            ?.takeIf { it.startsWith("http") }

        val cleaned = MetadataCleaner.clean(
            rawFileName = rawTitle,
            embeddedTitle = rawTitle,
            embeddedArtist = primaryArtist.takeIf { it.isNotBlank() }
        )
        return ImportedSourceTrack(
            index = index,
            sourceId = trackId,
            rawTitle = rawTitle,
            cleanTitle = cleaned.cleanTitle.ifBlank { rawTitle },
            artists = artists,
            primaryArtist = primaryArtist,
            durationMs = durationMs,
            variantTag = cleaned.variantTag,
            coverUrl = upgradeSpotifyCoverToHd(fallbackCover),
            previewUrl = previewUrl
        )
    }

    private fun stableTrackHashId(rawTitle: String, artists: String, durationMs: Long): String {
        val raw = "${rawTitle.trim().lowercase()}|${artists.trim().lowercase()}|$durationMs"
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return "sp_" + digest.take(8).joinToString("") { "%02x".format(it) }
    }

    private fun extractEntityCoverUrl(entity: JSONObject): String? {
        val coverSources = entity.optJSONObject("coverArt")?.optJSONArray("sources")
        if (coverSources != null && coverSources.length() > 0) {
            var bestUrl: String? = null
            var bestWidth = -1
            for (i in 0 until coverSources.length()) {
                val src = coverSources.optJSONObject(i) ?: continue
                val url = src.optString("url", "").trim()
                val w = src.optInt("maxWidth", src.optInt("width", 0))
                if (url.startsWith("http") && (bestUrl == null || w > bestWidth)) {
                    bestUrl = url
                    bestWidth = w
                }
            }
            if (bestUrl != null) return bestUrl
        }
        val visualImages = entity.optJSONObject("visualIdentity")?.optJSONArray("image")
        if (visualImages != null && visualImages.length() > 0) {
            for (i in 0 until visualImages.length()) {
                val url = visualImages.optJSONObject(i)?.optString("url", "")?.trim()
                if (!url.isNullOrBlank() && url.startsWith("http")) return url
            }
        }
        return null
    }

    private fun extractArtistsArray(array: JSONArray?): String {
        if (array == null || array.length() == 0) return ""
        val names = mutableListOf<String>()
        for (i in 0 until array.length()) {
            val name = array.optJSONObject(i)?.optString("name", "")?.replace('\u00A0', ' ')?.trim()
            if (!name.isNullOrBlank()) names += name
        }
        return names.joinToString(", ")
    }

    private fun upgradeSpotifyCoverToHd(url: String?): String? {
        if (url.isNullOrBlank()) return null
        // Spotify CDN sirve 300x300 en `00001e02` y 640x640 HD en `0000b273`
        return url.replace("ab67616d00001e02", "ab67616d0000b273")
    }

    private fun resolveRedirectUrl(shortUrl: String): String? {
        var current = shortUrl
        for (hop in 0 until 5) {
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(current).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    requestMethod = "GET"
                    connectTimeout = 7_000
                    readTimeout = 7_000
                    setRequestProperty("User-Agent", USER_AGENT)
                }
                val code = conn.responseCode
                if (code in 300..399) {
                    val loc = conn.getHeaderField("Location") ?: break
                    current = URL(URL(current), loc).toString()
                    if (PlaylistImportMatcher.parseSpotifyUrl(current) != null) return current
                } else {
                    break
                }
            } catch (_: Throwable) {
                break
            } finally {
                runCatching { conn?.inputStream?.close() }
                runCatching { conn?.errorStream?.close() }
                conn?.disconnect()
            }
        }
        return current
    }

    private fun httpGet(urlStr: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                requestMethod = "GET"
                connectTimeout = 9_000
                readTimeout = 10_000
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "text/html,application/json;q=0.9,*/*;q=0.8")
                setRequestProperty("Accept-Language", "es-ES,es;q=0.9,en;q=0.8")
            }
            if (conn.responseCode in 200..299) {
                conn.inputStream.use { input ->
                    val out = java.io.ByteArrayOutputStream()
                    val buf = ByteArray(8 * 1024)
                    var total = 0
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_RESPONSE_BYTES) break
                        out.write(buf, 0, read)
                    }
                    out.toString("UTF-8")
                }
            } else {
                null
            }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { conn?.errorStream?.close() }
            conn?.disconnect()
        }
    }

    companion object {
        private const val MAX_RESPONSE_BYTES = 4 * 1024 * 1024
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
    }
}
