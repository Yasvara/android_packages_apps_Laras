/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.yasvara.laras.ui.preview

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import org.yasvara.laras.R
import org.yasvara.laras.catalog.Element
import org.yasvara.laras.catalog.Prefs
import org.yasvara.laras.catalog.Surface
import org.yasvara.laras.data.ChoiceOption
import org.yasvara.laras.data.PrefSnapshot
import org.yasvara.laras.data.theme.YasThemeJson
import org.yasvara.laras.ui.studio.EffectsStageMode
import org.yasvara.laras.ui.studio.FontsEmojiLiveCanvas
import org.yasvara.laras.ui.studio.KacaGlassLiveCanvas
import org.yasvara.laras.ui.studio.KacaPresetParams
import org.yasvara.laras.ui.studio.NavbarImeLiveCanvas
import org.yasvara.laras.ui.studio.SystemEffectsLiveCanvas

/**
 * Which of the lock screen's two looks the canvas shows. It changes only the preview, never a
 * setting: the real lock screen picks its look from whether notifications are waiting.
 */
enum class LockView(override val value: Int, override val label: Int) : ChoiceOption {
    NOTIFICATIONS(0, R.string.lock_view_notifications),
    CLEAR(1, R.string.lock_view_clear),
}

/**
 * The live canvas for [surface]. Every surface renders REAL hardware output — zero fake mockups:
 * - `LOCK_SCREEN` & `ALWAYS_ON` -> Real SystemUI `KeyguardPreviewRenderer` surface
 * - `GLASS_BLUR` -> Real GPU AGSL `RuntimeShader` + `RenderEffect` Kaca Liquid Glass
 * - `SHADE` -> Real SystemUI status bar + real GPU-blurred interactive QS shade
 * - `SCREEN_TRANSITIONS` -> Real 120 Hz OpenGL ES 2.0 `ColorFade` shader on live wallpaper
 * - `BOOT_LIVEBOOT` -> Real `bootanimation.zip` decoder (`dynamic_colors` + `trim.txt`) & real `logcat`/`dmesg` console
 */
@Composable
fun SurfaceCanvas(
    surface: Surface,
    prefs: PrefSnapshot,
    device: DeviceState,
    lockView: LockView,
    focus: Element?,
    onSelect: (Element?) -> Unit,
    modifier: Modifier = Modifier,
    fullScreen: Boolean = false,
    notifOffsetXDp: Float = 0f,
    notifOffsetYDp: Float = 0f,
    notifScale: Float = 1f,
    notifRotationDeg: Float = 0f,
    hideNotificationsLayer: Boolean = false,
    onTapUdfps: (() -> Unit)? = null,
    onNotifBoundsPx: ((android.graphics.Rect?) -> Unit)? = null,
    effectsStageMode: EffectsStageMode = EffectsStageMode.AOD,
    onEffectsStageMode: (EffectsStageMode) -> Unit = {},
) {
    when (surface) {
        Surface.LOCK_SCREEN, Surface.ALWAYS_ON ->
            LockPreview(
                prefs = prefs,
                device = device,
                view = if (surface == Surface.ALWAYS_ON) LockView.CLEAR else lockView,
                selected = focus,
                onSelect = onSelect,
                modifier = modifier,
                fullScreen = fullScreen,
                notifOffsetXDp = notifOffsetXDp,
                notifOffsetYDp = notifOffsetYDp,
                notifScale = notifScale,
                notifRotationDeg = notifRotationDeg,
                hideNotificationsLayer = hideNotificationsLayer || surface == Surface.ALWAYS_ON,
                onTapUdfps = onTapUdfps,
                onNotifBoundsPx = onNotifBoundsPx,
            )
        Surface.HOME_SCREEN ->
            HomePreview(prefs, device, onSelect, modifier, fullScreen = fullScreen)
        Surface.SHADE ->
            ShadePreview(
                device = device,
                focus = focus,
                onSelect = onSelect,
                modifier = modifier,
                samplesKey = prefs[Prefs.batteryPercent],
                prefs = prefs,
                fullScreen = fullScreen,
            )
        Surface.GLASS_BLUR -> {
            val blur = remember(prefs[Prefs.theme]) { YasThemeJson.readSection(prefs[Prefs.theme], "blur") }
            val backdropId = blur.optInt("backdrop", KacaPresetParams.ARCH_CRYSTAL_FROST)
            val surfaceId = blur.optInt("surface", KacaPresetParams.ARCH_LIQUID_GLASS_REGULAR)
            val customCsv = blur.optString("custom", "")
            KacaGlassLiveCanvas(
                wallpaper = device.wallpaper,
                backdropId = backdropId,
                surfaceId = surfaceId,
                customCsv = customCsv,
                modifier = modifier,
            )
        }
        Surface.NAVBAR_IME ->
            NavbarImeLiveCanvas(prefs, modifier, fullScreen = fullScreen)
        Surface.FONTS_EMOJI ->
            FontsEmojiLiveCanvas(prefs, modifier, fullScreen = fullScreen)
        Surface.SCREEN_TRANSITIONS ->
            SystemEffectsLiveCanvas(
                prefs = prefs,
                device = device,
                stageMode = EffectsStageMode.MORPH,
                modifier = modifier,
                fullScreen = fullScreen,
            )
        Surface.BOOT_LIVEBOOT ->
            SystemEffectsLiveCanvas(
                prefs = prefs,
                device = device,
                stageMode = EffectsStageMode.BOOT,
                modifier = modifier,
                fullScreen = fullScreen,
            )
        Surface.CHARGING_EFFECTS ->
            SystemEffectsLiveCanvas(
                prefs = prefs,
                device = device,
                stageMode = EffectsStageMode.CHARGER,
                modifier = modifier,
                fullScreen = fullScreen,
            )
        Surface.SYSTEM_SOUNDS ->
            SystemEffectsLiveCanvas(
                prefs = prefs,
                device = device,
                stageMode = EffectsStageMode.SOUNDS,
                modifier = modifier,
                fullScreen = fullScreen,
            )
    }
}
