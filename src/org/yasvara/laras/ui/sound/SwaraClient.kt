/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.laras.ui.sound

import android.app.yasvara.ISwaraListener
import android.app.yasvara.ISwaraManager
import android.app.yasvara.Swara
import android.os.Bundle
import android.util.Log

private const val TAG = "LarasSwara"

/**
 * Safe wrapper around the ROM-provided [Swara] framework service so composables never reference
 * compileOnly framework classes directly (which would trigger [NoClassDefFoundError] on stock
 * Android builds via Kotlin's generated checkcast instructions).
 */
internal interface SwaraClient {
    fun getApps(userId: Int): List<Bundle>
    fun getRules(pkg: String, userId: Int): Bundle?
    fun setRules(pkg: String, userId: Int, rules: Bundle)
    fun resetRules(pkg: String, userId: Int)
    fun resetAll(userId: Int)
    fun registerListener(onAppsChanged: (Int) -> Unit): () -> Unit
}

internal object SwaraBridge {
    const val KEY_VOLUME = "volume"
    const val KEY_MUTED = "muted"
    const val KEY_MIC_MUTED = "mic_muted"
    const val KEY_MIC_GAIN = "mic_gain"
    const val KEY_SHARE_MIC = "share_mic_in_call"
    const val KEY_OUTPUT_TYPE = "output_type"
    const val KEY_OUTPUT_ADDRESS = "output_address"
    const val KEY_RESET_ON_CLOSE = "reset_on_close"
    const val KEY_PACKAGE = "package"
    const val KEY_PLAYING = "playing"
    const val KEY_RECORDING = "recording"
    const val KEY_HAS_RULE = "has_rule"
    const val KEY_OUTPUT_AVAILABLE = "output_available"
    const val MAX_MIC_GAIN = 2.0f

    fun connect(): SwaraClient? = try {
        Class.forName("android.app.yasvara.Swara")
        SwaraLiveConnector.connect()
    } catch (_: Throwable) {
        null
    }
}

private object SwaraLiveConnector {
    fun connect(): SwaraClient? {
        val mgr = Swara.get() ?: return null
        return LiveSwaraClient(mgr)
    }
}

private class LiveSwaraClient(private val mgr: ISwaraManager) : SwaraClient {
    override fun getApps(userId: Int): List<Bundle> =
        runCatching { mgr.getApps(userId) }.getOrNull().orEmpty()

    override fun getRules(pkg: String, userId: Int): Bundle? =
        runCatching { mgr.getRules(pkg, userId) }.getOrNull()

    override fun setRules(pkg: String, userId: Int, rules: Bundle) {
        runCatching { mgr.setRules(pkg, userId, rules) }
            .onFailure { Log.w(TAG, "setRules $pkg", it) }
    }

    override fun resetRules(pkg: String, userId: Int) {
        runCatching { mgr.resetRules(pkg, userId) }
            .onFailure { Log.w(TAG, "resetRules $pkg", it) }
    }

    override fun resetAll(userId: Int) {
        runCatching { mgr.resetAll(userId) }
            .onFailure { Log.w(TAG, "resetAll", it) }
    }

    override fun registerListener(onAppsChanged: (Int) -> Unit): () -> Unit {
        val listener = runCatching {
            object : ISwaraListener.Stub() {
                override fun onAppsChanged(user: Int) {
                    onAppsChanged(user)
                }
            }
        }.getOrNull() ?: return {}
        runCatching { mgr.registerListener(listener) }
        return { runCatching { mgr.unregisterListener(listener) } }
    }
}
