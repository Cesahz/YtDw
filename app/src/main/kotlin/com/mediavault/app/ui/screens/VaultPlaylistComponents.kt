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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.mediavault.app.R
import com.mediavault.app.data.VaultMediaItem
import com.mediavault.app.ui.UserPlaylistUi
import com.mediavault.app.ui.components.EmptyState
import com.mediavault.app.ui.components.LocalMediaThumbnail
import com.mediavault.app.ui.components.SheetActionRow
import com.mediavault.app.ui.components.SubScreenHeader
import com.mediavault.app.ui.components.VerticalFastScrollbar
import com.mediavault.app.ui.components.formatEta
import com.mediavault.app.ui.theme.StatusError
import com.mediavault.core.model.MediaMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Tarjeta de playlist virtual (Favoritas o lista creada por el usuario) sin duplicación física.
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
                    text = if (playlist.isFavorites) {
                        stringResource(R.string.vault_favorites_playlist_name)
                    } else {
                        playlist.name
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.vault_playlist_card_subtitle, playlist.trackPaths.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (playlist.trackPaths.isNotEmpty()) {
                IconButton(onClick = onPlay) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(R.string.vault_playlist_play_cd),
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
    private val headerCount: Int,
    private val itemCountProvider: () -> Int,
    private val onMoveProvider: () -> (Int, Int) -> Unit,
    private val edgeThresholdPx: Float,
    private val maxScrollPerFramePx: Float
) {
    var draggedIndex by mutableStateOf<Int?>(null)
        private set
    var draggedKey by mutableStateOf<Any?>(null)
        private set
    var draggedOffsetY by mutableFloatStateOf(0f)
        private set
    var autoScrollSpeed by mutableFloatStateOf(0f)
        private set

    fun startDrag(index: Int, key: Any) {
        draggedIndex = index
        draggedKey = key
        draggedOffsetY = 0f
        autoScrollSpeed = 0f
    }

    fun onDragBy(deltaY: Float) {
        val activeIdx = draggedIndex ?: return
        val activeKey = draggedKey ?: return
        draggedOffsetY += deltaY
        evaluateSwapAndEdgeScroll(activeIdx, activeKey)
    }

    fun onAutoScrollTick(consumedPx: Float) {
        val activeIdx = draggedIndex ?: return
        val activeKey = draggedKey ?: return
        if (consumedPx != 0f) {
            draggedOffsetY += consumedPx
            evaluateSwapAndEdgeScroll(activeIdx, activeKey)
        }
    }

    fun endDrag() {
        draggedIndex = null
        draggedKey = null
        draggedOffsetY = 0f
        autoScrollSpeed = 0f
    }

    private fun evaluateSwapAndEdgeScroll(activeIdx: Int, activeKey: Any) {
        val layoutInfo = listState.layoutInfo
        val draggedInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.key == activeKey } ?: return
        // Si Compose todavía está aplicando el swap del frame anterior, esperamos a que el layout coincida
        if (draggedInfo.index - headerCount != activeIdx) return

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
            val trackIdx = other.index - headerCount
            trackIdx in 0 until count &&
                trackIdx != activeIdx &&
                draggedCenter >= other.offset &&
                draggedCenter <= (other.offset + other.size)
        }
        if (targetInfo != null) {
            val targetIdx = targetInfo.index - headerCount
            val firstVisIdx = listState.firstVisibleItemIndex
            val firstVisOffset = listState.firstVisibleItemScrollOffset
            onMoveProvider().invoke(activeIdx, targetIdx)
            draggedOffsetY += (draggedInfo.offset - targetInfo.offset)
            draggedIndex = targetIdx
            // Evita el salto de ancla de LazyColumn al intercambiar el primer elemento visible
            if (firstVisIdx == activeIdx + headerCount || firstVisIdx == targetIdx + headerCount) {
                listState.requestScrollToItem(firstVisIdx, firstVisOffset)
            }
        }
    }
}

@Composable
private fun rememberPlaylistDragDropState(
    listState: LazyListState,
    itemCount: Int,
    headerCount: Int = 1,
    onMove: (Int, Int) -> Unit
): PlaylistDragDropState {
    val density = LocalDensity.current
    val edgeThresholdPx = with(density) { 74.dp.toPx() }
    val maxScrollPx = with(density) { 20.dp.toPx() }
    val latestCount by rememberUpdatedState(itemCount)
    val latestMove by rememberUpdatedState(onMove)

    val state = remember(listState, headerCount) {
        PlaylistDragDropState(
            listState = listState,
            headerCount = headerCount,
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
 * Vista detallada de una playlist virtual con reproducción directa, arrastre persistente con
 * auto-scroll y ancla superior (corrige el desplazamiento del elemento 0), botón visible
 * `+ Añadir` y hoja de opciones con descripciones claras (incluyendo exportación `.m3u8`).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VirtualPlaylistDetailView(
    playlist: UserPlaylistUi,
    resolvedItems: List<VaultMediaItem>,
    allLibraryItems: List<VaultMediaItem>,
    activePlayingPath: String? = null,
    isPlayerPlaying: Boolean = false,
    onBack: () -> Unit,
    onPlayFromIndex: (Int) -> Unit,
    onShufflePlay: () -> Unit,
    onReorder: (Int, Int) -> Unit,
    onAddTracks: (List<String>) -> Unit,
    onRenamePlaylist: (String) -> Unit,
    onDeletePlaylist: () -> Unit,
    onExportM3u8: () -> Unit,
    onSyncPlaylist: () -> Unit = {},
    onTrackMoreActions: (VaultMediaItem) -> Unit = {}
) {
    var showAddTracksSheet by remember(playlist.id) { mutableStateOf(false) }
    var showOptionsSheet by remember(playlist.id) { mutableStateOf(false) }
    var showRenameRow by remember(playlist.id) { mutableStateOf(false) }
    var renameText by remember(playlist.id, playlist.name) { mutableStateOf(playlist.name) }
    var confirmDelete by remember(playlist.id) { mutableStateOf(false) }
    var showSearchBar by remember(playlist.id) { mutableStateOf(false) }
    var filterQuery by remember(playlist.id) { mutableStateOf("") }

    val coroutineScope = rememberCoroutineScope()
    val isFiltering = filterQuery.isNotBlank()
    val indexedItems = remember(resolvedItems, filterQuery) {
        val clean = filterQuery.trim().lowercase()
        if (clean.isEmpty()) {
            resolvedItems.mapIndexed { idx, item -> idx to item }
        } else {
            resolvedItems.mapIndexedNotNull { idx, item ->
                val matches = item.displayTitle.lowercase().contains(clean) ||
                    item.name.lowercase().contains(clean) ||
                    item.artist.orEmpty().lowercase().contains(clean)
                if (matches) idx to item else null
            }
        }
    }
    val activeTrackOriginalIndex = remember(resolvedItems, activePlayingPath) {
        if (activePlayingPath.isNullOrBlank()) -1
        else resolvedItems.indexOfFirst { it.path == activePlayingPath }
    }

    val listState = rememberLazyListState()
    val dragState = rememberPlaylistDragDropState(
        listState = listState,
        itemCount = resolvedItems.size,
        headerCount = 1,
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
            if (resolvedItems.isNotEmpty()) {
                IconButton(
                    onClick = {
                        showSearchBar = !showSearchBar
                        if (!showSearchBar) filterQuery = ""
                    }
                ) {
                    Icon(
                        imageVector = if (showSearchBar) Icons.Rounded.Close else Icons.Rounded.Search,
                        contentDescription = stringResource(
                            if (showSearchBar) R.string.vault_playlist_close_search_cd
                            else R.string.vault_playlist_search_cd
                        ),
                        tint = if (showSearchBar || isFiltering) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    )
                }
            }
            IconButton(onClick = { showOptionsSheet = true }) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = stringResource(R.string.vault_playlist_options_cd),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        AnimatedVisibility(visible = showSearchBar) {
            OutlinedTextField(
                value = filterQuery,
                onValueChange = { filterQuery = it },
                singleLine = true,
                placeholder = { Text(stringResource(R.string.vault_playlist_search_placeholder)) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                trailingIcon = if (filterQuery.isNotEmpty()) {
                    {
                        IconButton(onClick = { filterQuery = "" }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.common_action_clear_search),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    null
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
            )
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
                    placeholder = { Text(stringResource(R.string.vault_playlist_rename_placeholder)) },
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
                    Text(stringResource(R.string.common_action_save))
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
                        text = stringResource(R.string.vault_playlist_delete_confirm_inline),
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusError,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.common_action_no)) }
                    TextButton(onClick = onDeletePlaylist) {
                        Text(stringResource(R.string.common_action_delete), color = StatusError)
                    }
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
                Text(stringResource(R.string.vault_action_play))
            }
            FilledTonalButton(
                onClick = onShufflePlay,
                enabled = resolvedItems.isNotEmpty(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Icon(
                    Icons.Rounded.Shuffle,
                    contentDescription = stringResource(R.string.vault_playlist_shuffle_cd),
                    modifier = Modifier.size(18.dp)
                )
            }
            FilledTonalButton(
                onClick = { showAddTracksSheet = true },
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Icon(
                    Icons.Rounded.Add,
                    contentDescription = stringResource(R.string.vault_playlist_add_tracks_cd),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.vault_action_add))
            }
        }

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isFiltering) {
                    stringResource(
                        R.string.vault_playlist_count_filtered,
                        indexedItems.size,
                        resolvedItems.size
                    )
                } else {
                    stringResource(R.string.vault_playlist_count_saved, resolvedItems.size)
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (activeTrackOriginalIndex >= 0 && !isFiltering) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable {
                            coroutineScope.launch {
                                listState.animateScrollToItem(activeTrackOriginalIndex + 1)
                            }
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = stringResource(
                                if (isPlayerPlaying) R.string.vault_playlist_now_playing_pill
                                else R.string.vault_playlist_paused_pill,
                                activeTrackOriginalIndex + 1
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            } else if (!isFiltering && resolvedItems.size > 1) {
                Text(
                    text = stringResource(R.string.vault_playlist_reorder_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        if (resolvedItems.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                EmptyState(
                    icon = if (playlist.isFavorites) Icons.Rounded.Favorite else Icons.AutoMirrored.Rounded.QueueMusic,
                    title = stringResource(R.string.vault_playlist_empty_title),
                    text = stringResource(R.string.vault_playlist_empty_text)
                )
                FilledTonalButton(onClick = { showAddTracksSheet = true }) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.vault_playlist_add_tracks))
                }
            }
        } else if (indexedItems.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                EmptyState(
                    icon = Icons.Rounded.Search,
                    title = stringResource(R.string.vault_empty_no_matches_title),
                    text = stringResource(R.string.vault_playlist_no_matches_text, filterQuery.trim())
                )
                FilledTonalButton(onClick = { filterQuery = "" }) {
                    Text(stringResource(R.string.common_action_clear_search))
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(
                        end = if (indexedItems.size >= 8) 16.dp else 0.dp,
                        bottom = 24.dp
                    )
                ) {
                    // Ancla fija superior: impide que LazyColumn re-ancle el viewport al arrastrar el índice 0
                    item(key = "playlist_top_anchor") {
                        Spacer(Modifier.height(1.dp))
                    }
                    items(indexedItems, key = { (_, item) -> item.path }) { (originalIndex, item) ->
                        val currentIndex by rememberUpdatedState(originalIndex)
                        val isDragged = !isFiltering && dragState.draggedKey == item.path
                        val isNowPlaying = activePlayingPath != null && item.path == activePlayingPath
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
                                .clickable { onPlayFromIndex(originalIndex) },
                            shape = MaterialTheme.shapes.medium,
                            color = when {
                                isDragged -> MaterialTheme.colorScheme.surfaceContainerHighest
                                isNowPlaying -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.24f)
                                else -> MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.88f)
                            },
                            border = BorderStroke(
                                width = if (isDragged || isNowPlaying) 1.4.dp else 1.dp,
                                color = when {
                                    isDragged -> MaterialTheme.colorScheme.primary
                                    isNowPlaying -> MaterialTheme.colorScheme.primary.copy(alpha = 0.78f)
                                    else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f)
                                }
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (!isFiltering) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .pointerInput(item.path) {
                                                detectVerticalDragGestures(
                                                    onDragStart = { dragState.startDrag(currentIndex, item.path) },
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
                                            contentDescription = stringResource(R.string.vault_playlist_drag_cd),
                                            tint = if (isDragged) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }

                                LocalMediaThumbnail(
                                    filePath = item.path,
                                    mode = item.mode,
                                    coverPath = item.coverPath,
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(RoundedCornerShape(10.dp)),
                                    iconSizeDp = 20
                                )

                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        if (isNowPlaying) {
                                            Icon(
                                                imageVector = Icons.Rounded.GraphicEq,
                                                contentDescription = stringResource(
                                                    if (isPlayerPlaying) R.string.vault_status_playing_cd
                                                    else R.string.vault_status_paused
                                                ),
                                                tint = if (isPlayerPlaying) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
                                                },
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                        Text(
                                            text = item.cleanTitle?.takeIf { it.isNotBlank() } ?: item.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = if (isNowPlaying) FontWeight.SemiBold else FontWeight.Medium,
                                            color = if (isNowPlaying) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    val sub = buildString {
                                        append("${originalIndex + 1}. ")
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

                                if (!isFiltering && originalIndex > 0) {
                                    IconButton(
                                        onClick = { onReorder(originalIndex, originalIndex - 1) },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.KeyboardArrowUp,
                                            contentDescription = stringResource(R.string.vault_playlist_move_up_cd),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                if (!isFiltering && originalIndex < resolvedItems.lastIndex) {
                                    IconButton(
                                        onClick = { onReorder(originalIndex, originalIndex + 1) },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.KeyboardArrowDown,
                                            contentDescription = stringResource(R.string.vault_playlist_move_down_cd),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { onTrackMoreActions(item) },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MoreVert,
                                        contentDescription = stringResource(R.string.vault_playlist_track_more_cd),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                VerticalFastScrollbar(
                    listState = listState,
                    itemCount = indexedItems.size,
                    headerCount = 1,
                    minItemsToShow = 8,
                    labelForIndex = { idx ->
                        val original = indexedItems.getOrNull(idx)?.first ?: idx
                        "#${original + 1} / ${resolvedItems.size}"
                    },
                    modifier = Modifier.align(Alignment.CenterEnd)
                )
            }
        }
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
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = if (playlist.isFavorites) {
                        stringResource(R.string.vault_favorites_playlist_name)
                    } else {
                        playlist.name
                    },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
                SheetActionRow(
                    title = stringResource(R.string.vault_playlist_add_tracks),
                    subtitle = stringResource(R.string.vault_playlist_opt_add_subtitle),
                    icon = Icons.Rounded.Add,
                    tint = MaterialTheme.colorScheme.primary,
                    onClick = {
                        showOptionsSheet = false
                        showAddTracksSheet = true
                    }
                )
                if (!playlist.isFavorites) {
                    SheetActionRow(
                        title = stringResource(R.string.vault_playlist_opt_sync_title),
                        subtitle = stringResource(
                            if (!playlist.sourceUrl.isNullOrBlank()) {
                                R.string.vault_playlist_opt_sync_subtitle_source
                            } else {
                                R.string.vault_playlist_opt_sync_subtitle_manual
                            }
                        ),
                        icon = Icons.Rounded.Sync,
                        tint = MaterialTheme.colorScheme.primary,
                        onClick = {
                            showOptionsSheet = false
                            onSyncPlaylist()
                        }
                    )
                    SheetActionRow(
                        title = stringResource(R.string.vault_playlist_opt_rename_title),
                        subtitle = stringResource(R.string.vault_playlist_opt_rename_subtitle),
                        icon = Icons.Rounded.Edit,
                        onClick = {
                            showOptionsSheet = false
                            showRenameRow = true
                        }
                    )
                }
                if (resolvedItems.isNotEmpty()) {
                    SheetActionRow(
                        title = stringResource(R.string.vault_playlist_opt_export_title),
                        subtitle = stringResource(R.string.vault_playlist_opt_export_subtitle),
                        icon = Icons.Rounded.SaveAlt,
                        onClick = {
                            showOptionsSheet = false
                            onExportM3u8()
                        }
                    )
                }
                if (!playlist.isFavorites) {
                    SheetActionRow(
                        title = stringResource(R.string.vault_playlist_opt_delete_title),
                        subtitle = stringResource(R.string.vault_playlist_opt_delete_subtitle),
                        icon = Icons.Rounded.Delete,
                        tint = StatusError,
                        onClick = {
                            showOptionsSheet = false
                            confirmDelete = true
                        }
                    )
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
                    text = stringResource(R.string.vault_playlist_add_sheet_title, playlist.name),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                OutlinedTextField(
                    value = searchFilter,
                    onValueChange = { searchFilter = it },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    placeholder = { Text(stringResource(R.string.vault_playlist_add_sheet_placeholder)) },
                    modifier = Modifier.fillMaxWidth()
                )
                val addListState = rememberLazyListState()
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    LazyColumn(
                        state = addListState,
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(end = if (candidates.size >= 10) 16.dp else 0.dp)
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
                    VerticalFastScrollbar(
                        listState = addListState,
                        itemCount = candidates.size,
                        minItemsToShow = 10,
                        labelForIndex = { idx ->
                            candidates.getOrNull(idx)?.displayTitle?.firstOrNull()?.uppercase() ?: "#${idx + 1}"
                        },
                        modifier = Modifier.align(Alignment.CenterEnd)
                    )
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
                    Text(stringResource(R.string.vault_playlist_add_sheet_cta, pickedPaths.size))
                }
            }
        }
    }
}
