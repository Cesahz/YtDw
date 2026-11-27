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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.mediavault.app.data.VaultMediaItem
import com.mediavault.app.ui.VaultLibraryUiState
import com.mediavault.app.ui.components.ChipRow
import com.mediavault.app.ui.components.EmptyState
import com.mediavault.app.ui.components.ScreenTitle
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

@Composable
fun VaultScreen(
    libraryState: VaultLibraryUiState,
    onCreateFolder: (MediaMode, String) -> Unit,
    onMoveItem: (VaultMediaItem, String) -> Unit,
    onDeleteItem: (VaultMediaItem) -> Unit,
    onRebuildPlaylists: () -> Unit
) {
    val context = LocalContext.current
    var filter by remember { mutableStateOf(VaultFilter.ALL) }
    var selectedFolder by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var itemToDelete by remember { mutableStateOf<VaultMediaItem?>(null) }
    var itemToMove by remember { mutableStateOf<VaultMediaItem?>(null) }
    var showCreateFolder by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var newFolderMode by remember { mutableStateOf(MediaMode.AUDIO) }

    val availableFolders = remember(libraryState, filter) {
        when (filter) {
            VaultFilter.ALL -> (libraryState.audioFolders + libraryState.videoFolders).map { it.name }.distinct()
            VaultFilter.AUDIO -> libraryState.audioFolders.map { it.name }
            VaultFilter.VIDEO -> libraryState.videoFolders.map { it.name }
        }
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
                        tint = MaterialTheme.colorScheme.primary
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

        if (availableFolders.isNotEmpty()) {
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
                        onOpen = { openMediaExternally(context, item) },
                        onShare = { shareMediaExternally(context, item) },
                        onMove = { itemToMove = item },
                        onDelete = { itemToDelete = item }
                    )
                }
            }
        }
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
            title = { Text("Mover a carpeta (${target.mode.name.lowercase()})", fontWeight = FontWeight.Bold) },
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
            title = { Text("Crear carpeta / playlist", fontWeight = FontWeight.Bold) },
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
    onShare: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit
) {
    val dateLabel = remember(item.lastModified) {
        SimpleDateFormat("dd/MM/yy", Locale.getDefault()).format(Date(item.lastModified))
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = if (item.mode == MediaMode.AUDIO) Icons.Rounded.LibraryMusic else Icons.Rounded.VideoLibrary,
                    contentDescription = null,
                    tint = if (item.mode == MediaMode.AUDIO) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(26.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${item.folderName} • ${formatBytes(item.sizeBytes)} • $dateLabel",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                IconButton(onClick = onOpen) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Abrir", tint = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = onMove) {
                    Icon(Icons.AutoMirrored.Rounded.DriveFileMove, contentDescription = "Mover carpeta")
                }
                IconButton(onClick = onShare) {
                    Icon(Icons.Rounded.Share, contentDescription = "Compartir")
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Eliminar", tint = StatusError)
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
