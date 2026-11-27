package com.mediavault.app.ui.screens

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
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
import com.mediavault.core.model.AudioBitrate
import com.mediavault.core.model.AudioFormat
import com.mediavault.core.model.DownloadConfig
import com.mediavault.core.model.MediaMode
import com.mediavault.core.model.VideoQuality
import com.mediavault.core.queue.DownloadStatus
import com.mediavault.core.queue.DownloadTask
import com.mediavault.core.url.UrlExtractor

@Composable
fun HomeScreen(
    urlInput: String,
    config: DownloadConfig,
    engineState: EngineState,
    tasks: List<DownloadTask>,
    foldersForMode: List<VaultFolderInfo>,
    hasStoragePermission: Boolean,
    onUrlChange: (String) -> Unit,
    onUpdateConfig: ((DownloadConfig) -> DownloadConfig) -> Unit,
    onEnqueue: () -> Unit,
    onCreateFolder: (MediaMode, String) -> Unit,
    onRequestStoragePermission: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val extractedUrls = remember(urlInput) { UrlExtractor.extract(urlInput) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }

    val queuedCount = tasks.count { it.status == DownloadStatus.QUEUED }
    val activeCount = tasks.count {
        it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.POST_PROCESSING
    }
    val doneCount = tasks.count { it.status == DownloadStatus.COMPLETED }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Hero compacto OLED
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(color = MaterialTheme.colorScheme.onBackground)) {
                        append("MEDIA ")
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
                        append("VAULT")
                    }
                },
                style = MaterialTheme.typography.headlineLarge
            )
            Text(
                text = "Motor yt-dlp ${engineState.ytdlpVersion} • Audio y video ordenados en tu dispositivo",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Banner de permiso de almacenamiento si falta
        if (!hasStoragePermission) {
            StatusBanner(
                color = StatusQueued,
                title = "Permiso de almacenamiento requerido",
                detail = "Habilita el acceso al almacenamiento para guardar tus descargas en Download/media.",
                action = {
                    FilledTonalButton(onClick = onRequestStoragePermission) {
                        Text("Permitir")
                    }
                }
            )
        }

        // Banner de estado del motor
        val (engineColor, engineTitle, engineDetail) = when (engineState.phase) {
            EnginePhase.READY -> Triple(
                StatusSuccess,
                "Motor listo",
                "yt-dlp ${engineState.ytdlpVersion} • FFmpeg activo"
            )
            EnginePhase.INITIALIZING, EnginePhase.UNINITIALIZED -> Triple(
                StatusQueued,
                "Preparando motor...",
                "Inicializando componentes de descarga"
            )
            EnginePhase.UPDATING -> Triple(
                StatusDownloading,
                "Actualizando yt-dlp...",
                engineState.lastMessage ?: "Descargando última versión"
            )
            EnginePhase.ERROR -> Triple(
                StatusError,
                "Error del motor",
                engineState.lastMessage ?: "Revisa Ajustes > Motor"
            )
        }
        StatusBanner(
            color = engineColor,
            title = engineTitle,
            detail = engineDetail,
            action = {
                TextButton(onClick = onOpenSettings) {
                    Text("Motor")
                }
            }
        )

        // Tarjeta principal: Nueva Descarga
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
                    Text("Pega 1 o varios links de YouTube o playlists...")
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

            Spacer(Modifier.height(8.dp))
            Text(
                text = when (extractedUrls.size) {
                    0 -> "Pega enlaces o comparte directo desde la app de YouTube"
                    1 -> "1 enlace válido detectado"
                    else -> "${extractedUrls.size} enlaces válidos detectados (lote)"
                },
                style = MaterialTheme.typography.labelMedium,
                color = if (extractedUrls.isNotEmpty()) StatusSuccess else MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(14.dp))

            // Modo: Audio vs Video
            Text(
                text = "Tipo",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            ChipRow(
                items = listOf(MediaMode.AUDIO, MediaMode.VIDEO),
                selected = config.mode,
                labelOf = { if (it == MediaMode.AUDIO) "Solo Audio" else "Video MP4" },
                onSelect = { mode -> onUpdateConfig { it.copy(mode = mode, customFolder = null) } }
            )

            Spacer(Modifier.height(12.dp))

            // Calidad / Formato según modo
            if (config.mode == MediaMode.AUDIO) {
                Text(
                    text = "Formato de audio",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                ChipRow(
                    items = AudioFormat.entries,
                    selected = config.audioFormat,
                    labelOf = { fmt -> fmt.extension.uppercase() },
                    onSelect = { fmt -> onUpdateConfig { it.copy(audioFormat = fmt) } }
                )
                Spacer(Modifier.height(8.dp))
                ChipRow(
                    items = AudioBitrate.entries,
                    selected = config.audioBitrate,
                    labelOf = { "${it.kbps} kbps" },
                    onSelect = { br -> onUpdateConfig { it.copy(audioBitrate = br) } }
                )
            } else {
                Text(
                    text = "Calidad de video",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                ChipRow(
                    items = VideoQuality.entries,
                    selected = config.videoQuality,
                    labelOf = { q -> q.maxHeight?.let { "${it}p" } ?: "Máxima" },
                    onSelect = { q -> onUpdateConfig { it.copy(videoQuality = q) } }
                )
            }

            Spacer(Modifier.height(14.dp))

            // Carpeta destino / Playlist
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
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Carpeta / Playlist destino",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
                labelOf = { it ?: "Automático (Playlist / sueltos)" },
                onSelect = { folder -> onUpdateConfig { it.copy(customFolder = folder) } }
            )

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

        // Fila de StatPills
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatPill(
                label = "En cola",
                value = queuedCount.toString(),
                color = StatusQueued,
                modifier = Modifier.weight(1f)
            )
            StatPill(
                label = "Activas",
                value = activeCount.toString(),
                color = StatusDownloading,
                modifier = Modifier.weight(1f)
            )
            StatPill(
                label = "Completadas",
                value = doneCount.toString(),
                color = StatusSuccess,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(12.dp))
    }

    if (showNewFolderDialog) {
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            title = {
                Text(
                    text = "Nueva carpeta en ${config.mode.name.lowercase()}",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    singleLine = true,
                    placeholder = { Text("Ej. Gym 2026, Podcasts, Cursos") }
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
