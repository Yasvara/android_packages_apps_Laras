/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.laras.data.integrity

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Parcel
import android.os.ResultReceiver
import android.security.yasvara.YasvaraPlayIntegrityBridge
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

enum class PlayIntegrityErrorKind {
    PLAY_STORE_MISSING,
    NO_ACCOUNT,
    AUTH_FAILED,
    NO_NETWORK,
    INTEGRITY_API,
    HTTP,
    TIMEOUT,
    BUSY,
    OTHER,
}

enum class PlayProtectCert {
    CERTIFIED,
    UNCERTIFIED,
    UNAVAILABLE,
    UNKNOWN,
}

sealed interface PlayStoreVerdict {
    data class Success(
        val labels: List<String>,
        val labelsRaw: String,
        val fingerprint: String,
        val brand: String,
        val device: String,
        val model: String,
        val testId: String,
        val checkedAt: Long,
        val playProtectCert: PlayProtectCert = PlayProtectCert.UNKNOWN,
        val playProtectCertHealed: Boolean = false,
    ) : PlayStoreVerdict {
        val meetsBasic: Boolean get() = LABEL_BASIC in labels
        val meetsDevice: Boolean get() = LABEL_DEVICE in labels
        val meetsStrong: Boolean get() = LABEL_STRONG in labels

        val tier: Tier
            get() = when {
                meetsStrong -> Tier.STRONG
                meetsDevice -> Tier.DEVICE
                meetsBasic -> Tier.BASIC
                else -> Tier.NONE
            }

        /** Formats identically to Play Store's Developer Options › Play Integrity dialog. */
        fun formattedReport(): String = buildString {
            appendLine("Labels: ${labelsRaw.ifEmpty { labels.toString() }}")
            appendLine("Build fingerprint: $fingerprint")
            appendLine("Brand: $brand")
            appendLine("Device: $device")
            appendLine("Model: $model")
            append("TestId: $testId")
            if (playProtectCert != PlayProtectCert.UNKNOWN) {
                appendLine()
                append("Play Protect certification: ${playProtectCert.name}")
                if (playProtectCertHealed) append(" (auto-healed)")
            }
        }
    }

    data class Failure(
        val kind: PlayIntegrityErrorKind,
        val code: Int = 0,
        val detail: String = "",
    ) : PlayStoreVerdict

    companion object {
        const val LABEL_BASIC = "MEETS_BASIC_INTEGRITY"
        const val LABEL_DEVICE = "MEETS_DEVICE_INTEGRITY"
        const val LABEL_STRONG = "MEETS_STRONG_INTEGRITY"
    }
}

/**
 * Queries real Play Integrity verdicts from Google Play Store's own
 * IntegrityService + FDFE {@code /fdfe/decodeintegritytoken} API via
 * {@link YasvaraPlayIntegrityBridge}.
 */
class PlayIntegrityClient(private val context: Context) {

    suspend fun check(timeoutMs: Long = CHECK_TIMEOUT_MS): PlayStoreVerdict =
        withContext(Dispatchers.IO) {
            if (!isPlayStoreInstalled()) {
                return@withContext PlayStoreVerdict.Failure(
                    PlayIntegrityErrorKind.PLAY_STORE_MISSING,
                    detail = "com.android.vending not installed",
                )
            }

            val connected = CompletableDeferred<Boolean>()
            val conn = object : ServiceConnection {
                override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                    connected.complete(true)
                }

                override fun onServiceDisconnected(name: ComponentName?) {
                    connected.complete(false)
                }

                override fun onBindingDied(name: ComponentName?) {
                    connected.complete(false)
                }

                override fun onNullBinding(name: ComponentName?) {
                    connected.complete(false)
                }
            }

            // Binding to Vending's IntegrityService ensures com.android.vending is awake
            // (with YasvaraPlayIntegrityBridge registered) and stays active until the
            // remote decode completes.
            val bound = tryBindIntegrityService(conn)
            try {
                if (bound) {
                    withTimeoutOrNull(WAKE_TIMEOUT_MS) { connected.await() }
                }

                val result = CompletableDeferred<PlayStoreVerdict>()
                val localReceiver = object : ResultReceiver(Handler(Looper.getMainLooper())) {
                    override fun onReceiveResult(resultCode: Int, resultData: Bundle?) {
                        result.complete(parseResult(resultCode, resultData))
                    }
                }
                val remoteReceiver = toCrossProcessReceiver(localReceiver)

                val intent = Intent(YasvaraPlayIntegrityBridge.ACTION_CHECK).apply {
                    setPackage(PKG_VENDING)
                    addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
                    putExtra(YasvaraPlayIntegrityBridge.EXTRA_RECEIVER, remoteReceiver)
                    putExtra(YasvaraPlayIntegrityBridge.EXTRA_TIMEOUT_MS, timeoutMs)
                }
                context.sendBroadcast(intent)

                withTimeoutOrNull(timeoutMs + 3_000L) { result.await() }
                    ?: PlayStoreVerdict.Failure(
                        PlayIntegrityErrorKind.TIMEOUT,
                        detail = "No response from Play Store integrity bridge",
                    )
            } catch (e: Exception) {
                PlayStoreVerdict.Failure(
                    PlayIntegrityErrorKind.OTHER,
                    detail = e.message ?: e.javaClass.simpleName,
                )
            } finally {
                if (bound) {
                    runCatching { context.unbindService(conn) }
                }
            }
        }

    private fun isPlayStoreInstalled(): Boolean = try {
        context.packageManager.getPackageInfo(PKG_VENDING, 0) != null
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    private fun tryBindIntegrityService(conn: ServiceConnection): Boolean {
        val explicit = Intent(INTEGRITY_SERVICE_ACTION)
            .setComponent(ComponentName(PKG_VENDING, INTEGRITY_SERVICE_CLASS))
        if (runCatching { context.bindService(explicit, conn, Context.BIND_AUTO_CREATE) }.getOrDefault(false)) {
            return true
        }
        val implicit = Intent(INTEGRITY_SERVICE_ACTION).setPackage(PKG_VENDING)
        return runCatching { context.bindService(implicit, conn, Context.BIND_AUTO_CREATE) }.getOrDefault(false)
    }

    private fun toCrossProcessReceiver(local: ResultReceiver): ResultReceiver {
        val p = Parcel.obtain()
        return try {
            local.writeToParcel(p, 0)
            p.setDataPosition(0)
            ResultReceiver.CREATOR.createFromParcel(p)
        } finally {
            p.recycle()
        }
    }

    private fun parseResult(resultCode: Int, data: Bundle?): PlayStoreVerdict {
        if (data == null) {
            return PlayStoreVerdict.Failure(PlayIntegrityErrorKind.OTHER, detail = "Empty response")
        }
        if (resultCode == YasvaraPlayIntegrityBridge.RESULT_OK) {
            val labels = data.getStringArrayList(YasvaraPlayIntegrityBridge.EXTRA_LABELS).orEmpty()
            val labelsRaw = data.getString(YasvaraPlayIntegrityBridge.EXTRA_LABELS_RAW)
                ?: labels.toString()
            val rawCert = data.getString(YasvaraPlayIntegrityBridge.EXTRA_PLAY_PROTECT_CERT).orEmpty()
            val cert = when (rawCert) {
                YasvaraPlayIntegrityBridge.CERT_CERTIFIED -> PlayProtectCert.CERTIFIED
                YasvaraPlayIntegrityBridge.CERT_UNCERTIFIED -> PlayProtectCert.UNCERTIFIED
                YasvaraPlayIntegrityBridge.CERT_UNAVAILABLE -> PlayProtectCert.UNAVAILABLE
                else -> PlayProtectCert.UNKNOWN
            }
            val certHealed = data.getBoolean(
                YasvaraPlayIntegrityBridge.EXTRA_PLAY_PROTECT_CERT_HEALED,
                false,
            )
            return PlayStoreVerdict.Success(
                labels = labels,
                labelsRaw = labelsRaw,
                fingerprint = data.getString(YasvaraPlayIntegrityBridge.EXTRA_FINGERPRINT).orEmpty(),
                brand = data.getString(YasvaraPlayIntegrityBridge.EXTRA_BRAND).orEmpty(),
                device = data.getString(YasvaraPlayIntegrityBridge.EXTRA_DEVICE).orEmpty(),
                model = data.getString(YasvaraPlayIntegrityBridge.EXTRA_MODEL).orEmpty(),
                testId = data.getString(YasvaraPlayIntegrityBridge.EXTRA_TEST_ID).orEmpty(),
                checkedAt = data.getLong(
                    YasvaraPlayIntegrityBridge.EXTRA_CHECKED_AT,
                    System.currentTimeMillis(),
                ),
                playProtectCert = cert,
                playProtectCertHealed = certHealed,
            )
        }
        val rawKind = data.getString(YasvaraPlayIntegrityBridge.EXTRA_ERROR_KIND).orEmpty()
        val code = data.getInt(YasvaraPlayIntegrityBridge.EXTRA_ERROR_CODE, 0)
        val msg = data.getString(YasvaraPlayIntegrityBridge.EXTRA_ERROR_MESSAGE).orEmpty()
        val kind = when (rawKind) {
            YasvaraPlayIntegrityBridge.ERR_NO_ACCOUNT -> PlayIntegrityErrorKind.NO_ACCOUNT
            YasvaraPlayIntegrityBridge.ERR_AUTH -> PlayIntegrityErrorKind.AUTH_FAILED
            YasvaraPlayIntegrityBridge.ERR_NETWORK -> PlayIntegrityErrorKind.NO_NETWORK
            YasvaraPlayIntegrityBridge.ERR_INTEGRITY_API ->
                if (code == -3) PlayIntegrityErrorKind.NO_NETWORK
                else if (code == -4) PlayIntegrityErrorKind.NO_ACCOUNT
                else PlayIntegrityErrorKind.INTEGRITY_API
            YasvaraPlayIntegrityBridge.ERR_HTTP -> PlayIntegrityErrorKind.HTTP
            YasvaraPlayIntegrityBridge.ERR_TIMEOUT -> PlayIntegrityErrorKind.TIMEOUT
            YasvaraPlayIntegrityBridge.ERR_BUSY -> PlayIntegrityErrorKind.BUSY
            else -> PlayIntegrityErrorKind.OTHER
        }
        return PlayStoreVerdict.Failure(kind, code, msg)
    }

    private companion object {
        const val PKG_VENDING = "com.android.vending"
        const val INTEGRITY_SERVICE_ACTION =
            "com.google.android.play.core.integrityservice.BIND_INTEGRITY_SERVICE"
        const val INTEGRITY_SERVICE_CLASS =
            "com.google.android.finsky.integrityservice.IntegrityService"
        const val WAKE_TIMEOUT_MS = 5_000L
        const val CHECK_TIMEOUT_MS = 25_000L
    }
}
