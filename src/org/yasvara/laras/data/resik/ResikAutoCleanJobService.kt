/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.laras.data.resik

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Auto-Clean — Zero-idle-overhead scheduled maintenance via Android `JobScheduler`.
 *
 * Wakes only when device is idle, charging, and battery is not low. Connects on demand
 * to lazy `yasvara.resik` (`resikd`), cleans SAFE `APP_CACHE` and `CLUTTER_TEMP` items,
 * purges TTL-expired Recovery Bin entries, and lets `resikd` auto-exit back to 0 KB RAM.
 */
class ResikAutoCleanJobService : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeJob: Job? = null

    override fun onStartJob(params: JobParameters?): Boolean {
        activeJob = scope.launch {
            runCatching {
                val repo = ResikRepository(applicationContext)
                val policy = repo.getPolicy()
                if (policy.autoCleanEnabled) {
                    val plan = repo.scanAndPlan()
                    val safeIds = plan.items
                        .filter { it.risk == "SAFE" && (it.category == "APP_CACHE" || it.category == "CLUTTER_TEMP") }
                        .map { it.id }
                        .toSet()
                    if (safeIds.isNotEmpty()) {
                        repo.executePlan(selectedIds = safeIds, dryRun = false, useRecoveryBin = policy.recoveryBinEnabled)
                    }
                    repo.purgeRecoveryBin(ids = emptySet(), expiredOnly = true)
                }
            }
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        scope.launch { ResikRepository(applicationContext).cancelOperation() }
        activeJob?.cancel()
        return true
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val JOB_ID = 0x5956_5253 // "YVRS"

        fun syncSchedule(context: Context, enabled: Boolean, intervalHours: Int = 168) {
            val scheduler = context.getSystemService(JobScheduler::class.java) ?: return
            if (!enabled) {
                scheduler.cancel(JOB_ID)
                return
            }
            val intervalMs = (intervalHours.coerceAtLeast(24).toLong()) * 3600_000L
            val component = ComponentName(context, ResikAutoCleanJobService::class.java)
            val info = JobInfo.Builder(JOB_ID, component)
                .setPeriodic(intervalMs)
                .setRequiresDeviceIdle(true)
                .setRequiresCharging(true)
                .setRequiresBatteryNotLow(true)
                .setPersisted(true)
                .build()
            scheduler.schedule(info)
        }
    }
}
