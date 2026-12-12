/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.laras.data.integrity

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Zero-overhead PIF fingerprint rotation via Android JobScheduler:
 * - When PIF or auto-rotate is off, the job is cancelled completely (zero wakeups, zero RAM).
 * - When enabled, one persisted JobInfo sleeps until `fetchedAt + 28 days` with network +
 *   battery-not-low constraints, runs one fetch, and re-arms itself for the next deadline.
 */
class PifRotationJobService : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeJob: Job? = null

    override fun onStartJob(params: JobParameters?): Boolean {
        activeJob = scope.launch {
            var shouldReschedule = true
            var nextDelayMs = PifRotation.RETRY_INTERVAL_MS
            try {
                val store = SecureStore(applicationContext.contentResolver)
                val rotation = PifRotation(store)
                val pifEnabled = store.getBoolean(IntegrityKeys.PIF_ENABLED, false)
                if (!rotation.enabled() || !pifEnabled) {
                    shouldReschedule = false
                    return@launch
                }
                val pif = PifRepository(applicationContext, store)
                val now = System.currentTimeMillis()
                val stored = pif.current()
                if (rotation.due(stored, pifEnabled, now) && rotation.attemptAllowed(now)) {
                    when (val result = rotation.rotate(pif)) {
                        is PifRotation.Result.Rotated -> {
                            Log.i(TAG, "PIF fingerprint rotated to ${result.stored.profile.device}")
                            nextDelayMs = rotation.nextCheckDelayMs(result.stored)
                        }
                        is PifRotation.Result.Unchanged -> {
                            Log.i(TAG, "PIF fingerprint already up to date")
                            nextDelayMs = PifRotation.UNCHANGED_RECHECK_MS
                        }
                        is PifRotation.Result.Failed -> {
                            Log.w(TAG, "PIF fingerprint rotation failed: ${result.detail}")
                            nextDelayMs = PifRotation.RETRY_INTERVAL_MS
                        }
                    }
                } else {
                    nextDelayMs = rotation.nextCheckDelayMs(stored, now)
                }
            } catch (e: Exception) {
                Log.w(TAG, "PIF fingerprint rotation crashed", e)
            } finally {
                if (shouldReschedule) {
                    schedule(context = applicationContext, delayMs = nextDelayMs)
                } else {
                    cancel(context = applicationContext)
                }
                jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        activeJob?.cancel()
        return true
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "PifRotation"
        private const val JOB_ID = 0x5956_5046 // "YVPF"

        /**
         * Idempotent schedule sync: cancels the job when PIF or auto-rotate is off, or
         * schedules a single persisted job directly for the next rotation deadline.
         */
        fun syncSchedule(context: Context) {
            val store = SecureStore(context.contentResolver)
            val rotation = PifRotation(store)
            val pifEnabled = store.getBoolean(IntegrityKeys.PIF_ENABLED, false)
            if (!rotation.enabled() || !pifEnabled) {
                cancel(context)
                return
            }
            val stored = PifRepository(context, store).current()
            schedule(context, delayMs = rotation.nextCheckDelayMs(stored))
        }

        private fun cancel(context: Context) {
            context.getSystemService(JobScheduler::class.java)?.cancel(JOB_ID)
        }

        private fun schedule(context: Context, delayMs: Long) {
            val scheduler = context.getSystemService(JobScheduler::class.java) ?: return
            val component = ComponentName(context, PifRotationJobService::class.java)
            val info = JobInfo.Builder(JOB_ID, component)
                .setMinimumLatency(delayMs.coerceAtLeast(0L))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setRequiresBatteryNotLow(true)
                .setPersisted(true)
                .build()
            scheduler.schedule(info)
        }
    }
}
