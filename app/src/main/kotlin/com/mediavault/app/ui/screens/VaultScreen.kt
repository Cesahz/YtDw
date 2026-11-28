package com.mediavault.app.ui.screens

import android.content.Context
import android.content.Intent
import android.webkit.MimeTypeMap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.VideoLibrary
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.mediavault.app.data.VaultMediaItem
import com.mediavault.app.ui.VaultLibraryUiState
import com.mediavault.app.ui.components.ChipRow
import com.mediavault.app.ui.components.EmptyState
import com.mediavault.app.ui.components.LocalMediaThumbnail
import com.mediavault.app.ui.components.ScreenTitle
import com.mediavault.app.ui.components.SheetActionRow
import com.mediavault.app.ui.components.formatBytes
import com.mediavault.app.ui.theme.StatusError
import com.mediavault.app.ui.theme.StatusSuccess
import com.mediavault.core.model.MediaMode
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class VaultFilter(val label: String) {
    ALL("Todo"),
    AUDIO("Audio"),
    VIDEO("Video")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultScreen(
    libraryState: VaultLibraryUiState,
    onPlayItem: (VaultMediaItem, List<VaultMediaItem>) -> Unit = { _, _ -> },
    onShufflePlay: (List<VaultMediaItem>) -> Unit = {},
    onCreateFolder: (MediaMode, String) -> Unit,
    onMoveItem: (VaultMediaItem, String) -> Unit,
    onDeleteItem: (VaultMediaItem) -> Unit,
    onRebuildPlaylists: () -> Unit
) {
    val context = LocalContext.current
    var filter by remember { mutableStateOf(VaultFilter.ALL) }
    var selectedFolder by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var selectedItemForSheet by remember { mutableStateOf<VaultMediaItem?>(null) }
    var itemToDelete by remember { mutableStateOf<VaultMediaItem?>(null) }
    var itemToMove by remember { mutableStateOf<VaultMediaItem?>(null) }
    var itemForDetails by remember { mutableStateOf<VaultMediaItem?>(null) }
    var showCreateFolder by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var newFolderMode by remember { mutableStateOf(MediaMode.AUDIO) }

    val availableFolders = remember(libraryState, filter) {
        val raw = when (filter) {
            VaultFilter.ALL -> libraryState.audioFolders + libraryState.videoFolders
            VaultFilter.AUDIO -> libraryState.audioFolders
            VaultFilter.VIDEO -> libraryState.videoFolders
        }
        raw.filter { it.itemCount > 0 || !it.name.equals("General", ignoreCase = true) }
            .map { it.name }
            .distinct()
    }

    val filteredItems = remember(libraryState.items, filter, selectedFolder, query) {
        libraryState.items.filter { item ->
            val modeOk = when (filter) {
                VaultFilter.ALL -> true
                VaultFilter.AUDIO -> item.mode == MediaMode.AUDIO
                VaultFilter.VIDEO -> item.mode == MediaMode.VIDEO
            }
            val folderOk = selectedFolder == null || item.folderName == selectedFolder
            val queryOk = query.isBlank() ||
                item.name.contains(query, ignoreCase = true) ||
                item.folderName.contains(query, ignoreCase = true)
            modeOk && folderOk && queryOk
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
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

        Spacer(Modifier.height(12.dp))

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            placeholder = { Text("Buscar por título o carpeta...") },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer
            )
        )

        Spacer(Modifier.height(10.dp))

        ChipRow(
            items = VaultFilter.entries,
            selected = filter,
            labelOf = { it.label },
            onSelect = {
                filter = it
                selectedFolder = null
            }
        )

        val showFolderRow = availableFolders.size > 1 ||
            (availableFolders.size == 1 && !availableFolders.first().equals("General", ignoreCase = true))
        if (showFolderRow) {
            Spacer(Modifier.height(6.dp))
            ChipRow(
                items = listOf<String?>(null) + availableFolders,
                selected = selectedFolder,
                labelOf = { it ?: "Todas las carpetas" },
                onSelect = { selectedFolder = it }
            )
        }

        Spacer(Modifier.height(12.dp))

        if (filteredItems.isEmpty()) {
            EmptyState(
                icon = Icons.Rounded.FolderOpen,
                title = "Carpeta vacía",
                text = "Tus audios y videos descargados aparecerán aquí ordenados por carpeta."
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(filteredItems, key = { it.path }) { item ->
                    VaultItemCard(
                        item = item,
                        onOpen = { onPlayItem(item, filteredItems) },
                        onMoreActions = { selectedItemForSheet = item }
                    )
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
private fun VaultItemCard(
    item: VaultMediaItem,
    onOpen: () -> Unit,
    onMoreActions: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.86f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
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
