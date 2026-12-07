/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.laras.ui.lelap

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.yasvara.laras.data.lelap.Cut
import org.yasvara.laras.data.lelap.LelapCatalog
import org.yasvara.laras.data.lelap.LelapRepository
import org.yasvara.laras.data.lelap.Rule
import org.yasvara.laras.data.lelap.SleepApp
import org.yasvara.laras.data.lelap.WakeEvent
import org.yasvara.laras.ui.components.LarasUiPreview
import org.yasvara.laras.ui.components.previewLelapUi

data class LelapUi(
    val available: Boolean = true,
    val loading: Boolean = true,
    val apps: List<SleepApp> = emptyList(),
    val events: List<WakeEvent> = emptyList(),
    /** Ids of the cuts whose rules are all stored. */
    val cutsOn: Set<String> = emptySet(),
    /** The framework's reason for refusing the last change. */
    val error: String? = null,
    val isPreview: Boolean = false,
)

class LelapViewModel(app: Application) : AndroidViewModel(app) {
    private val repository = LelapRepository(app)
    private val _state = MutableStateFlow(LelapUi())
    val state: StateFlow<LelapUi> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            LarasUiPreview.enabled.collect { reload() }
        }
    }

    fun setStrict(packageName: String, on: Boolean) {
        if (_state.value.isPreview) {
            _state.update { ui ->
                ui.copy(apps = ui.apps.map { if (it.packageName == packageName) it.copy(strict = on, asleep = on && it.asleep) else it })
            }
            return
        }
        edit { repository.change(listOf(Rule(LelapRepository.STRICT, packageName)), on) }
    }

    fun setNoBoot(packageName: String, on: Boolean) {
        if (_state.value.isPreview) {
            _state.update { ui ->
                ui.copy(apps = ui.apps.map { if (it.packageName == packageName) it.copy(noBoot = on) else it })
            }
            return
        }
        edit { repository.change(listOf(Rule(LelapRepository.NOBOOT, packageName)), on) }
    }

    fun setNoChain(packageName: String, on: Boolean) {
        if (_state.value.isPreview) {
            _state.update { ui ->
                ui.copy(apps = ui.apps.map { if (it.packageName == packageName) it.copy(noChain = on) else it })
            }
            return
        }
        edit { repository.change(listOf(Rule(LelapRepository.NOCHAIN, packageName)), on) }
    }

    fun setNoPush(packageName: String, on: Boolean) {
        if (_state.value.isPreview) {
            _state.update { ui ->
                ui.copy(apps = ui.apps.map { if (it.packageName == packageName) it.copy(noPush = on) else it })
            }
            return
        }
        edit { repository.change(listOf(Rule(LelapRepository.PUSH, packageName)), on) }
    }

    fun setCut(cut: Cut, on: Boolean) {
        if (_state.value.isPreview) {
            _state.update { ui ->
                ui.copy(cutsOn = if (on) ui.cutsOn + cut.id else ui.cutsOn - cut.id)
            }
            return
        }
        edit { repository.change(cut.rules, on) }
    }

    fun clearEvents() {
        if (_state.value.isPreview) {
            _state.update { it.copy(events = emptyList()) }
            return
        }
        edit {
            repository.clearEvents()
            null
        }
    }

    fun dismissError() = _state.update { it.copy(error = null) }

    fun reload() {
        viewModelScope.launch(Dispatchers.IO) { publish(null) }
    }

    private fun edit(block: () -> String?) {
        viewModelScope.launch(Dispatchers.IO) { publish(block()) }
    }

    private fun publish(error: String?) {
        if (!repository.available) {
            if (LarasUiPreview.isActive(getApplication())) {
                _state.value = previewLelapUi().copy(isPreview = true)
            } else {
                _state.value = LelapUi(available = false, loading = false)
            }
            return
        }
        val stored = repository.allRules()
        val events = repository.events()
        val apps = repository.apps(events)
        _state.update {
            LelapUi(
                available = true,
                loading = false,
                apps = apps,
                events = events,
                cutsOn = LelapCatalog.cuts.filter { stored.containsAll(it.rules) }.mapTo(HashSet()) { it.id },
                error = error,
                isPreview = false,
            )
        }
    }
}
