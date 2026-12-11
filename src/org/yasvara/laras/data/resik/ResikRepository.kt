/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.laras.data.resik

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.ServiceManager
import android.os.StatFs
import android.os.UserManager
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import android.view.inputmethod.InputMethodManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import yasvara.resik.IResik

data class ResikLiveStatus(
    val busy: Boolean = false,
    val phase: String = "idle",
    val scannedFiles: Long = 0L,
    val scannedBytes: Long = 0L,
)

data class ResikCustomRule(
    val id: String,
    val label: String,
    val enabled: Boolean = true,
    val rootScope: String = "/data/media/0",
    val requiredSegment: String = "Download",
    val extension: String = "",
    val minAgeSecs: Long = 0L,
    val minSizeBytes: Long = 0L,
)

data class ResikActivityEntry(
    val tsEpoch: Long,
    val freedBytes: Long,
    val deletedCount: Long,
    val quarantinedCount: Long,
    val dryRun: Boolean,
)

data class ResikPolicyModel(
    val appCacheEnabled: Boolean = true,
    val orphanedDataEnabled: Boolean = true,
    val clutterEnabled: Boolean = true,
    val clutterEmptyFolders: Boolean = true,
    val clutterStaleApks: Boolean = true,
    val exactDuplicatesEnabled: Boolean = true,
    val includeRunningApps: Boolean = false,
    val minCacheAgeSecs: Long = 3600L,
    val minDupSizeBytes: Long = 65536L,
    val recoveryBinEnabled: Boolean = true,
    val recoveryRetentionDays: Int = 7,
    val autoCleanEnabled: Boolean = false,
    val autoCleanIntervalHours: Int = 168,
    val protectedPackages: List<String> = emptyList(),
    val protectedPaths: List<String> = listOf("/data/media/0/DCIM", "/data/media/0/Documents"),
    val protectedSegments: List<String> = listOf(".nomedia", "backup", "backups"),
    val customRules: List<ResikCustomRule> = emptyList(),
    val activityLog: List<ResikActivityEntry> = emptyList(),
    val totalFreedBytes: Long = 0L,
    val lastScanEpoch: Long = 0L,
    val lastCleanEpoch: Long = 0L,
)

data class LargeFileEntry(val path: String, val sizeBytes: Long, val mtimeSec: Long)
data class DirRollupEntry(val path: String, val sizeBytes: Long)
data class AppRollupEntry(val packageName: String, val sizeBytes: Long)

data class ResikStorageBreakdown(
    val totalMeasuredBytes: Long = 0L,
    val totalPhysicalBytes: Long = 0L,
    val appCacheBytes: Long = 0L,
    val mediaBytes: Long = 0L,
    val archiveApkBytes: Long = 0L,
    val documentBytes: Long = 0L,
    val otherBytes: Long = 0L,
    val largeFiles: List<LargeFileEntry> = emptyList(),
    val dirRollups: List<DirRollupEntry> = emptyList(),
    val appRollups: List<AppRollupEntry> = emptyList(),
)

data class ResikPlanItem(
    val id: String,
    val path: String,
    val category: String,
    val packageName: String,
    val reason: String,
    val risk: String,
    val sizeBytes: Long,
    val physicalBytes: Long,
    val mtimeSec: Long,
    val isDir: Boolean,
    val keeperPath: String,
)

data class ResikScanPlan(
    val createdEpoch: Long = 0L,
    val planDigest: String = "",
    val scannedFiles: Long = 0L,
    val scannedBytes: Long = 0L,
    val inaccessibleDirs: Long = 0L,
    val durationMs: Long = 0L,
    val reclaimableBytes: Long = 0L,
    val omittedItems: Int = 0,
    val breakdown: ResikStorageBreakdown = ResikStorageBreakdown(),
    val items: List<ResikPlanItem> = emptyList(),
)

data class ResikExecutionReport(
    val dryRun: Boolean = false,
    val usedRecoveryBin: Boolean = false,
    val deletedCount: Long = 0L,
    val quarantinedCount: Long = 0L,
    val freedBytes: Long = 0L,
    val skippedToctouCount: Long = 0L,
    val errorCount: Long = 0L,
    val removedIds: List<String> = emptyList(),
    val details: List<String> = emptyList(),
)

data class ResikRecoveryItem(
    val id: String,
    val originalPath: String,
    val category: String,
    val sizeBytes: Long,
    val tsEpoch: Long,
)

/**
 * Connects on demand to lazy `resikd` (`yasvara.resik`) using `waitForService`
 * and supplies authoritative Android 17 multi-user package state.
 */
class ResikRepository(private val context: Context) {

    private fun bindService(): IResik? {
        val binder = ServiceManager.waitForService(SERVICE_NAME)
            ?: ServiceManager.checkService(SERVICE_NAME)
            ?: return null
        return IResik.Stub.asInterface(binder)
    }

    /** Instant zero-IPC `/data` volume capacity (`usedBytes` to `totalBytes`). */
    fun readDataVolumeUsage(): Pair<Long, Long> = runCatching {
        val stat = StatFs("/data")
        val total = stat.totalBytes
        val avail = stat.availableBytes
        (total - avail).coerceAtLeast(0L) to total
    }.getOrDefault(0L to 0L)

    private fun buildPackageContextJson(): String {
        val pm = context.packageManager
        val um = context.getSystemService(UserManager::class.java)
        val am = context.getSystemService(ActivityManager::class.java)
        val a11y = context.getSystemService(AccessibilityManager::class.java)
        val imm = context.getSystemService(InputMethodManager::class.java)

        val installed = linkedSetOf<String>()
        val flags = PackageManager.PackageInfoFlags.of(
            PackageManager.MATCH_UNINSTALLED_PACKAGES.toLong() or
                PackageManager.MATCH_ARCHIVED_PACKAGES
        )
        val profiles = um?.userProfiles.orEmpty()
        if (profiles.isEmpty()) {
            pm.getInstalledPackages(flags).forEach { installed.add(it.packageName) }
        } else {
            for (user in profiles) {
                runCatching {
                    val userCtx = context.createPackageContextAsUser("android", 0, user)
                    userCtx.packageManager.getInstalledPackages(flags).forEach {
                        installed.add(it.packageName)
                    }
                }.onFailure {
                    pm.getInstalledPackages(flags).forEach { installed.add(it.packageName) }
                }
            }
        }

        val running = linkedSetOf<String>()
        runCatching {
            am?.runningAppProcesses?.forEach { proc ->
                proc.pkgList?.forEach { running.add(it) }
            }
        }

        val protectedPkgs = linkedSetOf<String>(context.packageName, "com.android.systemui")
        runCatching {
            a11y?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                ?.forEach { info ->
                    info.resolveInfo?.serviceInfo?.packageName?.let { protectedPkgs.add(it) }
                }
        }
        runCatching {
            val defaultIme = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.DEFAULT_INPUT_METHOD
            )
            if (!defaultIme.isNullOrBlank()) {
                protectedPkgs.add(defaultIme.substringBefore('/'))
            }
            imm?.enabledInputMethodList?.forEach { imi -> protectedPkgs.add(imi.packageName) }
        }

        return JSONObject().apply {
            put("installed", JSONArray(installed.toList()))
            put("running", JSONArray(running.toList()))
            put("protected", JSONArray(protectedPkgs.toList()))
        }.toString()
    }

    suspend fun getLiveStatus(): ResikLiveStatus = withContext(Dispatchers.IO) {
        val raw = runCatching { bindService()?.statusJson() }.getOrNull().orEmpty()
        val o = runCatching { JSONObject(raw) }.getOrNull() ?: return@withContext ResikLiveStatus()
        ResikLiveStatus(
            busy = o.optBoolean("busy", false),
            phase = o.optString("phase", "idle"),
            scannedFiles = o.optLong("scanned_files", 0L),
            scannedBytes = o.optLong("scanned_bytes", 0L),
        )
    }

    suspend fun getPolicy(): ResikPolicyModel = withContext(Dispatchers.IO) {
        val raw = runCatching { bindService()?.getPolicyJson() }.getOrNull().orEmpty()
        parsePolicy(raw)
    }

    suspend fun savePolicy(policy: ResikPolicyModel): ResikPolicyModel = withContext(Dispatchers.IO) {
        val rulesArr = JSONArray().apply {
            policy.customRules.forEach { r ->
                put(
                    JSONObject().apply {
                        put("id", r.id)
                        put("label", r.label)
                        put("enabled", r.enabled)
                        put("root_scope", r.rootScope)
                        put("required_segment", r.requiredSegment)
                        put("extension", r.extension)
                        put("min_age_secs", r.minAgeSecs)
                        put("min_size_bytes", r.minSizeBytes)
                    }
                )
            }
        }
        val json = JSONObject().apply {
            put("app_cache_enabled", policy.appCacheEnabled)
            put("orphaned_data_enabled", policy.orphanedDataEnabled)
            put("clutter_enabled", policy.clutterEnabled)
            put("clutter_empty_folders", policy.clutterEmptyFolders)
            put("clutter_stale_apks", policy.clutterStaleApks)
            put("exact_duplicates_enabled", policy.exactDuplicatesEnabled)
            put("include_running_apps", policy.includeRunningApps)
            put("min_cache_age_secs", policy.minCacheAgeSecs)
            put("min_dup_size_bytes", policy.minDupSizeBytes)
            put("recovery_bin_enabled", policy.recoveryBinEnabled)
            put("recovery_retention_days", policy.recoveryRetentionDays)
            put("recovery_quota_bytes", 2L * 1024L * 1024L * 1024L)
            put("auto_clean_enabled", policy.autoCleanEnabled)
            put("auto_clean_interval_hours", policy.autoCleanIntervalHours)
            put("protected_packages", JSONArray(policy.protectedPackages))
            put("protected_paths", JSONArray(policy.protectedPaths))
            put("protected_segments", JSONArray(policy.protectedSegments))
            put("custom_rules", rulesArr)
            put("total_freed_bytes", policy.totalFreedBytes)
            put("last_scan_epoch", policy.lastScanEpoch)
            put("last_clean_epoch", policy.lastCleanEpoch)
        }.toString()
        val savedRaw = runCatching { bindService()?.setPolicyJson(json) }.getOrNull().orEmpty()
        ResikAutoCleanJobService.syncSchedule(context, policy.autoCleanEnabled, policy.autoCleanIntervalHours)
        parsePolicy(savedRaw.ifEmpty { json })
    }

    suspend fun scanAndPlan(): ResikScanPlan = withContext(Dispatchers.IO) {
        val pkgCtx = buildPackageContextJson()
        val raw = runCatching { bindService()?.scanAndPlanJson(pkgCtx, "{}") }.getOrNull().orEmpty()
        parseScanPlan(raw)
    }

    /** Plan from the last successful scan. Empty when `resikd` has nothing stored. */
    suspend fun loadLastPlan(): ResikScanPlan = withContext(Dispatchers.IO) {
        val raw = runCatching { bindService()?.lastPlanJson }.getOrNull().orEmpty()
        parseScanPlan(raw)
    }

    suspend fun executePlan(
        selectedIds: Set<String>,
        dryRun: Boolean,
        useRecoveryBin: Boolean,
    ): ResikExecutionReport = withContext(Dispatchers.IO) {
        val req = JSONObject().apply {
            put("dry_run", dryRun)
            put("use_recovery_bin", useRecoveryBin)
            put("selected_ids", JSONArray(selectedIds.toList()))
        }.toString()
        val raw = runCatching { bindService()?.executePlanJson(req) }.getOrNull().orEmpty()
        val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return@withContext ResikExecutionReport()
        ResikExecutionReport(
            dryRun = obj.optBoolean("dry_run", dryRun),
            usedRecoveryBin = obj.optBoolean("used_recovery_bin", useRecoveryBin),
            deletedCount = obj.optLong("deleted_count", 0L),
            quarantinedCount = obj.optLong("quarantined_count", 0L),
            freedBytes = obj.optLong("freed_bytes", 0L),
            skippedToctouCount = obj.optLong("skipped_toctou_count", 0L),
            errorCount = obj.optLong("error_count", 0L),
            removedIds = obj.optJSONArray("removed_ids").toStringList(),
            details = obj.optJSONArray("details").toStringList(),
        )
    }

    suspend fun quarantineQuickReviewPath(path: String): Boolean = withContext(Dispatchers.IO) {
        val raw = runCatching { bindService()?.quarantinePathJson(path) }.getOrNull().orEmpty()
        runCatching { JSONObject(raw).optBoolean("ok", false) }.getOrDefault(false)
    }

    suspend fun listRecoveryBin(): List<ResikRecoveryItem> = withContext(Dispatchers.IO) {
        val raw = runCatching { bindService()?.listRecoveryBinJson() }.getOrNull().orEmpty()
        val arr = runCatching { JSONObject(raw).optJSONArray("items") }.getOrNull() ?: return@withContext emptyList()
        buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    ResikRecoveryItem(
                        id = o.optString("id"),
                        originalPath = o.optString("original_path"),
                        category = o.optString("category", "CLUTTER_TEMP"),
                        sizeBytes = o.optLong("size_bytes", 0L),
                        tsEpoch = o.optLong("ts_epoch", 0L),
                    )
                )
            }
        }
    }

    suspend fun restoreRecoveryBin(ids: Set<String> = emptySet()): Long = withContext(Dispatchers.IO) {
        val req = JSONObject().apply { put("ids", JSONArray(ids.toList())) }.toString()
        val raw = runCatching { bindService()?.restoreRecoveryBinJson(req) }.getOrNull().orEmpty()
        runCatching { JSONObject(raw).optLong("restored_count", 0L) }.getOrDefault(0L)
    }

    suspend fun purgeRecoveryBin(ids: Set<String> = emptySet(), expiredOnly: Boolean): Long = withContext(Dispatchers.IO) {
        val req = JSONObject().apply { put("ids", JSONArray(ids.toList())) }.toString()
        val raw = runCatching { bindService()?.purgeRecoveryBinJson(req, expiredOnly) }.getOrNull().orEmpty()
        runCatching { JSONObject(raw).optLong("purged_files", 0L) }.getOrDefault(0L)
    }

    suspend fun cancelOperation() = withContext(Dispatchers.IO) {
        runCatching {
            val binder = ServiceManager.checkService(SERVICE_NAME) ?: return@runCatching
            IResik.Stub.asInterface(binder)?.cancelOperation()
        }
    }

    private fun parsePolicy(raw: String): ResikPolicyModel {
        val o = runCatching { JSONObject(raw) }.getOrNull() ?: return ResikPolicyModel()
        val rules = buildList {
            val arr = o.optJSONArray("custom_rules")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val r = arr.optJSONObject(i) ?: continue
                    add(
                        ResikCustomRule(
                            id = r.optString("id"),
                            label = r.optString("label"),
                            enabled = r.optBoolean("enabled", true),
                            rootScope = r.optString("root_scope", "/data/media/0"),
                            requiredSegment = r.optString("required_segment"),
                            extension = r.optString("extension"),
                            minAgeSecs = r.optLong("min_age_secs", 0L),
                            minSizeBytes = r.optLong("min_size_bytes", 0L),
                        )
                    )
                }
            }
        }
        val activity = buildList {
            val arr = o.optJSONArray("activity_log")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val h = arr.optJSONObject(i) ?: continue
                    add(
                        ResikActivityEntry(
                            tsEpoch = h.optLong("ts_epoch", 0L),
                            freedBytes = h.optLong("freed_bytes", 0L),
                            deletedCount = h.optLong("deleted_count", 0L),
                            quarantinedCount = h.optLong("quarantined_count", 0L),
                            dryRun = h.optBoolean("dry_run", false),
                        )
                    )
                }
            }
        }
        return ResikPolicyModel(
            appCacheEnabled = o.optBoolean("app_cache_enabled", true),
            orphanedDataEnabled = o.optBoolean("orphaned_data_enabled", true),
            clutterEnabled = o.optBoolean("clutter_enabled", true),
            clutterEmptyFolders = o.optBoolean("clutter_empty_folders", true),
            clutterStaleApks = o.optBoolean("clutter_stale_apks", true),
            exactDuplicatesEnabled = o.optBoolean("exact_duplicates_enabled", true),
            includeRunningApps = o.optBoolean("include_running_apps", false),
            minCacheAgeSecs = o.optLong("min_cache_age_secs", 3600L),
            minDupSizeBytes = o.optLong("min_dup_size_bytes", 65536L),
            recoveryBinEnabled = o.optBoolean("recovery_bin_enabled", true),
            recoveryRetentionDays = o.optInt("recovery_retention_days", 7),
            autoCleanEnabled = o.optBoolean("auto_clean_enabled", false),
            autoCleanIntervalHours = o.optInt("auto_clean_interval_hours", 168),
            protectedPackages = o.optJSONArray("protected_packages").toStringList(),
            protectedPaths = o.optJSONArray("protected_paths").toStringList(),
            protectedSegments = o.optJSONArray("protected_segments").toStringList(),
            customRules = rules,
            activityLog = activity,
            totalFreedBytes = o.optLong("total_freed_bytes", 0L),
            lastScanEpoch = o.optLong("last_scan_epoch", 0L),
            lastCleanEpoch = o.optLong("last_clean_epoch", 0L),
        )
    }

    private fun parseScanPlan(raw: String): ResikScanPlan {
        val o = runCatching { JSONObject(raw) }.getOrNull() ?: return ResikScanPlan()
        val b = o.optJSONObject("breakdown")
        val breakdown = if (b != null) {
            val large = buildList {
                val la = b.optJSONArray("large_files")
                if (la != null) {
                    for (i in 0 until la.length()) {
                        val lf = la.optJSONObject(i) ?: continue
                        add(LargeFileEntry(lf.optString("path"), lf.optLong("size_bytes"), lf.optLong("mtime_sec")))
                    }
                }
            }
            val dirs = buildList {
                val da = b.optJSONArray("dir_rollups")
                if (da != null) {
                    for (i in 0 until da.length()) {
                        val dr = da.optJSONObject(i) ?: continue
                        add(DirRollupEntry(dr.optString("path"), dr.optLong("size_bytes")))
                    }
                }
            }
            val apps = buildList {
                val aa = b.optJSONArray("app_rollups")
                if (aa != null) {
                    for (i in 0 until aa.length()) {
                        val ar = aa.optJSONObject(i) ?: continue
                        add(AppRollupEntry(ar.optString("package"), ar.optLong("size_bytes")))
                    }
                }
            }
            ResikStorageBreakdown(
                totalMeasuredBytes = b.optLong("total_measured_bytes", 0L),
                totalPhysicalBytes = b.optLong("total_physical_bytes", 0L),
                appCacheBytes = b.optLong("app_cache_bytes", 0L),
                mediaBytes = b.optLong("media_bytes", 0L),
                archiveApkBytes = b.optLong("archive_apk_bytes", 0L),
                documentBytes = b.optLong("document_bytes", 0L),
                otherBytes = b.optLong("other_bytes", 0L),
                largeFiles = large,
                dirRollups = dirs,
                appRollups = apps,
            )
        } else {
            ResikStorageBreakdown()
        }
        val arr = o.optJSONArray("items")
        val items = if (arr != null) {
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val it = arr.optJSONObject(i) ?: continue
                    add(
                        ResikPlanItem(
                            id = it.optString("id"),
                            path = it.optString("path"),
                            category = it.optString("category", "APP_CACHE"),
                            packageName = it.optString("package"),
                            reason = it.optString("reason"),
                            risk = it.optString("risk", "SAFE"),
                            sizeBytes = it.optLong("size_bytes", 0L),
                            physicalBytes = it.optLong("physical_bytes", 0L),
                            mtimeSec = it.optLong("mtime_sec", 0L),
                            isDir = it.optBoolean("is_dir", false),
                            keeperPath = it.optString("keeper_path"),
                        )
                    )
                }
            }
        } else {
            emptyList()
        }
        return ResikScanPlan(
            createdEpoch = o.optLong("created_epoch", 0L),
            planDigest = o.optString("plan_digest"),
            scannedFiles = o.optLong("scanned_files", 0L),
            scannedBytes = o.optLong("scanned_bytes", 0L),
            inaccessibleDirs = o.optLong("inaccessible_dirs", 0L),
            durationMs = o.optLong("duration_ms", 0L),
            reclaimableBytes = o.optLong("reclaimable_bytes", 0L),
            omittedItems = o.optInt("omitted_items", 0),
            breakdown = breakdown,
            items = items,
        )
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return buildList(length()) {
            for (i in 0 until length()) {
                val s = optString(i)
                if (s.isNotBlank()) add(s)
            }
        }
    }

    companion object {
        private const val SERVICE_NAME = "yasvara.resik"
    }
}
