package com.mediavault.app.engine

import android.content.Context
import com.mediavault.app.BuildConfig
import com.mediavault.app.data.DiagnosticLogger
import com.mediavault.app.data.DownloadedMediaDao
import com.mediavault.app.data.DownloadedMediaEntity
import com.mediavault.app.data.LocalCoverArtStore
import com.mediavault.app.data.VaultLibraryRepository
import com.mediavault.core.engine.CommandBuilder
import com.mediavault.core.engine.EngineDiagnostics
import com.mediavault.core.engine.EnginePaths
import com.mediavault.core.engine.ProgressEvent
import com.mediavault.core.engine.ProgressParser
import com.mediavault.core.engine.YtDlpOutputParser
import com.mediavault.core.model.ClipRange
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
import com.mediavault.core.url.UrlExtractor
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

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

data class DirectClipHint(
    val streamUrl: String,
    val userAgent: String? = null,
    val sourceTitle: String,
    val videoId: String? = null,
    val thumbnailUrl: String? = null,
    val createdAtMs: Long = System.currentTimeMillis()
)

data class ResolvedDirectStream(
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val isHls: Boolean = false
)

class AndroidEngineBridge(
    private val context: Context,
    private val policy: VaultPathPolicy,
    private val libraryRepo: VaultLibraryRepository,
    private val downloadedMediaDao: DownloadedMediaDao? = null,
    private val coverArtStore: LocalCoverArtStore? = null,
    private val diagnosticLogger: DiagnosticLogger? = null,
    private val onVerifiedYtDlpVersion: ((String) -> Unit)? = null,
    private val cachedYtDlpVersionProvider: (() -> String?)? = null
) : DownloadExecutor {

    private val initMutex = Mutex()
    private val updateMutex = Mutex()
    private val cancelledExecutionIds = ConcurrentHashMap.newKeySet<String>()
    private val pendingDirectClipHints = ConcurrentHashMap<String, DirectClipHint>()
    private val stagedSwapFilesByTaskId = ConcurrentHashMap<String, String>()
    @Volatile
    private var preferYouTubeAltClientsUntilMs: Long = 0L
    private val _state = MutableStateFlow(EngineState())
    val state: StateFlow<EngineState> = _state.asStateFlow()

    fun consumeStagedSwapFile(taskId: String): File? =
        stagedSwapFilesByTaskId.remove(taskId)?.let { File(it) }

    fun registerDirectClipHint(
        url: String,
        mode: MediaMode,
        clipRange: ClipRange,
        hint: DirectClipHint
    ) {
        val now = System.currentTimeMillis()
        pendingDirectClipHints.entries.removeIf { now - it.value.createdAtMs > DIRECT_CLIP_HINT_TTL_MS }
        pendingDirectClipHints[clipHintKey(url, mode, clipRange)] = hint
    }

    private fun clipHintKey(url: String, mode: MediaMode, clipRange: ClipRange): String {
        val normalizedId = UrlExtractor.extractYouTubeVideoId(url) ?: url.trim().lowercase()
        return "$normalizedId|${mode.name}|${clipRange.startSeconds}-${clipRange.endSeconds}"
    }

    /**
     * Mata de forma inmediata el subproceso nativo yt-dlp/ffmpeg asociado a [executionId].
     * Usar `executionId` (`taskId#attempt`) garantiza que cancelar un intento viejo nunca
     * mate un reintento inmediato de la misma tarea.
     */
    fun cancelTaskProcess(executionId: String) {
        cancelledExecutionIds.add(executionId)
        val destroyed = runCatching { YoutubeDL.getInstance().destroyProcessById(executionId) }.getOrDefault(false)
        diagnosticLogger?.log("DOWNLOAD", "Cancelación inmediata de $executionId (proceso detenido=$destroyed)")
    }

    suspend fun ensureInitialized(): Boolean = initMutex.withLock {
        if (_state.value.phase == EnginePhase.READY) return true
        _state.value = _state.value.copy(phase = EnginePhase.INITIALIZING, lastMessage = "Inicializando motor...")

        return withContext(Dispatchers.IO) {
            try {
                libraryRepo.ensureBaseDirectories()
                YoutubeDL.getInstance().init(context)
                FFmpeg.getInstance().init(context)

                val ver = readCachedYtDlpVersion()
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
     * Actualiza yt-dlp de forma confiable:
     * 1. Intenta el actualizador integrado de youtubedl-android.
     * 2. Verifica la versión REAL del binario ejecutando `--version` (evitando falsos positivos de caché).
     * 3. Si falla (ej. rate-limit HTTP 403) o el binario sigue antiguo, ejecuta AtomicEngineUpdater
     *    directamente contra `/releases/latest/download/` con verificación SHA-256 y rollback.
     */
    suspend fun updateYtDlp(nightly: Boolean = false): UpdateResult = updateMutex.withLock {
        withContext(Dispatchers.IO) {
            if (!ensureInitialized()) {
                return@withContext UpdateResult.Failed("Motor no inicializado")
            }
            _state.value = _state.value.copy(phase = EnginePhase.UPDATING, lastMessage = "Actualizando yt-dlp...")

            val channel = if (nightly) YoutubeDL.UpdateChannel._NIGHTLY else YoutubeDL.UpdateChannel._STABLE
            val nativeStatus = runCatching {
                YoutubeDL.getInstance().updateYoutubeDL(context, channel)
            }.getOrNull()

            val versionAfterNative = resolveYtDlpVersion()
            val needsDirectDownload = nightly ||
                nativeStatus == null ||
                (nativeStatus == YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE &&
                    EngineDiagnostics.isVersionOutdated(versionAfterNative)) ||
                EngineDiagnostics.isVersionOutdated(versionAfterNative)

            if (!needsDirectDownload) {
                onVerifiedYtDlpVersion?.invoke(versionAfterNative)
                val msg = if (nativeStatus == YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE) {
                    "yt-dlp ya está actualizado ($versionAfterNative)"
                } else {
                    "yt-dlp actualizado ($versionAfterNative)"
                }
                _state.value = _state.value.copy(
                    phase = EnginePhase.READY,
                    ytdlpVersion = versionAfterNative,
                    lastMessage = msg
                )
                return@withContext UpdateResult.Updated(versionAfterNative)
            }

            // Descarga directa sin límite de API GitHub con validación SHA-256 y rollback atómico
            val binaryUrl = if (nightly) {
                "https://github.com/yt-dlp/yt-dlp-nightly-builds/releases/latest/download/yt-dlp"
            } else {
                AtomicEngineUpdater.DEFAULT_BINARY_URL
            }
            val checksumsUrl = if (nightly) {
                "https://github.com/yt-dlp/yt-dlp-nightly-builds/releases/latest/download/SHA2-256SUMS"
            } else {
                AtomicEngineUpdater.DEFAULT_CHECKSUMS_URL
            }

            val targetBin = File(context.noBackupFilesDir, "youtubedl-android/yt-dlp/yt-dlp")
            val updater = AtomicEngineUpdater(
                downloader = HttpBinaryDownloader(),
                smokeTester = { candidate ->
                    verifyYtDlpCandidate(candidate)
                },
                binaryUrl = binaryUrl,
                checksumsUrl = checksumsUrl
            )
            when (val fallbackResult = updater.update(targetBin)) {
                is UpdateResult.Updated -> {
                    val actualVer = resolveYtDlpVersion()
                    onVerifiedYtDlpVersion?.invoke(actualVer)
                    _state.value = _state.value.copy(
                        phase = EnginePhase.READY,
                        ytdlpVersion = actualVer,
                        lastMessage = "yt-dlp actualizado ($actualVer)"
                    )
                    UpdateResult.Updated(actualVer)
                }
                is UpdateResult.Failed -> {
                    _state.value = _state.value.copy(
                        phase = EnginePhase.READY,
                        ytdlpVersion = versionAfterNative,
                        lastMessage = "No se pudo actualizar: ${fallbackResult.reason}"
                    )
                    fallbackResult
                }
            }
        }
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
            val execId = task.executionId
            cancelledExecutionIds.remove(execId)
            val startedAt = System.currentTimeMillis()
            val qjsBin = findQuickJsBinary()?.absolutePath
            val isVersionSwap = !task.replaceTargetPath.isNullOrBlank()
            val swapStagingDir = if (isVersionSwap) {
                File(policy.tempDir(), "swap_${task.id.take(12)}").apply { mkdirs() }
            } else {
                null
            }
            val swapBaseName = if (isVersionSwap) "track_${task.id.take(8)}" else null
            val isPlaylist = !isVersionSwap && UrlExtractor.isPlaylistUrl(task.url) && task.config.clipRange == null

            val clipRange = task.config.clipRange
            if (clipRange != null && task.config.mode == MediaMode.AUDIO && !clipRange.exactCut) {
                val hint = pendingDirectClipHints.remove(clipHintKey(task.url, task.config.mode, clipRange))
                if (hint != null && System.currentTimeMillis() - hint.createdAtMs <= DIRECT_CLIP_HINT_TTL_MS) {
                    onProgress(ProgressEvent.Stage("Recortando clip de audio..."))
                    var directSucceeded = false
                    withPostProcessSlot {
                        val directResult = trimDirectStreamToClip(
                            streamUrl = hint.streamUrl,
                            mode = task.config.mode,
                            clipRange = clipRange,
                            sourceTitle = hint.sourceTitle.ifBlank { task.title.ifBlank { "Clip" } },
                            originalUrl = task.url,
                            sourceVideoId = hint.videoId,
                            thumbnailUrl = hint.thumbnailUrl ?: task.thumbnailUrl,
                            userAgent = hint.userAgent,
                            audioFormatExt = task.config.audioFormat.extension,
                            audioBitrateKbps = task.config.audioBitrate.kbps,
                            timeoutMs = maxOf(25_000L, clipRange.durationSeconds * 1_500L)
                        )
                        if (execId in cancelledExecutionIds) {
                            throw CancellationException("Cancelado por el usuario")
                        }
                        if (directResult.isSuccess) {
                            directSucceeded = true
                            onProgress(ProgressEvent.Stage("Clip guardado en Bóveda"))
                        }
                    }
                    if (directSucceeded) return@withContext
                    onProgress(ProgressEvent.Stage("Descargando segmento con yt-dlp..."))
                }
            }

            fun buildYoutubeDlRequest(useYouTubeAltClients: Boolean): YoutubeDLRequest {
                // Mantener QuickJS habilitado incluso con clientes alternativos (mweb / tv lo necesitan)
                val effectivePaths = EnginePaths(
                    ffmpegDir = null,
                    quickJsBin = qjsBin
                )
                val optionPairs = CommandBuilder.buildOptionPairs(
                    url = task.url,
                    config = task.config,
                    paths = policy,
                    enginePaths = effectivePaths,
                    bypassArchive = task.bypassArchive || useYouTubeAltClients || isVersionSwap,
                    stagingOutputDir = swapStagingDir?.absolutePath,
                    stagingBaseName = swapBaseName
                )
                return YoutubeDLRequest(task.url).apply {
                    for ((flag, value) in optionPairs) {
                        if (value != null) {
                            addOption(flag, value)
                        } else {
                            addOption(flag)
                        }
                    }
                    if (useYouTubeAltClients) {
                        addOption("--extractor-args", "youtube:player_client=$YOUTUBE_ALT_CLIENTS")
                        if (!isPlaylist) {
                            addOption("--sleep-requests", "1")
                        }
                    }
                }
            }

            var capturedOutputPath: String? = null
            var capturedLiveTitle: String = task.title

            fun runYoutubeDl(request: YoutubeDLRequest) {
                var inPostProcessing = false
                YoutubeDL.getInstance().execute(request, execId) { progress, etaInSeconds, line ->
                    if (execId in cancelledExecutionIds) return@execute
                    YtDlpOutputParser.extractOutputPath(line)?.let { capturedOutputPath = it }
                    val parsed = ProgressParser.parse(line)
                    if (parsed is ProgressEvent.PostProcessing) {
                        inPostProcessing = true
                    } else if (parsed is ProgressEvent.Downloading && parsed.title.isNotBlank()) {
                        capturedLiveTitle = parsed.title
                    }
                    if (parsed != ProgressEvent.Ignored) {
                        onProgress(parsed)
                    } else if (!inPostProcessing && progress > 0f && line.startsWith("[download]")) {
                        onProgress(
                            ProgressEvent.Downloading(
                                percent = progress.coerceIn(0f, 100f),
                                speedLabel = "--",
                                etaSeconds = etaInSeconds.takeIf { it >= 0L },
                                playlistIndex = null,
                                playlistTotal = null,
                                title = capturedLiveTitle
                            )
                        )
                    }
                }
            }

            val isYouTubeTask = UrlExtractor.isYouTubeUrl(task.url)
            val startWithAltClients = isYouTubeTask && System.currentTimeMillis() < preferYouTubeAltClientsUntilMs

            try {
                try {
                    runYoutubeDl(buildYoutubeDlRequest(useYouTubeAltClients = startWithAltClients))
                } catch (firstErr: Throwable) {
                    if (execId in cancelledExecutionIds || firstErr is CancellationException) {
                        throw firstErr
                    }
                    when {
                        EngineDiagnostics.isTransientNetworkError(firstErr.message) -> {
                            diagnosticLogger?.log(
                                "DOWNLOAD",
                                "Micro-corte de red/DNS detectado; reintentando en 3 s (${firstErr.message?.take(120)})"
                            )
                            onProgress(ProgressEvent.Stage("Reconectando tras corte de red..."))
                            delay(3_000L)
                            if (execId in cancelledExecutionIds) {
                                throw CancellationException("Cancelado por el usuario")
                            }
                            capturedOutputPath = null
                            try {
                                runYoutubeDl(buildYoutubeDlRequest(useYouTubeAltClients = startWithAltClients))
                            } catch (secondErr: Throwable) {
                                if (isYouTubeTask && !startWithAltClients &&
                                    EngineDiagnostics.isYouTubeBotOrRateLimitError(secondErr.message)
                                ) {
                                    preferYouTubeAltClientsUntilMs = System.currentTimeMillis() + ALT_CLIENTS_CACHE_TTL_MS
                                    onProgress(ProgressEvent.Stage("Reintentando con cliente alternativo..."))
                                    capturedOutputPath = null
                                    runYoutubeDl(buildYoutubeDlRequest(useYouTubeAltClients = true))
                                } else {
                                    throw secondErr
                                }
                            }
                        }

                        isYouTubeTask && !startWithAltClients &&
                            EngineDiagnostics.isYouTubeBotOrRateLimitError(firstErr.message) -> {
                            preferYouTubeAltClientsUntilMs = System.currentTimeMillis() + ALT_CLIENTS_CACHE_TTL_MS
                            diagnosticLogger?.log(
                                "DOWNLOAD",
                                "YouTube 403/429/bot detectado; esperando 2 s y reintentando con clientes $YOUTUBE_ALT_CLIENTS"
                            )
                            onProgress(ProgressEvent.Stage("Reintentando con cliente alternativo..."))
                            delay(2_000L)
                            if (execId in cancelledExecutionIds) {
                                throw CancellationException("Cancelado por el usuario")
                            }
                            capturedOutputPath = null
                            runYoutubeDl(buildYoutubeDlRequest(useYouTubeAltClients = true))
                        }

                        isYouTubeTask && startWithAltClients -> {
                            preferYouTubeAltClientsUntilMs = 0L
                            diagnosticLogger?.log(
                                "DOWNLOAD",
                                "Cliente alternativo de YouTube falló; probando cliente estándar (${firstErr.message?.take(120)})"
                            )
                            onProgress(ProgressEvent.Stage("Reintentando con cliente estándar..."))
                            capturedOutputPath = null
                            runYoutubeDl(buildYoutubeDlRequest(useYouTubeAltClients = false))
                        }

                        else -> throw firstErr
                    }
                }
                if (execId in cancelledExecutionIds) {
                    throw CancellationException("Cancelado por el usuario")
                }

                // Post-paso liviano: verificar archivo real, normalizar audio opcional, refrescar .m3u8, MediaStore e índice de duplicados
                withPostProcessSlot {
                    val videoId = UrlExtractor.extractYouTubeVideoId(task.url)
                    if (isVersionSwap && swapStagingDir != null) {
                        val stagedFile = capturedOutputPath?.let { File(it) }
                            ?.takeIf { it.isFile && it.length() > 0L }
                            ?: swapStagingDir.listFiles()
                                ?.filter { f ->
                                    f.isFile &&
                                        f.length() > 0L &&
                                        libraryRepo.isMediaFile(f, task.config.mode)
                                }
                                ?.maxByOrNull { it.lastModified() }
                        if (stagedFile == null) {
                            diagnosticLogger?.log(
                                "DOWNLOAD",
                                "Reemplazo de versión terminó sin archivo verificable (captured=$capturedOutputPath)"
                            )
                            throw IllegalStateException("No se generó la nueva versión. Tu canción original sigue intacta.")
                        }
                        if (task.config.mode == MediaMode.AUDIO && task.config.enableAudioNormalization) {
                            onProgress(ProgressEvent.PostProcessing("Normalizando volumen..."))
                            normalizeAudioFileSafe(stagedFile, task.config.audioBitrate.kbps)
                        }
                        if (videoId != null) {
                            coverArtStore?.saveCoverForVideoId(videoId, task.thumbnailUrl)
                        }
                        stagedSwapFilesByTaskId[task.id] = stagedFile.absolutePath
                        return@withPostProcessSlot
                    }
                    val isClip = task.config.clipRange != null
                    val targetFolder = if (isClip) VaultPathPolicy.CLIPS_FOLDER_NAME else task.config.customFolder
                    val indexId = videoId ?: "ext_${task.url.hashCode().toUInt().toString(16)}"
                    val homeDir = if (isClip) policy.clipsRoot(task.config.mode) else policy.mediaRoot(task.config.mode)
                    val directCapturedFile = capturedOutputPath?.let { rawPath ->
                        File(rawPath).takeIf { it.isFile && it.length() > 0L }
                            ?: YtDlpOutputParser.remapTempPathToHome(rawPath, policy.tempDir(), homeDir)
                                ?.let { File(it) }
                                ?.takeIf { it.isFile && it.length() > 0L }
                    }
                    val claimedByOthers = if (directCapturedFile == null) {
                        runCatching {
                            downloadedMediaDao?.getAll()
                                ?.filter { it.videoId != indexId }
                                ?.map { it.filePath }
                                ?.toSet()
                                .orEmpty()
                        }.getOrDefault(emptySet())
                    } else {
                        emptySet()
                    }
                    val resolvedTitleHint = task.config.clipRange?.customTitle?.takeIf { it.isNotBlank() }
                        ?: capturedLiveTitle.takeIf { it.isNotBlank() }
                        ?: task.title.takeIf { it.isNotBlank() }
                    val outputFile = directCapturedFile
                        ?: libraryRepo.findMostRecentFile(
                            mode = task.config.mode,
                            folderName = targetFolder,
                            sinceMillis = startedAt,
                            expectedTitle = resolvedTitleHint,
                            excludePaths = claimedByOthers
                        )

                    if (outputFile == null && !isPlaylist) {
                        diagnosticLogger?.log(
                            "DOWNLOAD",
                            "Descarga terminó sin archivo verificable en disco (captured=$capturedOutputPath, mode=${task.config.mode})"
                        )
                        throw IllegalStateException("No se generó el archivo descargado en Bóveda. Intenta de nuevo.")
                    }

                    if (outputFile != null &&
                        task.config.mode == MediaMode.AUDIO &&
                        task.config.enableAudioNormalization
                    ) {
                        onProgress(ProgressEvent.PostProcessing("Normalizando volumen..."))
                        normalizeAudioFileSafe(outputFile, task.config.audioBitrate.kbps)
                    }

                    val destinationDir = outputFile?.parentFile
                        ?: targetFolder?.takeIf { it.isNotBlank() }?.let { File(policy.mediaRoot(task.config.mode), it) }
                    if (task.config.mode == MediaMode.AUDIO && task.config.generateM3u8ForAudio) {
                        if (destinationDir != null && destinationDir.isDirectory) {
                            libraryRepo.rebuildM3u8(destinationDir)
                        } else {
                            libraryRepo.rebuildAllAudioPlaylists()
                        }
                    }
                    if (isPlaylist && destinationDir != null && destinationDir.isDirectory) {
                        libraryRepo.scanFolder(destinationDir)
                    } else if (outputFile == null && destinationDir != null && destinationDir.isDirectory) {
                        libraryRepo.scanFolder(destinationDir)
                    }

                    if (videoId != null) {
                        coverArtStore?.saveCoverForVideoId(videoId, task.thumbnailUrl)
                    } else if (!task.thumbnailUrl.isNullOrBlank()) {
                        val genericKey = "ext_${task.url.hashCode().toUInt().toString(16)}"
                        coverArtStore?.saveCoverFromUrl(genericKey, task.thumbnailUrl)
                    }
                    if (outputFile != null && !isPlaylist) {
                        libraryRepo.scanFiles(listOf(outputFile.absolutePath))
                        downloadedMediaDao?.deleteConflictingPathOwners(outputFile.absolutePath, indexId)
                        downloadedMediaDao?.upsert(
                            DownloadedMediaEntity(
                                videoId = indexId,
                                mode = task.config.mode.name,
                                isClip = isClip,
                                title = task.config.clipRange?.customTitle?.takeIf { it.isNotBlank() }
                                    ?: capturedLiveTitle.ifBlank { task.title.ifBlank { outputFile.nameWithoutExtension } },
                                folderName = if (isClip) {
                                    VaultPathPolicy.CLIPS_FOLDER_NAME
                                } else {
                                    outputFile.parentFile?.name
                                        ?: task.config.customFolder
                                        ?: policy.singlesFolderName
                                },
                                filePath = outputFile.absolutePath,
                                updatedAtMillis = System.currentTimeMillis()
                            )
                        )
                    }
                }
            } catch (cancel: CancellationException) {
                cancelledExecutionIds.add(execId)
                stagedSwapFilesByTaskId.remove(task.id)
                swapStagingDir?.let { runCatching { it.deleteRecursively() } }
                runCatching { YoutubeDL.getInstance().destroyProcessById(execId) }
                throw cancel
            } catch (err: Throwable) {
                stagedSwapFilesByTaskId.remove(task.id)
                swapStagingDir?.let { runCatching { it.deleteRecursively() } }
                if (execId in cancelledExecutionIds) {
                    throw CancellationException("Cancelado por el usuario")
                }
                diagnosticLogger?.log("DOWNLOAD", "Fallo descarga (${task.config.mode}): ${err.message}", err)
                val twitchHint = UrlExtractor.detectTwitchNotice(task.url, err.message)
                if (twitchHint != null) {
                    throw IllegalStateException(twitchHint, err)
                }
                throw err
            } finally {
                cancelledExecutionIds.remove(execId)
            }
        }
    }

    /**
     * Resuelve una URL directa de streaming reproducible para ExoPlayer preservando headers HTTP
     * y detección de HLS (`.m3u8`). Soporta cancelación real del subproceso `yt-dlp`.
     */
    suspend fun resolvePlayableStreamWithHeaders(
        url: String,
        audioOnly: Boolean
    ): ResolvedDirectStream? = withContext(Dispatchers.IO) {
        if (!ensureInitialized()) return@withContext null
        val qjsBin = findQuickJsBinary()?.absolutePath
        val formatSelector = if (audioOnly) {
            "bestaudio[ext=m4a][protocol!^=m3u8]/bestaudio[ext=mp4][protocol!^=m3u8]/bestaudio[protocol!^=m3u8]/bestaudio/best"
        } else {
            "best[height<=720][ext=mp4][acodec!=none][vcodec!=none][protocol!^=m3u8]/" +
                "best[ext=mp4][acodec!=none][vcodec!=none][protocol!^=m3u8]/" +
                "best[acodec!=none][vcodec!=none]/best"
        }

        suspend fun attempt(useAltClients: Boolean): Result<ResolvedDirectStream?> {
            val processId = "resolve_${System.nanoTime()}"
            return try {
                val res = runCatching {
                    val request = YoutubeDLRequest(url).apply {
                        addOption("--no-playlist")
                        addOption("--no-warnings")
                        addOption("-f", formatSelector)
                        addOption("--print", "%(url)s")
                        addOption("--print", "%(protocol)s")
                        addOption("--print", "%(http_headers)j")
                        if (useAltClients) {
                            addOption("--extractor-args", "youtube:player_client=$YOUTUBE_ALT_CLIENTS")
                        }
                        if (!qjsBin.isNullOrBlank() && UrlExtractor.isYouTubeUrl(url)) {
                            addOption("--js-runtimes", "quickjs:$qjsBin")
                            addOption("--remote-components", "ejs:github")
                        }
                    }
                    val response = YoutubeDL.getInstance().execute(request, processId)
                    val lines = response.out.lineSequence().map { it.trim() }.toList()
                    val streamUrl = lines.firstOrNull { it.startsWith("http://") || it.startsWith("https://") }
                        ?: return@runCatching null
                    val urlIdx = lines.indexOf(streamUrl)
                    val protocol = lines.getOrNull(urlIdx + 1).orEmpty().lowercase()
                    val headersRaw = lines.getOrNull(urlIdx + 2).orEmpty()
                    val headers = parseJsonHeaders(headersRaw)
                    val isHls = protocol.contains("m3u8") || streamUrl.contains(".m3u8", ignoreCase = true)
                    ResolvedDirectStream(url = streamUrl, headers = headers, isHls = isHls)
                }
                res
            } catch (cancel: CancellationException) {
                runCatching { YoutubeDL.getInstance().destroyProcessById(processId) }
                throw cancel
            }
        }

        val isYouTube = UrlExtractor.isYouTubeUrl(url)
        val startAlt = isYouTube && System.currentTimeMillis() < preferYouTubeAltClientsUntilMs
        val first = attempt(useAltClients = startAlt)
        val firstStream = first.getOrNull()
        if (firstStream != null) {
            if (isYouTube && startAlt) {
                // OK con cliente alternativo
            }
            return@withContext firstStream
        }

        if (isYouTube) {
            val second = attempt(useAltClients = !startAlt)
            val secondStream = second.getOrNull()
            if (secondStream != null) {
                preferYouTubeAltClientsUntilMs = if (!startAlt) {
                    System.currentTimeMillis() + ALT_CLIENTS_CACHE_TTL_MS
                } else {
                    0L
                }
                return@withContext secondStream
            }
            val errMsg = second.exceptionOrNull()?.message ?: first.exceptionOrNull()?.message ?: "sin URL"
            diagnosticLogger?.log("PREVIEW", "Fallback yt-dlp falló (audioOnly=$audioOnly): ${errMsg.take(180)}")
        }
        null
    }

    /**
     * Compatibilidad directa para callers que solo necesitan la URL del stream.
     */
    suspend fun resolvePlayableStream(url: String, audioOnly: Boolean): String? =
        resolvePlayableStreamWithHeaders(url, audioOnly)?.url

    private fun parseJsonHeaders(raw: String): Map<String, String> {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) return emptyMap()
        return runCatching {
            val obj = org.json.JSONObject(trimmed)
            val map = LinkedHashMap<String, String>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val value = obj.optString(key, "").trim()
                if (value.isNotEmpty()) map[key] = value
            }
            map
        }.getOrDefault(emptyMap())
    }

    /**
     * Recorta localmente un audio o video de Bóveda usando `libffmpeg.so` y guarda el resultado en
     * `clips/audio/` o `clips/video/`. Solo descarta el original si [keepOriginal] es `false` y el
     * clip resultante se escribió completo (> 0 bytes).
     */
    suspend fun trimLocalMediaFile(
        sourcePath: String,
        mode: MediaMode,
        clipRange: ClipRange,
        keepOriginal: Boolean = true,
        sourceVideoId: String? = null
    ): Result<File> = withContext(Dispatchers.IO) {
        ensureInitialized()
        val src = File(sourcePath)
        if (!src.isFile) {
            diagnosticLogger?.log("CLIP_TRIM", "Archivo original no encontrado para recortar")
            return@withContext Result.failure(IllegalArgumentException("Archivo original no encontrado"))
        }
        val ffmpegBin = File(context.applicationInfo.nativeLibraryDir, "libffmpeg.so")
        if (!ffmpegBin.isFile) {
            diagnosticLogger?.log("CLIP_TRIM", "Binario libffmpeg.so no disponible en nativeLibraryDir")
            return@withContext Result.failure(IllegalStateException("FFmpeg no disponible"))
        }

        val clipsDir = File(policy.clipsRoot(mode)).apply { mkdirs() }
        val ext = src.extension.ifBlank { if (mode == MediaMode.AUDIO) "m4a" else "mp4" }
        val rawTitle = clipRange.customTitle?.takeIf { it.isNotBlank() }
            ?: "${src.nameWithoutExtension} (${ClipRange.formatShortTimestamp(clipRange.startSeconds).replace(':', '-')}-${ClipRange.formatShortTimestamp(clipRange.endSeconds).replace(':', '-')})"
        val safeTitle = VaultPathPolicy.sanitizeFolderName(rawTitle) ?: "clip_${System.currentTimeMillis()}"

        var outFile = File(clipsDir, "$safeTitle.$ext")
        var suffix = 2
        while (outFile.exists()) {
            outFile = File(clipsDir, "${safeTitle}_$suffix.$ext")
            suffix++
        }

        val startArg = ClipRange.formatTimestamp(clipRange.startSeconds)
        val durationArg = clipRange.durationSeconds.toString()

        val fastArgs = listOf(
            ffmpegBin.absolutePath, "-y", "-loglevel", "error",
            "-ss", startArg, "-i", src.absolutePath,
            "-t", durationArg, "-c", "copy",
            outFile.absolutePath
        )

        val exactArgs = if (mode == MediaMode.AUDIO) {
            val audioCodec = when (ext.lowercase()) {
                "mp3" -> listOf("-c:a", "libmp3lame", "-b:a", "192k")
                "opus", "ogg" -> listOf("-c:a", "libopus", "-b:a", "160k")
                else -> listOf("-c:a", "aac", "-b:a", "192k", "-movflags", "+faststart")
            }
            buildList {
                add(ffmpegBin.absolutePath)
                add("-y")
                add("-loglevel")
                add("error")
                add("-i")
                add(src.absolutePath)
                add("-ss")
                add(startArg)
                add("-t")
                add(durationArg)
                addAll(audioCodec)
                add(outFile.absolutePath)
            }
        } else {
            listOf(
                ffmpegBin.absolutePath, "-y", "-loglevel", "error",
                "-i", src.absolutePath, "-ss", startArg, "-t", durationArg,
                "-c:v", "libx264", "-preset", "veryfast", "-crf", "22", "-threads", "2",
                "-c:a", "aac", "-b:a", "160k", "-movflags", "+faststart",
                outFile.absolutePath
            )
        }

        val (code, errOut) = if (clipRange.exactCut) {
            val first = runFfmpegCancellable(exactArgs)
            if (first.first == 0 && outFile.isFile && outFile.length() > 0L) first else runFfmpegCancellable(fastArgs)
        } else {
            runFfmpegCancellable(fastArgs)
        }

        if (code != 0 || !outFile.isFile || outFile.length() == 0L) {
            outFile.delete()
            val msg = errOut.ifBlank { "FFmpeg exit $code" }
            diagnosticLogger?.log("CLIP_TRIM", "Error recortando archivo local: $msg")
            return@withContext Result.failure(IllegalStateException(msg))
        }

        libraryRepo.scanFiles(listOf(outFile.absolutePath))
        if (!sourceVideoId.isNullOrBlank()) {
            downloadedMediaDao?.upsert(
                DownloadedMediaEntity(
                    videoId = sourceVideoId,
                    mode = mode.name,
                    isClip = true,
                    title = outFile.nameWithoutExtension,
                    folderName = VaultPathPolicy.CLIPS_FOLDER_NAME,
                    filePath = outFile.absolutePath,
                    updatedAtMillis = System.currentTimeMillis()
                )
            )
        }
        if (!keepOriginal && src.absolutePath != outFile.absolutePath) {
            src.delete()
            downloadedMediaDao?.deleteByPath(src.absolutePath)
        }
        Result.success(outFile)
    }

    /**
     * Recorta directamente un fragmento desde la URL de stream ya activa en el reproductor
     * usando `libffmpeg.so` (HTTP Range seek con `-ss` antes de `-i`). Evita recargar la página
     * de YouTube y elimina los errores HTTP 429 / verificación anti-bot al recortar desde el reproductor.
     */
    suspend fun trimDirectStreamToClip(
        streamUrl: String,
        mode: MediaMode,
        clipRange: ClipRange,
        sourceTitle: String,
        originalUrl: String? = null,
        sourceVideoId: String? = null,
        thumbnailUrl: String? = null,
        userAgent: String? = null,
        audioFormatExt: String = "m4a",
        audioBitrateKbps: Int = 192,
        timeoutMs: Long = maxOf(25_000L, clipRange.durationSeconds * 1_500L)
    ): Result<File> = withContext(Dispatchers.IO) {
        ensureInitialized()
        if (!streamUrl.startsWith("http://") && !streamUrl.startsWith("https://")) {
            return@withContext Result.failure(IllegalArgumentException("Stream no HTTP"))
        }
        val ffmpegBin = File(context.applicationInfo.nativeLibraryDir, "libffmpeg.so")
        if (!ffmpegBin.isFile) {
            diagnosticLogger?.log("CLIP_STREAM", "libffmpeg.so no disponible; usando fallback yt-dlp")
            return@withContext Result.failure(IllegalStateException("FFmpeg no disponible"))
        }

        val clipsDir = File(policy.clipsRoot(mode)).apply { mkdirs() }
        val ext = if (mode == MediaMode.AUDIO) audioFormatExt.lowercase().ifBlank { "m4a" } else "mp4"
        val rawTitle = clipRange.customTitle?.takeIf { it.isNotBlank() }
            ?: "$sourceTitle (${ClipRange.formatShortTimestamp(clipRange.startSeconds).replace(':', '-')}-${ClipRange.formatShortTimestamp(clipRange.endSeconds).replace(':', '-')})"
        val safeTitle = VaultPathPolicy.sanitizeFolderName(rawTitle) ?: "clip_${System.currentTimeMillis()}"

        var outFile = File(clipsDir, "$safeTitle.$ext")
        var suffix = 2
        while (outFile.exists()) {
            outFile = File(clipsDir, "${safeTitle}_$suffix.$ext")
            suffix++
        }

        val startArg = ClipRange.formatTimestamp(clipRange.startSeconds)
        val durationArg = clipRange.durationSeconds.toString()

        val httpHeaderArgs = buildList {
            add("-rw_timeout")
            add("10000000")
            userAgent?.trim()?.takeIf { it.isNotEmpty() }?.let { ua ->
                add("-user_agent")
                add(ua)
            }
        }

        val primaryArgs = if (mode == MediaMode.AUDIO) {
            val codecArgs = when (ext) {
                "mp3" -> listOf("-c:a", "libmp3lame", "-b:a", "${audioBitrateKbps}k")
                "opus", "ogg" -> listOf("-c:a", "libopus", "-b:a", "${audioBitrateKbps}k")
                else -> listOf("-c:a", "aac", "-b:a", "${audioBitrateKbps}k", "-movflags", "+faststart")
            }
            buildList {
                add(ffmpegBin.absolutePath)
                add("-y")
                add("-loglevel")
                add("error")
                addAll(httpHeaderArgs)
                add("-ss")
                add(startArg)
                add("-i")
                add(streamUrl)
                add("-t")
                add(durationArg)
                add("-vn")
                addAll(codecArgs)
                add(outFile.absolutePath)
            }
        } else {
            buildList {
                add(ffmpegBin.absolutePath)
                add("-y")
                add("-loglevel")
                add("error")
                addAll(httpHeaderArgs)
                add("-ss")
                add(startArg)
                add("-i")
                add(streamUrl)
                add("-t")
                add(durationArg)
                add("-c")
                add("copy")
                add("-movflags")
                add("+faststart")
                add(outFile.absolutePath)
            }
        }

        val runRes = runCatching { runFfmpegCancellable(primaryArgs, timeoutMs = timeoutMs) }
        val (code, errOut) = runRes.getOrElse { ex ->
            if (ex is CancellationException) throw ex
            outFile.delete()
            val msg = ex.message ?: "Error ejecutando FFmpeg en stream"
            diagnosticLogger?.log("CLIP_STREAM", "Fallback a yt-dlp para clip online: $msg")
            return@withContext Result.failure(ex)
        }
        if (code != 0 || !outFile.isFile || outFile.length() < 1024L) {
            outFile.delete()
            val msg = errOut.ifBlank { "FFmpeg stream trim exit $code" }
            diagnosticLogger?.log("CLIP_STREAM", "Fallback a yt-dlp para clip online: $msg")
            return@withContext Result.failure(IllegalStateException(msg))
        }

        libraryRepo.scanFiles(listOf(outFile.absolutePath))
        val videoId = sourceVideoId ?: originalUrl?.let { UrlExtractor.extractYouTubeVideoId(it) }
        if (videoId != null) {
            coverArtStore?.saveCoverForVideoId(videoId, thumbnailUrl)
        } else if (!thumbnailUrl.isNullOrBlank() && !originalUrl.isNullOrBlank()) {
            val genericKey = "ext_${originalUrl.hashCode().toUInt().toString(16)}"
            coverArtStore?.saveCoverFromUrl(genericKey, thumbnailUrl)
        }
        val indexId = videoId ?: originalUrl?.let { "ext_${it.hashCode().toUInt().toString(16)}" }
        if (indexId != null) {
            downloadedMediaDao?.upsert(
                DownloadedMediaEntity(
                    videoId = indexId,
                    mode = mode.name,
                    isClip = true,
                    title = outFile.nameWithoutExtension,
                    folderName = VaultPathPolicy.CLIPS_FOLDER_NAME,
                    filePath = outFile.absolutePath,
                    updatedAtMillis = System.currentTimeMillis()
                )
            )
        }
        Result.success(outFile)
    }

    suspend fun repairSplitVideos(): RepairSummary = withContext(Dispatchers.IO) {
        ensureInitialized()
        val ffmpegBin = File(context.applicationInfo.nativeLibraryDir, "libffmpeg.so")
        val repairCtx = currentCoroutineContext()
        val muxer = MediaMuxer { videoFile, audioFile, outputFile ->
            if (!ffmpegBin.isFile) return@MediaMuxer "libffmpeg.so no encontrado"
            val (code, out) = runFfmpegProcess(
                args = listOf(
                    ffmpegBin.absolutePath,
                    "-y",
                    "-loglevel", "error",
                    "-i", videoFile.absolutePath,
                    "-i", audioFile.absolutePath,
                    "-c", "copy",
                    outputFile.absolutePath
                ),
                timeoutMs = 10 * 60_000L,
                isCancelled = { !repairCtx.isActive }
            )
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

    /**
     * Configura `LD_LIBRARY_PATH` con las librerías compartidas extraídas de `libffmpeg.zip.so`
     * (libavdevice, libavcodec, libavfilter, etc.) y `nativeLibraryDir` antes de ejecutar `libffmpeg.so`.
     */
    private fun buildFfmpegProcessBuilder(args: List<String>): ProcessBuilder {
        val pb = ProcessBuilder(args)
        val env = pb.environment()
        val ffmpegUsrLib = File(context.noBackupFilesDir, "youtubedl-android/packages/ffmpeg/usr/lib")
        val pythonUsrLib = File(context.noBackupFilesDir, "youtubedl-android/packages/python/usr/lib")
        val candidates = buildList {
            if (ffmpegUsrLib.isDirectory) add(ffmpegUsrLib.absolutePath)
            if (pythonUsrLib.isDirectory) add(pythonUsrLib.absolutePath)
            val nativeDir = context.applicationInfo.nativeLibraryDir
            if (!nativeDir.isNullOrBlank()) add(nativeDir)
            env["LD_LIBRARY_PATH"]?.takeIf { it.isNotBlank() }?.let { add(it) }
        }.distinct()
        if (candidates.isNotEmpty()) {
            env["LD_LIBRARY_PATH"] = candidates.joinToString(File.pathSeparator)
        }
        return pb
    }

    private suspend fun runFfmpegCancellable(
        args: List<String>,
        timeoutMs: Long = 10 * 60_000L
    ): Pair<Int, String> {
        val ctx = currentCoroutineContext()
        return runFfmpegProcess(args, timeoutMs) { !ctx.isActive }
    }

    private fun runFfmpegProcess(
        args: List<String>,
        timeoutMs: Long,
        isCancelled: () -> Boolean = { Thread.currentThread().isInterrupted }
    ): Pair<Int, String> {
        val proc = buildFfmpegProcessBuilder(args).redirectErrorStream(true).start()
        val outputBuffer = StringBuilder()
        val readerThread = Thread({
            runCatching {
                proc.inputStream.bufferedReader().use { reader ->
                    val chunk = CharArray(2048)
                    while (true) {
                        val count = reader.read(chunk)
                        if (count <= 0) break
                        if (outputBuffer.length < 16_384) {
                            outputBuffer.append(chunk, 0, count)
                        }
                    }
                }
            }
        }, "ytdw-ffmpeg-out").apply {
            isDaemon = true
            start()
        }
        return try {
            val deadlineNs = System.nanoTime() + timeoutMs * 1_000_000L
            while (proc.isAlive) {
                if (isCancelled()) {
                    proc.destroyForcibly()
                    throw CancellationException("Proceso FFmpeg cancelado")
                }
                if (System.nanoTime() >= deadlineNs) {
                    proc.destroyForcibly()
                    throw IllegalStateException("FFmpeg excedió el tiempo límite")
                }
                proc.waitFor(150L, TimeUnit.MILLISECONDS)
            }
            readerThread.join(1_000L)
            proc.exitValue() to outputBuffer.toString().trim()
        } finally {
            if (proc.isAlive) {
                proc.destroyForcibly()
            }
            runCatching { proc.inputStream.close() }
            runCatching { proc.outputStream.close() }
            runCatching { proc.errorStream.close() }
        }
    }

    /**
     * Aplica normalización de volumen EBU R128 (`loudnorm`) en un archivo temporal dentro de `cacheDir`
     * interno y reemplaza el archivo final solo si FFmpeg finaliza con éxito. Nunca corrompe la descarga.
     */
    private suspend fun normalizeAudioFileSafe(outputFile: File, bitrateKbps: Int) {
        val ffmpegBin = File(context.applicationInfo.nativeLibraryDir, "libffmpeg.so")
        if (!ffmpegBin.isFile || !outputFile.isFile) return
        val ext = outputFile.extension.ifBlank { "m4a" }.lowercase()
        val parentDir = outputFile.parentFile ?: return
        val tmpOut = File(parentDir, ".norm_${System.nanoTime()}.$ext")
        try {
            val args = CommandBuilder.buildAudioNormalizationArgs(
                ffmpegBinPath = ffmpegBin.absolutePath,
                inputPath = outputFile.absolutePath,
                outputPath = tmpOut.absolutePath,
                extension = ext,
                bitrateKbps = bitrateKbps
            )
            val (code, errOut) = runFfmpegCancellable(args)
            if (code == 0 && tmpOut.isFile && tmpOut.length() > 1024L) {
                if (!tmpOut.renameTo(outputFile)) {
                    val backup = File(parentDir, ".norm_bak_${System.nanoTime()}.$ext")
                    if (outputFile.renameTo(backup)) {
                        if (tmpOut.renameTo(outputFile)) {
                            backup.delete()
                        } else {
                            backup.renameTo(outputFile)
                        }
                    }
                }
            } else {
                diagnosticLogger?.log(
                    "AUDIO_NORM",
                    "Normalización omitida para ${outputFile.name} (exit=$code): ${errOut.take(220)}"
                )
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (ex: Throwable) {
            diagnosticLogger?.log("AUDIO_NORM", "No se pudo normalizar ${outputFile.name}: ${ex.message}", ex)
        } finally {
            runCatching { if (tmpOut.exists()) tmpOut.delete() }
        }
    }

    private fun readCachedYtDlpVersion(): String {
        val persisted = cachedYtDlpVersionProvider?.invoke()?.trim()?.takeIf { it.isNotEmpty() }
        if (persisted != null && !EngineDiagnostics.isVersionOutdated(persisted, maxAgeDays = 3650L)) {
            return persisted
        }
        val primary = runCatching { YoutubeDL.getInstance().version(context) }
            .getOrNull()
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
        if (primary != null) return primary

        val secondary = runCatching { YoutubeDL.getInstance().versionName(context) }
            .getOrNull()
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
        return secondary ?: "Integrada"
    }

    private fun verifyYtDlpCandidate(candidate: File): String? {
        if (!isValidYtDlpZipApp(candidate)) return null
        val pythonBin = File(context.applicationInfo.nativeLibraryDir, "libpython.so")
        if (!pythonBin.isFile) return "verified"
        return runCatching {
            val (code, out) = runFfmpegProcess(
                args = listOf(pythonBin.absolutePath, candidate.absolutePath, "--version"),
                timeoutMs = 15_000L
            )
            if (code == 0) out.lineSequence().firstOrNull()?.trim()?.takeIf { it.isNotEmpty() } else null
        }.getOrNull() ?: "verified"
    }

    private fun resolveYtDlpVersion(): String {
        val liveBinary = runCatching {
            val req = YoutubeDLRequest(emptyList()).apply { addOption("--version") }
            YoutubeDL.getInstance().execute(req).out.trim().lineSequence().firstOrNull()?.trim()
        }.getOrNull()?.takeIf { it.isNotEmpty() }
        if (liveBinary != null) return liveBinary
        return readCachedYtDlpVersion()
    }

    private fun isValidYtDlpZipApp(file: File): Boolean {
        if (!file.isFile || file.length() < 100_000L) return false
        return runCatching {
            val header = ByteArray(64)
            val read = FileInputStream(file).use { it.read(header) }
            if (read < 4) return@runCatching false
            val text = String(header, 0, read, Charsets.US_ASCII)
            text.startsWith("#!") || (header[0] == 0x50.toByte() && header[1] == 0x4B.toByte())
        }.getOrDefault(false)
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
                    readTimeout = 45_000
                    setRequestProperty("User-Agent", "YtDw/${BuildConfig.VERSION_NAME}")
                }
                try {
                    if (conn.responseCode != HttpURLConnection.HTTP_OK) return false
                    conn.inputStream.use { input ->
                        FileOutputStream(destFile).use { output ->
                            input.copyTo(output, bufferSize = 16 * 1024)
                        }
                    }
                    true
                } finally {
                    runCatching { conn.errorStream?.close() }
                    conn.disconnect()
                }
            }.getOrDefault(false)
        }

        override fun downloadText(url: String): String? {
            return runCatching {
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    connectTimeout = 15_000
                    readTimeout = 20_000
                    setRequestProperty("User-Agent", "YtDw/${BuildConfig.VERSION_NAME}")
                }
                try {
                    if (conn.responseCode != HttpURLConnection.HTTP_OK) return null
                    conn.inputStream.bufferedReader().use { it.readText() }
                } finally {
                    runCatching { conn.errorStream?.close() }
                    conn.disconnect()
                }
            }.getOrNull()
        }
    }

    companion object {
        private const val YOUTUBE_ALT_CLIENTS = "ios_producer,visionos,tv_samsung,android_vr,mweb"
        private const val ALT_CLIENTS_CACHE_TTL_MS = 15L * 60_000L
        private const val DIRECT_CLIP_HINT_TTL_MS = 5L * 60_000L
    }
}
