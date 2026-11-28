package com.mediavault.app.ui.screens

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.mediavault.app.data.VaultFolderInfo
import com.mediavault.app.engine.EnginePhase
import com.mediavault.app.engine.EngineState
import com.mediavault.app.ui.components.ChipRow
import com.mediavault.app.ui.components.PrimaryActionButton
import com.mediavault.app.ui.components.SectionCard
import com.mediavault.app.ui.components.StatPill
import com.mediavault.app.ui.components.StatusBanner
import com.mediavault.app.ui.theme.StatusDownloading
import com.mediavault.app.ui.theme.StatusError
import com.mediavault.app.ui.theme.StatusQueued
import com.mediavault.app.ui.theme.StatusSuccess
import com.mediavault.app.update.AppUpdatePhase
import com.mediavault.app.update.AppUpdateState
import com.mediavault.core.model.AudioBitrate
import com.mediavault.core.model.AudioFormat
import com.mediavault.core.model.DownloadConfig
import com.mediavault.core.model.MediaMode
import com.mediavault.core.model.VideoQuality
import com.mediavault.core.queue.DownloadStatus
import com.mediavault.core.queue.DownloadTask
import com.mediavault.core.url.UrlExtractor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    urlInput: String,
    config: DownloadConfig,
    engineState: EngineState,
    appUpdateState: AppUpdateState,
    tasks: List<DownloadTask>,
    vaultItemCount: Int,
    foldersForMode: List<VaultFolderInfo>,
    hasStoragePermission: Boolean,
    onUrlChange: (String) -> Unit,
    onUpdateConfig: ((DownloadConfig) -> DownloadConfig) -> Unit,
    onEnqueue: () -> Unit,
    onCreateFolder: (MediaMode, String) -> Unit,
    onRequestStoragePermission: () -> Unit,
    onOpenUpdates: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenVault: () -> Unit
) {
    val context = LocalContext.current
    val extractedUrls = remember(urlInput) { UrlExtractor.extract(urlInput) }
    var showOptionsSheet by remember { mutableStateOf(false) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }

    val queuedCount = tasks.count { it.status == DownloadStatus.QUEUED }
    val activeCount = tasks.count {
        it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.POST_PROCESSING
    }

    val (statusDotColor, statusPillLabel) = when (engineState.phase) {
        EnginePhase.READY -> StatusSuccess to "Listo"
        EnginePhase.INITIALIZING, EnginePhase.UNINITIALIZED -> StatusQueued to "Preparando"
        EnginePhase.UPDATING -> StatusDownloading to "Actualizando"
        EnginePhase.ERROR -> StatusError to "Revisar"
    }

    val optionsSummary = remember(config) {
        val folderText = config.customFolder ?: "Automático"
        if (config.mode == MediaMode.AUDIO) {
            "${config.audioFormat.extension.uppercase()} • ${config.audioBitrate.kbps} kbps • $folderText"
        } else {
            val q = config.videoQuality.maxHeight?.let { "${it}p" } ?: "Máxima"
            "$q MP4 • $folderText"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Hero limpio con chip de estado discreto
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(color = MaterialTheme.colorScheme.onBackground)) {
                        append("YT")
                    }
                    withStyle(
                        SpanStyle(
                            brush = Brush.horizontalGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primary,
                                    MaterialTheme.colorScheme.secondary
                                )
                            )
                        )
                    ) {
                        append("DW")
                    }
                },
                style = MaterialTheme.typography.headlineLarge
            )

            Surface(
                modifier = Modifier.clickable(onClick = onOpenUpdates),
                shape = CircleShape,
                color = statusDotColor.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, statusDotColor.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(statusDotColor)
                    )
                    Text(
                        text = statusPillLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // Banner de actualización disponible para YtDw
        if (appUpdateState.phase == AppUpdatePhase.UPDATE_AVAILABLE ||
            appUpdateState.phase == AppUpdatePhase.READY_TO_INSTALL
        ) {
            val releaseTag = appUpdateState.release?.tagName.orEmpty()
            StatusBanner(
                color = MaterialTheme.colorScheme.primary,
                title = "Nueva versión $releaseTag",
                detail = if (appUpdateState.phase == AppUpdatePhase.READY_TO_INSTALL) {
                    "Descargada y lista para instalar."
                } else {
                    "Actualiza YtDw directamente desde la aplicación."
                },
                action = {
                    FilledTonalButton(onClick = onOpenUpdates) {
                        Text(if (appUpdateState.phase == AppUpdatePhase.READY_TO_INSTALL) "Instalar" else "Ver")
                    }
                }
            )
        }

        // Banner de permiso de almacenamiento solo si falta
        if (!hasStoragePermission) {
            StatusBanner(
                color = StatusQueued,
                title = "Permiso de almacenamiento",
                detail = "Habilita el acceso al almacenamiento para guardar tus descargas en Download/media.",
                action = {
                    FilledTonalButton(onClick = onRequestStoragePermission) {
                        Text("Permitir")
                    }
                }
            )
        }

        // Tarjeta principal minimalista
        SectionCard(
            title = "Nueva descarga",
            icon = Icons.Rounded.Link
        ) {
            OutlinedTextField(
                value = urlInput,
                onValueChange = onUrlChange,
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
                maxLines = 4,
                placeholder = {
                    Text("Pega un enlace o lista de reproducción...")
                },
                shape = MaterialTheme.shapes.medium,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                trailingIcon = {
                    Row {
                        if (urlInput.isNotEmpty()) {
                            IconButton(onClick = { onUrlChange("") }) {
                                Icon(Icons.Rounded.Clear, contentDescription = "Limpiar")
                            }
                        }
                        IconButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                val clipText = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                if (clipText.isNotBlank()) {
                                    val found = UrlExtractor.extract(clipText)
                                    onUrlChange(
                                        if (found.isNotEmpty()) found.joinToString("\n") else clipText
                                    )
                                }
                            }
                        ) {
                            Icon(
                                Icons.Rounded.ContentPaste,
                                contentDescription = "Pegar desde portapapeles",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            )

            if (extractedUrls.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = if (extractedUrls.size == 1) {
                        "1 enlace válido detectado"
                    } else {
                        "${extractedUrls.size} enlaces válidos detectados"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = StatusSuccess
                )
            }

            Spacer(Modifier.height(14.dp))

            // Selector directo Audio / Video
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ModeSelectorTile(
                    label = "Solo Audio",
                    icon = Icons.Rounded.AudioFile,
                    selected = config.mode == MediaMode.AUDIO,
                    onClick = { onUpdateConfig { it.copy(mode = MediaMode.AUDIO, customFolder = null) } },
                    modifier = Modifier.weight(1f)
                )
                ModeSelectorTile(
                    label = "Video MP4",
                    icon = Icons.Rounded.VideoFile,
                    selected = config.mode == MediaMode.VIDEO,
                    onClick = { onUpdateConfig { it.copy(mode = MediaMode.VIDEO, customFolder = null) } },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(12.dp))

            // Acceso a ventana modal de opciones (formato, calidad y carpeta)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showOptionsSheet = true },
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Calidad y carpeta",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = optionsSummary,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = "Configurar opciones",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            val ctaLabel = when {
                extractedUrls.size > 1 -> "AÑADIR ${extractedUrls.size} A LA COLA"
                activeCount > 0 -> "AÑADIR A COLA"
                else -> "DESCARGAR AHORA"
            }
            PrimaryActionButton(
                text = ctaLabel,
                icon = Icons.Rounded.Download,
                enabled = extractedUrls.isNotEmpty() && engineState.phase == EnginePhase.READY,
                onClick = onEnqueue
            )
        }

        // Indicadores rápidos tocables
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatPill(
                label = "En cola",
                value = queuedCount.toString(),
                color = StatusQueued,
                modifier = Modifier.weight(1f),
                onClick = onOpenQueue
            )
            StatPill(
                label = "Activas",
                value = activeCount.toString(),
                color = StatusDownloading,
                modifier = Modifier.weight(1f),
                onClick = onOpenQueue
            )
            StatPill(
                label = "Bóveda",
                value = vaultItemCount.toString(),
                color = StatusSuccess,
                modifier = Modifier.weight(1f),
                onClick = onOpenVault
            )
        }

        Spacer(Modifier.height(10.dp))
    }

    if (showOptionsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showOptionsSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = "Opciones de descarga",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )

                if (config.mode == MediaMode.AUDIO) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Formato de audio",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        ChipRow(
                            items = AudioFormat.entries,
                            selected = config.audioFormat,
                            labelOf = { it.extension.uppercase() },
                            onSelect = { fmt -> onUpdateConfig { it.copy(audioFormat = fmt) } }
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Calidad de audio",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        ChipRow(
                            items = AudioBitrate.entries,
                            selected = config.audioBitrate,
                            labelOf = { "${it.kbps} kbps" },
                            onSelect = { br -> onUpdateConfig { it.copy(audioBitrate = br) } }
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Resolución de video",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        ChipRow(
                            items = VideoQuality.entries,
                            selected = config.videoQuality,
                            labelOf = { q -> q.maxHeight?.let { "${it}p" } ?: "Máxima" },
                            onSelect = { q -> onUpdateConfig { it.copy(videoQuality = q) } }
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                                Icons.Rounded.Folder,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Carpeta de destino",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        TextButton(onClick = { showNewFolderDialog = true }) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text("Nueva")
                        }
                    }

                    val folderOptions = remember(foldersForMode) {
                        listOf<String?>(null) + foldersForMode.map { it.name }
                    }
                    ChipRow(
                        items = folderOptions,
                        selected = config.customFolder,
                        labelOf = { it ?: "Automático" },
                        onSelect = { folder -> onUpdateConfig { it.copy(customFolder = folder) } }
                    )
                }

                Button(
                    onClick = { showOptionsSheet = false },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Listo")
                }
            }
        }
    }

    if (showNewFolderDialog) {
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            title = {
                Text(
                    text = "Nueva carpeta",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    singleLine = true,
                    placeholder = { Text("Ej. Música, Podcasts, Cursos") }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = newFolderName.trim()
                        if (trimmed.isNotEmpty()) {
                            onCreateFolder(config.mode, trimmed)
                            onUpdateConfig { it.copy(customFolder = trimmed) }
                        }
                        newFolderName = ""
                        showNewFolderDialog = false
                    }
                ) {
                    Text("Crear y usar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun ModeSelectorTile(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val container = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val border = if (selected) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.75f)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    }
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = container,
        border = BorderStroke(1.dp, border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.size(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                color = contentColor,
                maxLines = 1
            )
        }
    }
}
