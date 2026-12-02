/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.yasvara.laras.ui.screens

import android.content.Intent
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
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
import org.yasvara.laras.ui.studio.EffectsStageMode
import org.yasvara.laras.ui.studio.LockEditableTarget
import org.yasvara.laras.ui.studio.LockShortcutsPickerPanel
import org.yasvara.laras.ui.studio.LockShortcutsRepository
import org.yasvara.laras.ui.studio.ScreenTransitionsControlsPanel
import org.yasvara.laras.ui.studio.StatusBarVisualPickerPanel
import org.yasvara.laras.ui.studio.StudioCard
import org.yasvara.laras.ui.studio.StudioFontsEmojiControls
import org.yasvara.laras.ui.studio.StudioHierarchyPanel
import org.yasvara.laras.ui.studio.StudioNavbarImeControls
import org.yasvara.laras.ui.studio.StudioSelectionBox
import org.yasvara.laras.ui.studio.StudioStatusBarClockDragOverlay
import org.yasvara.laras.ui.studio.SystemSoundsControlsPanel
import org.yasvara.laras.ui.studio.UdfpsCustomizerSection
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
    var inspectorOpen by rememberSaveable { mutableStateOf(initialFocus != null) }
    var showLayers by rememberSaveable { mutableStateOf(false) }
    var showSurfaceMenu by remember { mutableStateOf(false) }
    var isManipulating by remember { mutableStateOf(false) }
    var clockSubTab by rememberSaveable { mutableIntStateOf(0) }
    var effectsStageMode by rememberSaveable { mutableStateOf(EffectsStageMode.AOD) }

    // System Back closes open menus/popovers/sheets FIRST before leaving Studio!
    BackHandler(enabled = showSurfaceMenu || showLayers || inspectorOpen) {
        when {
            showSurfaceMenu -> showSurfaceMenu = false
            showLayers -> showLayers = false
            inspectorOpen -> inspectorOpen = false
        }
    }

    val isFullBleedStage =
        activeSurface == StudioSurface.LOCK_SCREEN ||
            activeSurface == StudioSurface.ALWAYS_ON ||
            activeSurface == StudioSurface.UDFPS_BIOMETRICS ||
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

    DisposableEffect(keyguard) {
        onDispose { keyguard.clearDraft() }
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
            val showLockNotifs = lockView == LockView.NOTIFICATIONS && prefs[Prefs.lockNotifications]
            val notifShiftDp =
                activeTransform.notifOffsetYDp +
                    if (activeTransform.biasY in 0f..1f) ((activeTransform.biasY - 0.18f) * 260f) else 0f

            // LAYER 0: 100% Full-Screen Edge-to-Edge Live Canvas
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
                notifOffsetYDp = notifShiftDp,
                onTapUdfps = {
                    lockTarget = LockEditableTarget.UDFPS
                    inspectorOpen = true
                },
                effectsStageMode = effectsStageMode,
                onEffectsStageMode = { effectsStageMode = it },
            )

            // LAYER 1: Multi-Element Direct Manipulation Overlay
            when (activeSurface) {
                StudioSurface.LOCK_SCREEN -> {
                    StudioSelectionBox(
                        activeTarget = lockTarget,
                        transform = activeTransform,
                        isBottomPlacement = prefs[Prefs.clockPlacement] == ClockPlacement.BOTTOM,
                        showNotifications = showLockNotifs,
                        displaySize = device.displaySize,
                        reportedClockBoundsPx = keyguard.elementBounds[KeyguardRenderer.ELEMENT_CLOCK],
                        reportedDateBoundsPx = keyguard.elementBounds[KeyguardRenderer.ELEMENT_DATE],
                        reportedUdfpsBoundsPx = keyguard.elementBounds[KeyguardRenderer.ELEMENT_UDFPS],
                        reportedStartShortcutPx = keyguard.elementBounds[KeyguardRenderer.ELEMENT_START_SHORTCUT],
                        reportedEndShortcutPx = keyguard.elementBounds[KeyguardRenderer.ELEMENT_END_SHORTCUT],
                        notificationTopPx = keyguard.notificationTop,
                        onSelectTarget = { target ->
                            lockTarget = target
                            when (target) {
                                LockEditableTarget.CLOCK -> focus = Element.LOCK_CLOCK
                                LockEditableTarget.DATE -> focus = Element.LOCK_CLOCK
                                LockEditableTarget.NOTIFS -> focus = Element.LOCK_NOTIFICATIONS
                                LockEditableTarget.UDFPS,
                                LockEditableTarget.SHORTCUT_START,
                                LockEditableTarget.SHORTCUT_END -> focus = null
                                null -> {
                                    if (showLayers) showLayers = false
                                    else if (inspectorOpen) inspectorOpen = false
                                }
                            }
                        },
                        onTapTarget = { tapped ->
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
                                LockEditableTarget.UDFPS,
                                LockEditableTarget.SHORTCUT_START,
                                LockEditableTarget.SHORTCUT_END -> {
                                    focus = null
                                    inspectorOpen = true
                                }
                                null -> {}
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

            // LAYER 2A: High-Contrast Floating Top Translucent HUD (auto-fades to 0 during drag/stretch)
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
                                    lockTarget = if (s == StudioSurface.LOCK_SCREEN) LockEditableTarget.CLOCK else null
                                    showLayers = false
                                    inspectorOpen = false
                                },
                            )
                        }
                    }
                }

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

                if (activeSurface == StudioSurface.LOCK_SCREEN && activeTransform != ClockTransformModel.DEFAULT) {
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

            // LAYER 2B: Floating Component Hierarchy Popover (Layers Tree)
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
                        if (node.id == "lock_udfps") {
                            lockTarget = LockEditableTarget.UDFPS
                            focus = null
                            inspectorOpen = true
                        } else {
                            focus = node.element
                            if (node.id == "lock_clock") lockTarget = LockEditableTarget.CLOCK
                            if (node.id == "lock_notif") lockTarget = LockEditableTarget.NOTIFS
                            inspectorOpen = true
                        }
                    },
                    onDismiss = { showLayers = false },
                )
            }

            // LAYER 2B2: Top 2-Phase Clock Preview Pill on Lock Screen (Auto 2-Phase mode!)
            // Lets the user toggle between Vertical (Empty) & Horizontal (With Notifs) in 1 tap.
            AnimatedVisibility(
                visible =
                    activeSurface == StudioSurface.LOCK_SCREEN &&
                        prefs[Prefs.largeClock] == ClockPhaseMode.AUTO &&
                        !inspectorOpen &&
                        !isManipulating &&
                        !showLayers,
                enter = fadeIn() + scaleIn(initialScale = 0.94f),
                exit = fadeOut() + scaleOut(targetScale = 0.94f),
                modifier =
                    Modifier.align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 98.dp),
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

            // LAYER 2C: Unobstructed Mid-Right Floating Vertical Tool Rail on Lock Screen!
            // Keeps the ENTIRE bottom strip (Left Shortcut + Charging Text + UDFPS + Right Shortcut)
            // 100% open & directly tappable on the live canvas.
            if (activeSurface == StudioSurface.LOCK_SCREEN) {
                AnimatedVisibility(
                    visible = !inspectorOpen && !isManipulating,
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
                                icon = Icons.Rounded.Tune,
                                contentDescription = "Customize",
                                highlighted = true,
                                onClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    if (focus == null) focus = Element.LOCK_CLOCK
                                    inspectorOpen = true
                                },
                            )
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
                        }
                    }
                }
            } else {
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
                    onFocus = { el, tgt ->
                        focus = el
                        lockTarget = tgt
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
                                        selected = lockTarget != LockEditableTarget.UDFPS && !isShortcutsActive && (focus ?: Element.LOCK_CLOCK) == el,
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
                        if (lockTarget == LockEditableTarget.UDFPS) {
                            item(key = "lock_udfps_section") {
                                UdfpsCustomizerSection(prefs = prefs)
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
                                        StudioCard("Notifications Position") {
                                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                                Text("Vertical Offset", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                                Text("${transform.notifOffsetYDp.roundToInt()} dp", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium)
                                            }
                                            Slider(
                                                value = transform.notifOffsetYDp,
                                                onValueChange = { onDraftTransform(transform.copy(notifOffsetYDp = it)) },
                                                onValueChangeFinished = { onCommitTransform(transform) },
                                                valueRange = -120f..240f,
                                            )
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
                    StudioSurface.HOME_SCREEN -> {
                        item(key = "home_icons") {
                            IconsEditor(prefs[Prefs.theme])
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
                        item(key = "aod_controls") {
                            AodControlsPanel(prefs = prefs)
                        }
                    }
                    StudioSurface.UDFPS_BIOMETRICS -> {
                        item(key = "udfps_dedicated") {
                            UdfpsCustomizerSection(prefs = prefs)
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
        }

        StudioCard("Clock Effect") {
            ClockEffectVisualGrid(
                selected = transform.effect,
                accent = MaterialTheme.colorScheme.primary,
                onSelect = { ef ->
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onCommit(transform.copy(effect = ef))
                },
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
                Text("Height Pull / Stretch", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text("${"%.2f".format(transform.scaleY)}×", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium)
            }
            Slider(
                value = transform.scaleY,
                onValueChange = { onDraft(transform.copy(scaleY = it)) },
                onValueChangeFinished = { onCommit(transform) },
                valueRange = 0.65f..2.45f,
            )

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Width Stretch", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text("${"%.2f".format(transform.scaleX)}×", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium)
            }
            Slider(
                value = transform.scaleX,
                onValueChange = { onDraft(transform.copy(scaleX = it)) },
                onValueChangeFinished = { onCommit(transform) },
                valueRange = 0.70f..1.55f,
            )

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Clock Vertical", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                val curBias = transform.effectiveBiasY(false)
                Text("${(curBias * 100).roundToInt()}%", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium)
            }
            Slider(
                value = transform.effectiveBiasY(false),
                onValueChange = { onDraft(transform.copy(biasY = it)) },
                onValueChangeFinished = { onCommit(transform) },
                valueRange = 0.02f..0.96f,
            )

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Clock Horizontal", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text("${transform.offsetXDp.roundToInt()} dp", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium)
            }
            Slider(
                value = transform.offsetXDp,
                onValueChange = { onDraft(transform.copy(offsetXDp = it)) },
                onValueChangeFinished = { onCommit(transform) },
                valueRange = -120f..120f,
            )

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Date Offset Y", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text("${transform.dateOffsetYDp.roundToInt()} dp", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium)
            }
            Slider(
                value = transform.dateOffsetYDp,
                onValueChange = { onDraft(transform.copy(dateOffsetYDp = it)) },
                onValueChangeFinished = { onCommit(transform) },
                valueRange = -140f..220f,
            )

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Notifs Offset Y", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text("${transform.notifOffsetYDp.roundToInt()} dp", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium)
            }
            Slider(
                value = transform.notifOffsetYDp,
                onValueChange = { onDraft(transform.copy(notifOffsetYDp = it)) },
                onValueChangeFinished = { onCommit(transform) },
                valueRange = -120f..240f,
            )

            if (transform != ClockTransformModel.DEFAULT) {
                TextButton(
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                        onCommit(ClockTransformModel.DEFAULT)
                    },
                    modifier = Modifier.align(Alignment.End),
                ) {
                    Icon(Icons.Rounded.Refresh, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Reset All Positions")
                }
            }
        }
    }
}
