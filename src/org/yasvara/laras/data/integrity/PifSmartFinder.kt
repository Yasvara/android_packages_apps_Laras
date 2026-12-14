/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.laras.data.integrity

import android.content.Context
import android.security.yasvara.YasvaraIntegrityContract
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import kotlin.coroutines.coroutineContext

/**
 * Keybox-scoped persistent memory of real Play Integrity verdicts per fingerprint.
 *
 * Automatically invalidates whenever TrickyStore enablement or the installed keybox changes
 * (`kb = "<tsEnabled>:<keyboxStamp>"`), tracks 24h cooldowns for fingerprints that failed below
 * the target tier so banned prints are not repeatedly probed, and remembers verified STRONG/DEVICE
 * prints for UI badges and instant priority ordering.
 */
class PifHealthCache(private val store: SecureStore) {
    data class Entry(val tier: Tier, val checkedAt: Long)

    private data class State(val scope: String, val entries: MutableMap<String, Entry>)

    fun currentScope(): String {
        val tsEnabled = if (store.getBoolean(IntegrityKeys.TS_ENABLED, true)) "1" else "0"
        val kbStamp = store.getString(IntegrityKeys.KEYBOX_STAMP)
        return "$tsEnabled:$kbStamp"
    }

    fun record(fingerprint: String, tier: Tier, now: Long = System.currentTimeMillis()) {
        if (fingerprint.isBlank()) return
        val state = load()
        state.entries[fingerprint] = Entry(tier, now)
        save(state)
    }

    fun entry(fingerprint: String): Entry? = load().entries[fingerprint]

    /** All fingerprints verified at least [minTier] on the current keybox scope. */
    fun verifiedMap(minTier: Tier = Tier.DEVICE): Map<String, Tier> =
        load().entries.filterValues { it.tier.rank() >= minTier.rank() }.mapValues { it.value.tier }

    /** Highest verified tier among saved library profiles for each device codename. */
    fun verifiedDevices(library: List<PifProfile>, minTier: Tier = Tier.DEVICE): Map<String, Tier> {
        val entries = load().entries
        if (entries.isEmpty()) return emptyMap()
        val out = HashMap<String, Tier>()
        for (p in library) {
            val tier = entries[p.fingerprint]?.tier ?: continue
            if (tier.rank() < minTier.rank()) continue
            val prev = out[p.device]
            if (prev == null || tier.rank() > prev.rank()) {
                out[p.device] = tier
            }
        }
        return out
    }

    fun isCoolingDown(
        fingerprint: String,
        targetTier: Tier,
        now: Long = System.currentTimeMillis(),
    ): Boolean {
        val e = load().entries[fingerprint] ?: return false
        return e.tier.rank() < targetTier.rank() && (now - e.checkedAt) < FAIL_COOLDOWN_MS
    }

    fun clear() {
        store.putString(IntegrityKeys.PIF_HEALTH_CACHE, "")
    }

    private fun load(): State {
        val scope = currentScope()
        val raw = store.getString(IntegrityKeys.PIF_HEALTH_CACHE)
        if (raw.isEmpty()) return State(scope, LinkedHashMap())
        return try {
            val root = JSONObject(raw)
            if (root.optString("kb") != scope) {
                return State(scope, LinkedHashMap())
            }
            val map = LinkedHashMap<String, Entry>()
            val obj = root.optJSONObject("entries")
            if (obj != null) {
                for (fp in obj.keys()) {
                    val item = obj.optJSONObject(fp) ?: continue
                    val tier = runCatching { Tier.valueOf(item.optString("tier")) }.getOrNull() ?: continue
                    val at = item.optLong("at", 0L)
                    if (at > 0L) map[fp] = Entry(tier, at)
                }
            }
            State(scope, map)
        } catch (_: Exception) {
            State(scope, LinkedHashMap())
        }
    }

    private fun save(state: State) {
        try {
            val trimmed = state.entries.entries
                .sortedByDescending { it.value.checkedAt }
                .take(MAX_ENTRIES)
            val entriesObj = JSONObject()
            for ((fp, e) in trimmed) {
                entriesObj.put(fp, JSONObject().put("tier", e.tier.name).put("at", e.checkedAt))
            }
            val root = JSONObject()
                .put("kb", state.scope)
                .put("entries", entriesObj)
            store.putString(IntegrityKeys.PIF_HEALTH_CACHE, root.toString())
        } catch (e: Exception) {
            Log.w(TAG, "Failed to persist PIF health cache", e)
        }
    }

    companion object {
        private const val TAG = "PifHealthCache"
        private const val MAX_ENTRIES = 48
        const val FAIL_COOLDOWN_MS = 24L * 60 * 60 * 1000
    }
}

internal fun Tier.rank(): Int = when (this) {
    Tier.NONE -> 0
    Tier.BASIC -> 1
    Tier.DEVICE -> 2
    Tier.STRONG -> 3
}

/**
 * Closed-loop smart PIF profile finder & self-healer backed by real Google Play Store
 * Play Integrity verdicts ([PlayIntegrityClient]).
 *
 * Design principles:
 * - Zero hardcoded "winning" device lists: dynamically ranks saved library profiles and
 *   live Google Flashstation devices newest-first, filtered to the running OS major.
 * - Keybox-scoped 24h fail cooldown + track-level ban skipping avoids wasting probes on
 *   fingerprints Google has already flagged.
 * - Never-downgrade guarantee: if no candidate beats the current profile (or the user
 *   cancels / network drops), the original profile, device, and channel are restored atomically.
 */
class PifSmartFinder(
    private val context: Context,
    private val store: SecureStore,
    private val pif: PifRepository,
    private val keybox: KeyboxRepository,
    private val playClient: PlayIntegrityClient = PlayIntegrityClient(context),
) {
    val healthCache = PifHealthCache(store)

    data class ProbeProgress(
        val step: Int,
        val maxSteps: Int,
        val label: String,
    )

    sealed interface Result {
        data class AlreadyOptimal(
            val stored: StoredPif,
            val verdict: PlayStoreVerdict.Success,
        ) : Result

        data class Healed(
            val stored: StoredPif,
            val verdict: PlayStoreVerdict.Success,
            val probes: Int,
        ) : Result

        data class Improved(
            val stored: StoredPif,
            val verdict: PlayStoreVerdict.Success,
            val probes: Int,
        ) : Result

        data class Exhausted(
            val target: Tier,
            val probes: Int,
            val initialVerdict: PlayStoreVerdict.Success?,
        ) : Result

        data class KeyboxInvalid(val reason: String) : Result

        data class Unavailable(val failure: PlayStoreVerdict.Failure) : Result
    }

    private data class Candidate(
        val profile: PifProfile,
        val source: PifSource,
        val channel: PifChannel,
    )

    suspend fun findWorking(
        knownCurrentVerdict: PlayStoreVerdict.Success? = null,
        forceProbe: Boolean = false,
        maxProbes: Int = DEFAULT_MAX_PROBES,
        onProgress: (ProbeProgress) -> Unit = {},
    ): Result = withContext(Dispatchers.IO) {
        val tsEnabled = store.getBoolean(IntegrityKeys.TS_ENABLED, true)
        val kbInfo = keybox.info()
        val kbUsable = if (tsEnabled && kbInfo != null) {
            if (kbInfo.expired) {
                return@withContext Result.KeyboxInvalid("expired")
            }
            val rev = keybox.lastRevocation()
            if (rev is Revocation.Revoked) {
                return@withContext Result.KeyboxInvalid("revoked")
            }
            true
        } else {
            false
        }
        val targetTier = if (kbUsable) Tier.STRONG else Tier.DEVICE

        // 1. Verify current profile first (unless caller already provided a fresh verdict).
        val initialStored = pif.current()
        val initialVerdict = when {
            knownCurrentVerdict != null -> knownCurrentVerdict
            else -> when (val v = playClient.check()) {
                is PlayStoreVerdict.Success -> v
                is PlayStoreVerdict.Failure -> return@withContext Result.Unavailable(v)
            }
        }
        initialStored?.profile?.fingerprint?.let { healthCache.record(it, initialVerdict.tier) }

        if (!forceProbe && initialStored != null && initialVerdict.tier.rank() >= targetTier.rank()) {
            return@withContext Result.AlreadyOptimal(initialStored, initialVerdict)
        }

        val rollback = pif.snapshot()
        val tried = HashSet<String>().apply {
            initialStored?.profile?.fingerprint?.let { add(it) }
        }
        val hostMajor = GoogleFeed.defaultPlatformRelease()
            .substringBefore('.').toIntOrNull() ?: 17
        val now = System.currentTimeMillis()

        // Track-level failure counters:
        // - Canary: if 2 distinct devices fail on the exact same buildId:incremental, skip that
        //   Canary build across all remaining devices in this run.
        // - Beta: if 3 distinct devices of the same launch-SDK generation fail on the same
        //   buildId:incremental, skip remaining devices of that same generation/build.
        val canaryTrackFails = HashMap<String, Int>()
        val betaGenTrackFails = HashMap<String, Int>()

        var probes = 0
        var bestCandidate: Candidate? = null
        var bestVerdict: PlayStoreVerdict.Success? = null
        val initialRank = initialVerdict.tier.rank()

        suspend fun probe(cand: Candidate): Result? {
            coroutineContext.ensureActive()
            val fp = cand.profile.fingerprint
            if (fp.isBlank() || !tried.add(fp)) return null
            if (healthCache.isCoolingDown(fp, targetTier, now)) return null

            val canaryKey = if (cand.channel == PifChannel.CANARY) {
                "${cand.profile.id}:${cand.profile.incremental}"
            } else null
            if (canaryKey != null && (canaryTrackFails[canaryKey] ?: 0) >= CANARY_SKIP_THRESHOLD) {
                return null
            }
            val betaGenKey = if (cand.channel == PifChannel.BETA) {
                "${cand.profile.initialSdk}:${cand.profile.id}:${cand.profile.incremental}"
            } else null
            if (betaGenKey != null && (betaGenTrackFails[betaGenKey] ?: 0) >= BETA_GEN_SKIP_THRESHOLD) {
                return null
            }

            if (probes >= maxProbes) return null
            probes++
            val label = "${cand.profile.model.ifEmpty { cand.profile.device }} · ${cand.channel.id}"
            onProgress(ProbeProgress(probes, maxProbes, label))

            val genBefore = store.getInt(YasvaraIntegrityContract.SECURE_INTEGRITY_PURGE_GEN, 0)
            pif.applyProfile(cand.profile, cand.source, channelOverride = cand.channel, syncSelector = true)
            waitForPurgeSync(genBefore)

            val verdict = playClient.check()
            when (verdict) {
                is PlayStoreVerdict.Failure -> {
                    if (isFatalPlayError(verdict.kind)) {
                        withContext(NonCancellable) { pif.restore(rollback) }
                        return Result.Unavailable(verdict)
                    }
                    Log.w(TAG, "Transient Play Integrity error on $label: ${verdict.kind} ${verdict.detail}")
                    return null
                }
                is PlayStoreVerdict.Success -> {
                    healthCache.record(fp, verdict.tier)
                    Log.i(TAG, "Probe #$probes ($label) -> ${verdict.tier}")
                    if (verdict.tier.rank() >= targetTier.rank()) {
                        val stored = pif.current()
                            ?: StoredPif(cand.profile, cand.source, System.currentTimeMillis())
                        return Result.Healed(stored, verdict, probes)
                    }
                    if (canaryKey != null) {
                        canaryTrackFails[canaryKey] = (canaryTrackFails[canaryKey] ?: 0) + 1
                    }
                    if (betaGenKey != null) {
                        betaGenTrackFails[betaGenKey] = (betaGenTrackFails[betaGenKey] ?: 0) + 1
                    }
                    val bestRank = bestVerdict?.tier?.rank() ?: initialRank
                    if (verdict.tier.rank() > bestRank) {
                        bestCandidate = cand
                        bestVerdict = verdict
                    }
                    return null
                }
            }
        }

        try {
            // Phase 1: Saved library profiles (zero Flashstation HTTP, previously verified first).
            val libraryCandidates = buildLibraryCandidates(hostMajor, targetTier, now)
            for (cand in libraryCandidates) {
                if (probes >= maxProbes) break
                probe(cand)?.let { return@withContext it }
            }

            // Phase 2: Live Google devices ordered dynamically newest-first (no hardcoded winners).
            if (probes < maxProbes) {
                val devices = runCatching { pif.refreshGoogleDevices(force = false) }
                    .getOrElse { pif.cachedGoogleDevices() }
                val major = GoogleFeed.cachedMajor(store)
                val rankedDevices = devices
                    .withIndex()
                    .sortedWith(
                        compareByDescending<IndexedValue<GoogleDevice>> {
                            GoogleFeed.initialSdkInt(it.value.id, major)
                        }.thenByDescending { it.index },
                    )
                    .map { it.value }

                val plan: List<Pair<GoogleDevice, PifChannel>> = if (targetTier == Tier.STRONG) {
                    val newestSdk = rankedDevices.firstOrNull()
                        ?.let { GoogleFeed.initialSdkInt(it.id, major) } ?: 37
                    val newestGen = rankedDevices.filter {
                        GoogleFeed.initialSdkInt(it.id, major) == newestSdk
                    }
                    val olderGen = rankedDevices.filter {
                        GoogleFeed.initialSdkInt(it.id, major) < newestSdk
                    }
                    buildList {
                        // 1) Newest Pixel generation Beta (highest RKP trust, host-compatible)
                        newestGen.forEach { add(it to PifChannel.BETA) }
                        // 2) Canary across newest & older generations (auto-skipped if track-banned)
                        rankedDevices.forEach { add(it to PifChannel.CANARY) }
                        // 3) Older generations Beta
                        olderGen.forEach { add(it to PifChannel.BETA) }
                    }
                } else {
                    rankedDevices.map { it to PifChannel.STABLE }
                }

                for ((device, ch) in plan) {
                    if (probes >= maxProbes) break
                    coroutineContext.ensureActive()
                    val fetched = runCatching { pif.fetchGoogleBuilds(device, ch) }.getOrDefault(emptyList())
                    val profile = fetched.firstOrNull() ?: continue
                    val rel = profile.release.substringBefore('.').toIntOrNull()
                    if (rel != null && rel > hostMajor) continue
                    probe(Candidate(profile, PifSource.GOOGLE, ch))?.let { return@withContext it }
                }
            }

            // Never-downgrade guard: keep only if strictly better than initial, else restore.
            val improved = bestCandidate
            val improvedVerdict = bestVerdict
            if (improved != null && improvedVerdict != null && improvedVerdict.tier.rank() > initialRank) {
                pif.applyProfile(improved.profile, improved.source, channelOverride = improved.channel, syncSelector = true)
                val stored = pif.current()
                    ?: StoredPif(improved.profile, improved.source, System.currentTimeMillis())
                Result.Improved(stored, improvedVerdict, probes)
            } else {
                pif.restore(rollback)
                Result.Exhausted(targetTier, probes, initialVerdict)
            }
        } catch (e: CancellationException) {
            withContext(NonCancellable) { pif.restore(rollback) }
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Smart PIF search failed; rolling back", e)
            withContext(NonCancellable) { pif.restore(rollback) }
            Result.Exhausted(targetTier, probes, initialVerdict)
        }
    }

    private fun buildLibraryCandidates(
        hostMajor: Int,
        targetTier: Tier,
        now: Long,
    ): List<Candidate> {
        val verified = healthCache.verifiedMap(minTier = Tier.DEVICE)
        return pif.library()
            .asSequence()
            .filter { p ->
                val rel = p.release.substringBefore('.').toIntOrNull()
                (rel == null || rel <= hostMajor) && !healthCache.isCoolingDown(p.fingerprint, targetTier, now)
            }
            .map { p -> Candidate(p, PifSource.GOOGLE, PifRepository.inferChannel(p)) }
            .filter { cand ->
                if (targetTier == Tier.STRONG) cand.channel != PifChannel.STABLE
                else cand.channel == PifChannel.STABLE
            }
            .sortedWith(
                compareByDescending<Candidate> { verified[it.profile.fingerprint]?.rank() ?: -1 }
                    .thenByDescending { it.profile.initialSdk.toIntOrNull() ?: 0 }
                    .thenByDescending { it.profile.securityPatch },
            )
            .toList()
    }

    private suspend fun waitForPurgeSync(genBefore: Int) {
        val deadline = System.currentTimeMillis() + PURGE_WAIT_TIMEOUT_MS
        while (System.currentTimeMillis() < deadline) {
            coroutineContext.ensureActive()
            val cur = store.getInt(YasvaraIntegrityContract.SECURE_INTEGRITY_PURGE_GEN, 0)
            if (cur > genBefore) break
            delay(PURGE_POLL_MS)
        }
        // Allow restarted GMS / Vending processes to finish initializing with the new profile.
        delay(POST_PURGE_SETTLE_MS)
    }

    private fun isFatalPlayError(kind: PlayIntegrityErrorKind): Boolean = when (kind) {
        PlayIntegrityErrorKind.PLAY_STORE_MISSING,
        PlayIntegrityErrorKind.NO_ACCOUNT,
        PlayIntegrityErrorKind.AUTH_FAILED,
        PlayIntegrityErrorKind.NO_NETWORK -> true
        else -> false
    }

    companion object {
        private const val TAG = "PifSmartFinder"
        const val DEFAULT_MAX_PROBES = 8
        private const val CANARY_SKIP_THRESHOLD = 2
        private const val BETA_GEN_SKIP_THRESHOLD = 3
        private const val PURGE_WAIT_TIMEOUT_MS = 2800L
        private const val PURGE_POLL_MS = 150L
        private const val POST_PURGE_SETTLE_MS = 1200L
    }
}
