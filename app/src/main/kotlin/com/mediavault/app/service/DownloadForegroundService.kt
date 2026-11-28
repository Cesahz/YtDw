package com.mediavault.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.mediavault.app.MainActivity
import com.mediavault.app.MediaVaultApp
import com.mediavault.core.queue.DownloadStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Servicio en primer plano para mantener descargas largas y listas de reproducción
 * activas en segundo plano sin interrupciones del sistema.
 */
class DownloadForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var collectorJob: kotlinx.coroutines.Job? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as MediaVaultApp

        if (intent?.action == ACTION_CANCEL_ALL) {
            app.queueEngine.tasks.value
                .filter { it.status == DownloadStatus.QUEUED || it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.POST_PROCESSING }
                .forEach { app.queueEngine.cancel(it.id) }
            collectorJob?.cancel()
            collectorJob = null
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        if (collectorJob?.isActive == true) {
            return START_NOT_STICKY
        }

        val initialNotif = buildNotification(
            title = "YtDw",
            subtitle = "Preparando descargas...",
            percent = -1
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, initialNotif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIFICATION_ID, initialNotif)
        }

        collectorJob = serviceScope.launch {
            app.queueEngine.tasks.collectLatest { tasks ->
                val active = tasks.filter {
                    it.status == DownloadStatus.QUEUED ||
                        it.status == DownloadStatus.DOWNLOADING ||
                        it.status == DownloadStatus.POST_PROCESSING
                }

                if (active.isEmpty()) {
                    collectorJob = null
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    return@collectLatest
                }

                val current = active.firstOrNull {
                    it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.POST_PROCESSING
                } ?: active.first()

                val title = current.title.ifBlank { "Descargando (${active.size} pendientes)" }
                val playlistTag = if (current.playlistIndex != null && current.playlistTotal != null) {
                    "[${current.playlistIndex}/${current.playlistTotal}] "
                } else {
                    ""
                }
                val subtitle = "$playlistTag${current.stageLabel} • ${current.speedLabel}".trim(' ', '•')
                val pct = current.progressPercent.toInt().coerceIn(0, 100)

                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.notify(NOTIFICATION_ID, buildNotification(title, subtitle, pct))
            }
        }

        return START_NOT_STICKY
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Descargas activas",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Progreso de descargas de audio y video"
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(title: String, subtitle: String, percent: Int): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val cancelIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, DownloadForegroundService::class.java).apply { action = ACTION_CANCEL_ALL },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)
            .setProgress(100, percent.coerceAtLeast(0), percent < 0)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Cancelar todo", cancelIntent)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "media_vault_downloads"
        private const val NOTIFICATION_ID = 4001
        const val ACTION_CANCEL_ALL = "com.mediavault.app.CANCEL_ALL"

        fun start(context: Context) {
            val intent = Intent(context, DownloadForegroundService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}
