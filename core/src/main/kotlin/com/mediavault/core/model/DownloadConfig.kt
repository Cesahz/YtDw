package com.mediavault.core.model

enum class MediaMode {
    VIDEO,
    AUDIO
}

enum class VideoQuality(val maxHeight: Int?) {
    P360(360),
    P480(480),
    P720(720),
    P1080(1080),
    BEST(null)
}

enum class AudioFormat(val extension: String, val requiresTranscode: Boolean) {
    /** Remux rápido sin recodificar (eficiente para playlists largas en dispositivos móviles). */
    M4A("m4a", requiresTranscode = false),
    /** Menor peso sin recodificar en la mayoria de pistas de YouTube. */
    OPUS("opus", requiresTranscode = false),
    /** Compatibilidad universal; exige recodificacion CPU via FFmpeg. */
    MP3("mp3", requiresTranscode = true)
}

enum class AudioBitrate(val kbps: Int) {
    K128(128),
    K192(192),
    K320(320)
}

/**
 * Configuracion inmutable de una descarga o sesion.
 *
 * Invariantes fisicas para dispositivos moviles:
 * - [workers] acotado a 1..2 para evitar saturacion I/O flash y thermal throttling.
 * - [customFolder] opcional: si es null, las playlists usan su titulo sanitizado
 *   y los enlaces sueltos caen en "sueltos".
 */
data class DownloadConfig(
    val mode: MediaMode = MediaMode.AUDIO,
    val videoQuality: VideoQuality = VideoQuality.P720,
    val audioFormat: AudioFormat = AudioFormat.M4A,
    val audioBitrate: AudioBitrate = AudioBitrate.K192,
    val downloadSubtitles: Boolean = false,
    val subtitleLanguages: List<String> = listOf("es", "en"),
    val workers: Int = 1,
    val customFolder: String? = null,
    val generateM3u8ForAudio: Boolean = true,
    val clipRange: ClipRange? = null,
    val enableSponsorBlock: Boolean = false,
    val enableAudioNormalization: Boolean = false
) {
    init {
        require(workers in MIN_WORKERS..MAX_WORKERS) {
            "workers debe estar entre $MIN_WORKERS y $MAX_WORKERS para evitar contencion I/O en movil (recibido: $workers)"
        }
        require(subtitleLanguages.all { it.isNotBlank() }) {
            "subtitleLanguages no puede contener codigos vacios"
        }
    }

    companion object {
        const val MIN_WORKERS = 1
        const val MAX_WORKERS = 4
    }
}
