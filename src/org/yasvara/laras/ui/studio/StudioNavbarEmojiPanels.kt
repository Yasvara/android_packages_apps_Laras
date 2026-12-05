/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.yasvara.laras.ui.studio

import android.graphics.Typeface
import android.net.Uri
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.KeyboardHide
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.yasvara.laras.catalog.Prefs
import org.yasvara.laras.data.PrefSnapshot
import org.yasvara.laras.data.theme.EmojiFontApplier
import org.yasvara.laras.data.theme.YasThemeJson

private val FONT_SIZE_PRESETS = listOf(
    "XS" to 0.85f,
    "S" to 0.90f,
    "M" to 1.00f,
    "L" to 1.15f,
    "XL" to 1.30f,
    "XXL" to 1.50f,
)

private val FONT_PACK_SLOTS = listOf(
    "aosp" to "Default",
    "inter" to "Inter",
    "mi_sans" to "Clean Sans",
    "one_sans" to "Modern Sans",
    "sf_style" to "Display Sans",
    "mono" to "Mono",
    "custom" to "Custom",
)

val NAVBAR_PILL_STYLES = listOf(
    "stock" to "Stock Pill",
    "capsule" to "Glass Capsule",
    "split" to "Split Rail",
    "dot" to "Minimal Dot",
    "glow" to "Glow Bar",
    "hairline" to "Thin Hairline",
)

/**
 * Shared 1:1 visual renderer matching Launcher3 `StashedHandleView.onDraw` & SystemUI `NavigationHandle.onDraw`.
 */
private fun DrawScope.drawNavPillStyle(
    style: String,
    widthPx: Float,
    heightPx: Float,
    bottomOffsetPx: Float,
    cornerRadiusPx: Float,
    alpha: Float,
    baseColor: Color,
) {
    val w = widthPx.coerceIn(12f, size.width - 16f)
    val h = heightPx.coerceIn(2f, 36f)
    val cx = size.width * 0.5f
    val bottomY = (size.height - bottomOffsetPx).coerceIn(h + 4f, size.height - 2f)
    val topY = bottomY - h
    val leftX = cx - w * 0.5f
    val r = if (cornerRadiusPx >= 0f) min(cornerRadiusPx, h * 0.5f) else h * 0.5f
    val cr = CornerRadius(r, r)

    when (style) {
        "capsule" -> {
            drawRoundRect(
                color = baseColor.copy(alpha = (alpha * 0.28f).coerceIn(0f, 1f)),
                topLeft = Offset(leftX, topY),
                size = Size(w, h),
                cornerRadius = cr,
            )
            drawRoundRect(
                color = baseColor.copy(alpha = (alpha * 0.92f).coerceIn(0f, 1f)),
                topLeft = Offset(leftX, topY),
                size = Size(w, h),
                cornerRadius = cr,
                style = Stroke(width = 1.2.dp.toPx()),
            )
            // Crisp top inner highlight sheen
            if (h >= 3.dp.toPx()) {
                drawLine(
                    color = Color.White.copy(alpha = (alpha * 0.5f).coerceIn(0f, 1f)),
                    start = Offset(leftX + r, topY + 1.dp.toPx()),
                    end = Offset(leftX + w - r, topY + 1.dp.toPx()),
                    strokeWidth = 0.8.dp.toPx(),
                )
            }
        }
        "split" -> {
            val gap = max(8.dp.toPx(), w * 0.14f)
            val segW = ((w - gap) * 0.5f).coerceAtLeast(8.dp.toPx())
            drawRoundRect(
                color = baseColor.copy(alpha = alpha),
                topLeft = Offset(leftX, topY),
                size = Size(segW, h),
                cornerRadius = cr,
            )
            drawRoundRect(
                color = baseColor.copy(alpha = alpha),
                topLeft = Offset(cx + gap * 0.5f, topY),
                size = Size(segW, h),
                cornerRadius = cr,
            )
        }
        "dot" -> {
            val dotW = (w * 0.24f).coerceIn(h * 1.5f, h * 4.5f)
            drawRoundRect(
                color = baseColor.copy(alpha = alpha),
                topLeft = Offset(cx - dotW * 0.5f, topY),
                size = Size(dotW, h),
                cornerRadius = CornerRadius(h * 0.5f, h * 0.5f),
            )
            val sideR = (h * 0.42f).coerceAtLeast(1.8.dp.toPx())
            val flankDist = max(dotW * 0.5f + sideR * 3.2f, w * 0.32f)
            drawCircle(
                color = baseColor.copy(alpha = (alpha * 0.48f).coerceIn(0f, 1f)),
                radius = sideR,
                center = Offset(cx - flankDist, topY + h * 0.5f),
            )
            drawCircle(
                color = baseColor.copy(alpha = (alpha * 0.48f).coerceIn(0f, 1f)),
                radius = sideR,
                center = Offset(cx + flankDist, topY + h * 0.5f),
            )
        }
        "glow" -> {
            val layers = listOf(
                Triple(10.dp.toPx(), 6.dp.toPx(), 0.12f),
                Triple(6.dp.toPx(), 3.5.dp.toPx(), 0.24f),
                Triple(3.dp.toPx(), 1.8.dp.toPx(), 0.42f),
            )
            for ((ex, ey, mul) in layers) {
                val rr = CornerRadius(r + ey, r + ey)
                drawRoundRect(
                    color = baseColor.copy(alpha = (alpha * mul).coerceIn(0f, 1f)),
                    topLeft = Offset(leftX - ex, topY - ey),
                    size = Size(w + ex * 2f, h + ey * 2f),
                    cornerRadius = rr,
                )
            }
            drawRoundRect(
                color = baseColor.copy(alpha = alpha),
                topLeft = Offset(leftX, topY),
                size = Size(w, h),
                cornerRadius = cr,
            )
        }
        "hairline" -> {
            val thinH = min(h, 2.2.dp.toPx())
            val thinTop = bottomY - thinH
            val brush = Brush.horizontalGradient(
                0.0f to Color.Transparent,
                0.14f to baseColor.copy(alpha = alpha),
                0.86f to baseColor.copy(alpha = alpha),
                1.0f to Color.Transparent,
                startX = leftX,
                endX = leftX + w,
            )
            drawRoundRect(
                brush = brush,
                topLeft = Offset(leftX, thinTop),
                size = Size(w, thinH),
                cornerRadius = CornerRadius(thinH * 0.5f, thinH * 0.5f),
            )
        }
        else -> {
            drawRoundRect(
                color = baseColor.copy(alpha = alpha),
                topLeft = Offset(leftX, topY),
                size = Size(w, h),
                cornerRadius = cr,
            )
        }
    }
}

/**
 * Zero-redundancy, card-free, direct-manipulation Navigation Bar & IME Live Studio:
 * - NO duplicate fake navigation bar — the REAL OS navigation bar at the very bottom updates live!
 * - NO hidden modal Customize sheet & NO heavy nested cards — all pill styles, geometry sliders,
 *   gesture toggles, and live keyboard/IME space controls sit directly in the open space above
 *   the real bottom navigation bar with symmetric full-width alignment.
 * - Slim pinned 2D direct drag zone right above the real OS pill lets you also gesture-resize
 *   Width (↔) and Thickness/Elevation (↕) directly above the real pill.
 */
@Composable
fun NavbarImeLiveCanvas(
    prefs: PrefSnapshot,
    modifier: Modifier = Modifier,
    fullScreen: Boolean = true,
) {
    val context = LocalContext.current
    val resolver = context.contentResolver
    val view = LocalView.current
    val density = LocalDensity.current
    val rawTheme = prefs[Prefs.theme]
    val nav = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "navbar") }

    val savedStyle = nav.optString("style", "stock")
    val savedLen = nav.optDouble("pillLengthDp", 108.0).toFloat().coerceIn(24f, 240f)
    val savedThick = nav.optDouble("pillThicknessDp", 4.0).toFloat().coerceIn(1.5f, 10f)
    val savedBottom = nav.optDouble("bottomOffsetDp", 10.0).toFloat().coerceIn(2f, 20f)
    val savedCorner = nav.optDouble("cornerRadiusDp", -1.0).toFloat()
    val savedOpacity = nav.optInt("pillOpacity", 85).coerceIn(0, 100)
    val hideImeSpace = nav.optBoolean("hideImeSpace", false)
    val hideNavHint = remember(rawTheme) {
        runCatching { Settings.System.getInt(resolver, "navigation_bar_hint", 1) == 0 }.getOrDefault(false)
    }
    var localHideNavHint by remember(hideNavHint) { mutableStateOf(hideNavHint) }
    var imeSwitcher by remember {
        mutableStateOf(
            runCatching { Settings.Secure.getInt(resolver, "ime_switcher_button_in_navbar_enabled", 1) == 1 }
                .getOrDefault(true)
        )
    }
    var backSensitivity by remember {
        mutableFloatStateOf(
            runCatching { Settings.Secure.getFloat(resolver, "back_gesture_inset_scale_left", 1.0f) }
                .getOrDefault(1.0f)
                .coerceIn(0.5f, 2.0f)
        )
    }

    // Smooth optimistic drag state so pointerInput NEVER restarts mid-drag!
    var dragLen by remember { mutableStateOf<Float?>(null) }
    var dragThick by remember { mutableStateOf<Float?>(null) }
    var dragBottom by remember { mutableStateOf<Float?>(null) }
    var isDraggingPad by remember { mutableStateOf(false) }
    var padThumbNorm by remember { mutableStateOf(Offset.Zero) }
    var verticalDragControlsElevation by remember { mutableStateOf(false) }

    val curLen = dragLen ?: savedLen
    val curThick = dragThick ?: savedThick
    val curBottom = dragBottom ?: savedBottom
    val latestLen by rememberUpdatedState(savedLen)
    val latestThick by rememberUpdatedState(savedThick)
    val latestBottom by rememberUpdatedState(savedBottom)
    val latestVertMode by rememberUpdatedState(verticalDragControlsElevation)

    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    var sampleText by remember { mutableStateOf("Test live keyboard & IME space · 😀🔥✨") }
    val cs = MaterialTheme.colorScheme
    fun tick() = view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)

    Surface(
        modifier = modifier.fillMaxSize().imePadding(),
        color = cs.surface,
        contentColor = cs.onSurface,
    ) {
        Column(
            modifier =
                Modifier.fillMaxSize()
                    .then(if (fullScreen) Modifier.statusBarsPadding().padding(top = 56.dp) else Modifier),
        ) {
            // Card-free, full-width scrollable live settings directly above the REAL OS navbar!
            Column(
                modifier =
                    Modifier.weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // 1. Live Pill Style (immediately updates real bottom OS pill)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "PILL STYLE",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = cs.primary,
                    )
                    TextButton(
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                            YasThemeJson.mutateSection(resolver, "navbar") {
                                it.put("style", "stock")
                                it.put("pillLengthDp", 108.0)
                                it.put("pillThicknessDp", 4.0)
                                it.put("bottomOffsetDp", 10.0)
                                it.put("cornerRadiusDp", -1.0)
                                it.put("pillOpacity", 85)
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    ) {
                        Icon(Icons.Rounded.RestartAlt, null, Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Reset", fontSize = 12.sp)
                    }
                }
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(NAVBAR_PILL_STYLES, key = { it.first }) { (id, label) ->
                        val selected = savedStyle == id
                        FilterChip(
                            selected = selected,
                            onClick = {
                                tick()
                                YasThemeJson.mutateSection(resolver, "navbar") { it.put("style", id) }
                            },
                            label = {
                                Text(
                                    text = label,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                )
                            },
                        )
                    }
                }

                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.35f))

                // 2. Direct Inline Geometry & Optics (zero cards, live 60Hz feedback on real bottom pill!)
                Text(
                    "PILL GEOMETRY & OPTICS",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = cs.primary,
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Width", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text("${"%.0f".format(curLen)} dp", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium, color = cs.primary)
                    }
                    Slider(
                        value = curLen,
                        onValueChange = { f ->
                            YasThemeJson.mutateSection(resolver, "navbar") { it.put("pillLengthDp", f.toDouble()) }
                        },
                        valueRange = 24f..240f,
                    )

                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Thickness", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text("${"%.1f".format(curThick)} dp", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium, color = cs.primary)
                    }
                    Slider(
                        value = curThick,
                        onValueChange = { f ->
                            YasThemeJson.mutateSection(resolver, "navbar") { it.put("pillThicknessDp", f.toDouble()) }
                        },
                        valueRange = 1.5f..10f,
                    )

                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Bottom Elevation", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text("${"%.0f".format(curBottom)} dp", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium, color = cs.primary)
                    }
                    Slider(
                        value = curBottom,
                        onValueChange = { f ->
                            YasThemeJson.mutateSection(resolver, "navbar") { it.put("bottomOffsetDp", f.toDouble()) }
                        },
                        valueRange = 2f..20f,
                    )

                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Corner Radius", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text(
                            if (savedCorner < 0f) "Auto" else "${"%.1f".format(savedCorner)} dp",
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.labelMedium,
                            color = cs.primary,
                        )
                    }
                    Slider(
                        value = if (savedCorner < 0f) 5f else savedCorner.coerceIn(0f, 10f),
                        onValueChange = { f ->
                            YasThemeJson.mutateSection(resolver, "navbar") { it.put("cornerRadiusDp", f.toDouble()) }
                        },
                        valueRange = 0f..10f,
                    )

                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Opacity", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text("$savedOpacity%", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium, color = cs.primary)
                    }
                    Slider(
                        value = savedOpacity.toFloat(),
                        onValueChange = { f ->
                            YasThemeJson.mutateSection(resolver, "navbar") {
                                it.put("pillOpacity", f.roundToInt().coerceIn(0, 100))
                            }
                        },
                        valueRange = 0f..100f,
                    )
                }

                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.35f))

                // 3. Direct Live Keyboard & IME Space Tester (inline, no card box)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "KEYBOARD & IME SPACE",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = cs.primary,
                        modifier = Modifier.weight(1f),
                    )
                    FilledTonalButton(
                        onClick = {
                            focusRequester.requestFocus()
                            keyboard?.show()
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    ) {
                        Icon(Icons.Rounded.Keyboard, null, Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Test Keyboard", fontSize = 12.sp)
                    }
                    FilledTonalIconButton(
                        onClick = { keyboard?.hide() },
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(Icons.Rounded.KeyboardHide, "Hide keyboard", Modifier.size(17.dp))
                    }
                }

                Box(
                    modifier =
                        Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(cs.surfaceContainerLow)
                            .border(1.dp, cs.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    BasicTextField(
                        value = sampleText,
                        onValueChange = { sampleText = it },
                        textStyle = TextStyle(
                            color = cs.onSurface,
                            fontSize = 15.sp,
                            fontFamily = FontFamily.Default,
                        ),
                        cursorBrush = SolidColor(cs.primary),
                        modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                    )
                }

                StudioSwitchRow(
                    title = "Hide IME Bottom Space & Arrow",
                    subtitle = if (hideImeSpace) "Hidden live in real time — keep keyboard open to see" else "Standard IME bottom bar active",
                    checked = hideImeSpace,
                    onCheckedChange = { v ->
                        tick()
                        YasThemeJson.mutateSection(resolver, "navbar") { it.put("hideImeSpace", v) }
                    },
                )
                StudioSwitchRow(
                    title = "Keyboard Switcher Button",
                    subtitle = "Show input method selector icon in IME bar",
                    checked = imeSwitcher,
                    onCheckedChange = { v ->
                        tick()
                        imeSwitcher = v
                        runCatching {
                            Settings.Secure.putInt(resolver, "ime_switcher_button_in_navbar_enabled", if (v) 1 else 0)
                        }
                    },
                )

                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.35f))

                // 4. Unified System Gesture Bar Controls
                Text(
                    "GESTURE BAR & SENSITIVITY",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = cs.primary,
                )
                StudioSwitchRow(
                    title = "Hide Gesture Navigation Pill",
                    subtitle = if (localHideNavHint) "System gesture pill hidden" else "Live gesture pill visible at bottom",
                    checked = localHideNavHint,
                    onCheckedChange = { hide ->
                        tick()
                        localHideNavHint = hide
                        runCatching {
                            Settings.System.putInt(resolver, "navigation_bar_hint", if (hide) 0 else 1)
                        }
                    },
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Back Gesture Edge Width", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text("${(backSensitivity * 100).roundToInt()}%", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium, color = cs.primary)
                    }
                    Slider(
                        value = backSensitivity,
                        onValueChange = { v ->
                            backSensitivity = v
                            runCatching {
                                Settings.Secure.putFloat(resolver, "back_gesture_inset_scale_left", v)
                                Settings.Secure.putFloat(resolver, "back_gesture_inset_scale_right", v)
                            }
                        },
                        valueRange = 0.5f..2.0f,
                    )
                }
                Spacer(Modifier.height(6.dp))
            }

            // Pinned Slim Direct 2D Gesture Pad directly above the REAL OS Navigation Bar (ZERO duplicate pill!)
            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.35f))
            Row(
                modifier =
                    Modifier.fillMaxWidth()
                        .background(if (isDraggingPad) cs.primaryContainer.copy(alpha = 0.22f) else cs.surfaceContainerLowest)
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier =
                        Modifier.weight(1f)
                            .height(50.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(cs.surfaceContainerHigh.copy(alpha = 0.7f))
                            .border(
                                width = if (isDraggingPad) 1.5.dp else 1.dp,
                                color = if (isDraggingPad) cs.primary else cs.outlineVariant.copy(alpha = 0.5f),
                                shape = RoundedCornerShape(16.dp),
                            )
                            .pointerInput(Unit) {
                                var startW = 108f
                                var startH = 4f
                                var startB = 10f
                                var accX = 0f
                                var accY = 0f
                                var lastPushMs = 0L
                                detectDragGestures(
                                    onDragStart = {
                                        startW = latestLen
                                        startH = latestThick
                                        startB = latestBottom
                                        accX = 0f
                                        accY = 0f
                                        lastPushMs = 0L
                                        isDraggingPad = true
                                        padThumbNorm = Offset.Zero
                                        view.performHapticFeedback(HapticFeedbackConstants.GESTURE_START)
                                    },
                                    onDragEnd = {
                                        val fw = dragLen ?: startW
                                        val fh = dragThick ?: startH
                                        val fb = dragBottom ?: startB
                                        YasThemeJson.mutateSection(resolver, "navbar") {
                                            it.put("pillLengthDp", fw.toDouble())
                                            it.put("pillThicknessDp", fh.toDouble())
                                            it.put("bottomOffsetDp", fb.toDouble())
                                        }
                                        dragLen = null
                                        dragThick = null
                                        dragBottom = null
                                        isDraggingPad = false
                                        padThumbNorm = Offset.Zero
                                        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                                    },
                                    onDragCancel = {
                                        dragLen = null
                                        dragThick = null
                                        dragBottom = null
                                        isDraggingPad = false
                                        padThumbNorm = Offset.Zero
                                    },
                                    onDrag = { change, amt ->
                                        change.consume()
                                        accX += amt.x
                                        accY += amt.y
                                        val d = density.density.coerceAtLeast(1f)
                                        val nextW = (startW + (accX / d) * 1.4f).coerceIn(24f, 240f)
                                        dragLen = nextW
                                        padThumbNorm = Offset(
                                            x = (accX / (100f * d)).coerceIn(-1f, 1f),
                                            y = (accY / (42f * d)).coerceIn(-1f, 1f),
                                        )
                                        val nowMs = android.os.SystemClock.uptimeMillis()
                                        val shouldPush = (nowMs - lastPushMs) >= 18L
                                        if (latestVertMode) {
                                            val nextB = (startB - (accY / d) * 0.45f).coerceIn(2f, 20f)
                                            dragBottom = nextB
                                            if (shouldPush) {
                                                lastPushMs = nowMs
                                                YasThemeJson.mutateSection(resolver, "navbar") {
                                                    it.put("pillLengthDp", nextW.toDouble())
                                                    it.put("bottomOffsetDp", nextB.toDouble())
                                                }
                                            }
                                        } else {
                                            val nextH = (startH - (accY / d) * 0.14f).coerceIn(1.5f, 10f)
                                            dragThick = nextH
                                            if (shouldPush) {
                                                lastPushMs = nowMs
                                                YasThemeJson.mutateSection(resolver, "navbar") {
                                                    it.put("pillLengthDp", nextW.toDouble())
                                                    it.put("pillThicknessDp", nextH.toDouble())
                                                }
                                            }
                                        }
                                    },
                                )
                            },
                    contentAlignment = Alignment.Center,
                ) {
                    val primaryColor = cs.primary
                    Canvas(Modifier.fillMaxSize()) {
                        val cx = size.width * 0.5f + padThumbNorm.x * (size.width * 0.34f)
                        val cy = size.height * 0.5f + padThumbNorm.y * (size.height * 0.24f)
                        if (isDraggingPad) {
                            drawCircle(primaryColor.copy(alpha = 0.22f), 14.dp.toPx(), Offset(cx, cy))
                            drawCircle(primaryColor, 4.5.dp.toPx(), Offset(cx, cy))
                        }
                    }
                    Text(
                        text = if (localHideNavHint) "Pill hidden"
                        else "Drag ↔ ${"%.0f".format(curLen)}dp · ↕ ${if (verticalDragControlsElevation) "Y ${"%.0f".format(curBottom)}dp" else "${"%.1f".format(curThick)}dp"}  ↓",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = if (isDraggingPad) cs.primary else cs.onSurfaceVariant,
                    )
                }
                FilterChip(
                    selected = verticalDragControlsElevation,
                    onClick = {
                        tick()
                        verticalDragControlsElevation = !verticalDragControlsElevation
                    },
                    label = {
                        Text(
                            if (verticalDragControlsElevation) "↕ Y" else "↕ H",
                            fontSize = 11.sp,
                        )
                    },
                )
            }
        }
    }
}

/**
 * Unified Navigation Bar Studio Inspector — ALL navbar, gesture, pill style, 2D geometry, and IME settings in one place!
 */
@Composable
fun StudioNavbarImeControls(prefs: PrefSnapshot) {
    val context = LocalContext.current
    val resolver = context.contentResolver
    val view = LocalView.current
    val rawTheme = prefs[Prefs.theme]
    val nav = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "navbar") }

    val curStyle = nav.optString("style", "stock")
    val pillLen = nav.optDouble("pillLengthDp", 108.0).toFloat().coerceIn(24f, 240f)
    val pillThick = nav.optDouble("pillThicknessDp", 4.0).toFloat().coerceIn(1.5f, 10f)
    val bottomOff = nav.optDouble("bottomOffsetDp", 10.0).toFloat().coerceIn(2f, 20f)
    val cornerRad = nav.optDouble("cornerRadiusDp", -1.0).toFloat()
    val pillOpacity = nav.optInt("pillOpacity", 85).coerceIn(0, 100)

    var hideNavHint by remember {
        mutableStateOf(
            runCatching { Settings.System.getInt(resolver, "navigation_bar_hint", 1) == 0 }.getOrDefault(false)
        )
    }
    var imeSwitcher by remember {
        mutableStateOf(
            runCatching { Settings.Secure.getInt(resolver, "ime_switcher_button_in_navbar_enabled", 1) == 1 }
                .getOrDefault(true)
        )
    }
    var backSensitivity by remember {
        mutableFloatStateOf(
            runCatching { Settings.Secure.getFloat(resolver, "back_gesture_inset_scale_left", 1.0f) }
                .getOrDefault(1.0f)
                .coerceIn(0.5f, 2.0f)
        )
    }

    fun tick() = view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 1. 6 Real Pill Styles
        StudioCard("Navigation Pill Style") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(NAVBAR_PILL_STYLES, key = { it.first }) { (id, label) ->
                    val sel = curStyle == id
                    val cs = MaterialTheme.colorScheme
                    Surface(
                        modifier = Modifier
                            .width(96.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                tick()
                                YasThemeJson.mutateSection(resolver, "navbar") { it.put("style", id) }
                            },
                        shape = RoundedCornerShape(16.dp),
                        color = if (sel) cs.primaryContainer.copy(alpha = 0.65f) else cs.surfaceContainerHighest,
                        border = BorderStroke(if (sel) 2.dp else 1.dp, if (sel) cs.primary else Color.Transparent),
                    ) {
                        Column(
                            modifier = Modifier.padding(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Canvas(Modifier.fillMaxWidth().height(22.dp)) {
                                drawNavPillStyle(
                                    style = id,
                                    widthPx = size.width * 0.68f,
                                    heightPx = 4.dp.toPx(),
                                    bottomOffsetPx = 9.dp.toPx(),
                                    cornerRadiusPx = -1f,
                                    alpha = 0.95f,
                                    baseColor = if (sel) cs.onPrimaryContainer else cs.onSurface,
                                )
                            }
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        // 2. Continuous Dynamic Geometry (Width, Thickness, Elevation, Corner Radius, Opacity)
        StudioCard("Dynamic Geometry & Optics") {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Width", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text("${"%.0f".format(pillLen)} dp", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium)
            }
            Slider(
                value = pillLen,
                onValueChange = { f -> YasThemeJson.mutateSection(resolver, "navbar") { it.put("pillLengthDp", f.toDouble()) } },
                valueRange = 24f..240f,
            )

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Thickness", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text("${"%.1f".format(pillThick)} dp", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium)
            }
            Slider(
                value = pillThick,
                onValueChange = { f -> YasThemeJson.mutateSection(resolver, "navbar") { it.put("pillThicknessDp", f.toDouble()) } },
                valueRange = 1.5f..10f,
            )

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Bottom Elevation", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text("${"%.0f".format(bottomOff)} dp", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium)
            }
            Slider(
                value = bottomOff,
                onValueChange = { f -> YasThemeJson.mutateSection(resolver, "navbar") { it.put("bottomOffsetDp", f.toDouble()) } },
                valueRange = 2f..20f,
            )

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Corner Radius", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text(
                    if (cornerRad < 0f) "Auto (Full)" else "${"%.1f".format(cornerRad)} dp",
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            Slider(
                value = if (cornerRad < 0f) 5f else cornerRad.coerceIn(0f, 10f),
                onValueChange = { f -> YasThemeJson.mutateSection(resolver, "navbar") { it.put("cornerRadiusDp", f.toDouble()) } },
                valueRange = 0f..10f,
            )

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Opacity", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text("$pillOpacity%", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium)
            }
            Slider(
                value = pillOpacity.toFloat(),
                onValueChange = { f ->
                    YasThemeJson.mutateSection(resolver, "navbar") { it.put("pillOpacity", f.roundToInt().coerceIn(0, 100)) }
                },
                valueRange = 0f..100f,
            )

            TextButton(
                onClick = {
                    tick()
                    YasThemeJson.mutateSection(resolver, "navbar") {
                        it.put("style", "stock")
                        it.put("pillLengthDp", 108.0)
                        it.put("pillThicknessDp", 4.0)
                        it.put("bottomOffsetDp", 10.0)
                        it.put("cornerRadiusDp", -1.0)
                        it.put("pillOpacity", 85)
                    }
                },
                modifier = Modifier.align(Alignment.End),
            ) {
                Icon(Icons.Rounded.RestartAlt, null, Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Reset Pill Geometry")
            }
        }

        // 3. Unified System Navbar, Gesture Bar & IME Settings
        StudioCard("System Navbar & IME Behavior") {
            StudioSwitchRow(
                title = "Hide Gesture Pill (Immersive)",
                subtitle = "Hides the bottom navigation indicator bar system-wide",
                checked = hideNavHint,
                onCheckedChange = { hide ->
                    tick()
                    hideNavHint = hide
                    runCatching { Settings.System.putInt(resolver, "navigation_bar_hint", if (hide) 0 else 1) }
                },
            )
            StudioSwitchRow(
                title = "Hide IME Bottom Space & Arrow",
                subtitle = "Applies live immediately — removes keyboard chin & dismiss arrow",
                checked = nav.optBoolean("hideImeSpace", false),
                onCheckedChange = { v ->
                    tick()
                    YasThemeJson.mutateSection(resolver, "navbar") { it.put("hideImeSpace", v) }
                },
            )
            StudioSwitchRow(
                title = "Keyboard Switcher Button",
                subtitle = "Show input method selector icon in IME navigation bar",
                checked = imeSwitcher,
                onCheckedChange = { v ->
                    tick()
                    imeSwitcher = v
                    runCatching {
                        Settings.Secure.putInt(resolver, "ime_switcher_button_in_navbar_enabled", if (v) 1 else 0)
                    }
                },
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Back Gesture Edge Width", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text("${(backSensitivity * 100).roundToInt()}%", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium)
            }
            Slider(
                value = backSensitivity,
                onValueChange = { v ->
                    backSensitivity = v
                    runCatching {
                        Settings.Secure.putFloat(resolver, "back_gesture_inset_scale_left", v)
                        Settings.Secure.putFloat(resolver, "back_gesture_inset_scale_right", v)
                    }
                },
                valueRange = 0.5f..2.0f,
            )
        }
    }
}

/**
 * 100% Full-Screen Fonts & Emoji Live Canvas:
 * - Compact live Font Scale bar (XS..XXL + stepper + slider)
 * - Full Searchable Android Emoji Browser (500+ named emojis across all categories + skin tones + ZWJ + Unicode 15–17)
 * - Complete Unicode Symbols & Global Scripts Inspector rendered with the REAL active `Typeface`!
 */
@Composable
fun FontsEmojiLiveCanvas(
    prefs: PrefSnapshot,
    modifier: Modifier = Modifier,
    fullScreen: Boolean = true,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val rawTheme = prefs[Prefs.theme]
    val fonts = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "fonts") }
    val emoji = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "emoji") }

    val fontPack = fonts.optString("pack", "aosp")
    val fontPath = fonts.optString("customPath", "")
    val emojiPack = emoji.optString("pack", "noto")
    val emojiPath = emoji.optString("customPath", "")

    val uiTypeface =
        remember(fontPack, fontPath, fonts.optLong("revision", 0L)) {
            EmojiFontApplier.loadTypeface(context, fontPack, fontPath, isEmoji = false)
        }
    val emojiTypeface =
        remember(emojiPack, emojiPath, emoji.optLong("revision", 0L)) {
            EmojiFontApplier.loadTypeface(context, emojiPack, emojiPath, isEmoji = true)
        }

    var liveScale by remember { mutableFloatStateOf(EmojiFontApplier.readFontScale(context)) }
    val uiFamily = remember(uiTypeface) { FontFamily(uiTypeface) }
    val colors = MaterialTheme.colorScheme

    fun applyScale(next: Float) {
        val clamped = ((next * 20f).roundToInt() / 20f).coerceIn(0.85f, 1.50f)
        if (abs(clamped - liveScale) > 0.005f) {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            liveScale = clamped
            EmojiFontApplier.writeFontScale(context, clamped)
        }
    }

    val currentPresetLabel =
        FONT_SIZE_PRESETS.minByOrNull { abs(it.second - liveScale) }?.first ?: "M"

    Surface(
        modifier = modifier.fillMaxSize(),
        color = colors.surface,
        contentColor = colors.onSurface,
    ) {
        Column(
            modifier =
                Modifier.fillMaxSize()
                    .then(if (fullScreen) Modifier.statusBarsPadding().padding(top = 60.dp) else Modifier)
                    .padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 78.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Compact Live Typography & Scale Card
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = colors.surfaceContainerHigh,
                contentColor = colors.onSurface,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Aa 09:24 · ${fontPack.uppercase()} / ${emojiPack.uppercase()}",
                            fontSize = (15f * liveScale.coerceIn(0.85f, 1.25f)).sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = uiFamily,
                            maxLines = 1,
                        )
                        Text(
                            "$currentPresetLabel · ${(liveScale * 100).roundToInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = FontFamily.Monospace,
                            color = colors.primary,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FilledTonalIconButton(
                            onClick = { applyScale(liveScale - 0.05f) },
                            modifier = Modifier.size(30.dp),
                        ) {
                            Icon(Icons.Rounded.Remove, "Smaller", Modifier.size(16.dp))
                        }
                        Slider(
                            value = liveScale,
                            onValueChange = { s ->
                                liveScale = s
                                EmojiFontApplier.writeFontScale(context, s)
                            },
                            valueRange = 0.85f..1.50f,
                            modifier = Modifier.weight(1f),
                        )
                        FilledTonalIconButton(
                            onClick = { applyScale(liveScale + 0.05f) },
                            modifier = Modifier.size(30.dp),
                        ) {
                            Icon(Icons.Rounded.Add, "Larger", Modifier.size(16.dp))
                        }
                    }
                }
            }

            // Full Searchable Android Emoji & Complete Unicode Symbols Explorer!
            EmojiSymbolExplorer(
                uiTypeface = uiTypeface,
                emojiTypeface = emojiTypeface,
                fontScale = liveScale,
                modifier = Modifier.fillMaxWidth().weight(1f),
            )
        }
    }
}

/**
 * Fonts & Emoji Studio Inspector Sheet:
 * - Properly invokes `FontManager` even when switching back to built-in Noto/Default or re-applying installed packs
 * - Renders every `PackTile` sample glyph using that pack's REAL loaded `Typeface`!
 */
@Composable
fun StudioFontsEmojiControls(prefs: PrefSnapshot) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val rawTheme = prefs[Prefs.theme]
    val fonts = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "fonts") }
    val emoji = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "emoji") }

    var pendingFontSlot by remember { mutableStateOf("custom") }
    var pendingEmojiSlot by remember { mutableStateOf("custom") }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var downloadingPack by remember { mutableStateOf<String?>(null) }
    var downloadPct by remember { mutableIntStateOf(0) }
    var refreshKey by remember { mutableIntStateOf(0) }

    fun tick() = view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)

    val fontPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri == null) return@rememberLauncherForActivityResult
            scope.launch {
                val out = withContext(Dispatchers.IO) {
                    EmojiFontApplier.importAndApply(context, uri, pendingFontSlot, isEmoji = false)
                }
                statusMsg = out.message
                refreshKey++
            }
        }

    val emojiPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri == null) return@rememberLauncherForActivityResult
            scope.launch {
                val out = withContext(Dispatchers.IO) {
                    EmojiFontApplier.importAndApply(context, uri, pendingEmojiSlot, isEmoji = true)
                }
                statusMsg = out.message
                refreshKey++
            }
        }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        downloadingPack?.let { packName ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Downloading $packName · $downloadPct%", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    LinearProgressIndicator(progress = { (downloadPct / 100f).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                }
            }
        }

        statusMsg?.let { msg ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(msg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
            }
        }

        StudioCard("Color Emoji Packs (1-Tap Download · System-Wide)") {
            val activeEmoji = emoji.optString("pack", "noto")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(EmojiFontApplier.ONLINE_EMOJI_CATALOG, key = { it.id }) { entry ->
                    val installedFile = remember(entry.id, refreshKey) {
                        EmojiFontApplier.installedPackFile(context, entry.id, true)
                    }
                    val tileTypeface = remember(entry.id, installedFile?.lastModified()) {
                        installedFile?.let { runCatching { Typeface.createFromFile(it) }.getOrNull() }
                    }
                    val isBuiltIn = entry.id == "noto"
                    val isActive = activeEmoji == entry.id
                    val isBusy = downloadingPack == entry.label
                    PackTile(
                        title = entry.label,
                        sample = "😀",
                        sampleTypeface = tileTypeface,
                        badge = when {
                            isBusy -> "$downloadPct%"
                            isActive -> "Active"
                            isBuiltIn || installedFile != null -> "Ready"
                            else -> "Get · ${entry.version}"
                        },
                        showDownloadIcon = !isBuiltIn && installedFile == null && !isBusy,
                        selected = isActive,
                        onClick = {
                            if (downloadingPack != null) return@PackTile
                            tick()
                            if (isBuiltIn) {
                                scope.launch {
                                    val out = withContext(Dispatchers.IO) {
                                        EmojiFontApplier.resetToSystemDefault(context, isEmoji = true)
                                    }
                                    statusMsg = out.message
                                    refreshKey++
                                }
                            } else if (installedFile != null) {
                                scope.launch {
                                    val out = withContext(Dispatchers.IO) {
                                        EmojiFontApplier.applyInstalledPack(context, entry.id, installedFile, isEmoji = true)
                                    }
                                    statusMsg = out.message
                                    refreshKey++
                                }
                            } else {
                                downloadingPack = entry.label
                                downloadPct = 0
                                statusMsg = null
                                scope.launch {
                                    val out = withContext(Dispatchers.IO) {
                                        EmojiFontApplier.downloadAndApplyEmojiPack(context, entry) { pct ->
                                            downloadPct = pct
                                        }
                                    }
                                    downloadingPack = null
                                    statusMsg = out.message
                                    refreshKey++
                                }
                            }
                        },
                    )
                }
            }
            Button(
                onClick = {
                    pendingEmojiSlot = "custom"
                    emojiPicker.launch(arrayOf("font/ttf", "application/zip", "application/octet-stream"))
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.FileUpload, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Import Custom Emoji (.ttf / .zip)")
            }
        }

        StudioCard("System Font Pack") {
            val activeFont = fonts.optString("pack", "aosp")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(FONT_PACK_SLOTS, key = { it.first }) { (id, label) ->
                    val installedFile = remember(id, refreshKey) { EmojiFontApplier.installedPackFile(context, id, false) }
                    val tileTypeface = remember(id, installedFile?.lastModified()) {
                        installedFile?.let { runCatching { Typeface.createFromFile(it) }.getOrNull() }
                    }
                    val isBuiltIn = id == "aosp"
                    val isActive = activeFont == id
                    PackTile(
                        title = label,
                        sample = "Aa",
                        sampleTypeface = tileTypeface,
                        badge = when {
                            isActive -> "Active"
                            isBuiltIn || installedFile != null -> "Ready"
                            else -> "Import"
                        },
                        showDownloadIcon = false,
                        selected = isActive,
                        onClick = {
                            tick()
                            if (isBuiltIn) {
                                scope.launch {
                                    val out = withContext(Dispatchers.IO) {
                                        EmojiFontApplier.resetToSystemDefault(context, isEmoji = false)
                                    }
                                    statusMsg = out.message
                                    refreshKey++
                                }
                            } else if (installedFile != null) {
                                scope.launch {
                                    val out = withContext(Dispatchers.IO) {
                                        EmojiFontApplier.applyInstalledPack(context, id, installedFile, isEmoji = false)
                                    }
                                    statusMsg = out.message
                                    refreshKey++
                                }
                            } else {
                                pendingFontSlot = id
                                fontPicker.launch(arrayOf("font/ttf", "font/otf", "application/zip", "application/octet-stream"))
                            }
                        },
                    )
                }
            }
            FilledTonalButton(
                onClick = {
                    pendingFontSlot = "custom"
                    fontPicker.launch(arrayOf("font/ttf", "font/otf", "application/zip", "application/octet-stream"))
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.FileUpload, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Import Font (.ttf / .otf / .zip)")
            }
        }
    }
}

@Composable
private fun PackTile(
    title: String,
    sample: String,
    sampleTypeface: Typeface?,
    badge: String,
    showDownloadIcon: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val family = remember(sampleTypeface) { sampleTypeface?.let { FontFamily(it) } ?: FontFamily.Default }
    Column(
        modifier =
            Modifier.width(92.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(
                    if (selected) colors.primaryContainer.copy(alpha = 0.58f)
                    else colors.surfaceContainerHighest.copy(alpha = 0.72f)
                )
                .border(
                    2.dp,
                    if (selected) colors.primary else Color.Transparent,
                    RoundedCornerShape(18.dp),
                )
                .clickable(onClick = onClick)
                .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(sample, fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = family)
        Text(title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            if (showDownloadIcon) {
                Icon(Icons.Rounded.CloudDownload, null, Modifier.size(11.dp), tint = colors.primary)
            }
            Text(
                badge,
                fontSize = 10.sp,
                color = if (selected || showDownloadIcon) colors.primary else colors.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}
