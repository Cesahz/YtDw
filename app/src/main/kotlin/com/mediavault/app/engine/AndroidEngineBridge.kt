package com.mediavault.app.engine

import android.content.Context
import com.mediavault.app.data.VaultLibraryRepository
import com.mediavault.core.engine.CommandBuilder
import com.mediavault.core.engine.EnginePaths
import com.mediavault.core.engine.ProgressEvent
import com.mediavault.core.engine.ProgressParser
import com.mediavault.core.model.MediaMode
import com.mediavault.core.queue.DownloadExecutor
import com.mediavault.core.queue.DownloadTask
import com.mediavault.core.repair.MediaMuxer
import com.mediavault.core.repair.RepairSummary
import com.mediavault.core.repair.SplitMediaRepairer
import com.mediavault.core.storage.VaultPathPolicy
import com.mediavault.core.update.AtomicEngineUpdater
import com.mediavault.core.update.BinaryDownloader
import com.mediavault.core.update.UpdateResult
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

enum class EnginePhase {
    UNINITIALIZED,
    INITIALIZING,
    READY,
    UPDATING,
    ERROR
}

data class EngineState(
    val phase: EnginePhase = EnginePhase.UNINITIALIZED,
    val ytdlpVersion: String = "--",
    val ffmpegReady: Boolean = false,
    val quickJsReady: Boolean = false,
    val lastMessage: String? = null
)

class AndroidEngineBridge(
    private val context: Context,
    private val policy: VaultPathPolicy,
    private val libraryRepo: VaultLibraryRepository
) : DownloadExecutor {

    private val initMutex = Mutex()
    private val _state = MutableStateFlow(EngineState())
    val state: StateFlow<EngineState> = _state.asStateFlow()

    suspend fun ensureInitialized(): Boolean = initMutex.withLock {
        if (_state.value.phase == EnginePhase.READY) return true
        _state.value = _state.value.copy(phase = EnginePhase.INITIALIZING, lastMessage = "Inicializando motor...")

        return withContext(Dispatchers.IO) {
            try {
                libraryRepo.ensureBaseDirectories()
                YoutubeDL.getInstance().init(context)
                FFmpeg.getInstance().init(context)

                val ver = resolveYtDlpVersion()
                val qjsExists = findQuickJsBinary() != null
                _state.value = EngineState(
                    phase = EnginePhase.READY,
                    ytdlpVersion = ver,
                    ffmpegReady = true,
                    quickJsReady = qjsExists,
                    lastMessage = "Motor listo"
                )
                true
            } catch (ex: Exception) {
                _state.value = _state.value.copy(
                    phase = EnginePhase.ERROR,
                    lastMessage = "Error inicializando motor: ${ex.message}"
                )
                false
            }
        }
    }

    /**
     * Actualiza yt-dlp:
     * 1. Intenta primero el actualizador integrado de youtubedl-android (canal STABLE).
     * 2. Si falla (ej. HTTP 403 por rate-limit de GitHub API en red movil), ejecuta
     *    AtomicEngineUpdater contra /releases/latest/download/ con SHA-256 y rollback.
     */
    suspend fun updateYtDlp(nightly: Boolean = false): UpdateResult = withContext(Dispatchers.IO) {
        if (!ensureInitialized()) {
            return@withContext UpdateResult.Failed("Motor no inicializado")
        }
        _state.value = _state.value.copy(phase = EnginePhase.UPDATING, lastMessage = "Actualizando yt-dlp...")

        val channel = if (nightly) YoutubeDL.UpdateChannel._NIGHTLY else YoutubeDL.UpdateChannel._STABLE
        val nativeAttempt = runCatching {
            YoutubeDL.getInstance().updateYoutubeDL(context, channel)
            resolveYtDlpVersion()
        }

        if (nativeAttempt.isSuccess) {
            val ver = nativeAttempt.getOrThrow()
            _state.value = _state.value.copy(
                phase = EnginePhase.READY,
                ytdlpVersion = ver,
                lastMessage = "yt-dlp actualizado ($ver)"
            )
            return@withContext UpdateResult.Updated(ver)
        }

        // Fallback directo sin API rate-limited usando AtomicEngineUpdater de :core
        val targetBin = File(context.noBackupFilesDir, "youtubedl-android/yt-dlp/yt-dlp")
        val updater = AtomicEngineUpdater(
            downloader = HttpBinaryDownloader(),
            smokeTester = {
                runCatching { YoutubeDL.getInstance().version(context) }.getOrNull()
            }
        )
        val fallbackResult = updater.update(targetBin)
        when (fallbackResult) {
            is UpdateResult.Updated -> {
                _state.value = _state.value.copy(
                    phase = EnginePhase.READY,
                    ytdlpVersion = fallbackResult.version,
                    lastMessage = "yt-dlp actualizado (${fallbackResult.version})"
                )
            }
            is UpdateResult.Failed -> {
                _state.value = _state.value.copy(
                    phase = EnginePhase.READY,
                    lastMessage = "Update fallo: ${fallbackResult.reason}"
                )
            }
        }
        fallbackResult
    }

    override suspend fun execute(
        task: DownloadTask,
        onProgress: (ProgressEvent) -> Unit,
        withPostProcessSlot: suspend (suspend () -> Unit) -> Unit
    ) {
        if (!ensureInitialized()) {
            throw IllegalStateException(_state.value.lastMessage ?: "Motor no disponible")
        }

        withContext(Dispatchers.IO) {
            val qjsBin = findQuickJsBinary()?.absolutePath
            val fullArgs = CommandBuilder.build(
                url = task.url,
                config = task.config,
                paths = policy,
                enginePaths = EnginePaths(ffmpegDir = null, quickJsBin = qjsBin)
            )

            // YoutubeDLRequest recibe la URL aparte; omitimos el "--", url final de CommandBuilder
            val optionsOnly = fullArgs.dropLast(2)
            val request = YoutubeDLRequest(task.url)
            var i = 0
            while (i < optionsOnly.size) {
                val token = optionsOnly[i]
                if (token.startsWith("-") && i + 1 < optionsOnly.size && !optionsOnly[i + 1].startsWith("-")) {
                    request.addOption(token, optionsOnly[i + 1])
                    i += 2
                } else {
                    request.addOption(token)
                    i += 1
                }
            }

            try {
                YoutubeDL.getInstance().execute(request, task.id) { progress, etaInSeconds, line ->
                    val parsed = ProgressParser.parse(line)
                    if (parsed != ProgressEvent.Ignored) {
                        onProgress(parsed)
                    } else if (progress >= 0f) {
                        onProgress(
                            ProgressEvent.Downloading(
                                percent = progress.coerceIn(0f, 100f),
                                speedLabel = "--",
                                etaSeconds = etaInSeconds.takeIf { it >= 0L },
                                playlistIndex = null,
                                playlistTotal = null,
                                title = task.title
                            )
                        )
                    }
                }

                // Post-paso liviano: refrescar .m3u8 y MediaStore para que el reproductor vea las pistas
                withPostProcessSlot {
                    if (task.config.mode == MediaMode.AUDIO && task.config.generateM3u8ForAudio) {
                        libraryRepo.rebuildAllAudioPlaylists()
                    }
                    val targetRoot = File(policy.mediaRoot(task.config.mode))
                    if (targetRoot.isDirectory) {
                        targetRoot.listFiles()?.filter { it.isDirectory }?.forEach { libraryRepo.scanFolder(it) }
                    }
                }
            } catch (cancel: CancellationException) {
                runCatching { YoutubeDL.getInstance().destroyProcessById(task.id) }
                throw cancel
            }
        }
    }

    suspend fun repairSplitVideos(): RepairSummary = withContext(Dispatchers.IO) {
        ensureInitialized()
        val ffmpegBin = File(context.applicationInfo.nativeLibraryDir, "libffmpeg.so")
        val muxer = MediaMuxer { videoFile, audioFile, outputFile ->
            if (!ffmpegBin.isFile) return@MediaMuxer "libffmpeg.so no encontrado"
            val proc = ProcessBuilder(
                ffmpegBin.absolutePath,
                "-y",
                "-loglevel", "error",
                "-i", videoFile.absolutePath,
                "-i", audioFile.absolutePath,
                "-c", "copy",
                outputFile.absolutePath
            ).redirectErrorStream(true).start()
            val out = proc.inputStream.bufferedReader().readText().trim()
            val code = proc.waitFor()
            if (code == 0) null else out.ifBlank { "FFmpeg exit $code" }
        }
        val summary = SplitMediaRepairer(muxer).repair(File(policy.mediaRoot(MediaMode.VIDEO)))
        if (summary.mergedCount > 0) {
            File(policy.mediaRoot(MediaMode.VIDEO)).listFiles()
                ?.filter { it.isDirectory }
                ?.forEach { libraryRepo.scanFolder(it) }
        }
        summary
    }

    private fun resolveYtDlpVersion(): String {
        val primary = runCatching { YoutubeDL.getInstance().version(context) }
            .getOrNull()
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
        if (primary != null) return primary

        val secondary = runCatching { YoutubeDL.getInstance().versionName(context) }
            .getOrNull()
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
        if (secondary != null) return secondary

        val fallback = runCatching {
            val req = YoutubeDLRequest(emptyList()).apply { addOption("--version") }
            YoutubeDL.getInstance().execute(req).out.trim().lineSequence().firstOrNull()?.trim()
        }.getOrNull()?.takeIf { it.isNotEmpty() }
        return fallback ?: "Integrada"
    }

    private fun findQuickJsBinary(): File? {
        val nativeLib = File(context.applicationInfo.nativeLibraryDir, "libqjs.so")
        if (nativeLib.isFile) return nativeLib
        val extracted = File(context.noBackupFilesDir, "youtubedl-android/packages/quickjs/bin/qjs")
        if (extracted.isFile) return extracted
        return null
    }

    private class HttpBinaryDownloader : BinaryDownloader {
        override fun downloadToFile(url: String, destFile: File): Boolean {
            return runCatching {
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    connectTimeout = 15_000
                    readTimeout = 30_000
                }
                if (conn.responseCode != HttpURLConnection.HTTP_OK) return false
                conn.inputStream.use { input ->
                    FileOutputStream(destFile).use { output ->
                        input.copyTo(output, bufferSize = 16 * 1024)
                    }
                }
                true
            }.getOrDefault(false)
        }

        override fun downloadText(url: String): String? {
            return runCatching {
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    connectTimeout = 15_000
                    readTimeout = 15_000
                }
                if (conn.responseCode != HttpURLConnection.HTTP_OK) return null
                conn.inputStream.bufferedReader().use { it.readText() }
            }.getOrNull()
        }
    }
}
