package com.mediavault.app.ui.screens

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FilterNone
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SwapHoriz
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.mediavault.app.data.DetectedLocalAudioFolder
import com.mediavault.app.data.VaultMediaItem
import com.mediavault.app.data.VaultSortOrder
import com.mediavault.app.ui.MetadataCleanProposal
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
import com.mediavault.app.ui.components.VerticalFastScrollbar
import com.mediavault.app.ui.components.ToggleRow
import com.mediavault.app.ui.components.formatBytes
import com.mediavault.app.ui.components.formatEta
import com.mediavault.app.ui.theme.StatusError
import com.mediavault.app.ui.theme.StatusSuccess
import com.mediavault.core.library.DurationFilter
import com.mediavault.core.library.FolderDuplicateReport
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
    val isMappedExternal: Boolean,
    val duplicateCopyCount: Int = 0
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
    activePlayingPath: String? = null,
    isPlayerPlaying: Boolean = false,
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
    onRenameFolder: (oldName: String, newName: String) -> Unit = { _, _ -> },
    onDeleteFolder: (folderName: String, moveContentsToGeneral: Boolean) -> Unit = { _, _ -> },
    onMoveItem: (VaultMediaItem, String) -> Unit,
    onMoveItems: (List<VaultMediaItem>, String) -> Unit = { items, folder ->
        items.forEach { onMoveItem(it, folder) }
    },
    onCopyItem: (VaultMediaItem, String) -> Unit = { _, _ -> },
    onCopyItems: (List<VaultMediaItem>, String) -> Unit = { items, folder ->
        items.forEach { onCopyItem(it, folder) }
    },
    onDeleteItem: (VaultMediaItem) -> Unit,
    onDeleteItems: (List<VaultMediaItem>) -> Unit = { items ->
        items.forEach { onDeleteItem(it) }
    },
    onCleanDuplicatesInFolder: (String) -> Unit = {},
    onCleanGlobalDuplicates: () -> Unit = {},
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
    onSyncVirtualPlaylist: (UserPlaylistUi) -> Unit = {},
    onImportLocalFilesToFolder: (List<String>, String, Boolean) -> Unit = { _, _, _ -> },
    onLinkLocalFolder: (String, String, Boolean) -> Unit = { _, _, _ -> },
    onLinkLocalFoldersBatch: (List<Triple<String, String, Boolean>>) -> Unit = { batch ->
        batch.forEach { (dirPath, label, includeVideo) -> onLinkLocalFolder(dirPath, label, includeVideo) }
    },
    onUnlinkLocalFolder: (String) -> Unit = {},
    onSetMinMappedAudioDurationSec: (Int) -> Unit = {},
    onSetExcludeNoisyFolders: (Boolean) -> Unit = {},
    onUpdateTrackMetadata: (VaultMediaItem, String, String) -> Unit = { _, _, _ -> },
    onUpdateTrackCover: (VaultMediaItem, Uri) -> Unit = { _, _ -> },
    onRestoreOriginalCover: (VaultMediaItem) -> Unit = {},
    onChangeTrackVersion: (VaultMediaItem) -> Unit = {},
    onDiscoverAudioFolders: suspend (includeVideo: Boolean, minAudioDurationSec: Int, excludeNoisyFolders: Boolean) -> List<DetectedLocalAudioFolder> = { _, _, _ -> emptyList() },
    onOpenSpotifyImporter: () -> Unit = {},
    onPreviewMetadataCleanup: suspend () -> List<MetadataCleanProposal> = { emptyList() },
    onApplyMetadataCleanup: (List<MetadataCleanProposal>) -> Unit = {}
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()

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
    var folderMediaFilter by remember(openedFolder) { mutableStateOf<MediaMode?>(null) }
    var durationFilter by remember { mutableStateOf(DurationFilter.ALL) }
    var onlyDuplicatesFilter by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var showSortSheet by remember { mutableStateOf(false) }
    var folderToRename by remember { mutableStateOf<AggregatedVaultFolder?>(null) }
    var renameFolderDraft by remember { mutableStateOf("") }
    var metadataCleanupPreview by remember { mutableStateOf<List<MetadataCleanProposal>?>(null) }
    var showUnidentifiedSheet by remember { mutableStateOf(false) }
    var pendingCoverEditPath by rememberSaveable { mutableStateOf<String?>(null) }
    val coverImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        val path = pendingCoverEditPath
        pendingCoverEditPath = null
        val item = path?.let { targetPath -> libraryState.items.firstOrNull { it.path == targetPath } }
        if (uri != null && item != null) {
            onUpdateTrackCover(item, uri)
        }
    }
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
    var showBatchCopyDialog by remember { mutableStateOf(false) }
    var showBatchDeleteDialog by remember { mutableStateOf(false) }
    var showBatchPlaylistSheet by remember { mutableStateOf(false) }
    var selectedItemForSheet by remember { mutableStateOf<VaultMediaItem?>(null) }
    var itemToDelete by remember { mutableStateOf<VaultMediaItem?>(null) }
    var itemToMove by remember { mutableStateOf<VaultMediaItem?>(null) }
    var itemToCopy by remember { mutableStateOf<VaultMediaItem?>(null) }
    var itemForDetails by remember { mutableStateOf<VaultMediaItem?>(null) }
    var itemToTrim by remember { mutableStateOf<VaultMediaItem?>(null) }
    var folderForOptionsSheet by remember { mutableStateOf<AggregatedVaultFolder?>(null) }
    var folderToDelete by remember { mutableStateOf<AggregatedVaultFolder?>(null) }
    var confirmDuplicateCleanScope by remember { mutableStateOf<String?>(null) }
    var confirmGlobalDuplicateClean by remember { mutableStateOf(false) }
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
            openedFolder != null -> {
                onlyDuplicatesFilter = false
                setOpenedFolder(null)
            }
        }
    }

    val itemsByPath = remember(libraryState.items) {
        libraryState.items.associateBy { it.path }
    }

    val activeDuplicateReport: FolderDuplicateReport = remember(libraryState, openedFolder) {
        if (openedFolder != null) {
            libraryState.duplicateReportByFolder[openedFolder] ?: FolderDuplicateReport()
        } else {
            libraryState.globalDuplicateReport
        }
    }

    val needsFolderCards = activeSubTab == VaultSubTab.FOLDERS
    val showingFoldersLevel = activeSubTab == VaultSubTab.FOLDERS &&
        openedFolder == null &&
        query.isBlank() &&
        durationFilter == DurationFilter.ALL &&
        !onlyDuplicatesFilter
    val showingPlaylistsLevel = activeSubTab == VaultSubTab.PLAYLISTS && openedPlaylist == null
    val showingArtistsLevel = activeSubTab == VaultSubTab.ARTISTS && openedArtist == null

    val playlistsListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val artistsListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val foldersListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val songsListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val videosListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val clipsListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val openedFolderListState = rememberSaveable(openedFolder ?: "", saver = LazyListState.Saver) { LazyListState() }
    val openedArtistListState = rememberSaveable(openedArtist ?: "", saver = LazyListState.Saver) { LazyListState() }

    val folderCards = remember(needsFolderCards, libraryState, pinnedFolders, sortOrder) {
        if (!needsFolderCards) return@remember emptyList()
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
            val dupCount = libraryState.duplicateReportByFolder[folderName]?.redundantCount ?: 0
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
                isMappedExternal = isMapped,
                duplicateCopyCount = dupCount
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

    val artistGroups = remember(showingArtistsLevel, libraryState.items, query) {
        if (!showingArtistsLevel) return@remember emptyList()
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
        folderMediaFilter,
        openedArtist,
        query,
        durationFilter,
        onlyDuplicatesFilter,
        activeDuplicateReport,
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
            val folderMediaOk = openedFolder == null || activeSubTab != VaultSubTab.FOLDERS ||
                folderMediaFilter == null || item.mode == folderMediaFilter
            val artistOk = openedArtist == null || activeSubTab != VaultSubTab.ARTISTS ||
                (item.artist?.takeIf { it.isNotBlank() } ?: "Artista desconocido") == openedArtist
            val queryOk = query.isBlank() ||
                item.name.contains(query, ignoreCase = true) ||
                item.displayTitle.contains(query, ignoreCase = true) ||
                item.artist.orEmpty().contains(query, ignoreCase = true) ||
                item.folderName.contains(query, ignoreCase = true)
            val durationOk = durationFilter.matches(item.durationMs)
            val dupOk = !onlyDuplicatesFilter || item.path in activeDuplicateReport.allDuplicatePaths
            tabOk && folderOk && folderMediaOk && artistOk && queryOk && durationOk && dupOk
        }
        if (onlyDuplicatesFilter && !activeDuplicateReport.isEmpty) {
            val orderByPath = HashMap<String, Int>()
            var rank = 0
            for (group in activeDuplicateReport.groups) {
                orderByPath[group.keeper.path] = rank++
                for (copy in group.redundantCopies) {
                    orderByPath[copy.path] = rank++
                }
            }
            base.sortedBy { orderByPath[it.path] ?: Int.MAX_VALUE }
        } else {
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
    }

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
        // Si estamos dentro de una playlist virtual, delegamos a la vista dedicada con drag-and-drop,
        // barra vertical rápida y acceso completo al menú de acciones de cada canción.
        if (openedPlaylist != null) {
            val playlistItems = remember(openedPlaylist.trackPaths, itemsByPath) {
                openedPlaylist.trackPaths.mapNotNull { itemsByPath[it] }
            }
            VirtualPlaylistDetailView(
                playlist = openedPlaylist,
                resolvedItems = playlistItems,
                allLibraryItems = libraryState.items.filter { it.mode == MediaMode.AUDIO }.ifEmpty { libraryState.items },
                activePlayingPath = activePlayingPath,
                isPlayerPlaying = isPlayerPlaying,
                onBack = { setOpenedPlaylistId(null) },
                onPlayFromIndex = { idx -> onPlayVirtualPlaylist(openedPlaylist, idx, false) },
                onShufflePlay = { onPlayVirtualPlaylist(openedPlaylist, 0, true) },
                onReorder = { from, to -> onReorderPlaylistTrack(openedPlaylist.id, from, to) },
                onAddTracks = { paths -> onAddTracksToPlaylist(openedPlaylist.id, paths) },
                onRenamePlaylist = { newName -> onRenameVirtualPlaylist(openedPlaylist.id, newName) },
                onDeletePlaylist = { onDeleteVirtualPlaylist(openedPlaylist.id) },
                onExportM3u8 = { onExportVirtualPlaylistM3u8(openedPlaylist) },
                onSyncPlaylist = { onSyncVirtualPlaylist(openedPlaylist) },
                onTrackMoreActions = { trackItem -> selectedItemForSheet = trackItem }
            )
        } else {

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
                    label = "Copiar",
                    icon = Icons.Rounded.ContentCopy,
                    enabled = selectedItems.isNotEmpty(),
                    onClick = { showBatchCopyDialog = true }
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
            val activeFolderCard = remember(folderCards, openedFolder) {
                folderCards.firstOrNull { it.name == openedFolder }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SubScreenHeader(
                    title = openedFolder,
                    onBack = {
                        selectedPaths = emptySet()
                        onlyDuplicatesFilter = false
                        setOpenedFolder(null)
                    },
                    modifier = Modifier.weight(1f)
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { openExplorerFor(openedFolder, null) },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Add,
                            contentDescription = "Agregar o importar",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(
                        onClick = { showSortSheet = true },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Tune,
                            contentDescription = "Ordenar Bóveda",
                            tint = if (durationFilter != DurationFilter.ALL || onlyDuplicatesFilter) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }
                    if (filteredItems.isNotEmpty()) {
                        IconButton(
                            onClick = { onShufflePlay(filteredItems) },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Shuffle,
                                contentDescription = "Reproducir en aleatorio",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    if (activeFolderCard != null) {
                        IconButton(
                            onClick = { folderForOptionsSheet = activeFolderCard },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                Icons.Rounded.MoreVert,
                                contentDescription = "Opciones de carpeta $openedFolder",
                                tint = MaterialTheme.colorScheme.onSurface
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
                    if (libraryState.isLoading && libraryState.items.isEmpty()) {
                        append("Cargando biblioteca...")
                    } else {
                        append("${libraryState.items.size} archivo(s) • %.1f GB libres".format(libraryState.freeStorageGb))
                        if (libraryState.isIndexingMetadata) append(" • Indexando...")
                    }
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
                    onlyDuplicatesFilter = false
                },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
        }

        // Switch limpio Todo / Canciones / Videos dentro de carpetas abiertas para separar audio y video sin mezclarlos
        if (openedFolder != null && activeSubTab == VaultSubTab.FOLDERS && !isSelectionMode) {
            val folderItemsAll = remember(libraryState.items, openedFolder) {
                libraryState.items.filter { it.folderName == openedFolder }
            }
            val audioCount = remember(folderItemsAll) { folderItemsAll.count { it.mode == MediaMode.AUDIO } }
            val videoCount = remember(folderItemsAll) { folderItemsAll.count { it.mode == MediaMode.VIDEO } }
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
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
                    val options = listOf(
                        Triple<MediaMode?, String, Int>(null, "Todo", folderItemsAll.size),
                        Triple<MediaMode?, String, Int>(MediaMode.AUDIO, "Canciones", audioCount),
                        Triple<MediaMode?, String, Int>(MediaMode.VIDEO, "Videos", videoCount)
                    )
                    options.forEach { (modeOption, label, count) ->
                        val selected = folderMediaFilter == modeOption
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    folderMediaFilter = modeOption
                                    selectedPaths = emptySet()
                                },
                            shape = CircleShape,
                            color = if (selected) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent
                        ) {
                            Text(
                                text = "$label ($count)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                }
            }
        }

        // Indicadores discretos SOLO cuando hay filtro activo (duración o duplicados)
        if ((durationFilter != DurationFilter.ALL || onlyDuplicatesFilter) && !showingPlaylistsLevel && !showingArtistsLevel) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (durationFilter != DurationFilter.ALL) {
                    Surface(
                        modifier = Modifier.clickable {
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
                if (onlyDuplicatesFilter) {
                    Surface(
                        modifier = Modifier.clickable {
                            onlyDuplicatesFilter = false
                            selectedPaths = emptySet()
                        },
                        shape = CircleShape,
                        color = StatusError.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, StatusError.copy(alpha = 0.55f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Solo duplicados",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = StatusError
                            )
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Quitar filtro de duplicados",
                                tint = StatusError,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }
        }

        // Tarjeta nativa de duplicados: aparece automáticamente SOLO si la carpeta abierta (o vista filtrada) tiene copias repetidas
        if (!isSelectionMode &&
            !showingFoldersLevel &&
            !showingPlaylistsLevel &&
            !showingArtistsLevel &&
            !activeDuplicateReport.isEmpty &&
            (openedFolder != null || onlyDuplicatesFilter)
        ) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, StatusError.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FilterNone,
                            contentDescription = null,
                            tint = StatusError,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${activeDuplicateReport.redundantCount} copia(s) duplicada(s) (${formatBytes(activeDuplicateReport.totalReclaimableBytes)})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Originales protegidos • Al limpiar se conserva siempre 1 copia intacta",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TextButton(
                            onClick = { onlyDuplicatesFilter = !onlyDuplicatesFilter },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (onlyDuplicatesFilter) "Ver todos" else "Ver duplicados")
                        }
                        FilledTonalButton(
                            onClick = {
                                if (openedFolder != null) {
                                    confirmDuplicateCleanScope = openedFolder
                                } else {
                                    confirmGlobalDuplicateClean = true
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Limpiar sin riesgo", maxLines = 1)
                        }
                    }
                }
            }
        }

        when {
            libraryState.isLoading && libraryState.items.isEmpty() -> {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp)
                )
            }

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
                        state = playlistsListState,
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        items(filteredPlaylists, key = { it.id }, contentType = { "playlist_card" }) { pl ->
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
                        state = artistsListState,
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        items(artistGroups, key = { it.name }, contentType = { "artist_card" }) { group ->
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
                        state = foldersListState,
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        items(folderCards, key = { it.name }, contentType = { "folder_card" }) { folder ->
                            VaultFolderCard(
                                folder = folder,
                                onOpen = {
                                    onlyDuplicatesFilter = false
                                    setOpenedFolder(folder.name)
                                },
                                onTogglePin = { onTogglePinFolder(folder.name) },
                                onMoreActions = { folderForOptionsSheet = folder }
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
                            icon = when {
                                onlyDuplicatesFilter -> Icons.Rounded.FilterNone
                                activeSubTab == VaultSubTab.CLIPS -> Icons.Rounded.ContentCut
                                activeSubTab == VaultSubTab.VIDEOS -> Icons.Rounded.VideoLibrary
                                activeSubTab == VaultSubTab.SONGS -> Icons.Rounded.MusicNote
                                else -> Icons.Rounded.FolderOpen
                            },
                            title = when {
                                onlyDuplicatesFilter -> "Sin duplicados aquí"
                                query.isNotBlank() -> "Sin coincidencias"
                                durationFilter != DurationFilter.ALL -> "Sin pistas en este rango"
                                activeSubTab == VaultSubTab.CLIPS -> "Sin clips guardados"
                                activeSubTab == VaultSubTab.VIDEOS -> "Sin videos locales"
                                activeSubTab == VaultSubTab.SONGS -> "Sin canciones locales"
                                else -> "Carpeta vacía"
                            },
                            text = when {
                                onlyDuplicatesFilter -> "No hay archivos repetidos en esta vista. Todos tus archivos son únicos."
                                query.isNotBlank() -> "No se encontraron archivos para \"$query\"."
                                durationFilter != DurationFilter.ALL -> "Prueba otro filtro de duración o espera a que termine la indexación."
                                activeSubTab == VaultSubTab.CLIPS -> "Usa «Recortar clip» en el reproductor o en cualquier archivo de tu Bóveda."
                                openedFolder != null -> "Importa canciones o videos directamente en «$openedFolder» o usa el botón + arriba."
                                else -> "Descarga contenido o toca el botón + arriba para explorar y vincular tus carpetas locales."
                            }
                        )
                        if (openedFolder != null && query.isBlank() && durationFilter == DurationFilter.ALL && !onlyDuplicatesFilter) {
                            FilledTonalButton(onClick = { openExplorerFor(openedFolder, null) }) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Importar archivos a $openedFolder")
                            }
                        }
                    }
                } else {
                    val activeItemsListState = when {
                        openedFolder != null -> openedFolderListState
                        openedArtist != null -> openedArtistListState
                        activeSubTab == VaultSubTab.SONGS -> songsListState
                        activeSubTab == VaultSubTab.VIDEOS -> videosListState
                        activeSubTab == VaultSubTab.CLIPS -> clipsListState
                        else -> songsListState
                    }
                    Box(modifier = Modifier.fillMaxSize()) {
                        LazyColumn(
                            state = activeItemsListState,
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(
                                end = if (filteredItems.size >= 12) 16.dp else 0.dp,
                                bottom = 24.dp
                            )
                        ) {
                            items(filteredItems, key = { it.path }, contentType = { "vault_item" }) { item ->
                                val isSelected = item.path in selectedPaths
                                val showDupTag = onlyDuplicatesFilter || (openedFolder != null && !activeDuplicateReport.isEmpty)
                                val dupRole = when {
                                    !showDupTag -> null
                                    item.path in activeDuplicateReport.keeperPaths -> "Original (protegido)"
                                    item.path in activeDuplicateReport.redundantPaths -> "Copia duplicada"
                                    else -> null
                                }
                                VaultItemCard(
                                    item = item,
                                    isSelectionMode = isSelectionMode,
                                    isSelected = isSelected,
                                    isNowPlaying = activePlayingPath != null && item.path == activePlayingPath,
                                    isPlayerPlaying = isPlayerPlaying,
                                    duplicateBadgeLabel = dupRole,
                                    isProtectedOriginal = item.path in activeDuplicateReport.keeperPaths,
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
                        VerticalFastScrollbar(
                            listState = activeItemsListState,
                            itemCount = filteredItems.size,
                            minItemsToShow = 12,
                            labelForIndex = { idx ->
                                if (sortOrder == VaultSortOrder.NAME_AZ) {
                                    filteredItems.getOrNull(idx)?.displayTitle?.firstOrNull()?.uppercase()
                                        ?: "#${idx + 1}"
                                } else {
                                    "#${idx + 1}"
                                }
                            },
                            modifier = Modifier.align(Alignment.CenterEnd)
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
                    title = "Importar playlist de Spotify",
                    subtitle = "Solo audio con portada oficial, Bóveda primero, preescucha 30 s e iterador de versiones",
                    icon = Icons.Rounded.MusicNote,
                    tint = MaterialTheme.colorScheme.primary,
                    onClick = {
                        showAddMenuSheet = false
                        onOpenSpotifyImporter()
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
            onLinkFoldersBatch = onLinkLocalFoldersBatch,
            onUnlinkFolder = onUnlinkLocalFolder,
            onCreateVaultFolder = onCreateFolder,
            onImportFilesToFolder = onImportLocalFilesToFolder,
            onDiscoverAudioFolders = onDiscoverAudioFolders
        )
    }

    // Hoja limpia de Filtros y Orden (Ordenar + Duración de vista + Filtro nativo de duplicados)
    // Las configuraciones permanentes de carpetas locales viven en Ajustes -> Almacenamiento (y en el explorador al importar).
    if (showSortSheet) {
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
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ToggleRow(
                            title = if (openedFolder != null) {
                                "Solo duplicados en $openedFolder"
                            } else {
                                "Solo archivos duplicados"
                            },
                            subtitle = if (!activeDuplicateReport.isEmpty) {
                                "${activeDuplicateReport.redundantCount} copia(s) repetida(s) (${formatBytes(activeDuplicateReport.totalReclaimableBytes)})"
                            } else {
                                "No hay copias byte-a-byte duplicadas aquí"
                            },
                            checked = onlyDuplicatesFilter,
                            onCheckedChange = { enabled ->
                                onlyDuplicatesFilter = enabled
                                selectedPaths = emptySet()
                            }
                        )
                        if (!activeDuplicateReport.isEmpty) {
                            FilledTonalButton(
                                onClick = {
                                    showSortSheet = false
                                    if (openedFolder != null) {
                                        confirmDuplicateCleanScope = openedFolder
                                    } else {
                                        confirmGlobalDuplicateClean = true
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Limpiar ${activeDuplicateReport.redundantCount} duplicado(s) sin riesgo")
                            }
                        }
                    }
                }

                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        SheetActionRow(
                            title = "Limpiar títulos y metadatos",
                            subtitle = "Quita ruido como (Official Video), y2mate e IDs con vista previa Antes → Después",
                            icon = Icons.Rounded.AutoFixHigh,
                            tint = MaterialTheme.colorScheme.primary,
                            onClick = {
                                showSortSheet = false
                                coroutineScope.launch {
                                    metadataCleanupPreview = onPreviewMetadataCleanup()
                                }
                            }
                        )
                        if (libraryState.unidentifiedItems.isNotEmpty()) {
                            SheetActionRow(
                                title = "Archivos sin identificar (${libraryState.unidentifiedItems.size})",
                                subtitle = "Nombres crudos como AUD-... sin etiquetas internas; edítalos rápido",
                                icon = Icons.AutoMirrored.Rounded.HelpOutline,
                                tint = MaterialTheme.colorScheme.secondary,
                                onClick = {
                                    showSortSheet = false
                                    showUnidentifiedSheet = true
                                }
                            )
                        }
                    }
                }

                Text(
                    text = "Los filtros permanentes anti-basura de carpetas locales se configuran en Ajustes → Almacenamiento o directamente al importar.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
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
                        val activePl = openedPlaylist
                        if (activePl != null) {
                            val idx = activePl.trackPaths.indexOf(target.path).coerceAtLeast(0)
                            onPlayVirtualPlaylist(activePl, idx, false)
                        } else {
                            onPlayItem(target, filteredItems)
                        }
                    }
                )
                if (openedPlaylist != null) {
                    val activePl = openedPlaylist
                    SheetActionRow(
                        title = "Quitar de «${activePl.name}»",
                        subtitle = "Solo la quita de esta lista; el archivo sigue en tu Bóveda",
                        icon = Icons.Rounded.RemoveCircleOutline,
                        tint = StatusError,
                        onClick = {
                            selectedItemForSheet = null
                            onRemoveTrackFromPlaylist(activePl.id, target.path)
                        }
                    )
                }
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
                if (target.mode == MediaMode.AUDIO) {
                    SheetActionRow(
                        title = "Cambiar versión",
                        subtitle = "Buscar, preescuchar y reemplazar el audio sin perder tus playlists",
                        icon = Icons.Rounded.SwapHoriz,
                        tint = MaterialTheme.colorScheme.primary,
                        onClick = {
                            selectedItemForSheet = null
                            onChangeTrackVersion(target)
                        }
                    )
                }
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
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        pendingCoverEditPath = target.path
                                        coverImagePicker.launch("image/*")
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("Cambiar portada", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                OutlinedButton(
                                    onClick = {
                                        selectedItemForSheet = null
                                        onRestoreOriginalCover(target)
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Portada original", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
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
                    title = "Mover a otra carpeta",
                    subtitle = "Desplaza el archivo físico desde ${target.folderName} sin crear duplicados",
                    icon = Icons.AutoMirrored.Rounded.DriveFileMove,
                    onClick = {
                        selectedItemForSheet = null
                        itemToMove = target
                    }
                )
                SheetActionRow(
                    title = "Copiar a otra carpeta",
                    subtitle = "Crea una copia explícita conservando el original en ${target.folderName}",
                    icon = Icons.Rounded.ContentCopy,
                    onClick = {
                        selectedItemForSheet = null
                        itemToCopy = target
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
                    Text(
                        text = "Desplaza los archivos físicos hacia la carpeta elegida sin duplicarlos.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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

    if (showBatchCopyDialog && selectedItems.isNotEmpty()) {
        val batch = selectedItems
        val folders = remember(libraryState.audioFolders, libraryState.videoFolders) {
            (listOf("General") +
                (libraryState.audioFolders + libraryState.videoFolders)
                    .filter { !it.isMappedExternal }
                    .map { it.name })
                .distinct()
        }
        AlertDialog(
            onDismissRequest = { showBatchCopyDialog = false },
            title = { Text("Copiar ${batch.size} archivo(s)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Crea una copia explícita en la carpeta elegida conservando los archivos originales.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    for (folderName in folders) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedPaths = emptySet()
                                    showBatchCopyDialog = false
                                    onCopyItems(batch, folderName)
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
                TextButton(onClick = { showBatchCopyDialog = false }) { Text("Cancelar") }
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
            title = { Text("Mover a carpeta") },
            text = {
                if (folders.isEmpty()) {
                    Text("Crea otra carpeta primero con el botón + superior.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Se desplazará el archivo físico sin dejar copias repetidas.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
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

    itemToCopy?.let { target ->
        val folders = remember(libraryState.audioFolders, libraryState.videoFolders, target.folderName, target.isMappedExternal) {
            (listOf("General") +
                (libraryState.audioFolders + libraryState.videoFolders)
                    .filter { !it.isMappedExternal }
                    .map { it.name })
                .distinct()
                .filter { target.isMappedExternal || it != target.folderName }
        }
        AlertDialog(
            onDismissRequest = { itemToCopy = null },
            title = { Text("Copiar a carpeta") },
            text = {
                if (folders.isEmpty()) {
                    Text("Crea otra carpeta primero con el botón + superior.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Se creará una copia explícita conservando el archivo original.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        for (folderName in folders) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onCopyItem(target, folderName)
                                        itemToCopy = null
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
                TextButton(onClick = { itemToCopy = null }) { Text("Cancelar") }
            }
        )
    }

    // Diálogo para renombrar carpeta de la Bóveda
    folderToRename?.let { folder ->
        val trimmed = renameFolderDraft.trim()
        val canSave = trimmed.isNotEmpty() &&
            !trimmed.equals(folder.name, ignoreCase = false) &&
            !trimmed.equals("General", ignoreCase = true)
        AlertDialog(
            onDismissRequest = { folderToRename = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = {
                Text(
                    text = "Renombrar carpeta",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Todos los archivos, metadatos y playlists virtuales que apuntan a «${folder.name}» se actualizarán automáticamente.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = renameFolderDraft,
                        onValueChange = { renameFolderDraft = it },
                        singleLine = true,
                        label = { Text("Nuevo nombre") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = canSave,
                    onClick = {
                        val oldName = folder.name
                        folderToRename = null
                        onRenameFolder(oldName, trimmed)
                    }
                ) {
                    Text("Guardar")
                }
            },
            dismissButton = {
                TextButton(onClick = { folderToRename = null }) {
                    Text("Cancelar")
                }
            }
        )
    }

    // Vista previa no destructiva "Antes → Después" del limpiador de metadatos
    metadataCleanupPreview?.let { proposals ->
        AlertDialog(
            onDismissRequest = { metadataCleanupPreview = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = {
                Text(
                    text = "Limpiador de títulos y metadatos",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                if (proposals.isEmpty()) {
                    Text(
                        text = "Tu biblioteca ya tiene títulos y metadatos limpios. No se detectaron nombres con ruido pendiente.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(320.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Se actualizarán ${proposals.size} pista(s) únicamente en el índice de Bóveda (no se renombran archivos ni se rompen playlists).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        proposals.take(40).forEach { p ->
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = p.currentTitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "→ ${p.proposedTitle}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val sub = buildList {
                                        p.proposedArtist?.let { add("Artista: $it") }
                                        p.proposedVariantTag?.let { add("Variante: $it") }
                                    }.joinToString(" • ")
                                    if (sub.isNotBlank()) {
                                        Text(
                                            text = sub,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                        if (proposals.size > 40) {
                            Text(
                                text = "… y ${proposals.size - 40} pista(s) más.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            },
            confirmButton = {
                if (proposals.isNotEmpty()) {
                    TextButton(
                        onClick = {
                            metadataCleanupPreview = null
                            onApplyMetadataCleanup(proposals)
                        }
                    ) {
                        Text("Aplicar (${proposals.size})")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { metadataCleanupPreview = null }) {
                    Text(if (proposals.isEmpty()) "Entendido" else "Cancelar")
                }
            }
        )
    }

    // Hoja de rescate de archivos locales con nombres crudos sin etiquetas embebidas
    if (showUnidentifiedSheet) {
        ModalBottomSheet(
            onDismissRequest = { showUnidentifiedSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Archivos sin identificar (${libraryState.unidentifiedItems.size})",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Estos archivos tienen nombres crudos y no incluían metadatos internos (título o artista). Toca reproducir para identificarlos o editar para completarlos.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(libraryState.unidentifiedItems, key = { it.path }) { rawItem ->
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = rawItem.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${rawItem.folderName} • ${formatBytes(rawItem.sizeBytes)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = { onPlayItem(rawItem, listOf(rawItem)) }
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = "Escuchar ${rawItem.name}",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        showUnidentifiedSheet = false
                                        selectedItemForSheet = rawItem
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Edit,
                                        contentDescription = "Editar ${rawItem.name}",
                                        tint = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Menú ⋮ de opciones de carpeta (Fijar, Importar, Filtrar/Limpiar duplicados, Eliminar o Desvincular)
    folderForOptionsSheet?.let { folder ->
        val folderDupReport = libraryState.duplicateReportByFolder[folder.name] ?: FolderDuplicateReport()
        val mappedEntity = remember(libraryState.mappedFolders, folder.name) {
            libraryState.mappedFolders.firstOrNull { it.displayName == folder.name }
        }
        ModalBottomSheet(
            onDismissRequest = { folderForOptionsSheet = null },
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
                    text = folder.name,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
                SheetActionRow(
                    title = if (folder.isPinned) "Desfijar carpeta" else "Fijar arriba",
                    subtitle = "Mantiene esta carpeta al principio de tu Bóveda",
                    icon = Icons.Rounded.PushPin,
                    onClick = {
                        folderForOptionsSheet = null
                        onTogglePinFolder(folder.name)
                    }
                )
                if (!folder.isMappedExternal) {
                    SheetActionRow(
                        title = "Importar archivos aquí",
                        subtitle = "Abre el explorador local apuntando a «${folder.name}»",
                        icon = Icons.Rounded.Add,
                        tint = MaterialTheme.colorScheme.primary,
                        onClick = {
                            folderForOptionsSheet = null
                            openExplorerFor(folder.name, null)
                        }
                    )
                }
                SheetActionRow(
                    title = "Filtrar duplicados de esta carpeta",
                    subtitle = if (!folderDupReport.isEmpty) {
                        "${folderDupReport.redundantCount} copia(s) duplicada(s) (${formatBytes(folderDupReport.totalReclaimableBytes)})"
                    } else {
                        "Sin archivos duplicados detectados"
                    },
                    icon = Icons.Rounded.FilterNone,
                    onClick = {
                        folderForOptionsSheet = null
                        setActiveSubTab(VaultSubTab.FOLDERS)
                        setOpenedFolder(folder.name)
                        onlyDuplicatesFilter = true
                    }
                )
                if (!folderDupReport.isEmpty) {
                    SheetActionRow(
                        title = "Limpiar duplicados sin riesgo",
                        subtitle = "Borra solo las ${folderDupReport.redundantCount} copia(s) repetida(s) y protege los originales",
                        icon = Icons.Rounded.CleaningServices,
                        tint = MaterialTheme.colorScheme.primary,
                        onClick = {
                            folderForOptionsSheet = null
                            confirmDuplicateCleanScope = folder.name
                        }
                    )
                }
                if (folder.isMappedExternal && mappedEntity != null) {
                    SheetActionRow(
                        title = "Desvincular carpeta",
                        subtitle = "Quita esta carpeta de YtDw; tus archivos del teléfono siguen intactos",
                        icon = Icons.Rounded.LinkOff,
                        tint = StatusError,
                        onClick = {
                            folderForOptionsSheet = null
                            if (openedFolder == folder.name) setOpenedFolder(null)
                            onUnlinkLocalFolder(mappedEntity.dirPath)
                        }
                    )
                } else if (!folder.isMappedExternal && !folder.name.equals("General", ignoreCase = true)) {
                    SheetActionRow(
                        title = "Renombrar carpeta",
                        subtitle = "Cambia el nombre sin perder archivos ni playlists virtuales",
                        icon = Icons.Rounded.DriveFileRenameOutline,
                        onClick = {
                            folderForOptionsSheet = null
                            renameFolderDraft = folder.name
                            folderToRename = folder
                        }
                    )
                    SheetActionRow(
                        title = "Eliminar carpeta",
                        subtitle = if (folder.itemCount > 0) {
                            "Podrás mover sus ${folder.itemCount} archivo(s) a General o eliminar todo"
                        } else {
                            "Elimina esta carpeta vacía de tu Bóveda"
                        },
                        icon = Icons.Rounded.Delete,
                        tint = StatusError,
                        onClick = {
                            folderForOptionsSheet = null
                            folderToDelete = folder
                        }
                    )
                }
            }
        }
    }

    // Diálogo seguro para eliminar carpeta de Bóveda (vacía o con 2 opciones si contiene archivos)
    folderToDelete?.let { targetFolder ->
        AlertDialog(
            onDismissRequest = { folderToDelete = null },
            title = { Text("Eliminar carpeta «${targetFolder.name}»", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (targetFolder.itemCount == 0) {
                        Text("¿Eliminar esta carpeta vacía de tu Bóveda?")
                    } else {
                        Text(
                            text = "Esta carpeta contiene ${targetFolder.itemCount} archivo(s). Elige qué hacer con su contenido:",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        FilledTonalButton(
                            onClick = {
                                val name = targetFolder.name
                                folderToDelete = null
                                onlyDuplicatesFilter = false
                                onDeleteFolder(name, true)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Mover contenido a General y eliminar")
                        }
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val name = targetFolder.name
                                    folderToDelete = null
                                    onlyDuplicatesFilter = false
                                    onDeleteFolder(name, false)
                                },
                            shape = MaterialTheme.shapes.medium,
                            color = StatusError.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, StatusError.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = "Eliminar carpeta y sus ${targetFolder.itemCount} archivo(s)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = StatusError,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                if (targetFolder.itemCount == 0) {
                    TextButton(
                        onClick = {
                            val name = targetFolder.name
                            folderToDelete = null
                            onlyDuplicatesFilter = false
                            onDeleteFolder(name, false)
                        }
                    ) { Text("Eliminar", color = StatusError) }
                }
            },
            dismissButton = {
                TextButton(onClick = { folderToDelete = null }) { Text("Cancelar") }
            }
        )
    }

    // Confirmación de limpieza segura de duplicados por carpeta
    confirmDuplicateCleanScope?.let { scopeFolder ->
        val report = libraryState.duplicateReportByFolder[scopeFolder] ?: FolderDuplicateReport()
        AlertDialog(
            onDismissRequest = { confirmDuplicateCleanScope = null },
            title = { Text("Limpiar duplicados en $scopeFolder", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Se eliminarán únicamente las ${report.redundantCount} copia(s) redundante(s) (${formatBytes(report.totalReclaimableBytes)}). " +
                        "Cada canción conservará intacto 1 archivo original y tus playlists se actualizarán automáticamente si apuntaban a una copia."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDuplicateCleanScope = null
                        onlyDuplicatesFilter = false
                        onCleanDuplicatesInFolder(scopeFolder)
                    }
                ) { Text("Limpiar sin riesgo") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDuplicateCleanScope = null }) { Text("Cancelar") }
            }
        )
    }

    // Confirmación de limpieza segura global de duplicados
    if (confirmGlobalDuplicateClean) {
        val report = libraryState.globalDuplicateReport
        AlertDialog(
            onDismissRequest = { confirmGlobalDuplicateClean = false },
            title = { Text("Limpiar duplicados en la Bóveda", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Se eliminarán únicamente las ${report.redundantCount} copia(s) duplicada(s) (${formatBytes(report.totalReclaimableBytes)}). " +
                        "Se protege siempre 1 archivo original por cada pista y las playlists se reasignan automáticamente."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmGlobalDuplicateClean = false
                        onlyDuplicatesFilter = false
                        onCleanGlobalDuplicates()
                    }
                ) { Text("Limpiar sin riesgo") }
            },
            dismissButton = {
                TextButton(onClick = { confirmGlobalDuplicateClean = false }) { Text("Cancelar") }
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
    onTogglePin: () -> Unit,
    onMoreActions: () -> Unit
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
            horizontalArrangement = Arrangement.spacedBy(12.dp)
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
                    if (folder.duplicateCopyCount > 0) {
                        Surface(
                            shape = CircleShape,
                            color = StatusError.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = "${folder.duplicateCopyCount} dup.",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = StatusError,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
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
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.PushPin,
                    contentDescription = if (folder.isPinned) "Desfijar carpeta ${folder.name}" else "Fijar carpeta ${folder.name}",
                    tint = if (folder.isPinned) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    },
                    modifier = Modifier.size(18.dp)
                )
            }

            IconButton(
                onClick = onMoreActions,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Opciones de carpeta ${folder.name}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VaultItemCard(
    item: VaultMediaItem,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    isNowPlaying: Boolean = false,
    isPlayerPlaying: Boolean = false,
    duplicateBadgeLabel: String? = null,
    isProtectedOriginal: Boolean = false,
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
            containerColor = when {
                isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.36f)
                isNowPlaying -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f)
                else -> MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.86f)
            }
        ),
        border = BorderStroke(
            width = if (isSelected || isNowPlaying) 1.4.dp else 1.dp,
            color = when {
                isSelected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.8f)
                isNowPlaying -> MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
                duplicateBadgeLabel != null && !isProtectedOriginal -> StatusError.copy(alpha = 0.5f)
                else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isNowPlaying) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = if (isPlayerPlaying) "Reproduciendo ahora" else "En pausa",
                            tint = if (isPlayerPlaying) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
                            },
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text(
                        text = item.cleanTitle?.takeIf { it.isNotBlank() } ?: item.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = if (isNowPlaying) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isNowPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (isNowPlaying) {
                    Spacer(Modifier.height(3.dp))
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = if (isPlayerPlaying) "Sonando ahora" else "En pausa",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
                if (duplicateBadgeLabel != null) {
                    Spacer(Modifier.height(3.dp))
                    val roleTint = if (isProtectedOriginal) StatusSuccess else StatusError
                    Surface(
                        shape = CircleShape,
                        color = roleTint.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = duplicateBadgeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = roleTint,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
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
                    item.variantTag?.takeIf { it.isNotBlank() }?.let { variant ->
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = variant,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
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
    }.onFailure {
        Toast.makeText(context, "No se pudo abrir este archivo externamente", Toast.LENGTH_SHORT).show()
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
            clipData = ClipData.newRawUri(null, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Compartir archivo"))
    }.onFailure {
        Toast.makeText(context, "No se pudo compartir este archivo", Toast.LENGTH_SHORT).show()
    }
}
