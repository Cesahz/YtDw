package com.mediavault.app.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.HourglassEmpty
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mediavault.app.ui.components.EmptyState
import com.mediavault.app.ui.components.ScreenTitle
import com.mediavault.app.ui.components.formatEta
import com.mediavault.app.ui.theme.StatusDownloading
import com.mediavault.app.ui.theme.StatusError
import com.mediavault.app.ui.theme.StatusQueued
import com.mediavault.app.ui.theme.StatusSuccess
import com.mediavault.core.model.MediaMode
import com.mediavault.core.queue.DownloadStatus
import com.mediavault.core.queue.DownloadTask

@Composable
fun QueueScreen(
    tasks: List<DownloadTask>,
    onCancel: (String) -> Unit,
    onRetry: (DownloadTask) -> Unit,
    onClearFinished: () -> Unit
) {
    val hasFinished = tasks.any {
        it.status == DownloadStatus.COMPLETED ||
            it.status == DownloadStatus.FAILED ||
            it.status == DownloadStatus.CANCELLED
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
                title = "Cola de descargas",
                subtitle = "Descargas activas en segundo plano",
                modifier = Modifier.weight(1f)
            )
            if (hasFinished) {
                TextButton(onClick = onClearFinished) {
                    Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("Limpiar")
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        if (tasks.isEmpty()) {
            EmptyState(
                icon = Icons.Rounded.HourglassEmpty,
                title = "Sin descargas en cola",
                text = "Pega un link o playlist desde Inicio, o comparte directo desde YouTube."
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(tasks, key = { it.id }) { task ->
                    QueueTaskCard(
                        task = task,
                        onCancel = { onCancel(task.id) },
                        onRetry = { onRetry(task) }
                    )
                }
            }
        }
    }
}

@Composable
private fun QueueTaskCard(
    task: DownloadTask,
    onCancel: () -> Unit,
    onRetry: () -> Unit
) {
    val statusColor = when (task.status) {
        DownloadStatus.DOWNLOADING, DownloadStatus.POST_PROCESSING -> StatusDownloading
        DownloadStatus.QUEUED -> StatusQueued
        DownloadStatus.COMPLETED -> StatusSuccess
        DownloadStatus.FAILED, DownloadStatus.CANCELLED -> StatusError
    }

    val statusText = when (task.status) {
        DownloadStatus.QUEUED -> "En cola"
        DownloadStatus.DOWNLOADING -> "Descargando"
        DownloadStatus.POST_PROCESSING -> task.stageLabel.ifBlank { "Procesando archivo" }
        DownloadStatus.COMPLETED -> "Completado"
        DownloadStatus.FAILED -> "Error"
        DownloadStatus.CANCELLED -> "Cancelado"
    }

    val animatedProgress by animateFloatAsState(
        targetValue = (task.progressPercent / 100f).coerceIn(0f, 1f),
        animationSpec = tween(250),
        label = "taskProgress"
    )

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.35f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (task.config.mode == MediaMode.AUDIO) {
                        Icons.Rounded.AudioFile
                    } else {
                        Icons.Rounded.VideoFile
                    },
                    contentDescription = null,
                    tint = statusColor,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    val prefix = if (task.playlistIndex != null && task.playlistTotal != null) {
                        "[${task.playlistIndex}/${task.playlistTotal}] "
                    } else ""
                    Text(
                        text = prefix + task.title.ifBlank { task.url },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val meta = buildString {
                        append(if (task.config.mode == MediaMode.AUDIO) task.config.audioFormat.extension.uppercase() else "${task.config.videoQuality.maxHeight ?: "MAX"}p MP4")
                        task.config.customFolder?.let { append(" • $it") }
                    }
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                when (task.status) {
                    DownloadStatus.QUEUED, DownloadStatus.DOWNLOADING, DownloadStatus.POST_PROCESSING -> {
                        IconButton(onClick = onCancel) {
                            Icon(Icons.Rounded.Cancel, contentDescription = "Cancelar", tint = StatusError)
                        }
                    }
                    DownloadStatus.FAILED, DownloadStatus.CANCELLED -> {
                        IconButton(onClick = onRetry) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Reintentar", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                    DownloadStatus.COMPLETED -> Unit
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = statusColor.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelMedium,
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

                if (task.status == DownloadStatus.DOWNLOADING || task.status == DownloadStatus.POST_PROCESSING) {
                    val eta = task.etaSeconds?.let { " • ETA ${formatEta(it)}" }.orEmpty()
                    Text(
                        text = "${task.progressPercent.toInt()}% • ${task.speedLabel.ifBlank { "--" }}$eta",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (task.status == DownloadStatus.DOWNLOADING || task.status == DownloadStatus.POST_PROCESSING) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(CircleShape),
                    color = statusColor,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    strokeCap = StrokeCap.Round
                )
            }

            if (!task.errorMessage.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = task.errorMessage!!,
                    style = MaterialTheme.typography.bodyMedium,
                    color = StatusError,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
