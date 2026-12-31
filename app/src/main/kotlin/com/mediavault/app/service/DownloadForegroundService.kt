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
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import com.mediavault.app.MainActivity
import com.mediavault.app.MediaVaultApp
import com.mediavault.app.R
import com.mediavault.app.ui.components.formatEta
import com.mediavault.app.ui.components.formatTransferBytes
import com.mediavault.core.queue.DownloadStatus
import com.mediavault.core.queue.DownloadTask
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Servicio en primer plano para mantener descargas largas y listas de reproducción
 * activas en segundo plano con notificación fluida (MB reales, barra indeterminada
 * durante preparación/FFmpeg y avisos claros de error o finalización).
 */
class DownloadForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var collectorJob: kotlinx.coroutines.Job? = null
    private val trackedSessionIds = LinkedHashSet<String>()
    private var lastNotifyUptimeMs = 0L
    private var lastNotifyKey = ""
    @Volatile
    private var lastStartId = 0
    private var isPromotedForeground = false

    override fun onCreate() {
        super.onCreate()
        createChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as MediaVaultApp
        lastStartId = startId

        if (intent?.action == ACTION_CANCEL_ALL) {
            app.queueEngine.tasks.value
                .filter {
                    it.status == DownloadStatus.QUEUED ||
                        it.status == DownloadStatus.DOWNLOADING ||
                        it.status == DownloadStatus.POST_PROCESSING
                }
                .forEach { app.queueEngine.cancel(it.id) }
            trackedSessionIds.clear()
            collectorJob?.cancel()
            collectorJob = null
            promoteForegroundMinimal(app.localizedContext().getString(R.string.hq_svc_cancelling))
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf(lastStartId)
            return START_NOT_STICKY
        }

        if (collectorJob?.isActive == true) {
            if (!isPromotedForeground) {
                promoteForegroundMinimal(app.localizedContext().getString(R.string.hq_svc_connecting))
            }
            return START_NOT_STICKY
        }

        promoteForegroundMinimal(app.localizedContext().getString(R.string.hq_svc_connecting))

        collectorJob = serviceScope.launch {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            app.queueEngine.tasks.collectLatest { tasks ->
                val stopCandidateStartId = lastStartId
                val active = tasks.filter {
                    it.status == DownloadStatus.QUEUED ||
                        it.status == DownloadStatus.DOWNLOADING ||
                        it.status == DownloadStatus.POST_PROCESSING
                }
                active.forEach { trackedSessionIds.add(it.id) }

                if (active.isEmpty()) {
                    postSessionResultIfNeeded(nm, tasks)
                    trackedSessionIds.clear()
                    collectorJob = null
                    isPromotedForeground = false
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelfResult(stopCandidateStartId)
                    return@collectLatest
                }

                val current = active.firstOrNull {
                    it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.POST_PROCESSING
                } ?: active.first()

                val notifyKey = "${current.id}|${current.status}|${current.stageLabel}|${current.title}|${active.size}"
                val now = SystemClock.uptimeMillis()
                val phaseChanged = notifyKey != lastNotifyKey
                val throttleMs = currentNotifyThrottleMs()
                val elapsed = now - lastNotifyUptimeMs
                if (!phaseChanged && elapsed < throttleMs) {
                    delay(throttleMs - elapsed)
                }
                lastNotifyUptimeMs = SystemClock.uptimeMillis()
                lastNotifyKey = notifyKey

                val playlistTag = if (current.playlistIndex != null && current.playlistTotal != null) {
                    "[${current.playlistIndex}/${current.playlistTotal}] "
                } else {
                    ""
                }
                val loc = app.localizedContext()
                val title = playlistTag + current.title.ifBlank {
                    if (active.size > 1) {
                        loc.getString(R.string.hq_svc_downloading_multiple, active.size)
                    } else {
                        loc.getString(R.string.hq_svc_preparing)
                    }
                }

                val indeterminate = current.isIndeterminateProgress
                val pct = if (indeterminate) -1 else current.progressPercent.toInt().coerceIn(0, 100)
                val subtitle = buildProgressSubtitle(loc, current, indeterminate)
                val queuedCount = active.count { it.status == DownloadStatus.QUEUED }
                val subText = buildList {
                    if (!indeterminate) add(loc.getString(R.string.hq_svc_subtext_percent, pct))
                    if (queuedCount > 0) add(loc.getString(R.string.hq_svc_subtext_queued, queuedCount))
                }.joinToString(" • ").ifBlank { null }

                nm.notify(
                    NOTIFICATION_ID,
                    buildProgressNotification(
                        title = title,
                        subtitle = subtitle,
                        subText = subText,
                        percent = pct
                    )
                )
            }
        }

        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        collectorJob?.cancel()
        collectorJob = null
        trackedSessionIds.clear()
        isPromotedForeground = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        val loc = (application as? MediaVaultApp)?.localizedContext() ?: this
        val timeoutNotif = NotificationCompat.Builder(this, RESULT_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle("YtDw")
            .setContentText(loc.getString(R.string.hq_svc_err_detail_fallback))
            .setAutoCancel(true)
            .build()
        nm?.notify(RESULT_NOTIFICATION_ID, timeoutNotif)
        stopSelf(startId)
        super.onTimeout(startId, fgsType)
    }

    private fun promoteForegroundMinimal(subtitle: String) {
        val initialNotif = buildProgressNotification(
            title = "YtDw",
            subtitle = subtitle,
            subText = null,
            percent = -1
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, initialNotif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIFICATION_ID, initialNotif)
        }
        isPromotedForeground = true
    }

    private fun currentNotifyThrottleMs(): Long {
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        return if (pm == null || pm.isInteractive) {
            NOTIFY_THROTTLE_INTERACTIVE_MS
        } else {
            NOTIFY_THROTTLE_SCREEN_OFF_MS
        }
    }

    private fun buildProgressSubtitle(
        loc: Context,
        task: DownloadTask,
        indeterminate: Boolean
    ): String {
        if (indeterminate) {
            return task.stageLabel.ifBlank {
                when (task.status) {
                    DownloadStatus.POST_PROCESSING -> loc.getString(R.string.hq_svc_processing)
                    DownloadStatus.QUEUED -> loc.getString(R.string.hq_svc_queued)
                    else -> loc.getString(R.string.hq_svc_connecting)
                }
            }
        }
        val sizePart = formatTransferBytes(
            downloadedBytes = task.downloadedBytes,
            totalBytes = task.totalBytes,
            isEstimatedTotal = task.isEstimatedTotal
        )
        val speedPart = task.speedLabel.takeIf { it.isNotBlank() && it != "--" }
        val etaPart = task.etaSeconds?.let { formatEta(it) }
        return listOfNotNull(
            sizePart.takeIf { it.isNotBlank() },
            speedPart,
            etaPart
        ).joinToString(" • ").ifBlank { loc.getString(R.string.hq_svc_downloading) }
    }

    private fun postSessionResultIfNeeded(nm: NotificationManager, allTasks: List<DownloadTask>) {
        if (trackedSessionIds.isEmpty()) return
        val sessionTasks = allTasks.filter { it.id in trackedSessionIds }
        val failed = sessionTasks.filter { it.status == DownloadStatus.FAILED }
        val completed = sessionTasks.filter { it.status == DownloadStatus.COMPLETED }
        if (failed.isEmpty() && completed.isEmpty()) return

        val openIntent = PendingIntent.getActivity(
            this,
            2,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, RESULT_CHANNEL_ID)
            .setAutoCancel(true)
            .setContentIntent(openIntent)

        val loc = (application as MediaVaultApp).localizedContext()
        if (failed.isNotEmpty()) {
            val firstErr = failed.first()
            val title = if (completed.isNotEmpty()) {
                "${completed.size} ✓ • ${failed.size} !"
            } else if (failed.size == 1) {
                loc.getString(R.string.hq_svc_err_title_single)
            } else {
                loc.getString(R.string.hq_svc_err_title_multiple, failed.size)
            }
            val detail = buildString {
                if (firstErr.title.isNotBlank()) append("${firstErr.title}: ")
                append(firstErr.errorMessage ?: loc.getString(R.string.hq_svc_err_detail_fallback))
            }
            builder
                .setSmallIcon(android.R.drawable.stat_notify_error)
                .setContentTitle(title)
                .setContentText(detail)
                .setStyle(NotificationCompat.BigTextStyle().bigText(detail))
        } else {
            val title = if (completed.size == 1) {
                loc.getString(R.string.hq_svc_done_title_single)
            } else {
                loc.getString(R.string.hq_svc_done_title_multiple, completed.size)
            }
            val detail = if (completed.size == 1) {
                completed.first().title.ifBlank { loc.getString(R.string.hq_svc_done_detail_single) }
            } else {
                loc.getString(R.string.hq_svc_done_detail_multiple)
            }
            builder
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle(title)
                .setContentText(detail)
        }

        nm.notify(RESULT_NOTIFICATION_ID, builder.build())
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val loc = (application as MediaVaultApp).localizedContext()
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val progressChannel = NotificationChannel(
                CHANNEL_ID,
                loc.getString(R.string.hq_svc_channel_progress_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = loc.getString(R.string.hq_svc_channel_progress_desc)
            }
            val resultChannel = NotificationChannel(
                RESULT_CHANNEL_ID,
                loc.getString(R.string.hq_svc_channel_result_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = loc.getString(R.string.hq_svc_channel_result_desc)
            }
            nm.createNotificationChannel(progressChannel)
            nm.createNotificationChannel(resultChannel)
        }
    }

    private fun buildProgressNotification(
        title: String,
        subtitle: String,
        subText: String?,
        percent: Int
    ): Notification {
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

        val loc = (application as MediaVaultApp).localizedContext()
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setSubText(subText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(openIntent)
            .setProgress(100, percent.coerceAtLeast(0), percent < 0)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                loc.getString(R.string.hq_svc_action_cancel_all),
                cancelIntent
            )
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "media_vault_downloads"
        private const val RESULT_CHANNEL_ID = "media_vault_download_results"
        private const val NOTIFICATION_ID = 4001
        private const val RESULT_NOTIFICATION_ID = 4002
        private const val NOTIFY_THROTTLE_INTERACTIVE_MS = 900L
        private const val NOTIFY_THROTTLE_SCREEN_OFF_MS = 2_500L
        const val ACTION_CANCEL_ALL = "com.mediavault.app.CANCEL_ALL"

        fun start(context: Context) {
            val intent = Intent(context, DownloadForegroundService::class.java)
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }
        }
    }
}
