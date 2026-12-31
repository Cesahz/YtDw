package com.mediavault.app.player

import com.mediavault.app.data.DiagnosticLogger
import com.mediavault.app.engine.AndroidEngineBridge
import com.mediavault.core.stream.AudioStreamVariant
import com.mediavault.core.stream.InnerTubeStreamParser
import com.mediavault.core.stream.ResolvedMediaStream
import com.mediavault.core.url.UrlExtractor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * Resuelve streams reproducibles sin requerir cuenta ni ejecución de Python cuando es YouTube:
 * 1. Cliente InnerTube IOS_PRODUCER (alta compatibilidad en 2026 sin PO Token).
 * 2. Respaldo VISIONOS (cliente por defecto sin JS de yt-dlp).
 * 3. Respaldo ANDROID, IOS y ANDROID_VR.
 * 4. Último recurso (y ruta directa para TikTok/Twitch/Instagram/SoundCloud): `yt-dlp` con
 *    extracción completa de headers HTTP y soporte HLS/progresivo.
 */
class InnerTubeStreamResolver(
    private val engineBridge: AndroidEngineBridge,
    private val diagnosticLogger: DiagnosticLogger? = null,
    private val languageProvider: () -> String = { "en" }
) {

    private data class ClientProfile(
        val clientName: String,
        val clientVersion: String,
        val clientNameId: String,
        val userAgent: String,
        val extraFieldsJson: String
    )

    private val profiles = listOf(
        ClientProfile(
            clientName = "IOS_PRODUCER",
            clientVersion = "0.147.945",
            clientNameId = "92",
            userAgent = "com.google.ios.youtubeproducer/0.147.945 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
            extraFieldsJson = """"deviceMake": "Apple", "deviceModel": "iPhone16,2", "osName": "iPhone", "osVersion": "18.3.2.22D82""""
        ),
        ClientProfile(
            clientName = "VISIONOS",
            clientVersion = "1.02",
            clientNameId = "101",
            userAgent = "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15",
            extraFieldsJson = """"deviceMake": "Apple", "deviceModel": "RealityDevice17,1", "osName": "visionOS", "osVersion": "26.5.23O471""""
        ),
        ClientProfile(
            clientName = "ANDROID",
            clientVersion = "21.26.364",
            clientNameId = "3",
            userAgent = "com.google.android.youtube/21.26.364 (Linux; U; Android 11) gzip",
            extraFieldsJson = """"androidSdkVersion": 30, "osName": "Android", "osVersion": "11""""
        ),
        ClientProfile(
            clientName = "IOS",
            clientVersion = "21.26.4",
            clientNameId = "5",
            userAgent = "com.google.ios.youtube/21.26.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
            extraFieldsJson = """"deviceMake": "Apple", "deviceModel": "iPhone16,2", "osName": "iPhone", "osVersion": "18.3.2.22D82""""
        ),
        ClientProfile(
            clientName = "ANDROID_VR",
            clientVersion = "1.62.27",
            clientNameId = "28",
            userAgent = "com.google.android.apps.youtube.vr.oculus/1.62.27 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
            extraFieldsJson = """"androidSdkVersion": 32, "deviceMake": "Oculus", "deviceModel": "Quest 3", "osName": "Android", "osVersion": "12L""""
        )
    )

    suspend fun resolve(
        videoId: String,
        originalUrl: String,
        audioOnly: Boolean,
        excludeClients: Set<String> = emptySet()
    ): ResolvedMediaStream? = withContext(Dispatchers.IO) {
        val isYouTube = UrlExtractor.isYouTubeUrl(originalUrl) && YT_ID_REGEX.matches(videoId)
        val failures = ArrayList<String>(profiles.size)
        var fallbackStream: ResolvedMediaStream? = null

        if (isYouTube) {
            val activeLang = languageProvider().takeIf { it == "es" || it == "en" } ?: "en"
            for (profile in profiles) {
                if (profile.clientName in excludeClients) continue
                val (parsed, reason) = try {
                    queryProfile(videoId, profile, activeLang)
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (ex: Throwable) {
                    null to (ex.message?.take(48) ?: ex::class.java.simpleName)
                }
                if (parsed == null || !parsed.isPlayable) {
                    if (reason != null) failures += "${profile.clientName}:$reason"
                    continue
                }

                // Verificar accesibilidad real antes de entregar la URL a ExoPlayer (evita HTTP 403 PO Token)
                val primaryUrl = if (audioOnly) {
                    parsed.bestAudio?.url ?: parsed.muxedFallbackUrl
                } else {
                    parsed.selectVideoVariant(720)?.url ?: parsed.muxedFallbackUrl
                }
                val primaryReachable = primaryUrl != null && isStreamReachable(primaryUrl, parsed.userAgent)

                if (primaryReachable) {
                    val hasAdaptivePair = parsed.videoVariants.isNotEmpty() && parsed.bestAudio != null
                    if (audioOnly && parsed.bestAudio != null) {
                        return@withContext parsed
                    }
                    if (!audioOnly && hasAdaptivePair) {
                        return@withContext parsed
                    }
                    if (fallbackStream == null) {
                        fallbackStream = parsed
                    }
                    continue
                }

                // Si las URLs adaptativas dieron 403, comprobar si el manifiesto HLS funciona
                val hlsUrl = parsed.hlsManifestUrl
                if (!hlsUrl.isNullOrBlank() && isStreamReachable(hlsUrl, parsed.userAgent, isManifest = true)) {
                    val hlsOnly = parsed.copy(
                        videoVariants = emptyList(),
                        bestAudio = null,
                        muxedFallbackUrl = null
                    )
                    if (fallbackStream == null) {
                        fallbackStream = hlsOnly
                    }
                    continue
                }

                failures += "${profile.clientName}:PROBE_403"
            }

            if (fallbackStream != null) {
                return@withContext fallbackStream
            }
        }

        // Respaldo con yt-dlp (y ruta directa para TikTok, Twitch, Instagram, SoundCloud, etc.)
        var usedAudioFallback = audioOnly
        val direct = engineBridge.resolvePlayableStreamWithHeaders(originalUrl, audioOnly = audioOnly)
            ?: if (!audioOnly) {
                usedAudioFallback = true
                engineBridge.resolvePlayableStreamWithHeaders(originalUrl, audioOnly = true)
            } else {
                null
            }

        if (direct != null && direct.url.isNotBlank()) {
            val ua = direct.headers["User-Agent"]
                ?: direct.headers["user-agent"]
                ?: DEFAULT_MOBILE_UA
            return@withContext ResolvedMediaStream(
                videoId = videoId,
                title = null,
                durationSeconds = null,
                userAgent = ua,
                clientName = "YT_DLP",
                videoVariants = emptyList(),
                bestAudio = if (usedAudioFallback && !direct.isHls) {
                    AudioStreamVariant(0, direct.url, "audio/mp4", 128_000L)
                } else null,
                muxedFallbackUrl = if (!usedAudioFallback && !direct.isHls) direct.url else null,
                hlsManifestUrl = if (direct.isHls) direct.url else null,
                httpHeaders = direct.headers
            )
        }

        diagnosticLogger?.log(
            "PREVIEW",
            "Vista previa sin stream reproducible (audioOnly=$audioOnly, youtube=$isYouTube): ${failures.joinToString(", ").ifBlank { "sin respuesta" }}"
        )
        null
    }

    private fun queryProfile(
        videoId: String,
        profile: ClientProfile,
        lang: String
    ): Pair<ResolvedMediaStream?, String?> {
        val endpoint = URL("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
        val payload = """
            {
              "videoId": "$videoId",
              "context": {
                "client": {
                  "clientName": "${profile.clientName}",
                  "clientVersion": "${profile.clientVersion}",
                  "hl": "$lang",
                  "gl": "US",
                  "userAgent": "${profile.userAgent}",
                  ${profile.extraFieldsJson}
                }
              },
              "contentCheckOk": true,
              "racyCheckOk": true
            }
        """.trimIndent()

        val acceptLang = if (lang == "es") "es-ES,es;q=0.9,en;q=0.8" else "en-US,en;q=0.9"
        val conn = (endpoint.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            instanceFollowRedirects = true
            connectTimeout = 5_000
            readTimeout = 7_000
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("User-Agent", profile.userAgent)
            setRequestProperty("X-YouTube-Client-Name", profile.clientNameId)
            setRequestProperty("X-YouTube-Client-Version", profile.clientVersion)
            setRequestProperty("Accept-Language", acceptLang)
        }

        return try {
            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK) {
                return null to "HTTP_$code"
            }
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val parsed = InnerTubeStreamParser.parsePlayerResponse(
                videoId = videoId,
                json = body,
                userAgent = profile.userAgent,
                clientName = profile.clientName
            )
            if (parsed != null) {
                parsed to null
            } else {
                val statusHint = Regex(""""status"\s*:\s*"([A-Z_]+)"""").find(body)?.groupValues?.getOrNull(1)
                    ?: "NO_STREAM"
                null to statusHint
            }
        } finally {
            runCatching { conn.errorStream?.close() }
            conn.disconnect()
        }
    }

    private fun isStreamReachable(
        url: String,
        userAgent: String,
        isManifest: Boolean = false
    ): Boolean {
        val conn = runCatching {
            (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = if (isManifest) "GET" else "GET"
                instanceFollowRedirects = true
                connectTimeout = 3_500
                readTimeout = 3_500
                setRequestProperty("User-Agent", userAgent)
                if (!isManifest) {
                    // Usar rango abierto (bytes=0-) igual que ExoPlayer: los streams bloqueados por PO Token
                    // devuelven 206 para bytes=0-1023 pero 403 para bytes=0-.
                    setRequestProperty("Range", "bytes=0-")
                }
            }
        }.getOrNull() ?: return false

        return try {
            val code = conn.responseCode
            code == HttpURLConnection.HTTP_OK || code == HttpURLConnection.HTTP_PARTIAL
        } catch (_: Exception) {
            false
        } finally {
            runCatching { conn.inputStream?.close() }
            runCatching { conn.errorStream?.close() }
            conn.disconnect()
        }
    }

    companion object {
        private val YT_ID_REGEX = Regex("""^[A-Za-z0-9_-]{11}$""")
        private const val DEFAULT_MOBILE_UA =
            "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 Chrome/131.0.0.0 Mobile Safari/537.36"
    }
}
