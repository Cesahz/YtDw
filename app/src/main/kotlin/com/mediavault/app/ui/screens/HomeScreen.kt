package com.mediavault.app.ui.screens

import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FileCopy
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.mediavault.app.R
import com.mediavault.app.data.VaultFolderInfo
import com.mediavault.app.engine.EnginePhase
import com.mediavault.app.engine.EngineState
import com.mediavault.app.ui.components.ChipRow
import com.mediavault.app.ui.components.MediaModeSegmentedSwitch
import com.mediavault.app.ui.components.PrimaryActionButton
import com.mediavault.app.ui.components.RemoteThumbnail
import com.mediavault.app.ui.components.SectionCard
import com.mediavault.app.ui.components.SheetActionRow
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
import com.mediavault.core.search.SearchResult
import com.mediavault.core.storage.DuplicateAction
import com.mediavault.core.storage.DuplicateConflict
import com.mediavault.core.url.UrlExtractor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    urlInput: String,
    searchQuery: String = "",
    searchSuggestions: List<String> = emptyList(),
    searchResults: List<SearchResult> = emptyList(),
    recentSearches: List<String> = emptyList(),
    isSearching: Boolean = false,
    searchError: String? = null,
    isResolvingLinks: Boolean = false,
    config: DownloadConfig,
    engineState: EngineState,
    appUpdateState: AppUpdateState,
    tasks: List<DownloadTask>,
    vaultItemCount: Int,
    foldersForMode: List<VaultFolderInfo>,
    audioFolders: List<VaultFolderInfo> = foldersForMode,
    videoFolders: List<VaultFolderInfo> = foldersForMode,
    playlistNames: List<String> = emptyList(),
    hasStoragePermission: Boolean,
    onUrlChange: (String) -> Unit,
    onSearchQueryChange: (String) -> Unit = {},
    onSelectSuggestion: (String) -> Unit = {},
    onSubmitSearch: (String?) -> Unit = {},
    onClearSearch: () -> Unit = {},
    onClearRecentSearches: () -> Unit = {},
    onMoveSearchToLinks: () -> Unit = {},
    onMoveLinksToSearch: () -> Unit = {},
    onPlaySearchResult: (SearchResult) -> Unit = {},
    onDownloadSearchResult: (SearchResult, MediaMode) -> Unit = { _, _ -> },
    onDownloadSearchResultWithConfig: (SearchResult, DownloadConfig) -> Unit = { res, cfg -> onDownloadSearchResult(res, cfg.mode) },
    onUpdateConfig: ((DownloadConfig) -> DownloadConfig) -> Unit,
    onEnqueue: () -> Unit,
    onPreviewDirectUrl: ((String) -> Unit)? = null,
    onCreateFolder: (MediaMode, String) -> Unit,
    onRequestStoragePermission: () -> Unit,
    onOpenUpdates: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenVault: () -> Unit,
    reduceAnimations: Boolean = false
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val scrollState = rememberScrollState()
    val dismissKeyboard: () -> Unit = {
        keyboardController?.hide()
        focusManager.clearFocus()
    }

    LaunchedEffect(scrollState.isScrollInProgress) {
        if (scrollState.isScrollInProgress) {
            dismissKeyboard()
        }
    }

    val hasActiveSearch = searchQuery.isNotBlank() || searchResults.isNotEmpty() || isSearching
    BackHandler(enabled = hasActiveSearch) {
        dismissKeyboard()
        onClearSearch()
    }

    val extractedUrls = remember(urlInput) { UrlExtractor.extract(urlInput) }
    val detectedPlatform = remember(extractedUrls) {
        extractedUrls.firstOrNull()?.let { UrlExtractor.detectPlatformLabel(it) }
    }
    val hasPlaylistUrl = remember(extractedUrls) { extractedUrls.any { UrlExtractor.isPlaylistUrl(it) } }
    val searchLooksLikeUrl = remember(searchQuery) { UrlExtractor.extract(searchQuery).isNotEmpty() }
    val linkLooksLikeKeywords = remember(urlInput, extractedUrls) {
        urlInput.trim().length >= 3 && extractedUrls.isEmpty() && !urlInput.contains("://")
    }

    var showOptionsSheet by remember { mutableStateOf(false) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var newFolderTargetMode by remember { mutableStateOf<MediaMode?>(null) }
    var onFolderCreatedCallback by remember { mutableStateOf<((String) -> Unit)?>(null) }
    var searchResultForDownloadSheet by remember { mutableStateOf<SearchResult?>(null) }

    val queuedCount = tasks.count { it.status == DownloadStatus.QUEUED }
    val activeCount = tasks.count {
        it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.POST_PROCESSING
    }

    val (statusDotColor, statusPillLabel) = when (engineState.phase) {
        EnginePhase.READY -> StatusSuccess to stringResource(R.string.hq_home_status_ready)
        EnginePhase.INITIALIZING, EnginePhase.UNINITIALIZED -> StatusQueued to stringResource(R.string.hq_home_status_preparing)
        EnginePhase.UPDATING -> StatusDownloading to stringResource(R.string.hq_home_status_updating)
        EnginePhase.ERROR -> StatusError to stringResource(R.string.hq_home_status_review)
    }

    val autoLabel = stringResource(R.string.common_mode_auto)
    val maxQualityLabel = stringResource(R.string.common_quality_max)
    val optionsSummary = if (config.mode == MediaMode.AUDIO) {
        stringResource(
            R.string.hq_home_options_summary_audio,
            config.audioFormat.extension.uppercase(),
            config.audioBitrate.kbps,
            config.customFolder ?: autoLabel
        )
    } else {
        val q = config.videoQuality.maxHeight?.let { "${it}p" } ?: maxQualityLabel
        stringResource(
            R.string.hq_home_options_summary_video,
            q,
            config.customFolder ?: autoLabel
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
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
                title = stringResource(R.string.hq_home_update_banner_title, releaseTag),
                detail = if (appUpdateState.phase == AppUpdatePhase.READY_TO_INSTALL) {
                    stringResource(R.string.hq_home_update_banner_ready)
                } else {
                    stringResource(R.string.hq_home_update_banner_available)
                },
                action = {
                    FilledTonalButton(onClick = onOpenUpdates) {
                        Text(
                            if (appUpdateState.phase == AppUpdatePhase.READY_TO_INSTALL) {
                                stringResource(R.string.hq_home_update_banner_install)
                            } else {
                                stringResource(R.string.hq_home_update_banner_view)
                            }
                        )
                    }
                }
            )
        }

        // Banner de permiso de almacenamiento solo si falta
        if (!hasStoragePermission) {
            StatusBanner(
                color = StatusQueued,
                title = stringResource(R.string.hq_home_perm_banner_title),
                detail = stringResource(R.string.hq_home_perm_banner_detail),
                action = {
                    FilledTonalButton(onClick = onRequestStoragePermission) {
                        Text(stringResource(R.string.hq_home_perm_banner_allow))
                    }
                }
            )
        }

        // Tarjeta 1: Buscador nativo de YouTube + vista previa y reproducción inmediata
        SectionCard(
            title = stringResource(R.string.hq_home_search_card_title),
            icon = Icons.Rounded.Search,
            trailing = if (searchResults.isNotEmpty() || searchQuery.isNotEmpty()) {
                {
                    TextButton(
                        onClick = {
                            dismissKeyboard()
                            onClearSearch()
                        }
                    ) {
                        Text(stringResource(R.string.hq_action_clear))
                    }
                }
            } else null
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text(stringResource(R.string.hq_home_search_placeholder)) },
                shape = MaterialTheme.shapes.medium,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        dismissKeyboard()
                        onSubmitSearch(null)
                    }
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    dismissKeyboard()
                                    onClearSearch()
                                }
                            ) {
                                Icon(
                                    Icons.Rounded.Clear,
                                    contentDescription = stringResource(R.string.common_action_clear_search)
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                dismissKeyboard()
                                onSubmitSearch(null)
                            },
                            enabled = searchQuery.isNotBlank() && !isSearching
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = stringResource(R.string.common_action_search),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            )

            // Heurística discreta si pegaron una URL en el buscador
            if (searchLooksLikeUrl) {
                Spacer(Modifier.height(8.dp))
                AssistChip(
                    onClick = onMoveSearchToLinks,
                    label = { Text(stringResource(R.string.hq_home_search_detected_link_chip)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Link,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        labelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        leadingIconContentColor = MaterialTheme.colorScheme.primary
                    )
                )
            }

            // Sugerencias de autocompletado en vivo al escribir
            if (searchSuggestions.isNotEmpty() && searchResults.isEmpty() && !isSearching && !searchLooksLikeUrl) {
                Spacer(Modifier.height(8.dp))
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        searchSuggestions.take(6).forEachIndexed { idx, suggestion ->
                            if (idx > 0) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f)
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        dismissKeyboard()
                                        onSelectSuggestion(suggestion)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(17.dp)
                                )
                                Text(
                                    text = suggestion,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    imageVector = Icons.Rounded.NorthWest,
                                    contentDescription = stringResource(R.string.hq_home_search_complete_cd),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable { onSearchQueryChange(suggestion) }
                                )
                            }
                        }
                    }
                }
            }

            // Historial local reciente (sin cuentas, borrable)
            if (recentSearches.isNotEmpty() && searchResults.isEmpty() && searchSuggestions.isEmpty() && !isSearching) {
                Spacer(Modifier.height(10.dp))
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
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = stringResource(R.string.hq_home_search_recent_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = stringResource(R.string.hq_home_search_recent_clear),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable(onClick = onClearRecentSearches)
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (term in recentSearches) {
                        AssistChip(
                            onClick = {
                                dismissKeyboard()
                                onSubmitSearch(term)
                            },
                            label = {
                                Text(
                                    text = term,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }
            }

            if (isSearching) {
                Spacer(Modifier.height(12.dp))
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape),
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (!searchError.isNullOrBlank() && !isSearching) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = searchError,
                    style = MaterialTheme.typography.bodyMedium,
                    color = StatusError
                )
            }

            if (searchResults.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.hq_home_search_results_hint),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    searchResults.take(15).forEachIndexed { index, item ->
                        if (index > 0) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
                            )
                        }
                        SearchResultRow(
                            result = item,
                            onPlay = {
                                dismissKeyboard()
                                onPlaySearchResult(item)
                            },
                            onDownload = {
                                dismissKeyboard()
                                searchResultForDownloadSheet = item
                            }
                        )
                    }
                }
            }
        }

        // Tarjeta 2: Enlace directo, lote o lista de reproducción
        SectionCard(
            title = stringResource(R.string.hq_home_link_card_title),
            icon = if (hasPlaylistUrl) Icons.AutoMirrored.Rounded.PlaylistPlay else Icons.Rounded.Link
        ) {
            OutlinedTextField(
                value = urlInput,
                onValueChange = onUrlChange,
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
                maxLines = 4,
                placeholder = {
                    Text(stringResource(R.string.hq_home_link_placeholder))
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
                                Icon(
                                    Icons.Rounded.Clear,
                                    contentDescription = stringResource(R.string.hq_action_clear)
                                )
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
                                contentDescription = stringResource(R.string.hq_home_link_paste_cd),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            )

            // Heurística discreta si escribieron texto libre en el campo de enlaces
            if (linkLooksLikeKeywords) {
                Spacer(Modifier.height(8.dp))
                AssistChip(
                    onClick = onMoveLinksToSearch,
                    label = { Text(stringResource(R.string.hq_home_link_keywords_chip)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                )
            }

            if (extractedUrls.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                val badgeText = when {
                    hasPlaylistUrl -> stringResource(R.string.hq_home_link_badge_playlist)
                    extractedUrls.size == 1 && detectedPlatform != null -> stringResource(
                        R.string.hq_home_link_badge_single_platform,
                        detectedPlatform
                    )
                    extractedUrls.size == 1 -> stringResource(R.string.hq_home_link_badge_single)
                    else -> stringResource(R.string.hq_home_link_badge_multiple, extractedUrls.size)
                }
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (hasPlaylistUrl) MaterialTheme.colorScheme.primary else StatusSuccess
                )
            }

            if (isResolvingLinks) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape),
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(Modifier.height(14.dp))

            // Interruptor segmentado de alto contraste Audio / Video MP4
            MediaModeSegmentedSwitch(
                selectedMode = config.mode,
                onSelectMode = { chosen ->
                    onUpdateConfig { it.copy(mode = chosen) }
                }
            )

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
                            text = stringResource(R.string.hq_home_options_label),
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
                        contentDescription = stringResource(R.string.hq_home_options_cd),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            val ctaLabel = when {
                isResolvingLinks -> stringResource(R.string.hq_home_cta_resolving)
                hasPlaylistUrl -> stringResource(R.string.hq_home_cta_playlist)
                extractedUrls.size > 1 -> stringResource(R.string.hq_home_cta_add_multiple, extractedUrls.size)
                activeCount > 0 -> stringResource(R.string.hq_home_cta_add_queue)
                else -> stringResource(R.string.hq_home_cta_download_now)
            }
            if (extractedUrls.isNotEmpty()) {
                PrimaryActionButton(
                    text = ctaLabel,
                    icon = Icons.Rounded.Download,
                    enabled = engineState.phase == EnginePhase.READY && !isResolvingLinks,
                    onClick = onEnqueue,
                    reduceAnimations = reduceAnimations
                )
                if (extractedUrls.size == 1 && !hasPlaylistUrl && onPreviewDirectUrl != null) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { onPreviewDirectUrl(extractedUrls.first()) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.hq_home_preview_link))
                    }
                }
            } else {
                // Botón sobrio cuando no hay enlace pegado para no ser insistente al usar YtDw como reproductor
                FilledTonalButton(
                    onClick = onEnqueue,
                    enabled = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.hq_home_cta_paste_hint))
                }
            }
        }

        // Indicadores rápidos tocables
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatPill(
                label = stringResource(R.string.hq_home_stat_queued),
                value = queuedCount.toString(),
                color = StatusQueued,
                modifier = Modifier.weight(1f),
                onClick = onOpenQueue
            )
            StatPill(
                label = stringResource(R.string.hq_home_stat_active),
                value = activeCount.toString(),
                color = StatusDownloading,
                modifier = Modifier.weight(1f),
                onClick = onOpenQueue
            )
            StatPill(
                label = stringResource(R.string.common_tab_vault),
                value = vaultItemCount.toString(),
                color = StatusSuccess,
                modifier = Modifier.weight(1f),
                onClick = onOpenVault
            )
        }

        Spacer(Modifier.height(10.dp))
    }

    // Hoja completa al tocar el botón descargar de un resultado del buscador (calidad, formato y carpeta)
    searchResultForDownloadSheet?.let { selected ->
        var sheetConfig by remember(selected.videoId) { mutableStateOf(config) }
        var extraSheetFolders by remember(selected.videoId) { mutableStateOf<List<Pair<MediaMode, String>>>(emptyList()) }
        val sheetFolders = if (sheetConfig.mode == MediaMode.AUDIO) audioFolders else videoFolders

        ModalBottomSheet(
            onDismissRequest = { searchResultForDownloadSheet = null },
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
                    text = selected.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                MediaModeSegmentedSwitch(
                    selectedMode = sheetConfig.mode,
                    onSelectMode = { chosen ->
                        sheetConfig = sheetConfig.copy(mode = chosen, customFolder = null)
                    }
                )

                if (sheetConfig.mode == MediaMode.AUDIO) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            stringResource(R.string.hq_home_audio_format),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        ChipRow(
                            items = AudioFormat.entries,
                            selected = sheetConfig.audioFormat,
                            labelOf = { it.extension.uppercase() },
                            onSelect = { sheetConfig = sheetConfig.copy(audioFormat = it) }
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            stringResource(R.string.hq_home_audio_quality),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        ChipRow(
                            items = AudioBitrate.entries,
                            selected = sheetConfig.audioBitrate,
                            labelOf = { "${it.kbps} kbps" },
                            onSelect = { sheetConfig = sheetConfig.copy(audioBitrate = it) }
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            stringResource(R.string.hq_home_video_resolution),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        ChipRow(
                            items = VideoQuality.entries,
                            selected = sheetConfig.videoQuality,
                            labelOf = { q -> q.maxHeight?.let { "${it}p" } ?: maxQualityLabel },
                            onSelect = { sheetConfig = sheetConfig.copy(videoQuality = it) }
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            stringResource(R.string.hq_destination_folder),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        TextButton(
                            onClick = {
                                newFolderTargetMode = sheetConfig.mode
                                onFolderCreatedCallback = { created ->
                                    extraSheetFolders = extraSheetFolders + (sheetConfig.mode to created)
                                    sheetConfig = sheetConfig.copy(customFolder = created)
                                }
                                showNewFolderDialog = true
                            }
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text(stringResource(R.string.hq_action_new_feminine))
                        }
                    }
                    val extraForMode = extraSheetFolders.filter { it.first == sheetConfig.mode }.map { it.second }
                    val folderOptions = remember(sheetFolders, audioFolders, videoFolders, playlistNames, extraForMode) {
                        val merged = (
                            sheetFolders.map { it.name } +
                                extraForMode +
                                audioFolders.map { it.name } +
                                videoFolders.map { it.name } +
                                playlistNames
                            )
                            .map { it.trim() }
                            .filter { it.isNotEmpty() }
                            .distinctBy { it.lowercase() }
                        listOf<String?>(null) + merged
                    }
                    ChipRow(
                        items = folderOptions,
                        selected = sheetConfig.customFolder,
                        labelOf = { it ?: autoLabel },
                        onSelect = { sheetConfig = sheetConfig.copy(customFolder = it) }
                    )
                }

                Button(
                    onClick = {
                        searchResultForDownloadSheet = null
                        onDownloadSearchResultWithConfig(selected, sheetConfig)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.hq_home_action_download_now))
                }

                SheetActionRow(
                    title = stringResource(R.string.hq_home_action_play_preview),
                    subtitle = stringResource(R.string.hq_home_action_play_preview_subtitle),
                    icon = Icons.Rounded.PlayArrow,
                    onClick = {
                        searchResultForDownloadSheet = null
                        onPlaySearchResult(selected)
                    }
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
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = stringResource(R.string.hq_home_sheet_options_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )

                MediaModeSegmentedSwitch(
                    selectedMode = config.mode,
                    onSelectMode = { chosen ->
                        onUpdateConfig { it.copy(mode = chosen, customFolder = null) }
                    }
                )

                if (config.mode == MediaMode.AUDIO) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.hq_home_audio_format),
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
                            text = stringResource(R.string.hq_home_audio_quality),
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
                            text = stringResource(R.string.hq_home_video_resolution),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        ChipRow(
                            items = VideoQuality.entries,
                            selected = config.videoQuality,
                            labelOf = { q -> q.maxHeight?.let { "${it}p" } ?: maxQualityLabel },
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
                                text = stringResource(R.string.hq_destination_folder),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        TextButton(
                            onClick = {
                                newFolderTargetMode = config.mode
                                onFolderCreatedCallback = { created ->
                                    onUpdateConfig { it.copy(customFolder = created) }
                                }
                                showNewFolderDialog = true
                            }
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text(stringResource(R.string.hq_action_new_feminine))
                        }
                    }

                    val folderOptions = remember(foldersForMode, audioFolders, videoFolders, playlistNames, config.customFolder) {
                        val mergedNames = (
                            foldersForMode.map { it.name } +
                                audioFolders.map { it.name } +
                                videoFolders.map { it.name } +
                                playlistNames +
                                listOfNotNull(config.customFolder)
                            )
                            .map { it.trim() }
                            .filter { it.isNotEmpty() }
                            .distinctBy { it.lowercase() }
                        listOf<String?>(null) + mergedNames
                    }
                    ChipRow(
                        items = folderOptions,
                        selected = config.customFolder,
                        labelOf = { it ?: autoLabel },
                        onSelect = { folder -> onUpdateConfig { it.copy(customFolder = folder) } }
                    )
                }

                Button(
                    onClick = { showOptionsSheet = false },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.common_action_done))
                }
            }
        }
    }

    if (showNewFolderDialog) {
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            title = {
                Text(
                    text = stringResource(R.string.hq_home_new_folder_title),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.hq_home_new_folder_placeholder)) }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = newFolderName.trim()
                        val targetMode = newFolderTargetMode ?: config.mode
                        if (trimmed.isNotEmpty()) {
                            onCreateFolder(targetMode, trimmed)
                            onFolderCreatedCallback?.invoke(trimmed)
                                ?: onUpdateConfig { it.copy(customFolder = trimmed) }
                        }
                        newFolderName = ""
                        newFolderTargetMode = null
                        onFolderCreatedCallback = null
                        showNewFolderDialog = false
                    }
                ) {
                    Text(stringResource(R.string.hq_home_new_folder_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialog = false }) {
                    Text(stringResource(R.string.common_action_cancel))
                }
            }
        )
    }
}

@Composable
private fun SearchResultRow(
    result: SearchResult,
    onPlay: () -> Unit,
    onDownload: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onPlay)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(width = 104.dp, height = 60.dp)
                .clip(RoundedCornerShape(10.dp))
        ) {
            RemoteThumbnail(
                thumbnailUrl = result.thumbnailUrl,
                mode = MediaMode.VIDEO,
                modifier = Modifier.fillMaxSize()
            )
            if (result.durationLabel.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(5.dp),
                    color = Color.Black.copy(alpha = 0.78f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                ) {
                    Text(
                        text = result.durationLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = if (result.isLive) MaterialTheme.colorScheme.primary else Color.White,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = result.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = result.channelName,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
        ) {
            IconButton(
                onClick = onDownload,
                modifier = Modifier.size(38.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = stringResource(R.string.hq_home_search_download_result_cd),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

/**
 * Diálogo de resolución de archivos duplicados estilo Windows:
 * evita descargas redundantes ofreciendo Omitir, Copiar localmente, Mover localmente o Descargar de nuevo.
 */
@Composable
fun DuplicateConflictDialog(
    conflict: DuplicateConflict,
    totalRemaining: Int,
    onResolve: (action: DuplicateAction, applyToAll: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var applyToAll by remember(conflict) { mutableStateOf(false) }
    val displayTitle = conflict.existing.title.ifBlank { conflict.candidate.title }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        icon = {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = StatusQueued,
                modifier = Modifier.size(28.dp)
            )
        },
        title = {
            Text(
                text = if (totalRemaining > 1) {
                    stringResource(R.string.hq_dup_title_multiple, totalRemaining)
                } else {
                    stringResource(R.string.hq_dup_title_single)
                },
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = displayTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.hq_dup_existing_in, conflict.existing.folderName),
                            style = MaterialTheme.typography.bodyMedium,
                            color = StatusSuccess
                        )
                        Text(
                            text = stringResource(R.string.hq_dup_target_folder, conflict.candidate.targetFolder),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (totalRemaining > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { applyToAll = !applyToAll },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = applyToAll,
                            onCheckedChange = { applyToAll = it }
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.hq_dup_apply_remaining, totalRemaining - 1),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onResolve(DuplicateAction.SKIP, applyToAll) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.hq_dup_action_skip))
                    }

                    if (!conflict.sameFolder) {
                        FilledTonalButton(
                            onClick = { onResolve(DuplicateAction.COPY_LOCAL, applyToAll) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.FileCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.hq_dup_action_copy))
                        }

                        OutlinedButton(
                            onClick = { onResolve(DuplicateAction.MOVE_LOCAL, applyToAll) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.DriveFileMove,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.hq_dup_action_move))
                        }
                    }

                    Button(
                        onClick = { onResolve(DuplicateAction.REDOWNLOAD, applyToAll) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.hq_dup_action_redownload))
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_action_cancel))
            }
        }
    )
}
