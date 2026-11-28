package com.mediavault.app

import android.app.Application
import android.os.Environment
import com.mediavault.app.data.ConfigRepository
import com.mediavault.app.data.DownloadRecordEntity
import com.mediavault.app.data.VaultDatabase
import com.mediavault.app.data.VaultLibraryRepository
import com.mediavault.app.engine.AndroidEngineBridge
import com.mediavault.app.engine.MediaMetadataResolver
import com.mediavault.app.service.DownloadForegroundService
import com.mediavault.app.update.AppUpdateManager
import com.mediavault.core.engine.EngineDiagnostics
import com.mediavault.core.model.DownloadConfig
import com.mediavault.core.queue.DownloadQueueEngine
import com.mediavault.core.storage.VaultPathPolicy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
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
    lateinit var queueEngine: DownloadQueueEngine
        private set
    lateinit var appUpdateManager: AppUpdateManager
        private set

    override fun onCreate() {
        super.onCreate()
        val downloadsRoot = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val vaultRoot = File(downloadsRoot, VaultPathPolicy.DEFAULT_ROOT_FOLDER_NAME).absolutePath

        vaultPolicy = VaultPathPolicy(vaultRoot)
        configRepo = ConfigRepository(this)
        database = VaultDatabase.build(this)
        libraryRepo = VaultLibraryRepository(this, vaultPolicy)
        engineBridge = AndroidEngineBridge(this, vaultPolicy, libraryRepo)
        queueEngine = DownloadQueueEngine(
            scope = appScope,
            executor = engineBridge,
            maxConcurrentDownloads = DownloadConfig.MAX_WORKERS
        )
        appUpdateManager = AppUpdateManager(this, BuildConfig.VERSION_NAME)

        // Inicialización en segundo plano y actualización silenciosa del motor si está desactualizado
        appScope.launch {
            if (engineBridge.ensureInitialized()) {
                val ver = engineBridge.state.value.ytdlpVersion
                if (EngineDiagnostics.isVersionOutdated(ver)) {
                    engineBridge.updateYtDlp(nightly = false)
                }
            }
        }
        appScope.launch {
            val dao = database.downloadRecordDao()
            queueEngine.tasks.collectLatest { tasks ->
                val now = System.currentTimeMillis()
                for (t in tasks) {
                    dao.upsert(
                        DownloadRecordEntity(
                            id = t.id,
                            url = t.url,
                            title = t.title.ifBlank { t.url },
                            mode = t.config.mode.name,
                            folderName = t.config.customFolder ?: vaultPolicy.singlesFolderName,
                            status = t.status.name,
                            errorMessage = t.errorMessage,
                            createdAtMillis = now,
                            updatedAtMillis = now
                        )
                    )
                }
            }
        }
    }

    fun enqueueDownloads(urls: List<String>, config: DownloadConfig) {
        if (urls.isEmpty()) return
        DownloadForegroundService.start(this)
        val created = queueEngine.enqueue(urls, config)
        for (task in created) {
            appScope.launch {
                val meta = MediaMetadataResolver.resolve(task.url)
                queueEngine.updateMetadata(task.id, meta.title, meta.thumbnailUrl)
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
