/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.laras.data.integrity

import android.security.yasvara.YasvaraIntegrityContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.yasvara.laras.data.root.RootRepository

/**
 * Renewal policy and one-shot rotation of the installed RKP keybox.
 *
 * The policy constants come from `YasvaraIntegrityContract` (generated from Rust), so the
 * scheduler, the UI, and any native caller agree on when a keybox is due. Rotation only
 * replaces the keybox through [KeyboxRepository.import], which validates in Rust and
 * publishes atomically: a failed provisioning or import leaves the old keybox untouched.
 */
class KeyboxRotation(private val store: SecureStore) {
    sealed interface Result {
        class Rotated(val info: KeyboxInfo) : Result
        class Failed(val code: String, val detail: String) : Result
        object Skipped : Result
    }

    fun enabled(): Boolean = store.getString(IntegrityKeys.RKP_AUTO_ROTATE).ifEmpty { "1" } == "1"

    fun setEnabled(on: Boolean) =
        store.putString(IntegrityKeys.RKP_AUTO_ROTATE, if (on) "1" else "0")

    /**
     * True when the installed keybox expires inside the shared renewal margin.
     * Never auto-overwrites an externally imported locked/green or APPROVED keybox
     * with a locally provisioned unlocked/orange RKP batch certificate.
     */
    fun due(info: KeyboxInfo?, now: Long = System.currentTimeMillis()): Boolean {
        if (!enabled()) return false
        val current = info ?: return false
        if (current.rkpVbState.equals("green", ignoreCase = true) ||
            current.rkpCertStatus.equals("APPROVED", ignoreCase = true)) {
            return false
        }
        val notAfter = current.notAfter
        if (notAfter <= 0) return false
        return notAfter - now <= YasvaraIntegrityContract.KEYBOX_RENEW_MARGIN_DAYS * DAY_MS
    }

    /** Rate limit shared by the scheduler and the manual button. */
    fun provisionAllowed(now: Long = System.currentTimeMillis()): Boolean {
        val last = store.getLong(IntegrityKeys.RKP_LAST_ATTEMPT)
        return last <= 0 ||
            now - last >= YasvaraIntegrityContract.KEYBOX_MIN_PROVISION_INTERVAL_HOURS * HOUR_MS
    }

    /**
     * Delay until the next scheduled check: the renewal deadline of the installed keybox,
     * or a slow fallback when there is none or its expiry is unknown.
     */
    fun nextCheckDelayMs(info: KeyboxInfo?, now: Long = System.currentTimeMillis()): Long {
        val notAfter = info?.notAfter ?: return FALLBACK_INTERVAL_MS
        if (notAfter <= 0) return FALLBACK_INTERVAL_MS
        val deadline = notAfter - YasvaraIntegrityContract.KEYBOX_RENEW_MARGIN_DAYS * DAY_MS
        return (deadline - now).coerceIn(0L, MAX_DELAY_MS)
    }

    /** Retry window after a failed attempt, matching the shared rate limit. */
    fun retryDelayMs(): Long =
        YasvaraIntegrityContract.KEYBOX_MIN_PROVISION_INTERVAL_HOURS * HOUR_MS

    suspend fun rotate(keybox: KeyboxRepository, root: RootRepository): Result =
        withContext(Dispatchers.IO) {
            store.putLong(IntegrityKeys.RKP_LAST_ATTEMPT, System.currentTimeMillis())
            when (val outcome = RkpProvisioner(root).provision()) {
                is RkpProvisioner.Outcome.Failed -> {
                    record("failed:${outcome.code}")
                    Result.Failed(outcome.code, outcome.message)
                }
                is RkpProvisioner.Outcome.Issued ->
                    when (val imported = keybox.import(outcome.keyboxXml)) {
                        is KeyboxImport.Rejected -> {
                            val code = "import_${imported.problem.name.lowercase()}"
                            record(code)
                            Result.Failed(code, imported.problem.name)
                        }
                        is KeyboxImport.Imported -> {
                            record("ok")
                            Result.Rotated(imported.info)
                        }
                    }
            }
        }

    private fun record(result: String) =
        store.putString(IntegrityKeys.RKP_LAST_RESULT, result)

    companion object {
        const val DAY_MS = 86_400_000L
        const val HOUR_MS = 3_600_000L
        /** Slow re-check when no keybox or no parseable expiry is installed. */
        const val FALLBACK_INTERVAL_MS = 12 * HOUR_MS
        /** JobScheduler latency is a hint; never sleep past this even for a far-future cert. */
        private const val MAX_DELAY_MS = 30 * DAY_MS
    }
}
