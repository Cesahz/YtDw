package com.mediavault.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mediavault.app.data.VaultFolderInfo
import com.mediavault.app.ui.ImportItemBucket
import com.mediavault.app.ui.SpotifyImportItemUi
import com.mediavault.app.ui.SpotifyImportUiState
import com.mediavault.app.ui.components.ChipRow
import com.mediavault.app.ui.components.RemoteThumbnail
import com.mediavault.app.ui.components.formatEta
import com.mediavault.app.ui.theme.StatusError
import com.mediavault.app.ui.theme.StatusSuccess
import com.mediavault.core.importer.VersionIteratorMode
import com.mediavault.core.model.MediaMode
import com.mediavault.core.search.SearchResult

private enum class ImportFilterTab(val label: String) {
    ALL("Todas"),
    EXACT("Listas"),
    IN_VAULT("En Bóveda"),
    REVIEW("Revisar")
}

/**
 * Importador inteligente de playlists de Spotify (Solo Audio de alta fidelidad):
 * - Acepta enlace público de playlist, álbum o canción sin login ni API keys.
 * - Reutiliza primero canciones ya presentes en la Bóveda (0 datos, 0 duplicados).
 * - Empareja faltantes respetando artista y variante exacta (`slowed`, `cover`, `acoustic`, `live`...).
 * - Ofrece preescucha rápida de 15–30 s e iterador de versiones/covers/otros artistas.
 * - Descarga solo las pistas confirmadas y crea la playlist virtual en el orden exacto de Spotify.
 */
@Composable
internal fun SpotifyPlaylistImporterDialog(
    state: SpotifyImportUiState,
    vaultFolders: List<VaultFolderInfo>,
    onDismiss: () -> Unit,
    onAnalyzeUrl: (String) -> Unit,
    onOpenExportify: () -> Unit = {},
    onPickCsvFile: () -> Unit = {},
    onImportDetectedCsv: () -> Unit = {},
    onDismissDetectedCsv: () -> Unit = {},
    onToggleSelectItem: (Int) -> Unit,
    onSelectAllSuggestedReview: () -> Unit,
    onSelectCandidateForItem: (trackIndex: Int, candidate: SearchResult) -> Unit,
    onIterateVersionsForItem: (trackIndex: Int, mode: VersionIteratorMode) -> Unit,
    onTogglePreviewSpotify: (trackIndex: Int, previewUrl: String) -> Unit,
    onTogglePreviewYouTube: (candidateKey: String, youtubeUrl: String) -> Unit,
    onStopPreview: () -> Unit,
    onConfirmImport: (targetFolder: String, playlistName: String) -> Unit
) {
    var urlDraft by remember(state.sourceUrl) { mutableStateOf(state.sourceUrl) }
    var activeFilter by remember { mutableStateOf(ImportFilterTab.ALL) }
    var expandedIteratorIndex by remember { mutableStateOf<Int?>(null) }

    val defaultFolder = remember(state.playlistTitle) {
        state.playlistTitle.trim().take(42).ifBlank { "General" }
    }
    var targetFolder by remember(defaultFolder) { mutableStateOf(defaultFolder) }
    var playlistNameDraft by remember(state.playlistTitle) { mutableStateOf(state.playlistTitle) }
    var importSubmitted by remember(state.isOpen, state.sourceUrl, state.playlistTitle, state.items.size) { mutableStateOf(false) }

    val folderChoices = remember(vaultFolders, defaultFolder) {
        (listOf(defaultFolder, "General") + vaultFolders.filter { !it.isMappedExternal }.map { it.name }).distinct()
    }

    val inVaultCount = remember(state.items) { state.items.count { it.bucket == ImportItemBucket.IN_VAULT } }
    val exactCount = remember(state.items) { state.items.count { it.bucket == ImportItemBucket.EXACT_READY } }
    val reviewCount = remember(state.items) { state.items.count { it.bucket == ImportItemBucket.NEEDS_REVIEW || it.bucket == ImportItemBucket.NOT_FOUND } }
    val selectedToDownloadCount = remember(state.items) {
        state.items.count { it.bucket != ImportItemBucket.IN_VAULT && it.isSelectedForDownload && it.selectedCandidate != null }
    }
    val selectableReviewCount = remember(state.items) {
        state.items.count {
            (it.bucket == ImportItemBucket.NEEDS_REVIEW || it.bucket == ImportItemBucket.NOT_FOUND) &&
                it.selectedCandidate != null &&
                !it.isSelectedForDownload
        }
    }

    val visibleItems = remember(state.items, activeFilter) {
        when (activeFilter) {
            ImportFilterTab.ALL -> state.items
            ImportFilterTab.EXACT -> state.items.filter { it.bucket == ImportItemBucket.EXACT_READY }
            ImportFilterTab.IN_VAULT -> state.items.filter { it.bucket == ImportItemBucket.IN_VAULT }
            ImportFilterTab.REVIEW -> state.items.filter {
                it.bucket == ImportItemBucket.NEEDS_REVIEW || it.bucket == ImportItemBucket.NOT_FOUND
            }
        }
    }

    Dialog(
        onDismissRequest = {
            onStopPreview()
            onDismiss()
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Cabecera OLED
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = {
                        onStopPreview()
                        onDismiss()
                    }
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Cerrar importador", tint = Color.White)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Importador de Spotify",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = "Solo audio • portada y metadatos oficiales • Bóveda primero",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.68f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (state.activePreviewKey != null) {
                    Surface(
                        modifier = Modifier.clickable(onClick = onStopPreview),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = "Detener vista previa", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                            Text("Parar", style = MaterialTheme.typography.labelSmall, color = Color.White, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            // Caja de entrada de URL de Spotify
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = urlDraft,
                    onValueChange = { urlDraft = it },
                    singleLine = true,
                    placeholder = { Text("Pega un enlace público de playlist, álbum o canción de Spotify...") },
                    modifier = Modifier.weight(1f)
                )
                FilledTonalButton(
                    onClick = { onAnalyzeUrl(urlDraft.trim()) },
                    enabled = urlDraft.isNotBlank() && !state.isFetchingPlaylist
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Analizar")
                }
            }

            // Detección automática de archivo .csv recién descargado desde Exportify en Download/
            if (state.detectedCsvPath != null && !state.isFetchingPlaylist) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.32f),
                    border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FileOpen,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Playlist CSV detectada en Descargas",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Text(
                                    text = "${state.detectedCsvName.orEmpty()} • ${state.detectedCsvTrackCount} canciones",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.8f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onImportDetectedCsv,
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                            ) {
                                Text("Importar ahora", maxLines = 1)
                            }
                            OutlinedButton(onClick = onDismissDetectedCsv) {
                                Text("Descartar")
                            }
                        }
                    }
                }
            }

            // Error claro si el enlace es privado o inválido
            state.errorMessage?.let { err ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = StatusError.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, StatusError.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusError,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            // Progreso de análisis / emparejamiento
            if (state.isFetchingPlaylist || state.isMatchingTracks) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val statusLabel = if (state.isFetchingPlaylist) {
                        "Leyendo metadatos oficiales de Spotify..."
                    } else {
                        "Emparejando audio (${state.matchedProgress}/${state.totalToMatch}) respetando artista y versión..."
                    }
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (state.isMatchingTracks && state.totalToMatch > 0) {
                        LinearProgressIndicator(
                            progress = { (state.matchedProgress.toFloat() / state.totalToMatch.toFloat()).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            }

            if (state.items.isNotEmpty()) {
                // Tarjeta resumen de la playlist de Spotify
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        RemoteThumbnail(
                            thumbnailUrl = state.playlistCoverUrl,
                            mode = MediaMode.AUDIO,
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = state.playlistTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${state.items.size} pista(s) • $inVaultCount en Bóveda • $exactCount exactas • $reviewCount por revisar",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            state.infoNote?.let { note ->
                                Text(
                                    text = note,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }

                // Aviso guiado cuando el enlace público de Spotify llega al tope de 100 canciones
                if (state.isTruncatedAt100) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 4.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "¿Tu playlist tiene más de 100 canciones? Exporta el .csv en Exportify y al volver a YtDw lo detectaremos automáticamente.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = onOpenExportify,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Language, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Abrir Exportify", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                OutlinedButton(
                                    onClick = onPickCsvFile,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Elegir .csv", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }

                // Pestañas de clasificación: Todas | Revisar (destacada si > 0) | Listas | En Bóveda
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val counts = mapOf(
                        ImportFilterTab.ALL to state.items.size,
                        ImportFilterTab.EXACT to exactCount,
                        ImportFilterTab.IN_VAULT to inVaultCount,
                        ImportFilterTab.REVIEW to reviewCount
                    )
                    val orderedTabs = if (reviewCount > 0) {
                        listOf(
                            ImportFilterTab.ALL,
                            ImportFilterTab.REVIEW,
                            ImportFilterTab.EXACT,
                            ImportFilterTab.IN_VAULT
                        )
                    } else {
                        ImportFilterTab.entries
                    }
                    orderedTabs.forEach { tab ->
                        val selected = activeFilter == tab
                        val isAlertReview = tab == ImportFilterTab.REVIEW && reviewCount > 0 && !selected
                        val reviewAmber = Color(0xFFF59E0B)
                        Surface(
                            modifier = Modifier.clickable { activeFilter = tab },
                            shape = CircleShape,
                            color = when {
                                selected -> MaterialTheme.colorScheme.primary
                                isAlertReview -> reviewAmber.copy(alpha = 0.18f)
                                else -> MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            border = BorderStroke(
                                width = if (selected || isAlertReview) 1.2.dp else 1.dp,
                                color = when {
                                    selected -> MaterialTheme.colorScheme.primary
                                    isAlertReview -> reviewAmber.copy(alpha = 0.7f)
                                    else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                }
                            )
                        ) {
                            Text(
                                text = "${tab.label} (${counts[tab] ?: 0})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected || isAlertReview) FontWeight.Bold else FontWeight.Medium,
                                color = when {
                                    selected -> MaterialTheme.colorScheme.onPrimary
                                    isAlertReview -> reviewAmber
                                    else -> MaterialTheme.colorScheme.onSurface
                                },
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                // Acceso directo visible cuando hay pistas pendientes de revisión
                if (activeFilter != ImportFilterTab.REVIEW && reviewCount > 0 && !state.isMatchingTracks) {
                    val reviewAmber = Color(0xFFF59E0B)
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 4.dp)
                            .clickable { activeFilter = ImportFilterTab.REVIEW },
                        shape = MaterialTheme.shapes.medium,
                        color = reviewAmber.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, reviewAmber.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "$reviewCount pista(s) para revisar y preescuchar antes de descargar",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                modifier = Modifier.weight(1f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Revisar",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = reviewAmber
                            )
                        }
                    }
                }

                // Acción rápida en bloque cuando el usuario abre el reporte de Revisar / Faltantes
                if (activeFilter == ImportFilterTab.REVIEW && selectableReviewCount > 0) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = onSelectAllSuggestedReview) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Agregar todas las sugeridas ($selectableReviewCount)")
                        }
                    }
                }

                // Listado principal de pistas con preescucha rápida 15-30 s e iterador de versiones
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(visibleItems, key = { "${it.source.index}_${it.source.sourceId}" }) { item ->
                        SpotifyImportTrackCard(
                            item = item,
                            activePreviewKey = state.activePreviewKey,
                            isLoadingPreviewKey = state.loadingPreviewKey,
                            isIteratorExpanded = expandedIteratorIndex == item.source.index,
                            onToggleSelect = { onToggleSelectItem(item.source.index) },
                            onToggleExpandIterator = {
                                expandedIteratorIndex = if (expandedIteratorIndex == item.source.index) null else item.source.index
                            },
                            onPreviewSpotify = { url -> onTogglePreviewSpotify(item.source.index, url) },
                            onPreviewYouTube = onTogglePreviewYouTube,
                            onSelectCandidate = { cand -> onSelectCandidateForItem(item.source.index, cand) },
                            onIterateVersion = { mode -> onIterateVersionsForItem(item.source.index, mode) }
                        )
                    }
                }

                // Panel inferior fijo: carpeta destino + nombre de playlist virtual + confirmar descarga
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
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = playlistNameDraft,
                                onValueChange = { playlistNameDraft = it },
                                singleLine = true,
                                label = { Text("Nombre de playlist virtual") },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Text(
                            text = "Guardar audios descargados en carpeta:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        ChipRow(
                            items = folderChoices,
                            selected = targetFolder,
                            labelOf = { it },
                            onSelect = { targetFolder = it }
                        )
                        Button(
                            onClick = {
                                if (!importSubmitted) {
                                    importSubmitted = true
                                    onStopPreview()
                                    onConfirmImport(targetFolder, playlistNameDraft.trim().ifBlank { state.playlistTitle })
                                }
                            },
                            enabled = !importSubmitted && !state.isFetchingPlaylist && (selectedToDownloadCount > 0 || inVaultCount > 0),
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            val btnText = when {
                                selectedToDownloadCount > 0 && inVaultCount > 0 ->
                                    "Descargar $selectedToDownloadCount audio(s) y unir $inVaultCount de Bóveda"
                                selectedToDownloadCount > 0 ->
                                    "Descargar $selectedToDownloadCount audio(s) y crear playlist"
                                else ->
                                    "Crear playlist con $inVaultCount pista(s) de tu Bóveda"
                            }
                            Text(btnText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            } else if (!state.isFetchingPlaylist) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LibraryMusic,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(52.dp)
                        )
                        Text(
                            text = "Importa playlists públicas de Spotify",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Pega un enlace de Spotify o compártelo directo desde la app. YtDw reutiliza lo que ya tienes en Bóveda, respeta artista y versión (slowed, cover, acústica), te deja preescuchar 15–30 s y descarga solo audio con portada oficial.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(6.dp))
                        FilledTonalButton(
                            onClick = onPickCsvFile,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Importar archivo .csv / .txt (sin límite)")
                        }
                        OutlinedButton(
                            onClick = onOpenExportify,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Language, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Abrir Exportify (+100 temas o privadas)")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpotifyImportTrackCard(
    item: SpotifyImportItemUi,
    activePreviewKey: String?,
    isLoadingPreviewKey: String?,
    isIteratorExpanded: Boolean,
    onToggleSelect: () -> Unit,
    onToggleExpandIterator: () -> Unit,
    onPreviewSpotify: (String) -> Unit,
    onPreviewYouTube: (candidateKey: String, youtubeUrl: String) -> Unit,
    onSelectCandidate: (SearchResult) -> Unit,
    onIterateVersion: (VersionIteratorMode) -> Unit
) {
    val src = item.source
    val isVault = item.bucket == ImportItemBucket.IN_VAULT
    val badgeColor = when (item.bucket) {
        ImportItemBucket.IN_VAULT -> StatusSuccess
        ImportItemBucket.EXACT_READY -> MaterialTheme.colorScheme.primary
        ImportItemBucket.NEEDS_REVIEW -> Color(0xFFF59E0B)
        ImportItemBucket.NOT_FOUND -> StatusError
    }
    val badgeLabel = when (item.bucket) {
        ImportItemBucket.IN_VAULT -> "Ya en Bóveda"
        ImportItemBucket.EXACT_READY -> "Coincidencia exacta"
        ImportItemBucket.NEEDS_REVIEW -> "Revisar versión"
        ImportItemBucket.NOT_FOUND -> "No encontrada"
    }
    val spPreviewKey = "sp_${src.index}"
    val spPlaying = activePreviewKey == spPreviewKey
    val spLoading = isLoadingPreviewKey == spPreviewKey

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            1.dp,
            when {
                isVault -> StatusSuccess.copy(alpha = 0.45f)
                item.isSelectedForDownload && item.selectedCandidate != null -> MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isVault) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Ya en Bóveda",
                        tint = StatusSuccess,
                        modifier = Modifier.size(22.dp)
                    )
                } else {
                    IconButton(
                        onClick = onToggleSelect,
                        enabled = item.selectedCandidate != null,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = if (item.isSelectedForDownload && item.selectedCandidate != null) {
                                Icons.Rounded.CheckCircle
                            } else {
                                Icons.Rounded.RadioButtonUnchecked
                            },
                            contentDescription = "Seleccionar pista",
                            tint = if (item.isSelectedForDownload && item.selectedCandidate != null) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${src.index + 1}. ${src.cleanTitle}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val meta = buildString {
                        if (src.artists.isNotBlank()) append(src.artists)
                        if (src.durationMs > 0L) {
                            if (isNotEmpty()) append(" • ")
                            append(formatEta(src.durationMs / 1000L))
                        }
                    }
                    if (meta.isNotBlank()) {
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(shape = CircleShape, color = badgeColor.copy(alpha = 0.16f)) {
                            Text(
                                text = badgeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = badgeColor,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                        src.variantTag?.let { vt ->
                            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f)) {
                                Text(
                                    text = vt,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }

                // Preescucha rápida oficial de Spotify (30 s) cuando está disponible
                val spotifyPreviewUrl = src.previewUrl
                if (!spotifyPreviewUrl.isNullOrBlank()) {
                    FilledTonalButton(
                        onClick = { onPreviewSpotify(spotifyPreviewUrl) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        if (spLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(
                                imageVector = if (spPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                contentDescription = "Preescuchar Spotify",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(Modifier.width(3.dp))
                        Text(if (spPlaying) "Parar" else "30s", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            // Candidato seleccionado actualmente + botón de preescucha + iterador de versiones/covers/artistas
            if (!isVault) {
                val chosen = item.selectedCandidate
                if (chosen != null) {
                    val ytKey = "yt_${src.index}_${chosen.videoId}"
                    val ytPlaying = activePreviewKey == ytKey
                    val ytLoading = isLoadingPreviewKey == ytKey
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = chosen.title,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = buildString {
                                        append(chosen.channelName)
                                        if (chosen.durationLabel.isNotBlank()) {
                                            append(" • ")
                                            append(chosen.durationLabel)
                                        }
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = { onPreviewYouTube(ytKey, chosen.url) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                if (ytLoading) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(
                                        imageVector = if (ytPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                        contentDescription = "Probar audio candidato",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = item.matchReason.ifBlank { "Sin candidato elegido" },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = onToggleExpandIterator,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (isIteratorExpanded) "Ocultar versiones" else "Otras versiones / covers",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }

                AnimatedVisibility(visible = isIteratorExpanded) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            VersionIteratorMode.entries.forEach { mode ->
                                OutlinedButton(
                                    onClick = { onIterateVersion(mode) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(mode.label, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                        if (item.isIteratingVersions) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        item.alternatives.forEach { ranked ->
                            val cand = ranked.candidate
                            val isChosen = item.selectedCandidate?.videoId == cand.videoId
                            val altKey = "alt_${src.index}_${cand.videoId}"
                            val altPlaying = activePreviewKey == altKey
                            val altLoading = isLoadingPreviewKey == altKey
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectCandidate(cand) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isChosen) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainer
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (isChosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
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
                                        contentDescription = null,
                                        tint = if (isChosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = cand.title,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = buildString {
                                                append(cand.channelName)
                                                if (cand.durationLabel.isNotBlank()) {
                                                    append(" • ")
                                                    append(cand.durationLabel)
                                                }
                                                if (ranked.reason.isNotBlank()) {
                                                    append(" • ")
                                                    append(ranked.reason)
                                                }
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = { onPreviewYouTube(altKey, cand.url) },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        if (altLoading) {
                                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                        } else {
                                            Icon(
                                                imageVector = if (altPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                                contentDescription = "Preescuchar alternativa",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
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
    }
}
