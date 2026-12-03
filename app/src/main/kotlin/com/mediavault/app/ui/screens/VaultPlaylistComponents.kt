package com.mediavault.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.mediavault.app.data.MappedFolderEntity
import com.mediavault.app.data.VaultFolderInfo
import com.mediavault.app.data.VaultMediaItem
import com.mediavault.app.ui.UserPlaylistUi
import com.mediavault.app.ui.components.ChipRow
import com.mediavault.app.ui.components.EmptyState
import com.mediavault.app.ui.components.LocalMediaThumbnail
import com.mediavault.app.ui.components.SubScreenHeader
import com.mediavault.app.ui.components.ToggleRow
import com.mediavault.app.ui.components.formatEta
import com.mediavault.app.ui.theme.StatusError
import com.mediavault.core.model.MediaMode
import kotlinx.coroutines.delay

/**
 * Tarjeta de playlist virtual (Favoritas ♥ o lista creada por el usuario) sin duplicación física.
 */
@Composable
internal fun VirtualPlaylistCard(
    playlist: UserPlaylistUi,
    previewMediaPath: String?,
    onOpen: () -> Unit,
    onPlay: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.9f)
        ),
        border = BorderStroke(
            width = 1.dp,
            color = if (playlist.isFavorites) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.48f)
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
            if (!playlist.isFavorites && (!playlist.coverPath.isNullOrBlank() || !previewMediaPath.isNullOrBlank())) {
                LocalMediaThumbnail(
                    filePath = previewMediaPath.orEmpty(),
                    mode = MediaMode.AUDIO,
                    coverPath = playlist.coverPath,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(12.dp)),
                    iconSizeDp = 24
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (playlist.isFavorites) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (playlist.isFavorites) Icons.Rounded.Favorite else Icons.AutoMirrored.Rounded.QueueMusic,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = playlist.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${playlist.trackPaths.size} pista(s) • Orden personalizado",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (playlist.trackPaths.isNotEmpty()) {
                IconButton(onClick = onPlay) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Reproducir playlist",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }
    }
}

private class PlaylistDragDropState(
    val listState: LazyListState,
    private val itemCountProvider: () -> Int,
    private val onMoveProvider: () -> (Int, Int) -> Unit,
    private val edgeThresholdPx: Float,
    private val maxScrollPerFramePx: Float
) {
    var draggedIndex by mutableStateOf<Int?>(null)
        private set
    var draggedOffsetY by mutableFloatStateOf(0f)
        private set
    var autoScrollSpeed by mutableFloatStateOf(0f)
        private set

    fun startDrag(index: Int) {
        draggedIndex = index
        draggedOffsetY = 0f
        autoScrollSpeed = 0f
    }

    fun onDragBy(deltaY: Float) {
        val activeIdx = draggedIndex ?: return
        draggedOffsetY += deltaY
        evaluateSwapAndEdgeScroll(activeIdx)
    }

    fun onAutoScrollTick(consumedPx: Float) {
        val activeIdx = draggedIndex ?: return
        if (consumedPx != 0f) {
            draggedOffsetY += consumedPx
            evaluateSwapAndEdgeScroll(activeIdx)
        }
    }

    fun endDrag() {
        draggedIndex = null
        draggedOffsetY = 0f
        autoScrollSpeed = 0f
    }

    private fun evaluateSwapAndEdgeScroll(activeIdx: Int) {
        val layoutInfo = listState.layoutInfo
        val draggedInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.index == activeIdx } ?: return
        val draggedCenter = draggedInfo.offset + draggedOffsetY + draggedInfo.size / 2f
        val viewportStart = layoutInfo.viewportStartOffset.toFloat()
        val viewportEnd = layoutInfo.viewportEndOffset.toFloat()

        autoScrollSpeed = when {
            draggedCenter < viewportStart + edgeThresholdPx -> {
                val ratio = ((viewportStart + edgeThresholdPx - draggedCenter) / edgeThresholdPx).coerceIn(0.18f, 1f)
                -ratio * maxScrollPerFramePx
            }
            draggedCenter > viewportEnd - edgeThresholdPx -> {
                val ratio = ((draggedCenter - (viewportEnd - edgeThresholdPx)) / edgeThresholdPx).coerceIn(0.18f, 1f)
                ratio * maxScrollPerFramePx
            }
            else -> 0f
        }

        val count = itemCountProvider()
        val targetInfo = layoutInfo.visibleItemsInfo.firstOrNull { other ->
            other.index in 0 until count &&
                other.index != activeIdx &&
                draggedCenter >= other.offset &&
                draggedCenter <= (other.offset + other.size)
        }
        if (targetInfo != null) {
            val targetIdx = targetInfo.index
            onMoveProvider().invoke(activeIdx, targetIdx)
            draggedOffsetY += (draggedInfo.offset - targetInfo.offset)
            draggedIndex = targetIdx
        }
    }
}

@Composable
private fun rememberPlaylistDragDropState(
    listState: LazyListState,
    itemCount: Int,
    onMove: (Int, Int) -> Unit
): PlaylistDragDropState {
    val density = LocalDensity.current
    val edgeThresholdPx = with(density) { 74.dp.toPx() }
    val maxScrollPx = with(density) { 20.dp.toPx() }
    val latestCount by rememberUpdatedState(itemCount)
    val latestMove by rememberUpdatedState(onMove)

    val state = remember(listState) {
        PlaylistDragDropState(
            listState = listState,
            itemCountProvider = { latestCount },
            onMoveProvider = { latestMove },
            edgeThresholdPx = edgeThresholdPx,
            maxScrollPerFramePx = maxScrollPx
        )
    }

    LaunchedEffect(state.draggedIndex != null) {
        while (state.draggedIndex != null) {
            val speed = state.autoScrollSpeed
            if (speed != 0f) {
                val consumed = listState.scrollBy(speed)
                state.onAutoScrollTick(consumed)
            }
            delay(16L)
        }
    }
    return state
}

/**
 * Vista detallada de una playlist virtual con reproducción en secuencia exacta,
 * arrastre persistente con auto-scroll (soporta 120+ canciones), botones rápidos subir/bajar,
 * adición de pistas y exportación `.m3u8`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VirtualPlaylistDetailView(
    playlist: UserPlaylistUi,
    resolvedItems: List<VaultMediaItem>,
    allLibraryItems: List<VaultMediaItem>,
    onBack: () -> Unit,
    onPlayFromIndex: (Int) -> Unit,
    onShufflePlay: () -> Unit,
    onReorder: (Int, Int) -> Unit,
    onRemoveTrack: (String) -> Unit,
    onAddTracks: (List<String>) -> Unit,
    onRenamePlaylist: (String) -> Unit,
    onDeletePlaylist: () -> Unit,
    onExportM3u8: () -> Unit
) {
    var showAddTracksSheet by remember(playlist.id) { mutableStateOf(false) }
    var showRenameRow by remember(playlist.id) { mutableStateOf(false) }
    var renameText by remember(playlist.id, playlist.name) { mutableStateOf(playlist.name) }
    var confirmDelete by remember(playlist.id) { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val dragState = rememberPlaylistDragDropState(
        listState = listState,
        itemCount = resolvedItems.size,
        onMove = onReorder
    )

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SubScreenHeader(
                title = playlist.name,
                onBack = onBack,
                modifier = Modifier.weight(1f)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { showAddTracksSheet = true }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                        contentDescription = "Añadir canciones a playlist",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                if (!playlist.isFavorites) {
                    IconButton(onClick = { showRenameRow = !showRenameRow }) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Renombrar playlist",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { confirmDelete = !confirmDelete }) {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = "Eliminar playlist",
                            tint = StatusError
                        )
                    }
                }
            }
        }

        AnimatedVisibility(visible = showRenameRow && !playlist.isFavorites) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    placeholder = { Text("Nuevo nombre de playlist") },
                    modifier = Modifier.weight(1f)
                )
                FilledTonalButton(
                    onClick = {
                        val clean = renameText.trim()
                        if (clean.isNotEmpty()) {
                            onRenamePlaylist(clean)
                            showRenameRow = false
                        }
                    },
                    enabled = renameText.trim().isNotEmpty()
                ) {
                    Text("Guardar")
                }
            }
        }

        AnimatedVisibility(visible = confirmDelete && !playlist.isFavorites) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = StatusError.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, StatusError.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "¿Eliminar playlist? (tus archivos no se borran)",
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusError,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { confirmDelete = false }) { Text("No") }
                    TextButton(onClick = onDeletePlaylist) { Text("Eliminar", color = StatusError) }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = { onPlayFromIndex(0) },
                enabled = resolvedItems.isNotEmpty(),
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Reproducir en orden")
            }
            FilledTonalButton(
                onClick = onShufflePlay,
                enabled = resolvedItems.isNotEmpty()
            ) {
                Icon(Icons.Rounded.Shuffle, contentDescription = "Aleatorio", modifier = Modifier.size(18.dp))
            }
            FilledTonalButton(
                onClick = onExportM3u8,
                enabled = resolvedItems.isNotEmpty()
            ) {
                Icon(Icons.Rounded.SaveAlt, contentDescription = "Exportar .m3u8", modifier = Modifier.size(18.dp))
            }
        }

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${resolvedItems.size} pista(s) en secuencia guardada",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (resolvedItems.size > 1) {
                Text(
                    text = "Arrastra ☰ para ordenar",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        if (resolvedItems.isEmpty()) {
            EmptyState(
                icon = if (playlist.isFavorites) Icons.Rounded.Favorite else Icons.AutoMirrored.Rounded.QueueMusic,
                title = "Playlist vacía",
                text = "Toca el botón + arriba para añadir canciones de tu Bóveda o marca pistas con ♥."
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                itemsIndexed(resolvedItems, key = { _, item -> item.path }) { index, item ->
                    val currentIndex by rememberUpdatedState(index)
                    val isDragged = dragState.draggedIndex == index
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .zIndex(if (isDragged) 2f else 0f)
                            .graphicsLayer {
                                translationY = if (isDragged) dragState.draggedOffsetY else 0f
                                scaleX = if (isDragged) 1.02f else 1f
                                scaleY = if (isDragged) 1.02f else 1f
                                shadowElevation = if (isDragged) 14f else 0f
                            }
                            .clickable { onPlayFromIndex(index) },
                        shape = MaterialTheme.shapes.medium,
                        color = if (isDragged) {
                            MaterialTheme.colorScheme.surfaceContainerHighest
                        } else {
                            MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.88f)
                        },
                        border = BorderStroke(
                            width = if (isDragged) 1.4.dp else 1.dp,
                            color = if (isDragged) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f)
                            }
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .pointerInput(item.path) {
                                        detectVerticalDragGestures(
                                            onDragStart = { dragState.startDrag(currentIndex) },
                                            onDragEnd = { dragState.endDrag() },
                                            onDragCancel = { dragState.endDrag() },
                                            onVerticalDrag = { change, dragAmount ->
                                                change.consume()
                                                dragState.onDragBy(dragAmount)
                                            }
                                        )
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DragHandle,
                                    contentDescription = "Arrastrar pista",
                                    tint = if (isDragged) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            LocalMediaThumbnail(
                                filePath = item.path,
                                mode = item.mode,
                                coverPath = item.coverPath,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(10.dp)),
                                iconSizeDp = 20
                            )

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.cleanTitle?.takeIf { it.isNotBlank() } ?: item.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val sub = buildString {
                                    append("${index + 1}. ")
                                    append(item.artist?.takeIf { it.isNotBlank() } ?: item.folderName)
                                    if (item.durationMs > 0L) {
                                        append(" • ")
                                        append(formatEta(item.durationMs / 1000L))
                                    }
                                }
                                Text(
                                    text = sub,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            if (index > 0) {
                                IconButton(
                                    onClick = { onReorder(index, index - 1) },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.KeyboardArrowUp,
                                        contentDescription = "Subir en la playlist",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            if (index < resolvedItems.lastIndex) {
                                IconButton(
                                    onClick = { onReorder(index, index + 1) },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = "Bajar en la playlist",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            IconButton(
                                onClick = { onRemoveTrack(item.path) },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.RemoveCircleOutline,
                                    contentDescription = "Quitar de la playlist",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddTracksSheet) {
        var searchFilter by remember { mutableStateOf("") }
        val existingSet = remember(playlist.trackPaths) { playlist.trackPaths.toSet() }
        var pickedPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
        val candidates = remember(allLibraryItems, existingSet, searchFilter) {
            allLibraryItems.filter { item ->
                item.path !in existingSet &&
                    (searchFilter.isBlank() ||
                        item.displayTitle.contains(searchFilter, ignoreCase = true) ||
                        item.name.contains(searchFilter, ignoreCase = true) ||
                        item.artist.orEmpty().contains(searchFilter, ignoreCase = true))
            }
        }

        ModalBottomSheet(
            onDismissRequest = { showAddTracksSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.76f)
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Añadir a ${playlist.name}",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                OutlinedTextField(
                    value = searchFilter,
                    onValueChange = { searchFilter = it },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    placeholder = { Text("Filtrar canciones disponibles...") },
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(candidates, key = { it.path }) { cand ->
                        val checked = cand.path in pickedPaths
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    pickedPaths = if (checked) pickedPaths - cand.path else pickedPaths + cand.path
                                },
                            shape = MaterialTheme.shapes.medium,
                            color = if (checked) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            }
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
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = cand.cleanTitle?.takeIf { it.isNotBlank() } ?: cand.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = cand.artist?.takeIf { it.isNotBlank() } ?: cand.folderName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
                Button(
                    onClick = {
                        onAddTracks(pickedPaths.toList())
                        showAddTracksSheet = false
                    },
                    enabled = pickedPaths.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Añadir ${pickedPaths.size} pista(s)")
                }
            }
        }
    }
}

/**
 * Hoja modal unificada para importar archivos locales a la Bóveda, vincular/mapear carpetas del
 * teléfono sin duplicar archivos y configurar el escudo anti-basura (duración mínima y WhatsApp).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ImportAndMappedFoldersSheet(
    audioFolders: List<VaultFolderInfo>,
    mappedFolders: List<MappedFolderEntity>,
    suggestedLocalFolders: List<Pair<String, String>>,
    minMappedAudioDurationSec: Int,
    excludeNoisyFolders: Boolean,
    hiddenByNoiseShieldCount: Int,
    onDismiss: () -> Unit,
    onRequestImportFiles: (targetFolder: String) -> Unit,
    onRequestPickExternalFolder: (includeVideo: Boolean) -> Unit,
    onLinkLocalFolder: (path: String, label: String, includeVideo: Boolean) -> Unit,
    onUnlinkLocalFolder: (dirPath: String) -> Unit,
    onSetMinMappedAudioDurationSec: (Int) -> Unit,
    onSetExcludeNoisyFolders: (Boolean) -> Unit
) {
    var importTargetFolder by remember { mutableStateOf("General") }
    var includeVideoInMapped by remember { mutableStateOf(false) }
    val folderChoices = remember(audioFolders) {
        (listOf("General") + audioFolders.map { it.name }.filter { !it.equals("General", ignoreCase = true) }).distinct()
    }
    val mappedPathsSet = remember(mappedFolders) { mappedFolders.map { it.dirPath }.toSet() }
    val durationShieldOptions = listOf(0, 15, 30, 60, 120)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Importar y carpetas locales",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            // Sección 1: Vincular carpetas existentes del teléfono (0 bytes duplicados)
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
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
                        Icon(
                            Icons.Rounded.FolderOpen,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Vincular carpetas del teléfono",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Lee tu música directamente sin copiar ni mover archivos",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    ToggleRow(
                        title = "Incluir videos al vincular",
                        subtitle = "Por defecto mapea solo canciones y audios",
                        checked = includeVideoInMapped,
                        onCheckedChange = { includeVideoInMapped = it }
                    )

                    val unlinkedSuggestions = suggestedLocalFolders.filter { (_, path) -> path !in mappedPathsSet }
                    if (unlinkedSuggestions.isNotEmpty()) {
                        Text(
                            text = "Carpetas detectadas en el dispositivo",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        ChipRow<Pair<String, String>?>(
                            items = unlinkedSuggestions,
                            selected = null,
                            labelOf = { it?.first?.let { name -> "+ $name" }.orEmpty() },
                            onSelect = { chosen ->
                                if (chosen != null) {
                                    onLinkLocalFolder(chosen.second, chosen.first, includeVideoInMapped)
                                }
                            }
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onRequestPickExternalFolder(includeVideoInMapped)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Elegir cualquier carpeta del teléfono")
                    }

                    if (mappedFolders.isNotEmpty()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
                        Text(
                            text = "Carpetas vinculadas (${mappedFolders.size})",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        for (mapped in mappedFolders) {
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
                                    Icon(
                                        Icons.Rounded.Folder,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column {
                                        Text(
                                            text = mapped.displayName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = mapped.dirPath,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                IconButton(onClick = { onUnlinkLocalFolder(mapped.dirPath) }) {
                                    Icon(
                                        Icons.Rounded.LinkOff,
                                        contentDescription = "Desvincular carpeta",
                                        tint = StatusError
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Sección 2: Escudo anti-basura (audios cortos de WhatsApp / memes / tonos)
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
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
                        Icon(
                            Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Escudo anti-basura (WhatsApp / memes)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (hiddenByNoiseShieldCount > 0) {
                                    "$hiddenByNoiseShieldCount audio(s) corto(s) filtrado(s) actualmente"
                                } else {
                                    "Oculta notas de voz, memes cortos y tonos en carpetas vinculadas"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Text(
                        text = "Duración mínima en carpetas vinculadas",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    ChipRow(
                        items = durationShieldOptions,
                        selected = durationShieldOptions.minByOrNull { kotlin.math.abs(it - minMappedAudioDurationSec) } ?: 30,
                        labelOf = { if (it == 0) "Sin filtro" else "≥ ${it}s" },
                        onSelect = onSetMinMappedAudioDurationSec
                    )

                    ToggleRow(
                        title = "Omitir carpetas ruidosas",
                        subtitle = "Ignora WhatsApp Audio, Notifications, Ringtones y Recordings",
                        checked = excludeNoisyFolders,
                        onCheckedChange = onSetExcludeNoisyFolders
                    )
                }
            }

            // Sección 3: Importar archivos individuales copiándolos dentro de Download/YtDw/
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Importar archivos a la Bóveda",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    ChipRow(
                        items = folderChoices,
                        selected = importTargetFolder,
                        labelOf = { it },
                        onSelect = { importTargetFolder = it }
                    )
                    Button(
                        onClick = {
                            onDismiss()
                            onRequestImportFiles(importTargetFolder)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Importar audios o videos")
                    }
                }
            }
        }
    }
}
