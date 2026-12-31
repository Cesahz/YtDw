package com.mediavault.core.queue

import com.mediavault.core.engine.EngineDiagnostics
import com.mediavault.core.engine.ProgressEvent
import com.mediavault.core.model.DownloadConfig
import com.mediavault.core.url.UrlExtractor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    POST_PROCESSING,
    COMPLETED,
    FAILED,
    CANCELLED
}

data class DownloadTask(
    val id: String = UUID.randomUUID().toString(),
    val url: String,
    val config: DownloadConfig,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val title: String = "",
    val thumbnailUrl: String? = null,
    val progressPercent: Float = 0f,
    val speedLabel: String = "",
    val etaSeconds: Long? = null,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long? = null,
    val isEstimatedTotal: Boolean = false,
    val hasStartedTransfer: Boolean = false,
    val playlistIndex: Int? = null,
    val playlistTotal: Int? = null,
    val stageLabel: String = "",
    val errorMessage: String? = null,
    val fullErrorLog: String? = null,
    val attemptCount: Int = 1,
    val errorHistory: List<String> = emptyList(),
    val bypassArchive: Boolean = false,
    val replaceTargetPath: String? = null
) {
    val executionId: String
        get() = "$id#$attemptCount"

    val isIndeterminateProgress: Boolean
        get() = status == DownloadStatus.QUEUED ||
            status == DownloadStatus.POST_PROCESSING ||
            (status == DownloadStatus.DOWNLOADING && !hasStartedTransfer && progressPercent <= 0f)
}

/**
 * Contrato de ejecución desacoplado de Android.
 * [withPostProcessSlot] garantiza que solo 1 proceso FFmpeg corra a la vez.
 */
fun interface DownloadExecutor {
    suspend fun execute(
        task: DownloadTask,
        onProgress: (ProgressEvent) -> Unit,
        withPostProcessSlot: suspend (suspend () -> Unit) -> Unit
    )
}

/**
 * Motor de cola con máquina de estados explícita y doble semáforo:
 * - [networkSemaphore]: acota descargas concurrentes a 1..2.
 * - [ffmpegSemaphore]: serializa post-procesamiento FFmpeg (1 permiso) para evitar
 *   sobrecarga térmica y contención de almacenamiento en dispositivos móviles.
 */
class DownloadQueueEngine(
    private val scope: CoroutineScope,
    private val executor: DownloadExecutor,
    maxConcurrentDownloads: Int = DownloadConfig.MIN_WORKERS,
    private val onCancelTask: (String) -> Unit = {}
) {
    private val concurrencyMutex = Mutex()
    private val desiredConcurrency = AtomicInteger(
        maxConcurrentDownloads.coerceIn(DownloadConfig.MIN_WORKERS, DownloadConfig.MAX_WORKERS)
    )
    private var maxConcurrent: Int = desiredConcurrency.get()
    private var activeDownloadCount: Int = 0
    private val waitingSlots = ArrayDeque<CompletableDeferred<Unit>>()
    private val ffmpegSemaphore = Semaphore(1)

    private val _tasks = MutableStateFlow<List<DownloadTask>>(emptyList())
    val tasks: StateFlow<List<DownloadTask>> = _tasks.asStateFlow()

    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val cancelledExecutionIds = ConcurrentHashMap.newKeySet<String>()
    private val queueMutationLock = Any()

    fun setMaxConcurrentDownloads(limit: Int) {
        val clamped = limit.coerceIn(DownloadConfig.MIN_WORKERS, DownloadConfig.MAX_WORKERS)
        desiredConcurrency.set(clamped)
        scope.launch {
            concurrencyMutex.withLock {
                maxConcurrent = desiredConcurrency.get()
                while (activeDownloadCount < maxConcurrent && waitingSlots.isNotEmpty()) {
                    val waiter = waitingSlots.removeFirst()
                    if (waiter.complete(Unit)) {
                        activeDownloadCount++
                    }
                }
            }
        }
    }

    private suspend fun <T> withNetworkSlot(block: suspend () -> T): T {
        var waiter: CompletableDeferred<Unit>? = null
        concurrencyMutex.withLock {
            if (activeDownloadCount < maxConcurrent) {
                activeDownloadCount++
            } else {
                waiter = CompletableDeferred()
                waitingSlots.addLast(waiter!!)
            }
        }
        val pending = waiter
        if (pending != null) {
            try {
                pending.await()
            } catch (cancel: CancellationException) {
                withContext(NonCancellable) {
                    concurrencyMutex.withLock {
                        if (!waitingSlots.remove(pending) && pending.isCompleted) {
                            releaseSlotLocked()
                        }
                    }
                }
                throw cancel
            }
        }
        return try {
            block()
        } finally {
            withContext(NonCancellable) {
                concurrencyMutex.withLock {
                    releaseSlotLocked()
                }
            }
        }
    }

    private fun releaseSlotLocked() {
        activeDownloadCount = (activeDownloadCount - 1).coerceAtLeast(0)
        while (activeDownloadCount < maxConcurrent && waitingSlots.isNotEmpty()) {
            val next = waitingSlots.removeFirst()
            if (next.complete(Unit)) {
                activeDownloadCount++
            }
        }
    }

    private fun taskDedupeKey(
        url: String,
        config: DownloadConfig,
        replaceTargetPath: String? = null
    ): String {
        val normalizedId = UrlExtractor.extractYouTubeVideoId(url) ?: url.trim().lowercase()
        val folder = config.customFolder.orEmpty().trim().lowercase()
        val qualityKey = "${config.audioFormat.name}:${config.videoQuality.name}"
        val clipKey = config.clipRange?.let { "${it.startSeconds}-${it.endSeconds}:${it.exactCut}" } ?: "full"
        val swapKey = replaceTargetPath?.trim()?.lowercase().orEmpty()
        return "$normalizedId|${config.mode.name}|$qualityKey|$folder|$clipKey|$swapKey"
    }

    fun enqueue(
        urls: List<String>,
        config: DownloadConfig,
        bypassArchive: Boolean = false,
        prefilledMeta: Map<String, Pair<String, String?>> = emptyMap(),
        replaceTargetPath: String? = null
    ): List<DownloadTask> = synchronized(queueMutationLock) {
        val inFlightKeys = _tasks.value
            .filter {
                it.status == DownloadStatus.QUEUED ||
                    it.status == DownloadStatus.DOWNLOADING ||
                    it.status == DownloadStatus.POST_PROCESSING
            }
            .map { taskDedupeKey(it.url, it.config, it.replaceTargetPath) }
            .toMutableSet()

        val created = ArrayList<DownloadTask>(urls.size)
        for (url in urls) {
            val key = taskDedupeKey(url, config, replaceTargetPath)
            if (!inFlightKeys.add(key)) continue
            val known = prefilledMeta[url]
            val initialTitle = known?.first?.trim().orEmpty()
            val initialThumb = known?.second?.trim()?.takeIf { it.isNotEmpty() }
                ?: UrlExtractor.youTubeThumbnailUrl(url)
            created += DownloadTask(
                url = url,
                title = initialTitle,
                config = config,
                thumbnailUrl = initialThumb,
                bypassArchive = bypassArchive,
                replaceTargetPath = replaceTargetPath
            )
        }
        if (created.isEmpty()) return emptyList()

        _tasks.update { current -> current + created }

        for (task in created) {
            launchTaskJob(task)
        }
        created
    }

    /**
     * Actualiza metadatos (título y portada) de una tarea ya encolada sin interrumpir su ejecución.
     */
    fun updateMetadata(taskId: String, title: String?, thumbnailUrl: String? = null) {
        updateTask(taskId) { current ->
            current.copy(
                title = title?.trim()?.takeIf { it.isNotEmpty() } ?: current.title,
                thumbnailUrl = thumbnailUrl?.trim()?.takeIf { it.isNotEmpty() } ?: current.thumbnailUrl
            )
        }
    }

    /**
     * Reintenta una tarea fallida o cancelada en su misma tarjeta sin duplicar elementos en la cola.
     */
    fun retry(taskId: String): Boolean = synchronized(queueMutationLock) {
        val existing = _tasks.value.firstOrNull { it.id == taskId } ?: return false
        if (existing.status != DownloadStatus.FAILED && existing.status != DownloadStatus.CANCELLED) {
            return false
        }
        val key = taskDedupeKey(existing.url, existing.config, existing.replaceTargetPath)
        val duplicateInFlight = _tasks.value.any {
            it.id != taskId &&
                (it.status == DownloadStatus.QUEUED ||
                    it.status == DownloadStatus.DOWNLOADING ||
                    it.status == DownloadStatus.POST_PROCESSING) &&
                taskDedupeKey(it.url, it.config, it.replaceTargetPath) == key
        }
        if (duplicateInFlight) return false

        activeJobs.remove(taskId)?.cancel()
        var resetTask: DownloadTask? = null
        updateTask(taskId) { current ->
            val updated = current.copy(
                status = DownloadStatus.QUEUED,
                progressPercent = 0f,
                speedLabel = "",
                etaSeconds = null,
                downloadedBytes = 0L,
                totalBytes = null,
                isEstimatedTotal = false,
                hasStartedTransfer = false,
                stageLabel = "Reintentando...",
                errorMessage = null,
                fullErrorLog = null,
                attemptCount = current.attemptCount + 1
            )
            resetTask = updated
            updated
        }
        val toRun = resetTask ?: return false
        launchTaskJob(toRun)
        true
    }

    /**
     * Reintenta todas las tareas actualmente en estado [DownloadStatus.FAILED] en sus mismas tarjetas.
     */
    fun retryAllFailed(): Int = synchronized(queueMutationLock) {
        val failedIds = _tasks.value
            .filter { it.status == DownloadStatus.FAILED }
            .map { it.id }
        var count = 0
        for (id in failedIds) {
            if (retry(id)) count++
        }
        count
    }

    fun cancel(taskId: String) {
        val execIdToCancel: String
        synchronized(queueMutationLock) {
            val task = _tasks.value.firstOrNull { it.id == taskId }
            execIdToCancel = task?.executionId ?: taskId
            cancelledExecutionIds.add(execIdToCancel)
            activeJobs.remove(taskId)?.cancel()
            updateTask(taskId) { current ->
                if (current.status == DownloadStatus.COMPLETED || current.status == DownloadStatus.FAILED) {
                    current
                } else {
                    current.copy(
                        status = DownloadStatus.CANCELLED,
                        stageLabel = "Cancelado",
                        speedLabel = "",
                        etaSeconds = null
                    )
                }
            }
        }
        runCatching { onCancelTask(execIdToCancel) }
    }

    fun clearFinished() = synchronized(queueMutationLock) {
        val finishedExecIds = _tasks.value
            .filter {
                it.status == DownloadStatus.COMPLETED ||
                    it.status == DownloadStatus.FAILED ||
                    it.status == DownloadStatus.CANCELLED
            }
            .map { it.executionId }
            .toSet()
        cancelledExecutionIds.removeAll(finishedExecIds)
        _tasks.update { list ->
            list.filterNot {
                it.status == DownloadStatus.COMPLETED ||
                    it.status == DownloadStatus.FAILED ||
                    it.status == DownloadStatus.CANCELLED
            }
        }
    }

    private fun launchTaskJob(task: DownloadTask) {
        val job = scope.launch { runTask(task) }
        activeJobs[task.id] = job
        job.invokeOnCompletion { activeJobs.remove(task.id, job) }
    }

    private suspend fun runTask(initialTask: DownloadTask) {
        val execId = initialTask.executionId
        val startedAttempt = initialTask.attemptCount
        if (execId in cancelledExecutionIds) return
        try {
            var networkHeld = false
            var waiter: CompletableDeferred<Unit>? = null
            concurrencyMutex.withLock {
                if (activeDownloadCount < maxConcurrent) {
                    activeDownloadCount++
                    networkHeld = true
                } else {
                    waiter = CompletableDeferred()
                    waitingSlots.addLast(waiter!!)
                }
            }
            val pending = waiter
            if (pending != null) {
                try {
                    pending.await()
                    networkHeld = true
                } catch (cancel: CancellationException) {
                    withContext(NonCancellable) {
                        concurrencyMutex.withLock {
                            if (!waitingSlots.remove(pending) && pending.isCompleted) {
                                releaseSlotLocked()
                            }
                        }
                    }
                    throw cancel
                }
            }
            try {
                if (execId in cancelledExecutionIds) return
                updateTaskIfAttemptMatches(initialTask.id, startedAttempt) { current ->
                    if (current.status == DownloadStatus.CANCELLED) current
                    else current.copy(status = DownloadStatus.DOWNLOADING, stageLabel = "Conectando...")
                }

                executor.execute(
                    task = initialTask,
                    onProgress = { event -> applyProgress(initialTask.id, startedAttempt, execId, event) },
                    withPostProcessSlot = { block ->
                        if (execId in cancelledExecutionIds) {
                            throw CancellationException("Tarea cancelada")
                        }
                        updateTaskIfAttemptMatches(initialTask.id, startedAttempt) { current ->
                            if (current.status == DownloadStatus.CANCELLED) current
                            else current.copy(status = DownloadStatus.POST_PROCESSING, stageLabel = "Procesando archivo...")
                        }
                        // Liberar slot de red antes de esperar FFmpeg para no frenar descargas pendientes
                        if (networkHeld) {
                            networkHeld = false
                            withContext(NonCancellable) {
                                concurrencyMutex.withLock { releaseSlotLocked() }
                            }
                        }
                        ffmpegSemaphore.withPermit {
                            if (execId in cancelledExecutionIds) {
                                throw CancellationException("Tarea cancelada")
                            }
                            block()
                        }
                    }
                )

                if (execId in cancelledExecutionIds) return
                updateTaskIfAttemptMatches(initialTask.id, startedAttempt) { current ->
                    if (current.status == DownloadStatus.CANCELLED) current
                    else current.copy(
                        status = DownloadStatus.COMPLETED,
                        progressPercent = 100f,
                        hasStartedTransfer = true,
                        stageLabel = "Completado",
                        speedLabel = "",
                        etaSeconds = null,
                        errorMessage = null,
                        fullErrorLog = null
                    )
                }
            } finally {
                if (networkHeld) {
                    withContext(NonCancellable) {
                        concurrencyMutex.withLock { releaseSlotLocked() }
                    }
                }
            }
        } catch (_: CancellationException) {
            updateTaskIfAttemptMatches(initialTask.id, startedAttempt) {
                it.copy(status = DownloadStatus.CANCELLED, stageLabel = "Cancelado", speedLabel = "", etaSeconds = null)
            }
        } catch (t: Throwable) {
            if (execId in cancelledExecutionIds) {
                updateTaskIfAttemptMatches(initialTask.id, startedAttempt) {
                    it.copy(status = DownloadStatus.CANCELLED, stageLabel = "Cancelado", speedLabel = "", etaSeconds = null)
                }
                return
            }
            val raw = t.message?.takeIf { it.isNotBlank() } ?: t::class.simpleName ?: "Error desconocido"
            val summary = EngineDiagnostics.summarizeError(raw)
            updateTaskIfAttemptMatches(initialTask.id, startedAttempt) { current ->
                if (current.status == DownloadStatus.CANCELLED) current
                else current.copy(
                    status = DownloadStatus.FAILED,
                    stageLabel = "Error",
                    speedLabel = "",
                    etaSeconds = null,
                    errorMessage = summary,
                    fullErrorLog = raw,
                    errorHistory = (current.errorHistory + "Intento ${current.attemptCount}: $summary").takeLast(5)
                )
            }
        } finally {
            cancelledExecutionIds.remove(execId)
        }
    }

    private fun applyProgress(taskId: String, attempt: Int, execId: String, event: ProgressEvent) {
        if (execId in cancelledExecutionIds) return
        when (event) {
            is ProgressEvent.Stage -> updateTaskIfAttemptMatches(taskId, attempt) { current ->
                if (current.status == DownloadStatus.CANCELLED) {
                    current
                } else {
                    current.copy(
                        status = DownloadStatus.DOWNLOADING,
                        stageLabel = event.stage
                    )
                }
            }

            is ProgressEvent.Downloading -> updateTaskIfAttemptMatches(taskId, attempt) { current ->
                if (current.status == DownloadStatus.CANCELLED) {
                    current
                } else {
                    val newPct = event.percent ?: current.progressPercent
                    val newDownloaded = event.downloadedBytes ?: current.downloadedBytes
                    val started = current.hasStartedTransfer || newPct > 0f || newDownloaded > 0L
                    val resolvedEta = if (event.etaSeconds == null && newPct >= 99.5f) {
                        null
                    } else {
                        event.etaSeconds ?: current.etaSeconds
                    }
                    current.copy(
                        status = DownloadStatus.DOWNLOADING,
                        title = event.title.ifBlank { current.title },
                        progressPercent = newPct,
                        speedLabel = event.speedLabel.takeUnless { it == "--" && current.speedLabel.isNotBlank() && current.speedLabel != "--" }
                            ?: current.speedLabel.ifBlank { event.speedLabel },
                        etaSeconds = resolvedEta,
                        downloadedBytes = newDownloaded,
                        totalBytes = event.totalBytes ?: current.totalBytes,
                        isEstimatedTotal = if (event.totalBytes != null) event.isEstimatedTotal else current.isEstimatedTotal,
                        hasStartedTransfer = started,
                        playlistIndex = event.playlistIndex ?: current.playlistIndex,
                        playlistTotal = event.playlistTotal ?: current.playlistTotal,
                        stageLabel = if (started) "Descargando" else current.stageLabel.ifBlank { "Iniciando transferencia..." }
                    )
                }
            }

            is ProgressEvent.PostProcessing -> updateTaskIfAttemptMatches(taskId, attempt) { current ->
                if (current.status == DownloadStatus.CANCELLED) {
                    current
                } else {
                    current.copy(
                        status = DownloadStatus.POST_PROCESSING,
                        stageLabel = event.stage
                    )
                }
            }

            ProgressEvent.Ignored -> Unit
        }
    }

    private fun updateTaskIfAttemptMatches(
        taskId: String,
        attempt: Int,
        transform: (DownloadTask) -> DownloadTask
    ) {
        _tasks.update { list ->
            list.map { if (it.id == taskId && it.attemptCount == attempt) transform(it) else it }
        }
    }

    private fun updateTask(taskId: String, transform: (DownloadTask) -> DownloadTask) {
        _tasks.update { list ->
            list.map { if (it.id == taskId) transform(it) else it }
        }
    }
}
