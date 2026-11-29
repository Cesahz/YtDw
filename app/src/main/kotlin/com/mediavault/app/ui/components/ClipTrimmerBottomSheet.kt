package com.mediavault.app.ui.components

import android.media.MediaMetadataRetriever
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.ContentCut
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
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mediavault.core.model.ClipRange
import com.mediavault.core.model.MediaMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Hoja modal universal de recorte visual de clips (tanto para streaming en línea como para
 * archivos locales de Bóveda):
 * - RangeSlider táctil + ajuste fino -1s/+1s + entrada manual mm:ss / hh:mm:ss.
 * - Botón "Probar corte" en bucle cuando hay un reproductor activo.
 * - Modo Corte rápido (sin recodificar) o Corte exacto + nombre personalizado del clip.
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
    isPreviewLooping: Boolean = false,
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
    var startSec by remember(sourceTitle) { mutableLongStateOf(0L) }
    var endSec by remember(sourceTitle, totalSeconds) {
        mutableLongStateOf(minOf(totalSeconds, maxOf(15L, totalSeconds / 2L)).coerceAtLeast(1L))
    }
    var startInput by remember(startSec) { mutableStateOf(ClipRange.formatShortTimestamp(startSec)) }
    var endInput by remember(endSec) { mutableStateOf(ClipRange.formatShortTimestamp(endSec)) }
    var customTitle by remember(sourceTitle) { mutableStateOf("") }
    var exactCut by remember(sourceTitle) { mutableStateOf(false) }
    var keepOriginal by remember(sourceTitle) { mutableStateOf(true) }

    val safeEnd = endSec.coerceIn(startSec + 1L, totalSeconds.coerceAtLeast(startSec + 1L))
    val clipDuration = (safeEnd - startSec).coerceAtLeast(1L)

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
                .padding(bottom = 28.dp),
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
                        } else ButtonDefaults.filledTonalButtonColors()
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
                        } else ButtonDefaults.filledTonalButtonColors()
                    ) {
                        Icon(Icons.Rounded.VideoFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Video MP4")
                    }
                }
            }

            // Resumen visual del rango seleccionado
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${ClipRange.formatShortTimestamp(startSec)} → ${ClipRange.formatShortTimestamp(safeEnd)}",
                            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Duración: ${ClipRange.formatShortTimestamp(clipDuration)}",
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    RangeSlider(
                        value = startSec.toFloat()..safeEnd.toFloat(),
                        onValueChange = { range ->
                            val s = range.start.toLong().coerceIn(0L, (totalSeconds - 1L).coerceAtLeast(0L))
                            val e = range.endInclusive.toLong().coerceIn(s + 1L, totalSeconds.coerceAtLeast(s + 1L))
                            startSec = s
                            endSec = e
                            startInput = ClipRange.formatShortTimestamp(s)
                            endInput = ClipRange.formatShortTimestamp(e)
                        },
                        valueRange = 0f..totalSeconds.coerceAtLeast(2L).toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary
                        )
                    )

                    // Entradas manuales y ajuste fino -1s / +1s
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            OutlinedTextField(
                                value = startInput,
                                onValueChange = { raw ->
                                    startInput = raw
                                    ClipRange.parseTimestamp(raw)?.let { parsed ->
                                        val clamped = parsed.coerceIn(0L, (safeEnd - 1L).coerceAtLeast(0L))
                                        startSec = clamped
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
                                OutlinedButton(
                                    onClick = {
                                        startSec = (startSec - 1L).coerceAtLeast(0L)
                                        startInput = ClipRange.formatShortTimestamp(startSec)
                                    },
                                    modifier = Modifier.weight(1f)
                                ) { Text("-1s") }
                                OutlinedButton(
                                    onClick = {
                                        startSec = (startSec + 1L).coerceAtMost((safeEnd - 1L).coerceAtLeast(0L))
                                        startInput = ClipRange.formatShortTimestamp(startSec)
                                    },
                                    modifier = Modifier.weight(1f)
                                ) { Text("+1s") }
                            }
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            OutlinedTextField(
                                value = endInput,
                                onValueChange = { raw ->
                                    endInput = raw
                                    ClipRange.parseTimestamp(raw)?.let { parsed ->
                                        val clamped = parsed.coerceIn(startSec + 1L, maxOf(totalSeconds, parsed))
                                        if (clamped > totalSeconds) totalSeconds = clamped
                                        endSec = clamped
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
                                OutlinedButton(
                                    onClick = {
                                        endSec = (safeEnd - 1L).coerceAtLeast(startSec + 1L)
                                        endInput = ClipRange.formatShortTimestamp(endSec)
                                    },
                                    modifier = Modifier.weight(1f)
                                ) { Text("-1s") }
                                OutlinedButton(
                                    onClick = {
                                        endSec = (safeEnd + 1L).coerceAtMost(totalSeconds.coerceAtLeast(startSec + 1L))
                                        endInput = ClipRange.formatShortTimestamp(endSec)
                                    },
                                    modifier = Modifier.weight(1f)
                                ) { Text("+1s") }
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

            Spacer(Modifier.height(4.dp))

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
