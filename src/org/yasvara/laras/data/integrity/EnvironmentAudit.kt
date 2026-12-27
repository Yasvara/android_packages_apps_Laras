/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.laras.data.integrity

import android.content.Context
import android.os.Build
import android.os.SystemProperties
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class PropAuditItem(
    val key: String,
    val value: String,
    val expected: String,
    val severity: AuditSeverity,
    val note: String,
)

data class EnvironmentAuditReport(
    val auditedAt: Long,
    val items: List<PropAuditItem>,
    val patchOverrides: Map<String, String>,
    val runtimeStatus: AttestationService.RuntimeStatus?,
    val activeKeybox: AttestationService.RemoteInfo?,
    val activePif: PifProfile?,
    val spoofMode: Int,
    val targetCount: Int,
) {
    val passCount: Int get() = items.count { it.severity == AuditSeverity.PASS }
    val warnCount: Int get() = items.count { it.severity == AuditSeverity.WARN }
    val failCount: Int get() = items.count { it.severity == AuditSeverity.FAIL }

    fun toJson(): JSONObject = JSONObject().apply {
        put("audited_at", auditedAt)
        put("summary", JSONObject().apply {
            put("pass", passCount)
            put("warn", warnCount)
            put("fail", failCount)
            put("spoof_mode", spoofMode)
            put("target_count", targetCount)
        })
        runtimeStatus?.let { st ->
            put("runtime", JSONObject().apply {
                put("boot_digest_ready", st.bootDigestReady)
                put("boot_source", st.bootSource)
                put("keybox_loaded", st.keyboxLoaded)
                put("rkp_manufacturer", st.rkpManufacturer)
                put("pif_enabled", st.pifEnabled)
                put("trickystore_enabled", st.trickystoreEnabled)
                put("purge_gen", st.purgeGen)
            })
        }
        activeKeybox?.let { kb ->
            put("active_keybox", JSONObject().apply {
                put("algorithm", kb.algorithm)
                put("serial_hex", kb.serialHex)
                put("issuer", kb.issuer)
                put("not_after", kb.notAfter)
                put("chain_length", kb.chainLength)
                put("has_private_key", kb.hasPrivateKey)
                put("rkp_manufacturer", kb.rkpManufacturer)
                put("rkp_cert_status", kb.rkpCertStatus)
                put("rkp_vb_state", kb.rkpVbState)
            })
        }
        activePif?.let { p ->
            put("active_pif", JSONObject(p.allFields()))
        }
        if (patchOverrides.isNotEmpty()) {
            put("patch_overrides", JSONObject().apply {
                for ((k, v) in patchOverrides) put(k, v)
            })
        }
        put("props", JSONArray().apply {
            for (it in items) {
                put(JSONObject().apply {
                    put("key", it.key)
                    put("value", it.value)
                    put("expected", it.expected)
                    put("severity", it.severity.name)
                    put("note", it.note)
                })
            }
        })
    }

    fun toText(): String = buildString {
        appendLine("=== YASVARA ENVIRONMENT & PROP LEAK AUDIT ===")
        appendLine("Summary: $passCount PASS, $warnCount WARN, $failCount FAIL")
        runtimeStatus?.let { st ->
            appendLine(
                "Engine: keyboxLoaded=${st.keyboxLoaded}, tricky=${st.trickystoreEnabled}, " +
                    "pif=${st.pifEnabled}, bootDigest=${st.bootDigestReady}(${st.bootSource}), purgeGen=${st.purgeGen}"
            )
        }
        if (patchOverrides.isNotEmpty()) {
            appendLine("Patch Overrides: ${patchOverrides.entries.joinToString { "${it.key}=${it.value}" }}")
        }
        appendLine()
        for (item in items) {
            appendLine("[${item.severity.name}] ${item.key} = ${item.value.ifEmpty { "(empty)" }} (expected: ${item.expected})")
            if (item.note.isNotEmpty()) appendLine("    ${item.note}")
        }
    }
}

object EnvironmentAudit {

    fun parsePatchOverrides(store: SecureStore): Map<String, String> {
        val raw = store.getString(IntegrityKeys.TS_PATCH_OVERRIDE).trim()
        if (raw.isEmpty()) return emptyMap()
        if (!raw.startsWith("{")) return mapOf("*" to raw)
        return try {
            val o = JSONObject(raw)
            buildMap {
                for (k in o.keys()) {
                    val v = o.optString(k).trim()
                    if (v.isNotEmpty()) put(k, v)
                }
            }
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun run(context: Context): EnvironmentAuditReport {
        val store = SecureStore(context.contentResolver)
        val pifRepo = PifRepository(context, store)
        val targetsRepo = TargetsRepository(context, store)
        val activePif = pifRepo.current()?.profile
        val runtime = AttestationService.status()
        val keybox = AttestationService.info()
        val overrides = parsePatchOverrides(store)
        val spoofMode = store.getInt(IntegrityKeys.SPOOF_MODE, IntegrityKeys.MODE_AUTO)
        val targets = targetsRepo.selected()

        val items = buildList {
            fun prop(key: String) = SystemProperties.get(key, "").trim()

            // 1. Verified Boot & Bootloader properties
            val vbState = prop("ro.boot.verifiedbootstate")
            add(
                PropAuditItem(
                    key = "ro.boot.verifiedbootstate",
                    value = vbState,
                    expected = "green",
                    severity = if (vbState.equals("green", true)) AuditSeverity.PASS else AuditSeverity.FAIL,
                    note = if (vbState.equals("green", true)) "Verified boot prop reports green."
                    else "Non-green boot state can be read by native detectors unless masked.",
                )
            )

            val flashLocked = prop("ro.boot.flash.locked")
            add(
                PropAuditItem(
                    key = "ro.boot.flash.locked",
                    value = flashLocked,
                    expected = "1",
                    severity = if (flashLocked == "1") AuditSeverity.PASS else AuditSeverity.FAIL,
                    note = if (flashLocked == "1") "Bootloader lock prop reports locked."
                    else "Reports unlocked bootloader (0/empty).",
                )
            )

            val vbDeviceState = prop("ro.boot.vbmeta.device_state")
            add(
                PropAuditItem(
                    key = "ro.boot.vbmeta.device_state",
                    value = vbDeviceState,
                    expected = "locked",
                    severity = if (vbDeviceState.equals("locked", true)) AuditSeverity.PASS else AuditSeverity.WARN,
                    note = if (vbDeviceState.equals("locked", true)) "VBMeta device state reports locked."
                    else "Reports '$vbDeviceState' (unlocked state visible to native checks).",
                )
            )

            val oemUnlock = prop("sys.oem_unlock_allowed")
            add(
                PropAuditItem(
                    key = "sys.oem_unlock_allowed",
                    value = oemUnlock,
                    expected = "0",
                    severity = if (oemUnlock.isEmpty() || oemUnlock == "0") AuditSeverity.PASS else AuditSeverity.WARN,
                    note = if (oemUnlock == "1") "OEM unlocking toggle is enabled in Developer Options."
                    else "OEM unlock flag not exposed as enabled.",
                )
            )

            // 2. Boot Digest alignment
            val hostDigest = prop("ro.boot.vbmeta.digest").lowercase(Locale.US)
            val yvDigest = prop("persist.sys.yasvara.boot_digest").lowercase(Locale.US)
            add(
                PropAuditItem(
                    key = "ro.boot.vbmeta.digest",
                    value = if (hostDigest.length > 16) "${hostDigest.take(16)}… (${hostDigest.length / 2}B)" else hostDigest,
                    expected = "32B hex / synced",
                    severity = when {
                        hostDigest.length == 64 -> AuditSeverity.PASS
                        yvDigest.length == 64 -> AuditSeverity.INFO
                        else -> AuditSeverity.WARN
                    },
                    note = when {
                        hostDigest.isNotEmpty() && yvDigest.isNotEmpty() && hostDigest == yvDigest ->
                            "Matches persist.sys.yasvara.boot_digest."
                        hostDigest.isNotEmpty() && yvDigest.isNotEmpty() ->
                            "Differs from persist.sys.yasvara.boot_digest (${yvDigest.take(16)}…)."
                        hostDigest.isNotEmpty() ->
                            "Verified boot digest present from bootloader."
                        yvDigest.isNotEmpty() ->
                            "Host prop empty; Yasvara service supplies cached digest (${yvDigest.take(16)}…)."
                        else -> "Neither host nor Yasvara boot digest is populated."
                    },
                )
            )

            // 3. Build & Debug surface
            val debuggable = prop("ro.debuggable")
            add(
                PropAuditItem(
                    key = "ro.debuggable",
                    value = debuggable,
                    expected = "0",
                    severity = if (debuggable == "0") AuditSeverity.PASS else AuditSeverity.WARN,
                    note = if (debuggable == "0") "Non-debuggable build."
                    else "userdebug build (ro.debuggable=1); banking/anti-cheat apps may flag if not hidden.",
                )
            )

            val secure = prop("ro.secure")
            add(
                PropAuditItem(
                    key = "ro.secure",
                    value = secure,
                    expected = "1",
                    severity = if (secure == "1") AuditSeverity.PASS else AuditSeverity.FAIL,
                    note = if (secure == "1") "adbd secure mode enabled." else "ro.secure != 1.",
                )
            )

            val buildTags = prop("ro.build.tags")
            add(
                PropAuditItem(
                    key = "ro.build.tags",
                    value = buildTags,
                    expected = "release-keys",
                    severity = if (buildTags == "release-keys") AuditSeverity.PASS else AuditSeverity.FAIL,
                    note = if (buildTags == "release-keys") "Signed with release-keys."
                    else "test-keys / dev-keys detected — fails Play Integrity.",
                )
            )

            val buildType = prop("ro.build.type")
            add(
                PropAuditItem(
                    key = "ro.build.type",
                    value = buildType,
                    expected = "user",
                    severity = if (buildType == "user") AuditSeverity.PASS else AuditSeverity.INFO,
                    note = if (buildType == "user") "Production user build."
                    else "Running $buildType build (normal for dev; GMS gets spoofed to 'user' via PIF).",
                )
            )

            val cryptoState = prop("ro.crypto.state")
            add(
                PropAuditItem(
                    key = "ro.crypto.state",
                    value = cryptoState,
                    expected = "encrypted",
                    severity = if (cryptoState == "encrypted") AuditSeverity.PASS else AuditSeverity.WARN,
                    note = if (cryptoState == "encrypted") "Data partition encrypted." else "Storage not encrypted.",
                )
            )

            // 4. Active PIF vs Host Build comparison
            if (activePif != null) {
                add(
                    PropAuditItem(
                        key = "PIF vs Host Model",
                        value = "${activePif.model} (${activePif.device}) vs ${Build.MODEL} (${Build.DEVICE})",
                        expected = "PIF active for GMS",
                        severity = AuditSeverity.INFO,
                        note = "PIF fingerprint: ${activePif.fingerprint}",
                    )
                )
                val hostPatch = Build.VERSION.SECURITY_PATCH.orEmpty()
                val pifPatch = activePif.securityPatch
                val patchMatch = hostPatch.isNotEmpty() && pifPatch.isNotEmpty() && hostPatch == pifPatch
                add(
                    PropAuditItem(
                        key = "Security Patch (Host vs PIF)",
                        value = "Host=$hostPatch | PIF=$pifPatch",
                        expected = "Aligned or PIF < 1y",
                        severity = if (patchMatch) AuditSeverity.PASS else AuditSeverity.INFO,
                        note = if (patchMatch) "Host OS and PIF security patches match."
                        else "Host OS and PIF patch dates differ (normal if PIF is Pixel beta/canary).",
                    )
                )
            } else {
                add(
                    PropAuditItem(
                        key = "Active PIF Profile",
                        value = "(none)",
                        expected = "Valid Pixel PIF",
                        severity = AuditSeverity.WARN,
                        note = "No custom PIF profile configured in Settings.Secure.",
                    )
                )
            }

            // 5. Patch Override check
            if (overrides.isNotEmpty()) {
                val pifPatch = activePif?.securityPatch.orEmpty()
                val globalOv = overrides["*"] ?: overrides[TargetsRepository.GMS]
                val mismatch = globalOv != null && pifPatch.isNotEmpty() && globalOv != pifPatch
                add(
                    PropAuditItem(
                        key = "TrickyStore Patch Override",
                        value = overrides.entries.joinToString(", ") { "${it.key}=${it.value}" },
                        expected = "Matches PIF or empty",
                        severity = if (mismatch) AuditSeverity.WARN else AuditSeverity.INFO,
                        note = if (mismatch) "Patch override ($globalOv) differs from Active PIF ($pifPatch)."
                        else "Per-package patch override active.",
                    )
                )
            }
        }

        return EnvironmentAuditReport(
            auditedAt = System.currentTimeMillis(),
            items = items,
            patchOverrides = overrides,
            runtimeStatus = runtime,
            activeKeybox = keybox,
            activePif = activePif,
            spoofMode = spoofMode,
            targetCount = targets.size,
        )
    }
}
