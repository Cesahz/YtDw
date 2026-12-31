package com.mediavault.app.search

import com.mediavault.app.engine.AndroidEngineBridge
import com.mediavault.core.search.InnerTubeSearchParser
import com.mediavault.core.search.SearchResult
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class ResolvedPlaylistEntry(
    val videoId: String,
    val title: String,
    val url: String,
    val thumbnailUrl: String
)

data class ResolvedPlaylist(
    val playlistTitle: String?,
    val entries: List<ResolvedPlaylistEntry>
)

/**
 * Repositorio de búsqueda nativa en YouTube y resolución de playlists:
 * - Búsqueda primaria rápida contra InnerTube (/youtubei/v1/search, ~300-500 ms).
 * - Respaldo automático con yt-dlp (`ytsearch12:`) si InnerTube no responde.
 * - Resolución rápida de playlists (`--flat-playlist`) para pre-chequeo de duplicados antes de descargar.
 */
class YouTubeSearchRepository(
    private val engineBridge: AndroidEngineBridge
) {

    suspend fun search(query: String, maxResults: Int = 18): Result<List<SearchResult>> =
        withContext(Dispatchers.IO) {
            val clean = query.trim()
            if (clean.isEmpty()) return@withContext Result.success(emptyList())

            val innerTubeResults = try {
                queryInnerTube(clean, maxResults)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Throwable) {
                null
            }
            if (!innerTubeResults.isNullOrEmpty()) {
                return@withContext Result.success(innerTubeResults)
            }

            try {
                Result.success(queryYtDlpFallback(clean, maxResults.coerceAtMost(12)))
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (ex: Throwable) {
                Result.failure(ex)
            }
        }

    suspend fun fetchSuggestions(query: String, maxSuggestions: Int = 7): List<String> =
        withContext(Dispatchers.IO) {
            val clean = query.trim()
            if (clean.length < 2) return@withContext emptyList()
            runCatching {
                val encoded = URLEncoder.encode(clean, "UTF-8")
                val url = URL("https://suggestqueries.google.com/complete/search?client=firefox&ds=yt&hl=es&q=$encoded")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    instanceFollowRedirects = true
                    connectTimeout = 4_000
                    readTimeout = 4_000
                    setRequestProperty(
                        "User-Agent",
                        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/131.0.0.0 Safari/537.36"
                    )
                }
                try {
                    if (conn.responseCode != HttpURLConnection.HTTP_OK) return@runCatching emptyList()
                    val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    InnerTubeSearchParser.parseSuggestions(body, maxSuggestions = maxSuggestions)
                } finally {
                    runCatching { conn.errorStream?.close() }
                    conn.disconnect()
                }
            }.getOrDefault(emptyList())
        }

    suspend fun fetchRelatedVideos(videoId: String, maxResults: Int = 14): List<SearchResult> =
        withContext(Dispatchers.IO) {
            if (videoId.length != 11) return@withContext emptyList()
            runCatching {
                val endpoint = URL("https://www.youtube.com/youtubei/v1/next?prettyPrint=false")
                val payload = """
                    {
                      "videoId": "$videoId",
                      "context": {
                        "client": {
                          "clientName": "WEB",
                          "clientVersion": "2.20261101.00.00",
                          "hl": "es",
                          "gl": "US"
                        }
                      }
                    }
                """.trimIndent()
                val conn = (endpoint.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    instanceFollowRedirects = true
                    connectTimeout = 7_000
                    readTimeout = 9_000
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    setRequestProperty(
                        "User-Agent",
                        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/131.0.0.0 Safari/537.36"
                    )
                    setRequestProperty("Accept-Language", "es-ES,es;q=0.9,en;q=0.8")
                }
                try {
                    conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                    if (conn.responseCode != HttpURLConnection.HTTP_OK) return@runCatching emptyList()
                    val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    InnerTubeSearchParser.parseRelatedVideos(body, excludeVideoId = videoId, maxResults = maxResults)
                } finally {
                    runCatching { conn.errorStream?.close() }
                    conn.disconnect()
                }
            }.getOrDefault(emptyList())
        }

    suspend fun resolvePlaylist(playlistUrl: String): ResolvedPlaylist? = withContext(Dispatchers.IO) {
        if (!engineBridge.ensureInitialized()) return@withContext null
        runCatching {
            val request = YoutubeDLRequest(playlistUrl).apply {
                addOption("--flat-playlist")
                addOption("--no-warnings")
                addOption("--ignore-errors")
                addOption("--print", "%(id)s\t%(title)s\t%(playlist_title)s")
            }
            val response = YoutubeDL.getInstance().execute(request)
            var playlistTitle: String? = null
            val entries = mutableListOf<ResolvedPlaylistEntry>()
            val seen = HashSet<String>()

            for (rawLine in response.out.lineSequence()) {
                val parts = rawLine.split('\t')
                if (parts.isEmpty()) continue
                val id = parts.getOrNull(0)?.trim().orEmpty()
                if (id.length != 11 || id == "NA" || !seen.add(id)) continue
                val title = parts.getOrNull(1)?.trim()
                    ?.takeIf { it.isNotEmpty() && it != "NA" }
                    ?: "Video $id"
                if (playlistTitle == null) {
                    playlistTitle = parts.getOrNull(2)?.trim()
                        ?.takeIf { it.isNotEmpty() && it != "NA" }
                }
                entries += ResolvedPlaylistEntry(
                    videoId = id,
                    title = title,
                    url = "https://www.youtube.com/watch?v=$id",
                    thumbnailUrl = "https://i.ytimg.com/vi/$id/hqdefault.jpg"
                )
            }
            if (entries.isEmpty()) null else ResolvedPlaylist(playlistTitle, entries)
        }.getOrNull()
    }

    private fun queryInnerTube(query: String, maxResults: Int): List<SearchResult> {
        val endpoint = URL("https://www.youtube.com/youtubei/v1/search?prettyPrint=false")
        val payload = """
            {
              "context": {
                "client": {
                  "clientName": "WEB",
                  "clientVersion": "2.20261101.00.00",
                  "hl": "es",
                  "gl": "US"
                }
              },
              "query": "${escapeJson(query)}"
            }
        """.trimIndent()

        val conn = (endpoint.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            instanceFollowRedirects = true
            connectTimeout = 8_000
            readTimeout = 10_000
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
            )
            setRequestProperty("Accept-Language", "es-ES,es;q=0.9,en;q=0.8")
        }

        return try {
            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                throw IllegalStateException("HTTP ${conn.responseCode}")
            }
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            InnerTubeSearchParser.parse(body, maxResults = maxResults)
        } finally {
            runCatching { conn.errorStream?.close() }
            conn.disconnect()
        }
    }

    private suspend fun queryYtDlpFallback(query: String, maxResults: Int): List<SearchResult> {
        if (!engineBridge.ensureInitialized()) {
            throw IllegalStateException("Motor de búsqueda no disponible")
        }
        val request = YoutubeDLRequest("ytsearch$maxResults:$query").apply {
            addOption("--flat-playlist")
            addOption("--no-warnings")
            addOption("--print", "%(id)s\t%(title)s\t%(channel)s\t%(duration_string)s")
        }
        val response = YoutubeDL.getInstance().execute(request)
        val results = mutableListOf<SearchResult>()
        val seen = HashSet<String>()
        for (line in response.out.lineSequence()) {
            val parts = line.split('\t')
            val id = parts.getOrNull(0)?.trim().orEmpty()
            if (id.length != 11 || id == "NA" || !seen.add(id)) continue
            val title = parts.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() && it != "NA" } ?: continue
            val channel = parts.getOrNull(2)?.trim()?.takeIf { it.isNotEmpty() && it != "NA" } ?: "YouTube"
            val duration = parts.getOrNull(3)?.trim()?.takeIf { it.isNotEmpty() && it != "NA" }.orEmpty()
            val isLive = duration.isBlank()
            results += SearchResult(
                videoId = id,
                title = title,
                channelName = channel,
                durationLabel = if (isLive) "EN VIVO" else duration,
                thumbnailUrl = "https://i.ytimg.com/vi/$id/hqdefault.jpg",
                isLive = isLive
            )
        }
        return results
    }

    private fun escapeJson(value: String): String = buildString(value.length + 8) {
        for (ch in value) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(ch)
            }
        }
    }
}
