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
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mediavault.app.R
import com.mediavault.app.data.ThemeMode
import com.mediavault.app.ui.SettingsSection
import com.mediavault.app.ui.VaultTab
import com.mediavault.app.ui.VaultViewModel
import com.mediavault.app.ui.components.ActiveTransferBar
import com.mediavault.app.ui.components.ChipRow
import com.mediavault.app.ui.components.MediaModeSegmentedSwitch
import com.mediavault.app.ui.components.ReactiveOledBackground
import com.mediavault.app.ui.screens.DuplicateConflictDialog
import com.mediavault.app.ui.screens.HomeScreen
import com.mediavault.app.ui.screens.MiniPlayerBar
import com.mediavault.app.ui.screens.PlayerOverlay
import com.mediavault.app.ui.screens.QueueScreen
import com.mediavault.app.ui.screens.ReplaceTrackVersionSheet
import com.mediavault.app.ui.screens.SettingsScreen
import com.mediavault.app.ui.screens.SpotifyPlaylistImporterDialog
import com.mediavault.app.ui.screens.VaultScreen
import com.mediavault.app.ui.theme.AppLanguage
import com.mediavault.app.ui.theme.MediaVaultTheme
import com.mediavault.app.ui.theme.ProvideAppLanguage
import com.mediavault.app.ui.theme.findActivity
import com.mediavault.app.update.AppUpdatePhase
import com.mediavault.core.model.MediaMode
import com.mediavault.core.queue.DownloadStatus
import com.mediavault.core.url.UrlExtractor
import java.io.File

class MainActivity : ComponentActivity() {

    private val viewModel: VaultViewModel by viewModels()

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* manejado silenciosamente */ }

    private val legacyStoragePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshStoragePermission()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        viewModel.ensureForegroundServicesInitialized()
        if (savedInstanceState == null && (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) == 0) {
            handleIncomingIntent(intent)
        }

        setContent {
            val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
            val accentColorArgb by viewModel.accentColorArgb.collectAsStateWithLifecycle()
            val backgroundStyle by viewModel.backgroundStyle.collectAsStateWithLifecycle()
            val appLanguage by viewModel.appLanguage.collectAsStateWithLifecycle()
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
                ProvideAppLanguage(appLanguage) {
                    YtDwRoot(
                        viewModel = viewModel,
                        themeMode = themeMode,
                        accentColorArgb = accentColorArgb,
                        backgroundStyle = backgroundStyle,
                        appLanguage = appLanguage,
                        onRequestStoragePermission = { openAllFilesPermissionSettings() }
                    )
                }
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
        val streamExtra = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
        val resolvedType = intent.type
            ?: intent.data?.let { contentResolver.getType(it) }
            ?: streamExtra?.let { contentResolver.getType(it) }
        val mime = resolvedType.orEmpty().lowercase()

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
            if (mime.contains("csv") || streamExtra?.toString()?.lowercase()?.contains(".csv") == true) {
                if (streamExtra != null) {
                    viewModel.importPlaylistFromCsvUri(streamExtra)
                    return
                }
            }
            if (mime == "text/plain" || mime.isBlank()) {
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
                runCatching {
                    startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                }.onFailure {
                    Toast.makeText(
                        this,
                        (application as MediaVaultApp).getLocalizedString(R.string.hq_toast_storage_settings_error),
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        } else {
            legacyStoragePermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
                )
            )
        }
    }

    private fun installUpdateApk(apkFile: File) {
        if (!apkFile.isFile) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !packageManager.canRequestPackageInstalls()) {
            Toast.makeText(
                this,
                (application as MediaVaultApp).getLocalizedString(R.string.hq_toast_enable_unknown_sources),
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
            Toast.makeText(
                this,
                app.getLocalizedString(R.string.hq_toast_installer_error),
                Toast.LENGTH_LONG
            ).show()
        }
    }
}

private fun VaultTab.icon(): ImageVector = when (this) {
    VaultTab.HOME -> Icons.Rounded.Home
    VaultTab.QUEUE -> Icons.Rounded.Download
    VaultTab.VAULT -> Icons.Rounded.Folder
    VaultTab.SETTINGS -> Icons.Rounded.Settings
}

@Composable
private fun VaultTab.localizedLabel(): String = when (this) {
    VaultTab.HOME -> stringResource(R.string.common_tab_home)
    VaultTab.QUEUE -> stringResource(R.string.common_tab_queue)
    VaultTab.VAULT -> stringResource(R.string.common_tab_vault)
    VaultTab.SETTINGS -> stringResource(R.string.common_tab_settings)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun YtDwRoot(
    viewModel: VaultViewModel,
    themeMode: ThemeMode,
    accentColorArgb: Int,
    backgroundStyle: com.mediavault.app.data.BackgroundStyle,
    appLanguage: AppLanguage,
    onRequestStoragePermission: () -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }

    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val settingsSection by viewModel.settingsSection.collectAsStateWithLifecycle()
    val reduceAnimations by viewModel.reduceAnimations.collectAsStateWithLifecycle()
    val completedPulseCount by viewModel.completedPulseCount.collectAsStateWithLifecycle()
    val hasActiveDownloads by viewModel.hasActiveDownloads.collectAsStateWithLifecycle()
    val playerState by viewModel.playerState.collectAsStateWithLifecycle()
    val appUpdateState by viewModel.appUpdateState.collectAsStateWithLifecycle()
    val feedback by viewModel.feedbackMessage.collectAsStateWithLifecycle()
    val pendingConflicts by viewModel.pendingConflicts.collectAsStateWithLifecycle()
    val spotifyImportState by viewModel.spotifyImportState.collectAsStateWithLifecycle()
    val pendingDriveConsent by viewModel.pendingDriveConsentIntent.collectAsStateWithLifecycle()
    val dismissedUpdateTag by viewModel.dismissedUpdateTag.collectAsStateWithLifecycle()

    val hasAvailableUpdate = appUpdateState.phase == AppUpdatePhase.UPDATE_AVAILABLE ||
        appUpdateState.phase == AppUpdatePhase.READY_TO_INSTALL

    val driveConsentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        viewModel.onGoogleDriveConsentResult(activity, result.resultCode, result.data)
    }

    LaunchedEffect(pendingDriveConsent) {
        val sender = pendingDriveConsent ?: return@LaunchedEffect
        viewModel.consumePendingDriveConsentIntent()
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

    val keepVideoScreenOn = playerState.isExpanded &&
        playerState.currentTrack?.isVideo == true &&
        playerState.isPlaying
    DisposableEffect(activity, keepVideoScreenOn) {
        val window = activity?.window
        if (keepVideoScreenOn) {
            window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            activity?.let { act ->
                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                val controller = WindowCompat.getInsetsController(act.window, act.window.decorView)
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, activity, playerState.isFullscreenVideo) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && playerState.isFullscreenVideo) {
                activity?.let { act ->
                    val controller = WindowCompat.getInsetsController(act.window, act.window.decorView)
                    controller.systemBarsBehavior =
                        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    controller.hide(WindowInsetsCompat.Type.systemBars())
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    androidx.activity.compose.BackHandler(
        enabled = !playerState.isExpanded &&
            !spotifyImportState.isOpen &&
            pendingConflicts.isEmpty() &&
            selectedTab != VaultTab.HOME
    ) {
        if (selectedTab == VaultTab.SETTINGS && settingsSection != SettingsSection.HUB) {
            viewModel.setSettingsSection(SettingsSection.HUB)
        } else {
            viewModel.selectTab(VaultTab.HOME)
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(feedback) {
        val msg = feedback ?: return@LaunchedEffect
        snackbarHostState.currentSnackbarData?.dismiss()
        viewModel.clearFeedback()
        snackbarHostState.showSnackbar(message = msg, duration = SnackbarDuration.Short)
    }

    val backgroundPaused = playerState.isExpanded || spotifyImportState.isOpen || pendingConflicts.isNotEmpty()
    val saveableStateHolder = rememberSaveableStateHolder()

    ReactiveOledBackground(
        selectedTabIndex = selectedTab.ordinal,
        isActivityActive = hasActiveDownloads || playerState.isPlaying,
        completionPulseCount = completedPulseCount,
        reduceAnimations = reduceAnimations,
        paused = backgroundPaused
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
                            RootTransferBar(viewModel = viewModel, selectedTab = selectedTab)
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
                                    val tabLabel = tab.localizedLabel()
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { viewModel.selectTab(tab) },
                                        icon = {
                                            Box {
                                                Icon(tab.icon(), contentDescription = tabLabel)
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
                                        label = { Text(tabLabel) },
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
                                val tabLabel = tab.localizedLabel()
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { viewModel.selectTab(tab) },
                                    icon = {
                                        Box {
                                            Icon(tab.icon(), contentDescription = tabLabel)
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
                                    label = { Text(tabLabel) },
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
                                RootTransferBar(viewModel = viewModel, selectedTab = selectedTab)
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
                                saveableStateHolder.SaveableStateProvider(tab) {
                                    when (tab) {
                                        VaultTab.HOME -> HomeRoute(
                                            viewModel = viewModel,
                                            appUpdateState = appUpdateState,
                                            reduceAnimations = reduceAnimations,
                                            onRequestStoragePermission = onRequestStoragePermission
                                        )
                                        VaultTab.QUEUE -> QueueRoute(viewModel = viewModel)
                                        VaultTab.VAULT -> VaultRoute(
                                            viewModel = viewModel,
                                            activePlayingPath = playerState.currentTrack?.takeIf { it.isLocal }?.sourceUri,
                                            isPlayerPlaying = playerState.isPlaying
                                        )
                                        VaultTab.SETTINGS -> SettingsRoute(
                                            viewModel = viewModel,
                                            activity = activity,
                                            themeMode = themeMode,
                                            accentColorArgb = accentColorArgb,
                                            backgroundStyle = backgroundStyle,
                                            appLanguage = appLanguage,
                                            reduceAnimations = reduceAnimations,
                                            appUpdateState = appUpdateState,
                                            onRequestStoragePermission = onRequestStoragePermission
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            PlayerOverlayHost(
                viewModel = viewModel,
                playerState = playerState,
                reduceAnimations = reduceAnimations
            )

            val currentConflict = pendingConflicts.firstOrNull()
            if (currentConflict != null) {
                DuplicateConflictDialog(
                    conflict = currentConflict,
                    totalRemaining = pendingConflicts.size,
                    onResolve = viewModel::resolveDuplicateConflict,
                    onDismiss = viewModel::dismissAllDuplicateConflicts
                )
            }

            val availableRelease = appUpdateState.release
            val showGlobalUpdatePopup = availableRelease != null &&
                hasAvailableUpdate &&
                dismissedUpdateTag != availableRelease.tagName &&
                !(selectedTab == VaultTab.SETTINGS && settingsSection == SettingsSection.UPDATES) &&
                !playerState.isExpanded &&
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
                                stringResource(R.string.hq_update_dialog_title_ready, release.tagName)
                            } else {
                                stringResource(R.string.hq_update_dialog_title_available, release.tagName)
                            },
                            fontWeight = FontWeight.Bold
                        )
                    },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = stringResource(
                                    R.string.hq_update_dialog_body,
                                    BuildConfig.VERSION_NAME,
                                    release.tagName
                                ),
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
                            Text(
                                if (readyToInstall) {
                                    stringResource(R.string.hq_update_dialog_install_now)
                                } else {
                                    stringResource(R.string.hq_update_dialog_update)
                                }
                            )
                        }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = { viewModel.dismissUpdatePrompt(release.tagName) }
                        ) {
                            Text(stringResource(R.string.hq_update_dialog_later))
                        }
                    }
                )
            }

            if (spotifyImportState.isOpen) {
                SpotifyImportHost(viewModel = viewModel, spotifyImportState = spotifyImportState)
            }

            TrackVersionSwapHost(viewModel = viewModel)

            QuickShareHost(viewModel = viewModel)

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

@Composable
private fun RootTransferBar(
    viewModel: VaultViewModel,
    selectedTab: VaultTab
) {
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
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
    ActiveTransferBar(
        activeTask = currentTransfer,
        activeCount = activeTasks.size,
        onClick = { viewModel.selectTab(VaultTab.QUEUE) },
        isVisible = selectedTab != VaultTab.QUEUE
    )
}

@Composable
private fun HomeRoute(
    viewModel: VaultViewModel,
    appUpdateState: com.mediavault.app.update.AppUpdateState,
    reduceAnimations: Boolean,
    onRequestStoragePermission: () -> Unit
) {
    val urlInput by viewModel.urlInput.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchSuggestions by viewModel.searchSuggestions.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val recentSearches by viewModel.recentSearches.collectAsStateWithLifecycle()
    val isSearching by viewModel.isSearching.collectAsStateWithLifecycle()
    val searchError by viewModel.searchError.collectAsStateWithLifecycle()
    val isResolvingLinks by viewModel.isResolvingLinks.collectAsStateWithLifecycle()
    val config by viewModel.config.collectAsStateWithLifecycle()
    val engineState by viewModel.engineState.collectAsStateWithLifecycle()
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val libraryState by viewModel.libraryState.collectAsStateWithLifecycle()
    val hasStoragePermission by viewModel.hasStoragePermission.collectAsStateWithLifecycle()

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
        playlistNames = remember(libraryState.playlists) {
            libraryState.playlists.filter { !it.isFavorites }.map { it.name }
        },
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
        onPreviewDirectUrl = { url -> viewModel.previewDirectUrl(url, audioOnly = config.mode == MediaMode.AUDIO) },
        onCreateFolder = viewModel::createFolder,
        onRequestStoragePermission = onRequestStoragePermission,
        onOpenUpdates = { viewModel.openSettingsSection(SettingsSection.UPDATES) },
        onOpenQueue = { viewModel.selectTab(VaultTab.QUEUE) },
        onOpenVault = { viewModel.selectTab(VaultTab.VAULT) },
        reduceAnimations = reduceAnimations
    )
}

@Composable
private fun QueueRoute(viewModel: VaultViewModel) {
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    QueueScreen(
        tasks = tasks,
        onCancel = viewModel::cancelTask,
        onRetry = viewModel::retryTask,
        onRetryAllFailed = viewModel::retryAllFailedTasks,
        onOpenCompletedTask = viewModel::openCompletedTask,
        onClearFinished = viewModel::clearFinishedTasks
    )
}

@Composable
private fun VaultRoute(
    viewModel: VaultViewModel,
    activePlayingPath: String?,
    isPlayerPlaying: Boolean
) {
    val libraryState by viewModel.libraryState.collectAsStateWithLifecycle()
    val pinnedFolders by viewModel.pinnedFolders.collectAsStateWithLifecycle()
    val vaultSortOrder by viewModel.vaultSortOrder.collectAsStateWithLifecycle()
    val vaultSubTab by viewModel.vaultSubTab.collectAsStateWithLifecycle()
    val vaultOpenFolder by viewModel.vaultOpenFolder.collectAsStateWithLifecycle()
    val vaultOpenPlaylistId by viewModel.vaultOpenPlaylistId.collectAsStateWithLifecycle()
    val suggestedLocalFolders by viewModel.suggestedLocalFolders.collectAsStateWithLifecycle()
    val minMappedAudioDurationSec by viewModel.minMappedAudioDurationSec.collectAsStateWithLifecycle()
    val excludeNoisyFolders by viewModel.excludeNoisyFolders.collectAsStateWithLifecycle()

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
        activePlayingPath = activePlayingPath,
        isPlayerPlaying = isPlayerPlaying,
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
        onLinkLocalFoldersBatch = viewModel::linkLocalFoldersBatch,
        onUnlinkLocalFolder = viewModel::unlinkLocalFolder,
        onSetMinMappedAudioDurationSec = viewModel::setMinMappedAudioDurationSec,
        onSetExcludeNoisyFolders = viewModel::setExcludeNoisyFolders,
        onUpdateTrackMetadata = viewModel::updateTrackMetadata,
        onUpdateTrackCover = viewModel::updateTrackCustomCover,
        onRestoreOriginalCover = viewModel::restoreOriginalTrackCover,
        onChangeTrackVersion = viewModel::openTrackVersionSwap,
        onDiscoverAudioFolders = viewModel::discoverAudioFoldersOnDevice,
        onOpenSpotifyImporter = { viewModel.openSpotifyImporter("") },
        onPreviewMetadataCleanup = viewModel::previewMetadataCleanup,
        onApplyMetadataCleanup = viewModel::applyMetadataCleanup
    )
}

@Composable
private fun SettingsRoute(
    viewModel: VaultViewModel,
    activity: Activity?,
    themeMode: ThemeMode,
    accentColorArgb: Int,
    backgroundStyle: com.mediavault.app.data.BackgroundStyle,
    appLanguage: AppLanguage,
    reduceAnimations: Boolean,
    appUpdateState: com.mediavault.app.update.AppUpdateState,
    onRequestStoragePermission: () -> Unit
) {
    val context = LocalContext.current
    val settingsSection by viewModel.settingsSection.collectAsStateWithLifecycle()
    val config by viewModel.config.collectAsStateWithLifecycle()
    val useOriginalCoverAspect by viewModel.useOriginalCoverAspect.collectAsStateWithLifecycle()
    val engineState by viewModel.engineState.collectAsStateWithLifecycle()
    val changelogs by viewModel.changelogs.collectAsStateWithLifecycle()
    val githubRepo by viewModel.githubRepo.collectAsStateWithLifecycle()
    val includePrereleases by viewModel.includePrereleases.collectAsStateWithLifecycle()
    val libraryState by viewModel.libraryState.collectAsStateWithLifecycle()
    val hasStoragePermission by viewModel.hasStoragePermission.collectAsStateWithLifecycle()
    val minMappedAudioDurationSec by viewModel.minMappedAudioDurationSec.collectAsStateWithLifecycle()
    val excludeNoisyFolders by viewModel.excludeNoisyFolders.collectAsStateWithLifecycle()
    val isScanningMissingCovers by viewModel.isScanningMissingCovers.collectAsStateWithLifecycle()
    val coverScanProgress by viewModel.coverScanProgress.collectAsStateWithLifecycle()
    val isScanningMissingLyrics by viewModel.isScanningMissingLyrics.collectAsStateWithLifecycle()
    val lyricsScanProgress by viewModel.lyricsScanProgress.collectAsStateWithLifecycle()
    val isRepairingMetadata by viewModel.isRepairingMetadata.collectAsStateWithLifecycle()
    val listeningStats by viewModel.listeningStats.collectAsStateWithLifecycle()
    val statsWindow by viewModel.statsWindow.collectAsStateWithLifecycle()
    val cloudSyncEnabled by viewModel.cloudSyncEnabled.collectAsStateWithLifecycle()
    val lastCloudSyncMillis by viewModel.lastCloudSyncMillis.collectAsStateWithLifecycle()
    val isSyncingCloud by viewModel.isSyncingCloud.collectAsStateWithLifecycle()
    val cloudSyncLastError by viewModel.cloudSyncLastError.collectAsStateWithLifecycle()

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

    SettingsScreen(
        section = settingsSection,
        config = config,
        themeMode = themeMode,
        accentColorArgb = accentColorArgb,
        backgroundStyle = backgroundStyle,
        appLanguage = appLanguage,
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
        isRepairingMetadata = isRepairingMetadata,
        onRepairCrossedMetadata = viewModel::repairCrossedMetadata,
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
        isCloudSyncSupported = viewModel.isCloudSyncSupported,
        installedSigningSha1 = viewModel.installedSigningSha1,
        onSyncGoogleDrive = { viewModel.startGoogleDriveSync(activity) },
        onDisconnectGoogleDrive = viewModel::disconnectGoogleDriveSync,
        isScanningMissingCovers = isScanningMissingCovers,
        coverScanProgress = coverScanProgress,
        onScanMissingHdCovers = viewModel::scanMissingHdCovers,
        isScanningMissingLyrics = isScanningMissingLyrics,
        lyricsScanProgress = lyricsScanProgress,
        onScanMissingLyrics = viewModel::scanMissingLyrics,
        listeningStats = listeningStats,
        selectedStatsWindow = statsWindow,
        onSelectStatsWindow = viewModel::setStatsWindow,
        onSelectSection = viewModel::setSettingsSection,
        onUpdateConfig = viewModel::updateConfig,
        onThemeChange = viewModel::setThemeMode,
        onAccentColorChange = viewModel::setAccentColorArgb,
        onBackgroundStyleChange = viewModel::setBackgroundStyle,
        onAppLanguageChange = viewModel::setAppLanguage,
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
                    putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.hq_diagnostics_subject))
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(
                    Intent.createChooser(shareIntent, context.getString(R.string.hq_diagnostics_chooser_title))
                )
            }.onFailure {
                Toast.makeText(
                    context,
                    context.getString(R.string.hq_toast_diagnostics_export_error),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    )
}

@Composable
private fun PlayerOverlayHost(
    viewModel: VaultViewModel,
    playerState: com.mediavault.app.player.PlayerUiState,
    reduceAnimations: Boolean
) {
    val activeExoPlayer by viewModel.activeExoPlayer.collectAsStateWithLifecycle()
    val useOriginalCoverAspect by viewModel.useOriginalCoverAspect.collectAsStateWithLifecycle()
    val config by viewModel.config.collectAsStateWithLifecycle()
    val libraryState by viewModel.libraryState.collectAsStateWithLifecycle()
    val lyricsState by viewModel.lyricsState.collectAsStateWithLifecycle()

    PlayerOverlay(
        playerState = playerState,
        positionMsFlow = viewModel.playbackPositionMs,
        sleepTimerRemainingSecondsFlow = viewModel.sleepTimerRemainingSeconds,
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
        onRetryOnlineLyrics = viewModel::retryOnlineLyricsForTrack,
        onSearchLyricsCandidates = viewModel::searchLyricsCandidatesForTrack,
        onSelectLyricsCandidate = viewModel::selectLyricsCandidateForTrack,
        onSaveManualLyrics = viewModel::saveManualLyricsForTrack,
        onSaveShiftedLyrics = viewModel::saveShiftedLyricsForTrack,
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
        onReplaceLocalTrackVersion = { track ->
            viewModel.openTrackVersionSwapForLocalPath(track.sourceUri)
        },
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
        audioSessionId = playerState.audioSessionId,
        onSetPlaybackSpeed = viewModel::setPlaybackSpeed,
        onSetEqualizerPreset = viewModel::setEqualizerPreset,
        onSetCrossfadeSeconds = viewModel::setCrossfadeSeconds
    )
}

@Composable
private fun SpotifyImportHost(
    viewModel: VaultViewModel,
    spotifyImportState: com.mediavault.app.ui.SpotifyImportUiState
) {
    val context = LocalContext.current
    val libraryState by viewModel.libraryState.collectAsStateWithLifecycle()
    val importCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importPlaylistFromCsvUri(uri)
    }

    SpotifyPlaylistImporterDialog(
        state = spotifyImportState,
        vaultFolders = libraryState.audioFolders,
        onDismiss = viewModel::dismissSpotifyImporter,
        onAnalyzeUrl = viewModel::analyzeSpotifyPlaylistUrl,
        onOpenExportify = {
            val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://exportify.net/"))
            runCatching { context.startActivity(browserIntent) }.onFailure {
                Toast.makeText(
                    context,
                    context.getString(R.string.hq_toast_browser_error),
                    Toast.LENGTH_SHORT
                ).show()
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

@Composable
private fun TrackVersionSwapHost(viewModel: VaultViewModel) {
    val swapState by viewModel.trackVersionSwapState.collectAsStateWithLifecycle()
    if (swapState.isOpen && swapState.targetItem != null) {
        ReplaceTrackVersionSheet(
            state = swapState,
            onDismiss = viewModel::dismissTrackVersionSwap,
            onSearch = viewModel::searchTrackVersionCandidates,
            onSelectCandidate = viewModel::selectTrackVersionCandidate,
            onTogglePreview = viewModel::togglePreviewSwapCandidate,
            onToggleKeepMetadata = viewModel::setTrackVersionKeepMetadata,
            onConfirmReplace = viewModel::confirmTrackVersionSwap
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuickShareHost(viewModel: VaultViewModel) {
    val quickShareUrl by viewModel.quickShareDownloadUrl.collectAsStateWithLifecycle()
    val config by viewModel.config.collectAsStateWithLifecycle()
    val libraryState by viewModel.libraryState.collectAsStateWithLifecycle()
    quickShareUrl?.let { sharedUrl ->
        val platformLabel = remember(sharedUrl) { UrlExtractor.detectPlatformLabel(sharedUrl) }
        val defaultMode = remember(sharedUrl, config.mode) {
            if (UrlExtractor.isTikTokUrl(sharedUrl)) MediaMode.VIDEO else config.mode
        }
        var selectedMode by remember(sharedUrl) { mutableStateOf(defaultMode) }
        var selectedFolder by remember(sharedUrl) {
            mutableStateOf(config.customFolder?.takeIf { it.isNotBlank() } ?: "General")
        }
        var showCreateFolderRow by remember(sharedUrl) { mutableStateOf(false) }
        var newFolderName by remember(sharedUrl) { mutableStateOf("") }
        var extraCreatedFolders by remember(sharedUrl) { mutableStateOf<List<String>>(emptyList()) }

        val folderOptions = remember(
            selectedMode,
            libraryState.audioFolders,
            libraryState.videoFolders,
            libraryState.playlists,
            extraCreatedFolders
        ) {
            val primary = if (selectedMode == MediaMode.VIDEO) {
                libraryState.videoFolders.map { it.name }
            } else {
                libraryState.audioFolders.map { it.name }
            }
            val secondary = if (selectedMode == MediaMode.VIDEO) {
                libraryState.audioFolders.map { it.name }
            } else {
                libraryState.videoFolders.map { it.name }
            }
            val playlistFolderSuggestions = libraryState.playlists
                .filter { !it.isFavorites }
                .map { it.name }
            (listOf("General") + primary + extraCreatedFolders + secondary + playlistFolderSuggestions)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinctBy { it.lowercase() }
        }

        ModalBottomSheet(
            onDismissRequest = viewModel::dismissQuickShareSheet,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = if (platformLabel != null) {
                        stringResource(R.string.hq_quick_share_title_platform, platformLabel)
                    } else {
                        stringResource(R.string.hq_quick_share_title_link)
                    },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = sharedUrl,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                MediaModeSegmentedSwitch(
                    selectedMode = selectedMode,
                    onSelectMode = { selectedMode = it }
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Folder,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.hq_destination_folder),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        TextButton(onClick = { showCreateFolderRow = !showCreateFolderRow }) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text(
                                if (showCreateFolderRow) {
                                    stringResource(R.string.common_action_close)
                                } else {
                                    stringResource(R.string.hq_action_new_feminine)
                                }
                            )
                        }
                    }

                    AnimatedVisibility(visible = showCreateFolderRow) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = newFolderName,
                                onValueChange = { newFolderName = it },
                                singleLine = true,
                                placeholder = { Text(stringResource(R.string.hq_quick_share_folder_name_hint)) },
                                modifier = Modifier.weight(1f)
                            )
                            FilledTonalButton(
                                onClick = {
                                    val clean = newFolderName.trim()
                                    if (clean.isNotEmpty()) {
                                        viewModel.createFolder(selectedMode, clean)
                                        extraCreatedFolders = extraCreatedFolders + clean
                                        selectedFolder = clean
                                        newFolderName = ""
                                        showCreateFolderRow = false
                                    }
                                },
                                enabled = newFolderName.trim().isNotEmpty()
                            ) {
                                Text(stringResource(R.string.common_action_use))
                            }
                        }
                    }

                    ChipRow(
                        items = folderOptions,
                        selected = selectedFolder,
                        labelOf = { it },
                        onSelect = { selectedFolder = it }
                    )
                }

                OutlinedButton(
                    onClick = {
                        viewModel.dismissQuickShareSheet()
                        viewModel.previewDirectUrl(
                            url = sharedUrl,
                            audioOnly = selectedMode == MediaMode.AUDIO
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.hq_quick_share_preview))
                }

                Button(
                    onClick = {
                        viewModel.enqueueQuickShareDownload(
                            url = sharedUrl,
                            mode = selectedMode,
                            folderName = selectedFolder
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        if (selectedMode == MediaMode.AUDIO) {
                            stringResource(R.string.hq_quick_share_cta_audio, selectedFolder)
                        } else {
                            stringResource(R.string.hq_quick_share_cta_video, selectedFolder)
                        }
                    )
                }
            }
        }
    }
}
