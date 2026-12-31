package com.mediavault.app

import android.Manifest
import android.app.Application
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Environment
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import com.mediavault.app.data.CloudSyncProvider
import com.mediavault.app.data.ConfigRepository
import com.mediavault.app.data.DiagnosticLogger
import com.mediavault.app.data.DownloadRecordEntity
import com.mediavault.app.data.LocalCoverArtStore
import com.mediavault.app.data.LocalMetadataIndexer
import com.mediavault.app.data.LyricsRepository
import com.mediavault.app.data.SpotifyPlaylistRepository
import com.mediavault.app.data.VaultBackupRepository
import com.mediavault.app.data.VaultDatabase
import com.mediavault.app.data.VaultLibraryRepository
import com.mediavault.app.data.createCloudSyncProvider
import com.mediavault.app.engine.AndroidEngineBridge
import com.mediavault.app.engine.MediaMetadataResolver
import com.mediavault.app.player.YtDwPlayerController
import com.mediavault.app.search.YouTubeSearchRepository
import com.mediavault.app.service.DownloadForegroundService
import com.mediavault.app.ui.components.ThumbnailMemoryCache
import com.mediavault.app.ui.theme.AppLanguage
import com.mediavault.app.ui.theme.withAppLanguage
import com.mediavault.app.update.AppUpdateManager
import com.mediavault.core.engine.EngineDiagnostics
import com.mediavault.core.model.DownloadConfig
import com.mediavault.core.queue.DownloadQueueEngine
import com.mediavault.core.queue.DownloadStatus
import com.mediavault.core.storage.CleanupSummary
import com.mediavault.core.storage.TempStorageCleaner
import com.mediavault.core.storage.VaultPathPolicy
import com.mediavault.core.url.UrlExtractor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class MediaVaultApp : Application() {

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val metadataSemaphore = Semaphore(4)
    private val foregroundServicesStarted = AtomicBoolean(false)

    private val _coverArtRevision = MutableStateFlow(0)
    val coverArtRevision: StateFlow<Int> = _coverArtRevision.asStateFlow()

    @Volatile
    private var cachedLocalizedPair: Pair<AppLanguage, Context>? = null

    @Volatile
    private var cachedVerifiedYtDlpVersion: String? = null

    @Volatile
    var currentAppLanguage: AppLanguage = AppLanguage.SYSTEM
        private set

    fun localizedContext(): Context {
        val lang = currentAppLanguage
        val cached = cachedLocalizedPair
        if (cached != null && cached.first == lang) return cached.second
        val created = withAppLanguage(lang)
        cachedLocalizedPair = lang to created
        return created
    }

    fun getLocalizedString(@StringRes resId: Int, vararg args: Any): String {
        val ctx = localizedContext()
        return if (args.isEmpty()) ctx.getString(resId) else ctx.getString(resId, *args)
    }

    fun notifyCoverArtUpdated() {
        _coverArtRevision.update { it + 1 }
    }

    lateinit var vaultPolicy: VaultPathPolicy
        private set
    lateinit var configRepo: ConfigRepository
        private set
    lateinit var database: VaultDatabase
        private set
    lateinit var coverArtStore: LocalCoverArtStore
        private set
    lateinit var diagnosticLogger: DiagnosticLogger
        private set
    lateinit var libraryRepo: VaultLibraryRepository
        private set
    lateinit var metadataIndexer: LocalMetadataIndexer
        private set
    lateinit var lyricsRepo: LyricsRepository
        private set
    lateinit var spotifyImportRepo: SpotifyPlaylistRepository
        private set
    lateinit var backupRepo: VaultBackupRepository
        private set
    lateinit var driveSyncManager: CloudSyncProvider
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
        diagnosticLogger = DiagnosticLogger(this)
        coverArtStore = LocalCoverArtStore(this, vaultPolicy.coversDir())
        libraryRepo = VaultLibraryRepository(this, vaultPolicy)
        metadataIndexer = LocalMetadataIndexer(database.localMediaMetadataDao())
        lyricsRepo = LyricsRepository(database.lyricsCacheDao())
        spotifyImportRepo = SpotifyPlaylistRepository()
        backupRepo = VaultBackupRepository(this, database, configRepo)
        driveSyncManager = createCloudSyncProvider(this, backupRepo, configRepo, diagnosticLogger)
        engineBridge = AndroidEngineBridge(
            context = this,
            policy = vaultPolicy,
            libraryRepo = libraryRepo,
            downloadedMediaDao = database.downloadedMediaDao(),
            coverArtStore = coverArtStore,
            diagnosticLogger = diagnosticLogger,
            onVerifiedYtDlpVersion = { ver ->
                cachedVerifiedYtDlpVersion = ver
                appScope.launch { configRepo.setLastVerifiedYtDlpVersion(ver) }
            },
            cachedYtDlpVersionProvider = { cachedVerifiedYtDlpVersion }
        )
        appScope.launch {
            cachedVerifiedYtDlpVersion = configRepo.getLastVerifiedYtDlpVersion()
        }
        searchRepo = YouTubeSearchRepository(engineBridge)
        playerController = YtDwPlayerController(this, engineBridge, searchRepo, coverArtStore, diagnosticLogger)
        queueEngine = DownloadQueueEngine(
            scope = appScope,
            executor = engineBridge,
            maxConcurrentDownloads = 2,
            onCancelTask = { executionId ->
                appScope.launch(Dispatchers.IO) {
                    engineBridge.cancelTaskProcess(executionId)
                }
            }
        )
        // Sincronizar dinámicamente la concurrencia de la cola cuando el usuario cambie 1..4 workers en Ajustes
        appScope.launch {
            configRepo.configFlow
                .map { it.workers }
                .distinctUntilChanged()
                .collectLatest { workers ->
                    queueEngine.setMaxConcurrentDownloads(workers)
                }
        }
        appUpdateManager = AppUpdateManager(this, BuildConfig.VERSION_NAME, diagnosticLogger)

        // Sincronizar preferencias de audio (ecualizador y transición suave) con el controlador del reproductor
        appScope.launch {
            configRepo.appLanguageFlow.collect { currentAppLanguage = it }
        }
        appScope.launch {
            configRepo.equalizerPresetFlow.distinctUntilChanged().collect { preset ->
                playerController.setEqualizerPreset(preset)
            }
        }
        appScope.launch {
            configRepo.crossfadeSecondsFlow.distinctUntilChanged().collect { seconds ->
                playerController.setCrossfadeSeconds(seconds)
            }
        }

        // Arranque ligero: migración segura media -> YtDw y playlist Favoritas base sin spawnear Python/red
        appScope.launch {
            runCatching {
                database.userPlaylistDao().getOrCreateFavoritesPlaylist(
                    name = "Favoritas",
                    now = System.currentTimeMillis()
                )
            }
            runCatching {
                val moved = libraryRepo.migrateLegacyVaultRootIfNeeded(downloadsRoot, database.downloadedMediaDao())
                if (moved > 0) notifyCoverArtUpdated()
            }
        }

        // Persistencia incremental optimizada: escribe en SQLite únicamente las tareas que realmente cambiaron
        appScope.launch {
            val dao = database.downloadRecordDao()
            val lastPersisted = HashMap<String, PersistableTaskSnapshot>()
            val createdAtById = HashMap<String, Long>()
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
                .collect { snapshots ->
                    val now = System.currentTimeMillis()
                    val activeIds = snapshots.map { it.id }.toSet()
                    lastPersisted.keys.retainAll(activeIds)
                    createdAtById.keys.retainAll(activeIds)
                    for (s in snapshots) {
                        if (lastPersisted[s.id] == s) continue
                        val createdAt = createdAtById.getOrPut(s.id) { now }
                        dao.upsert(
                            DownloadRecordEntity(
                                id = s.id,
                                url = s.url,
                                title = s.title,
                                mode = s.mode,
                                folderName = s.folderName,
                                status = s.status,
                                errorMessage = s.errorMessage,
                                createdAtMillis = createdAt,
                                updatedAtMillis = now
                            )
                        )
                        lastPersisted[s.id] = s
                    }
                }
        }
    }

    /**
     * Inicializa el motor de descargas, limpieza temporal y recuperación de portadas únicamente
     * cuando el usuario abre la interfaz o solicita una descarga, manteniendo el arranque de
     * `PlaybackService` en segundo plano ultraligero.
     */
    fun ensureForegroundServicesInitialized() {
        if (!foregroundServicesStarted.compareAndSet(false, true)) return
        appScope.launch {
            appUpdateManager.cleanupStaleApks()
            TempStorageCleaner.cleanDirectory(
                dir = File(vaultPolicy.tempDir()),
                maxAgeMillis = 12L * 60L * 60L * 1000L
            )
            if (engineBridge.ensureInitialized()) {
                val now = System.currentTimeMillis()
                val lastCheck = configRepo.getLastYtDlpUpdateCheckMillis()
                val staleCheck = (now - lastCheck) >= YTDLP_AUTO_UPDATE_INTERVAL_MS
                val ver = engineBridge.state.value.ytdlpVersion
                if (staleCheck && EngineDiagnostics.isVersionOutdated(ver) && isNetworkConnected()) {
                    configRepo.saveLastYtDlpUpdateCheckMillis(now)
                    engineBridge.updateYtDlp(nightly = false)
                }
            }
        }
        appScope.launch {
            if (!isNetworkConnected()) return@launch
            val fromIndex = runCatching { database.downloadedMediaDao().getAll().map { it.videoId } }
                .getOrDefault(emptyList())
            val fromRecords = runCatching {
                database.downloadRecordDao().getCompletedOnce()
                    .mapNotNull { UrlExtractor.extractYouTubeVideoId(it.url) }
            }.getOrDefault(emptyList())

            val missingIds = (fromIndex + fromRecords)
                .distinct()
                .filter { YOUTUBE_VIDEO_ID_REGEX.matches(it) && coverArtStore.existingCoverFile(it) == null }

            if (missingIds.isNotEmpty()) {
                val savedCount = AtomicInteger(0)
                missingIds.map { vid ->
                    async {
                        metadataSemaphore.withPermit {
                            val file = coverArtStore.saveCoverForVideoId(vid)
                            if (file != null && savedCount.incrementAndGet() % 6 == 0) {
                                notifyCoverArtUpdated()
                            }
                        }
                    }
                }.awaitAll()
                if (savedCount.get() > 0) {
                    notifyCoverArtUpdated()
                }
            }
        }
    }

    private fun isNetworkConnected(): Boolean = runCatching {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return@runCatching false
        val network = cm.activeNetwork ?: return@runCatching false
        val caps = cm.getNetworkCapabilities(network) ?: return@runCatching false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }.getOrDefault(false)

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

    fun hasStoragePermission(): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        runCatching { Environment.isExternalStorageManager() }.getOrDefault(false)
    } else {
        ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.WRITE_EXTERNAL_STORAGE
        ) == PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
    }

    fun enqueueDownloads(
        urls: List<String>,
        config: DownloadConfig,
        bypassArchive: Boolean = false,
        prefilledMeta: Map<String, Pair<String, String?>> = emptyMap(),
        replaceTargetPath: String? = null
    ): Int {
        if (urls.isEmpty() || !hasStoragePermission()) return 0
        ensureForegroundServicesInitialized()
        val created = queueEngine.enqueue(
            urls = urls,
            config = config,
            bypassArchive = bypassArchive,
            prefilledMeta = prefilledMeta,
            replaceTargetPath = replaceTargetPath
        )
        if (created.isEmpty()) return 0
        DownloadForegroundService.start(this)
        for (task in created) {
            if (prefilledMeta[task.url] == null && UrlExtractor.isYouTubeUrl(task.url)) {
                appScope.launch {
                    metadataSemaphore.withPermit {
                        val meta = MediaMetadataResolver.resolve(task.url)
                        queueEngine.updateMetadata(task.id, meta.title, meta.thumbnailUrl)
                    }
                }
            }
        }
        return created.size
    }

    fun retryDownload(taskId: String) {
        if (!hasStoragePermission()) return
        val existing = queueEngine.tasks.value.firstOrNull { it.id == taskId } ?: return
        if (queueEngine.retry(taskId)) {
            DownloadForegroundService.start(this)
            if (existing.title.isBlank() && UrlExtractor.isYouTubeUrl(existing.url)) {
                appScope.launch {
                    metadataSemaphore.withPermit {
                        val meta = MediaMetadataResolver.resolve(existing.url)
                        queueEngine.updateMetadata(existing.id, meta.title, meta.thumbnailUrl)
                    }
                }
            }
        }
    }

    companion object {
        private const val YTDLP_AUTO_UPDATE_INTERVAL_MS = 24L * 60L * 60L * 1000L
        private val YOUTUBE_VIDEO_ID_REGEX = Regex("""^[A-Za-z0-9_-]{11}$""")
    }

    override fun onTerminate() {
        appScope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
        if (::database.isInitialized) {
            runCatching { database.close() }
        }
        super.onTerminate()
    }

    fun retryAllFailedDownloads(): Int {
        if (!hasStoragePermission()) return 0
        val count = queueEngine.retryAllFailed()
        if (count > 0) {
            DownloadForegroundService.start(this)
        }
        return count
    }
}
