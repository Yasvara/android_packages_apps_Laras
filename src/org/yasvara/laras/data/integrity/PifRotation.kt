/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.laras.data.integrity

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Zero-overhead periodic rotation policy for the active Play Integrity Fix fingerprint.
 *
 * Refreshes Google/custom-feed profiles once every [ROTATE_INTERVAL_MS] (28 days) when PIF
 * and auto-rotate are both enabled. Manually imported profiles ([PifSource.IMPORTED]) are
 * never overwritten automatically. On the Canary channel, if the selected device has no
 * active Canary build, rotation falls back across [GoogleFeed.CANARY_FALLBACK_DEVICES]
 * (`bluejay`, `felix`, `tangorpro`) before giving up.
 */
class PifRotation(private val store: SecureStore) {
    sealed interface Result {
        class Rotated(val stored: StoredPif) : Result
        class Unchanged(val stored: StoredPif) : Result
        class Failed(val detail: String) : Result
    }

    fun enabled(): Boolean = store.getString(IntegrityKeys.PIF_AUTO_ROTATE).ifEmpty { "1" } == "1"

    fun setEnabled(on: Boolean) =
        store.putString(IntegrityKeys.PIF_AUTO_ROTATE, if (on) "1" else "0")

    /**
     * True when auto-rotate and PIF are on, the active profile is not manually imported,
     * and the last fetch is older than [ROTATE_INTERVAL_MS].
     */
    fun due(
        stored: StoredPif?,
        pifEnabled: Boolean,
        now: Long = System.currentTimeMillis(),
    ): Boolean {
        if (!enabled() || !pifEnabled) return false
        if (stored == null || stored.source == PifSource.BUILT_IN) return true
        if (stored.source == PifSource.IMPORTED) return false
        if (stored.fetchedAt <= 0L) return true
        return now - stored.fetchedAt >= ROTATE_INTERVAL_MS
    }

    /** Rate limit so repeated offline/upstream errors never hammer Google. */
    fun attemptAllowed(now: Long = System.currentTimeMillis()): Boolean =
        remainingRateLimitMs(now) == 0L

    private fun remainingRateLimitMs(now: Long): Long {
        val last = store.getLong(IntegrityKeys.PIF_LAST_AUTO_ATTEMPT)
        if (last <= 0L) return 0L
        return (last + RETRY_INTERVAL_MS - now).coerceAtLeast(0L)
    }

    /**
     * Exact sleep duration until the next rotation check, always respecting the rate limit.
     * Sleeps straight until `fetchedAt + 28 days` so JobScheduler wakes at most once a month.
     */
    fun nextCheckDelayMs(stored: StoredPif?, now: Long = System.currentTimeMillis()): Long {
        val base = when {
            stored == null || stored.source == PifSource.BUILT_IN -> 0L
            stored.source == PifSource.IMPORTED -> FALLBACK_INTERVAL_MS
            stored.fetchedAt <= 0L -> 0L
            else -> (stored.fetchedAt + ROTATE_INTERVAL_MS - now).coerceIn(0L, MAX_DELAY_MS)
        }
        return maxOf(base, remainingRateLimitMs(now))
    }

    suspend fun rotate(pif: PifRepository): Result = withContext(Dispatchers.IO) {
        store.putLong(IntegrityKeys.PIF_LAST_AUTO_ATTEMPT, System.currentTimeMillis())
        when (val primary = pif.update()) {
            is PifUpdate.Updated -> finishUpdated(primary)
            is PifUpdate.Failed -> {
                if (pif.channel == PifChannel.CANARY && pif.customUrl.isBlank()) {
                    val originalDevice = pif.device
                    for (fallback in GoogleFeed.CANARY_FALLBACK_DEVICES) {
                        if (fallback.id == originalDevice) continue
                        pif.device = fallback.id
                        val retry = pif.update(PifChannel.CANARY)
                        if (retry is PifUpdate.Updated) {
                            return@withContext finishUpdated(retry)
                        }
                    }
                    pif.device = originalDevice
                }
                val detail = primary.attempts.lastOrNull()?.failure?.detail
                    ?: primary.attempts.lastOrNull()?.failure?.kind?.name?.lowercase()
                    ?: "unknown"
                record("failed:$detail")
                Result.Failed(detail)
            }
        }
    }

    private fun finishUpdated(updated: PifUpdate.Updated): Result =
        if (updated.changed) {
            record("ok:${updated.stored.profile.device}")
            Result.Rotated(updated.stored)
        } else {
            record("unchanged")
            Result.Unchanged(updated.stored)
        }

    private fun record(result: String) =
        store.putString(IntegrityKeys.PIF_LAST_AUTO_RESULT, result)

    companion object {
        const val DAY_MS = 86_400_000L
        const val HOUR_MS = 3_600_000L
        /** Monthly cadence matching Google's Canary/Beta fingerprint refresh window. */
        const val ROTATE_INTERVAL_MS = 28 * DAY_MS
        /** Re-check next week if Google has not published a newer build yet. */
        const val UNCHANGED_RECHECK_MS = 7 * DAY_MS
        /** Backoff after a failed fetch or network error. */
        const val RETRY_INTERVAL_MS = 12 * HOUR_MS
        /** Slow re-check when a manually imported profile is currently active. */
        const val FALLBACK_INTERVAL_MS = 7 * DAY_MS
        private const val MAX_DELAY_MS = 30 * DAY_MS
    }
}
