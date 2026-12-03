package com.mediavault.app.ui.screens

import android.content.Context
import android.content.Intent
import android.webkit.MimeTypeMap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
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
import com.mediavault.app.ui.UserPlaylistUi
import com.mediavault.app.ui.VaultLibraryUiState
import com.mediavault.app.ui.VaultSubTab
import com.mediavault.app.ui.components.ChipRow
import com.mediavault.app.ui.components.ClipTrimmerBottomSheet
import com.mediavault.app.ui.components.EmptyState
import com.mediavault.app.ui.components.LocalMediaThumbnail
import com.mediavault.app.ui.components.ScreenTitle
import com.mediavault.app.ui.components.SheetActionRow
import com.mediavault.app.ui.components.SubScreenHeader
import com.mediavault.app.ui.components.ToggleRow
import com.mediavault.app.ui.components.formatBytes
import com.mediavault.app.ui.components.formatEta
import com.mediavault.app.ui.theme.StatusError
import com.mediavault.app.ui.theme.StatusSuccess
import com.mediavault.core.library.DurationFilter
import com.mediavault.core.model.ClipRange
import com.mediavault.core.model.MediaMode
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class AggregatedVaultFolder(
    val name: String,
    val itemCount: Int,
    val audioCount: Int,
    val videoCount: Int,
    val totalBytes: Long,
    val latestModified: Long,
    val previewCoverPath: String?,
    val previewMediaPath: String?,
    val previewMode: MediaMode,
    val isPinned: Boolean,
    val isMappedExternal: Boolean
)

private data class ArtistGroup(
    val name: String,
    val items: List<VaultMediaItem>,
    val previewCoverPath: String?,
    val previewMediaPath: String?
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultScreen(
    libraryState: VaultLibraryUiState,
    pinnedFolders: Set<String> = emptySet(),
    sortOrder: VaultSortOrder = VaultSortOrder.RECENT,
    selectedSubTab: VaultSubTab? = null,
    onSelectSubTab: ((VaultSubTab) -> Unit)? = null,
    hoistedOpenFolder: String? = null,
    onChangeOpenFolder: ((String?) -> Unit)? = null,
    hoistedOpenPlaylistId: Long? = null,
    onChangeOpenPlaylistId: ((Long?) -> Unit)? = null,
    suggestedLocalFolders: List<Pair<String, String>> = emptyList(),
    minMappedAudioDurationSec: Int = 30,
    excludeNoisyFolders: Boolean = true,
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
    onRebuildPlaylists: () -> Unit,
    onToggleFavorite: (String) -> Unit = {},
    onCreateVirtualPlaylist: (String, List<String>) -> Unit = { _, _ -> },
    onRenameVirtualPlaylist: (Long, String) -> Unit = { _, _ -> },
    onDeleteVirtualPlaylist: (Long) -> Unit = {},
    onAddTracksToPlaylist: (Long, List<String>) -> Unit = { _, _ -> },
    onRemoveTrackFromPlaylist: (Long, String) -> Unit = { _, _ -> },
    onReorderPlaylistTrack: (Long, Int, Int) -> Unit = { _, _, _ -> },
    onPlayVirtualPlaylist: (UserPlaylistUi, Int, Boolean) -> Unit = { _, _, _ -> },
    onExportVirtualPlaylistM3u8: (UserPlaylistUi) -> Unit = {},
    onImportLocalFilesToFolder: (List<String>, String, Boolean) -> Unit = { _, _, _ -> },
    onLinkLocalFolder: (String, String, Boolean) -> Unit = { _, _, _ -> },
    onUnlinkLocalFolder: (String) -> Unit = {},
    onSetMinMappedAudioDurationSec: (Int) -> Unit = {},
    onSetExcludeNoisyFolders: (Boolean) -> Unit = {},
    onUpdateTrackMetadata: (VaultMediaItem, String, String) -> Unit = { _, _, _ -> }
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current

    var localSubTab by remember { mutableStateOf(VaultSubTab.FOLDERS) }
    val activeSubTab = selectedSubTab ?: localSubTab
    val setActiveSubTab: (VaultSubTab) -> Unit = { next ->
        localSubTab = next
        onSelectSubTab?.invoke(next)
    }

    var localOpenFolder by remember { mutableStateOf<String?>(null) }
    val openedFolder = if (onChangeOpenFolder != null) hoistedOpenFolder else localOpenFolder
    val setOpenedFolder: (String?) -> Unit = { next ->
        localOpenFolder = next
        onChangeOpenFolder?.invoke(next)
    }

    var localOpenPlaylistId by remember { mutableStateOf<Long?>(null) }
    val openedPlaylistId = if (onChangeOpenPlaylistId != null) hoistedOpenPlaylistId else localOpenPlaylistId
    val setOpenedPlaylistId: (Long?) -> Unit = { next ->
        localOpenPlaylistId = next
        onChangeOpenPlaylistId?.invoke(next)
    }

    var openedArtist by remember { mutableStateOf<String?>(null) }
    var durationFilter by remember { mutableStateOf(DurationFilter.ALL) }
    var query by remember { mutableStateOf("") }
    var showSortSheet by remember { mutableStateOf(false) }
    var showAddMenuSheet by remember { mutableStateOf(false) }
    var showLocalExplorer by remember { mutableStateOf(false) }
    var explorerTargetFolder by remember { mutableStateOf<String?>(null) }
    var explorerInitialDirPath by remember { mutableStateOf<String?>(null) }
    val openExplorerFor: (String?, String?) -> Unit = { target, startDir ->
        explorerTargetFolder = target
        explorerInitialDirPath = startDir
        showLocalExplorer = true
    }

    var selectedPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showBatchMoveDialog by remember { mutableStateOf(false) }
    var showBatchDeleteDialog by remember { mutableStateOf(false) }
    var showBatchPlaylistSheet by remember { mutableStateOf(false) }
    var selectedItemForSheet by remember { mutableStateOf<VaultMediaItem?>(null) }
    var itemToDelete by remember { mutableStateOf<VaultMediaItem?>(null) }
    var itemToMove by remember { mutableStateOf<VaultMediaItem?>(null) }
    var itemForDetails by remember { mutableStateOf<VaultMediaItem?>(null) }
    var itemToTrim by remember { mutableStateOf<VaultMediaItem?>(null) }
    var showCreateFolder by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var newFolderMode by remember { mutableStateOf(MediaMode.AUDIO) }
    var showCreatePlaylistRow by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }

    val isSelectionMode = selectedPaths.isNotEmpty()
    val openedPlaylist = remember(libraryState.playlists, openedPlaylistId) {
        openedPlaylistId?.let { id -> libraryState.playlists.firstOrNull { it.id == id } }
    }

    BackHandler(enabled = isSelectionMode || openedFolder != null || openedPlaylist != null || openedArtist != null) {
        when {
            isSelectionMode -> selectedPaths = emptySet()
            openedPlaylist != null -> setOpenedPlaylistId(null)
            openedArtist != null -> openedArtist = null
            openedFolder != null -> setOpenedFolder(null)
        }
    }

    val itemsByPath = remember(libraryState.items) {
        libraryState.items.associateBy { it.path }
    }

    val folderCards = remember(libraryState, pinnedFolders, sortOrder) {
        val rawFolders = libraryState.audioFolders + libraryState.videoFolders
        val itemsByFolder = libraryState.items.groupBy { it.folderName }
        val grouped = rawFolders.groupBy { it.name }

        val aggregated = grouped.mapNotNull { (folderName, entries) ->
            val count = entries.sumOf { it.itemCount }
            val isMapped = entries.any { it.isMappedExternal }
            if (count == 0 && folderName.equals("General", ignoreCase = true) && !isMapped) {
                return@mapNotNull null
            }
            val totalBytes = entries.sumOf { it.totalBytes }
            val folderItems = itemsByFolder[folderName].orEmpty()
            val audioCount = if (folderItems.isNotEmpty()) {
                folderItems.count { it.mode == MediaMode.AUDIO }
            } else {
                entries.filter { it.mode == MediaMode.AUDIO }.sumOf { it.itemCount }
            }
            val videoCount = if (folderItems.isNotEmpty()) {
                folderItems.count { it.mode == MediaMode.VIDEO }
            } else {
                entries.filter { it.mode == MediaMode.VIDEO }.sumOf { it.itemCount }
            }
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
                audioCount = audioCount,
                videoCount = videoCount,
                totalBytes = totalBytes,
                latestModified = latest,
                previewCoverPath = previewCover,
                previewMediaPath = previewMedia,
                previewMode = previewMode,
                isPinned = folderName in pinnedFolders,
                isMappedExternal = isMapped
            )
        }

        val comparator = when (sortOrder) {
            VaultSortOrder.RECENT -> compareBy<AggregatedVaultFolder> { !it.isPinned }
                .thenByDescending { it.latestModified }
                .thenBy { it.name.lowercase() }
            VaultSortOrder.OLDEST -> compareBy<AggregatedVaultFolder> { !it.isPinned }
                .thenBy { it.latestModified }
                .thenBy { it.name.lowercase() }
            VaultSortOrder.NAME_AZ -> compareBy<AggregatedVaultFolder> { !it.isPinned }
                .thenBy { it.name.lowercase() }
            VaultSortOrder.SIZE_DESC -> compareBy<AggregatedVaultFolder> { !it.isPinned }
                .thenByDescending { it.totalBytes }
                .thenBy { it.name.lowercase() }
            VaultSortOrder.DURATION_ASC -> compareBy<AggregatedVaultFolder> { !it.isPinned }
                .thenBy { it.itemCount }
                .thenBy { it.name.lowercase() }
            VaultSortOrder.DURATION_DESC -> compareBy<AggregatedVaultFolder> { !it.isPinned }
                .thenByDescending { it.itemCount }
                .thenBy { it.name.lowercase() }
        }
        aggregated.sortedWith(comparator)
    }

    val artistGroups = remember(libraryState.items, query) {
        libraryState.items
            .filter { it.mode == MediaMode.AUDIO }
            .groupBy { it.artist?.takeIf { a -> a.isNotBlank() } ?: "Artista desconocido" }
            .map { (artistName, tracks) ->
                val preview = tracks.firstOrNull { !it.coverPath.isNullOrBlank() } ?: tracks.firstOrNull()
                ArtistGroup(
                    name = artistName,
                    items = tracks,
                    previewCoverPath = preview?.coverPath,
                    previewMediaPath = preview?.path
                )
            }
            .filter { query.isBlank() || it.name.contains(query, ignoreCase = true) }
            .sortedWith(
                compareBy<ArtistGroup> { it.name == "Artista desconocido" }
                    .thenByDescending { it.items.size }
                    .thenBy { it.name.lowercase() }
            )
    }

    val filteredItems = remember(
        libraryState.items,
        activeSubTab,
        openedFolder,
        openedArtist,
        query,
        durationFilter,
        sortOrder
    ) {
        val base = libraryState.items.filter { item ->
            val tabOk = when (activeSubTab) {
                VaultSubTab.FOLDERS -> true
                VaultSubTab.SONGS -> item.mode == MediaMode.AUDIO
                VaultSubTab.PLAYLISTS -> true
                VaultSubTab.VIDEOS -> item.mode == MediaMode.VIDEO
                VaultSubTab.CLIPS -> item.isClip
                VaultSubTab.ARTISTS -> item.mode == MediaMode.AUDIO
            }
            val folderOk = openedFolder == null || activeSubTab != VaultSubTab.FOLDERS || item.folderName == openedFolder
            val artistOk = openedArtist == null || activeSubTab != VaultSubTab.ARTISTS ||
                (item.artist?.takeIf { it.isNotBlank() } ?: "Artista desconocido") == openedArtist
            val queryOk = query.isBlank() ||
                item.name.contains(query, ignoreCase = true) ||
                item.displayTitle.contains(query, ignoreCase = true) ||
                item.artist.orEmpty().contains(query, ignoreCase = true) ||
                item.folderName.contains(query, ignoreCase = true)
            val durationOk = durationFilter.matches(item.durationMs)
            tabOk && folderOk && artistOk && queryOk && durationOk
        }
        when (sortOrder) {
            VaultSortOrder.RECENT -> base.sortedByDescending { it.lastModified }
            VaultSortOrder.OLDEST -> base.sortedBy { it.lastModified }
            VaultSortOrder.NAME_AZ -> base.sortedBy { (it.cleanTitle?.takeIf { c -> c.isNotBlank() } ?: it.name).lowercase() }
            VaultSortOrder.DURATION_ASC -> base.sortedWith(
                compareBy<VaultMediaItem> { it.durationMs <= 0L }.thenBy { it.durationMs }
            )
            VaultSortOrder.DURATION_DESC -> base.sortedByDescending { it.durationMs }
            VaultSortOrder.SIZE_DESC -> base.sortedByDescending { it.sizeBytes }
        }
    }

    val showingFoldersLevel = activeSubTab == VaultSubTab.FOLDERS && openedFolder == null && query.isBlank() && durationFilter == DurationFilter.ALL
    val showingPlaylistsLevel = activeSubTab == VaultSubTab.PLAYLISTS && openedPlaylist == null
    val showingArtistsLevel = activeSubTab == VaultSubTab.ARTISTS && openedArtist == null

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
        // Si estamos dentro de una playlist virtual, delegamos a la vista dedicada con drag-and-drop persistente
        if (openedPlaylist != null) {
            val playlistItems = remember(openedPlaylist.trackPaths, itemsByPath) {
                openedPlaylist.trackPaths.mapNotNull { itemsByPath[it] }
            }
            VirtualPlaylistDetailView(
                playlist = openedPlaylist,
                resolvedItems = playlistItems,
                allLibraryItems = libraryState.items.filter { it.mode == MediaMode.AUDIO }.ifEmpty { libraryState.items },
                onBack = { setOpenedPlaylistId(null) },
                onPlayFromIndex = { idx -> onPlayVirtualPlaylist(openedPlaylist, idx, false) },
                onShufflePlay = { onPlayVirtualPlaylist(openedPlaylist, 0, true) },
                onReorder = { from, to -> onReorderPlaylistTrack(openedPlaylist.id, from, to) },
                onRemoveTrack = { path -> onRemoveTrackFromPlaylist(openedPlaylist.id, path) },
                onAddTracks = { paths -> onAddTracksToPlaylist(openedPlaylist.id, paths) },
                onRenamePlaylist = { newName -> onRenameVirtualPlaylist(openedPlaylist.id, newName) },
                onDeletePlaylist = { onDeleteVirtualPlaylist(openedPlaylist.id) },
                onExportM3u8 = { onExportVirtualPlaylistM3u8(openedPlaylist) }
            )
            return
        }

        if (isSelectionMode && !showingFoldersLevel && !showingPlaylistsLevel && !showingArtistsLevel) {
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
                BatchActionPill(
                    label = "Playlist",
                    icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                    accent = true,
                    enabled = selectedItems.isNotEmpty(),
                    onClick = { showBatchPlaylistSheet = true }
                )
                BatchActionPill(
                    label = "Mover",
                    icon = Icons.AutoMirrored.Rounded.DriveFileMove,
                    accent = true,
                    enabled = selectedItems.isNotEmpty(),
                    onClick = { showBatchMoveDialog = true }
                )
                BatchActionPill(
                    label = "Reproducir",
                    icon = Icons.Rounded.PlayArrow,
                    enabled = selectedItems.isNotEmpty(),
                    onClick = {
                        val batch = selectedItems
                        selectedPaths = emptySet()
                        onPlaySelection(batch)
                    }
                )
                BatchActionPill(
                    label = "A la cola",
                    icon = Icons.AutoMirrored.Rounded.QueueMusic,
                    enabled = selectedItems.isNotEmpty(),
                    onClick = {
                        val batch = selectedItems
                        selectedPaths = emptySet()
                        onEnqueueItems(batch)
                    }
                )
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
        } else if (openedFolder != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SubScreenHeader(
                    title = openedFolder,
                    onBack = {
                        selectedPaths = emptySet()
                        setOpenedFolder(null)
                    },
                    modifier = Modifier.weight(1f)
                )
                Row {
                    IconButton(onClick = { openExplorerFor(openedFolder, null) }) {
                        Icon(
                            Icons.Rounded.Add,
                            contentDescription = "Agregar o importar",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(onClick = { showSortSheet = true }) {
                        Icon(
                            Icons.Rounded.Tune,
                            contentDescription = "Ordenar Bóveda",
                            tint = if (durationFilter != DurationFilter.ALL) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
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
        } else if (openedArtist != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SubScreenHeader(
                    title = openedArtist!!,
                    onBack = {
                        selectedPaths = emptySet()
                        openedArtist = null
                    },
                    modifier = Modifier.weight(1f)
                )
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
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                val subtitleText = buildString {
                    append("${libraryState.items.size} archivo(s) • %.1f GB libres".format(libraryState.freeStorageGb))
                    if (libraryState.isIndexingMetadata) append(" • Indexando...")
                }
                ScreenTitle(
                    title = "Bóveda",
                    subtitle = subtitleText,
                    modifier = Modifier.weight(1f)
                )
                Row {
                    IconButton(onClick = { showAddMenuSheet = true }) {
                        Icon(
                            Icons.Rounded.Add,
                            contentDescription = "Agregar o importar",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(onClick = { showSortSheet = true }) {
                        Icon(
                            Icons.Rounded.Tune,
                            contentDescription = "Ordenar Bóveda",
                            tint = if (durationFilter != DurationFilter.ALL) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }
                    if (filteredItems.isNotEmpty()) {
                        IconButton(onClick = { onShufflePlay(filteredItems) }) {
                            Icon(
                                Icons.Rounded.Shuffle,
                                contentDescription = "Reproducir en aleatorio",
                                tint = MaterialTheme.colorScheme.onSurface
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
                    when {
                        openedFolder != null -> "Buscar en $openedFolder..."
                        openedArtist != null -> "Buscar en $openedArtist..."
                        else -> "Buscar por título, artista o carpeta..."
                    }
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

        // Pestañas rápidas limpias de Bóveda: Carpetas | Canciones | Playlists | Videos | Clips | Artistas
        if (openedFolder == null && openedArtist == null) {
            ChipRow(
                items = VaultSubTab.entries,
                selected = activeSubTab,
                labelOf = { it.label },
                onSelect = { chosen ->
                    setActiveSubTab(chosen)
                    selectedPaths = emptySet()
                    openedArtist = null
                },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
        }

        // Indicador discreto SOLO cuando hay un filtro de duración activo (evita saturar la pantalla)
        if (durationFilter != DurationFilter.ALL && !showingPlaylistsLevel && !showingArtistsLevel) {
            Surface(
                modifier = Modifier
                    .padding(bottom = 10.dp)
                    .clickable {
                        durationFilter = DurationFilter.ALL
                        selectedPaths = emptySet()
                    },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Filtro: ${durationFilter.label}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Quitar filtro de duración",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }

        when {
            showingPlaylistsLevel -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Playlists virtuales (0 bytes duplicados)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(onClick = { showCreatePlaylistRow = !showCreatePlaylistRow }) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(if (showCreatePlaylistRow) "Cerrar" else "Nueva playlist")
                    }
                }

                AnimatedVisibility(visible = showCreatePlaylistRow) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = newPlaylistName,
                            onValueChange = { newPlaylistName = it },
                            singleLine = true,
                            placeholder = { Text("Nombre de la playlist (ej. Gym, Viaje)") },
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalButton(
                            onClick = {
                                val clean = newPlaylistName.trim()
                                if (clean.isNotEmpty()) {
                                    onCreateVirtualPlaylist(clean, emptyList())
                                    newPlaylistName = ""
                                    showCreatePlaylistRow = false
                                }
                            },
                            enabled = newPlaylistName.trim().isNotEmpty()
                        ) {
                            Text("Crear")
                        }
                    }
                }

                val filteredPlaylists = remember(libraryState.playlists, query) {
                    if (query.isBlank()) libraryState.playlists
                    else libraryState.playlists.filter { it.name.contains(query, ignoreCase = true) }
                }

                if (filteredPlaylists.isEmpty()) {
                    EmptyState(
                        icon = Icons.AutoMirrored.Rounded.QueueMusic,
                        title = "Crea tu primera playlist",
                        text = "Agrupa canciones en varias playlists sin copiar archivos y guarda tu orden manual exacto."
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        items(filteredPlaylists, key = { it.id }) { pl ->
                            VirtualPlaylistCard(
                                playlist = pl,
                                previewMediaPath = pl.trackPaths.firstOrNull(),
                                onOpen = { setOpenedPlaylistId(pl.id) },
                                onPlay = { onPlayVirtualPlaylist(pl, 0, false) }
                            )
                        }
                    }
                }
            }

            showingArtistsLevel -> {
                if (artistGroups.isEmpty()) {
                    EmptyState(
                        icon = Icons.Rounded.Person,
                        title = "Sin artistas indexados",
                        text = "Cuando tengas canciones en la Bóveda o carpetas vinculadas, aparecerán agrupadas por artista aquí."
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        items(artistGroups, key = { it.name }) { group ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { openedArtist = group.name },
                                shape = MaterialTheme.shapes.large,
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.88f)
                                ),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    if (!group.previewCoverPath.isNullOrBlank() || !group.previewMediaPath.isNullOrBlank()) {
                                        LocalMediaThumbnail(
                                            filePath = group.previewMediaPath.orEmpty(),
                                            mode = MediaMode.AUDIO,
                                            coverPath = group.previewCoverPath,
                                            modifier = Modifier
                                                .size(52.dp)
                                                .clip(CircleShape),
                                            iconSizeDp = 24
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .size(52.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Rounded.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = group.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${group.items.size} canción(es)",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Icon(
                                        Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            showingFoldersLevel -> {
                if (folderCards.isEmpty()) {
                    EmptyState(
                        icon = Icons.Rounded.FolderOpen,
                        title = "Bóveda vacía",
                        text = "Tus descargas aparecerán aquí o toca + arriba para vincular carpetas locales de tu teléfono."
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
                                onOpen = { setOpenedFolder(folder.name) },
                                onTogglePin = { onTogglePinFolder(folder.name) }
                            )
                        }
                    }
                }
            }

            else -> {
                if (filteredItems.isEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        EmptyState(
                            icon = when (activeSubTab) {
                                VaultSubTab.CLIPS -> Icons.Rounded.ContentCut
                                VaultSubTab.VIDEOS -> Icons.Rounded.VideoLibrary
                                VaultSubTab.SONGS -> Icons.Rounded.MusicNote
                                else -> Icons.Rounded.FolderOpen
                            },
                            title = when {
                                query.isNotBlank() -> "Sin coincidencias"
                                durationFilter != DurationFilter.ALL -> "Sin pistas en este rango"
                                activeSubTab == VaultSubTab.CLIPS -> "Sin clips guardados"
                                activeSubTab == VaultSubTab.VIDEOS -> "Sin videos locales"
                                activeSubTab == VaultSubTab.SONGS -> "Sin canciones locales"
                                else -> "Carpeta vacía"
                            },
                            text = when {
                                query.isNotBlank() -> "No se encontraron archivos para \"$query\"."
                                durationFilter != DurationFilter.ALL -> "Prueba otro filtro de duración o espera a que termine la indexación."
                                activeSubTab == VaultSubTab.CLIPS -> "Usa «Recortar clip» en el reproductor o en cualquier archivo de tu Bóveda."
                                openedFolder != null -> "Importa canciones o videos directamente en «$openedFolder» o usa el botón + arriba."
                                else -> "Descarga contenido o toca el botón + arriba para explorar y vincular tus carpetas locales."
                            }
                        )
                        if (openedFolder != null && query.isBlank() && durationFilter == DurationFilter.ALL) {
                            FilledTonalButton(onClick = { openExplorerFor(openedFolder, null) }) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Importar archivos a $openedFolder")
                            }
                        }
                    }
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
                                onToggleFavorite = { onToggleFavorite(item.path) },
                                onMoreActions = { selectedItemForSheet = item }
                            )
                        }
                    }
                }
            }
        }
    }

    // Hoja limpia del botón + para explorar/importar/vincular dentro de YtDw o crear carpetas/playlists
    if (showAddMenuSheet) {
        val mappedPathsSet = remember(libraryState.mappedFolders) {
            libraryState.mappedFolders.map { it.dirPath }.toSet()
        }
        val unlinkedSuggestions = remember(suggestedLocalFolders, mappedPathsSet) {
            suggestedLocalFolders.filter { (_, path) -> path !in mappedPathsSet }
        }
        ModalBottomSheet(
            onDismissRequest = { showAddMenuSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Añadir a tu Bóveda",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
                SheetActionRow(
                    title = "Explorar carpetas e importar o vincular",
                    subtitle = "Navega tu teléfono en YtDw, filtra basura y mira vista previa antes de añadir",
                    icon = Icons.Rounded.FolderOpen,
                    tint = MaterialTheme.colorScheme.primary,
                    onClick = {
                        showAddMenuSheet = false
                        openExplorerFor(openedFolder, null)
                    }
                )
                SheetActionRow(
                    title = "Nueva carpeta",
                    subtitle = "Crea una carpeta vacía de Audio o Video en tu Bóveda",
                    icon = Icons.Rounded.CreateNewFolder,
                    onClick = {
                        showAddMenuSheet = false
                        showCreateFolder = true
                    }
                )
                SheetActionRow(
                    title = "Nueva playlist virtual",
                    subtitle = "Agrupa canciones en orden personalizado sin duplicar archivos",
                    icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                    onClick = {
                        showAddMenuSheet = false
                        setActiveSubTab(VaultSubTab.PLAYLISTS)
                        showCreatePlaylistRow = true
                    }
                )

                if (unlinkedSuggestions.isNotEmpty()) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
                        modifier = Modifier.padding(vertical = 6.dp)
                    )
                    Text(
                        text = "Acceso rápido a carpetas detectadas",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                    ChipRow<Pair<String, String>?>(
                        items = unlinkedSuggestions,
                        selected = null,
                        labelOf = { it?.first?.let { name -> "Abrir $name" }.orEmpty() },
                        onSelect = { chosen ->
                            if (chosen != null) {
                                showAddMenuSheet = false
                                openExplorerFor(openedFolder, chosen.second)
                            }
                        },
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                }

                if (libraryState.mappedFolders.isNotEmpty()) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
                        modifier = Modifier.padding(vertical = 6.dp)
                    )
                    Text(
                        text = "Carpetas vinculadas (${libraryState.mappedFolders.size})",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                    for (mapped in libraryState.mappedFolders) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp),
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
                                    contentDescription = "Desvincular carpeta ${mapped.displayName}",
                                    tint = StatusError
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Explorador local OLED nativo en pantalla completa (reemplaza el selector confuso de Android)
    if (showLocalExplorer) {
        LocalFolderExplorerDialog(
            initialTargetFolder = explorerTargetFolder ?: openedFolder,
            initialDirPath = explorerInitialDirPath,
            vaultFolders = libraryState.audioFolders + libraryState.videoFolders,
            mappedFolders = libraryState.mappedFolders,
            minMappedAudioDurationSec = minMappedAudioDurationSec,
            excludeNoisyFolders = excludeNoisyFolders,
            onDismiss = { showLocalExplorer = false },
            onSetMinMappedAudioDurationSec = onSetMinMappedAudioDurationSec,
            onSetExcludeNoisyFolders = onSetExcludeNoisyFolders,
            onLinkFolder = onLinkLocalFolder,
            onUnlinkFolder = onUnlinkLocalFolder,
            onCreateVaultFolder = onCreateFolder,
            onImportFilesToFolder = onImportLocalFilesToFolder
        )
    }

    // Hoja unificada de Filtros y Orden (Ordenar + Duración de vista + Filtro permanente anti-basura)
    if (showSortSheet) {
        val durationShieldOptions = listOf(0, 15, 30, 60, 120)
        ModalBottomSheet(
            onDismissRequest = { showSortSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Ordenar Bóveda",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    TextButton(
                        onClick = {
                            showSortSheet = false
                            onRebuildPlaylists()
                        }
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Actualizar .m3u8")
                    }
                }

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
                                .padding(horizontal = 16.dp, vertical = 12.dp),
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

                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                    modifier = Modifier.padding(vertical = 4.dp)
                )

                Text(
                    text = "Filtrar vista por duración",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                ChipRow(
                    items = DurationFilter.entries,
                    selected = durationFilter,
                    labelOf = { it.label },
                    onSelect = {
                        durationFilter = it
                        selectedPaths = emptySet()
                    }
                )

                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                    modifier = Modifier.padding(vertical = 4.dp)
                )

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
                                    text = "Filtro permanente anti-basura",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (libraryState.hiddenByNoiseShieldCount > 0) {
                                        "${libraryState.hiddenByNoiseShieldCount} audio(s) corto(s) filtrado(s) actualmente"
                                    } else {
                                        "Oculta de forma permanente notas de voz, tonos y audios basura en carpetas locales"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Text(
                            text = "Duración mínima al explorar o vincular carpetas",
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
            }
        }
    }

    // Hoja modal para añadir lote seleccionado a una playlist virtual
    if (showBatchPlaylistSheet && selectedItems.isNotEmpty()) {
        var inlineNewPlName by remember { mutableStateOf("") }
        ModalBottomSheet(
            onDismissRequest = { showBatchPlaylistSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Añadir ${selectedItems.size} pista(s) a playlist",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = inlineNewPlName,
                        onValueChange = { inlineNewPlName = it },
                        singleLine = true,
                        placeholder = { Text("Crear nueva playlist...") },
                        modifier = Modifier.weight(1f)
                    )
                    FilledTonalButton(
                        onClick = {
                            val clean = inlineNewPlName.trim()
                            if (clean.isNotEmpty()) {
                                val paths = selectedItems.map { it.path }
                                selectedPaths = emptySet()
                                showBatchPlaylistSheet = false
                                onCreateVirtualPlaylist(clean, paths)
                            }
                        },
                        enabled = inlineNewPlName.trim().isNotEmpty()
                    ) {
                        Text("Crear")
                    }
                }
                if (libraryState.playlists.isNotEmpty()) {
                    ChipRow<UserPlaylistUi?>(
                        items = libraryState.playlists,
                        selected = null,
                        labelOf = { it?.name.orEmpty() },
                        onSelect = { chosen ->
                            if (chosen != null) {
                                val paths = selectedItems.map { it.path }
                                selectedPaths = emptySet()
                                showBatchPlaylistSheet = false
                                onAddTracksToPlaylist(chosen.id, paths)
                            }
                        }
                    )
                }
            }
        }
    }

    // Hoja modal completa de acciones por archivo (Favoritas, Playlists, Editar info, Recortar, Cola, Mover, Detalles)
    selectedItemForSheet?.let { target ->
        var showInlinePlaylistPicker by remember(target.path) { mutableStateOf(false) }
        var inlineNewPlaylistName by remember(target.path) { mutableStateOf("") }
        var showInlineEditMeta by remember(target.path) { mutableStateOf(false) }
        var editTitle by remember(target.path) { mutableStateOf(target.cleanTitle ?: target.name.substringBeforeLast('.')) }
        var editArtist by remember(target.path) { mutableStateOf(target.artist.orEmpty()) }

        ModalBottomSheet(
            onDismissRequest = { selectedItemForSheet = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = target.cleanTitle?.takeIf { it.isNotBlank() } ?: target.name,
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
                    title = if (target.isFavorite) "Quitar de Favoritas" else "Añadir a Favoritas",
                    subtitle = "Acceso rápido sin duplicar el archivo",
                    icon = if (target.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    tint = if (target.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    onClick = {
                        selectedItemForSheet = null
                        onToggleFavorite(target.path)
                    }
                )
                SheetActionRow(
                    title = "Añadir a playlist",
                    subtitle = "Incluir en playlists virtuales (0 bytes duplicados)",
                    icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                    onClick = { showInlinePlaylistPicker = !showInlinePlaylistPicker }
                )
                AnimatedVisibility(visible = showInlinePlaylistPicker) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = inlineNewPlaylistName,
                                    onValueChange = { inlineNewPlaylistName = it },
                                    singleLine = true,
                                    placeholder = { Text("Nueva playlist...") },
                                    modifier = Modifier.weight(1f)
                                )
                                FilledTonalButton(
                                    onClick = {
                                        val clean = inlineNewPlaylistName.trim()
                                        if (clean.isNotEmpty()) {
                                            selectedItemForSheet = null
                                            onCreateVirtualPlaylist(clean, listOf(target.path))
                                        }
                                    },
                                    enabled = inlineNewPlaylistName.trim().isNotEmpty()
                                ) {
                                    Text("Crear")
                                }
                            }
                            if (libraryState.playlists.isNotEmpty()) {
                                ChipRow<UserPlaylistUi?>(
                                    items = libraryState.playlists,
                                    selected = null,
                                    labelOf = { it?.name.orEmpty() },
                                    onSelect = { chosen ->
                                        if (chosen != null) {
                                            selectedItemForSheet = null
                                            onAddTracksToPlaylist(chosen.id, listOf(target.path))
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
                SheetActionRow(
                    title = "Editar información",
                    subtitle = "Corregir título limpio y artista sin alterar el archivo",
                    icon = Icons.Rounded.Edit,
                    onClick = { showInlineEditMeta = !showInlineEditMeta }
                )
                AnimatedVisibility(visible = showInlineEditMeta) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = editTitle,
                                onValueChange = { editTitle = it },
                                singleLine = true,
                                label = { Text("Título") },
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = editArtist,
                                onValueChange = { editArtist = it },
                                singleLine = true,
                                label = { Text("Artista") },
                                modifier = Modifier.fillMaxWidth()
                            )
                            FilledTonalButton(
                                onClick = {
                                    selectedItemForSheet = null
                                    onUpdateTrackMetadata(target, editTitle, editArtist)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Guardar cambios")
                            }
                        }
                    }
                }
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
                    title = if (target.isMappedExternal) "Importar a carpeta de Bóveda" else "Mover a otra carpeta",
                    subtitle = if (target.isMappedExternal) {
                        "Copia dentro de Download/YtDw sin alterar el origen"
                    } else {
                        "Actual: ${target.folderName}"
                    },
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
            sourceTitle = target.displayTitle,
            initialDurationSeconds = (target.durationMs / 1000L).takeIf { it >= 2L } ?: 60L,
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
                    if (!target.artist.isNullOrBlank()) {
                        Text("Artista: ${target.artist}", style = MaterialTheme.typography.bodyMedium)
                    }
                    if (target.durationMs > 0L) {
                        Text("Duración: ${formatEta(target.durationMs / 1000L)}", style = MaterialTheme.typography.bodyMedium)
                    }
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
            title = { Text("Eliminar archivo") },
            text = { Text("¿Eliminar \"${target.name}\" de la Bóveda?") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteItem(target)
                    itemToDelete = null
                }) { Text("Eliminar", color = StatusError) }
            },
            dismissButton = {
                TextButton(onClick = { itemToDelete = null }) { Text("Cancelar") }
            }
        )
    }

    if (showBatchDeleteDialog && selectedItems.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { showBatchDeleteDialog = false },
            title = { Text("Eliminar ${selectedItems.size} archivo(s)") },
            text = { Text("¿Eliminar los ${selectedItems.size} archivos seleccionados de la Bóveda?") },
            confirmButton = {
                TextButton(onClick = {
                    val batch = selectedItems
                    selectedPaths = emptySet()
                    showBatchDeleteDialog = false
                    onDeleteItems(batch)
                }) { Text("Eliminar todo", color = StatusError) }
            },
            dismissButton = {
                TextButton(onClick = { showBatchDeleteDialog = false }) { Text("Cancelar") }
            }
        )
    }

    if (showBatchMoveDialog && selectedItems.isNotEmpty()) {
        val batch = selectedItems
        val hasExternal = batch.any { it.isMappedExternal }
        val folders = remember(libraryState.audioFolders, libraryState.videoFolders) {
            (listOf("General") +
                (libraryState.audioFolders + libraryState.videoFolders)
                    .filter { !it.isMappedExternal }
                    .map { it.name })
                .distinct()
        }
        AlertDialog(
            onDismissRequest = { showBatchMoveDialog = false },
            title = { Text("Mover ${batch.size} archivo(s)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (hasExternal) {
                        Text(
                            text = "Los archivos de carpetas vinculadas se copiarán dentro de tu Bóveda en la carpeta elegida.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    for (folderName in folders) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedPaths = emptySet()
                                    showBatchMoveDialog = false
                                    onMoveItems(batch, folderName)
                                },
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Text(
                                text = folderName,
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showBatchMoveDialog = false }) { Text("Cancelar") }
            }
        )
    }

    itemToMove?.let { target ->
        val folders = remember(libraryState.audioFolders, libraryState.videoFolders, target.folderName, target.isMappedExternal) {
            (listOf("General") +
                (libraryState.audioFolders + libraryState.videoFolders)
                    .filter { !it.isMappedExternal }
                    .map { it.name })
                .distinct()
                .filter { target.isMappedExternal || it != target.folderName }
        }
        AlertDialog(
            onDismissRequest = { itemToMove = null },
            title = { Text(if (target.isMappedExternal) "Importar a carpeta" else "Mover a carpeta") },
            text = {
                if (folders.isEmpty()) {
                    Text("Crea otra carpeta primero con el botón + superior.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (folderName in folders) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onMoveItem(target, folderName)
                                        itemToMove = null
                                    },
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                Text(
                                    text = folderName,
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { itemToMove = null }) { Text("Cancelar") }
            }
        )
    }

    if (showCreateFolder) {
        AlertDialog(
            onDismissRequest = { showCreateFolder = false },
            title = { Text("Nueva carpeta") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ChipRow(
                        items = MediaMode.entries,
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
private fun BatchActionPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier.clickable(enabled = enabled, onClick = onClick),
        shape = CircleShape,
        color = if (accent) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = BorderStroke(
            1.dp,
            if (accent) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (accent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (accent) FontWeight.SemiBold else FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun VaultFolderCard(
    folder: AggregatedVaultFolder,
    onOpen: () -> Unit,
    onTogglePin: () -> Unit
) {
    val isVideoDominant = folder.videoCount > 0 && folder.audioCount == 0 ||
        (folder.itemCount == 0 && folder.previewMode == MediaMode.VIDEO)
    val isMixed = folder.audioCount > 0 && folder.videoCount > 0
    val mediaTypeLabel = when {
        isMixed -> "Audio y Video"
        isVideoDominant -> "Video"
        else -> "Audio"
    }
    val mediaTypeTint = if (isVideoDominant) {
        MaterialTheme.colorScheme.secondary
    } else {
        MaterialTheme.colorScheme.primary
    }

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
                        .size(
                            width = if (isVideoDominant) 68.dp else 58.dp,
                            height = if (isVideoDominant) 48.dp else 58.dp
                        )
                        .clip(RoundedCornerShape(12.dp)),
                    iconSizeDp = 24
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
                        imageVector = if (isVideoDominant) Icons.Rounded.VideoLibrary else Icons.Rounded.Folder,
                        contentDescription = null,
                        tint = mediaTypeTint,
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
                    Surface(
                        shape = CircleShape,
                        color = mediaTypeTint.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = mediaTypeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = mediaTypeTint,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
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
                    if (folder.isMappedExternal) {
                        Surface(
                            shape = CircleShape,
                            color = StatusSuccess.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = "Vinculada",
                                style = MaterialTheme.typography.labelSmall,
                                color = StatusSuccess,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(3.dp))
                val detailText = buildString {
                    when {
                        folder.audioCount > 0 && folder.videoCount > 0 ->
                            append("${folder.audioCount} audio(s) · ${folder.videoCount} video(s)")
                        folder.videoCount > 0 ->
                            append("${folder.videoCount} video(s)")
                        folder.audioCount > 0 ->
                            append("${folder.audioCount} canción(es)")
                        else ->
                            append("Sin archivos")
                    }
                    append(" • ")
                    append(formatBytes(folder.totalBytes))
                }
                Text(
                    text = detailText,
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
    onToggleFavorite: () -> Unit = {},
    onMoreActions: () -> Unit
) {
    val isVideo = item.mode == MediaMode.VIDEO
    val badgeColor = if (isVideo) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary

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
                        width = if (isVideo) 76.dp else 54.dp,
                        height = if (isVideo) 48.dp else 54.dp
                    )
                    .clip(RoundedCornerShape(10.dp))
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.cleanTitle?.takeIf { it.isNotBlank() } ?: item.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = badgeColor.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = if (isVideo) "Video" else "Audio",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = badgeColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                    val metaLine = buildString {
                        append(item.artist?.takeIf { it.isNotBlank() } ?: item.folderName)
                        if (item.durationMs > 0L) {
                            append(" • ")
                            append(formatEta(item.durationMs / 1000L))
                        }
                        append(" • ")
                        append(formatBytes(item.sizeBytes))
                    }
                    Text(
                        text = metaLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            if (isSelectionMode) {
                Icon(
                    imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = if (isSelected) "Seleccionado" else "No seleccionado",
                    tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp)
                )
            } else {
                if (item.isFavorite) {
                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Favorite,
                            contentDescription = "Quitar de Favoritas",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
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
