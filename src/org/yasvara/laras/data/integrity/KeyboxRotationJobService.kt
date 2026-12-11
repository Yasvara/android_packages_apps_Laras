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
import org.yasvara.laras.data.root.RootRepository

/**
 * RKP keybox renewal without polling: one persisted JobScheduler entry sleeps until the
 * shared renewal deadline (`notAfter - margin`) and, after running, schedules the next one.
 * Between deadlines there is no service, no thread, no alarm and no periodic wakeup.
 *
 * A failed attempt retries after the shared rate-limit window instead of hammering the TA
 * or Google's server; a successful rotation re-arms from the new certificate's expiry.
 */
class KeyboxRotationJobService : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeJob: Job? = null

    override fun onStartJob(params: JobParameters?): Boolean {
        activeJob = scope.launch {
            var nextDelayMs = KeyboxRotation.FALLBACK_INTERVAL_MS
            try {
                val store = SecureStore(applicationContext.contentResolver)
                val rotation = KeyboxRotation(store)
                val keybox = KeyboxRepository(applicationContext, store)
                val now = System.currentTimeMillis()
                val info = keybox.info()
                if (rotation.due(info, now) && rotation.provisionAllowed(now)) {
                    val result = rotation.rotate(keybox, RootRepository(applicationContext))
                    when (result) {
                        is KeyboxRotation.Result.Rotated -> {
                            Log.i(TAG, "RKP keybox rotated")
                            nextDelayMs = rotation.nextCheckDelayMs(result.info)
                        }
                        is KeyboxRotation.Result.Failed -> {
                            Log.w(TAG, "RKP keybox rotation failed: ${result.code}")
                            nextDelayMs = rotation.retryDelayMs()
                        }
                        KeyboxRotation.Result.Skipped ->
                            nextDelayMs = rotation.nextCheckDelayMs(info)
                    }
                } else {
                    nextDelayMs = rotation.nextCheckDelayMs(info)
                }
            } catch (e: Exception) {
                Log.w(TAG, "RKP keybox rotation crashed", e)
            } finally {
                schedule(context = applicationContext, delayMs = nextDelayMs)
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
        private const val TAG = "KeyboxRotation"
        private const val JOB_ID = 0x5956_524B // "YVRK"

        /** Idempotent: replaces the pending entry with an immediate check that re-arms itself. */
        fun syncSchedule(context: Context) = schedule(context, delayMs = 0)

        private fun schedule(context: Context, delayMs: Long) {
            val scheduler = context.getSystemService(JobScheduler::class.java) ?: return
            val component = ComponentName(context, KeyboxRotationJobService::class.java)
            val info = JobInfo.Builder(JOB_ID, component)
                .setMinimumLatency(delayMs.coerceAtLeast(0))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPersisted(true)
                .build()
            scheduler.schedule(info)
        }
    }
}
