package com.mediavault.core.queue

import com.mediavault.core.engine.ProgressEvent
import com.mediavault.core.model.DownloadConfig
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
    val progressPercent: Float = 0f,
    val speedLabel: String = "",
    val etaSeconds: Long? = null,
    val playlistIndex: Int? = null,
    val playlistTotal: Int? = null,
    val stageLabel: String = "",
    val errorMessage: String? = null
)

/**
 * Contrato de ejecucion desacoplado de Android.
 * [onAcquirePostProcessSlot] garantiza que solo 1 proceso FFmpeg corra a la vez.
 */
fun interface DownloadExecutor {
    suspend fun execute(
        task: DownloadTask,
        onProgress: (ProgressEvent) -> Unit,
        withPostProcessSlot: suspend (suspend () -> Unit) -> Unit
    )
}

/**
 * Motor de cola con maquina de estados explicita y doble semaforo:
 * - [networkSemaphore]: acota descargas concurrentes a 1..2.
 * - [ffmpegSemaphore]: serializa post-procesamiento FFmpeg (1 permiso) para evitar
 *   thermal throttling y contencion de I/O flash en dispositivos como Oppo A58.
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

    fun enqueue(urls: List<String>, config: DownloadConfig): List<DownloadTask> {
        val created = urls.map { url -> DownloadTask(url = url, config = config) }
        if (created.isEmpty()) return emptyList()

        _tasks.update { current -> current + created }

        for (task in created) {
            val job = scope.launch { runTask(task) }
            activeJobs[task.id] = job
            job.invokeOnCompletion { activeJobs.remove(task.id) }
        }
        return created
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
                            it.copy(status = DownloadStatus.POST_PROCESSING, stageLabel = "Procesando con FFmpeg...")
                        }
                        ffmpegSemaphore.withPermit { block() }
                    }
                )

                updateTask(initialTask.id) {
                    it.copy(
                        status = DownloadStatus.COMPLETED,
                        progressPercent = 100f,
                        stageLabel = "Completado",
                        errorMessage = null
                    )
                }
            }
        } catch (_: CancellationException) {
            updateTask(initialTask.id) {
                it.copy(status = DownloadStatus.CANCELLED, stageLabel = "Cancelado")
            }
        } catch (t: Throwable) {
            updateTask(initialTask.id) {
                it.copy(
                    status = DownloadStatus.FAILED,
                    stageLabel = "Error",
                    errorMessage = t.message ?: t::class.simpleName ?: "Error desconocido"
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
