package com.mediavault.app.ui.screens

import android.content.Context
import android.content.Intent
import android.webkit.MimeTypeMap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.mediavault.app.data.VaultMediaItem
import com.mediavault.app.data.VaultSortOrder
import com.mediavault.app.ui.VaultLibraryUiState
import com.mediavault.app.ui.components.ChipRow
import com.mediavault.app.ui.components.ClipTrimmerBottomSheet
import com.mediavault.app.ui.components.EmptyState
import com.mediavault.app.ui.components.LocalMediaThumbnail
import com.mediavault.app.ui.components.ScreenTitle
import com.mediavault.app.ui.components.SheetActionRow
import com.mediavault.app.ui.components.SubScreenHeader
import com.mediavault.app.ui.components.formatBytes
import com.mediavault.app.ui.theme.StatusError
import com.mediavault.app.ui.theme.StatusSuccess
import com.mediavault.core.model.ClipRange
import com.mediavault.core.model.MediaMode
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class VaultFilter(val label: String) {
    ALL("Todo"),
    AUDIO("Audio"),
    VIDEO("Video"),
    CLIPS("Clips")
}

private data class AggregatedVaultFolder(
    val name: String,
    val itemCount: Int,
    val totalBytes: Long,
    val latestModified: Long,
    val previewCoverPath: String?,
    val previewMediaPath: String?,
    val previewMode: MediaMode,
    val isPinned: Boolean
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultScreen(
    libraryState: VaultLibraryUiState,
    pinnedFolders: Set<String> = emptySet(),
    sortOrder: VaultSortOrder = VaultSortOrder.RECENT,
    onPlayItem: (VaultMediaItem, List<VaultMediaItem>) -> Unit = { _, _ -> },
    onPlaySelection: (List<VaultMediaItem>) -> Unit = {},
    onPlayNextItems: (List<VaultMediaItem>) -> Unit = {},
    onEnqueueItems: (List<VaultMediaItem>) -> Unit = {},
    onShufflePlay: (List<VaultMediaItem>) -> Unit = {},
    onTogglePinFolder: (String) -> Unit = {},
    onChangeSortOrder: (VaultSortOrder) -> Unit = {},
    onCreateFolder: (MediaMode, String) -> Unit,
    onMoveItem: (VaultMediaItem, String) -> Unit,
    onMoveItems: (List<VaultMediaItem>, String) -> Unit = { items, folder ->
        items.forEach { onMoveItem(it, folder) }
    },
    onDeleteItem: (VaultMediaItem) -> Unit,
    onDeleteItems: (List<VaultMediaItem>) -> Unit = { items ->
        items.forEach { onDeleteItem(it) }
    },
    onTrimLocalItem: (VaultMediaItem, ClipRange, Boolean) -> Unit = { _, _, _ -> },
    onRebuildPlaylists: () -> Unit
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    var filter by remember { mutableStateOf(VaultFilter.ALL) }
    var openedFolder by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var showSortSheet by remember { mutableStateOf(false) }
    var selectedPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showBatchMoveDialog by remember { mutableStateOf(false) }
    var showBatchDeleteDialog by remember { mutableStateOf(false) }
    var selectedItemForSheet by remember { mutableStateOf<VaultMediaItem?>(null) }
    var itemToDelete by remember { mutableStateOf<VaultMediaItem?>(null) }
    var itemToMove by remember { mutableStateOf<VaultMediaItem?>(null) }
    var itemForDetails by remember { mutableStateOf<VaultMediaItem?>(null) }
    var itemToTrim by remember { mutableStateOf<VaultMediaItem?>(null) }
    var showCreateFolder by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var newFolderMode by remember { mutableStateOf(MediaMode.AUDIO) }

    val isSelectionMode = selectedPaths.isNotEmpty()

    BackHandler(enabled = isSelectionMode || openedFolder != null) {
        if (isSelectionMode) {
            selectedPaths = emptySet()
        } else {
            openedFolder = null
        }
    }

    val folderCards = remember(libraryState, filter, pinnedFolders, sortOrder) {
        val rawFolders = when (filter) {
            VaultFilter.ALL -> libraryState.audioFolders + libraryState.videoFolders
            VaultFilter.AUDIO -> libraryState.audioFolders
            VaultFilter.VIDEO -> libraryState.videoFolders
            VaultFilter.CLIPS -> emptyList()
        }
        val modeItems = libraryState.items.filter { item ->
            when (filter) {
                VaultFilter.ALL -> true
                VaultFilter.AUDIO -> item.mode == MediaMode.AUDIO
                VaultFilter.VIDEO -> item.mode == MediaMode.VIDEO
                VaultFilter.CLIPS -> item.isClip
            }
        }
        val itemsByFolder = modeItems.groupBy { it.folderName }
        val grouped = rawFolders.groupBy { it.name }

        val aggregated = grouped.mapNotNull { (folderName, entries) ->
            val count = entries.sumOf { it.itemCount }
            if (count == 0 && folderName.equals("General", ignoreCase = true)) {
                return@mapNotNull null
            }
            val totalBytes = entries.sumOf { it.totalBytes }
            val folderItems = itemsByFolder[folderName].orEmpty()
            val previewItem = folderItems.firstOrNull { !it.coverPath.isNullOrBlank() } ?: folderItems.firstOrNull()
            val previewCover = previewItem?.coverPath ?: entries.firstNotNullOfOrNull { it.previewCoverPath }
            val previewMedia = previewItem?.path ?: entries.firstNotNullOfOrNull { it.previewMediaPath }
            val previewMode = previewItem?.mode ?: entries.first().mode
            val latest = maxOf(
                entries.maxOfOrNull { it.latestModified } ?: 0L,
                folderItems.maxOfOrNull { it.lastModified } ?: 0L
            )
            AggregatedVaultFolder(
                name = folderName,
                itemCount = count,
                totalBytes = totalBytes,
                latestModified = latest,
                previewCoverPath = previewCover,
                previewMediaPath = previewMedia,
                previewMode = previewMode,
                isPinned = folderName in pinnedFolders
            )
        }

        val comparator = when (sortOrder) {
            VaultSortOrder.RECENT -> compareBy<AggregatedVaultFolder> { !it.isPinned }
                .thenByDescending { it.latestModified }
                .thenBy { it.name.lowercase() }
            VaultSortOrder.NAME_AZ -> compareBy<AggregatedVaultFolder> { !it.isPinned }
                .thenBy { it.name.lowercase() }
            VaultSortOrder.SIZE_DESC -> compareBy<AggregatedVaultFolder> { !it.isPinned }
                .thenByDescending { it.totalBytes }
                .thenBy { it.name.lowercase() }
        }
        aggregated.sortedWith(comparator)
    }

    val filteredItems = remember(libraryState.items, filter, openedFolder, query, sortOrder) {
        val base = libraryState.items.filter { item ->
            val modeOk = when (filter) {
                VaultFilter.ALL -> true
                VaultFilter.AUDIO -> item.mode == MediaMode.AUDIO
                VaultFilter.VIDEO -> item.mode == MediaMode.VIDEO
                VaultFilter.CLIPS -> item.isClip
            }
            val folderOk = openedFolder == null || filter == VaultFilter.CLIPS || item.folderName == openedFolder
            val queryOk = query.isBlank() ||
                item.name.contains(query, ignoreCase = true) ||
                item.folderName.contains(query, ignoreCase = true)
            modeOk && folderOk && queryOk
        }
        when (sortOrder) {
            VaultSortOrder.RECENT -> base.sortedByDescending { it.lastModified }
            VaultSortOrder.NAME_AZ -> base.sortedBy { it.name.lowercase() }
            VaultSortOrder.SIZE_DESC -> base.sortedByDescending { it.sizeBytes }
        }
    }

    val showingFoldersLevel = openedFolder == null && query.isBlank() && filter != VaultFilter.CLIPS
    val selectedItems = remember(filteredItems, selectedPaths) {
        if (selectedPaths.isEmpty()) emptyList()
        else filteredItems.filter { it.path in selectedPaths }
    }
    val allVisibleSelected = filteredItems.isNotEmpty() && selectedItems.size == filteredItems.size

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        if (isSelectionMode && !showingFoldersLevel) {
            // Cabecera y barra de acciones contextuales de selección múltiple
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(onClick = { selectedPaths = emptySet() }) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Cancelar selección",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = "${selectedItems.size} seleccionado(s)",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(
                    onClick = {
                        selectedPaths = if (allVisibleSelected) {
                            emptySet()
                        } else {
                            filteredItems.map { it.path }.toSet()
                        }
                    }
                ) {
                    Icon(
                        Icons.Rounded.SelectAll,
                        contentDescription = if (allVisibleSelected) "Deseleccionar todo" else "Seleccionar todo",
                        tint = if (allVisibleSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    modifier = Modifier.clickable(enabled = selectedItems.isNotEmpty()) {
                        showBatchMoveDialog = true
                    },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.DriveFileMove,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Mover",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                Surface(
                    modifier = Modifier.clickable(enabled = selectedItems.isNotEmpty()) {
                        val batch = selectedItems
                        selectedPaths = emptySet()
                        onPlaySelection(batch)
                    },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Reproducir",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                Surface(
                    modifier = Modifier.clickable(enabled = selectedItems.isNotEmpty()) {
                        val batch = selectedItems
                        selectedPaths = emptySet()
                        onEnqueueItems(batch)
                    },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.QueueMusic,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "A la cola",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                Surface(
                    modifier = Modifier.clickable(enabled = selectedItems.isNotEmpty()) {
                        showBatchDeleteDialog = true
                    },
                    shape = CircleShape,
                    color = StatusError.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, StatusError.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Delete,
                            contentDescription = null,
                            tint = StatusError,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Eliminar",
                            style = MaterialTheme.typography.labelLarge,
                            color = StatusError
                        )
                    }
                }
            }
        } else if (openedFolder == null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                ScreenTitle(
                    title = "Bóveda",
                    subtitle = "${libraryState.items.size} archivo(s) • %.1f GB libres".format(libraryState.freeStorageGb),
                    modifier = Modifier.weight(1f)
                )
                Row {
                    IconButton(onClick = { showSortSheet = true }) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Sort,
                            contentDescription = "Ordenar Bóveda",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (filteredItems.isNotEmpty()) {
                        IconButton(onClick = { onShufflePlay(filteredItems) }) {
                            Icon(
                                Icons.Rounded.Shuffle,
                                contentDescription = "Reproducir en aleatorio",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    IconButton(onClick = onRebuildPlaylists) {
                        Icon(
                            Icons.AutoMirrored.Rounded.PlaylistPlay,
                            contentDescription = "Actualizar listas .m3u8",
                            tint = StatusSuccess
                        )
                    }
                    IconButton(onClick = { showCreateFolder = true }) {
                        Icon(
                            Icons.Rounded.CreateNewFolder,
                            contentDescription = "Nueva carpeta",
                            tint = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SubScreenHeader(
                    title = openedFolder!!,
                    onBack = {
                        selectedPaths = emptySet()
                        openedFolder = null
                    },
                    modifier = Modifier.weight(1f)
                )
                Row {
                    IconButton(onClick = { showSortSheet = true }) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Sort,
                            contentDescription = "Ordenar Bóveda",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (filteredItems.isNotEmpty()) {
                        IconButton(onClick = { onShufflePlay(filteredItems) }) {
                            Icon(
                                Icons.Rounded.Shuffle,
                                contentDescription = "Reproducir en aleatorio",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Limpiar búsqueda")
                    }
                }
            },
            placeholder = {
                Text(
                    if (openedFolder == null) "Buscar por título o carpeta..."
                    else "Buscar en $openedFolder..."
                )
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer
            )
        )

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            ChipRow(
                items = VaultFilter.entries,
                selected = filter,
                labelOf = { it.label },
                onSelect = {
                    filter = it
                    selectedPaths = emptySet()
                },
                modifier = Modifier.weight(1f)
            )
            Surface(
                modifier = Modifier
                    .padding(start = 8.dp)
                    .clickable { showSortSheet = true },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            ) {
                Text(
                    text = sortOrder.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        if (showingFoldersLevel) {
            if (folderCards.isEmpty()) {
                EmptyState(
                    icon = Icons.Rounded.FolderOpen,
                    title = "Bóveda vacía",
                    text = "Tus audios y videos descargados aparecerán aquí organizados en carpetas."
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(folderCards, key = { it.name }) { folder ->
                        VaultFolderCard(
                            folder = folder,
                            onOpen = { openedFolder = folder.name },
                            onTogglePin = { onTogglePinFolder(folder.name) }
                        )
                    }
                }
            }
        } else {
            if (filteredItems.isEmpty()) {
                EmptyState(
                    icon = if (filter == VaultFilter.CLIPS) Icons.Rounded.ContentCut else Icons.Rounded.FolderOpen,
                    title = when {
                        query.isNotBlank() -> "Sin coincidencias"
                        filter == VaultFilter.CLIPS -> "Sin clips guardados"
                        else -> "Carpeta vacía"
                    },
                    text = when {
                        query.isNotBlank() -> "No se encontraron archivos para \"$query\"."
                        filter == VaultFilter.CLIPS -> "Usa «Recortar clip» en el reproductor o en cualquier archivo de tu Bóveda."
                        else -> "Aún no hay archivos en esta carpeta."
                    }
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(filteredItems, key = { it.path }) { item ->
                        val isSelected = item.path in selectedPaths
                        VaultItemCard(
                            item = item,
                            isSelectionMode = isSelectionMode,
                            isSelected = isSelected,
                            onOpen = {
                                if (isSelectionMode) {
                                    selectedPaths = if (isSelected) selectedPaths - item.path else selectedPaths + item.path
                                } else {
                                    onPlayItem(item, filteredItems)
                                }
                            },
                            onLongPress = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                selectedPaths = if (isSelected) selectedPaths - item.path else selectedPaths + item.path
                            },
                            onMoreActions = { selectedItemForSheet = item }
                        )
                    }
                }
            }
        }
    }

    // Hoja modal de ordenación de carpetas y archivos
    if (showSortSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSortSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Ordenar Bóveda",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
                for (option in VaultSortOrder.entries) {
                    val selected = option == sortOrder
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onChangeSortOrder(option)
                                showSortSheet = false
                            },
                        shape = MaterialTheme.shapes.medium,
                        color = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        border = BorderStroke(
                            1.dp,
                            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = option.label,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (selected) {
                                Text(
                                    text = "Activo",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Hoja modal limpia de acciones por archivo
    selectedItemForSheet?.let { target ->
        ModalBottomSheet(
            onDismissRequest = { selectedItemForSheet = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = target.name,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
                SheetActionRow(
                    title = "Reproducir en YtDw",
                    subtitle = "Reproductor nativo integrado",
                    icon = Icons.Rounded.PlayArrow,
                    tint = MaterialTheme.colorScheme.primary,
                    onClick = {
                        selectedItemForSheet = null
                        onPlayItem(target, filteredItems)
                    }
                )
                SheetActionRow(
                    title = "Reproducir a continuación",
                    subtitle = "Insertar justo después de la pista actual",
                    icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                    onClick = {
                        selectedItemForSheet = null
                        onPlayNextItems(listOf(target))
                    }
                )
                SheetActionRow(
                    title = "Añadir a la cola",
                    subtitle = "Agregar al final de la cola activa",
                    icon = Icons.AutoMirrored.Rounded.QueueMusic,
                    onClick = {
                        selectedItemForSheet = null
                        onEnqueueItems(listOf(target))
                    }
                )
                SheetActionRow(
                    title = "Recortar clip",
                    subtitle = "Extraer fragmento y guardar en Clips",
                    icon = Icons.Rounded.ContentCut,
                    tint = MaterialTheme.colorScheme.primary,
                    onClick = {
                        selectedItemForSheet = null
                        itemToTrim = target
                    }
                )
                SheetActionRow(
                    title = "Abrir con otra app",
                    subtitle = "Usar reproductor externo del sistema",
                    icon = Icons.AutoMirrored.Rounded.OpenInNew,
                    onClick = {
                        selectedItemForSheet = null
                        openMediaExternally(context, target)
                    }
                )
                SheetActionRow(
                    title = "Mover a otra carpeta",
                    subtitle = "Actual: ${target.folderName}",
                    icon = Icons.AutoMirrored.Rounded.DriveFileMove,
                    onClick = {
                        selectedItemForSheet = null
                        itemToMove = target
                    }
                )
                SheetActionRow(
                    title = "Compartir",
                    icon = Icons.Rounded.Share,
                    onClick = {
                        selectedItemForSheet = null
                        shareMediaExternally(context, target)
                    }
                )
                SheetActionRow(
                    title = "Detalles del archivo",
                    icon = Icons.Rounded.Info,
                    onClick = {
                        selectedItemForSheet = null
                        itemForDetails = target
                    }
                )
                SheetActionRow(
                    title = "Eliminar",
                    icon = Icons.Rounded.Delete,
                    tint = StatusError,
                    onClick = {
                        selectedItemForSheet = null
                        itemToDelete = target
                    }
                )
            }
        }
    }

    itemToTrim?.let { target ->
        ClipTrimmerBottomSheet(
            sourceTitle = target.name.substringBeforeLast('.').ifBlank { target.name },
            initialDurationSeconds = 60L,
            initialMode = target.mode,
            allowModeSwitch = false,
            showKeepOriginalToggle = true,
            localFilePathForDurationProbe = target.path,
            coverPath = target.coverPath,
            isSourceVideo = target.mode == MediaMode.VIDEO,
            onDismiss = { itemToTrim = null },
            onConfirmClip = { _, range, keepOriginal ->
                itemToTrim = null
                onTrimLocalItem(target, range, keepOriginal)
            }
        )
    }

    itemForDetails?.let { target ->
        val dateLabel = remember(target.lastModified) {
            SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(target.lastModified))
        }
        AlertDialog(
            onDismissRequest = { itemForDetails = null },
            title = { Text("Detalles", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Archivo: ${target.name}", style = MaterialTheme.typography.bodyMedium)
                    Text("Carpeta: ${target.folderName}", style = MaterialTheme.typography.bodyMedium)
                    Text("Tamaño: ${formatBytes(target.sizeBytes)}", style = MaterialTheme.typography.bodyMedium)
                    Text("Fecha: $dateLabel", style = MaterialTheme.typography.bodyMedium)
                    Text("Ubicación: ${target.path}", style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = {
                TextButton(onClick = { itemForDetails = null }) { Text("Cerrar") }
            }
        )
    }

    itemToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { itemToDelete = null },
            title = { Text("Eliminar archivo", fontWeight = FontWeight.Bold) },
            text = { Text("Se borrará '${target.name}' del almacenamiento interno. Esta acción no se puede deshacer.") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteItem(target)
                    itemToDelete = null
                }) {
                    Text("Eliminar", color = StatusError)
                }
            },
            dismissButton = {
                TextButton(onClick = { itemToDelete = null }) { Text("Cancelar") }
            }
        )
    }

    itemToMove?.let { target ->
        val folders = if (target.mode == MediaMode.AUDIO) libraryState.audioFolders else libraryState.videoFolders
        AlertDialog(
            onDismissRequest = { itemToMove = null },
            title = { Text("Mover a carpeta", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (folder in folders) {
                        Text(
                            text = "${folder.name} (${folder.itemCount})",
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onMoveItem(target, folder.name)
                                    itemToMove = null
                                }
                                .padding(vertical = 10.dp, horizontal = 8.dp),
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { itemToMove = null }) { Text("Cerrar") }
            }
        )
    }

    if (showBatchMoveDialog && selectedItems.isNotEmpty()) {
        val hasAudio = selectedItems.any { it.mode == MediaMode.AUDIO }
        val hasVideo = selectedItems.any { it.mode == MediaMode.VIDEO }
        val folderNames = buildList {
            if (hasAudio) addAll(libraryState.audioFolders.map { it.name })
            if (hasVideo) addAll(libraryState.videoFolders.map { it.name })
            if (isEmpty()) add("General")
        }.distinct()

        AlertDialog(
            onDismissRequest = { showBatchMoveDialog = false },
            title = { Text("Mover ${selectedItems.size} archivo(s)", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (folderName in folderNames) {
                        Text(
                            text = folderName,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val batch = selectedItems
                                    showBatchMoveDialog = false
                                    selectedPaths = emptySet()
                                    onMoveItems(batch, folderName)
                                }
                                .padding(vertical = 10.dp, horizontal = 8.dp),
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showBatchMoveDialog = false }) { Text("Cerrar") }
            }
        )
    }

    if (showBatchDeleteDialog && selectedItems.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { showBatchDeleteDialog = false },
            title = { Text("Eliminar ${selectedItems.size} archivo(s)", fontWeight = FontWeight.Bold) },
            text = { Text("Se borrarán ${selectedItems.size} archivo(s) del almacenamiento interno. Esta acción no se puede deshacer.") },
            confirmButton = {
                TextButton(onClick = {
                    val batch = selectedItems
                    showBatchDeleteDialog = false
                    selectedPaths = emptySet()
                    onDeleteItems(batch)
                }) {
                    Text("Eliminar", color = StatusError)
                }
            },
            dismissButton = {
                TextButton(onClick = { showBatchDeleteDialog = false }) { Text("Cancelar") }
            }
        )
    }

    if (showCreateFolder) {
        AlertDialog(
            onDismissRequest = { showCreateFolder = false },
            title = { Text("Nueva carpeta", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ChipRow(
                        items = listOf(MediaMode.AUDIO, MediaMode.VIDEO),
                        selected = newFolderMode,
                        labelOf = { if (it == MediaMode.AUDIO) "Audio" else "Video" },
                        onSelect = { newFolderMode = it }
                    )
                    OutlinedTextField(
                        value = newFolderName,
                        onValueChange = { newFolderName = it },
                        singleLine = true,
                        placeholder = { Text("Nombre de la carpeta") }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (newFolderName.isNotBlank()) {
                        onCreateFolder(newFolderMode, newFolderName.trim())
                    }
                    newFolderName = ""
                    showCreateFolder = false
                }) { Text("Crear") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateFolder = false }) { Text("Cancelar") }
            }
        )
    }
}

@Composable
private fun VaultFolderCard(
    folder: AggregatedVaultFolder,
    onOpen: () -> Unit,
    onTogglePin: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.88f)
        ),
        border = BorderStroke(
            width = 1.dp,
            color = if (folder.isPinned) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (!folder.previewCoverPath.isNullOrBlank() || !folder.previewMediaPath.isNullOrBlank()) {
                LocalMediaThumbnail(
                    filePath = folder.previewMediaPath.orEmpty(),
                    mode = folder.previewMode,
                    coverPath = folder.previewCoverPath,
                    modifier = Modifier
                        .size(58.dp)
                        .clip(RoundedCornerShape(12.dp)),
                    iconSizeDp = 26
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Folder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = folder.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (folder.isPinned) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = "Fijada",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "${folder.itemCount} archivo(s) • ${formatBytes(folder.totalBytes)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(
                onClick = onTogglePin,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.PushPin,
                    contentDescription = if (folder.isPinned) "Desfijar carpeta ${folder.name}" else "Fijar carpeta ${folder.name}",
                    tint = if (folder.isPinned) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    },
                    modifier = Modifier.size(19.dp)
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VaultItemCard(
    item: VaultMediaItem,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onOpen: () -> Unit,
    onLongPress: () -> Unit = {},
    onMoreActions: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .combinedClickable(
                onClick = onOpen,
                onLongClick = onLongPress
            ),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.36f)
            } else {
                MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.86f)
            }
        ),
        border = BorderStroke(
            width = if (isSelected) 1.4.dp else 1.dp,
            color = if (isSelected) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.8f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            LocalMediaThumbnail(
                filePath = item.path,
                mode = item.mode,
                coverPath = item.coverPath,
                modifier = Modifier
                    .size(
                        width = if (item.mode == MediaMode.VIDEO) 74.dp else 54.dp,
                        height = if (item.mode == MediaMode.VIDEO) 46.dp else 54.dp
                    )
                    .clip(RoundedCornerShape(10.dp))
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${item.folderName} • ${formatBytes(item.sizeBytes)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (isSelectionMode) {
                Icon(
                    imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = if (isSelected) "Seleccionado" else "No seleccionado",
                    tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp)
                )
            } else {
                IconButton(onClick = onMoreActions) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Más opciones",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private fun openMediaExternally(context: Context, item: VaultMediaItem) {
    runCatching {
        val file = File(item.path)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase())
            ?: if (item.mode == MediaMode.AUDIO) "audio/*" else "video/*"
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Abrir con"))
    }
}

private fun shareMediaExternally(context: Context, item: VaultMediaItem) {
    runCatching {
        val file = File(item.path)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase()) ?: "*/*"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Compartir archivo"))
    }
}
