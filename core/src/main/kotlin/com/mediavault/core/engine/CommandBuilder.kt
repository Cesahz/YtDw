package com.mediavault.core.engine

import com.mediavault.core.model.AudioFormat
import com.mediavault.core.model.DownloadConfig
import com.mediavault.core.model.MediaMode
import com.mediavault.core.storage.VaultPathPolicy
import com.mediavault.core.url.UrlExtractor

data class EnginePaths(
    val ffmpegDir: String? = null,
    val quickJsBin: String? = null
)

/**
 * Traduce de forma pura y determinista una URL + [DownloadConfig] en la lista exacta
 * de argumentos CLI para yt-dlp.
 */
object CommandBuilder {

    const val PROGRESS_PREFIX = "[MV_PROG]"
    private const val PROGRESS_TEMPLATE =
        "download:$PROGRESS_PREFIX|v2|%(progress.status)s|%(progress._percent_str)s|" +
            "%(progress._speed_str)s|%(progress.eta)s|%(progress.downloaded_bytes)s|" +
            "%(progress.total_bytes)s|%(progress.total_bytes_estimate)s|" +
            "%(info.playlist_index)s|%(info.n_entries)s|%(info.title)s"

    fun build(
        url: String,
        config: DownloadConfig,
        paths: VaultPathPolicy,
        enginePaths: EnginePaths = EnginePaths(),
        bypassArchive: Boolean = false
    ): List<String> {
        require(url.isNotBlank()) { "url no puede estar vacia" }

        val args = ArrayList<String>(36)

        when (config.mode) {
            MediaMode.AUDIO -> {
                val selector = when (config.audioFormat) {
                    AudioFormat.M4A -> "bestaudio[ext=m4a]/bestaudio/best"
                    AudioFormat.OPUS -> "bestaudio[ext=webm]/bestaudio[ext=opus]/bestaudio/best"
                    AudioFormat.MP3 -> "bestaudio/best"
                }
                args += listOf(
                    "-f", selector,
                    "--extract-audio",
                    "--audio-format", config.audioFormat.extension,
                    "--audio-quality", "${config.audioBitrate.kbps}K",
                    "--add-metadata"
                )
            }

            MediaMode.VIDEO -> {
                val h = config.videoQuality.maxHeight
                val selector = if (h == null) {
                    "bestvideo[ext=mp4]+bestaudio[ext=m4a]/bestvideo+bestaudio/best"
                } else {
                    "bestvideo[height<=$h][ext=mp4]+bestaudio[ext=m4a]/" +
                        "bestvideo[height<=$h]+bestaudio/" +
                        "best[height<=$h]/best"
                }
                args += listOf("-f", selector, "--add-metadata", "--merge-output-format", "mp4")
            }
        }

        val clip = config.clipRange
        val isPlaylist = UrlExtractor.isPlaylistUrl(url) && clip == null
        val homeDir = if (clip != null) {
            paths.clipsRoot(config.mode)
        } else {
            paths.mediaRoot(config.mode)
        }
        val fullOutputTemplate = if (clip != null) {
            paths.buildClipOutputTemplate(config.mode, clip.customTitle)
        } else {
            paths.buildOutputTemplate(config.mode, config.customFolder)
        }
        val relativeOutputTemplate = fullOutputTemplate.removePrefix("$homeDir/").ifBlank { fullOutputTemplate }

        // Usa --paths home:<dir> y -P temp:<dir> con plantilla relativa en -o para que yt-dlp
        // respete tempDir sin emitir "WARNING: --paths is ignored" ni usar FUSE para temporales.
        args += listOf(
            "--paths", "home:$homeDir",
            "-P", "temp:${paths.tempDir()}",
            "-o", relativeOutputTemplate,
            "--concurrent-fragments", "4",
            "--retries", "5",
            "--fragment-retries", "5",
            "--no-mtime",
            "--continue",
            "--newline",
            "--progress-template", PROGRESS_TEMPLATE
        )
        // Solo usar --ignore-errors, --sleep-requests y --download-archive en playlists;
        // en videos individuales evita silencios falsos de "Completado" sin archivo en disco.
        if (isPlaylist) {
            args += listOf("--ignore-errors", "--sleep-requests", "1")
        }
        if (clip != null) {
            args += listOf("--download-sections", clip.formatDownloadSection())
            if (clip.exactCut) {
                args += "--force-keyframes-at-cuts"
            }
        }
        if (isPlaylist && !bypassArchive) {
            args += listOf("--download-archive", paths.archiveFile(config.mode), "--no-overwrites")
        } else {
            args += "--force-overwrites"
        }

        if (!enginePaths.ffmpegDir.isNullOrBlank()) {
            args += listOf("--ffmpeg-location", enginePaths.ffmpegDir)
        }

        // QuickJS + EJS remoto solo aplica a desafíos JS de YouTube; omitirlo en Twitch/otras plataformas acelera el inicio
        if (!enginePaths.quickJsBin.isNullOrBlank() && UrlExtractor.isYouTubeUrl(url)) {
            args += listOf(
                "--js-runtimes", "quickjs:${enginePaths.quickJsBin}",
                "--remote-components", "ejs:github"
            )
        }

        if (config.downloadSubtitles && config.subtitleLanguages.isNotEmpty()) {
            args += listOf(
                "--write-subs",
                "--write-auto-subs",
                "--sub-langs", config.subtitleLanguages.joinToString(","),
                "--sub-format", "srt"
            )
        }

        // Complementos opcionales (desactivados por defecto; activables desde Ajustes -> Complementos).
        // Nota: la normalizacion de volumen (loudnorm) se aplica en un paso FFmpeg aislado posterior
        // dentro de AndroidEngineBridge (withPostProcessSlot) para evitar colisiones con -c copy en
        // FFmpegFixupM4a / FFmpegMetadata y garantizar compatibilidad con M4A, MP3 y OPUS.
        if (config.enableSponsorBlock && UrlExtractor.isYouTubeUrl(url)) {
            args += listOf(
                "--sponsorblock-remove",
                "sponsor,intro,outro,selfpromo,music_offtopic"
            )
        }

        args += "--"
        args += url
        return args
    }

    /**
     * Construye los argumentos exactos de FFmpeg para normalizacion de volumen EBU R128 (`loudnorm`)
     * preservando metadatos y recodificando solo la pista de audio en el formato destino.
     */
    fun buildAudioNormalizationArgs(
        ffmpegBinPath: String,
        inputPath: String,
        outputPath: String,
        extension: String,
        bitrateKbps: Int
    ): List<String> {
        val ext = extension.lowercase()
        val codecArgs = when (ext) {
            "mp3" -> listOf("-c:a", "libmp3lame", "-b:a", "${bitrateKbps}k")
            "opus", "ogg" -> listOf("-c:a", "libopus", "-b:a", "${bitrateKbps}k")
            else -> listOf("-c:a", "aac", "-b:a", "${bitrateKbps}k", "-movflags", "+faststart")
        }
        return buildList {
            add(ffmpegBinPath)
            add("-y")
            add("-loglevel")
            add("error")
            add("-i")
            add(inputPath)
            add("-map")
            add("0:a:0")
            add("-map_metadata")
            add("0")
            add("-vn")
            add("-af")
            add("loudnorm=I=-14:TP=-1.5:LRA=11")
            addAll(codecArgs)
            add(outputPath)
        }
    }
}
