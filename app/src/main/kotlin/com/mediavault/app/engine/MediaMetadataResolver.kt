package com.mediavault.app.engine

import com.mediavault.app.BuildConfig
import com.mediavault.core.url.UrlExtractor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class ResolvedMediaMetadata(
    val title: String? = null,
    val author: String? = null,
    val thumbnailUrl: String? = null
)

/**
 * Resuelve título y portada de forma ligera vía YouTube oEmbed antes de que yt-dlp inicie
 * la descarga, sin consumir cuota de API ni bloquear la cola.
 */
object MediaMetadataResolver {

    suspend fun resolve(url: String): ResolvedMediaMetadata = withContext(Dispatchers.IO) {
        if (!UrlExtractor.isYouTubeUrl(url)) {
            return@withContext ResolvedMediaMetadata()
        }
        val fallbackThumb = UrlExtractor.youTubeThumbnailUrl(url)
        val oembed = runCatching {
            val encoded = URLEncoder.encode(url, "UTF-8")
            val endpoint = "https://www.youtube.com/oembed?url=$encoded&format=json"
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 6_000
                readTimeout = 6_000
                setRequestProperty("User-Agent", "YtDw/${BuildConfig.VERSION_NAME}")
            }
            try {
                if (conn.responseCode != HttpURLConnection.HTTP_OK) return@runCatching null
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(body)
                val title = json.optString("title").trim().takeIf { it.isNotEmpty() }
                val author = json.optString("author_name").trim().takeIf { it.isNotEmpty() }
                val thumb = json.optString("thumbnail_url").trim().takeIf { it.isNotEmpty() }
                ResolvedMediaMetadata(
                    title = title,
                    author = author,
                    thumbnailUrl = thumb ?: fallbackThumb
                )
            } finally {
                runCatching { conn.errorStream?.close() }
                conn.disconnect()
            }
        }.getOrNull()

        oembed ?: ResolvedMediaMetadata(thumbnailUrl = fallbackThumb)
    }
}
