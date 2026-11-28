package com.mediavault.app

import android.app.Application
import android.content.ComponentCallbacks2
import android.os.Environment
import com.mediavault.app.data.ConfigRepository
import com.mediavault.app.data.DownloadRecordEntity
import com.mediavault.app.data.VaultDatabase
import com.mediavault.app.data.VaultLibraryRepository
import com.mediavault.app.engine.AndroidEngineBridge
import com.mediavault.app.engine.MediaMetadataResolver
import com.mediavault.app.player.YtDwPlayerController
import com.mediavault.app.search.YouTubeSearchRepository
import com.mediavault.app.service.DownloadForegroundService
import com.mediavault.app.ui.components.ThumbnailMemoryCache
import com.mediavault.app.update.AppUpdateManager
import com.mediavault.core.engine.EngineDiagnostics
import com.mediavault.core.model.DownloadConfig
import com.mediavault.core.queue.DownloadQueueEngine
import com.mediavault.core.queue.DownloadStatus
import com.mediavault.core.storage.CleanupSummary
import com.mediavault.core.storage.TempStorageCleaner
import com.mediavault.core.storage.VaultPathPolicy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.io.File

class MediaVaultApp : Application() {

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var vaultPolicy: VaultPathPolicy
        private set
    lateinit var configRepo: ConfigRepository
        private set
    lateinit var database: VaultDatabase
        private set
    lateinit var libraryRepo: VaultLibraryRepository
        private set
    lateinit var engineBridge: AndroidEngineBridge
        private set
    lateinit var searchRepo: YouTubeSearchRepository
        private set
    lateinit var playerController: YtDwPlayerController
        private set
    lateinit var queueEngine: DownloadQueueEngine
        private set
    lateinit var appUpdateManager: AppUpdateManager
        private set

    private data class PersistableTaskSnapshot(
        val id: String,
        val url: String,
        val title: String,
        val mode: String,
        val folderName: String,
        val status: String,
        val errorMessage: String?
    )

    override fun onCreate() {
        super.onCreate()
        val downloadsRoot = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val vaultRoot = File(downloadsRoot, VaultPathPolicy.DEFAULT_ROOT_FOLDER_NAME).absolutePath

        vaultPolicy = VaultPathPolicy(vaultRoot)
        configRepo = ConfigRepository(this)
        database = VaultDatabase.build(this)
        libraryRepo = VaultLibraryRepository(this, vaultPolicy)
        engineBridge = AndroidEngineBridge(this, vaultPolicy, libraryRepo, database.downloadedMediaDao())
        searchRepo = YouTubeSearchRepository(engineBridge)
        playerController = YtDwPlayerController(this, engineBridge, searchRepo)
        queueEngine = DownloadQueueEngine(
            scope = appScope,
            executor = engineBridge,
            maxConcurrentDownloads = DownloadConfig.MAX_WORKERS
        )
        appUpdateManager = AppUpdateManager(this, BuildConfig.VERSION_NAME)

        // Arranque eficiente: limpieza automática de APKs ya aplicados y temporales huérfanos >12h
        appScope.launch {
            appUpdateManager.cleanupStaleApks()
            TempStorageCleaner.cleanDirectory(
                dir = File(vaultPolicy.tempDir()),
                maxAgeMillis = 12L * 60L * 60L * 1000L
            )
            if (engineBridge.ensureInitialized()) {
                val ver = engineBridge.state.value.ytdlpVersion
                if (EngineDiagnostics.isVersionOutdated(ver)) {
                    engineBridge.updateYtDlp(nightly = false)
                }
            }
        }

        // Persistencia optimizada: solo escribe en SQLite cuando cambia estado/título/error (no en cada % de progreso)
        appScope.launch {
            val dao = database.downloadRecordDao()
            queueEngine.tasks
                .map { tasks ->
                    tasks.map { t ->
                        PersistableTaskSnapshot(
                            id = t.id,
                            url = t.url,
                            title = t.title.ifBlank { t.url },
                            mode = t.config.mode.name,
                            folderName = t.config.customFolder ?: vaultPolicy.singlesFolderName,
                            status = t.status.name,
                            errorMessage = t.errorMessage
                        )
                    }
                }
                .distinctUntilChanged()
                .collectLatest { snapshots ->
                    val now = System.currentTimeMillis()
                    for (s in snapshots) {
                        dao.upsert(
                            DownloadRecordEntity(
                                id = s.id,
                                url = s.url,
                                title = s.title,
                                mode = s.mode,
                                folderName = s.folderName,
                                status = s.status,
                                errorMessage = s.errorMessage,
                                createdAtMillis = now,
                                updatedAtMillis = now
                            )
                        )
                    }
                }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            ThumbnailMemoryCache.clear()
        }
    }

    fun calculateCacheAndTempBytes(): Long {
        val tempBytes = TempStorageCleaner.calculateSizeBytes(File(vaultPolicy.tempDir()))
        val updateBytes = appUpdateManager.updatesCacheSizeBytes()
        return tempBytes + updateBytes
    }

    fun clearCacheAndTemp(): CleanupSummary {
        ThumbnailMemoryCache.clear()
        val hasActive = queueEngine.tasks.value.any {
            it.status == DownloadStatus.QUEUED ||
                it.status == DownloadStatus.DOWNLOADING ||
                it.status == DownloadStatus.POST_PROCESSING
        }
        val tmpSummary = if (!hasActive) {
            TempStorageCleaner.cleanDirectory(File(vaultPolicy.tempDir()), maxAgeMillis = 0L)
        } else {
            CleanupSummary(0, 0L)
        }
        val apkFreed = appUpdateManager.cleanupStaleApks()
        val apkCount = if (apkFreed > 0L) 1 else 0
        return CleanupSummary(
            deletedFiles = tmpSummary.deletedFiles + apkCount,
            freedBytes = tmpSummary.freedBytes + apkFreed
        )
    }

    fun enqueueDownloads(
        urls: List<String>,
        config: DownloadConfig,
        bypassArchive: Boolean = false,
        prefilledMeta: Map<String, Pair<String, String?>> = emptyMap()
    ) {
        if (urls.isEmpty()) return
        DownloadForegroundService.start(this)
        val created = queueEngine.enqueue(urls, config, bypassArchive = bypassArchive)
        for (task in created) {
            val known = prefilledMeta[task.url]
            if (known != null) {
                queueEngine.updateMetadata(task.id, known.first, known.second)
            } else {
                appScope.launch {
                    val meta = MediaMetadataResolver.resolve(task.url)
                    queueEngine.updateMetadata(task.id, meta.title, meta.thumbnailUrl)
                }
            }
        }
    }

    fun retryDownload(taskId: String) {
        val existing = queueEngine.tasks.value.firstOrNull { it.id == taskId } ?: return
        DownloadForegroundService.start(this)
        if (queueEngine.retry(taskId) && existing.title.isBlank()) {
            appScope.launch {
                val meta = MediaMetadataResolver.resolve(existing.url)
                queueEngine.updateMetadata(existing.id, meta.title, meta.thumbnailUrl)
            }
        }
    }
}
