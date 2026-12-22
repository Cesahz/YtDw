package com.mediavault.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.HourglassEmpty
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mediavault.app.R
import com.mediavault.app.ui.components.EmptyState
import com.mediavault.app.ui.components.RemoteThumbnail
import com.mediavault.app.ui.components.ScreenTitle
import com.mediavault.app.ui.components.formatEta
import com.mediavault.app.ui.components.formatTransferBytes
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
    onRetryAllFailed: () -> Unit = {},
    onOpenCompletedTask: (DownloadTask) -> Unit = {},
    onClearFinished: () -> Unit
) {
    val activeCount = tasks.count {
        it.status == DownloadStatus.QUEUED ||
            it.status == DownloadStatus.DOWNLOADING ||
            it.status == DownloadStatus.POST_PROCESSING
    }
    val completedCount = tasks.count { it.status == DownloadStatus.COMPLETED }
    val failedCount = tasks.count { it.status == DownloadStatus.FAILED }
    val hasFinished = tasks.any {
        it.status == DownloadStatus.COMPLETED ||
            it.status == DownloadStatus.FAILED ||
            it.status == DownloadStatus.CANCELLED
    }

    val idleSubtitle = stringResource(R.string.hq_queue_subtitle_idle)
    val subtitleText = if (tasks.isEmpty()) {
        idleSubtitle
    } else {
        buildList {
            if (activeCount > 0) add(stringResource(R.string.hq_queue_count_active, activeCount))
            if (completedCount > 0) add(stringResource(R.string.hq_queue_count_completed, completedCount))
            if (failedCount > 0) add(stringResource(R.string.hq_queue_count_failed, failedCount))
        }.joinToString(" • ").ifBlank { idleSubtitle }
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
                title = stringResource(R.string.hq_queue_title),
                subtitle = subtitleText,
                modifier = Modifier.weight(1f)
            )
            if (hasFinished) {
                TextButton(onClick = onClearFinished) {
                    Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.hq_action_clear))
                }
            }
        }

        if (failedCount > 0) {
            Spacer(Modifier.height(10.dp))
            FilledTonalButton(
                onClick = onRetryAllFailed,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.hq_queue_retry_all, failedCount))
            }
        }

        Spacer(Modifier.height(14.dp))

        if (tasks.isEmpty()) {
            EmptyState(
                icon = Icons.Rounded.HourglassEmpty,
                title = stringResource(R.string.hq_queue_empty_title),
                text = stringResource(R.string.hq_queue_empty_text)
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
                        onRetry = { onRetry(task) },
                        onOpenCompleted = { onOpenCompletedTask(task) }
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
    onRetry: () -> Unit,
    onOpenCompleted: () -> Unit
) {
    val context = LocalContext.current
    var showErrorDetails by remember(task.id) { mutableStateOf(false) }

    val statusColor = when (task.status) {
        DownloadStatus.DOWNLOADING, DownloadStatus.POST_PROCESSING -> StatusDownloading
        DownloadStatus.QUEUED -> StatusQueued
        DownloadStatus.COMPLETED -> StatusSuccess
        DownloadStatus.FAILED, DownloadStatus.CANCELLED -> StatusError
    }

    val isIndeterminate = task.isIndeterminateProgress
    val statusText = when (task.status) {
        DownloadStatus.QUEUED -> if (task.attemptCount > 1) {
            stringResource(R.string.hq_queue_status_retrying)
        } else {
            stringResource(R.string.hq_queue_status_queued)
        }
        DownloadStatus.DOWNLOADING -> if (isIndeterminate) {
            task.stageLabel.ifBlank { stringResource(R.string.hq_queue_status_connecting) }
        } else {
            stringResource(R.string.hq_queue_status_downloading)
        }
        DownloadStatus.POST_PROCESSING -> task.stageLabel.ifBlank { stringResource(R.string.hq_queue_status_processing) }
        DownloadStatus.COMPLETED -> stringResource(R.string.hq_queue_status_completed)
        DownloadStatus.FAILED -> stringResource(R.string.hq_queue_status_failed)
        DownloadStatus.CANCELLED -> stringResource(R.string.hq_queue_status_cancelled)
    }

    val animatedProgress by animateFloatAsState(
        targetValue = (task.progressPercent / 100f).coerceIn(0f, 1f),
        animationSpec = tween(220),
        label = "taskProgress"
    )

    val sizeLabel = remember(task.downloadedBytes, task.totalBytes, task.isEstimatedTotal) {
        formatTransferBytes(
            downloadedBytes = task.downloadedBytes,
            totalBytes = task.totalBytes,
            isEstimatedTotal = task.isEstimatedTotal
        )
    }

    val fetchingTitle = stringResource(R.string.hq_queue_fetching_title)
    val displayTitle = remember(task.title, task.playlistIndex, task.playlistTotal, fetchingTitle) {
        val prefix = if (task.playlistIndex != null && task.playlistTotal != null) {
            "[${task.playlistIndex}/${task.playlistTotal}] "
        } else {
            ""
        }
        val cleanTitle = task.title.trim().ifBlank { fetchingTitle }
        prefix + cleanTitle
    }

    val isCompleted = task.status == DownloadStatus.COMPLETED
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
            .then(if (isCompleted) Modifier.clickable(onClick = onOpenCompleted) else Modifier),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.88f)
        ),
        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.36f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                RemoteThumbnail(
                    thumbnailUrl = task.thumbnailUrl,
                    mode = task.config.mode,
                    modifier = Modifier
                        .size(width = 68.dp, height = 50.dp)
                        .clip(RoundedCornerShape(12.dp))
                )

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    val maxQualityLabel = stringResource(R.string.common_quality_max)
                    val clipSuffix = stringResource(R.string.hq_queue_meta_clip)
                    val attemptSuffix = if (task.attemptCount > 1) {
                        stringResource(R.string.hq_queue_meta_attempt, task.attemptCount)
                    } else {
                        ""
                    }
                    val formatPart = if (task.config.mode == MediaMode.AUDIO) {
                        stringResource(
                            R.string.hq_queue_meta_audio,
                            task.config.audioFormat.extension.uppercase(),
                            task.config.audioBitrate.kbps
                        )
                    } else {
                        stringResource(
                            R.string.hq_queue_meta_video,
                            task.config.videoQuality.maxHeight?.let { "${it}p" } ?: maxQualityLabel
                        )
                    }
                    val meta = buildString {
                        append(formatPart)
                        if (task.config.clipRange != null) {
                            append(clipSuffix)
                        } else {
                            task.config.customFolder?.let { append(" • $it") }
                        }
                        if (attemptSuffix.isNotEmpty()) append(attemptSuffix)
                    }
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                when (task.status) {
                    DownloadStatus.QUEUED, DownloadStatus.DOWNLOADING, DownloadStatus.POST_PROCESSING -> {
                        IconButton(onClick = onCancel) {
                            Icon(
                                Icons.Rounded.Cancel,
                                contentDescription = stringResource(R.string.common_action_cancel),
                                tint = StatusError
                            )
                        }
                    }
                    DownloadStatus.FAILED, DownloadStatus.CANCELLED -> {
                        IconButton(onClick = onRetry) {
                            Icon(
                                Icons.Rounded.Refresh,
                                contentDescription = stringResource(R.string.common_action_retry),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    DownloadStatus.COMPLETED -> {
                        IconButton(onClick = onOpenCompleted) {
                            Icon(
                                Icons.Rounded.PlayArrow,
                                contentDescription = stringResource(R.string.hq_queue_play_download_cd),
                                tint = StatusSuccess
                            )
                        }
                    }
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
                        fontWeight = FontWeight.Medium,
                        color = statusColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

                if (task.status == DownloadStatus.COMPLETED) {
                    Text(
                        text = if (sizeLabel.isNotBlank()) {
                            stringResource(R.string.hq_queue_tap_to_play_with_size, sizeLabel)
                        } else {
                            stringResource(R.string.hq_queue_tap_to_play)
                        },
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else if (task.status == DownloadStatus.DOWNLOADING || task.status == DownloadStatus.POST_PROCESSING) {
                    if (isIndeterminate) {
                        Text(
                            text = if (task.status == DownloadStatus.POST_PROCESSING) {
                                stringResource(R.string.hq_queue_status_processing)
                            } else {
                                stringResource(R.string.hq_queue_status_preparing)
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        val etaText = task.etaSeconds?.let {
                            stringResource(R.string.hq_queue_eta_remaining, formatEta(it))
                        }
                        val metrics = buildList {
                            add("${task.progressPercent.toInt()}%")
                            if (sizeLabel.isNotBlank()) add(sizeLabel)
                            task.speedLabel.takeIf { it.isNotBlank() && it != "--" }?.let { add(it) }
                            etaText?.let { add(it) }
                        }.joinToString(" • ")
                        Text(
                            text = metrics,
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else if (!task.fullErrorLog.isNullOrBlank() || task.errorHistory.isNotEmpty()) {
                    TextButton(onClick = { showErrorDetails = !showErrorDetails }) {
                        Text(
                            if (showErrorDetails) {
                                stringResource(R.string.hq_queue_hide_details)
                            } else {
                                stringResource(R.string.hq_queue_show_details)
                            }
                        )
                        Icon(
                            imageVector = if (showErrorDetails) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (task.status == DownloadStatus.QUEUED ||
                task.status == DownloadStatus.DOWNLOADING ||
                task.status == DownloadStatus.POST_PROCESSING
            ) {
                Spacer(Modifier.height(8.dp))
                if (isIndeterminate) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(CircleShape),
                        color = statusColor,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        strokeCap = StrokeCap.Round
                    )
                } else {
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
            }

            if (!task.errorMessage.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = StatusError.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, StatusError.copy(alpha = 0.28f))
                ) {
                    Text(
                        text = task.errorMessage!!,
                        style = MaterialTheme.typography.bodyMedium,
                        color = StatusError,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            AnimatedVisibility(visible = showErrorDetails) {
                val historyHeading = stringResource(R.string.hq_queue_attempt_history)
                val detailBody = buildString {
                    if (task.errorHistory.size > 1) {
                        appendLine(historyHeading)
                        task.errorHistory.forEach { appendLine("• $it") }
                        appendLine()
                    }
                    if (!task.fullErrorLog.isNullOrBlank()) {
                        append(task.fullErrorLog)
                    }
                }.trim()

                if (detailBody.isNotEmpty()) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 150.dp)
                                    .verticalScroll(rememberScrollState())
                            ) {
                                Text(
                                    text = detailBody,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(
                                    onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(
                                            ClipData.newPlainText(
                                                context.getString(R.string.hq_queue_copy_log_label),
                                                detailBody
                                            )
                                        )
                                        Toast.makeText(
                                            context,
                                            context.getString(R.string.hq_queue_copy_log_toast),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.hq_queue_copy_log_button))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
