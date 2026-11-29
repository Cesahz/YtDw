package com.mediavault.app.ui.components

import android.media.MediaMetadataRetriever
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.LastPage
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.FirstPage
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.mediavault.core.model.ClipRange
import com.mediavault.core.model.MediaMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlin.math.sin

private enum class TimelineDragTarget {
    NONE,
    START_HANDLE,
    END_HANDLE,
    PLAYHEAD
}

/**
 * Editor visual nativo de recorte de clips (online desde reproductor o local en Bóveda):
 * - Línea de tiempo interactiva con barras de onda, manijas arrastrables de inicio/fin
 *   y aguja de reproducción (playhead) en tiempo real vinculada a ExoPlayer.
 * - Botones rápidos "Inicio aquí" / "Fin aquí" para marcar el instante exacto sin escribir.
 * - Vista previa en bucle dentro del rango, ajuste fino -1s/+1s y entrada manual mm:ss.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClipTrimmerBottomSheet(
    sourceTitle: String,
    initialDurationSeconds: Long,
    initialMode: MediaMode,
    allowModeSwitch: Boolean,
    showKeepOriginalToggle: Boolean = false,
    localFilePathForDurationProbe: String? = null,
    currentPositionMs: Long = 0L,
    isPreviewLooping: Boolean = false,
    onSeekPreviewTo: ((Long) -> Unit)? = null,
    onTogglePreviewLoop: ((startSeconds: Long, endSeconds: Long) -> Unit)? = null,
    onDismiss: () -> Unit,
    onConfirmClip: (mode: MediaMode, range: ClipRange, keepOriginal: Boolean) -> Unit
) {
    var totalSeconds by remember(sourceTitle, initialDurationSeconds) {
        mutableLongStateOf(initialDurationSeconds.coerceAtLeast(30L))
    }

    LaunchedEffect(localFilePathForDurationProbe) {
        val path = localFilePathForDurationProbe?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        val probedSec = withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(path)
                val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                durMs?.let { (it / 1000L).coerceAtLeast(2L) }
            } catch (_: Throwable) {
                null
            } finally {
                runCatching { retriever.release() }
            }
        }
        if (probedSec != null && probedSec > 1L) {
            totalSeconds = probedSec
        }
    }

    var selectedMode by remember(sourceTitle) { mutableStateOf(initialMode) }
    val initialPlaySec = (currentPositionMs / 1000L).coerceIn(0L, (totalSeconds - 2L).coerceAtLeast(0L))
    var startSec by remember(sourceTitle) {
        mutableLongStateOf(if (onSeekPreviewTo != null && initialPlaySec > 0L) initialPlaySec else 0L)
    }
    var endSec by remember(sourceTitle, totalSeconds) {
        val defaultEnd = if (onSeekPreviewTo != null && initialPlaySec > 0L) {
            (initialPlaySec + 20L).coerceAtMost(totalSeconds)
        } else {
            minOf(totalSeconds, maxOf(20L, totalSeconds / 3L))
        }
        mutableLongStateOf(defaultEnd.coerceAtLeast(startSec + 1L))
    }
    var startInput by remember(startSec) { mutableStateOf(ClipRange.formatShortTimestamp(startSec)) }
    var endInput by remember(endSec) { mutableStateOf(ClipRange.formatShortTimestamp(endSec)) }
    var customTitle by remember(sourceTitle) { mutableStateOf("") }
    var exactCut by remember(sourceTitle) { mutableStateOf(false) }
    var keepOriginal by remember(sourceTitle) { mutableStateOf(true) }

    val safeEnd = endSec.coerceIn(startSec + 1L, totalSeconds.coerceAtLeast(startSec + 1L))
    val clipDuration = (safeEnd - startSec).coerceAtLeast(1L)
    val playheadSec = (currentPositionMs / 1000L).coerceIn(0L, totalSeconds)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ContentCut,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Recortar clip",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = sourceTitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (allowModeSwitch) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilledTonalButton(
                        onClick = { selectedMode = MediaMode.AUDIO },
                        modifier = Modifier.weight(1f),
                        colors = if (selectedMode == MediaMode.AUDIO) {
                            ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        } else {
                            ButtonDefaults.filledTonalButtonColors()
                        }
                    ) {
                        Icon(Icons.Rounded.AudioFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Audio")
                    }
                    FilledTonalButton(
                        onClick = { selectedMode = MediaMode.VIDEO },
                        modifier = Modifier.weight(1f),
                        colors = if (selectedMode == MediaMode.VIDEO) {
                            ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        } else {
                            ButtonDefaults.filledTonalButtonColors()
                        }
                    ) {
                        Icon(Icons.Rounded.VideoFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Video MP4")
                    }
                }
            }

            // Bloque nativo de línea de tiempo visual con playhead en vivo y manijas arrastrables
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${ClipRange.formatShortTimestamp(startSec)} → ${ClipRange.formatShortTimestamp(safeEnd)}",
                            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (onSeekPreviewTo != null) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = "En ${ClipRange.formatShortTimestamp(playheadSec)}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                )
                            }
                        }
                        Text(
                            text = "Duración ${ClipRange.formatShortTimestamp(clipDuration)}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    ClipTimelineScrubber(
                        totalSeconds = totalSeconds,
                        startSeconds = startSec,
                        endSeconds = safeEnd,
                        playheadSeconds = if (onSeekPreviewTo != null) playheadSec.toFloat() else null,
                        onStartChange = { newStart ->
                            startSec = newStart
                            startInput = ClipRange.formatShortTimestamp(newStart)
                            onSeekPreviewTo?.invoke(newStart * 1000L)
                        },
                        onEndChange = { newEnd ->
                            endSec = newEnd
                            endInput = ClipRange.formatShortTimestamp(newEnd)
                            onSeekPreviewTo?.invoke((newEnd - 1L).coerceAtLeast(startSec) * 1000L)
                        },
                        onScrubPlayhead = { sec ->
                            onSeekPreviewTo?.invoke(sec * 1000L)
                        }
                    )

                    // Botones rápidos "Inicio aquí" / "Fin aquí" sincronizados con la reproducción actual
                    if (onSeekPreviewTo != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CompactClipPill(
                                label = "Inicio aquí",
                                icon = Icons.Rounded.FirstPage,
                                onClick = {
                                    val clamped = playheadSec.coerceIn(0L, (safeEnd - 1L).coerceAtLeast(0L))
                                    startSec = clamped
                                    startInput = ClipRange.formatShortTimestamp(clamped)
                                },
                                modifier = Modifier.weight(1f)
                            )
                            CompactClipPill(
                                label = "Fin aquí",
                                icon = Icons.AutoMirrored.Rounded.LastPage,
                                onClick = {
                                    val clamped = playheadSec.coerceIn(startSec + 1L, totalSeconds)
                                    endSec = clamped
                                    endInput = ClipRange.formatShortTimestamp(clamped)
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Ajuste fino compacto -1s / +1s + campos manuales mm:ss
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(
                                value = startInput,
                                onValueChange = { raw ->
                                    startInput = raw
                                    ClipRange.parseTimestamp(raw)?.let { parsed ->
                                        val clamped = parsed.coerceIn(0L, (safeEnd - 1L).coerceAtLeast(0L))
                                        startSec = clamped
                                        onSeekPreviewTo?.invoke(clamped * 1000L)
                                    }
                                },
                                label = { Text("Inicio") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                CompactStepPill("-1s", Modifier.weight(1f)) {
                                    startSec = (startSec - 1L).coerceAtLeast(0L)
                                    startInput = ClipRange.formatShortTimestamp(startSec)
                                    onSeekPreviewTo?.invoke(startSec * 1000L)
                                }
                                CompactStepPill("+1s", Modifier.weight(1f)) {
                                    startSec = (startSec + 1L).coerceAtMost((safeEnd - 1L).coerceAtLeast(0L))
                                    startInput = ClipRange.formatShortTimestamp(startSec)
                                    onSeekPreviewTo?.invoke(startSec * 1000L)
                                }
                            }
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(
                                value = endInput,
                                onValueChange = { raw ->
                                    endInput = raw
                                    ClipRange.parseTimestamp(raw)?.let { parsed ->
                                        val clamped = parsed.coerceIn(startSec + 1L, maxOf(totalSeconds, parsed))
                                        if (clamped > totalSeconds) totalSeconds = clamped
                                        endSec = clamped
                                        onSeekPreviewTo?.invoke((clamped - 1L).coerceAtLeast(startSec) * 1000L)
                                    }
                                },
                                label = { Text("Fin") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                CompactStepPill("-1s", Modifier.weight(1f)) {
                                    endSec = (safeEnd - 1L).coerceAtLeast(startSec + 1L)
                                    endInput = ClipRange.formatShortTimestamp(endSec)
                                    onSeekPreviewTo?.invoke((endSec - 1L).coerceAtLeast(startSec) * 1000L)
                                }
                                CompactStepPill("+1s", Modifier.weight(1f)) {
                                    endSec = (safeEnd + 1L).coerceAtMost(totalSeconds.coerceAtLeast(startSec + 1L))
                                    endInput = ClipRange.formatShortTimestamp(endSec)
                                    onSeekPreviewTo?.invoke((endSec - 1L).coerceAtLeast(startSec) * 1000L)
                                }
                            }
                        }
                    }
                }
            }

            if (onTogglePreviewLoop != null) {
                OutlinedButton(
                    onClick = { onTogglePreviewLoop(startSec, safeEnd) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = if (isPreviewLooping) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (isPreviewLooping) "Detener prueba de corte" else "Probar corte en bucle")
                }
            }

            OutlinedTextField(
                value = customTitle,
                onValueChange = { customTitle = it },
                label = { Text("Nombre del clip (opcional)") },
                placeholder = { Text("Se guardará en Clips") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            ToggleRow(
                title = "Corte exacto",
                subtitle = if (clipDuration > 300L) {
                    "Recodifica al segundo exacto (puede tardar más en clips > 5 min)"
                } else {
                    "Mayor precisión al segundo (por defecto usa corte rápido sin recodificar)"
                },
                checked = exactCut,
                onCheckedChange = { exactCut = it }
            )

            if (showKeepOriginalToggle) {
                ToggleRow(
                    title = "Conservar archivo original",
                    subtitle = "Si lo desactivas, el original se elimina solo tras verificar el clip",
                    checked = keepOriginal,
                    onCheckedChange = { keepOriginal = it }
                )
            }

            Spacer(Modifier.height(2.dp))

            Button(
                onClick = {
                    val clip = ClipRange(
                        startSeconds = startSec,
                        endSeconds = safeEnd,
                        exactCut = exactCut,
                        customTitle = customTitle.trim().takeIf { it.isNotEmpty() }
                    )
                    onConfirmClip(selectedMode, clip, keepOriginal)
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Icon(Icons.Rounded.ContentCut, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (showKeepOriginalToggle) "Crear clip en Bóveda" else "Descargar clip")
            }
        }
    }
}

@Composable
private fun ClipTimelineScrubber(
    totalSeconds: Long,
    startSeconds: Long,
    endSeconds: Long,
    playheadSeconds: Float?,
    onStartChange: (Long) -> Unit,
    onEndChange: (Long) -> Unit,
    onScrubPlayhead: (Long) -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val inactiveBar = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f)
    val trackBg = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f)

    val latestTotal by rememberUpdatedState(totalSeconds.coerceAtLeast(2L))
    val latestStart by rememberUpdatedState(startSeconds)
    val latestEnd by rememberUpdatedState(endSeconds)
    val latestOnStart by rememberUpdatedState(onStartChange)
    val latestOnEnd by rememberUpdatedState(onEndChange)
    val latestOnScrub by rememberUpdatedState(onScrubPlayhead)

    var sizePx by remember { mutableStateOf(IntSize.Zero) }
    var dragTarget by remember { mutableStateOf(TimelineDragTarget.NONE) }

    val bars = remember {
        List(44) { idx ->
            (0.28f + 0.56f * abs(sin(idx * 0.72f + 0.4f))).coerceIn(0.22f, 0.92f)
        }
    }

    fun xToSeconds(x: Float): Long {
        val w = sizePx.width.toFloat().coerceAtLeast(1f)
        val pad = 14f
        val usable = (w - pad * 2f).coerceAtLeast(1f)
        val frac = ((x - pad) / usable).coerceIn(0f, 1f)
        return (frac * latestTotal).roundToLong().coerceIn(0L, latestTotal)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(62.dp)
            .onSizeChanged { sizePx = it }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val sec = xToSeconds(offset.x)
                    latestOnScrub(sec)
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        val w = sizePx.width.toFloat().coerceAtLeast(1f)
                        val pad = 14f
                        val usable = (w - pad * 2f).coerceAtLeast(1f)
                        val startX = pad + (latestStart.toFloat() / latestTotal) * usable
                        val endX = pad + (latestEnd.toFloat() / latestTotal) * usable
                        val dStart = abs(offset.x - startX)
                        val dEnd = abs(offset.x - endX)
                        val hitRadius = 46f
                        dragTarget = when {
                            dStart <= hitRadius && dStart <= dEnd -> TimelineDragTarget.START_HANDLE
                            dEnd <= hitRadius -> TimelineDragTarget.END_HANDLE
                            else -> TimelineDragTarget.PLAYHEAD
                        }
                    },
                    onDragEnd = { dragTarget = TimelineDragTarget.NONE },
                    onDragCancel = { dragTarget = TimelineDragTarget.NONE },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val sec = xToSeconds(change.position.x)
                        when (dragTarget) {
                            TimelineDragTarget.START_HANDLE -> {
                                val clamped = sec.coerceIn(0L, (latestEnd - 1L).coerceAtLeast(0L))
                                latestOnStart(clamped)
                            }
                            TimelineDragTarget.END_HANDLE -> {
                                val clamped = sec.coerceIn(latestStart + 1L, latestTotal)
                                latestOnEnd(clamped)
                            }
                            TimelineDragTarget.PLAYHEAD -> latestOnScrub(sec)
                            TimelineDragTarget.NONE -> Unit
                        }
                    }
                )
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas

            val pad = 12.dp.toPx()
            val usableW = (w - pad * 2f).coerceAtLeast(1f)
            val totalF = totalSeconds.coerceAtLeast(2L).toFloat()
            val startX = pad + (startSeconds / totalF).coerceIn(0f, 1f) * usableW
            val endX = pad + (endSeconds / totalF).coerceIn(0f, 1f) * usableW
            val barTop = 8.dp.toPx()
            val barHeight = h - 16.dp.toPx()

            // Fondo redondeado de la línea de tiempo
            drawRoundRect(
                color = trackBg,
                topLeft = Offset(pad, barTop),
                size = Size(usableW, barHeight),
                cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
            )

            // Relleno iluminado dentro de la ventana seleccionada
            drawRoundRect(
                color = primary.copy(alpha = 0.20f),
                topLeft = Offset(startX, barTop),
                size = Size((endX - startX).coerceAtLeast(4f), barHeight),
                cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
            )

            // Barras de onda estilizadas (brillantes dentro del recorte, tenues fuera)
            val step = usableW / bars.size
            val barW = (step * 0.48f).coerceAtLeast(2.dp.toPx())
            bars.forEachIndexed { idx, amp ->
                val bx = pad + idx * step + (step - barW) / 2f
                val bh = barHeight * 0.72f * amp
                val by = barTop + (barHeight - bh) / 2f
                val inside = (bx + barW / 2f) in startX..endX
                drawRoundRect(
                    color = if (inside) primary.copy(alpha = 0.88f) else inactiveBar,
                    topLeft = Offset(bx, by),
                    size = Size(barW, bh),
                    cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                )
            }

            // Marco superior e inferior del rango seleccionado
            val borderThickness = 2.4.dp.toPx()
            drawRect(
                color = primary,
                topLeft = Offset(startX, barTop),
                size = Size((endX - startX).coerceAtLeast(4f), borderThickness)
            )
            drawRect(
                color = primary,
                topLeft = Offset(startX, barTop + barHeight - borderThickness),
                size = Size((endX - startX).coerceAtLeast(4f), borderThickness)
            )

            // Manijas arrastrables izquierda (Inicio) y derecha (Fin)
            val handleW = 12.dp.toPx()
            val handleH = barHeight + 6.dp.toPx()
            val handleTop = barTop - 3.dp.toPx()
            for (hx in listOf(startX - handleW / 2f, endX - handleW / 2f)) {
                drawRoundRect(
                    color = primary,
                    topLeft = Offset(hx, handleTop),
                    size = Size(handleW, handleH),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                )
                drawLine(
                    color = Color.White,
                    start = Offset(hx + handleW / 2f, handleTop + handleH * 0.30f),
                    end = Offset(hx + handleW / 2f, handleTop + handleH * 0.70f),
                    strokeWidth = 2.dp.toPx()
                )
            }

            // Aguja blanca (Playhead) de posición en tiempo real
            if (playheadSeconds != null) {
                val px = pad + (playheadSeconds / totalF).coerceIn(0f, 1f) * usableW
                drawLine(
                    color = Color.White,
                    start = Offset(px, 2.dp.toPx()),
                    end = Offset(px, h - 2.dp.toPx()),
                    strokeWidth = 2.4.dp.toPx()
                )
                drawCircle(
                    color = Color.White,
                    radius = 4.5.dp.toPx(),
                    center = Offset(px, 4.5.dp.toPx())
                )
            }
        }
    }
}

@Composable
private fun CompactClipPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun CompactStepPill(
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
