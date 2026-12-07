/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.laras.ui.padat

import android.app.Application
import android.text.format.Formatter
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.yasvara.laras.data.padat.AppPolicyEntry
import org.yasvara.laras.data.padat.BatchQueueItemState
import org.yasvara.laras.data.padat.BatchQueueState
import org.yasvara.laras.data.padat.BatchRequestItem
import org.yasvara.laras.data.padat.BatchRunningPolicy
import org.yasvara.laras.data.padat.DetectedProfile
import org.yasvara.laras.data.padat.PadatAppItem
import org.yasvara.laras.data.padat.PadatJobStatus
import org.yasvara.laras.data.padat.PadatPolicy
import org.yasvara.laras.data.padat.PadatPreset
import org.yasvara.laras.data.padat.PadatRepository
import org.yasvara.laras.data.padat.PadatScanResult
import org.yasvara.laras.data.padat.PadatScopes
import org.yasvara.laras.data.padat.PadatStatus
import org.yasvara.laras.ui.components.LarasUiPreview
import org.yasvara.laras.ui.components.previewPadatUi

data class RunningAppPrompt(
    val packageName: String,
    val label: String,
    val decompress: Boolean,
    val entry: AppPolicyEntry,
)

data class PadatAppResult(
    val message: String,
    val isError: Boolean = false,
    val isCancelled: Boolean = false,
)

data class PadatUiState(
    val available: Boolean = true,
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val status: PadatStatus? = null,
    val policy: PadatPolicy = PadatPolicy(),
    val apps: List<PadatAppItem> = emptyList(),
    val scanningPkg: String? = null,
    val scanResults: Map<String, PadatScanResult> = emptyMap(),
    val activePackage: String? = null,
    val activeLabel: String? = null,
    val activeAction: String? = null,
    val paused: Boolean = false,
    val queue: BatchQueueState? = null,
    val recentResults: Map<String, PadatAppResult> = emptyMap(),
    val runningPrompt: RunningAppPrompt? = null,
    val isPreview: Boolean = false,
) {
    val totalLogicalBytes: Long get() = apps.sumOf { it.logicalBytes }
    val totalPhysicalBytes: Long get() = apps.sumOf { it.physicalBytes }
    val totalSavedBytes: Long get() = apps.sumOf { it.savedBytes }
    val compressedAppsCount: Int get() = apps.count { it.savedBytes > 0L || it.compressedFiles > 0L }
    val compressedAppsLogicalBytes: Long
        get() = apps.filter { it.savedBytes > 0L || it.compressedFiles > 0L }.sumOf { it.logicalBytes }
    val driftCount: Int get() = apps.count { it.hasProfileDrift }
    val isBatchActive: Boolean get() = queue?.running == true
    val maxParallel: Int get() = queue?.maxParallel ?: status?.maxConcurrentJobs ?: 3

    /** All packages currently running in parallel (from live daemon status + service queue). */
    val activePackages: Set<String>
        get() {
            val out = LinkedHashSet<String>()
            status?.activeJobs?.forEach { if (it.packageName.isNotEmpty()) out.add(it.packageName) }
            if (queue?.running == true) {
                queue.activePackages.forEach { if (it.isNotEmpty()) out.add(it) }
            }
            activePackage?.takeIf { it.isNotEmpty() }?.let { out.add(it) }
            return out
        }

    fun isPackageActive(pkg: String): Boolean = pkg in activePackages

    fun activeActionFor(pkg: String): String? {
        status?.jobFor(pkg)?.action?.takeIf { it.isNotEmpty() }?.let { return it }
        queue?.items?.firstOrNull { it.packageName == pkg && it.state == "running" }?.action
            ?.takeIf { it.isNotEmpty() }?.let { return it }
        return if (activePackage == pkg) activeAction else null
    }

    /** 1-based queue position if [pkg] is currently waiting in the batch queue. */
    fun queuedPositionFor(pkg: String): Int? {
        val q = queue ?: return null
        if (!q.running) return null
        var pos = 0
        for (item in q.items) {
            if (item.state == "queued") {
                pos++
                if (item.packageName == pkg) return pos
            }
        }
        return null
    }

    /** Returns live job telemetry ONLY if it belongs to [pkg], supporting up to 3 parallel jobs. */
    fun liveJobFor(pkg: String): PadatJobStatus? {
        if (!isPackageActive(pkg)) return null
        return status?.jobFor(pkg)
    }
}

class PadatViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = PadatRepository(app)
    private val _state = MutableStateFlow(
        repo.peekMemorySnapshot()?.let { snap ->
            PadatUiState(
                available = true,
                loading = false,
                refreshing = true,
                status = snap.status,
                policy = snap.policy,
                apps = snap.apps,
            )
        } ?: PadatUiState(),
    )
    val state: StateFlow<PadatUiState> = _state.asStateFlow()

    private var pollJob: Job? = null
    private var localBatchJob: Job? = null
    @Volatile
    private var localBatchCancelled = false

    init {
        viewModelScope.launch {
            LarasUiPreview.enabled.collect { refresh() }
        }
    }

    fun refresh() {
        viewModelScope.launch(Dispatchers.IO) {
            val hadApps = _state.value.apps.isNotEmpty()
            _state.update { it.copy(loading = !hadApps, refreshing = true) }
            val avail = repo.available
            if (!avail) {
                if (LarasUiPreview.isActive(getApplication())) {
                    _state.value = previewPadatUi(autoTier1 = _state.value.policy.autoTier1).copy(isPreview = true)
                } else {
                    _state.update { PadatUiState(available = false, loading = false, refreshing = false) }
                }
                return@launch
            }

            // Phase 1 (~5-15ms): paint status + policy + queue + cached snapshot immediately.
            val status = repo.loadStatus()
            val policy = repo.loadPolicy()
            val queue = repo.loadQueue()
            val qActivePkg = queue?.takeIf { it.running && it.activePackage.isNotEmpty() }?.activePackage
            val livePkg = qActivePkg ?: status?.takeIf { it.busy && it.activePackage.isNotEmpty() }?.activePackage
            val liveAction = queue?.takeIf { it.running && it.activeAction.isNotEmpty() }?.activeAction
                ?: livePkg?.let { status?.activeAction?.ifEmpty { "compress" } ?: "compress" }

            if (!hadApps) {
                val quickApps = repo.loadDiskCachedApps(policy).ifEmpty {
                    repo.loadFastInstalledShell(policy)
                }
                val liveLabel = queue?.takeIf { it.running && it.activeLabel.isNotEmpty() }?.activeLabel
                    ?: livePkg?.let { p -> quickApps.firstOrNull { it.packageName == p }?.label ?: p }
                _state.update {
                    it.copy(
                        available = true,
                        loading = quickApps.isEmpty(),
                        refreshing = true,
                        status = status,
                        policy = policy,
                        queue = queue ?: it.queue,
                        apps = quickApps,
                        paused = status?.paused ?: it.paused,
                        activePackage = it.activePackage ?: livePkg,
                        activeLabel = it.activeLabel ?: liveLabel,
                        activeAction = it.activeAction ?: liveAction,
                    )
                }
                if (livePkg != null || queue?.running == true) {
                    startStatusPolling()
                }
            } else {
                val liveLabel = queue?.takeIf { it.running && it.activeLabel.isNotEmpty() }?.activeLabel
                    ?: livePkg?.let { p -> _state.value.apps.firstOrNull { it.packageName == p }?.label ?: p }
                _state.update {
                    it.copy(
                        status = status,
                        policy = policy,
                        queue = queue ?: it.queue,
                        paused = status?.paused ?: it.paused,
                        activePackage = it.activePackage ?: livePkg,
                        activeLabel = it.activeLabel ?: liveLabel,
                        activeAction = it.activeAction ?: liveAction,
                    )
                }
                if (livePkg != null || queue?.running == true) {
                    startStatusPolling()
                }
            }

            // Phase 2: live 6-bucket F2FS stat scan in background, smoothly swapping fresh numbers in place.
            val freshApps = repo.loadAllApps(policy)
            val freshStatus = repo.loadStatus() ?: status
            val freshQueue = repo.loadQueue() ?: queue
            val finalApps = if (freshApps.isNotEmpty()) freshApps else _state.value.apps
            repo.saveMemorySnapshot(freshStatus, policy, finalApps)
            val finalQActivePkg = freshQueue?.takeIf { it.running && it.activePackage.isNotEmpty() }?.activePackage
            val finalLivePkg = finalQActivePkg
                ?: freshStatus?.takeIf { it.busy && it.activePackage.isNotEmpty() }?.activePackage
            val finalLiveLabel = freshQueue?.takeIf { it.running && it.activeLabel.isNotEmpty() }?.activeLabel
                ?: finalLivePkg?.let { p -> finalApps.firstOrNull { it.packageName == p }?.label ?: p }
            val finalLiveAction = freshQueue?.takeIf { it.running && it.activeAction.isNotEmpty() }?.activeAction
                ?: finalLivePkg?.let { freshStatus?.activeAction?.ifEmpty { "compress" } ?: "compress" }
            _state.update {
                it.copy(
                    available = true,
                    loading = false,
                    refreshing = false,
                    status = freshStatus,
                    policy = policy,
                    queue = freshQueue ?: it.queue,
                    apps = finalApps,
                    paused = freshStatus?.paused ?: it.paused,
                    activePackage = it.activePackage ?: finalLivePkg,
                    activeLabel = it.activeLabel ?: finalLiveLabel,
                    activeAction = it.activeAction ?: finalLiveAction,
                )
            }
            if ((finalLivePkg != null || freshQueue?.running == true) && pollJob == null) {
                startStatusPolling()
            }
        }
    }

    private fun queueItemsToResults(items: List<BatchQueueItemState>): Map<String, PadatAppResult> {
        val appCtx = getApplication<Application>()
        val out = LinkedHashMap<String, PadatAppResult>()
        for (it in items) {
            when (it.state) {
                "done" -> {
                    val msg = when {
                        it.action == "decompress" -> "Decompressed ${it.decompressedFiles} files"
                        it.savedDeltaBytes > 0L -> {
                            val saved = Formatter.formatShortFileSize(appCtx, it.savedDeltaBytes)
                            "Saved $saved · ${it.compressedFiles} compressed · ${it.skippedProbe} skipped"
                        }
                        it.message.isNotEmpty() -> it.message
                        else -> "${it.compressedFiles} updated · ${it.skippedProbe} skipped"
                    }
                    out[it.packageName] = PadatAppResult(msg)
                }
                "skipped" -> out[it.packageName] = PadatAppResult(
                    it.message.ifEmpty { "Skipped" },
                    isCancelled = true,
                )
                "cancelled" -> out[it.packageName] = PadatAppResult("Cancelled", isCancelled = true)
                "error" -> out[it.packageName] = PadatAppResult(
                    it.message.ifEmpty { "Error" },
                    isError = true,
                )
            }
        }
        return out
    }

    private fun patchCompletedApps(
        apps: List<PadatAppItem>,
        newlyDone: Map<String, BatchQueueItemState>,
        freshPolicy: PadatPolicy,
    ): List<PadatAppItem> = apps.map { app ->
        val done = newlyDone[app.packageName]
        val polEntry = freshPolicy.apps[app.packageName]
        if (done == null) {
            if (app.policy != polEntry) app.copy(policy = polEntry) else app
        } else if (done.action == "decompress") {
            app.copy(
                policy = null,
                detectedProfile = null,
                mixedProfile = false,
                compressedFiles = 0L,
                savedBytes = 0L,
                physicalBytes = app.logicalBytes,
            )
        } else {
            val norm = polEntry?.takeIf { it.preset != PadatPreset.OFF }?.normalized()
            val newDet = norm?.let {
                DetectedProfile(
                    algo = it.effectiveAlgo(),
                    level = it.effectiveLevel(),
                    clusterKb = it.effectiveClusterKb(),
                )
            } ?: app.detectedProfile
            val newSaved = (app.savedBytes + done.savedDeltaBytes).coerceIn(0L, app.logicalBytes)
            val newPhys = (app.logicalBytes - newSaved).coerceAtLeast(0L)
            app.copy(
                policy = polEntry,
                detectedProfile = newDet,
                mixedProfile = false,
                compressedFiles = (app.compressedFiles + done.compressedFiles)
                    .coerceAtLeast(if (newSaved > 0L) 1L else 0L),
                savedBytes = newSaved,
                physicalBytes = newPhys,
            )
        }
    }

    private fun startStatusPolling() {
        pollJob?.cancel()
        pollJob = viewModelScope.launch(Dispatchers.IO) {
            var firstTick = true
            var sawServiceQueueRunning = _state.value.queue?.running == true && localBatchJob?.isActive != true
            val appliedDonePkgs = HashSet<String>()
            while (isActive) {
                delay(if (firstTick) 120L else 300L)
                firstTick = false
                val st = repo.loadStatus()
                val srvQueue = if (localBatchJob?.isActive == true) null else repo.loadQueue()
                if (srvQueue?.running == true) {
                    sawServiceQueueRunning = true
                }
                val qRunning = srvQueue?.running == true

                // Immediately load policy (~3ms) and optimistically patch any newly finished app
                // BEFORE collapsing its active progress bar, eliminating the ~5s stale-badge flash
                // while full 88-app F2FS stats refresh runs in the background.
                val newlyDone = srvQueue?.items
                    ?.filter { it.state == "done" && it.packageName !in appliedDonePkgs }
                    ?.associateBy { it.packageName }
                    .orEmpty()
                val instantPolicy = if (newlyDone.isNotEmpty() || (sawServiceQueueRunning && !qRunning)) {
                    newlyDone.keys.forEach { appliedDonePkgs.add(it) }
                    repo.loadPolicy()
                } else {
                    null
                }

                _state.update { cur ->
                    val mergedResults = if (srvQueue != null && srvQueue.items.isNotEmpty()) {
                        cur.recentResults + queueItemsToResults(srvQueue.items)
                    } else {
                        cur.recentResults
                    }
                    val patchedApps = if (instantPolicy != null) {
                        patchCompletedApps(cur.apps, newlyDone, instantPolicy)
                    } else {
                        cur.apps
                    }
                    val nextActivePkg = when {
                        qRunning -> srvQueue?.activePackage?.ifEmpty { st?.activePackage }?.ifEmpty { cur.activePackage }
                        localBatchJob?.isActive == true -> cur.activePackage
                        sawServiceQueueRunning && !qRunning -> null
                        else -> cur.activePackage
                    }
                    val nextActiveLabel = when {
                        qRunning -> srvQueue?.activeLabel?.ifEmpty {
                            nextActivePkg?.let { p -> patchedApps.firstOrNull { it.packageName == p }?.label ?: p }
                        }
                        localBatchJob?.isActive == true -> cur.activeLabel
                        sawServiceQueueRunning && !qRunning -> null
                        else -> cur.activeLabel
                    }
                    val nextActiveAction = when {
                        qRunning -> srvQueue?.activeAction?.ifEmpty { st?.activeAction }?.ifEmpty { "compress" }
                        localBatchJob?.isActive == true -> cur.activeAction
                        sawServiceQueueRunning && !qRunning -> null
                        else -> cur.activeAction
                    }
                    cur.copy(
                        status = st ?: cur.status,
                        policy = instantPolicy ?: cur.policy,
                        apps = patchedApps,
                        refreshing = if (sawServiceQueueRunning && !qRunning) true else cur.refreshing,
                        paused = st?.paused ?: cur.paused,
                        queue = srvQueue ?: cur.queue,
                        activePackage = nextActivePkg,
                        activeLabel = nextActiveLabel,
                        activeAction = nextActiveAction,
                        recentResults = mergedResults,
                    )
                }
                if (sawServiceQueueRunning && !qRunning) {
                    val freshPolicy = instantPolicy ?: repo.loadPolicy()
                    val freshApps = repo.loadAllApps(freshPolicy)
                    val freshStatus = repo.loadStatus() ?: st
                    if (freshApps.isNotEmpty()) {
                        repo.saveMemorySnapshot(freshStatus, freshPolicy, freshApps)
                    }
                    _state.update { cur ->
                        cur.copy(
                            status = freshStatus,
                            policy = freshPolicy,
                            apps = if (freshApps.isNotEmpty()) freshApps else cur.apps,
                            refreshing = false,
                            activePackage = null,
                            activeLabel = null,
                            activeAction = null,
                            paused = false,
                        )
                    }
                    break
                }
                if (st != null && !st.busy && !qRunning && _state.value.activePackage == null && localBatchJob?.isActive != true) {
                    break
                }
            }
            pollJob = null
        }
    }

    private fun stopStatusPolling() {
        pollJob?.cancel()
        pollJob = null
    }

    fun setAutoTier1(enabled: Boolean) {
        if (_state.value.isPreview) {
            _state.update { it.copy(policy = it.policy.copy(autoTier1 = enabled)) }
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val updated = _state.value.policy.copy(autoTier1 = enabled)
            if (repo.savePolicy(updated)) {
                repo.saveMemorySnapshot(_state.value.status, updated, _state.value.apps)
                _state.update { it.copy(policy = updated) }
            }
        }
    }

    fun scanApp(pkg: String, entry: AppPolicyEntry) {
        viewModelScope.launch(Dispatchers.IO) {
            _state.update { it.copy(scanningPkg = pkg) }
            val res = repo.scanPackage(pkg, entry)
            _state.update { cur ->
                val map = cur.scanResults.toMutableMap()
                if (res != null) map[pkg] = res
                cur.copy(scanningPkg = null, scanResults = map)
            }
        }
    }

    fun startCompress(app: PadatAppItem, entry: AppPolicyEntry) {
        if (entry.preset == PadatPreset.OFF) {
            startDecompress(app, entry)
            return
        }
        if (app.isRunning) {
            _state.update {
                it.copy(
                    runningPrompt = RunningAppPrompt(
                        packageName = app.packageName,
                        label = app.label,
                        decompress = false,
                        entry = entry,
                    ),
                )
            }
            return
        }
        executeCompress(app.packageName, app.label, entry, forceStop = false, allowRunning = false)
    }

    fun startDecompress(app: PadatAppItem, entry: AppPolicyEntry) {
        if (app.isRunning) {
            _state.update {
                it.copy(
                    runningPrompt = RunningAppPrompt(
                        packageName = app.packageName,
                        label = app.label,
                        decompress = true,
                        entry = entry.copy(preset = PadatPreset.OFF),
                    ),
                )
            }
            return
        }
        executeDecompress(
            app.packageName,
            app.label,
            entry.scopes,
            forceStop = false,
            allowRunning = false,
        )
    }

    fun resolveRunningPrompt(forceStop: Boolean) {
        val prompt = _state.value.runningPrompt ?: return
        _state.update { it.copy(runningPrompt = null) }
        if (prompt.decompress) {
            executeDecompress(
                prompt.packageName,
                prompt.label,
                prompt.entry.scopes,
                forceStop = forceStop,
                allowRunning = !forceStop,
            )
        } else {
            executeCompress(
                prompt.packageName,
                prompt.label,
                prompt.entry,
                forceStop = forceStop,
                allowRunning = !forceStop,
            )
        }
    }

    fun dismissRunningPrompt() {
        _state.update { it.copy(runningPrompt = null) }
    }

    private fun clearJobFields(st: PadatStatus?): PadatStatus? = st?.copy(
        busy = false,
        paused = false,
        pauseReason = "",
        activePackage = "",
        activeAction = "",
        totalFiles = 0L,
        doneFiles = 0L,
        compressedFiles = 0L,
        skippedFiles = 0L,
        errorFiles = 0L,
        totalBytes = 0L,
        doneBytes = 0L,
        savedBytes = 0L,
        elapsedMs = 0L,
        speedBps = 0L,
        currentFile = "",
    )

    private fun executeCompress(
        pkg: String,
        label: String,
        entry: AppPolicyEntry,
        forceStop: Boolean,
        allowRunning: Boolean,
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val runPol = when {
                forceStop -> BatchRunningPolicy.FORCE_STOP
                allowRunning -> BatchRunningPolicy.CONTINUE
                else -> BatchRunningPolicy.SKIP
            }
            val enqueued = repo.enqueueBatch(
                listOf(
                    BatchRequestItem(
                        packageName = pkg,
                        label = label,
                        action = "compress",
                        entry = entry.normalized(),
                        runningPolicy = runPol,
                    ),
                ),
                runPol,
            )
            if (enqueued != null && enqueued > 0) {
                val q = repo.loadQueue()
                _state.update { cur ->
                    val results = cur.recentResults.toMutableMap().apply { remove(pkg) }
                    cur.copy(
                        queue = q,
                        activePackage = q?.activePackage?.ifEmpty { cur.activePackage ?: pkg } ?: pkg,
                        activeLabel = q?.activeLabel?.ifEmpty { cur.activeLabel ?: label } ?: label,
                        activeAction = q?.activeAction?.ifEmpty { "compress" } ?: "compress",
                        paused = false,
                        recentResults = results,
                    )
                }
                startStatusPolling()
                return@launch
            }

            _state.update { cur ->
                val results = cur.recentResults.toMutableMap().apply { remove(pkg) }
                cur.copy(
                    activePackage = pkg,
                    activeLabel = label,
                    activeAction = "compress",
                    paused = false,
                    status = clearJobFields(cur.status),
                    recentResults = results,
                )
            }
            if (forceStop) {
                repo.forceStopPackage(pkg)
                delay(300)
            }

            startStatusPolling()
            val rep = repo.compressPackage(pkg, entry, allowRunning || forceStop)
            stopStatusPolling()

            // Persist policy ONLY after a non-refused, non-cancelled, non-error run so
            // policy.json never drifts ahead of what was actually applied on disk.
            val finalPolicy = if (rep.error == null && !rep.cancelled && !rep.refusedRunning) {
                val updatedApps = _state.value.policy.apps.toMutableMap()
                updatedApps[pkg] = entry.normalized()
                val updated = _state.value.policy.copy(apps = updatedApps)
                repo.savePolicy(updated)
                updated
            } else {
                _state.value.policy
            }

            val appCtx = getApplication<Application>()
            val result = when {
                rep.error != null -> PadatAppResult(rep.error, isError = true)
                rep.cancelled -> PadatAppResult("Cancelled", isCancelled = true)
                rep.refusedRunning -> PadatAppResult(
                    "App is active — force-stop first or choose Continue Anyway",
                    isError = true,
                )
                rep.savedDeltaBytes > 0 -> {
                    val saved = Formatter.formatShortFileSize(appCtx, rep.savedDeltaBytes)
                    PadatAppResult("Saved $saved · ${rep.compressedFiles} compressed · ${rep.skippedProbe} skipped")
                }
                else -> PadatAppResult("${rep.compressedFiles} updated · ${rep.skippedProbe} incompressible skipped")
            }

            val status = repo.loadStatus()
            val apps = repo.loadAllApps(finalPolicy)
            repo.saveMemorySnapshot(status, finalPolicy, apps)
            _state.update { cur ->
                val scans = cur.scanResults.toMutableMap().apply { remove(pkg) }
                val results = cur.recentResults.toMutableMap().apply { put(pkg, result) }
                cur.copy(
                    activePackage = null,
                    activeLabel = null,
                    activeAction = null,
                    paused = false,
                    policy = finalPolicy,
                    status = status,
                    apps = apps,
                    scanResults = scans,
                    recentResults = results,
                )
            }
        }
    }

    private fun executeDecompress(
        pkg: String,
        label: String,
        scopes: PadatScopes,
        forceStop: Boolean,
        allowRunning: Boolean,
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val runPol = when {
                forceStop -> BatchRunningPolicy.FORCE_STOP
                allowRunning -> BatchRunningPolicy.CONTINUE
                else -> BatchRunningPolicy.SKIP
            }
            val fullScopes = PadatScopes(
                apkLib = true,
                artOat = true,
                externalData = true,
                obb = true,
                internalFiles = true,
            )
            val enqueued = repo.enqueueBatch(
                listOf(
                    BatchRequestItem(
                        packageName = pkg,
                        label = label,
                        action = "decompress",
                        entry = AppPolicyEntry(preset = PadatPreset.OFF, scopes = fullScopes),
                        runningPolicy = runPol,
                    ),
                ),
                runPol,
            )
            if (enqueued != null && enqueued > 0) {
                val q = repo.loadQueue()
                _state.update { cur ->
                    val results = cur.recentResults.toMutableMap().apply { remove(pkg) }
                    cur.copy(
                        queue = q,
                        activePackage = q?.activePackage?.ifEmpty { cur.activePackage ?: pkg } ?: pkg,
                        activeLabel = q?.activeLabel?.ifEmpty { cur.activeLabel ?: label } ?: label,
                        activeAction = q?.activeAction?.ifEmpty { "decompress" } ?: "decompress",
                        paused = false,
                        recentResults = results,
                    )
                }
                startStatusPolling()
                return@launch
            }

            _state.update { cur ->
                val results = cur.recentResults.toMutableMap().apply { remove(pkg) }
                cur.copy(
                    activePackage = pkg,
                    activeLabel = label,
                    activeAction = "decompress",
                    paused = false,
                    status = clearJobFields(cur.status),
                    recentResults = results,
                )
            }

            if (forceStop) {
                repo.forceStopPackage(pkg)
                delay(300)
            }

            startStatusPolling()
            val rep = repo.decompressPackage(pkg, fullScopes, allowRunning || forceStop)
            stopStatusPolling()

            val finalPolicy = if (rep.error == null && !rep.cancelled && !rep.refusedRunning) {
                val updatedApps = _state.value.policy.apps.toMutableMap()
                updatedApps.remove(pkg)
                val updated = _state.value.policy.copy(apps = updatedApps)
                repo.savePolicy(updated)
                updated
            } else {
                _state.value.policy
            }

            val result = when {
                rep.error != null -> PadatAppResult(rep.error, isError = true)
                rep.cancelled -> PadatAppResult("Cancelled", isCancelled = true)
                rep.refusedRunning -> PadatAppResult(
                    "App is active — force-stop first or choose Continue Anyway",
                    isError = true,
                )
                else -> PadatAppResult("Decompressed ${rep.decompressedFiles} files")
            }
            val status = repo.loadStatus()
            val apps = repo.loadAllApps(finalPolicy)
            repo.saveMemorySnapshot(status, finalPolicy, apps)
            _state.update { cur ->
                val scans = cur.scanResults.toMutableMap().apply { remove(pkg) }
                val results = cur.recentResults.toMutableMap().apply { put(pkg, result) }
                cur.copy(
                    activePackage = null,
                    activeLabel = null,
                    activeAction = null,
                    paused = false,
                    policy = finalPolicy,
                    status = status,
                    apps = apps,
                    scanResults = scans,
                    recentResults = results,
                )
            }
        }
    }

    fun enqueueBatch(
        selectedApps: List<PadatAppItem>,
        entry: AppPolicyEntry?,
        useSavedPolicy: Boolean,
        keepAppScopes: Boolean,
        decompress: Boolean,
        runningPolicy: BatchRunningPolicy,
    ) {
        if (selectedApps.isEmpty()) return
        val action = when {
            decompress || entry?.preset == PadatPreset.OFF -> "decompress"
            useSavedPolicy -> "sync"
            else -> "compress"
        }
        val reqItems = selectedApps.map { app ->
            BatchRequestItem(
                packageName = app.packageName,
                label = app.label,
                action = action,
                useSavedPolicy = useSavedPolicy,
                keepAppScopes = keepAppScopes,
                entry = entry?.normalized(),
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            val enqueued = repo.enqueueBatch(reqItems, runningPolicy)
            if (enqueued != null && enqueued > 0) {
                val q = repo.loadQueue()
                val firstPkg = q?.activePackage?.ifEmpty { reqItems.first().packageName }
                val firstLbl = q?.activeLabel?.ifEmpty { reqItems.first().label }
                _state.update { cur ->
                    val cleanedResults = cur.recentResults.toMutableMap()
                    reqItems.forEach { cleanedResults.remove(it.packageName) }
                    cur.copy(
                        queue = q,
                        activePackage = firstPkg,
                        activeLabel = firstLbl,
                        activeAction = action,
                        paused = false,
                        status = clearJobFields(cur.status),
                        recentResults = cleanedResults,
                    )
                }
                startStatusPolling()
                return@launch
            }

            // Fallback sequential queue in ViewModel if running against an older system_server.
            runLocalBatchFallback(selectedApps, reqItems, runningPolicy)
        }
    }

    private fun runLocalBatchFallback(
        selectedApps: List<PadatAppItem>,
        reqItems: List<BatchRequestItem>,
        runningPolicy: BatchRunningPolicy,
    ) {
        localBatchJob?.cancel()
        localBatchCancelled = false
        localBatchJob = viewModelScope.launch(Dispatchers.IO) {
            val states = reqItems.map {
                BatchQueueItemState(
                    packageName = it.packageName,
                    label = it.label,
                    action = it.action,
                    state = "queued",
                    message = "",
                    savedDeltaBytes = 0L,
                    compressedFiles = 0L,
                    decompressedFiles = 0L,
                    skippedProbe = 0L,
                )
            }.toMutableList()
            val appByPkg = selectedApps.associateBy { it.packageName }
            var currentPolicy = _state.value.policy

            fun publishQueue(running: Boolean, activeIdx: Int) {
                val done = states.count { it.state == "done" }
                val skipped = states.count { it.state == "skipped" || it.state == "cancelled" }
                val errors = states.count { it.state == "error" }
                val queued = states.count { it.state == "queued" }
                val active = states.getOrNull(activeIdx)
                val q = BatchQueueState(
                    running = running,
                    runningPolicy = runningPolicy.wire,
                    total = states.size,
                    done = done,
                    skipped = skipped,
                    errors = errors,
                    queued = queued,
                    currentIndex = activeIdx,
                    activePackage = if (running) active?.packageName ?: "" else "",
                    activeLabel = if (running) active?.label ?: "" else "",
                    activeAction = if (running) active?.action ?: "" else "",
                    items = states.toList(),
                )
                _state.update { cur ->
                    cur.copy(
                        queue = q,
                        activePackage = if (running) active?.packageName else null,
                        activeLabel = if (running) active?.label else null,
                        activeAction = if (running) active?.action else null,
                        recentResults = cur.recentResults + queueItemsToResults(states),
                    )
                }
            }

            startStatusPolling()
            for (i in reqItems.indices) {
                if (localBatchCancelled) {
                    for (j in i until states.size) {
                        states[j] = states[j].copy(state = "cancelled", message = "Cancelled")
                    }
                    break
                }
                val req = reqItems[i]
                states[i] = states[i].copy(state = "running")
                publishQueue(running = true, activeIdx = i)

                val saved = currentPolicy.apps[req.packageName] ?: appByPkg[req.packageName]?.policy
                val isDecomp = req.action == "decompress" || req.entry?.preset == PadatPreset.OFF
                val effEntry = when {
                    isDecomp -> null
                    req.useSavedPolicy -> saved?.takeIf { it.preset != PadatPreset.OFF }?.normalized()
                    else -> req.entry?.let { e ->
                        if (req.keepAppScopes && saved != null) e.copy(scopes = saved.scopes).normalized()
                        else e.normalized()
                    }
                }
                if (!isDecomp && effEntry == null) {
                    states[i] = states[i].copy(state = "skipped", message = "No saved policy")
                    continue
                }

                val forceStop = runningPolicy == BatchRunningPolicy.FORCE_STOP
                val allowRunning = forceStop || runningPolicy == BatchRunningPolicy.CONTINUE
                if (forceStop) {
                    repo.forceStopPackage(req.packageName)
                    delay(250)
                }
                val rep = if (isDecomp) {
                    repo.decompressPackage(
                        req.packageName,
                        PadatScopes(true, true, true, true, true),
                        allowRunning,
                    )
                } else {
                    repo.compressPackage(req.packageName, effEntry!!, allowRunning)
                }

                states[i] = when {
                    rep.error != null -> states[i].copy(state = "error", message = rep.error)
                    rep.cancelled -> states[i].copy(state = "cancelled", message = "Cancelled")
                    rep.refusedRunning -> states[i].copy(state = "skipped", message = "Skipped (app active)")
                    else -> {
                        if (isDecomp) {
                            val nextApps = currentPolicy.apps.toMutableMap().apply { remove(req.packageName) }
                            currentPolicy = currentPolicy.copy(apps = nextApps)
                            repo.savePolicy(currentPolicy)
                        } else if (!req.useSavedPolicy && effEntry != null) {
                            val nextApps = currentPolicy.apps.toMutableMap().apply { put(req.packageName, effEntry) }
                            currentPolicy = currentPolicy.copy(apps = nextApps)
                            repo.savePolicy(currentPolicy)
                        }
                        states[i].copy(
                            state = "done",
                            savedDeltaBytes = rep.savedDeltaBytes,
                            compressedFiles = rep.compressedFiles,
                            decompressedFiles = rep.decompressedFiles,
                            skippedProbe = rep.skippedProbe,
                        )
                    }
                }
            }
            stopStatusPolling()
            publishQueue(running = false, activeIdx = -1)
            val freshStatus = repo.loadStatus()
            val freshApps = repo.loadAllApps(currentPolicy)
            repo.saveMemorySnapshot(freshStatus, currentPolicy, freshApps)
            _state.update { cur ->
                cur.copy(
                    policy = currentPolicy,
                    status = freshStatus,
                    apps = if (freshApps.isNotEmpty()) freshApps else cur.apps,
                    activePackage = null,
                    activeLabel = null,
                    activeAction = null,
                    paused = false,
                )
            }
        }
    }

    fun togglePause() {
        val next = !_state.value.paused
        viewModelScope.launch(Dispatchers.IO) {
            repo.setPaused(next)
            _state.update { it.copy(paused = next) }
        }
    }

    fun cancelJob() {
        viewModelScope.launch(Dispatchers.IO) {
            repo.cancelJob()
        }
    }

    fun cancelQueue() {
        localBatchCancelled = true
        viewModelScope.launch(Dispatchers.IO) {
            repo.cancelQueue()
        }
    }

    fun cancelPackage(pkg: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repo.cancelPackage(pkg)
        }
    }

    fun dismissResult(pkg: String) {
        _state.update { cur ->
            val results = cur.recentResults.toMutableMap().apply { remove(pkg) }
            cur.copy(recentResults = results)
        }
    }
}
