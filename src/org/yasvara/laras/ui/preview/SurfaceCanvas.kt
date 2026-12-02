/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.yasvara.laras.ui.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import org.yasvara.laras.R
import org.yasvara.laras.catalog.Element
import org.yasvara.laras.catalog.Prefs
import org.yasvara.laras.catalog.Surface
import org.yasvara.laras.data.ChoiceOption
import org.yasvara.laras.data.PrefSnapshot
import org.yasvara.laras.ui.studio.EffectsStageMode
import org.yasvara.laras.ui.studio.FontsEmojiLiveCanvas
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
 * The live canvas for [surface]. [focus] is the element being edited, if any; tapping an
 * element reports it through [onSelect], and tapping a canvas without elements reports null.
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
    notifOffsetYDp: Float = 0f,
    onTapUdfps: (() -> Unit)? = null,
    effectsStageMode: EffectsStageMode = EffectsStageMode.AOD,
    onEffectsStageMode: (EffectsStageMode) -> Unit = {},
) {
    when (surface) {
        Surface.LOCK_SCREEN ->
            LockPreview(
                prefs = prefs,
                device = device,
                view = lockView,
                selected = focus,
                onSelect = onSelect,
                modifier = modifier,
                fullScreen = fullScreen,
                notifOffsetYDp = notifOffsetYDp,
                onTapUdfps = onTapUdfps,
            )
        Surface.HOME_SCREEN ->
            HomePreview(device, onSelect, modifier, fullScreen = fullScreen)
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
        Surface.NAVBAR_IME ->
            NavbarImeLiveCanvas(prefs, modifier, fullScreen = fullScreen)
        Surface.FONTS_EMOJI ->
            FontsEmojiLiveCanvas(prefs, modifier, fullScreen = fullScreen)
        Surface.ALWAYS_ON ->
            SystemEffectsLiveCanvas(
                prefs = prefs,
                device = device,
                stageMode = EffectsStageMode.AOD,
                modifier = modifier,
                fullScreen = fullScreen,
            )
        Surface.UDFPS_BIOMETRICS ->
            SystemEffectsLiveCanvas(
                prefs = prefs,
                device = device,
                stageMode = EffectsStageMode.UDFPS,
                modifier = modifier,
                fullScreen = fullScreen,
            )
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
