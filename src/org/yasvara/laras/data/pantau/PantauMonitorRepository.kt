/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.laras.data.pantau

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.os.IServiceManager
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.Process
import android.os.Service
import android.os.ServiceManager
import android.os.SystemClock
import android.provider.Settings
import android.system.Os
import android.util.Log
import com.android.internal.os.BinderInternal
import java.io.File
import java.io.FileInputStream
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.yasvara.laras.data.visibility.AppVisibilityRepository
import yasvara.pantau.IPantau

/** Shared-memory layout constants matching `vendor/yasvara/pantau/core/src/abi.rs` (v3). */
internal object PantauLayout {
    const val MAGIC: Int = 0x31544E50
    const val VERSION: Int = 3
    const val SNAP_SIZE: Int = 2752
    const val MAX_CORES: Int = 16
    const val MAX_CLUSTERS: Int = 6
    const val METRIC_HIST_LEN: Int = 60
    const val MAX_PROCS: Int = 16
    const val PROC_NAME_BYTES: Int = 512

    const val HDR_MAGIC: Int = 0
    const val HDR_VERSION: Int = 4
    const val HDR_SEQ: Int = 12
    const val HDR_NUM_CORES: Int = 50
    const val HDR_NUM_CLUSTERS: Int = 51

    const val OFF_CPU_TOTAL: Int = 64
    const val OFF_CPU_CORE_UTIL: Int = 80
    const val OFF_CPU_CORE_KHZ: Int = 112
    const val OFF_CPU_CLUSTERS: Int = 176
    const val SIZE_CLUSTER_SNAP: Int = 20

    const val OFF_GPU_BUSY: Int = 296
    const val OFF_GPU_CUR_MHZ: Int = 298
    const val OFF_GPU_AVG_MHZ: Int = 300
    const val OFF_GPU_HW_MAX_MHZ: Int = 304

    const val OFF_THERM_CPU: Int = 316
    const val OFF_THERM_GPU: Int = 318
    const val OFF_THERM_BAT: Int = 324

    const val OFF_MEM_TOTAL_KB: Int = 340
    const val OFF_MEM_USED_KB: Int = 348
    const val OFF_MEM_SWAP_TOT_KB: Int = 352
    const val OFF_MEM_SWAP_USED_KB: Int = 356

    const val OFF_PWR_MW: Int = 388
    const val OFF_PWR_UV: Int = 396
    const val OFF_PWR_CAP: Int = 408
    const val OFF_PWR_CHG: Int = 409

    const val OFF_HIST_METRIC_HEAD: Int = 524
    const val OFF_HIST_METRIC_LEN: Int = 526
    const val OFF_HIST_CPU_PCT: Int = 832

    const val OFF_PROCS_COUNT: Int = 1852
    const val OFF_PROCS_ROWS: Int = 1856
    const val OFF_PROCS_NAMES: Int = 2176
    const val SIZE_PROC_ROW: Int = 20
}

data class CoreTelemetry(
    val index: Int,
    val loadPct: Int,
    val curMhz: Int,
    val minMhz: Int,
    val maxMhz: Int,
    val clusterIndex: Int,
    val history: List<Int>,
)

data class ProcessEntry(
    val pid: Int,
    val ppid: Int = 0,
    val uid: Int,
    val userLabel: String = "",
    val displayName: String,
    val processName: String,
    val packageName: String = "",
    val comm: String = "",
    val cmdline: String = "",
    val state: String = "S",
    val resMb: Float,
    val shrMb: Float = 0f,
    val swapMb: Float = 0f,
    val cpuPct: Float,
    val threads: Int = 0,
    val isUserApp: Boolean,
    val lastCore: Int = -1,
    val icon: Drawable?,
) {
    val stateDescription: String
        get() = when (state) {
            "R" -> "R · Running"
            "S" -> "S · Sleeping"
            "D" -> "D · Device I/O"
            "I" -> "I · Idle"
            "T" -> "T · Stopped"
            "t" -> "t · Trace Stop"
            "Z" -> "Z · Zombie"
            "X", "x" -> "X · Dead"
            "K" -> "K · Wakekill"
            "W" -> "W · Waking"
            "P" -> "P · Parked"
            else -> state.ifBlank { "Unknown" }
        }
}

data class ProcessDetail(
    val entry: ProcessEntry,
    val cpuset: String = "",
    val cgroup: String = "",
    val oomAdj: String = "",
    val oomScore: String = "",
    val oomScoreAdj: String = "",
    val cpusAllowed: String = "",
    val voluntaryCtxt: Long = 0L,
    val nonvoluntaryCtxt: Long = 0L,
)

data class ProcessListSnapshot(
    val connected: Boolean = false,
    val fullProcScan: Boolean = false,
    val processes: List<ProcessEntry> = emptyList(),
)

data class MonitorSnapshot(
    val connected: Boolean = false,
    val powerW: Float = 0f,
    val charging: Boolean = false,
    val batteryPct: Int = 0,
    val batteryVoltV: Float = 0f,
    val batteryTempC: Float = 0f,
    val powerHistoryW: List<Float> = emptyList(),
    val socTempC: Float = 0f,
    val gpuTempC: Float = 0f,
    val androidVersion: String = "Android ${Build.VERSION.RELEASE}",
    val kernelVersionNum: String = "",
    val uptimeSec: Long = 0L,
    val socTitle: String = Build.SOC_MODEL.ifBlank { Build.HARDWARE },
    val cpuTotalPct: Int = 0,
    val cpuHistory: List<Int> = emptyList(),
    val cores: List<CoreTelemetry> = emptyList(),
    val gpuName: String = "Adreno GPU",
    val gpuSubInfo: String = "Vulkan",
    val gpuLoadPct: Int = 0,
    val gpuCurMhz: Int = 0,
    val gpuMaxMhz: Int = 0,
    val ramUsedGb: Float = 0f,
    val ramTotalGb: Float = 0f,
    val ramRatio: Float = 0f,
    val zramUsedGb: Float = 0f,
    val zramTotalGb: Float = 0f,
    val processes: List<ProcessEntry> = emptyList(),
)

/**
 * Lock-free `pantaud` memfd monitor repository + on-demand full `/proc` process inspector for Laras.
 *
 * Uses `IPantau.setChromeConsumers()` so it never interferes with Pentas's HUD consumer bits,
 * and reference-counts active UI collectors so `pantaud` returns to 0% idle the moment Laras
 * leaves Monitor/Processes or backgrounds.
 */
object PantauMonitorRepository {
    private const val TAG = "LarasPantau"
    private const val SERVICE_NAME = "yasvara.pantau"
    private const val WAKE_TIMEOUT_MS = 1200L
    private const val WAKE_BACKOFF_MS = 5000L

    // CPU | GPU | THERMAL | MEM | POWER | PROCS
    private const val MASK_MONITOR: Long =
        (1L shl 0) or (1L shl 1) or (1L shl 2) or (1L shl 3) or (1L shl 4) or (1L shl 9)

    private val lock = Any()
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val refCount = AtomicInteger(0)

    @Volatile private var service: IPantau? = null
    @Volatile private var mappedBinder: IBinder? = null
    @Volatile private var mapped: MappedByteBuffer? = null
    @Volatile private var mappedPfd: ParcelFileDescriptor? = null
    @Volatile private var lastWakeFailMs: Long = 0L

    private val nameBytesBuf = ByteArray(PantauLayout.PROC_NAME_BYTES)
    private val appMetaCache = ConcurrentHashMap<String, AppMeta>()
    private val uidMetaCache = ConcurrentHashMap<Int, AppMeta>()
    private val coreHistories = Array(PantauLayout.MAX_CORES) { ArrayDeque<Int>(8) }
    private val powerHistory = ArrayDeque<Float>(24)
    private val cpuFallbackHistory = ArrayDeque<Int>(20)

    private data class AppMeta(
        val label: String,
        val packageName: String,
        val icon: Drawable?,
        val isApp: Boolean,
    )

    private data class StaticHardwareInfo(
        val kernelVersionNum: String,
        val gpuName: String,
        val gpuSubInfo: String,
        val coreMinMhz: IntArray,
        val coreMaxMhz: IntArray,
    )

    @Volatile private var staticInfo: StaticHardwareInfo? = null

    fun observe(context: Context, intervalMs: Long = 1000L): Flow<MonitorSnapshot> = flow {
        val appContext = context.applicationContext
        val hw = staticInfo ?: loadStaticHardwareInfo(appContext).also { staticInfo = it }
        acquire()
        try {
            while (true) {
                if (mapped == null || !isBinderAlive()) {
                    ensureConnected()
                }
                val snap = readSnapshot(appContext, hw)
                emit(snap)
                delay(intervalMs)
            }
        } finally {
            release()
        }
    }.flowOn(Dispatchers.IO)

    /**
     * Observes the full Scene-grade process list:
     * 1. Primary: `pantaud` native Rust `/proc` scanner (`IPantau.query("procs")`), returning all
     *    readable user & native PIDs with true per-PID CPU%, RES, SHR, SWAP, PPID, state, threads.
     * 2. Fallback/Augment: merges `ActivityManager.getRunningAppProcesses()` + `getProcessMemoryInfo()`
     *    and `pantaud` cgroup memfd rows if the running `pantaud` binary/sepolicy is pre-OTA.
     */
    fun observeProcesses(context: Context, intervalMs: Long = 1500L): Flow<ProcessListSnapshot> = flow {
        val appContext = context.applicationContext
        val hw = staticInfo ?: loadStaticHardwareInfo(appContext).also { staticInfo = it }
        acquire()
        try {
            while (true) {
                if (mapped == null || !isBinderAlive()) {
                    ensureConnected()
                }
                val fullList = queryFullProcsFromDaemon(appContext)
                val snap = readSnapshot(appContext, hw)
                val merged = buildHybridProcessList(appContext, snap.processes, fullList.orEmpty())
                emit(
                    ProcessListSnapshot(
                        connected = (fullList != null) || snap.connected || merged.isNotEmpty(),
                        fullProcScan = fullList != null && fullList.size > 20,
                        processes = merged,
                    ),
                )
                delay(intervalMs)
            }
        } finally {
            release()
        }
    }.flowOn(Dispatchers.IO)

    suspend fun loadProcessDetail(context: Context, entry: ProcessEntry): ProcessDetail =
        withContext(Dispatchers.IO) {
            val appContext = context.applicationContext
            if (entry.pid > 0) {
                val raw = runCatching { service?.query("proc ${entry.pid}") }.getOrNull()
                if (!raw.isNullOrBlank() && !raw.contains("\"error\"")) {
                    val parsed = parseDetailJson(raw, entry)
                    if (parsed != null) return@withContext parsed
                }
            }
            // Fallback: enrich memory from ActivityManager if available
            var enriched = entry
            if (entry.pid > 0 && (entry.shrMb <= 0f || entry.swapMb <= 0f)) {
                runCatching {
                    val am = appContext.getSystemService(ActivityManager::class.java)
                    val mi = am?.getProcessMemoryInfo(intArrayOf(entry.pid))?.firstOrNull()
                    if (mi != null) {
                        val resKb = mi.totalPss.takeIf { it > 0 } ?: (entry.resMb * 1024f).toInt()
                        val shrKb = (mi.dalvikSharedDirty + mi.nativeSharedDirty + mi.otherSharedDirty)
                        val swKb = mi.totalSwappedOutPss.coerceAtLeast(0)
                        enriched = entry.copy(
                            resMb = if (entry.resMb > 0f) entry.resMb else resKb / 1024f,
                            shrMb = if (entry.shrMb > 0f) entry.shrMb else shrKb / 1024f,
                            swapMb = if (entry.swapMb > 0f) entry.swapMb else swKb / 1024f,
                        )
                    }
                }
            }
            ProcessDetail(entry = enriched)
        }

    suspend fun forceStopPackage(context: Context, packageName: String): Boolean =
        withContext(Dispatchers.IO) {
            if (packageName.isBlank()) return@withContext false
            val appContext = context.applicationContext
            val viaVis = runCatching {
                AppVisibilityRepository(appContext).forceStopPackage(packageName)
            }.getOrDefault(false)
            if (viaVis) return@withContext true
            runCatching {
                val am = appContext.getSystemService(ActivityManager::class.java)
                am?.forceStopPackage(packageName)
                true
            }.getOrDefault(false)
        }

    fun killProcessPid(pid: Int): Boolean {
        if (pid <= 1) return false
        return runCatching {
            Process.killProcess(pid)
            true
        }.getOrDefault(false)
    }

    fun openAppInfo(context: Context, packageName: String) {
        if (packageName.isBlank()) return
        runCatching {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    private fun queryFullProcsFromDaemon(context: Context): List<ProcessEntry>? {
        val svc = service ?: return null
        val raw = runCatching { svc.query("procs") }.getOrNull() ?: return null
        if (raw.isBlank() || raw.contains("\"error\"")) return null
        return runCatching {
            val root = JSONObject(raw)
            val arr = root.optJSONArray("procs") ?: return@runCatching null
            val out = ArrayList<ProcessEntry>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val pid = o.optInt("p", 0)
                val ppid = o.optInt("pp", 0)
                val uid = o.optInt("u", 0)
                val state = o.optString("s", "S")
                val cpuPct = o.optInt("c", 0) / 10f
                val resMb = o.optLong("r", 0L) / 1024f
                val shrMb = o.optLong("sh", 0L) / 1024f
                val swapMb = o.optLong("sw", 0L) / 1024f
                val threads = o.optInt("t", 1)
                val comm = o.optString("cm", "")
                val nameRaw = o.optString("n", comm).ifBlank { comm }
                val basePkg = nameRaw.substringBefore(':')
                val meta = resolveMetaForProcess(context, uid, basePkg, nameRaw)
                val isApp = meta?.isApp == true || (uid >= 10000 && basePkg.contains('.'))
                out.add(
                    ProcessEntry(
                        pid = pid,
                        ppid = ppid,
                        uid = uid,
                        userLabel = formatUidUser(uid),
                        displayName = meta?.label ?: cleanNativeName(nameRaw, comm),
                        processName = nameRaw,
                        packageName = meta?.packageName ?: if (basePkg.contains('.')) basePkg else "",
                        comm = comm,
                        cmdline = nameRaw,
                        state = state,
                        resMb = resMb,
                        shrMb = shrMb,
                        swapMb = swapMb,
                        cpuPct = cpuPct,
                        threads = threads,
                        isUserApp = isApp,
                        icon = meta?.icon,
                    ),
                )
            }
            out
        }.getOrNull()
    }

    private fun buildHybridProcessList(
        context: Context,
        cgroupProcs: List<ProcessEntry>,
        daemonPartial: List<ProcessEntry>,
    ): List<ProcessEntry> {
        val byPid = LinkedHashMap<Int, ProcessEntry>(128)
        for (p in daemonPartial) {
            if (p.pid > 0) byPid[p.pid] = p
        }

        val cgroupCpuByUid = HashMap<Int, Float>(cgroupProcs.size)
        for (cp in cgroupProcs) {
            cgroupCpuByUid[cp.uid] = (cgroupCpuByUid[cp.uid] ?: 0f) + cp.cpuPct
        }

        // Enrich with all running Android app processes via ActivityManager
        runCatching {
            val am = context.getSystemService(ActivityManager::class.java)
            val running = am?.runningAppProcesses.orEmpty()
            if (running.isNotEmpty()) {
                val pids = IntArray(running.size) { running[it].pid }
                val memInfos = runCatching { am?.getProcessMemoryInfo(pids) }.getOrNull()
                val uidCount = HashMap<Int, Int>(running.size)
                for (r in running) {
                    uidCount[r.uid] = (uidCount[r.uid] ?: 0) + 1
                }
                running.forEachIndexed { idx, r ->
                    if (byPid.containsKey(r.pid)) return@forEachIndexed
                    val mi = memInfos?.getOrNull(idx)
                    val resKb = mi?.totalPss?.takeIf { it > 0 } ?: 0
                    val shrKb = mi?.let { it.dalvikSharedDirty + it.nativeSharedDirty + it.otherSharedDirty } ?: 0
                    val swapKb = mi?.totalSwappedOutPss?.coerceAtLeast(0) ?: 0
                    val procName = r.processName.orEmpty()
                    val basePkg = procName.substringBefore(':')
                    val meta = resolveMetaForProcess(context, r.uid, basePkg, procName)
                    val uidCpu = cgroupCpuByUid[r.uid] ?: 0f
                    val shareCount = (uidCount[r.uid] ?: 1).coerceAtLeast(1)
                    byPid[r.pid] = ProcessEntry(
                        pid = r.pid,
                        ppid = 0,
                        uid = r.uid,
                        userLabel = formatUidUser(r.uid),
                        displayName = meta?.label ?: basePkg.ifBlank { procName },
                        processName = procName,
                        packageName = meta?.packageName ?: basePkg,
                        comm = procName.substringAfterLast('.'),
                        cmdline = procName,
                        state = if (r.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND) "R" else "S",
                        resMb = resKb / 1024f,
                        shrMb = shrKb / 1024f,
                        swapMb = swapKb / 1024f,
                        cpuPct = uidCpu / shareCount,
                        threads = 0,
                        isUserApp = true,
                        icon = meta?.icon,
                    )
                }
            }
        }

        // Also include cgroup processes whose UIDs aren't already represented (skip duplicates when full /proc scan succeeded)
        val representedUids = byPid.values.mapTo(HashSet()) { it.uid }
        val hasFullScan = daemonPartial.size > 20
        val result = ArrayList<ProcessEntry>(byPid.size + cgroupProcs.size)
        result.addAll(byPid.values)
        for (cp in cgroupProcs) {
            if (!representedUids.contains(cp.uid) && (!hasFullScan || cp.isUserApp)) {
                result.add(cp)
            }
        }
        return result
    }

    private fun parseDetailJson(raw: String, base: ProcessEntry): ProcessDetail? = runCatching {
        val o = JSONObject(raw)
        val updated = base.copy(
            pid = o.optInt("pid", base.pid),
            ppid = o.optInt("ppid", base.ppid),
            uid = o.optInt("uid", base.uid),
            userLabel = formatUidUser(o.optInt("uid", base.uid)),
            state = o.optString("state", base.state),
            resMb = o.optLong("res_kb", (base.resMb * 1024f).toLong()) / 1024f,
            shrMb = o.optLong("shr_kb", (base.shrMb * 1024f).toLong()) / 1024f,
            swapMb = o.optLong("swap_kb", (base.swapMb * 1024f).toLong()) / 1024f,
            threads = o.optInt("threads", base.threads),
            comm = o.optString("comm", base.comm),
            cmdline = o.optString("cmdline", base.cmdline),
        )
        ProcessDetail(
            entry = updated,
            cpuset = o.optString("cpuset", ""),
            cgroup = o.optString("cgroup", ""),
            oomAdj = o.optString("oom_adj", ""),
            oomScore = o.optString("oom_score", ""),
            oomScoreAdj = o.optString("oom_score_adj", ""),
            cpusAllowed = o.optString("cpus_allowed", ""),
            voluntaryCtxt = o.optLong("vol_ctxt", 0L),
            nonvoluntaryCtxt = o.optLong("nonvol_ctxt", 0L),
        )
    }.getOrNull()

    private fun acquire() {
        val count = refCount.incrementAndGet()
        if (count == 1) {
            ioScope.launch {
                if (ensureConnected()) {
                    runCatching { service?.setChromeConsumers(MASK_MONITOR) }
                }
            }
        }
    }

    private fun release() {
        val count = refCount.decrementAndGet().coerceAtLeast(0)
        if (count == 0) {
            ioScope.launch {
                runCatching { service?.setChromeConsumers(0L) }
            }
        }
    }

    private fun isBinderAlive(): Boolean {
        val b = mappedBinder ?: return false
        if (!b.isBinderAlive) return false
        val live = ServiceManager.checkService(SERVICE_NAME)
        return live == null || live === b
    }

    private fun ensureConnected(): Boolean {
        if (Looper.myLooper() == Looper.getMainLooper()) return mapped != null && isBinderAlive()
        return synchronized(lock) {
            if (mapped != null && isBinderAlive()) {
                if (refCount.get() > 0) {
                    runCatching { service?.setChromeConsumers(MASK_MONITOR) }
                }
                return@synchronized true
            }
            closeMappingLocked()
            try {
                val binder = ServiceManager.checkService(SERVICE_NAME)
                    ?: wakeServiceBounded(WAKE_TIMEOUT_MS)
                    ?: return@synchronized false
                val iface = IPantau.Stub.asInterface(binder)
                if (refCount.get() > 0) {
                    iface.setChromeConsumers(MASK_MONITOR)
                }
                val pfd = iface.snapshotFd() ?: return@synchronized false
                val buf = FileInputStream(pfd.fileDescriptor).channel
                    .map(FileChannel.MapMode.READ_ONLY, 0L, PantauLayout.SNAP_SIZE.toLong())
                buf.order(ByteOrder.LITTLE_ENDIAN)
                val magic = buf.getInt(PantauLayout.HDR_MAGIC)
                val version = buf.getShort(PantauLayout.HDR_VERSION).toInt() and 0xffff
                if (magic != PantauLayout.MAGIC || version != PantauLayout.VERSION) {
                    Log.w(TAG, "pantaud snapshot ABI mismatch: magic=$magic version=$version")
                    runCatching { pfd.close() }
                    return@synchronized false
                }
                service = iface
                mappedBinder = binder
                mappedPfd = pfd
                mapped = buf
                true
            } catch (t: Throwable) {
                Log.w(TAG, "pantaud connect failed", t)
                closeMappingLocked()
                false
            }
        }
    }

    private fun triggerLazyStart(): IBinder? = runCatching {
        val sm = IServiceManager.Stub.asInterface(
            Binder.allowBlocking(BinderInternal.getContextObject()),
        ) ?: return@runCatching null
        val svc = sm.getService2(SERVICE_NAME) ?: return@runCatching null
        if (svc.tag != Service.serviceWithMetadata) return@runCatching null
        svc.serviceWithMetadata?.service?.let { Binder.allowBlocking(it) }
    }.getOrNull()

    private fun wakeServiceBounded(timeoutMs: Long): IBinder? {
        val now = SystemClock.uptimeMillis()
        val lastFail = lastWakeFailMs
        if (lastFail > 0L && now - lastFail < WAKE_BACKOFF_MS) {
            return ServiceManager.checkService(SERVICE_NAME)?.also { lastWakeFailMs = 0L }
        }
        var binder = triggerLazyStart()
        if (binder != null) {
            lastWakeFailMs = 0L
            return binder
        }
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        while (SystemClock.uptimeMillis() < deadline) {
            SystemClock.sleep(30L)
            binder = ServiceManager.checkService(SERVICE_NAME)
            if (binder != null) {
                lastWakeFailMs = 0L
                return binder
            }
        }
        lastWakeFailMs = SystemClock.uptimeMillis()
        return null
    }

    private fun closeMappingLocked() {
        mapped = null
        mappedBinder = null
        runCatching { mappedPfd?.close() }
        mappedPfd = null
        service = null
    }

    private fun readSnapshot(context: Context, hw: StaticHardwareInfo): MonitorSnapshot {
        val buf = mapped
        val uptimeSec = SystemClock.elapsedRealtime() / 1000L
        if (buf == null || !isBinderAlive()) {
            return MonitorSnapshot(
                connected = false,
                kernelVersionNum = hw.kernelVersionNum,
                uptimeSec = uptimeSec,
                gpuName = hw.gpuName,
                gpuSubInfo = hw.gpuSubInfo,
            )
        }

        repeat(6) {
            val s1 = buf.getInt(PantauLayout.HDR_SEQ)
            if ((s1 and 1) != 0) return@repeat

            val numCores = (buf.get(PantauLayout.HDR_NUM_CORES).toInt() and 0xff)
                .coerceIn(0, PantauLayout.MAX_CORES)
            val numClusters = (buf.get(PantauLayout.HDR_NUM_CLUSTERS).toInt() and 0xff)
                .coerceIn(0, PantauLayout.MAX_CLUSTERS)

            // CPU
            val cpuTotalPct = ((buf.getShort(PantauLayout.OFF_CPU_TOTAL).toInt() and 0xffff) / 10)
                .coerceIn(0, 100)

            val coreClusterMap = IntArray(PantauLayout.MAX_CORES) { 0 }
            val clusterCounts = ArrayList<Int>(numClusters)
            val clusterHwMaxMhz = IntArray(PantauLayout.MAX_CORES) { 0 }
            for (ci in 0 until numClusters) {
                val base = PantauLayout.OFF_CPU_CLUSTERS + ci * PantauLayout.SIZE_CLUSTER_SNAP
                val mask = buf.getInt(base)
                val hwMaxKhz = buf.getInt(base + 12).toLong() and 0xffffffffL
                var count = 0
                for (bit in 0 until PantauLayout.MAX_CORES) {
                    if ((mask and (1 shl bit)) != 0) {
                        coreClusterMap[bit] = ci
                        clusterHwMaxMhz[bit] = (hwMaxKhz / 1000L).toInt()
                        count++
                    }
                }
                if (count > 0) clusterCounts.add(count)
            }

            val coreUtils = IntArray(numCores)
            val coreMhz = IntArray(numCores)
            for (i in 0 until numCores) {
                val uPm = buf.getShort(PantauLayout.OFF_CPU_CORE_UTIL + i * 2).toInt() and 0xffff
                coreUtils[i] = (uPm / 10).coerceIn(0, 100)
                val khz = buf.getInt(PantauLayout.OFF_CPU_CORE_KHZ + i * 4).toLong() and 0xffffffffL
                coreMhz[i] = (khz / 1000L).toInt()
            }

            // GPU
            val gpuLoadPct = ((buf.getShort(PantauLayout.OFF_GPU_BUSY).toInt() and 0xffff) / 10)
                .coerceIn(0, 100)
            val gpuCurMhz = buf.getShort(PantauLayout.OFF_GPU_CUR_MHZ).toInt() and 0xffff
            val gpuAvgMhz = buf.getShort(PantauLayout.OFF_GPU_AVG_MHZ).toInt() and 0xffff
            val gpuMaxMhz = buf.getShort(PantauLayout.OFF_GPU_HW_MAX_MHZ).toInt() and 0xffff
            val gpuMhz = if (gpuCurMhz > 0) gpuCurMhz else gpuAvgMhz

            // Thermal
            val socTempC = buf.getShort(PantauLayout.OFF_THERM_CPU) / 10f
            val gpuTempC = buf.getShort(PantauLayout.OFF_THERM_GPU) / 10f
            val batTempC = buf.getShort(PantauLayout.OFF_THERM_BAT) / 10f

            // Memory (strictly GB!)
            val memTotalKb = buf.getInt(PantauLayout.OFF_MEM_TOTAL_KB).toLong() and 0xffffffffL
            val memUsedKb = buf.getInt(PantauLayout.OFF_MEM_USED_KB).toLong() and 0xffffffffL
            val swapTotKb = buf.getInt(PantauLayout.OFF_MEM_SWAP_TOT_KB).toLong() and 0xffffffffL
            val swapUsedKb = buf.getInt(PantauLayout.OFF_MEM_SWAP_USED_KB).toLong() and 0xffffffffL

            // Power
            val pwrMw = buf.getInt(PantauLayout.OFF_PWR_MW).toLong() and 0xffffffffL
            val voltUv = buf.getInt(PantauLayout.OFF_PWR_UV).toLong() and 0xffffffffL
            val capPct = buf.get(PantauLayout.OFF_PWR_CAP).toInt() and 0xff
            val charging = buf.get(PantauLayout.OFF_PWR_CHG).toInt() != 0

            // CPU history ring
            val mHead = (buf.getShort(PantauLayout.OFF_HIST_METRIC_HEAD).toInt() and 0xffff)
                .coerceIn(0, PantauLayout.METRIC_HIST_LEN - 1)
            val mLen = (buf.getShort(PantauLayout.OFF_HIST_METRIC_LEN).toInt() and 0xffff)
                .coerceIn(0, PantauLayout.METRIC_HIST_LEN)
            val ringCpu = ArrayList<Int>(mLen)
            for (i in 0 until mLen) {
                val ri = (mHead + PantauLayout.METRIC_HIST_LEN - mLen + i) % PantauLayout.METRIC_HIST_LEN
                ringCpu.add((buf.get(PantauLayout.OFF_HIST_CPU_PCT + ri).toInt() and 0xff).coerceIn(0, 100))
            }

            // Processes (cgroup top 16)
            val procCount = (buf.getShort(PantauLayout.OFF_PROCS_COUNT).toInt() and 0xffff)
                .coerceIn(0, PantauLayout.MAX_PROCS)
            val rawProcs = ArrayList<RawProc>(procCount)
            if (procCount > 0) {
                for (i in 0 until PantauLayout.PROC_NAME_BYTES) {
                    nameBytesBuf[i] = buf.get(PantauLayout.OFF_PROCS_NAMES + i)
                }
                for (i in 0 until procCount) {
                    val rb = PantauLayout.OFF_PROCS_ROWS + i * PantauLayout.SIZE_PROC_ROW
                    val uid = buf.getInt(rb)
                    val pid = buf.getInt(rb + 4)
                    val cpuPm = buf.getShort(rb + 8).toInt() and 0xffff
                    val nameOff = (buf.getShort(rb + 10).toInt() and 0xffff)
                        .coerceIn(0, PantauLayout.PROC_NAME_BYTES)
                    val nameLen = (buf.get(rb + 12).toInt() and 0xff)
                        .coerceIn(0, PantauLayout.PROC_NAME_BYTES - nameOff)
                    val isSystem = buf.get(rb + 13).toInt() and 0xff
                    val lastCpu = buf.get(rb + 14).toInt() and 0xff
                    val memKb = buf.getInt(rb + 16).toLong() and 0xffffffffL
                    val rawName = String(nameBytesBuf, nameOff, nameLen, Charsets.UTF_8)
                    rawProcs.add(RawProc(uid, pid, cpuPm, memKb, isSystem, lastCpu, rawName))
                }
            }

            val s2 = buf.getInt(PantauLayout.HDR_SEQ)
            if (s1 == s2) {
                val powerW = abs(pwrMw) / 1000f
                if (powerHistory.size >= 24) powerHistory.removeFirst()
                powerHistory.addLast(powerW)

                if (cpuFallbackHistory.size >= 20) cpuFallbackHistory.removeFirst()
                cpuFallbackHistory.addLast(cpuTotalPct)

                val effectiveCpuHistory = if (ringCpu.size >= 4) {
                    ringCpu.takeLast(20)
                } else {
                    cpuFallbackHistory.toList()
                }

                val cores = ArrayList<CoreTelemetry>(numCores)
                for (i in 0 until numCores) {
                    val q = coreHistories[i]
                    if (q.size >= 6) q.removeFirst()
                    q.addLast(coreUtils[i])
                    val minM = hw.coreMinMhz.getOrElse(i) { 0 }
                    val maxM = hw.coreMaxMhz.getOrElse(i) { 0 }.takeIf { it > 0 }
                        ?: clusterHwMaxMhz[i]
                    cores.add(
                        CoreTelemetry(
                            index = i,
                            loadPct = coreUtils[i],
                            curMhz = coreMhz[i],
                            minMhz = minM,
                            maxMhz = maxM,
                            clusterIndex = coreClusterMap[i],
                            history = q.toList(),
                        ),
                    )
                }

                val socBase = Build.SOC_MODEL.ifBlank { Build.HARDWARE }.uppercase()
                val topoSuffix = if (clusterCounts.isNotEmpty()) {
                    " (${clusterCounts.joinToString("+")})"
                } else {
                    ""
                }

                val ramTotalGb = memTotalKb / 1_048_576f
                val ramUsedGb = memUsedKb / 1_048_576f
                val ramRatio = if (memTotalKb > 0L) (memUsedKb.toFloat() / memTotalKb.toFloat()).coerceIn(0f, 1f) else 0f

                val procs = rawProcs.map { rp ->
                    val isUserApp = rp.isSystem == 0 && rp.uid >= 10000
                    val meta = if (isUserApp) resolveAppMetaByUid(context, rp.uid, rp.rawName) else null
                    ProcessEntry(
                        pid = rp.pid,
                        uid = rp.uid,
                        userLabel = formatUidUser(rp.uid),
                        displayName = meta?.label ?: rp.rawName,
                        processName = meta?.packageName ?: rp.rawName,
                        packageName = meta?.packageName ?: "",
                        comm = rp.rawName,
                        cmdline = meta?.packageName ?: rp.rawName,
                        state = "S",
                        resMb = rp.memKb / 1024f,
                        cpuPct = rp.cpuPm / 10f,
                        isUserApp = isUserApp,
                        lastCore = if (rp.lastCpu == 0xff) -1 else rp.lastCpu,
                        icon = meta?.icon,
                    )
                }

                return MonitorSnapshot(
                    connected = true,
                    powerW = powerW,
                    charging = charging,
                    batteryPct = capPct,
                    batteryVoltV = voltUv / 1_000_000f,
                    batteryTempC = batTempC,
                    powerHistoryW = powerHistory.toList(),
                    socTempC = socTempC,
                    gpuTempC = gpuTempC,
                    kernelVersionNum = hw.kernelVersionNum,
                    uptimeSec = uptimeSec,
                    socTitle = "$socBase$topoSuffix",
                    cpuTotalPct = cpuTotalPct,
                    cpuHistory = effectiveCpuHistory,
                    cores = cores,
                    gpuName = hw.gpuName,
                    gpuSubInfo = hw.gpuSubInfo,
                    gpuLoadPct = gpuLoadPct,
                    gpuCurMhz = gpuMhz,
                    gpuMaxMhz = gpuMaxMhz,
                    ramUsedGb = ramUsedGb,
                    ramTotalGb = ramTotalGb,
                    ramRatio = ramRatio,
                    zramUsedGb = swapUsedKb / 1_048_576f,
                    zramTotalGb = swapTotKb / 1_048_576f,
                    processes = procs,
                )
            }
        }

        return MonitorSnapshot(
            connected = false,
            kernelVersionNum = hw.kernelVersionNum,
            uptimeSec = uptimeSec,
            gpuName = hw.gpuName,
            gpuSubInfo = hw.gpuSubInfo,
        )
    }

    private data class RawProc(
        val uid: Int,
        val pid: Int,
        val cpuPm: Int,
        val memKb: Long,
        val isSystem: Int,
        val lastCpu: Int,
        val rawName: String,
    )

    private fun resolveMetaForProcess(
        context: Context,
        uid: Int,
        basePkg: String,
        fallback: String,
    ): AppMeta? {
        if (basePkg.contains('.')) {
            appMetaCache[basePkg]?.let { return it }
            val pm = context.packageManager
            val resolved = runCatching {
                val ai = pm.getApplicationInfo(basePkg, android.content.pm.PackageManager.MATCH_ALL)
                val label = pm.getApplicationLabel(ai).toString().ifBlank { basePkg }
                val icon = pm.getApplicationIcon(ai)
                AppMeta(label = label, packageName = basePkg, icon = icon, isApp = true)
            }.getOrNull()
            if (resolved != null) {
                if (appMetaCache.size > 320) appMetaCache.clear()
                appMetaCache[basePkg] = resolved
                return resolved
            }
        }
        if (uid >= 10000) {
            return resolveAppMetaByUid(context, uid, fallback)
        }
        return null
    }

    private fun resolveAppMetaByUid(context: Context, uid: Int, fallback: String): AppMeta {
        uidMetaCache[uid]?.let { return it }
        val pm = context.packageManager
        val pkg = runCatching { pm.getPackagesForUid(uid)?.firstOrNull() }.getOrNull()
            ?.takeIf { it.isNotEmpty() }
            ?: runCatching { pm.getNameForUid(uid)?.substringBefore(':') }.getOrNull()
                ?.takeIf { it.isNotEmpty() }
            ?: fallback
        var label = fallback
        var icon: Drawable? = null
        var isApp = false
        runCatching {
            val ai = pm.getApplicationInfo(pkg, 0)
            label = pm.getApplicationLabel(ai).toString().ifBlank { pkg }
            icon = pm.getApplicationIcon(ai)
            isApp = true
        }
        val meta = AppMeta(label = label, packageName = pkg, icon = icon, isApp = isApp)
        if (uidMetaCache.size > 240) uidMetaCache.clear()
        uidMetaCache[uid] = meta
        return meta
    }

    private fun cleanNativeName(cmdline: String, comm: String): String {
        val raw = cmdline.ifBlank { comm }
        if (raw.startsWith('/')) {
            return raw.substringAfterLast('/').ifBlank { comm.ifBlank { raw } }
        }
        return raw
    }

    private fun formatUidUser(uid: Int): String = when {
        uid == 0 -> "root"
        uid == 1000 -> "system"
        uid == 1001 -> "radio"
        uid == 1002 -> "bluetooth"
        uid == 1013 -> "media"
        uid == 1036 -> "logd"
        uid == 1041 -> "audioserver"
        uid == 1046 -> "mediacodec"
        uid == 1047 -> "cameraserver"
        uid == 2000 -> "shell"
        uid >= 10000 -> {
            val userId = uid / 100000
            val appId = (uid % 100000) - 10000
            "u${userId}_a$appId"
        }
        else -> "uid_$uid"
    }

    private fun loadStaticHardwareInfo(context: Context): StaticHardwareInfo {
        val kernelRel = runCatching { Os.uname().release }.getOrDefault("")
        val kernelVersionNum = kernelRel.split('.').take(2).joinToString(".")
            .ifBlank { "6.12" }

        val gpuModelRaw = runCatching {
            File("/sys/class/kgsl/kgsl-3d0/gpu_model").readText().trim()
        }.getOrNull().orEmpty()
        val gpuName = when {
            gpuModelRaw.isNotBlank() -> gpuModelRaw
                .replace("Adreno", "Adreno ")
                .replace("  ", " ")
                .trim()
            else -> "Adreno GPU"
        }

        val vulkanVer = runCatching {
            val features = context.packageManager.systemAvailableFeatures
            val vk = features.firstOrNull { it.name == "android.hardware.vulkan.version" }
            if (vk != null) {
                val major = (vk.version shr 22) and 0x3ff
                val minor = (vk.version shr 12) and 0x3ff
                val patch = vk.version and 0xfff
                "Vulkan $major.$minor.$patch"
            } else {
                "OpenGL ES 3.2"
            }
        }.getOrDefault("Vulkan")

        val minMhz = IntArray(PantauLayout.MAX_CORES)
        val maxMhz = IntArray(PantauLayout.MAX_CORES)
        for (i in 0 until PantauLayout.MAX_CORES) {
            minMhz[i] = readSysKhzToMhz("/sys/devices/system/cpu/cpu$i/cpufreq/cpuinfo_min_freq")
            maxMhz[i] = readSysKhzToMhz("/sys/devices/system/cpu/cpu$i/cpufreq/cpuinfo_max_freq")
        }

        return StaticHardwareInfo(
            kernelVersionNum = kernelVersionNum,
            gpuName = gpuName,
            gpuSubInfo = vulkanVer,
            coreMinMhz = minMhz,
            coreMaxMhz = maxMhz,
        )
    }

    private fun readSysKhzToMhz(path: String): Int = runCatching {
        val khz = File(path).readText().trim().toLong()
        (khz / 1000.0).roundToInt()
    }.getOrDefault(0)
}
