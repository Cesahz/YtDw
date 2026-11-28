package com.mediavault.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode as AnimRepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.VideoFile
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.mediavault.app.data.VaultFolderInfo
import com.mediavault.app.player.PlayerUiState
import com.mediavault.app.ui.components.ChipRow
import com.mediavault.app.ui.components.LocalMediaThumbnail
import com.mediavault.app.ui.components.ReactiveOledBackground
import com.mediavault.app.ui.components.RemoteThumbnail
import com.mediavault.app.ui.components.formatEta
import com.mediavault.app.ui.theme.CrimsonPrimary
import com.mediavault.app.ui.theme.StatusError
import com.mediavault.core.model.AudioBitrate
import com.mediavault.core.model.AudioFormat
import com.mediavault.core.model.DownloadConfig
import com.mediavault.core.model.MediaMode
import com.mediavault.core.model.VideoQuality
import com.mediavault.core.player.PlayableTrack
import com.mediavault.core.player.RepeatMode
import com.mediavault.core.search.SearchResult
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Mini reproductor OLED flotante con bordes redondeados y barra de progreso integrada.
 */
@Composable
fun MiniPlayerBar(
    playerState: PlayerUiState,
    onExpand: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val track = playerState.currentTrack
    AnimatedVisibility(
        visible = track != null && !playerState.isExpanded,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
        modifier = modifier
    ) {
        if (track != null) {
            val progress = if (playerState.durationMs > 0L) {
                (playerState.positionMs.toFloat() / playerState.durationMs.toFloat()).coerceIn(0f, 1f)
            } else 0f
            val canSkipNext = playerState.queueState.hasNext || (!track.isLocal && playerState.relatedVideos.isNotEmpty())

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 5.dp)
                    .clickable(onClick = onExpand),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
                tonalElevation = 4.dp,
                shadowElevation = 6.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.36f))
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val thumbModifier = Modifier
                            .size(width = if (track.isVideo) 56.dp else 44.dp, height = 44.dp)
                            .clip(RoundedCornerShape(10.dp))
                        val thumbMode = if (track.isVideo) MediaMode.VIDEO else MediaMode.AUDIO
                        if (track.isLocal) {
                            LocalMediaThumbnail(
                                filePath = track.sourceUri,
                                mode = thumbMode,
                                coverPath = track.thumbnailUrl,
                                modifier = thumbModifier,
                                iconSizeDp = 20
                            )
                        } else {
                            RemoteThumbnail(
                                thumbnailUrl = track.thumbnailUrl,
                                mode = thumbMode,
                                modifier = thumbModifier
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (playerState.isResolvingStream) {
                                    "Cargando stream..."
                                } else {
                                    track.subtitle.ifBlank { if (track.isLocal) "Bóveda local" else "YouTube" }
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (playerState.isResolvingStream || playerState.isBuffering) {
                            CircularProgressIndicator(
                                modifier = Modifier
                                    .padding(horizontal = 8.dp)
                                    .size(22.dp),
                                strokeWidth = 2.5.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            IconButton(onClick = onTogglePlayPause, modifier = Modifier.size(38.dp)) {
                                Icon(
                                    imageVector = if (playerState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (playerState.isPlaying) "Pausar" else "Reproducir",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        if (canSkipNext) {
                            IconButton(onClick = onNext, modifier = Modifier.size(36.dp)) {
                                Icon(
                                    imageVector = Icons.Rounded.SkipNext,
                                    contentDescription = "Siguiente",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        IconButton(onClick = onClose, modifier = Modifier.size(36.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Cerrar reproductor",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 5.dp)
                            .height(2.5.dp)
                            .clip(CircleShape),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f),
                        strokeCap = StrokeCap.Round
                    )
                }
            }
        }
    }
}

/**
 * Reproductor nativo expandido con dos modos dedicados:
 * - Modo Video (estilo YouTube): lienzo 16:9 de borde a borde arriba, controles táctiles sobre el video
 *   (-10s / Play / +10s / Pantalla completa), barra de acciones discreta (Solo audio, Calidad, Descargar)
 *   y lista de videos relacionados ("A continuación") debajo.
 * - Modo Audio / Bóveda: diseño musical limpio con carátula, Aleatorio y Repetición.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerOverlay(
    playerState: PlayerUiState,
    exoPlayer: ExoPlayer?,
    reduceAnimations: Boolean = false,
    downloadConfig: DownloadConfig = DownloadConfig(),
    audioFolders: List<VaultFolderInfo> = emptyList(),
    videoFolders: List<VaultFolderInfo> = emptyList(),
    onCollapse: () -> Unit,
    onClose: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Long) -> Unit = {},
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onJumpToQueuePosition: (Int) -> Unit = {},
    onMoveQueueItem: (Int, Int) -> Unit = { _, _ -> },
    onToggleFullscreen: (Boolean) -> Unit,
    onSwitchOnlineMode: (audioOnly: Boolean) -> Unit,
    onSelectQuality: (Int) -> Unit = {},
    onRetryStream: () -> Unit = {},
    onPlayRelatedVideo: (SearchResult) -> Unit = {},
    onDownloadOnlineWithConfig: (PlayableTrack, DownloadConfig) -> Unit = { _, _ -> }
) {
    val track = playerState.currentTrack
    val visible = track != null && playerState.isExpanded
    var showQualitySheet by remember { mutableStateOf(false) }
    var showDownloadSheet by remember { mutableStateOf(false) }
    var showAudioQueueSheet by remember { mutableStateOf(false) }

    if (visible) {
        BackHandler {
            when {
                showDownloadSheet -> showDownloadSheet = false
                showQualitySheet -> showQualitySheet = false
                showAudioQueueSheet -> showAudioQueueSheet = false
                playerState.isFullscreenVideo -> onToggleFullscreen(false)
                else -> onCollapse()
            }
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically { it / 3 } + fadeIn(),
        exit = slideOutVertically { it / 3 } + fadeOut()
    ) {
        if (track != null) {
            if (playerState.isFullscreenVideo && track.isVideo && exoPlayer != null) {
                FullscreenVideoStage(
                    playerState = playerState,
                    exoPlayer = exoPlayer,
                    onTogglePlayPause = onTogglePlayPause,
                    onSeekTo = onSeekTo,
                    onSeekBy = onSeekBy,
                    onOpenQuality = { showQualitySheet = true },
                    onExitFullscreen = { onToggleFullscreen(false) }
                )
            } else if (track.isVideo) {
                YouTubeStyleVideoStage(
                    track = track,
                    playerState = playerState,
                    exoPlayer = exoPlayer,
                    reduceAnimations = reduceAnimations,
                    onCollapse = onCollapse,
                    onClose = onClose,
                    onTogglePlayPause = onTogglePlayPause,
                    onSeekTo = onSeekTo,
                    onSeekBy = onSeekBy,
                    onToggleShuffle = onToggleShuffle,
                    onCycleRepeat = onCycleRepeat,
                    onJumpToQueuePosition = onJumpToQueuePosition,
                    onMoveQueueItem = onMoveQueueItem,
                    onEnterFullscreen = { onToggleFullscreen(true) },
                    onSwitchToAudioOnly = { onSwitchOnlineMode(true) },
                    onOpenQualitySheet = { showQualitySheet = true },
                    onOpenDownloadSheet = { showDownloadSheet = true },
                    onRetryStream = onRetryStream,
                    onPlayRelatedVideo = onPlayRelatedVideo
                )
            } else {
                AudioMusicPlayerStage(
                    track = track,
                    playerState = playerState,
                    reduceAnimations = reduceAnimations,
                    onCollapse = onCollapse,
                    onClose = onClose,
                    onTogglePlayPause = onTogglePlayPause,
                    onSeekTo = onSeekTo,
                    onSeekBy = onSeekBy,
                    onNext = onNext,
                    onPrevious = onPrevious,
                    onToggleShuffle = onToggleShuffle,
                    onCycleRepeat = onCycleRepeat,
                    onOpenQueueSheet = { showAudioQueueSheet = true },
                    onSwitchToVideo = { onSwitchOnlineMode(false) },
                    onOpenDownloadSheet = { showDownloadSheet = true },
                    onRetryStream = onRetryStream,
                    onPlayRelatedVideo = onPlayRelatedVideo
                )
            }
        }
    }

    // Hoja desplegable amplia con cola de reproducción de arrastre largo + auto-scroll
    if (showAudioQueueSheet && track != null && track.isLocal) {
        ModalBottomSheet(
            onDismissRequest = { showAudioQueueSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            val ordered = playerState.queueState.orderedTracks
            val queueListState = rememberLazyListState()
            val dragState = rememberQueueDragDropState(
                listState = queueListState,
                itemCount = ordered.size,
                headerCount = 0,
                onMove = onMoveQueueItem
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.76f)
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Cola de reproducción (${ordered.size})",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Arrastra para ordenar",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                LazyColumn(
                    state = queueListState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(ordered, key = { _, item -> item.id }) { index, qTrack ->
                        ReorderableQueueRow(
                            index = index,
                            track = qTrack,
                            isCurrent = index == playerState.queueState.orderPosition,
                            canMoveUp = index > 0,
                            canMoveDown = index < ordered.lastIndex,
                            dragState = dragState,
                            onSelect = { onJumpToQueuePosition(index) },
                            onMoveUp = { onMoveQueueItem(index, index - 1) },
                            onMoveDown = { onMoveQueueItem(index, index + 1) }
                        )
                    }
                }
            }
        }
    }

    // Hoja discreta de selección de calidad de streaming en vivo
    if (showQualitySheet && playerState.availableVideoQualities.isNotEmpty()) {
        ModalBottomSheet(
            onDismissRequest = { showQualitySheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Calidad de reproducción",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(4.dp))
                for (height in playerState.availableVideoQualities) {
                    val selected = height == playerState.selectedVideoHeight
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                showQualitySheet = false
                                onSelectQuality(height)
                            },
                        shape = MaterialTheme.shapes.medium,
                        color = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        border = BorderStroke(
                            1.dp,
                            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${height}p" + when (height) {
                                    1080 -> " • Full HD"
                                    720 -> " • HD (recomendada)"
                                    480 -> " • Estándar"
                                    else -> " • Ahorro de datos"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (selected) {
                                Text(
                                    text = "Activa",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Hoja cómoda de descarga con selección completa de modo, calidad y carpeta desde el reproductor
    if (showDownloadSheet && track != null && !track.isLocal) {
        PlayerDownloadOptionsSheet(
            track = track,
            initialConfig = downloadConfig,
            audioFolders = audioFolders,
            videoFolders = videoFolders,
            onDismiss = { showDownloadSheet = false },
            onConfirmDownload = { chosenConfig ->
                showDownloadSheet = false
                onDownloadOnlineWithConfig(track, chosenConfig)
            }
        )
    }
}

@Composable
private fun YouTubeStyleVideoStage(
    track: PlayableTrack,
    playerState: PlayerUiState,
    exoPlayer: ExoPlayer?,
    reduceAnimations: Boolean,
    onCollapse: () -> Unit,
    onClose: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onJumpToQueuePosition: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onEnterFullscreen: () -> Unit,
    onSwitchToAudioOnly: () -> Unit,
    onOpenQualitySheet: () -> Unit,
    onOpenDownloadSheet: () -> Unit,
    onRetryStream: () -> Unit,
    onPlayRelatedVideo: (SearchResult) -> Unit
) {
    var controlsVisible by remember(track.id) { mutableStateOf(true) }
    var dragging by remember(track.id) { mutableStateOf(false) }
    var dragPos by remember(track.id) { mutableFloatStateOf(0f) }

    LaunchedEffect(controlsVisible, playerState.isPlaying, dragging) {
        if (controlsVisible && playerState.isPlaying && !dragging) {
            delay(3_200L)
            controlsVisible = false
        }
    }

    val duration = playerState.durationMs.coerceAtLeast(1L)
    val sliderPos = if (dragging) dragPos else playerState.positionMs.toFloat().coerceIn(0f, duration.toFloat())

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Lienzo 16:9 de borde a borde estilo YouTube con controles táctiles encima
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(Color.Black)
                .clickable { controlsVisible = !controlsVisible }
        ) {
            if (!playerState.isResolvingStream && exoPlayer != null) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            useController = false
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                            player = exoPlayer
                        }
                    },
                    update = { view ->
                        if (view.player !== exoPlayer) view.player = exoPlayer
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else if (!track.thumbnailUrl.isNullOrBlank()) {
                RemoteThumbnail(
                    thumbnailUrl = track.thumbnailUrl,
                    mode = MediaMode.VIDEO,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Capa de controles táctiles sobre el video
            val showOverlay = controlsVisible || playerState.isResolvingStream || playerState.isBuffering || !playerState.isPlaying
            androidx.compose.animation.AnimatedVisibility(
                visible = showOverlay,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.44f))
                ) {
                    // Barra superior sobre video: Minimizar / Calidad / Cerrar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onCollapse) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Minimizar",
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (!track.isLocal && playerState.availableVideoQualities.isNotEmpty()) {
                                Surface(
                                    modifier = Modifier
                                        .clickable(onClick = onOpenQualitySheet)
                                        .padding(end = 4.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color.Black.copy(alpha = 0.55f),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f))
                                ) {
                                    Text(
                                        text = "${playerState.selectedVideoHeight}p",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            IconButton(onClick = onClose) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Cerrar reproductor",
                                    tint = Color.White
                                )
                            }
                        }
                    }

                    // Controles centrales sobre video: -10s / Play-Pausa / +10s
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalArrangement = Arrangement.spacedBy(28.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { onSeekBy(-10_000L) },
                            enabled = !playerState.isResolvingStream
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Replay10,
                                contentDescription = "Retroceder 10 segundos",
                                tint = Color.White,
                                modifier = Modifier.size(32.dp)
                            )
                        }

                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.55f),
                            modifier = Modifier
                                .size(58.dp)
                                .clickable(enabled = !playerState.isResolvingStream, onClick = onTogglePlayPause)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (playerState.isResolvingStream || playerState.isBuffering) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(26.dp),
                                        color = CrimsonPrimary,
                                        strokeWidth = 3.dp
                                    )
                                } else {
                                    Icon(
                                        imageVector = if (playerState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = if (playerState.isPlaying) "Pausar" else "Reproducir",
                                        tint = Color.White,
                                        modifier = Modifier.size(36.dp)
                                    )
                                }
                            }
                        }

                        IconButton(
                            onClick = { onSeekBy(10_000L) },
                            enabled = !playerState.isResolvingStream
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Forward10,
                                contentDescription = "Adelantar 10 segundos",
                                tint = Color.White,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }

                    // Barra inferior sobre video: tiempo a la izquierda + pantalla completa a la derecha
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .padding(start = 12.dp, end = 4.dp, bottom = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val durLabel = if (playerState.durationMs > 0L) formatEta(playerState.durationMs / 1000L) else "--:--"
                        Text(
                            text = "${formatEta(sliderPos.toLong() / 1000L)} / $durLabel",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            color = Color.White
                        )
                        IconButton(
                            onClick = onEnterFullscreen,
                            enabled = !playerState.isResolvingStream && exoPlayer != null
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Fullscreen,
                                contentDescription = "Pantalla completa",
                                tint = Color.White
                            )
                        }
                    }
                }
            }
        }

        // Barra de progreso carmesí pegada al borde inferior del video (estilo YouTube)
        Slider(
            value = sliderPos,
            onValueChange = {
                dragging = true
                dragPos = it
            },
            onValueChangeFinished = {
                onSeekTo(dragPos.toLong())
                dragging = false
            },
            valueRange = 0f..duration.toFloat(),
            enabled = !playerState.isResolvingStream && playerState.durationMs > 0L,
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                .padding(horizontal = 8.dp),
            colors = SliderDefaults.colors(
                thumbColor = CrimsonPrimary,
                activeTrackColor = CrimsonPrimary,
                inactiveTrackColor = Color.White.copy(alpha = 0.22f)
            )
        )

        // Zona inferior desplazable con fondo OLED vivo (cintas carmesí y partículas sutiles)
        val videoListState = rememberLazyListState()
        val videoQueueSize = if (track.isLocal) playerState.queueState.orderedTracks.size else 0
        val videoDragState = rememberQueueDragDropState(
            listState = videoListState,
            itemCount = videoQueueSize,
            headerCount = 2,
            onMove = onMoveQueueItem
        )
        ReactiveOledBackground(
            selectedTabIndex = 2,
            isActivityActive = playerState.isPlaying,
            completionPulseCount = 0,
            reduceAnimations = reduceAnimations,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            LazyColumn(
                state = videoListState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
            item(key = "header_meta") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (playerState.isResolvingStream) {
                            "Conectando con el stream..."
                        } else {
                            track.subtitle.ifBlank { if (track.isLocal) "Bóveda local" else "YouTube" }
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (!playerState.errorMessage.isNullOrBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = StatusError.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, StatusError.copy(alpha = 0.45f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = playerState.errorMessage!!,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StatusError,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = onRetryStream) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Reintentar")
                                }
                            }
                        }
                    }

                    // Fila de acciones discretas e intuitivas (sin botón rojo chillón insistente)
                    if (!track.isLocal) {
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SubtlePlayerActionPill(
                                label = "Solo audio",
                                icon = Icons.Rounded.Headphones,
                                onClick = onSwitchToAudioOnly
                            )
                            if (playerState.availableVideoQualities.isNotEmpty()) {
                                SubtlePlayerActionPill(
                                    label = "Calidad ${playerState.selectedVideoHeight}p",
                                    icon = Icons.Rounded.HighQuality,
                                    onClick = onOpenQualitySheet
                                )
                            }
                            SubtlePlayerActionPill(
                                label = "Descargar",
                                icon = Icons.Rounded.Download,
                                iconTint = MaterialTheme.colorScheme.primary,
                                onClick = onOpenDownloadSheet
                            )
                        }
                    }
                }
            }

            if (!track.isLocal) {
                item(key = "related_divider") {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "A continuación",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                if (playerState.isLoadingRelated && playerState.relatedVideos.isEmpty()) {
                    item(key = "related_loading") {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(CircleShape),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                items(playerState.relatedVideos, key = { it.videoId }) { related ->
                    RelatedVideoRow(
                        item = related,
                        onClick = { onPlayRelatedVideo(related) }
                    )
                }
            } else {
                // Videos locales de Bóveda: aprovechar la zona inferior con la cola reordenable de Bóveda
                val orderedQueue = playerState.queueState.orderedTracks
                item(key = "local_queue_header") {
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (orderedQueue.size > 1) {
                            SubtlePlayerActionPill(
                                label = if (playerState.queueState.shuffleEnabled) "Aleatorio: Sí" else "Aleatorio",
                                icon = Icons.Rounded.Shuffle,
                                iconTint = if (playerState.queueState.shuffleEnabled) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                onClick = onToggleShuffle
                            )
                        }
                        val repeatLabel = when (playerState.queueState.repeatMode) {
                            RepeatMode.OFF -> "Repetir: No"
                            RepeatMode.ALL -> "Repetir: Todo"
                            RepeatMode.ONE -> "Repetir: Uno"
                        }
                        SubtlePlayerActionPill(
                            label = repeatLabel,
                            icon = if (playerState.queueState.repeatMode == RepeatMode.ONE) {
                                Icons.Rounded.RepeatOne
                            } else {
                                Icons.Rounded.Repeat
                            },
                            iconTint = if (playerState.queueState.repeatMode != RepeatMode.OFF) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            onClick = onCycleRepeat
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Cola de reproducción (${orderedQueue.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (orderedQueue.size > 1) {
                            Text(
                                text = "Arrastra para ordenar",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                itemsIndexed(orderedQueue, key = { _, item -> item.id }) { index, qTrack ->
                    ReorderableQueueRow(
                        index = index,
                        track = qTrack,
                        isCurrent = index == playerState.queueState.orderPosition,
                        canMoveUp = index > 0,
                        canMoveDown = index < orderedQueue.lastIndex,
                        dragState = videoDragState,
                        onSelect = { onJumpToQueuePosition(index) },
                        onMoveUp = { onMoveQueueItem(index, index - 1) },
                        onMoveDown = { onMoveQueueItem(index, index + 1) }
                    )
                }
            }
        }
        }
    }
}

@Composable
private fun AudioMusicPlayerStage(
    track: PlayableTrack,
    playerState: PlayerUiState,
    reduceAnimations: Boolean,
    onCollapse: () -> Unit,
    onClose: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onOpenQueueSheet: () -> Unit,
    onSwitchToVideo: () -> Unit,
    onOpenDownloadSheet: () -> Unit,
    onRetryStream: () -> Unit,
    onPlayRelatedVideo: (SearchResult) -> Unit
) {
    var dragging by remember(track.id) { mutableStateOf(false) }
    var dragPos by remember(track.id) { mutableFloatStateOf(0f) }
    var coverAccent by remember(track.id) { mutableStateOf<Color?>(null) }

    val duration = playerState.durationMs.coerceAtLeast(1L)
    val sliderPos = if (dragging) dragPos else playerState.positionMs.toFloat().coerceIn(0f, duration.toFloat())
    val hasPlaylistControls = track.isLocal && playerState.queueState.tracks.size > 1

    ReactiveOledBackground(
        selectedTabIndex = 1,
        isActivityActive = playerState.isPlaying,
        completionPulseCount = 0,
        reduceAnimations = reduceAnimations,
        overrideAccent = coverAccent,
        modifier = Modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 22.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onCollapse) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Minimizar",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(30.dp)
                        )
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (track.isLocal) "REPRODUCIENDO DESDE BÓVEDA" else "SOLO AUDIO EN LÍNEA",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Medium
                        )
                        if (!track.folderName.isNullOrBlank()) {
                            Text(
                                text = track.folderName!!,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    IconButton(onClick = onClose) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Cerrar reproductor",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Portada protagonista con proporciones estilo Spotify + aura dinámica sincronizada
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.94f)
                            .sizeIn(maxWidth = 336.dp, maxHeight = 336.dp)
                            .aspectRatio(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        RhythmicAudioAura(
                            isPlaying = playerState.isPlaying,
                            reduceAnimations = reduceAnimations,
                            overrideAccent = coverAccent,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = 1.22f
                                    scaleY = 1.22f
                                }
                        )
                        Surface(
                            modifier = Modifier.fillMaxSize(),
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shadowElevation = 14.dp,
                            border = BorderStroke(
                                width = 1.dp,
                                color = (coverAccent ?: MaterialTheme.colorScheme.outlineVariant)
                                    .copy(alpha = if (playerState.isPlaying) 0.40f else 0.22f)
                            )
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (track.isLocal) {
                                    LocalMediaThumbnail(
                                        filePath = track.sourceUri,
                                        mode = MediaMode.AUDIO,
                                        coverPath = track.thumbnailUrl,
                                        modifier = Modifier.fillMaxSize(),
                                        iconSizeDp = 76,
                                        onAccentExtracted = { coverAccent = it }
                                    )
                                } else if (!track.thumbnailUrl.isNullOrBlank()) {
                                    RemoteThumbnail(
                                        thumbnailUrl = track.thumbnailUrl,
                                        mode = MediaMode.AUDIO,
                                        modifier = Modifier.fillMaxSize(),
                                        onAccentExtracted = { coverAccent = it }
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.MusicNote,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(76.dp)
                                    )
                                }
                                if (playerState.isResolvingStream) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(Color.Black.copy(alpha = 0.55f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                        }
                    }
                }

                // Título alineado a la izquierda (proporción Spotify) + acceso rápido a la cola
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Start,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = if (playerState.isResolvingStream) "Conectando audio..." else track.subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Start,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (track.isLocal && playerState.queueState.tracks.isNotEmpty()) {
                        Surface(
                            modifier = Modifier.clickable(onClick = onOpenQueueSheet),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                                    contentDescription = "Cola de reproducción",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "${playerState.queueState.tracks.size}",
                                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                if (!track.isLocal) {
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SubtlePlayerActionPill(
                            label = "Ver video",
                            icon = Icons.Rounded.VideoFile,
                            onClick = onSwitchToVideo
                        )
                        SubtlePlayerActionPill(
                            label = "Descargar",
                            icon = Icons.Rounded.Download,
                            iconTint = MaterialTheme.colorScheme.primary,
                            onClick = onOpenDownloadSheet
                        )
                    }
                }

                if (!playerState.errorMessage.isNullOrBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = StatusError.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, StatusError.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = playerState.errorMessage!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = StatusError,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onRetryStream) { Text("Reintentar") }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                Slider(
                    value = sliderPos,
                    onValueChange = {
                        dragging = true
                        dragPos = it
                    },
                    onValueChangeFinished = {
                        onSeekTo(dragPos.toLong())
                        dragging = false
                    },
                    valueRange = 0f..duration.toFloat(),
                    enabled = !playerState.isResolvingStream && playerState.durationMs > 0L,
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.72f)
                    )
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = formatEta(sliderPos.toLong() / 1000L),
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (playerState.durationMs > 0L) formatEta(playerState.durationMs / 1000L) else "--:--",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (track.isLocal) {
                        IconButton(onClick = onToggleShuffle, enabled = hasPlaylistControls) {
                            Icon(
                                imageVector = Icons.Rounded.Shuffle,
                                contentDescription = "Modo aleatorio",
                                tint = if (playerState.queueState.shuffleEnabled && hasPlaylistControls) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (hasPlaylistControls) 1f else 0.35f)
                                }
                            )
                        }
                        IconButton(onClick = onPrevious) {
                            Icon(
                                imageVector = Icons.Rounded.SkipPrevious,
                                contentDescription = "Anterior",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(38.dp)
                            )
                        }
                    } else {
                        IconButton(onClick = { onSeekBy(-10_000L) }) {
                            Icon(
                                imageVector = Icons.Rounded.Replay10,
                                contentDescription = "Retroceder 10 segundos",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }

                    // Botón Play/Pausa adaptado al tema elegido (onBackground / background)
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.onBackground,
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .size(68.dp)
                            .clickable(enabled = !playerState.isResolvingStream, onClick = onTogglePlayPause)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (playerState.isResolvingStream || playerState.isBuffering) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(28.dp),
                                    color = MaterialTheme.colorScheme.background,
                                    strokeWidth = 3.dp
                                )
                            } else {
                                Icon(
                                    imageVector = if (playerState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (playerState.isPlaying) "Pausar" else "Reproducir",
                                    tint = MaterialTheme.colorScheme.background,
                                    modifier = Modifier.size(38.dp)
                                )
                            }
                        }
                    }

                    if (track.isLocal) {
                        IconButton(onClick = onNext, enabled = playerState.queueState.hasNext) {
                            Icon(
                                imageVector = Icons.Rounded.SkipNext,
                                contentDescription = "Siguiente",
                                tint = if (playerState.queueState.hasNext) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                },
                                modifier = Modifier.size(38.dp)
                            )
                        }
                        IconButton(onClick = onCycleRepeat) {
                            val repeatMode = playerState.queueState.repeatMode
                            Icon(
                                imageVector = if (repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                contentDescription = "Repetición",
                                tint = if (repeatMode != RepeatMode.OFF) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    } else {
                        IconButton(onClick = { onSeekBy(10_000L) }) {
                            Icon(
                                imageVector = Icons.Rounded.Forward10,
                                contentDescription = "Adelantar 10 segundos",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                        if (playerState.relatedVideos.isNotEmpty()) {
                            IconButton(onClick = { onPlayRelatedVideo(playerState.relatedVideos.first()) }) {
                                Icon(
                                    imageVector = Icons.Rounded.SkipNext,
                                    contentDescription = "Siguiente relacionado",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
            }
        }
    }
}

@Composable
private fun FullscreenVideoStage(
    playerState: PlayerUiState,
    exoPlayer: ExoPlayer,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onOpenQuality: () -> Unit,
    onExitFullscreen: () -> Unit
) {
    var showControls by remember { mutableStateOf(true) }
    var dragging by remember { mutableStateOf(false) }
    var dragPos by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(showControls, playerState.isPlaying, dragging) {
        if (showControls && playerState.isPlaying && !dragging) {
            delay(3_200L)
            showControls = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable { showControls = !showControls }
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    player = exoPlayer
                }
            },
            update = { view ->
                if (view.player !== exoPlayer) view.player = exoPlayer
            },
            modifier = Modifier.fillMaxSize()
        )

        AnimatedVisibility(
            visible = showControls || !playerState.isPlaying,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .padding(horizontal = 24.dp, vertical = 16.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = playerState.currentTrack?.title.orEmpty(),
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (playerState.availableVideoQualities.isNotEmpty()) {
                            Surface(
                                modifier = Modifier
                                    .clickable(onClick = onOpenQuality)
                                    .padding(end = 6.dp),
                                shape = RoundedCornerShape(8.dp),
                                color = Color.Black.copy(alpha = 0.55f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f))
                            ) {
                                Text(
                                    text = "${playerState.selectedVideoHeight}p",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        IconButton(onClick = onExitFullscreen) {
                            Icon(
                                imageVector = Icons.Rounded.FullscreenExit,
                                contentDescription = "Salir de pantalla completa",
                                tint = Color.White
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(36.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { onSeekBy(-10_000L) }) {
                        Icon(
                            imageVector = Icons.Rounded.Replay10,
                            contentDescription = "Retroceder 10 segundos",
                            tint = Color.White,
                            modifier = Modifier.size(38.dp)
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.55f),
                        modifier = Modifier
                            .size(66.dp)
                            .clickable(onClick = onTogglePlayPause)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (playerState.isBuffering) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(28.dp),
                                    color = CrimsonPrimary,
                                    strokeWidth = 3.dp
                                )
                            } else {
                                Icon(
                                    imageVector = if (playerState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (playerState.isPlaying) "Pausar" else "Reproducir",
                                    tint = Color.White,
                                    modifier = Modifier.size(38.dp)
                                )
                            }
                        }
                    }
                    IconButton(onClick = { onSeekBy(10_000L) }) {
                        Icon(
                            imageVector = Icons.Rounded.Forward10,
                            contentDescription = "Adelantar 10 segundos",
                            tint = Color.White,
                            modifier = Modifier.size(38.dp)
                        )
                    }
                }

                val duration = playerState.durationMs.coerceAtLeast(1L)
                val currentValue = if (dragging) dragPos else playerState.positionMs.toFloat().coerceIn(0f, duration.toFloat())
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                ) {
                    Slider(
                        value = currentValue,
                        onValueChange = {
                            dragging = true
                            dragPos = it
                        },
                        onValueChangeFinished = {
                            onSeekTo(dragPos.toLong())
                            dragging = false
                        },
                        valueRange = 0f..duration.toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = CrimsonPrimary,
                            activeTrackColor = CrimsonPrimary,
                            inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                        )
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = formatEta(currentValue.toLong() / 1000L),
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            color = Color.White
                        )
                        Text(
                            text = formatEta(duration / 1000L),
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            color = Color.White.copy(alpha = 0.8f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SubtlePlayerActionPill(
    label: String,
    icon: ImageVector,
    iconTint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier.clickable(onClick = onClick),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun RelatedVideoRow(
    item: SearchResult,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(width = 132.dp, height = 74.dp)
                .clip(RoundedCornerShape(10.dp))
        ) {
            RemoteThumbnail(
                thumbnailUrl = item.thumbnailUrl,
                mode = MediaMode.VIDEO,
                modifier = Modifier.fillMaxSize()
            )
            if (item.durationLabel.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(5.dp),
                    color = Color.Black.copy(alpha = 0.8f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                ) {
                    Text(
                        text = item.durationLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = if (item.isLive) CrimsonPrimary else Color.White,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = item.channelName,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayerDownloadOptionsSheet(
    track: PlayableTrack,
    initialConfig: DownloadConfig,
    audioFolders: List<VaultFolderInfo>,
    videoFolders: List<VaultFolderInfo>,
    onDismiss: () -> Unit,
    onConfirmDownload: (DownloadConfig) -> Unit
) {
    var localConfig by remember(track.id) { mutableStateOf(initialConfig) }
    val foldersForMode = if (localConfig.mode == MediaMode.AUDIO) audioFolders else videoFolders

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Guardar en Bóveda",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = track.title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalButton(
                    onClick = { localConfig = localConfig.copy(mode = MediaMode.AUDIO, customFolder = null) },
                    modifier = Modifier.weight(1f),
                    colors = if (localConfig.mode == MediaMode.AUDIO) {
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
                    Text("Solo Audio")
                }
                FilledTonalButton(
                    onClick = { localConfig = localConfig.copy(mode = MediaMode.VIDEO, customFolder = null) },
                    modifier = Modifier.weight(1f),
                    colors = if (localConfig.mode == MediaMode.VIDEO) {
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

            if (localConfig.mode == MediaMode.AUDIO) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Formato", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                    ChipRow(
                        items = AudioFormat.entries,
                        selected = localConfig.audioFormat,
                        labelOf = { it.extension.uppercase() },
                        onSelect = { localConfig = localConfig.copy(audioFormat = it) }
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Calidad de audio", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                    ChipRow(
                        items = AudioBitrate.entries,
                        selected = localConfig.audioBitrate,
                        labelOf = { "${it.kbps} kbps" },
                        onSelect = { localConfig = localConfig.copy(audioBitrate = it) }
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Resolución", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                    ChipRow(
                        items = VideoQuality.entries,
                        selected = localConfig.videoQuality,
                        labelOf = { q -> q.maxHeight?.let { "${it}p" } ?: "Máxima" },
                        onSelect = { localConfig = localConfig.copy(videoQuality = it) }
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.secondary)
                    Text("Carpeta", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                }
                val folderOptions = remember(foldersForMode) { listOf<String?>(null) + foldersForMode.map { it.name } }
                ChipRow(
                    items = folderOptions,
                    selected = localConfig.customFolder,
                    labelOf = { it ?: "Automático" },
                    onSelect = { localConfig = localConfig.copy(customFolder = it) }
                )
            }

            Button(
                onClick = { onConfirmDownload(localConfig) },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Descargar ahora")
            }
        }
    }
}

/**
 * Aura rítmica adaptable + anillo pulsante y motas orbitales alrededor de la carátula en reproducción.
 * Se detiene por completo al pausar o si "Reducir animaciones" está activo.
 */
@Composable
private fun RhythmicAudioAura(
    isPlaying: Boolean,
    reduceAnimations: Boolean,
    overrideAccent: Color? = null,
    modifier: Modifier = Modifier
) {
    val targetPrimary = overrideAccent ?: MaterialTheme.colorScheme.primary
    val targetSecondary = if (overrideAccent != null) {
        lerp(overrideAccent, Color.White, 0.30f)
    } else {
        MaterialTheme.colorScheme.secondary
    }
    val primary by animateColorAsState(
        targetValue = targetPrimary,
        animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
        label = "auraPrimary"
    )
    val secondary by animateColorAsState(
        targetValue = targetSecondary,
        animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
        label = "auraSecondary"
    )
    val animate = isPlaying && !reduceAnimations

    val beatPhase: Float
    val orbitPhase: Float
    if (animate) {
        val infinite = rememberInfiniteTransition(label = "audioRhythmAura")
        val beat by infinite.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1_350, easing = LinearEasing),
                repeatMode = AnimRepeatMode.Restart
            ),
            label = "beatPhase"
        )
        val orbit by infinite.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 8_000, easing = LinearEasing),
                repeatMode = AnimRepeatMode.Restart
            ),
            label = "orbitPhase"
        )
        beatPhase = beat
        orbitPhase = orbit
    } else {
        beatPhase = 0f
        orbitPhase = 0f
    }

    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val maxR = size.minDimension / 2f
        if (maxR <= 0f) return@Canvas

        // Pulso multi-armónico orgánico simulando vibración rítmica musical
        val pulse = if (animate) {
            (0.5f + 0.35f * sin(beatPhase) + 0.15f * sin(beatPhase * 2.5f)).coerceIn(0f, 1f)
        } else 0.18f

        val haloRadius = maxR * (0.86f + 0.14f * pulse)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    primary.copy(alpha = 0.28f + 0.24f * pulse),
                    secondary.copy(alpha = 0.10f + 0.12f * pulse),
                    Color.Transparent
                ),
                center = Offset(cx, cy),
                radius = haloRadius
            ),
            radius = haloRadius,
            center = Offset(cx, cy)
        )

        if (animate) {
            // Anillo dinámico de borde rítmico
            drawCircle(
                color = primary.copy(alpha = 0.20f + 0.24f * pulse),
                radius = maxR * (0.82f + 0.06f * pulse),
                center = Offset(cx, cy),
                style = Stroke(width = (1.4f + 1.2f * pulse).dp.toPx())
            )

            // 10 motas luminosas en órbita fluida alrededor de la carátula
            for (i in 0 until 10) {
                val angle = orbitPhase + (i * (2.0 * PI / 10.0)).toFloat()
                val dist = maxR * (0.84f + 0.10f * sin(beatPhase + i * 0.8f))
                val px = cx + cos(angle) * dist
                val py = cy + sin(angle) * dist
                val r = (2.2f + (i % 3) * 1.1f).dp.toPx() * (0.85f + 0.35f * pulse)
                drawCircle(
                    color = (if (i % 3 == 0) secondary else primary).copy(alpha = 0.35f + 0.40f * pulse),
                    radius = r,
                    center = Offset(px, py)
                )
            }
        }
    }
}

private class QueueDragDropState(
    val listState: LazyListState,
    private val headerCount: Int,
    private val itemCountProvider: () -> Int,
    private val onMoveProvider: () -> (Int, Int) -> Unit,
    private val edgeThresholdPx: Float,
    private val maxScrollPerFramePx: Float
) {
    var draggedIndex by mutableStateOf<Int?>(null)
        private set
    var draggedOffsetY by mutableFloatStateOf(0f)
        private set
    var autoScrollSpeed by mutableFloatStateOf(0f)
        private set

    fun startDrag(index: Int) {
        draggedIndex = index
        draggedOffsetY = 0f
        autoScrollSpeed = 0f
    }

    fun onDragBy(deltaY: Float) {
        val activeIdx = draggedIndex ?: return
        draggedOffsetY += deltaY
        evaluateSwapAndEdgeScroll(activeIdx)
    }

    fun onAutoScrollTick(consumedPx: Float) {
        val activeIdx = draggedIndex ?: return
        if (consumedPx != 0f) {
            draggedOffsetY += consumedPx
            evaluateSwapAndEdgeScroll(activeIdx)
        }
    }

    fun endDrag() {
        draggedIndex = null
        draggedOffsetY = 0f
        autoScrollSpeed = 0f
    }

    private fun evaluateSwapAndEdgeScroll(activeIdx: Int) {
        val layoutInfo = listState.layoutInfo
        val draggedInfo = layoutInfo.visibleItemsInfo.firstOrNull {
            it.index == activeIdx + headerCount
        } ?: return

        val draggedCenter = draggedInfo.offset + draggedOffsetY + draggedInfo.size / 2f
        val viewportStart = layoutInfo.viewportStartOffset.toFloat()
        val viewportEnd = layoutInfo.viewportEndOffset.toFloat()

        autoScrollSpeed = when {
            draggedCenter < viewportStart + edgeThresholdPx -> {
                val ratio = ((viewportStart + edgeThresholdPx - draggedCenter) / edgeThresholdPx)
                    .coerceIn(0.18f, 1f)
                -ratio * maxScrollPerFramePx
            }
            draggedCenter > viewportEnd - edgeThresholdPx -> {
                val ratio = ((draggedCenter - (viewportEnd - edgeThresholdPx)) / edgeThresholdPx)
                    .coerceIn(0.18f, 1f)
                ratio * maxScrollPerFramePx
            }
            else -> 0f
        }

        val count = itemCountProvider()
        val targetInfo = layoutInfo.visibleItemsInfo.firstOrNull { other ->
            val otherQueueIdx = other.index - headerCount
            otherQueueIdx in 0 until count &&
                otherQueueIdx != activeIdx &&
                draggedCenter >= other.offset &&
                draggedCenter <= (other.offset + other.size)
        }

        if (targetInfo != null) {
            val targetIdx = targetInfo.index - headerCount
            onMoveProvider().invoke(activeIdx, targetIdx)
            draggedOffsetY += (draggedInfo.offset - targetInfo.offset)
            draggedIndex = targetIdx
        }
    }
}

@Composable
private fun rememberQueueDragDropState(
    listState: LazyListState,
    itemCount: Int,
    headerCount: Int,
    onMove: (Int, Int) -> Unit
): QueueDragDropState {
    val density = LocalDensity.current
    val edgeThresholdPx = with(density) { 74.dp.toPx() }
    val maxScrollPx = with(density) { 18.dp.toPx() }
    val latestCount by rememberUpdatedState(itemCount)
    val latestMove by rememberUpdatedState(onMove)

    val state = remember(listState, headerCount) {
        QueueDragDropState(
            listState = listState,
            headerCount = headerCount,
            itemCountProvider = { latestCount },
            onMoveProvider = { latestMove },
            edgeThresholdPx = edgeThresholdPx,
            maxScrollPerFramePx = maxScrollPx
        )
    }

    LaunchedEffect(state.draggedIndex != null) {
        while (state.draggedIndex != null) {
            val speed = state.autoScrollSpeed
            if (speed != 0f) {
                val consumed = listState.scrollBy(speed)
                state.onAutoScrollTick(consumed)
            }
            delay(16L)
        }
    }
    return state
}

/**
 * Fila de cola de reproducción de Bóveda con arrastre continuo de larga distancia (con auto-scroll)
 * y botones rápidos accesibles para reordenar pistas.
 */
@Composable
private fun ReorderableQueueRow(
    index: Int,
    track: PlayableTrack,
    isCurrent: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    dragState: QueueDragDropState,
    onSelect: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit
) {
    val currentIndex by rememberUpdatedState(index)
    val isDragged = dragState.draggedIndex == index

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .zIndex(if (isDragged) 2f else 0f)
            .graphicsLayer {
                translationY = if (isDragged) dragState.draggedOffsetY else 0f
                scaleX = if (isDragged) 1.025f else 1f
                scaleY = if (isDragged) 1.025f else 1f
                shadowElevation = if (isDragged) 16f else 0f
            }
            .clickable(onClick = onSelect),
        shape = MaterialTheme.shapes.medium,
        color = when {
            isDragged -> MaterialTheme.colorScheme.surfaceContainerHighest
            isCurrent -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            else -> MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.82f)
        },
        border = BorderStroke(
            width = if (isDragged || isCurrent) 1.3.dp else 1.dp,
            color = when {
                isDragged -> MaterialTheme.colorScheme.primary
                isCurrent -> MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .pointerInput(track.id) {
                        detectVerticalDragGestures(
                            onDragStart = { dragState.startDrag(currentIndex) },
                            onDragEnd = { dragState.endDrag() },
                            onDragCancel = { dragState.endDrag() },
                            onVerticalDrag = { change, dragAmount ->
                                change.consume()
                                dragState.onDragBy(dragAmount)
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.DragHandle,
                    contentDescription = "Arrastrar para reordenar",
                    tint = if (isDragged) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }

            LocalMediaThumbnail(
                filePath = track.sourceUri,
                mode = if (track.isVideo) MediaMode.VIDEO else MediaMode.AUDIO,
                coverPath = track.thumbnailUrl,
                modifier = Modifier
                    .size(width = if (track.isVideo) 60.dp else 44.dp, height = 44.dp)
                    .clip(RoundedCornerShape(8.dp)),
                iconSizeDp = 20
            )

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                    color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (isCurrent) "Reproduciendo ahora • ${track.subtitle}" else track.subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (canMoveUp || canMoveDown) {
                Row {
                    if (canMoveUp) {
                        IconButton(onClick = onMoveUp, modifier = Modifier.size(30.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowUp,
                                contentDescription = "Subir en la cola",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    if (canMoveDown) {
                        IconButton(onClick = onMoveDown, modifier = Modifier.size(30.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Bajar en la cola",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
