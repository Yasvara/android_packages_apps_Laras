/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.yasvara.laras.ui.screens

import android.content.Intent
import android.net.Uri
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.os.bundleOf
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import androidx.compose.foundation.border
import androidx.compose.ui.unit.sp
import org.yasvara.laras.R
import org.yasvara.laras.catalog.ClockPhaseMode
import org.yasvara.laras.catalog.ClockPlacement
import org.yasvara.laras.catalog.ClockPosition
import org.yasvara.laras.catalog.Element
import org.yasvara.laras.catalog.Prefs
import org.yasvara.laras.catalog.Surface as StudioSurface
import org.yasvara.laras.data.PrefEditor
import org.yasvara.laras.data.PrefSnapshot
import org.yasvara.laras.data.theme.YasThemeJson
import org.yasvara.laras.depth.DepthCard
import org.yasvara.laras.ui.clock.ClockFaceEditor
import org.yasvara.laras.ui.components.EntryList
import org.yasvara.laras.ui.components.icon
import org.yasvara.laras.ui.icons.IconsEditor
import org.yasvara.laras.ui.preview.DeviceState
import org.yasvara.laras.ui.preview.KeyguardRenderer
import org.yasvara.laras.ui.preview.LocalKeyguardRenderer
import org.yasvara.laras.ui.preview.LocalStatusBarSamples
import org.yasvara.laras.ui.preview.LockView
import org.yasvara.laras.ui.preview.StatusBarSamples
import org.yasvara.laras.ui.preview.SurfaceCanvas
import org.yasvara.laras.ui.studio.AodControlsPanel
import org.yasvara.laras.ui.studio.BootLiveBootControlsPanel
import org.yasvara.laras.ui.studio.ChargingEffectsControlsPanel
import org.yasvara.laras.ui.studio.ClockEffectVisualGrid
import org.yasvara.laras.ui.studio.ClockTransformModel
import org.yasvara.laras.ui.studio.ComponentColorPaletteRow
import org.yasvara.laras.ui.studio.DEFAULT_STUDIO_LAYER_ORDER
import org.yasvara.laras.ui.studio.EffectsStageMode
import org.yasvara.laras.ui.studio.KacaGlassControlsPanel
import org.yasvara.laras.ui.studio.LockEditableTarget
import org.yasvara.laras.ui.studio.LockScreenChargingCustomizerSection
import org.yasvara.laras.ui.studio.LockStickerModel
import org.yasvara.laras.ui.studio.LockStickersInspectorSection
import org.yasvara.laras.ui.studio.LockShortcutsPickerPanel
import org.yasvara.laras.ui.studio.LockShortcutsRepository
import org.yasvara.laras.ui.studio.ScreenTransitionsControlsPanel
import org.yasvara.laras.ui.studio.StatusBarVisualPickerPanel
import org.yasvara.laras.ui.studio.StudioCard
import org.yasvara.laras.ui.studio.StudioFontsEmojiControls
import org.yasvara.laras.ui.studio.StudioHierarchyPanel
import org.yasvara.laras.ui.studio.StudioLayersSheet
import org.yasvara.laras.ui.studio.StudioNavbarImeControls
import org.yasvara.laras.ui.studio.StudioSelectionBox
import org.yasvara.laras.ui.studio.StudioStatusBarClockDragOverlay
import org.yasvara.laras.ui.studio.StudioSwitchRow
import org.yasvara.laras.ui.studio.SystemSoundsControlsPanel
import org.yasvara.laras.ui.studio.UdfpsCustomizerSection
import org.yasvara.laras.ui.studio.layerIdToTarget
import org.yasvara.laras.ui.studio.toLayerId
import org.yasvara.laras.ui.theme.emphasized

/**
 * 100% Full-Screen 1:1 Material You Expressive Direct-Manipulation Studio.
 *
 * - High-contrast explicit `onSurface` content colors on all translucent floating surfaces
 * - System Back closes Surface Menu -> Layers -> Inspector Sheet BEFORE exiting Studio
 * - Hides OS status bar on Lock Screen & AOD/Boot stages (zero double status bar collision!),
 *   and keeps real OS status bar visible on Status & QS for realtime live edits
 * - Direct drag/stretch on Lock Screen for Clock (8-pt), Date, Notifications, and UDFPS
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    surface: StudioSurface,
    initialFocus: Element?,
    prefs: PrefSnapshot,
    device: DeviceState,
    editor: PrefEditor,
    lockView: LockView,
    onLockView: (LockView) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val activity = LocalActivity.current
    val keyguard = LocalKeyguardRenderer.current
    val samples = remember { StatusBarSamples() }
    val colors = MaterialTheme.colorScheme

    var activeSurface by rememberSaveable { mutableStateOf(surface) }
    var focus by rememberSaveable {
        mutableStateOf(initialFocus ?: if (surface == StudioSurface.LOCK_SCREEN) Element.LOCK_CLOCK else null)
    }
    var lockTarget by rememberSaveable { mutableStateOf<LockEditableTarget?>(LockEditableTarget.CLOCK) }
    var selectedStickerId by rememberSaveable { mutableStateOf<String?>(null) }
    var inspectorOpen by rememberSaveable { mutableStateOf(initialFocus != null) }
    var showLayers by rememberSaveable { mutableStateOf(false) }
    var showSurfaceMenu by remember { mutableStateOf(false) }
    var isManipulating by remember { mutableStateOf(false) }
    var clockSubTab by rememberSaveable { mutableIntStateOf(0) }
    var effectsStageMode by rememberSaveable { mutableStateOf(EffectsStageMode.AOD) }
    var lockedLayers by remember { mutableStateOf<Set<String>>(emptySet()) }
    var multiSelectedLayers by remember { mutableStateOf<Set<String>>(emptySet()) }
    var hideStudioUi by rememberSaveable { mutableStateOf(false) }
    var notifBoundsPx by remember { mutableStateOf<android.graphics.Rect?>(null) }
    var aodPreviewDoze by remember { mutableFloatStateOf(1f) }
    var aodMorphPlaying by remember { mutableStateOf(false) }
    val editorScope = rememberCoroutineScope()

    // System Back closes Clean Canvas / multi-select / menus / popovers / sheets FIRST before leaving Studio!
    BackHandler(enabled = hideStudioUi || multiSelectedLayers.isNotEmpty() || showSurfaceMenu || showLayers || inspectorOpen) {
        when {
            hideStudioUi -> hideStudioUi = false
            multiSelectedLayers.isNotEmpty() -> multiSelectedLayers = emptySet()
            showSurfaceMenu -> showSurfaceMenu = false
            showLayers -> showLayers = false
            inspectorOpen -> inspectorOpen = false
        }
    }

    val isKeyguardSurface =
        activeSurface == StudioSurface.LOCK_SCREEN || activeSurface == StudioSurface.ALWAYS_ON

    val isFullBleedStage =
        activeSurface == StudioSurface.LOCK_SCREEN ||
            activeSurface == StudioSurface.ALWAYS_ON ||
            activeSurface == StudioSurface.GLASS_BLUR ||
            activeSurface == StudioSurface.SCREEN_TRANSITIONS ||
            activeSurface == StudioSurface.BOOT_LIVEBOOT ||
            activeSurface == StudioSurface.CHARGING_EFFECTS ||
            activeSurface == StudioSurface.SYSTEM_SOUNDS

    // Hide duplicate OS status bar on full-bleed dark/lock stages; keep live OS status bar on SHADE!
    DisposableEffect(activity, isFullBleedStage) {
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        if (controller != null) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (isFullBleedStage) {
                controller.hide(WindowInsetsCompat.Type.statusBars())
            } else {
                controller.show(WindowInsetsCompat.Type.statusBars())
            }
        }
        onDispose {
            controller?.show(WindowInsetsCompat.Type.statusBars())
        }
    }

    val savedTransform =
        remember(prefs[Prefs.clockTransform]) { ClockTransformModel.parse(prefs[Prefs.clockTransform]) }
    var draftTransform by remember { mutableStateOf<ClockTransformModel?>(null) }
    LaunchedEffect(savedTransform) {
        if (draftTransform == savedTransform) draftTransform = null
    }
    val activeTransform = draftTransform ?: savedTransform

    fun streamTransformDraft(next: ClockTransformModel) {
        draftTransform = next
        keyguard.draft(bundleOf(KeyguardRenderer.KEY_CLOCK_TRANSFORM to next.toJsonString()))
    }

    fun commitTransform(next: ClockTransformModel) {
        draftTransform = next
        keyguard.draft(bundleOf(KeyguardRenderer.KEY_CLOCK_TRANSFORM to next.toJsonString()))
        editor.set(Prefs.clockTransform, next.toJsonString())
        if (next.biasY in 0f..1f) {
            editor.set(
                Prefs.clockPlacement,
                if (next.biasY >= 0.65f) ClockPlacement.BOTTOM else ClockPlacement.TOP,
            )
        }
    }

    fun deleteSticker(id: String) {
        val layerId = "sticker:$id"
        org.yasvara.laras.data.theme.YasStudioMediaProvider.deleteStickerFile(context, id)
        val remaining = activeTransform.stickers.filterNot { it.id == id }
        val nextOrder = activeTransform.layerOrder.filterNot { it == layerId }
        val nextHidden = activeTransform.hiddenLayers - layerId
        lockedLayers = lockedLayers - layerId
        commitTransform(
            activeTransform.copy(
                stickers = remaining,
                layerOrder = nextOrder,
                hiddenLayers = nextHidden,
            )
        )
        if (selectedStickerId == id) {
            selectedStickerId = remaining.lastOrNull()?.id
            if (selectedStickerId == null && lockTarget == LockEditableTarget.STICKER) {
                lockTarget = LockEditableTarget.CLOCK
            }
        }
    }

    val stickerPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
            if (uris.isEmpty()) return@rememberLauncherForActivityResult
            editorScope.launch {
                val added = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    uris.take(6).mapIndexedNotNull { idx, uri ->
                        org.yasvara.laras.data.theme.YasStudioMediaProvider.saveSticker(context, uri)?.let { (id, contentUri) ->
                            LockStickerModel(
                                id = id,
                                uri = contentUri,
                                offsetXDp = (idx % 3 - 1) * 26f,
                                offsetYDp = (idx / 3) * 30f,
                                sizeDp = 148f,
                                showInLock = true,
                                showInAod = true,
                            )
                        }
                    }
                }
                if (added.isNotEmpty()) {
                    val merged = (activeTransform.stickers + added).takeLast(12)
                    val newLayerIds = added.map { it.layerId }
                    val nextOrder = buildList {
                        add("udfps")
                        add("shortcuts")
                        addAll(newLayerIds)
                        activeTransform.layerOrder.forEach { if (it !in this) add(it) }
                    }
                    commitTransform(activeTransform.copy(stickers = merged, layerOrder = nextOrder))
                    selectedStickerId = added.last().id
                    lockTarget = LockEditableTarget.STICKER
                    focus = null
                    showLayers = false
                    inspectorOpen = false
                }
            }
        }

    DisposableEffect(keyguard) {
        onDispose { keyguard.clearDraft() }
    }

    // Play live smooth AOD <-> Lock Screen morph loop when user taps "Morph" in AOD Studio!
    LaunchedEffect(activeSurface, aodMorphPlaying) {
        if (activeSurface != StudioSurface.ALWAYS_ON) {
            aodMorphPlaying = false
            aodPreviewDoze = 1f
            return@LaunchedEffect
        }
        if (!aodMorphPlaying) return@LaunchedEffect
        val anim = Animatable(aodPreviewDoze)
        while (aodMorphPlaying) {
            anim.animateTo(0f, androidx.compose.animation.core.tween(900)) { aodPreviewDoze = value }
            kotlinx.coroutines.delay(450L)
            anim.animateTo(1f, androidx.compose.animation.core.tween(900)) { aodPreviewDoze = value }
            kotlinx.coroutines.delay(650L)
        }
    }

    // Stream REAL AOD state into SystemUI's `KeyguardPreviewRenderer` (zero fake mockup!)
    val aodSection = remember(prefs[Prefs.theme]) { YasThemeJson.readSection(prefs[Prefs.theme], "aod") }
    val aodWallMode = aodSection.optString("wallpaperMode", "").ifBlank { aodSection.optString("mode", "partial") }
    val aodClockFace = aodSection.optString("clockFace", "same")
    val aodDateStyle = activeTransform.aodDateStyle.ifBlank { aodSection.optString("dateStyle", "same") }
    val aodWallPath = aodSection.optString("wallpaperPath", "")
    LaunchedEffect(activeSurface, aodPreviewDoze, aodWallMode, aodClockFace, aodDateStyle, aodWallPath, keyguard.supportsDrafts) {
        if (activeSurface == StudioSurface.ALWAYS_ON) {
            keyguard.setAodPreview(
                dozeAmount = aodPreviewDoze,
                mode = aodWallMode,
                clockFace = aodClockFace,
                dateStyle = aodDateStyle,
                wallpaperPath = aodWallPath,
            )
        } else if (activeSurface == StudioSurface.LOCK_SCREEN) {
            keyguard.setAodPreview(
                dozeAmount = 0f,
                mode = "lock",
                clockFace = "same",
                dateStyle = aodDateStyle,
                wallpaperPath = "",
            )
        }
    }

    val hudAlpha by animateFloatAsState(
        targetValue = if (isManipulating) 0f else 1f,
        label = "hudAlpha",
    )

    CompositionLocalProvider(
        LocalStatusBarSamples provides samples,
        LocalContentColor provides colors.onSurface,
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
            val sheetMax = maxHeight * 0.56f
            val showLockNotifs =
                activeSurface == StudioSurface.LOCK_SCREEN &&
                    lockView == LockView.NOTIFICATIONS &&
                    prefs[Prefs.lockNotifications] &&
                    "notifications" !in activeTransform.hiddenLayers
            val showAodNotifs =
                activeSurface == StudioSurface.ALWAYS_ON &&
                    aodSection.optBoolean("showNotifications", true) &&
                    "notifications" !in activeTransform.hiddenLayers
            val notifShiftDp = activeTransform.notifOffsetYDp

            // LAYER 0: 100% Full-Screen Edge-to-Edge Real Hardware Live Canvas
            SurfaceCanvas(
                surface = activeSurface,
                prefs = prefs,
                device = device,
                lockView = lockView,
                focus = focus,
                onSelect = { el ->
                    focus = el
                    if (el != null) inspectorOpen = true
                },
                modifier = Modifier.fillMaxSize(),
                fullScreen = true,
                notifOffsetXDp = activeTransform.notifOffsetXDp,
                notifOffsetYDp = notifShiftDp,
                notifScale = activeTransform.notifScale,
                notifRotationDeg = activeTransform.notifRotationDeg,
                hideNotificationsLayer = "notifications" in activeTransform.hiddenLayers,
                onTapUdfps = {
                    lockTarget = LockEditableTarget.UDFPS
                    inspectorOpen = true
                },
                onNotifBoundsPx = { notifBoundsPx = it },
                effectsStageMode = effectsStageMode,
                onEffectsStageMode = { effectsStageMode = it },
            )

            // LAYER 1: Multi-Element Direct Manipulation Overlay (Both Lock Screen & Real AOD!)
            when (activeSurface) {
                StudioSurface.LOCK_SCREEN, StudioSurface.ALWAYS_ON -> {
                    val stickerBounds = remember(keyguard.elementBounds) {
                        keyguard.elementBounds.filterKeys { it.startsWith("sticker:") }
                    }
                    StudioSelectionBox(
                        activeTarget = lockTarget,
                        transform = activeTransform,
                        isBottomPlacement = prefs[Prefs.clockPlacement] == ClockPlacement.BOTTOM,
                        showNotifications = if (activeSurface == StudioSurface.ALWAYS_ON) showAodNotifs else showLockNotifs,
                        displaySize = device.displaySize,
                        reportedClockBoundsPx = keyguard.elementBounds[KeyguardRenderer.ELEMENT_CLOCK],
                        reportedDateBoundsPx = keyguard.elementBounds[KeyguardRenderer.ELEMENT_DATE],
                        reportedNotifBoundsPx =
                            if (activeSurface == StudioSurface.ALWAYS_ON) {
                                keyguard.elementBounds[KeyguardRenderer.ELEMENT_AOD_NOTIFS]
                            } else {
                                notifBoundsPx
                            },
                        reportedChargingBoundsPx = keyguard.elementBounds[KeyguardRenderer.ELEMENT_CHARGING],
                        reportedUdfpsBoundsPx = keyguard.elementBounds[KeyguardRenderer.ELEMENT_UDFPS],
                        reportedStartShortcutPx = keyguard.elementBounds[KeyguardRenderer.ELEMENT_START_SHORTCUT],
                        reportedEndShortcutPx = keyguard.elementBounds[KeyguardRenderer.ELEMENT_END_SHORTCUT],
                        reportedStickerBoundsPx = stickerBounds,
                        selectedStickerId = selectedStickerId,
                        onSelectSticker = { selectedStickerId = it },
                        isAodPreview = activeSurface == StudioSurface.ALWAYS_ON,
                        notificationTopPx = keyguard.notificationTop,
                        lockedLayers = lockedLayers,
                        onSelectTarget = { target ->
                            lockTarget = target
                            when (target) {
                                LockEditableTarget.CLOCK -> focus = Element.LOCK_CLOCK
                                LockEditableTarget.DATE -> focus = Element.LOCK_CLOCK
                                LockEditableTarget.NOTIFS -> focus = Element.LOCK_NOTIFICATIONS
                                LockEditableTarget.CHARGING,
                                LockEditableTarget.UDFPS,
                                LockEditableTarget.SHORTCUT_START,
                                LockEditableTarget.SHORTCUT_END,
                                LockEditableTarget.STICKER -> focus = null
                                null -> {
                                    if (showLayers) showLayers = false
                                    else if (inspectorOpen) inspectorOpen = false
                                }
                            }
                        },
                        onTapTarget = { tapped ->
                            if (activeSurface == StudioSurface.ALWAYS_ON) {
                                if (tapped != null) inspectorOpen = true
                            } else {
                                when (tapped) {
                                    LockEditableTarget.CLOCK -> {
                                        focus = Element.LOCK_CLOCK
                                        clockSubTab = 0
                                        inspectorOpen = true
                                    }
                                    LockEditableTarget.DATE -> {
                                        focus = Element.LOCK_CLOCK
                                        clockSubTab = 1
                                        inspectorOpen = true
                                    }
                                    LockEditableTarget.NOTIFS -> {
                                        focus = Element.LOCK_NOTIFICATIONS
                                        inspectorOpen = true
                                    }
                                    LockEditableTarget.CHARGING,
                                    LockEditableTarget.UDFPS,
                                    LockEditableTarget.SHORTCUT_START,
                                    LockEditableTarget.SHORTCUT_END,
                                    LockEditableTarget.STICKER -> {
                                        focus = null
                                        inspectorOpen = true
                                    }
                                    null -> {}
                                }
                            }
                        },
                        onDraft = ::streamTransformDraft,
                        onCommit = ::commitTransform,
                        onManipulatingChanged = { active ->
                            isManipulating = active
                            if (active) {
                                showLayers = false
                                inspectorOpen = false
                            }
                        },
                        multiSelectedLayers = multiSelectedLayers,
                        onToggleMultiSelectLayer = { layerId ->
                            showLayers = false
                            inspectorOpen = false
                            multiSelectedLayers =
                                if (layerId in multiSelectedLayers) multiSelectedLayers - layerId
                                else multiSelectedLayers + layerId
                        },
                        onClearMultiSelect = { multiSelectedLayers = emptySet() },
                    )
                }
                StudioSurface.SHADE -> {
                    val clockOrder = listOf(ClockPosition.LEFT, ClockPosition.CENTER, ClockPosition.RIGHT)
                    val curIdx = clockOrder.indexOf(prefs[Prefs.statusBarClock]).coerceAtLeast(0)
                    // Invisible top drag strip right over the REAL live status bar!
                    Box(Modifier.fillMaxWidth().height(48.dp)) {
                        StudioStatusBarClockDragOverlay(
                            currentIndex = curIdx,
                            onCommitIndex = { idx -> editor.set(Prefs.statusBarClock, clockOrder[idx]) },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                else -> {}
            }

            // LAYER 2A: High-Contrast Floating Top Translucent HUD (fully omitted in Clean Canvas mode so top elements are 100% touchable!)
            if (!hideStudioUi || !isKeyguardSurface) {
            Row(
                modifier =
                    Modifier.align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(
                            start = 12.dp,
                            end = 12.dp,
                            top = if (isFullBleedStage) 44.dp else 10.dp,
                            bottom = 10.dp,
                        )
                        .alpha(hudAlpha),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    onClick = {
                        when {
                            showLayers -> showLayers = false
                            inspectorOpen -> inspectorOpen = false
                            else -> onClose()
                        }
                    },
                    shape = CircleShape,
                    color = colors.surfaceContainerHigh.copy(alpha = 0.92f),
                    contentColor = colors.onSurface,
                    shadowElevation = 4.dp,
                ) {
                    Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            stringResource(R.string.navigate_up),
                            Modifier.size(20.dp),
                            tint = colors.onSurface,
                        )
                    }
                }

                Box(Modifier.weight(1f)) {
                    Surface(
                        onClick = { showSurfaceMenu = true },
                        shape = CircleShape,
                        color = colors.surfaceContainerHigh.copy(alpha = 0.92f),
                        contentColor = colors.onSurface,
                        shadowElevation = 4.dp,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(activeSurface.icon, null, Modifier.size(16.dp), tint = colors.primary)
                            Text(
                                text = stringResource(activeSurface.title),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.onSurface,
                                maxLines = 1,
                            )
                            Icon(Icons.Rounded.KeyboardArrowDown, null, Modifier.size(16.dp), tint = colors.onSurface)
                        }
                    }
                    DropdownMenu(
                        expanded = showSurfaceMenu,
                        onDismissRequest = { showSurfaceMenu = false },
                    ) {
                        StudioSurface.entries.forEach { s ->
                            DropdownMenuItem(
                                text = { Text(stringResource(s.title)) },
                                leadingIcon = { Icon(s.icon, null, Modifier.size(18.dp)) },
                                onClick = {
                                    showSurfaceMenu = false
                                    activeSurface = s
                                    focus = if (s == StudioSurface.LOCK_SCREEN) Element.LOCK_CLOCK else null
                                    lockTarget =
                                        if (s == StudioSurface.LOCK_SCREEN || s == StudioSurface.ALWAYS_ON) LockEditableTarget.CLOCK
                                        else null
                                    multiSelectedLayers = emptySet()
                                    showLayers = false
                                    inspectorOpen = false
                                },
                            )
                        }
                    }
                }

                if (activeSurface != StudioSurface.NAVBAR_IME) {
                    Surface(
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            showLayers = !showLayers
                        },
                        shape = CircleShape,
                        color =
                            if (showLayers) colors.primaryContainer
                            else colors.surfaceContainerHigh.copy(alpha = 0.92f),
                        contentColor = if (showLayers) colors.onPrimaryContainer else colors.onSurface,
                        shadowElevation = 4.dp,
                    ) {
                        Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.Layers,
                                "Layers",
                                Modifier.size(19.dp),
                                tint = if (showLayers) colors.onPrimaryContainer else colors.onSurface,
                            )
                        }
                    }
                }

                if (isKeyguardSurface && activeTransform != ClockTransformModel.DEFAULT) {
                    Surface(
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                            commitTransform(ClockTransformModel.DEFAULT)
                        },
                        shape = CircleShape,
                        color = colors.surfaceContainerHigh.copy(alpha = 0.92f),
                        contentColor = colors.onSurface,
                        shadowElevation = 4.dp,
                    ) {
                        Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Refresh, "Reset", Modifier.size(19.dp), tint = colors.onSurface)
                        }
                    }
                }

                Surface(
                    onClick = onClose,
                    shape = CircleShape,
                    color = colors.primary,
                    contentColor = colors.onPrimary,
                    shadowElevation = 4.dp,
                ) {
                    Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.Check,
                            stringResource(R.string.done),
                            Modifier.size(20.dp),
                            tint = colors.onPrimary,
                        )
                    }
                }
            }
            }

            // LAYER 2B: Photoshop-Style Layer Stack Drawer (Lock Screen & AOD) OR Component Hierarchy Popover
            if (isKeyguardSurface) {
                AnimatedVisibility(
                    visible = showLayers && !isManipulating,
                    enter = slideInVertically { it } + fadeIn(),
                    exit = slideOutVertically { it } + fadeOut(),
                    modifier = Modifier.align(Alignment.BottomCenter),
                ) {
                    StudioLayersSheet(
                        layerOrder = activeTransform.layerOrder,
                        hiddenLayers = activeTransform.hiddenLayers,
                        lockedLayers = lockedLayers,
                        selectedLayerId = lockTarget?.toLayerId(selectedStickerId),
                        stickerLayerIds = activeTransform.stickerLayerIds(),
                        groups = activeTransform.groups,
                        onToggleGroupClockDate = {
                            commitTransform(activeTransform.toggleGroupPair("clock", "date"))
                        },
                        onToggleGroupLayer = { id ->
                            commitTransform(activeTransform.toggleLayerInPrimaryGroup(id))
                        },
                        onUngroupAll = {
                            commitTransform(activeTransform.copy(groups = emptyList()))
                        },
                        onSelectLayer = { id ->
                            if (id.startsWith("sticker:")) {
                                selectedStickerId = id.removePrefix("sticker:")
                                lockTarget = LockEditableTarget.STICKER
                                focus = null
                            } else {
                                selectedStickerId = null
                                layerIdToTarget(id)?.let { lockTarget = it }
                            }
                        },
                        onUpdateOrder = { nextOrder ->
                            commitTransform(activeTransform.copy(layerOrder = nextOrder))
                        },
                        onToggleHidden = { id ->
                            val nextHidden =
                                if (id in activeTransform.hiddenLayers) activeTransform.hiddenLayers - id
                                else activeTransform.hiddenLayers + id
                            commitTransform(activeTransform.copy(hiddenLayers = nextHidden))
                        },
                        onToggleLocked = { id ->
                            lockedLayers = if (id in lockedLayers) lockedLayers - id else lockedLayers + id
                        },
                        onDeleteStickerLayer = ::deleteSticker,
                        onResetOrder = {
                            commitTransform(
                                activeTransform.copy(
                                    layerOrder = DEFAULT_STUDIO_LAYER_ORDER,
                                    hiddenLayers = emptySet(),
                                )
                            )
                            lockedLayers = emptySet()
                        },
                        onClose = { showLayers = false },
                    )
                }
            } else if (activeSurface != StudioSurface.NAVBAR_IME) {
                AnimatedVisibility(
                    visible = showLayers && !isManipulating,
                    enter = fadeIn() + scaleIn(initialScale = 0.92f),
                    exit = fadeOut() + scaleOut(targetScale = 0.92f),
                    modifier =
                        Modifier.align(Alignment.TopEnd)
                            .statusBarsPadding()
                            .padding(top = 60.dp, end = 12.dp),
                ) {
                    StudioHierarchyPanel(
                        surface = activeSurface,
                        selectedNodeId = null,
                        onSelectNode = { node ->
                            showLayers = false
                            focus = node.element
                            inspectorOpen = true
                        },
                        onDismiss = { showLayers = false },
                    )
                }
            }

            // LAYER 2B-AOD: Floating Live AOD <-> Lock Screen Morph Scrubber (Real KeyguardPreviewRenderer dozeAmount!)
            // Placed cleanly in the open lower band above Charging & UDFPS so it NEVER covers the AOD clock!
            AnimatedVisibility(
                visible = activeSurface == StudioSurface.ALWAYS_ON && !hideStudioUi && !inspectorOpen && !isManipulating && !showLayers,
                enter = fadeIn() + scaleIn(initialScale = 0.94f),
                exit = fadeOut() + scaleOut(targetScale = 0.94f),
                modifier =
                    Modifier.align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 172.dp, start = 20.dp, end = 20.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = colors.surfaceContainerHigh.copy(alpha = 0.90f),
                    contentColor = colors.onSurface,
                    shadowElevation = 6.dp,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = if (aodPreviewDoze >= 0.5f) "AOD ${(aodPreviewDoze * 100).roundToInt()}%"
                            else "Lock ${((1f - aodPreviewDoze) * 100).roundToInt()}%",
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = colors.primary,
                        )
                        Slider(
                            value = aodPreviewDoze,
                            onValueChange = {
                                aodMorphPlaying = false
                                aodPreviewDoze = it
                            },
                            valueRange = 0f..1f,
                            modifier = Modifier.weight(1f).height(28.dp),
                        )
                        FilterChip(
                            selected = aodMorphPlaying,
                            onClick = { aodMorphPlaying = !aodMorphPlaying },
                            leadingIcon = { Icon(Icons.Rounded.PlayArrow, null, Modifier.size(14.dp)) },
                            label = { Text(if (aodMorphPlaying) "Stop" else "Morph", fontSize = 11.sp) },
                        )
                    }
                }
            }

            // LAYER 2B1: Floating Multi-Select Group Bar (on Long-Press) OR Per-Component Quick Bar
            AnimatedVisibility(
                visible =
                    isKeyguardSurface &&
                        !hideStudioUi &&
                        (multiSelectedLayers.isNotEmpty() || lockTarget != null) &&
                        !inspectorOpen &&
                        !isManipulating &&
                        !showLayers,
                enter = fadeIn() + scaleIn(initialScale = 0.94f),
                exit = fadeOut() + scaleOut(targetScale = 0.94f),
                modifier =
                    Modifier.align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = if (isFullBleedStage) 94.dp else 60.dp),
            ) {
                if (multiSelectedLayers.isNotEmpty()) {
                    val selCount = multiSelectedLayers.size
                    val anyGrouped = multiSelectedLayers.any { activeTransform.groupFor(it) != null }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = colors.surfaceContainerHigh.copy(alpha = 0.94f),
                            contentColor = colors.onSurface,
                            shadowElevation = 4.dp,
                        ) {
                            Text(
                                text = if (selCount == 1) "1 selected · Tap more" else "$selCount selected",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                            )
                        }
                        if (selCount >= 2) {
                            Surface(
                                onClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                                    commitTransform(activeTransform.groupLayers(multiSelectedLayers))
                                    multiSelectedLayers = emptySet()
                                },
                                shape = CircleShape,
                                color = colors.primary,
                                contentColor = colors.onPrimary,
                                shadowElevation = 4.dp,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(Icons.Rounded.Link, null, Modifier.size(14.dp))
                                    Text("Group ($selCount)", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        if (anyGrouped) {
                            Surface(
                                onClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                                    commitTransform(activeTransform.ungroupLayers(multiSelectedLayers))
                                    multiSelectedLayers = emptySet()
                                },
                                shape = CircleShape,
                                color = colors.errorContainer.copy(alpha = 0.94f),
                                contentColor = colors.onErrorContainer,
                                shadowElevation = 4.dp,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(Icons.Rounded.LinkOff, null, Modifier.size(14.dp))
                                    Text("Unlink", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                        Surface(
                            onClick = {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                multiSelectedLayers = emptySet()
                            },
                            shape = CircleShape,
                            color = colors.surfaceContainerHigh.copy(alpha = 0.92f),
                            contentColor = colors.onSurface,
                            shadowElevation = 4.dp,
                        ) {
                            Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Close, "Cancel multi-select", Modifier.size(15.dp))
                            }
                        }
                    }
                } else {
                    val tgt = lockTarget
                    if (tgt != null) {
                        val isAod = activeSurface == StudioSurface.ALWAYS_ON
                        val targetName = when (tgt) {
                            LockEditableTarget.CLOCK -> if (isAod) "AOD Clock" else "Clock"
                            LockEditableTarget.DATE -> if (isAod) "AOD Date" else "Date"
                            LockEditableTarget.NOTIFS -> if (isAod) "AOD Notifs" else "Messages"
                            LockEditableTarget.CHARGING -> "Charging"
                            LockEditableTarget.SHORTCUT_START, LockEditableTarget.SHORTCUT_END -> "Shortcuts"
                            LockEditableTarget.UDFPS -> "UDFPS"
                            LockEditableTarget.STICKER -> "Photo"
                        }
                        val layerId = tgt.toLayerId(selectedStickerId)
                        val groupable = tgt in setOf(
                            LockEditableTarget.CLOCK,
                            LockEditableTarget.DATE,
                            LockEditableTarget.NOTIFS,
                            LockEditableTarget.CHARGING,
                            LockEditableTarget.STICKER,
                        )
                        val currentGroup = if (groupable) activeTransform.groupFor(layerId) else null
                        val supportsAodSync =
                            isAod && (tgt == LockEditableTarget.CLOCK || tgt == LockEditableTarget.DATE)
                        val isAodCustom = when (tgt) {
                            LockEditableTarget.CLOCK -> activeTransform.aodCustomClock
                            LockEditableTarget.DATE -> activeTransform.aodCustomDate
                            else -> false
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (supportsAodSync) {
                                Surface(
                                    onClick = {
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        val updated = when (tgt) {
                                            LockEditableTarget.CLOCK ->
                                                if (isAodCustom) activeTransform.resetTarget(LockEditableTarget.CLOCK, isAod = true)
                                                else activeTransform.updateClockForMode(isAod = true)
                                            LockEditableTarget.DATE ->
                                                if (isAodCustom) activeTransform.resetTarget(LockEditableTarget.DATE, isAod = true)
                                                else activeTransform.updateDateForMode(isAod = true)
                                            LockEditableTarget.NOTIFS,
                                            LockEditableTarget.CHARGING,
                                            LockEditableTarget.UDFPS,
                                            LockEditableTarget.SHORTCUT_START,
                                            LockEditableTarget.SHORTCUT_END,
                                            LockEditableTarget.STICKER -> activeTransform
                                        }
                                        commitTransform(updated)
                                    },
                                    shape = CircleShape,
                                    color =
                                        if (!isAodCustom) colors.secondaryContainer.copy(alpha = 0.94f)
                                        else colors.tertiaryContainer.copy(alpha = 0.94f),
                                    contentColor =
                                        if (!isAodCustom) colors.onSecondaryContainer
                                        else colors.onTertiaryContainer,
                                    shadowElevation = 4.dp,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            if (!isAodCustom) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                                            null,
                                            Modifier.size(13.dp),
                                        )
                                        Text(
                                            text = if (!isAodCustom) "Synced · Unlock" else "Custom · Sync",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                            } else {
                                Surface(
                                    onClick = {
                                        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                                        commitTransform(
                                            activeTransform.resetTarget(
                                                target = tgt,
                                                stickerId = selectedStickerId,
                                                isAod = isAod,
                                            )
                                        )
                                    },
                                    shape = CircleShape,
                                    color = colors.surfaceContainerHigh.copy(alpha = 0.90f),
                                    contentColor = colors.onSurface,
                                    shadowElevation = 4.dp,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(Icons.Rounded.Refresh, null, Modifier.size(13.dp), tint = colors.primary)
                                        Text(
                                            text = "Reset $targetName",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                            }

                            if (groupable) {
                                val isGrouped = currentGroup != null
                                Surface(
                                    onClick = {
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        if (isGrouped) {
                                            commitTransform(activeTransform.ungroupLayer(layerId))
                                        } else {
                                            // Enter interactive multi-select with current layer selected so user can tap any partner(s)!
                                            multiSelectedLayers = setOf(layerId)
                                        }
                                    },
                                    shape = CircleShape,
                                    color =
                                        if (isGrouped) colors.primaryContainer.copy(alpha = 0.94f)
                                        else colors.surfaceContainerHigh.copy(alpha = 0.90f),
                                    contentColor =
                                        if (isGrouped) colors.onPrimaryContainer else colors.onSurface,
                                    shadowElevation = 4.dp,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            if (isGrouped) Icons.Rounded.LinkOff else Icons.Rounded.Link,
                                            null,
                                            Modifier.size(13.dp),
                                        )
                                        Text(
                                            text = if (isGrouped) "Unlink (${currentGroup.size})" else "Select Group",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // LAYER 2B2: Top 2-Phase Clock Preview Pill on Lock Screen (Auto 2-Phase mode!)
            // Lets the user toggle between Vertical (Empty) & Horizontal (With Notifs) in 1 tap.
            AnimatedVisibility(
                visible =
                    activeSurface == StudioSurface.LOCK_SCREEN &&
                        !hideStudioUi &&
                        prefs[Prefs.largeClock] == ClockPhaseMode.AUTO &&
                        !inspectorOpen &&
                        !isManipulating &&
                        !showLayers,
                enter = fadeIn() + scaleIn(initialScale = 0.94f),
                exit = fadeOut() + scaleOut(targetScale = 0.94f),
                modifier =
                    Modifier.align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = if (isFullBleedStage) 136.dp else 102.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = colors.surfaceContainerHigh.copy(alpha = 0.88f),
                    contentColor = colors.onSurface,
                    shadowElevation = 4.dp,
                ) {
                    Row(Modifier.padding(3.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        listOf(
                            LockView.CLEAR to "Vertical · Empty",
                            LockView.NOTIFICATIONS to "Horizontal · Notifs",
                        ).forEach { (mode, label) ->
                            val active = lockView == mode
                            Box(
                                modifier =
                                    Modifier.clip(CircleShape)
                                        .background(if (active) colors.primaryContainer else Color.Transparent)
                                        .clickable {
                                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                            onLockView(mode)
                                        }
                                        .padding(horizontal = 11.dp, vertical = 5.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 11.sp,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    color = if (active) colors.onPrimaryContainer else colors.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            // LAYER 2C: Unobstructed Mid-Right Floating Vertical Tool Rail on Lock Screen & AOD!
            // Keeps the ENTIRE bottom strip (Shortcuts, Charging, UDFPS) 100% uncovered!
            // NAVBAR_IME uses the top-bar Customize button so the entire screen stays symmetrically centered.
            if (activeSurface == StudioSurface.LOCK_SCREEN ||
                activeSurface == StudioSurface.ALWAYS_ON
            ) {
                AnimatedVisibility(
                    visible = !hideStudioUi && !inspectorOpen && !isManipulating && !showLayers,
                    enter = fadeIn() + scaleIn(initialScale = 0.92f),
                    exit = fadeOut() + scaleOut(targetScale = 0.92f),
                    modifier = Modifier.align(Alignment.CenterEnd).padding(end = 10.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = colors.surfaceContainerHigh.copy(alpha = 0.92f),
                        contentColor = colors.onSurface,
                        shadowElevation = 8.dp,
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 7.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            SideRailActionButton(
                                icon = Icons.Rounded.VisibilityOff,
                                contentDescription = "Hide Studio UI (Clean Canvas)",
                                highlighted = false,
                                onClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    hideStudioUi = true
                                },
                            )
                            SideRailActionButton(
                                icon = Icons.Rounded.Tune,
                                contentDescription = "Customize",
                                highlighted = true,
                                onClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    if (activeSurface == StudioSurface.LOCK_SCREEN && focus == null) focus = Element.LOCK_CLOCK
                                    inspectorOpen = true
                                },
                            )
                            if (isKeyguardSurface) {
                                SideRailActionButton(
                                    icon = Icons.Rounded.AddPhotoAlternate,
                                    contentDescription = "Add Photo Sticker",
                                    highlighted = lockTarget == LockEditableTarget.STICKER,
                                    onClick = {
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        stickerPicker.launch(arrayOf("image/*"))
                                    },
                                )
                            }
                            if (activeSurface == StudioSurface.LOCK_SCREEN) {
                                SideRailActionButton(
                                    icon = Icons.Rounded.Wallpaper,
                                    contentDescription = "Depth & Wallpaper",
                                    highlighted = focus == Element.LOCK_WALLPAPER,
                                    onClick = {
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        lockTarget = null
                                        focus = Element.LOCK_WALLPAPER
                                        inspectorOpen = true
                                    },
                                )
                                SideRailActionButton(
                                    icon =
                                        if (lockView == LockView.NOTIFICATIONS) Icons.Rounded.Notifications
                                        else Icons.Rounded.NotificationsOff,
                                    contentDescription = "Toggle 2-Phase Notifications Preview",
                                    highlighted = lockView == LockView.NOTIFICATIONS,
                                    onClick = {
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        onLockView(
                                            if (lockView == LockView.NOTIFICATIONS) LockView.CLEAR
                                            else LockView.NOTIFICATIONS
                                        )
                                    },
                                )
                                SideRailActionButton(
                                    icon = Icons.Rounded.BatteryChargingFull,
                                    contentDescription = "Lock Screen Charging",
                                    highlighted = lockTarget == LockEditableTarget.CHARGING,
                                    onClick = {
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        lockTarget = LockEditableTarget.CHARGING
                                        focus = null
                                        inspectorOpen = true
                                    },
                                )
                                SideRailActionButton(
                                    icon = Icons.Rounded.FlashlightOn,
                                    contentDescription = "Lock Screen Shortcuts",
                                    highlighted =
                                        lockTarget == LockEditableTarget.SHORTCUT_START ||
                                            lockTarget == LockEditableTarget.SHORTCUT_END,
                                    onClick = {
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        lockTarget = LockEditableTarget.SHORTCUT_START
                                        focus = null
                                        inspectorOpen = true
                                    },
                                )
                                SideRailActionButton(
                                    icon = Icons.Rounded.Fingerprint,
                                    contentDescription = "UDFPS",
                                    highlighted = lockTarget == LockEditableTarget.UDFPS,
                                    onClick = {
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        lockTarget = LockEditableTarget.UDFPS
                                        focus = null
                                        inspectorOpen = true
                                    },
                                )
                            } else if (activeSurface == StudioSurface.ALWAYS_ON) {
                                SideRailActionButton(
                                    icon = Icons.Rounded.PlayArrow,
                                    contentDescription = "Preview Lock <-> AOD Morph",
                                    highlighted = aodMorphPlaying,
                                    onClick = {
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        aodMorphPlaying = !aodMorphPlaying
                                    },
                                )
                            }
                        }
                    }
                }

                // Clean Canvas Mode restore pill tucked unobtrusively at bottom-right so 100% of top canvas is open!
                AnimatedVisibility(
                    visible = hideStudioUi && !inspectorOpen && !isManipulating && !showLayers,
                    enter = fadeIn() + scaleIn(initialScale = 0.9f),
                    exit = fadeOut() + scaleOut(targetScale = 0.9f),
                    modifier =
                        Modifier.align(Alignment.BottomEnd)
                            .navigationBarsPadding()
                            .padding(end = 14.dp, bottom = 14.dp),
                ) {
                    Surface(
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            hideStudioUi = false
                        },
                        shape = CircleShape,
                        color = colors.surfaceContainerHigh.copy(alpha = 0.88f),
                        contentColor = colors.onSurface,
                        shadowElevation = 6.dp,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(Icons.Rounded.Visibility, "Show Studio UI", Modifier.size(16.dp), tint = colors.primary)
                            Text("Show UI", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            } else if (activeSurface != StudioSurface.NAVBAR_IME) {
                AnimatedVisibility(
                    visible = !inspectorOpen && !isManipulating,
                    enter = slideInVertically { it } + fadeIn(),
                    exit = slideOutVertically { it } + fadeOut(),
                    modifier =
                        Modifier.align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                ) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Surface(
                            shape = CircleShape,
                            color = colors.surfaceContainerHigh.copy(alpha = 0.94f),
                            contentColor = colors.onSurface,
                            shadowElevation = 8.dp,
                        ) {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                item(key = "open_inspector") {
                                    FilterChip(
                                        selected = true,
                                        onClick = { inspectorOpen = true },
                                        leadingIcon = { Icon(Icons.Rounded.Tune, null, Modifier.size(16.dp)) },
                                        label = { Text("Customize") },
                                    )
                                }
                                items(activeSurface.elements, key = { it.name }) { el ->
                                    FilterChip(
                                        selected = focus == el,
                                        onClick = {
                                            focus = el
                                            inspectorOpen = true
                                        },
                                        leadingIcon = { Icon(el.icon, null, Modifier.size(16.dp)) },
                                        label = { Text(stringResource(el.title)) },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // LAYER 2D: Translucent Dismissible Contextual Inspector Sheet
            AnimatedVisibility(
                visible = inspectorOpen && !isManipulating,
                enter = slideInVertically(emphasized()) { it } + fadeIn(),
                exit = slideOutVertically(emphasized(220)) { it } + fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                ContextualInspectorSheet(
                    surface = activeSurface,
                    focus = focus,
                    lockTarget = lockTarget,
                    selectedStickerId = selectedStickerId,
                    onSelectSticker = { sid ->
                        selectedStickerId = sid
                        if (sid != null) {
                            lockTarget = LockEditableTarget.STICKER
                            focus = null
                        }
                    },
                    onAddPhotoSticker = { stickerPicker.launch(arrayOf("image/*")) },
                    onDeleteSticker = ::deleteSticker,
                    onFocus = { el, tgt ->
                        focus = el
                        lockTarget = tgt
                        if (tgt != LockEditableTarget.STICKER) selectedStickerId = null
                    },
                    clockSubTab = clockSubTab,
                    onClockSubTab = { clockSubTab = it },
                    transform = activeTransform,
                    onDraftTransform = ::streamTransformDraft,
                    onCommitTransform = ::commitTransform,
                    lockView = lockView,
                    onLockView = onLockView,
                    prefs = prefs,
                    editor = editor,
                    onDismiss = { inspectorOpen = false },
                    modifier = Modifier.heightIn(max = sheetMax),
                )
            }
        }
    }
}

@Composable
private fun SideRailActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    highlighted: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (highlighted) colors.primaryContainer else Color.Transparent,
        contentColor = if (highlighted) colors.onPrimaryContainer else colors.onSurface,
    ) {
        Box(Modifier.size(38.dp), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                modifier = Modifier.size(19.dp),
                tint = if (highlighted) colors.onPrimaryContainer else colors.onSurface,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ContextualInspectorSheet(
    surface: StudioSurface,
    focus: Element?,
    lockTarget: LockEditableTarget?,
    selectedStickerId: String?,
    onSelectSticker: (String?) -> Unit,
    onAddPhotoSticker: () -> Unit,
    onDeleteSticker: (String) -> Unit,
    onFocus: (Element?, LockEditableTarget?) -> Unit,
    clockSubTab: Int,
    onClockSubTab: (Int) -> Unit,
    transform: ClockTransformModel,
    onDraftTransform: (ClockTransformModel) -> Unit,
    onCommitTransform: (ClockTransformModel) -> Unit,
    lockView: LockView,
    onLockView: (LockView) -> Unit,
    prefs: PrefSnapshot,
    editor: PrefEditor,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(0f) }
    val dismissAt = with(LocalDensity.current) { 96.dp.toPx() }
    val drag = rememberDraggableState { delta ->
        scope.launch { offset.snapTo((offset.value + delta).coerceAtLeast(0f)) }
    }
    val colors = MaterialTheme.colorScheme

    Surface(
        modifier = modifier.fillMaxWidth().graphicsLayer { translationY = offset.value },
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = colors.surfaceContainerLow.copy(alpha = 0.96f),
        contentColor = colors.onSurface,
        shadowElevation = 10.dp,
    ) {
        Column(Modifier.navigationBarsPadding()) {
            Column(
                modifier =
                    Modifier.fillMaxWidth()
                        .draggable(
                            drag,
                            Orientation.Vertical,
                            onDragStopped = {
                                if (offset.value > dismissAt) onDismiss()
                                else offset.animateTo(0f, emphasized())
                            },
                        )
                        .padding(horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                BottomSheetDefaults.DragHandle()
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val isCustomTarget =
                        lockTarget == LockEditableTarget.CHARGING ||
                            lockTarget == LockEditableTarget.UDFPS ||
                            lockTarget == LockEditableTarget.SHORTCUT_START ||
                            lockTarget == LockEditableTarget.SHORTCUT_END
                    if (surface == StudioSurface.LOCK_SCREEN && !isCustomTarget && (focus == Element.LOCK_CLOCK || focus == null)) {
                        Surface(
                            shape = CircleShape,
                            color = colors.surfaceContainerHighest,
                            contentColor = colors.onSurface,
                            modifier = Modifier.weight(1f),
                        ) {
                            Row(Modifier.padding(3.dp)) {
                                listOf("Clock", "Effects & Layout").forEachIndexed { idx, label ->
                                    val sel = clockSubTab == idx
                                    Box(
                                        modifier =
                                            Modifier.weight(1f)
                                                .clip(CircleShape)
                                                .background(if (sel) colors.primaryContainer else Color.Transparent)
                                                .clickable { onClockSubTab(idx) }
                                                .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            label,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                            color = if (sel) colors.onPrimaryContainer else colors.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        val headerTitle =
                            when {
                                surface == StudioSurface.LOCK_SCREEN && lockTarget == LockEditableTarget.CHARGING ->
                                    "Lock Screen Charging"
                                surface == StudioSurface.LOCK_SCREEN && lockTarget == LockEditableTarget.UDFPS ->
                                    "UDFPS Fingerprint"
                                surface == StudioSurface.LOCK_SCREEN &&
                                    (lockTarget == LockEditableTarget.SHORTCUT_START ||
                                        lockTarget == LockEditableTarget.SHORTCUT_END) ->
                                    "Lock Screen Shortcuts"
                                else ->
                                    focus?.let { stringResource(it.title) } ?: stringResource(surface.title)
                            }
                        Text(
                            text = headerTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    FilledTonalIconButton(onClick = onDismiss, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.Close, "Collapse", Modifier.size(18.dp))
                    }
                }
            }

            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (surface) {
                    StudioSurface.LOCK_SCREEN -> {
                        val isShortcutsActive =
                            lockTarget == LockEditableTarget.SHORTCUT_START ||
                                lockTarget == LockEditableTarget.SHORTCUT_END
                        item(key = "lock_tabs") {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(surface.elements, key = { it.name }) { el ->
                                    FilterChip(
                                        selected = lockTarget != LockEditableTarget.UDFPS &&
                                            lockTarget != LockEditableTarget.CHARGING &&
                                            lockTarget != LockEditableTarget.STICKER &&
                                            !isShortcutsActive &&
                                            (focus ?: Element.LOCK_CLOCK) == el,
                                        onClick = {
                                            val tgt =
                                                when (el) {
                                                    Element.LOCK_CLOCK -> LockEditableTarget.CLOCK
                                                    Element.LOCK_NOTIFICATIONS -> LockEditableTarget.NOTIFS
                                                    else -> null
                                                }
                                            onFocus(el, tgt)
                                        },
                                        leadingIcon = { Icon(el.icon, null, Modifier.size(16.dp)) },
                                        label = { Text(stringResource(el.title)) },
                                    )
                                }
                                item(key = "lock_photos_tab") {
                                    FilterChip(
                                        selected = lockTarget == LockEditableTarget.STICKER,
                                        onClick = {
                                            onFocus(null, LockEditableTarget.STICKER)
                                            if (selectedStickerId == null) {
                                                onSelectSticker(transform.stickers.firstOrNull()?.id)
                                            }
                                        },
                                        leadingIcon = { Icon(Icons.Rounded.AddPhotoAlternate, null, Modifier.size(16.dp)) },
                                        label = {
                                            Text(
                                                if (transform.stickers.isEmpty()) "Photos"
                                                else "Photos (${transform.stickers.size})"
                                            )
                                        },
                                    )
                                }
                                item(key = "lock_charging_tab") {
                                    FilterChip(
                                        selected = lockTarget == LockEditableTarget.CHARGING,
                                        onClick = { onFocus(null, LockEditableTarget.CHARGING) },
                                        leadingIcon = { Icon(Icons.Rounded.BatteryChargingFull, null, Modifier.size(16.dp)) },
                                        label = { Text("Charging") },
                                    )
                                }
                                item(key = "lock_shortcuts_tab") {
                                    FilterChip(
                                        selected = isShortcutsActive,
                                        onClick = { onFocus(null, LockEditableTarget.SHORTCUT_START) },
                                        leadingIcon = { Icon(Icons.Rounded.FlashlightOn, null, Modifier.size(16.dp)) },
                                        label = { Text("Shortcuts") },
                                    )
                                }
                                item(key = "lock_udfps_tab") {
                                    FilterChip(
                                        selected = lockTarget == LockEditableTarget.UDFPS,
                                        onClick = { onFocus(null, LockEditableTarget.UDFPS) },
                                        leadingIcon = { Icon(Icons.Rounded.Fingerprint, null, Modifier.size(16.dp)) },
                                        label = { Text("UDFPS") },
                                    )
                                }
                            }
                        }
                        if (lockTarget == LockEditableTarget.STICKER) {
                            item(key = "lock_stickers_section") {
                                LockStickersInspectorSection(
                                    transform = transform,
                                    selectedStickerId = selectedStickerId,
                                    onSelectSticker = onSelectSticker,
                                    onAddPhotoSticker = onAddPhotoSticker,
                                    onDraftTransform = onDraftTransform,
                                    onCommitTransform = onCommitTransform,
                                    onDeleteSticker = onDeleteSticker,
                                )
                            }
                        } else if (lockTarget == LockEditableTarget.CHARGING) {
                            item(key = "lock_charging_section") {
                                LockScreenChargingCustomizerSection(
                                    prefs = prefs,
                                    transform = transform,
                                    onDraftTransform = onDraftTransform,
                                    onCommitTransform = onCommitTransform,
                                )
                            }
                        } else if (lockTarget == LockEditableTarget.UDFPS) {
                            item(key = "lock_udfps_section") {
                                UdfpsCustomizerSection(
                                    prefs = prefs,
                                    transform = transform,
                                    onCommitTransform = onCommitTransform,
                                )
                            }
                            item(key = "lock_udfps_scale") {
                                StudioCard("UDFPS Visual Scale") {
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        Text("Icon Scale", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                        Text("${(transform.udfpsScale * 100).roundToInt()}%", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium)
                                    }
                                    Slider(
                                        value = transform.udfpsScale,
                                        onValueChange = { onDraftTransform(transform.copy(udfpsScale = it)) },
                                        onValueChangeFinished = { onCommitTransform(transform) },
                                        valueRange = 0.75f..1.35f,
                                    )
                                    TextButton(
                                        onClick = { onCommitTransform(transform.resetTarget(LockEditableTarget.UDFPS)) },
                                        modifier = Modifier.align(Alignment.End),
                                    ) {
                                        Icon(Icons.Rounded.Refresh, null, Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Reset UDFPS")
                                    }
                                }
                            }
                        } else if (isShortcutsActive) {
                            item(key = "lock_shortcuts_section") {
                                LockShortcutsPickerPanel(
                                    initialSlot =
                                        if (lockTarget == LockEditableTarget.SHORTCUT_END) LockShortcutsRepository.SLOT_END
                                        else LockShortcutsRepository.SLOT_START,
                                    onSlotChanged = { slot ->
                                        onFocus(
                                            null,
                                            if (slot == LockShortcutsRepository.SLOT_END) LockEditableTarget.SHORTCUT_END
                                            else LockEditableTarget.SHORTCUT_START,
                                        )
                                    },
                                )
                            }
                            item(key = "lock_shortcuts_reset") {
                                Box(Modifier.fillMaxWidth()) {
                                    TextButton(
                                        onClick = { onCommitTransform(transform.resetTarget(LockEditableTarget.SHORTCUT_START)) },
                                        modifier = Modifier.align(Alignment.CenterEnd),
                                    ) {
                                        Icon(Icons.Rounded.Refresh, null, Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Reset Shortcuts")
                                    }
                                }
                            }
                        } else {
                            when (focus ?: Element.LOCK_CLOCK) {
                                Element.LOCK_CLOCK -> {
                                    if (clockSubTab == 0) {
                                        item(key = "clock_face") {
                                            ClockFaceEditor(
                                                saved = prefs[Prefs.clockFace],
                                                onApply = { editor.set(Prefs.clockFace, it) },
                                            )
                                        }
                                        item(key = "clock_extra") {
                                            EntryList(
                                                Element.LOCK_CLOCK.entries.filter { it.pref != Prefs.clockFace },
                                                prefs,
                                                editor,
                                            )
                                        }
                                        if (prefs[Prefs.largeClock] == ClockPhaseMode.AUTO) {
                                            item(key = "clock_phase_preview") {
                                                StudioCard("2-Phase Live Preview") {
                                                    Text(
                                                        "Auto switches between Vertical Large (empty) and Horizontal Small (notifications). Tap below to preview both live:",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        FilterChip(
                                                            selected = lockView == LockView.CLEAR,
                                                            onClick = { onLockView(LockView.CLEAR) },
                                                            label = { Text("Vertical (Empty)") },
                                                            modifier = Modifier.weight(1f),
                                                        )
                                                        FilterChip(
                                                            selected = lockView == LockView.NOTIFICATIONS,
                                                            onClick = { onLockView(LockView.NOTIFICATIONS) },
                                                            label = { Text("Horizontal (Notifs)") },
                                                            modifier = Modifier.weight(1f),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    } else {
                                        item(key = "clock_effects_stretch") {
                                            ClockEffectsAndStretchPanel(
                                                transform = transform,
                                                onDraft = onDraftTransform,
                                                onCommit = onCommitTransform,
                                            )
                                        }
                                    }
                                }
                                Element.LOCK_WALLPAPER -> {
                                    item(key = "lock_wallpaper_picker") {
                                        val ctx = LocalContext.current
                                        StudioCard("Wallpaper & Depth") {
                                            FilledTonalButton(
                                                onClick = {
                                                    runCatching {
                                                        ctx.startActivity(
                                                            Intent(Intent.ACTION_SET_WALLPAPER)
                                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                        )
                                                    }
                                                },
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                Icon(Icons.Rounded.Wallpaper, null, Modifier.size(18.dp))
                                                Spacer(Modifier.width(8.dp))
                                                Text("Change Wallpaper & Crop")
                                            }
                                        }
                                    }
                                    item(key = "lock_depth") {
                                        val depthSwitch =
                                            Element.LOCK_WALLPAPER.entries.firstOrNull { it.pref == Prefs.depthEnabled }
                                        depthSwitch?.let { DepthCard(it, prefs, editor, Modifier.padding(bottom = 8.dp)) }
                                        EntryList(
                                            Element.LOCK_WALLPAPER.entries.filter { it !== depthSwitch },
                                            prefs,
                                            editor,
                                        )
                                    }
                                }
                                Element.LOCK_NOTIFICATIONS -> {
                                    item(key = "lock_notifs") {
                                        EntryList(Element.LOCK_NOTIFICATIONS.entries, prefs, editor)
                                    }
                                    item(key = "lock_notifs_pos") {
                                        StudioCard("Messages Position, Size & Rotation") {
                                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                                Text("Scale", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                                Text("${(transform.notifScale * 100).roundToInt()}%", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium)
                                            }
                                            Slider(
                                                value = transform.notifScale,
                                                onValueChange = { onDraftTransform(transform.copy(notifScale = it)) },
                                                onValueChangeFinished = { onCommitTransform(transform) },
                                                valueRange = 0.65f..1.35f,
                                            )
                                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                                Text("Rotation", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                                Text("${transform.notifRotationDeg.roundToInt()}°", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium)
                                            }
                                            Slider(
                                                value = transform.notifRotationDeg,
                                                onValueChange = { onDraftTransform(transform.copy(notifRotationDeg = it)) },
                                                onValueChangeFinished = { onCommitTransform(transform) },
                                                valueRange = -15f..15f,
                                            )
                                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                                Text("Vertical Offset", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                                Text("${transform.notifOffsetYDp.roundToInt()} dp", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium)
                                            }
                                            Slider(
                                                value = transform.notifOffsetYDp,
                                                onValueChange = { onDraftTransform(transform.copy(notifOffsetYDp = it)) },
                                                onValueChangeFinished = { onCommitTransform(transform) },
                                                valueRange = -240f..380f,
                                            )
                                            TextButton(
                                                onClick = { onCommitTransform(transform.resetTarget(LockEditableTarget.NOTIFS)) },
                                                modifier = Modifier.align(Alignment.End),
                                            ) {
                                                Icon(Icons.Rounded.Refresh, null, Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Reset Messages")
                                            }
                                        }
                                    }
                                }
                                else -> {}
                            }
                        }
                    }
                    StudioSurface.SHADE -> {
                        item(key = "shade_visual_all") {
                            StatusBarVisualPickerPanel(prefs = prefs, editor = editor)
                        }
                        item(key = "shade_clock_qs_entries") {
                            StudioCard("Clock & Brightness Options") {
                                EntryList(
                                    Element.STATUS_BAR_CLOCK.entries + Element.QUICK_SETTINGS.entries,
                                    prefs,
                                    editor,
                                )
                            }
                        }
                    }
                    StudioSurface.GLASS_BLUR -> {
                        item(key = "glass_blur_dedicated") {
                            KacaGlassControlsPanel(prefs = prefs)
                        }
                    }
                    StudioSurface.HOME_SCREEN -> {
                        item(key = "home_icons") {
                            IconsEditor(prefs[Prefs.theme])
                        }
                        item(key = "home_parallax") {
                            StudioCard("Home Wallpaper Parallax") {
                                StudioSwitchRow(
                                    title = "Parallax Depth",
                                    subtitle = "Subtle tilt motion on the home screen wallpaper",
                                    checked = prefs[Prefs.parallaxHome],
                                    onCheckedChange = { editor.set(Prefs.parallaxHome, it) },
                                )
                                if (prefs[Prefs.parallaxHome]) {
                                    val strength = prefs[Prefs.parallaxStrength]
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                "Parallax Strength",
                                                Modifier.weight(1f),
                                                style = MaterialTheme.typography.bodyMedium,
                                            )
                                            Text(
                                                "$strength",
                                                fontFamily = FontFamily.Monospace,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                        Slider(
                                            value = strength.toFloat(),
                                            onValueChange = {
                                                editor.set(Prefs.parallaxStrength, it.roundToInt().coerceIn(4, 40))
                                            },
                                            valueRange = 4f..40f,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    StudioSurface.NAVBAR_IME -> {
                        item(key = "navbar_ime") {
                            StudioNavbarImeControls(prefs)
                        }
                    }
                    StudioSurface.FONTS_EMOJI -> {
                        item(key = "fonts_emoji") {
                            StudioFontsEmojiControls(prefs)
                        }
                    }
                    StudioSurface.ALWAYS_ON -> {
                        item(key = "aod_switch") {
                            EntryList(Element.AOD_DISPLAY.entries, prefs, editor)
                        }
                        item(key = "aod_stickers") {
                            LockStickersInspectorSection(
                                transform = transform,
                                selectedStickerId = selectedStickerId,
                                onSelectSticker = onSelectSticker,
                                onAddPhotoSticker = onAddPhotoSticker,
                                onDraftTransform = onDraftTransform,
                                onCommitTransform = onCommitTransform,
                                onDeleteSticker = onDeleteSticker,
                            )
                        }
                        item(key = "aod_controls") {
                            AodControlsPanel(
                                prefs = prefs,
                                transform = transform,
                                onDraftTransform = onDraftTransform,
                                onCommitTransform = onCommitTransform,
                            )
                        }
                    }
                    StudioSurface.SCREEN_TRANSITIONS -> {
                        item(key = "transitions_dedicated") {
                            ScreenTransitionsControlsPanel(prefs = prefs)
                        }
                    }
                    StudioSurface.BOOT_LIVEBOOT -> {
                        item(key = "boot_dedicated") {
                            BootLiveBootControlsPanel(prefs = prefs)
                        }
                    }
                    StudioSurface.CHARGING_EFFECTS -> {
                        item(key = "charging_dedicated") {
                            ChargingEffectsControlsPanel(prefs = prefs)
                        }
                    }
                    StudioSurface.SYSTEM_SOUNDS -> {
                        item(key = "sounds_dedicated") {
                            SystemSoundsControlsPanel(prefs = prefs)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ClockEffectsAndStretchPanel(
    transform: ClockTransformModel,
    onDraft: (ClockTransformModel) -> Unit,
    onCommit: (ClockTransformModel) -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        StudioCard("Calendar & Date Style") {
            val dateStyles =
                listOf(
                    Triple("stock", "Stock", "Wed, Dec 2"),
                    Triple("full", "Editorial", "Wednesday, Dec 2"),
                    Triple("pill", "Glass Pill", "WED · DEC 2"),
                    Triple("stacked", "Cal Card", "02 · DEC"),
                    Triple("slash", "Numeric", "12 / 02 · WED"),
                    Triple("mono", "Tech Mono", "WED // 02 DEC"),
                )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(dateStyles, key = { it.first }) { (id, title, sample) ->
                    val sel = transform.dateStyle == id
                    val colors = MaterialTheme.colorScheme
                    Surface(
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            onCommit(transform.copy(dateStyle = id))
                        },
                        shape = RoundedCornerShape(16.dp),
                        color = if (sel) colors.primaryContainer else colors.surfaceContainerHighest,
                        contentColor = if (sel) colors.onPrimaryContainer else colors.onSurface,
                        modifier =
                            Modifier.border(
                                width = if (sel) 1.5.dp else 0.dp,
                                color = if (sel) colors.primary else Color.Transparent,
                                shape = RoundedCornerShape(16.dp),
                            ),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                text = sample,
                                fontSize = 11.sp,
                                fontFamily = if (id == "mono") FontFamily.Monospace else FontFamily.SansSerif,
                                fontWeight = if (id == "stacked" || id == "pill") FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                            )
                            Text(
                                text = title,
                                style = MaterialTheme.typography.labelSmall,
                                color =
                                    if (sel) colors.onPrimaryContainer.copy(alpha = 0.8f)
                                    else colors.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Date Horizontal Offset", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text("${transform.dateOffsetXDp.roundToInt()} dp", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium)
            }
            Slider(
                value = transform.dateOffsetXDp,
                onValueChange = { onDraft(transform.copy(dateOffsetXDp = it)) },
                onValueChangeFinished = { onCommit(transform) },
                valueRange = -220f..220f,
            )

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Date Vertical Offset", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text("${transform.dateOffsetYDp.roundToInt()} dp", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium)
            }
            Slider(
                value = transform.dateOffsetYDp,
                onValueChange = { onDraft(transform.copy(dateOffsetYDp = it)) },
                onValueChangeFinished = { onCommit(transform) },
                valueRange = -280f..520f,
            )

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Date Scale", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text("${(transform.dateScale * 100).roundToInt()}%", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium)
            }
            Slider(
                value = transform.dateScale,
                onValueChange = { onDraft(transform.copy(dateScale = it)) },
                onValueChangeFinished = { onCommit(transform) },
                valueRange = 0.55f..2.00f,
            )

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Date Rotation", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text("${transform.dateRotationDeg.roundToInt()}°", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium)
            }
            Slider(
                value = transform.dateRotationDeg,
                onValueChange = { onDraft(transform.copy(dateRotationDeg = it)) },
                onValueChangeFinished = { onCommit(transform) },
                valueRange = -35f..35f,
            )

            StudioSwitchRow(
                title = "Show Next Alarm",
                subtitle = "Include alarm chip beside date inside one bounding box",
                checked = transform.showAlarm,
                onCheckedChange = { onCommit(transform.copy(showAlarm = it)) },
            )

            ComponentColorPaletteRow(
                title = "Date & Alarm Color",
                selectedArgb = transform.dateColor,
                onSelect = { argb -> onCommit(transform.copy(dateColor = argb)) },
            )

            TextButton(
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                    onCommit(transform.resetTarget(LockEditableTarget.DATE))
                },
                modifier = Modifier.align(Alignment.End),
            ) {
                Icon(Icons.Rounded.Refresh, null, Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Reset Date")
            }
        }

        StudioCard("Clock Effect & Color") {
            ClockEffectVisualGrid(
                selected = transform.effect,
                accent = MaterialTheme.colorScheme.primary,
                onSelect = { ef ->
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onCommit(transform.copy(effect = ef))
                },
            )
            ComponentColorPaletteRow(
                title = "Clock Color",
                selectedArgb = transform.clockColor,
                onSelect = { argb -> onCommit(transform.copy(clockColor = argb)) },
            )
        }

        StudioCard("Resize Behavior & Rotation") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "dynamic" to "Dynamic Reflow",
                    "stretch" to "Free Stretch",
                ).forEach { (modeId, label) ->
                    FilterChip(
                        selected = transform.resizeMode == modeId,
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            onCommit(transform.copy(resizeMode = modeId))
                        },
                        label = { Text(label) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Text(
                if (transform.resizeMode == "dynamic")
                    "Reflows variable axes & circular dot grids cleanly without distortion."
                else "Elastic artistic width/height scaling on any clock face.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Clock Rotation", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text("${transform.rotationDeg.roundToInt()}°", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium)
                if (transform.rotationDeg != 0f) {
                    TextButton(onClick = { onCommit(transform.copy(rotationDeg = 0f)) }) {
                        Text("0°")
                    }
                }
            }
            Slider(
                value = transform.rotationDeg,
                onValueChange = { onDraft(transform.copy(rotationDeg = it)) },
                onValueChangeFinished = { onCommit(transform) },
                valueRange = -180f..180f,
            )
        }

        StudioCard("Clock, Date & Notifications Layout") {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Height Scale", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text("${"%.2f".format(transform.scaleY)}×", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium)
            }
            Slider(
                value = transform.scaleY,
                onValueChange = { onDraft(transform.copy(scaleY = it)) },
                onValueChangeFinished = { onCommit(transform) },
                valueRange = 0.35f..4.60f,
            )

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Width Scale", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text("${"%.2f".format(transform.scaleX)}×", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium)
            }
            Slider(
                value = transform.scaleX,
                onValueChange = { onDraft(transform.copy(scaleX = it)) },
                onValueChangeFinished = { onCommit(transform) },
                valueRange = 0.35f..3.00f,
            )

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Clock Vertical Offset", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text("${transform.offsetYDp.roundToInt()} dp", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium)
            }
            Slider(
                value = transform.offsetYDp,
                onValueChange = { onDraft(transform.copy(offsetYDp = it)) },
                onValueChangeFinished = { onCommit(transform) },
                valueRange = -420f..600f,
            )

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Clock Horizontal", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text("${transform.offsetXDp.roundToInt()} dp", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium)
            }
            Slider(
                value = transform.offsetXDp,
                onValueChange = { onDraft(transform.copy(offsetXDp = it)) },
                onValueChangeFinished = { onCommit(transform) },
                valueRange = -240f..240f,
            )

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Date Offset Y", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text("${transform.dateOffsetYDp.roundToInt()} dp", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium)
            }
            Slider(
                value = transform.dateOffsetYDp,
                onValueChange = { onDraft(transform.copy(dateOffsetYDp = it)) },
                onValueChangeFinished = { onCommit(transform) },
                valueRange = -240f..480f,
            )

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Notifs Offset Y", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text("${transform.notifOffsetYDp.roundToInt()} dp", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium)
            }
            Slider(
                value = transform.notifOffsetYDp,
                onValueChange = { onDraft(transform.copy(notifOffsetYDp = it)) },
                onValueChangeFinished = { onCommit(transform) },
                valueRange = -240f..380f,
            )

            StudioSwitchRow(
                title = "Hide Status Bar on Lock Screen",
                subtitle = "Clean full-bleed lock screen without top carrier, signal & battery bar",
                checked = "status_bar" in transform.hiddenLayers,
                onCheckedChange = { hide ->
                    val nextHidden =
                        if (hide) transform.hiddenLayers + "status_bar"
                        else transform.hiddenLayers - "status_bar"
                    onCommit(transform.copy(hiddenLayers = nextHidden))
                },
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                        onCommit(transform.resetTarget(LockEditableTarget.CLOCK))
                    },
                ) {
                    Icon(Icons.Rounded.Refresh, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Reset Clock")
                }
                if (transform != ClockTransformModel.DEFAULT) {
                    TextButton(
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                            onCommit(ClockTransformModel.DEFAULT)
                        },
                    ) {
                        Icon(Icons.Rounded.Refresh, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Reset All")
                    }
                }
            }
        }
    }
}
