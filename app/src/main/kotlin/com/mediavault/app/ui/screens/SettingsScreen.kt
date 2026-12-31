package com.mediavault.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.mediavault.app.BuildConfig
import com.mediavault.app.R
import com.mediavault.app.data.AccentPalette
import com.mediavault.app.data.BackgroundStyle
import com.mediavault.app.data.ThemeMode
import com.mediavault.app.engine.EnginePhase
import com.mediavault.app.engine.EngineState
import com.mediavault.app.ui.SettingsSection
import com.mediavault.app.ui.components.ChipRow
import com.mediavault.app.ui.components.ColorWheelPicker
import com.mediavault.app.ui.components.EmptyState
import com.mediavault.app.ui.components.ReactiveOledBackground
import com.mediavault.app.ui.components.ScreenTitle
import com.mediavault.app.ui.components.SectionCard
import com.mediavault.app.ui.components.SettingsCategoryRow
import com.mediavault.app.ui.components.StepSlider
import com.mediavault.app.ui.components.SubScreenHeader
import com.mediavault.app.ui.components.ToggleRow
import com.mediavault.app.ui.components.formatBytes
import com.mediavault.app.ui.theme.AppLanguage
import com.mediavault.app.ui.theme.StatusSuccess
import com.mediavault.app.ui.theme.localizedLabel
import com.mediavault.app.ui.theme.localizedName
import com.mediavault.app.ui.theme.localizedSubtitle
import com.mediavault.app.update.AppUpdatePhase
import com.mediavault.app.update.AppUpdateState
import com.mediavault.core.model.AudioBitrate
import com.mediavault.core.library.SemanticDuplicateGroup
import com.mediavault.core.model.AudioFormat
import com.mediavault.core.model.DownloadConfig
import com.mediavault.core.model.MediaMode
import com.mediavault.core.model.VideoQuality
import com.mediavault.core.stats.ListeningStatsSummary
import com.mediavault.core.stats.StatsTimeWindow
import com.mediavault.core.update.ChangelogEntry

@Composable
fun SettingsScreen(
    section: SettingsSection,
    config: DownloadConfig,
    themeMode: ThemeMode,
    accentColorArgb: Int = AccentPalette.DEFAULT_ACCENT_ARGB,
    backgroundStyle: BackgroundStyle = BackgroundStyle.RIBBONS,
    reduceAnimations: Boolean = false,
    useOriginalCoverAspect: Boolean = false,
    engineState: EngineState,
    appUpdateState: AppUpdateState,
    changelogs: List<ChangelogEntry> = emptyList(),
    githubRepo: String,
    includePrereleases: Boolean,
    vaultRootPath: String,
    freeStorageGb: Double,
    cacheSizeBytes: Long = 0L,
    hasStoragePermission: Boolean,
    minMappedAudioDurationSec: Int = 30,
    excludeNoisyFolders: Boolean = true,
    hiddenByNoiseShieldCount: Int = 0,
    globalDuplicateCount: Int = 0,
    globalDuplicateBytes: Long = 0L,
    isCleaningDuplicates: Boolean = false,
    semanticDuplicateGroups: List<SemanticDuplicateGroup> = emptyList(),
    isScanningSemanticDuplicates: Boolean = false,
    onScanSemanticDuplicates: () -> Unit = {},
    isRepairingMetadata: Boolean = false,
    onRepairCrossedMetadata: () -> Unit = {},
    onPreviewSemanticPath: (String) -> Unit = {},
    onDeleteSemanticPath: (String) -> Unit = {},
    onExportBackup: () -> Unit = {},
    onImportBackup: () -> Unit = {},
    cloudSyncEnabled: Boolean = false,
    lastCloudSyncMillis: Long = 0L,
    isSyncingCloud: Boolean = false,
    cloudSyncLastError: String? = null,
    installedSigningSha1: String = "",
    onSyncGoogleDrive: () -> Unit = {},
    onDisconnectGoogleDrive: () -> Unit = {},
    isScanningMissingCovers: Boolean = false,
    coverScanProgress: Pair<Int, Int> = 0 to 0,
    onScanMissingHdCovers: () -> Unit = {},
    isScanningMissingLyrics: Boolean = false,
    lyricsScanProgress: Pair<Int, Int> = 0 to 0,
    onScanMissingLyrics: () -> Unit = {},
    listeningStats: ListeningStatsSummary = ListeningStatsSummary(StatsTimeWindow.ALL_TIME),
    selectedStatsWindow: StatsTimeWindow = StatsTimeWindow.ALL_TIME,
    onSelectStatsWindow: (StatsTimeWindow) -> Unit = {},
    onSelectSection: (SettingsSection) -> Unit,
    onUpdateConfig: ((DownloadConfig) -> DownloadConfig) -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    onAccentColorChange: (Int) -> Unit = {},
    onBackgroundStyleChange: (BackgroundStyle) -> Unit = {},
    onToggleReduceAnimations: (Boolean) -> Unit = {},
    onToggleUseOriginalCoverAspect: (Boolean) -> Unit = {},
    onCheckAppUpdate: () -> Unit,
    onDownloadAndInstallAppUpdate: () -> Unit,
    onInstallDownloadedApk: () -> Unit,
    onSaveGithubRepo: (String) -> Unit,
    onTogglePrereleases: (Boolean) -> Unit,
    onUpdateYtDlp: (nightly: Boolean) -> Unit,
    onRepairSplitVideos: () -> Unit,
    onClearCache: () -> Unit = {},
    onSetMinMappedAudioDurationSec: (Int) -> Unit = {},
    onSetExcludeNoisyFolders: (Boolean) -> Unit = {},
    onCleanGlobalDuplicates: () -> Unit = {},
    onExportDiagnostics: () -> Unit = {},
    onClearDiagnostics: () -> Unit = {},
    onRequestStoragePermission: () -> Unit,
    appLanguage: AppLanguage = AppLanguage.SYSTEM,
    onAppLanguageChange: (AppLanguage) -> Unit = {},
    isCloudSyncSupported: Boolean = true
) {
    if (section != SettingsSection.HUB) {
        BackHandler {
            val target = if (section == SettingsSection.CHANGELOGS) {
                SettingsSection.ABOUT
            } else {
                SettingsSection.HUB
            }
            onSelectSection(target)
        }
    }

    AnimatedContent(
        targetState = section,
        modifier = Modifier.fillMaxSize(),
        transitionSpec = {
            val enteringSub = targetState.ordinal > initialState.ordinal
            val slideSpec = tween<IntOffset>(durationMillis = 230, easing = FastOutSlowInEasing)
            val fadeSpec = tween<Float>(durationMillis = 190)
            if (enteringSub) {
                (slideInHorizontally(slideSpec) { it / 5 } + fadeIn(fadeSpec)) togetherWith
                    (slideOutHorizontally(slideSpec) { -it / 8 } + fadeOut(fadeSpec))
            } else {
                (slideInHorizontally(slideSpec) { -it / 8 } + fadeIn(fadeSpec)) togetherWith
                    (slideOutHorizontally(slideSpec) { it / 5 } + fadeOut(fadeSpec))
            }
        },
        label = "settingsSectionTransition"
    ) { activeSection ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (activeSection) {
                SettingsSection.HUB -> SettingsHub(
                    config = config,
                    themeMode = themeMode,
                    engineState = engineState,
                    appUpdateState = appUpdateState,
                    freeStorageGb = freeStorageGb,
                    hasStoragePermission = hasStoragePermission,
                    totalPlaysCount = listeningStats.totalPlays,
                    onSelectSection = onSelectSection
                )

                SettingsSection.ADDONS -> AddonsSubScreen(
                    config = config,
                    isScanningMissingCovers = isScanningMissingCovers,
                    coverScanProgress = coverScanProgress,
                    onUpdateConfig = onUpdateConfig,
                    onScanMissingHdCovers = onScanMissingHdCovers,
                    isScanningMissingLyrics = isScanningMissingLyrics,
                    lyricsScanProgress = lyricsScanProgress,
                    onScanMissingLyrics = onScanMissingLyrics,
                    onBack = { onSelectSection(SettingsSection.HUB) }
                )

                SettingsSection.STATS -> ListeningStatsSubScreen(
                    summary = listeningStats,
                    selectedWindow = selectedStatsWindow,
                    onSelectWindow = onSelectStatsWindow,
                    onBack = { onSelectSection(SettingsSection.HUB) }
                )

                SettingsSection.DOWNLOADS -> DownloadsSubScreen(
                    config = config,
                    onBack = { onSelectSection(SettingsSection.HUB) },
                    onUpdateConfig = onUpdateConfig
                )

                SettingsSection.STORAGE -> StorageSubScreen(
                    vaultRootPath = vaultRootPath,
                    freeStorageGb = freeStorageGb,
                    cacheSizeBytes = cacheSizeBytes,
                    hasStoragePermission = hasStoragePermission,
                    minMappedAudioDurationSec = minMappedAudioDurationSec,
                    excludeNoisyFolders = excludeNoisyFolders,
                    hiddenByNoiseShieldCount = hiddenByNoiseShieldCount,
                    globalDuplicateCount = globalDuplicateCount,
                    globalDuplicateBytes = globalDuplicateBytes,
                    isCleaningDuplicates = isCleaningDuplicates,
                    semanticDuplicateGroups = semanticDuplicateGroups,
                    isScanningSemanticDuplicates = isScanningSemanticDuplicates,
                    onScanSemanticDuplicates = onScanSemanticDuplicates,
                    isRepairingMetadata = isRepairingMetadata,
                    onRepairCrossedMetadata = onRepairCrossedMetadata,
                    onPreviewSemanticPath = onPreviewSemanticPath,
                    onDeleteSemanticPath = onDeleteSemanticPath,
                    onExportBackup = onExportBackup,
                    onImportBackup = onImportBackup,
                    cloudSyncEnabled = cloudSyncEnabled,
                    lastCloudSyncMillis = lastCloudSyncMillis,
                    isSyncingCloud = isSyncingCloud,
                    cloudSyncLastError = cloudSyncLastError,
                    installedSigningSha1 = installedSigningSha1,
                    onSyncGoogleDrive = onSyncGoogleDrive,
                    onDisconnectGoogleDrive = onDisconnectGoogleDrive,
                    onBack = { onSelectSection(SettingsSection.HUB) },
                    onRepairSplitVideos = onRepairSplitVideos,
                    onClearCache = onClearCache,
                    onSetMinMappedAudioDurationSec = onSetMinMappedAudioDurationSec,
                    onSetExcludeNoisyFolders = onSetExcludeNoisyFolders,
                    onCleanGlobalDuplicates = onCleanGlobalDuplicates,
                    onRequestStoragePermission = onRequestStoragePermission,
                    isCloudSyncSupported = isCloudSyncSupported
                )

                SettingsSection.UPDATES -> UpdatesSubScreen(
                    engineState = engineState,
                    appUpdateState = appUpdateState,
                    githubRepo = githubRepo,
                    includePrereleases = includePrereleases,
                    onBack = { onSelectSection(SettingsSection.HUB) },
                    onCheckAppUpdate = onCheckAppUpdate,
                    onDownloadAndInstallAppUpdate = onDownloadAndInstallAppUpdate,
                    onInstallDownloadedApk = onInstallDownloadedApk,
                    onSaveGithubRepo = onSaveGithubRepo,
                    onTogglePrereleases = onTogglePrereleases,
                    onUpdateYtDlp = onUpdateYtDlp
                )

                SettingsSection.APPEARANCE -> AppearanceSubScreen(
                    themeMode = themeMode,
                    appLanguage = appLanguage,
                    onAppLanguageChange = onAppLanguageChange,
                    accentColorArgb = accentColorArgb,
                    backgroundStyle = backgroundStyle,
                    reduceAnimations = reduceAnimations,
                    useOriginalCoverAspect = useOriginalCoverAspect,
                    onBack = { onSelectSection(SettingsSection.HUB) },
                    onThemeChange = onThemeChange,
                    onAccentColorChange = onAccentColorChange,
                    onBackgroundStyleChange = onBackgroundStyleChange,
                    onToggleReduceAnimations = onToggleReduceAnimations,
                    onToggleUseOriginalCoverAspect = onToggleUseOriginalCoverAspect
                )

                SettingsSection.ABOUT -> AboutSubScreen(
                    githubRepo = githubRepo,
                    engineVersion = engineState.ytdlpVersion,
                    changelogCount = changelogs.size,
                    onOpenChangelogs = { onSelectSection(SettingsSection.CHANGELOGS) },
                    onExportDiagnostics = onExportDiagnostics,
                    onClearDiagnostics = onClearDiagnostics,
                    onBack = { onSelectSection(SettingsSection.HUB) }
                )

                SettingsSection.CHANGELOGS -> ChangelogsSubScreen(
                    changelogs = changelogs,
                    installedVersion = "v${BuildConfig.VERSION_NAME}",
                    onBack = { onSelectSection(SettingsSection.ABOUT) }
                )
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SettingsHub(
    config: DownloadConfig,
    themeMode: ThemeMode,
    engineState: EngineState,
    appUpdateState: AppUpdateState,
    freeStorageGb: Double,
    hasStoragePermission: Boolean,
    totalPlaysCount: Int = 0,
    onSelectSection: (SettingsSection) -> Unit
) {
    ScreenTitle(
        title = stringResource(R.string.common_tab_settings),
        subtitle = stringResource(R.string.settings_hub_subtitle)
    )
    Spacer(Modifier.height(4.dp))

    val updateBadge = when (appUpdateState.phase) {
        AppUpdatePhase.UPDATE_AVAILABLE, AppUpdatePhase.READY_TO_INSTALL -> stringResource(R.string.settings_hub_update_badge_new)
        else -> null
    }

    val activeAddonsCount = (if (config.enableSponsorBlock) 1 else 0) +
        (if (config.enableAudioNormalization) 1 else 0)
    val addonsBadge = if (activeAddonsCount > 0) {
        stringResource(R.string.settings_hub_addons_active, activeAddonsCount)
    } else {
        stringResource(R.string.settings_hub_addons_optional)
    }

    // Tarjeta destacada de Complementos directamente en el hub principal de Ajustes
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onSelectSection(SettingsSection.ADDONS) },
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
        ),
        border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Extension,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.settings_hub_addons_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                    ) {
                        Text(
                            text = addonsBadge,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.settings_hub_addons_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    SettingsCategoryRow(
        title = stringResource(R.string.settings_hub_stats_title),
        subtitle = if (totalPlaysCount > 0) {
            stringResource(R.string.settings_hub_stats_subtitle_count, totalPlaysCount)
        } else {
            stringResource(R.string.settings_hub_stats_subtitle_empty)
        },
        icon = Icons.Rounded.BarChart,
        onClick = { onSelectSection(SettingsSection.STATS) }
    )

    val videoQualityShort = config.videoQuality.maxHeight?.let { "${it}p" }
        ?: stringResource(R.string.settings_downloads_quality_max_short)
    SettingsCategoryRow(
        title = stringResource(R.string.settings_hub_downloads_title),
        subtitle = stringResource(
            R.string.settings_hub_downloads_subtitle,
            config.audioFormat.extension.uppercase(),
            config.audioBitrate.kbps,
            videoQualityShort,
            config.workers
        ),
        icon = Icons.Rounded.Speed,
        onClick = { onSelectSection(SettingsSection.DOWNLOADS) }
    )

    SettingsCategoryRow(
        title = stringResource(R.string.settings_hub_storage_title),
        subtitle = stringResource(
            R.string.settings_hub_storage_subtitle,
            freeStorageGb,
            if (hasStoragePermission) {
                stringResource(R.string.settings_hub_storage_permission_active)
            } else {
                stringResource(R.string.settings_hub_storage_permission_pending)
            }
        ),
        icon = Icons.Rounded.Storage,
        accent = StatusSuccess,
        onClick = { onSelectSection(SettingsSection.STORAGE) }
    )

    SettingsCategoryRow(
        title = stringResource(R.string.settings_hub_updates_title),
        subtitle = stringResource(
            R.string.settings_hub_updates_subtitle,
            BuildConfig.VERSION_NAME,
            engineState.ytdlpVersion
        ),
        icon = Icons.Rounded.SystemUpdateAlt,
        badgeText = updateBadge,
        onClick = { onSelectSection(SettingsSection.UPDATES) }
    )

    SettingsCategoryRow(
        title = stringResource(R.string.settings_hub_appearance_title),
        subtitle = themeMode.localizedLabel(),
        icon = Icons.Rounded.Palette,
        accent = MaterialTheme.colorScheme.secondary,
        onClick = { onSelectSection(SettingsSection.APPEARANCE) }
    )

    SettingsCategoryRow(
        title = stringResource(R.string.settings_hub_about_title),
        subtitle = stringResource(R.string.settings_hub_about_subtitle, BuildConfig.VERSION_NAME),
        icon = Icons.Rounded.Info,
        accent = MaterialTheme.colorScheme.onSurfaceVariant,
        onClick = { onSelectSection(SettingsSection.ABOUT) }
    )
}

@Composable
private fun DownloadsSubScreen(
    config: DownloadConfig,
    onBack: () -> Unit,
    onUpdateConfig: ((DownloadConfig) -> DownloadConfig) -> Unit
) {
    SubScreenHeader(title = stringResource(R.string.settings_hub_downloads_title), onBack = onBack)

    val modeLabels = mapOf(
        MediaMode.AUDIO to stringResource(R.string.settings_downloads_mode_audio_only),
        MediaMode.VIDEO to stringResource(R.string.common_mode_video_mp4)
    )
    val maxQualityLabel = stringResource(R.string.common_quality_max)
    val workerLabels = mapOf(
        1 to stringResource(R.string.settings_downloads_workers_1),
        2 to stringResource(R.string.settings_downloads_workers_2),
        3 to stringResource(R.string.settings_downloads_workers_3),
        4 to stringResource(R.string.settings_downloads_workers_4)
    )

    SectionCard(
        title = stringResource(R.string.settings_downloads_defaults_title),
        icon = Icons.Rounded.Tune
    ) {
        Text(
            text = stringResource(R.string.settings_downloads_defaults_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(12.dp))

        Text(
            text = stringResource(R.string.settings_downloads_default_mode),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(6.dp))
        ChipRow(
            items = MediaMode.entries,
            selected = config.mode,
            labelOf = { modeLabels[it].orEmpty() },
            onSelect = { m -> onUpdateConfig { it.copy(mode = m) } }
        )

        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.settings_downloads_audio_format),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(6.dp))
        ChipRow(
            items = AudioFormat.entries,
            selected = config.audioFormat,
            labelOf = { it.extension.uppercase() },
            onSelect = { fmt -> onUpdateConfig { it.copy(audioFormat = fmt) } }
        )

        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.settings_downloads_audio_bitrate),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(6.dp))
        ChipRow(
            items = AudioBitrate.entries,
            selected = config.audioBitrate,
            labelOf = { "${it.kbps} kbps" },
            onSelect = { br -> onUpdateConfig { it.copy(audioBitrate = br) } }
        )

        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.settings_downloads_video_resolution),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(6.dp))
        ChipRow(
            items = VideoQuality.entries,
            selected = config.videoQuality,
            labelOf = { q -> q.maxHeight?.let { "${it}p" } ?: maxQualityLabel },
            onSelect = { q -> onUpdateConfig { it.copy(videoQuality = q) } }
        )
    }

    SectionCard(
        title = stringResource(R.string.settings_downloads_speed_title),
        icon = Icons.Rounded.Speed
    ) {
        StepSlider(
            title = stringResource(R.string.settings_downloads_workers_title),
            value = config.workers,
            valueRange = DownloadConfig.MIN_WORKERS..DownloadConfig.MAX_WORKERS,
            valueLabel = { w ->
                workerLabels[w] ?: workerLabels[4].orEmpty()
            },
            onValueChangeFinished = { w -> onUpdateConfig { it.copy(workers = w) } }
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = if (config.workers >= 4) {
                stringResource(R.string.settings_downloads_workers_warning_high)
            } else {
                stringResource(R.string.settings_downloads_workers_tip)
            },
            style = MaterialTheme.typography.bodySmall,
            color = if (config.workers >= 4) Color(0xFFF59E0B) else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    SectionCard(
        title = stringResource(R.string.settings_downloads_aux_title),
        icon = Icons.Rounded.Download
    ) {
        ToggleRow(
            title = stringResource(R.string.settings_downloads_subtitles_title),
            subtitle = stringResource(R.string.settings_downloads_subtitles_subtitle),
            checked = config.downloadSubtitles,
            onCheckedChange = { enabled -> onUpdateConfig { it.copy(downloadSubtitles = enabled) } }
        )
        ToggleRow(
            title = stringResource(R.string.settings_downloads_m3u8_title),
            subtitle = stringResource(R.string.settings_downloads_m3u8_subtitle),
            checked = config.generateM3u8ForAudio,
            onCheckedChange = { enabled -> onUpdateConfig { it.copy(generateM3u8ForAudio = enabled) } }
        )
    }
}

@Composable
private fun AddonsSubScreen(
    config: DownloadConfig,
    isScanningMissingCovers: Boolean,
    coverScanProgress: Pair<Int, Int>,
    onUpdateConfig: ((DownloadConfig) -> DownloadConfig) -> Unit,
    onScanMissingHdCovers: () -> Unit,
    isScanningMissingLyrics: Boolean = false,
    lyricsScanProgress: Pair<Int, Int> = 0 to 0,
    onScanMissingLyrics: () -> Unit = {},
    onBack: () -> Unit
) {
    SubScreenHeader(title = stringResource(R.string.settings_hub_addons_title), onBack = onBack)

    Text(
        text = stringResource(R.string.settings_addons_intro),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp)
    )

    SectionCard(
        title = stringResource(R.string.settings_addons_sponsorblock_title),
        icon = Icons.Rounded.Extension
    ) {
        ToggleRow(
            title = stringResource(R.string.settings_addons_sponsorblock_toggle_title),
            subtitle = stringResource(R.string.settings_addons_sponsorblock_toggle_subtitle),
            checked = config.enableSponsorBlock,
            onCheckedChange = { enabled -> onUpdateConfig { it.copy(enableSponsorBlock = enabled) } }
        )
    }

    SectionCard(
        title = stringResource(R.string.settings_addons_normalization_title),
        icon = Icons.Rounded.GraphicEq
    ) {
        ToggleRow(
            title = stringResource(R.string.settings_addons_normalization_toggle_title),
            subtitle = stringResource(R.string.settings_addons_normalization_toggle_subtitle),
            checked = config.enableAudioNormalization,
            onCheckedChange = { enabled -> onUpdateConfig { it.copy(enableAudioNormalization = enabled) } }
        )
    }

    SectionCard(
        title = stringResource(R.string.settings_addons_covers_title),
        icon = Icons.Rounded.Image
    ) {
        Text(
            text = stringResource(R.string.settings_addons_covers_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (isScanningMissingCovers) {
            Spacer(Modifier.height(10.dp))
            val (done, total) = coverScanProgress
            if (total > 0) {
                LinearProgressIndicator(
                    progress = { (done.toFloat() / total.toFloat()).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.settings_addons_scan_progress, done, total),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }
        Spacer(Modifier.height(12.dp))
        FilledTonalButton(
            onClick = onScanMissingHdCovers,
            enabled = !isScanningMissingCovers,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                if (isScanningMissingCovers) {
                    stringResource(R.string.settings_addons_covers_scanning)
                } else {
                    stringResource(R.string.settings_addons_covers_action)
                }
            )
        }
    }

    SectionCard(
        title = stringResource(R.string.settings_addons_lyrics_title),
        icon = Icons.Rounded.Lyrics
    ) {
        Text(
            text = stringResource(R.string.settings_addons_lyrics_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (isScanningMissingLyrics) {
            Spacer(Modifier.height(10.dp))
            val (done, total) = lyricsScanProgress
            if (total > 0) {
                LinearProgressIndicator(
                    progress = { (done.toFloat() / total.toFloat()).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.settings_addons_scan_progress, done, total),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }
        Spacer(Modifier.height(12.dp))
        FilledTonalButton(
            onClick = onScanMissingLyrics,
            enabled = !isScanningMissingLyrics,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                if (isScanningMissingLyrics) {
                    stringResource(R.string.settings_addons_lyrics_scanning)
                } else {
                    stringResource(R.string.settings_addons_lyrics_action)
                }
            )
        }
    }
}

@Composable
private fun StorageSubScreen(
    vaultRootPath: String,
    freeStorageGb: Double,
    cacheSizeBytes: Long,
    hasStoragePermission: Boolean,
    minMappedAudioDurationSec: Int,
    excludeNoisyFolders: Boolean,
    hiddenByNoiseShieldCount: Int,
    globalDuplicateCount: Int,
    globalDuplicateBytes: Long,
    isCleaningDuplicates: Boolean,
    semanticDuplicateGroups: List<SemanticDuplicateGroup>,
    isScanningSemanticDuplicates: Boolean,
    onScanSemanticDuplicates: () -> Unit,
    isRepairingMetadata: Boolean,
    onRepairCrossedMetadata: () -> Unit,
    onPreviewSemanticPath: (String) -> Unit,
    onDeleteSemanticPath: (String) -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    cloudSyncEnabled: Boolean,
    lastCloudSyncMillis: Long,
    isSyncingCloud: Boolean,
    cloudSyncLastError: String?,
    installedSigningSha1: String,
    onSyncGoogleDrive: () -> Unit,
    onDisconnectGoogleDrive: () -> Unit,
    onBack: () -> Unit,
    onRepairSplitVideos: () -> Unit,
    onClearCache: () -> Unit,
    onSetMinMappedAudioDurationSec: (Int) -> Unit,
    onSetExcludeNoisyFolders: (Boolean) -> Unit,
    onCleanGlobalDuplicates: () -> Unit,
    onRequestStoragePermission: () -> Unit,
    isCloudSyncSupported: Boolean = true
) {
    val durationShieldOptions = listOf(0, 15, 30, 60, 120)
    var confirmGlobalClean by remember { mutableStateOf(false) }
    val noFilterLabel = stringResource(R.string.settings_storage_no_filter)

    SubScreenHeader(title = stringResource(R.string.settings_hub_storage_title), onBack = onBack)

    SectionCard(
        title = stringResource(R.string.settings_storage_location_title),
        icon = Icons.Rounded.Storage,
        accent = StatusSuccess
    ) {
        Text(
            text = stringResource(R.string.settings_storage_root_folder),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = vaultRootPath,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(
                R.string.settings_storage_space_permission,
                freeStorageGb,
                if (hasStoragePermission) {
                    stringResource(R.string.settings_storage_permission_granted)
                } else {
                    stringResource(R.string.settings_storage_permission_pending)
                }
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (!hasStoragePermission) {
            Spacer(Modifier.height(12.dp))
            FilledTonalButton(
                onClick = onRequestStoragePermission,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.settings_storage_grant_permission))
            }
        }
    }

    SectionCard(
        title = stringResource(R.string.settings_storage_noise_title),
        icon = Icons.Rounded.Shield
    ) {
        Text(
            text = if (hiddenByNoiseShieldCount > 0) {
                stringResource(R.string.settings_storage_noise_hidden_count, hiddenByNoiseShieldCount)
            } else {
                stringResource(R.string.settings_storage_noise_default_desc)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.settings_storage_min_duration_title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(6.dp))
        ChipRow(
            items = durationShieldOptions,
            selected = durationShieldOptions.minByOrNull { kotlin.math.abs(it - minMappedAudioDurationSec) } ?: 30,
            labelOf = { if (it == 0) noFilterLabel else "≥ ${it}s" },
            onSelect = onSetMinMappedAudioDurationSec
        )
        Spacer(Modifier.height(8.dp))
        ToggleRow(
            title = stringResource(R.string.settings_storage_exclude_noisy_title),
            subtitle = stringResource(R.string.settings_storage_exclude_noisy_subtitle),
            checked = excludeNoisyFolders,
            onCheckedChange = onSetExcludeNoisyFolders
        )
    }

    SectionCard(
        title = stringResource(R.string.settings_storage_duplicates_title),
        icon = Icons.Rounded.CleaningServices
    ) {
        Text(
            text = if (globalDuplicateCount > 0) {
                stringResource(
                    R.string.settings_storage_duplicates_found,
                    globalDuplicateCount,
                    formatBytes(globalDuplicateBytes)
                )
            } else {
                stringResource(R.string.settings_storage_duplicates_none)
            },
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.settings_storage_duplicates_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (isCleaningDuplicates) {
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        if (globalDuplicateCount > 0 || isCleaningDuplicates) {
            Spacer(Modifier.height(12.dp))
            FilledTonalButton(
                onClick = { confirmGlobalClean = true },
                enabled = !isCleaningDuplicates && globalDuplicateCount > 0,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    if (isCleaningDuplicates) {
                        stringResource(R.string.settings_storage_duplicates_cleaning)
                    } else {
                        stringResource(R.string.settings_storage_duplicates_clean_action, globalDuplicateCount)
                    }
                )
            }
        }
    }

    SectionCard(
        title = stringResource(R.string.settings_storage_semantic_title),
        icon = Icons.Rounded.Search
    ) {
        Text(
            text = stringResource(R.string.settings_storage_semantic_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (isScanningSemanticDuplicates) {
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(12.dp))
        OutlinedButton(
            onClick = onScanSemanticDuplicates,
            enabled = !isScanningSemanticDuplicates,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                if (isScanningSemanticDuplicates) {
                    stringResource(R.string.settings_storage_semantic_scanning)
                } else {
                    stringResource(R.string.settings_storage_semantic_scan_action)
                }
            )
        }
        if (semanticDuplicateGroups.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                semanticDuplicateGroups.take(20).forEach { group ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = buildString {
                                    append(group.displayTitle)
                                    group.variantTag?.let { append(" ($it)") }
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            group.items.forEachIndexed { idx, candidate ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (idx == 0) {
                                                stringResource(
                                                    R.string.settings_storage_semantic_recommended,
                                                    candidate.folderName
                                                )
                                            } else {
                                                candidate.folderName
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (idx == 0) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (idx == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "${formatBytes(candidate.sizeBytes)} • ${candidate.filePath.substringAfterLast('/')}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                    IconButton(onClick = { onPreviewSemanticPath(candidate.filePath) }) {
                                        Icon(
                                            imageVector = Icons.Rounded.PlayArrow,
                                            contentDescription = stringResource(R.string.settings_storage_semantic_preview_cd),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    var confirmSemanticDelete by remember(candidate.filePath) { mutableStateOf(false) }
                                    IconButton(onClick = { confirmSemanticDelete = true }) {
                                        Icon(
                                            imageVector = Icons.Rounded.Delete,
                                            contentDescription = stringResource(R.string.settings_storage_semantic_delete_cd),
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                    if (confirmSemanticDelete) {
                                        AlertDialog(
                                            onDismissRequest = { confirmSemanticDelete = false },
                                            title = { Text(stringResource(R.string.common_action_delete)) },
                                            text = { Text(candidate.filePath.substringAfterLast('/')) },
                                            confirmButton = {
                                                TextButton(
                                                    onClick = {
                                                        confirmSemanticDelete = false
                                                        onDeleteSemanticPath(candidate.filePath)
                                                    }
                                                ) {
                                                    Text(
                                                        stringResource(R.string.common_action_delete),
                                                        color = MaterialTheme.colorScheme.error
                                                    )
                                                }
                                            },
                                            dismissButton = {
                                                TextButton(onClick = { confirmSemanticDelete = false }) {
                                                    Text(stringResource(R.string.common_action_cancel))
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
        }
    }

    SectionCard(
        title = stringResource(R.string.settings_storage_integrity_title),
        icon = Icons.Rounded.Shield
    ) {
        Text(
            text = stringResource(R.string.settings_storage_integrity_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (isRepairingMetadata) {
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(12.dp))
        OutlinedButton(
            onClick = onRepairCrossedMetadata,
            enabled = !isRepairingMetadata,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                if (isRepairingMetadata) {
                    stringResource(R.string.settings_storage_integrity_checking)
                } else {
                    stringResource(R.string.settings_storage_integrity_action)
                }
            )
        }
    }

    SectionCard(
        title = stringResource(R.string.settings_storage_backup_title),
        icon = Icons.Rounded.Storage
    ) {
        Text(
            text = stringResource(R.string.settings_storage_backup_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FilledTonalButton(
                onClick = onExportBackup,
                modifier = Modifier.weight(1f)
            ) {
                Text(stringResource(R.string.settings_storage_backup_export))
            }
            OutlinedButton(
                onClick = onImportBackup,
                modifier = Modifier.weight(1f)
            ) {
                Text(stringResource(R.string.settings_storage_backup_restore))
            }
        }
    }

    if (isCloudSyncSupported) {
        SectionCard(
            title = stringResource(R.string.settings_storage_cloud_title),
            icon = Icons.Rounded.CloudDone
        ) {
            val context = LocalContext.current
            val sha1CopiedMsg = stringResource(R.string.settings_storage_cloud_sha1_copied)
            var showDriveSetupInfo by remember(cloudSyncLastError) {
                mutableStateOf(!cloudSyncLastError.isNullOrBlank())
            }
            val lastSyncFormatted = remember(lastCloudSyncMillis) {
                if (lastCloudSyncMillis > 0L) {
                    val fmt = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault())
                    fmt.format(java.util.Date(lastCloudSyncMillis))
                } else {
                    null
                }
            }
            val syncStatusText = when {
                !cloudSyncEnabled && lastSyncFormatted == null ->
                    stringResource(R.string.settings_storage_cloud_status_unlinked)
                lastSyncFormatted != null ->
                    stringResource(R.string.settings_storage_cloud_status_synced, lastSyncFormatted)
                else ->
                    stringResource(R.string.settings_storage_cloud_status_connected)
            }
            Text(
                text = syncStatusText,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (cloudSyncEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.settings_storage_cloud_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!cloudSyncLastError.isNullOrBlank()) {
                Spacer(Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = cloudSyncLastError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
            if (isSyncingCloud) {
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onSyncGoogleDrive,
                    enabled = !isSyncingCloud,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Text(
                        when {
                            isSyncingCloud -> stringResource(R.string.settings_storage_cloud_syncing)
                            cloudSyncEnabled -> stringResource(R.string.settings_storage_cloud_sync_now)
                            else -> stringResource(R.string.settings_storage_cloud_connect_sync)
                        }
                    )
                }
                if (cloudSyncEnabled) {
                    OutlinedButton(
                        onClick = onDisconnectGoogleDrive,
                        enabled = !isSyncingCloud
                    ) {
                        Text(stringResource(R.string.settings_storage_cloud_disconnect))
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { showDriveSetupInfo = !showDriveSetupInfo }
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.settings_storage_cloud_tech_info_toggle),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Icon(
                    imageVector = if (showDriveSetupInfo) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (showDriveSetupInfo) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_storage_cloud_package_label, BuildConfig.APPLICATION_ID),
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (installedSigningSha1.isNotBlank()) {
                            Text(
                                text = stringResource(R.string.settings_storage_cloud_sha1_label, installedSigningSha1),
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("SHA-1 YtDw", installedSigningSha1))
                                    Toast.makeText(context, sha1CopiedMsg, Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.size(8.dp))
                                Text(stringResource(R.string.settings_storage_cloud_sha1_copy_action))
                            }
                        }
                        Text(
                            text = stringResource(R.string.settings_storage_cloud_console_reqs),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    SectionCard(
        title = stringResource(R.string.settings_storage_cache_title),
        icon = Icons.Rounded.CleaningServices
    ) {
        Text(
            text = stringResource(R.string.settings_storage_cache_size, formatBytes(cacheSizeBytes)),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.settings_storage_cache_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(12.dp))
        FilledTonalButton(
            onClick = onClearCache,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.settings_storage_cache_clear_action))
        }
    }

    SectionCard(
        title = stringResource(R.string.settings_storage_maintenance_title),
        icon = Icons.Rounded.Storage
    ) {
        Text(
            text = stringResource(R.string.settings_storage_maintenance_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(12.dp))
        OutlinedButton(
            onClick = onRepairSplitVideos,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.settings_storage_maintenance_action))
        }
    }

    if (confirmGlobalClean) {
        AlertDialog(
            onDismissRequest = { confirmGlobalClean = false },
            title = { Text(stringResource(R.string.settings_storage_clean_dialog_title), fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    stringResource(
                        R.string.settings_storage_clean_dialog_body,
                        globalDuplicateCount,
                        formatBytes(globalDuplicateBytes)
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmGlobalClean = false
                        onCleanGlobalDuplicates()
                    }
                ) { Text(stringResource(R.string.settings_storage_clean_dialog_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmGlobalClean = false }) { Text(stringResource(R.string.common_action_cancel)) }
            }
        )
    }
}

@Composable
private fun UpdatesSubScreen(
    engineState: EngineState,
    appUpdateState: AppUpdateState,
    githubRepo: String,
    includePrereleases: Boolean,
    onBack: () -> Unit,
    onCheckAppUpdate: () -> Unit,
    onDownloadAndInstallAppUpdate: () -> Unit,
    onInstallDownloadedApk: () -> Unit,
    onSaveGithubRepo: (String) -> Unit,
    onTogglePrereleases: (Boolean) -> Unit,
    onUpdateYtDlp: (nightly: Boolean) -> Unit
) {
    var showRepoDialog by remember { mutableStateOf(false) }
    var repoInput by remember(githubRepo) { mutableStateOf(githubRepo) }

    SubScreenHeader(title = stringResource(R.string.settings_hub_updates_title), onBack = onBack)

    SectionCard(
        title = stringResource(R.string.settings_updates_app_title),
        icon = Icons.Rounded.SystemUpdateAlt,
        trailing = {
            TextButton(onClick = { showRepoDialog = true }) {
                Text(stringResource(R.string.settings_updates_repo_button))
            }
        }
    ) {
        Text(
            text = stringResource(R.string.settings_updates_installed_version, BuildConfig.VERSION_NAME),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = stringResource(R.string.settings_updates_source, githubRepo),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (!appUpdateState.message.isNullOrBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = appUpdateState.message!!,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }

        if (appUpdateState.phase == AppUpdatePhase.CHECKING) {
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        if (appUpdateState.phase == AppUpdatePhase.DOWNLOADING) {
            Spacer(Modifier.height(10.dp))
            val pct = (appUpdateState.downloadProgress / 100f).coerceIn(0f, 1f)
            LinearProgressIndicator(
                progress = { pct },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape),
                strokeCap = StrokeCap.Round
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(
                    R.string.settings_updates_download_progress,
                    appUpdateState.downloadProgress.toInt(),
                    formatBytes(appUpdateState.downloadedBytes),
                    formatBytes(appUpdateState.totalBytes)
                ),
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        val release = appUpdateState.release
        if (release != null &&
            (appUpdateState.phase == AppUpdatePhase.UPDATE_AVAILABLE ||
                appUpdateState.phase == AppUpdatePhase.READY_TO_INSTALL)
        ) {
            if (release.releaseNotes.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = release.releaseNotes,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 6
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        when (appUpdateState.phase) {
            AppUpdatePhase.UPDATE_AVAILABLE -> {
                Button(
                    onClick = onDownloadAndInstallAppUpdate,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Text(stringResource(R.string.settings_updates_download_install, release?.tagName.orEmpty()))
                }
            }
            AppUpdatePhase.READY_TO_INSTALL -> {
                Button(
                    onClick = onInstallDownloadedApk,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = StatusSuccess)
                ) {
                    Text(stringResource(R.string.settings_updates_install_now))
                }
            }
            else -> {
                Button(
                    onClick = onCheckAppUpdate,
                    enabled = appUpdateState.phase != AppUpdatePhase.CHECKING &&
                        appUpdateState.phase != AppUpdatePhase.DOWNLOADING,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Text(stringResource(R.string.settings_updates_check_button))
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        ToggleRow(
            title = stringResource(R.string.settings_updates_prerelease_title),
            subtitle = stringResource(R.string.settings_updates_prerelease_subtitle),
            checked = includePrereleases,
            onCheckedChange = onTogglePrereleases
        )
    }

    SectionCard(
        title = stringResource(R.string.settings_updates_engine_title),
        icon = Icons.Rounded.Download,
        accent = StatusSuccess
    ) {
        Text(
            text = stringResource(R.string.settings_updates_ytdlp_version, engineState.ytdlpVersion),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = stringResource(
                R.string.settings_updates_ffmpeg_status,
                if (engineState.ffmpegReady) {
                    stringResource(R.string.settings_updates_ffmpeg_active)
                } else {
                    stringResource(R.string.settings_updates_ffmpeg_pending)
                }
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (!engineState.lastMessage.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = engineState.lastMessage!!,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
        if (engineState.phase == EnginePhase.UPDATING) {
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FilledTonalButton(
                onClick = { onUpdateYtDlp(false) },
                enabled = engineState.phase != EnginePhase.UPDATING,
                modifier = Modifier.weight(1f)
            ) {
                Text(stringResource(R.string.settings_updates_update_stable))
            }
            OutlinedButton(
                onClick = { onUpdateYtDlp(true) },
                enabled = engineState.phase != EnginePhase.UPDATING,
                modifier = Modifier.weight(1f)
            ) {
                Text(stringResource(R.string.settings_updates_update_nightly))
            }
        }
    }

    if (showRepoDialog) {
        AlertDialog(
            onDismissRequest = { showRepoDialog = false },
            title = { Text(stringResource(R.string.settings_updates_repo_dialog_title), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.settings_updates_repo_dialog_body),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedTextField(
                        value = repoInput,
                        onValueChange = { repoInput = it },
                        singleLine = true,
                        placeholder = { Text(stringResource(R.string.settings_updates_repo_placeholder)) }
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onSaveGithubRepo(repoInput)
                        showRepoDialog = false
                    }
                ) {
                    Text(stringResource(R.string.common_action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showRepoDialog = false }) { Text(stringResource(R.string.common_action_cancel)) }
            }
        )
    }
}

@Composable
private fun AppearanceSubScreen(
    themeMode: ThemeMode,
    appLanguage: AppLanguage = AppLanguage.SYSTEM,
    onAppLanguageChange: (AppLanguage) -> Unit = {},
    accentColorArgb: Int,
    backgroundStyle: BackgroundStyle,
    reduceAnimations: Boolean,
    useOriginalCoverAspect: Boolean,
    onBack: () -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    onAccentColorChange: (Int) -> Unit,
    onBackgroundStyleChange: (BackgroundStyle) -> Unit,
    onToggleReduceAnimations: (Boolean) -> Unit,
    onToggleUseOriginalCoverAspect: (Boolean) -> Unit
) {
    var showColorWheel by remember { mutableStateOf(false) }
    val languageLabels = AppLanguage.entries.associateWith { it.localizedLabel() }

    SubScreenHeader(title = stringResource(R.string.settings_hub_appearance_title), onBack = onBack)

    // Selector de idioma de la interfaz
    SectionCard(
        title = stringResource(R.string.common_lang_section_title),
        icon = Icons.Rounded.Language
    ) {
        Text(
            text = stringResource(R.string.common_lang_section_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(12.dp))
        ChipRow(
            items = AppLanguage.entries,
            selected = appLanguage,
            labelOf = { languageLabels[it].orEmpty() },
            onSelect = onAppLanguageChange
        )
    }

    // Color de acento personalizable: presets OLED curados + esfera HSV interactiva
    SectionCard(
        title = stringResource(R.string.settings_appearance_accent_title),
        icon = Icons.Rounded.Palette,
        trailing = if (accentColorArgb != AccentPalette.DEFAULT_ACCENT_ARGB) {
            {
                TextButton(onClick = { onAccentColorChange(AccentPalette.DEFAULT_ACCENT_ARGB) }) {
                    Text(stringResource(R.string.common_action_reset))
                }
            }
        } else null
    ) {
        Text(
            text = stringResource(R.string.settings_appearance_accent_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            for (preset in AccentPalette.presets) {
                val selected = preset.argb == accentColorArgb
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.clickable { onAccentColorChange(preset.argb) }
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(preset.argb))
                            .border(
                                width = if (selected) 2.5.dp else 1.dp,
                                color = if (selected) Color.White else Color.White.copy(alpha = 0.25f),
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(Color.White)
                            )
                        }
                    }
                    Text(
                        text = preset.localizedName(),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        OutlinedButton(
            onClick = { showColorWheel = !showColorWheel },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                if (showColorWheel) {
                    stringResource(R.string.settings_appearance_hide_color_wheel)
                } else {
                    stringResource(R.string.settings_appearance_show_color_wheel)
                }
            )
        }

        if (showColorWheel) {
            Spacer(Modifier.height(14.dp))
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ColorWheelPicker(
                    selectedColorArgb = accentColorArgb,
                    onColorSelected = onAccentColorChange,
                    wheelSize = 196.dp
                )
                Text(
                    text = stringResource(R.string.settings_appearance_color_wheel_hint),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    // Estilo del fondo animado (con vista previa en vivo)
    SectionCard(
        title = stringResource(R.string.settings_appearance_bg_title),
        icon = Icons.Rounded.AutoAwesome
    ) {
        val styleRows = BackgroundStyle.entries.chunked(2)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (row in styleRows) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    for (style in row) {
                        val selected = style == backgroundStyle
                        Card(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onBackgroundStyleChange(style) },
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            ),
                            border = BorderStroke(
                                width = if (selected) 1.8.dp else 1.dp,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                }
                            )
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(68.dp)
                                        .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                                ) {
                                    ReactiveOledBackground(
                                        selectedTabIndex = 0,
                                        isActivityActive = selected,
                                        reduceAnimations = reduceAnimations,
                                        paused = !selected,
                                        backgroundStyle = style,
                                        modifier = Modifier.fillMaxSize()
                                    ) {}
                                }
                                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                    Text(
                                        text = style.localizedLabel(),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = style.localizedSubtitle(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    SectionCard(
        title = stringResource(R.string.settings_appearance_motion_title),
        icon = Icons.Rounded.AutoAwesome
    ) {
        ToggleRow(
            title = stringResource(R.string.settings_appearance_reduce_animations_title),
            subtitle = stringResource(R.string.settings_appearance_reduce_animations_subtitle),
            checked = reduceAnimations,
            onCheckedChange = onToggleReduceAnimations
        )
        ToggleRow(
            title = stringResource(R.string.settings_appearance_original_cover_title),
            subtitle = stringResource(R.string.settings_appearance_original_cover_subtitle),
            checked = useOriginalCoverAspect,
            onCheckedChange = onToggleUseOriginalCoverAspect
        )
    }

    val descriptions = mapOf(
        ThemeMode.OLED_DARK to stringResource(R.string.settings_appearance_theme_oled_desc),
        ThemeMode.LIGHT to stringResource(R.string.settings_appearance_theme_light_desc),
        ThemeMode.DYNAMIC to stringResource(R.string.settings_appearance_theme_dynamic_desc)
    )

    for (mode in ThemeMode.entries) {
        val selected = mode == themeMode
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onThemeChange(mode) },
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(
                containerColor = if (selected) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainer
                }
            ),
            border = BorderStroke(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                }
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = mode.localizedLabel(),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = descriptions[mode].orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = stringResource(R.string.settings_appearance_selected_cd),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun AboutSubScreen(
    githubRepo: String,
    engineVersion: String,
    changelogCount: Int,
    onOpenChangelogs: () -> Unit,
    onExportDiagnostics: () -> Unit = {},
    onClearDiagnostics: () -> Unit = {},
    onBack: () -> Unit
) {
    var confirmClearDiagnostics by remember { mutableStateOf(false) }

    SubScreenHeader(title = stringResource(R.string.settings_hub_about_title), onBack = onBack)

    SectionCard(
        title = "YtDw",
        icon = Icons.Rounded.Info,
        trailing = {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
            ) {
                Text(
                    text = "Made by Cesahz",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    ) {
        Text(
            text = stringResource(R.string.settings_about_version, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.settings_about_description),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.settings_about_engine, engineVersion),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = stringResource(R.string.settings_about_license),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = stringResource(R.string.settings_about_repo, githubRepo),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    SettingsCategoryRow(
        title = stringResource(R.string.settings_about_changelogs_title),
        subtitle = when (changelogCount) {
            0 -> stringResource(R.string.settings_about_changelogs_empty)
            1 -> stringResource(R.string.settings_about_changelogs_one)
            else -> stringResource(R.string.settings_about_changelogs_many, changelogCount)
        },
        icon = Icons.Rounded.History,
        onClick = onOpenChangelogs
    )

    SectionCard(
        title = stringResource(R.string.settings_about_diagnostics_title),
        icon = Icons.Rounded.BugReport,
        accent = MaterialTheme.colorScheme.secondary
    ) {
        Text(
            text = stringResource(R.string.settings_about_diagnostics_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(12.dp))
        FilledTonalButton(
            onClick = onExportDiagnostics,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.settings_about_diagnostics_export))
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = { confirmClearDiagnostics = true },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.settings_about_diagnostics_clear))
        }
    }

    if (confirmClearDiagnostics) {
        AlertDialog(
            onDismissRequest = { confirmClearDiagnostics = false },
            title = { Text(stringResource(R.string.settings_about_diagnostics_dialog_title), fontWeight = FontWeight.Bold) },
            text = {
                Text(stringResource(R.string.settings_about_diagnostics_dialog_body))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClearDiagnostics = false
                        onClearDiagnostics()
                    }
                ) {
                    Text(stringResource(R.string.settings_about_diagnostics_dialog_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearDiagnostics = false }) {
                    Text(stringResource(R.string.common_action_cancel))
                }
            }
        )
    }
}

@Composable
private fun ChangelogsSubScreen(
    changelogs: List<ChangelogEntry>,
    installedVersion: String,
    onBack: () -> Unit
) {
    SubScreenHeader(title = stringResource(R.string.settings_about_changelogs_title), onBack = onBack)

    if (changelogs.isEmpty()) {
        EmptyState(
            icon = Icons.Rounded.History,
            title = stringResource(R.string.settings_changelogs_empty_title),
            text = stringResource(R.string.settings_changelogs_empty_text)
        )
        return
    }

    changelogs.forEachIndexed { index, entry ->
        val isInstalled = entry.versionTag.equals(installedVersion, ignoreCase = true)
        var expanded by remember(entry.versionTag) { mutableStateOf(index == 0 || isInstalled) }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize()
                .clickable { expanded = !expanded },
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = BorderStroke(
                width = if (isInstalled) 1.2.dp else 1.dp,
                color = if (isInstalled) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                } else {
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                }
            )
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                        ) {
                            Text(
                                text = entry.versionTag,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        if (isInstalled) {
                            Surface(
                                shape = CircleShape,
                                color = StatusSuccess.copy(alpha = 0.18f)
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_changelogs_installed_badge),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = StatusSuccess,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (expanded) {
                            stringResource(R.string.settings_changelogs_collapse_cd)
                        } else {
                            stringResource(R.string.settings_changelogs_expand_cd)
                        },
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (entry.summary.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = entry.summary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = if (expanded) Int.MAX_VALUE else 2
                    )
                }

                if (expanded && entry.sections.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        for (sec in entry.sections) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = sec.heading,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                for (item in sec.items) {
                                    Text(
                                        text = "• $item",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
