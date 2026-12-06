package com.mediavault.app.player

import com.mediavault.app.data.DiagnosticLogger
import com.mediavault.app.engine.AndroidEngineBridge
import com.mediavault.core.stream.AudioStreamVariant
import com.mediavault.core.stream.InnerTubeStreamParser
import com.mediavault.core.stream.ResolvedMediaStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * Resuelve streams reproducibles de YouTube sin requerir cuenta ni ejecución de Python:
 * 1. Cliente InnerTube ANDROID_VR (alta estabilidad sin PO Token).
 * 2. Respaldo cliente TVHTML5_SIMPLY_EMBEDDED_PLAYER (embed sin token).
 * 3. Respaldo cliente ANDROID y cliente IOS.
 * 4. Último recurso: `yt-dlp --get-url` con reintento automático de clientes alternativos.
 */
class InnerTubeStreamResolver(
    private val engineBridge: AndroidEngineBridge,
    private val diagnosticLogger: DiagnosticLogger? = null
) {

    private data class ClientProfile(
        val clientName: String,
        val clientVersion: String,
        val userAgent: String,
        val extraFieldsJson: String,
        val includeThirdPartyEmbed: Boolean = false
    )

    private val profiles = listOf(
        ClientProfile(
            clientName = "ANDROID_VR",
            clientVersion = "1.62.27",
            userAgent = "com.google.android.apps.youtube.vr.oculus/1.62.27 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
            extraFieldsJson = """"androidSdkVersion": 32, "deviceMake": "Oculus", "deviceModel": "Quest 3", "osName": "Android", "osVersion": "12L""""
        ),
        ClientProfile(
            clientName = "TVHTML5_SIMPLY_EMBEDDED_PLAYER",
            clientVersion = "2.0",
            userAgent = "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version",
            extraFieldsJson = """"clientScreen": "EMBED"""",
            includeThirdPartyEmbed = true
        ),
        ClientProfile(
            clientName = "ANDROID",
            clientVersion = "20.10.38",
            userAgent = "com.google.android.youtube/20.10.38 (Linux; U; Android 15) gzip",
            extraFieldsJson = """"androidSdkVersion": 35"""
        ),
        ClientProfile(
            clientName = "IOS",
            clientVersion = "20.10.4",
            userAgent = "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
            extraFieldsJson = """"deviceModel": "iPhone16,2", "osName": "iPhone", "osVersion": "18.3.2.22D82""""
        )
    )

    suspend fun resolve(videoId: String, originalUrl: String, audioOnly: Boolean): ResolvedMediaStream? =
        withContext(Dispatchers.IO) {
            val failures = ArrayList<String>(profiles.size)
            var fallbackMuxedOnly: ResolvedMediaStream? = null
            for (profile in profiles) {
                val (parsed, reason) = runCatching { queryProfile(videoId, profile) }
                    .getOrElse { ex -> null to (ex.message?.take(48) ?: ex::class.java.simpleName) }
                if (parsed != null && parsed.isPlayable) {
                    val hasHdAdaptive = parsed.videoVariants.any { it.height >= 720 } && parsed.bestAudio != null
                    if (audioOnly || hasHdAdaptive) {
                        return@withContext parsed
                    }
                    if (fallbackMuxedOnly == null ||
                        (parsed.videoVariants.maxOfOrNull { it.height } ?: 0) >
                        (fallbackMuxedOnly.videoVariants.maxOfOrNull { it.height } ?: 0)
                    ) {
                        fallbackMuxedOnly = parsed
                    }
                    continue
                }
                if (reason != null) {
                    failures += "${profile.clientName}:$reason"
                }
            }
            if (fallbackMuxedOnly != null) {
                return@withContext fallbackMuxedOnly
            }

            // Último respaldo con yt-dlp si todos los perfiles InnerTube fallan
            val fallbackUrl = engineBridge.resolvePlayableStream(originalUrl, audioOnly = audioOnly)
                ?: if (!audioOnly) engineBridge.resolvePlayableStream(originalUrl, audioOnly = true) else null
            if (!fallbackUrl.isNullOrBlank()) {
                return@withContext ResolvedMediaStream(
                    videoId = videoId,
                    title = null,
                    durationSeconds = null,
                    userAgent = "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 Chrome/131.0.0.0 Mobile Safari/537.36",
                    clientName = "YT_DLP",
                    videoVariants = emptyList(),
                    bestAudio = if (audioOnly) {
                        AudioStreamVariant(0, fallbackUrl, "audio/mp4", 128_000L)
                    } else null,
                    muxedFallbackUrl = if (!audioOnly) fallbackUrl else null
                )
            }
            diagnosticLogger?.log(
                "PREVIEW",
                "Vista previa sin stream reproducible (audioOnly=$audioOnly): ${failures.joinToString(", ").ifBlank { "sin respuesta" }}"
            )
            null
        }

    private fun queryProfile(videoId: String, profile: ClientProfile): Pair<ResolvedMediaStream?, String?> {
        val endpoint = URL("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
        val thirdPartyBlock = if (profile.includeThirdPartyEmbed) {
            """,
                "thirdParty": {
                  "embedUrl": "https://www.youtube.com/"
                }"""
        } else {
            ""
        }
        val payload = """
            {
              "videoId": "$videoId",
              "context": {
                "client": {
                  "clientName": "${profile.clientName}",
                  "clientVersion": "${profile.clientVersion}",
                  "hl": "es",
                  "gl": "US",
                  "userAgent": "${profile.userAgent}",
                  ${profile.extraFieldsJson}
                }$thirdPartyBlock
              },
              "contentCheckOk": true,
              "racyCheckOk": true
            }
        """.trimIndent()

        val conn = (endpoint.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            instanceFollowRedirects = true
            connectTimeout = 5_000
            readTimeout = 7_000
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("User-Agent", profile.userAgent)
            setRequestProperty("Accept-Language", "es-ES,es;q=0.9,en;q=0.8")
        }

        return try {
            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK) {
                runCatching { conn.errorStream?.close() }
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
}
