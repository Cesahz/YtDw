package com.mediavault.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mediavault.app.data.ThemeMode
import com.mediavault.app.ui.SettingsSection
import com.mediavault.app.ui.VaultTab
import com.mediavault.app.ui.VaultViewModel
import com.mediavault.app.ui.components.ActiveTransferBar
import com.mediavault.app.ui.components.MediaModeSegmentedSwitch
import com.mediavault.app.ui.components.ReactiveOledBackground
import com.mediavault.app.ui.screens.DuplicateConflictDialog
import com.mediavault.app.ui.screens.HomeScreen
import com.mediavault.app.ui.screens.MiniPlayerBar
import com.mediavault.app.ui.screens.PlayerOverlay
import com.mediavault.app.ui.screens.QueueScreen
import com.mediavault.app.ui.screens.SettingsScreen
import com.mediavault.app.ui.screens.SpotifyPlaylistImporterDialog
import com.mediavault.app.ui.screens.VaultScreen
import com.mediavault.app.ui.theme.MediaVaultTheme
import com.mediavault.app.update.AppUpdatePhase
import com.mediavault.core.model.MediaMode
import com.mediavault.core.queue.DownloadStatus
import java.io.File

class MainActivity : ComponentActivity() {

    private val viewModel: VaultViewModel by viewModels()

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* manejado silenciosamente */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        handleIncomingIntent(intent)

        setContent {
            val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
            val accentColorArgb by viewModel.accentColorArgb.collectAsStateWithLifecycle()
            val backgroundStyle by viewModel.backgroundStyle.collectAsStateWithLifecycle()
            val pendingApkPath by viewModel.pendingInstallApkPath.collectAsStateWithLifecycle()

            LaunchedEffect(pendingApkPath) {
                val path = pendingApkPath ?: return@LaunchedEffect
                viewModel.consumePendingInstall()
                installUpdateApk(File(path))
            }

            MediaVaultTheme(
                themeMode = themeMode,
                accentColorArgb = accentColorArgb,
                backgroundStyle = backgroundStyle
            ) {
                YtDwRoot(
                    viewModel = viewModel,
                    themeMode = themeMode,
                    accentColorArgb = accentColorArgb,
                    backgroundStyle = backgroundStyle,
                    onRequestStoragePermission = { openAllFilesPermissionSettings() }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        viewModel.setPlayerUiVisible(true)
    }

    override fun onStop() {
        viewModel.setPlayerUiVisible(false)
        viewModel.persistSessionSnapshot()
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshStoragePermission()
        viewModel.checkAppUpdateIfStale()
        if (viewModel.spotifyImportState.value.isOpen) {
            viewModel.scanRecentExportedCsv()
        }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val action = intent.action
        val mime = intent.type.orEmpty().lowercase()

        if (action == Intent.ACTION_VIEW && intent.data != null) {
            val uri = intent.data!!
            val looksCsv = mime.contains("csv") ||
                uri.toString().lowercase().contains(".csv")
            if (looksCsv) {
                viewModel.importPlaylistFromCsvUri(uri)
                return
            }
            if (mime.startsWith("audio/") || mime.startsWith("video/")) {
                viewModel.playEphemeralExternalUri(uri, isVideo = mime.startsWith("video/"))
                return
            }
        }

        if (action == Intent.ACTION_SEND) {
            if (mime.contains("csv")) {
                val streamUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                if (streamUri != null) {
                    viewModel.importPlaylistFromCsvUri(streamUri)
                    return
                }
            }
            if (mime == "text/plain") {
                val shared = intent.getStringExtra(Intent.EXTRA_TEXT)
                if (!shared.isNullOrBlank()) {
                    viewModel.receiveSharedText(shared)
                }
            }
        }
    }

    private fun openAllFilesPermissionSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val intent = Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:$packageName")
            )
            runCatching { startActivity(intent) }.onFailure {
                startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            }
        }
    }

    private fun installUpdateApk(apkFile: File) {
        if (!apkFile.isFile) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !packageManager.canRequestPackageInstalls()) {
            Toast.makeText(
                this,
                "Habilita 'Instalar apps desconocidas' para YtDw y vuelve a tocar Instalar.",
                Toast.LENGTH_LONG
            ).show()
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:$packageName")
            )
            runCatching { startActivity(permIntent) }
            return
        }
        val app = application as MediaVaultApp
        val installIntent = app.appUpdateManager.buildInstallIntent(apkFile)
        runCatching { startActivity(installIntent) }.onFailure {
            Toast.makeText(this, "No se pudo abrir el instalador de Android", Toast.LENGTH_LONG).show()
        }
    }
}

private fun VaultTab.icon(): ImageVector = when (this) {
    VaultTab.HOME -> Icons.Rounded.Home
    VaultTab.QUEUE -> Icons.Rounded.Download
    VaultTab.VAULT -> Icons.Rounded.Folder
    VaultTab.SETTINGS -> Icons.Rounded.Settings
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun YtDwRoot(
    viewModel: VaultViewModel,
    themeMode: ThemeMode,
    accentColorArgb: Int,
    backgroundStyle: com.mediavault.app.data.BackgroundStyle,
    onRequestStoragePermission: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity

    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val vaultSubTab by viewModel.vaultSubTab.collectAsStateWithLifecycle()
    val vaultOpenFolder by viewModel.vaultOpenFolder.collectAsStateWithLifecycle()
    val vaultOpenPlaylistId by viewModel.vaultOpenPlaylistId.collectAsStateWithLifecycle()
    val suggestedLocalFolders by viewModel.suggestedLocalFolders.collectAsStateWithLifecycle()
    val minMappedAudioDurationSec by viewModel.minMappedAudioDurationSec.collectAsStateWithLifecycle()
    val excludeNoisyFolders by viewModel.excludeNoisyFolders.collectAsStateWithLifecycle()
    val settingsSection by viewModel.settingsSection.collectAsStateWithLifecycle()
    val urlInput by viewModel.urlInput.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchSuggestions by viewModel.searchSuggestions.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val recentSearches by viewModel.recentSearches.collectAsStateWithLifecycle()
    val isSearching by viewModel.isSearching.collectAsStateWithLifecycle()
    val searchError by viewModel.searchError.collectAsStateWithLifecycle()
    val isResolvingLinks by viewModel.isResolvingLinks.collectAsStateWithLifecycle()
    val pendingConflicts by viewModel.pendingConflicts.collectAsStateWithLifecycle()
    val config by viewModel.config.collectAsStateWithLifecycle()
    val engineState by viewModel.engineState.collectAsStateWithLifecycle()
    val appUpdateState by viewModel.appUpdateState.collectAsStateWithLifecycle()
    val changelogs by viewModel.changelogs.collectAsStateWithLifecycle()
    val githubRepo by viewModel.githubRepo.collectAsStateWithLifecycle()
    val includePrereleases by viewModel.includePrereleases.collectAsStateWithLifecycle()
    val reduceAnimations by viewModel.reduceAnimations.collectAsStateWithLifecycle()
    val useOriginalCoverAspect by viewModel.useOriginalCoverAspect.collectAsStateWithLifecycle()
    val completedPulseCount by viewModel.completedPulseCount.collectAsStateWithLifecycle()
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val libraryState by viewModel.libraryState.collectAsStateWithLifecycle()
    val pinnedFolders by viewModel.pinnedFolders.collectAsStateWithLifecycle()
    val vaultSortOrder by viewModel.vaultSortOrder.collectAsStateWithLifecycle()
    val hasStoragePermission by viewModel.hasStoragePermission.collectAsStateWithLifecycle()
    val feedback by viewModel.feedbackMessage.collectAsStateWithLifecycle()
    val playerState by viewModel.playerState.collectAsStateWithLifecycle()
    val activeExoPlayer by viewModel.activeExoPlayer.collectAsStateWithLifecycle()
    val lyricsState by viewModel.lyricsState.collectAsStateWithLifecycle()
    val quickShareUrl by viewModel.quickShareDownloadUrl.collectAsStateWithLifecycle()
    val spotifyImportState by viewModel.spotifyImportState.collectAsStateWithLifecycle()
    val isScanningMissingCovers by viewModel.isScanningMissingCovers.collectAsStateWithLifecycle()
    val coverScanProgress by viewModel.coverScanProgress.collectAsStateWithLifecycle()
    val listeningStats by viewModel.listeningStats.collectAsStateWithLifecycle()
    val statsWindow by viewModel.statsWindow.collectAsStateWithLifecycle()
    val cloudSyncEnabled by viewModel.cloudSyncEnabled.collectAsStateWithLifecycle()
    val lastCloudSyncMillis by viewModel.lastCloudSyncMillis.collectAsStateWithLifecycle()
    val isSyncingCloud by viewModel.isSyncingCloud.collectAsStateWithLifecycle()
    val cloudSyncLastError by viewModel.cloudSyncLastError.collectAsStateWithLifecycle()
    val pendingDriveConsent by viewModel.pendingDriveConsentIntent.collectAsStateWithLifecycle()
    val dismissedUpdateTag by viewModel.dismissedUpdateTag.collectAsStateWithLifecycle()
    val hasAvailableUpdate = appUpdateState.phase == AppUpdatePhase.UPDATE_AVAILABLE ||
        appUpdateState.phase == AppUpdatePhase.READY_TO_INSTALL

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) viewModel.exportVaultBackup(uri)
    }
    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importVaultBackup(uri)
    }
    val importCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importPlaylistFromCsvUri(uri)
    }
    val driveConsentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        viewModel.onGoogleDriveConsentResult(activity, result.resultCode, result.data)
    }

    LaunchedEffect(pendingDriveConsent) {
        val sender = pendingDriveConsent ?: return@LaunchedEffect
        runCatching {
            driveConsentLauncher.launch(IntentSenderRequest.Builder(sender).build())
        }.onFailure { err ->
            viewModel.onGoogleDriveConsentLaunchError(err)
        }
    }

    // Orientación adaptativa (vertical inmersivo para Shorts/TikTok, horizontal para panorámicos)
    LaunchedEffect(playerState.isFullscreenVideo, playerState.isVerticalVideo) {
        val act = activity ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(act.window, act.window.decorView)
        if (playerState.isFullscreenVideo) {
            act.requestedOrientation = if (playerState.isVerticalVideo) {
                ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT
            } else {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            }
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(feedback) {
        val msg = feedback ?: return@LaunchedEffect
        snackbarHostState.currentSnackbarData?.dismiss()
        viewModel.clearFeedback()
        snackbarHostState.showSnackbar(message = msg, duration = SnackbarDuration.Short)
    }

    val activeTasks = remember(tasks) {
        tasks.filter {
            it.status == DownloadStatus.DOWNLOADING ||
                it.status == DownloadStatus.POST_PROCESSING ||
                it.status == DownloadStatus.QUEUED
        }
    }
    val currentTransfer = remember(activeTasks) {
        activeTasks.firstOrNull {
            it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.POST_PROCESSING
        } ?: activeTasks.firstOrNull()
    }

    ReactiveOledBackground(
        selectedTabIndex = selectedTab.ordinal,
        isActivityActive = activeTasks.isNotEmpty() || playerState.isPlaying,
        completionPulseCount = completedPulseCount,
        reduceAnimations = reduceAnimations,
        paused = playerState.isExpanded
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = Color.Transparent,
                snackbarHost = {
                    if (!playerState.isExpanded) {
                        SnackbarHost(snackbarHostState)
                    }
                },
                bottomBar = {
                    if (!useRail) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            ActiveTransferBar(
                                activeTask = currentTransfer,
                                activeCount = activeTasks.size,
                                onClick = { viewModel.selectTab(VaultTab.QUEUE) },
                                isVisible = selectedTab != VaultTab.QUEUE
                            )
                            MiniPlayerBar(
                                playerState = playerState,
                                positionMsFlow = viewModel.playbackPositionMs,
                                onExpand = { viewModel.setPlayerExpanded(true) },
                                onTogglePlayPause = viewModel::togglePlayPause,
                                onNext = viewModel::playerNext,
                                onClose = viewModel::closePlayer,
                                onPrevious = viewModel::playerPrevious
                            )
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.94f),
                                tonalElevation = 0.dp
                            ) {
                                for (tab in VaultTab.entries) {
                                    val selected = tab == selectedTab
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { viewModel.selectTab(tab) },
                                        icon = {
                                            Box {
                                                Icon(tab.icon(), contentDescription = tab.label)
                                                if (tab == VaultTab.SETTINGS && hasAvailableUpdate) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(8.dp)
                                                            .align(Alignment.TopEnd)
                                                            .clip(CircleShape)
                                                            .background(MaterialTheme.colorScheme.primary)
                                                    )
                                                }
                                            }
                                        },
                                        label = { Text(tab.label) },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = MaterialTheme.colorScheme.primary,
                                            selectedTextColor = MaterialTheme.colorScheme.primary,
                                            indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        NavigationRail(containerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.94f)) {
                            for (tab in VaultTab.entries) {
                                val selected = tab == selectedTab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { viewModel.selectTab(tab) },
                                    icon = {
                                        Box {
                                            Icon(tab.icon(), contentDescription = tab.label)
                                            if (tab == VaultTab.SETTINGS && hasAvailableUpdate) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(8.dp)
                                                        .align(Alignment.TopEnd)
                                                        .clip(CircleShape)
                                                        .background(MaterialTheme.colorScheme.primary)
                                                )
                                            }
                                        }
                                    },
                                    label = { Text(tab.label) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                                    )
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 760.dp)
                        ) {
                            if (useRail) {
                                ActiveTransferBar(
                                    activeTask = currentTransfer,
                                    activeCount = activeTasks.size,
                                    onClick = { viewModel.selectTab(VaultTab.QUEUE) },
                                    isVisible = selectedTab != VaultTab.QUEUE
                                )
                                MiniPlayerBar(
                                    playerState = playerState,
                                    positionMsFlow = viewModel.playbackPositionMs,
                                    onExpand = { viewModel.setPlayerExpanded(true) },
                                    onTogglePlayPause = viewModel::togglePlayPause,
                                    onNext = viewModel::playerNext,
                                    onClose = viewModel::closePlayer,
                                    onPrevious = viewModel::playerPrevious
                                )
                            }

                            AnimatedContent(
                                targetState = selectedTab,
                                modifier = Modifier.weight(1f),
                                transitionSpec = {
                                    val forward = targetState.ordinal >= initialState.ordinal
                                    val spec = tween<IntOffset>(durationMillis = 220, easing = FastOutSlowInEasing)
                                    val fadeSpec = tween<Float>(durationMillis = 200)
                                    if (forward) {
                                        (slideInHorizontally(spec) { it / 14 } + fadeIn(fadeSpec)) togetherWith
                                            (slideOutHorizontally(spec) { -it / 14 } + fadeOut(fadeSpec))
                                    } else {
                                        (slideInHorizontally(spec) { -it / 14 } + fadeIn(fadeSpec)) togetherWith
                                            (slideOutHorizontally(spec) { it / 14 } + fadeOut(fadeSpec))
                                    }
                                },
                                label = "tabTransition"
                            ) { tab ->
                                when (tab) {
                                    VaultTab.HOME -> {
                                        val foldersForMode = if (config.mode == MediaMode.AUDIO) {
                                            libraryState.audioFolders
                                        } else {
                                            libraryState.videoFolders
                                        }
                                        HomeScreen(
                                            urlInput = urlInput,
                                            searchQuery = searchQuery,
                                            searchSuggestions = searchSuggestions,
                                            searchResults = searchResults,
                                            recentSearches = recentSearches,
                                            isSearching = isSearching,
                                            searchError = searchError,
                                            isResolvingLinks = isResolvingLinks,
                                            config = config,
                                            engineState = engineState,
                                            appUpdateState = appUpdateState,
                                            tasks = tasks,
                                            vaultItemCount = libraryState.items.size,
                                            foldersForMode = foldersForMode,
                                            audioFolders = libraryState.audioFolders,
                                            videoFolders = libraryState.videoFolders,
                                            hasStoragePermission = hasStoragePermission,
                                            onUrlChange = viewModel::updateUrlInput,
                                            onSearchQueryChange = viewModel::updateSearchQuery,
                                            onSelectSuggestion = { viewModel.submitSearch(it) },
                                            onSubmitSearch = viewModel::submitSearch,
                                            onClearSearch = viewModel::clearSearch,
                                            onClearRecentSearches = viewModel::clearRecentSearches,
                                            onMoveSearchToLinks = viewModel::moveSearchQueryToLinks,
                                            onMoveLinksToSearch = viewModel::moveLinkInputToSearch,
                                            onPlaySearchResult = viewModel::playSearchResult,
                                            onDownloadSearchResult = viewModel::downloadSearchResult,
                                            onDownloadSearchResultWithConfig = viewModel::downloadSearchResultWithConfig,
                                            onUpdateConfig = viewModel::updateConfig,
                                            onEnqueue = viewModel::enqueueFromInput,
                                            onCreateFolder = viewModel::createFolder,
                                            onRequestStoragePermission = onRequestStoragePermission,
                                            onOpenUpdates = { viewModel.openSettingsSection(SettingsSection.UPDATES) },
                                            onOpenQueue = { viewModel.selectTab(VaultTab.QUEUE) },
                                            onOpenVault = { viewModel.selectTab(VaultTab.VAULT) }
                                        )
                                    }

                                    VaultTab.QUEUE -> {
                                        QueueScreen(
                                            tasks = tasks,
                                            onCancel = viewModel::cancelTask,
                                            onRetry = viewModel::retryTask,
                                            onRetryAllFailed = viewModel::retryAllFailedTasks,
                                            onOpenCompletedTask = viewModel::openCompletedTask,
                                            onClearFinished = viewModel::clearFinishedTasks
                                        )
                                    }

                                    VaultTab.VAULT -> {
                                        VaultScreen(
                                            libraryState = libraryState,
                                            pinnedFolders = pinnedFolders,
                                            sortOrder = vaultSortOrder,
                                            selectedSubTab = vaultSubTab,
                                            onSelectSubTab = viewModel::setVaultSubTab,
                                            hoistedOpenFolder = vaultOpenFolder,
                                            onChangeOpenFolder = viewModel::setVaultOpenFolder,
                                            hoistedOpenPlaylistId = vaultOpenPlaylistId,
                                            onChangeOpenPlaylistId = viewModel::setVaultOpenPlaylistId,
                                            suggestedLocalFolders = suggestedLocalFolders,
                                            minMappedAudioDurationSec = minMappedAudioDurationSec,
                                            excludeNoisyFolders = excludeNoisyFolders,
                                            onPlayItem = viewModel::playVaultItem,
                                            onPlaySelection = viewModel::playVaultSelection,
                                            onPlayNextItems = viewModel::playNextVaultItems,
                                            onEnqueueItems = viewModel::enqueueVaultItems,
                                            onShufflePlay = viewModel::shufflePlayVault,
                                            onTogglePinFolder = viewModel::togglePinnedFolder,
                                            onChangeSortOrder = viewModel::setVaultSortOrder,
                                            onCreateFolder = viewModel::createFolder,
                                            onRenameFolder = viewModel::renameVaultFolder,
                                            onDeleteFolder = viewModel::deleteVaultFolder,
                                            onMoveItem = viewModel::moveItem,
                                            onMoveItems = viewModel::moveItems,
                                            onCopyItem = viewModel::copyItem,
                                            onCopyItems = viewModel::copyItems,
                                            onDeleteItem = viewModel::deleteItem,
                                            onDeleteItems = viewModel::deleteItems,
                                            onCleanDuplicatesInFolder = viewModel::cleanDuplicatesInFolder,
                                            onCleanGlobalDuplicates = viewModel::cleanGlobalDuplicates,
                                            onTrimLocalItem = viewModel::trimLocalVaultItem,
                                            onRebuildPlaylists = viewModel::rebuildPlaylists,
                                            onToggleFavorite = viewModel::toggleFavorite,
                                            onCreateVirtualPlaylist = viewModel::createVirtualPlaylist,
                                            onRenameVirtualPlaylist = viewModel::renameVirtualPlaylist,
                                            onDeleteVirtualPlaylist = viewModel::deleteVirtualPlaylist,
                                            onAddTracksToPlaylist = viewModel::addTracksToPlaylist,
                                            onRemoveTrackFromPlaylist = viewModel::removeTrackFromPlaylist,
                                            onReorderPlaylistTrack = viewModel::reorderVirtualPlaylistTrack,
                                            onPlayVirtualPlaylist = viewModel::playVirtualPlaylist,
                                            onExportVirtualPlaylistM3u8 = viewModel::exportVirtualPlaylistM3u8,
                                            onSyncVirtualPlaylist = viewModel::syncVirtualPlaylist,
                                            onImportLocalFilesToFolder = viewModel::importLocalFilesToFolder,
                                            onLinkLocalFolder = { path, label, includeVideo ->
                                                viewModel.linkLocalFolder(path, label, includeAudio = true, includeVideo = includeVideo)
                                            },
                                            onUnlinkLocalFolder = viewModel::unlinkLocalFolder,
                                            onSetMinMappedAudioDurationSec = viewModel::setMinMappedAudioDurationSec,
                                            onSetExcludeNoisyFolders = viewModel::setExcludeNoisyFolders,
                                            onUpdateTrackMetadata = viewModel::updateTrackMetadata,
                                            onUpdateTrackCover = viewModel::updateTrackCustomCover,
                                            onRestoreOriginalCover = viewModel::restoreOriginalTrackCover,
                                            onDiscoverAudioFolders = viewModel::discoverAudioFoldersOnDevice,
                                            onOpenSpotifyImporter = { viewModel.openSpotifyImporter("") },
                                            onPreviewMetadataCleanup = viewModel::previewMetadataCleanup,
                                            onApplyMetadataCleanup = viewModel::applyMetadataCleanup
                                        )
                                    }

                                    VaultTab.SETTINGS -> {
                                        SettingsScreen(
                                            section = settingsSection,
                                            config = config,
                                            themeMode = themeMode,
                                            accentColorArgb = accentColorArgb,
                                            backgroundStyle = backgroundStyle,
                                            reduceAnimations = reduceAnimations,
                                            useOriginalCoverAspect = useOriginalCoverAspect,
                                            engineState = engineState,
                                            appUpdateState = appUpdateState,
                                            changelogs = changelogs,
                                            githubRepo = githubRepo,
                                            includePrereleases = includePrereleases,
                                            vaultRootPath = viewModel.vaultRootPath,
                                            freeStorageGb = libraryState.freeStorageGb,
                                            cacheSizeBytes = libraryState.cacheSizeBytes,
                                            hasStoragePermission = hasStoragePermission,
                                            minMappedAudioDurationSec = minMappedAudioDurationSec,
                                            excludeNoisyFolders = excludeNoisyFolders,
                                            hiddenByNoiseShieldCount = libraryState.hiddenByNoiseShieldCount,
                                            globalDuplicateCount = libraryState.globalDuplicateReport.redundantCount,
                                            globalDuplicateBytes = libraryState.globalDuplicateReport.totalReclaimableBytes,
                                            isCleaningDuplicates = libraryState.isCleaningDuplicates,
                                            semanticDuplicateGroups = libraryState.semanticDuplicateGroups,
                                            isScanningSemanticDuplicates = libraryState.isScanningSemanticDuplicates,
                                            onScanSemanticDuplicates = viewModel::scanSemanticDuplicates,
                                            onPreviewSemanticPath = { path ->
                                                libraryState.items.firstOrNull { it.path == path }?.let { item ->
                                                    viewModel.playVaultItem(item, listOf(item))
                                                }
                                            },
                                            onDeleteSemanticPath = { path ->
                                                libraryState.items.firstOrNull { it.path == path }?.let { item ->
                                                    viewModel.deleteSemanticDuplicateItem(item)
                                                }
                                            },
                                            onExportBackup = {
                                                exportBackupLauncher.launch("YtDw-backup.ytdw-backup")
                                            },
                                            onImportBackup = {
                                                importBackupLauncher.launch(arrayOf("*/*"))
                                            },
                                            cloudSyncEnabled = cloudSyncEnabled,
                                            lastCloudSyncMillis = lastCloudSyncMillis,
                                            isSyncingCloud = isSyncingCloud,
                                            cloudSyncLastError = cloudSyncLastError,
                                            installedSigningSha1 = viewModel.installedSigningSha1,
                                            onSyncGoogleDrive = { viewModel.startGoogleDriveSync(activity) },
                                            onDisconnectGoogleDrive = viewModel::disconnectGoogleDriveSync,
                                            isScanningMissingCovers = isScanningMissingCovers,
                                            coverScanProgress = coverScanProgress,
                                            onScanMissingHdCovers = viewModel::scanMissingHdCovers,
                                            listeningStats = listeningStats,
                                            selectedStatsWindow = statsWindow,
                                            onSelectStatsWindow = viewModel::setStatsWindow,
                                            onSelectSection = viewModel::setSettingsSection,
                                            onUpdateConfig = viewModel::updateConfig,
                                            onThemeChange = viewModel::setThemeMode,
                                            onAccentColorChange = viewModel::setAccentColorArgb,
                                            onBackgroundStyleChange = viewModel::setBackgroundStyle,
                                            onToggleReduceAnimations = viewModel::setReduceAnimations,
                                            onToggleUseOriginalCoverAspect = viewModel::setUseOriginalCoverAspect,
                                            onCheckAppUpdate = { viewModel.checkAppUpdate(silent = false) },
                                            onDownloadAndInstallAppUpdate = viewModel::downloadAndInstallAppUpdate,
                                            onInstallDownloadedApk = viewModel::triggerInstallDownloadedApk,
                                            onSaveGithubRepo = viewModel::saveGithubRepo,
                                            onTogglePrereleases = viewModel::setIncludePrereleases,
                                            onUpdateYtDlp = viewModel::updateYtDlp,
                                            onRepairSplitVideos = viewModel::repairSplitVideos,
                                            onClearCache = viewModel::clearCacheAndTemp,
                                            onSetMinMappedAudioDurationSec = viewModel::setMinMappedAudioDurationSec,
                                            onSetExcludeNoisyFolders = viewModel::setExcludeNoisyFolders,
                                            onCleanGlobalDuplicates = viewModel::cleanGlobalDuplicates,
                                            onRequestStoragePermission = onRequestStoragePermission,
                                            onClearDiagnostics = viewModel::clearDiagnosticLogs,
                                            onExportDiagnostics = {
                                                runCatching {
                                                    val reportFile = viewModel.exportDiagnosticReportFile()
                                                    val uri = FileProvider.getUriForFile(
                                                        context,
                                                        "${context.packageName}.fileprovider",
                                                        reportFile
                                                    )
                                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                        type = "text/plain"
                                                        putExtra(Intent.EXTRA_SUBJECT, "Reporte de diagnóstico YtDw")
                                                        putExtra(Intent.EXTRA_STREAM, uri)
                                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                    }
                                                    context.startActivity(
                                                        Intent.createChooser(shareIntent, "Exportar reporte de diagnóstico")
                                                    )
                                                }.onFailure {
                                                    Toast.makeText(
                                                        context,
                                                        "No se pudo exportar el reporte de diagnóstico",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Reproductor nativo expandido (estilo YouTube para video + modo música para audio/Bóveda)
            PlayerOverlay(
                playerState = playerState,
                positionMsFlow = viewModel.playbackPositionMs,
                exoPlayer = activeExoPlayer,
                reduceAnimations = reduceAnimations,
                useOriginalCoverAspect = useOriginalCoverAspect,
                downloadConfig = config,
                audioFolders = libraryState.audioFolders,
                videoFolders = libraryState.videoFolders,
                favoritePaths = libraryState.favoritePaths,
                playlists = libraryState.playlists,
                lyricsState = lyricsState,
                onLoadLyrics = viewModel::loadLyricsForTrack,
                onSaveManualLyrics = viewModel::saveManualLyricsForTrack,
                onCollapse = { viewModel.setPlayerExpanded(false) },
                onClose = viewModel::closePlayer,
                onTogglePlayPause = viewModel::togglePlayPause,
                onSeekTo = viewModel::seekPlayerTo,
                onSeekBy = viewModel::seekPlayerBy,
                onNext = viewModel::playerNext,
                onPrevious = viewModel::playerPrevious,
                onToggleShuffle = viewModel::togglePlayerShuffle,
                onCycleRepeat = viewModel::cyclePlayerRepeat,
                onJumpToQueuePosition = viewModel::jumpToQueuePosition,
                onMoveQueueItem = viewModel::moveQueueItem,
                onToggleFullscreen = viewModel::setPlayerFullscreen,
                onSwitchOnlineMode = viewModel::switchOnlinePlayerMode,
                onSelectQuality = viewModel::selectPlayerQuality,
                onRetryStream = viewModel::retryOnlinePlayer,
                onPlayRelatedVideo = viewModel::playSearchResult,
                onDownloadOnlineWithConfig = viewModel::downloadOnlineTrackWithConfig,
                onDownloadOnlineClip = viewModel::downloadOnlineClip,
                onTrimLocalTrack = viewModel::trimPlayingLocalTrack,
                onMoveLocalTrack = viewModel::movePlayingLocalTrack,
                onSaveEphemeralToVault = viewModel::saveEphemeralTrackToVault,
                onToggleFavorite = viewModel::toggleFavorite,
                onAddTrackToPlaylist = { playlistId, path ->
                    viewModel.addTracksToPlaylist(playlistId, listOf(path))
                },
                onCreatePlaylistWithTrack = { name, path ->
                    viewModel.createVirtualPlaylist(name, listOf(path))
                },
                onCreateFolder = viewModel::createFolder,
                onSetSleepTimerMinutes = viewModel::setSleepTimerMinutes,
                onExtendSleepTimerMinutes = viewModel::extendSleepTimerMinutes,
                onSetSleepTimerEndOfTrack = viewModel::setSleepTimerEndOfTrack,
                onCancelSleepTimer = viewModel::cancelSleepTimer,
                audioSessionId = viewModel.activeAudioSessionId(),
                onSetPlaybackSpeed = viewModel::setPlaybackSpeed,
                onSetEqualizerPreset = viewModel::setEqualizerPreset,
                onSetCrossfadeSeconds = viewModel::setCrossfadeSeconds
            )

            // Diálogo de resolución de duplicados estilo Windows (global para Inicio, Buscador y Reproductor)
            val currentConflict = pendingConflicts.firstOrNull()
            if (currentConflict != null) {
                DuplicateConflictDialog(
                    conflict = currentConflict,
                    totalRemaining = pendingConflicts.size,
                    onResolve = viewModel::resolveDuplicateConflict,
                    onDismiss = viewModel::dismissAllDuplicateConflicts
                )
            }

            // Aviso global de nueva versión (visible aunque la app abra directo en Bóveda)
            val availableRelease = appUpdateState.release
            val showGlobalUpdatePopup = availableRelease != null &&
                hasAvailableUpdate &&
                dismissedUpdateTag != availableRelease.tagName &&
                !(selectedTab == VaultTab.SETTINGS && settingsSection == SettingsSection.UPDATES) &&
                !playerState.isFullscreenVideo &&
                !spotifyImportState.isOpen &&
                pendingConflicts.isEmpty()

            if (showGlobalUpdatePopup) {
                val release = requireNotNull(availableRelease)
                val readyToInstall = appUpdateState.phase == AppUpdatePhase.READY_TO_INSTALL
                AlertDialog(
                    onDismissRequest = { viewModel.dismissUpdatePrompt(release.tagName) },
                    icon = {
                        Icon(
                            imageVector = Icons.Rounded.SystemUpdateAlt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    title = {
                        Text(
                            text = if (readyToInstall) {
                                "Actualización ${release.tagName} lista"
                            } else {
                                "Nueva versión ${release.tagName}"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Tienes instalada la v${BuildConfig.VERSION_NAME}. Ya está disponible ${release.tagName} con mejoras y correcciones.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val previewNotes = remember(release.tagName, release.releaseNotes) {
                                release.releaseNotes
                                    .lineSequence()
                                    .map { it.trim() }
                                    .filter { it.isNotBlank() && !it.startsWith("#") }
                                    .take(4)
                                    .joinToString("\n")
                            }
                            if (previewNotes.isNotBlank()) {
                                Text(
                                    text = previewNotes,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 6,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                viewModel.dismissUpdatePrompt(release.tagName)
                                if (readyToInstall) {
                                    viewModel.triggerInstallDownloadedApk()
                                } else {
                                    viewModel.openSettingsSection(SettingsSection.UPDATES)
                                }
                            }
                        ) {
                            Text(if (readyToInstall) "Instalar ahora" else "Actualizar")
                        }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = { viewModel.dismissUpdatePrompt(release.tagName) }
                        ) {
                            Text("Más tarde")
                        }
                    }
                )
            }

            // Importador Inteligente de Playlists de Spotify (v0.4.0)
            if (spotifyImportState.isOpen) {
                SpotifyPlaylistImporterDialog(
                    state = spotifyImportState,
                    vaultFolders = libraryState.audioFolders,
                    onDismiss = viewModel::dismissSpotifyImporter,
                    onAnalyzeUrl = viewModel::analyzeSpotifyPlaylistUrl,
                    onOpenExportify = {
                        val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://exportify.net/"))
                        runCatching { context.startActivity(browserIntent) }.onFailure {
                            Toast.makeText(context, "No se pudo abrir el navegador", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onPickCsvFile = {
                        importCsvLauncher.launch(
                            arrayOf(
                                "text/csv",
                                "text/comma-separated-values",
                                "application/csv",
                                "text/plain",
                                "*/*"
                            )
                        )
                    },
                    onImportDetectedCsv = viewModel::importPlaylistFromDetectedCsv,
                    onDismissDetectedCsv = viewModel::dismissDetectedCsv,
                    onToggleSelectItem = viewModel::toggleSpotifyImportItem,
                    onSelectAllSuggestedReview = viewModel::selectAllSuggestedSpotifyReviewItems,
                    onSelectCandidateForItem = viewModel::selectSpotifyCandidateForItem,
                    onIterateVersionsForItem = viewModel::iterateSpotifyVersionsForItem,
                    onTogglePreviewSpotify = viewModel::togglePreviewSpotifyAudio,
                    onTogglePreviewYouTube = viewModel::togglePreviewYouTubeAudio,
                    onStopPreview = viewModel::stopImportPreview,
                    onConfirmImport = viewModel::confirmSpotifyPlaylistImport
                )
            }

            // Hoja directa de 1 toque al compartir desde TikTok (Solo Audio / Video MP4)
            quickShareUrl?.let { sharedTikTokUrl ->
                var selectedMode by remember(sharedTikTokUrl) { mutableStateOf(MediaMode.VIDEO) }
                val targetFolder = config.customFolder ?: "General"
                ModalBottomSheet(
                    onDismissRequest = viewModel::dismissQuickShareSheet,
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .padding(bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = "Descargar desde TikTok",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = sharedTikTokUrl,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        MediaModeSegmentedSwitch(
                            selectedMode = selectedMode,
                            onSelectMode = { selectedMode = it }
                        )
                        Button(
                            onClick = {
                                viewModel.enqueueQuickShareDownload(
                                    url = sharedTikTokUrl,
                                    mode = selectedMode,
                                    folderName = targetFolder
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                if (selectedMode == MediaMode.AUDIO) {
                                    "Descargar Solo Audio en $targetFolder"
                                } else {
                                    "Descargar Video MP4 en $targetFolder"
                                }
                            )
                        }
                    }
                }
            }

            // Confirmaciones visibles también encima del reproductor expandido (ej. Favoritas, Playlists)
            if (playerState.isExpanded) {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                )
            }
        }
    }
}
