package com.mediavault.app.ui.screens

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.media.audiofx.AudioEffect
import android.net.Uri
import android.view.LayoutInflater
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBars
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.TimerOff
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.lerp as lerpDp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.mediavault.app.R
import com.mediavault.app.data.LyricsCandidate
import com.mediavault.app.data.VaultFolderInfo
import com.mediavault.app.player.AudioEqualizerPreset
import com.mediavault.app.player.PlayerUiState
import com.mediavault.app.player.SleepTimerMode
import com.mediavault.app.player.SleepTimerState
import com.mediavault.app.ui.TrackLyricsUiState
import com.mediavault.app.ui.UserPlaylistUi
import com.mediavault.core.library.LyricsParser
import com.mediavault.app.ui.components.ChipRow
import com.mediavault.app.ui.components.ClipTrimmerBottomSheet
import com.mediavault.app.ui.components.LocalMediaThumbnail
import com.mediavault.app.ui.components.MediaModeSegmentedSwitch
import com.mediavault.app.ui.components.ReactiveOledBackground
import com.mediavault.app.ui.components.RemoteThumbnail
import com.mediavault.app.ui.components.SheetActionRow
import com.mediavault.app.ui.components.formatBytes
import com.mediavault.app.ui.components.formatEta
import com.mediavault.app.ui.components.rememberAmbientFrameDelayMs
import com.mediavault.app.ui.components.rememberIsAppForegroundOrWindowVisible
import com.mediavault.app.ui.components.rememberIsPowerSaveMode
import com.mediavault.app.ui.theme.StatusError
import com.mediavault.app.ui.theme.localizedLabel
import com.mediavault.app.ui.theme.localizedSubtitle
import com.mediavault.core.model.AudioBitrate
import com.mediavault.core.model.AudioFormat
import com.mediavault.core.model.ClipRange
import com.mediavault.core.model.DownloadConfig
import com.mediavault.core.model.MediaMode
import com.mediavault.core.model.VideoQuality
import com.mediavault.core.player.PlayableTrack
import com.mediavault.core.player.RepeatMode
import com.mediavault.core.search.SearchResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Mini reproductor OLED flotante con bordes redondeados, gestos laterales para cambiar de pista
 * y barra de progreso integrada.
 */
@Composable
fun MiniPlayerBar(
    playerState: PlayerUiState,
    positionMsFlow: StateFlow<Long>? = null,
    onExpand: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit,
    onPrevious: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val track = playerState.currentTrack
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val swipeThresholdPx = with(density) { 64.dp.toPx() }
    var rawDragX by remember(track?.id) { mutableFloatStateOf(0f) }
    val animatedDragX by animateFloatAsState(
        targetValue = rawDragX,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow),
        label = "miniPlayerSwipeX"
    )

    AnimatedVisibility(
        visible = track != null && !playerState.isExpanded,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
        modifier = modifier
    ) {
        if (track != null) {
            val canSkipNext = playerState.queueState.hasNext || (!track.isLocal && playerState.relatedVideos.isNotEmpty())
            val latestCanNext by rememberUpdatedState(canSkipNext)
            val latestIsLocal by rememberUpdatedState(track.isLocal)
            val latestOnNext by rememberUpdatedState(onNext)
            val latestOnPrev by rememberUpdatedState(onPrevious)

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 5.dp)
                    .graphicsLayer {
                        translationX = animatedDragX * 0.45f
                    }
                    .pointerInput(track.id) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                when {
                                    rawDragX <= -swipeThresholdPx && latestCanNext -> {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        latestOnNext()
                                    }
                                    rawDragX >= swipeThresholdPx && latestIsLocal -> {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        latestOnPrev()
                                    }
                                }
                                rawDragX = 0f
                            },
                            onDragCancel = { rawDragX = 0f },
                            onHorizontalDrag = { _, dragAmount ->
                                rawDragX = (rawDragX + dragAmount).coerceIn(-swipeThresholdPx * 1.5f, swipeThresholdPx * 1.5f)
                            }
                        )
                    }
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
                        if (track.isLocal && !track.isEphemeral) {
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
                                    stringResource(R.string.player_loading_stream)
                                } else {
                                    track.subtitle.ifBlank {
                                        if (track.isLocal) stringResource(R.string.player_local_vault) else stringResource(R.string.player_source_youtube)
                                    }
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
                                    contentDescription = if (playerState.isPlaying) {
                                        stringResource(R.string.player_cd_pause)
                                    } else {
                                        stringResource(R.string.player_cd_play)
                                    },
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        if (canSkipNext) {
                            IconButton(onClick = onNext, modifier = Modifier.size(36.dp)) {
                                Icon(
                                    imageVector = Icons.Rounded.SkipNext,
                                    contentDescription = stringResource(R.string.player_cd_next),
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        IconButton(onClick = onClose, modifier = Modifier.size(36.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.player_cd_close),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    MiniPlayerProgressLine(
                        positionMsFlow = positionMsFlow,
                        fallbackPositionMs = playerState.positionMs,
                        durationMs = playerState.durationMs
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniPlayerProgressLine(
    positionMsFlow: StateFlow<Long>?,
    fallbackPositionMs: Long,
    durationMs: Long
) {
    val livePos = if (positionMsFlow != null) {
        positionMsFlow.collectAsStateWithLifecycle().value
    } else {
        fallbackPositionMs
    }
    val progress = if (durationMs > 0L) {
        (livePos.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f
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
    positionMsFlow: StateFlow<Long>? = null,
    sleepTimerRemainingSecondsFlow: StateFlow<Long>? = null,
    exoPlayer: ExoPlayer?,
    reduceAnimations: Boolean = false,
    useOriginalCoverAspect: Boolean = false,
    downloadConfig: DownloadConfig = DownloadConfig(),
    audioFolders: List<VaultFolderInfo> = emptyList(),
    videoFolders: List<VaultFolderInfo> = emptyList(),
    favoritePaths: Set<String> = emptySet(),
    playlists: List<UserPlaylistUi> = emptyList(),
    lyricsState: TrackLyricsUiState = TrackLyricsUiState(),
    onLoadLyrics: (PlayableTrack, Boolean) -> Unit = { _, _ -> },
    onRetryOnlineLyrics: (PlayableTrack) -> Unit = { onLoadLyrics(it, true) },
    onSearchLyricsCandidates: (PlayableTrack) -> Unit = {},
    onSelectLyricsCandidate: (PlayableTrack, LyricsCandidate) -> Unit = { _, _ -> },
    onSaveManualLyrics: (PlayableTrack, String) -> Unit = { _, _ -> },
    onSaveShiftedLyrics: (PlayableTrack, Long) -> Unit = { _, _ -> },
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
    onDownloadOnlineWithConfig: (PlayableTrack, DownloadConfig) -> Unit = { _, _ -> },
    onDownloadOnlineClip: (PlayableTrack, MediaMode, ClipRange) -> Unit = { _, _, _ -> },
    onTrimLocalTrack: (PlayableTrack, ClipRange, Boolean) -> Unit = { _, _, _ -> },
    onMoveLocalTrack: (PlayableTrack, String) -> Unit = { _, _ -> },
    onReplaceLocalTrackVersion: (PlayableTrack) -> Unit = {},
    onSaveEphemeralToVault: (PlayableTrack) -> Unit = {},
    onToggleFavorite: (String) -> Unit = {},
    onAddTrackToPlaylist: (Long, String) -> Unit = { _, _ -> },
    onCreatePlaylistWithTrack: (String, String) -> Unit = { _, _ -> },
    onCreateFolder: (MediaMode, String) -> Unit = { _, _ -> },
    onSetSleepTimerMinutes: (Int) -> Unit = {},
    onExtendSleepTimerMinutes: (Int) -> Unit = {},
    onSetSleepTimerEndOfTrack: () -> Unit = {},
    onCancelSleepTimer: () -> Unit = {},
    audioSessionId: Int = 0,
    onSetPlaybackSpeed: (Float) -> Unit = {},
    onSetEqualizerPreset: (AudioEqualizerPreset) -> Unit = {},
    onSetCrossfadeSeconds: (Int) -> Unit = {}
) {
    val track = playerState.currentTrack
    val visible = track != null && playerState.isExpanded
    var showQualitySheet by remember { mutableStateOf(false) }
    var showDownloadSheet by remember { mutableStateOf(false) }
    var showClipTrimmerSheet by remember { mutableStateOf(false) }
    var showOfflineOptionsSheet by remember { mutableStateOf(false) }
    var previewLoopRange by remember(track?.id) { mutableStateOf<Pair<Long, Long>?>(null) }
    var showAudioQueueSheet by remember { mutableStateOf(false) }
    var showSleepTimerSheet by remember { mutableStateOf(false) }
    var showAudioToolsSheet by remember { mutableStateOf(false) }
    var showVideoSpeedSheet by remember { mutableStateOf(false) }
    val anyModalOpen = showQualitySheet ||
        showDownloadSheet ||
        showClipTrimmerSheet ||
        showOfflineOptionsSheet ||
        showAudioQueueSheet ||
        showSleepTimerSheet ||
        showAudioToolsSheet ||
        showVideoSpeedSheet

    LaunchedEffect(showClipTrimmerSheet) {
        if (!showClipTrimmerSheet) {
            previewLoopRange = null
        }
    }

    if (visible) {
        BackHandler {
            when {
                showClipTrimmerSheet -> showClipTrimmerSheet = false
                showOfflineOptionsSheet -> showOfflineOptionsSheet = false
                showAudioToolsSheet -> showAudioToolsSheet = false
                showVideoSpeedSheet -> showVideoSpeedSheet = false
                showSleepTimerSheet -> showSleepTimerSheet = false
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
        enter = slideInVertically(
            animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)
        ) { it / 4 } + fadeIn(tween(200)),
        exit = slideOutVertically(
            animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)
        ) { it / 2 } + fadeOut(tween(190))
    ) {
        if (track != null) {
            if (track.isVideo) {
                YouTubeStyleVideoStage(
                    track = track,
                    playerState = playerState,
                    positionMsFlow = positionMsFlow,
                    sleepTimerRemainingSecondsFlow = sleepTimerRemainingSecondsFlow,
                    exoPlayer = exoPlayer,
                    isFullscreen = playerState.isFullscreenVideo,
                    attachVideoSurface = !showClipTrimmerSheet,
                    backgroundPaused = anyModalOpen || playerState.isFullscreenVideo,
                    reduceAnimations = reduceAnimations,
                    useOriginalCoverAspect = useOriginalCoverAspect,
                    onCollapse = onCollapse,
                    onClose = onClose,
                    onTogglePlayPause = onTogglePlayPause,
                    onSeekTo = onSeekTo,
                    onSeekBy = onSeekBy,
                    onNext = onNext,
                    onPrevious = onPrevious,
                    onToggleShuffle = onToggleShuffle,
                    onCycleRepeat = onCycleRepeat,
                    onJumpToQueuePosition = onJumpToQueuePosition,
                    onMoveQueueItem = onMoveQueueItem,
                    onToggleFullscreen = onToggleFullscreen,
                    onSwitchToAudioOnly = { onSwitchOnlineMode(true) },
                    onOpenQualitySheet = { showQualitySheet = true },
                    onOpenDownloadSheet = { showDownloadSheet = true },
                    onOpenClipTrimmer = { showClipTrimmerSheet = true },
                    onOpenOfflineOptions = { showOfflineOptionsSheet = true },
                    onOpenSleepTimerSheet = { showSleepTimerSheet = true },
                    onOpenSpeedSheet = { showVideoSpeedSheet = true },
                    onRetryStream = onRetryStream,
                    onPlayRelatedVideo = onPlayRelatedVideo
                )
            } else {
                AudioMusicPlayerStage(
                    track = track,
                    playerState = playerState,
                    positionMsFlow = positionMsFlow,
                    sleepTimerRemainingSecondsFlow = sleepTimerRemainingSecondsFlow,
                    isFavorite = track.isLocal && !track.isEphemeral && track.sourceUri in favoritePaths,
                    lyricsState = lyricsState,
                    onLoadLyrics = { allowOnline -> onLoadLyrics(track, allowOnline) },
                    onRetryOnlineLyrics = { onRetryOnlineLyrics(track) },
                    onSearchLyricsCandidates = { onSearchLyricsCandidates(track) },
                    onSelectLyricsCandidate = { candidate -> onSelectLyricsCandidate(track, candidate) },
                    onSaveManualLyrics = { raw -> onSaveManualLyrics(track, raw) },
                    onSaveShiftedLyrics = { offsetMs -> onSaveShiftedLyrics(track, offsetMs) },
                    backgroundPaused = anyModalOpen,
                    reduceAnimations = reduceAnimations,
                    useOriginalCoverAspect = useOriginalCoverAspect,
                    onCollapse = onCollapse,
                    onClose = onClose,
                    onTogglePlayPause = onTogglePlayPause,
                    onSeekTo = onSeekTo,
                    onSeekBy = onSeekBy,
                    onNext = onNext,
                    onPrevious = onPrevious,
                    onToggleShuffle = onToggleShuffle,
                    onCycleRepeat = onCycleRepeat,
                    onToggleFavorite = { onToggleFavorite(track.sourceUri) },
                    onOpenQueueSheet = { showAudioQueueSheet = true },
                    onOpenSleepTimerSheet = { showSleepTimerSheet = true },
                    onOpenAudioToolsSheet = { showAudioToolsSheet = true },
                    onOpenOfflineOptions = { showOfflineOptionsSheet = true },
                    onSwitchToVideo = { onSwitchOnlineMode(false) },
                    onOpenDownloadSheet = { showDownloadSheet = true },
                    onOpenClipTrimmer = { showClipTrimmerSheet = true },
                    onRetryStream = onRetryStream,
                    onPlayRelatedVideo = onPlayRelatedVideo
                )
            }
        }
    }

    // Hoja desplegable amplia con cola de reproducción de arrastre largo + apertura en pista actual
    if (showAudioQueueSheet && track != null && track.isLocal) {
        ModalBottomSheet(
            onDismissRequest = { showAudioQueueSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            val ordered = playerState.queueState.orderedTracks
            val initialQueueIdx = (playerState.queueState.orderPosition - 1).coerceAtLeast(0)
            val queueListState = rememberLazyListState(initialFirstVisibleItemIndex = initialQueueIdx)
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
                        text = stringResource(R.string.player_queue_title_count, ordered.size),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.player_queue_drag_hint),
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
                    itemsIndexed(
                        ordered,
                        key = { idx, item -> "${playerState.queueState.playOrder.getOrNull(idx) ?: idx}_${item.id}" }
                    ) { index, qTrack ->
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
                    text = stringResource(R.string.player_quality_title),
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
                                text = when {
                                    height >= 2160 -> stringResource(R.string.player_quality_label_4k, height)
                                    height >= 1440 -> stringResource(R.string.player_quality_label_qhd, height)
                                    height >= 1080 -> stringResource(R.string.player_quality_label_full_hd, height)
                                    height >= 720 -> stringResource(R.string.player_quality_label_hd, height)
                                    height >= 480 -> stringResource(R.string.player_quality_label_sd, height)
                                    else -> stringResource(R.string.player_quality_label_saver, height)
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (selected) {
                                Text(
                                    text = stringResource(R.string.player_status_active_f),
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
            onCreateFolder = onCreateFolder,
            onDismiss = { showDownloadSheet = false },
            onOpenClipTrimmer = {
                showDownloadSheet = false
                showClipTrimmerSheet = true
            },
            onConfirmDownload = { chosenConfig ->
                showDownloadSheet = false
                onDownloadOnlineWithConfig(track, chosenConfig)
            }
        )
    }

    // Estudio de clips en pantalla completa (online y local) sin ventanas encima del video
    if (showClipTrimmerSheet && track != null) {
        val trimmerPosMs = if (positionMsFlow != null) {
            positionMsFlow.collectAsStateWithLifecycle().value
        } else {
            playerState.positionMs
        }
        LaunchedEffect(trimmerPosMs, previewLoopRange) {
            val range = previewLoopRange ?: return@LaunchedEffect
            if (trimmerPosMs >= range.second) {
                onSeekTo(range.first)
            }
        }
        val durationSec = if (playerState.durationMs > 0L) {
            (playerState.durationMs / 1000L).coerceAtLeast(2L)
        } else {
            60L
        }
        ClipTrimmerBottomSheet(
            sourceTitle = track.title,
            initialDurationSeconds = durationSec,
            initialMode = if (track.isVideo) MediaMode.VIDEO else MediaMode.AUDIO,
            allowModeSwitch = !track.isLocal,
            showKeepOriginalToggle = track.isLocal,
            localFilePathForDurationProbe = if (track.isLocal) track.sourceUri else null,
            coverPath = track.thumbnailUrl,
            externalExoPlayer = exoPlayer,
            isSourceVideo = track.isVideo,
            currentPositionMs = trimmerPosMs,
            isPlayingExternal = playerState.isPlaying,
            isPreviewLooping = previewLoopRange != null,
            onSeekPreviewTo = onSeekTo,
            onTogglePlayPauseExternal = onTogglePlayPause,
            onTogglePreviewLoop = { startSec, endSec ->
                if (previewLoopRange != null) {
                    previewLoopRange = null
                } else {
                    val startMs = startSec * 1000L
                    val endMs = (endSec * 1000L).coerceAtLeast(startMs + 1000L)
                    previewLoopRange = startMs to endMs
                    onSeekTo(startMs)
                    if (!playerState.isPlaying) {
                        onTogglePlayPause()
                    }
                }
            },
            onDismiss = {
                previewLoopRange = null
                showClipTrimmerSheet = false
            },
            onConfirmClip = { mode, range, keepOriginal ->
                previewLoopRange = null
                showClipTrimmerSheet = false
                if (track.isLocal) {
                    onTrimLocalTrack(track, range, keepOriginal)
                } else {
                    onDownloadOnlineClip(track, mode, range)
                }
            }
        )
    }

    // Hoja de opciones de pista offline (Favoritas, Playlists, Recortar, Compartir, Mover, Detalles)
    if (showOfflineOptionsSheet && track != null && track.isLocal) {
        OfflineTrackOptionsSheet(
            track = track,
            durationMs = playerState.durationMs,
            isFavorite = track.sourceUri in favoritePaths,
            folders = if (track.isVideo) videoFolders else audioFolders,
            playlists = playlists,
            onDismiss = { showOfflineOptionsSheet = false },
            onToggleFavorite = { onToggleFavorite(track.sourceUri) },
            onAddToPlaylist = { playlistId ->
                showOfflineOptionsSheet = false
                onAddTrackToPlaylist(playlistId, track.sourceUri)
            },
            onCreatePlaylist = { name ->
                showOfflineOptionsSheet = false
                onCreatePlaylistWithTrack(name, track.sourceUri)
            },
            onOpenClipTrimmer = {
                showOfflineOptionsSheet = false
                showClipTrimmerSheet = true
            },
            onChangeVersion = {
                showOfflineOptionsSheet = false
                onReplaceLocalTrackVersion(track)
            },
            onMoveToFolder = { targetFolder ->
                showOfflineOptionsSheet = false
                onMoveLocalTrack(track, targetFolder)
            },
            onSaveEphemeralToVault = {
                showOfflineOptionsSheet = false
                onSaveEphemeralToVault(track)
            },
            onCreateFolder = { folderName ->
                onCreateFolder(if (track.isVideo) MediaMode.VIDEO else MediaMode.AUDIO, folderName)
            }
        )
    }

    // Hoja de temporizador de apagado automático con múltiples opciones
    if (showSleepTimerSheet && track != null) {
        SleepTimerBottomSheet(
            sleepTimer = playerState.sleepTimer,
            sleepTimerRemainingSecondsFlow = sleepTimerRemainingSecondsFlow,
            onDismiss = { showSleepTimerSheet = false },
            onSelectMinutes = { mins ->
                showSleepTimerSheet = false
                onSetSleepTimerMinutes(mins)
            },
            onExtendMinutes = { mins ->
                onExtendSleepTimerMinutes(mins)
            },
            onSelectEndOfTrack = {
                showSleepTimerSheet = false
                onSetSleepTimerEndOfTrack()
            },
            onCancelTimer = {
                showSleepTimerSheet = false
                onCancelSleepTimer()
            }
        )
    }

    // Panel completo de Audio: velocidad, ecualizador nativo y transición suave (crossfade)
    if (showAudioToolsSheet && track != null) {
        AudioToolsBottomSheet(
            playbackSpeed = playerState.playbackSpeed,
            equalizerPreset = playerState.equalizerPreset,
            crossfadeSeconds = playerState.crossfadeSeconds,
            audioSessionId = audioSessionId,
            onDismiss = { showAudioToolsSheet = false },
            onSelectSpeed = onSetPlaybackSpeed,
            onSelectEqualizerPreset = onSetEqualizerPreset,
            onSelectCrossfadeSeconds = onSetCrossfadeSeconds
        )
    }

    // Selector rápido de velocidad de reproducción para modo Video
    if (showVideoSpeedSheet && track != null) {
        VideoSpeedBottomSheet(
            playbackSpeed = playerState.playbackSpeed,
            onDismiss = { showVideoSpeedSheet = false },
            onSelectSpeed = { speed ->
                onSetPlaybackSpeed(speed)
                showVideoSpeedSheet = false
            }
        )
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun YouTubeStyleVideoStage(
    track: PlayableTrack,
    playerState: PlayerUiState,
    positionMsFlow: StateFlow<Long>?,
    sleepTimerRemainingSecondsFlow: StateFlow<Long>?,
    exoPlayer: ExoPlayer?,
    isFullscreen: Boolean,
    attachVideoSurface: Boolean,
    backgroundPaused: Boolean,
    reduceAnimations: Boolean,
    useOriginalCoverAspect: Boolean = false,
    onCollapse: () -> Unit,
    onClose: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onNext: () -> Unit = {},
    onPrevious: () -> Unit = {},
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onJumpToQueuePosition: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onToggleFullscreen: (Boolean) -> Unit,
    onSwitchToAudioOnly: () -> Unit,
    onOpenQualitySheet: () -> Unit,
    onOpenDownloadSheet: () -> Unit,
    onOpenClipTrimmer: () -> Unit,
    onOpenOfflineOptions: () -> Unit,
    onOpenSleepTimerSheet: () -> Unit,
    onOpenSpeedSheet: () -> Unit,
    onRetryStream: () -> Unit,
    onPlayRelatedVideo: (SearchResult) -> Unit
) {
    val density = LocalDensity.current
    val collapseDragThresholdPx = with(density) { 96.dp.toPx() }
    val enterFullscreenDragThresholdPx = with(density) { 64.dp.toPx() }
    val exitFullscreenDragThresholdPx = with(density) { 78.dp.toPx() }

    var controlsVisible by remember(track.id) { mutableStateOf(true) }
    var dragging by remember(track.id) { mutableStateOf(false) }
    var zoomToFill by remember(track.id) { mutableStateOf(false) }
    var videoBoxSize by remember { mutableStateOf(IntSize.Zero) }
    var videoDragDownY by remember(track.id) { mutableFloatStateOf(0f) }

    // Estado separado de visibilidad vs dirección/segundos para evitar cualquier flash en dirección opuesta al desaparecer
    var seekOverlayVisible by remember(track.id) { mutableStateOf(false) }
    var seekOverlayDirection by remember(track.id) { mutableIntStateOf(0) }
    var seekOverlaySeconds by remember(track.id) { mutableIntStateOf(0) }
    var seekOverlayPulse by remember(track.id) { mutableIntStateOf(0) }

    val latestIsFullscreen by rememberUpdatedState(isFullscreen)
    val latestOnCollapse by rememberUpdatedState(onCollapse)
    val latestOnToggleFullscreen by rememberUpdatedState(onToggleFullscreen)
    val latestCanFullscreen by rememberUpdatedState(!playerState.isResolvingStream && exoPlayer != null)

    val fullscreenProgress by animateFloatAsState(
        targetValue = if (isFullscreen) 1f else 0f,
        animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
        label = "videoFullscreenProgress"
    )
    val animatedDragDownY by animateFloatAsState(
        targetValue = videoDragDownY,
        animationSpec = spring(dampingRatio = 0.84f, stiffness = Spring.StiffnessMediumLow),
        label = "videoDismissY"
    )

    LaunchedEffect(controlsVisible, playerState.isPlaying, dragging, isFullscreen) {
        if (controlsVisible && playerState.isPlaying && !dragging) {
            delay(3_200L)
            controlsVisible = false
        }
    }

    LaunchedEffect(seekOverlayPulse) {
        if (seekOverlayPulse > 0) {
            delay(750L)
            seekOverlayVisible = false
        }
    }

    val duration = playerState.durationMs.coerceAtLeast(1L)
    val stageAspect = if (playerState.isVerticalVideo) 1.1f else (16f / 9f)
    val statusTopPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val animatedTopInset = lerpDp(statusTopPadding, 0.dp, fullscreenProgress)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .graphicsLayer {
                val dragOffset = animatedDragDownY.coerceAtLeast(0f)
                translationY = if (isFullscreen) dragOffset * 0.35f else dragOffset
                val dragScale = 1f - (dragOffset / 2_800f).coerceIn(0f, 0.06f)
                scaleX = dragScale
                scaleY = dragScale
            }
    ) {
        val availableHeightForNormal = (maxHeight - statusTopPadding).coerceAtLeast(220.dp)
        val normalVideoHeight = (maxWidth / stageAspect).coerceAtMost(availableHeightForNormal * 0.62f)
        val currentVideoHeight = lerpDp(normalVideoHeight, maxHeight, fullscreenProgress)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            if (animatedTopInset > 0.dp) {
                Spacer(modifier = Modifier.height(animatedTopInset))
            }

            // Lienzo único persistente con TextureView: anima suavemente entre modo normal y pantalla completa
            // sin recrear PlayerView ni generar frames negros, y admite doble toque lateral y deslizamiento para minimizar.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(currentVideoHeight)
                    .background(Color.Black)
                    .onSizeChanged { videoBoxSize = it }
                    .pointerInput(track.id, playerState.isResolvingStream) {
                        detectTapGestures(
                            onTap = { controlsVisible = !controlsVisible },
                            onDoubleTap = { offset ->
                                if (playerState.isResolvingStream) return@detectTapGestures
                                val width = videoBoxSize.width.toFloat().coerceAtLeast(1f)
                                val zone = offset.x / width
                                when {
                                    zone < 0.38f -> {
                                        onSeekBy(-10_000L)
                                        seekOverlaySeconds = if (seekOverlayVisible && seekOverlayDirection == -1) {
                                            seekOverlaySeconds + 10
                                        } else {
                                            10
                                        }
                                        seekOverlayDirection = -1
                                        seekOverlayVisible = true
                                        seekOverlayPulse += 1
                                    }
                                    zone > 0.62f -> {
                                        onSeekBy(10_000L)
                                        seekOverlaySeconds = if (seekOverlayVisible && seekOverlayDirection == 1) {
                                            seekOverlaySeconds + 10
                                        } else {
                                            10
                                        }
                                        seekOverlayDirection = 1
                                        seekOverlayVisible = true
                                        seekOverlayPulse += 1
                                    }
                                    else -> onTogglePlayPause()
                                }
                            }
                        )
                    }
                    .pointerInput(track.id) {
                        detectVerticalDragGestures(
                            onDragEnd = {
                                if (latestIsFullscreen) {
                                    if (videoDragDownY >= exitFullscreenDragThresholdPx) {
                                        latestOnToggleFullscreen(false)
                                    }
                                } else {
                                    when {
                                        videoDragDownY >= collapseDragThresholdPx -> latestOnCollapse()
                                        videoDragDownY <= -enterFullscreenDragThresholdPx && latestCanFullscreen -> {
                                            latestOnToggleFullscreen(true)
                                        }
                                    }
                                }
                                videoDragDownY = 0f
                            },
                            onDragCancel = { videoDragDownY = 0f },
                            onVerticalDrag = { _, dragAmount ->
                                videoDragDownY = (videoDragDownY + dragAmount)
                                    .coerceIn(-enterFullscreenDragThresholdPx * 1.6f, collapseDragThresholdPx * 2.2f)
                            }
                        )
                    }
            ) {
                if (!playerState.isResolvingStream && exoPlayer != null) {
                    val surfacePlayer = if (attachVideoSurface) exoPlayer else null
                    val useSurfaceView = playerState.isFullscreenVideo
                    key(useSurfaceView) {
                        AndroidView(
                            factory = { ctx ->
                                val layoutRes = if (useSurfaceView) {
                                    R.layout.ytdw_surface_player_view
                                } else {
                                    R.layout.ytdw_texture_player_view
                                }
                                val inflated = runCatching {
                                    LayoutInflater.from(ctx)
                                        .inflate(layoutRes, null, false) as? PlayerView
                                }.getOrNull()
                                (inflated ?: PlayerView(ctx)).apply {
                                    useController = false
                                    resizeMode = if (isFullscreen && zoomToFill) {
                                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                    } else {
                                        AspectRatioFrameLayout.RESIZE_MODE_FIT
                                    }
                                    keepScreenOn = playerState.isPlaying && track.isVideo
                                    player = surfacePlayer
                                }
                            },
                            update = { view ->
                                val reattached = view.player !== surfacePlayer && surfacePlayer != null
                                if (view.player !== surfacePlayer) view.player = surfacePlayer
                                val targetResizeMode = if (isFullscreen && zoomToFill) {
                                    AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                } else {
                                    AspectRatioFrameLayout.RESIZE_MODE_FIT
                                }
                                if (view.resizeMode != targetResizeMode) {
                                    view.resizeMode = targetResizeMode
                                }
                                view.keepScreenOn = playerState.isPlaying && track.isVideo
                                // Forzar render de fotograma clave al reenlazar estando en pausa para quitar shutter negro
                                if (reattached &&
                                    surfacePlayer.playbackState == Player.STATE_READY &&
                                    !surfacePlayer.isPlaying
                                ) {
                                    surfacePlayer.seekTo(surfacePlayer.currentPosition)
                                }
                            },
                            onRelease = { view ->
                                view.keepScreenOn = false
                                view.player = null
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                } else if (!track.thumbnailUrl.isNullOrBlank()) {
                    RemoteThumbnail(
                        thumbnailUrl = track.thumbnailUrl,
                        mode = MediaMode.VIDEO,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Capa de controles táctiles sobre el video (oculta el buffering transitorio durante doble toque)
                val showOverlay = if (seekOverlayVisible) {
                    controlsVisible
                } else {
                    controlsVisible || playerState.isResolvingStream || playerState.isBuffering || !playerState.isPlaying
                }
                androidx.compose.animation.AnimatedVisibility(
                    visible = showOverlay,
                    enter = fadeIn(tween(150)),
                    exit = fadeOut(tween(180)),
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.44f))
                            .then(
                                if (isFullscreen) {
                                    Modifier
                                        .statusBarsPadding()
                                        .navigationBarsPadding()
                                        .padding(horizontal = 16.dp, vertical = 10.dp)
                                } else {
                                    Modifier
                                }
                            )
                    ) {
                        // Barra superior sobre video: modo normal (Minimizar / Calidad / Opciones / Cerrar) o Pantalla completa
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.TopCenter)
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isFullscreen) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(start = 8.dp, end = 10.dp)
                                )
                            } else {
                                IconButton(onClick = onCollapse) {
                                    Icon(
                                        imageVector = Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = stringResource(R.string.player_cd_minimize),
                                        tint = Color.White,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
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
                                if (isFullscreen) {
                                    Surface(
                                        modifier = Modifier
                                            .clickable { zoomToFill = !zoomToFill }
                                            .padding(end = 4.dp),
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color.Black.copy(alpha = 0.55f),
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f))
                                    ) {
                                        Text(
                                            text = if (zoomToFill) {
                                                stringResource(R.string.player_video_resize_fill)
                                            } else {
                                                stringResource(R.string.player_video_resize_fit)
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                    IconButton(onClick = { onToggleFullscreen(false) }) {
                                        Icon(
                                            imageVector = Icons.Rounded.FullscreenExit,
                                            contentDescription = stringResource(R.string.player_cd_fullscreen_exit),
                                            tint = Color.White
                                        )
                                    }
                                } else {
                                    if (track.isLocal) {
                                        IconButton(onClick = onOpenOfflineOptions) {
                                            Icon(
                                                imageVector = Icons.Rounded.MoreVert,
                                                contentDescription = stringResource(R.string.player_cd_more_options),
                                                tint = Color.White
                                            )
                                        }
                                    }
                                    IconButton(onClick = onClose) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = stringResource(R.string.player_cd_close),
                                            tint = Color.White
                                        )
                                    }
                                }
                            }
                        }

                        // Controles centrales (-10s / Play-Pausa / +10s): se ocultan limpiamente durante el doble toque
                        // para evitar cualquier superposición de íconos duplicados.
                        androidx.compose.animation.AnimatedVisibility(
                            visible = !seekOverlayVisible,
                            enter = fadeIn(tween(140)),
                            exit = fadeOut(tween(90)),
                            modifier = Modifier.align(Alignment.Center)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(if (isFullscreen) 24.dp else 28.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isFullscreen && track.isLocal && playerState.queueState.tracks.size > 1) {
                                    IconButton(
                                        onClick = onPrevious,
                                        enabled = !playerState.isResolvingStream
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.SkipPrevious,
                                            contentDescription = stringResource(R.string.player_cd_previous),
                                            tint = Color.White,
                                            modifier = Modifier.size(34.dp)
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { onSeekBy(-10_000L) },
                                    enabled = !playerState.isResolvingStream
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Replay10,
                                        contentDescription = stringResource(R.string.player_cd_replay_10),
                                        tint = Color.White,
                                        modifier = Modifier.size(if (isFullscreen) 38.dp else 32.dp)
                                    )
                                }

                                Surface(
                                    shape = CircleShape,
                                    color = Color.Black.copy(alpha = 0.55f),
                                    modifier = Modifier
                                        .size(if (isFullscreen) 66.dp else 58.dp)
                                        .clickable(enabled = !playerState.isResolvingStream, onClick = onTogglePlayPause)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        if (playerState.isResolvingStream || playerState.isBuffering) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(26.dp),
                                                color = MaterialTheme.colorScheme.primary,
                                                strokeWidth = 3.dp
                                            )
                                        } else {
                                            Icon(
                                                imageVector = if (playerState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                                contentDescription = if (playerState.isPlaying) {
                                                    stringResource(R.string.player_cd_pause)
                                                } else {
                                                    stringResource(R.string.player_cd_play)
                                                },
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
                                        contentDescription = stringResource(R.string.player_cd_forward_10),
                                        tint = Color.White,
                                        modifier = Modifier.size(if (isFullscreen) 38.dp else 32.dp)
                                    )
                                }
                                if (isFullscreen && (playerState.queueState.hasNext || (!track.isLocal && playerState.relatedVideos.isNotEmpty()))) {
                                    IconButton(
                                        onClick = onNext,
                                        enabled = !playerState.isResolvingStream
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.SkipNext,
                                            contentDescription = stringResource(R.string.player_cd_next),
                                            tint = Color.White,
                                            modifier = Modifier.size(34.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Barra inferior sobre video: slider integrado en pantalla completa, o tiempo + botón expandir en normal
                        if (isFullscreen) {
                            VideoFullscreenSeekSection(
                                positionMsFlow = positionMsFlow,
                                fallbackPositionMs = playerState.positionMs,
                                durationMs = playerState.durationMs,
                                duration = duration,
                                enabled = !playerState.isResolvingStream && playerState.durationMs > 0L,
                                onDraggingChanged = { dragging = it },
                                onSeekTo = onSeekTo,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .align(Alignment.BottomCenter)
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .align(Alignment.BottomCenter)
                                    .padding(start = 12.dp, end = 4.dp, bottom = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                VideoInlineTimeLabel(
                                    positionMsFlow = positionMsFlow,
                                    fallbackPositionMs = playerState.positionMs,
                                    durationMs = playerState.durationMs
                                )
                                IconButton(
                                    onClick = { onToggleFullscreen(true) },
                                    enabled = !playerState.isResolvingStream && exoPlayer != null
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Fullscreen,
                                        contentDescription = stringResource(R.string.player_cd_fullscreen),
                                        tint = Color.White
                                    )
                                }
                            }
                        }
                    }
                }

                // Indicador de doble toque por encima del video sin solaparse con los botones centrales
                DoubleTapSeekOverlay(
                    visible = seekOverlayVisible,
                    direction = seekOverlayDirection,
                    accumulatedSeconds = seekOverlaySeconds,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Panel inferior (barra de progreso + detalles + cola/relacionados): se atenúa y colapsa suavemente en pantalla completa
            if (fullscreenProgress < 0.99f) {
                val lowerAlpha = (1f - fullscreenProgress * 1.45f).coerceIn(0f, 1f)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .navigationBarsPadding()
                        .graphicsLayer { alpha = lowerAlpha }
                ) {
                    VideoPortraitSeekSlider(
                        positionMsFlow = positionMsFlow,
                        fallbackPositionMs = playerState.positionMs,
                        duration = duration,
                        enabled = !playerState.isResolvingStream && playerState.durationMs > 0L,
                        onDraggingChanged = { dragging = it },
                        onSeekTo = onSeekTo
                    )

                    // Zona inferior desplazable con fondo OLED vivo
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
                        paused = backgroundPaused || isFullscreen,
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
                            stringResource(R.string.player_connecting_stream)
                        } else {
                            track.subtitle.ifBlank {
                                if (track.isLocal) stringResource(R.string.player_local_vault) else stringResource(R.string.player_source_youtube)
                            }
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
                                    Text(stringResource(R.string.common_action_retry))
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
                                label = stringResource(R.string.common_mode_audio_only),
                                icon = Icons.Rounded.Headphones,
                                onClick = onSwitchToAudioOnly
                            )
                            if (playerState.availableVideoQualities.isNotEmpty()) {
                                SubtlePlayerActionPill(
                                    label = stringResource(R.string.player_pill_quality, playerState.selectedVideoHeight),
                                    icon = Icons.Rounded.HighQuality,
                                    onClick = onOpenQualitySheet
                                )
                            }
                            SubtlePlayerActionPill(
                                label = stringResource(R.string.player_pill_download),
                                icon = Icons.Rounded.Download,
                                iconTint = MaterialTheme.colorScheme.primary,
                                onClick = onOpenDownloadSheet
                            )
                            SubtlePlayerActionPill(
                                label = stringResource(R.string.player_pill_trim_clip),
                                icon = Icons.Rounded.ContentCut,
                                onClick = onOpenClipTrimmer
                            )
                            SubtlePlayerActionPill(
                                label = sleepTimerCompactLabel(
                                    playerState.sleepTimer,
                                    sleepTimerRemainingSecondsFlow
                                ),
                                icon = Icons.Rounded.Bedtime,
                                iconTint = if (playerState.sleepTimer.isActive) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                onClick = onOpenSleepTimerSheet
                            )
                            SubtlePlayerActionPill(
                                label = stringResource(R.string.player_pill_speed, formatSpeedLabel(playerState.playbackSpeed)),
                                icon = Icons.Rounded.Speed,
                                iconTint = if (playerState.playbackSpeed != 1.0f) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                onClick = onOpenSpeedSheet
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
                        text = stringResource(R.string.player_up_next),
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
                                label = if (playerState.queueState.shuffleEnabled) {
                                    stringResource(R.string.player_pill_shuffle_on)
                                } else {
                                    stringResource(R.string.player_pill_shuffle_off)
                                },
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
                            RepeatMode.OFF -> stringResource(R.string.player_pill_repeat_off)
                            RepeatMode.ALL -> stringResource(R.string.player_pill_repeat_all)
                            RepeatMode.ONE -> stringResource(R.string.player_pill_repeat_one)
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
                        if (!track.isEphemeral) {
                            SubtlePlayerActionPill(
                                label = stringResource(R.string.player_pill_trim_clip),
                                icon = Icons.Rounded.ContentCut,
                                onClick = onOpenClipTrimmer
                            )
                        }
                        SubtlePlayerActionPill(
                            label = sleepTimerCompactLabel(
                                playerState.sleepTimer,
                                sleepTimerRemainingSecondsFlow
                            ),
                            icon = Icons.Rounded.Bedtime,
                            iconTint = if (playerState.sleepTimer.isActive) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            onClick = onOpenSleepTimerSheet
                        )
                        SubtlePlayerActionPill(
                            label = stringResource(R.string.player_pill_speed, formatSpeedLabel(playerState.playbackSpeed)),
                            icon = Icons.Rounded.Speed,
                            iconTint = if (playerState.playbackSpeed != 1.0f) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            onClick = onOpenSpeedSheet
                        )
                        SubtlePlayerActionPill(
                            label = stringResource(R.string.player_pill_options),
                            icon = Icons.Rounded.MoreVert,
                            onClick = onOpenOfflineOptions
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
                            text = stringResource(R.string.player_queue_title_count, orderedQueue.size),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (orderedQueue.size > 1) {
                            Text(
                                text = stringResource(R.string.player_queue_drag_hint),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                itemsIndexed(
                    orderedQueue,
                    key = { idx, item -> "${playerState.queueState.playOrder.getOrNull(idx) ?: idx}_${item.id}" }
                ) { index, qTrack ->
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
        }
    }
}

@Composable
private fun AudioMusicPlayerStage(
    track: PlayableTrack,
    playerState: PlayerUiState,
    positionMsFlow: StateFlow<Long>?,
    sleepTimerRemainingSecondsFlow: StateFlow<Long>?,
    isFavorite: Boolean,
    lyricsState: TrackLyricsUiState,
    onLoadLyrics: (Boolean) -> Unit,
    onRetryOnlineLyrics: () -> Unit,
    onSearchLyricsCandidates: () -> Unit,
    onSelectLyricsCandidate: (LyricsCandidate) -> Unit,
    onSaveManualLyrics: (String) -> Unit,
    onSaveShiftedLyrics: (Long) -> Unit = {},
    backgroundPaused: Boolean,
    reduceAnimations: Boolean,
    useOriginalCoverAspect: Boolean = false,
    onCollapse: () -> Unit,
    onClose: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenQueueSheet: () -> Unit,
    onOpenSleepTimerSheet: () -> Unit,
    onOpenAudioToolsSheet: () -> Unit,
    onOpenOfflineOptions: () -> Unit,
    onSwitchToVideo: () -> Unit,
    onOpenDownloadSheet: () -> Unit,
    onOpenClipTrimmer: () -> Unit,
    onRetryStream: () -> Unit,
    onPlayRelatedVideo: (SearchResult) -> Unit
) {
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val coverSwipeThresholdPx = with(density) { 72.dp.toPx() }
    val collapseDragThresholdPx = with(density) { 96.dp.toPx() }

    var coverAccent by remember(track.id) { mutableStateOf<Color?>(null) }
    var coverDragX by remember(track.id) { mutableFloatStateOf(0f) }
    var stageDragDownY by remember(track.id) { mutableFloatStateOf(0f) }
    var showLyricsView by remember { mutableStateOf(false) }
    var showEditLyricsDialog by remember(track.id) { mutableStateOf(false) }
    var editLyricsDraft by remember(track.id) { mutableStateOf("") }

    BackHandler(enabled = showLyricsView && !showEditLyricsDialog) {
        showLyricsView = false
    }

    LaunchedEffect(showLyricsView, track.id) {
        if (showLyricsView) {
            onLoadLyrics(true)
        }
    }

    val animatedCoverDragX by animateFloatAsState(
        targetValue = coverDragX,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
        label = "coverSwipeX"
    )
    val animatedStageDownY by animateFloatAsState(
        targetValue = stageDragDownY,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow),
        label = "stageDismissY"
    )

    val hasPlaylistControls = track.isLocal && playerState.queueState.tracks.size > 1
    val canSwipeNext = playerState.queueState.hasNext || (!track.isLocal && playerState.relatedVideos.isNotEmpty())
    val latestCanNext by rememberUpdatedState(canSwipeNext)
    val latestIsLocal by rememberUpdatedState(track.isLocal)
    val latestOnNext by rememberUpdatedState(onNext)
    val latestOnPrev by rememberUpdatedState(onPrevious)
    val latestOnCollapse by rememberUpdatedState(onCollapse)
    val audioToolsActive = playerState.equalizerPreset != AudioEqualizerPreset.NORMAL ||
        playerState.playbackSpeed != 1.0f ||
        playerState.crossfadeSeconds > 0

    ReactiveOledBackground(
        selectedTabIndex = 1,
        isActivityActive = playerState.isPlaying,
        completionPulseCount = 0,
        reduceAnimations = reduceAnimations,
        paused = backgroundPaused,
        overrideAccent = coverAccent,
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                translationY = animatedStageDownY.coerceAtLeast(0f)
            }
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(track.id) {
                            detectVerticalDragGestures(
                                onDragEnd = {
                                    if (stageDragDownY >= collapseDragThresholdPx) {
                                        latestOnCollapse()
                                    }
                                    stageDragDownY = 0f
                                },
                                onDragCancel = { stageDragDownY = 0f },
                                onVerticalDrag = { _, dragAmount ->
                                    stageDragDownY = (stageDragDownY + dragAmount).coerceIn(0f, collapseDragThresholdPx * 2f)
                                }
                            )
                        },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onCollapse) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = stringResource(R.string.player_cd_minimize),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(30.dp)
                        )
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (track.isLocal) {
                                stringResource(R.string.player_stage_playing_vault)
                            } else {
                                stringResource(R.string.player_stage_online_audio)
                            },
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

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { showLyricsView = !showLyricsView }) {
                            Icon(
                                imageVector = Icons.Rounded.Lyrics,
                                contentDescription = if (showLyricsView) {
                                    stringResource(R.string.player_cd_show_cover)
                                } else {
                                    stringResource(R.string.player_cd_show_lyrics)
                                },
                                tint = if (showLyricsView) {
                                    coverAccent ?: MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        if (playerState.sleepTimer.isActive) {
                            Surface(
                                modifier = Modifier
                                    .padding(end = 4.dp)
                                    .clickable(onClick = onOpenSleepTimerSheet),
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Bedtime,
                                        contentDescription = stringResource(R.string.player_cd_sleep_timer),
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = when (playerState.sleepTimer.mode) {
                                            SleepTimerMode.END_OF_TRACK -> stringResource(R.string.player_sleep_chip_end)
                                            SleepTimerMode.COUNTDOWN -> formatEta(
                                                rememberLiveSleepSeconds(playerState.sleepTimer, sleepTimerRemainingSecondsFlow)
                                            )
                                            SleepTimerMode.OFF -> ""
                                        },
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        } else {
                            IconButton(onClick = onOpenSleepTimerSheet) {
                                Icon(
                                    imageVector = Icons.Rounded.Bedtime,
                                    contentDescription = stringResource(R.string.player_cd_sleep_timer),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        if (track.isLocal) {
                            IconButton(onClick = onOpenOfflineOptions) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = stringResource(R.string.player_cd_more_options),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        IconButton(onClick = onClose) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.player_cd_close),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Portada protagonista o vista inmersiva de Letras sincronizadas (.lrc / texto plano)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(vertical = 12.dp)
                        .pointerInput(track.id, showLyricsView) {
                            if (showLyricsView) return@pointerInput
                            detectHorizontalDragGestures(
                                onDragEnd = {
                                    when {
                                        coverDragX <= -coverSwipeThresholdPx && latestCanNext -> {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            latestOnNext()
                                        }
                                        coverDragX >= coverSwipeThresholdPx && latestIsLocal -> {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            latestOnPrev()
                                        }
                                    }
                                    coverDragX = 0f
                                },
                                onDragCancel = { coverDragX = 0f },
                                onHorizontalDrag = { _, dragAmount ->
                                    coverDragX = (coverDragX + dragAmount)
                                        .coerceIn(-coverSwipeThresholdPx * 1.65f, coverSwipeThresholdPx * 1.65f)
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (showLyricsView) {
                        ImmersiveLyricsStage(
                            lyricsState = lyricsState,
                            positionMsFlow = positionMsFlow,
                            fallbackPositionMs = playerState.positionMs,
                            accentColor = coverAccent ?: MaterialTheme.colorScheme.primary,
                            onSeekTo = onSeekTo,
                            onCloseLyrics = { showLyricsView = false },
                            onRetryOnline = onRetryOnlineLyrics,
                            onSearchCandidates = onSearchLyricsCandidates,
                            onSelectCandidate = onSelectLyricsCandidate,
                            onSaveOffsetMs = onSaveShiftedLyrics,
                            onEditLyrics = {
                                editLyricsDraft = lyricsState.loaded?.rawText.orEmpty()
                                showEditLyricsDialog = true
                            }
                        )
                    } else {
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
                            paused = backgroundPaused,
                            overrideAccent = coverAccent,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = 1.22f
                                    scaleY = 1.22f
                                }
                        )
                        Surface(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    translationX = animatedCoverDragX * 0.55f
                                    rotationZ = (animatedCoverDragX / 48f).coerceIn(-4.5f, 4.5f)
                                }
                                .clickable { showLyricsView = true },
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
                                if (track.isLocal && !track.isEphemeral) {
                                    LocalMediaThumbnail(
                                        filePath = track.sourceUri,
                                        mode = MediaMode.AUDIO,
                                        coverPath = track.thumbnailUrl,
                                        modifier = Modifier.fillMaxSize(),
                                        iconSizeDp = 76,
                                        preserveOriginalAspect = useOriginalCoverAspect,
                                        maxEdgePx = 640,
                                        onAccentExtracted = { coverAccent = it }
                                    )
                                } else if (!track.thumbnailUrl.isNullOrBlank()) {
                                    RemoteThumbnail(
                                        thumbnailUrl = track.thumbnailUrl,
                                        mode = MediaMode.AUDIO,
                                        modifier = Modifier.fillMaxSize(),
                                        preserveOriginalAspect = useOriginalCoverAspect,
                                        maxEdgePx = 640,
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
                }

                if (showEditLyricsDialog) {
                    AlertDialog(
                        onDismissRequest = { showEditLyricsDialog = false },
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        title = {
                            Text(
                                text = stringResource(R.string.player_lyrics_edit_title),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = stringResource(R.string.player_lyrics_edit_help),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                OutlinedTextField(
                                    value = editLyricsDraft,
                                    onValueChange = { editLyricsDraft = it },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(220.dp),
                                    placeholder = { Text(stringResource(R.string.player_lyrics_edit_placeholder)) }
                                )
                            }
                        },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    showEditLyricsDialog = false
                                    onSaveManualLyrics(editLyricsDraft)
                                }
                            ) {
                                Text(stringResource(R.string.common_action_save))
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showEditLyricsDialog = false }) {
                                Text(stringResource(R.string.common_action_cancel))
                            }
                        }
                    )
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
                            text = if (playerState.isResolvingStream) stringResource(R.string.player_connecting_audio) else track.subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Start,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (track.isLocal && !track.isEphemeral) {
                            IconButton(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleFavorite()
                                },
                                modifier = Modifier.size(38.dp)
                            ) {
                                Icon(
                                    imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                    contentDescription = if (isFavorite) {
                                        stringResource(R.string.player_cd_favorite_remove)
                                    } else {
                                        stringResource(R.string.player_cd_favorite_add)
                                    },
                                    tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                        Surface(
                            modifier = Modifier.clickable(onClick = onOpenAudioToolsSheet),
                            shape = CircleShape,
                            color = if (audioToolsActive) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f)
                            },
                            border = BorderStroke(
                                1.dp,
                                if (audioToolsActive) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                }
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.GraphicEq,
                                    contentDescription = stringResource(R.string.player_cd_eq_speed),
                                    tint = if (audioToolsActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(18.dp)
                                )
                                if (playerState.playbackSpeed != 1.0f) {
                                    Text(
                                        text = formatSpeedLabel(playerState.playbackSpeed),
                                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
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
                                        contentDescription = stringResource(R.string.player_cd_queue),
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
                }

                if (!track.isLocal) {
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SubtlePlayerActionPill(
                            label = stringResource(R.string.player_pill_watch_video),
                            icon = Icons.Rounded.VideoFile,
                            onClick = onSwitchToVideo
                        )
                        SubtlePlayerActionPill(
                            label = stringResource(R.string.player_pill_download),
                            icon = Icons.Rounded.Download,
                            iconTint = MaterialTheme.colorScheme.primary,
                            onClick = onOpenDownloadSheet
                        )
                        if (!track.isEphemeral) {
                            SubtlePlayerActionPill(
                                label = stringResource(R.string.player_pill_trim_clip),
                                icon = Icons.Rounded.ContentCut,
                                onClick = onOpenClipTrimmer
                            )
                        }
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
                            TextButton(onClick = onRetryStream) { Text(stringResource(R.string.common_action_retry)) }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                AudioSeekControls(
                    positionMsFlow = positionMsFlow,
                    fallbackPositionMs = playerState.positionMs,
                    durationMs = playerState.durationMs,
                    enabled = !playerState.isResolvingStream && playerState.durationMs > 0L,
                    onSeekTo = onSeekTo
                )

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
                                contentDescription = stringResource(R.string.player_cd_shuffle),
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
                                contentDescription = stringResource(R.string.player_cd_previous),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(38.dp)
                            )
                        }
                    } else {
                        IconButton(onClick = { onSeekBy(-10_000L) }) {
                            Icon(
                                imageVector = Icons.Rounded.Replay10,
                                contentDescription = stringResource(R.string.player_cd_replay_10),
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
                                    contentDescription = if (playerState.isPlaying) {
                                        stringResource(R.string.player_cd_pause)
                                    } else {
                                        stringResource(R.string.player_cd_play)
                                    },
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
                                contentDescription = stringResource(R.string.player_cd_next),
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
                                contentDescription = stringResource(R.string.player_cd_repeat),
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
                                contentDescription = stringResource(R.string.player_cd_forward_10),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                        if (playerState.relatedVideos.isNotEmpty()) {
                            IconButton(onClick = { onPlayRelatedVideo(playerState.relatedVideos.first()) }) {
                                Icon(
                                    imageVector = Icons.Rounded.SkipNext,
                                    contentDescription = stringResource(R.string.player_cd_next_related),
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
private fun DoubleTapSeekOverlay(
    visible: Boolean,
    direction: Int,
    accumulatedSeconds: Int,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible && direction != 0 && accumulatedSeconds > 0,
        enter = fadeIn(tween(110)),
        exit = fadeOut(tween(220)),
        modifier = modifier
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            val isBack = direction < 0
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color.Black.copy(alpha = 0.66f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                modifier = Modifier
                    .align(if (isBack) Alignment.CenterStart else Alignment.CenterEnd)
                    .padding(horizontal = 24.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (isBack) Icons.Rounded.Replay10 else Icons.Rounded.Forward10,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = if (isBack) {
                            stringResource(R.string.player_seek_back_seconds, accumulatedSeconds)
                        } else {
                            stringResource(R.string.player_seek_forward_seconds, accumulatedSeconds)
                        },
                        style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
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
                        color = if (item.isLive) MaterialTheme.colorScheme.primary else Color.White,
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
    onCreateFolder: (MediaMode, String) -> Unit,
    onDismiss: () -> Unit,
    onOpenClipTrimmer: () -> Unit,
    onConfirmDownload: (DownloadConfig) -> Unit
) {
    var localConfig by remember(track.id) { mutableStateOf(initialConfig) }
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var createdLocalFolders by remember(track.id) { mutableStateOf<List<Pair<MediaMode, String>>>(emptyList()) }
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
                text = stringResource(R.string.player_download_sheet_title),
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

            MediaModeSegmentedSwitch(
                selectedMode = localConfig.mode,
                onSelectMode = { chosen ->
                    localConfig = localConfig.copy(mode = chosen, customFolder = null)
                }
            )

            if (localConfig.mode == MediaMode.AUDIO) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.player_download_format), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                    ChipRow(
                        items = AudioFormat.entries,
                        selected = localConfig.audioFormat,
                        labelOf = { it.extension.uppercase() },
                        onSelect = { localConfig = localConfig.copy(audioFormat = it) }
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.player_download_audio_quality), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                    ChipRow(
                        items = AudioBitrate.entries,
                        selected = localConfig.audioBitrate,
                        labelOf = { "${it.kbps} kbps" },
                        onSelect = { localConfig = localConfig.copy(audioBitrate = it) }
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.player_download_resolution), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                    val maxQualityLabel = stringResource(R.string.common_quality_max)
                    ChipRow(
                        items = VideoQuality.entries,
                        selected = localConfig.videoQuality,
                        labelOf = { q -> q.maxHeight?.let { "${it}p" } ?: maxQualityLabel },
                        onSelect = { localConfig = localConfig.copy(videoQuality = it) }
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.secondary)
                        Text(stringResource(R.string.player_download_folder), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                    }
                    TextButton(onClick = { showCreateFolderDialog = !showCreateFolderDialog }) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(
                            if (showCreateFolderDialog) {
                                stringResource(R.string.common_action_close)
                            } else {
                                stringResource(R.string.player_action_new_feminine)
                            }
                        )
                    }
                }
                AnimatedVisibility(visible = showCreateFolderDialog) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = newFolderName,
                            onValueChange = { newFolderName = it },
                            singleLine = true,
                            placeholder = { Text(stringResource(R.string.player_download_new_folder_hint)) },
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalButton(
                            onClick = {
                                val trimmed = newFolderName.trim()
                                if (trimmed.isNotEmpty()) {
                                    onCreateFolder(localConfig.mode, trimmed)
                                    createdLocalFolders = createdLocalFolders + (localConfig.mode to trimmed)
                                    localConfig = localConfig.copy(customFolder = trimmed)
                                    newFolderName = ""
                                    showCreateFolderDialog = false
                                }
                            },
                            enabled = newFolderName.trim().isNotEmpty()
                        ) {
                            Text(stringResource(R.string.common_action_create))
                        }
                    }
                }
                val extraForMode = createdLocalFolders.filter { it.first == localConfig.mode }.map { it.second }
                val folderOptions = remember(foldersForMode, extraForMode) {
                    (listOf<String?>(null) + (foldersForMode.map { it.name } + extraForMode).distinct())
                }
                val autoLabel = stringResource(R.string.common_mode_auto)
                ChipRow(
                    items = folderOptions,
                    selected = localConfig.customFolder,
                    labelOf = { it ?: autoLabel },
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
                Text(stringResource(R.string.player_download_now))
            }

            OutlinedButton(
                onClick = onOpenClipTrimmer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.ContentCut, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.player_download_clip_only))
            }
        }
    }
}

/**
 * Aura rítmica adaptable + anillo pulsante y motas orbitales alrededor de la carátula en reproducción.
 * Usa un reloj ligero en fase de dibujo (~30 FPS) para cero recomposiciones y bajo consumo energético,
 * y se detiene por completo al pausar, al abrir un diálogo modal o si "Reducir animaciones" está activo.
 */
@Composable
private fun RhythmicAudioAura(
    isPlaying: Boolean,
    reduceAnimations: Boolean,
    paused: Boolean = false,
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
    val isUiVisible = rememberIsAppForegroundOrWindowVisible()
    val isPowerSave = rememberIsPowerSaveMode()
    val ambientFrameMs = rememberAmbientFrameDelayMs()
    val animate = isPlaying && !reduceAnimations && !paused && isUiVisible && !isPowerSave

    // Reloj de dibujo adaptado al panel (<= 30 FPS) leído exclusivamente dentro de Canvas (0 recomposiciones/s)
    val auraClockMs = remember { mutableLongStateOf(0L) }
    LaunchedEffect(animate, ambientFrameMs) {
        if (!animate) return@LaunchedEffect
        var lastTick = System.nanoTime()
        while (isActive) {
            delay(ambientFrameMs)
            val now = System.nanoTime()
            val dtMs = ((now - lastTick) / 1_000_000L).coerceIn(1L, 120L)
            lastTick = now
            auraClockMs.longValue = (auraClockMs.longValue + dtMs) % 108_000L
        }
    }

    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val maxR = size.minDimension / 2f
        if (maxR <= 0f) return@Canvas

        val tMs = if (animate) auraClockMs.longValue else 0L
        val beatPhase = if (animate) {
            ((tMs % 1_350L) / 1_350f) * (2.0 * PI).toFloat()
        } else 0f
        val orbitPhase = if (animate) {
            ((tMs % 8_000L) / 8_000f) * (2.0 * PI).toFloat()
        } else 0f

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

            // 8 motas luminosas en órbita fluida alrededor de la carátula
            for (i in 0 until 8) {
                val angle = orbitPhase + (i * (2.0 * PI / 8.0)).toFloat()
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
                    contentDescription = stringResource(R.string.player_cd_drag_reorder),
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
                    text = if (isCurrent) stringResource(R.string.player_queue_now_playing, track.subtitle) else track.subtitle,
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
                                contentDescription = stringResource(R.string.player_cd_move_up),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    if (canMoveDown) {
                        IconButton(onClick = onMoveDown, modifier = Modifier.size(30.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = stringResource(R.string.player_cd_move_down),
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

@Composable
private fun rememberLiveSleepSeconds(
    sleepTimer: SleepTimerState,
    flow: StateFlow<Long>?
): Long {
    if (sleepTimer.mode != SleepTimerMode.COUNTDOWN || flow == null) {
        return sleepTimer.remainingSeconds
    }
    val live = flow.collectAsStateWithLifecycle().value
    return if (live > 0L) live else sleepTimer.remainingSeconds
}

@Composable
private fun sleepTimerCompactLabel(
    state: SleepTimerState,
    sleepTimerRemainingSecondsFlow: StateFlow<Long>? = null
): String = when (state.mode) {
    SleepTimerMode.OFF -> stringResource(R.string.player_sleep_compact_off)
    SleepTimerMode.END_OF_TRACK -> stringResource(R.string.player_sleep_compact_end)
    SleepTimerMode.COUNTDOWN -> stringResource(
        R.string.player_sleep_compact_countdown,
        formatEta(rememberLiveSleepSeconds(state, sleepTimerRemainingSecondsFlow))
    )
}

@Composable
private fun VideoFullscreenSeekSection(
    positionMsFlow: StateFlow<Long>?,
    fallbackPositionMs: Long,
    durationMs: Long,
    duration: Long,
    enabled: Boolean,
    onDraggingChanged: (Boolean) -> Unit,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val livePos = if (positionMsFlow != null) {
        positionMsFlow.collectAsStateWithLifecycle().value
    } else {
        fallbackPositionMs
    }
    var dragging by remember { mutableStateOf(false) }
    var dragPos by remember { mutableFloatStateOf(0f) }
    val sliderPos = if (dragging) dragPos else livePos.toFloat().coerceIn(0f, duration.toFloat())
    Column(modifier = modifier) {
        Slider(
            value = sliderPos,
            onValueChange = {
                if (!dragging) onDraggingChanged(true)
                dragging = true
                dragPos = it
            },
            onValueChangeFinished = {
                onSeekTo(dragPos.toLong())
                dragging = false
                onDraggingChanged(false)
            },
            valueRange = 0f..duration.toFloat(),
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = Color.White.copy(alpha = 0.25f)
            )
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = formatEta(sliderPos.toLong() / 1000L),
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                color = Color.White
            )
            Text(
                text = if (durationMs > 0L) formatEta(duration / 1000L) else "--:--",
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                color = Color.White.copy(alpha = 0.8f)
            )
        }
    }
}

@Composable
private fun VideoInlineTimeLabel(
    positionMsFlow: StateFlow<Long>?,
    fallbackPositionMs: Long,
    durationMs: Long
) {
    val livePos = if (positionMsFlow != null) {
        positionMsFlow.collectAsStateWithLifecycle().value
    } else {
        fallbackPositionMs
    }
    val durLabel = if (durationMs > 0L) formatEta(durationMs / 1000L) else "--:--"
    Text(
        text = "${formatEta(livePos.coerceAtLeast(0L) / 1000L)} / $durLabel",
        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
        color = Color.White
    )
}

@Composable
private fun VideoPortraitSeekSlider(
    positionMsFlow: StateFlow<Long>?,
    fallbackPositionMs: Long,
    duration: Long,
    enabled: Boolean,
    onDraggingChanged: (Boolean) -> Unit,
    onSeekTo: (Long) -> Unit
) {
    val livePos = if (positionMsFlow != null) {
        positionMsFlow.collectAsStateWithLifecycle().value
    } else {
        fallbackPositionMs
    }
    var dragging by remember { mutableStateOf(false) }
    var dragPos by remember { mutableFloatStateOf(0f) }
    val sliderPos = if (dragging) dragPos else livePos.toFloat().coerceIn(0f, duration.toFloat())
    Slider(
        value = sliderPos,
        onValueChange = {
            if (!dragging) onDraggingChanged(true)
            dragging = true
            dragPos = it
        },
        onValueChangeFinished = {
            onSeekTo(dragPos.toLong())
            dragging = false
            onDraggingChanged(false)
        },
        valueRange = 0f..duration.toFloat(),
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .height(26.dp)
            .padding(horizontal = 8.dp),
        colors = SliderDefaults.colors(
            thumbColor = MaterialTheme.colorScheme.primary,
            activeTrackColor = MaterialTheme.colorScheme.primary,
            inactiveTrackColor = Color.White.copy(alpha = 0.22f)
        )
    )
}

@Composable
private fun AudioSeekControls(
    positionMsFlow: StateFlow<Long>?,
    fallbackPositionMs: Long,
    durationMs: Long,
    enabled: Boolean,
    onSeekTo: (Long) -> Unit
) {
    val livePos = if (positionMsFlow != null) {
        positionMsFlow.collectAsStateWithLifecycle().value
    } else {
        fallbackPositionMs
    }
    val duration = durationMs.coerceAtLeast(1L)
    var dragging by remember { mutableStateOf(false) }
    var dragPos by remember { mutableFloatStateOf(0f) }
    val sliderPos = if (dragging) dragPos else livePos.toFloat().coerceIn(0f, duration.toFloat())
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
        enabled = enabled,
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
            text = if (durationMs > 0L) formatEta(durationMs / 1000L) else "--:--",
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SleepTimerBottomSheet(
    sleepTimer: SleepTimerState,
    sleepTimerRemainingSecondsFlow: StateFlow<Long>? = null,
    onDismiss: () -> Unit,
    onSelectMinutes: (Int) -> Unit,
    onExtendMinutes: (Int) -> Unit,
    onSelectEndOfTrack: () -> Unit,
    onCancelTimer: () -> Unit
) {
    var customMinutes by remember { mutableStateOf(20) }
    val presetsRow1 = listOf(5, 10, 15)
    val presetsRow2 = listOf(30, 45, 60)
    val liveSeconds = rememberLiveSleepSeconds(sleepTimer, sleepTimerRemainingSecondsFlow)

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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Bedtime,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.player_sleep_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = when (sleepTimer.mode) {
                            SleepTimerMode.OFF -> stringResource(R.string.player_sleep_status_off)
                            SleepTimerMode.END_OF_TRACK -> stringResource(R.string.player_sleep_status_end)
                            SleepTimerMode.COUNTDOWN -> stringResource(R.string.player_sleep_status_countdown, formatEta(liveSeconds))
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = if (sleepTimer.isActive) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }

            if (sleepTimer.isActive) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (sleepTimer.mode == SleepTimerMode.COUNTDOWN) {
                        FilledTonalButton(
                            onClick = { onExtendMinutes(5) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.player_sleep_extend_5))
                        }
                    }
                    FilledTonalButton(
                        onClick = onCancelTimer,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = StatusError.copy(alpha = 0.16f),
                            contentColor = StatusError
                        )
                    ) {
                        Icon(Icons.Rounded.TimerOff, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.player_sleep_disable))
                    }
                }
            }

            // Opción especial: Al finalizar esta pista
            val endSelected = sleepTimer.mode == SleepTimerMode.END_OF_TRACK
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onSelectEndOfTrack),
                shape = MaterialTheme.shapes.medium,
                color = if (endSelected) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
                border = BorderStroke(
                    1.dp,
                    if (endSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = stringResource(R.string.player_sleep_end_of_track),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (endSelected) {
                        Text(
                            text = stringResource(R.string.player_status_active_m),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // Presets rápidos de tiempo (5 a 60 minutos)
            for (row in listOf(presetsRow1, presetsRow2)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (mins in row) {
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onSelectMinutes(mins) },
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 13.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = stringResource(R.string.player_sleep_minutes, mins),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))

            // Duración personalizada (1 a 240 minutos)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.player_sleep_custom),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = { customMinutes = (customMinutes - 5).coerceAtLeast(1) },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(Icons.Rounded.Remove, contentDescription = stringResource(R.string.player_sleep_cd_minus_5))
                    }
                    Text(
                        text = stringResource(R.string.player_sleep_minutes, customMinutes),
                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    IconButton(
                        onClick = { customMinutes = (customMinutes + 5).coerceAtMost(240) },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.player_sleep_cd_plus_5))
                    }
                    Button(
                        onClick = { onSelectMinutes(customMinutes) },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Text(stringResource(R.string.player_sleep_enable))
                    }
                }
            }
        }
    }
}

private val PLAYBACK_SPEED_OPTIONS = listOf(0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
private val CROSSFADE_OPTIONS = listOf(0, 2, 4, 6, 8)

private fun formatSpeedLabel(speed: Float): String = when {
    speed == 1.0f -> "1x"
    speed == 2.0f -> "2x"
    speed == 1.5f -> "1.5x"
    else -> "${speed}x"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AudioToolsBottomSheet(
    playbackSpeed: Float,
    equalizerPreset: AudioEqualizerPreset,
    crossfadeSeconds: Int,
    audioSessionId: Int,
    onDismiss: () -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onSelectEqualizerPreset: (AudioEqualizerPreset) -> Unit,
    onSelectCrossfadeSeconds: (Int) -> Unit
) {
    val context = LocalContext.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            contentPadding = PaddingValues(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "audio_tools_header") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = stringResource(R.string.player_audio_tools_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            item(key = "audio_speed_section") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.player_playback_speed_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    ChipRow(
                        items = PLAYBACK_SPEED_OPTIONS,
                        selected = PLAYBACK_SPEED_OPTIONS.minByOrNull { kotlin.math.abs(it - playbackSpeed) } ?: 1.0f,
                        labelOf = { formatSpeedLabel(it) },
                        onSelect = onSelectSpeed
                    )
                }
            }

            item(key = "audio_crossfade_section") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.player_crossfade_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    val crossfadeOffLabel = stringResource(R.string.player_crossfade_off)
                    val crossfadeLabels = CROSSFADE_OPTIONS.associateWith { sec ->
                        if (sec == 0) crossfadeOffLabel else stringResource(R.string.player_crossfade_seconds, sec)
                    }
                    ChipRow(
                        items = CROSSFADE_OPTIONS,
                        selected = CROSSFADE_OPTIONS.minByOrNull { kotlin.math.abs(it - crossfadeSeconds) } ?: 0,
                        labelOf = { crossfadeLabels[it] ?: crossfadeOffLabel },
                        onSelect = onSelectCrossfadeSeconds
                    )
                }
            }

            item(key = "audio_eq_header") {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.player_eq_builtin_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    TextButton(
                        onClick = { openSystemAudioEqualizer(context, audioSessionId) }
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.player_eq_system))
                    }
                }
            }

            items(AudioEqualizerPreset.entries, key = { it.name }) { preset ->
                val selected = preset == equalizerPreset
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectEqualizerPreset(preset) },
                    shape = MaterialTheme.shapes.medium,
                    color = if (selected) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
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
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = preset.localizedLabel(),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = preset.localizedSubtitle(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (selected) {
                            Text(
                                text = stringResource(R.string.player_status_active_m),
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VideoSpeedBottomSheet(
    playbackSpeed: Float,
    onDismiss: () -> Unit,
    onSelectSpeed: (Float) -> Unit
) {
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
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.player_playback_speed_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(4.dp))
            for (speed in PLAYBACK_SPEED_OPTIONS) {
                val selected = kotlin.math.abs(speed - playbackSpeed) < 0.05f
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectSpeed(speed) },
                    shape = MaterialTheme.shapes.medium,
                    color = if (selected) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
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
                            text = if (speed == 1.0f) stringResource(R.string.player_speed_normal) else formatSpeedLabel(speed),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (selected) {
                            Text(
                                text = stringResource(R.string.player_status_active_f),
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

private fun openSystemAudioEqualizer(context: Context, audioSessionId: Int) {
    runCatching {
        val intent = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL).apply {
            if (audioSessionId > 0) {
                putExtra(AudioEffect.EXTRA_AUDIO_SESSION, audioSessionId)
            }
            putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
            putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }.onFailure {
        Toast.makeText(
            context,
            context.getString(R.string.player_eq_system_unavailable),
            Toast.LENGTH_SHORT
        ).show()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OfflineTrackOptionsSheet(
    track: PlayableTrack,
    durationMs: Long,
    isFavorite: Boolean,
    folders: List<VaultFolderInfo>,
    playlists: List<UserPlaylistUi>,
    onDismiss: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAddToPlaylist: (Long) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onOpenClipTrimmer: () -> Unit,
    onMoveToFolder: (String) -> Unit,
    onChangeVersion: () -> Unit = {},
    onSaveEphemeralToVault: () -> Unit = {},
    onCreateFolder: (String) -> Unit
) {
    val context = LocalContext.current
    var showPlaylistPicker by remember(track.id) { mutableStateOf(false) }
    var showCreatePlaylist by remember(track.id) { mutableStateOf(false) }
    var newPlaylistName by remember(track.id) { mutableStateOf("") }
    var showMovePicker by remember(track.id) { mutableStateOf(false) }
    var showCreateFolder by remember(track.id) { mutableStateOf(false) }
    var newFolderName by remember(track.id) { mutableStateOf("") }
    var createdFolders by remember(track.id) { mutableStateOf<List<String>>(emptyList()) }
    var showDetails by remember(track.id) { mutableStateOf(false) }
    val file = remember(track.sourceUri) { File(track.sourceUri) }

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
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = when {
                    track.isEphemeral -> stringResource(R.string.player_offline_external_subtitle)
                    !track.folderName.isNullOrBlank() -> stringResource(R.string.player_offline_current_folder, track.folderName!!)
                    else -> stringResource(R.string.player_local_vault)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 4.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
            )

            if (track.isEphemeral) {
                SheetActionRow(
                    title = stringResource(R.string.player_download_sheet_title),
                    subtitle = stringResource(R.string.player_offline_save_vault_subtitle),
                    icon = Icons.Rounded.Download,
                    tint = MaterialTheme.colorScheme.primary,
                    onClick = onSaveEphemeralToVault
                )
            } else {
                SheetActionRow(
                    title = if (isFavorite) {
                        stringResource(R.string.player_cd_favorite_remove)
                    } else {
                        stringResource(R.string.player_cd_favorite_add)
                    },
                    subtitle = stringResource(R.string.player_offline_favorite_subtitle),
                    icon = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    onClick = {
                        onToggleFavorite()
                        onDismiss()
                    }
                )

                SheetActionRow(
                    title = stringResource(R.string.player_offline_add_playlist),
                    subtitle = stringResource(R.string.player_offline_add_playlist_subtitle),
                    icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                    onClick = { showPlaylistPicker = !showPlaylistPicker }
                )

                AnimatedVisibility(visible = showPlaylistPicker) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.player_offline_pick_playlist),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                TextButton(onClick = { showCreatePlaylist = !showCreatePlaylist }) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Text(
                                        if (showCreatePlaylist) {
                                            stringResource(R.string.common_action_close)
                                        } else {
                                            stringResource(R.string.player_action_new_feminine)
                                        }
                                    )
                                }
                            }
                            AnimatedVisibility(visible = showCreatePlaylist) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = newPlaylistName,
                                        onValueChange = { newPlaylistName = it },
                                        singleLine = true,
                                        placeholder = { Text(stringResource(R.string.player_offline_playlist_name_hint)) },
                                        modifier = Modifier.weight(1f)
                                    )
                                    FilledTonalButton(
                                        onClick = {
                                            val trimmed = newPlaylistName.trim()
                                            if (trimmed.isNotEmpty()) {
                                                newPlaylistName = ""
                                                showCreatePlaylist = false
                                                onCreatePlaylist(trimmed)
                                            }
                                        },
                                        enabled = newPlaylistName.trim().isNotEmpty()
                                    ) {
                                        Text(stringResource(R.string.common_action_create))
                                    }
                                }
                            }
                            if (playlists.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.player_offline_empty_playlists),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                val favPlaylistName = stringResource(R.string.vault_favorites_playlist_name)
                                ChipRow<UserPlaylistUi?>(
                                    items = playlists,
                                    selected = null,
                                    labelOf = { pl ->
                                        if (pl?.isFavorites == true) favPlaylistName else pl?.name.orEmpty()
                                    },
                                    onSelect = { chosen -> if (chosen != null) onAddToPlaylist(chosen.id) }
                                )
                            }
                        }
                    }
                }

                if (!track.isVideo) {
                    SheetActionRow(
                        title = stringResource(R.string.player_offline_change_version),
                        subtitle = stringResource(R.string.player_offline_change_version_subtitle),
                        icon = Icons.Rounded.SwapHoriz,
                        tint = MaterialTheme.colorScheme.primary,
                        onClick = onChangeVersion
                    )
                }

                SheetActionRow(
                    title = stringResource(R.string.player_pill_trim_clip),
                    subtitle = stringResource(R.string.player_offline_trim_subtitle),
                    icon = Icons.Rounded.ContentCut,
                    onClick = onOpenClipTrimmer
                )
            }

            SheetActionRow(
                title = stringResource(R.string.player_offline_share),
                subtitle = stringResource(R.string.player_offline_share_subtitle),
                icon = Icons.Rounded.Share,
                onClick = {
                    onDismiss()
                    shareLocalPlayerTrack(context, track)
                }
            )

            if (!track.isEphemeral) {
                SheetActionRow(
                    title = stringResource(R.string.player_offline_move),
                    subtitle = track.folderName?.takeIf { it.isNotBlank() }?.let {
                        stringResource(R.string.player_offline_move_current, it)
                    } ?: stringResource(R.string.player_offline_move_pick_subtitle),
                    icon = Icons.AutoMirrored.Rounded.DriveFileMove,
                    onClick = { showMovePicker = !showMovePicker }
                )

                AnimatedVisibility(visible = showMovePicker) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.player_offline_move_select),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                TextButton(onClick = { showCreateFolder = !showCreateFolder }) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Text(
                                        if (showCreateFolder) {
                                            stringResource(R.string.common_action_close)
                                        } else {
                                            stringResource(R.string.player_action_new_feminine)
                                        }
                                    )
                                }
                            }
                            AnimatedVisibility(visible = showCreateFolder) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = newFolderName,
                                        onValueChange = { newFolderName = it },
                                        singleLine = true,
                                        placeholder = { Text(stringResource(R.string.player_download_new_folder_hint)) },
                                        modifier = Modifier.weight(1f)
                                    )
                                    FilledTonalButton(
                                        onClick = {
                                            val trimmed = newFolderName.trim()
                                            if (trimmed.isNotEmpty()) {
                                                onCreateFolder(trimmed)
                                                createdFolders = (createdFolders + trimmed).distinct()
                                                newFolderName = ""
                                                showCreateFolder = false
                                                onMoveToFolder(trimmed)
                                            }
                                        },
                                        enabled = newFolderName.trim().isNotEmpty()
                                    ) {
                                        Text(stringResource(R.string.common_action_move))
                                    }
                                }
                            }
                            val allFolders = remember(folders, createdFolders) {
                                (folders.map { it.name } + createdFolders)
                                    .distinct()
                                    .filter { it.isNotBlank() && it != track.folderName }
                            }
                            if (allFolders.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.player_offline_move_empty),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                ChipRow(
                                    items = allFolders,
                                    selected = "",
                                    labelOf = { it },
                                    onSelect = { target -> onMoveToFolder(target) }
                                )
                            }
                        }
                    }
                }
            }

            SheetActionRow(
                title = stringResource(R.string.player_offline_details),
                subtitle = if (track.isEphemeral) {
                    stringResource(R.string.player_offline_details_external_subtitle)
                } else {
                    stringResource(R.string.player_offline_details_local_subtitle)
                },
                icon = Icons.Rounded.Info,
                onClick = { showDetails = !showDetails }
            )

            AnimatedVisibility(visible = showDetails) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val rootLabel = stringResource(R.string.player_offline_folder_root)
                        val unavailableLabel = stringResource(R.string.player_offline_unavailable)
                        Text(
                            text = stringResource(
                                R.string.player_offline_detail_file,
                                if (track.isEphemeral) track.title else file.name.ifBlank { track.title }
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (track.isEphemeral) {
                                stringResource(R.string.player_offline_detail_origin_external)
                            } else {
                                stringResource(
                                    R.string.player_offline_detail_folder,
                                    track.folderName?.ifBlank { rootLabel } ?: rootLabel
                                )
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (!track.isEphemeral) {
                            Text(
                                text = stringResource(
                                    R.string.player_offline_detail_size,
                                    if (file.isFile) formatBytes(file.length()) else unavailableLabel
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = stringResource(
                                R.string.player_offline_detail_duration,
                                if (durationMs > 0L) formatEta(durationMs / 1000L) else unavailableLabel
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.player_offline_detail_location, track.sourceUri),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

private fun shareLocalPlayerTrack(context: Context, track: PlayableTrack) {
    runCatching {
        val (uri, mime) = if (track.isEphemeral || track.sourceUri.startsWith("content://")) {
            val parsed = Uri.parse(track.sourceUri)
            val resolvedMime = context.contentResolver.getType(parsed)
                ?: if (track.isVideo) "video/*" else "audio/*"
            parsed to resolvedMime
        } else {
            val file = File(track.sourceUri)
            if (!file.isFile) return
            val providerUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val ext = file.extension.lowercase()
            val resolvedMime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
                ?: if (track.isVideo) "video/*" else "audio/*"
            providerUri to resolvedMime
        }
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri(null, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, context.getString(R.string.player_share_file)))
    }.onFailure {
        Toast.makeText(context, context.getString(R.string.player_share_failed), Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun ImmersiveLyricsStage(
    lyricsState: TrackLyricsUiState,
    positionMsFlow: StateFlow<Long>?,
    fallbackPositionMs: Long,
    accentColor: Color,
    onSeekTo: (Long) -> Unit,
    onCloseLyrics: () -> Unit,
    onRetryOnline: () -> Unit,
    onSearchCandidates: () -> Unit,
    onSelectCandidate: (LyricsCandidate) -> Unit,
    onSaveOffsetMs: (Long) -> Unit = {},
    onEditLyrics: () -> Unit
) {
    val positionMs = if (positionMsFlow != null) {
        positionMsFlow.collectAsStateWithLifecycle().value
    } else {
        fallbackPositionMs
    }
    val loaded = lyricsState.loaded
    val listState = rememberLazyListState()
    var lastManualScrollElapsedMs by remember { mutableStateOf(0L) }
    var showCandidatePicker by remember(lyricsState.trackId) { mutableStateOf(false) }
    var showTimingPanel by remember(lyricsState.trackId, loaded?.rawText) { mutableStateOf(false) }
    // offsetMs negativo = la letra aparece antes; positivo = la letra aparece después
    var liveOffsetMs by remember(lyricsState.trackId, loaded?.rawText) { mutableLongStateOf(0L) }
    val effectivePosMs = (positionMs - liveOffsetMs).coerceAtLeast(0L)
    val activeIdx = remember(loaded, effectivePosMs) {
        val lines = loaded?.parsed?.syncedLines.orEmpty()
        if (lines.isEmpty()) -1 else LyricsParser.findActiveLineIndex(lines, effectivePosMs)
    }

    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) {
            lastManualScrollElapsedMs = android.os.SystemClock.elapsedRealtime()
        }
    }

    LaunchedEffect(activeIdx) {
        val recentlyScrolled = (android.os.SystemClock.elapsedRealtime() - lastManualScrollElapsedMs) < 3_000L
        if (activeIdx >= 0 && !listState.isScrollInProgress && !recentlyScrolled) {
            runCatching {
                listState.animateScrollToItem((activeIdx - 2).coerceAtLeast(0))
            }
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.28f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onCloseLyrics),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = when {
                        showCandidatePicker -> stringResource(R.string.player_lyrics_header_pick)
                        showTimingPanel -> stringResource(R.string.player_lyrics_header_sync)
                        else -> stringResource(
                            R.string.player_lyrics_header_default,
                            loaded?.sourceLabel ?: stringResource(R.string.player_lyrics_label)
                        )
                    },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = accentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (loaded != null && loaded.parsed.isSynced) {
                        IconButton(
                            onClick = {
                                showCandidatePicker = false
                                showTimingPanel = !showTimingPanel
                            },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = stringResource(R.string.player_lyrics_cd_sync),
                                tint = if (showTimingPanel || liveOffsetMs != 0L) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            val opening = !showCandidatePicker
                            showCandidatePicker = opening
                            if (opening) {
                                showTimingPanel = false
                                onSearchCandidates()
                            }
                        },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = stringResource(R.string.player_lyrics_cd_pick_other),
                            tint = if (showCandidatePicker) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            showCandidatePicker = false
                            showTimingPanel = false
                            liveOffsetMs = 0L
                            onRetryOnline()
                        },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.player_lyrics_cd_search),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onEditLyrics, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = stringResource(R.string.player_lyrics_cd_edit),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            when {
                showCandidatePicker -> {
                    when {
                        lyricsState.isSearchingCandidates -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(color = accentColor, strokeWidth = 2.5.dp)
                                    Text(
                                        text = stringResource(R.string.player_lyrics_searching_versions),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        lyricsState.candidates.isEmpty() -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.player_lyrics_no_candidates),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        OutlinedButton(onClick = { showCandidatePicker = false }) {
                                            Text(stringResource(R.string.common_action_back))
                                        }
                                        FilledTonalButton(onClick = onEditLyrics) {
                                            Text(stringResource(R.string.player_lyrics_paste))
                                        }
                                    }
                                }
                            }
                        }
                        else -> {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                contentPadding = PaddingValues(vertical = 6.dp)
                            ) {
                                items(lyricsState.candidates, key = { it.id }) { cand ->
                                    val durLabel = if (cand.durationSec > 0) {
                                        "%d:%02d".format(cand.durationSec / 60, cand.durationSec % 60)
                                    } else {
                                        null
                                    }
                                    val syncedLabel = stringResource(R.string.player_lyrics_type_synced)
                                    val plainLabel = stringResource(R.string.player_lyrics_type_plain)
                                    val subtitle = listOfNotNull(
                                        cand.artistName.takeIf { it.isNotBlank() },
                                        durLabel,
                                        if (cand.isSynced) syncedLabel else plainLabel
                                    ).joinToString(" • ")
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                showCandidatePicker = false
                                                onSelectCandidate(cand)
                                            }
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = cand.trackName,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = subtitle,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (cand.isSynced) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                lyricsState.isLoading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(color = accentColor, strokeWidth = 2.5.dp)
                            Text(
                                text = stringResource(R.string.player_lyrics_searching),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                loaded != null && loaded.parsed.isSynced -> {
                    val lines = loaded.parsed.syncedLines
                    Column(modifier = Modifier.fillMaxSize()) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(vertical = 20.dp)
                        ) {
                            itemsIndexed(lines, key = { idx, line -> "${idx}_${line.timestampMs}" }) { idx, line ->
                                val isActive = idx == activeIdx
                                val displayText = line.text.ifBlank { "•••" }
                                Text(
                                    text = displayText,
                                    style = if (isActive) {
                                        MaterialTheme.typography.titleLarge
                                    } else {
                                        MaterialTheme.typography.bodyLarge
                                    },
                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                    color = when {
                                        isActive -> accentColor
                                        idx < activeIdx -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onSeekTo((line.timestampMs + liveOffsetMs).coerceAtLeast(0L)) }
                                        .padding(horizontal = 4.dp, vertical = 2.dp)
                                )
                            }
                        }

                        AnimatedVisibility(visible = showTimingPanel) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
                                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.42f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 8.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    val secVal = liveOffsetMs / 1000.0
                                    val formattedSec = String.format(java.util.Locale.getDefault(), "%.1f", secVal)
                                    val directionHint = when {
                                        liveOffsetMs < 0L -> stringResource(R.string.player_lyrics_offset_earlier, formattedSec)
                                        liveOffsetMs > 0L -> stringResource(R.string.player_lyrics_offset_later, formattedSec)
                                        else -> stringResource(R.string.player_lyrics_offset_zero)
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = directionHint,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (liveOffsetMs != 0L) accentColor else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (liveOffsetMs != 0L) {
                                            TextButton(
                                                onClick = { liveOffsetMs = 0L },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                            ) {
                                                Text("0 s", style = MaterialTheme.typography.labelMedium)
                                            }
                                        }
                                    }

                                    Slider(
                                        value = (liveOffsetMs / 1000f).coerceIn(-10f, 10f),
                                        onValueChange = { rawSec ->
                                            val snappedTenths = (rawSec * 10f).toInt()
                                            liveOffsetMs = snappedTenths * 100L
                                        },
                                        valueRange = -10f..10f,
                                        colors = SliderDefaults.colors(
                                            thumbColor = accentColor,
                                            activeTrackColor = accentColor
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        listOf(
                                            -500L to stringResource(R.string.player_lyrics_step_minus_05),
                                            -100L to stringResource(R.string.player_lyrics_step_minus_01),
                                            100L to stringResource(R.string.player_lyrics_step_plus_01),
                                            500L to stringResource(R.string.player_lyrics_step_plus_05)
                                        ).forEach { (delta, lbl) ->
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .clickable {
                                                        liveOffsetMs = (liveOffsetMs + delta).coerceIn(-30_000L, 30_000L)
                                                    }
                                            ) {
                                                Text(
                                                    text = lbl,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    textAlign = TextAlign.Center,
                                                    modifier = Modifier.padding(vertical = 7.dp)
                                                )
                                            }
                                        }
                                        FilledTonalButton(
                                            onClick = {
                                                val toApply = liveOffsetMs
                                                if (toApply != 0L) {
                                                    onSaveOffsetMs(toApply)
                                                    liveOffsetMs = 0L
                                                }
                                                showTimingPanel = false
                                            },
                                            enabled = liveOffsetMs != 0L,
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                        ) {
                                            Text(stringResource(R.string.common_action_save), style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                loaded != null && loaded.parsed.plainText.isNotBlank() -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 10.dp)
                    ) {
                        Text(
                            text = loaded.parsed.plainText,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.92f),
                            lineHeight = 26.sp
                        )
                    }
                }
                else -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Text(
                                text = lyricsState.errorMessage ?: stringResource(R.string.player_lyrics_unavailable),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = {
                                    showCandidatePicker = true
                                    onSearchCandidates()
                                }) {
                                    Text(stringResource(R.string.player_lyrics_pick_version))
                                }
                                FilledTonalButton(onClick = onEditLyrics) {
                                    Text(stringResource(R.string.player_lyrics_paste))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
