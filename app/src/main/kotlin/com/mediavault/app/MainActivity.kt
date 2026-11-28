package com.mediavault.app

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mediavault.app.data.ThemeMode
import com.mediavault.app.ui.SettingsSection
import com.mediavault.app.ui.VaultTab
import com.mediavault.app.ui.VaultViewModel
import com.mediavault.app.ui.components.ActiveTransferBar
import com.mediavault.app.ui.components.ReactiveOledBackground
import com.mediavault.app.ui.screens.HomeScreen
import com.mediavault.app.ui.screens.QueueScreen
import com.mediavault.app.ui.screens.SettingsScreen
import com.mediavault.app.ui.screens.VaultScreen
import com.mediavault.app.ui.theme.MediaVaultTheme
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
            val pendingApkPath by viewModel.pendingInstallApkPath.collectAsStateWithLifecycle()

            LaunchedEffect(pendingApkPath) {
                val path = pendingApkPath ?: return@LaunchedEffect
                viewModel.consumePendingInstall()
                installUpdateApk(File(path))
            }

            MediaVaultTheme(themeMode = themeMode) {
                YtDwRoot(
                    viewModel = viewModel,
                    themeMode = themeMode,
                    onRequestStoragePermission = { openAllFilesPermissionSettings() }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshStoragePermission()
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val shared = intent.getStringExtra(Intent.EXTRA_TEXT)
            if (!shared.isNullOrBlank()) {
                viewModel.receiveSharedText(shared)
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

@Composable
private fun YtDwRoot(
    viewModel: VaultViewModel,
    themeMode: ThemeMode,
    onRequestStoragePermission: () -> Unit
) {
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val settingsSection by viewModel.settingsSection.collectAsStateWithLifecycle()
    val urlInput by viewModel.urlInput.collectAsStateWithLifecycle()
    val config by viewModel.config.collectAsStateWithLifecycle()
    val engineState by viewModel.engineState.collectAsStateWithLifecycle()
    val appUpdateState by viewModel.appUpdateState.collectAsStateWithLifecycle()
    val githubRepo by viewModel.githubRepo.collectAsStateWithLifecycle()
    val includePrereleases by viewModel.includePrereleases.collectAsStateWithLifecycle()
    val reactiveBackground by viewModel.reactiveBackground.collectAsStateWithLifecycle()
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val libraryState by viewModel.libraryState.collectAsStateWithLifecycle()
    val hasStoragePermission by viewModel.hasStoragePermission.collectAsStateWithLifecycle()
    val feedback by viewModel.feedbackMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(feedback) {
        val msg = feedback ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearFeedback()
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

    ReactiveOledBackground(enabled = reactiveBackground) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = Color.Transparent,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (!useRail) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            ActiveTransferBar(
                                activeTask = currentTransfer,
                                activeCount = activeTasks.size,
                                onClick = { viewModel.selectTab(VaultTab.QUEUE) }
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
                                        icon = { Icon(tab.icon(), contentDescription = tab.label) },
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
                                    icon = { Icon(tab.icon(), contentDescription = tab.label) },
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
                                    onClick = { viewModel.selectTab(VaultTab.QUEUE) }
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
                                            config = config,
                                            engineState = engineState,
                                            appUpdateState = appUpdateState,
                                            tasks = tasks,
                                            vaultItemCount = libraryState.items.size,
                                            foldersForMode = foldersForMode,
                                            hasStoragePermission = hasStoragePermission,
                                            onUrlChange = viewModel::updateUrlInput,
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
                                            onClearFinished = viewModel::clearFinishedTasks
                                        )
                                    }

                                    VaultTab.VAULT -> {
                                        VaultScreen(
                                            libraryState = libraryState,
                                            onCreateFolder = viewModel::createFolder,
                                            onMoveItem = viewModel::moveItem,
                                            onDeleteItem = viewModel::deleteItem,
                                            onRebuildPlaylists = viewModel::rebuildPlaylists
                                        )
                                    }

                                    VaultTab.SETTINGS -> {
                                        SettingsScreen(
                                            section = settingsSection,
                                            config = config,
                                            themeMode = themeMode,
                                            reactiveBackground = reactiveBackground,
                                            engineState = engineState,
                                            appUpdateState = appUpdateState,
                                            githubRepo = githubRepo,
                                            includePrereleases = includePrereleases,
                                            vaultRootPath = viewModel.vaultRootPath,
                                            freeStorageGb = libraryState.freeStorageGb,
                                            cacheSizeBytes = libraryState.cacheSizeBytes,
                                            hasStoragePermission = hasStoragePermission,
                                            onSelectSection = viewModel::setSettingsSection,
                                            onUpdateConfig = viewModel::updateConfig,
                                            onThemeChange = viewModel::setThemeMode,
                                            onToggleReactiveBackground = viewModel::setReactiveBackground,
                                            onCheckAppUpdate = { viewModel.checkAppUpdate(silent = false) },
                                            onDownloadAndInstallAppUpdate = viewModel::downloadAndInstallAppUpdate,
                                            onInstallDownloadedApk = viewModel::triggerInstallDownloadedApk,
                                            onSaveGithubRepo = viewModel::saveGithubRepo,
                                            onTogglePrereleases = viewModel::setIncludePrereleases,
                                            onUpdateYtDlp = viewModel::updateYtDlp,
                                            onRepairSplitVideos = viewModel::repairSplitVideos,
                                            onClearCache = viewModel::clearCacheAndTemp,
                                            onRequestStoragePermission = onRequestStoragePermission
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
