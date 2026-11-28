package com.mediavault.core.queue

import com.mediavault.core.engine.EngineDiagnostics
import com.mediavault.core.engine.ProgressEvent
import com.mediavault.core.model.DownloadConfig
import com.mediavault.core.url.UrlExtractor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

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
    val playlistIndex: Int? = null,
    val playlistTotal: Int? = null,
    val stageLabel: String = "",
    val errorMessage: String? = null,
    val fullErrorLog: String? = null,
    val attemptCount: Int = 1,
    val errorHistory: List<String> = emptyList(),
    val bypassArchive: Boolean = false
)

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
    maxConcurrentDownloads: Int = DownloadConfig.MIN_WORKERS
) {
    private val networkSemaphore = Semaphore(
        maxConcurrentDownloads.coerceIn(DownloadConfig.MIN_WORKERS, DownloadConfig.MAX_WORKERS)
    )
    private val ffmpegSemaphore = Semaphore(1)

    private val _tasks = MutableStateFlow<List<DownloadTask>>(emptyList())
    val tasks: StateFlow<List<DownloadTask>> = _tasks.asStateFlow()

    private val activeJobs = ConcurrentHashMap<String, Job>()

    fun enqueue(
        urls: List<String>,
        config: DownloadConfig,
        bypassArchive: Boolean = false
    ): List<DownloadTask> {
        val created = urls.map { url ->
            DownloadTask(
                url = url,
                config = config,
                thumbnailUrl = UrlExtractor.youTubeThumbnailUrl(url),
                bypassArchive = bypassArchive
            )
        }
        if (created.isEmpty()) return emptyList()

        _tasks.update { current -> current + created }

        for (task in created) {
            launchTaskJob(task)
        }
        return created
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
    fun retry(taskId: String): Boolean {
        val existing = _tasks.value.firstOrNull { it.id == taskId } ?: return false
        if (existing.status != DownloadStatus.FAILED && existing.status != DownloadStatus.CANCELLED) {
            return false
        }

        activeJobs.remove(taskId)?.cancel()
        var resetTask: DownloadTask? = null
        updateTask(taskId) { current ->
            val updated = current.copy(
                status = DownloadStatus.QUEUED,
                progressPercent = 0f,
                speedLabel = "",
                etaSeconds = null,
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
        return true
    }

    fun cancel(taskId: String) {
        activeJobs.remove(taskId)?.cancel()
        updateTask(taskId) { task ->
            if (task.status == DownloadStatus.COMPLETED || task.status == DownloadStatus.FAILED) {
                task
            } else {
                task.copy(status = DownloadStatus.CANCELLED, stageLabel = "Cancelado")
            }
        }
    }

    fun clearFinished() {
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
        try {
            networkSemaphore.withPermit {
                updateTask(initialTask.id) {
                    it.copy(status = DownloadStatus.DOWNLOADING, stageLabel = "Iniciando...")
                }

                executor.execute(
                    task = initialTask,
                    onProgress = { event -> applyProgress(initialTask.id, event) },
                    withPostProcessSlot = { block ->
                        updateTask(initialTask.id) {
                            it.copy(status = DownloadStatus.POST_PROCESSING, stageLabel = "Procesando archivo...")
                        }
                        ffmpegSemaphore.withPermit { block() }
                    }
                )

                updateTask(initialTask.id) {
                    it.copy(
                        status = DownloadStatus.COMPLETED,
                        progressPercent = 100f,
                        stageLabel = "Completado",
                        errorMessage = null,
                        fullErrorLog = null
                    )
                }
            }
        } catch (_: CancellationException) {
            updateTask(initialTask.id) {
                it.copy(status = DownloadStatus.CANCELLED, stageLabel = "Cancelado")
            }
        } catch (t: Throwable) {
            val raw = t.message?.takeIf { it.isNotBlank() } ?: t::class.simpleName ?: "Error desconocido"
            val summary = EngineDiagnostics.summarizeError(raw)
            updateTask(initialTask.id) { current ->
                current.copy(
                    status = DownloadStatus.FAILED,
                    stageLabel = "Error",
                    errorMessage = summary,
                    fullErrorLog = raw,
                    errorHistory = (current.errorHistory + "Intento ${current.attemptCount}: $summary").takeLast(5)
                )
            }
        }
    }

    private fun applyProgress(taskId: String, event: ProgressEvent) {
        when (event) {
            is ProgressEvent.Downloading -> updateTask(taskId) { current ->
                current.copy(
                    status = DownloadStatus.DOWNLOADING,
                    title = event.title.ifBlank { current.title },
                    progressPercent = event.percent ?: current.progressPercent,
                    speedLabel = event.speedLabel,
                    etaSeconds = event.etaSeconds,
                    playlistIndex = event.playlistIndex ?: current.playlistIndex,
                    playlistTotal = event.playlistTotal ?: current.playlistTotal,
                    stageLabel = "Descargando"
                )
            }

            is ProgressEvent.PostProcessing -> updateTask(taskId) { current ->
                current.copy(
                    status = DownloadStatus.POST_PROCESSING,
                    stageLabel = event.stage
                )
            }

            ProgressEvent.Ignored -> Unit
        }
    }

    private fun updateTask(taskId: String, transform: (DownloadTask) -> DownloadTask) {
        _tasks.update { list ->
            list.map { if (it.id == taskId) transform(it) else it }
        }
    }
}
