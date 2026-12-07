/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.yasvara.laras.ui.visibility

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.android.server.yasvara.visibility.IYasvaraAppVisibility as Rules
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.yasvara.laras.data.visibility.AppVisibilityRepository
import org.yasvara.laras.data.visibility.ObserverConfig
import org.yasvara.laras.data.visibility.TabirTemplate
import org.yasvara.laras.data.visibility.UserApp
import org.yasvara.laras.data.visibility.VisibilitySuggestions
import org.yasvara.laras.ui.components.LarasUiPreview
import org.yasvara.laras.ui.components.evaluatePreviewTabirViewAs
import org.yasvara.laras.ui.components.previewTabirUi

data class AppVisibilityUi(
    val loading: Boolean = true,
    val available: Boolean = true,
    val isPreview: Boolean = false,
    val scope: Int = Rules.SCOPE_SELECTED,
    val hideXposed: Boolean = true,
    val hideRomPackages: Boolean = true,
    val hideRootTooling: Boolean = true,
    val devOptionsHideMode: Int = Rules.DEV_HIDE_ALL_NON_SYSTEM,
    val hidden: Set<String> = emptySet(),
    val observers: Set<String> = emptySet(),
    val exceptions: Set<String> = emptySet(),
    val callers: Set<String> = emptySet(),
    val modules: Set<String> = emptySet(),
    val detectedRom: Set<String> = emptySet(),
    val detectedRoot: Set<String> = emptySet(),
    val templates: List<TabirTemplate> = emptyList(),
    val observerConfigs: Map<String, ObserverConfig> = emptyMap(),
    val apps: List<UserApp> = emptyList(),
    val romApps: List<UserApp> = emptyList(),
    val labels: Map<String, String> = emptyMap(),
    val suggestedTargets: List<String> = emptyList(),
    val suggestedDetectors: List<String> = emptyList(),
    val viewAs: String? = null,
    val viewAsMode: Int = Rules.MODE_GLOBAL,
    val viewAsDevHidden: Boolean = false,
    /** Target package to whether it is hidden from [viewAs]. */
    val viewAsResult: Map<String, Boolean> = emptyMap(),
) {
    val callersList
        get() = if (scope == Rules.SCOPE_ALL_USER_APPS) Rules.LIST_EXCEPTIONS else Rules.LIST_OBSERVERS

    val hasSuggestion
        get() = suggestedDetectors.isNotEmpty() &&
            (suggestedTargets.isNotEmpty() || detectedRom.isNotEmpty() || detectedRoot.isNotEmpty() || modules.isNotEmpty())

    /** Count of apps actively shielded by Tabir (per-app overrides + global observers). */
    val protectedAppCount: Int
        get() = if (scope == Rules.SCOPE_ALL_USER_APPS) {
            val nonExemptUser = apps.count { it.packageName !in exceptions }
            maxOf(nonExemptUser, observerConfigs.size)
        } else {
            (observers + observerConfigs.keys).size
        }

    /** Total distinct targets hidden globally (manual + Xposed + root tooling + ROM packages). */
    val totalHiddenTargetCount: Int
        get() = buildSet {
            addAll(hidden)
            if (hideXposed) addAll(modules)
            if (hideRootTooling) addAll(detectedRoot)
            if (hideRomPackages) addAll(detectedRom)
        }.size

    val isShieldActive: Boolean
        get() = available && (
            observerConfigs.isNotEmpty() ||
                totalHiddenTargetCount > 0 && (scope == Rules.SCOPE_ALL_USER_APPS || observers.isNotEmpty()) ||
                devOptionsHideMode != Rules.DEV_HIDE_OFF
            )

    fun isProtectedApp(pkg: String): Boolean {
        if (pkg in observerConfigs) return true
        return if (scope == Rules.SCOPE_ALL_USER_APPS) {
            pkg !in exceptions && totalHiddenTargetCount > 0
        } else {
            pkg in observers
        }
    }

    fun appliedObserversForTemplate(templateName: String): Set<String> =
        observerConfigs.filterValues { templateName in it.templates }.keys

    fun label(pkg: String) = labels[pkg] ?: pkg
}

/**
 * Unified Tabir v2 ViewModel.
 *
 * Uses single-IPC snapshot + cached PM app metadata so toggling any setting or editing rules
 * requires 1 Binder round-trip and zero full PackageManager re-scans.
 */
class AppVisibilityViewModel(private val app: Application) : AndroidViewModel(app) {
    private val repository = AppVisibilityRepository(app)
    private val _state = MutableStateFlow(AppVisibilityUi())
    val state: StateFlow<AppVisibilityUi> = _state.asStateFlow()

    @Volatile
    private var cachedUserApps: List<UserApp>? = null
    @Volatile
    private var cachedRomAppsKey: Set<String> = emptySet()
    @Volatile
    private var cachedRomApps: List<UserApp> = emptyList()

    init {
        refresh(reloadApps = true)
        viewModelScope.launch {
            LarasUiPreview.enabled.collect {
                refresh(reloadApps = false)
            }
        }
    }

    fun refresh(reloadApps: Boolean = false) {
        viewModelScope.launch(Dispatchers.IO) { load(reloadApps = reloadApps) }
    }

    private fun updatePreview(transform: (AppVisibilityUi) -> AppVisibilityUi) {
        val next = transform(_state.value)
        val callers = if (next.scope == Rules.SCOPE_ALL_USER_APPS) next.exceptions else next.observers
        val configuredObservers = next.observers + next.observerConfigs.keys
        val withDerived = next.copy(
            callers = callers,
            suggestedDetectors = next.apps.map { it.packageName }.filter {
                VisibilitySuggestions.isDetector(it) && it !in configuredObservers
            },
        )
        _state.value = evaluatePreviewTabirViewAs(withDerived, withDerived.viewAs)
    }

    fun setScope(scope: Int) {
        if (_state.value.isPreview) {
            updatePreview { it.copy(scope = scope) }
            return
        }
        edit { repository.setScope(scope) }
    }

    fun setHideXposed(hide: Boolean) {
        if (_state.value.isPreview) {
            updatePreview { it.copy(hideXposed = hide) }
            return
        }
        edit { repository.setHideXposed(hide) }
    }

    fun setHideRomPackages(hide: Boolean) {
        if (_state.value.isPreview) {
            updatePreview { it.copy(hideRomPackages = hide) }
            return
        }
        edit { repository.setHideRomPackages(hide) }
    }

    fun setHideRootTooling(hide: Boolean) {
        if (_state.value.isPreview) {
            updatePreview { it.copy(hideRootTooling = hide) }
            return
        }
        edit { repository.setHideRootTooling(hide) }
    }

    fun setDevOptionsHideMode(mode: Int) {
        if (_state.value.isPreview) {
            updatePreview { it.copy(devOptionsHideMode = mode) }
            return
        }
        edit { repository.setDevOptionsHideMode(mode) }
    }

    fun setHidden(pkg: String, hidden: Boolean) {
        if (_state.value.isPreview) {
            updatePreview { it.copy(hidden = if (hidden) it.hidden + pkg else it.hidden - pkg) }
            return
        }
        edit { repository.setListed(Rules.LIST_HIDDEN, listOf(pkg), hidden) }
    }

    fun setCaller(pkg: String, listed: Boolean) {
        if (_state.value.isPreview) {
            updatePreview { cur ->
                if (cur.scope == Rules.SCOPE_ALL_USER_APPS) {
                    cur.copy(exceptions = if (listed) cur.exceptions + pkg else cur.exceptions - pkg)
                } else {
                    cur.copy(observers = if (listed) cur.observers + pkg else cur.observers - pkg)
                }
            }
            return
        }
        edit { repository.setListed(_state.value.callersList, listOf(pkg), listed) }
    }

    fun saveTemplateWithApplied(
        oldName: String?,
        newName: String,
        mode: Int,
        targetPackages: Set<String>,
        appliedObservers: Set<String>,
    ) {
        if (_state.value.isPreview) {
            updatePreview { cur ->
                val filtered = cur.templates.filterNot { it.name == oldName || it.name == newName }
                val updatedTemplates = (filtered + TabirTemplate(newName, mode, targetPackages))
                    .sortedBy { it.name.lowercase() }
                val nextConfigs = LinkedHashMap<String, ObserverConfig>()
                for ((obs, cfg) in cur.observerConfigs) {
                    val cleanedTpls = cfg.templates - setOfNotNull(oldName, newName)
                    val wantApplied = obs in appliedObservers
                    val finalTpls = if (wantApplied) cleanedTpls + newName else cleanedTpls
                    if (finalTpls.isNotEmpty() || cfg.packages.isNotEmpty()) {
                        nextConfigs[obs] = cfg.copy(
                            mode = if (wantApplied) mode else cfg.mode,
                            templates = finalTpls,
                        )
                    }
                }
                for (obs in appliedObservers) {
                    if (obs !in nextConfigs) {
                        nextConfigs[obs] = ObserverConfig(mode, emptySet(), setOf(newName))
                    }
                }
                cur.copy(templates = updatedTemplates, observerConfigs = nextConfigs)
            }
            return
        }
        edit {
            repository.setTemplateWithAppliedApps(
                oldName = oldName,
                newName = newName,
                mode = mode,
                targetPackages = targetPackages,
                appliedObservers = appliedObservers,
            )
        }
    }

    fun deleteTemplate(name: String) {
        if (_state.value.isPreview) {
            updatePreview { cur ->
                val nextTemplates = cur.templates.filterNot { it.name == name }
                val nextConfigs = cur.observerConfigs.mapValues { (_, cfg) ->
                    cfg.copy(templates = cfg.templates - name)
                }.filterValues { it.templates.isNotEmpty() || it.packages.isNotEmpty() }
                cur.copy(templates = nextTemplates, observerConfigs = nextConfigs)
            }
            return
        }
        edit { repository.deleteTemplate(name) }
    }

    fun saveObserverConfig(
        observer: String,
        mode: Int,
        packages: Set<String>,
        templates: Set<String>,
    ) {
        if (_state.value.isPreview) {
            updatePreview { cur ->
                val next = cur.observerConfigs.toMutableMap()
                if (mode == Rules.MODE_GLOBAL) {
                    next.remove(observer)
                } else {
                    next[observer] = ObserverConfig(mode, packages, templates)
                }
                cur.copy(observerConfigs = next)
            }
            return
        }
        edit {
            if (mode == Rules.MODE_GLOBAL) {
                repository.clearObserverConfig(observer)
            } else {
                repository.setObserverConfig(observer, mode, packages, templates)
            }
        }
    }

    fun applyBulkObserverConfig(
        observers: Set<String>,
        mode: Int,
        packages: Set<String>,
        templates: Set<String>,
    ) {
        if (_state.value.isPreview) {
            updatePreview { cur ->
                val next = cur.observerConfigs.toMutableMap()
                for (obs in observers) {
                    if (mode == Rules.MODE_GLOBAL) {
                        next.remove(obs)
                    } else {
                        next[obs] = ObserverConfig(mode, packages, templates)
                    }
                }
                cur.copy(observerConfigs = next)
            }
            return
        }
        edit {
            repository.setBulkObserverConfig(observers, mode, packages, templates)
        }
    }

    fun clearObserverConfig(observer: String) {
        if (_state.value.isPreview) {
            updatePreview { cur -> cur.copy(observerConfigs = cur.observerConfigs - observer) }
            return
        }
        edit { repository.clearObserverConfig(observer) }
    }

    fun viewAs(pkg: String?) {
        if (_state.value.isPreview) {
            _state.value = evaluatePreviewTabirViewAs(_state.value, pkg)
            return
        }
        _state.value = _state.value.copy(viewAs = pkg)
        if (pkg == null) {
            _state.value = _state.value.copy(
                viewAsMode = Rules.MODE_GLOBAL,
                viewAsDevHidden = false,
                viewAsResult = emptyMap(),
            )
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            evaluateViewAs(pkg)
        }
    }

    fun applySuggestion() {
        val ui = _state.value
        if (ui.isPreview) {
            updatePreview { cur ->
                cur.copy(
                    hidden = cur.hidden + cur.suggestedTargets,
                    observers = cur.observers + cur.suggestedDetectors,
                    suggestedTargets = emptyList(),
                    suggestedDetectors = emptyList(),
                )
            }
            return
        }
        edit {
            if (ui.suggestedTargets.isNotEmpty()) {
                repository.setListed(Rules.LIST_HIDDEN, ui.suggestedTargets, true)
            }
            if (ui.suggestedDetectors.isNotEmpty()) {
                repository.setListed(Rules.LIST_OBSERVERS, ui.suggestedDetectors, true)
            }
        }
    }

    fun forceStopHidden(onDone: (Int) -> Unit) {
        if (_state.value.isPreview) {
            onDone(_state.value.totalHiddenTargetCount)
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val count = repository.forceStopHiddenTargets()
            withContext(Dispatchers.Main) { onDone(count) }
        }
    }

    fun forceStopAndLaunch(pkg: String, onDone: (Boolean) -> Unit) {
        if (_state.value.isPreview) {
            onDone(false)
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            repository.forceStopPackage(pkg)
            val launch = app.packageManager.getLaunchIntentForPackage(pkg)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val started = if (launch != null) {
                runCatching {
                    app.startActivity(launch)
                    true
                }.getOrDefault(false)
            } else {
                false
            }
            withContext(Dispatchers.Main) { onDone(started) }
        }
    }

    fun resetObserverRiskCache(pkg: String, andLaunch: Boolean = false, onDone: (Boolean) -> Unit) {
        if (_state.value.isPreview) {
            onDone(true)
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val ok = repository.resetObserverRiskCache(pkg)
            if (ok && andLaunch) {
                app.packageManager.getLaunchIntentForPackage(pkg)?.apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }?.let { launch ->
                    runCatching { app.startActivity(launch) }
                }
            }
            withContext(Dispatchers.Main) { onDone(ok) }
        }
    }

    fun exportJson(onReady: (String) -> Unit) {
        if (_state.value.isPreview) {
            onReady("{}")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val json = repository.exportConfigJson()
            withContext(Dispatchers.Main) { onReady(json) }
        }
    }

    fun importJson(json: String, onDone: (Boolean) -> Unit) {
        if (_state.value.isPreview) {
            onDone(true)
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val ok = repository.importConfigJson(json)
            if (ok) load(reloadApps = false)
            withContext(Dispatchers.Main) { onDone(ok) }
        }
    }

    private fun edit(block: () -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            block()
            load(reloadApps = false)
        }
    }

    private fun evaluateViewAs(observer: String) {
        val eval = repository.evaluateObserver(observer)
        val labels = _state.value.labels
        val sorted = eval.results.entries
            .sortedWith(
                compareByDescending<Map.Entry<String, Boolean>> { it.value }
                    .thenBy { (labels[it.key] ?: it.key).lowercase() },
            )
            .associate { it.key to it.value }
        _state.value = _state.value.copy(
            viewAs = observer,
            viewAsMode = eval.mode,
            viewAsDevHidden = eval.devHidden,
            viewAsResult = sorted,
        )
    }

    private fun load(reloadApps: Boolean) {
        val snap = repository.loadSnapshot()
        if (!snap.available) {
            if (LarasUiPreview.isActive(app)) {
                if (!_state.value.isPreview || reloadApps) {
                    _state.value = previewTabirUi()
                }
            } else {
                _state.value = AppVisibilityUi(loading = false, available = false, isPreview = false)
            }
            return
        }

        val apps = if (reloadApps || cachedUserApps == null) {
            repository.userApps().also { cachedUserApps = it }
        } else {
            cachedUserApps!!
        }

        val romApps = if (reloadApps || snap.detectedRom != cachedRomAppsKey) {
            repository.resolveApps(snap.detectedRom).also {
                cachedRomAppsKey = snap.detectedRom
                cachedRomApps = it
            }
        } else {
            cachedRomApps
        }

        val callers = if (snap.scope == Rules.SCOPE_ALL_USER_APPS) snap.exceptions else snap.observers
        val userPkgSet = apps.mapTo(HashSet(apps.size)) { it.packageName }
        val extraKnown = snap.hidden + callers + snap.observerConfigs.keys +
            snap.observerConfigs.values.flatMap { it.packages } +
            snap.templates.flatMap { it.packages }
        val unresolved = extraKnown - userPkgSet - snap.detectedRom
        val extraResolved = if (unresolved.isNotEmpty()) repository.resolveApps(unresolved) else emptyList()

        val labels = HashMap<String, String>(apps.size + romApps.size + extraResolved.size)
        for (a in apps) labels[a.packageName] = a.label
        for (a in romApps) labels[a.packageName] = a.label
        for (a in extraResolved) labels[a.packageName] = a.label

        val configuredObservers = snap.observers + snap.observerConfigs.keys
        val currentViewAs = _state.value.viewAs
        val eval = currentViewAs?.let { repository.evaluateObserver(it) }
        val viewAsSorted = eval?.results?.entries
            ?.sortedWith(
                compareByDescending<Map.Entry<String, Boolean>> { it.value }
                    .thenBy { (labels[it.key] ?: it.key).lowercase() },
            )
            ?.associate { it.key to it.value }
            .orEmpty()

        _state.value = _state.value.copy(
            loading = false,
            available = true,
            isPreview = false,
            scope = snap.scope,
            hideXposed = snap.hideXposed,
            hideRomPackages = snap.hideRomPackages,
            hideRootTooling = snap.hideRootTooling,
            devOptionsHideMode = snap.devOptionsHideMode,
            hidden = snap.hidden,
            observers = snap.observers,
            exceptions = snap.exceptions,
            callers = callers,
            modules = snap.modules,
            detectedRom = snap.detectedRom,
            detectedRoot = snap.detectedRoot,
            templates = snap.templates,
            observerConfigs = snap.observerConfigs,
            apps = apps,
            romApps = romApps,
            labels = labels,
            suggestedTargets = apps.map { it.packageName }.filter {
                VisibilitySuggestions.isTarget(it) && it !in snap.hidden && !snap.hideRootTooling
            },
            suggestedDetectors = apps.map { it.packageName }.filter {
                VisibilitySuggestions.isDetector(it) && it !in configuredObservers
            },
            viewAsMode = eval?.mode ?: Rules.MODE_GLOBAL,
            viewAsDevHidden = eval?.devHidden ?: false,
            viewAsResult = viewAsSorted,
        )
    }
}
