package com.mediavault.core.url

import java.net.URI

/**
 * Extrae URLs http/https válidas de texto libre (portapapeles, Share Sheet o lotes),
 * preservando orden de aparición y eliminando duplicados en O(N).
 */
object UrlExtractor {

    private val RAW_URL_REGEX = Regex("""https?://[^\s,;"'<>]+""", RegexOption.IGNORE_CASE)
    private val YT_ID_REGEX = Regex("""^[A-Za-z0-9_-]{11}$""")
    private const val TRAILING_NOISE = ").,;]}'\""

    fun extract(rawText: String?): List<String> {
        if (rawText.isNullOrBlank()) return emptyList()

        val seen = LinkedHashSet<String>()
        for (match in RAW_URL_REGEX.findAll(rawText)) {
            val cleaned = trimTrailingNoise(match.value)
            if (isValidHttpUrl(cleaned)) {
                seen.add(cleaned)
            }
        }
        return seen.toList()
    }

    /**
     * Extrae el ID de 11 caracteres de un enlace de YouTube (watch, youtu.be, shorts, live, music).
     */
    fun extractYouTubeVideoId(url: String): String? {
        return try {
            val uri = URI(url.trim())
            val host = uri.host?.lowercase()?.removePrefix("www.")?.removePrefix("m.") ?: return null
            val pathSegments = uri.path.orEmpty().split('/').filter { it.isNotBlank() }

            val candidate = when {
                host == "youtu.be" -> pathSegments.firstOrNull()
                host == "youtube.com" || host == "music.youtube.com" -> {
                    when (pathSegments.firstOrNull()?.lowercase()) {
                        "watch" -> extractQueryParam(uri.rawQuery, "v")
                        "shorts", "live", "embed", "v" -> pathSegments.getOrNull(1)
                        else -> extractQueryParam(uri.rawQuery, "v")
                    }
                }
                else -> null
            }
            candidate?.takeIf { YT_ID_REGEX.matches(it) }
        } catch (_: Exception) {
            null
        }
    }

    fun youTubeThumbnailUrl(url: String): String? {
        val id = extractYouTubeVideoId(url) ?: return null
        return "https://i.ytimg.com/vi/$id/hqdefault.jpg"
    }

    fun isYouTubeUrl(url: String): Boolean {
        return try {
            val uri = URI(url.trim())
            val host = uri.host?.lowercase()?.removePrefix("www.")?.removePrefix("m.") ?: return false
            host == "youtu.be" || host == "youtube.com" || host.endsWith(".youtube.com")
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Identifica el nombre visible de la plataforma para mostrar retroalimentación clara
     * al compartir o pegar enlaces (YouTube, TikTok, Twitch, etc.).
     */
    fun detectPlatformLabel(url: String): String? {
        return try {
            val uri = URI(url.trim())
            val host = uri.host?.lowercase()?.removePrefix("www.")?.removePrefix("m.") ?: return null
            when {
                host == "youtu.be" || host == "youtube.com" || host.endsWith(".youtube.com") -> "YouTube"
                host == "tiktok.com" || host.endsWith(".tiktok.com") -> "TikTok"
                host == "twitch.tv" || host.endsWith(".twitch.tv") -> "Twitch"
                host == "soundcloud.com" || host.endsWith(".soundcloud.com") -> "SoundCloud"
                host == "instagram.com" || host.endsWith(".instagram.com") -> "Instagram"
                host == "x.com" || host == "twitter.com" || host.endsWith(".twitter.com") -> "X"
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun isPlaylistUrl(url: String): Boolean {
        return try {
            val uri = URI(url.trim())
            val listId = extractQueryParam(uri.rawQuery, "list")
            !listId.isNullOrBlank() || uri.path.orEmpty().contains("/playlist", ignoreCase = true)
        } catch (_: Exception) {
            false
        }
    }

    private fun extractQueryParam(rawQuery: String?, key: String): String? {
        if (rawQuery.isNullOrBlank()) return null
        for (pair in rawQuery.split('&')) {
            val idx = pair.indexOf('=')
            if (idx > 0 && pair.substring(0, idx) == key) {
                return pair.substring(idx + 1)
            }
        }
        return null
    }

    private fun trimTrailingNoise(candidate: String): String {
        var end = candidate.length
        while (end > 0 && candidate[end - 1] in TRAILING_NOISE) {
            end--
        }
        return candidate.substring(0, end)
    }

    private fun isValidHttpUrl(url: String): Boolean {
        if (url.isBlank()) return false
        return try {
            val uri = URI(url)
            val scheme = uri.scheme?.lowercase()
            (scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank()
        } catch (_: Exception) {
            false
        }
    }
}
