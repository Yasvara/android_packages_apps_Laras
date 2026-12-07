/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.laras.ui.root

import android.app.Application
import android.content.Context
import android.net.Uri
import android.os.Build
import android.system.Os
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.yasvara.laras.R
import org.yasvara.laras.data.root.AkarModule
import org.yasvara.laras.data.root.AkarShortcuts
import org.yasvara.laras.data.root.AuditEvent
import org.yasvara.laras.data.root.BootguardStatus
import org.yasvara.laras.data.root.DeniedAttempt
import org.yasvara.laras.data.root.GrantPreset
import org.yasvara.laras.data.root.InstalledApp
import org.yasvara.laras.data.root.RootGrant
import org.yasvara.laras.data.root.RootRepository
import org.yasvara.laras.data.root.RootScope
import org.yasvara.laras.data.root.RootState
import org.yasvara.laras.data.root.RootTier
import org.yasvara.laras.data.root.ZygiskConfig
import org.yasvara.laras.ui.components.LarasUiPreview
import org.yasvara.laras.ui.components.previewAkarUi

data class DeviceInfo(
    val model: String = Build.MODEL,
    val androidVersion: String = Build.VERSION.RELEASE,
    val kernelRelease: String = Os.uname().release,
    val buildType: String = Build.TYPE,
)

data class AkarUi(
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    /** False when this build has no root service at all. */
    val available: Boolean = true,
    val state: RootState = RootState(false, false, false, false),
    val grants: List<RootGrant> = emptyList(),
    val denied: List<DeniedAttempt> = emptyList(),
    val audit: List<AuditEvent> = emptyList(),
    val installedApps: List<InstalledApp> = emptyList(),
    val idleDays: Int = 30,
    val notifyDenied: Boolean = true,
    val logFull: Boolean = false,
    val termuxInstalled: Boolean = false,
    val termuxEnrolled: Boolean = false,
    val adbPreset: GrantPreset = GrantPreset(RootTier.ROOT, RootScope.TIMED, RootRepository.DEFAULT_ADB_DURATION_MS),
    val pinSupported: Boolean = false,
    val shortcutPinned: Boolean = false,
    val drawerEnabled: Boolean = false,
    val selfTest: String? = null,
    val selfTestOk: Boolean? = null,
    val device: DeviceInfo = DeviceInfo(),
    /** Akar Module Engine, Bootguard & ROM-Native Zygisk state (SPEC-0049). */
    val modules: List<AkarModule> = emptyList(),
    val bootguard: BootguardStatus = BootguardStatus(),
    val zygisk: ZygiskConfig = ZygiskConfig(),
    val moduleBusy: Boolean = false,
    val consoleTitle: String? = null,
    val consoleLog: String? = null,
    val consoleExitCode: Int? = null,
    /** Set when a change was refused (locked device, daemon missing…). */
    val error: Boolean = false,
    val isPreview: Boolean = false,
) {
    /** adb shell is enrolled as the pseudo package "shell". */
    val adbShell: RootGrant? get() = grants.firstOrNull { it.uid == RootRepository.UID_SHELL }
    val apps: List<RootGrant> get() = grants.filter { it.uid != RootRepository.UID_SHELL }
}

/**
 * Akar: manages enrolled root grants, daemon state, adb shell timing,
 * behaviour options, and merged audit logs through [RootRepository].
 */
class AkarViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = RootRepository(app)
    private val _state = MutableStateFlow(
        AkarUi(
            pinSupported = AkarShortcuts.isPinSupported(app),
            shortcutPinned = AkarShortcuts.isPinned(app),
            drawerEnabled = AkarShortcuts.isDrawerEnabled(app),
        ),
    )
    val state: StateFlow<AkarUi> = _state.asStateFlow()

    fun repository() = repo

    init {
        viewModelScope.launch {
            LarasUiPreview.enabled.collect { load() }
        }
    }

    fun load(isRefresh: Boolean = false) {
        viewModelScope.launch {
            if (isRefresh) _state.update { it.copy(refreshing = true) }
            val appCtx: Context = getApplication()
            val pinSupported = AkarShortcuts.isPinSupported(appCtx)
            val shortcutPinned = AkarShortcuts.isPinned(appCtx)
            val drawerEnabled = AkarShortcuts.isDrawerEnabled(appCtx)
            val s = repo.state()
            if (s == null) {
                if (LarasUiPreview.isActive(appCtx)) {
                    val cur = _state.value
                    _state.value = if (cur.isPreview) {
                        cur.copy(
                            loading = false,
                            refreshing = false,
                            available = true,
                            pinSupported = pinSupported,
                            shortcutPinned = shortcutPinned,
                            drawerEnabled = drawerEnabled,
                        )
                    } else {
                        previewAkarUi(enabled = true, frozen = false).copy(
                            isPreview = true,
                            pinSupported = pinSupported,
                            shortcutPinned = shortcutPinned,
                            drawerEnabled = drawerEnabled,
                        )
                    }
                } else {
                    _state.update {
                        AkarUi(
                            loading = false,
                            refreshing = false,
                            available = false,
                            pinSupported = pinSupported,
                            shortcutPinned = shortcutPinned,
                            drawerEnabled = drawerEnabled,
                        )
                    }
                }
                return@launch
            }
            val (grants, denied, audit, allApps, modules, bootguard, zygisk) = coroutineScope {
                val g = async { repo.grants() }
                val d = async { repo.denied() }
                val a = async { repo.audit(limit = 200) }
                val apps = async { repo.allApps() }
                val mods = async { repo.listModules() }
                val bg = async { repo.bootguardStatus() }
                val zg = async { repo.zygiskConfig() }
                LoadedBundle(g.await(), d.await(), a.await(), apps.await(), mods.await(), bg.await(), zg.await())
            }
            val termux = repo.isInstalled(RootRepository.TERMUX)
            val idle = repo.option("idle_days")
            val notify = repo.option("notify_denied")
            val logFull = repo.option("log_full")
            _state.update {
                it.copy(
                    loading = false,
                    refreshing = false,
                    available = true,
                    state = s,
                    grants = grants,
                    denied = denied,
                    audit = audit,
                    installedApps = allApps,
                    modules = modules,
                    bootguard = bootguard,
                    zygisk = zygisk,
                    idleDays = idle.takeIf { v -> v >= 0 } ?: it.idleDays,
                    notifyDenied = notify != 0,
                    logFull = logFull == 1,
                    termuxInstalled = termux,
                    termuxEnrolled = grants.any { g -> RootRepository.TERMUX in g.packages },
                    adbPreset = repo.adbPreset(),
                    pinSupported = AkarShortcuts.isPinSupported(appCtx),
                    shortcutPinned = AkarShortcuts.isPinned(appCtx),
                    drawerEnabled = AkarShortcuts.isDrawerEnabled(appCtx),
                )
            }
        }
    }

    private fun change(onDone: ((Boolean) -> Unit)? = null, block: suspend () -> Boolean) {
        viewModelScope.launch {
            val ok = block()
            _state.update { it.copy(error = !ok) }
            load()
            onDone?.invoke(ok)
        }
    }

    fun setEnabled(on: Boolean, onDone: ((Boolean) -> Unit)? = null) {
        if (_state.value.isPreview) {
            _state.update { it.copy(state = it.state.copy(enabled = on, frozen = if (!on) false else it.state.frozen)) }
            onDone?.invoke(true)
            return
        }
        change(onDone) { repo.setEnabled(on) }
    }

    fun setFrozen(on: Boolean, onDone: ((Boolean) -> Unit)? = null) {
        if (_state.value.isPreview) {
            _state.update { it.copy(state = it.state.copy(frozen = on)) }
            onDone?.invoke(true)
            return
        }
        change(onDone) { repo.setFrozen(on) }
    }

    fun enroll(
        pkg: String,
        tier: RootTier,
        scope: RootScope,
        durationMs: Long = 0,
        globalNamespace: Boolean = true,
        flags: Int = 0,
        onDone: ((Boolean) -> Unit)? = null,
    ) {
        if (_state.value.isPreview) {
            val now = System.currentTimeMillis()
            val cur = _state.value
            val uid = if (pkg == RootRepository.SHELL_PACKAGE) {
                RootRepository.UID_SHELL
            } else {
                cur.installedApps.firstOrNull { pkg in it.sharedPackages }?.uid
                    ?: cur.grants.firstOrNull { pkg in it.packages }?.uid
                    ?: (10300 + (pkg.hashCode() and 0xFF))
            }
            val nextGrant = RootGrant(
                uid = uid,
                tier = tier,
                scope = scope,
                globalNamespace = globalNamespace,
                flags = flags,
                expiresMs = if (scope == RootScope.TIMED && durationMs > 0) now + durationMs else 0L,
                grantedMs = now,
                lastUsedMs = now,
                packages = listOf(pkg),
            )
            _state.update {
                it.copy(
                    grants = it.grants.filterNot { g -> g.uid == uid } + nextGrant,
                    adbPreset = if (pkg == RootRepository.SHELL_PACKAGE) GrantPreset(tier, scope, durationMs) else it.adbPreset,
                )
            }
            onDone?.invoke(true)
            return
        }
        change(onDone) {
            val ok = repo.enroll(pkg, tier, scope, durationMs, globalNamespace, flags)
            if (ok) {
                if (pkg == RootRepository.SHELL_PACKAGE) {
                    repo.saveAdbPreset(tier, scope, durationMs)
                } else {
                    repo.saveProfile(pkg, tier, scope, durationMs, flags)
                }
            }
            ok
        }
    }

    fun revoke(uid: Int, onDone: ((Boolean) -> Unit)? = null) {
        if (_state.value.isPreview) {
            _state.update { it.copy(grants = it.grants.filterNot { g -> g.uid == uid }) }
            onDone?.invoke(true)
            return
        }
        change(onDone) { repo.revoke(uid) }
    }

    fun revokeAll(onDone: ((Boolean) -> Unit)? = null) {
        if (_state.value.isPreview) {
            _state.update { it.copy(grants = emptyList()) }
            onDone?.invoke(true)
            return
        }
        change(onDone) { repo.revokeAll(); true }
    }

    fun setAdbShell(on: Boolean, onDone: ((Boolean) -> Unit)? = null) {
        if (_state.value.isPreview) {
            if (on) {
                val p = _state.value.adbPreset
                enroll(RootRepository.SHELL_PACKAGE, p.tier, p.scope, p.durationMs, onDone = onDone)
            } else {
                revoke(RootRepository.UID_SHELL, onDone)
            }
            return
        }
        change(onDone) {
            if (on) {
                val preset = repo.adbPreset()
                repo.enroll(
                    RootRepository.SHELL_PACKAGE,
                    preset.tier,
                    preset.scope,
                    durationMs = if (preset.scope == RootScope.TIMED) preset.durationMs else 0L,
                )
            } else {
                repo.revoke(RootRepository.UID_SHELL)
                true
            }
        }
    }

    fun setAdbConfig(tier: RootTier, scope: RootScope, durationMs: Long, onDone: ((Boolean) -> Unit)? = null) {
        if (_state.value.isPreview) {
            enroll(RootRepository.SHELL_PACKAGE, tier, scope, durationMs, onDone = onDone)
            return
        }
        change(onDone) {
            repo.saveAdbPreset(tier, scope, durationMs)
            repo.enroll(
                RootRepository.SHELL_PACKAGE,
                tier,
                scope,
                durationMs = if (scope == RootScope.TIMED) durationMs else 0L,
            )
        }
    }

    fun setOption(key: String, value: Int) {
        if (_state.value.isPreview) {
            _state.update {
                when (key) {
                    "idle_days" -> it.copy(idleDays = value)
                    "notify_denied" -> it.copy(notifyDenied = value != 0)
                    "log_full" -> it.copy(logFull = value == 1)
                    else -> it
                }
            }
            return
        }
        change { repo.setOption(key, value) }
    }

    fun clearDenied() {
        if (_state.value.isPreview) {
            _state.update { it.copy(denied = emptyList()) }
            return
        }
        viewModelScope.launch {
            repo.clearDenied()
            load()
        }
    }

    fun runSelfTest() {
        if (_state.value.isPreview) {
            _state.update { it.copy(selfTest = "ok (UI Preview)", selfTestOk = true) }
            return
        }
        viewModelScope.launch {
            val testing = getApplication<Application>().getString(R.string.akar_selftest_running)
            _state.update { it.copy(selfTest = testing, selfTestOk = null) }
            val r = repo.selfTest()
            _state.update { it.copy(selfTest = r, selfTestOk = r.startsWith("ok")) }
        }
    }

    fun setDrawerEnabled(enabled: Boolean) {
        val ctx = getApplication<Application>()
        AkarShortcuts.setDrawerEnabled(ctx, enabled)
        _state.update { it.copy(drawerEnabled = AkarShortcuts.isDrawerEnabled(ctx)) }
    }

    fun refreshShortcutState() {
        val ctx = getApplication<Application>()
        _state.update {
            it.copy(
                pinSupported = AkarShortcuts.isPinSupported(ctx),
                shortcutPinned = AkarShortcuts.isPinned(ctx),
                drawerEnabled = AkarShortcuts.isDrawerEnabled(ctx),
            )
        }
    }

    fun dismissError() = _state.update { it.copy(error = false) }

    fun dismissConsole() = _state.update {
        it.copy(consoleTitle = null, consoleLog = null, consoleExitCode = null)
    }

    fun installModule(uri: Uri) {
        viewModelScope.launch {
            val title = getApplication<Application>().getString(R.string.akar_mod_install_title)
            _state.update { it.copy(moduleBusy = true, consoleTitle = title, consoleLog = "…", consoleExitCode = null) }
            val res = repo.installModuleFromUri(uri)
            _state.update {
                it.copy(
                    moduleBusy = false,
                    consoleLog = res.output.ifBlank { if (res.exitCode == 0) "OK" else "Failed (${res.exitCode})" },
                    consoleExitCode = res.exitCode,
                )
            }
            load()
        }
    }

    fun setModuleEnabled(id: String, enabled: Boolean) {
        if (_state.value.isPreview) {
            _state.update { cur ->
                cur.copy(modules = cur.modules.map { if (it.id == id) it.copy(enabled = enabled) else it })
            }
            return
        }
        change { repo.setModuleEnabled(id, enabled) }
    }

    fun setModuleRemove(id: String, remove: Boolean) {
        if (_state.value.isPreview) {
            _state.update { cur ->
                cur.copy(modules = cur.modules.map { if (it.id == id) it.copy(remove = remove) else it })
            }
            return
        }
        change { repo.setModuleRemove(id, remove) }
    }

    fun runModuleAction(mod: AkarModule) {
        if (_state.value.isPreview) {
            _state.update {
                it.copy(
                    moduleBusy = false,
                    consoleTitle = mod.name,
                    consoleLog = "UI Preview: executed action.sh for ${mod.id}\nDone.",
                    consoleExitCode = 0,
                )
            }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(moduleBusy = true, consoleTitle = mod.name, consoleLog = "…", consoleExitCode = null) }
            val res = repo.runModuleAction(mod.id)
            _state.update {
                it.copy(
                    moduleBusy = false,
                    consoleLog = res.output.ifBlank { "Exit ${res.exitCode}" },
                    consoleExitCode = res.exitCode,
                )
            }
            load()
        }
    }

    fun clearSafeMode() = change { repo.clearSafeMode() }

    fun setModulesEnabled(enabled: Boolean) {
        if (_state.value.isPreview) {
            _state.update {
                val cur = it.zygisk
                it.copy(zygisk = cur.copy(modulesEnabled = enabled, enabled = if (enabled) cur.enabled else false))
            }
            return
        }
        change {
            val cur = _state.value.zygisk
            repo.saveZygiskConfig(cur.copy(modulesEnabled = enabled, enabled = if (enabled) cur.enabled else false))
        }
    }

    fun setZygiskEnabled(enabled: Boolean) {
        if (_state.value.isPreview) {
            _state.update {
                val cur = it.zygisk
                it.copy(zygisk = cur.copy(modulesEnabled = cur.modulesEnabled || enabled, enabled = enabled))
            }
            return
        }
        change {
            val cur = _state.value.zygisk
            repo.saveZygiskConfig(cur.copy(modulesEnabled = cur.modulesEnabled || enabled, enabled = enabled))
        }
    }

    fun setDefaultUnmount(enabled: Boolean) {
        if (_state.value.isPreview) {
            _state.update { it.copy(zygisk = it.zygisk.copy(defaultUnmount = enabled)) }
            return
        }
        change {
            repo.saveZygiskConfig(_state.value.zygisk.copy(defaultUnmount = enabled))
        }
    }

    fun updateZygiskDenylist(uids: Set<Int>) {
        if (_state.value.isPreview) {
            _state.update { it.copy(zygisk = it.zygisk.copy(denylist = uids)) }
            return
        }
        change {
            repo.saveZygiskConfig(_state.value.zygisk.copy(denylist = uids))
        }
    }

    fun updateModuleScope(moduleId: String, uids: Set<Int>) {
        if (_state.value.isPreview) {
            _state.update {
                val nextScopes = it.zygisk.scopes.toMutableMap()
                if (uids.isEmpty()) nextScopes.remove(moduleId) else nextScopes[moduleId] = uids
                it.copy(zygisk = it.zygisk.copy(scopes = nextScopes))
            }
            return
        }
        change {
            val nextScopes = _state.value.zygisk.scopes.toMutableMap()
            if (uids.isEmpty()) nextScopes.remove(moduleId) else nextScopes[moduleId] = uids
            repo.saveZygiskConfig(_state.value.zygisk.copy(scopes = nextScopes))
        }
    }
}

private data class LoadedBundle(
    val grants: List<RootGrant>,
    val denied: List<DeniedAttempt>,
    val audit: List<AuditEvent>,
    val apps: List<InstalledApp>,
    val modules: List<AkarModule>,
    val bootguard: BootguardStatus,
    val zygisk: ZygiskConfig,
)
