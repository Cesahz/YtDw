package com.mediavault.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mediavault.app.R
import com.mediavault.app.ui.TrackVersionSwapUiState
import com.mediavault.app.ui.components.LocalMediaThumbnail
import com.mediavault.app.ui.components.RemoteThumbnail
import com.mediavault.app.ui.components.formatEta
import com.mediavault.app.ui.theme.StatusError
import com.mediavault.app.ui.theme.localizedLabel
import com.mediavault.core.importer.VersionIteratorMode
import com.mediavault.core.library.TrackVersionSwapPolicy
import com.mediavault.core.model.MediaMode
import com.mediavault.core.search.SearchResult

/**
 * Hoja OLED para buscar, preescuchar y reemplazar la versión de audio de una canción ya guardada
 * sin borrar sus playlists virtuales, Favoritas ni posición en cola.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReplaceTrackVersionSheet(
    state: TrackVersionSwapUiState,
    onDismiss: () -> Unit,
    onSearch: (query: String, mode: VersionIteratorMode, applyModeSuffix: Boolean) -> Unit,
    onSelectCandidate: (SearchResult) -> Unit,
    onTogglePreview: (candidateKey: String, youtubeUrl: String) -> Unit,
    onToggleKeepMetadata: (Boolean) -> Unit,
    onConfirmReplace: () -> Unit
) {
    val target = state.targetItem ?: return
    var queryDraft by remember(target.path, state.customQuery) { mutableStateOf(state.customQuery) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                LocalMediaThumbnail(
                    filePath = target.path,
                    mode = target.mode,
                    coverPath = target.coverPath,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(10.dp)),
                    iconSizeDp = 22
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.vault_swap_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    val subtitle = buildString {
                        append(target.displayTitle)
                        target.artist?.takeIf { it.isNotBlank() }?.let {
                            append(" • ")
                            append(it)
                        }
                        if (target.durationMs > 0L) {
                            append(" • ")
                            append(formatEta(target.durationMs / 1000L))
                        }
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.vault_swap_close_cd),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(
                text = stringResource(R.string.vault_swap_subtitle),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = queryDraft,
                    onValueChange = { queryDraft = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.vault_swap_search_placeholder)) },
                    trailingIcon = if (queryDraft.isNotEmpty()) {
                        {
                            IconButton(onClick = { queryDraft = "" }) {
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
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            if (queryDraft.isNotBlank()) {
                                onSearch(queryDraft.trim(), state.selectedMode, false)
                            }
                        }
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                )
                FilledTonalButton(
                    onClick = {
                        if (queryDraft.isNotBlank()) {
                            onSearch(queryDraft.trim(), state.selectedMode, false)
                        }
                    },
                    enabled = queryDraft.isNotBlank() && !state.isSearching,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = stringResource(R.string.vault_swap_search_cd),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                VersionIteratorMode.entries.forEach { mode ->
                    val isSelectedMode = state.selectedMode == mode
                    if (isSelectedMode) {
                        FilledTonalButton(
                            onClick = { onSearch(queryDraft.trim(), mode, true) },
                            contentPadding = PaddingValues(horizontal = 11.dp, vertical = 4.dp)
                        ) {
                            Text(mode.localizedLabel(), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                        }
                    } else {
                        OutlinedButton(
                            onClick = { onSearch(queryDraft.trim(), mode, true) },
                            contentPadding = PaddingValues(horizontal = 11.dp, vertical = 4.dp)
                        ) {
                            Text(mode.localizedLabel(), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            if (state.isSearching) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            state.errorMessage?.let { err ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = StatusError.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, StatusError.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusError,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            if (state.candidates.isNotEmpty()) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 310.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(state.candidates, key = { it.candidate.videoId }) { ranked ->
                        val cand = ranked.candidate
                        val isChosen = state.selectedCandidate?.videoId == cand.videoId
                        val isCurrent = TrackVersionSwapPolicy.isCurrentVersion(target.videoId, cand.videoId)
                        val previewKey = "swap_${cand.videoId}"
                        val isPlayingPreview = state.activePreviewKey == previewKey
                        val isLoadingPreview = state.loadingPreviewKey == previewKey

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectCandidate(cand) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isChosen) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.34f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            border = BorderStroke(
                                width = if (isChosen) 1.3.dp else 1.dp,
                                color = if (isChosen) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.36f)
                                }
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (isChosen) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                    contentDescription = stringResource(
                                        if (isChosen) R.string.vault_swap_candidate_selected_cd else R.string.vault_swap_candidate_select_cd
                                    ),
                                    tint = if (isChosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp)
                                )
                                RemoteThumbnail(
                                    thumbnailUrl = cand.thumbnailUrl,
                                    mode = MediaMode.AUDIO,
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Text(
                                            text = cand.title,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = if (isChosen) FontWeight.SemiBold else FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (isCurrent) {
                                            Surface(
                                                shape = CircleShape,
                                                color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f)
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.vault_swap_badge_current),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.secondary,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                    }
                                    val meta = buildString {
                                        append(cand.channelName)
                                        if (cand.durationLabel.isNotBlank()) {
                                            append(" • ")
                                            append(cand.durationLabel)
                                        }
                                        if (ranked.reason.isNotBlank()) {
                                            append(" • ")
                                            append(ranked.reason)
                                        }
                                    }
                                    Text(
                                        text = meta,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { onTogglePreview(previewKey, cand.url) },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    if (isLoadingPreview) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Icon(
                                            imageVector = if (isPlayingPreview) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                            contentDescription = stringResource(
                                                if (isPlayingPreview) R.string.vault_swap_stop_preview_cd else R.string.vault_swap_preview_cd
                                            ),
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleKeepMetadata(!state.keepOriginalMetadata) }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                    Text(
                        text = stringResource(R.string.vault_swap_keep_metadata_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.vault_swap_keep_metadata_subtitle),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = state.keepOriginalMetadata,
                    onCheckedChange = onToggleKeepMetadata
                )
            }

            Button(
                onClick = onConfirmReplace,
                enabled = state.selectedCandidate != null && !state.isSearching,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(
                        if (state.selectedCandidate != null) {
                            R.string.vault_swap_confirm_cta
                        } else {
                            R.string.vault_swap_select_prompt
                        }
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
