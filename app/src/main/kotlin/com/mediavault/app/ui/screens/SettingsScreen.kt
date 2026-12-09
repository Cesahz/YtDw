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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.mediavault.app.BuildConfig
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
import com.mediavault.app.ui.theme.StatusSuccess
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
    onRequestStoragePermission: () -> Unit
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
                    onRequestStoragePermission = onRequestStoragePermission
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
        title = "Ajustes",
        subtitle = "Configuración general de YtDw"
    )
    Spacer(Modifier.height(4.dp))

    val updateBadge = when (appUpdateState.phase) {
        AppUpdatePhase.UPDATE_AVAILABLE, AppUpdatePhase.READY_TO_INSTALL -> "Nueva"
        else -> null
    }

    val activeAddonsCount = (if (config.enableSponsorBlock) 1 else 0) +
        (if (config.enableAudioNormalization) 1 else 0)
    val addonsBadge = if (activeAddonsCount > 0) "$activeAddonsCount activo(s)" else "Opcional"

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
                        text = "Complementos",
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
                    text = "SponsorBlock • Normalización • Portadas HD • Letras",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    SettingsCategoryRow(
        title = "Estadísticas de escucha",
        subtitle = if (totalPlaysCount > 0) {
            "$totalPlaysCount reproducción(es) • Tu historial de por vida"
        } else {
            "Tu historial personal local por semana, mes, año o de por vida"
        },
        icon = Icons.Rounded.BarChart,
        onClick = { onSelectSection(SettingsSection.STATS) }
    )

    val videoQualityShort = config.videoQuality.maxHeight?.let { "${it}p" } ?: "Máx"
    SettingsCategoryRow(
        title = "Descargas",
        subtitle = "${config.audioFormat.extension.uppercase()} ${config.audioBitrate.kbps}k • $videoQualityShort MP4 • ${config.workers} sim.",
        icon = Icons.Rounded.Speed,
        onClick = { onSelectSection(SettingsSection.DOWNLOADS) }
    )

    SettingsCategoryRow(
        title = "Almacenamiento",
        subtitle = "%.1f GB libres • %s".format(
            freeStorageGb,
            if (hasStoragePermission) "Acceso activo" else "Permiso pendiente"
        ),
        icon = Icons.Rounded.Storage,
        accent = StatusSuccess,
        onClick = { onSelectSection(SettingsSection.STORAGE) }
    )

    SettingsCategoryRow(
        title = "Actualizaciones",
        subtitle = "YtDw v${BuildConfig.VERSION_NAME} • Motor ${engineState.ytdlpVersion}",
        icon = Icons.Rounded.SystemUpdateAlt,
        badgeText = updateBadge,
        onClick = { onSelectSection(SettingsSection.UPDATES) }
    )

    SettingsCategoryRow(
        title = "Apariencia",
        subtitle = themeMode.label,
        icon = Icons.Rounded.Palette,
        accent = MaterialTheme.colorScheme.secondary,
        onClick = { onSelectSection(SettingsSection.APPEARANCE) }
    )

    SettingsCategoryRow(
        title = "Acerca de YtDw",
        subtitle = "Versión ${BuildConfig.VERSION_NAME} • Historial de cambios",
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
    SubScreenHeader(title = "Descargas", onBack = onBack)

    SectionCard(
        title = "Calidad y formato predeterminados",
        icon = Icons.Rounded.Tune
    ) {
        Text(
            text = "Se aplican de forma global en enlaces, buscador y descargas rápidas.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(12.dp))

        Text(
            text = "Modo predeterminado",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(6.dp))
        ChipRow(
            items = MediaMode.entries,
            selected = config.mode,
            labelOf = { if (it == MediaMode.AUDIO) "Solo Audio" else "Video MP4" },
            onSelect = { m -> onUpdateConfig { it.copy(mode = m) } }
        )

        Spacer(Modifier.height(12.dp))
        Text(
            text = "Formato de audio",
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
            text = "Calidad de audio",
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
            text = "Resolución de video MP4",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(6.dp))
        ChipRow(
            items = VideoQuality.entries,
            selected = config.videoQuality,
            labelOf = { q -> q.maxHeight?.let { "${it}p" } ?: "Máxima" },
            onSelect = { q -> onUpdateConfig { it.copy(videoQuality = q) } }
        )
    }

    SectionCard(
        title = "Velocidad y cola",
        icon = Icons.Rounded.Speed
    ) {
        StepSlider(
            title = "Descargas simultáneas",
            value = config.workers,
            valueRange = DownloadConfig.MIN_WORKERS..DownloadConfig.MAX_WORKERS,
            valueLabel = { w ->
                when (w) {
                    1 -> "1 (Estándar)"
                    2 -> "2 (Equilibrado)"
                    3 -> "3 (Rápido)"
                    else -> "4 (Máximo)"
                }
            },
            onValueChangeFinished = { w -> onUpdateConfig { it.copy(workers = w) } }
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = if (config.workers >= 4) {
                "Aviso: 4 descargas a la vez aumentan el uso de RAM/temperatura y el riesgo de bloqueos temporales (HTTP 429/403) en playlists grandes. Recomendado: 2–3."
            } else {
                "Recomendado: 2–3 para máxima velocidad estable. Subir a 4 puede aumentar temperatura, RAM y límites temporales de YouTube en playlists largas."
            },
            style = MaterialTheme.typography.bodySmall,
            color = if (config.workers >= 4) Color(0xFFF59E0B) else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    SectionCard(
        title = "Archivos auxiliares",
        icon = Icons.Rounded.Download
    ) {
        ToggleRow(
            title = "Descargar subtítulos (es/en)",
            subtitle = "Guarda archivos .srt junto a los videos",
            checked = config.downloadSubtitles,
            onCheckedChange = { enabled -> onUpdateConfig { it.copy(downloadSubtitles = enabled) } }
        )
        ToggleRow(
            title = "Generar playlist.m3u8 en audio",
            subtitle = "Crea listas compatibles con reproductores externos",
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
    SubScreenHeader(title = "Complementos", onBack = onBack)

    Text(
        text = "Funciones avanzadas opcionales (desactivadas por defecto para mantener YtDw liviano y rápido). Activa solo lo que necesites.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp)
    )

    SectionCard(
        title = "SponsorBlock (YouTube)",
        icon = Icons.Rounded.Extension
    ) {
        ToggleRow(
            title = "Omitir intros, patrocinios y partes no musicales",
            subtitle = "Recorta automáticamente segmentos de patrocinadores, intros vacías y promos al descargar desde YouTube.",
            checked = config.enableSponsorBlock,
            onCheckedChange = { enabled -> onUpdateConfig { it.copy(enableSponsorBlock = enabled) } }
        )
    }

    SectionCard(
        title = "Normalización de volumen",
        icon = Icons.Rounded.GraphicEq
    ) {
        ToggleRow(
            title = "Nivelar volumen de canciones al descargar",
            subtitle = "Equilibra pistas antiguas y recientes para escuchar playlists sin saltos bruscos de volumen (toma unos instantes extra al finalizar).",
            checked = config.enableAudioNormalization,
            onCheckedChange = { enabled -> onUpdateConfig { it.copy(enableAudioNormalization = enabled) } }
        )
    }

    SectionCard(
        title = "Escáner de portadas HD bajo demanda",
        icon = Icons.Rounded.Image
    ) {
        Text(
            text = "Busca carátulas cuadradas en alta resolución (600×600) únicamente para las canciones locales de tu Bóveda que no tienen portada, sin tocar tus portadas existentes.",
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
                    text = "Analizando $done de $total pista(s)...",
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
            Text(if (isScanningMissingCovers) "Buscando portadas HD..." else "Buscar portadas faltantes en Bóveda")
        }
    }

    SectionCard(
        title = "Escáner de letras bajo demanda",
        icon = Icons.Rounded.Lyrics
    ) {
        Text(
            text = "Busca letras sincronizadas únicamente para las canciones de tu Bóveda que aún no tienen letra guardada, aplicando verificación estricta por artista y duración.",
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
                    text = "Analizando $done de $total pista(s)...",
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
            Text(if (isScanningMissingLyrics) "Buscando letras..." else "Buscar letras faltantes en Bóveda")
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
    onRequestStoragePermission: () -> Unit
) {
    val durationShieldOptions = listOf(0, 15, 30, 60, 120)
    var confirmGlobalClean by remember { mutableStateOf(false) }

    SubScreenHeader(title = "Almacenamiento", onBack = onBack)

    SectionCard(
        title = "Ubicación de la bóveda",
        icon = Icons.Rounded.Storage,
        accent = StatusSuccess
    ) {
        Text(
            text = "Carpeta raíz",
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
            text = "Espacio libre: %.1f GB • Permiso: %s".format(
                freeStorageGb,
                if (hasStoragePermission) "Concedido" else "Pendiente"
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
                Text("Conceder permiso de almacenamiento")
            }
        }
    }

    SectionCard(
        title = "Filtro permanente de carpetas locales",
        icon = Icons.Rounded.Shield
    ) {
        Text(
            text = if (hiddenByNoiseShieldCount > 0) {
                "$hiddenByNoiseShieldCount audio(s) corto(s) filtrado(s) actualmente en tus carpetas vinculadas."
            } else {
                "Configuración global predeterminada para ocultar notas de voz, tonos y audios basura al vincular o importar carpetas."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = "Duración mínima predeterminada de audio",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(6.dp))
        ChipRow(
            items = durationShieldOptions,
            selected = durationShieldOptions.minByOrNull { kotlin.math.abs(it - minMappedAudioDurationSec) } ?: 30,
            labelOf = { if (it == 0) "Sin filtro" else "≥ ${it}s" },
            onSelect = onSetMinMappedAudioDurationSec
        )
        Spacer(Modifier.height(8.dp))
        ToggleRow(
            title = "Omitir carpetas ruidosas",
            subtitle = "Ignora WhatsApp Audio, Notifications, Ringtones y Recordings",
            checked = excludeNoisyFolders,
            onCheckedChange = onSetExcludeNoisyFolders
        )
    }

    SectionCard(
        title = "Duplicados en tu Bóveda",
        icon = Icons.Rounded.CleaningServices
    ) {
        Text(
            text = if (globalDuplicateCount > 0) {
                "$globalDuplicateCount copia(s) duplicada(s) detectada(s) (${formatBytes(globalDuplicateBytes)})"
            } else {
                "Sin copias duplicadas detectadas"
            },
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Detecta archivos byte-a-byte idénticos y borra únicamente las copias repetidas conservando siempre un original intacto.",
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
                        "Limpiando duplicados..."
                    } else {
                        "Limpiar $globalDuplicateCount duplicado(s) sin riesgo"
                    }
                )
            }
        }
    }

    SectionCard(
        title = "Canciones similares (distinta calidad o formato)",
        icon = Icons.Rounded.Search
    ) {
        Text(
            text = "Escáner bajo demanda que compara título limpio, artista, variante y duración (±2,5 s) para encontrar copias repetidas en distinto formato o bitrate.",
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
                if (isScanningSemanticDuplicates) "Analizando biblioteca..."
                else "Buscar canciones similares"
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
                                                "${candidate.folderName} • Recomendado"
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
                                            contentDescription = "Preescuchar",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    IconButton(onClick = { onDeleteSemanticPath(candidate.filePath) }) {
                                        Icon(
                                            imageVector = Icons.Rounded.Delete,
                                            contentDescription = "Eliminar copia similar",
                                            tint = MaterialTheme.colorScheme.error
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
        title = "Integridad de nombres y portadas",
        icon = Icons.Rounded.Shield
    ) {
        Text(
            text = "Verifica que cada canción de la Bóveda muestre el nombre y la portada que corresponden a su archivo real en disco, restaurando cualquier cruce heredado de descargas paralelas sin tocar tus portadas personalizadas.",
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
                if (isRepairingMetadata) "Verificando integridad..."
                else "Reparar nombres y portadas cruzadas"
            )
        }
    }

    SectionCard(
        title = "Respaldo portable (.ytdw-backup)",
        icon = Icons.Rounded.Storage
    ) {
        Text(
            text = "Exporta o restaura tus playlists virtuales, orden manual, favoritas, estadísticas de escucha, metadatos, letras cacheadas, carpetas vinculadas y apariencia en un solo archivo ligero.",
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
                Text("Exportar respaldo")
            }
            OutlinedButton(
                onClick = onImportBackup,
                modifier = Modifier.weight(1f)
            ) {
                Text("Restaurar")
            }
        }
    }

    SectionCard(
        title = "Nube privada (Google Drive)",
        icon = Icons.Rounded.CloudDone
    ) {
        val context = LocalContext.current
        var showDriveSetupInfo by remember(cloudSyncLastError) {
            mutableStateOf(!cloudSyncLastError.isNullOrBlank())
        }
        val syncStatusText = remember(cloudSyncEnabled, lastCloudSyncMillis) {
            when {
                !cloudSyncEnabled && lastCloudSyncMillis <= 0L -> "Sin vincular (100 % opcional)"
                lastCloudSyncMillis > 0L -> {
                    val fmt = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault())
                    "Conectado • Última sincronización: ${fmt.format(java.util.Date(lastCloudSyncMillis))}"
                }
                else -> "Conectado"
            }
        }
        Text(
            text = syncStatusText,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = if (cloudSyncEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Usa el almacenamiento privado oculto para aplicaciones de tu Google Drive (invisible en Mi unidad, sin servidores externos). Fusiona playlists, estadísticas, metadatos y letras sin borrar nada. Totalmente aislado de YouTube.",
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
                        isSyncingCloud -> "Sincronizando..."
                        cloudSyncEnabled -> "Sincronizar ahora"
                        else -> "Conectar y sincronizar"
                    }
                )
            }
            if (cloudSyncEnabled) {
                OutlinedButton(
                    onClick = onDisconnectGoogleDrive,
                    enabled = !isSyncingCloud
                ) {
                    Text("Desconectar")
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
                text = "Información técnica para compilaciones propias",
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
                        text = "Paquete Android: ${BuildConfig.APPLICATION_ID}",
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (installedSigningSha1.isNotBlank()) {
                        Text(
                            text = "SHA-1 instalado:\n$installedSigningSha1",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("SHA-1 YtDw", installedSigningSha1))
                                Toast.makeText(context, "Huella SHA-1 copiada", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.size(8.dp))
                            Text("Copiar SHA-1 instalado")
                        }
                    }
                    Text(
                        text = "Requisitos en Google Cloud Console (costo \$0): 1) Habilitar Google Drive API, 2) Crear cliente OAuth Android con este paquete y SHA-1, 3) Agregar tu Gmail en Usuarios de prueba (o publicar la app con scope drive.appdata).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    SectionCard(
        title = "Caché y residuos",
        icon = Icons.Rounded.CleaningServices
    ) {
        Text(
            text = "Espacio en temporales y actualizaciones: ${formatBytes(cacheSizeBytes)}",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Elimina archivos temporales (.tmp), instaladores antiguos y caché de portadas en memoria.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(12.dp))
        FilledTonalButton(
            onClick = onClearCache,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Limpiar caché y temporales")
        }
    }

    SectionCard(
        title = "Mantenimiento",
        icon = Icons.Rounded.Storage
    ) {
        Text(
            text = "Une automáticamente pistas separadas que hayan quedado incompletas tras un corte de red.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(12.dp))
        OutlinedButton(
            onClick = onRepairSplitVideos,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Reparar archivos incompletos")
        }
    }

    if (confirmGlobalClean) {
        AlertDialog(
            onDismissRequest = { confirmGlobalClean = false },
            title = { Text("Limpiar duplicados sin riesgo", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Se eliminarán únicamente las $globalDuplicateCount copia(s) redundante(s) (${formatBytes(globalDuplicateBytes)}). " +
                        "Cada canción conservará intacto su archivo original y tus playlists se actualizarán automáticamente."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmGlobalClean = false
                        onCleanGlobalDuplicates()
                    }
                ) { Text("Limpiar ahora") }
            },
            dismissButton = {
                TextButton(onClick = { confirmGlobalClean = false }) { Text("Cancelar") }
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

    SubScreenHeader(title = "Actualizaciones", onBack = onBack)

    SectionCard(
        title = "Aplicación YtDw",
        icon = Icons.Rounded.SystemUpdateAlt,
        trailing = {
            TextButton(onClick = { showRepoDialog = true }) {
                Text("Repositorio")
            }
        }
    ) {
        Text(
            text = "Versión instalada: v${BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = "Origen: github.com/$githubRepo",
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
                text = "${appUpdateState.downloadProgress.toInt()}% • ${formatBytes(appUpdateState.downloadedBytes)} / ${formatBytes(appUpdateState.totalBytes)}",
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
                    Text("Descargar e instalar ${release?.tagName.orEmpty()}")
                }
            }
            AppUpdatePhase.READY_TO_INSTALL -> {
                Button(
                    onClick = onInstallDownloadedApk,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = StatusSuccess)
                ) {
                    Text("Instalar actualización ahora")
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
                    Text("Buscar actualización")
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        ToggleRow(
            title = "Incluir versiones preliminares",
            subtitle = "Recibir lanzamientos beta y alpha",
            checked = includePrereleases,
            onCheckedChange = onTogglePrereleases
        )
    }

    SectionCard(
        title = "Motor de descargas",
        icon = Icons.Rounded.Download,
        accent = StatusSuccess
    ) {
        Text(
            text = "Versión yt-dlp: ${engineState.ytdlpVersion}",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = "FFmpeg: ${if (engineState.ffmpegReady) "Activo" else "Pendiente"}",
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
                Text("Actualizar Estable")
            }
            OutlinedButton(
                onClick = { onUpdateYtDlp(true) },
                enabled = engineState.phase != EnginePhase.UPDATING,
                modifier = Modifier.weight(1f)
            ) {
                Text("Canal diario")
            }
        }
    }

    if (showRepoDialog) {
        AlertDialog(
            onDismissRequest = { showRepoDialog = false },
            title = { Text("Repositorio de actualizaciones", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Indica el repositorio de GitHub donde se publican los releases firmados.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedTextField(
                        value = repoInput,
                        onValueChange = { repoInput = it },
                        singleLine = true,
                        placeholder = { Text("usuario/YtDw") }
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
                    Text("Guardar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRepoDialog = false }) { Text("Cancelar") }
            }
        )
    }
}

@Composable
private fun AppearanceSubScreen(
    themeMode: ThemeMode,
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

    SubScreenHeader(title = "Apariencia", onBack = onBack)

    // Color de acento personalizable: presets OLED curados + esfera HSV interactiva
    SectionCard(
        title = "Color de acento",
        icon = Icons.Rounded.Palette,
        trailing = if (accentColorArgb != AccentPalette.DEFAULT_ACCENT_ARGB) {
            {
                TextButton(onClick = { onAccentColorChange(AccentPalette.DEFAULT_ACCENT_ARGB) }) {
                    Text("Restablecer")
                }
            }
        } else null
    ) {
        Text(
            text = "Elige un color predeterminado o ajusta el tono libremente en la esfera.",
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
                        text = preset.name,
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
            Text(if (showColorWheel) "Ocultar esfera de color" else "Personalizar con esfera de color")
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
                    text = "Desliza sobre la esfera para ajustar el acento en tiempo real",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    // Estilo del fondo animado (con vista previa en vivo)
    SectionCard(
        title = "Estilo de fondo",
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
                                        isActivityActive = true,
                                        reduceAnimations = reduceAnimations,
                                        backgroundStyle = style,
                                        modifier = Modifier.fillMaxSize()
                                    ) {}
                                }
                                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                    Text(
                                        text = style.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = style.subtitle,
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
        title = "Movimiento y rendimiento",
        icon = Icons.Rounded.AutoAwesome
    ) {
        ToggleRow(
            title = "Reducir animaciones",
            subtitle = "Desactiva los efectos de fondo animados para ahorrar batería",
            checked = reduceAnimations,
            onCheckedChange = onToggleReduceAnimations
        )
        ToggleRow(
            title = "Portada original sin recorte",
            subtitle = "Muestra la carátula o miniatura completa en su proporción original dentro del reproductor",
            checked = useOriginalCoverAspect,
            onCheckedChange = onToggleUseOriginalCoverAspect
        )
    }

    val descriptions = mapOf(
        ThemeMode.OLED_DARK to "Negro puro de alto contraste que ahorra batería en pantallas OLED",
        ThemeMode.LIGHT to "Superficies claras adaptadas a tu color de acento",
        ThemeMode.DYNAMIC to "Colores adaptados al fondo de pantalla del sistema"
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
                        text = mode.label,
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
                        contentDescription = "Seleccionado",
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

    SubScreenHeader(title = "Acerca de YtDw", onBack = onBack)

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
            text = "Versión ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Gestor local de descargas y reproductor nativo de audio y video con interfaz Material 3, recorte de clips, búsqueda integrada, protección contra duplicados y actualizaciones firmadas desde GitHub Releases.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "Motor: yt-dlp $engineVersion • FFmpeg integrado",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = "Licencia: GNU GPLv3 (código abierto)",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = "Repositorio: github.com/$githubRepo",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    SettingsCategoryRow(
        title = "Historial de cambios",
        subtitle = when (changelogCount) {
            0 -> "Consultar novedades por versión"
            1 -> "1 versión documentada sin conexión"
            else -> "$changelogCount versiones documentadas sin conexión"
        },
        icon = Icons.Rounded.History,
        onClick = onOpenChangelogs
    )

    SectionCard(
        title = "Diagnóstico técnico",
        icon = Icons.Rounded.BugReport,
        accent = MaterialTheme.colorScheme.secondary
    ) {
        Text(
            text = "Registro rotativo local (máx. 200 eventos, etiquetados por versión y sin datos personales).",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(12.dp))
        FilledTonalButton(
            onClick = onExportDiagnostics,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Exportar reporte de diagnóstico")
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = { confirmClearDiagnostics = true },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Limpiar registro")
        }
    }

    if (confirmClearDiagnostics) {
        AlertDialog(
            onDismissRequest = { confirmClearDiagnostics = false },
            title = { Text("Limpiar registro de diagnóstico", fontWeight = FontWeight.Bold) },
            text = {
                Text("Se borrarán los errores técnicos guardados localmente. Tus descargas, playlists y ajustes no se verán afectados.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClearDiagnostics = false
                        onClearDiagnostics()
                    }
                ) {
                    Text("Limpiar")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearDiagnostics = false }) {
                    Text("Cancelar")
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
    SubScreenHeader(title = "Historial de cambios", onBack = onBack)

    if (changelogs.isEmpty()) {
        EmptyState(
            icon = Icons.Rounded.History,
            title = "Sin registros disponibles",
            text = "Las notas de versión se incluirán automáticamente al compilar los lanzamientos."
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
                                    text = "Instalada",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = StatusSuccess,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (expanded) "Contraer" else "Expandir",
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
