/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.laras.data.unduh

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.text.format.Formatter
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.yasvara.laras.R
import org.yasvara.laras.UnduhActivity
import java.util.Locale

/**
 * Ephemeral foreground service that mirrors live `unduhd` download progress (HTTP & BitTorrent)
 * into a rich progress notification with speed, ETA, and Pause/Resume/Cancel controls.
 *
 * Zero idle RAM: runs only while tasks are active and calls [stopSelf] immediately once all
 * downloads complete, fail, or are canceled.
 */
class UnduhNotificationService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val notifications by lazy { getSystemService(NotificationManager::class.java) }
    private val repo by lazy { UnduhRepository(this) }
    private val prefs by lazy { getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }
    private var monitorJob: Job? = null

    private val activeSnapshot = LinkedHashMap<Long, UnduhTask>()
    private var lastProgressNotification: Notification? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE -> {
                val id = intent.getLongExtra(EXTRA_TASK_ID, 0L)
                if (id > 0L) scope.launch { repo.pause(id) }
                return START_NOT_STICKY
            }
            ACTION_RESUME -> {
                val id = intent.getLongExtra(EXTRA_TASK_ID, 0L)
                if (id > 0L) {
                    scope.launch {
                        repo.resume(id)
                    }
                    // Fall through to startForeground + monitorLoop so live progress resumes.
                } else {
                    return START_NOT_STICKY
                }
            }
            ACTION_CANCEL -> {
                val id = intent.getLongExtra(EXTRA_TASK_ID, 0L)
                if (id > 0L) {
                    scope.launch {
                        repo.cancel(id)
                        val (_, remaining) = repo.listLiveTasks()
                        if (remaining.none { it.isActive }) {
                            notifications.cancel(NOTIF_PROGRESS_ID)
                            isMonitoring = false
                            lastProgressNotification = null
                            stopForeground(STOP_FOREGROUND_REMOVE)
                            stopSelf()
                        }
                    }
                }
                return START_NOT_STICKY
            }
            ACTION_CLEAR_RESULTS -> {
                synchronized(recentResults) { recentResults.clear() }
                notifications.cancel(NOTIF_RESULT_ID)
                if (monitorJob?.isActive != true) stopSelf()
                return START_NOT_STICKY
            }
        }

        // Satisfy Android FGS startForeground() budget immediately without clobbering
        // an already-active progress notification back to "Starting download…".
        val initial = lastProgressNotification ?: buildStartingNotification()
        try {
            startForeground(
                NOTIF_PROGRESS_ID,
                initial,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
            isMonitoring = true
        } catch (e: Exception) {
            Log.w(TAG, "startForeground failed", e)
            isMonitoring = false
            stopSelf()
            return START_NOT_STICKY
        }

        if (monitorJob?.isActive != true) {
            monitorJob = scope.launch { monitorLoop() }
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        isMonitoring = false
        lastProgressNotification = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        isMonitoring = false
        lastProgressNotification = null
        monitorJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    private suspend fun CoroutineScope.monitorLoop() {
        var idleTicks = 0
        var sawAnyActive = false
        var lastRenderKey: String? = null

        while (isActive) {
            val (online, tasks) = repo.listLiveTasks()
            if (!online) {
                idleTicks++
                if (idleTicks >= if (sawAnyActive) 4 else 8) break
                delay(500L)
                continue
            }

            if (tasks.isNotEmpty()) {
                repo.recordTerminalTasks(tasks)
            }

            // Detect any task that transitioned to a terminal state since last notification.
            val lastNotifiedId = prefs.getLong(KEY_LAST_TERMINAL_ID, 0L)
            var maxNotifiedId = lastNotifiedId
            for (t in tasks) {
                if (!t.isActive) {
                    val alreadySeen = notifiedTerminal.contains(t.id)
                            || (t.id <= lastNotifiedId && !activeSnapshot.containsKey(t.id))
                    if (!alreadySeen && notifiedTerminal.add(t.id)) {
                        if (t.isCompleted) {
                            postConsolidatedResult(
                                line = buildDoneBody(t),
                                isError = false,
                            )
                        } else if (t.status == "failed") {
                            postConsolidatedResult(
                                line = "${t.displayName}: ${t.error.ifBlank { "Error" }}",
                                isError = true,
                            )
                        }
                        if (t.id > maxNotifiedId) maxNotifiedId = t.id
                    }
                    activeSnapshot.remove(t.id)
                }
            }
            if (maxNotifiedId > lastNotifiedId) {
                prefs.edit().putLong(KEY_LAST_TERMINAL_ID, maxNotifiedId).apply()
            }

            val active = tasks.filter { it.isActive }
            if (active.isNotEmpty()) {
                sawAnyActive = true
                idleTicks = 0
                active.forEach { activeSnapshot[it.id] = it }
                val anyRunning = active.any { it.isRunning }
                val renderKey = active.joinToString("|") {
                    "${it.id}:${it.status}:${it.downloaded}:${it.total}:${it.speedBps}:${it.activeWorkers}"
                }
                if (renderKey != lastRenderKey) {
                    val notif = buildProgressNotification(active)
                    lastProgressNotification = notif
                    notifications.notify(NOTIF_PROGRESS_ID, notif)
                    lastRenderKey = renderKey
                }
                if (!anyRunning) {
                    // All remaining tasks are paused: detach the static Paused notification
                    // (Resume/Cancel actions still work) and stop polling so idle CPU is 0%.
                    isMonitoring = false
                    stopForeground(STOP_FOREGROUND_DETACH)
                    stopSelf()
                    return
                }
                delay(800L)
                continue
            }

            // Grace period for newly launched downloads before stopping FGS.
            idleTicks++
            if (sawAnyActive || idleTicks >= 6) {
                break
            }
            delay(500L)
        }

        isMonitoring = false
        lastProgressNotification = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun buildStartingNotification(): Notification {
        return Notification.Builder(this, CHANNEL_PROGRESS)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(getString(R.string.unduh_notif_starting))
            .setProgress(0, 0, true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setGroup(GROUP_PROGRESS)
            .setGroupAlertBehavior(Notification.GROUP_ALERT_SUMMARY)
            .setCategory(Notification.CATEGORY_PROGRESS)
            .setContentIntent(openAppPendingIntent())
            .build()
    }

    private fun buildProgressNotification(active: List<UnduhTask>): Notification {
        val primary = active.firstOrNull { it.isRunning } ?: active.first()
        val totalSpeed = active.sumOf { if (it.isRunning) it.speedBps else 0L }
        val totalDown = active.sumOf { it.downloaded }
        val totalBytes = active.sumOf { it.total }
        val allHaveTotal = active.all { it.total > 0L } && totalBytes > 0L

        val title = if (active.size == 1) {
            primary.displayName
        } else {
            getString(R.string.unduh_notif_multi_title, active.size)
        }

        val pct = if (allHaveTotal) {
            ((totalDown * 100L) / totalBytes).toInt().coerceIn(0, 100)
        } else {
            -1
        }

        val speedStr = formatSpeed(totalSpeed)
        val sizeStr = if (allHaveTotal) {
            "${Formatter.formatShortFileSize(this, totalDown)} / ${Formatter.formatShortFileSize(this, totalBytes)}"
        } else if (totalDown > 0L) {
            Formatter.formatShortFileSize(this, totalDown)
        } else {
            getString(R.string.unduh_status_metadata)
        }

        val etaStr = if (allHaveTotal && totalSpeed > 0L && totalBytes > totalDown) {
            " · ${formatEta((totalBytes - totalDown) / totalSpeed)}"
        } else {
            ""
        }

        val bodyText = if (primary.isPaused && active.size == 1) {
            "${getString(R.string.unduh_status_paused)} · $sizeStr"
        } else if (totalSpeed > 0L) {
            "$speedStr · $sizeStr$etaStr"
        } else {
            sizeStr
        }

        val builder = Notification.Builder(this, CHANNEL_PROGRESS)
            .setSmallIcon(
                if (primary.isPaused && active.size == 1) {
                    android.R.drawable.ic_media_pause
                } else {
                    android.R.drawable.stat_sys_download
                },
            )
            .setContentTitle(title)
            .setContentText(bodyText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setGroup(GROUP_PROGRESS)
            .setGroupAlertBehavior(Notification.GROUP_ALERT_SUMMARY)
            .setCategory(Notification.CATEGORY_PROGRESS)
            .setContentIntent(openAppPendingIntent())

        if (pct >= 0) {
            builder.setSubText("$pct%")
            builder.setProgress(100, pct, false)
        } else {
            builder.setProgress(0, 0, true)
        }

        if (active.size == 1) {
            val toggleAction = if (primary.isPaused) ACTION_RESUME else ACTION_PAUSE
            val toggleLabel = getString(
                if (primary.isPaused) R.string.unduh_action_resume else R.string.unduh_action_pause,
            )
            val togglePi = actionPendingIntent(toggleAction, primary.id, 1001)
            val cancelPi = actionPendingIntent(ACTION_CANCEL, primary.id, 1002)
            builder.addAction(Notification.Action.Builder(null, toggleLabel, togglePi).build())
            builder.addAction(
                Notification.Action.Builder(null, getString(R.string.unduh_action_cancel), cancelPi).build(),
            )
        } else {
            val inbox = Notification.InboxStyle()
                .setBigContentTitle(title)
                .setSummaryText(bodyText)
            active.take(4).forEach { t ->
                val itemPct = if (t.total > 0L) {
                    " · ${((t.downloaded * 100L) / t.total).toInt().coerceIn(0, 100)}%"
                } else {
                    ""
                }
                inbox.addLine("${t.displayName}$itemPct")
            }
            builder.setStyle(inbox)
        }

        return builder.build()
    }

    private fun buildDoneBody(t: UnduhTask): String {
        val size = if (t.total > 0L) t.total else t.downloaded
        return if (size > 0L) {
            "${t.displayName} · ${Formatter.formatShortFileSize(this, size)}"
        } else {
            t.displayName
        }
    }

    private fun postConsolidatedResult(line: String, isError: Boolean) {
        val snapshot: List<Pair<String, Boolean>>
        synchronized(recentResults) {
            recentResults.add(0, line to isError)
            while (recentResults.size > 6) recentResults.removeAt(recentResults.lastIndex)
            snapshot = recentResults.toList()
        }

        val anyError = snapshot.any { it.second }
        val title = if (snapshot.size == 1) {
            getString(if (isError) R.string.unduh_notif_failed_title else R.string.unduh_notif_done_title)
        } else {
            getString(R.string.unduh_notif_multi_done_title, snapshot.size)
        }

        val clearIntent = Intent(this, UnduhNotificationService::class.java).apply {
            action = ACTION_CLEAR_RESULTS
        }
        val deletePi = PendingIntent.getService(
            this,
            1009,
            clearIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = Notification.Builder(this, CHANNEL_RESULT)
            .setSmallIcon(
                if (anyError && snapshot.size == 1) android.R.drawable.stat_notify_error
                else android.R.drawable.stat_sys_download_done,
            )
            .setContentTitle(title)
            .setContentText(snapshot.first().first)
            .setAutoCancel(true)
            .setGroup(GROUP_RESULT)
            .setGroupAlertBehavior(Notification.GROUP_ALERT_SUMMARY)
            .setDeleteIntent(deletePi)
            .setContentIntent(openAppPendingIntent())

        if (snapshot.size == 1) {
            builder.setStyle(Notification.BigTextStyle().bigText(snapshot.first().first))
        } else {
            val inbox = Notification.InboxStyle().setBigContentTitle(title)
            snapshot.forEach { (itemLine, _) -> inbox.addLine(itemLine) }
            builder.setStyle(inbox)
        }

        notifications.notify(NOTIF_RESULT_ID, builder.build())
    }

    private fun openAppPendingIntent(): PendingIntent {
        val intent = Intent(this, UnduhActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun actionPendingIntent(action: String, taskId: Long, reqCode: Int): PendingIntent {
        val intent = Intent(this, UnduhNotificationService::class.java).apply {
            this.action = action
            putExtra(EXTRA_TASK_ID, taskId)
        }
        return PendingIntent.getService(
            this,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun ensureChannels() {
        val progress = NotificationChannel(
            CHANNEL_PROGRESS,
            getString(R.string.unduh_notif_channel_progress),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.unduh_notif_channel_progress_desc)
            setShowBadge(false)
        }
        val result = NotificationChannel(
            CHANNEL_RESULT,
            getString(R.string.unduh_notif_channel_result),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = getString(R.string.unduh_notif_channel_result_desc)
        }
        notifications.createNotificationChannel(progress)
        notifications.createNotificationChannel(result)
    }

    companion object {
        private const val TAG = "UnduhNotifSvc"
        private const val PREFS_NAME = "unduh_notif_state"
        private const val KEY_LAST_TERMINAL_ID = "last_terminal_id"
        private const val CHANNEL_PROGRESS = "unduh_progress"
        private const val CHANNEL_RESULT = "unduh_result"
        private const val GROUP_PROGRESS = "org.yasvara.laras.UNDUH_PROGRESS"
        private const val GROUP_RESULT = "org.yasvara.laras.UNDUH_RESULT"
        private const val NOTIF_PROGRESS_ID = 47001
        private const val NOTIF_RESULT_ID = 47100

        private val notifiedTerminal = java.util.Collections.synchronizedSet(HashSet<Long>())
        private val recentResults = ArrayList<Pair<String, Boolean>>()

        const val ACTION_START_MONITOR = "org.yasvara.laras.unduh.ACTION_START_MONITOR"
        const val ACTION_PAUSE = "org.yasvara.laras.unduh.ACTION_PAUSE"
        const val ACTION_RESUME = "org.yasvara.laras.unduh.ACTION_RESUME"
        const val ACTION_CANCEL = "org.yasvara.laras.unduh.ACTION_CANCEL"
        const val ACTION_CLEAR_RESULTS = "org.yasvara.laras.unduh.ACTION_CLEAR_RESULTS"
        const val EXTRA_TASK_ID = "task_id"

        @Volatile
        private var isMonitoring = false

        fun startMonitoring(context: Context) {
            if (isMonitoring) return
            val intent = Intent(context, UnduhNotificationService::class.java).apply {
                action = ACTION_START_MONITOR
            }
            runCatching { context.startForegroundService(intent) }
                .onFailure { Log.w(TAG, "Failed to start UnduhNotificationService", it) }
        }

        fun formatSpeed(bps: Long): String = when {
            bps >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB/s", bps / (1024.0 * 1024.0))
            bps >= 1024L -> String.format(Locale.US, "%.0f KB/s", bps / 1024.0)
            bps > 0L -> "$bps B/s"
            else -> "0 B/s"
        }

        fun formatEta(seconds: Long): String = when {
            seconds < 60L -> "${seconds}s left"
            seconds < 3600L -> "${seconds / 60}m ${seconds % 60}s left"
            else -> "${seconds / 3600}h ${(seconds % 3600) / 60}m left"
        }
    }
}
