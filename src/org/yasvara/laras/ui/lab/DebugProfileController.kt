/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.yasvara.laras.ui.lab

import android.content.Context
import android.os.Build
import android.os.SystemProperties
import android.provider.Settings
import androidx.annotation.StringRes
import java.io.File
import org.yasvara.laras.R

/**
 * Individual on-demand debugging / profiling toggles backed by `persist.yasvara.debug.*`
 * (driven by `init.yasvara-debug.rc`) or `Settings.Global`.
 *
 * UI state for `persist.yasvara.debug.*` is mirrored in `Settings.Secure` (`yasvara_dbg_*`)
 * because Yasvara's integrity hook (`prop_policy.rs`) hides `persist.yasvara.*` reads from
 * app UIDs while still allowing `SystemProperties.set()` to `property_service`.
 *
 * Every toggle defaults to OFF for zero daily battery/CPU overhead and persists across reboots
 * so boot/reboot debugging stays armed until explicitly turned off.
 */
enum class DebugToggle(
    val prop: String?,
    val secureKey: String?,
    @StringRes val titleRes: Int,
    @StringRes val summaryRes: Int,
    val defaultEnabled: Boolean = false,
) {
    PERFETTO(
        prop = "persist.yasvara.debug.perfetto",
        secureKey = "yasvara_dbg_perfetto",
        titleRes = R.string.lab_dbg_perfetto,
        summaryRes = R.string.lab_dbg_perfetto_summary,
    ),
    SIMPLEPERF(
        prop = "persist.yasvara.debug.simpleperf",
        secureKey = "yasvara_dbg_simpleperf",
        titleRes = R.string.lab_dbg_simpleperf,
        summaryRes = R.string.lab_dbg_simpleperf_summary,
    ),
    VERBOSE_LOGS(
        prop = "persist.yasvara.debug.logs",
        secureKey = "yasvara_dbg_logs",
        titleRes = R.string.lab_dbg_logs,
        summaryRes = R.string.lab_dbg_logs_summary,
    ),
    LOGGING(
        prop = "persist.yasvara.debug.logging",
        secureKey = "yasvara_dbg_logging",
        titleRes = R.string.lab_dbg_logging,
        summaryRes = R.string.lab_dbg_logging_summary,
        defaultEnabled = true,
    ),
    PMSG(
        prop = "persist.yasvara.debug.pmsg",
        secureKey = "yasvara_dbg_pmsg",
        titleRes = R.string.lab_dbg_pmsg,
        summaryRes = R.string.lab_dbg_pmsg_summary,
    ),
    SF_TRACE(
        prop = "persist.yasvara.debug.sf_trace",
        secureKey = "yasvara_dbg_sf_trace",
        titleRes = R.string.lab_dbg_sf_trace,
        summaryRes = R.string.lab_dbg_sf_trace_summary,
    ),
    BINDER_STATS(
        prop = null,
        secureKey = null,
        titleRes = R.string.lab_dbg_binder_stats,
        summaryRes = R.string.lab_dbg_binder_stats_summary,
    ),
    PROFCOLLECT(
        prop = "persist.yasvara.debug.profcollect",
        secureKey = "yasvara_dbg_profcollect",
        titleRes = R.string.lab_dbg_profcollect,
        summaryRes = R.string.lab_dbg_profcollect_summary,
    ),
}

data class DebugProfileState(val toggles: Map<DebugToggle, Boolean> = emptyMap()) {
    val activeCount: Int get() = toggles.values.count { it }
    val anyActive: Boolean get() = activeCount > 0
    operator fun get(toggle: DebugToggle): Boolean = toggles[toggle] == true
}

object DebugProfileController {
    private const val BINDER_STATS_KEY = "binder_calls_stats"
    private const val BINDER_STATS_ON = "enabled=true,latency_observer_sharding_modulo=100"
    private const val BINDER_STATS_OFF = "enabled=false"

    /**
     * Shown on userdebug/eng builds even when Yasvara integrity spoofs `ro.build.type=user`
     * and hides `ro.yasvara.*` / `persist.yasvara.*` from app UIDs (`prop_policy.rs`).
     */
    val isAvailable: Boolean
        get() =
            runCatching { File("/system_ext/etc/init/init.yasvara-debug.rc").exists() }
                .getOrDefault(false) ||
                !Build.IS_USER

    fun read(context: Context): DebugProfileState {
        val map = LinkedHashMap<DebugToggle, Boolean>(DebugToggle.entries.size)
        for (toggle in DebugToggle.entries) {
            map[toggle] = readOne(context, toggle)
        }
        return DebugProfileState(map)
    }

    fun set(context: Context, toggle: DebugToggle, enabled: Boolean): DebugProfileState {
        writeOne(context, toggle, enabled)
        return read(context)
    }

    /**
     * Master switch:
     * - Turning ON arms the core profiling preset (Perfetto + Simpleperf + logd).
     * - Turning OFF disables every debug/profiling toggle at once (zero idle overhead).
     */
    fun setMaster(context: Context, enabled: Boolean): DebugProfileState {
        if (enabled) {
            writeOne(context, DebugToggle.PERFETTO, true)
            writeOne(context, DebugToggle.SIMPLEPERF, true)
            writeOne(context, DebugToggle.LOGGING, true)
        } else {
            for (toggle in DebugToggle.entries) {
                writeOne(context, toggle, false)
            }
        }
        return read(context)
    }

    private fun readOne(context: Context, toggle: DebugToggle): Boolean {
        val secureKey = toggle.secureKey
        if (secureKey != null) {
            val fallback = if (toggle.defaultEnabled) 1 else 0
            return runCatching {
                Settings.Secure.getInt(context.contentResolver, secureKey, fallback) == 1
            }.getOrDefault(toggle.defaultEnabled)
        }
        return readBinderStatsEnabled(context)
    }

    private fun writeOne(context: Context, toggle: DebugToggle, enabled: Boolean) {
        val prop = toggle.prop
        val secureKey = toggle.secureKey
        if (prop != null && secureKey != null) {
            runCatching {
                Settings.Secure.putInt(context.contentResolver, secureKey, if (enabled) 1 else 0)
            }
            runCatching { SystemProperties.set(prop, if (enabled) "1" else "0") }
        } else {
            runCatching {
                Settings.Global.putString(
                    context.contentResolver,
                    BINDER_STATS_KEY,
                    if (enabled) BINDER_STATS_ON else BINDER_STATS_OFF,
                )
            }
        }
    }

    private fun readBinderStatsEnabled(context: Context): Boolean {
        val raw = runCatching {
            Settings.Global.getString(context.contentResolver, BINDER_STATS_KEY)
        }.getOrNull().orEmpty()
        for (part in raw.split(',')) {
            val kv = part.split('=', limit = 2)
            if (kv.size == 2 && kv[0].trim() == "enabled") {
                return kv[1].trim().equals("true", ignoreCase = true)
            }
        }
        return true
    }
}
