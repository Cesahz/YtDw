package com.mediavault.app.player

import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.mediavault.app.MainActivity
import com.mediavault.app.MediaVaultApp
import com.mediavault.app.R
import com.mediavault.core.player.RepeatMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Servicio Media3 para reproducción en segundo plano y controles nativos en pantalla de bloqueo,
 * barra de estado e isla dinámica (Android 13-16).
 * Expone Reproducir/Pausar, Anterior, Siguiente, Aleatorio y Repetir sincronizados en tiempo real.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaSession: MediaSession? = null

    private fun buildSessionPlayer(
        controller: YtDwPlayerController,
        basePlayer: Player
    ): Player = object : ForwardingPlayer(basePlayer) {
        override fun getAvailableCommands(): Player.Commands {
            return super.getAvailableCommands().buildUpon()
                .add(COMMAND_PLAY_PAUSE)
                .add(COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)
                .add(COMMAND_SEEK_TO_NEXT)
                .add(COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                .add(COMMAND_SEEK_TO_PREVIOUS)
                .add(COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                .add(COMMAND_SET_SHUFFLE_MODE)
                .add(COMMAND_SET_REPEAT_MODE)
                .build()
        }

        override fun isCommandAvailable(command: Int): Boolean {
            return when (command) {
                COMMAND_PLAY_PAUSE,
                COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM,
                COMMAND_SEEK_TO_PREVIOUS,
                COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                COMMAND_SET_SHUFFLE_MODE,
                COMMAND_SET_REPEAT_MODE -> true
                COMMAND_SEEK_TO_NEXT,
                COMMAND_SEEK_TO_NEXT_MEDIA_ITEM -> controller.hasNextTrack()
                else -> super.isCommandAvailable(command)
            }
        }

        override fun play() {
            if (mediaItemCount == 0 && controller.uiState.value.currentTrack?.isLocal == true) {
                controller.togglePlayPause()
            } else {
                super.play()
            }
        }

        override fun hasNextMediaItem(): Boolean = controller.hasNextTrack()

        override fun hasPreviousMediaItem(): Boolean = true

        override fun getShuffleModeEnabled(): Boolean =
            controller.uiState.value.queueState.shuffleEnabled

        override fun setShuffleModeEnabled(shuffleModeEnabled: Boolean) {
            controller.setShuffleEnabled(shuffleModeEnabled)
        }

        override fun getRepeatMode(): Int = when (controller.uiState.value.queueState.repeatMode) {
            RepeatMode.OFF -> Player.REPEAT_MODE_OFF
            RepeatMode.ONE -> Player.REPEAT_MODE_ONE
            RepeatMode.ALL -> Player.REPEAT_MODE_ALL
        }

        override fun setRepeatMode(repeatMode: Int) {
            val mapped = when (repeatMode) {
                Player.REPEAT_MODE_ONE -> RepeatMode.ONE
                Player.REPEAT_MODE_ALL -> RepeatMode.ALL
                else -> RepeatMode.OFF
            }
            controller.setRepeatMode(mapped)
        }

        override fun seekToNext() {
            controller.next()
        }

        override fun seekToNextMediaItem() {
            controller.next()
        }

        override fun seekToPrevious() {
            controller.previous()
        }

        override fun seekToPreviousMediaItem() {
            controller.previous()
        }
    }

    override fun onCreate() {
        super.onCreate()
        val app = application as? MediaVaultApp ?: return
        val notificationProvider = DefaultMediaNotificationProvider(this).apply {
            setSmallIcon(R.drawable.ic_stat_ytdw)
        }
        setMediaNotificationProvider(notificationProvider)

        val controller = app.playerController
        val basePlayer = controller.getOrCreatePlayer()
        val sessionPlayer = buildSessionPlayer(controller, basePlayer)

        val sessionCallback = object : MediaSession.Callback {
            override fun onConnect(
                session: MediaSession,
                controllerInfo: MediaSession.ControllerInfo
            ): MediaSession.ConnectionResult {
                val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
                    .buildUpon()
                    .add(CMD_TOGGLE_SHUFFLE)
                    .add(CMD_CYCLE_REPEAT)
                    .build()
                val q = controller.uiState.value.queueState
                return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailableSessionCommands(sessionCommands)
                    .setMediaButtonPreferences(buildMediaButtons(q.shuffleEnabled, q.repeatMode))
                    .build()
            }

            override fun onCustomCommand(
                session: MediaSession,
                controllerInfo: MediaSession.ControllerInfo,
                customCommand: SessionCommand,
                args: Bundle
            ): ListenableFuture<SessionResult> {
                when (customCommand.customAction) {
                    ACTION_TOGGLE_SHUFFLE -> {
                        controller.toggleShuffle()
                        updateSessionButtons(session, controller)
                        return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                    }
                    ACTION_CYCLE_REPEAT -> {
                        controller.cycleRepeatMode()
                        updateSessionButtons(session, controller)
                        return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                    }
                }
                return super.onCustomCommand(session, controllerInfo, customCommand, args)
            }
        }

        val activityIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            activityIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val initialButtons = buildMediaButtons(
            shuffleEnabled = controller.uiState.value.queueState.shuffleEnabled,
            repeatMode = controller.uiState.value.queueState.repeatMode
        )

        val session = MediaSession.Builder(this, sessionPlayer)
            .setId("ytdw_media_session")
            .setSessionActivity(sessionActivity)
            .setCallback(sessionCallback)
            .setMediaButtonPreferences(initialButtons)
            .build()
        mediaSession = session
        addSession(session)

        // Reenlazar la MediaSession si YtDwPlayerController recrea ExoPlayer tras liberarlo en pausa
        serviceScope.launch {
            var currentWrapped: Player = basePlayer
            controller.activeExoPlayer.collect { latest ->
                if (latest != null && latest !== currentWrapped) {
                    currentWrapped = latest
                    mediaSession?.setPlayer(buildSessionPlayer(controller, latest))
                }
            }
        }

        // Mantener sincronizados los iconos de Aleatorio, Repetir e idioma entre app y pantalla de bloqueo
        serviceScope.launch {
            controller.uiState
                .map { it.queueState.shuffleEnabled to it.queueState.repeatMode }
                .distinctUntilChanged()
                .collect { (shuffleEnabled, repeatMode) ->
                    mediaSession?.setMediaButtonPreferences(buildMediaButtons(shuffleEnabled, repeatMode))
                }
        }
        serviceScope.launch {
            app.configRepo.appLanguageFlow.collect {
                val q = controller.uiState.value.queueState
                mediaSession?.setMediaButtonPreferences(buildMediaButtons(q.shuffleEnabled, q.repeatMode))
            }
        }

        if (basePlayer.mediaItemCount > 0) {
            onUpdateNotification(session, basePlayer.playWhenReady)
        }
    }

    private fun updateSessionButtons(session: MediaSession, controller: YtDwPlayerController) {
        val q = controller.uiState.value.queueState
        session.setMediaButtonPreferences(buildMediaButtons(q.shuffleEnabled, q.repeatMode))
    }

    private fun buildMediaButtons(
        shuffleEnabled: Boolean,
        repeatMode: RepeatMode
    ): List<CommandButton> {
        val loc = (application as? MediaVaultApp)?.localizedContext() ?: this
        val shuffleButton = CommandButton.Builder(
            if (shuffleEnabled) CommandButton.ICON_SHUFFLE_ON else CommandButton.ICON_SHUFFLE_OFF
        )
            .setDisplayName(
                if (shuffleEnabled) {
                    loc.getString(R.string.player_shuffle_on)
                } else {
                    loc.getString(R.string.player_shuffle_off)
                }
            )
            .setSessionCommand(CMD_TOGGLE_SHUFFLE)
            .setSlots(CommandButton.SLOT_OVERFLOW)
            .setEnabled(true)
            .build()

        val (repeatIcon, repeatLabel) = when (repeatMode) {
            RepeatMode.OFF -> CommandButton.ICON_REPEAT_OFF to loc.getString(R.string.player_repeat_off)
            RepeatMode.ALL -> CommandButton.ICON_REPEAT_ALL to loc.getString(R.string.player_repeat_all)
            RepeatMode.ONE -> CommandButton.ICON_REPEAT_ONE to loc.getString(R.string.player_repeat_one)
        }
        val repeatButton = CommandButton.Builder(repeatIcon)
            .setDisplayName(repeatLabel)
            .setSessionCommand(CMD_CYCLE_REPEAT)
            .setSlots(CommandButton.SLOT_OVERFLOW)
            .setEnabled(true)
            .build()

        return listOf(shuffleButton, repeatButton)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            (application as? MediaVaultApp)?.playerController?.releasePlayerPreservingPausedQueue()
            stopSelf()
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        mediaSession?.release()
        mediaSession = null
        super.onDestroy()
    }

    companion object {
        const val ACTION_TOGGLE_SHUFFLE = "com.mediavault.app.ACTION_TOGGLE_SHUFFLE"
        const val ACTION_CYCLE_REPEAT = "com.mediavault.app.ACTION_CYCLE_REPEAT"

        private val CMD_TOGGLE_SHUFFLE = SessionCommand(ACTION_TOGGLE_SHUFFLE, Bundle.EMPTY)
        private val CMD_CYCLE_REPEAT = SessionCommand(ACTION_CYCLE_REPEAT, Bundle.EMPTY)
    }
}
