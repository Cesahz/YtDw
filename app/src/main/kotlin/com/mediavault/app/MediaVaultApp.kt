package com.mediavault.app

import android.app.Application
import android.os.Environment
import com.mediavault.app.data.ConfigRepository
import com.mediavault.app.data.DownloadRecordEntity
import com.mediavault.app.data.VaultDatabase
import com.mediavault.app.data.VaultLibraryRepository
import com.mediavault.app.engine.AndroidEngineBridge
import com.mediavault.app.service.DownloadForegroundService
import com.mediavault.app.update.AppUpdateManager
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

        // Inicializacion en segundo plano al arrancar y persistencia reactiva del historial en Room
        appScope.launch {
            engineBridge.ensureInitialized()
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
        queueEngine.enqueue(urls, config)
    }
}
