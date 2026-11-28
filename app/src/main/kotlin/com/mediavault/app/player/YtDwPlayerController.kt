package com.mediavault.app.player

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.mediavault.app.engine.AndroidEngineBridge
import com.mediavault.core.player.PlayableTrack
import com.mediavault.core.player.PlaybackQueueState
import com.mediavault.core.player.RepeatMode
import com.mediavault.core.search.SearchResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class PlayerUiState(
    val queueState: PlaybackQueueState = PlaybackQueueState(),
    val currentTrack: PlayableTrack? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isResolvingStream: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isExpanded: Boolean = false,
    val isFullscreenVideo: Boolean = false,
    val errorMessage: String? = null
) {
    val hasActiveTrack: Boolean get() = currentTrack != null
}

/**
 * Controlador unificado del reproductor nativo de YtDw (offline Bóveda + streaming en línea).
 * Gestiona ExoPlayer de forma perezosa y lo libera al cerrar el reproductor para garantizar
 * cero consumo de RAM y batería cuando no hay reproducción activa.
 */
class YtDwPlayerController(
    private val context: Context,
    private val engineBridge: AndroidEngineBridge
) {
    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var exoPlayer: ExoPlayer? = null
    private var progressJob: Job? = null
    private var resolveJob: Job? = null

    private val _activeExoPlayer = MutableStateFlow<ExoPlayer?>(null)
    val activeExoPlayer: StateFlow<ExoPlayer?> = _activeExoPlayer.asStateFlow()

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _uiState.value = _uiState.value.copy(isPlaying = isPlaying)
            if (isPlaying) startProgressTicker() else stopProgressTicker()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val player = exoPlayer
            val buffering = playbackState == Player.STATE_BUFFERING
            val dur = player?.duration?.takeIf { it > 0L } ?: _uiState.value.durationMs
            _uiState.value = _uiState.value.copy(
                isBuffering = buffering,
                durationMs = dur
            )
            if (playbackState == Player.STATE_ENDED) {
                handleTrackEnded()
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            stopProgressTicker()
            _uiState.value = _uiState.value.copy(
                isPlaying = false,
                isBuffering = false,
                errorMessage = "No se pudo reproducir el medio (${error.errorCodeName})"
            )
        }
    }

    fun getOrCreatePlayer(): ExoPlayer {
        exoPlayer?.let { return it }
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
        val created = ExoPlayer.Builder(context.applicationContext)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()
        created.addListener(playerListener)
        exoPlayer = created
        _activeExoPlayer.value = created
        return created
    }

    fun playOfflineQueue(
        tracks: List<PlayableTrack>,
        startIndex: Int = 0,
        shuffle: Boolean = false,
        expandPlayer: Boolean? = null
    ) {
        if (tracks.isEmpty()) return
        resolveJob?.cancel()
        val currentRepeat = _uiState.value.queueState.repeatMode
        val queue = PlaybackQueueState.fromTracks(
            tracks = tracks,
            startIndex = startIndex,
            shuffle = shuffle,
            repeatMode = currentRepeat
        )
        val track = queue.currentTrack ?: return
        val shouldExpand = expandPlayer ?: track.isVideo

        mainScope.launch {
            _uiState.value = _uiState.value.copy(
                queueState = queue,
                currentTrack = track,
                isResolvingStream = false,
                isBuffering = true,
                positionMs = 0L,
                durationMs = 0L,
                isExpanded = shouldExpand,
                isFullscreenVideo = false,
                errorMessage = null
            )
            startPlaybackForTrack(track)
        }
    }

    fun playOnlineSearchResult(result: SearchResult, audioOnly: Boolean = false) {
        resolveJob?.cancel()
        val placeholderTrack = PlayableTrack(
            id = "online_${result.videoId}_${if (audioOnly) "a" else "v"}",
            title = result.title,
            subtitle = "${result.channelName} • ${result.durationLabel}",
            sourceUri = "",
            isLocal = false,
            isVideo = !audioOnly,
            thumbnailUrl = result.thumbnailUrl,
            originalUrl = result.url,
            videoId = result.videoId
        )
        val queue = PlaybackQueueState.fromTracks(
            tracks = listOf(placeholderTrack),
            startIndex = 0,
            shuffle = false,
            repeatMode = _uiState.value.queueState.repeatMode
        )

        resolveJob = mainScope.launch {
            exoPlayer?.pause()
            stopProgressTicker()
            _uiState.value = _uiState.value.copy(
                queueState = queue,
                currentTrack = placeholderTrack,
                isPlaying = false,
                isBuffering = false,
                isResolvingStream = true,
                positionMs = 0L,
                durationMs = 0L,
                isExpanded = true,
                isFullscreenVideo = false,
                errorMessage = null
            )

            var useAudioOnly = audioOnly
            var streamUrl = withContext(Dispatchers.IO) {
                engineBridge.resolvePlayableStream(result.url, audioOnly = useAudioOnly)
            }
            if (streamUrl == null && !useAudioOnly) {
                useAudioOnly = true
                streamUrl = withContext(Dispatchers.IO) {
                    engineBridge.resolvePlayableStream(result.url, audioOnly = true)
                }
            }

            if (streamUrl == null) {
                _uiState.value = _uiState.value.copy(
                    isResolvingStream = false,
                    errorMessage = "No se pudo obtener el stream. Prueba actualizar yt-dlp o descargar el archivo."
                )
                return@launch
            }

            val resolvedTrack = placeholderTrack.copy(
                sourceUri = streamUrl,
                isVideo = !useAudioOnly
            )
            val resolvedQueue = PlaybackQueueState.fromTracks(
                tracks = listOf(resolvedTrack),
                startIndex = 0,
                shuffle = false,
                repeatMode = _uiState.value.queueState.repeatMode
            )
            _uiState.value = _uiState.value.copy(
                queueState = resolvedQueue,
                currentTrack = resolvedTrack,
                isResolvingStream = false,
                isBuffering = true,
                errorMessage = null
            )
            startPlaybackForTrack(resolvedTrack)
        }
    }

    fun switchOnlineStreamMode(audioOnly: Boolean) {
        val track = _uiState.value.currentTrack ?: return
        if (track.isLocal) return
        val url = track.originalUrl ?: return
        val videoId = track.videoId ?: return
        val result = SearchResult(
            videoId = videoId,
            title = track.title,
            channelName = track.subtitle.substringBefore(" • "),
            durationLabel = track.subtitle.substringAfter(" • ", ""),
            thumbnailUrl = track.thumbnailUrl.orEmpty(),
            url = url
        )
        playOnlineSearchResult(result, audioOnly = audioOnly)
    }

    fun togglePlayPause() {
        mainScope.launch {
            val player = exoPlayer ?: return@launch
            if (player.isPlaying) {
                player.pause()
            } else {
                if (player.playbackState == Player.STATE_ENDED) {
                    player.seekTo(0L)
                }
                ensureServiceStarted()
                player.play()
            }
        }
    }

    fun seekTo(positionMs: Long) {
        mainScope.launch {
            val player = exoPlayer ?: return@launch
            val safePos = positionMs.coerceAtLeast(0L)
            player.seekTo(safePos)
            _uiState.value = _uiState.value.copy(positionMs = safePos)
        }
    }

    fun next() {
        mainScope.launch {
            val current = _uiState.value.queueState
            val advanced = current.next(fromAutoComplete = false)
            if (advanced.orderPosition == current.orderPosition && current.tracks.size > 1) return@launch
            val nextTrack = advanced.currentTrack ?: return@launch
            _uiState.value = _uiState.value.copy(
                queueState = advanced,
                currentTrack = nextTrack,
                positionMs = 0L,
                durationMs = 0L,
                errorMessage = null
            )
            startPlaybackForTrack(nextTrack)
        }
    }

    fun previous() {
        mainScope.launch {
            val player = exoPlayer
            if (player != null && player.currentPosition > 3_500L) {
                player.seekTo(0L)
                _uiState.value = _uiState.value.copy(positionMs = 0L)
                return@launch
            }
            val current = _uiState.value.queueState
            val prev = current.previous()
            val prevTrack = prev.currentTrack ?: return@launch
            _uiState.value = _uiState.value.copy(
                queueState = prev,
                currentTrack = prevTrack,
                positionMs = 0L,
                durationMs = 0L,
                errorMessage = null
            )
            startPlaybackForTrack(prevTrack)
        }
    }

    fun toggleShuffle() {
        val nextQueue = _uiState.value.queueState.toggleShuffle()
        _uiState.value = _uiState.value.copy(queueState = nextQueue)
    }

    fun cycleRepeatMode() {
        val nextQueue = _uiState.value.queueState.cycleRepeatMode()
        _uiState.value = _uiState.value.copy(queueState = nextQueue)
    }

    fun setExpanded(expanded: Boolean) {
        _uiState.value = _uiState.value.copy(
            isExpanded = expanded,
            isFullscreenVideo = if (!expanded) false else _uiState.value.isFullscreenVideo
        )
    }

    fun setFullscreenVideo(fullscreen: Boolean) {
        _uiState.value = _uiState.value.copy(isFullscreenVideo = fullscreen)
    }

    fun stopAndClose() {
        resolveJob?.cancel()
        stopProgressTicker()
        mainScope.launch {
            runCatching {
                context.stopService(Intent(context, PlaybackService::class.java))
            }
            exoPlayer?.let { player ->
                player.removeListener(playerListener)
                player.stop()
                player.clearMediaItems()
                player.release()
            }
            exoPlayer = null
            _activeExoPlayer.value = null
            _uiState.value = PlayerUiState()
        }
    }

    private fun startPlaybackForTrack(track: PlayableTrack) {
        val player = getOrCreatePlayer()
        val uri = if (track.isLocal) {
            Uri.fromFile(File(track.sourceUri))
        } else {
            Uri.parse(track.sourceUri)
        }
        val metadata = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.subtitle)
            .apply {
                track.thumbnailUrl?.takeIf { it.isNotBlank() }?.let { setArtworkUri(Uri.parse(it)) }
            }
            .build()
        val mediaItem = MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(uri)
            .setMediaMetadata(metadata)
            .build()

        ensureServiceStarted()
        player.setMediaItem(mediaItem)
        player.prepare()
        player.playWhenReady = true
    }

    private fun handleTrackEnded() {
        val currentQueue = _uiState.value.queueState
        if (currentQueue.repeatMode == RepeatMode.ONE) {
            exoPlayer?.seekTo(0L)
            exoPlayer?.play()
            return
        }
        val nextQueue = currentQueue.next(fromAutoComplete = true)
        if (nextQueue.orderPosition != currentQueue.orderPosition) {
            val nextTrack = nextQueue.currentTrack ?: return
            _uiState.value = _uiState.value.copy(
                queueState = nextQueue,
                currentTrack = nextTrack,
                positionMs = 0L,
                durationMs = 0L,
                errorMessage = null
            )
            startPlaybackForTrack(nextTrack)
        } else {
            stopProgressTicker()
            _uiState.value = _uiState.value.copy(isPlaying = false)
        }
    }

    private fun ensureServiceStarted() {
        runCatching {
            context.startService(Intent(context, PlaybackService::class.java))
        }
    }

    private fun startProgressTicker() {
        if (progressJob?.isActive == true) return
        progressJob = mainScope.launch {
            while (isActive) {
                val player = exoPlayer ?: break
                val pos = player.currentPosition.coerceAtLeast(0L)
                val dur = player.duration.takeIf { it > 0L } ?: _uiState.value.durationMs
                _uiState.value = _uiState.value.copy(positionMs = pos, durationMs = dur)
                delay(500L)
            }
        }
    }

    private fun stopProgressTicker() {
        progressJob?.cancel()
        progressJob = null
    }
}
