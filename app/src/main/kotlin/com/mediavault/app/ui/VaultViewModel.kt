package com.mediavault.app.ui

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.content.IntentSender
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.mediavault.app.BuildConfig
import com.mediavault.app.MediaVaultApp
import com.mediavault.app.R
import com.mediavault.app.ui.theme.AppLanguage
import com.mediavault.app.ui.theme.localizedLabel
import com.mediavault.app.ui.theme.withAppLanguage
import com.mediavault.app.data.AccentPalette
import com.mediavault.app.data.BackgroundStyle
import com.mediavault.app.data.ConfigRepository
import com.mediavault.app.data.DetectedLocalAudioFolder
import com.mediavault.app.data.DownloadedMediaEntity
import com.mediavault.app.data.DriveAuthOutcome
import com.mediavault.app.data.ListeningEventEntity
import com.mediavault.app.data.LocalFileTransferSummary
import com.mediavault.app.data.LocalMediaMetadataEntity
import com.mediavault.app.data.LoadedLyrics
import com.mediavault.app.data.LyricsCandidate
import com.mediavault.app.data.MappedFolderEntity
import com.mediavault.app.data.PlaylistEntryEntity
import com.mediavault.app.data.ThemeMode
import com.mediavault.app.data.UserPlaylistEntity
import com.mediavault.app.data.VaultFolderInfo
import com.mediavault.app.data.VaultMediaItem
import com.mediavault.app.data.VaultSortOrder
import com.mediavault.app.engine.EngineState
import com.mediavault.app.player.AudioEqualizerPreset
import com.mediavault.app.player.PlayerUiState
import com.mediavault.app.update.AppUpdatePhase
import com.mediavault.app.update.AppUpdateState
import com.mediavault.core.importer.ImportMatchConfidence
import com.mediavault.core.importer.ImportedPlaylistMetadata
import com.mediavault.core.importer.ImportedSourceTrack
import com.mediavault.core.importer.LocalPlaylistTrackSnapshot
import com.mediavault.core.importer.PlaylistCsvParser
import com.mediavault.core.importer.PlaylistImportMatcher
import com.mediavault.core.importer.PlaylistSyncDiffer
import com.mediavault.core.importer.RankedImportCandidate
import com.mediavault.core.importer.SpotifyEntityKind
import com.mediavault.core.importer.VaultMatchIndexItem
import com.mediavault.core.importer.VersionIteratorMode
import com.mediavault.core.stats.ListeningEventRecord
import com.mediavault.core.stats.ListeningStatsCalculator
import com.mediavault.core.stats.ListeningStatsSummary
import com.mediavault.core.stats.StatsTimeWindow
import com.mediavault.core.library.FolderDuplicatePolicy
import com.mediavault.core.library.FolderDuplicateReport
import com.mediavault.core.library.FolderFileCandidate
import com.mediavault.core.library.MappedFolderNoiseFilter
import com.mediavault.core.library.MetadataCleaner
import com.mediavault.core.library.MetadataIntegrityGuard
import com.mediavault.core.library.PlaylistOrderHelper
import com.mediavault.core.library.SemanticCandidate
import com.mediavault.core.library.SemanticDuplicateGroup
import com.mediavault.core.library.SemanticDuplicatePolicy
import com.mediavault.core.library.SessionSnapshot
import com.mediavault.core.library.TrackVersionSwapPolicy
import com.mediavault.core.model.ClipRange
import com.mediavault.core.model.DownloadConfig
import com.mediavault.core.model.MediaMode
import com.mediavault.core.player.PlayableTrack
import com.mediavault.core.player.RepeatMode
import com.mediavault.core.queue.DownloadStatus
import com.mediavault.core.queue.DownloadTask
import com.mediavault.core.repair.RepairSummary
import com.mediavault.core.search.SearchResult
import com.mediavault.core.storage.DuplicateAction
import com.mediavault.core.storage.DuplicateConflict
import com.mediavault.core.storage.DuplicateDetector
import com.mediavault.core.storage.IndexedMediaRecord
import com.mediavault.core.storage.PendingDownloadCandidate
import com.mediavault.core.storage.VaultPathPolicy
import com.mediavault.core.update.ChangelogEntry
import com.mediavault.core.update.ChangelogParser
import com.mediavault.core.update.GitHubReleaseParser
import com.mediavault.core.update.UpdateResult
import com.mediavault.core.url.UrlExtractor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.lang.ref.WeakReference
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import kotlin.random.Random

enum class VaultTab(val label: String) {
    HOME("Inicio"),
    QUEUE("Cola"),
    VAULT("Bóveda"),
    SETTINGS("Ajustes")
}

enum class VaultSubTab(val label: String) {
    FOLDERS("Carpetas"),
    SONGS("Canciones"),
    PLAYLISTS("Playlists"),
    VIDEOS("Videos"),
    CLIPS("Clips"),
    ARTISTS("Artistas")
}

data class UserPlaylistUi(
    val id: Long,
    val name: String,
    val isFavorites: Boolean,
    val sortMode: String = UserPlaylistEntity.SORT_CUSTOM,
    val trackPaths: List<String> = emptyList(),
    val coverPath: String? = null,
    val sourceUrl: String? = null,
    val lastSyncedAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L
)

enum class SettingsSection(val title: String) {
    HUB("Ajustes"),
    ADDONS("Complementos"),
    STATS("Estadísticas"),
    DOWNLOADS("Descargas"),
    STORAGE("Almacenamiento"),
    UPDATES("Actualizaciones"),
    APPEARANCE("Apariencia"),
    ABOUT("Acerca de YtDw"),
    CHANGELOGS("Historial de cambios")
}

data class MetadataCleanProposal(
    val filePath: String,
    val currentTitle: String,
    val currentArtist: String?,
    val proposedTitle: String,
    val proposedArtist: String?,
    val proposedVariantTag: String?
)

data class TrackLyricsUiState(
    val trackId: String = "",
    val isLoading: Boolean = false,
    val loaded: LoadedLyrics? = null,
    val errorMessage: String? = null,
    val candidates: List<LyricsCandidate> = emptyList(),
    val isSearchingCandidates: Boolean = false
)

enum class ImportItemBucket {
    IN_VAULT,
    EXACT_READY,
    NEEDS_REVIEW,
    NOT_FOUND
}

data class SpotifyImportItemUi(
    val source: ImportedSourceTrack,
    val bucket: ImportItemBucket,
    val vaultMatchPath: String? = null,
    val selectedCandidate: SearchResult? = null,
    val alternatives: List<RankedImportCandidate> = emptyList(),
    val matchReason: String = "",
    val isSelectedForDownload: Boolean = false,
    val isIteratingVersions: Boolean = false
)

data class SpotifyImportUiState(
    val isOpen: Boolean = false,
    val sourceUrl: String = "",
    val isFetchingPlaylist: Boolean = false,
    val isMatchingTracks: Boolean = false,
    val matchedProgress: Int = 0,
    val totalToMatch: Int = 0,
    val playlistTitle: String = "",
    val playlistCoverUrl: String? = null,
    val infoNote: String? = null,
    val isTruncatedAt100: Boolean = false,
    val detectedCsvPath: String? = null,
    val detectedCsvName: String? = null,
    val detectedCsvTrackCount: Int = 0,
    val items: List<SpotifyImportItemUi> = emptyList(),
    val errorMessage: String? = null,
    val activePreviewKey: String? = null,
    val loadingPreviewKey: String? = null
)

data class TrackVersionSwapUiState(
    val isOpen: Boolean = false,
    val targetItem: VaultMediaItem? = null,
    val customQuery: String = "",
    val selectedMode: VersionIteratorMode = VersionIteratorMode.OFFICIAL,
    val keepOriginalMetadata: Boolean = true,
    val isSearching: Boolean = false,
    val candidates: List<RankedImportCandidate> = emptyList(),
    val selectedCandidate: SearchResult? = null,
    val activePreviewKey: String? = null,
    val loadingPreviewKey: String? = null,
    val errorMessage: String? = null
)

data class VaultLibraryUiState(
    val audioFolders: List<VaultFolderInfo> = emptyList(),
    val videoFolders: List<VaultFolderInfo> = emptyList(),
    val items: List<VaultMediaItem> = emptyList(),
    val unidentifiedItems: List<VaultMediaItem> = emptyList(),
    val mappedFolders: List<MappedFolderEntity> = emptyList(),
    val playlists: List<UserPlaylistUi> = emptyList(),
    val favoritePaths: Set<String> = emptySet(),
    val duplicateReportByFolder: Map<String, FolderDuplicateReport> = emptyMap(),
    val globalDuplicateReport: FolderDuplicateReport = FolderDuplicateReport(),
    val isCleaningDuplicates: Boolean = false,
    val semanticDuplicateGroups: List<SemanticDuplicateGroup> = emptyList(),
    val isScanningSemanticDuplicates: Boolean = false,
    val hiddenByNoiseShieldCount: Int = 0,
    val isIndexingMetadata: Boolean = false,
    val freeStorageGb: Double = 0.0,
    val cacheSizeBytes: Long = 0L,
    val isLoading: Boolean = false
)

private data class PendingConflictContext(
    val conflict: DuplicateConflict,
    val config: DownloadConfig,
    val thumbnailUrl: String?
)

class VaultViewModel(application: Application) : AndroidViewModel(application) {

    private val app: MediaVaultApp = application as MediaVaultApp

    val config: StateFlow<DownloadConfig> = app.configRepo.configFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DownloadConfig())

    val themeMode: StateFlow<ThemeMode> = app.configRepo.themeModeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ThemeMode.OLED_DARK)

    val appLanguage: StateFlow<AppLanguage> = app.configRepo.appLanguageFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppLanguage.SYSTEM)

    val isCloudSyncSupported: Boolean get() = app.driveSyncManager.isSupported

    val accentColorArgb: StateFlow<Int> = app.configRepo.accentColorArgbFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AccentPalette.DEFAULT_ACCENT_ARGB)

    val backgroundStyle: StateFlow<BackgroundStyle> = app.configRepo.backgroundStyleFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BackgroundStyle.RIBBONS)

    val githubRepo: StateFlow<String> = app.configRepo.githubRepoFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BuildConfig.GITHUB_REPO)

    val includePrereleases: StateFlow<Boolean> = app.configRepo.includePrereleasesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BuildConfig.VERSION_NAME.contains('-'))

    val reduceAnimations: StateFlow<Boolean> = app.configRepo.reduceAnimationsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val useOriginalCoverAspect: StateFlow<Boolean> = app.configRepo.useOriginalCoverAspectFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val recentSearches: StateFlow<List<String>> = app.configRepo.recentSearchesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val pinnedFolders: StateFlow<Set<String>> = app.configRepo.pinnedFoldersFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    val vaultSortOrder: StateFlow<VaultSortOrder> = app.configRepo.vaultSortOrderFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), VaultSortOrder.RECENT)

    val minMappedAudioDurationSec: StateFlow<Int> = app.configRepo.minMappedAudioDurationSecFlow
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            ConfigRepository.DEFAULT_MIN_MAPPED_DURATION_SEC
        )

    val excludeNoisyFolders: StateFlow<Boolean> = app.configRepo.excludeNoisyFoldersFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val cloudSyncEnabled: StateFlow<Boolean> = app.configRepo.cloudSyncEnabledFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val lastCloudSyncMillis: StateFlow<Long> = app.configRepo.lastCloudSyncMillisFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    private val _isSyncingCloud = MutableStateFlow(false)
    val isSyncingCloud: StateFlow<Boolean> = _isSyncingCloud.asStateFlow()

    private val _pendingDriveConsentIntent = MutableStateFlow<IntentSender?>(null)
    val pendingDriveConsentIntent: StateFlow<IntentSender?> = _pendingDriveConsentIntent.asStateFlow()

    val installedSigningSha1: String = app.driveSyncManager.getInstalledSigningSha1().orEmpty()

    private val _cloudSyncLastError = MutableStateFlow<String?>(null)
    val cloudSyncLastError: StateFlow<String?> = _cloudSyncLastError.asStateFlow()

    private val _dismissedUpdateTag = MutableStateFlow<String?>(null)
    val dismissedUpdateTag: StateFlow<String?> = _dismissedUpdateTag.asStateFlow()

    @Volatile
    private var lastUpdateCheckElapsedMs: Long = 0L

    private val listeningStatsMutex = Mutex()
    private var statsTrackedTrack: PlayableTrack? = null
    private var statsTrackedSessionToken: Long = -1L
    private var statsTrackedDurationMs: Long = 0L
    private var statsPlayingSinceElapsedMs: Long? = null
    private var statsAccumulatedMs: Long = 0L
    private var statsActiveRowId: Long? = null
    private var liveListenCommitJob: Job? = null

    private val requestedCoverBackfills = Collections.synchronizedSet(HashSet<String>())
    private val libraryRefreshMutex = Mutex()
    private val playlistsMutationMutex = Mutex()
    private val desiredFavoriteState = ConcurrentHashMap<String, Boolean>()
    private val contentSignatureCache = ConcurrentHashMap<String, String>()
    private var debouncedRefreshJob: Job? = null
    private var debouncedSessionSaveJob: Job? = null
    private var metadataIndexJob: Job? = null
    private var duplicateScanJob: Job? = null
    private var playlistOrderSaveJob: Job? = null
    @Volatile
    private var sessionRestored = false
    @Volatile
    private var legacyMigrationChecked = false
    @Volatile
    private var lastLibraryRefreshElapsedMs: Long = 0L
    @Volatile
    private var statsDirty = false

    val engineState: StateFlow<EngineState> = app.engineBridge.state

    val appUpdateState: StateFlow<AppUpdateState> = app.appUpdateManager.state

    val tasks: StateFlow<List<DownloadTask>> = app.queueEngine.tasks

    val hasActiveDownloads: StateFlow<Boolean> = app.queueEngine.tasks
        .map { list ->
            list.any {
                it.status == DownloadStatus.DOWNLOADING ||
                    it.status == DownloadStatus.POST_PROCESSING ||
                    it.status == DownloadStatus.QUEUED
            }
        }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val playerState: StateFlow<PlayerUiState> = app.playerController.uiState

    val playbackPositionMs: StateFlow<Long> = app.playerController.playbackPositionMs

    val sleepTimerRemainingSeconds: StateFlow<Long> = app.playerController.sleepTimerRemainingSeconds

    val activeExoPlayer: StateFlow<ExoPlayer?> = app.playerController.activeExoPlayer

    private val _selectedTab = MutableStateFlow(VaultTab.HOME)
    val selectedTab: StateFlow<VaultTab> = _selectedTab.asStateFlow()

    private val _vaultSubTab = MutableStateFlow(VaultSubTab.FOLDERS)
    val vaultSubTab: StateFlow<VaultSubTab> = _vaultSubTab.asStateFlow()

    private val _vaultOpenFolder = MutableStateFlow<String?>(null)
    val vaultOpenFolder: StateFlow<String?> = _vaultOpenFolder.asStateFlow()

    private val _vaultOpenPlaylistId = MutableStateFlow<Long?>(null)
    val vaultOpenPlaylistId: StateFlow<Long?> = _vaultOpenPlaylistId.asStateFlow()

    private val _suggestedLocalFolders = MutableStateFlow<List<Pair<String, String>>>(emptyList())
    val suggestedLocalFolders: StateFlow<List<Pair<String, String>>> = _suggestedLocalFolders.asStateFlow()

    private val _settingsSection = MutableStateFlow(SettingsSection.HUB)
    val settingsSection: StateFlow<SettingsSection> = _settingsSection.asStateFlow()

    private val _urlInput = MutableStateFlow("")
    val urlInput: StateFlow<String> = _urlInput.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchSuggestions = MutableStateFlow<List<String>>(emptyList())
    val searchSuggestions: StateFlow<List<String>> = _searchSuggestions.asStateFlow()

    private var suggestionsJob: Job? = null

    private val _searchResults = MutableStateFlow<List<SearchResult>>(emptyList())
    val searchResults: StateFlow<List<SearchResult>> = _searchResults.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    private val _searchError = MutableStateFlow<String?>(null)
    val searchError: StateFlow<String?> = _searchError.asStateFlow()

    private val _isResolvingLinks = MutableStateFlow(false)
    val isResolvingLinks: StateFlow<Boolean> = _isResolvingLinks.asStateFlow()

    private val conflictContexts = mutableListOf<PendingConflictContext>()
    private val _pendingConflicts = MutableStateFlow<List<DuplicateConflict>>(emptyList())
    val pendingConflicts: StateFlow<List<DuplicateConflict>> = _pendingConflicts.asStateFlow()

    private val _changelogs = MutableStateFlow<List<ChangelogEntry>>(emptyList())
    val changelogs: StateFlow<List<ChangelogEntry>> = _changelogs.asStateFlow()

    private val _completedPulseCount = MutableStateFlow(0)
    val completedPulseCount: StateFlow<Int> = _completedPulseCount.asStateFlow()

    private val _hasStoragePermission = MutableStateFlow(checkStoragePermission())
    val hasStoragePermission: StateFlow<Boolean> = _hasStoragePermission.asStateFlow()

    private val _libraryState = MutableStateFlow(VaultLibraryUiState(isLoading = true))
    val libraryState: StateFlow<VaultLibraryUiState> = _libraryState.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    private val _pendingInstallApkPath = MutableStateFlow<String?>(null)
    val pendingInstallApkPath: StateFlow<String?> = _pendingInstallApkPath.asStateFlow()

    private val _quickShareDownloadUrl = MutableStateFlow<String?>(null)
    val quickShareDownloadUrl: StateFlow<String?> = _quickShareDownloadUrl.asStateFlow()

    private val _lyricsState = MutableStateFlow(TrackLyricsUiState())
    val lyricsState: StateFlow<TrackLyricsUiState> = _lyricsState.asStateFlow()
    private var lyricsLoadJob: Job? = null
    private var duplicateCleanJob: Job? = null

    private data class PendingSpotifyTrackMeta(
        val track: ImportedSourceTrack,
        val youtubeTitle: String,
        val playlistId: Long,
        val targetFolder: String,
        val coverPath: String?
    )

    private data class PendingSpotifyPlaylistPlan(
        val playlistId: Long,
        val orderedTokens: List<String> // "PATH:<absPath>" o "VID:<videoId>"
    )

    private data class PendingTrackVersionSwap(
        val taskId: String,
        val oldItem: VaultMediaItem,
        val candidate: SearchResult,
        val mode: VersionIteratorMode,
        val keepOriginalMetadata: Boolean
    )

    private val _spotifyImportState = MutableStateFlow(SpotifyImportUiState())
    val spotifyImportState: StateFlow<SpotifyImportUiState> = _spotifyImportState.asStateFlow()

    private val _trackVersionSwapState = MutableStateFlow(TrackVersionSwapUiState())
    val trackVersionSwapState: StateFlow<TrackVersionSwapUiState> = _trackVersionSwapState.asStateFlow()
    private var trackVersionSearchJob: Job? = null
    private val pendingTrackVersionSwaps = java.util.concurrent.ConcurrentHashMap<String, PendingTrackVersionSwap>()
    private val versionSwapMutex = Mutex()

    private data class CachedPreviewStream(
        val url: String,
        val headers: Map<String, String> = emptyMap(),
        val resolvedAtMs: Long = System.currentTimeMillis()
    )

    private var spotifyAnalyzeJob: Job? = null
    private var previewPrefetchJob: Job? = null
    private var previewResolveJob: Job? = null
    private var previewPlayJob: Job? = null
    @Volatile
    private var previewExoPlayer: ExoPlayer? = null
    private var previewAutoStopJob: Job? = null
    private val previewRequestSeq = java.util.concurrent.atomic.AtomicLong(0L)
    private var activeDetectedCsvFilePath: String? = null
    private val previewStreamUrlCache = java.util.concurrent.ConcurrentHashMap<String, CachedPreviewStream>()
    private val pendingSpotifyMetaByVideoId = java.util.concurrent.ConcurrentHashMap<String, PendingSpotifyTrackMeta>()
    private val pendingSpotifyPlans = java.util.concurrent.CopyOnWriteArrayList<PendingSpotifyPlaylistPlan>()
    private val dismissedCsvPaths = Collections.synchronizedSet(HashSet<String>())
    private var searchJob: Job? = null
    private val previewStreamResolver by lazy {
        com.mediavault.app.player.InnerTubeStreamResolver(app.engineBridge, app.diagnosticLogger)
    }

    private val _isScanningMissingCovers = MutableStateFlow(false)
    val isScanningMissingCovers: StateFlow<Boolean> = _isScanningMissingCovers.asStateFlow()
    private val _coverScanProgress = MutableStateFlow<Pair<Int, Int>>(0 to 0)
    val coverScanProgress: StateFlow<Pair<Int, Int>> = _coverScanProgress.asStateFlow()

    private val _isScanningMissingLyrics = MutableStateFlow(false)
    val isScanningMissingLyrics: StateFlow<Boolean> = _isScanningMissingLyrics.asStateFlow()
    private val _lyricsScanProgress = MutableStateFlow<Pair<Int, Int>>(0 to 0)
    val lyricsScanProgress: StateFlow<Pair<Int, Int>> = _lyricsScanProgress.asStateFlow()

    private val _isRepairingMetadata = MutableStateFlow(false)
    val isRepairingMetadata: StateFlow<Boolean> = _isRepairingMetadata.asStateFlow()

    private val _statsWindow = MutableStateFlow(StatsTimeWindow.ALL_TIME)
    val statsWindow: StateFlow<StatsTimeWindow> = _statsWindow.asStateFlow()

    private val _listeningStats = MutableStateFlow(ListeningStatsSummary(StatsTimeWindow.ALL_TIME))
    val listeningStats: StateFlow<ListeningStatsSummary> = _listeningStats.asStateFlow()

    val vaultRootPath: String get() = app.vaultPolicy.rootDir

    fun ensureForegroundServicesInitialized() {
        app.ensureForegroundServicesInitialized()
    }

    init {
        restoreSessionAndLoadLibrary()
        loadChangelogs()
        checkAppUpdate(silent = true)
        observeDownloadCompletions()
        observeCoverArtUpdates()
        observePlayerSessionPersistence()
        observeListeningEvents()
    }

    private fun restoreSessionAndLoadLibrary() {
        viewModelScope.launch(Dispatchers.IO) {
            // 1. Restaurar instantáneamente pestaña/carpeta/playlist sin bloquear por escaneos externos
            val snapshot = app.configRepo.loadSessionSnapshotOnce()
            if (snapshot != null) {
                runCatching { VaultTab.valueOf(snapshot.tabName) }.getOrNull()?.let { tab ->
                    if (_urlInput.value.isBlank()) _selectedTab.value = tab
                }
                runCatching { VaultSubTab.valueOf(snapshot.vaultSubTabName) }.getOrNull()?.let { sub ->
                    _vaultSubTab.value = sub
                }
                _vaultOpenFolder.value = snapshot.vaultOpenFolder
                _vaultOpenPlaylistId.value = snapshot.vaultOpenPlaylistId
            }

            // 2. Poblar accesos rápidos estándar (< 1 ms, cero barrido recursivo en arranque)
            _suggestedLocalFolders.value = app.libraryRepo.quickDefaultSuggestedLocalFolders()

            // 2b. Reparación única y conservadora de nombres/portadas cruzadas por descargas paralelas previas
            if (!app.configRepo.isMetadataCrossRepairV1Done()) {
                val repaired = runCatching { repairCrossedMetadataInternal() }.getOrDefault(0)
                app.configRepo.markMetadataCrossRepairV1Done()
                if (repaired > 0) {
                    app.diagnosticLogger.log(
                        "META_REPAIR",
                        "Reparación automática inicial restauró $repaired pista(s) con nombre o portada cruzada"
                    )
                }
            }

            // 3. Cargar inmediatamente la Bóveda para que aparezca al instante al abrir la app
            refreshLibraryInternal()
            refreshListeningStatsInternal()

            // 4. Restaurar cola en pausa lista para reproducir en 1 toque
            if (snapshot != null && snapshot.queueTrackPaths.isNotEmpty() && playerState.value.currentTrack == null) {
                val itemsByPath = _libraryState.value.items.associateBy { it.path }
                val restoredTracks = snapshot.queueTrackPaths.mapNotNull { path ->
                    val existingItem = itemsByPath[path]
                    if (existingItem != null) {
                        existingItem.toPlayableTrack()
                    } else {
                        val file = File(path)
                        if (file.isFile) {
                            val isVideo = file.extension.lowercase() in setOf("mp4", "mkv", "webm", "mov")
                            PlayableTrack(
                                id = file.absolutePath,
                                title = file.nameWithoutExtension.ifBlank { file.name },
                                subtitle = file.parentFile?.name ?: "Bóveda",
                                sourceUri = file.absolutePath,
                                isLocal = true,
                                isVideo = isVideo,
                                folderName = file.parentFile?.name
                            )
                        } else null
                    }
                }
                if (restoredTracks.isNotEmpty()) {
                    val safeIdx = snapshot.currentIndex.coerceIn(0, restoredTracks.lastIndex)
                    val curItem = itemsByPath[restoredTracks[safeIdx].sourceUri]
                    val repMode = runCatching { RepeatMode.valueOf(snapshot.repeatModeName) }
                        .getOrDefault(RepeatMode.OFF)
                    app.playerController.restoreOfflineQueuePaused(
                        tracks = restoredTracks,
                        startIndex = safeIdx,
                        positionMs = snapshot.positionMs,
                        durationMs = curItem?.durationMs ?: 0L,
                        shuffle = snapshot.shuffleEnabled,
                        repeatMode = repMode
                    )
                }
            }
            sessionRestored = true
        }
    }

    private fun observePlayerSessionPersistence() {
        var lastTrackId: String? = null
        var lastPlaying = false
        viewModelScope.launch(Dispatchers.IO) {
            playerState
                .map { st -> Triple(st.currentTrack?.id, st.currentTrack?.isEphemeral == true, st.isPlaying) }
                .distinctUntilChanged()
                .collect { (trackId, isEphemeral, isPlaying) ->
                    if (!sessionRestored || isEphemeral) return@collect
                    val trackChanged = trackId != null && trackId != lastTrackId
                    val pausedJustNow = lastPlaying && !isPlaying && trackId != null
                    lastTrackId = trackId
                    lastPlaying = isPlaying
                    if (trackChanged || pausedJustNow) {
                        debouncedSessionSaveJob?.cancel()
                        debouncedSessionSaveJob = viewModelScope.launch(Dispatchers.IO) {
                            delay(2_500L)
                            persistSessionSnapshotNow()
                        }
                    }
                }
        }
    }

    fun persistSessionSnapshot() {
        syncLiveListeningStatsNow(refreshUi = false)
        debouncedSessionSaveJob?.cancel()
        // Usar app.appScope para que finalizar la Activity no cancele el guardado de posición/escuchas
        app.appScope.launch(Dispatchers.IO) {
            persistSessionSnapshotNow()
        }
    }

    private suspend fun persistSessionSnapshotNow() {
        val st = playerState.value
        val track = st.currentTrack
        if (track?.isEphemeral == true) return
        val fullPaths = if (track != null && track.isLocal) {
            st.queueState.orderedTracks.filter { it.isLocal && !it.isEphemeral }.map { it.sourceUri }
        } else {
            emptyList()
        }
        val maxPaths = SessionSnapshot.MAX_PERSISTED_QUEUE_ITEMS
        val rawIdx = if (fullPaths.isNotEmpty()) {
            st.queueState.orderPosition.coerceIn(0, fullPaths.lastIndex)
        } else 0
        // Ventana centrada alrededor de la pista actual cuando la cola excede el límite de sesión
        val (queuePaths, currentIdx) = if (fullPaths.size <= maxPaths) {
            fullPaths to rawIdx
        } else {
            val start = (rawIdx - 50).coerceIn(0, fullPaths.size - maxPaths)
            fullPaths.subList(start, start + maxPaths) to (rawIdx - start)
        }
        val snapshot = SessionSnapshot(
            tabName = _selectedTab.value.name,
            vaultSubTabName = _vaultSubTab.value.name,
            vaultOpenFolder = _vaultOpenFolder.value,
            vaultOpenPlaylistId = _vaultOpenPlaylistId.value,
            queueTrackPaths = queuePaths,
            currentIndex = currentIdx,
            positionMs = if (queuePaths.isNotEmpty()) playbackPositionMs.value.coerceAtLeast(0L) else 0L,
            shuffleEnabled = st.queueState.shuffleEnabled,
            repeatModeName = st.queueState.repeatMode.name
        )
        runCatching { app.configRepo.saveSessionSnapshot(snapshot) }
    }

    private fun observeCoverArtUpdates() {
        viewModelScope.launch(Dispatchers.IO) {
            app.coverArtRevision.drop(1).collect {
                scheduleDebouncedLibraryRefresh(delayMs = 1_400L, skipIndexing = true)
            }
        }
    }

    private fun observeDownloadCompletions() {
        var lastCompletedCount = 0
        viewModelScope.launch {
            tasks.collect { list ->
                if (pendingTrackVersionSwaps.isNotEmpty()) {
                    val tasksById = list.associateBy { it.id }
                    var hasCompletedSwap = false
                    for (swapTaskId in pendingTrackVersionSwaps.keys.toList()) {
                        when (tasksById[swapTaskId]?.status) {
                            DownloadStatus.COMPLETED -> hasCompletedSwap = true
                            DownloadStatus.CANCELLED -> {
                                pendingTrackVersionSwaps.remove(swapTaskId)
                                app.engineBridge.consumeStagedSwapFile(swapTaskId)?.parentFile?.let { dir ->
                                    if (dir.name.startsWith("swap_")) runCatching { dir.deleteRecursively() }
                                }
                            }
                            else -> Unit
                        }
                    }
                    if (hasCompletedSwap) {
                        viewModelScope.launch(Dispatchers.IO) {
                            applyPendingTrackVersionSwapsSuspend()
                        }
                    }
                }
                val completedNow = list.count { it.status == DownloadStatus.COMPLETED }
                if (completedNow > lastCompletedCount) {
                    _completedPulseCount.value += 1
                    val hasActive = list.any {
                        it.status == DownloadStatus.QUEUED ||
                            it.status == DownloadStatus.DOWNLOADING ||
                            it.status == DownloadStatus.POST_PROCESSING
                    }
                    // Agrupa metadatos + refresco de Bóveda mientras siguen bajando pistas para evitar
                    // saltos bruscos de lista y refrescos concurrentes dentro de la carpeta destino.
                    scheduleDebouncedLibraryRefresh(
                        delayMs = if (hasActive) 2_400L else 450L,
                        skipIndexing = hasActive,
                        applyPendingSpotifyMeta = true
                    )
                }
                lastCompletedCount = completedNow
            }
        }
    }

    private fun scheduleDebouncedLibraryRefresh(
        delayMs: Long,
        skipIndexing: Boolean = false,
        applyPendingSpotifyMeta: Boolean = false
    ) {
        debouncedRefreshJob?.cancel()
        debouncedRefreshJob = viewModelScope.launch(Dispatchers.IO) {
            delay(delayMs)
            if (applyPendingSpotifyMeta) {
                applyPendingSpotifyMetadataSuspend()
            }
            refreshLibraryInternal(skipIndexing = skipIndexing)
        }
    }

    private fun loadChangelogs() {
        viewModelScope.launch(Dispatchers.IO) {
            val loaded = runCatching {
                val assetManager = app.assets
                val files = assetManager.list("changelogs").orEmpty()
                val byName = LinkedHashMap<String, String>()
                for (name in files) {
                    if (!name.endsWith(".md", ignoreCase = true)) continue
                    val content = assetManager.open("changelogs/$name").bufferedReader(Charsets.UTF_8).use { it.readText() }
                    byName[name] = content
                }
                ChangelogParser.parseAll(byName)
            }.getOrDefault(emptyList())
            _changelogs.value = loaded
        }
    }

    fun selectTab(tab: VaultTab) {
        if (tab == VaultTab.SETTINGS && _selectedTab.value == VaultTab.SETTINGS) {
            _settingsSection.value = SettingsSection.HUB
        }
        _selectedTab.value = tab
        if (tab == VaultTab.VAULT || tab == VaultTab.SETTINGS) {
            val now = SystemClock.elapsedRealtime()
            val needsRefresh = _libraryState.value.items.isEmpty() ||
                now - lastLibraryRefreshElapsedMs >= TAB_REFRESH_THROTTLE_MS
            if (needsRefresh) {
                refreshLibrary()
            }
        }
        if (tab == VaultTab.SETTINGS) {
            syncLiveListeningStatsNow()
        }
        if (sessionRestored) persistSessionSnapshot()
    }

    fun setVaultSubTab(subTab: VaultSubTab) {
        _vaultSubTab.value = subTab
        if (subTab != VaultSubTab.FOLDERS) _vaultOpenFolder.value = null
        if (subTab != VaultSubTab.PLAYLISTS) _vaultOpenPlaylistId.value = null
        if (sessionRestored) persistSessionSnapshot()
    }

    fun setVaultOpenFolder(folderName: String?) {
        _vaultOpenFolder.value = folderName
        if (sessionRestored) persistSessionSnapshot()
    }

    fun setVaultOpenPlaylistId(playlistId: Long?) {
        _vaultOpenPlaylistId.value = playlistId
        if (sessionRestored) persistSessionSnapshot()
    }

    fun setMinMappedAudioDurationSec(seconds: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            app.configRepo.saveMinMappedAudioDurationSec(seconds)
            refreshLibraryInternal(skipIndexing = true)
            _feedbackMessage.value = if (seconds == 0) {
                app.getLocalizedString(R.string.vm_min_duration_disabled)
            } else {
                app.getLocalizedString(R.string.vm_min_duration_enabled, seconds)
            }
        }
    }

    fun setExcludeNoisyFolders(exclude: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            app.configRepo.saveExcludeNoisyFolders(exclude)
            refreshLibraryInternal(skipIndexing = false)
        }
    }

    fun openSettingsSection(section: SettingsSection) {
        _settingsSection.value = section
        _selectedTab.value = VaultTab.SETTINGS
        refreshLibrary()
        if (section == SettingsSection.STATS) {
            syncLiveListeningStatsNow()
        }
    }

    fun setSettingsSection(section: SettingsSection) {
        _settingsSection.value = section
        if (section == SettingsSection.STATS) {
            syncLiveListeningStatsNow()
        }
    }

    fun updateUrlInput(value: String) {
        _urlInput.value = value
    }

    fun updateSearchQuery(value: String) {
        _searchQuery.value = value
        suggestionsJob?.cancel()
        val trimmed = value.trim()
        if (trimmed.isEmpty()) {
            _searchError.value = null
            _searchSuggestions.value = emptyList()
            return
        }
        if (trimmed.length < 2 || UrlExtractor.extract(trimmed).isNotEmpty()) {
            _searchSuggestions.value = emptyList()
            return
        }
        // Si el usuario vuelve a editar texto tras buscar, limpiamos resultados previos para mostrar sugerencias
        if (_searchResults.value.isNotEmpty()) {
            _searchResults.value = emptyList()
        }
        suggestionsJob = viewModelScope.launch {
            delay(240L)
            val found = app.searchRepo.fetchSuggestions(trimmed)
            if (_searchQuery.value.trim() == trimmed) {
                _searchSuggestions.value = found
            }
        }
    }

    fun submitSearch(overrideQuery: String? = null) {
        val q = (overrideQuery ?: _searchQuery.value).trim()
        if (q.isEmpty()) return
        suggestionsJob?.cancel()
        searchJob?.cancel()
        _searchSuggestions.value = emptyList()
        if (overrideQuery != null) {
            _searchQuery.value = q
        }
        searchJob = viewModelScope.launch {
            _isSearching.value = true
            _searchError.value = null
            app.configRepo.addRecentSearch(q)
            val result = app.searchRepo.search(q)
            if (!kotlinx.coroutines.currentCoroutineContext().isActive) return@launch
            result.onSuccess { list ->
                _searchResults.value = list
                if (list.isEmpty()) {
                    _searchError.value = app.getLocalizedString(R.string.vm_search_no_results, q)
                }
            }.onFailure { err ->
                _searchError.value = app.getLocalizedString(
                    R.string.vm_search_error,
                    err.message ?: app.getLocalizedString(R.string.vm_search_check_conn)
                )
            }
            _isSearching.value = false
        }
    }

    fun clearSearch() {
        suggestionsJob?.cancel()
        searchJob?.cancel()
        searchJob = null
        _isSearching.value = false
        _searchQuery.value = ""
        _searchSuggestions.value = emptyList()
        _searchResults.value = emptyList()
        _searchError.value = null
    }

    fun clearRecentSearches() {
        viewModelScope.launch {
            app.configRepo.clearRecentSearches()
        }
    }

    fun moveSearchQueryToLinks() {
        val raw = _searchQuery.value.trim()
        if (raw.isEmpty()) return
        val extracted = UrlExtractor.extract(raw)
        _urlInput.value = if (extracted.isNotEmpty()) extracted.joinToString("\n") else raw
        clearSearch()
    }

    fun moveLinkInputToSearch() {
        val raw = _urlInput.value.trim()
        if (raw.isEmpty()) return
        _urlInput.value = ""
        submitSearch(raw)
    }

    fun receiveSharedText(sharedText: String) {
        val extracted = UrlExtractor.extract(sharedText)
        if (extracted.isNotEmpty()) {
            val firstUrl = extracted.first()
            if (extracted.size == 1 && UrlExtractor.isSpotifyUrl(firstUrl)) {
                openSpotifyImporter(firstUrl)
                return
            }
            if (extracted.size == 1 &&
                !UrlExtractor.isPlaylistUrl(firstUrl) &&
                !UrlExtractor.isTwitchLiveChannelUrl(firstUrl)
            ) {
                _quickShareDownloadUrl.value = firstUrl
                return
            }
            _urlInput.value = extracted.joinToString("\n")
            _selectedTab.value = VaultTab.HOME
            val twitchNotice = if (extracted.size == 1) UrlExtractor.detectTwitchNotice(firstUrl) else null
            _feedbackMessage.value = twitchNotice ?: app.getLocalizedString(R.string.vm_share_links_captured, extracted.size)
        }
    }

    fun dismissQuickShareSheet() {
        _quickShareDownloadUrl.value = null
    }

    private fun ensureStoragePermissionForDownload(): Boolean {
        val granted = checkStoragePermission()
        _hasStoragePermission.value = granted
        if (!granted) {
            _feedbackMessage.value = app.getLocalizedString(R.string.vm_storage_permission_required_download)
        }
        return granted
    }

    fun previewDirectUrl(url: String, audioOnly: Boolean = false) {
        val clean = url.trim()
        if (clean.isBlank()) return
        app.playerController.playOnlineUrl(url = clean, audioOnly = audioOnly)
    }

    fun enqueueQuickShareDownload(url: String, mode: MediaMode, folderName: String) {
        if (!ensureStoragePermissionForDownload()) return
        _quickShareDownloadUrl.value = null
        val safeFolder = VaultPathPolicy.sanitizeFolderName(folderName)
        val overrideConfig = config.value.copy(
            mode = mode,
            customFolder = safeFolder?.takeUnless { it.equals(app.vaultPolicy.singlesFolderName, ignoreCase = true) }
        )
        viewModelScope.launch(Dispatchers.IO) {
            if (!safeFolder.isNullOrBlank() &&
                !safeFolder.equals(app.vaultPolicy.singlesFolderName, ignoreCase = true)
            ) {
                app.libraryRepo.createFolder(mode, safeFolder)
            }
            val added = app.enqueueDownloads(listOf(url), overrideConfig)
            if (added > 0) {
                val destLabel = safeFolder ?: app.vaultPolicy.singlesFolderName
                _selectedTab.value = VaultTab.QUEUE
                _feedbackMessage.value = if (mode == MediaMode.AUDIO) {
                    app.getLocalizedString(R.string.vm_share_audio_queued, destLabel)
                } else {
                    app.getLocalizedString(R.string.vm_share_video_queued, destLabel)
                }
            }
        }
    }

    private fun resolveLyricsLocalPath(track: PlayableTrack): String? =
        track.sourceUri.takeIf { track.isLocal && !track.isEphemeral && !it.startsWith("content://") }

    private fun resolveLyricsArtist(track: PlayableTrack): String? =
        track.subtitle
            .substringBefore(" • ")
            .trim()
            .takeIf {
                it.isNotBlank() &&
                    it != track.folderName &&
                    !it.equals("Clips", ignoreCase = true) &&
                    !it.equals("General", ignoreCase = true) &&
                    !it.contains("archivo externo", ignoreCase = true) &&
                    !it.contains("external file", ignoreCase = true) &&
                    !it.contains("bóveda local", ignoreCase = true) &&
                    !it.contains("local vault", ignoreCase = true)
            }

    private fun resolveLyricsDurationMs(track: PlayableTrack, localPath: String?): Long =
        playerState.value.durationMs.takeIf { it > 0L }
            ?: localPath?.let { path ->
                _libraryState.value.items.firstOrNull { it.path == path }?.durationMs?.takeIf { it > 0L }
            }
            ?: 0L

    fun loadLyricsForTrack(
        track: PlayableTrack,
        allowOnline: Boolean = true,
        forceRefresh: Boolean = false
    ) {
        val localPath = resolveLyricsLocalPath(track)
        val trackKey = localPath ?: track.id
        if (!forceRefresh && _lyricsState.value.trackId == trackKey && _lyricsState.value.loaded != null && !allowOnline) return
        val cleanedArtist = resolveLyricsArtist(track)
        val resolvedDurationMs = resolveLyricsDurationMs(track, localPath)
        lyricsLoadJob?.cancel()
        _lyricsState.value = TrackLyricsUiState(trackId = trackKey, isLoading = true)
        lyricsLoadJob = viewModelScope.launch(Dispatchers.IO) {
            val loaded = runCatching {
                app.lyricsRepo.loadLyrics(
                    filePath = localPath,
                    title = track.title,
                    artist = cleanedArtist,
                    durationMs = resolvedDurationMs,
                    allowOnlineLookup = allowOnline,
                    forceRefresh = forceRefresh
                )
            }.getOrNull()
            _lyricsState.value = TrackLyricsUiState(
                trackId = trackKey,
                isLoading = false,
                loaded = loaded,
                errorMessage = if (loaded == null) app.getLocalizedString(R.string.player_lyrics_unavailable) else null
            )
        }
    }

    fun retryOnlineLyricsForTrack(track: PlayableTrack) {
        loadLyricsForTrack(track = track, allowOnline = true, forceRefresh = true)
    }

    fun searchLyricsCandidatesForTrack(track: PlayableTrack) {
        val localPath = resolveLyricsLocalPath(track)
        val trackKey = localPath ?: track.id
        val cleanedArtist = resolveLyricsArtist(track)
        val resolvedDurationMs = resolveLyricsDurationMs(track, localPath)
        _lyricsState.update {
            it.copy(trackId = trackKey, isSearchingCandidates = true)
        }
        viewModelScope.launch(Dispatchers.IO) {
            val found = runCatching {
                app.lyricsRepo.searchCandidates(
                    title = track.title,
                    artist = cleanedArtist,
                    durationMs = resolvedDurationMs
                )
            }.getOrDefault(emptyList())
            _lyricsState.update { cur ->
                if (cur.trackId == trackKey) {
                    cur.copy(isSearchingCandidates = false, candidates = found)
                } else {
                    cur
                }
            }
            if (found.isEmpty()) {
                _feedbackMessage.value = app.getLocalizedString(R.string.vm_lyrics_no_alternatives)
            }
        }
    }

    fun selectLyricsCandidateForTrack(track: PlayableTrack, candidate: LyricsCandidate) {
        val localPath = resolveLyricsLocalPath(track)
        val trackKey = localPath ?: track.id
        val cleanedArtist = resolveLyricsArtist(track)
        viewModelScope.launch(Dispatchers.IO) {
            val saved = app.lyricsRepo.saveSelectedCandidate(
                filePath = localPath,
                title = track.title,
                artist = cleanedArtist,
                candidate = candidate
            )
            if (saved != null) {
                _lyricsState.update { cur ->
                    cur.copy(
                        trackId = trackKey,
                        isLoading = false,
                        loaded = saved,
                        errorMessage = null
                    )
                }
                _feedbackMessage.value = app.getLocalizedString(
                    R.string.vm_lyrics_updated,
                    candidate.artistName.ifBlank { candidate.trackName }
                )
            }
        }
    }

    fun saveManualLyricsForTrack(track: PlayableTrack, rawLyrics: String) {
        val localPath = track.sourceUri.takeIf { track.isLocal }
        val trackKey = localPath ?: track.id
        viewModelScope.launch(Dispatchers.IO) {
            val saved = app.lyricsRepo.saveManualLyrics(
                filePath = localPath,
                title = track.title,
                artist = track.subtitle.takeIf { it.isNotBlank() && it != track.folderName },
                rawLyrics = rawLyrics
            )
            _lyricsState.value = TrackLyricsUiState(
                trackId = trackKey,
                isLoading = false,
                loaded = saved,
                errorMessage = if (saved == null) "Letra eliminada" else null
            )
            _feedbackMessage.value = if (saved != null) {
                app.getLocalizedString(R.string.vm_lyrics_saved_cache)
            } else {
                app.getLocalizedString(R.string.vm_lyrics_removed)
            }
        }
    }

    /**
     * Desplaza todas las marcas de tiempo de la letra sincronizada actual en [offsetMs] y guarda
     * el resultado directamente en caché Room para futuras reproducciones.
     */
    fun saveShiftedLyricsForTrack(track: PlayableTrack, offsetMs: Long) {
        val currentRaw = _lyricsState.value.loaded?.rawText ?: return
        if (offsetMs == 0L) return
        val shiftedRaw = com.mediavault.core.library.LyricsParser.shiftLrcTimestamps(currentRaw, offsetMs)
        val localPath = track.sourceUri.takeIf { track.isLocal }
        val trackKey = localPath ?: track.id
        viewModelScope.launch(Dispatchers.IO) {
            val saved = app.lyricsRepo.saveManualLyrics(
                filePath = localPath,
                title = track.title,
                artist = track.subtitle.takeIf { it.isNotBlank() && it != track.folderName },
                rawLyrics = shiftedRaw
            )
            if (saved != null) {
                _lyricsState.value = TrackLyricsUiState(
                    trackId = trackKey,
                    isLoading = false,
                    loaded = saved,
                    errorMessage = null
                )
                val secLabel = String.format(java.util.Locale.getDefault(), "%+.1f s", offsetMs / 1000.0)
                _feedbackMessage.value = app.getLocalizedString(R.string.vm_lyrics_sync_saved, secLabel)
            }
        }
    }

    fun refreshStoragePermission() {
        val wasGranted = _hasStoragePermission.value
        val nowGranted = checkStoragePermission()
        _hasStoragePermission.value = nowGranted
        if (!nowGranted) {
            if (wasGranted) {
                _feedbackMessage.value = app.getLocalizedString(R.string.vm_storage_permission_revoked)
            }
            return
        }

        val justGranted = !wasGranted
        if (justGranted || !legacyMigrationChecked) {
            legacyMigrationChecked = true
            viewModelScope.launch(Dispatchers.IO) {
                val downloadsRoot = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                val moved = runCatching {
                    app.libraryRepo.migrateLegacyVaultRootIfNeeded(downloadsRoot, app.database.downloadedMediaDao())
                }.getOrDefault(0)
                app.libraryRepo.ensureBaseDirectories()
                if (justGranted || moved > 0) {
                    refreshLibraryInternal()
                }
            }
        }
    }

    fun updateConfig(transform: (DownloadConfig) -> DownloadConfig) {
        val next = transform(config.value)
        viewModelScope.launch {
            app.configRepo.save(next)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            app.configRepo.saveThemeMode(mode)
        }
    }

    fun setAppLanguage(language: AppLanguage) {
        viewModelScope.launch(Dispatchers.IO) {
            app.configRepo.setAppLanguage(language)
        }
    }

    fun setAccentColorArgb(argb: Int) {
        viewModelScope.launch {
            app.configRepo.saveAccentColorArgb(argb)
        }
    }

    fun setBackgroundStyle(style: BackgroundStyle) {
        viewModelScope.launch {
            app.configRepo.saveBackgroundStyle(style)
        }
    }

    fun saveGithubRepo(repoSlug: String) {
        val trimmed = repoSlug.trim()
        if (!GitHubReleaseParser.isValidRepoSlug(trimmed)) {
            _feedbackMessage.value = app.getLocalizedString(R.string.vm_repo_invalid_format)
            return
        }
        viewModelScope.launch {
            app.configRepo.saveGithubRepo(trimmed)
            _feedbackMessage.value = app.getLocalizedString(R.string.vm_repo_updated, trimmed)
        }
    }

    fun setIncludePrereleases(enabled: Boolean) {
        viewModelScope.launch {
            app.configRepo.saveIncludePrereleases(enabled)
        }
    }

    fun setReduceAnimations(enabled: Boolean) {
        viewModelScope.launch {
            app.configRepo.saveReduceAnimations(enabled)
        }
    }

    fun setUseOriginalCoverAspect(enabled: Boolean) {
        viewModelScope.launch {
            app.configRepo.saveUseOriginalCoverAspect(enabled)
        }
    }

    suspend fun discoverAudioFoldersOnDevice(
        includeVideo: Boolean,
        minAudioDurationSec: Int,
        excludeNoisyFolders: Boolean
    ): List<DetectedLocalAudioFolder> = kotlinx.coroutines.withContext(Dispatchers.IO) {
        val detected = app.libraryRepo.discoverAudioFoldersOnDevice(
            includeVideo = includeVideo,
            minAudioDurationSec = minAudioDurationSec,
            excludeNoisyFolders = excludeNoisyFolders
        )
        if (!includeVideo && detected.isNotEmpty()) {
            _suggestedLocalFolders.value = detected.take(8).map { "${it.displayName} (${it.audioCount})" to it.dirPath }
        }
        detected
    }

    fun togglePinnedFolder(folderName: String) {
        viewModelScope.launch {
            app.configRepo.togglePinnedFolder(folderName)
        }
    }

    fun setVaultSortOrder(order: VaultSortOrder) {
        viewModelScope.launch {
            app.configRepo.saveVaultSortOrder(order)
        }
    }

    fun clearCacheAndTemp() {
        viewModelScope.launch(Dispatchers.IO) {
            val summary = app.clearCacheAndTemp()
            refreshLibraryInternal()
            val mb = summary.freedBytes / (1024.0 * 1024.0)
            _feedbackMessage.value = if (summary.freedBytes > 0L) {
                app.getLocalizedString(R.string.vm_cache_cleared, "%.1f".format(mb))
            } else {
                app.getLocalizedString(R.string.vm_cache_empty)
            }
        }
    }

    fun checkAppUpdate(silent: Boolean = false) {
        lastUpdateCheckElapsedMs = SystemClock.elapsedRealtime()
        if (!silent) {
            _dismissedUpdateTag.value = null
        }
        viewModelScope.launch {
            val repo = app.configRepo.githubRepoFlow.first()
            val pre = app.configRepo.includePrereleasesFlow.first()
            val result = app.appUpdateManager.checkForUpdate(
                repoSlug = repo,
                includePrereleases = pre,
                silent = silent
            )
            if (!silent && !result.message.isNullOrBlank()) {
                _feedbackMessage.value = result.message
            }
        }
    }

    fun checkAppUpdateIfStale() {
        val phase = appUpdateState.value.phase
        if (phase == AppUpdatePhase.DOWNLOADING || phase == AppUpdatePhase.READY_TO_INSTALL) return
        val now = SystemClock.elapsedRealtime()
        if (lastUpdateCheckElapsedMs > 0L && now - lastUpdateCheckElapsedMs < UPDATE_RECHECK_COOLDOWN_MS) return
        checkAppUpdate(silent = true)
    }

    fun dismissUpdatePrompt(tagName: String) {
        _dismissedUpdateTag.value = tagName
    }

    fun downloadAndInstallAppUpdate() {
        val release = appUpdateState.value.release ?: return
        viewModelScope.launch {
            val apk = app.appUpdateManager.downloadUpdate(release)
            if (apk != null) {
                _pendingInstallApkPath.value = apk.absolutePath
            } else {
                _feedbackMessage.value = appUpdateState.value.message
                    ?: app.getLocalizedString(R.string.vm_update_download_failed)
            }
        }
    }

    fun triggerInstallDownloadedApk() {
        val path = appUpdateState.value.downloadedApkPath ?: return
        _pendingInstallApkPath.value = path
    }

    fun consumePendingInstall() {
        _pendingInstallApkPath.value = null
    }

    fun enqueueFromInput() {
        if (!ensureStoragePermissionForDownload()) return
        val urls = UrlExtractor.extract(_urlInput.value)
        if (urls.isEmpty()) {
            _feedbackMessage.value = app.getLocalizedString(R.string.vm_links_invalid)
            return
        }
        if (urls.size == 1 && UrlExtractor.isSpotifyUrl(urls.first())) {
            _urlInput.value = ""
            openSpotifyImporter(urls.first())
            return
        }
        if (urls.size == 1 && UrlExtractor.isTwitchLiveChannelUrl(urls.first())) {
            _feedbackMessage.value = UrlExtractor.detectTwitchNotice(urls.first())
                ?: app.getLocalizedString(R.string.vm_twitch_live_notice)
            return
        }
        val activeConfig = config.value
        _urlInput.value = ""

        viewModelScope.launch(Dispatchers.IO) {
            _isResolvingLinks.value = true
            try {
                val candidates = mutableListOf<PendingDownloadCandidate>()
                val configByUrl = HashMap<String, DownloadConfig>()
                val metaByUrl = HashMap<String, Pair<String, String?>>()
                val fallbackDirectUrls = mutableListOf<String>()

                for (url in urls) {
                    if (UrlExtractor.isPlaylistUrl(url)) {
                        val resolved = app.searchRepo.resolvePlaylist(url)
                        if (resolved != null && resolved.entries.isNotEmpty()) {
                            val folder = activeConfig.customFolder
                                ?: resolved.playlistTitle?.let { VaultPathPolicy.sanitizeFolderName(it) }
                                ?: app.vaultPolicy.singlesFolderName
                            val playlistConfig = activeConfig.copy(customFolder = folder)
                            for (entry in resolved.entries) {
                                candidates += PendingDownloadCandidate(
                                    url = entry.url,
                                    videoId = entry.videoId,
                                    title = entry.title,
                                    mode = playlistConfig.mode,
                                    targetFolder = folder
                                )
                                configByUrl[entry.url] = playlistConfig
                                metaByUrl[entry.url] = entry.title to entry.thumbnailUrl
                            }
                        } else {
                            fallbackDirectUrls += url
                        }
                    } else {
                        val vid = UrlExtractor.extractYouTubeVideoId(url)
                        val folder = activeConfig.customFolder ?: app.vaultPolicy.singlesFolderName
                        candidates += PendingDownloadCandidate(
                            url = url,
                            videoId = vid,
                            title = vid?.let { "Video $it" } ?: url,
                            mode = activeConfig.mode,
                            targetFolder = folder
                        )
                        configByUrl[url] = activeConfig
                    }
                }

                if (fallbackDirectUrls.isNotEmpty()) {
                    app.enqueueDownloads(fallbackDirectUrls, activeConfig)
                }

                val enqueuedCount = processCandidatesWithDuplicateCheck(
                    candidates = candidates,
                    configByUrl = configByUrl,
                    prefilledMeta = metaByUrl
                ) + fallbackDirectUrls.size

                if (enqueuedCount > 0) {
                    _feedbackMessage.value = app.getLocalizedString(R.string.vm_tasks_enqueued, enqueuedCount)
                    if (_pendingConflicts.value.isEmpty()) {
                        _selectedTab.value = VaultTab.QUEUE
                    }
                }
            } finally {
                _isResolvingLinks.value = false
            }
        }
    }

    fun downloadSearchResult(result: SearchResult, mode: MediaMode) {
        downloadSearchResultWithConfig(result, config.value.copy(mode = mode))
    }

    fun downloadSearchResultWithConfig(result: SearchResult, customConfig: DownloadConfig) {
        if (!ensureStoragePermissionForDownload()) return
        val folder = customConfig.customFolder ?: app.vaultPolicy.singlesFolderName
        val candidate = PendingDownloadCandidate(
            url = result.url,
            videoId = result.videoId,
            title = result.title,
            mode = customConfig.mode,
            targetFolder = folder
        )
        viewModelScope.launch(Dispatchers.IO) {
            app.configRepo.save(customConfig)
            val enqueued = processCandidatesWithDuplicateCheck(
                candidates = listOf(candidate),
                configByUrl = mapOf(result.url to customConfig),
                prefilledMeta = mapOf(result.url to (result.title to result.thumbnailUrl))
            )
            if (enqueued > 0) {
                _feedbackMessage.value = app.getLocalizedString(R.string.vm_added_to_queue, result.title)
            }
        }
    }

    fun downloadOnlineTrackWithConfig(track: PlayableTrack, customConfig: DownloadConfig) {
        val url = track.originalUrl ?: return
        val folder = customConfig.customFolder ?: app.vaultPolicy.singlesFolderName
        val candidate = PendingDownloadCandidate(
            url = url,
            videoId = track.videoId ?: UrlExtractor.extractYouTubeVideoId(url),
            title = track.title,
            mode = customConfig.mode,
            targetFolder = folder
        )
        viewModelScope.launch(Dispatchers.IO) {
            app.configRepo.save(customConfig)
            val enqueued = processCandidatesWithDuplicateCheck(
                candidates = listOf(candidate),
                configByUrl = mapOf(url to customConfig),
                prefilledMeta = mapOf(url to (track.title to track.thumbnailUrl))
            )
            if (enqueued > 0) {
                _feedbackMessage.value = if (customConfig.mode == MediaMode.AUDIO) {
                    app.getLocalizedString(R.string.vm_downloading_audio, track.title)
                } else {
                    app.getLocalizedString(R.string.vm_downloading_video, track.title)
                }
            }
        }
    }

    /**
     * Descarga un clip recortado directamente a `Download/YtDw/clips/` siempre a través de la
     * cola oficial (`DownloadQueueEngine`) para mostrar progreso, permitir cancelación/reintento
     * y mantener notificación de servicio en segundo plano.
     * En clips de audio con stream directo ya abierto en el reproductor, adjunta una pista rápida
     * para que el motor intente recorte directo por FFmpeg dentro de la misma tarjeta de Cola
     * con respaldo transparente a `yt-dlp --download-sections`.
     */
    fun downloadOnlineClip(track: PlayableTrack, mode: MediaMode, clipRange: ClipRange) {
        if (!ensureStoragePermissionForDownload()) {
            app.diagnosticLogger.log("CLIP", "Descarga de clip bloqueada: permiso de almacenamiento no concedido")
            return
        }
        val url = track.originalUrl?.takeIf { it.isNotBlank() }
            ?: track.videoId?.takeIf { it.isNotBlank() }?.let { "https://www.youtube.com/watch?v=$it" }
        if (url == null) {
            app.diagnosticLogger.log("CLIP", "Descarga de clip abortada: pista online sin URL original (id=${track.id})")
            _feedbackMessage.value = app.getLocalizedString(R.string.vm_clip_missing_source_url)
            return
        }

        val resolved = playerState.value.resolvedStream
        if (mode == MediaMode.AUDIO && !clipRange.exactCut) {
            val directAudioUrl = (
                resolved?.bestAudio?.url
                    ?: resolved?.muxedFallbackUrl
                    ?: track.sourceUri.takeIf {
                        !track.isLocal && !track.isVideo &&
                            (it.startsWith("http://") || it.startsWith("https://"))
                    }
                )?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
            if (directAudioUrl != null) {
                app.engineBridge.registerDirectClipHint(
                    url = url,
                    mode = mode,
                    clipRange = clipRange,
                    hint = com.mediavault.app.engine.DirectClipHint(
                        streamUrl = directAudioUrl,
                        userAgent = resolved?.userAgent,
                        sourceTitle = track.title,
                        videoId = track.videoId,
                        thumbnailUrl = track.thumbnailUrl
                    )
                )
            }
        }

        val clipConfig = config.value.copy(
            mode = mode,
            customFolder = VaultPathPolicy.CLIPS_FOLDER_NAME,
            clipRange = clipRange
        )
        val clipLabel = clipRange.customTitle?.takeIf { it.isNotBlank() } ?: "${track.title} (clip)"
        val enqueued = app.enqueueDownloads(
            urls = listOf(url),
            config = clipConfig,
            bypassArchive = true,
            prefilledMeta = mapOf(url to (clipLabel to track.thumbnailUrl))
        )
        if (enqueued > 0) {
            _feedbackMessage.value = app.getLocalizedString(
                R.string.vm_clip_queued,
                ClipRange.formatShortTimestamp(clipRange.durationSeconds)
            )
        } else {
            app.diagnosticLogger.log("CLIP", "Clip no encolado (duplicado en curso o cola vacía): mode=$mode range=${clipRange.startSeconds}-${clipRange.endSeconds}")
            _feedbackMessage.value = app.getLocalizedString(R.string.vm_clip_already_queued)
        }
    }

    /**
     * Recorta un archivo ya descargado en Bóveda mediante FFmpeg y guarda el clip en `clips/`.
     */
    fun trimLocalVaultItem(item: VaultMediaItem, clipRange: ClipRange, keepOriginal: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            _feedbackMessage.value = app.getLocalizedString(R.string.vm_clip_trimming)
            val result = app.engineBridge.trimLocalMediaFile(
                sourcePath = item.path,
                mode = item.mode,
                clipRange = clipRange,
                keepOriginal = keepOriginal,
                sourceVideoId = item.videoId
            )
            result.onSuccess { outFile ->
                refreshLibraryInternal()
                _feedbackMessage.value = app.getLocalizedString(R.string.vm_clip_saved, outFile.name)
            }.onFailure { err ->
                _feedbackMessage.value = app.getLocalizedString(
                    R.string.vm_clip_trim_failed,
                    err.message ?: app.getLocalizedString(R.string.vm_ffmpeg_error)
                )
            }
        }
    }

    fun trimPlayingLocalTrack(track: PlayableTrack, clipRange: ClipRange, keepOriginal: Boolean) {
        if (!track.isLocal) return
        val file = File(track.sourceUri)
        val item = VaultMediaItem(
            mode = if (track.isVideo) MediaMode.VIDEO else MediaMode.AUDIO,
            folderName = track.folderName ?: app.vaultPolicy.singlesFolderName,
            name = file.name.ifBlank { track.title },
            path = track.sourceUri,
            sizeBytes = if (file.isFile) file.length() else 0L,
            lastModified = if (file.isFile) file.lastModified() else 0L,
            videoId = track.videoId,
            coverPath = track.thumbnailUrl
        )
        if (!keepOriginal) {
            app.playerController.stopAndClose()
        }
        trimLocalVaultItem(item, clipRange, keepOriginal)
    }

    fun movePlayingLocalTrack(track: PlayableTrack, targetFolder: String) {
        if (!track.isLocal) return
        val file = File(track.sourceUri)
        val item = VaultMediaItem(
            mode = if (track.isVideo) MediaMode.VIDEO else MediaMode.AUDIO,
            folderName = track.folderName ?: app.vaultPolicy.singlesFolderName,
            name = file.name.ifBlank { track.title },
            path = track.sourceUri,
            sizeBytes = if (file.isFile) file.length() else 0L,
            lastModified = if (file.isFile) file.lastModified() else 0L,
            videoId = track.videoId,
            coverPath = track.thumbnailUrl
        )
        moveItem(item, targetFolder)
    }

    fun exportDiagnosticReportFile(): File =
        app.diagnosticLogger.buildExportFile(engineState.value.ytdlpVersion)

    fun clearDiagnosticLogs() {
        val cleared = app.diagnosticLogger.clear()
        _feedbackMessage.value = if (cleared) {
            app.getLocalizedString(R.string.vm_diagnostics_cleared)
        } else {
            app.getLocalizedString(R.string.vm_diagnostics_clear_failed)
        }
    }

    private suspend fun processCandidatesWithDuplicateCheck(
        candidates: List<PendingDownloadCandidate>,
        configByUrl: Map<String, DownloadConfig>,
        prefilledMeta: Map<String, Pair<String, String?>>
    ): Int {
        if (candidates.isEmpty()) return 0
        val existingRecords = app.database.downloadedMediaDao().getAll().mapNotNull { entity ->
            val parsedMode = runCatching { MediaMode.valueOf(entity.mode) }.getOrNull() ?: return@mapNotNull null
            IndexedMediaRecord(
                videoId = entity.videoId,
                mode = parsedMode,
                isClip = entity.isClip,
                title = entity.title,
                folderName = entity.folderName,
                filePath = entity.filePath
            )
        }

        val conflicts = DuplicateDetector.findConflicts(
            candidates = candidates,
            existingIndex = existingRecords,
            fileExists = { path -> File(path).isFile }
        )

        val conflictUrls = conflicts.map { it.candidate.url }.toSet()
        val cleanByConfig = candidates
            .filter { it.url !in conflictUrls }
            .groupBy { configByUrl[it.url] ?: config.value }

        var enqueued = 0
        for ((cfg, group) in cleanByConfig) {
            val groupUrls = group.map { it.url }
            enqueued += app.enqueueDownloads(
                urls = groupUrls,
                config = cfg,
                bypassArchive = false,
                prefilledMeta = prefilledMeta
            )
        }

        if (conflicts.isNotEmpty()) {
            synchronized(conflictContexts) {
                for (conflict in conflicts) {
                    val cfg = (configByUrl[conflict.candidate.url] ?: config.value)
                        .copy(customFolder = conflict.candidate.targetFolder)
                    val thumb = prefilledMeta[conflict.candidate.url]?.second
                        ?: conflict.candidate.videoId?.let { "https://i.ytimg.com/vi/$it/hqdefault.jpg" }
                    conflictContexts += PendingConflictContext(conflict, cfg, thumb)
                }
                _pendingConflicts.value = conflictContexts.map { it.conflict }
            }
        }
        return enqueued
    }

    fun resolveDuplicateConflict(action: DuplicateAction, applyToAll: Boolean) {
        val batch: List<PendingConflictContext> = synchronized(conflictContexts) {
            if (conflictContexts.isEmpty()) return
            val taken = if (applyToAll) {
                val copy = conflictContexts.toList()
                conflictContexts.clear()
                copy
            } else {
                listOf(conflictContexts.removeAt(0))
            }
            _pendingConflicts.value = conflictContexts.map { it.conflict }
            taken
        }

        viewModelScope.launch(Dispatchers.IO) {
            var copied = 0
            var moved = 0
            var redownloaded = 0
            var skipped = 0

            for (ctx in batch) {
                val conflict = ctx.conflict
                when (action) {
                    DuplicateAction.SKIP -> skipped++
                    DuplicateAction.COPY_LOCAL -> {
                        val dest = app.libraryRepo.copyItemToFolder(
                            itemPath = conflict.existing.filePath,
                            mode = conflict.candidate.mode,
                            targetFolderName = conflict.candidate.targetFolder
                        )
                        if (dest != null) copied++ else skipped++
                    }
                    DuplicateAction.MOVE_LOCAL -> {
                        val dest = app.libraryRepo.moveItemToFolderReturningFile(
                            itemPath = conflict.existing.filePath,
                            mode = conflict.candidate.mode,
                            targetFolderName = conflict.candidate.targetFolder
                        )
                        if (dest != null) {
                            syncRoomAfterMove(
                                summary = com.mediavault.app.data.LocalFileTransferSummary(
                                    transferredPaths = mapOf(conflict.existing.filePath to dest.absolutePath)
                                ),
                                targetFolder = conflict.candidate.targetFolder
                            )
                            moved++
                        } else {
                            skipped++
                        }
                    }
                    DuplicateAction.REDOWNLOAD -> {
                        val title = conflict.existing.title.ifBlank { conflict.candidate.title }
                        app.enqueueDownloads(
                            urls = listOf(conflict.candidate.url),
                            config = ctx.config,
                            bypassArchive = true,
                            prefilledMeta = mapOf(conflict.candidate.url to (title to ctx.thumbnailUrl))
                        )
                        redownloaded++
                    }
                }
            }

            if (copied > 0 || moved > 0) {
                refreshLibraryInternal()
            }

            _feedbackMessage.value = when {
                copied > 0 -> app.getLocalizedString(R.string.vm_dup_copied_local, copied)
                moved > 0 -> app.getLocalizedString(R.string.vm_dup_moved_local, moved)
                redownloaded > 0 -> app.getLocalizedString(R.string.vm_dup_redownloaded, redownloaded)
                skipped > 0 -> app.getLocalizedString(R.string.vm_dup_skipped, skipped)
                else -> null
            }
        }
    }

    fun dismissAllDuplicateConflicts() {
        synchronized(conflictContexts) {
            conflictContexts.clear()
            _pendingConflicts.value = emptyList()
        }
    }

    // Reproductor nativo (online + Bóveda offline)
    fun playSearchResult(result: SearchResult) {
        app.playerController.playOnlineSearchResult(result, audioOnly = false)
    }

    fun playVaultItem(item: VaultMediaItem, visibleItems: List<VaultMediaItem>) {
        val sameMode = visibleItems.filter { it.mode == item.mode }.ifEmpty { listOf(item) }
        val tracks = sameMode.map { it.toPlayableTrack() }
        val startIdx = sameMode.indexOfFirst { it.path == item.path }.coerceAtLeast(0)
        app.playerController.playOfflineQueue(
            tracks = tracks,
            startIndex = startIdx,
            shuffle = false,
            expandPlayer = item.mode == MediaMode.VIDEO
        )
    }

    fun shufflePlayVault(visibleItems: List<VaultMediaItem>) {
        val audioOnly = visibleItems.filter { it.mode == MediaMode.AUDIO }
        val target = audioOnly.ifEmpty { visibleItems }
        if (target.isEmpty()) return
        val tracks = target.map { it.toPlayableTrack() }
        val randomStart = Random.nextInt(tracks.size)
        app.playerController.playOfflineQueue(
            tracks = tracks,
            startIndex = randomStart,
            shuffle = true,
            expandPlayer = false
        )
        _feedbackMessage.value = app.getLocalizedString(R.string.vm_player_shuffle_count, tracks.size)
    }

    fun togglePlayPause() = app.playerController.togglePlayPause()
    fun seekPlayerTo(ms: Long) = app.playerController.seekTo(ms)
    fun seekPlayerBy(deltaMs: Long) = app.playerController.seekBy(deltaMs)
    fun playerNext() = app.playerController.next()
    fun playerPrevious() = app.playerController.previous()
    fun togglePlayerShuffle() = app.playerController.toggleShuffle()
    fun cyclePlayerRepeat() = app.playerController.cycleRepeatMode()
    fun setSleepTimerMinutes(minutes: Int) {
        app.playerController.setSleepTimerMinutes(minutes)
        if (minutes > 0) _feedbackMessage.value = app.getLocalizedString(R.string.vm_sleep_timer_minutes, minutes)
    }
    fun extendSleepTimerMinutes(extraMinutes: Int) {
        app.playerController.extendSleepTimerMinutes(extraMinutes)
        _feedbackMessage.value = app.getLocalizedString(R.string.vm_sleep_timer_extended, extraMinutes)
    }
    fun setSleepTimerEndOfTrack() {
        app.playerController.setSleepTimerEndOfTrack()
        _feedbackMessage.value = app.getLocalizedString(R.string.vm_sleep_timer_end_track)
    }
    fun cancelSleepTimer() {
        app.playerController.cancelSleepTimer()
        _feedbackMessage.value = app.getLocalizedString(R.string.vm_sleep_timer_off)
    }
    fun setPlaybackSpeed(speed: Float) {
        app.playerController.setPlaybackSpeed(speed)
    }
    fun setEqualizerPreset(preset: AudioEqualizerPreset) {
        app.playerController.setEqualizerPreset(preset)
        viewModelScope.launch {
            app.configRepo.saveEqualizerPreset(preset)
        }
        _feedbackMessage.value = app.getLocalizedString(
            R.string.vm_equalizer_set,
            preset.localizedLabel(app.withAppLanguage(appLanguage.value))
        )
    }
    fun setCrossfadeSeconds(seconds: Int) {
        val clamped = seconds.coerceIn(0, 8)
        app.playerController.setCrossfadeSeconds(clamped)
        viewModelScope.launch {
            app.configRepo.saveCrossfadeSeconds(clamped)
        }
        _feedbackMessage.value = if (clamped == 0) {
            app.getLocalizedString(R.string.vm_crossfade_off)
        } else {
            app.getLocalizedString(R.string.vm_crossfade_set, clamped)
        }
    }
    fun activeAudioSessionId(): Int = app.playerController.activeAudioSessionId()
    fun playNextVaultItems(items: List<VaultMediaItem>) {
        if (items.isEmpty()) return
        app.playerController.playNextInQueue(items.map { it.toPlayableTrack() })
        _feedbackMessage.value = if (items.size == 1) {
            app.getLocalizedString(R.string.vm_play_next_single)
        } else {
            app.getLocalizedString(R.string.vm_play_next_multi, items.size)
        }
    }
    fun enqueueVaultItems(items: List<VaultMediaItem>) {
        if (items.isEmpty()) return
        app.playerController.enqueueAtEndOfQueue(items.map { it.toPlayableTrack() })
        _feedbackMessage.value = if (items.size == 1) {
            app.getLocalizedString(R.string.vm_enqueue_single)
        } else {
            app.getLocalizedString(R.string.vm_enqueue_multi, items.size)
        }
    }
    fun jumpToQueuePosition(orderPos: Int) = app.playerController.playQueueOrderPosition(orderPos)
    fun moveQueueItem(fromPos: Int, toPos: Int) = app.playerController.moveQueueItem(fromPos, toPos)
    fun setPlayerExpanded(expanded: Boolean) = app.playerController.setExpanded(expanded)
    fun setPlayerFullscreen(fullscreen: Boolean) = app.playerController.setFullscreenVideo(fullscreen)
    fun switchOnlinePlayerMode(audioOnly: Boolean) = app.playerController.switchOnlineStreamMode(audioOnly)
    fun selectPlayerQuality(height: Int) = app.playerController.selectVideoQuality(height)
    fun retryOnlinePlayer() = app.playerController.retryCurrentOnlineTrack()
    fun closePlayer() = app.playerController.stopAndClose()
    fun setPlayerUiVisible(visible: Boolean) = app.playerController.setUiVisible(visible)

    /**
     * Al tocar una descarga completada en la Cola, localiza el archivo descargado en Bóveda
     * (vía índice Room o coincidencia de título) y lo reproduce directamente en YtDw.
     */
    fun openCompletedTask(task: DownloadTask) {
        viewModelScope.launch(Dispatchers.IO) {
            val isClipTask = task.config.clipRange != null
            val enrichedInState = _libraryState.value.items.filter { it.mode == task.config.mode }
            val allItems = if (enrichedInState.isNotEmpty()) {
                enrichedInState
            } else {
                enrichItemsWithCoverArt(app.libraryRepo.listAllItems(task.config.mode))
            }
            val indexId = UrlExtractor.extractYouTubeVideoId(task.url)
                ?: "ext_${task.url.hashCode().toUInt().toString(16)}"
            val indexed = app.database.downloadedMediaDao().findByKey(
                videoId = indexId,
                mode = task.config.mode.name,
                isClip = isClipTask
            )
            val matchedItem = indexed?.let { rec ->
                allItems.firstOrNull { it.path == rec.filePath }
                    ?: File(rec.filePath).takeIf { it.isFile }?.let { f ->
                        VaultMediaItem(
                            mode = task.config.mode,
                            folderName = rec.folderName,
                            name = f.name,
                            path = f.absolutePath,
                            sizeBytes = f.length(),
                            lastModified = f.lastModified(),
                            videoId = rec.videoId,
                            isClip = rec.isClip,
                            coverPath = app.coverArtStore.existingCoverFile(rec.videoId)?.absolutePath
                        )
                    }
            } ?: task.title.trim().takeIf { it.length >= 4 }?.let { title ->
                allItems.firstOrNull { item ->
                    item.isClip == isClipTask &&
                        (item.name.contains(title.take(24), ignoreCase = true) ||
                            titlesAreCompatible(title, item.name.substringBeforeLast('.')))
                } ?: allItems.firstOrNull { item ->
                    item.name.contains(title.take(24), ignoreCase = true) ||
                        titlesAreCompatible(title, item.name.substringBeforeLast('.'))
                }
            }

            if (matchedItem != null) {
                playVaultItem(matchedItem, allItems)
            } else {
                refreshLibraryInternal()
                _selectedTab.value = VaultTab.VAULT
                _feedbackMessage.value = app.getLocalizedString(R.string.vm_opening_vault_locate)
            }
        }
    }

    private fun VaultMediaItem.toPlayableTrack(): PlayableTrack = PlayableTrack(
        id = path,
        title = displayTitle,
        subtitle = artist?.takeIf { it.isNotBlank() } ?: folderName,
        sourceUri = path,
        isLocal = true,
        isVideo = mode == MediaMode.VIDEO,
        thumbnailUrl = coverPath,
        videoId = videoId,
        folderName = folderName
    )

    fun retryTask(task: DownloadTask) {
        app.retryDownload(task.id)
        _feedbackMessage.value = app.getLocalizedString(R.string.vm_retry_same_task)
    }

    fun retryAllFailedTasks() {
        val count = app.retryAllFailedDownloads()
        _feedbackMessage.value = if (count > 0) {
            app.getLocalizedString(R.string.vm_retry_failed_count, count)
        } else {
            app.getLocalizedString(R.string.vm_retry_failed_none)
        }
    }

    fun cancelTask(taskId: String) {
        app.queueEngine.cancel(taskId)
    }

    fun clearFinishedTasks() {
        app.queueEngine.clearFinished()
    }

    fun refreshLibrary() {
        viewModelScope.launch(Dispatchers.IO) {
            if (_libraryState.value.items.isEmpty()) {
                _libraryState.update { it.copy(isLoading = true) }
            }
            refreshLibraryInternal(skipIndexing = false)
        }
    }

    private suspend fun refreshLibraryInternal(skipIndexing: Boolean = false) = libraryRefreshMutex.withLock {
        app.libraryRepo.ensureBaseDirectories()
        val diskSnapshot = app.libraryRepo.scanVaultSnapshot()
        val rawAudioFolders = diskSnapshot.audioFolders
        val rawVideoFolders = diskSnapshot.videoFolders
        val vaultItems = diskSnapshot.items

        val mappedFolderEntities = runCatching { app.database.mappedFolderDao().getAllOnce() }
            .getOrDefault(emptyList())
        val excludeNoisy = runCatching { app.configRepo.excludeNoisyFoldersFlow.first() }.getOrDefault(true)
        val minMappedSec = runCatching { app.configRepo.minMappedAudioDurationSecFlow.first() }
            .getOrDefault(ConfigRepository.DEFAULT_MIN_MAPPED_DURATION_SEC)

        val mappedRawItems = mutableListOf<VaultMediaItem>()
        val extraAudioFolders = mutableListOf<VaultFolderInfo>()
        val extraVideoFolders = mutableListOf<VaultFolderInfo>()
        val seenCanonicalPaths = HashSet<String>(vaultItems.size + 64)
        vaultItems.forEach { item ->
            val can = runCatching { File(item.path).canonicalPath }.getOrDefault(item.path)
            seenCanonicalPaths.add(can)
        }

        for (mapped in mappedFolderEntities) {
            val scanned = app.libraryRepo.scanMappedFolder(mapped, excludeNoisy)
                .filter { item ->
                    val can = runCatching { File(item.path).canonicalPath }.getOrDefault(item.path)
                    seenCanonicalPaths.add(can)
                }
            mappedRawItems += scanned
            val audioInMapped = scanned.filter { it.mode == MediaMode.AUDIO }
            val videoInMapped = scanned.filter { it.mode == MediaMode.VIDEO }
            if (mapped.includeAudio) {
                extraAudioFolders += VaultFolderInfo(
                    mode = MediaMode.AUDIO,
                    name = mapped.displayName,
                    path = mapped.dirPath,
                    itemCount = audioInMapped.size,
                    totalBytes = audioInMapped.sumOf { it.sizeBytes },
                    hasPlaylistM3u8 = false,
                    latestModified = audioInMapped.maxOfOrNull { it.lastModified } ?: mapped.addedAtMillis,
                    previewMediaPath = audioInMapped.firstOrNull()?.path,
                    isMappedExternal = true
                )
            }
            if (mapped.includeVideo) {
                extraVideoFolders += VaultFolderInfo(
                    mode = MediaMode.VIDEO,
                    name = mapped.displayName,
                    path = mapped.dirPath,
                    itemCount = videoInMapped.size,
                    totalBytes = videoInMapped.sumOf { it.sizeBytes },
                    hasPlaylistM3u8 = false,
                    latestModified = videoInMapped.maxOfOrNull { it.lastModified } ?: mapped.addedAtMillis,
                    previewMediaPath = videoInMapped.firstOrNull()?.path,
                    isMappedExternal = true
                )
            }
        }

        val combinedRaw = vaultItems + mappedRawItems
        val enrichedWithCovers = enrichItemsWithCoverArt(combinedRaw)

        // Mezclar caché de metadatos Room (`local_media_metadata`)
        val metadataByPath = runCatching { app.database.localMediaMetadataDao().getAllOnce() }
            .getOrDefault(emptyList())
            .associateBy { it.filePath }

        var hiddenByShield = 0
        val mergedItemsNoFav = mutableListOf<VaultMediaItem>()
        for (item in enrichedWithCovers) {
            val meta = metadataByPath[item.path]
            val merged = item.copy(
                durationMs = meta?.durationMs ?: item.durationMs,
                artist = meta?.artist?.takeIf { it.isNotBlank() } ?: item.artist,
                album = meta?.album?.takeIf { it.isNotBlank() } ?: item.album,
                cleanTitle = meta?.cleanTitle?.takeIf { it.isNotBlank() } ?: item.cleanTitle,
                variantTag = meta?.variantTag?.takeIf { it.isNotBlank() } ?: item.variantTag,
                coverPath = meta?.customCoverPath?.takeIf { File(it).isFile } ?: item.coverPath
            )
            val passesShield = MappedFolderNoiseFilter.passesDurationShield(
                durationMs = merged.durationMs,
                minDurationSeconds = minMappedSec,
                isMappedExternal = merged.isMappedExternal,
                isAudio = merged.mode == MediaMode.AUDIO
            )
            if (passesShield) {
                mergedItemsNoFav += merged
            } else {
                hiddenByShield++
            }
        }

        val itemsByModeFolder = mergedItemsNoFav.groupBy { it.mode to it.folderName }

        val audioFolders = (rawAudioFolders + extraAudioFolders).map { folder ->
            val folderItems = itemsByModeFolder[folder.mode to folder.name].orEmpty()
            val preview = folderItems.firstOrNull { !it.coverPath.isNullOrBlank() } ?: folderItems.firstOrNull()
            folder.copy(
                itemCount = if (folder.isMappedExternal) folderItems.size else folder.itemCount,
                totalBytes = if (folder.isMappedExternal) folderItems.sumOf { it.sizeBytes } else folder.totalBytes,
                previewCoverPath = preview?.coverPath,
                previewMediaPath = preview?.path ?: folder.previewMediaPath,
                latestModified = folderItems.maxOfOrNull { it.lastModified } ?: folder.latestModified
            )
        }
        val videoFolders = (rawVideoFolders + extraVideoFolders).map { folder ->
            val folderItems = itemsByModeFolder[folder.mode to folder.name].orEmpty()
            val preview = folderItems.firstOrNull { !it.coverPath.isNullOrBlank() } ?: folderItems.firstOrNull()
            folder.copy(
                itemCount = if (folder.isMappedExternal) folderItems.size else folder.itemCount,
                totalBytes = if (folder.isMappedExternal) folderItems.sumOf { it.sizeBytes } else folder.totalBytes,
                previewCoverPath = preview?.coverPath,
                previewMediaPath = preview?.path ?: folder.previewMediaPath,
                latestModified = folderItems.maxOfOrNull { it.lastModified } ?: folder.latestModified
            )
        }

        val freeGb = app.libraryRepo.freeStorageGb()
        val cacheBytes = app.calculateCacheAndTempBytes()
        val needsIndexing = !skipIndexing && combinedRaw.any { item ->
            val cached = metadataByPath[item.path]
            cached == null ||
                cached.fileSizeBytes != item.sizeBytes ||
                cached.lastModifiedMillis != item.lastModified ||
                cached.durationMs <= 0L
        }

        val unidentifiedItems = mergedItemsNoFav.filter { item ->
            item.cleanTitle.isNullOrBlank() &&
                item.artist.isNullOrBlank() &&
                MetadataCleaner.isRawOrUnidentifiedName(item.name.substringBeforeLast('.'))
        }

        // Leer playlists/Favoritas al final bajo playlistsMutationMutex para jamás pisar toques recientes de Favoritas
        val finalItems = playlistsMutationMutex.withLock {
            val (playlistUis, favoritePaths) = loadPlaylistsAndFavoritesFromRoom(mergedItemsNoFav)
            val itemsWithFav = mergedItemsNoFav.map { item ->
                item.copy(isFavorite = item.path in favoritePaths)
            }
            val prevState = _libraryState.value
            _libraryState.value = VaultLibraryUiState(
                audioFolders = audioFolders,
                videoFolders = videoFolders,
                items = itemsWithFav,
                unidentifiedItems = unidentifiedItems,
                mappedFolders = mappedFolderEntities,
                playlists = playlistUis,
                favoritePaths = favoritePaths,
                duplicateReportByFolder = prevState.duplicateReportByFolder,
                globalDuplicateReport = prevState.globalDuplicateReport,
                isCleaningDuplicates = prevState.isCleaningDuplicates,
                semanticDuplicateGroups = prevState.semanticDuplicateGroups,
                isScanningSemanticDuplicates = prevState.isScanningSemanticDuplicates,
                hiddenByNoiseShieldCount = hiddenByShield,
                isIndexingMetadata = needsIndexing,
                freeStorageGb = freeGb,
                cacheSizeBytes = cacheBytes,
                isLoading = false
            )
            itemsWithFav
        }
        lastLibraryRefreshElapsedMs = SystemClock.elapsedRealtime()

        // Calcular duplicados exactos en segundo plano con caché SHA-256 para no frenar la apertura de la Bóveda
        scheduleBackgroundDuplicateScan(finalItems)

        if (needsIndexing) {
            scheduleBackgroundMetadataIndexing(combinedRaw)
        }
    }

    private fun scheduleBackgroundDuplicateScan(itemsSnapshot: List<VaultMediaItem>) {
        duplicateScanJob?.cancel()
        duplicateScanJob = viewModelScope.launch(Dispatchers.IO) {
            val candidates = itemsSnapshot.map { item ->
                FolderFileCandidate(
                    path = item.path,
                    name = item.name,
                    folderName = item.folderName,
                    sizeBytes = item.sizeBytes,
                    lastModified = item.lastModified,
                    isMappedExternal = item.isMappedExternal
                )
            }
            val metaByPath = candidates.associateBy { it.path }
            val cachedSigProvider: (String) -> String? = { path ->
                val c = metaByPath[path]
                val cacheKey = if (c != null) "${c.path}:${c.sizeBytes}:${c.lastModified}" else path
                contentSignatureCache[cacheKey] ?: FolderDuplicatePolicy.computeFastContentSignature(File(path))?.also { sig ->
                    if (contentSignatureCache.size > 4_000) contentSignatureCache.clear()
                    contentSignatureCache[cacheKey] = sig
                }
            }
            val byFolder = candidates
                .groupBy { it.folderName }
                .mapValues { (_, list) -> FolderDuplicatePolicy.findDuplicates(list, cachedSigProvider) }
                .filterValues { !it.isEmpty }
            val globalReport = FolderDuplicatePolicy.findDuplicates(candidates, cachedSigProvider)
            _libraryState.update { state ->
                state.copy(
                    duplicateReportByFolder = byFolder,
                    globalDuplicateReport = globalReport
                )
            }
        }
    }

    private suspend fun loadPlaylistsAndFavoritesFromRoom(
        referenceItems: List<VaultMediaItem>
    ): Pair<List<UserPlaylistUi>, Set<String>> {
        val itemsByPath = referenceItems.associateBy { it.path }
        val playlistEntities = runCatching { app.database.userPlaylistDao().getPlaylistsOnce() }
            .getOrDefault(emptyList())
        val allEntries = runCatching {
            val map = LinkedHashMap<Long, List<PlaylistEntryEntity>>()
            for (pl in playlistEntities) {
                map[pl.id] = app.database.userPlaylistDao().getEntriesForPlaylistOnce(pl.id)
            }
            map
        }.getOrDefault(emptyMap())
        val favoritesPlaylistId = playlistEntities.firstOrNull { it.isFavorites }?.id
        val baseFavorites = favoritesPlaylistId?.let { id ->
            allEntries[id].orEmpty().map { it.filePath }.toMutableSet()
        } ?: mutableSetOf()

        // Respetar cualquier toque optimista en vuelo que aún no haya terminado de escribirse
        for ((pendingPath, shouldBeFav) in desiredFavoriteState) {
            if (shouldBeFav) baseFavorites.add(pendingPath) else baseFavorites.remove(pendingPath)
        }

        val playlistUis = playlistEntities.map { pl ->
            val entries = allEntries[pl.id].orEmpty()
            var validPaths = entries.map { it.filePath }.filter { path -> path in itemsByPath || File(path).isFile }
            if (pl.isFavorites && desiredFavoriteState.isNotEmpty()) {
                val mutable = validPaths.toMutableList()
                for ((pendingPath, shouldBeFav) in desiredFavoriteState) {
                    if (shouldBeFav && pendingPath !in mutable) mutable.add(pendingPath)
                    if (!shouldBeFav) mutable.remove(pendingPath)
                }
                validPaths = mutable
            }
            val cover = pl.coverPath?.takeIf { File(it).isFile }
                ?: validPaths.firstNotNullOfOrNull { itemsByPath[it]?.coverPath }
            UserPlaylistUi(
                id = pl.id,
                name = pl.name,
                isFavorites = pl.isFavorites,
                sortMode = pl.sortMode,
                trackPaths = validPaths,
                coverPath = cover,
                sourceUrl = pl.sourceUrl,
                lastSyncedAtMillis = pl.lastSyncedAtMillis,
                updatedAtMillis = pl.updatedAtMillis
            )
        }
        return playlistUis to baseFavorites
    }

    /**
     * Refresca únicamente playlists y Favoritas desde Room (~2 ms) sin escanear disco ni esperar `libraryRefreshMutex`.
     */
    private suspend fun reloadPlaylistsStateOnlyLocked() {
        val currentItems = _libraryState.value.items
        val (playlistUis, favoritePaths) = loadPlaylistsAndFavoritesFromRoom(currentItems)
        _libraryState.update { state ->
            state.copy(
                playlists = playlistUis,
                favoritePaths = favoritePaths,
                items = state.items.map { item -> item.copy(isFavorite = item.path in favoritePaths) }
            )
        }
    }

    private fun scheduleBackgroundMetadataIndexing(itemsSnapshot: List<VaultMediaItem>) {
        metadataIndexJob?.cancel()
        metadataIndexJob = viewModelScope.launch(Dispatchers.IO) {
            val indexed = runCatching {
                app.metadataIndexer.indexMissingOrChanged(itemsSnapshot)
            }.getOrDefault(0)
            if (indexed > 0) {
                refreshLibraryInternal(skipIndexing = true)
            } else {
                _libraryState.update { it.copy(isIndexingMetadata = false) }
            }
        }
    }

    // --- Playlists virtuales sin duplicar archivos + Favoritas (♥) ---

    private suspend fun ensureFavoritesPlaylistId(): Long {
        val dao = app.database.userPlaylistDao()
        val existing = dao.getFavoritesPlaylistOnce()
        if (existing != null) return existing.id
        val now = System.currentTimeMillis()
        return dao.insertPlaylist(
            UserPlaylistEntity(
                name = "Favoritas",
                isFavorites = true,
                sortMode = UserPlaylistEntity.SORT_CUSTOM,
                createdAtMillis = now,
                updatedAtMillis = now
            )
        )
    }

    fun toggleFavorite(filePath: String) {
        if (filePath.isBlank()) return
        // 1. Actualización optimista instantánea (< 1 ms) para que el corazón responda en el mismo fotograma
        var targetAdd = true
        _libraryState.update { state ->
            val currentlyFav = filePath in state.favoritePaths
            targetAdd = !currentlyFav
            val nextFavorites = if (targetAdd) state.favoritePaths + filePath else state.favoritePaths - filePath
            val nextPlaylists = state.playlists.map { pl ->
                if (!pl.isFavorites) {
                    pl
                } else {
                    val nextPaths = if (targetAdd) {
                        if (filePath in pl.trackPaths) pl.trackPaths else pl.trackPaths + filePath
                    } else {
                        pl.trackPaths.filterNot { it == filePath }
                    }
                    pl.copy(trackPaths = nextPaths)
                }
            }
            state.copy(
                favoritePaths = nextFavorites,
                playlists = nextPlaylists,
                items = state.items.map { item ->
                    if (item.path == filePath) item.copy(isFavorite = targetAdd) else item
                }
            )
        }
        desiredFavoriteState[filePath] = targetAdd
        _feedbackMessage.value = if (targetAdd) {
            app.getLocalizedString(R.string.vm_fav_added)
        } else {
            app.getLocalizedString(R.string.vm_fav_removed)
        }

        // 2. Persistencia serializada en Room (~2 ms) sin bloquear ni escanear disco
        viewModelScope.launch(Dispatchers.IO) {
            playlistsMutationMutex.withLock {
                val finalDesired = desiredFavoriteState.remove(filePath) ?: return@withLock
                val dao = app.database.userPlaylistDao()
                val favId = ensureFavoritesPlaylistId()
                val now = System.currentTimeMillis()
                if (finalDesired) {
                    val nextPos = dao.getMaxPosition(favId) + 1
                    dao.insertEntryIgnore(
                        PlaylistEntryEntity(
                            playlistId = favId,
                            filePath = filePath,
                            position = nextPos,
                            addedAtMillis = now
                        )
                    )
                } else {
                    dao.deleteEntry(favId, filePath)
                }
                dao.touchPlaylist(favId, now)
                reloadPlaylistsStateOnlyLocked()
            }
        }
    }

    fun createVirtualPlaylist(name: String, initialTrackPaths: List<String> = emptyList()) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            playlistsMutationMutex.withLock {
                val dao = app.database.userPlaylistDao()
                val now = System.currentTimeMillis()
                val id = dao.insertPlaylist(
                    UserPlaylistEntity(
                        name = clean,
                        isFavorites = false,
                        sortMode = UserPlaylistEntity.SORT_CUSTOM,
                        createdAtMillis = now,
                        updatedAtMillis = now
                    )
                )
                if (initialTrackPaths.isNotEmpty()) {
                    val entries = initialTrackPaths.distinct().mapIndexed { idx, path ->
                        PlaylistEntryEntity(
                            playlistId = id,
                            filePath = path,
                            position = idx,
                            addedAtMillis = now
                        )
                    }
                    dao.upsertEntries(entries)
                }
                reloadPlaylistsStateOnlyLocked()
            }
            _feedbackMessage.value = app.getLocalizedString(R.string.vm_playlist_created, clean)
        }
    }

    fun renameVirtualPlaylist(playlistId: Long, newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            playlistsMutationMutex.withLock {
                app.database.userPlaylistDao().renamePlaylist(playlistId, clean, System.currentTimeMillis())
                reloadPlaylistsStateOnlyLocked()
            }
            _feedbackMessage.value = app.getLocalizedString(R.string.vm_playlist_renamed, clean)
        }
    }

    fun deleteVirtualPlaylist(playlistId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            val deleted = playlistsMutationMutex.withLock {
                val dao = app.database.userPlaylistDao()
                val removed = dao.deleteNonFavoritesPlaylist(playlistId)
                if (removed && _vaultOpenPlaylistId.value == playlistId) {
                    _vaultOpenPlaylistId.value = null
                }
                reloadPlaylistsStateOnlyLocked()
                removed
            }
            if (deleted) {
                _feedbackMessage.value = app.getLocalizedString(R.string.vm_playlist_deleted)
            }
        }
    }

    fun addTracksToPlaylist(playlistId: Long, trackPaths: List<String>) {
        if (trackPaths.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val added = playlistsMutationMutex.withLock {
                val dao = app.database.userPlaylistDao()
                val now = System.currentTimeMillis()
                var nextPos = dao.getMaxPosition(playlistId) + 1
                var count = 0
                for (path in trackPaths.distinct()) {
                    val inserted = dao.insertEntryIgnore(
                        PlaylistEntryEntity(
                            playlistId = playlistId,
                            filePath = path,
                            position = nextPos,
                            addedAtMillis = now
                        )
                    )
                    if (inserted != -1L) {
                        nextPos++
                        count++
                    }
                }
                dao.touchPlaylist(playlistId, now)
                reloadPlaylistsStateOnlyLocked()
                count
            }
            _feedbackMessage.value = if (added > 0) {
                app.getLocalizedString(R.string.vm_playlist_tracks_added, added)
            } else {
                app.getLocalizedString(R.string.vm_playlist_tracks_already_present)
            }
        }
    }

    fun removeTrackFromPlaylist(playlistId: Long, filePath: String) {
        viewModelScope.launch(Dispatchers.IO) {
            playlistsMutationMutex.withLock {
                val dao = app.database.userPlaylistDao()
                dao.deleteEntry(playlistId, filePath)
                dao.touchPlaylist(playlistId, System.currentTimeMillis())
                reloadPlaylistsStateOnlyLocked()
            }
        }
    }

    fun reorderVirtualPlaylistTrack(playlistId: Long, fromIndex: Int, toIndex: Int) {
        val current = _libraryState.value.playlists.firstOrNull { it.id == playlistId } ?: return
        val reordered = PlaylistOrderHelper.reorder(current.trackPaths, fromIndex, toIndex)
        if (reordered == current.trackPaths) return

        // Actualización optimista inmediata para arrastre 100 % fluido
        _libraryState.update { state ->
            state.copy(
                playlists = state.playlists.map { pl ->
                    if (pl.id == playlistId) pl.copy(trackPaths = reordered) else pl
                }
            )
        }
        // Escritura serializada y con debounce corto para evitar colisiones SQLite al arrastrar rápido
        playlistOrderSaveJob?.cancel()
        playlistOrderSaveJob = viewModelScope.launch(Dispatchers.IO) {
            delay(180L)
            playlistsMutationMutex.withLock {
                app.database.userPlaylistDao().replaceOrder(playlistId, reordered, System.currentTimeMillis())
            }
        }
    }

    fun playVirtualPlaylist(playlist: UserPlaylistUi, startIndex: Int = 0, shuffle: Boolean = false) {
        val itemsByPath = _libraryState.value.items.associateBy { it.path }
        val resolvedItems = playlist.trackPaths.mapNotNull { itemsByPath[it] }
        if (resolvedItems.isEmpty()) {
            _feedbackMessage.value = app.getLocalizedString(R.string.vm_playlist_no_tracks)
            return
        }
        val tracks = resolvedItems.map { it.toPlayableTrack() }
        val safeIdx = if (shuffle) Random.nextInt(tracks.size) else startIndex.coerceIn(0, tracks.lastIndex)
        app.playerController.playOfflineQueue(
            tracks = tracks,
            startIndex = safeIdx,
            shuffle = shuffle,
            expandPlayer = tracks[safeIdx].isVideo
        )
        _feedbackMessage.value = if (shuffle) {
            app.getLocalizedString(R.string.vm_playlist_playing_shuffle, playlist.name, tracks.size)
        } else {
            app.getLocalizedString(R.string.vm_playlist_playing, playlist.name, tracks.size)
        }
    }

    fun exportVirtualPlaylistM3u8(playlist: UserPlaylistUi) {
        viewModelScope.launch(Dispatchers.IO) {
            val out = app.libraryRepo.exportVirtualPlaylistM3u8(playlist.name, playlist.trackPaths)
            _feedbackMessage.value = if (out != null) {
                app.getLocalizedString(R.string.vm_playlist_exported, out.name)
            } else {
                app.getLocalizedString(R.string.vm_playlist_export_failed)
            }
        }
    }

    // --- Carpetas externas mapeadas + Importación de archivos locales ---

    fun linkLocalFolder(
        dirPath: String,
        displayName: String? = null,
        includeAudio: Boolean = true,
        includeVideo: Boolean = false
    ) {
        val dir = File(dirPath)
        if (!dir.isDirectory) {
            _feedbackMessage.value = app.getLocalizedString(R.string.vm_folder_unavailable)
            return
        }
        val cleanName = displayName?.trim()?.takeIf { it.isNotEmpty() }
            ?: dir.name.ifBlank { app.getLocalizedString(R.string.vm_folder_local_default) }
        viewModelScope.launch(Dispatchers.IO) {
            app.database.mappedFolderDao().upsert(
                MappedFolderEntity(
                    dirPath = dir.absolutePath,
                    displayName = cleanName,
                    includeAudio = includeAudio,
                    includeVideo = includeVideo,
                    addedAtMillis = System.currentTimeMillis()
                )
            )
            refreshLibraryInternal(skipIndexing = false)
            _feedbackMessage.value = app.getLocalizedString(R.string.vm_folder_linked, cleanName)
        }
    }

    fun linkLocalFoldersBatch(folders: List<Triple<String, String, Boolean>>) {
        if (folders.isEmpty()) return
        val now = System.currentTimeMillis()
        val valid = folders.mapNotNull { (dirPath, displayName, includeVideo) ->
            val dir = File(dirPath)
            if (!dir.isDirectory) return@mapNotNull null
            val cleanName = displayName.trim().ifEmpty { dir.name.ifBlank { "Carpeta local" } }
            MappedFolderEntity(
                dirPath = dir.absolutePath,
                displayName = cleanName,
                includeAudio = true,
                includeVideo = includeVideo,
                addedAtMillis = now
            )
        }
        if (valid.isEmpty()) {
            _feedbackMessage.value = app.getLocalizedString(R.string.vm_folders_none_available)
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val dao = app.database.mappedFolderDao()
            valid.forEach { dao.upsert(it) }
            refreshLibraryInternal(skipIndexing = false)
            _feedbackMessage.value = if (valid.size == 1) {
                app.getLocalizedString(R.string.vm_folder_linked, valid.first().displayName)
            } else {
                app.getLocalizedString(R.string.vm_folders_linked_multi, valid.size)
            }
        }
    }

    fun linkDocumentTreeUri(treeUri: Uri, includeAudio: Boolean = true, includeVideo: Boolean = false) {
        val resolved = app.libraryRepo.resolveDocumentTreeUriToPath(treeUri)
        if (resolved == null) {
            _feedbackMessage.value = app.getLocalizedString(R.string.vm_folder_uri_unreadable)
            return
        }
        linkLocalFolder(resolved, includeAudio = includeAudio, includeVideo = includeVideo)
    }

    fun unlinkLocalFolder(dirPath: String) {
        viewModelScope.launch(Dispatchers.IO) {
            app.database.mappedFolderDao().deleteByPath(dirPath)
            refreshLibraryInternal(skipIndexing = true)
            _feedbackMessage.value = app.getLocalizedString(R.string.vm_folder_unlinked)
        }
    }

    fun importLocalMediaUris(uris: List<Uri>, targetFolder: String = "General") {
        if (uris.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val count = app.libraryRepo.importExternalUris(uris, targetFolder)
            if (count > 0) {
                refreshLibraryInternal(skipIndexing = false)
                _feedbackMessage.value = app.getLocalizedString(R.string.vm_files_imported, count, targetFolder)
            } else {
                _feedbackMessage.value = app.getLocalizedString(R.string.vm_files_import_none)
            }
        }
    }

    fun importLocalFilesToFolder(
        sourcePaths: List<String>,
        targetFolder: String = "General",
        moveFiles: Boolean = true
    ) {
        if (sourcePaths.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val summary = app.libraryRepo.transferLocalFiles(sourcePaths, targetFolder, moveFiles)
            if (moveFiles) {
                syncRoomAfterMove(summary, targetFolder)
            }
            refreshLibraryInternal(skipIndexing = false)
            _feedbackMessage.value = formatTransferFeedback(summary, targetFolder, moveFiles)
        }
    }

    private suspend fun syncRoomAfterMove(summary: LocalFileTransferSummary, targetFolder: String) {
        val now = System.currentTimeMillis()
        val mediaDao = app.database.downloadedMediaDao()
        val metaDao = app.database.localMediaMetadataDao()
        val playlistDao = app.database.userPlaylistDao()
        val lyricsDao = app.database.lyricsCacheDao()
        val remappedForPlayer = LinkedHashMap<String, String>()

        for ((oldPath, newPath) in summary.transferredPaths) {
            mediaDao.updateLocation(
                oldPath = oldPath,
                newFolder = targetFolder,
                newPath = newPath,
                updatedAt = now
            )
            if (oldPath != newPath) {
                metaDao.updateFilePath(oldPath, newPath)
                metaDao.deleteByPath(oldPath)
                runCatching { lyricsDao.updateFilePath(oldPath, newPath) }
                remappedForPlayer[oldPath] = newPath
            }
        }
        for ((oldPath, existingPath) in summary.deduplicatedPaths) {
            mediaDao.deleteByPath(oldPath)
            metaDao.deleteByPath(oldPath)
            if (oldPath != existingPath) {
                remappedForPlayer[oldPath] = existingPath
            }
        }
        playlistsMutationMutex.withLock {
            for ((oldPath, newPath) in summary.transferredPaths) {
                playlistDao.updateFilePathInEntries(oldPath, newPath)
                playlistDao.deletePathFromAllPlaylists(oldPath)
            }
            for ((oldPath, existingPath) in summary.deduplicatedPaths) {
                playlistDao.updateFilePathInEntries(oldPath, existingPath)
                playlistDao.deletePathFromAllPlaylists(oldPath)
            }
        }
        if (remappedForPlayer.isNotEmpty()) {
            app.playerController.remapLocalTrackPaths(remappedForPlayer)
        }
    }

    private fun formatTransferFeedback(
        summary: LocalFileTransferSummary,
        targetFolder: String,
        moveFiles: Boolean
    ): String {
        val verb = if (moveFiles) {
            app.getLocalizedString(R.string.vm_transfer_verb_moved)
        } else {
            app.getLocalizedString(R.string.vm_transfer_verb_copied)
        }
        val parts = mutableListOf<String>()
        if (summary.movedOrCopiedCount > 0) {
            parts += app.getLocalizedString(
                R.string.vm_transfer_moved_copied,
                summary.movedOrCopiedCount,
                verb,
                targetFolder
            )
        }
        if (summary.deduplicatedPaths.isNotEmpty()) {
            parts += app.getLocalizedString(
                R.string.vm_transfer_consolidated,
                summary.deduplicatedPaths.size,
                targetFolder
            )
        }
        if (summary.skippedAlreadyInOtherVaultFolder > 0) {
            parts += app.getLocalizedString(
                R.string.vm_transfer_skipped_other_folder,
                summary.skippedAlreadyInOtherVaultFolder
            )
        }
        if (summary.skippedDuplicates > 0) {
            parts += app.getLocalizedString(R.string.vm_transfer_skipped_duplicates, summary.skippedDuplicates)
        }
        if (parts.isEmpty()) {
            return if (summary.failedCount > 0) {
                app.getLocalizedString(R.string.vm_transfer_failed, targetFolder)
            } else {
                app.getLocalizedString(R.string.vm_transfer_no_changes, targetFolder)
            }
        }
        return parts.joinToString(" • ")
    }

    // --- Editor rápido de metadatos (título limpio y artista sin romper el archivo) ---

    fun updateTrackMetadata(item: VaultMediaItem, cleanTitle: String, artist: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val dao = app.database.localMediaMetadataDao()
            val existing = dao.getByPath(item.path)
            val now = System.currentTimeMillis()
            dao.upsert(
                LocalMediaMetadataEntity(
                    filePath = item.path,
                    fileSizeBytes = item.sizeBytes,
                    lastModifiedMillis = item.lastModified,
                    durationMs = existing?.durationMs ?: item.durationMs,
                    artist = artist.trim().takeIf { it.isNotEmpty() },
                    album = existing?.album ?: item.album,
                    cleanTitle = cleanTitle.trim().takeIf { it.isNotEmpty() },
                    variantTag = existing?.variantTag,
                    customCoverPath = existing?.customCoverPath,
                    mimeType = existing?.mimeType,
                    sourceType = existing?.sourceType ?: if (item.isMappedExternal) {
                        LocalMediaMetadataEntity.SOURCE_MAPPED_EXTERNAL
                    } else {
                        LocalMediaMetadataEntity.SOURCE_VAULT
                    },
                    isHidden = existing?.isHidden ?: false,
                    indexedAtMillis = existing?.indexedAtMillis?.takeIf { it > 0L } ?: now
                )
            )
            refreshLibraryInternal(skipIndexing = true)
            _feedbackMessage.value = app.getLocalizedString(R.string.vm_info_updated)
        }
    }

    fun updateTrackCustomCover(item: VaultMediaItem, imageUri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val savedFile = app.coverArtStore.saveCustomCoverFromUri(item.path, imageUri)
            if (savedFile == null) {
                _feedbackMessage.value = app.getLocalizedString(R.string.vm_cover_read_failed)
                return@launch
            }
            val dao = app.database.localMediaMetadataDao()
            val existing = dao.getByPath(item.path)
            val now = System.currentTimeMillis()
            dao.upsert(
                LocalMediaMetadataEntity(
                    filePath = item.path,
                    fileSizeBytes = item.sizeBytes,
                    lastModifiedMillis = item.lastModified,
                    durationMs = existing?.durationMs ?: item.durationMs,
                    artist = existing?.artist ?: item.artist,
                    album = existing?.album ?: item.album,
                    cleanTitle = existing?.cleanTitle ?: item.cleanTitle,
                    variantTag = existing?.variantTag ?: item.variantTag,
                    customCoverPath = savedFile.absolutePath,
                    mimeType = existing?.mimeType,
                    sourceType = existing?.sourceType ?: if (item.isMappedExternal) {
                        LocalMediaMetadataEntity.SOURCE_MAPPED_EXTERNAL
                    } else {
                        LocalMediaMetadataEntity.SOURCE_VAULT
                    },
                    isHidden = existing?.isHidden ?: false,
                    indexedAtMillis = existing?.indexedAtMillis?.takeIf { it > 0L } ?: now
                )
            )
            com.mediavault.app.ui.components.ThumbnailMemoryCache.clear()
            app.notifyCoverArtUpdated()
            refreshLibraryInternal(skipIndexing = true)
            _feedbackMessage.value = app.getLocalizedString(R.string.vm_cover_custom_saved)
        }
    }

    fun restoreOriginalTrackCover(item: VaultMediaItem) {
        viewModelScope.launch(Dispatchers.IO) {
            val dao = app.database.localMediaMetadataDao()
            val existing = dao.getByPath(item.path)
            val now = System.currentTimeMillis()
            dao.upsert(
                LocalMediaMetadataEntity(
                    filePath = item.path,
                    fileSizeBytes = item.sizeBytes,
                    lastModifiedMillis = item.lastModified,
                    durationMs = existing?.durationMs ?: item.durationMs,
                    artist = existing?.artist ?: item.artist,
                    album = existing?.album ?: item.album,
                    cleanTitle = existing?.cleanTitle ?: item.cleanTitle,
                    variantTag = existing?.variantTag ?: item.variantTag,
                    customCoverPath = null,
                    mimeType = existing?.mimeType,
                    sourceType = existing?.sourceType ?: if (item.isMappedExternal) {
                        LocalMediaMetadataEntity.SOURCE_MAPPED_EXTERNAL
                    } else {
                        LocalMediaMetadataEntity.SOURCE_VAULT
                    },
                    isHidden = existing?.isHidden ?: false,
                    indexedAtMillis = existing?.indexedAtMillis?.takeIf { it > 0L } ?: now
                )
            )
            com.mediavault.app.ui.components.ThumbnailMemoryCache.clear()
            app.notifyCoverArtUpdated()
            refreshLibraryInternal(skipIndexing = true)
            _feedbackMessage.value = app.getLocalizedString(R.string.vm_cover_original_restored)
        }
    }

    private suspend fun enrichItemsWithCoverArt(rawItems: List<VaultMediaItem>): List<VaultMediaItem> {
        if (rawItems.isEmpty()) return emptyList()
        val indexed = runCatching { app.database.downloadedMediaDao().getAll() }.getOrDefault(emptyList())
        val completed = runCatching { app.database.downloadRecordDao().getCompletedOnce() }.getOrDefault(emptyList())

        val recByPath = HashMap<String, com.mediavault.app.data.DownloadedMediaEntity>(indexed.size)
        val vidByNormTitle = HashMap<String, String>(indexed.size + completed.size)
        for (rec in indexed) {
            if (rec.videoId.isBlank()) continue
            recByPath[rec.filePath] = rec
            val normTitle = normalizeMediaLookupKey(rec.title)
            if (normTitle.length >= 4) vidByNormTitle.putIfAbsent(normTitle, rec.videoId)
            val fileBase = File(rec.filePath).nameWithoutExtension
            if (titlesAreCompatible(rec.title, fileBase)) {
                val normBase = normalizeMediaLookupKey(fileBase)
                if (normBase.length >= 4) vidByNormTitle.putIfAbsent(normBase, rec.videoId)
            }
        }
        for (rec in completed) {
            val vid = UrlExtractor.extractYouTubeVideoId(rec.url) ?: continue
            val normTitle = normalizeMediaLookupKey(rec.title)
            if (normTitle.length >= 4) vidByNormTitle.putIfAbsent(normTitle, vid)
        }

        val missingIdsToFetch = mutableListOf<String>()
        val enriched = rawItems.map { item ->
            val baseName = item.name.substringBeforeLast('.').ifBlank { item.name }
            val byPathRec = recByPath[item.path]
            val verifiedByPathVid = byPathRec
                ?.takeIf { titlesAreCompatible(it.title, baseName) }
                ?.videoId
            // Evaluar coincidencia difusa (y portada embebida) SOLO si no hubo match exacto por ruta o videoId
            val resolvedVid = item.videoId
                ?: verifiedByPathVid
                ?: vidByNormTitle[normalizeMediaLookupKey(baseName)]?.takeIf {
                    item.mode != MediaMode.AUDIO || !app.coverArtStore.hasEmbeddedArtwork(item.path)
                }
            val coverFile = app.coverArtStore.existingCoverFile(resolvedVid)
            if (resolvedVid != null && coverFile == null && requestedCoverBackfills.add(resolvedVid)) {
                missingIdsToFetch += resolvedVid
            }
            item.copy(
                videoId = resolvedVid,
                coverPath = coverFile?.absolutePath
            )
        }

        if (missingIdsToFetch.isNotEmpty()) {
            viewModelScope.launch(Dispatchers.IO) {
                var savedAny = false
                for (vid in missingIdsToFetch) {
                    if (app.coverArtStore.saveCoverForVideoId(vid) != null) {
                        savedAny = true
                    }
                }
                if (savedAny) {
                    app.notifyCoverArtUpdated()
                }
            }
        }
        return enriched
    }

    private fun normalizeMediaLookupKey(raw: String): String =
        raw.lowercase().replace(Regex("[^a-z0-9]"), "")

    /**
     * Evita asociar una portada errónea si dos descargas paralelas previas cruzaron un `filePath` en Room.
     */
    private fun titlesAreCompatible(indexedTitle: String, fileBaseName: String): Boolean =
        MetadataIntegrityGuard.areTitlesCompatible(indexedTitle, fileBaseName)

    fun createFolder(mode: MediaMode, name: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val created = app.libraryRepo.createFolder(mode, name)
            if (created != null) {
                refreshLibraryInternal()
                _feedbackMessage.value = app.getLocalizedString(R.string.vm_folder_ready, created.name)
            } else {
                _feedbackMessage.value = app.getLocalizedString(R.string.vm_folder_invalid_name)
            }
        }
    }

    fun playVaultSelection(items: List<VaultMediaItem>) {
        if (items.isEmpty()) return
        val first = items.first()
        val sameMode = items.filter { it.mode == first.mode }.ifEmpty { items }
        val tracks = sameMode.map { it.toPlayableTrack() }
        app.playerController.playOfflineQueue(
            tracks = tracks,
            startIndex = 0,
            shuffle = false,
            expandPlayer = first.mode == MediaMode.VIDEO
        )
        _feedbackMessage.value = app.getLocalizedString(R.string.vm_playing_selection, tracks.size)
    }

    fun moveItem(item: VaultMediaItem, targetFolder: String) {
        moveItems(listOf(item), targetFolder)
    }

    fun moveItems(items: List<VaultMediaItem>, targetFolder: String) {
        if (items.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val summary = app.libraryRepo.transferLocalFiles(
                sourcePaths = items.map { it.path },
                targetFolderName = targetFolder,
                moveFiles = true
            )
            syncRoomAfterMove(summary, targetFolder)
            refreshLibraryInternal(skipIndexing = items.none { it.isMappedExternal })
            _feedbackMessage.value = formatTransferFeedback(summary, targetFolder, moveFiles = true)
        }
    }

    fun copyItem(item: VaultMediaItem, targetFolder: String) {
        copyItems(listOf(item), targetFolder)
    }

    fun copyItems(items: List<VaultMediaItem>, targetFolder: String) {
        if (items.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val summary = app.libraryRepo.transferLocalFiles(
                sourcePaths = items.map { it.path },
                targetFolderName = targetFolder,
                moveFiles = false
            )
            refreshLibraryInternal(skipIndexing = false)
            _feedbackMessage.value = formatTransferFeedback(summary, targetFolder, moveFiles = false)
        }
    }

    fun renameVaultFolder(oldFolderName: String, newFolderName: String) {
        val cleanOld = oldFolderName.trim()
        val cleanNew = newFolderName.trim()
        if (cleanOld.isEmpty() || cleanNew.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val result = app.libraryRepo.renameVaultFolder(cleanOld, cleanNew)
            if (result.remappedPaths.isNotEmpty()) {
                syncRoomAfterMove(
                    LocalFileTransferSummary(transferredPaths = result.remappedPaths),
                    targetFolder = result.newFolderName
                )
            }
            if (result.renamed) {
                val resolvedNew = result.newFolderName
                if (cleanOld in pinnedFolders.value) {
                    app.configRepo.togglePinnedFolder(cleanOld)
                    if (resolvedNew !in pinnedFolders.value) {
                        app.configRepo.togglePinnedFolder(resolvedNew)
                    }
                }
                if (_vaultOpenFolder.value == cleanOld) {
                    _vaultOpenFolder.value = resolvedNew
                }
                refreshLibraryInternal(skipIndexing = true)
                _feedbackMessage.value = app.getLocalizedString(R.string.vm_folder_renamed, resolvedNew)
            } else {
                _feedbackMessage.value = result.errorMessage ?: app.getLocalizedString(R.string.vm_folder_rename_failed)
            }
        }
    }

    suspend fun previewMetadataCleanup(): List<MetadataCleanProposal> = withContext(Dispatchers.Default) {
        val items = _libraryState.value.items
        val knownArtists = items.mapNotNull { it.artist?.takeIf { a -> a.isNotBlank() } }.toSet()
        val normalizedKnownArtists = MetadataCleaner.normalizeKnownArtistSet(knownArtists)
        val proposals = ArrayList<MetadataCleanProposal>()
        for (item in items) {
            val cleaned = MetadataCleaner.clean(
                rawFileName = item.name,
                embeddedTitle = item.cleanTitle,
                embeddedArtist = item.artist,
                existingVariantTag = item.variantTag,
                preNormalizedKnownArtists = normalizedKnownArtists
            )
            if (cleaned.isUnidentified) continue
            val currentDisplay = item.displayTitle
            val titleDiffers = cleaned.cleanTitle != currentDisplay
            val artistDiffers = cleaned.artist != null && cleaned.artist != item.artist
            val variantDiffers = cleaned.variantTag != null && cleaned.variantTag != item.variantTag
            if (titleDiffers || artistDiffers || variantDiffers) {
                proposals += MetadataCleanProposal(
                    filePath = item.path,
                    currentTitle = currentDisplay,
                    currentArtist = item.artist,
                    proposedTitle = cleaned.cleanTitle,
                    proposedArtist = cleaned.artist ?: item.artist,
                    proposedVariantTag = cleaned.variantTag ?: item.variantTag
                )
            }
        }
        proposals
    }

    fun applyMetadataCleanup(proposals: List<MetadataCleanProposal>) {
        if (proposals.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val dao = app.database.localMediaMetadataDao()
            val itemsByPath = _libraryState.value.items.associateBy { it.path }
            val now = System.currentTimeMillis()
            val batch = ArrayList<LocalMediaMetadataEntity>(proposals.size)
            for (proposal in proposals) {
                val item = itemsByPath[proposal.filePath] ?: continue
                val existing = dao.getByPath(item.path)
                batch += LocalMediaMetadataEntity(
                    filePath = item.path,
                    fileSizeBytes = item.sizeBytes,
                    lastModifiedMillis = item.lastModified,
                    durationMs = existing?.durationMs ?: item.durationMs,
                    artist = proposal.proposedArtist,
                    album = existing?.album ?: item.album,
                    cleanTitle = proposal.proposedTitle,
                    variantTag = proposal.proposedVariantTag,
                    customCoverPath = existing?.customCoverPath,
                    mimeType = existing?.mimeType,
                    sourceType = existing?.sourceType ?: if (item.isMappedExternal) {
                        LocalMediaMetadataEntity.SOURCE_MAPPED_EXTERNAL
                    } else {
                        LocalMediaMetadataEntity.SOURCE_VAULT
                    },
                    isHidden = existing?.isHidden ?: false,
                    indexedAtMillis = existing?.indexedAtMillis?.takeIf { it > 0L } ?: now
                )
            }
            if (batch.isNotEmpty()) {
                dao.upsertAll(batch)
            }
            refreshLibraryInternal(skipIndexing = true)
            _feedbackMessage.value = app.getLocalizedString(R.string.vm_metadata_cleaned, batch.size)
        }
    }

    fun scanSemanticDuplicates() {
        if (_libraryState.value.isScanningSemanticDuplicates) return
        _libraryState.update { it.copy(isScanningSemanticDuplicates = true) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val state = _libraryState.value
                val exactRedundant = state.globalDuplicateReport.redundantPaths
                val candidates = state.items.map { item ->
                    val cleaned = MetadataCleaner.clean(
                        rawFileName = item.name,
                        embeddedTitle = item.cleanTitle,
                        embeddedArtist = item.artist,
                        existingVariantTag = item.variantTag
                    )
                    SemanticCandidate(
                        filePath = item.path,
                        displayName = item.displayTitle,
                        cleanTitle = cleaned.cleanTitle,
                        artist = cleaned.artist ?: item.artist,
                        variantTag = cleaned.variantTag ?: item.variantTag,
                        durationMs = item.durationMs,
                        sizeBytes = item.sizeBytes,
                        folderName = item.folderName,
                        isAudio = item.mode == MediaMode.AUDIO
                    )
                }
                val groups = SemanticDuplicatePolicy.findSemanticDuplicates(
                    candidates = candidates,
                    exactDuplicatePathsToSkip = exactRedundant
                )
                _libraryState.update {
                    it.copy(
                        semanticDuplicateGroups = groups,
                        isScanningSemanticDuplicates = false
                    )
                }
                _feedbackMessage.value = if (groups.isEmpty()) {
                    app.getLocalizedString(R.string.vm_semantic_dup_none)
                } else {
                    app.getLocalizedString(R.string.vm_semantic_dup_found, groups.size)
                }
            } catch (_: Throwable) {
                _libraryState.update { it.copy(isScanningSemanticDuplicates = false) }
            }
        }
    }

    fun deleteSemanticDuplicateItem(item: VaultMediaItem) {
        viewModelScope.launch(Dispatchers.IO) {
            val deleted = app.libraryRepo.deleteItem(item)
            if (deleted) {
                runCatching { app.database.downloadedMediaDao().deleteByPath(item.path) }
                runCatching { app.database.localMediaMetadataDao().deleteByPath(item.path) }
                playlistsMutationMutex.withLock {
                    runCatching { app.database.userPlaylistDao().deletePathFromAllPlaylists(item.path) }
                }
                app.playerController.removeLocalTrackPaths(setOf(item.path))
                refreshLibraryInternal(skipIndexing = true)
                scanSemanticDuplicates()
                _feedbackMessage.value = app.getLocalizedString(R.string.vm_file_deleted_named, item.displayTitle)
            } else {
                _feedbackMessage.value = app.getLocalizedString(R.string.vm_file_delete_failed)
            }
        }
    }

    fun deleteVaultFolder(folderName: String, moveContentsToGeneral: Boolean) {
        val clean = folderName.trim()
        if (clean.isEmpty() || clean.equals("General", ignoreCase = true)) {
            _feedbackMessage.value = app.getLocalizedString(R.string.vm_folder_general_protected)
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val existingItemsByPath = _libraryState.value.items
                .filter { it.folderName == clean && !it.isMappedExternal }
                .associateBy { it.path }

            val result = app.libraryRepo.deleteVaultFolder(clean, moveContentsToGeneral)
            if (moveContentsToGeneral) {
                syncRoomAfterMove(
                    LocalFileTransferSummary(
                        transferredPaths = result.movedToGeneralPaths,
                        deduplicatedPaths = result.deduplicatedToGeneralPaths
                    ),
                    targetFolder = app.vaultPolicy.singlesFolderName
                )
            } else {
                val mediaDao = app.database.downloadedMediaDao()
                val metaDao = app.database.localMediaMetadataDao()
                val playlistDao = app.database.userPlaylistDao()
                playlistsMutationMutex.withLock {
                    for (removedPath in result.deletedPaths) {
                        mediaDao.deleteByPath(removedPath)
                        metaDao.deleteByPath(removedPath)
                        playlistDao.deletePathFromAllPlaylists(removedPath)
                        existingItemsByPath[removedPath]?.let { oldItem ->
                            oldItem.videoId?.takeIf { it.isNotBlank() }?.let { vid ->
                                app.libraryRepo.removeVideoIdFromArchive(oldItem.mode, vid)
                            }
                        }
                    }
                }
                if (result.deletedPaths.isNotEmpty()) {
                    app.playerController.removeLocalTrackPaths(result.deletedPaths.toSet())
                }
            }

            if (result.folderRemoved) {
                if (clean in pinnedFolders.value) {
                    app.configRepo.togglePinnedFolder(clean)
                }
                if (_vaultOpenFolder.value == clean) {
                    _vaultOpenFolder.value = null
                }
            }
            refreshLibraryInternal(skipIndexing = true)
            _feedbackMessage.value = when {
                result.folderRemoved && moveContentsToGeneral &&
                    (result.movedToGeneralPaths.isNotEmpty() || result.deduplicatedToGeneralPaths.isNotEmpty()) ->
                    app.getLocalizedString(R.string.vm_folder_deleted_moved, clean)
                result.folderRemoved && result.deletedPaths.isNotEmpty() ->
                    app.getLocalizedString(R.string.vm_folder_deleted_with_files, clean, result.deletedPaths.size)
                result.folderRemoved ->
                    app.getLocalizedString(R.string.vm_folder_deleted, clean)
                else ->
                    app.getLocalizedString(R.string.vm_folder_delete_failed, clean)
            }
        }
    }

    fun cleanDuplicatesInFolder(folderName: String) {
        val report = _libraryState.value.duplicateReportByFolder[folderName] ?: return
        cleanDuplicateReport(report, scopeLabel = folderName)
    }

    fun cleanGlobalDuplicates() {
        val report = _libraryState.value.globalDuplicateReport
        cleanDuplicateReport(report, scopeLabel = "la Bóveda")
    }

    private fun cleanDuplicateReport(report: FolderDuplicateReport, scopeLabel: String) {
        if (duplicateCleanJob?.isActive == true) return
        if (report.isEmpty) {
            _feedbackMessage.value = app.getLocalizedString(R.string.vm_dup_clean_none, scopeLabel)
            return
        }
        _libraryState.update { it.copy(isCleaningDuplicates = true) }
        _feedbackMessage.value = app.getLocalizedString(R.string.vm_dup_cleaning, report.redundantCount)

        duplicateCleanJob = viewModelScope.launch(Dispatchers.IO) {
            val mediaDao = app.database.downloadedMediaDao()
            val metaDao = app.database.localMediaMetadataDao()
            val playlistDao = app.database.userPlaylistDao()

            var deletedCount = 0
            var reclaimedBytes = 0L
            val remappedForPlayer = LinkedHashMap<String, String>()

            try {
                for (group in report.groups) {
                    val keeperPath = group.keeper.path
                    val sizeByPath = group.redundantCopies.associate { it.path to it.sizeBytes }
                    val deletedInGroup = runCatching {
                        app.libraryRepo.deleteRedundantDuplicateGroup(
                            keeperPath = keeperPath,
                            redundantPaths = group.redundantCopies.map { it.path }
                        )
                    }.getOrDefault(emptyList())

                    if (deletedInGroup.isNotEmpty()) {
                        playlistsMutationMutex.withLock {
                            for (deletedPath in deletedInGroup) {
                                runCatching {
                                    playlistDao.updateFilePathInEntries(deletedPath, keeperPath)
                                    playlistDao.deletePathFromAllPlaylists(deletedPath)
                                    mediaDao.deleteByPath(deletedPath)
                                    metaDao.deleteByPath(deletedPath)
                                }
                                remappedForPlayer[deletedPath] = keeperPath
                                deletedCount++
                                reclaimedBytes += sizeByPath[deletedPath] ?: group.sizeBytes
                            }
                        }
                    }
                }
                if (remappedForPlayer.isNotEmpty()) {
                    app.playerController.remapLocalTrackPaths(remappedForPlayer)
                }
            } finally {
                refreshLibraryInternal(skipIndexing = true)
                _libraryState.update { it.copy(isCleaningDuplicates = false) }
                _feedbackMessage.value = if (deletedCount > 0) {
                    val mb = reclaimedBytes / (1024.0 * 1024.0)
                    val sizeLabel = if (mb >= 1.0) "%.1f MB".format(mb) else "${reclaimedBytes / 1024L} KB"
                    app.getLocalizedString(R.string.vm_dup_cleaned, deletedCount, sizeLabel)
                } else {
                    app.getLocalizedString(R.string.vm_dup_clean_none_found, scopeLabel)
                }
            }
        }
    }

    fun deleteItem(item: VaultMediaItem) {
        deleteItems(listOf(item))
    }

    fun deleteItems(items: List<VaultMediaItem>) {
        if (items.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            var deletedCount = 0
            val deletedPaths = mutableListOf<String>()
            for (item in items) {
                if (app.libraryRepo.deleteItem(item)) {
                    deletedPaths += item.path
                    deletedCount++
                }
            }
            if (deletedPaths.isNotEmpty()) {
                val mediaDao = app.database.downloadedMediaDao()
                val metaDao = app.database.localMediaMetadataDao()
                val playlistDao = app.database.userPlaylistDao()
                playlistsMutationMutex.withLock {
                    for (path in deletedPaths) {
                        mediaDao.deleteByPath(path)
                        metaDao.deleteByPath(path)
                        playlistDao.deletePathFromAllPlaylists(path)
                    }
                }
                app.playerController.removeLocalTrackPaths(deletedPaths.toSet())
            }
            refreshLibraryInternal()
            _feedbackMessage.value = when {
                deletedCount == 1 && items.size == 1 -> app.getLocalizedString(R.string.vm_file_deleted)
                deletedCount > 0 -> app.getLocalizedString(R.string.vm_files_deleted_count, deletedCount)
                else -> app.getLocalizedString(R.string.vm_delete_failed)
            }
        }
    }

    fun rebuildPlaylists() {
        viewModelScope.launch(Dispatchers.IO) {
            app.libraryRepo.rebuildAllAudioPlaylists()
            refreshLibraryInternal()
            _feedbackMessage.value = app.getLocalizedString(R.string.vm_m3u8_rebuilt)
        }
    }

    fun updateYtDlp(nightly: Boolean = false) {
        viewModelScope.launch {
            when (val res = app.engineBridge.updateYtDlp(nightly)) {
                is UpdateResult.Updated -> _feedbackMessage.value = app.getLocalizedString(R.string.vm_engine_updated, res.version)
                is UpdateResult.Failed -> _feedbackMessage.value = app.getLocalizedString(R.string.vm_engine_update_failed, res.reason)
            }
        }
    }

    fun repairSplitVideos() {
        viewModelScope.launch {
            val summary: RepairSummary = app.engineBridge.repairSplitVideos()
            refreshLibrary()
            _feedbackMessage.value = app.getLocalizedString(
                R.string.vm_repair_split_summary,
                summary.mergedCount,
                summary.errorCount
            )
        }
    }

    // --- Importador Inteligente de Playlists de Spotify (v0.4.0) ---

    fun openSpotifyImporter(initialUrl: String = "") {
        val cleanUrl = initialUrl.trim()
        _spotifyImportState.value = SpotifyImportUiState(
            isOpen = true,
            sourceUrl = cleanUrl
        )
        scanRecentExportedCsv()
        if (cleanUrl.isNotBlank()) {
            analyzeSpotifyPlaylistUrl(cleanUrl)
        }
    }

    fun dismissSpotifyImporter() {
        spotifyAnalyzeJob?.cancel()
        previewPrefetchJob?.cancel()
        previewStreamUrlCache.clear()
        activeDetectedCsvFilePath = null
        stopImportPreview()
        _spotifyImportState.value = SpotifyImportUiState(isOpen = false)
    }

    /**
     * Detecta automáticamente en `Download/` el archivo `.csv` más reciente exportado desde
     * Exportify (últimos 20 min) para ofrecer importarlo en 1 toque al volver del navegador.
     */
    fun scanRecentExportedCsv() {
        if (!_spotifyImportState.value.isOpen) return
        viewModelScope.launch(Dispatchers.IO) {
            val downloadDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            if (!downloadDir.isDirectory) return@launch
            val cutoffMillis = System.currentTimeMillis() - 20L * 60L * 1000L
            val candidates = downloadDir.listFiles()
                ?.filter { file ->
                    file.isFile &&
                        file.extension.equals("csv", ignoreCase = true) &&
                        file.length() in 32L..(5L * 1024L * 1024L) &&
                        file.lastModified() >= cutoffMillis &&
                        file.absolutePath !in dismissedCsvPaths
                }
                ?.sortedByDescending { it.lastModified() }
                .orEmpty()

            for (csvFile in candidates) {
                val text = runCatching { csvFile.readText(Charsets.UTF_8) }.getOrNull() ?: continue
                if (!PlaylistCsvParser.looksLikePlaylistCsv(text)) continue
                val parsed = PlaylistCsvParser.parse(text, fallbackPlaylistName = csvFile.nameWithoutExtension)
                    .getOrNull() ?: continue
                _spotifyImportState.update { cur ->
                    if (!cur.isOpen) cur
                    else cur.copy(
                        detectedCsvPath = csvFile.absolutePath,
                        detectedCsvName = csvFile.name,
                        detectedCsvTrackCount = parsed.tracks.size
                    )
                }
                return@launch
            }
        }
    }

    fun dismissDetectedCsv() {
        _spotifyImportState.value.detectedCsvPath?.let { dismissedCsvPaths.add(it) }
        _spotifyImportState.update { cur ->
            cur.copy(
                detectedCsvPath = null,
                detectedCsvName = null,
                detectedCsvTrackCount = 0
            )
        }
    }

    fun importPlaylistFromDetectedCsv() {
        val path = _spotifyImportState.value.detectedCsvPath ?: return
        val file = File(path)
        if (!file.isFile) {
            dismissDetectedCsv()
            return
        }
        dismissedCsvPaths.add(path)
        activeDetectedCsvFilePath = path
        spotifyAnalyzeJob?.cancel()
        previewPrefetchJob?.cancel()
        stopImportPreview()
        _spotifyImportState.value = SpotifyImportUiState(
            isOpen = true,
            sourceUrl = "",
            isFetchingPlaylist = true
        )
        spotifyAnalyzeJob = viewModelScope.launch(Dispatchers.IO) {
            val text = runCatching { file.readText(Charsets.UTF_8) }.getOrElse {
                _spotifyImportState.update {
                    it.copy(isFetchingPlaylist = false, errorMessage = "No se pudo leer ${file.name}")
                }
                return@launch
            }
            val parsed = PlaylistCsvParser.parse(text, fallbackPlaylistName = file.nameWithoutExtension)
            val meta = parsed.getOrElse { err ->
                _spotifyImportState.update {
                    it.copy(isFetchingPlaylist = false, errorMessage = err.message ?: "Archivo CSV no válido")
                }
                return@launch
            }
            runPlaylistMatchingPipeline(meta)
        }
    }

    fun importPlaylistFromCsvUri(uri: Uri) {
        spotifyAnalyzeJob?.cancel()
        stopImportPreview()
        _spotifyImportState.value = SpotifyImportUiState(
            isOpen = true,
            sourceUrl = "",
            isFetchingPlaylist = true
        )
        spotifyAnalyzeJob = viewModelScope.launch(Dispatchers.IO) {
            val fileName = resolveDisplayNameForUri(uri) ?: "Playlist importada"
            val text = runCatching {
                app.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            }.getOrNull()
            if (text.isNullOrBlank()) {
                _spotifyImportState.update {
                    it.copy(isFetchingPlaylist = false, errorMessage = "No se pudo abrir el archivo seleccionado.")
                }
                return@launch
            }
            val parsed = PlaylistCsvParser.parse(text, fallbackPlaylistName = fileName)
            val meta = parsed.getOrElse { err ->
                _spotifyImportState.update {
                    it.copy(isFetchingPlaylist = false, errorMessage = err.message ?: "Formato de playlist no reconocido.")
                }
                return@launch
            }
            runPlaylistMatchingPipeline(meta)
        }
    }

    private fun resolveDisplayNameForUri(uri: Uri): String? {
        runCatching {
            app.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) return cursor.getString(idx)
                    }
                }
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }

    fun analyzeSpotifyPlaylistUrl(rawUrl: String) {
        val cleanUrl = rawUrl.trim()
        if (cleanUrl.isBlank()) return
        spotifyAnalyzeJob?.cancel()
        stopImportPreview()
        val prevCsvPath = _spotifyImportState.value.detectedCsvPath
        val prevCsvName = _spotifyImportState.value.detectedCsvName
        val prevCsvCount = _spotifyImportState.value.detectedCsvTrackCount
        _spotifyImportState.value = SpotifyImportUiState(
            isOpen = true,
            sourceUrl = cleanUrl,
            isFetchingPlaylist = true,
            detectedCsvPath = prevCsvPath,
            detectedCsvName = prevCsvName,
            detectedCsvTrackCount = prevCsvCount
        )

        spotifyAnalyzeJob = viewModelScope.launch(Dispatchers.IO) {
            val fetched = app.spotifyImportRepo.fetchPublicPlaylistOrTrack(cleanUrl)
            val meta = fetched.getOrElse { err ->
                _spotifyImportState.update {
                    it.copy(
                        isFetchingPlaylist = false,
                        isMatchingTracks = false,
                        errorMessage = err.message ?: "No se pudo analizar la playlist de Spotify"
                    )
                }
                return@launch
            }
            runPlaylistMatchingPipeline(meta)
        }
    }

    private suspend fun runPlaylistMatchingPipeline(meta: ImportedPlaylistMetadata) {
        // Etapa 2: Búsqueda prioritaria 100 % offline en la Bóveda (0 datos, 0 duplicados)
        if (_libraryState.value.items.isEmpty()) {
            refreshLibraryInternal(skipIndexing = true)
        }
        val vaultIndex = _libraryState.value.items
            .filter { it.mode == MediaMode.AUDIO }
            .map { item ->
                val cleaned = MetadataCleaner.clean(
                    rawFileName = item.name,
                    embeddedTitle = item.cleanTitle,
                    embeddedArtist = item.artist,
                    existingVariantTag = item.variantTag
                )
                VaultMatchIndexItem(
                    filePath = item.path,
                    displayTitle = item.displayTitle,
                    cleanTitle = cleaned.cleanTitle,
                    artist = cleaned.artist ?: item.artist,
                    variantTag = cleaned.variantTag ?: item.variantTag,
                    durationMs = item.durationMs
                )
            }

        val initialItems = meta.tracks.map { track ->
            val localHit = PlaylistImportMatcher.matchInOfflineVault(track, vaultIndex)
            if (localHit != null) {
                SpotifyImportItemUi(
                    source = track,
                    bucket = ImportItemBucket.IN_VAULT,
                    vaultMatchPath = localHit.filePath,
                    matchReason = "Ya en tu Bóveda (0 datos)",
                    isSelectedForDownload = false
                )
            } else {
                SpotifyImportItemUi(
                    source = track,
                    bucket = ImportItemBucket.NOT_FOUND,
                    matchReason = "Buscando coincidencia...",
                    isSelectedForDownload = false
                )
            }
        }

        val missingTracks = initialItems.filter { it.bucket != ImportItemBucket.IN_VAULT }
        val truncated = meta.providerName == "Spotify" &&
            meta.kind == SpotifyEntityKind.PLAYLIST &&
            meta.tracks.size >= 100

        _spotifyImportState.update {
            it.copy(
                isFetchingPlaylist = false,
                isMatchingTracks = missingTracks.isNotEmpty(),
                matchedProgress = 0,
                totalToMatch = missingTracks.size,
                playlistTitle = meta.title,
                playlistCoverUrl = meta.coverUrl,
                infoNote = meta.note,
                isTruncatedAt100 = truncated,
                items = initialItems,
                errorMessage = null
            )
        }

        if (missingTracks.isEmpty()) return

        // Etapa 3: Emparejamiento paralelo controlado (3 workers) respetando artista y variante
        val semaphore = Semaphore(3)
        val progressCounter = java.util.concurrent.atomic.AtomicInteger(0)
        kotlinx.coroutines.coroutineScope {
            missingTracks.map { item ->
                async {
                    semaphore.withPermit {
                        val query = PlaylistImportMatcher.buildSearchQuery(item.source)
                        val candidates = app.searchRepo.search(query, maxResults = 6).getOrDefault(emptyList())
                        val resolution = PlaylistImportMatcher.rankCandidates(item.source, candidates)
                        val updatedItem = when (resolution.confidence) {
                            ImportMatchConfidence.EXACT -> item.copy(
                                bucket = ImportItemBucket.EXACT_READY,
                                selectedCandidate = resolution.bestCandidate?.candidate,
                                alternatives = resolution.alternatives,
                                matchReason = resolution.bestCandidate?.reason ?: "Coincidencia exacta",
                                isSelectedForDownload = true
                            )
                            ImportMatchConfidence.NEEDS_REVIEW -> item.copy(
                                bucket = ImportItemBucket.NEEDS_REVIEW,
                                selectedCandidate = resolution.bestCandidate?.candidate,
                                alternatives = resolution.alternatives,
                                matchReason = resolution.bestCandidate?.reason ?: "Revisar candidato sugerido",
                                isSelectedForDownload = false
                            )
                            ImportMatchConfidence.NOT_FOUND -> item.copy(
                                bucket = ImportItemBucket.NOT_FOUND,
                                selectedCandidate = resolution.bestCandidate?.candidate,
                                alternatives = resolution.alternatives,
                                matchReason = if (candidates.isEmpty()) "Sin resultados automáticos; usa Otras versiones" else "Baja coincidencia; preescucha antes de agregar",
                                isSelectedForDownload = false
                            )
                        }
                        val done = progressCounter.incrementAndGet()
                        _spotifyImportState.update { cur ->
                            cur.copy(
                                matchedProgress = done,
                                items = cur.items.map { existing ->
                                    if (existing.source.index == updatedItem.source.index) updatedItem else existing
                                }
                            )
                        }
                    }
                }
            }.awaitAll()
        }

        _spotifyImportState.update { it.copy(isMatchingTracks = false) }
        prefetchReviewPreviewStreams()
    }

    /**
     * Precarga en segundo plano (concurrencia controlada Semaphore(2)) las URLs de audio directo
     * de los primeros candidatos en "Revisar" para que la preescucha responda al instante sin
     * saturar la red ni disparar límites HTTP 429.
     */
    private fun prefetchReviewPreviewStreams() {
        previewPrefetchJob?.cancel()
        val reviewUrls = _spotifyImportState.value.items
            .asSequence()
            .filter { it.bucket == ImportItemBucket.NEEDS_REVIEW || it.bucket == ImportItemBucket.NOT_FOUND }
            .mapNotNull { it.selectedCandidate?.url }
            .distinct()
            .filter { !previewStreamUrlCache.containsKey(it) }
            .take(6)
            .toList()
        if (reviewUrls.isEmpty()) return

        previewPrefetchJob = viewModelScope.launch(Dispatchers.IO) {
            val sem = Semaphore(2)
            reviewUrls.map { ytUrl ->
                async {
                    sem.withPermit {
                        if (!_spotifyImportState.value.isOpen) return@withPermit
                        if (previewStreamUrlCache.containsKey(ytUrl)) return@withPermit
                        val ytId = UrlExtractor.extractYouTubeVideoId(ytUrl).orEmpty()
                        val resolved = if (ytId.length == 11) {
                            previewStreamResolver.resolve(ytId, ytUrl, audioOnly = true)
                        } else null
                        val streamUrl = resolved?.bestAudio?.url
                            ?: resolved?.hlsManifestUrl
                            ?: resolved?.muxedFallbackUrl
                        if (!streamUrl.isNullOrBlank()) {
                            val headers = if (resolved != null) {
                                resolved.httpHeaders + ("User-Agent" to resolved.userAgent)
                            } else emptyMap()
                            previewStreamUrlCache[ytUrl] = CachedPreviewStream(streamUrl, headers)
                        }
                    }
                }
            }.awaitAll()
        }
    }

    fun toggleSpotifyImportItem(trackIndex: Int) {
        _spotifyImportState.update { cur ->
            val next = cur.items.map { item ->
                if (item.source.index == trackIndex && item.bucket != ImportItemBucket.IN_VAULT && item.selectedCandidate != null) {
                    item.copy(isSelectedForDownload = !item.isSelectedForDownload)
                } else {
                    item
                }
            }
            cur.copy(items = next)
        }
    }

    fun selectAllSuggestedSpotifyReviewItems() {
        _spotifyImportState.update { cur ->
            val next = cur.items.map { item ->
                if ((item.bucket == ImportItemBucket.NEEDS_REVIEW || item.bucket == ImportItemBucket.NOT_FOUND) &&
                    item.selectedCandidate != null
                ) {
                    item.copy(isSelectedForDownload = true)
                } else {
                    item
                }
            }
            cur.copy(items = next)
        }
    }

    fun selectSpotifyCandidateForItem(trackIndex: Int, candidate: SearchResult) {
        _spotifyImportState.update { cur ->
            val next = cur.items.map { item ->
                if (item.source.index == trackIndex) {
                    item.copy(
                        selectedCandidate = candidate,
                        isSelectedForDownload = true,
                        matchReason = "Seleccionada manualmente: ${candidate.channelName}"
                    )
                } else {
                    item
                }
            }
            cur.copy(items = next)
        }
    }

    fun iterateSpotifyVersionsForItem(trackIndex: Int, mode: VersionIteratorMode) {
        val targetItem = _spotifyImportState.value.items.firstOrNull { it.source.index == trackIndex } ?: return
        _spotifyImportState.update { cur ->
            cur.copy(
                items = cur.items.map {
                    if (it.source.index == trackIndex) it.copy(isIteratingVersions = true) else it
                }
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            val query = PlaylistImportMatcher.buildSearchQuery(targetItem.source, mode)
            val results = app.searchRepo.search(query, maxResults = 8).getOrDefault(emptyList())
            val ranked = results.map { PlaylistImportMatcher.scoreCandidate(targetItem.source, it) }
                .sortedByDescending { it.score }
                .take(6)
            _spotifyImportState.update { cur ->
                cur.copy(
                    items = cur.items.map { item ->
                        if (item.source.index == trackIndex) {
                            item.copy(
                                alternatives = ranked.ifEmpty { item.alternatives },
                                isIteratingVersions = false,
                                matchReason = if (ranked.isNotEmpty()) {
                                    "Mostrando ${ranked.size} resultado(s) de ${mode.label}"
                                } else {
                                    "Sin resultados para ${mode.label}"
                                }
                            )
                        } else {
                            item
                        }
                    }
                )
            }
        }
    }

    fun togglePreviewSpotifyAudio(trackIndex: Int, previewUrl: String) {
        val key = "sp_$trackIndex"
        val cur = _spotifyImportState.value
        if (cur.activePreviewKey == key || cur.loadingPreviewKey == key) {
            stopImportPreview()
            return
        }
        playSnippetUrl(previewKey = key, streamUrl = previewUrl, headers = emptyMap(), cacheKey = null)
    }

    fun togglePreviewYouTubeAudio(candidateKey: String, youtubeUrl: String) {
        val cur = _spotifyImportState.value
        if (cur.activePreviewKey == candidateKey || cur.loadingPreviewKey == candidateKey) {
            stopImportPreview()
            return
        }
        stopImportPreview()
        val reqSeq = previewRequestSeq.incrementAndGet()
        val cached = previewStreamUrlCache[youtubeUrl]?.takeIf {
            System.currentTimeMillis() - it.resolvedAtMs < 15L * 60_000L
        }
        if (cached != null) {
            playSnippetUrl(previewKey = candidateKey, streamUrl = cached.url, headers = cached.headers, cacheKey = youtubeUrl)
            return
        }
        _spotifyImportState.update { it.copy(loadingPreviewKey = candidateKey) }
        previewResolveJob = viewModelScope.launch(Dispatchers.IO) {
            val ytId = UrlExtractor.extractYouTubeVideoId(youtubeUrl).orEmpty()
            val resolved = if (ytId.length == 11) {
                previewStreamResolver.resolve(ytId, youtubeUrl, audioOnly = true)
            } else null
            val streamUrl = resolved?.bestAudio?.url
                ?: resolved?.hlsManifestUrl
                ?: resolved?.muxedFallbackUrl
            val headers = if (resolved != null) {
                resolved.httpHeaders + ("User-Agent" to resolved.userAgent)
            } else {
                emptyMap()
            }
            if (!kotlinx.coroutines.currentCoroutineContext().isActive ||
                reqSeq != previewRequestSeq.get() ||
                !_spotifyImportState.value.isOpen
            ) {
                return@launch
            }
            if (streamUrl.isNullOrBlank()) {
                _spotifyImportState.update { it.copy(loadingPreviewKey = null) }
                _feedbackMessage.value = app.getLocalizedString(R.string.vm_preview_candidate_failed)
                return@launch
            }
            previewStreamUrlCache[youtubeUrl] = CachedPreviewStream(streamUrl, headers)
            playSnippetUrl(previewKey = candidateKey, streamUrl = streamUrl, headers = headers, cacheKey = youtubeUrl)
        }
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    private fun playSnippetUrl(
        previewKey: String,
        streamUrl: String,
        headers: Map<String, String>,
        cacheKey: String?
    ) {
        stopImportPreview()
        val reqSeq = previewRequestSeq.incrementAndGet()
        if (playerState.value.isPlaying) {
            app.playerController.togglePlayPause()
        }
        _spotifyImportState.update { if (it.isOpen) it.copy(loadingPreviewKey = previewKey) else it }
        _trackVersionSwapState.update { if (it.isOpen) it.copy(loadingPreviewKey = previewKey) else it }
        previewPlayJob = viewModelScope.launch(Dispatchers.Main) {
            if (reqSeq != previewRequestSeq.get() ||
                (!_spotifyImportState.value.isOpen && !_trackVersionSwapState.value.isOpen)
            ) {
                return@launch
            }
            try {
                val httpFactory = androidx.media3.datasource.DefaultHttpDataSource.Factory()
                    .setConnectTimeoutMs(10_000)
                    .setReadTimeoutMs(12_000)
                    .setAllowCrossProtocolRedirects(true)
                    .apply {
                        if (headers.isNotEmpty()) {
                            setDefaultRequestProperties(headers)
                        }
                    }
                val audioAttrs = androidx.media3.common.AudioAttributes.Builder()
                    .setUsage(androidx.media3.common.C.USAGE_MEDIA)
                    .setContentType(androidx.media3.common.C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build()
                val mediaSource = androidx.media3.exoplayer.source.DefaultMediaSourceFactory(httpFactory)
                    .createMediaSource(MediaItem.fromUri(streamUrl))
                val player = ExoPlayer.Builder(app)
                    .setAudioAttributes(audioAttrs, true)
                    .build().apply {
                        addListener(object : Player.Listener {
                            override fun onPlaybackStateChanged(playbackState: Int) {
                                when (playbackState) {
                                    Player.STATE_READY -> {
                                        if (reqSeq != previewRequestSeq.get()) return
                                        _spotifyImportState.update {
                                            if (it.isOpen) {
                                                it.copy(activePreviewKey = previewKey, loadingPreviewKey = null)
                                            } else it
                                        }
                                        _trackVersionSwapState.update {
                                            if (it.isOpen) {
                                                it.copy(activePreviewKey = previewKey, loadingPreviewKey = null)
                                            } else it
                                        }
                                    }
                                    Player.STATE_ENDED -> stopImportPreview()
                                }
                            }

                            override fun onPlayerError(error: PlaybackException) {
                                if (cacheKey != null) {
                                    previewStreamUrlCache.remove(cacheKey)
                                }
                                stopImportPreview()
                                _feedbackMessage.value = app.getLocalizedString(R.string.vm_preview_audio_failed)
                            }
                        })
                        setMediaSource(mediaSource)
                        prepare()
                        playWhenReady = true
                    }
                previewExoPlayer = player
                previewAutoStopJob?.cancel()
                previewAutoStopJob = viewModelScope.launch {
                    delay(28_000L)
                    if (reqSeq == previewRequestSeq.get()) {
                        stopImportPreview()
                    }
                }
            } catch (_: Throwable) {
                stopImportPreview()
            }
        }
    }

    fun stopImportPreview() {
        previewRequestSeq.incrementAndGet()
        previewResolveJob?.cancel()
        previewResolveJob = null
        previewPlayJob?.cancel()
        previewPlayJob = null
        previewAutoStopJob?.cancel()
        previewAutoStopJob = null
        val existing = previewExoPlayer
        previewExoPlayer = null
        if (existing != null) {
            val releaseAction = Runnable {
                runCatching {
                    existing.stop()
                    existing.release()
                }
            }
            if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
                releaseAction.run()
            } else {
                android.os.Handler(android.os.Looper.getMainLooper()).post(releaseAction)
            }
        }
        _spotifyImportState.update { cur ->
            if (cur.activePreviewKey != null || cur.loadingPreviewKey != null) {
                cur.copy(activePreviewKey = null, loadingPreviewKey = null)
            } else {
                cur
            }
        }
        _trackVersionSwapState.update { cur ->
            if (cur.activePreviewKey != null || cur.loadingPreviewKey != null) {
                cur.copy(activePreviewKey = null, loadingPreviewKey = null)
            } else {
                cur
            }
        }
    }

    // --- Reemplazo seguro de versión de audio por pista (v0.5.4) ---

    fun openTrackVersionSwapForLocalPath(localPath: String) {
        val item = libraryState.value.items.firstOrNull { it.path == localPath }
            ?: run {
                val f = File(localPath)
                if (!f.isFile) return
                VaultMediaItem(
                    mode = MediaMode.AUDIO,
                    folderName = f.parentFile?.name ?: app.vaultPolicy.singlesFolderName,
                    name = f.name,
                    path = f.absolutePath,
                    sizeBytes = f.length(),
                    lastModified = f.lastModified()
                )
            }
        if (item.mode != MediaMode.AUDIO) return
        openTrackVersionSwap(item)
    }

    fun openTrackVersionSwap(item: VaultMediaItem) {
        if (item.mode != MediaMode.AUDIO) return
        stopImportPreview()
        trackVersionSearchJob?.cancel()
        val source = TrackVersionSwapPolicy.buildSourceTrack(
            displayTitle = item.displayTitle,
            rawFileName = item.name,
            artist = item.artist,
            durationMs = item.durationMs,
            variantTag = item.variantTag
        )
        val initialQuery = TrackVersionSwapPolicy.defaultEditableQuery(source)
        _trackVersionSwapState.value = TrackVersionSwapUiState(
            isOpen = true,
            targetItem = item,
            customQuery = initialQuery,
            selectedMode = VersionIteratorMode.OFFICIAL,
            keepOriginalMetadata = true,
            isSearching = true
        )
        searchTrackVersionCandidates(
            query = initialQuery,
            mode = VersionIteratorMode.OFFICIAL,
            applyModeSuffix = true
        )
    }

    fun dismissTrackVersionSwap() {
        trackVersionSearchJob?.cancel()
        trackVersionSearchJob = null
        stopImportPreview()
        previewStreamUrlCache.clear()
        _trackVersionSwapState.value = TrackVersionSwapUiState(isOpen = false)
    }

    fun setTrackVersionKeepMetadata(keep: Boolean) {
        _trackVersionSwapState.update { it.copy(keepOriginalMetadata = keep) }
    }

    fun selectTrackVersionCandidate(candidate: SearchResult) {
        _trackVersionSwapState.update { it.copy(selectedCandidate = candidate) }
    }

    fun searchTrackVersionCandidates(
        query: String,
        mode: VersionIteratorMode,
        applyModeSuffix: Boolean
    ) {
        val target = _trackVersionSwapState.value.targetItem ?: return
        trackVersionSearchJob?.cancel()
        stopImportPreview()
        _trackVersionSwapState.update {
            it.copy(
                customQuery = query,
                selectedMode = mode,
                isSearching = true,
                errorMessage = null
            )
        }
        trackVersionSearchJob = viewModelScope.launch(Dispatchers.IO) {
            val source = TrackVersionSwapPolicy.buildSourceTrack(
                displayTitle = target.displayTitle,
                rawFileName = target.name,
                artist = target.artist,
                durationMs = target.durationMs,
                variantTag = target.variantTag
            )
            val effectiveQuery = TrackVersionSwapPolicy.buildSearchQuery(
                source = source,
                customQuery = query,
                mode = mode,
                applyModeSuffix = applyModeSuffix
            )
            val directVideoId = UrlExtractor.extractYouTubeVideoId(effectiveQuery)
            val searchResult = if (directVideoId != null) {
                app.searchRepo.search(directVideoId, maxResults = 5)
            } else {
                app.searchRepo.search(effectiveQuery, maxResults = 10)
            }
            val rawResults = searchResult.getOrDefault(emptyList())
            val combinedResults = if (directVideoId != null && rawResults.none { it.videoId == directVideoId }) {
                listOf(
                    SearchResult(
                        videoId = directVideoId,
                        title = "Enlace directo de YouTube ($directVideoId)",
                        channelName = "YouTube",
                        durationLabel = "",
                        thumbnailUrl = UrlExtractor.youTubeThumbnailUrl(effectiveQuery).orEmpty()
                    )
                ) + rawResults
            } else {
                rawResults
            }
            val ranked = combinedResults
                .distinctBy { it.videoId }
                .map { PlaylistImportMatcher.scoreCandidate(source, it) }
                .sortedByDescending { it.score }
                .take(8)
            val autoSelected = ranked
                .firstOrNull { !TrackVersionSwapPolicy.isCurrentVersion(target.videoId, it.candidate.videoId) }
                ?.candidate
                ?: ranked.firstOrNull()?.candidate

            _trackVersionSwapState.update { cur ->
                if (!cur.isOpen || cur.targetItem?.path != target.path) {
                    cur
                } else {
                    cur.copy(
                        isSearching = false,
                        candidates = ranked,
                        selectedCandidate = autoSelected,
                        errorMessage = if (ranked.isEmpty()) {
                            searchResult.exceptionOrNull()?.message
                                ?: "No se encontraron versiones para esta búsqueda. Prueba editar el texto o pegar un enlace de YouTube."
                        } else {
                            null
                        }
                    )
                }
            }
        }
    }

    fun togglePreviewSwapCandidate(candidateKey: String, youtubeUrl: String) {
        val cur = _trackVersionSwapState.value
        if (cur.activePreviewKey == candidateKey || cur.loadingPreviewKey == candidateKey) {
            stopImportPreview()
            return
        }
        stopImportPreview()
        val reqSeq = previewRequestSeq.incrementAndGet()
        val cached = previewStreamUrlCache[youtubeUrl]?.takeIf {
            System.currentTimeMillis() - it.resolvedAtMs < 15L * 60_000L
        }
        if (cached != null) {
            playSnippetUrl(previewKey = candidateKey, streamUrl = cached.url, headers = cached.headers, cacheKey = youtubeUrl)
            return
        }
        _trackVersionSwapState.update { it.copy(loadingPreviewKey = candidateKey) }
        previewResolveJob = viewModelScope.launch(Dispatchers.IO) {
            val ytId = UrlExtractor.extractYouTubeVideoId(youtubeUrl).orEmpty()
            val resolved = if (ytId.length == 11) {
                previewStreamResolver.resolve(ytId, youtubeUrl, audioOnly = true)
            } else null
            val streamUrl = resolved?.bestAudio?.url
                ?: resolved?.hlsManifestUrl
                ?: resolved?.muxedFallbackUrl
            val headers = if (resolved != null) {
                resolved.httpHeaders + ("User-Agent" to resolved.userAgent)
            } else {
                emptyMap()
            }
            if (!kotlinx.coroutines.currentCoroutineContext().isActive ||
                reqSeq != previewRequestSeq.get() ||
                !_trackVersionSwapState.value.isOpen
            ) {
                return@launch
            }
            if (streamUrl.isNullOrBlank()) {
                _trackVersionSwapState.update { it.copy(loadingPreviewKey = null) }
                _feedbackMessage.value = app.getLocalizedString(R.string.vm_preview_version_failed)
                return@launch
            }
            previewStreamUrlCache[youtubeUrl] = CachedPreviewStream(streamUrl, headers)
            playSnippetUrl(previewKey = candidateKey, streamUrl = streamUrl, headers = headers, cacheKey = youtubeUrl)
        }
    }

    fun confirmTrackVersionSwap() {
        if (!ensureStoragePermissionForDownload()) return
        val state = _trackVersionSwapState.value
        val oldItem = state.targetItem ?: return
        val candidate = state.selectedCandidate ?: return

        trackVersionSearchJob?.cancel()
        trackVersionSearchJob = null
        stopImportPreview()
        _trackVersionSwapState.value = TrackVersionSwapUiState(isOpen = false)

        val swapConfig = config.value.copy(
            mode = MediaMode.AUDIO,
            customFolder = oldItem.folderName.takeUnless { oldItem.isMappedExternal },
            clipRange = null
        )
        // Usar app.enqueueDownloads para garantizar inicialización del motor y DownloadForegroundService
        val swapTitle = app.getLocalizedString(R.string.vm_swap_downloading, oldItem.displayTitle)
        val createdCount = app.enqueueDownloads(
            urls = listOf(candidate.url),
            config = swapConfig,
            bypassArchive = true,
            prefilledMeta = mapOf(
                candidate.url to (swapTitle to candidate.thumbnailUrl.takeIf { it.isNotBlank() })
            ),
            replaceTargetPath = oldItem.path
        )
        if (createdCount == 0) {
            _feedbackMessage.value = app.getLocalizedString(R.string.vm_swap_already_running)
            return
        }
        val task = app.queueEngine.tasks.value.lastOrNull {
            it.url == candidate.url && it.replaceTargetPath == oldItem.path
        } ?: return
        pendingTrackVersionSwaps[task.id] = PendingTrackVersionSwap(
            taskId = task.id,
            oldItem = oldItem,
            candidate = candidate,
            mode = state.selectedMode,
            keepOriginalMetadata = state.keepOriginalMetadata
        )
        _feedbackMessage.value = swapTitle
    }

    private suspend fun applyPendingTrackVersionSwapsSuspend() = versionSwapMutex.withLock {
        if (pendingTrackVersionSwaps.isEmpty()) return
        val tasksById = app.queueEngine.tasks.value.associateBy { it.id }
        var replacedAny = false
        var lastReplacedTitle: String? = null

        for ((taskId, swap) in pendingTrackVersionSwaps.entries.toList()) {
            if (tasksById[taskId]?.status != DownloadStatus.COMPLETED) continue
            pendingTrackVersionSwaps.remove(taskId)
            val stagedFile = app.engineBridge.consumeStagedSwapFile(taskId)
            val stagingDir = stagedFile?.parentFile?.takeIf { it.name.startsWith("swap_") }
            if (stagedFile == null || !stagedFile.isFile || stagedFile.length() <= 0L) {
                stagingDir?.let { runCatching { it.deleteRecursively() } }
                _feedbackMessage.value = app.getLocalizedString(R.string.vm_swap_missing_file)
                continue
            }

            val oldFile = File(swap.oldItem.path)
            val destDir = oldFile.parentFile?.takeIf { it.isDirectory }
                ?: app.libraryRepo.createFolder(MediaMode.AUDIO, swap.oldItem.folderName)
            if (destDir == null || !destDir.isDirectory) {
                stagingDir?.let { runCatching { it.deleteRecursively() } }
                _feedbackMessage.value = app.getLocalizedString(R.string.vm_swap_dest_unavailable)
                continue
            }

            val parsedCandidate = MetadataCleaner.clean(
                rawFileName = swap.candidate.title,
                embeddedArtist = swap.candidate.channelName
            )
            val existingSiblings = destDir.list()?.toSet().orEmpty()
            val targetName = TrackVersionSwapPolicy.planReplacementFileName(
                oldFileName = oldFile.name,
                stagedFileName = stagedFile.name,
                keepOriginalMetadata = swap.keepOriginalMetadata,
                preferredTitle = if (swap.keepOriginalMetadata) swap.oldItem.displayTitle else parsedCandidate.cleanTitle,
                existingSiblingNames = existingSiblings
            )
            val finalFile = File(destDir, targetName)
            val tempExt = stagedFile.extension.ifBlank { "m4a" }
            val tempSibling = File(destDir, ".ytdw_swap_${taskId.take(8)}.$tempExt")

            val stagedCopied = runCatching {
                stagedFile.copyTo(tempSibling, overwrite = true)
                tempSibling.isFile && tempSibling.length() == stagedFile.length() && tempSibling.length() > 0L
            }.getOrDefault(false)

            if (!stagedCopied) {
                runCatching { tempSibling.delete() }
                stagingDir?.let { runCatching { it.deleteRecursively() } }
                _feedbackMessage.value = app.getLocalizedString(R.string.vm_swap_copy_failed)
                continue
            }

            // Reemplazo atómico con backup: nunca borrar oldFile antes de confirmar que finalFile quedó intacto
            val oldPath = swap.oldItem.path
            val oldLrcFile = File(destDir, "${oldFile.nameWithoutExtension}.lrc")
            val backupFile = File(destDir, ".ytdw_orig_${swap.taskId.take(8)}.bak")
            val hadOldBackup = if (oldFile.isFile) {
                runCatching { oldFile.renameTo(backupFile) }.getOrDefault(false)
            } else {
                false
            }
            val placed = tempSibling.renameTo(finalFile) || runCatching {
                tempSibling.copyTo(finalFile, overwrite = true)
                val ok = finalFile.isFile && finalFile.length() == tempSibling.length() && finalFile.length() > 0L
                if (ok) tempSibling.delete()
                ok
            }.getOrDefault(false)

            stagingDir?.let { runCatching { it.deleteRecursively() } }
            if (!placed || !finalFile.isFile || finalFile.length() <= 0L) {
                runCatching { tempSibling.delete() }
                if (hadOldBackup && backupFile.isFile) {
                    runCatching { backupFile.renameTo(oldFile) }
                }
                _feedbackMessage.value = app.getLocalizedString(R.string.vm_swap_finalize_failed)
                continue
            }
            if (hadOldBackup && backupFile.isFile) {
                runCatching { backupFile.delete() }
            }

            if (swap.keepOriginalMetadata &&
                oldLrcFile.isFile &&
                !finalFile.nameWithoutExtension.equals(oldFile.nameWithoutExtension, ignoreCase = true)
            ) {
                val targetLrc = File(destDir, "${finalFile.nameWithoutExtension}.lrc")
                if (!targetLrc.exists()) {
                    runCatching { oldLrcFile.renameTo(targetLrc) }
                }
            }

            val probedDurationMs = probeAudioDurationMs(finalFile)
                .takeIf { it > 0L }
                ?: parseDurationLabelMs(swap.candidate.durationLabel)

            val metaDao = app.database.localMediaMetadataDao()
            val playlistDao = app.database.userPlaylistDao()
            val lyricsDao = app.database.lyricsCacheDao()
            val mediaDao = app.database.downloadedMediaDao()
            val existingMeta = metaDao.getByPath(oldPath)
            val newCoverPath = app.coverArtStore.existingCoverFile(swap.candidate.videoId)?.absolutePath
            val finalCleanTitle = if (swap.keepOriginalMetadata) {
                existingMeta?.cleanTitle?.takeIf { it.isNotBlank() } ?: swap.oldItem.displayTitle
            } else {
                parsedCandidate.cleanTitle.ifBlank { finalFile.nameWithoutExtension }
            }
            val finalArtist = if (swap.keepOriginalMetadata) {
                existingMeta?.artist?.takeIf { it.isNotBlank() } ?: swap.oldItem.artist
            } else {
                parsedCandidate.artist?.takeIf { it.isNotBlank() } ?: swap.candidate.channelName.takeIf { it.isNotBlank() }
            }
            val finalVariantTag = TrackVersionSwapPolicy.resolveVariantTag(
                mode = swap.mode,
                candidateTitle = swap.candidate.title,
                originalVariantTag = existingMeta?.variantTag ?: swap.oldItem.variantTag,
                keepOriginalMetadata = swap.keepOriginalMetadata
            )
            val finalCoverPath = if (swap.keepOriginalMetadata) {
                existingMeta?.customCoverPath?.takeIf { File(it).isFile }
                    ?: swap.oldItem.coverPath?.takeIf { File(it).isFile }
                    ?: newCoverPath
            } else {
                newCoverPath ?: existingMeta?.customCoverPath?.takeIf { File(it).isFile }
            }
            val finalPath = finalFile.absolutePath
            val now = System.currentTimeMillis()

            playlistsMutationMutex.withLock {
                if (oldPath != finalPath) {
                    playlistDao.updateFilePathInEntries(oldPath, finalPath)
                    playlistDao.deletePathFromAllPlaylists(oldPath)
                    lyricsDao.updateFilePath(oldPath, finalPath)
                    metaDao.deleteByPath(oldPath)
                }
                metaDao.upsert(
                    LocalMediaMetadataEntity(
                        filePath = finalPath,
                        fileSizeBytes = finalFile.length(),
                        lastModifiedMillis = finalFile.lastModified(),
                        durationMs = probedDurationMs,
                        artist = finalArtist,
                        album = if (swap.keepOriginalMetadata) existingMeta?.album else null,
                        cleanTitle = finalCleanTitle,
                        variantTag = finalVariantTag,
                        customCoverPath = finalCoverPath,
                        mimeType = existingMeta?.mimeType,
                        sourceType = if (swap.oldItem.isMappedExternal) {
                            LocalMediaMetadataEntity.SOURCE_MAPPED_EXTERNAL
                        } else {
                            LocalMediaMetadataEntity.SOURCE_VAULT
                        },
                        isHidden = false,
                        indexedAtMillis = now
                    )
                )
                mediaDao.deleteByPath(oldPath)
                mediaDao.deleteConflictingPathOwners(finalPath, swap.candidate.videoId)
                mediaDao.upsert(
                    DownloadedMediaEntity(
                        videoId = swap.candidate.videoId,
                        mode = MediaMode.AUDIO.name,
                        isClip = false,
                        title = finalCleanTitle,
                        folderName = swap.oldItem.folderName,
                        filePath = finalPath,
                        updatedAtMillis = now
                    )
                )
            }

            if (!swap.oldItem.isMappedExternal && config.value.generateM3u8ForAudio) {
                runCatching { app.libraryRepo.rebuildM3u8(destDir) }
            }
            app.libraryRepo.scanFiles(listOf(oldPath, finalPath).distinct())

            val updatedItem = swap.oldItem.copy(
                name = finalFile.name,
                path = finalPath,
                sizeBytes = finalFile.length(),
                lastModified = finalFile.lastModified(),
                videoId = swap.candidate.videoId,
                coverPath = finalCoverPath,
                durationMs = probedDurationMs,
                artist = finalArtist,
                cleanTitle = finalCleanTitle,
                variantTag = finalVariantTag
            )
            app.playerController.replaceLocalTrackPath(oldPath, updatedItem.toPlayableTrack())
            replacedAny = true
            lastReplacedTitle = finalCleanTitle
        }

        if (replacedAny) {
            app.notifyCoverArtUpdated()
            refreshLibraryInternal(skipIndexing = true)
            _feedbackMessage.value = lastReplacedTitle?.let {
                app.getLocalizedString(R.string.vm_swap_replaced_named, it)
            } ?: app.getLocalizedString(R.string.vm_swap_replaced)
        }
    }

    private fun probeAudioDurationMs(file: File): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (_: Throwable) {
            0L
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun parseDurationLabelMs(label: String): Long {
        val parts = label.trim().split(':').mapNotNull { it.toLongOrNull() }
        val seconds = when (parts.size) {
            2 -> parts[0] * 60L + parts[1]
            3 -> parts[0] * 3600L + parts[1] * 60L + parts[2]
            else -> 0L
        }
        return (seconds * 1_000L).coerceAtLeast(0L)
    }

    fun confirmSpotifyPlaylistImport(targetFolder: String, playlistName: String) {
        if (!ensureStoragePermissionForDownload()) return
        val state = _spotifyImportState.value
        if (state.items.isEmpty()) return
        val csvPathToCleanup = activeDetectedCsvFilePath
        activeDetectedCsvFilePath = null
        previewPrefetchJob?.cancel()
        previewStreamUrlCache.clear()
        stopImportPreview()
        _spotifyImportState.value = SpotifyImportUiState(isOpen = false)

        viewModelScope.launch(Dispatchers.IO) {
            // Eliminar automáticamente el .csv temporal de Spotify/Exportify en Download/ para no acumular basura
            if (!csvPathToCleanup.isNullOrBlank()) {
                runCatching {
                    val csvFile = File(csvPathToCleanup)
                    if (csvFile.isFile &&
                        csvFile.extension.equals("csv", ignoreCase = true) &&
                        PlaylistCsvParser.looksLikePlaylistCsv(csvFile.readText(Charsets.UTF_8))
                    ) {
                        csvFile.delete()
                    }
                }
            }
            val safeFolder = VaultPathPolicy.sanitizeFolderName(targetFolder) ?: app.vaultPolicy.singlesFolderName
            val cleanPlName = playlistName.trim().ifBlank { state.playlistTitle.ifBlank { "Playlist Spotify" } }
            val now = System.currentTimeMillis()
            val playlistDao = app.database.userPlaylistDao()

            // Crear o reutilizar la playlist virtual destino (guardando sourceUrl para futuras sincronizaciones)
            val cleanSourceUrl = state.sourceUrl.trim().takeIf { it.startsWith("http") }
            val existingPl = playlistDao.getPlaylistsOnce()
                .firstOrNull { !it.isFavorites && it.name.equals(cleanPlName, ignoreCase = true) }
            val playlistId = existingPl?.id ?: playlistDao.insertPlaylist(
                UserPlaylistEntity(
                    name = cleanPlName,
                    isFavorites = false,
                    sortMode = UserPlaylistEntity.SORT_CUSTOM,
                    sourceUrl = cleanSourceUrl,
                    lastSyncedAtMillis = now,
                    createdAtMillis = now,
                    updatedAtMillis = now
                )
            )
            if (existingPl != null && cleanSourceUrl != null) {
                playlistDao.updateSyncSource(playlistId, cleanSourceUrl, now)
            } else if (existingPl != null) {
                playlistDao.updateSyncSource(playlistId, existingPl.sourceUrl, now)
            }

            // Conservar siempre las pistas ya existentes en la playlist (sincronización no destructiva)
            val existingPaths = if (existingPl != null) {
                playlistDao.getEntriesForPlaylistOnce(playlistId).map { it.filePath }
            } else {
                emptyList()
            }
            val orderedTokens = existingPaths.map { "PATH:$it" }.toMutableList()
            val immediateVaultPaths = existingPaths.toMutableList()
            val downloadsToEnqueue = mutableListOf<Pair<String, ImportedSourceTrack>>()
            val prefilledMeta = LinkedHashMap<String, Pair<String, String?>>()
            val baseAudioConfig = config.value.copy(
                mode = MediaMode.AUDIO,
                customFolder = safeFolder.takeUnless { it.equals(app.vaultPolicy.singlesFolderName, ignoreCase = true) }
            )

            for (item in state.items) {
                if (item.bucket == ImportItemBucket.IN_VAULT && !item.vaultMatchPath.isNullOrBlank()) {
                    orderedTokens += "PATH:${item.vaultMatchPath}"
                    immediateVaultPaths += item.vaultMatchPath
                } else if (item.isSelectedForDownload && item.selectedCandidate != null) {
                    val cand = item.selectedCandidate
                    val vid = cand.videoId.ifBlank { UrlExtractor.extractYouTubeVideoId(cand.url).orEmpty() }
                    if (vid.isNotBlank()) {
                        orderedTokens += "VID:$vid"
                        downloadsToEnqueue += (cand.url to item.source)
                        val displayLabel = buildString {
                            if (item.source.primaryArtist.isNotBlank()) {
                                append(item.source.primaryArtist).append(" - ")
                            }
                            append(item.source.cleanTitle.ifBlank { item.source.rawTitle })
                        }
                        prefilledMeta[cand.url] = displayLabel to (item.source.coverUrl ?: cand.thumbnailUrl)
                        pendingSpotifyMetaByVideoId[vid] = PendingSpotifyTrackMeta(
                            track = item.source,
                            youtubeTitle = cand.title,
                            playlistId = playlistId,
                            targetFolder = safeFolder,
                            coverPath = null
                        )
                    }
                }
            }

            if (immediateVaultPaths.isNotEmpty()) {
                playlistsMutationMutex.withLock {
                    playlistDao.replaceOrder(playlistId, immediateVaultPaths.distinct(), now)
                }
            }

            var enqueuedCount = 0
            if (downloadsToEnqueue.isNotEmpty()) {
                pendingSpotifyPlans += PendingSpotifyPlaylistPlan(playlistId, orderedTokens)
                // Encolado instantáneo con metadatos precargados y deduplicación en vuelo en Cola
                enqueuedCount = app.enqueueDownloads(
                    urls = downloadsToEnqueue.map { it.first },
                    config = baseAudioConfig,
                    prefilledMeta = prefilledMeta
                )

                // Descarga de portadas HD individuales (Spotify oembed / iTunes) con concurrencia acotada (Semaphore(3))
                if (enqueuedCount > 0) {
                    val coverSemaphore = Semaphore(3)
                    viewModelScope.launch(Dispatchers.IO) {
                        var updatedCovers = 0
                        downloadsToEnqueue.map { (url, spTrack) ->
                            async {
                                coverSemaphore.withPermit {
                                    val vid = UrlExtractor.extractYouTubeVideoId(url) ?: return@withPermit
                                    val hdCoverUrl = if (PlaylistCsvParser.isValidSpotifyTrackId(spTrack.sourceId)) {
                                        app.spotifyImportRepo.fetchOfficialTrackCoverUrl(spTrack.sourceId)
                                    } else {
                                        null
                                    } ?: spTrack.coverUrl
                                        ?: fetchItunesHdArtworkUrl(
                                            title = spTrack.cleanTitle.ifBlank { spTrack.rawTitle },
                                            artist = spTrack.primaryArtist
                                        )
                                    if (hdCoverUrl.isNullOrBlank()) return@withPermit

                                    // Actualizar la miniatura individual en la tarjeta de Cola en vivo
                                    app.queueEngine.tasks.value
                                        .lastOrNull { it.url == url }
                                        ?.let { task -> app.queueEngine.updateMetadata(task.id, null, hdCoverUrl) }

                                    val stableCoverKey = "sp_${spTrack.sourceId.takeIf { it.isNotBlank() } ?: vid}"
                                    val coverFile = app.coverArtStore.saveCoverFromUrl(stableCoverKey, hdCoverUrl)
                                        ?: return@withPermit
                                    val pendingRef = pendingSpotifyMetaByVideoId[vid]?.also { current ->
                                        pendingSpotifyMetaByVideoId[vid] = current.copy(coverPath = coverFile.absolutePath)
                                    }
                                    // Si el audio ya terminó de descargarse, aplicar la portada HD solo si el archivo coincide
                                    val downloaded = runCatching {
                                        app.database.downloadedMediaDao().getAll()
                                            .firstOrNull { it.videoId == vid && File(it.filePath).isFile }
                                    }.getOrNull()
                                    if (downloaded != null) {
                                        val fileBase = File(downloaded.filePath).nameWithoutExtension
                                        val expectedText = listOfNotNull(
                                            spTrack.cleanTitle,
                                            spTrack.primaryArtist,
                                            pendingRef?.youtubeTitle
                                        ).joinToString(" ")
                                        if (MetadataIntegrityGuard.areTitlesCompatible(expectedText, fileBase)) {
                                            val metaDao = app.database.localMediaMetadataDao()
                                            val existing = metaDao.getByPath(downloaded.filePath)
                                            if (existing != null) {
                                                metaDao.upsert(existing.copy(customCoverPath = coverFile.absolutePath))
                                                updatedCovers++
                                            }
                                        }
                                    }
                                }
                            }
                        }.awaitAll()
                        if (updatedCovers > 0) {
                            com.mediavault.app.ui.components.ThumbnailMemoryCache.clear()
                            scheduleDebouncedLibraryRefresh(delayMs = 800L, skipIndexing = true)
                        }
                    }
                }
            }

            val skippedInFlight = (downloadsToEnqueue.size - enqueuedCount).coerceAtLeast(0)
            refreshLibraryInternal(skipIndexing = true)
            _selectedTab.value = if (enqueuedCount > 0) VaultTab.QUEUE else VaultTab.VAULT
            _feedbackMessage.value = when {
                enqueuedCount > 0 && skippedInFlight > 0 ->
                    app.getLocalizedString(R.string.vm_import_enqueued_and_skipped, enqueuedCount, skippedInFlight)
                enqueuedCount > 0 && immediateVaultPaths.isNotEmpty() ->
                    app.getLocalizedString(
                        R.string.vm_import_playlist_mixed,
                        cleanPlName,
                        immediateVaultPaths.size,
                        enqueuedCount
                    )
                enqueuedCount > 0 ->
                    app.getLocalizedString(R.string.vm_import_playlist_downloading, enqueuedCount, cleanPlName)
                skippedInFlight > 0 ->
                    app.getLocalizedString(R.string.vm_import_all_in_queue, skippedInFlight)
                else ->
                    app.getLocalizedString(
                        R.string.vm_import_playlist_vault_only,
                        cleanPlName,
                        immediateVaultPaths.size
                    )
            }
        }
    }

    /**
     * Complemento bajo demanda: busca portadas HD (600x600) vía API pública de iTunes para canciones
     * locales de la Bóveda que carecen de carátula propia, respetando siempre las portadas existentes.
     */
    fun scanMissingHdCovers() {
        if (_isScanningMissingCovers.value) return
        viewModelScope.launch(Dispatchers.IO) {
            _isScanningMissingCovers.value = true
            try {
                val missing = _libraryState.value.items.filter { item ->
                    item.mode == MediaMode.AUDIO &&
                        item.coverPath.isNullOrBlank() &&
                        !app.coverArtStore.hasEmbeddedArtwork(item.path) &&
                        !MetadataCleaner.isRawOrUnidentifiedName(item.displayTitle)
                }
                if (missing.isEmpty()) {
                    _feedbackMessage.value = app.getLocalizedString(R.string.vm_covers_all_present)
                    return@launch
                }
                _coverScanProgress.value = 0 to missing.size
                val sem = Semaphore(3)
                val doneCounter = java.util.concurrent.atomic.AtomicInteger(0)
                val foundCounter = java.util.concurrent.atomic.AtomicInteger(0)
                val metaDao = app.database.localMediaMetadataDao()
                val now = System.currentTimeMillis()

                missing.map { item ->
                    async {
                        sem.withPermit {
                            val artUrl = fetchItunesHdArtworkUrl(
                                title = item.displayTitle,
                                artist = item.artist
                            )
                            if (!artUrl.isNullOrBlank()) {
                                val saved = app.coverArtStore.saveCoverFromUrl(
                                    key = "hd_${item.path.hashCode().toUInt().toString(16)}",
                                    imageUrl = artUrl
                                )
                                if (saved != null) {
                                    val existing = metaDao.getByPath(item.path)
                                    metaDao.upsert(
                                        LocalMediaMetadataEntity(
                                            filePath = item.path,
                                            fileSizeBytes = item.sizeBytes,
                                            lastModifiedMillis = item.lastModified,
                                            durationMs = existing?.durationMs ?: item.durationMs,
                                            artist = existing?.artist ?: item.artist,
                                            album = existing?.album ?: item.album,
                                            cleanTitle = existing?.cleanTitle ?: item.cleanTitle,
                                            variantTag = existing?.variantTag ?: item.variantTag,
                                            customCoverPath = saved.absolutePath,
                                            mimeType = existing?.mimeType,
                                            sourceType = existing?.sourceType ?: if (item.isMappedExternal) {
                                                LocalMediaMetadataEntity.SOURCE_MAPPED_EXTERNAL
                                            } else {
                                                LocalMediaMetadataEntity.SOURCE_VAULT
                                            },
                                            isHidden = existing?.isHidden ?: false,
                                            indexedAtMillis = existing?.indexedAtMillis?.takeIf { it > 0L } ?: now
                                        )
                                    )
                                    foundCounter.incrementAndGet()
                                }
                            }
                            _coverScanProgress.value = doneCounter.incrementAndGet() to missing.size
                        }
                    }
                }.awaitAll()

                val found = foundCounter.get()
                if (found > 0) {
                    com.mediavault.app.ui.components.ThumbnailMemoryCache.clear()
                    app.notifyCoverArtUpdated()
                    refreshLibraryInternal(skipIndexing = true)
                }
                _feedbackMessage.value = if (found > 0) {
                    app.getLocalizedString(R.string.vm_covers_recovered, found)
                } else {
                    app.getLocalizedString(R.string.vm_covers_none_found)
                }
            } finally {
                _isScanningMissingCovers.value = false
                _coverScanProgress.value = 0 to 0
            }
        }
    }

    fun scanMissingLyrics() {
        if (_isScanningMissingLyrics.value) return
        viewModelScope.launch(Dispatchers.IO) {
            _isScanningMissingLyrics.value = true
            try {
                val audioItems = _libraryState.value.items.filter { item ->
                    item.mode == MediaMode.AUDIO &&
                        !MetadataCleaner.isRawOrUnidentifiedName(item.displayTitle)
                }
                val missing = audioItems.filter { item ->
                    !app.lyricsRepo.hasLocalOrCachedLyrics(
                        filePath = item.path,
                        title = item.displayTitle,
                        artist = item.artist
                    )
                }
                if (missing.isEmpty()) {
                    _feedbackMessage.value = app.getLocalizedString(R.string.vm_lyrics_all_present)
                    return@launch
                }
                _lyricsScanProgress.value = 0 to missing.size
                val sem = Semaphore(2)
                val doneCounter = java.util.concurrent.atomic.AtomicInteger(0)
                val foundCounter = java.util.concurrent.atomic.AtomicInteger(0)

                missing.map { item ->
                    async {
                        sem.withPermit {
                            val loaded = runCatching {
                                app.lyricsRepo.loadLyrics(
                                    filePath = item.path,
                                    title = item.displayTitle,
                                    artist = item.artist?.takeIf { it.isNotBlank() && it != item.folderName },
                                    durationMs = item.durationMs,
                                    allowOnlineLookup = true,
                                    forceRefresh = false
                                )
                            }.getOrNull()
                            if (loaded != null) {
                                foundCounter.incrementAndGet()
                            }
                            _lyricsScanProgress.value = doneCounter.incrementAndGet() to missing.size
                        }
                    }
                }.awaitAll()

                val found = foundCounter.get()
                _feedbackMessage.value = if (found > 0) {
                    app.getLocalizedString(R.string.vm_lyrics_recovered, found)
                } else {
                    app.getLocalizedString(R.string.vm_lyrics_none_found)
                }
            } finally {
                _isScanningMissingLyrics.value = false
                _lyricsScanProgress.value = 0 to 0
            }
        }
    }

    private fun fetchItunesHdArtworkUrl(title: String, artist: String? = null): String? {
        val cleanTitle = title.trim()
        val cleanArtist = artist?.trim().orEmpty()
        val query = listOf(cleanArtist, cleanTitle).filter { it.isNotBlank() }.joinToString(" ")
        if (query.length < 2) return null
        var conn: java.net.HttpURLConnection? = null
        return try {
            val encoded = java.net.URLEncoder.encode(query, "UTF-8")
            val url = java.net.URL("https://itunes.apple.com/search?media=music&entity=song&limit=5&term=$encoded")
            conn = (url.openConnection() as java.net.HttpURLConnection).apply {
                connectTimeout = 6_000
                readTimeout = 6_000
                setRequestProperty("User-Agent", "YtDw/${BuildConfig.VERSION_NAME}")
            }
            if (conn.responseCode !in 200..299) return null
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val results = org.json.JSONObject(body).optJSONArray("results") ?: return null
            for (i in 0 until results.length()) {
                val obj = results.optJSONObject(i) ?: continue
                val rTrack = obj.optString("trackName", "").trim()
                val rArtist = obj.optString("artistName", "").trim()
                if (!MetadataIntegrityGuard.isItunesResultMatch(
                        queryTitle = cleanTitle,
                        queryArtist = cleanArtist.takeIf { it.isNotBlank() },
                        resultTrackName = rTrack,
                        resultArtistName = rArtist
                    )
                ) {
                    continue
                }
                val art100 = obj.optString("artworkUrl100", "").trim()
                if (art100.startsWith("http")) {
                    return art100.replace("100x100bb", "600x600bb")
                }
            }
            null
        } catch (_: Throwable) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    /**
     * Audita y repara de forma no destructiva filas de Room donde descargas paralelas previas
     * cruzaron el `filePath`, el título o la portada automática entre dos canciones distintas.
     * Respeta siempre portadas elegidas manualmente (`custom_...`) y archivos sin nombre identificable.
     */
    fun repairCrossedMetadata() {
        if (_isRepairingMetadata.value) return
        viewModelScope.launch(Dispatchers.IO) {
            _isRepairingMetadata.value = true
            try {
                val repaired = repairCrossedMetadataInternal()
                app.configRepo.markMetadataCrossRepairV1Done()
                refreshLibraryInternal(skipIndexing = false)
                _feedbackMessage.value = if (repaired > 0) {
                    app.getLocalizedString(R.string.vm_metadata_repaired, repaired)
                } else {
                    app.getLocalizedString(R.string.vm_metadata_no_crossed)
                }
            } finally {
                _isRepairingMetadata.value = false
            }
        }
    }

    private suspend fun repairCrossedMetadataInternal(): Int {
        val downloadDao = app.database.downloadedMediaDao()
        val metaDao = app.database.localMediaMetadataDao()
        val allIndexed = runCatching { downloadDao.getAll() }.getOrDefault(emptyList())
        val crossedPaths = HashSet<String>()
        var repairedCount = 0

        // 1. Limpiar colisiones o entradas cruzadas en `downloaded_media_index`
        val byPath = allIndexed.groupBy { it.filePath }
        for ((path, records) in byPath) {
            val file = File(path)
            if (!file.isFile) continue
            val fileBase = file.nameWithoutExtension
            val hasMultiOwners = records.size > 1
            for (rec in records) {
                val isCompatible = MetadataIntegrityGuard.areTitlesCompatible(rec.title, fileBase)
                val expectedHasTokens = MetadataIntegrityGuard.extractMeaningfulTokens(rec.title).isNotEmpty()
                val fileHasTokens = MetadataIntegrityGuard.extractMeaningfulTokens(fileBase).isNotEmpty()
                if (expectedHasTokens && fileHasTokens && !isCompatible) {
                    runCatching { downloadDao.deleteByKey(rec.videoId, rec.mode, rec.isClip) }
                    crossedPaths.add(path)
                    repairedCount++
                }
            }
            if (hasMultiOwners) {
                val surviving = records.filter { rec ->
                    val expectedHasTokens = MetadataIntegrityGuard.extractMeaningfulTokens(rec.title).isNotEmpty()
                    val fileHasTokens = MetadataIntegrityGuard.extractMeaningfulTokens(fileBase).isNotEmpty()
                    !(expectedHasTokens && fileHasTokens && !MetadataIntegrityGuard.areTitlesCompatible(rec.title, fileBase))
                }
                if (surviving.size > 1) {
                    // Conservar únicamente el dueño más reciente si varios comparten ruta
                    val winner = surviving.maxByOrNull { it.updatedAtMillis }
                    for (rec in surviving) {
                        if (rec != winner) {
                            runCatching { downloadDao.deleteByKey(rec.videoId, rec.mode, rec.isClip) }
                            crossedPaths.add(path)
                            repairedCount++
                        }
                    }
                }
            }
        }

        // 2. Detectar y restaurar filas cruzadas en `local_media_metadata` usando el archivo real en disco
        val allMeta = runCatching { metaDao.getAllOnce() }.getOrDefault(emptyList())
        val now = System.currentTimeMillis()
        var restoredMetaRows = 0
        val autoCoverGroups = allMeta
            .filter { entity ->
                val coverName = entity.customCoverPath?.replace('\\', '/')?.substringAfterLast('/').orEmpty()
                coverName.startsWith("sp_", ignoreCase = true) || coverName.startsWith("hd_", ignoreCase = true)
            }
            .groupBy { it.customCoverPath.orEmpty() }
        val sharedBrokenAutoCovers = autoCoverGroups.filter { (coverPath, rows) ->
            val coverName = coverPath.replace('\\', '/').substringAfterLast('/')
            if (coverName.equals("sp_.jpg", ignoreCase = true)) return@filter true
            if (rows.size < 2) return@filter false
            // Solo considerar portada compartida rota si las rutas que la usan corresponden a canciones distintas
            val firstBase = File(rows.first().filePath).nameWithoutExtension
            rows.drop(1).any { other ->
                !MetadataIntegrityGuard.areTitlesCompatible(firstBase, File(other.filePath).nameWithoutExtension)
            }
        }.keys

        for (entity in allMeta) {
            val file = File(entity.filePath)
            if (!file.isFile) continue
            val fileBase = file.nameWithoutExtension
            val hasBrokenSharedCover = !entity.customCoverPath.isNullOrBlank() &&
                entity.customCoverPath in sharedBrokenAutoCovers
            val quickTokens = MetadataIntegrityGuard.extractMeaningfulTokens(
                listOfNotNull(entity.cleanTitle, entity.artist).joinToString(" ")
            )
            val fileTokens = MetadataIntegrityGuard.extractMeaningfulTokens(fileBase)
            // Filtro rápido O(1): si ya coincide con el nombre en disco, solo limpiar portada compartida rota si aplica
            if (quickTokens.isEmpty() || fileTokens.isEmpty() || quickTokens.intersect(fileTokens).isNotEmpty()) {
                if (hasBrokenSharedCover) {
                    runCatching { metaDao.upsert(entity.copy(customCoverPath = null, indexedAtMillis = now)) }
                    restoredMetaRows++
                    if (entity.filePath !in crossedPaths) {
                        repairedCount++
                    }
                }
                continue
            }
            val extracted = app.metadataIndexer.readRawEmbeddedMetadata(file)
            val clearlyCrossed = MetadataIntegrityGuard.isMetadataClearlyCrossed(
                rawFileBaseName = fileBase,
                embeddedTitle = extracted.embeddedTitle,
                embeddedArtist = extracted.artist,
                storedCleanTitle = entity.cleanTitle,
                storedArtist = entity.artist,
                storedCoverPath = entity.customCoverPath,
                hasCrossedDownloadIndex = entity.filePath in crossedPaths || hasBrokenSharedCover
            )
            if (!clearlyCrossed) {
                if (hasBrokenSharedCover) {
                    runCatching { metaDao.upsert(entity.copy(customCoverPath = null, indexedAtMillis = now)) }
                    restoredMetaRows++
                    if (entity.filePath !in crossedPaths) {
                        repairedCount++
                    }
                }
                continue
            }

            val cleaned = MetadataCleaner.clean(
                rawFileName = file.name,
                embeddedTitle = extracted.embeddedTitle,
                embeddedArtist = extracted.artist,
                existingVariantTag = null
            )
            val repairedEntity = entity.copy(
                fileSizeBytes = file.length(),
                lastModifiedMillis = file.lastModified(),
                durationMs = extracted.durationMs.takeIf { it > 0L } ?: entity.durationMs,
                artist = cleaned.artist,
                album = extracted.album,
                cleanTitle = cleaned.cleanTitle.takeIf { !cleaned.isUnidentified && it.isNotBlank() },
                variantTag = cleaned.variantTag,
                customCoverPath = null,
                mimeType = extracted.mimeType ?: entity.mimeType,
                indexedAtMillis = now
            )
            runCatching { metaDao.upsert(repairedEntity) }
            restoredMetaRows++
            if (entity.filePath !in crossedPaths) {
                repairedCount++
            }
        }

        if (repairedCount > 0 || restoredMetaRows > 0) {
            com.mediavault.app.ui.components.ThumbnailMemoryCache.clear()
            app.notifyCoverArtUpdated()
        }
        return repairedCount
    }

    private suspend fun applyPendingSpotifyMetadataSuspend() {
        if (pendingSpotifyMetaByVideoId.isEmpty() && pendingSpotifyPlans.isEmpty()) return
        val indexed = runCatching { app.database.downloadedMediaDao().getAll() }.getOrDefault(emptyList())
        val pathByVid = indexed
            .filter {
                it.videoId.isNotBlank() &&
                    it.mode == MediaMode.AUDIO.name &&
                    !it.isClip &&
                    File(it.filePath).isFile
            }
            .associate { it.videoId to it.filePath }
        if (pathByVid.isEmpty()) return

        val metaDao = app.database.localMediaMetadataDao()
        val now = System.currentTimeMillis()
        var appliedMeta = false

        for ((vid, pending) in pendingSpotifyMetaByVideoId.entries.toList()) {
            val path = pathByVid[vid] ?: continue
            val file = File(path)
            val fileBase = file.nameWithoutExtension
            val expectedReference = listOfNotNull(
                pending.track.cleanTitle,
                pending.track.rawTitle,
                pending.track.primaryArtist,
                pending.youtubeTitle
            ).joinToString(" ")
            if (!MetadataIntegrityGuard.areTitlesCompatible(expectedReference, fileBase)) {
                app.diagnosticLogger.log(
                    "META_GUARD",
                    "Metadatos de importación omitidos por discrepancia con archivo en disco (vid=$vid)"
                )
                pendingSpotifyMetaByVideoId.remove(vid)
                continue
            }
            val existing = metaDao.getByPath(path)
            metaDao.upsert(
                LocalMediaMetadataEntity(
                    filePath = path,
                    fileSizeBytes = file.length(),
                    lastModifiedMillis = file.lastModified(),
                    durationMs = existing?.durationMs?.takeIf { it > 0L } ?: pending.track.durationMs,
                    artist = pending.track.artists.ifBlank { pending.track.primaryArtist }.takeIf { it.isNotBlank() },
                    album = pending.track.album ?: existing?.album,
                    cleanTitle = pending.track.cleanTitle.ifBlank { pending.track.rawTitle },
                    variantTag = pending.track.variantTag ?: existing?.variantTag,
                    customCoverPath = pending.coverPath ?: existing?.customCoverPath,
                    mimeType = existing?.mimeType,
                    sourceType = LocalMediaMetadataEntity.SOURCE_VAULT,
                    isHidden = false,
                    indexedAtMillis = now
                )
            )
            pendingSpotifyMetaByVideoId.remove(vid)
            appliedMeta = true
        }

        // Reordenar playlists virtuales creadas desde Spotify respetando el orden exacto original
        val playlistDao = app.database.userPlaylistDao()
        for (plan in pendingSpotifyPlans.toList()) {
            val resolvedPaths = plan.orderedTokens.mapNotNull { token ->
                when {
                    token.startsWith("PATH:") -> token.removePrefix("PATH:")
                    token.startsWith("VID:") -> pathByVid[token.removePrefix("VID:")]
                    else -> null
                }
            }.distinct()
            if (resolvedPaths.isNotEmpty()) {
                playlistDao.replaceOrder(plan.playlistId, resolvedPaths, now)
            }
            val allResolved = plan.orderedTokens.none { it.startsWith("VID:") && pathByVid[it.removePrefix("VID:")] == null }
            if (allResolved) {
                pendingSpotifyPlans.remove(plan)
            }
        }

        if (appliedMeta) {
            com.mediavault.app.ui.components.ThumbnailMemoryCache.clear()
        }
    }

    // --- Estadísticas de escucha de por vida, sincronización de playlists y "Abrir con YtDw" (v0.5.0) ---

    fun setStatsWindow(window: StatsTimeWindow) {
        _statsWindow.value = window
        syncLiveListeningStatsNow(refreshUi = true)
    }

    fun refreshListeningStats() {
        viewModelScope.launch(Dispatchers.IO) {
            refreshListeningStatsInternal()
        }
    }

    fun syncLiveListeningStatsNow(refreshUi: Boolean = true) {
        viewModelScope.launch(Dispatchers.IO) {
            listeningStatsMutex.withLock {
                val playingStart = statsPlayingSinceElapsedMs
                val liveTotal = statsAccumulatedMs + if (playingStart != null) {
                    (SystemClock.elapsedRealtime() - playingStart).coerceAtLeast(0L)
                } else {
                    0L
                }
                if (persistCurrentListenLocked(liveTotal)) {
                    statsDirty = true
                }
            }
            if (refreshUi) {
                refreshListeningStatsInternal()
            }
        }
    }

    private suspend fun refreshListeningStatsInternal() {
        statsDirty = false
        val rows = runCatching { app.database.listeningEventDao().getAllOnce() }.getOrDefault(emptyList())
        val records = rows.map {
            ListeningEventRecord(
                trackKey = it.trackKey,
                title = it.title,
                artist = it.artist,
                album = it.album,
                durationMs = it.durationMs,
                listenedMs = it.listenedMs,
                isVideo = it.isVideo,
                playedAtMillis = it.playedAtMillis
            )
        }
        val lib = _libraryState.value
        val knownFolderNames = (lib.audioFolders + lib.videoFolders).map { it.name }.toSet()
        _listeningStats.value = ListeningStatsCalculator.compute(
            events = records,
            window = _statsWindow.value,
            excludedFolderNames = knownFolderNames
        )
    }

    private fun isTrackEligibleForMusicStats(track: PlayableTrack, vaultMatch: VaultMediaItem?): Boolean {
        if (track.isEphemeral || track.isVideo) return false
        if (vaultMatch?.isClip == true) return false
        if (track.folderName.equals("Clips", ignoreCase = true)) return false
        val uriLower = track.sourceUri.lowercase()
        if (uriLower.contains("/clips/") || uriLower.contains("\\clips\\")) return false
        if (ListeningStatsCalculator.isClipLikeTitle(track.title)) return false
        return true
    }

    private suspend fun persistCurrentListenLocked(totalListenedMs: Long): Boolean {
        val track = statsTrackedTrack ?: return false
        val vaultMatch = _libraryState.value.items.firstOrNull { it.path == track.sourceUri }
        if (!isTrackEligibleForMusicStats(track, vaultMatch)) return false
        val safeListened = totalListenedMs.coerceAtLeast(0L)
        val existingId = statsActiveRowId
        if (existingId != null && existingId > 0L) {
            runCatching {
                app.database.listeningEventDao().updateListenedMs(existingId, safeListened)
            }
            return true
        }
        if (!ListeningStatsCalculator.qualifiesAsRealListen(safeListened, statsTrackedDurationMs)) {
            return false
        }
        val knownFoldersLower = (_libraryState.value.audioFolders + _libraryState.value.videoFolders)
            .map { it.name.trim().lowercase() }
            .toSet()
        val cleanTitle = vaultMatch?.displayTitle?.takeIf { it.isNotBlank() } ?: track.title
        val rawArtistCandidate = vaultMatch?.artist?.takeIf { it.isNotBlank() }
            ?: if (track.isLocal) {
                MetadataCleaner.clean(rawFileName = track.title).artist.orEmpty()
            } else {
                track.subtitle.substringBefore("•").trim()
            }
        val cleanArtist = rawArtistCandidate.takeIf {
            ListeningStatsCalculator.isValidArtistLabel(it, knownFoldersLower)
        }.orEmpty()
        val trackKey = ListeningStatsCalculator.buildTrackKey(
            title = cleanTitle,
            artist = cleanArtist,
            videoId = track.videoId,
            fallbackPath = track.sourceUri
        )
        val insertedId = runCatching {
            app.database.listeningEventDao().insert(
                ListeningEventEntity(
                    trackKey = trackKey,
                    title = cleanTitle,
                    artist = cleanArtist,
                    album = vaultMatch?.album,
                    durationMs = statsTrackedDurationMs.coerceAtLeast(0L),
                    listenedMs = safeListened,
                    isVideo = false,
                    playedAtMillis = System.currentTimeMillis()
                )
            )
        }.getOrDefault(-1L)
        if (insertedId > 0L) {
            statsActiveRowId = insertedId
            return true
        }
        return false
    }

    private fun scheduleLiveListenCommitLocked() {
        liveListenCommitJob?.cancel()
        val track = statsTrackedTrack ?: return
        val vaultMatch = _libraryState.value.items.firstOrNull { it.path == track.sourceUri }
        if (!isTrackEligibleForMusicStats(track, vaultMatch) || statsActiveRowId != null) return
        val startedAt = statsPlayingSinceElapsedMs ?: return
        val expectedTrackId = track.id
        val expectedSessionToken = statsTrackedSessionToken
        val threshold = ListeningStatsCalculator.realListenThresholdMs(statsTrackedDurationMs)
        if (threshold == Long.MAX_VALUE) return
        val elapsedNow = (SystemClock.elapsedRealtime() - startedAt).coerceAtLeast(0L)
        val remainingMs = (threshold - (statsAccumulatedMs + elapsedNow)).coerceAtLeast(0L)
        liveListenCommitJob = viewModelScope.launch(Dispatchers.IO) {
            if (remainingMs > 0L) delay(remainingMs)
            val changed = listeningStatsMutex.withLock {
                val playingStart = statsPlayingSinceElapsedMs
                if (statsTrackedTrack?.id != expectedTrackId ||
                    statsTrackedSessionToken != expectedSessionToken ||
                    statsActiveRowId != null ||
                    playingStart == null
                ) {
                    false
                } else {
                    val liveTotal = statsAccumulatedMs + (SystemClock.elapsedRealtime() - playingStart).coerceAtLeast(0L)
                    persistCurrentListenLocked(liveTotal)
                }
            }
            if (changed) {
                if (_selectedTab.value == VaultTab.SETTINGS && _settingsSection.value == SettingsSection.STATS) {
                    refreshListeningStatsInternal()
                } else {
                    statsDirty = true
                }
            }
        }
    }

    private data class ListeningSessionSnapshot(
        val track: PlayableTrack?,
        val isPlaying: Boolean,
        val durationMs: Long,
        val token: Long
    )

    /**
     * Registra escuchas reales usando reloj monotónico y un único temporizador exacto (sin polling).
     * También registra repeticiones en bucle (`RepeatMode.ONE`) y actualiza la duración exacta al
     * pausar, cambiar de pista o abrir Estadísticas (difiriendo la relectura completa mientras UI no las muestra).
     */
    private fun observeListeningEvents() {
        viewModelScope.launch(Dispatchers.IO) {
            combine(
                playerState
                    .map { Triple(it.currentTrack, it.isPlaying, it.durationMs) }
                    .distinctUntilChanged(),
                app.playerController.playbackSessionToken
            ) { (track, isPlaying, durationMs), token ->
                ListeningSessionSnapshot(track, isPlaying, durationMs, token)
            }
                .distinctUntilChanged()
                .collect { snapshot ->
                    val current = snapshot.track
                    val nowElapsed = SystemClock.elapsedRealtime()
                    var shouldRefresh = false
                    listeningStatsMutex.withLock {
                        val isNewSession = current?.id != statsTrackedTrack?.id || snapshot.token != statsTrackedSessionToken
                        if (isNewSession) {
                            liveListenCommitJob?.cancel()
                            liveListenCommitJob = null
                            val prevStart = statsPlayingSinceElapsedMs
                            if (prevStart != null) {
                                statsAccumulatedMs += (nowElapsed - prevStart).coerceAtLeast(0L)
                            }
                            if (persistCurrentListenLocked(statsAccumulatedMs)) {
                                shouldRefresh = true
                            }
                            statsTrackedTrack = current
                            statsTrackedSessionToken = snapshot.token
                            statsTrackedDurationMs = snapshot.durationMs
                            statsAccumulatedMs = 0L
                            statsActiveRowId = null
                            statsPlayingSinceElapsedMs = if (snapshot.isPlaying && current != null) nowElapsed else null
                            if (snapshot.isPlaying && current != null) {
                                scheduleLiveListenCommitLocked()
                            }
                        } else if (current != null) {
                            val durationJustKnown = statsTrackedDurationMs <= 0L && snapshot.durationMs > 0L
                            if (snapshot.durationMs > 0L) statsTrackedDurationMs = snapshot.durationMs
                            if (snapshot.isPlaying) {
                                if (statsPlayingSinceElapsedMs == null) {
                                    statsPlayingSinceElapsedMs = nowElapsed
                                    scheduleLiveListenCommitLocked()
                                } else if (durationJustKnown && statsActiveRowId == null) {
                                    scheduleLiveListenCommitLocked()
                                }
                            } else {
                                liveListenCommitJob?.cancel()
                                liveListenCommitJob = null
                                val started = statsPlayingSinceElapsedMs
                                if (started != null) {
                                    statsAccumulatedMs += (nowElapsed - started).coerceAtLeast(0L)
                                    statsPlayingSinceElapsedMs = null
                                }
                                if (persistCurrentListenLocked(statsAccumulatedMs)) {
                                    shouldRefresh = true
                                }
                            }
                        }
                    }
                    if (shouldRefresh) {
                        if (_selectedTab.value == VaultTab.SETTINGS && _settingsSection.value == SettingsSection.STATS) {
                            refreshListeningStatsInternal()
                        } else {
                            statsDirty = true
                        }
                    }
                }
        }
    }

    /**
     * Sincronización no destructiva de una playlist virtual: compara contra su enlace origen
     * (o abre el importador CSV/enlace si no tiene URL), encola solo pistas nuevas y JAMÁS borra
     * canciones que desaparecieron en origen.
     */
    fun syncVirtualPlaylist(playlist: UserPlaylistUi) {
        val sourceUrl = playlist.sourceUrl?.trim().orEmpty()
        if (sourceUrl.isBlank()) {
            openSpotifyImporter("")
            _feedbackMessage.value = app.getLocalizedString(R.string.vm_sync_paste_source, playlist.name)
            return
        }

        spotifyAnalyzeJob?.cancel()
        previewPrefetchJob?.cancel()
        stopImportPreview()
        _spotifyImportState.value = SpotifyImportUiState(
            isOpen = true,
            sourceUrl = sourceUrl,
            playlistTitle = playlist.name,
            isFetchingPlaylist = true
        )

        spotifyAnalyzeJob = viewModelScope.launch(Dispatchers.IO) {
            val fetched = app.spotifyImportRepo.fetchPublicPlaylistOrTrack(sourceUrl)
            val remoteMeta = fetched.getOrElse { err ->
                _spotifyImportState.update {
                    it.copy(
                        isFetchingPlaylist = false,
                        errorMessage = err.message ?: "No se pudo sincronizar la playlist desde su enlace origen"
                    )
                }
                return@launch
            }

            val itemsByPath = _libraryState.value.items.associateBy { it.path }
            val localSnapshots = playlist.trackPaths.mapNotNull { path ->
                val item = itemsByPath[path] ?: return@mapNotNull null
                val cleaned = MetadataCleaner.clean(
                    rawFileName = item.name,
                    embeddedTitle = item.cleanTitle,
                    embeddedArtist = item.artist,
                    existingVariantTag = item.variantTag
                )
                LocalPlaylistTrackSnapshot(
                    filePath = item.path,
                    displayTitle = item.displayTitle,
                    cleanTitle = cleaned.cleanTitle,
                    artist = cleaned.artist ?: item.artist,
                    variantTag = cleaned.variantTag ?: item.variantTag,
                    durationMs = item.durationMs
                )
            }

            val diff = PlaylistSyncDiffer.computeDiff(localSnapshots, remoteMeta.tracks)
            val now = System.currentTimeMillis()
            runCatching { app.database.userPlaylistDao().updateSyncSource(playlist.id, sourceUrl, now) }

            if (diff.newTracks.isEmpty()) {
                _spotifyImportState.value = SpotifyImportUiState(isOpen = false)
                refreshLibraryInternal(skipIndexing = true)
                _feedbackMessage.value = if (diff.missingOnRemote.isEmpty()) {
                    app.getLocalizedString(R.string.vm_sync_up_to_date, playlist.name)
                } else {
                    app.getLocalizedString(R.string.vm_sync_no_new_with_missing, diff.missingOnRemote.size)
                }
                return@launch
            }

            val missingNotice = if (diff.missingOnRemote.isNotEmpty()) {
                app.getLocalizedString(R.string.vm_sync_missing_notice, diff.missingOnRemote.size)
            } else {
                ""
            }
            val syncMeta = remoteMeta.copy(
                title = playlist.name,
                tracks = diff.newTracks.mapIndexed { idx, t -> t.copy(index = idx) },
                note = app.getLocalizedString(R.string.vm_sync_note, diff.newTracks.size, missingNotice)
            )
            runPlaylistMatchingPipeline(syncMeta)
        }
    }

    /**
     * Reproduce un audio o video externo abierto desde otra app ("Abrir con YtDw") en modo
     * efímero sin copiarlo, sin indexarlo en Room y sin ensuciar la Bóveda.
     */
    fun playEphemeralExternalUri(uri: Uri, isVideo: Boolean) {
        val rawName = resolveDisplayNameForUri(uri).orEmpty()
        val displayTitle = rawName.substringBeforeLast('.').ifBlank {
            if (isVideo) "Video externo" else "Audio externo"
        }
        val track = PlayableTrack(
            id = "ephemeral_${uri.toString().hashCode()}",
            title = displayTitle,
            subtitle = "Archivo externo • Sin guardar en Bóveda",
            sourceUri = uri.toString(),
            isLocal = true,
            isVideo = isVideo,
            isEphemeral = true
        )
        app.playerController.playOfflineQueue(
            tracks = listOf(track),
            startIndex = 0,
            shuffle = false,
            expandPlayer = true
        )
    }

    /**
     * Copia explícitamente a la Bóveda (carpeta General) un archivo externo que se está
     * reproduciendo en modo efímero, únicamente si el usuario elige conservarlo.
     */
    fun saveEphemeralTrackToVault(track: PlayableTrack) {
        if (!track.isEphemeral) return
        viewModelScope.launch(Dispatchers.IO) {
            val uri = Uri.parse(track.sourceUri)
            val mode = if (track.isVideo) MediaMode.VIDEO else MediaMode.AUDIO
            val displayName = resolveDisplayNameForUri(uri).orEmpty()
            val ext = displayName.substringAfterLast('.', "").lowercase()
                .takeIf { it.length in 2..5 }
                ?: if (track.isVideo) "mp4" else "m4a"
            val safeBase = VaultPathPolicy.sanitizeFolderName(track.title) ?: "archivo_${System.currentTimeMillis()}"
            val targetDir = File(app.vaultPolicy.resolveFolder(mode, null)).apply { mkdirs() }
            var dest = File(targetDir, "$safeBase.$ext")
            var suffix = 2
            while (dest.exists()) {
                dest = File(targetDir, "${safeBase}_$suffix.$ext")
                suffix++
            }
            val copied = runCatching {
                app.contentResolver.openInputStream(uri)?.use { input ->
                    dest.outputStream().use { output ->
                        input.copyTo(output, bufferSize = 32 * 1024)
                    }
                } ?: error("No se pudo abrir el archivo")
                dest.isFile && dest.length() > 0L
            }.getOrDefault(false)

            if (copied) {
                app.libraryRepo.scanFiles(listOf(dest.absolutePath))
                refreshLibraryInternal(skipIndexing = false)
                _feedbackMessage.value = app.getLocalizedString(
                    R.string.vm_ephemeral_saved,
                    app.vaultPolicy.singlesFolderName
                )
            } else {
                runCatching { if (dest.exists()) dest.delete() }
                _feedbackMessage.value = app.getLocalizedString(R.string.vm_ephemeral_save_failed)
            }
        }
    }

    // --- Sincronización opcional en Google Drive appDataFolder (v0.5.0 Bloque B) ---

    fun consumePendingDriveConsentIntent() {
        _pendingDriveConsentIntent.value = null
    }

    fun startGoogleDriveSync(activity: Activity? = null) {
        if (_isSyncingCloud.value) return
        val activityRef = WeakReference(activity)
        _cloudSyncLastError.value = null
        viewModelScope.launch(Dispatchers.IO) {
            _isSyncingCloud.value = true
            when (val auth = app.driveSyncManager.authorizeDriveAppData(activityRef.get())) {
                is DriveAuthOutcome.Authorized -> {
                    performGoogleDriveSyncWithToken(auth.accessToken)
                }
                is DriveAuthOutcome.NeedsConsent -> {
                    _isSyncingCloud.value = false
                    _pendingDriveConsentIntent.value = auth.intentSender
                }
                is DriveAuthOutcome.Failed -> {
                    _isSyncingCloud.value = false
                    _cloudSyncLastError.value = auth.message
                    _feedbackMessage.value = auth.message
                }
            }
        }
    }

    fun onGoogleDriveConsentResult(activity: Activity?, resultCode: Int, data: Intent?) {
        _pendingDriveConsentIntent.value = null
        viewModelScope.launch(Dispatchers.IO) {
            _isSyncingCloud.value = true
            app.driveSyncManager.extractTokenFromConsentResult(activity, resultCode, data)
                .onSuccess { token ->
                    performGoogleDriveSyncWithToken(token)
                }
                .onFailure { err ->
                    _isSyncingCloud.value = false
                    val msg = err.message ?: app.getLocalizedString(R.string.vm_drive_consent_failed)
                    _cloudSyncLastError.value = msg
                    _feedbackMessage.value = msg
                }
        }
    }

    fun onGoogleDriveConsentLaunchError(err: Throwable) {
        _pendingDriveConsentIntent.value = null
        val msg = app.getLocalizedString(
            R.string.vm_drive_dialog_error,
            err.message ?: app.getLocalizedString(R.string.vm_drive_dialog_error_fallback)
        )
        app.diagnosticLogger.log("CLOUD_SYNC", msg, err)
        _cloudSyncLastError.value = msg
        _feedbackMessage.value = msg
    }

    private suspend fun performGoogleDriveSyncWithToken(accessToken: String) {
        try {
            app.driveSyncManager.syncWithToken(accessToken, BuildConfig.VERSION_NAME)
                .onSuccess { summary ->
                    _cloudSyncLastError.value = null
                    refreshLibraryInternal(skipIndexing = true)
                    refreshListeningStats()
                    val actionWord = if (summary.wasFirstUpload) {
                        app.getLocalizedString(R.string.vm_drive_first_upload)
                    } else {
                        app.getLocalizedString(R.string.vm_drive_synced)
                    }
                    _feedbackMessage.value = app.getLocalizedString(
                        R.string.vm_drive_sync_summary,
                        actionWord,
                        summary.playlistCount,
                        summary.listeningEventsCount,
                        summary.lyricsCount
                    )
                }
                .onFailure { err ->
                    val msg = err.message ?: app.getLocalizedString(R.string.vm_drive_sync_failed)
                    _cloudSyncLastError.value = msg
                    _feedbackMessage.value = msg
                }
        } finally {
            _isSyncingCloud.value = false
        }
    }

    fun disconnectGoogleDriveSync() {
        viewModelScope.launch(Dispatchers.IO) {
            app.driveSyncManager.disconnectLocalCloudState()
            _cloudSyncLastError.value = null
            _feedbackMessage.value = app.getLocalizedString(R.string.vm_drive_disconnected)
        }
    }

    // --- Respaldo y restauración portable `.ytdw-backup` (v0.4.0) ---

    fun exportVaultBackup(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            app.backupRepo.exportToUri(uri, BuildConfig.VERSION_NAME)
                .onSuccess { summary ->
                    _feedbackMessage.value = app.getLocalizedString(
                        R.string.vm_backup_saved,
                        summary.playlistCount,
                        summary.metadataCount,
                        summary.lyricsCount
                    )
                }
                .onFailure { err ->
                    _feedbackMessage.value = app.getLocalizedString(
                        R.string.vm_backup_export_failed,
                        err.message.orEmpty()
                    )
                }
        }
    }

    fun importVaultBackup(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            app.backupRepo.importFromUri(uri)
                .onSuccess { summary ->
                    refreshLibraryInternal(skipIndexing = true)
                    refreshListeningStats()
                    _feedbackMessage.value = app.getLocalizedString(
                        R.string.vm_backup_restored,
                        summary.playlistsRestored,
                        summary.metadataRestored,
                        summary.lyricsRestored
                    )
                }
                .onFailure { err ->
                    _feedbackMessage.value = app.getLocalizedString(
                        R.string.vm_backup_import_failed,
                        err.message.orEmpty()
                    )
                }
        }
    }

    override fun onCleared() {
        trackVersionSearchJob?.cancel()
        stopImportPreview()
        super.onCleared()
    }

    fun clearFeedback() {
        _feedbackMessage.value = null
    }

    private fun checkStoragePermission(): Boolean = app.hasStoragePermission()

    companion object {
        private const val UPDATE_RECHECK_COOLDOWN_MS = 4L * 60L * 60L * 1000L
        private const val TAB_REFRESH_THROTTLE_MS = 4_000L
    }
}
