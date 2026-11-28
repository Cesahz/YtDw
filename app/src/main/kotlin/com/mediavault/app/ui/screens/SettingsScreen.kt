package com.mediavault.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.mediavault.app.BuildConfig
import com.mediavault.app.data.ThemeMode
import com.mediavault.app.engine.EnginePhase
import com.mediavault.app.engine.EngineState
import com.mediavault.app.ui.SettingsSection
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
import com.mediavault.core.model.DownloadConfig

@Composable
fun SettingsScreen(
    section: SettingsSection,
    config: DownloadConfig,
    themeMode: ThemeMode,
    reactiveBackground: Boolean = true,
    engineState: EngineState,
    appUpdateState: AppUpdateState,
    githubRepo: String,
    includePrereleases: Boolean,
    vaultRootPath: String,
    freeStorageGb: Double,
    cacheSizeBytes: Long = 0L,
    hasStoragePermission: Boolean,
    onSelectSection: (SettingsSection) -> Unit,
    onUpdateConfig: ((DownloadConfig) -> DownloadConfig) -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    onToggleReactiveBackground: (Boolean) -> Unit = {},
    onCheckAppUpdate: () -> Unit,
    onDownloadAndInstallAppUpdate: () -> Unit,
    onInstallDownloadedApk: () -> Unit,
    onSaveGithubRepo: (String) -> Unit,
    onTogglePrereleases: (Boolean) -> Unit,
    onUpdateYtDlp: (nightly: Boolean) -> Unit,
    onRepairSplitVideos: () -> Unit,
    onClearCache: () -> Unit = {},
    onRequestStoragePermission: () -> Unit
) {
    if (section != SettingsSection.HUB) {
        BackHandler { onSelectSection(SettingsSection.HUB) }
    }

    AnimatedContent(
        targetState = section,
        modifier = Modifier.fillMaxSize(),
        transitionSpec = {
            val enteringSub = targetState != SettingsSection.HUB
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
                    onSelectSection = onSelectSection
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
                    onBack = { onSelectSection(SettingsSection.HUB) },
                    onRepairSplitVideos = onRepairSplitVideos,
                    onClearCache = onClearCache,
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
                    reactiveBackground = reactiveBackground,
                    onBack = { onSelectSection(SettingsSection.HUB) },
                    onThemeChange = onThemeChange,
                    onToggleReactiveBackground = onToggleReactiveBackground
                )

                SettingsSection.ABOUT -> AboutSubScreen(
                    githubRepo = githubRepo,
                    engineVersion = engineState.ytdlpVersion,
                    onBack = { onSelectSection(SettingsSection.HUB) }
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

    SettingsCategoryRow(
        title = "Descargas",
        subtitle = if (config.workers == 1) "1 simultánea • Estándar" else "2 simultáneas • Rápido",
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
        subtitle = "Versión ${BuildConfig.VERSION_NAME}",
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
        title = "Velocidad y cola",
        icon = Icons.Rounded.Speed
    ) {
        StepSlider(
            title = "Descargas simultáneas",
            value = config.workers,
            valueRange = DownloadConfig.MIN_WORKERS..DownloadConfig.MAX_WORKERS,
            valueLabel = { w -> if (w == 1) "1 (Estándar)" else "2 (Rápido)" },
            onValueChangeFinished = { w -> onUpdateConfig { it.copy(workers = w) } }
        )
    }

    SectionCard(
        title = "Complementos",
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
private fun StorageSubScreen(
    vaultRootPath: String,
    freeStorageGb: Double,
    cacheSizeBytes: Long,
    hasStoragePermission: Boolean,
    onBack: () -> Unit,
    onRepairSplitVideos: () -> Unit,
    onClearCache: () -> Unit,
    onRequestStoragePermission: () -> Unit
) {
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
                Text("Nightly")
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
    reactiveBackground: Boolean,
    onBack: () -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    onToggleReactiveBackground: (Boolean) -> Unit
) {
    SubScreenHeader(title = "Apariencia", onBack = onBack)

    SectionCard(
        title = "Efectos OLED",
        icon = Icons.Rounded.AutoAwesome
    ) {
        ToggleRow(
            title = "Fondo reactivo al tacto",
            subtitle = "Auras carmesí en movimiento que reaccionan a tus toques",
            checked = reactiveBackground,
            onCheckedChange = onToggleReactiveBackground
        )
    }

    val descriptions = mapOf(
        ThemeMode.OLED_DARK to "Negro puro de alto contraste ideal para pantallas OLED",
        ThemeMode.LIGHT to "Superficies claras con acento carmesí",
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
    onBack: () -> Unit
) {
    SubScreenHeader(title = "Acerca de YtDw", onBack = onBack)

    SectionCard(
        title = "YtDw",
        icon = Icons.Rounded.Info
    ) {
        Text(
            text = "Versión ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Gestor local de descargas de audio y video con interfaz OLED Material 3, organización por carpetas y actualización directa desde GitHub Releases.",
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
            text = "Repositorio: github.com/$githubRepo",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
