package com.mediavault.core.url

import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder

enum class TwitchNoticeKind {
    OFFLINE,
    LIVE_STREAM,
    MUTED_SEGMENTS
}

/**
 * Extrae URLs http/https válidas de texto libre (portapapeles, Share Sheet o lotes),
 * preservando orden de aparición y eliminando duplicados en O(N).
 */
object UrlExtractor {

    private val RAW_URL_REGEX = Regex("""https?://[^\s,;"'<>]+""", RegexOption.IGNORE_CASE)
    private val YT_ID_REGEX = Regex("""^[A-Za-z0-9_-]{11}$""")
    private const val TRAILING_NOISE = ").,;]}'\"!:"
    private val TWITCH_RESERVED_PATHS = setOf(
        "videos", "clip", "directory", "downloads", "settings", "following",
        "subscriptions", "drops", "inventory", "jobs", "turbo", "search",
        "login", "signup", "messages", "wallet", "friends", "prime"
    )

    private fun safeParseUri(rawUrl: String): URI? {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) return null
        return runCatching { URI(trimmed) }.getOrElse {
            val sanitized = buildString(trimmed.length + 16) {
                for (ch in trimmed) {
                    when {
                        ch.code in 0x20..0x7E && ch !in " []|^`{}\"" -> append(ch)
                        else -> append(URLEncoder.encode(ch.toString(), "UTF-8").replace("+", "%20"))
                    }
                }
            }
            runCatching { URI(sanitized) }.getOrNull()
        }
    }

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
     * Extrae el ID de 11 caracteres de un enlace de YouTube (watch, youtu.be, shorts, live, music, nocookie, studio).
     */
    fun extractYouTubeVideoId(url: String): String? {
        val uri = safeParseUri(url) ?: return null
        val host = uri.host?.lowercase()?.removePrefix("www.")?.removePrefix("m.") ?: return null
        val pathSegments = uri.path.orEmpty().split('/').filter { it.isNotBlank() }

        val candidate = when {
            host == "youtu.be" -> pathSegments.firstOrNull()
            host == "youtube.com" || host == "music.youtube.com" || host == "youtube-nocookie.com" -> {
                when (pathSegments.firstOrNull()?.lowercase()) {
                    "watch" -> extractQueryParam(uri.rawQuery, "v")
                    "shorts", "live", "embed", "v" -> pathSegments.getOrNull(1)
                    else -> extractQueryParam(uri.rawQuery, "v")
                }
            }
            host == "studio.youtube.com" -> {
                if (pathSegments.firstOrNull()?.equals("video", ignoreCase = true) == true) {
                    pathSegments.getOrNull(1)
                } else null
            }
            else -> null
        }
        return candidate?.takeIf { YT_ID_REGEX.matches(it) }
    }

    fun youTubeThumbnailUrl(url: String): String? {
        val id = extractYouTubeVideoId(url) ?: return null
        return "https://i.ytimg.com/vi/$id/hqdefault.jpg"
    }

    fun isYouTubeUrl(url: String): Boolean {
        val uri = safeParseUri(url) ?: return false
        val host = uri.host?.lowercase()?.removePrefix("www.")?.removePrefix("m.") ?: return false
        return host == "youtu.be" ||
            host == "youtube.com" ||
            host == "youtube-nocookie.com" ||
            host.endsWith(".youtube.com")
    }

    fun isYouTubeChannelUrl(url: String): Boolean {
        val uri = safeParseUri(url) ?: return false
        val host = uri.host?.lowercase()?.removePrefix("www.")?.removePrefix("m.") ?: return false
        if (host != "youtube.com" && !host.endsWith(".youtube.com")) return false
        val first = uri.path.orEmpty().split('/').firstOrNull { it.isNotBlank() }?.lowercase() ?: return false
        return first.startsWith("@") || first == "channel" || first == "c" || first == "user"
    }

    /**
     * Identifica el nombre visible de la plataforma para mostrar retroalimentación clara
     * al compartir o pegar enlaces (YouTube, TikTok, Twitch, etc.).
     */
    fun detectPlatformLabel(url: String): String? {
        val uri = safeParseUri(url) ?: return null
        val host = uri.host?.lowercase()?.removePrefix("www.")?.removePrefix("m.") ?: return null
        return when {
            host == "youtu.be" || host == "youtube.com" || host == "youtube-nocookie.com" || host.endsWith(".youtube.com") -> "YouTube"
            host == "tiktok.com" || host.endsWith(".tiktok.com") -> "TikTok"
            host == "twitch.tv" || host.endsWith(".twitch.tv") -> "Twitch"
            host == "spotify.com" || host.endsWith(".spotify.com") || host == "spotify.link" || host == "spoti.fi" -> "Spotify"
            host == "soundcloud.com" || host.endsWith(".soundcloud.com") -> "SoundCloud"
            host == "instagram.com" || host.endsWith(".instagram.com") -> "Instagram"
            host == "x.com" || host == "twitter.com" || host.endsWith(".twitter.com") -> "X"
            else -> null
        }
    }

    fun isTikTokUrl(url: String): Boolean {
        return detectPlatformLabel(url) == "TikTok"
    }

    fun isTwitchUrl(url: String): Boolean {
        return detectPlatformLabel(url) == "Twitch"
    }

    fun isSpotifyUrl(url: String): Boolean {
        return detectPlatformLabel(url) == "Spotify"
    }

    /**
     * Detecta si un enlace de Twitch apunta a un canal en vivo (`twitch.tv/<canal>`)
     * en lugar de un VOD (`/videos/...`) o un clip (`clips.twitch.tv/...`, `/clip/...`).
     */
    fun isTwitchLiveChannelUrl(url: String): Boolean {
        val uri = safeParseUri(url) ?: return false
        val host = uri.host?.lowercase()?.removePrefix("www.")?.removePrefix("m.") ?: return false
        if (host == "clips.twitch.tv") return false
        if (host != "twitch.tv" && !host.endsWith(".twitch.tv")) return false
        val segments = uri.path.orEmpty().split('/').filter { it.isNotBlank() }
        if (segments.isEmpty()) return false
        val first = segments[0].lowercase()
        if (first in TWITCH_RESERVED_PATHS) return false
        if (segments.size >= 2 && (segments[1].equals("clip", ignoreCase = true) || segments[1].equals("video", ignoreCase = true) || segments[1].equals("videos", ignoreCase = true))) {
            return false
        }
        return segments.size == 1
    }

    fun detectTwitchNoticeKind(url: String, engineOutput: String? = null): TwitchNoticeKind? {
        if (!isTwitchUrl(url)) return null
        val lower = engineOutput.orEmpty().lowercase()
        return when {
            lower.contains("is offline") -> TwitchNoticeKind.OFFLINE
            lower.contains("currently live") || lower.contains("live stream") ||
                lower.contains("the channel is not currently live") ||
                (engineOutput == null && isTwitchLiveChannelUrl(url)) -> TwitchNoticeKind.LIVE_STREAM
            lower.contains("muted segment") || lower.contains("segments are muted") ||
                lower.contains("unmuted") || lower.contains("copyrighted audio") ||
                lower.contains("due to copyright") ->
                TwitchNoticeKind.MUTED_SEGMENTS
            else -> null
        }
    }

    /**
     * Genera un aviso humano claro para escenarios frecuentes de Twitch (directo activo o
     * tramos silenciados por derechos de autor en VODs).
     */
    fun detectTwitchNotice(url: String, engineOutput: String? = null): String? {
        return when (detectTwitchNoticeKind(url, engineOutput)) {
            TwitchNoticeKind.OFFLINE ->
                "Este canal de Twitch está sin conexión en este momento. Comparte un VOD o un clip finalizado para descargarlo."
            TwitchNoticeKind.LIVE_STREAM ->
                "Este enlace es un directo en vivo de Twitch. Puedes reproducirlo o recortar clips cuando sea un VOD o clip disponible."
            TwitchNoticeKind.MUTED_SEGMENTS ->
                "Este VOD de Twitch contiene tramos silenciados por derechos de autor en la plataforma."
            null -> null
        }
    }

    fun isPlaylistUrl(url: String): Boolean {
        val uri = safeParseUri(url) ?: return false
        val path = uri.path.orEmpty()
        if (isYouTubeUrl(url)) {
            if (path.contains("/playlist", ignoreCase = true)) return true
            val listId = extractQueryParam(uri.rawQuery, "list")?.trim().orEmpty()
            if (listId.isBlank()) return false
            val hasVideoId = !extractQueryParam(uri.rawQuery, "v").isNullOrBlank()
            val isPersonalOrMix = listId.startsWith("RD") || listId == "WL" || listId == "LL"
            if (hasVideoId && isPersonalOrMix) return false
            return true
        }
        return path.contains("/playlist", ignoreCase = true)
    }

    private fun extractQueryParam(rawQuery: String?, key: String): String? {
        if (rawQuery.isNullOrBlank()) return null
        for (pair in rawQuery.split('&')) {
            val idx = pair.indexOf('=')
            if (idx > 0 && pair.substring(0, idx) == key) {
                val rawVal = pair.substring(idx + 1)
                return runCatching { URLDecoder.decode(rawVal, "UTF-8") }.getOrDefault(rawVal)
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
        val uri = safeParseUri(url) ?: return false
        val scheme = uri.scheme?.lowercase()
        return (scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank()
    }
}
