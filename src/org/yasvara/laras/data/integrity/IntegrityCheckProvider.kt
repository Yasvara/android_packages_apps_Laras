/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.laras.data.integrity

import android.content.ContentProvider
import android.content.ContentValues
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.Process
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject

/**
 * Synchronous CLI / IPC entrypoint for real Play Store Play Integrity + local
 * attestation diagnostics:
 *
 *   adb shell content call --uri content://org.yasvara.laras.integrity --method check
 *   adb shell content call --uri content://org.yasvara.laras.integrity --method check --arg play_only
 *
 * Restricted to root (UID 0), adb shell (UID 2000), and platform-signed callers
 * holding {@code yasvara.permission.WRITE_ATTESTATION}.
 */
class IntegrityCheckProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val ctx = context ?: throw IllegalStateException("No context")
        enforceCaller(ctx)
        if (method == METHOD_HEAL) {
            return runHeal(ctx, arg, extras)
        }
        if (method != METHOD_CHECK) {
            return Bundle().apply {
                putString("status", "error")
                putString("error_message", "Unknown method: $method (supported: check, heal)")
            }
        }
        val playOnly = arg == "play_only" || extras?.getBoolean("play_only", false) == true
        val timeoutMs = extras?.getLong("timeout_ms", DEFAULT_TIMEOUT_MS) ?: DEFAULT_TIMEOUT_MS
        val forceRev = extras?.getBoolean("force_revocation", true) ?: true

        return runBlocking {
            if (playOnly) {
                val verdict = PlayIntegrityClient(ctx).check(timeoutMs)
                bundleOf(verdict, local = null)
            } else {
                val store = SecureStore(ctx.contentResolver)
                val keybox = KeyboxRepository(ctx, store)
                val report = IntegrityChecker(ctx, keybox).run(forceRevocation = forceRev)
                bundleOf(report.playVerdict, local = report)
            }
        }
    }

    private fun enforceCaller(ctx: android.content.Context) {
        val uid = Binder.getCallingUid()
        if (uid == 0 || uid == Process.SHELL_UID) return
        if (ctx.checkCallingPermission(PERMISSION_WRITE) == PackageManager.PERMISSION_GRANTED) return
        throw SecurityException("Caller UID $uid lacks $PERMISSION_WRITE")
    }

    private fun bundleOf(verdict: PlayStoreVerdict, local: IntegrityReport?): Bundle {
        val json = JSONObject()
        val out = Bundle()

        when (verdict) {
            is PlayStoreVerdict.Success -> {
                out.putString("status", "ok")
                out.putString("tier", verdict.tier.name)
                out.putString("labels", verdict.labelsRaw)
                out.putStringArrayList("labels_list", ArrayList(verdict.labels))
                out.putString("fingerprint", verdict.fingerprint)
                out.putString("brand", verdict.brand)
                out.putString("device", verdict.device)
                out.putString("model", verdict.model)
                out.putString("test_id", verdict.testId)
                out.putLong("checked_at", verdict.checkedAt)
                out.putString("play_protect_cert", verdict.playProtectCert.name)
                out.putBoolean("play_protect_cert_healed", verdict.playProtectCertHealed)
                out.putString("report", verdict.formattedReport())

                json.put("status", "ok")
                json.put("tier", verdict.tier.name)
                json.put("labels", JSONArray(verdict.labels))
                json.put("labels_raw", verdict.labelsRaw)
                json.put("fingerprint", verdict.fingerprint)
                json.put("brand", verdict.brand)
                json.put("device", verdict.device)
                json.put("model", verdict.model)
                json.put("test_id", verdict.testId)
                json.put("checked_at", verdict.checkedAt)
                json.put("play_protect_cert", verdict.playProtectCert.name)
                json.put("play_protect_cert_healed", verdict.playProtectCertHealed)
            }
            is PlayStoreVerdict.Failure -> {
                out.putString("status", "error")
                out.putString("error_kind", verdict.kind.name)
                out.putInt("error_code", verdict.code)
                out.putString("error_message", verdict.detail)

                json.put("status", "error")
                json.put("error_kind", verdict.kind.name)
                json.put("error_code", verdict.code)
                json.put("error_message", verdict.detail)
            }
        }

        if (local != null) {
            val localObj = JSONObject().apply {
                put("tier", local.tier.name)
                put("origin", local.origin.name)
                put("strongbox", local.strongBox)
                val checksObj = JSONObject()
                for (c in local.checks) {
                    checksObj.put(
                        c.check.name.lowercase(),
                        if (c.detail.isNullOrEmpty()) c.state.name else "${c.state.name}:${c.detail}",
                    )
                }
                put("checks", checksObj)
            }
            json.put("local_attestation", localObj)
            out.putString("local_tier", local.tier.name)
            out.putString("local_origin", local.origin.name)
        }

        out.putString("json", json.toString())
        return out
    }

    override fun query(
        uri: Uri, projection: Array<out String>?, selection: String?,
        selectionArgs: Array<out String>?, sortOrder: String?,
    ): Cursor? = null

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(
        uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?,
    ): Int = 0

    private fun runHeal(ctx: android.content.Context, arg: String?, extras: Bundle?): Bundle {
        val force = arg == "force" || extras?.getBoolean("force", false) == true
        val maxProbes = extras?.getInt("max_probes", PifSmartFinder.DEFAULT_MAX_PROBES)
            ?: PifSmartFinder.DEFAULT_MAX_PROBES
        val store = SecureStore(ctx.contentResolver)
        val pif = PifRepository(ctx, store)
        val keybox = KeyboxRepository(ctx, store)
        val finder = PifSmartFinder(ctx, store, pif, keybox)
        val res = runBlocking { finder.findWorking(forceProbe = force, maxProbes = maxProbes) }
        val json = JSONObject()
        val out = Bundle()
        when (res) {
            is PifSmartFinder.Result.AlreadyOptimal -> {
                out.putString("status", "ok")
                out.putString("action", "already_optimal")
                out.putString("tier", res.verdict.tier.name)
                out.putString("device", res.stored.profile.device)
                out.putString("fingerprint", res.stored.profile.fingerprint)
                out.putInt("probes", 0)
                json.put("status", "ok").put("action", "already_optimal")
                    .put("tier", res.verdict.tier.name)
                    .put("device", res.stored.profile.device)
                    .put("fingerprint", res.stored.profile.fingerprint)
                    .put("probes", 0)
            }
            is PifSmartFinder.Result.Healed -> {
                out.putString("status", "ok")
                out.putString("action", "healed")
                out.putString("tier", res.verdict.tier.name)
                out.putString("device", res.stored.profile.device)
                out.putString("fingerprint", res.stored.profile.fingerprint)
                out.putInt("probes", res.probes)
                json.put("status", "ok").put("action", "healed")
                    .put("tier", res.verdict.tier.name)
                    .put("device", res.stored.profile.device)
                    .put("fingerprint", res.stored.profile.fingerprint)
                    .put("probes", res.probes)
            }
            is PifSmartFinder.Result.Improved -> {
                out.putString("status", "ok")
                out.putString("action", "improved")
                out.putString("tier", res.verdict.tier.name)
                out.putString("device", res.stored.profile.device)
                out.putString("fingerprint", res.stored.profile.fingerprint)
                out.putInt("probes", res.probes)
                json.put("status", "ok").put("action", "improved")
                    .put("tier", res.verdict.tier.name)
                    .put("device", res.stored.profile.device)
                    .put("fingerprint", res.stored.profile.fingerprint)
                    .put("probes", res.probes)
            }
            is PifSmartFinder.Result.KeyboxInvalid -> {
                out.putString("status", "error")
                out.putString("action", "keybox_invalid")
                out.putString("error_message", res.reason)
                json.put("status", "error").put("action", "keybox_invalid").put("error_message", res.reason)
            }
            is PifSmartFinder.Result.Unavailable -> {
                out.putString("status", "error")
                out.putString("action", "unavailable")
                out.putString("error_kind", res.failure.kind.name)
                out.putString("error_message", res.failure.detail)
                json.put("status", "error").put("action", "unavailable")
                    .put("error_kind", res.failure.kind.name).put("error_message", res.failure.detail)
            }
            is PifSmartFinder.Result.Exhausted -> {
                out.putString("status", "exhausted")
                out.putString("action", "exhausted")
                out.putString("target", res.target.name)
                out.putInt("probes", res.probes)
                json.put("status", "exhausted").put("action", "exhausted")
                    .put("target", res.target.name).put("probes", res.probes)
            }
        }
        out.putString("json", json.toString())
        return out
    }

    private companion object {
        const val METHOD_CHECK = "check"
        const val METHOD_HEAL = "heal"
        const val PERMISSION_WRITE = "yasvara.permission.WRITE_ATTESTATION"
        const val DEFAULT_TIMEOUT_MS = 25_000L
    }
}
