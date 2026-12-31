package com.mediavault.app.ui.screens

import android.media.MediaMetadataRetriever
import android.os.Environment
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mediavault.app.R
import com.mediavault.app.data.DetectedLocalAudioFolder
import com.mediavault.app.data.MappedFolderEntity
import com.mediavault.app.data.VaultFolderInfo
import com.mediavault.app.ui.components.ChipRow
import com.mediavault.app.ui.components.EmptyState
import com.mediavault.app.ui.components.LocalMediaThumbnail
import com.mediavault.app.ui.components.ToggleRow
import com.mediavault.app.ui.components.formatBytes
import com.mediavault.app.ui.components.formatEta
import com.mediavault.app.ui.theme.StatusError
import com.mediavault.app.ui.theme.StatusSuccess
import com.mediavault.core.library.MappedFolderNoiseFilter
import com.mediavault.core.model.MediaMode
import com.mediavault.core.storage.VaultPathPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private val EXPLORER_AUDIO_EXTS = setOf("m4a", "mp3", "opus", "ogg", "flac", "wav", "aac", "wma", "m4b", "amr")
private val EXPLORER_VIDEO_EXTS = setOf("mp4", "mkv", "webm", "mov")

private data class ExplorerSubFolder(
    val name: String,
    val path: String,
    val audioCount: Int,
    val videoCount: Int,
    val isAlreadyLinked: Boolean
)

private data class ExplorerMediaFile(
    val name: String,
    val path: String,
    val mode: MediaMode,
    val sizeBytes: Long,
    val durationMs: Long
)

private data class ExplorerScanSnapshot(
    val subFolders: List<ExplorerSubFolder> = emptyList(),
    val visibleFiles: List<ExplorerMediaFile> = emptyList(),
    val filteredOutShortCount: Int = 0
)

/**
 * Explorador nativo OLED en pantalla completa integrado en YtDw (sin salir al selector del sistema):
 * - Navega carpetas del teléfono con accesos rápidos (`Almacenamiento`, `Music`, `Download`, `Movies`, etc.).
 * - Permite configurar el filtro anti-basura (duración mínima y exclusión de WhatsApp/notificaciones)
 *   y actualiza los conteos y la vista previa de canciones/videos en tiempo real ANTES de vincular o importar.
 * - Permite vincular la carpeta actual sin duplicar o importar (copiar/mover) los archivos seleccionados
 *   directamente a la carpeta destino deseada (por ejemplo, la carpeta que el usuario tenía abierta).
 */
@Composable
internal fun LocalFolderExplorerDialog(
    initialTargetFolder: String?,
    initialDirPath: String? = null,
    vaultFolders: List<VaultFolderInfo>,
    mappedFolders: List<MappedFolderEntity>,
    minMappedAudioDurationSec: Int,
    excludeNoisyFolders: Boolean,
    onDismiss: () -> Unit,
    onSetMinMappedAudioDurationSec: (Int) -> Unit,
    onSetExcludeNoisyFolders: (Boolean) -> Unit,
    onLinkFolder: (dirPath: String, displayName: String, includeVideo: Boolean) -> Unit,
    onLinkFoldersBatch: ((List<Triple<String, String, Boolean>>) -> Unit)? = null,
    onUnlinkFolder: (dirPath: String) -> Unit,
    onCreateVaultFolder: (MediaMode, String) -> Unit,
    onImportFilesToFolder: (sourcePaths: List<String>, targetFolder: String, moveFiles: Boolean) -> Unit,
    onDiscoverAudioFolders: suspend (includeVideo: Boolean, minAudioDurationSec: Int, excludeNoisyFolders: Boolean) -> List<DetectedLocalAudioFolder> = { _, _, _ -> emptyList() }
) {
    val storageRoot = remember {
        runCatching { Environment.getExternalStorageDirectory()?.absolutePath }.getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: "/storage/emulated/0"
    }
    var currentDirPath by remember(initialDirPath) {
        val startCandidate = initialDirPath?.takeIf { it.isNotBlank() && File(it).isDirectory }
        mutableStateOf(startCandidate ?: storageRoot)
    }
    var includeVideo by remember { mutableStateOf(false) }
    var showFilterPanel by remember { mutableStateOf(false) }
    var moveOnImport by remember { mutableStateOf(true) }
    var targetFolder by remember(initialTargetFolder) {
        mutableStateOf(initialTargetFolder?.takeIf { it.isNotBlank() } ?: "General")
    }
    var showInlineCreateFolder by remember { mutableStateOf(false) }
    var newVaultFolderName by remember { mutableStateOf("") }
    var createdLocalFolders by remember { mutableStateOf<List<String>>(emptyList()) }

    var isScanning by remember { mutableStateOf(true) }
    var scanSnapshot by remember { mutableStateOf(ExplorerScanSnapshot()) }
    var selectedFilePaths by remember { mutableStateOf<Set<String>>(emptySet()) }

    // Modo "Detectadas" primero cuando no se abre una ruta específica, para que usuarios con decenas de carpetas no busquen a mano
    var showDetectedAudioTab by remember(initialDirPath) {
        mutableStateOf(initialDirPath.isNullOrBlank())
    }
    var isScanningDetected by remember { mutableStateOf(true) }
    var detectedFolders by remember { mutableStateOf<List<DetectedLocalAudioFolder>>(emptyList()) }
    var detectedSearchQuery by remember { mutableStateOf("") }

    val mappedPathsSet = remember(mappedFolders) { mappedFolders.map { it.dirPath }.toSet() }
    val isCurrentLinked = currentDirPath in mappedPathsSet
    val durationShieldOptions = listOf(0, 15, 30, 60, 120)

    LaunchedEffect(includeVideo, minMappedAudioDurationSec, excludeNoisyFolders) {
        isScanningDetected = true
        detectedFolders = withContext(Dispatchers.IO) {
            runCatching {
                onDiscoverAudioFolders(includeVideo, minMappedAudioDurationSec, excludeNoisyFolders)
            }.getOrDefault(emptyList())
        }
        isScanningDetected = false
    }

    val filteredDetectedFolders = remember(detectedFolders, detectedSearchQuery) {
        if (detectedSearchQuery.isBlank()) detectedFolders
        else detectedFolders.filter {
            it.displayName.contains(detectedSearchQuery, ignoreCase = true) ||
                it.relativePath.contains(detectedSearchQuery, ignoreCase = true)
        }
    }
    val unlinkedDetectedFolders = remember(detectedFolders, mappedPathsSet) {
        detectedFolders.filter { it.dirPath !in mappedPathsSet }
    }

    val context = LocalContext.current
    val homeShortcutLabel = stringResource(R.string.vault_explorer_shortcut_home)
    val internalStorageLabel = stringResource(R.string.vault_explorer_internal_storage)
    val quickShortcuts = remember(storageRoot, homeShortcutLabel) {
        val rootFile = File(storageRoot)
        listOf(
            homeShortcutLabel to storageRoot,
            "Music" to File(rootFile, Environment.DIRECTORY_MUSIC).absolutePath,
            "Download" to File(rootFile, Environment.DIRECTORY_DOWNLOADS).absolutePath,
            "Movies" to File(rootFile, Environment.DIRECTORY_MOVIES).absolutePath,
            "Podcasts" to File(rootFile, Environment.DIRECTORY_PODCASTS).absolutePath,
            "Documents" to File(rootFile, Environment.DIRECTORY_DOCUMENTS).absolutePath
        ).filter { (_, p) -> File(p).isDirectory }
    }

    val targetFolderChoices = remember(vaultFolders, createdLocalFolders, initialTargetFolder) {
        (listOfNotNull(initialTargetFolder?.takeIf { it.isNotBlank() }) +
            listOf("General") +
            vaultFolders.filter { !it.isMappedExternal }.map { it.name } +
            createdLocalFolders).distinct()
    }

    // Re-escaneo reactivo: se actualiza de inmediato al navegar O al cambiar el filtro de duración / ruido / video
    LaunchedEffect(currentDirPath, minMappedAudioDurationSec, excludeNoisyFolders, includeVideo, mappedPathsSet) {
        isScanning = true
        selectedFilePaths = emptySet()
        scanSnapshot = withContext(Dispatchers.IO) {
            scanDirectoryWithFilters(
                dir = File(currentDirPath),
                includeVideo = includeVideo,
                minAudioDurationSec = minMappedAudioDurationSec,
                excludeNoisyFolders = excludeNoisyFolders,
                mappedPathsSet = mappedPathsSet
            )
        }
        isScanning = false
    }

    val canNavigateUp = remember(currentDirPath, storageRoot) {
        currentDirPath != storageRoot && File(currentDirPath).parentFile?.absolutePath?.startsWith(storageRoot) == true
    }
    val readableRelativePath = remember(currentDirPath, storageRoot, internalStorageLabel) {
        if (currentDirPath == storageRoot) internalStorageLabel
        else currentDirPath.removePrefix(storageRoot).ifBlank { "/" }
    }

    Dialog(
        onDismissRequest = {
            when {
                showFilterPanel -> showFilterPanel = false
                canNavigateUp -> File(currentDirPath).parentFile?.absolutePath?.let { currentDirPath = it }
                else -> onDismiss()
            }
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            // Cabecera OLED nativa con navegación y botón de filtros en vivo
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = {
                        if (canNavigateUp) {
                            File(currentDirPath).parentFile?.absolutePath?.let { currentDirPath = it }
                        } else {
                            onDismiss()
                        }
                    }
                ) {
                    Icon(
                        imageVector = if (canNavigateUp) Icons.AutoMirrored.Rounded.ArrowBack else Icons.Rounded.Close,
                        contentDescription = stringResource(
                            if (canNavigateUp) R.string.vault_explorer_navigate_up_cd else R.string.vault_explorer_close_cd
                        ),
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (currentDirPath == storageRoot) {
                            stringResource(R.string.vault_explorer_title)
                        } else {
                            File(currentDirPath).name
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = readableRelativePath,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    modifier = Modifier.clickable { showFilterPanel = !showFilterPanel },
                    shape = CircleShape,
                    color = if (showFilterPanel || minMappedAudioDurationSec > 0) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    border = BorderStroke(
                        1.dp,
                        if (showFilterPanel || minMappedAudioDurationSec > 0) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                        }
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = stringResource(R.string.vault_explorer_filters_cd),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (minMappedAudioDurationSec > 0) {
                                stringResource(R.string.vault_explorer_min_duration_chip, minMappedAudioDurationSec)
                            } else {
                                stringResource(R.string.vault_explorer_filters)
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }
                if (canNavigateUp) {
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.vault_explorer_close_cd),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Conmutador superior: Carpetas con música detectadas automáticamente vs. Explorar almacenamiento
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val tabs = listOf(
                        true to stringResource(R.string.vault_explorer_tab_with_music, detectedFolders.size),
                        false to stringResource(R.string.vault_explorer_tab_browse_all)
                    )
                    tabs.forEach { (isDetectedTab, label) ->
                        val selected = showDetectedAudioTab == isDetectedTab
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { showDetectedAudioTab = isDetectedTab },
                            shape = CircleShape,
                            color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))

            // Accesos rápidos a carpetas frecuentes del teléfono (solo en modo Explorar todo)
            if (!showDetectedAudioTab && quickShortcuts.isNotEmpty()) {
                ChipRow<Pair<String, String>?>(
                    items = quickShortcuts,
                    selected = quickShortcuts.firstOrNull { it.second == currentDirPath },
                    labelOf = { it?.first.orEmpty() },
                    onSelect = { chosen -> if (chosen != null) currentDirPath = chosen.second },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                )
                Spacer(Modifier.height(8.dp))
            }

            // Panel desplegable de filtros permanentes antes de vincular o importar
            AnimatedVisibility(visible = showFilterPanel) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(
                                text = stringResource(R.string.vault_explorer_filter_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = stringResource(R.string.vault_explorer_filter_min_duration_label),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        ChipRow(
                            items = durationShieldOptions,
                            selected = durationShieldOptions.minByOrNull { kotlin.math.abs(it - minMappedAudioDurationSec) } ?: 30,
                            labelOf = {
                                if (it == 0) context.getString(R.string.vault_explorer_filter_none)
                                else context.getString(R.string.vault_explorer_min_duration_chip, it)
                            },
                            onSelect = onSetMinMappedAudioDurationSec
                        )
                        ToggleRow(
                            title = stringResource(R.string.vault_explorer_filter_skip_noisy_title),
                            subtitle = stringResource(R.string.vault_explorer_filter_skip_noisy_subtitle),
                            checked = excludeNoisyFolders,
                            onCheckedChange = onSetExcludeNoisyFolders
                        )
                        ToggleRow(
                            title = stringResource(R.string.vault_explorer_filter_include_video_title),
                            subtitle = stringResource(R.string.vault_explorer_filter_include_video_subtitle),
                            checked = includeVideo,
                            onCheckedChange = { includeVideo = it }
                        )
                    }
                }
            }

            // Vista principal: Carpetas con música detectadas automáticamente O Explorador manual
            if (showDetectedAudioTab) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    if (detectedFolders.size >= 5) {
                        OutlinedTextField(
                            value = detectedSearchQuery,
                            onValueChange = { detectedSearchQuery = it },
                            singleLine = true,
                            placeholder = { Text(stringResource(R.string.vault_explorer_search_detected_placeholder)) },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 4.dp)
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isScanningDetected) {
                                stringResource(R.string.vault_explorer_scanning_music)
                            } else {
                                stringResource(R.string.vault_explorer_detected_count, filteredDetectedFolders.size)
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        if (!isScanningDetected && unlinkedDetectedFolders.size >= 2) {
                            TextButton(
                                onClick = {
                                    val batch = unlinkedDetectedFolders.map { folder ->
                                        Triple(folder.dirPath, folder.displayName, includeVideo)
                                    }
                                    if (onLinkFoldersBatch != null) {
                                        onLinkFoldersBatch(batch)
                                    } else {
                                        batch.forEach { (dirPath, name, incVideo) ->
                                            onLinkFolder(dirPath, name, incVideo)
                                        }
                                    }
                                }
                            ) {
                                Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.vault_explorer_link_all, unlinkedDetectedFolders.size))
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        if (isScanningDetected) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                                    Text(
                                        text = stringResource(R.string.vault_explorer_searching_folders),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        } else if (filteredDetectedFolders.isEmpty()) {
                            EmptyState(
                                icon = Icons.Rounded.MusicNote,
                                title = stringResource(R.string.vault_explorer_no_detected_title),
                                text = stringResource(R.string.vault_explorer_no_detected_text)
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(filteredDetectedFolders, key = { "det_${it.dirPath}" }) { det ->
                                    val linked = det.dirPath in mappedPathsSet
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                currentDirPath = det.dirPath
                                                showDetectedAudioTab = false
                                            },
                                        shape = MaterialTheme.shapes.medium,
                                        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f),
                                        border = BorderStroke(
                                            1.dp,
                                            if (linked) StatusSuccess.copy(alpha = 0.55f)
                                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f)
                                        )
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            if (!det.sampleTrackPath.isNullOrBlank()) {
                                                LocalMediaThumbnail(
                                                    filePath = det.sampleTrackPath,
                                                    mode = MediaMode.AUDIO,
                                                    coverPath = null,
                                                    modifier = Modifier
                                                        .size(44.dp)
                                                        .clip(RoundedCornerShape(10.dp)),
                                                    iconSizeDp = 20
                                                )
                                            } else {
                                                Box(
                                                    modifier = Modifier
                                                        .size(44.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Folder,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(22.dp)
                                                    )
                                                }
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = det.displayName,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = det.relativePath,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                val counts = buildString {
                                                    if (det.audioCount > 0) {
                                                        append(context.getString(R.string.vault_count_songs, det.audioCount))
                                                    }
                                                    if (det.videoCount > 0) {
                                                        if (isNotEmpty()) append(" • ")
                                                        append(context.getString(R.string.vault_count_videos, det.videoCount))
                                                    }
                                                }
                                                Text(
                                                    text = counts,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = FontWeight.Medium,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                            if (linked) {
                                                Surface(
                                                    modifier = Modifier.clickable { onUnlinkFolder(det.dirPath) },
                                                    shape = CircleShape,
                                                    color = StatusSuccess.copy(alpha = 0.16f)
                                                ) {
                                                    Text(
                                                        text = stringResource(R.string.vault_badge_linked),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = StatusSuccess,
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                                    )
                                                }
                                            } else {
                                                FilledTonalButton(
                                                    onClick = { onLinkFolder(det.dirPath, det.displayName, includeVideo) },
                                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                                ) {
                                                    Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(15.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text(
                                                        stringResource(R.string.vault_explorer_link),
                                                        style = MaterialTheme.typography.labelMedium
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
            } else {
            // Resumen en vivo del contenido visible + selección rápida
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val summary = buildString {
                    append(
                        context.getString(
                            R.string.vault_explorer_browse_summary,
                            scanSnapshot.subFolders.size,
                            scanSnapshot.visibleFiles.size
                        )
                    )
                    if (scanSnapshot.filteredOutShortCount > 0) {
                        append(
                            context.getString(
                                R.string.vault_explorer_browse_hidden_short,
                                scanSnapshot.filteredOutShortCount
                            )
                        )
                    }
                }
                Text(
                    text = summary,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                if (scanSnapshot.visibleFiles.isNotEmpty()) {
                    val allChecked = selectedFilePaths.size == scanSnapshot.visibleFiles.size
                    TextButton(
                        onClick = {
                            selectedFilePaths = if (allChecked) {
                                emptySet()
                            } else {
                                scanSnapshot.visibleFiles.map { it.path }.toSet()
                            }
                        }
                    ) {
                        Icon(Icons.Rounded.SelectAll, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            stringResource(
                                if (allChecked) R.string.vault_explorer_select_none
                                else R.string.vault_action_select_all
                            )
                        )
                    }
                }
            }

            // Lista principal con vista previa real de subcarpetas y archivos filtrados
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                if (isScanning) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                } else if (scanSnapshot.subFolders.isEmpty() && scanSnapshot.visibleFiles.isEmpty()) {
                    EmptyState(
                        icon = Icons.Rounded.FolderOpen,
                        title = stringResource(R.string.vault_explorer_empty_folder_title),
                        text = if (scanSnapshot.filteredOutShortCount > 0) {
                            stringResource(
                                R.string.vault_explorer_empty_folder_filtered_text,
                                scanSnapshot.filteredOutShortCount,
                                minMappedAudioDurationSec
                            )
                        } else {
                            stringResource(R.string.vault_explorer_empty_folder_text)
                        }
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(scanSnapshot.subFolders, key = { "dir_${it.path}" }) { folder ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { currentDirPath = folder.path },
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.9f),
                                border = BorderStroke(
                                    1.dp,
                                    if (folder.isAlreadyLinked) StatusSuccess.copy(alpha = 0.55f)
                                    else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f)
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Folder,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = folder.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (folder.isAlreadyLinked) {
                                                Surface(
                                                    shape = CircleShape,
                                                    color = StatusSuccess.copy(alpha = 0.16f)
                                                ) {
                                                    Text(
                                                        text = stringResource(R.string.vault_badge_linked),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = StatusSuccess,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                        val countLabel = buildString {
                                            if (folder.audioCount > 0) {
                                                append(context.getString(R.string.vault_count_audios, folder.audioCount))
                                            }
                                            if (folder.videoCount > 0) {
                                                if (isNotEmpty()) append(" • ")
                                                append(context.getString(R.string.vault_count_videos, folder.videoCount))
                                            }
                                            if (isEmpty()) {
                                                append(context.getString(R.string.vault_explorer_tap_to_browse))
                                            }
                                        }
                                        Text(
                                            text = countLabel,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        items(scanSnapshot.visibleFiles, key = { "file_${it.path}" }) { file ->
                            val checked = file.path in selectedFilePaths
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedFilePaths = if (checked) {
                                            selectedFilePaths - file.path
                                        } else {
                                            selectedFilePaths + file.path
                                        }
                                    },
                                shape = MaterialTheme.shapes.medium,
                                color = if (checked) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (checked) MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                                    else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = if (checked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                        contentDescription = null,
                                        tint = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(21.dp)
                                    )
                                    LocalMediaThumbnail(
                                        filePath = file.path,
                                        mode = file.mode,
                                        coverPath = null,
                                        modifier = Modifier
                                            .size(
                                                width = if (file.mode == MediaMode.VIDEO) 58.dp else 42.dp,
                                                height = 42.dp
                                            )
                                            .clip(RoundedCornerShape(8.dp)),
                                        iconSizeDp = 18
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = file.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val meta = buildString {
                                            append(
                                                context.getString(
                                                    if (file.mode == MediaMode.VIDEO) R.string.common_mode_video
                                                    else R.string.common_mode_audio
                                                )
                                            )
                                            if (file.durationMs > 0L) {
                                                append(" • ")
                                                append(formatEta(file.durationMs / 1000L))
                                            }
                                            append(" • ")
                                            append(formatBytes(file.sizeBytes))
                                        }
                                        Text(
                                            text = meta,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (file.mode == MediaMode.VIDEO) {
                                                MaterialTheme.colorScheme.secondary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Panel inferior fijo (solo en modo Explorar todo): carpeta destino + acciones directas
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.vault_explorer_save_import_to),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { moveOnImport = !moveOnImport }) {
                                Text(
                                    stringResource(
                                        if (moveOnImport) R.string.vault_explorer_mode_move
                                        else R.string.vault_explorer_mode_copy
                                    )
                                )
                            }
                            TextButton(onClick = { showInlineCreateFolder = !showInlineCreateFolder }) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text(stringResource(R.string.vault_explorer_new_folder_btn))
                            }
                        }
                    }

                    AnimatedVisibility(visible = showInlineCreateFolder) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = newVaultFolderName,
                                onValueChange = { newVaultFolderName = it },
                                singleLine = true,
                                placeholder = { Text(stringResource(R.string.vault_explorer_new_folder_placeholder)) },
                                modifier = Modifier.weight(1f)
                            )
                            FilledTonalButton(
                                onClick = {
                                    val clean = newVaultFolderName.trim()
                                    if (clean.isNotEmpty()) {
                                        onCreateVaultFolder(MediaMode.AUDIO, clean)
                                        createdLocalFolders = (createdLocalFolders + clean).distinct()
                                        targetFolder = clean
                                        newVaultFolderName = ""
                                        showInlineCreateFolder = false
                                    }
                                },
                                enabled = newVaultFolderName.trim().isNotEmpty()
                            ) {
                                Text(stringResource(R.string.common_action_create))
                            }
                        }
                    }

                    ChipRow(
                        items = targetFolderChoices,
                        selected = targetFolder,
                        labelOf = { it },
                        onSelect = { targetFolder = it }
                    )

                    Text(
                        text = stringResource(
                            if (moveOnImport) R.string.vault_explorer_hint_move
                            else R.string.vault_explorer_hint_copy,
                            targetFolder
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))

                    if (selectedFilePaths.isNotEmpty()) {
                        Button(
                            onClick = {
                                onImportFilesToFolder(selectedFilePaths.toList(), targetFolder, moveOnImport)
                                onDismiss()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                        ) {
                            Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                stringResource(
                                    if (moveOnImport) R.string.vault_explorer_cta_move_selected
                                    else R.string.vault_explorer_cta_copy_selected,
                                    selectedFilePaths.size,
                                    targetFolder
                                )
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (currentDirPath != storageRoot) {
                                OutlinedButton(
                                    onClick = {
                                        if (isCurrentLinked) {
                                            onUnlinkFolder(currentDirPath)
                                        } else {
                                            onLinkFolder(currentDirPath, File(currentDirPath).name, includeVideo)
                                            onDismiss()
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = if (isCurrentLinked) Icons.Rounded.LinkOff else Icons.Rounded.Link,
                                        contentDescription = null,
                                        tint = if (isCurrentLinked) StatusError else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        stringResource(
                                            if (isCurrentLinked) R.string.vault_explorer_unlink
                                            else R.string.vault_explorer_link
                                        ),
                                        maxLines = 1
                                    )
                                }
                            }
                            Button(
                                onClick = {
                                    val paths = scanSnapshot.visibleFiles.map { it.path }
                                    if (paths.isNotEmpty()) {
                                        onImportFilesToFolder(paths, targetFolder, moveOnImport)
                                        onDismiss()
                                    }
                                },
                                enabled = scanSnapshot.visibleFiles.isNotEmpty(),
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                            ) {
                                Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = stringResource(
                                        if (moveOnImport) R.string.vault_explorer_cta_move_all
                                        else R.string.vault_explorer_cta_copy_all,
                                        scanSnapshot.visibleFiles.size,
                                        targetFolder
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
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

private fun scanDirectoryWithFilters(
    dir: File,
    includeVideo: Boolean,
    minAudioDurationSec: Int,
    excludeNoisyFolders: Boolean,
    mappedPathsSet: Set<String>
): ExplorerScanSnapshot {
    if (!dir.isDirectory) return ExplorerScanSnapshot()
    val children = dir.listFiles().orEmpty()
    val subFolders = mutableListOf<ExplorerSubFolder>()
    val visibleFiles = mutableListOf<ExplorerMediaFile>()
    var filteredShort = 0
    val subFolderProbeBudget = intArrayOf(120)
    var filePreviewProbeBudget = 80

    for (child in children) {
        if (child.name.startsWith(".")) continue
        if (child.isDirectory) {
            // Saltar la propia raíz de Bóveda YtDw para no re-importarse a sí misma
            if (child.name.equals(VaultPathPolicy.DEFAULT_ROOT_FOLDER_NAME, ignoreCase = true) &&
                child.parentFile?.name.equals(Environment.DIRECTORY_DOWNLOADS, ignoreCase = true)
            ) {
                continue
            }
            if (MappedFolderNoiseFilter.isNoisyDirectory(child.name, excludeNoisyFolders)) continue
            val (aCount, vCount) = countFolderMediaShallow(
                dir = child,
                includeVideo = includeVideo,
                minAudioDurationSec = minAudioDurationSec,
                excludeNoisyFolders = excludeNoisyFolders,
                probeBudget = subFolderProbeBudget
            )
            subFolders += ExplorerSubFolder(
                name = child.name,
                path = child.absolutePath,
                audioCount = aCount,
                videoCount = vCount,
                isAlreadyLinked = child.absolutePath in mappedPathsSet
            )
        } else if (child.isFile) {
            val ext = child.extension.lowercase()
            val mode = when {
                ext in EXPLORER_AUDIO_EXTS -> MediaMode.AUDIO
                includeVideo && ext in EXPLORER_VIDEO_EXTS -> MediaMode.VIDEO
                else -> null
            } ?: continue
            val shouldProbe = (minAudioDurationSec > 0 && mode == MediaMode.AUDIO) || filePreviewProbeBudget > 0
            val durationMs = if (shouldProbe) {
                if (filePreviewProbeBudget > 0) filePreviewProbeBudget--
                probeQuickDurationMs(child)
            } else {
                0L
            }
            val passes = MappedFolderNoiseFilter.passesDurationShield(
                durationMs = durationMs,
                minDurationSeconds = minAudioDurationSec,
                isMappedExternal = true,
                isAudio = mode == MediaMode.AUDIO
            )
            if (!passes) {
                filteredShort++
                continue
            }
            visibleFiles += ExplorerMediaFile(
                name = child.name,
                path = child.absolutePath,
                mode = mode,
                sizeBytes = child.length(),
                durationMs = durationMs
            )
        }
    }

    return ExplorerScanSnapshot(
        subFolders = subFolders.sortedWith(
            compareByDescending<ExplorerSubFolder> { it.audioCount + it.videoCount > 0 }
                .thenBy { it.name.lowercase() }
        ),
        visibleFiles = visibleFiles.sortedBy { it.name.lowercase() },
        filteredOutShortCount = filteredShort
    )
}

private fun countFolderMediaShallow(
    dir: File,
    includeVideo: Boolean,
    minAudioDurationSec: Int,
    excludeNoisyFolders: Boolean,
    probeBudget: IntArray
): Pair<Int, Int> {
    var audio = 0
    var video = 0
    fun walk(current: File, depth: Int) {
        if (depth > 5) return
        if (depth > 0 && MappedFolderNoiseFilter.isNoisyDirectory(current.name, excludeNoisyFolders)) return
        if (depth > 0 && File(current, ".nomedia").isFile) return
        current.listFiles().orEmpty().forEach { f ->
            if (f.isDirectory) {
                walk(f, depth + 1)
            } else if (f.isFile && !f.name.startsWith(".")) {
                val ext = f.extension.lowercase()
                if (ext in EXPLORER_AUDIO_EXTS) {
                    if (minAudioDurationSec > 0 && probeBudget[0] > 0) {
                        probeBudget[0]--
                        val dur = probeQuickDurationMs(f)
                        val ok = MappedFolderNoiseFilter.passesDurationShield(
                            durationMs = dur,
                            minDurationSeconds = minAudioDurationSec,
                            isMappedExternal = true,
                            isAudio = true
                        )
                        if (ok) audio++
                    } else {
                        audio++
                    }
                } else if (includeVideo && ext in EXPLORER_VIDEO_EXTS) {
                    video++
                }
            }
        }
    }
    walk(dir, 0)
    return audio to video
}

private fun probeQuickDurationMs(file: File): Long {
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(file.absolutePath)
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
    } catch (_: Throwable) {
        0L
    } finally {
        runCatching { retriever.release() }
    }
}
