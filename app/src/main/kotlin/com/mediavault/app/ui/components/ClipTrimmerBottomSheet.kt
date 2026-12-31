package com.mediavault.app.ui.components

import android.media.MediaMetadataRetriever
import android.net.Uri
import android.view.LayoutInflater
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.LastPage
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.FirstPage
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.mediavault.app.R
import com.mediavault.core.model.ClipRange
import com.mediavault.core.model.MediaMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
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
 * Editor de clips en pantalla completa (Clip Studio) sin ventanas flotantes encima del video:
 * - Zona superior 100 % despejada con el reproductor de video (horizontal o vertical) o carátula
 *   de audio reproduciendo en vivo el fragmento exacto.
 * - Zona inferior fija con línea de tiempo interactiva, aguja playhead en tiempo real,
 *   manijas arrastrables con scrub, botones "Inicio aquí" / "Fin aquí" y ajuste fino -1s/+1s.
 * - Funciona de forma idéntica tanto para streams online desde el reproductor como para archivos
 *   locales de la Bóveda (creando un ExoPlayer local dedicado si no viene uno activo).
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun ClipTrimmerBottomSheet(
    sourceTitle: String,
    initialDurationSeconds: Long,
    initialMode: MediaMode,
    allowModeSwitch: Boolean,
    showKeepOriginalToggle: Boolean = false,
    localFilePathForDurationProbe: String? = null,
    coverPath: String? = null,
    externalExoPlayer: ExoPlayer? = null,
    isSourceVideo: Boolean = initialMode == MediaMode.VIDEO,
    currentPositionMs: Long = 0L,
    isPlayingExternal: Boolean = false,
    isPreviewLooping: Boolean = false,
    onSeekPreviewTo: ((Long) -> Unit)? = null,
    onTogglePlayPauseExternal: (() -> Unit)? = null,
    onTogglePreviewLoop: ((startSeconds: Long, endSeconds: Long) -> Unit)? = null,
    onDismiss: () -> Unit,
    onConfirmClip: (mode: MediaMode, range: ClipRange, keepOriginal: Boolean) -> Unit
) {
    val context = LocalContext.current
    var totalSeconds by remember(sourceTitle, initialDurationSeconds) {
        mutableLongStateOf(if (initialDurationSeconds > 0L) initialDurationSeconds.coerceAtLeast(2L) else 30L)
    }

    // Reproductor local dedicado cuando el recortador se abre directamente desde Bóveda (sin ExoPlayer externo)
    var localPlayer by remember { mutableStateOf<ExoPlayer?>(null) }
    var localPositionMs by remember(sourceTitle) { mutableLongStateOf(0L) }
    var localIsPlaying by remember(sourceTitle) { mutableStateOf(false) }
    var localLoopRange by remember(sourceTitle) { mutableStateOf<Pair<Long, Long>?>(null) }

    DisposableEffect(localFilePathForDurationProbe, externalExoPlayer) {
        val path = localFilePathForDurationProbe?.takeIf { it.isNotBlank() && externalExoPlayer == null }
        val file = path?.let { File(it) }?.takeIf { it.isFile }
        val created = if (file != null) {
            runCatching {
                val renderersFactory = androidx.media3.exoplayer.DefaultRenderersFactory(context.applicationContext)
                    .setEnableDecoderFallback(true)
                val audioAttrs = androidx.media3.common.AudioAttributes.Builder()
                    .setUsage(androidx.media3.common.C.USAGE_MEDIA)
                    .setContentType(androidx.media3.common.C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build()
                ExoPlayer.Builder(context.applicationContext, renderersFactory)
                    .setAudioAttributes(audioAttrs, true)
                    .build()
                    .apply {
                        setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
                        prepare()
                        playWhenReady = false
                    }
            }.getOrNull()
        } else {
            null
        }
        localPlayer = created
        onDispose {
            runCatching {
                created?.stop()
                created?.release()
            }
            localPlayer = null
        }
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

    // Ticker ligero para el reproductor local dedicado del Clip Studio (solo activo mientras el estudio está abierto)
    LaunchedEffect(localPlayer, localLoopRange) {
        val p = localPlayer ?: return@LaunchedEffect
        while (isActive) {
            val pos = p.currentPosition.coerceAtLeast(0L)
            localPositionMs = pos
            localIsPlaying = p.isPlaying
            val durSec = p.duration.takeIf { it > 1_000L }?.div(1000L)
            if (durSec != null && durSec > 1L && durSec != totalSeconds) {
                totalSeconds = durSec
            }
            val loop = localLoopRange
            if (loop != null && p.isPlaying && pos >= loop.second) {
                p.seekTo(loop.first)
            }
            delay(160L)
        }
    }

    val activePlayer = externalExoPlayer ?: localPlayer
    val usingExternal = externalExoPlayer != null ||
        (localPlayer == null && (onSeekPreviewTo != null || onTogglePlayPauseExternal != null || onTogglePreviewLoop != null))
    val effectivePositionMs = if (usingExternal) {
        currentPositionMs
    } else {
        localPositionMs
    }
    val effectiveIsPlaying = if (usingExternal) {
        isPlayingExternal
    } else {
        localIsPlaying
    }
    val effectiveIsLooping = if (usingExternal && onTogglePreviewLoop != null) isPreviewLooping else (localLoopRange != null)

    val effectiveSeekTo: ((Long) -> Unit)? = when {
        usingExternal && onSeekPreviewTo != null -> onSeekPreviewTo
        localPlayer != null -> { ms ->
            localPlayer?.seekTo(ms.coerceAtLeast(0L))
            localPositionMs = ms.coerceAtLeast(0L)
        }
        else -> null
    }
    val effectiveTogglePlayPause: (() -> Unit)? = when {
        usingExternal && onTogglePlayPauseExternal != null -> onTogglePlayPauseExternal
        localPlayer != null -> {
            {
                val p = localPlayer
                if (p != null) {
                    if (p.isPlaying) {
                        p.pause()
                    } else {
                        if (p.playbackState == Player.STATE_ENDED) {
                            p.seekTo(0L)
                        }
                        p.play()
                    }
                    localIsPlaying = p.isPlaying
                }
            }
        }
        else -> null
    }
    val effectiveToggleLoop: ((Long, Long) -> Unit)? = when {
        usingExternal && onTogglePreviewLoop != null -> onTogglePreviewLoop
        localPlayer != null -> { startS, endS ->
            val p = localPlayer
            if (p != null) {
                if (localLoopRange != null) {
                    localLoopRange = null
                    p.pause()
                    localIsPlaying = false
                } else {
                    val startMs = startS * 1000L
                    val endMs = (endS * 1000L).coerceAtLeast(startMs + 1000L)
                    localLoopRange = startMs to endMs
                    p.seekTo(startMs)
                    p.play()
                    localIsPlaying = true
                }
            }
        }
        else -> null
    }

    var selectedMode by remember(sourceTitle) { mutableStateOf(initialMode) }
    val initialPlaySec = (effectivePositionMs / 1000L).coerceIn(0L, (totalSeconds - 2L).coerceAtLeast(0L))
    var startSec by remember(sourceTitle) {
        mutableLongStateOf(if (effectiveSeekTo != null && initialPlaySec > 0L) initialPlaySec else 0L)
    }
    var endSec by remember(sourceTitle) {
        val defaultEnd = if (effectiveSeekTo != null && initialPlaySec > 0L) {
            (initialPlaySec + 20L).coerceAtMost(totalSeconds)
        } else {
            minOf(totalSeconds, maxOf(20L, totalSeconds / 3L))
        }
        mutableLongStateOf(defaultEnd.coerceAtLeast(startSec + 1L))
    }
    var startInput by remember(sourceTitle) { mutableStateOf(ClipRange.formatShortTimestamp(startSec)) }
    var endInput by remember(sourceTitle) { mutableStateOf(ClipRange.formatShortTimestamp(endSec)) }

    LaunchedEffect(totalSeconds) {
        val clampedStart = startSec.coerceIn(0L, (totalSeconds - 1L).coerceAtLeast(0L))
        val clampedEnd = endSec.coerceIn(clampedStart + 1L, totalSeconds.coerceAtLeast(clampedStart + 1L))
        if (clampedStart != startSec) {
            startSec = clampedStart
            startInput = ClipRange.formatShortTimestamp(clampedStart)
        }
        if (clampedEnd != endSec) {
            endSec = clampedEnd
            endInput = ClipRange.formatShortTimestamp(clampedEnd)
        }
    }
    var customTitle by remember(sourceTitle) { mutableStateOf("") }
    var exactCut by remember(sourceTitle) { mutableStateOf(false) }
    var keepOriginal by remember(sourceTitle) { mutableStateOf(true) }

    val safeEnd = endSec.coerceIn(startSec + 1L, totalSeconds.coerceAtLeast(startSec + 1L))
    val clipDuration = (safeEnd - startSec).coerceAtLeast(1L)
    val playheadSec = (effectivePositionMs / 1000L).coerceIn(0L, totalSeconds)

    Dialog(
        onDismissRequest = onDismiss,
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
                .imePadding()
        ) {
            // Cabecera compacta sin invadir el lienzo de video
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.player_clip_cd_close),
                        tint = Color.White
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.player_clip_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = sourceTitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (effectiveTogglePlayPause != null) {
                    Surface(
                        modifier = Modifier.clickable(onClick = effectiveTogglePlayPause),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (effectiveIsPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (effectiveIsPlaying) {
                                    stringResource(R.string.player_clip_cd_pause_preview)
                                } else {
                                    stringResource(R.string.player_clip_cd_play_preview)
                                },
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = ClipRange.formatShortTimestamp(playheadSec),
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                        }
                    }
                }
            }

            // ZONA SUPERIOR 100 % DESPEJADA: vista completa del video (vertical u horizontal) o carátula de audio
            if (isSourceVideo) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(0.42f)
                        .background(Color.Black)
                        .clickable(enabled = effectiveTogglePlayPause != null) {
                            effectiveTogglePlayPause?.invoke()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (activePlayer != null) {
                        AndroidView(
                            factory = { ctx ->
                                val inflated = runCatching {
                                    LayoutInflater.from(ctx)
                                        .inflate(R.layout.ytdw_texture_player_view, null, false) as? PlayerView
                                }.getOrNull()
                                (inflated ?: PlayerView(ctx)).apply {
                                    useController = false
                                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                    player = activePlayer
                                }
                            },
                            update = { view ->
                                if (view.player !== activePlayer) view.player = activePlayer
                            },
                            onRelease = { view ->
                                view.player = null
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    } else if (!localFilePathForDurationProbe.isNullOrBlank()) {
                        LocalMediaThumbnail(
                            filePath = localFilePathForDurationProbe,
                            mode = MediaMode.VIDEO,
                            coverPath = coverPath,
                            modifier = Modifier.fillMaxSize(),
                            iconSizeDp = 42
                        )
                    } else if (!coverPath.isNullOrBlank()) {
                        RemoteThumbnail(
                            thumbnailUrl = coverPath,
                            mode = MediaMode.VIDEO,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.VideoFile,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.35f),
                            modifier = Modifier.size(56.dp)
                        )
                    }

                    if (!effectiveIsPlaying && effectiveTogglePlayPause != null) {
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.58f),
                            modifier = Modifier.size(52.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = stringResource(R.string.player_cd_play),
                                    tint = Color.White,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                    }

                    if (effectiveIsLooping) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(10.dp)
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.player_clip_loop_badge,
                                    ClipRange.formatShortTimestamp(startSec),
                                    ClipRange.formatShortTimestamp(safeEnd)
                                ),
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            } else {
                // Vista compacta de audio con portada nítida y estado en vivo
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!localFilePathForDurationProbe.isNullOrBlank()) {
                            LocalMediaThumbnail(
                                filePath = localFilePathForDurationProbe,
                                mode = MediaMode.AUDIO,
                                coverPath = coverPath,
                                modifier = Modifier.fillMaxSize(),
                                iconSizeDp = 26
                            )
                        } else if (!coverPath.isNullOrBlank()) {
                            RemoteThumbnail(
                                thumbnailUrl = coverPath,
                                mode = MediaMode.AUDIO,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = sourceTitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (effectiveIsLooping) {
                                stringResource(
                                    R.string.player_clip_looping_hint,
                                    ClipRange.formatShortTimestamp(startSec),
                                    ClipRange.formatShortTimestamp(safeEnd)
                                )
                            } else {
                                stringResource(R.string.player_clip_scrub_hint)
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // ZONA INFERIOR FIJA: Panel de edición con timeline, controles de precisión y botón de guardado
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(if (isSourceVideo) 0.58f else 1f),
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (allowModeSwitch) {
                            MediaModeSegmentedSwitch(
                                selectedMode = selectedMode,
                                onSelectMode = { selectedMode = it },
                                audioLabel = stringResource(R.string.common_mode_audio),
                                videoLabel = stringResource(R.string.common_mode_video_mp4)
                            )
                        }

                        // Bloque de línea de tiempo interactiva con aguja playhead en tiempo real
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
                                    if (effectiveSeekTo != null) {
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                        ) {
                                            Text(
                                                text = stringResource(
                                                    R.string.player_clip_at_time,
                                                    ClipRange.formatShortTimestamp(playheadSec)
                                                ),
                                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = stringResource(
                                            R.string.player_clip_duration,
                                            ClipRange.formatShortTimestamp(clipDuration)
                                        ),
                                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                ClipTimelineScrubber(
                                    totalSeconds = totalSeconds,
                                    startSeconds = startSec,
                                    endSeconds = safeEnd,
                                    playheadSeconds = if (effectiveSeekTo != null) playheadSec.toFloat() else null,
                                    onStartChange = { newStart ->
                                        startSec = newStart
                                        startInput = ClipRange.formatShortTimestamp(newStart)
                                        effectiveSeekTo?.invoke(newStart * 1000L)
                                    },
                                    onEndChange = { newEnd ->
                                        endSec = newEnd
                                        endInput = ClipRange.formatShortTimestamp(newEnd)
                                        effectiveSeekTo?.invoke((newEnd - 1L).coerceAtLeast(startSec) * 1000L)
                                    },
                                    onScrubPlayhead = { sec ->
                                        effectiveSeekTo?.invoke(sec * 1000L)
                                    }
                                )

                                if (effectiveSeekTo != null) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        CompactClipPill(
                                            label = stringResource(R.string.player_clip_start_here),
                                            icon = Icons.Rounded.FirstPage,
                                            onClick = {
                                                val clamped = playheadSec.coerceIn(0L, (safeEnd - 1L).coerceAtLeast(0L))
                                                startSec = clamped
                                                startInput = ClipRange.formatShortTimestamp(clamped)
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                        CompactClipPill(
                                            label = stringResource(R.string.player_clip_end_here),
                                            icon = Icons.AutoMirrored.Rounded.LastPage,
                                            onClick = {
                                                val safeMaxEnd = totalSeconds.coerceAtLeast(startSec + 1L)
                                                val clamped = playheadSec.coerceIn(startSec + 1L, safeMaxEnd)
                                                endSec = clamped
                                                endInput = ClipRange.formatShortTimestamp(clamped)
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }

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
                                                    effectiveSeekTo?.invoke(clamped * 1000L)
                                                }
                                            },
                                            label = { Text(stringResource(R.string.player_clip_start)) },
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
                                                effectiveSeekTo?.invoke(startSec * 1000L)
                                            }
                                            CompactStepPill("+1s", Modifier.weight(1f)) {
                                                startSec = (startSec + 1L).coerceAtMost((safeEnd - 1L).coerceAtLeast(0L))
                                                startInput = ClipRange.formatShortTimestamp(startSec)
                                                effectiveSeekTo?.invoke(startSec * 1000L)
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
                                                    effectiveSeekTo?.invoke((clamped - 1L).coerceAtLeast(startSec) * 1000L)
                                                }
                                            },
                                            label = { Text(stringResource(R.string.player_clip_end)) },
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
                                                effectiveSeekTo?.invoke((endSec - 1L).coerceAtLeast(startSec) * 1000L)
                                            }
                                            CompactStepPill("+1s", Modifier.weight(1f)) {
                                                endSec = (safeEnd + 1L).coerceAtMost(totalSeconds.coerceAtLeast(startSec + 1L))
                                                endInput = ClipRange.formatShortTimestamp(endSec)
                                                effectiveSeekTo?.invoke((endSec - 1L).coerceAtLeast(startSec) * 1000L)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (effectiveToggleLoop != null) {
                            OutlinedButton(
                                onClick = { effectiveToggleLoop(startSec, safeEnd) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = if (effectiveIsLooping) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    if (effectiveIsLooping) {
                                        stringResource(R.string.player_clip_loop_stop)
                                    } else {
                                        stringResource(R.string.player_clip_loop_start)
                                    }
                                )
                            }
                        }

                        OutlinedTextField(
                            value = customTitle,
                            onValueChange = { customTitle = it },
                            label = { Text(stringResource(R.string.player_clip_name_label)) },
                            placeholder = { Text(stringResource(R.string.player_clip_name_placeholder)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        ToggleRow(
                            title = stringResource(R.string.player_clip_exact_title),
                            subtitle = if (clipDuration > 300L) {
                                stringResource(R.string.player_clip_exact_subtitle_long)
                            } else {
                                stringResource(R.string.player_clip_exact_subtitle_short)
                            },
                            checked = exactCut,
                            onCheckedChange = { exactCut = it }
                        )

                        if (showKeepOriginalToggle) {
                            ToggleRow(
                                title = stringResource(R.string.player_clip_keep_original_title),
                                subtitle = stringResource(R.string.player_clip_keep_original_subtitle),
                                checked = keepOriginal,
                                onCheckedChange = { keepOriginal = it }
                            )
                        }
                    }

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
                        Text(
                            if (showKeepOriginalToggle) {
                                stringResource(R.string.player_clip_cta_vault)
                            } else {
                                stringResource(R.string.player_clip_cta_download)
                            }
                        )
                    }
                }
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

    val scrubberDensity = androidx.compose.ui.platform.LocalDensity.current
    val scrubberPadPx = with(scrubberDensity) { 12.dp.toPx() }
    val scrubberHitRadiusPx = with(scrubberDensity) { 28.dp.toPx() }

    fun xToSeconds(x: Float): Long {
        val w = sizePx.width.toFloat().coerceAtLeast(1f)
        val usable = (w - scrubberPadPx * 2f).coerceAtLeast(1f)
        val frac = ((x - scrubberPadPx) / usable).coerceIn(0f, 1f)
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
                        val usable = (w - scrubberPadPx * 2f).coerceAtLeast(1f)
                        val startX = scrubberPadPx + (latestStart.toFloat() / latestTotal) * usable
                        val endX = scrubberPadPx + (latestEnd.toFloat() / latestTotal) * usable
                        val dStart = abs(offset.x - startX)
                        val dEnd = abs(offset.x - endX)
                        dragTarget = when {
                            dStart <= scrubberHitRadiusPx && dStart <= dEnd -> TimelineDragTarget.START_HANDLE
                            dEnd <= scrubberHitRadiusPx -> TimelineDragTarget.END_HANDLE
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
                                val safeMaxEnd = latestTotal.coerceAtLeast(latestStart + 1L)
                                val clamped = sec.coerceIn(latestStart + 1L, safeMaxEnd)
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

            drawRoundRect(
                color = trackBg,
                topLeft = Offset(pad, barTop),
                size = Size(usableW, barHeight),
                cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
            )

            drawRoundRect(
                color = primary.copy(alpha = 0.20f),
                topLeft = Offset(startX, barTop),
                size = Size((endX - startX).coerceAtLeast(4f), barHeight),
                cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
            )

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
