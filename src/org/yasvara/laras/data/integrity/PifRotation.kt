/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.laras.data.integrity

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Proactive closed-loop Play Integrity keeper & self-healer.
 *
 * When PIF and auto-heal are enabled, JobScheduler wakes once every [HEALTH_CHECK_INTERVAL_MS]
 * (24 hours) on network + battery-not-low to run one real Play Store Play Integrity check:
 * - If the active profile already meets the target tier (STRONG with a valid keybox, or DEVICE
 *   without one), it is left untouched — a working STRONG print is never overwritten blindly.
 * - If Google flags/bans the active fingerprint and the verdict drops below target, [PifSmartFinder]
 *   probes live OS-compatible candidates from Google Flashstation and stops at the first STRONG
 *   hit (with atomic never-downgrade rollback if nothing beats the current profile).
 */
class PifRotation(private val store: SecureStore) {
    sealed interface Result {
        class Healthy(val stored: StoredPif, val tier: Tier) : Result
        class Healed(val stored: StoredPif, val tier: Tier, val probes: Int) : Result
        class Failed(val detail: String) : Result
    }

    fun enabled(): Boolean = store.getString(IntegrityKeys.PIF_AUTO_ROTATE).ifEmpty { "1" } == "1"

    fun setEnabled(on: Boolean) =
        store.putString(IntegrityKeys.PIF_AUTO_ROTATE, if (on) "1" else "0")

    /**
     * True when auto-heal and PIF are on and at least [HEALTH_CHECK_INTERVAL_MS] (or initial
     * built-in fallback) has elapsed since the last health check.
     */
    fun due(
        stored: StoredPif?,
        pifEnabled: Boolean,
        now: Long = System.currentTimeMillis(),
    ): Boolean {
        if (!enabled() || !pifEnabled) return false
        if (stored == null || stored.source == PifSource.BUILT_IN) return true
        val lastAttempt = store.getLong(IntegrityKeys.PIF_LAST_AUTO_ATTEMPT)
        if (lastAttempt <= 0L) return true
        return now - lastAttempt >= HEALTH_CHECK_INTERVAL_MS
    }

    /** Rate limit so repeated offline/upstream errors never hammer Google. */
    fun attemptAllowed(now: Long = System.currentTimeMillis()): Boolean =
        remainingRateLimitMs(now) == 0L

    private fun remainingRateLimitMs(now: Long): Long {
        val last = store.getLong(IntegrityKeys.PIF_LAST_AUTO_ATTEMPT)
        if (last <= 0L) return 0L
        return (last + RETRY_INTERVAL_MS - now).coerceAtLeast(0L)
    }

    /** Next wakeup delay for JobScheduler (24h steady state, respecting retry backoff). */
    fun nextCheckDelayMs(stored: StoredPif?, now: Long = System.currentTimeMillis()): Long {
        val lastAttempt = store.getLong(IntegrityKeys.PIF_LAST_AUTO_ATTEMPT)
        val base = when {
            stored == null || stored.source == PifSource.BUILT_IN -> 0L
            lastAttempt <= 0L -> HEALTH_CHECK_INTERVAL_MS
            else -> (lastAttempt + HEALTH_CHECK_INTERVAL_MS - now).coerceIn(0L, HEALTH_CHECK_INTERVAL_MS)
        }
        return maxOf(base, remainingRateLimitMs(now))
    }

    /**
     * Checks live Play Integrity verdict and heals automatically if the active profile dropped
     * below target. Custom URL feeds fall back to fetching from the custom URL first.
     */
    suspend fun checkAndHeal(
        context: Context,
        pif: PifRepository,
        keybox: KeyboxRepository,
    ): Result = withContext(Dispatchers.IO) {
        store.putLong(IntegrityKeys.PIF_LAST_AUTO_ATTEMPT, System.currentTimeMillis())

        // If the user configured a custom feed URL and the profile is stale (>= 28d), refresh it first.
        if (pif.customUrl.isNotBlank()) {
            val cur = pif.current()
            if (cur == null || System.currentTimeMillis() - cur.fetchedAt >= CUSTOM_REFRESH_MS) {
                pif.update()
            }
        }

        val finder = PifSmartFinder(context, store, pif, keybox)
        when (val res = finder.findWorking(forceProbe = false)) {
            is PifSmartFinder.Result.AlreadyOptimal -> {
                record("ok:${res.verdict.tier.name.lowercase()}:${res.stored.profile.device}")
                Result.Healthy(res.stored, res.verdict.tier)
            }
            is PifSmartFinder.Result.Healed -> {
                record("healed:${res.verdict.tier.name.lowercase()}:${res.stored.profile.device}")
                Result.Healed(res.stored, res.verdict.tier, res.probes)
            }
            is PifSmartFinder.Result.Improved -> {
                record("improved:${res.verdict.tier.name.lowercase()}:${res.stored.profile.device}")
                Result.Healed(res.stored, res.verdict.tier, res.probes)
            }
            is PifSmartFinder.Result.KeyboxInvalid -> {
                record("keybox:${res.reason}")
                Result.Failed("keybox_${res.reason}")
            }
            is PifSmartFinder.Result.Unavailable -> {
                val reason = res.failure.kind.name.lowercase()
                record("unavailable:$reason")
                Result.Failed(reason)
            }
            is PifSmartFinder.Result.Exhausted -> {
                record("exhausted:${res.probes}")
                Result.Failed("exhausted")
            }
        }
    }

    private fun record(result: String) =
        store.putString(IntegrityKeys.PIF_LAST_AUTO_RESULT, result)

    companion object {
        const val DAY_MS = 86_400_000L
        const val HOUR_MS = 3_600_000L
        /** Daily silent Play Integrity health check (1 probe/day when healthy). */
        const val HEALTH_CHECK_INTERVAL_MS = 24 * HOUR_MS
        /** Backoff after a transient network/Play Store error or exhausted search. */
        const val RETRY_INTERVAL_MS = 6 * HOUR_MS
        /** Refresh cadence for user-configured custom PIF feed URLs. */
        const val CUSTOM_REFRESH_MS = 28 * DAY_MS
    }
}
