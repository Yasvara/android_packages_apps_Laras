/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.laras.ui.integrity

import org.yasvara.laras.data.integrity.AttestAlgorithm
import org.yasvara.laras.data.integrity.AttestationMode
import org.yasvara.laras.data.integrity.AttestationService
import org.yasvara.laras.data.integrity.IntegrityReport
import org.yasvara.laras.data.integrity.GoogleDevice
import org.yasvara.laras.data.integrity.KeyAttestationInspection
import org.yasvara.laras.data.integrity.KeyboxInfo
import org.yasvara.laras.data.integrity.PifChannel
import org.yasvara.laras.data.integrity.PifProfile
import org.yasvara.laras.data.integrity.PlayStoreVerdict
import org.yasvara.laras.data.integrity.Revocation
import org.yasvara.laras.data.integrity.StoredPif
import org.yasvara.laras.data.integrity.Tier

/** A result the user should still see after the action that caused it has finished. */
data class Notice(val text: String, val error: Boolean = false)

data class PifUi(
    val stored: StoredPif? = null,
    val enabled: Boolean = true,
    val customUrl: String = "",
    val updating: Boolean = false,
    /** Live progress label while [PifSmartFinder] probes candidates (null when idle). */
    val probeProgress: String? = null,
    val notice: Notice? = null,
    val channel: PifChannel = PifChannel.STABLE,
    val devices: List<PifProfile> = emptyList(),
    /** Live Pixel list from Google; the profile library stays as history. */
    val googleDevices: List<GoogleDevice> = emptyList(),
    /** Highest live-verified tier per device codename on the current keybox scope. */
    val verifiedDevices: Map<String, Tier> = emptyMap(),
    val activeDevice: String = "",
    val devicesLoading: Boolean = false,
    val autoRotate: Boolean = true,
)

data class KeyboxUi(
    val info: KeyboxInfo? = null,
    val revocation: Revocation = Revocation.Unknown(),
    val enabled: Boolean = true,
    val checking: Boolean = false,
    val busy: Boolean = false,
    /** True only during the cancellable download, not during service publication. */
    val syncing: Boolean = false,
    val notice: Notice? = null,
    /** True when the remote provider asked for browser verification or failed with an HTTP status. */
    val suggestBrowser: Boolean = false,
    /** True while the private key still sits in Settings (service unreachable). */
    val interim: Boolean = false,
    /** RKP keybox auto-renewal toggle and the in-flight manual renewal. */
    val autoRotate: Boolean = false,
    val renewing: Boolean = false,
)

data class CheckUi(val running: Boolean = false, val report: IntegrityReport? = null)

data class KeyAttestationUi(
    val running: Boolean = false,
    val mode: AttestationMode = AttestationMode.LIVE_TEE,
    val algorithm: AttestAlgorithm = AttestAlgorithm.EC_P256,
    val includeDeviceProps: Boolean = false,
    val customChallenge: String = "",
    val keyboxChainIndex: Int = 0,
    val inspection: KeyAttestationInspection? = null,
    val strongBoxSupported: Boolean = false,
)

data class PifExportUi(
    val loadingDeviceId: String? = null,
    val readyProfile: PifProfile? = null,
    val notice: Notice? = null,
)

enum class Health { READY, ATTENTION, OFF }

/** What carries the verdict: a keybox answers attestation, else the profile stands in for it. */
enum class IntegrityPath { KEYBOX, PROFILE, NONE }

/** The one thing worth fixing first, shown as a banner with a single action. */
enum class Issue { KEYBOX_REVOKED, KEYBOX_EXPIRED, WEAK_VERDICT, STALE_PROFILE }

data class IntegrityUiState(
    val loaded: Boolean = false,
    val pif: PifUi = PifUi(),
    val keybox: KeyboxUi = KeyboxUi(),
    val targetCount: Int = 0,
    val check: CheckUi = CheckUi(),
    val attestation: KeyAttestationUi = KeyAttestationUi(),
    val pifExport: PifExportUi = PifExportUi(),
    val runtimeStatus: AttestationService.RuntimeStatus? = null,
    val restartPending: Boolean = false,
) {
    val issue: Issue?
        get() = when {
            keybox.enabled && keybox.revocation is Revocation.Revoked -> Issue.KEYBOX_REVOKED
            keybox.enabled && keybox.info?.expired == true -> Issue.KEYBOX_EXPIRED
            pif.enabled && verdictBelowTarget -> Issue.WEAK_VERDICT
            (pif.stored?.profile?.patchAgeDays() ?: 0L) > STALE_PROFILE_DAYS -> Issue.STALE_PROFILE
            else -> null
        }

    private val verdictBelowTarget: Boolean
        get() {
            val tier = verdictTier ?: return false
            return if (keyboxUsable) tier != Tier.STRONG else (tier == Tier.NONE || tier == Tier.BASIC)
        }

    val keyboxUsable: Boolean
        get() = keybox.enabled && keybox.info?.expired == false &&
            keybox.revocation !is Revocation.Revoked

    val path: IntegrityPath
        get() = when {
            keyboxUsable -> IntegrityPath.KEYBOX
            pif.enabled && pif.stored != null -> IntegrityPath.PROFILE
            else -> IntegrityPath.NONE
        }

    val playVerdict: PlayStoreVerdict?
        get() = check.report?.playVerdict

    /**
     * Real Play Integrity verdict tier returned by Google Play Store's own
     * IntegrityService + FDFE decode API; null until a live check succeeds.
     */
    val verdictTier: Tier?
        get() = check.report?.playTier

    val health: Health
        get() = when {
            issue != null -> Health.ATTENTION
            playVerdict is PlayStoreVerdict.Failure -> Health.ATTENTION
            verdictTier == Tier.NONE || verdictTier == Tier.BASIC -> Health.ATTENTION
            !pif.enabled && !keybox.enabled && verdictTier == null -> Health.OFF
            else -> Health.READY
        }

    private companion object {
        const val STALE_PROFILE_DAYS = 120L
    }
}
