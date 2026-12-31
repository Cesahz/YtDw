package com.mediavault.core.stream

import com.mediavault.core.search.CoreJsonParser

data class VideoStreamVariant(
    val itag: Int,
    val height: Int,
    val label: String,
    val url: String,
    val mimeType: String,
    val isH264: Boolean,
    val bitrate: Long
)

data class AudioStreamVariant(
    val itag: Int,
    val url: String,
    val mimeType: String,
    val bitrate: Long
)

data class ResolvedMediaStream(
    val videoId: String,
    val title: String?,
    val durationSeconds: Long?,
    val userAgent: String,
    val clientName: String,
    val videoVariants: List<VideoStreamVariant>,
    val bestAudio: AudioStreamVariant?,
    val muxedFallbackUrl: String?,
    val hlsManifestUrl: String? = null,
    val dashManifestUrl: String? = null,
    val httpHeaders: Map<String, String> = emptyMap()
) {
    val isPlayable: Boolean
        get() = (videoVariants.isNotEmpty() && bestAudio != null) ||
            bestAudio != null ||
            !muxedFallbackUrl.isNullOrBlank() ||
            !hlsManifestUrl.isNullOrBlank() ||
            !dashManifestUrl.isNullOrBlank()

    fun selectVideoVariant(preferredMaxHeight: Int = 720): VideoStreamVariant? {
        if (videoVariants.isEmpty()) return null
        return videoVariants.firstOrNull { it.height == preferredMaxHeight }
            ?: videoVariants.filter { it.height <= preferredMaxHeight }.maxByOrNull { it.height }
            ?: videoVariants.minByOrNull { it.height }
    }
}

/**
 * Parsea respuestas JSON de YouTube InnerTube (`/youtubei/v1/player`) priorizando codecs
 * con aceleración por hardware universal en Android (H.264 `avc1` + AAC `mp4a`) para reproducción
 * fluida en Media3/ExoPlayer mediante `MergingMediaSource`.
 */
object InnerTubeStreamParser {

    fun parsePlayerResponse(
        videoId: String,
        json: String,
        userAgent: String,
        clientName: String
    ): ResolvedMediaStream? {
        if (json.isBlank()) return null
        val root = runCatching { CoreJsonParser(json).parseValue() as? Map<*, *> }.getOrNull() ?: return null

        val playability = root["playabilityStatus"] as? Map<*, *>
        val status = (playability?.get("status") as? String)?.uppercase().orEmpty()
        if (status != "OK") return null

        val videoDetails = root["videoDetails"] as? Map<*, *>
        val title = (videoDetails?.get("title") as? String)?.trim()?.takeIf { it.isNotEmpty() }
        val lengthSec = (videoDetails?.get("lengthSeconds") as? String)?.toLongOrNull()

        val streamingData = root["streamingData"] as? Map<*, *> ?: return null
        val muxedList = (streamingData["formats"] as? List<*>)
            ?.mapNotNull { it as? Map<*, *> }
            .orEmpty()
        val adaptiveList = (streamingData["adaptiveFormats"] as? List<*>)
            ?.mapNotNull { it as? Map<*, *> }
            .orEmpty()

        val muxedFallbackUrl = muxedList
            .mapNotNull { fmt ->
                val url = (fmt["url"] as? String)?.takeIf { it.startsWith("http") } ?: return@mapNotNull null
                val height = (fmt["height"] as? Number)?.toInt() ?: 0
                height to url
            }
            .maxByOrNull { it.first }
            ?.second

        val hlsManifestUrl = (streamingData["hlsManifestUrl"] as? String)
            ?.trim()
            ?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
        val dashManifestUrl = (streamingData["dashManifestUrl"] as? String)
            ?.trim()
            ?.takeIf { it.startsWith("http://") || it.startsWith("https://") }

        // Extraer variantes de video (MP4 H.264 y WebM VP9) priorizando aceleración por hardware:
        // H.264 (avc1) > VP9 (vp9/vp09) > AV1 (av01), y usando el lado corto para que Shorts
        // verticales (720x1280 / 1080x1920) conserven su resolución real sin descartarse.
        val rawVideos = adaptiveList.mapNotNull { fmt ->
            val url = (fmt["url"] as? String)?.takeIf { it.startsWith("http") } ?: return@mapNotNull null
            val mime = (fmt["mimeType"] as? String).orEmpty()
            val isSupportedContainer = mime.startsWith("video/mp4", ignoreCase = true) ||
                mime.startsWith("video/webm", ignoreCase = true)
            if (!isSupportedContainer) return@mapNotNull null
            val width = (fmt["width"] as? Number)?.toInt() ?: 0
            val rawHeight = (fmt["height"] as? Number)?.toInt() ?: return@mapNotNull null
            val nominalHeight = if (width > 0) minOf(width, rawHeight) else rawHeight
            if (nominalHeight < 144 || nominalHeight > 2160) return@mapNotNull null
            val itag = (fmt["itag"] as? Number)?.toInt() ?: 0
            val bitrate = (fmt["bitrate"] as? Number)?.toLong() ?: 0L
            val isH264 = mime.contains("avc1", ignoreCase = true)
            VideoStreamVariant(
                itag = itag,
                height = nominalHeight,
                label = "${nominalHeight}p",
                url = url,
                mimeType = mime,
                isH264 = isH264,
                bitrate = bitrate
            )
        }

        fun codecPriority(variant: VideoStreamVariant): Int = when {
            variant.isH264 -> 3
            variant.mimeType.contains("vp9", ignoreCase = true) ||
                variant.mimeType.contains("vp09", ignoreCase = true) -> 2
            else -> 1
        }

        // Quedarse con la mejor variante por cada resolución (priorizando H.264, luego VP9, luego AV1)
        val bestPerHeight = rawVideos
            .groupBy { it.height }
            .values
            .map { group ->
                group.sortedWith(
                    compareByDescending<VideoStreamVariant> { codecPriority(it) }
                        .thenByDescending { it.bitrate }
                ).first()
            }
            .sortedByDescending { it.height }

        // Extraer mejor pista de audio AAC/M4A priorizando la pista original/predeterminada
        // (evita doblajes automáticos o audiodescripción en videos multidioma).
        data class RankedAudio(
            val variant: AudioStreamVariant,
            val nonDescriptiveScore: Int,
            val defaultTrackScore: Int,
            val nonDrcScore: Int,
            val mp4Score: Int
        )

        val rawAudios = adaptiveList.mapNotNull { fmt ->
            val url = (fmt["url"] as? String)?.takeIf { it.startsWith("http") } ?: return@mapNotNull null
            val mime = (fmt["mimeType"] as? String).orEmpty()
            if (!mime.startsWith("audio/", ignoreCase = true)) return@mapNotNull null
            val itag = (fmt["itag"] as? Number)?.toInt() ?: 0
            val bitrate = (fmt["bitrate"] as? Number)?.toLong() ?: 0L
            val audioTrack = fmt["audioTrack"] as? Map<*, *>
            val trackId = (audioTrack?.get("id") as? String).orEmpty()
            val displayName = (audioTrack?.get("displayName") as? String).orEmpty()
            val isDefault = audioTrack?.get("audioIsDefault") as? Boolean
            val xtags = (fmt["xtags"] as? String).orEmpty()

            val isDescriptive = trackId.contains(".10") ||
                displayName.contains("descriptive", ignoreCase = true) ||
                displayName.contains("descriptiv", ignoreCase = true)
            val isAutoDubbed = displayName.contains("auto-dubbed", ignoreCase = true) ||
                displayName.contains("doblado", ignoreCase = true)
            val defaultScore = when {
                isDefault == true -> 3
                audioTrack == null -> 2
                trackId.endsWith(".4") && !isAutoDubbed -> 2
                !isAutoDubbed -> 1
                else -> 0
            }

            RankedAudio(
                variant = AudioStreamVariant(itag = itag, url = url, mimeType = mime, bitrate = bitrate),
                nonDescriptiveScore = if (isDescriptive) 0 else 1,
                defaultTrackScore = defaultScore,
                nonDrcScore = if (xtags.contains("drc=1", ignoreCase = true)) 0 else 1,
                mp4Score = if (mime.startsWith("audio/mp4", ignoreCase = true)) 1 else 0
            )
        }

        val bestAudio = rawAudios
            .sortedWith(
                compareByDescending<RankedAudio> { it.nonDescriptiveScore }
                    .thenByDescending { it.defaultTrackScore }
                    .thenByDescending { it.nonDrcScore }
                    .thenByDescending { it.mp4Score }
                    .thenByDescending { it.variant.bitrate }
            )
            .firstOrNull()
            ?.variant

        val resolved = ResolvedMediaStream(
            videoId = videoId,
            title = title,
            durationSeconds = lengthSec,
            userAgent = userAgent,
            clientName = clientName,
            videoVariants = bestPerHeight,
            bestAudio = bestAudio,
            muxedFallbackUrl = muxedFallbackUrl,
            hlsManifestUrl = hlsManifestUrl,
            dashManifestUrl = dashManifestUrl
        )
        return resolved.takeIf { it.isPlayable }
    }
}
