/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.laras.ui.integrity

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.yasvara.laras.data.integrity.AttestationService
import org.yasvara.laras.data.integrity.IntegrityKeys
import org.yasvara.laras.data.integrity.PlayServices
import org.yasvara.laras.data.integrity.SecureStore
import org.yasvara.laras.data.integrity.TargetApp
import org.yasvara.laras.data.integrity.TargetsRepository
import org.json.JSONObject

data class TargetAppsUi(
    val loading: Boolean = true,
    val apps: List<TargetApp> = emptyList(),
    val selected: Set<String> = emptySet(),
    val query: String = "",
    val showSystem: Boolean = false,
    /** Live runtime status reported by YasvaraAttestationService. */
    val status: AttestationService.RuntimeStatus? = null,
    /** Per-package patch-date override ({package: YYYY-MM-DD}). */
    val patchOverrides: Map<String, String> = emptyMap(),
    /** Number of GMS/Play Store processes restarted by the last manual cache purge. */
    val purgedProcesses: Int? = null,
) {
    val visible: List<TargetApp>
        get() = apps.filter {
            query.isBlank() || it.label.contains(query, ignoreCase = true) ||
                it.packageName.contains(query, ignoreCase = true)
        }
}

/** Picks the apps whose attestation is answered from the keybox; every change saves at once. */
class TargetAppsViewModel(app: Application) : AndroidViewModel(app) {
    private val store = SecureStore(app.contentResolver)
    private val repository = TargetsRepository(app, store)
    private val _state = MutableStateFlow(TargetAppsUi(selected = repository.selected()))
    val state: StateFlow<TargetAppsUi> = _state.asStateFlow()

    init {
        load()
    }

    fun setQuery(query: String) = _state.update { it.copy(query = query) }

    fun setShowSystem(show: Boolean) {
        _state.update { it.copy(showSystem = show) }
        load()
    }

    fun toggle(packageName: String, on: Boolean) {
        if (packageName in TargetsRepository.REQUIRED) return
        commit(_state.value.selected.let { if (on) it + packageName else it - packageName })
    }

    /** Selects or clears everything currently shown, keeping the required apps on. */
    fun setAllVisible(on: Boolean) {
        val shown = _state.value.visible.map { it.packageName }.toSet()
        commit(_state.value.selected.let { if (on) it + shown else it - shown } + TargetsRepository.REQUIRED)
    }

    /** Selects the installed apps known to check attestation, without clearing anything. */
    fun autoSelect() = commit(_state.value.selected + repository.suggestions(_state.value.apps))

    /** Refreshes live engine status and per-app patch overrides off the main thread. */
    fun refreshStatus() {
        viewModelScope.launch(Dispatchers.IO) {
            val status = AttestationService.status()
            val overrides = readOverrides()
            _state.update { it.copy(status = status, patchOverrides = overrides) }
        }
    }

    fun setPatchOverride(pkg: String, date: String) {
        val key = pkg.trim()
        if (key.isEmpty()) return
        val next = _state.value.patchOverrides.toMutableMap()
        if (date.isBlank()) next.remove(key) else next[key] = date.trim()
        _state.update { it.copy(patchOverrides = next) }
        viewModelScope.launch(Dispatchers.IO) {
            val serialized = if (next.isEmpty()) {
                ""
            } else {
                val o = JSONObject()
                for ((k, v) in next) o.put(k, v)
                o.toString()
            }
            store.putString(IntegrityKeys.TS_PATCH_OVERRIDE, serialized)
            PlayServices.markRestartNeeded(autoHandledByService = true)
        }
    }

    /** Forces GMS & Play Store to purge dg.db / gmscompliance / app_dg_cache cleanly. */
    fun purgeIntegrityCache() {
        viewModelScope.launch(Dispatchers.IO) {
            val killed = AttestationService.purgeIntegrityCache()
            if (killed < 0) {
                PlayServices.restart(getApplication())
            }
            val status = AttestationService.status()
            _state.update { it.copy(status = status, purgedProcesses = killed.coerceAtLeast(0)) }
        }
    }

    /** Schedules a per-package DFP/risk cache reset without wiping login data, then restarts the app. */
    fun resetAppRiskCache(packageName: String) {
        if (!android.security.yasvara.YasvaraRiskCacheReset.isValidPackageName(packageName)) return
        viewModelScope.launch(Dispatchers.IO) {
            val current = store.getString(android.security.yasvara.YasvaraRiskCacheReset.KEY_RISK_CACHE_RESET)
            val merged = android.security.yasvara.YasvaraRiskCacheReset.mergePackageEpoch(
                current, packageName, System.currentTimeMillis(),
            )
            store.putString(android.security.yasvara.YasvaraRiskCacheReset.KEY_RISK_CACHE_RESET, merged)
            PlayServices.kill(getApplication(), listOf(packageName))
        }
    }

    private fun readOverrides(): Map<String, String> {
        val raw = store.getString(IntegrityKeys.TS_PATCH_OVERRIDE).trim()
        if (raw.isEmpty()) return emptyMap()
        if (!raw.startsWith("{")) return mapOf("*" to raw)
        return try {
            val o = JSONObject(raw)
            buildMap {
                for (key in o.keys()) {
                    val v = o.optString(key).trim()
                    if (v.isNotEmpty()) put(key, v)
                }
            }
        } catch (_: Exception) { emptyMap() }
    }

    private fun commit(selected: Set<String>) {
        _state.update { it.copy(selected = selected) }
        viewModelScope.launch(Dispatchers.IO) {
            repository.save(selected)
            PlayServices.markRestartNeeded(autoHandledByService = true)
        }
    }

    private fun load() {
        viewModelScope.launch {
            val ui = _state.value
            val apps = repository.installed(ui.showSystem, ui.selected)
            _state.update { it.copy(loading = false, apps = apps) }
        }
    }
}
