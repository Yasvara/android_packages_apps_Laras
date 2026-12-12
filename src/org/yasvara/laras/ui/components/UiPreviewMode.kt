/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.laras.ui.components

import android.content.Context
import android.content.pm.ApplicationInfo
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.yasvara.laras.R
import com.android.server.yasvara.visibility.IYasvaraAppVisibility as VisibilityRules
import org.yasvara.laras.data.kait.InjectedProcess
import org.yasvara.laras.data.kait.KaitModule
import org.yasvara.laras.data.kait.ScopeApp
import org.yasvara.laras.data.ketik.FlagState
import org.yasvara.laras.data.ketik.KetikFeatureDef
import org.yasvara.laras.data.ketik.KetikRuntimeHealth
import org.yasvara.laras.data.lelap.SleepApp
import org.yasvara.laras.data.lelap.WakeEvent
import org.yasvara.laras.data.padat.AppPolicyEntry
import org.yasvara.laras.data.padat.DetectedProfile
import org.yasvara.laras.data.padat.PackageBreakdown
import org.yasvara.laras.data.padat.PadatAlgo
import org.yasvara.laras.data.padat.PadatAppItem
import org.yasvara.laras.data.padat.PadatPolicy
import org.yasvara.laras.data.padat.PadatPreset
import org.yasvara.laras.data.padat.PadatScopes
import org.yasvara.laras.data.padat.PadatStatus
import org.yasvara.laras.data.padat.ScopeBucket
import org.yasvara.laras.data.pasang.PasangSlotInfo
import org.yasvara.laras.data.pasang.PasangStatus
import org.yasvara.laras.data.root.AkarModule
import org.yasvara.laras.data.root.AuditEvent
import org.yasvara.laras.data.root.DeniedAttempt
import org.yasvara.laras.data.root.InstalledApp
import org.yasvara.laras.data.root.RootGrant
import org.yasvara.laras.data.root.RootScope
import org.yasvara.laras.data.root.RootState
import org.yasvara.laras.data.root.RootTier
import org.yasvara.laras.data.root.ZygiskConfig
import org.yasvara.laras.data.samar.AppMode
import org.yasvara.laras.data.samar.Layer
import org.yasvara.laras.data.samar.LayerOverride
import org.yasvara.laras.data.samar.SamarApp
import org.yasvara.laras.data.samar.SamarPlace
import org.yasvara.laras.data.samar.SamarPosition
import org.yasvara.laras.data.samar.Speed
import org.yasvara.laras.data.saring.Category
import org.yasvara.laras.data.saring.CategoryState
import org.yasvara.laras.data.saring.Refusal
import org.yasvara.laras.data.saring.SaringApp
import org.yasvara.laras.data.saring.SaringStats
import org.yasvara.laras.data.tempel.ProfileKind
import org.yasvara.laras.data.tempel.RevertType
import org.yasvara.laras.data.tempel.SecurityGate
import org.yasvara.laras.data.tempel.TempelCaps
import org.yasvara.laras.data.tempel.TempelProfile
import org.yasvara.laras.data.updates.UpdateApp
import org.yasvara.laras.data.updates.UpdatePolicy
import org.yasvara.laras.data.visibility.ObserverConfig
import org.yasvara.laras.data.visibility.TabirTemplate
import org.yasvara.laras.data.visibility.UserApp
import org.yasvara.laras.ui.brightness.BrightnessCurve
import org.yasvara.laras.ui.kait.KaitUi
import org.yasvara.laras.ui.kait.ScopeUi
import org.yasvara.laras.ui.keyboard.FeatureState
import org.yasvara.laras.ui.keyboard.HookBridgeState
import org.yasvara.laras.ui.keyboard.KeyboardUi
import org.yasvara.laras.ui.lelap.LelapUi
import org.yasvara.laras.ui.padat.PadatUiState
import org.yasvara.laras.ui.pasang.PasangUiState
import org.yasvara.laras.ui.root.AkarUi
import org.yasvara.laras.ui.samar.SamarUi
import org.yasvara.laras.ui.saring.SaringUi
import org.yasvara.laras.ui.tempel.TempelUiState
import org.yasvara.laras.ui.updates.AppUpdatesUi
import org.yasvara.laras.ui.visibility.AppVisibilityUi

/**
 * Strictly debug-only UI Preview Mode for inspecting Laras screens when running on a stock
 * Android emulator without Yasvara ROM system services.
 *
 * On non-debuggable / ROM release builds [isDebuggable] is always false and preview data is never
 * activated. When a real Yasvara ROM service is present, ViewModels always prefer live service data.
 */
object LarasUiPreview {
    private const val PREF_FILE = "laras_debug_ui_preview"
    private const val KEY_ENABLED = "enabled"

    @Volatile
    private var initialized = false
    private val _enabled = MutableStateFlow(false)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    fun isDebuggable(context: Context): Boolean =
        (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

    fun ensureInitialized(context: Context) {
        if (!isDebuggable(context)) {
            _enabled.value = false
            return
        }
        if (initialized) return
        synchronized(this) {
            if (!initialized) {
                val prefs = context.applicationContext.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE)
                _enabled.value = prefs.getBoolean(KEY_ENABLED, false)
                initialized = true
            }
        }
    }

    fun isActive(context: Context): Boolean {
        if (!isDebuggable(context)) return false
        ensureInitialized(context)
        return _enabled.value
    }

    fun setEnabled(context: Context, on: Boolean) {
        if (!isDebuggable(context)) return
        ensureInitialized(context)
        _enabled.value = on
        context.applicationContext
            .getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ENABLED, on)
            .apply()
    }

    fun toggle(context: Context) = setEnabled(context, !isActive(context))
}

/**
 * Debug-only, zero-layout-shift floating watermark + draggable pill rendered over the app root
 * whenever UI Preview Mode is active. Never shifts screen layouts or obstructs mockup spacing.
 */
@Composable
fun UiPreviewOverlay(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    if (!LarasUiPreview.isDebuggable(context)) return
    val enabled by LarasUiPreview.enabled.collectAsStateWithLifecycle()
    if (!enabled) return

    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    Box(modifier = modifier.fillMaxSize()) {
        // Ultra-subtle diagonal watermark that passes all touches through
        Column(
            modifier = Modifier
                .fillMaxSize()
                .alpha(0.055f),
            verticalArrangement = Arrangement.SpaceEvenly,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            repeat(3) {
                Text(
                    text = "TESTING · UI PREVIEW",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Black,
                        letterSpacing = 3.sp,
                    ),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    modifier = Modifier.rotate(-22f),
                )
            }
        }

        // Compact draggable floating pill to clearly signal Preview Mode & exit with 1 tap
        Surface(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 12.dp, bottom = 92.dp)
                .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        offsetX += dragAmount.x
                        offsetY += dragAmount.y
                    }
                },
            shape = LarasShapes.Pill,
            color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.84f),
            contentColor = MaterialTheme.colorScheme.inverseOnSurface,
            tonalElevation = 2.dp,
            shadowElevation = 4.dp,
        ) {
            Row(
                modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Visibility,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = stringResource(R.string.ui_preview_label),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(LarasShapes.Pill)
                        .testTag("ui_preview_turn_off")
                        .clickable { LarasUiPreview.setEnabled(context, false) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.ui_preview_disable),
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}

internal fun previewPadatUi(autoTier1: Boolean = true): PadatUiState {
    val apps = listOf(
        PadatAppItem(
            packageName = "com.android.chrome",
            label = "Chrome",
            isRunning = false,
            logicalBytes = 640L * 1024 * 1024,
            physicalBytes = 398L * 1024 * 1024,
            savedBytes = 242L * 1024 * 1024,
            compressedFiles = 184,
            totalFiles = 210,
            detectedProfile = DetectedProfile(PadatAlgo.ZSTD, 3, 64),
            breakdown = PackageBreakdown(
                apkLib = ScopeBucket(420L * 1024 * 1024, 248L * 1024 * 1024, 172L * 1024 * 1024, 96, 102),
                artOat = ScopeBucket(220L * 1024 * 1024, 150L * 1024 * 1024, 70L * 1024 * 1024, 88, 108),
            ),
            policy = AppPolicyEntry(PadatPreset.MAX, PadatAlgo.ZSTD, 3, 64, PadatScopes.TIER1),
        ),
        PadatAppItem(
            packageName = "com.google.android.apps.maps",
            label = "Maps",
            isRunning = false,
            logicalBytes = 512L * 1024 * 1024,
            physicalBytes = 326L * 1024 * 1024,
            savedBytes = 186L * 1024 * 1024,
            compressedFiles = 142,
            totalFiles = 176,
            detectedProfile = DetectedProfile(PadatAlgo.ZSTD, 1, 32),
            breakdown = PackageBreakdown(
                apkLib = ScopeBucket(340L * 1024 * 1024, 210L * 1024 * 1024, 130L * 1024 * 1024, 84, 96),
                artOat = ScopeBucket(172L * 1024 * 1024, 116L * 1024 * 1024, 56L * 1024 * 1024, 58, 80),
            ),
            policy = AppPolicyEntry(PadatPreset.BALANCED, PadatAlgo.ZSTD, 1, 32, PadatScopes.TIER1),
        ),
        PadatAppItem(
            packageName = "com.google.android.youtube",
            label = "YouTube",
            isRunning = true,
            logicalBytes = 380L * 1024 * 1024,
            physicalBytes = 278L * 1024 * 1024,
            savedBytes = 102L * 1024 * 1024,
            compressedFiles = 94,
            totalFiles = 132,
            detectedProfile = DetectedProfile(PadatAlgo.LZ4, 0, 16),
            breakdown = PackageBreakdown(
                apkLib = ScopeBucket(260L * 1024 * 1024, 188L * 1024 * 1024, 72L * 1024 * 1024, 54, 72),
                artOat = ScopeBucket(120L * 1024 * 1024, 90L * 1024 * 1024, 30L * 1024 * 1024, 40, 60),
            ),
            policy = AppPolicyEntry(PadatPreset.FAST, PadatAlgo.LZ4, 0, 16, PadatScopes.TIER1),
        ),
        PadatAppItem(
            packageName = "org.telegram.messenger",
            label = "Telegram",
            isRunning = false,
            logicalBytes = 290L * 1024 * 1024,
            physicalBytes = 290L * 1024 * 1024,
            savedBytes = 0L,
            compressedFiles = 0,
            totalFiles = 98,
            detectedProfile = null,
            breakdown = PackageBreakdown(
                apkLib = ScopeBucket(210L * 1024 * 1024, 210L * 1024 * 1024, 0L, 0, 64),
                artOat = ScopeBucket(80L * 1024 * 1024, 80L * 1024 * 1024, 0L, 0, 34),
            ),
            policy = null,
        ),
    )
    return PadatUiState(
        available = true,
        loading = false,
        refreshing = false,
        status = PadatStatus(
            kernelCompression = true,
            userdataCompression = true,
            compressAutoReserve = true,
            comprWrittenBlocks = 248000,
            comprSavedBlocks = 135680,
            comprAutoReserved = 32768,
            comprNewInodes = 420,
            compressPercent = 35,
            batteryTempMc = 34200,
            busy = false,
            paused = false,
            pauseReason = "",
            activePackage = "",
            activeAction = "",
            totalFiles = 0,
            doneFiles = 0,
            compressedFiles = 420,
            skippedFiles = 0,
            errorFiles = 0,
            totalBytes = 0,
            doneBytes = 0,
            savedBytes = 530L * 1024 * 1024,
            elapsedMs = 0,
            speedBps = 0,
            currentFile = "",
        ),
        policy = PadatPolicy(
            autoTier1 = autoTier1,
            apps = apps.mapNotNull { a -> a.policy?.let { a.packageName to it } }.toMap(),
        ),
        apps = apps,
    )
}

internal fun previewAkarUi(enabled: Boolean = true, frozen: Boolean = false): AkarUi {
    val now = System.currentTimeMillis()
    return AkarUi(
        loading = false,
        refreshing = false,
        available = true,
        state = RootState(
            enabled = enabled,
            frozen = frozen,
            daemonRunning = true,
            daemonInstalled = true,
        ),
        grants = listOf(
            RootGrant(
                uid = 10241,
                tier = RootTier.ROOT,
                scope = RootScope.ALWAYS,
                globalNamespace = true,
                flags = 0,
                expiresMs = 0L,
                grantedMs = now - 86_400_000L * 5,
                lastUsedMs = now - 600_000L,
                packages = listOf("com.termux"),
            ),
            RootGrant(
                uid = 10252,
                tier = RootTier.SHELL,
                scope = RootScope.UNTIL_REBOOT,
                globalNamespace = false,
                flags = 0,
                expiresMs = 0L,
                grantedMs = now - 3_600_000L,
                lastUsedMs = now - 1_200_000L,
                packages = listOf("com.android.settings"),
            ),
        ),
        denied = listOf(
            DeniedAttempt(
                uid = 10299,
                packageName = "com.example.probe",
                lastMs = now - 1_800_000L,
                count = 2,
                reason = "not_enrolled",
            ),
        ),
        audit = listOf(
            AuditEvent(now - 600_000L, "grant", 10241, "root", "com.termux", "su -c id"),
            AuditEvent(now - 1_800_000L, "deny", 10299, "root", "com.example.probe", "not_enrolled"),
        ),
        installedApps = listOf(
            InstalledApp("com.termux", "Termux", 10241, false, listOf("com.termux")),
            InstalledApp("com.android.settings", "Settings", 10252, true, listOf("com.android.settings")),
        ),
        modules = listOf(
            AkarModule(
                id = "yasvara_audio_patch",
                name = "Systemless Hosts",
                version = "v1.4",
                versionCode = "14",
                author = "Yasvara",
                description = "Sample module entry for UI preview.",
                updateJson = "",
                metamodule = false,
                enabled = true,
                remove = false,
                update = false,
                hasWebroot = false,
                hasAction = false,
                hasZygisk = false,
                zygiskAbis = emptyList(),
                managedFeatures = emptyList(),
                mountStrategy = "overlayfs",
                sizeBytes = 240_000L,
            ),
        ),
        zygisk = ZygiskConfig(modulesEnabled = true, enabled = true),
    )
}

internal fun previewSaringUi(names: Boolean = true, pausedUntil: Long = 0L): SaringUi {
    val now = System.currentTimeMillis()
    return SaringUi(
        available = true,
        loading = false,
        names = names,
        browser = true,
        web = true,
        dnsEncrypted = true,
        safesearch = false,
        radioGuard = true,
        boost = true,
        stats = SaringStats(
            checked = 14820,
            refused = 1942,
            names = 186400,
            pausedUntil = pausedUntil,
            updated = now - 3_600_000L * 4,
            cacheHits = 11240,
            poisonBlocked = 12,
        ),
        categories = listOf(
            CategoryState(Category.ADS, true, 92400, 120),
            CategoryState(Category.LOCAL, true, 18200, 14),
            CategoryState(Category.POPUPS, true, 24100, 0),
            CategoryState(Category.THREATS, true, 36900, 40),
            CategoryState(Category.GAMBLING, true, 14800, 0),
            CategoryState(Category.BYPASS, false, 0, 0),
        ),
        apps = listOf(
            SaringApp("com.android.chrome", "Chrome", false, false, 312),
            SaringApp("com.google.android.youtube", "YouTube", false, false, 188),
            SaringApp("com.android.vending", "Play Store", true, true, 0),
        ),
        log = listOf(
            Refusal(now - 90_000L, 10180, 14, "metrics.example-tracker.net", "com.android.chrome"),
            Refusal(now - 240_000L, 10192, 6, "ads.telemetry.invalid", "com.google.android.youtube"),
        ),
    )
}

internal fun previewLelapUi(): LelapUi {
    val now = System.currentTimeMillis()
    return LelapUi(
        available = true,
        loading = false,
        apps = listOf(
            SleepApp("com.instagram.android", "Instagram", strict = true, noBoot = true, noChain = true, noPush = false, hasBootReceiver = true, asleep = true, notifications = true, system = false, widget = false, blocked = 14),
            SleepApp("com.zhiliaoapp.musically", "TikTok", strict = true, noBoot = true, noChain = false, noPush = true, hasBootReceiver = true, asleep = true, notifications = false, system = false, widget = false, blocked = 9),
            SleepApp("com.shopee.id", "Shopee", strict = false, noBoot = true, noChain = true, noPush = false, hasBootReceiver = true, asleep = false, notifications = true, system = false, widget = false, blocked = 5),
            SleepApp("com.google.android.apps.maps", "Maps", strict = false, noBoot = false, noChain = false, noPush = false, hasBootReceiver = false, asleep = false, notifications = false, system = true, widget = false, blocked = 0),
        ),
        events = listOf(
            WakeEvent(now - 120_000L, "boot", "com.shopee.id", "BootCompletedReceiver"),
            WakeEvent(now - 300_000L, "chain", "com.instagram.android", "CrossAppWakeService"),
            WakeEvent(now - 900_000L, "start", "com.zhiliaoapp.musically", "PushWakeReceiver"),
            WakeEvent(now - 1_500_000L, "push", "com.shopee.id", "PromoNotificationService"),
        ),
        cutsOn = setOf("gms_telemetry", "analytics"),
    )
}

internal fun previewUpdatesUi(): AppUpdatesUi = AppUpdatesUi(
    loading = false,
    vaultBytes = 284L * 1024 * 1024,
    available = true,
    isPreview = true,
    apps = listOf(
        UpdateApp("com.google.android.youtube", "YouTube", "20.12.38", 20123800L, "Play Store", false, UpdatePolicy.NEVER, 0),
        UpdateApp("com.android.chrome", "Chrome", "134.0.6998", 69980000L, "Play Store", false, UpdatePolicy.DELAY, 7),
        UpdateApp("org.telegram.messenger", "Telegram", "11.9.0", 57120L, "Play Store", false, UpdatePolicy.ASK, 0),
        UpdateApp("com.spotify.music", "Spotify", "9.0.28", 125800000L, "Play Store", false, UpdatePolicy.AUTO, 0),
    ),
)

internal fun previewTabirUi(): AppVisibilityUi {
    val apps = listOf(
        UserApp("com.bca", "BCA mobile"),
        UserApp("id.dana", "DANA"),
        UserApp("com.reveny.nativecheck", "Native Detector"),
        UserApp("io.github.vvb2060.momo", "Momo"),
        UserApp("com.termux", "Termux"),
        UserApp("org.lsposed.manager", "LSPosed"),
        UserApp("com.topjohnwu.magisk", "Magisk"),
        UserApp("com.android.chrome", "Chrome"),
        UserApp("org.telegram.messenger", "Telegram"),
    )
    val romApps = listOf(
        UserApp("org.yasvara.laras", "Laras", isSystem = true),
        UserApp("org.yasvara.ketik.hook", "Ketik Bridge", isSystem = true),
    )
    val labels = (apps + romApps).associate { it.packageName to it.label }
    val templates = listOf(
        TabirTemplate(
            name = "Banking Strict",
            mode = VisibilityRules.MODE_WHITELIST,
            packages = setOf("com.android.chrome", "org.telegram.messenger"),
        ),
        TabirTemplate(
            name = "Hide Tooling",
            mode = VisibilityRules.MODE_BLACKLIST,
            packages = setOf("com.termux", "org.lsposed.manager", "com.topjohnwu.magisk"),
        ),
    )
    val observerConfigs = mapOf(
        "com.bca" to ObserverConfig(
            mode = VisibilityRules.MODE_WHITELIST,
            packages = emptySet(),
            templates = setOf("Banking Strict"),
        ),
        "com.reveny.nativecheck" to ObserverConfig(
            mode = VisibilityRules.MODE_BLACKLIST,
            packages = setOf("org.yasvara.laras"),
            templates = setOf("Hide Tooling"),
        ),
    )
    val base = AppVisibilityUi(
        loading = false,
        available = true,
        isPreview = true,
        scope = VisibilityRules.SCOPE_SELECTED,
        hideXposed = true,
        hideRomPackages = true,
        hideRootTooling = true,
        devOptionsHideMode = VisibilityRules.DEV_HIDE_ALL_NON_SYSTEM,
        hidden = setOf("com.termux"),
        observers = setOf("id.dana"),
        exceptions = emptySet(),
        callers = setOf("id.dana"),
        modules = setOf("org.lsposed.manager"),
        detectedRom = setOf("org.yasvara.laras", "org.yasvara.ketik.hook"),
        detectedRoot = setOf("com.topjohnwu.magisk"),
        templates = templates,
        observerConfigs = observerConfigs,
        apps = apps,
        romApps = romApps,
        labels = labels,
        suggestedTargets = emptyList(),
        suggestedDetectors = listOf("io.github.vvb2060.momo"),
        viewAs = "com.bca",
    )
    return evaluatePreviewTabirViewAs(base, "com.bca")
}

internal fun evaluatePreviewTabirViewAs(ui: AppVisibilityUi, observer: String?): AppVisibilityUi {
    if (observer == null) {
        return ui.copy(
            viewAs = null,
            viewAsMode = VisibilityRules.MODE_GLOBAL,
            viewAsDevHidden = false,
            viewAsResult = emptyMap(),
        )
    }
    val allTargets = (ui.apps + ui.romApps).map { it.packageName }.distinct().filter { it != observer }
    val globalHidden = buildSet {
        addAll(ui.hidden)
        if (ui.hideXposed) addAll(ui.modules)
        if (ui.hideRootTooling) addAll(ui.detectedRoot)
        if (ui.hideRomPackages) addAll(ui.detectedRom)
    }
    val cfg = ui.observerConfigs[observer]
    val mode = cfg?.mode ?: VisibilityRules.MODE_GLOBAL
    val templatePkgs = cfg?.templates.orEmpty().flatMapTo(HashSet()) { name ->
        ui.templates.firstOrNull { it.name == name }?.packages.orEmpty()
    }
    val effectivePkgs = cfg?.packages.orEmpty() + templatePkgs

    val rawResults = allTargets.associateWith { target ->
        when (mode) {
            VisibilityRules.MODE_WHITELIST -> target !in effectivePkgs
            VisibilityRules.MODE_BLACKLIST -> target in effectivePkgs || target in globalHidden
            else -> ui.isProtectedApp(observer) && target in globalHidden
        }
    }
    val sorted = rawResults.entries
        .sortedWith(
            compareByDescending<Map.Entry<String, Boolean>> { it.value }
                .thenBy { (ui.labels[it.key] ?: it.key).lowercase() },
        )
        .associate { it.key to it.value }

    val devHidden = when (ui.devOptionsHideMode) {
        VisibilityRules.DEV_HIDE_ALL_NON_SYSTEM -> true
        VisibilityRules.DEV_HIDE_OBSERVERS -> ui.isProtectedApp(observer)
        else -> false
    }
    return ui.copy(
        viewAs = observer,
        viewAsMode = mode,
        viewAsDevHidden = devHidden,
        viewAsResult = sorted,
    )
}

internal fun previewKaitModules(): List<KaitModule> = listOf(
    KaitModule(
        packageName = "org.yasvara.ketik.hook",
        label = "Ketik Bridge",
        versionName = "2.1.0",
        versionCode = 210,
        author = "Yasvara",
        description = "Applies dynamic Gboard feature flags at runtime.",
        apiLabel = "API 101",
        isModernApi = true,
        hasNativeHook = false,
        canOpenUi = false,
        enabled = true,
        problem = null,
        scope = listOf("com.google.android.inputmethod.latin"),
        recommended = listOf("com.google.android.inputmethod.latin"),
    ),
    KaitModule(
        packageName = "org.yasvara.statusbar.tweak",
        label = "Statusbar Tuner",
        versionName = "1.4.2",
        versionCode = 142,
        author = "Yasvara",
        description = "Custom clock format and network speed indicator.",
        apiLabel = "API 101",
        isModernApi = true,
        hasNativeHook = true,
        canOpenUi = true,
        enabled = true,
        problem = null,
        scope = listOf("com.android.systemui", "com.android.settings"),
        recommended = listOf("com.android.systemui"),
    ),
    KaitModule(
        packageName = "io.github.sample.pipunlock",
        label = "PiP Everywhere",
        versionName = "0.9.5",
        versionCode = 95,
        author = "Community",
        description = "Allows picture-in-picture playback for media apps.",
        apiLabel = "API 93",
        isModernApi = false,
        hasNativeHook = false,
        canOpenUi = false,
        enabled = false,
        problem = null,
        scope = listOf("com.google.android.youtube"),
        recommended = listOf("com.google.android.youtube", "com.android.chrome"),
    ),
)

internal fun previewKaitUi(existing: KaitUi): KaitUi {
    val modules = previewKaitModules()
    val procs = listOf(
        InjectedProcess("com.android.systemui", 2418, "com.android.systemui"),
        InjectedProcess("com.google.android.inputmethod.latin", 4820, "com.google.android.inputmethod.latin"),
    )
    return existing.copy(
        loading = false,
        available = true,
        isPreview = true,
        frameworkVersion = "Kait 2.0",
        modules = modules,
        injected = procs.map { it.packageName }.toSet(),
        injectedProcesses = procs,
        crashBypassed = emptyList(),
    )
}

internal fun previewScopeUi(moduleName: String, existing: ScopeUi): ScopeUi {
    val mod = previewKaitModules().firstOrNull { it.packageName == moduleName }
        ?: previewKaitModules().first().copy(packageName = moduleName, label = moduleName.substringAfterLast('.'))
    val allApps = listOf(
        ScopeApp("com.android.systemui", "System UI", isSystem = true),
        ScopeApp("com.android.settings", "Settings", isSystem = true),
        ScopeApp("com.google.android.inputmethod.latin", "Gboard", isSystem = false),
        ScopeApp("com.android.chrome", "Chrome", isSystem = false),
        ScopeApp("com.google.android.youtube", "YouTube", isSystem = false),
        ScopeApp("org.telegram.messenger", "Telegram", isSystem = false),
    )
    val visibleApps = if (existing.showSystem) allApps else allApps.filter { !it.isSystem || it.packageName in mod.scope || it.packageName in mod.recommended }
    return existing.copy(
        loading = false,
        available = true,
        isPreview = true,
        module = mod,
        apps = visibleApps,
        selected = if (existing.isPreview) existing.selected else mod.scope.toSet(),
        recommended = mod.recommended.toSet(),
        runningPackages = setOf("com.android.systemui", "com.google.android.inputmethod.latin"),
    )
}

internal fun previewKetikUi(catalog: List<KetikFeatureDef>): KeyboardUi {
    val defaultOn = catalog.take(3).mapTo(HashSet()) { it.id }
    return KeyboardUi(
        loading = false,
        available = true,
        installed = true,
        isPreview = true,
        features = catalog,
        on = defaultOn,
        states = defaultOn.associateWith { FeatureState.ACTIVE },
        health = KetikRuntimeHealth(
            versionName = "15.1.04.7219",
            versionCode = 151047219L,
            running = true,
            hasRestrictions = false,
            totalFlags = 1482,
            tags = setOf("ai_core", "smart_compose", "stylus"),
            handlers = setOf("KaitHook", "ManagedConfig"),
            modules = setOf("writing_tools", "voice_toolbar"),
        ),
        hookState = HookBridgeState.ACTIVE,
        hookBusy = false,
        reverted = emptyList(),
    )
}

internal fun previewTempelUi(existing: TempelUiState): TempelUiState {
    val profiles = listOf(
        TempelProfile(
            id = 1,
            kind = ProfileKind.UID_TYPE_A,
            name = "Office Access",
            colorArgb = 0xFF2563EB.toInt(),
            iconId = 0,
            gate = SecurityGate.SCREEN_ON,
            revertType = RevertType.TIMEOUT,
            revertSec = 60,
            showOnLockscreen = true,
            walletPkg = "",
            uidHex = "04A3219C",
            atqaHex = "0400",
            sakHex = "08",
            sysCodeHex = "",
            pmmHex = "",
            payloadLen = 1024,
        ),
        TempelProfile(
            id = 2,
            kind = ProfileKind.NDEF_T4T,
            name = "Home Wi-Fi Tag",
            colorArgb = 0xFF7C3AED.toInt(),
            iconId = 1,
            gate = SecurityGate.ALWAYS,
            revertType = RevertType.AFTER_TAP,
            revertSec = 0,
            showOnLockscreen = false,
            walletPkg = "",
            uidHex = "04884412AA3380",
            atqaHex = "4400",
            sakHex = "20",
            sysCodeHex = "",
            pmmHex = "",
            payloadLen = 128,
        ),
        TempelProfile(
            id = 3,
            kind = ProfileKind.PAYMENT_WALLET,
            name = "Google Wallet",
            colorArgb = 0xFF00AA5B.toInt(),
            iconId = 2,
            gate = SecurityGate.UNLOCKED,
            revertType = RevertType.STICKY,
            revertSec = 0,
            showOnLockscreen = true,
            walletPkg = "com.google.android.apps.walletnfcrel",
            uidHex = "",
            atqaHex = "",
            sakHex = "",
            sysCodeHex = "",
            pmmHex = "",
            payloadLen = 0,
        ),
    )
    return existing.copy(
        available = true,
        isPreview = true,
        caps = TempelCaps(
            nfcOn = true,
            observeSupported = true,
            observeEnabled = false,
            listenOnly = false,
            walletPkg = "com.google.android.apps.walletnfcrel",
            activeId = 1,
        ),
        profiles = profiles,
        activeId = 1,
        defaultPaymentId = 3,
        writeSourceId = 1,
    )
}

internal fun previewPasangUi(existing: PasangUiState): PasangUiState = existing.copy(
    loading = false,
    daemonAvailable = true,
    isPreview = true,
    isDevVisible = true,
    buildDisplay = "YasvaraOS 16.0 · 20261205",
    runningKernel = "6.6.58-yasvara-gki+",
    slotInfo = PasangSlotInfo(
        version = "2.4",
        currentSlot = 0,
        currentSuffix = "_a",
        activeBootSlot = 0,
        slotABootable = true,
        slotASuccessful = true,
        slotBBootable = true,
        slotBSuccessful = true,
        mergeStatus = "none",
        superTotalBytes = 9_663_676_416L,
        superUsedBytes = 5_905_580_032L,
        superFreeBytes = 3_758_096_384L,
        activePartitionCount = 6,
        overlayActive = false,
        overlayFiles = 0L,
        overlayBytes = 0L,
    ),
    status = PasangStatus(phase = "idle", busy = false, activeSlot = 0, targetSlot = 1),
)

internal fun previewSamarUi(existing: SamarUi): SamarUi = existing.copy(
    available = true,
    loading = false,
    isPreview = true,
    on = true,
    position = SamarPosition(
        lat = -6.175392,
        lng = 106.827153,
        altitude = 12.0,
        speed = 0.0,
        heading = 0.0,
        speedPreset = Speed.WALK,
        hasPlace = true,
    ),
    places = listOf(
        SamarPlace(0, "Monas, Jakarta", -6.175392, 106.827153),
        SamarPlace(1, "Bandung", -6.917464, 107.619123),
        SamarPlace(2, "Yogyakarta", -7.795580, 110.369490),
    ),
    layers = Layer.RADIO.bit or Layer.BLE.bit,
    apps = listOf(
        SamarApp("com.google.android.apps.maps", "Maps", system = false, mode = AppMode.FOLLOW, layers = LayerOverride()),
        SamarApp("com.gojek.app", "Gojek", system = false, mode = AppMode.OWN, layers = LayerOverride(Layer.RADIO.bit, Layer.RADIO.bit)),
        SamarApp("com.android.chrome", "Chrome", system = false, mode = AppMode.REAL, layers = LayerOverride()),
    ),
    appPlaces = mapOf(
        "com.gojek.app" to SamarPosition(-6.917464, 107.619123, 768.0, 0.0, 0.0, Speed.BIKE, true),
    ),
)

internal fun previewNadaSchemaText(): String = listOf(
    "v\t5",
    "g\tmain\tMaster\tmaster\tMaster switch and headroom control.",
    "g\teq\tEqualizer\ttone\tGraphic and parametric equalizer.",
    "g\tbass\tBass\ttone\tSub-bass extension and psychoacoustic overtones.",
    "g\texc\tExciter\tcolour\tAdds crisp high-frequency harmonics.",
    "g\ttube\tTube\tcolour\tAsymmetric triode warmth and harmonic saturation.",
    "g\txfeed\tCrossfeed\tspatial\tNatural headphone crossfeed and externalization.",
    "g\twidth\tStereo width\tspatial\tMid/side stereo stage width adjustment.",
    "g\tmbc\tMultiband compressor\tdynamics\tThree-band dynamic control.",
    "g\tcomp\tCompressor\tdynamics\tSingle-band dynamic range compression.",
    "g\tloud\tLoudness levelling\tdynamics\tBS.1770 loudness normalization.",
    "g\tconv\tConvolver\ttone\tImpulse response convolution filter.",
    "g\tout\tOutput\toutput\tOutput gain, balance, and true-peak limiter.",
    "g\tdolby\tDolby Atmos\tdsp\tHardware DSP spatializer and tuning profile.",
    "p\ton\tmain\tbool\t0\t1\t1\t0\t\tEnable",
    "p\tpre.auto\tmain\tbool\t0\t1\t1\t1\t\tAuto headroom",
    "p\tpre.gain\tmain\tnum\t-24\t0\t0.1\t0\tdB\tManual preamp",
    "p\teq.on\teq\tbool\t0\t1\t1\t0\t\tEnable",
    "p\teq.bands\teq\tbands\t0\t0\t0\t0\t\tBands",
    "p\tbass.on\tbass\tbool\t0\t1\t1\t0\t\tEnable",
    "p\tbass.gain\tbass\tnum\t0\t12\t0.5\t4\tdB\tBoost",
    "p\tbass.freq\tbass\tnum\t40\t200\t5\t100\tHz\tCorner",
    "p\tbass.harm\tbass\tnum\t0\t100\t1\t0\t%\tPsychoacoustic bass",
    "p\tbass.cut\tbass\tnum\t0\t300\t5\t0\tHz\tSpeaker low limit",
    "p\texc.on\texc\tbool\t0\t1\t1\t0\t\tEnable",
    "p\texc.amount\texc\tnum\t0\t100\t1\t30\t%\tAmount",
    "p\texc.freq\texc\tnum\t1000\t10000\t100\t3000\tHz\tCorner",
    "p\ttube.on\ttube\tbool\t0\t1\t1\t0\t\tEnable",
    "p\ttube.mode\ttube\tenum\t0\t1\t1\t0\tWarmth,Drive\tSaturation mode",
    "p\ttube.drive\ttube\tnum\t0\t100\t1\t30\t%\tDrive",
    "p\txfeed.on\txfeed\tbool\t0\t1\t1\t0\t\tEnable",
    "p\txfeed.mode\txfeed\tenum\t0\t1\t1\t0\tStudio,Externalize\tSpatial mode",
    "p\txfeed.level\txfeed\tnum\t1\t12\t0.5\t4.5\tdB\tLevel",
    "p\txfeed.freq\txfeed\tnum\t400\t1200\t50\t700\tHz\tCorner",
    "p\twidth.on\twidth\tbool\t0\t1\t1\t0\t\tEnable",
    "p\twidth.amount\twidth\tnum\t0\t200\t5\t120\t%\tWidth",
    "p\tmbc.on\tmbc\tbool\t0\t1\t1\t0\t\tEnable",
    "p\tmbc.xlow\tmbc\tnum\t60\t1000\t10\t200\tHz\tLow band up to",
    "p\tmbc.xhigh\tmbc\tnum\t1000\t10000\t100\t4000\tHz\tHigh band from",
    "p\tmbc.threshold\tmbc\tnum\t-50\t0\t0.5\t-24\tdB\tThreshold",
    "p\tmbc.ratio\tmbc\tnum\t1\t10\t0.1\t2.5\t:1\tRatio",
    "p\tmbc.attack\tmbc\tnum\t0.5\t100\t0.5\t10\tms\tAttack",
    "p\tmbc.release\tmbc\tnum\t20\t1000\t5\t150\tms\tRelease",
    "p\tmbc.makeup\tmbc\tnum\t0\t12\t0.5\t0\tdB\tMake-up gain",
    "p\tmbc.auto_makeup\tmbc\tbool\t0\t1\t1\t0\t\tAuto make-up gain",
    "p\tmbc.adapt_rel\tmbc\tbool\t0\t1\t1\t0\t\tAdaptive release",
    "p\tcomp.on\tcomp\tbool\t0\t1\t1\t0\t\tEnable",
    "p\tcomp.threshold\tcomp\tnum\t-50\t0\t0.5\t-24\tdB\tThreshold",
    "p\tcomp.ratio\tcomp\tnum\t1\t20\t0.1\t2\t:1\tRatio",
    "p\tcomp.attack\tcomp\tnum\t0.1\t100\t0.1\t20\tms\tAttack",
    "p\tcomp.release\tcomp\tnum\t10\t1000\t5\t200\tms\tRelease",
    "p\tcomp.makeup\tcomp\tnum\t0\t18\t0.5\t0\tdB\tMake-up gain",
    "p\tcomp.auto_makeup\tcomp\tbool\t0\t1\t1\t0\t\tAuto make-up gain",
    "p\tcomp.adapt_rel\tcomp\tbool\t0\t1\t1\t0\t\tAdaptive release",
    "p\tloud.on\tloud\tbool\t0\t1\t1\t0\t\tEnable",
    "p\tloud.target\tloud\tnum\t-30\t-8\t0.5\t-18\tLUFS\tTarget",
    "p\tloud.max\tloud\tnum\t0\t12\t0.5\t6\tdB\tLargest correction",
    "p\tloud.speed\tloud\tnum\t0.5\t10\t0.5\t3\ts\tReaction time",
    "p\tconv.on\tconv\tbool\t0\t1\t1\t0\t\tEnable",
    "p\tconv.ir\tconv\ttext\t0\t0\t0\t0\t\tImpulse response",
    "p\tout.gain\tout\tnum\t-24\t12\t0.1\t0\tdB\tOutput gain",
    "p\tout.balance\tout\tnum\t-100\t100\t1\t0\t%\tBalance",
    "p\tlim.ceiling\tout\tnum\t-6\t0\t0.1\t-1\tdB\tLimiter ceiling",
    "p\tlim.release\tout\tnum\t10\t500\t5\t80\tms\tLimiter release",
    "p\tlim.adapt_rel\tout\tbool\t0\t1\t1\t1\t\tAdaptive release",
    "p\tdolby.on\tdolby\tbool\t0\t1\t1\t1\t\tEnable",
    "p\tdolby.profile\tdolby\tenum\t0\t3\t1\t0\tDynamic,Movie,Music,Voice\tProfile",
).joinToString("\n")

internal fun previewNadaProfiles(): Map<String, Map<String, String>> = mapOf(
    "spk" to mapOf(
        "on" to "1",
        "eq.on" to "1",
        "eq.bands" to "pk/566/4.7/3.63,pk/4398/-11/1.64,pk/8930/5.2/1.74,pk/12000/3.9/1.66",
        "bass.on" to "1",
        "bass.gain" to "0",
        "bass.cut" to "300",
        "bass.harm" to "100",
        "lim.adapt_rel" to "1",
        "dolby.on" to "1",
    ),
    "bt" to mapOf(
        "on" to "1",
        "eq.on" to "1",
        "eq.bands" to "ls/29/-3.9/0.54,pk/458/1.1/0.77,pk/2041/-0.8/1.08,pk/9420/-5.1/1.26",
        "tube.on" to "1",
        "tube.mode" to "0",
        "tube.drive" to "20",
        "xfeed.on" to "1",
        "xfeed.mode" to "0",
        "xfeed.level" to "4.5",
        "xfeed.freq" to "700",
        "lim.adapt_rel" to "1",
        "dolby.on" to "1",
    ),
    "wired" to mapOf(
        "on" to "1",
        "xfeed.on" to "1",
        "xfeed.mode" to "0",
        "xfeed.level" to "4.5",
        "xfeed.freq" to "700",
        "mbc.auto_makeup" to "1",
        "mbc.adapt_rel" to "1",
        "comp.auto_makeup" to "1",
        "comp.adapt_rel" to "1",
        "lim.adapt_rel" to "1",
        "dolby.on" to "0",
    ),
    "usb" to mapOf("on" to "0", "dolby.on" to "0"),
    "other" to mapOf("on" to "0", "dolby.on" to "0"),
)

internal fun previewNadaImpulses(): List<String> = listOf(
    "Studio_Nearfield_48k",
    "Warm_Tube_Preamp",
    "Concert_Hall_Dry",
)

internal fun previewNadaState(
    route: String,
    values: Map<String, String>,
    coordMode: Int = 1,
): String {
    val masterOn = (values["on"]?.toFloatOrNull() ?: 0f) != 0f
    val dolbyOn = (values["dolby.on"]?.toFloatOrNull() ?: 1f) != 0f
    val coordState = when (coordMode) {
        0 -> "off"
        1 -> if (masterOn && dolbyOn) "coop_active" else "coop_idle"
        2 -> if (dolbyOn) "exclusive_hw" else "exclusive_sw"
        else -> "off"
    }
    val coordLines = listOf(
        "dsp_coord_mode $coordMode",
        "dsp_coord_state $coordState",
    )
    val activeStages = buildList {
        if (masterOn && coordState != "exclusive_hw") {
            if ((values["eq.on"]?.toFloatOrNull() ?: 0f) != 0f) add("eq")
            if ((values["bass.on"]?.toFloatOrNull() ?: 0f) != 0f) add("bass")
            if ((values["exc.on"]?.toFloatOrNull() ?: 0f) != 0f) add("exc")
            if ((values["tube.on"]?.toFloatOrNull() ?: 0f) != 0f) add("tube")
            if ((values["xfeed.on"]?.toFloatOrNull() ?: 0f) != 0f) add("xfeed")
            if ((values["width.on"]?.toFloatOrNull() ?: 0f) != 0f) add("width")
            if ((values["mbc.on"]?.toFloatOrNull() ?: 0f) != 0f) add("mbc")
            if ((values["comp.on"]?.toFloatOrNull() ?: 0f) != 0f) add("comp")
            if ((values["loud.on"]?.toFloatOrNull() ?: 0f) != 0f) add("loud")
            if ((values["conv.on"]?.toFloatOrNull() ?: 0f) != 0f) add("conv")
        }
    }
    val insertLines = if (activeStages.isEmpty()) {
        listOf("insert kind=mixer route=$route stages=- rate=48000 added_latency_frames=0 pre_db=0.0 lim_max_db=0.0 calls=0 avg_ns=0 p99_ns=0 max_ns=0 overload=0")
    } else {
        val stages = activeStages.joinToString(",")
        val preDb = if ("eq" in activeStages) "-5.6" else "-1.5"
        listOf(
            "insert kind=mixer route=$route stages=$stages rate=48000 added_latency_frames=192 pre_db=$preDb lim_max_db=0.4 calls=1420 avg_ns=84200 p99_ns=138000 max_ns=192000 overload=0",
            "insert kind=fast route=$route stages=$stages rate=48000 added_latency_frames=48 pre_db=$preDb lim_max_db=0.0 calls=620 avg_ns=31400 p99_ns=54000 max_ns=82000 overload=0",
        )
    }
    return (insertLines + coordLines).joinToString("\n")
}

internal fun previewKetikFlags(): List<FlagState> = listOf(
    FlagState("enable_writing_tools", "Boolean", "true", setOf("MANAGED_CONFIG")),
    FlagState("enable_proofread_inline", "Boolean", "true", setOf("MANAGED_CONFIG")),
    FlagState("enable_gm3_expressive_theme", "Boolean", "true", setOf("MANAGED_CONFIG")),
    FlagState("enable_floating_blur_background", "Boolean", "false", setOf("DEFAULT")),
    FlagState("enable_smart_reply_ai_core", "Boolean", "false", setOf("DEFAULT")),
    FlagState("enable_free_cursor_glide", "Boolean", "true", setOf("DEFAULT")),
    FlagState("enable_ocr_scan_toolbar", "Boolean", "false", setOf("DEFAULT")),
    FlagState("enable_emoji2_kitchen_remix", "Boolean", "true", setOf("DEFAULT")),
    FlagState("jarvis_max_context_tokens", "Long", "2048", setOf("MANAGED_CONFIG")),
    FlagState("keyboard_corner_radius_dp", "Long", "16", setOf("DEFAULT")),
    FlagState("expressive_font_variant", "String", "rounded", setOf("DEFAULT")),
)

internal fun previewBrightnessCurve(): BrightnessCurve = BrightnessCurve(
    lux = floatArrayOf(0f, 10f, 50f, 150f, 500f, 2000f, 10000f, 50000f, 100000f),
    nits = floatArrayOf(4f, 28f, 75f, 145f, 260f, 440f, 680f, 920f, 1000f),
)
