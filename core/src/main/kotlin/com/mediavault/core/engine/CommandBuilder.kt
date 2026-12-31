package com.mediavault.core.engine

import com.mediavault.core.model.AudioFormat
import com.mediavault.core.model.ClipRange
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
        val optionPairs = buildOptionPairs(
            url = url,
            config = config,
            paths = paths,
            enginePaths = enginePaths,
            bypassArchive = bypassArchive
        )
        val args = ArrayList<String>(optionPairs.size * 2 + 2)
        for ((flag, value) in optionPairs) {
            args += flag
            if (value != null) {
                args += value
            }
        }
        args += "--"
        args += url
        return args
    }

    /**
     * Construye opciones estructuradas `(flag, valor?)` sin depender de re-parseo por prefijo `-`,
     * evitando que carpetas, clips o títulos remotos que inicien con `-` sean tratados como flags.
     */
    fun buildOptionPairs(
        url: String,
        config: DownloadConfig,
        paths: VaultPathPolicy,
        enginePaths: EnginePaths = EnginePaths(),
        bypassArchive: Boolean = false,
        stagingOutputDir: String? = null,
        stagingBaseName: String? = null
    ): List<Pair<String, String?>> {
        val trimmedUrl = url.trim()
        require(trimmedUrl.isNotBlank()) { "url no puede estar vacia" }
        require(trimmedUrl.startsWith("http://", ignoreCase = true) || trimmedUrl.startsWith("https://", ignoreCase = true)) {
            "url debe usar esquema http/https"
        }

        val options = ArrayList<Pair<String, String?>>(24)

        when (config.mode) {
            MediaMode.AUDIO -> {
                val selector = when (config.audioFormat) {
                    AudioFormat.M4A -> "bestaudio[ext=m4a]/bestaudio/best"
                    AudioFormat.OPUS -> "bestaudio[ext=webm]/bestaudio[ext=opus]/bestaudio/best"
                    AudioFormat.MP3 -> "bestaudio/best"
                }
                options += "-f" to selector
                options += "--extract-audio" to null
                options += "--audio-format" to config.audioFormat.extension
                options += "--audio-quality" to "${config.audioBitrate.kbps}K"
                options += "--add-metadata" to null
            }

            MediaMode.VIDEO -> {
                val h = config.videoQuality.maxHeight
                val selector = if (h == null) {
                    // Prioriza codecs con decodificación por hardware (VP9/H.264) sobre AV1 en 4K60
                    "bestvideo[vcodec!^=av01]+bestaudio[ext=m4a]/" +
                        "bestvideo[vcodec!^=av01]+bestaudio/" +
                        "bestvideo[ext=mp4]+bestaudio[ext=m4a]/" +
                        "bestvideo+bestaudio/best"
                } else {
                    "bestvideo[height<=$h][ext=mp4][vcodec^=avc1]+bestaudio[ext=m4a]/" +
                        "bestvideo[width<=$h][height>$h][ext=mp4][vcodec^=avc1]+bestaudio[ext=m4a]/" +
                        "bestvideo[height<=$h][vcodec!^=av01]+bestaudio[ext=m4a]/" +
                        "bestvideo[width<=$h][height>$h][vcodec!^=av01]+bestaudio[ext=m4a]/" +
                        "bestvideo[height<=$h][ext=mp4]+bestaudio[ext=m4a]/" +
                        "bestvideo[width<=$h][height>$h][ext=mp4]+bestaudio[ext=m4a]/" +
                        "bestvideo[height<=$h]+bestaudio/" +
                        "bestvideo[width<=$h][height>$h]+bestaudio/" +
                        "best[height<=$h]/best"
                }
                options += "-f" to selector
                options += "--add-metadata" to null
                options += "--merge-output-format" to "mp4"
            }
        }

        val clip = config.clipRange
        val useStaging = !stagingOutputDir.isNullOrBlank() && !stagingBaseName.isNullOrBlank()
        val isPlaylist = !useStaging && UrlExtractor.isPlaylistUrl(trimmedUrl) && clip == null
        val homeDir = when {
            useStaging -> stagingOutputDir!!
            clip != null -> paths.clipsRoot(config.mode)
            else -> paths.mediaRoot(config.mode)
        }
        val tempDir = if (useStaging) stagingOutputDir!! else paths.tempDir()
        val relativeOutputTemplate = if (useStaging) {
            val safeStageName = stagingBaseName!!.trim().removePrefix("-")
            "$safeStageName.%(ext)s"
        } else {
            val fullOutputTemplate = if (clip != null) {
                val rangeTag = "${ClipRange.formatShortTimestamp(clip.startSeconds).replace(':', '-')}-${ClipRange.formatShortTimestamp(clip.endSeconds).replace(':', '-')}"
                paths.buildClipOutputTemplate(config.mode, clip.customTitle, rangeTag = rangeTag)
            } else {
                paths.buildOutputTemplate(config.mode, config.customFolder)
            }
            val rawRelativeTemplate = fullOutputTemplate.removePrefix("$homeDir/").ifBlank { fullOutputTemplate }
            if (rawRelativeTemplate.startsWith("-")) {
                "./$rawRelativeTemplate"
            } else {
                rawRelativeTemplate
            }
        }

        // Usa --paths home:<dir> y -P temp:<dir> con plantilla relativa en -o para que yt-dlp
        // respete tempDir sin emitir "WARNING: --paths is ignored" ni usar FUSE para temporales.
        options += "--paths" to "home:$homeDir"
        options += "-P" to "temp:$tempDir"
        options += "-o" to relativeOutputTemplate
        if (useStaging) {
            options += "--no-playlist" to null
        }
        options += "--concurrent-fragments" to "4"
        options += "--retries" to "5"
        options += "--fragment-retries" to "5"
        options += "--no-mtime" to null
        if (clip == null) {
            options += "--continue" to null
        }
        options += "--newline" to null
        options += "--progress-template" to PROGRESS_TEMPLATE
        options += "--progress-template" to YtDlpOutputParser.POSTPROCESS_TEMPLATE

        if (isPlaylist) {
            options += "--ignore-errors" to null
            options += "--sleep-requests" to "1"
        }
        if (clip != null) {
            options += "--download-sections" to clip.formatDownloadSection()
            if (clip.exactCut) {
                options += "--force-keyframes-at-cuts" to null
                options += "--downloader-args" to "ffmpeg:-threads 2"
            }
        }
        if (isPlaylist && !bypassArchive) {
            options += "--download-archive" to paths.archiveFile(config.mode)
            options += "--no-overwrites" to null
        } else {
            options += "--force-overwrites" to null
        }

        if (!enginePaths.ffmpegDir.isNullOrBlank()) {
            options += "--ffmpeg-location" to enginePaths.ffmpegDir
        }

        if (!enginePaths.quickJsBin.isNullOrBlank() && UrlExtractor.isYouTubeUrl(trimmedUrl)) {
            options += "--js-runtimes" to "quickjs:${enginePaths.quickJsBin}"
            options += "--remote-components" to "ejs:github"
        }

        if (config.downloadSubtitles && config.subtitleLanguages.isNotEmpty()) {
            options += "--write-subs" to null
            options += "--write-auto-subs" to null
            options += "--sub-langs" to config.subtitleLanguages.joinToString(",")
            options += "--sub-format" to "srt"
        }

        if (config.enableSponsorBlock && UrlExtractor.isYouTubeUrl(trimmedUrl)) {
            options += "--sponsorblock-remove" to "sponsor,intro,outro,selfpromo,music_offtopic"
        }

        return options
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
        val preservesEmbeddedArt = ext != "opus" && ext != "ogg"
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
            if (preservesEmbeddedArt) {
                add("-map")
                add("0:v?")
                add("-c:v")
                add("copy")
            } else {
                add("-vn")
            }
            add("-map_metadata")
            add("0")
            add("-af")
            add("loudnorm=I=-14:TP=-1.5:LRA=11")
            addAll(codecArgs)
            add(outputPath)
        }
    }
}
