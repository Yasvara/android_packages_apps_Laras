/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package org.yasvara.laras.ui.preview

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.util.Log
import android.view.SurfaceControlViewHost.SurfacePackage
import android.view.SurfaceView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SignalCellular4Bar
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.os.bundleOf
import com.android.internal.policy.SystemBarUtils
import kotlin.concurrent.thread
import kotlinx.coroutines.delay
import org.yasvara.laras.R
import org.yasvara.laras.catalog.Element
import org.yasvara.laras.catalog.Prefs
import org.yasvara.laras.catalog.SampleKind
import org.yasvara.laras.data.PrefSnapshot
import org.yasvara.laras.data.theme.YasThemeJson
import org.yasvara.laras.ui.studio.kacaLiveGlass
import org.yasvara.laras.ui.components.icon

/**
 * A session with SystemUI's status bar preview: SystemUI builds its real home
 * status bar into a surface Laras embeds, so the canvas shows the status bar SystemUI would.
 * On a SystemUI without the renderer, [available] turns false and the canvas says so.
 */
class StatusBarRenderer(context: Context, private val samples: StatusBarSamples?) : BarSession {
    private val context = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private var surfacePackage: SurfacePackage? = null
    private var callback: Messenger? = null
    private var simulated: Bundle? = null
    private var host: SurfaceView? = null
    private var requested = false
    private var closed = false
    private var protocol = 0

    override var available by mutableStateOf(true)
        private set

    /** Where the status bar's parts are drawn, by name (`clock`, `battery`), in pixels. */
    override var parts by mutableStateOf<Map<String, Rect>>(emptyMap())
        private set

    private val receiver = Messenger(
        Handler(Looper.getMainLooper()) { message ->
            when (message.what) {
                MESSAGE_YAS_BOUNDS -> message.data.getBundle(KEY_YAS_BOUNDS)?.let { bundle ->
                    parts = bundle.keySet().mapNotNull { key ->
                        getParcelableCompat(bundle, key, Rect::class.java)?.let { key to it }
                    }.toMap()
                }
                MESSAGE_YAS_SAMPLE_RESULT -> {
                    val data = message.data
                    val kind = data.getString(KEY_KIND)
                    val value = data.getString(KEY_VALUE)
                    val bitmap = getParcelableCompat(data, KEY_BITMAP, Bitmap::class.java)
                    if (kind != null && value != null && bitmap != null) samples?.put(kind, value, bitmap)
                }
            }
            true
        }
    )

    override fun attach(view: SurfaceView) {
        host = view
        val rendered = surfacePackage
        if (rendered != null) view.setChildSurfacePackage(SurfacePackage(rendered)) else request(view)
    }

    /** Shows [sim] on the canvas instead of the phone's own state; never saved. */
    fun simulate(sim: PreviewSim) {
        val draft = bundleOf(KEY_SIM to sim.toJson())
        simulated = draft
        send(MESSAGE_YAS_DRAFT, draft)
    }

    /**
     * Asks SystemUI to draw every option of [kinds] in the canvas's current state, for the
     * pickers ([StatusBarSamples]). Older SystemUI builds cannot, and are not asked.
     */
    fun requestSamples(kinds: Collection<SampleKind>) {
        if (samples == null) return
        if (protocol < PROTOCOL_SAMPLES) {
            Log.i(TAG, "SystemUI preview protocol $protocol cannot draw samples")
            return
        }
        val messenger = callback ?: return
        for (kind in kinds) {
            val message = Message.obtain(null, MESSAGE_YAS_SAMPLE).also {
                it.data = bundleOf(KEY_KIND to kind.id, KEY_VALUES to kind.values.toTypedArray())
                it.replyTo = receiver
            }
            runCatching { messenger.send(message) }
                .onFailure { Log.w(TAG, "SystemUI status bar preview went away", it) }
        }
    }

    fun close() {
        closed = true
        send(MESSAGE_DESTROY)
        surfacePackage?.release()
        surfacePackage = null
        callback = null
    }

    private fun request(view: SurfaceView) {
        if (requested) return
        val token = view.hostToken ?: return
        requested = true
        val request = bundleOf(
            KEY_YAS_SURFACE to SURFACE_STATUS_BAR,
            KEY_YAS_PROTOCOL to YAS_PROTOCOL_VERSION,
            KEY_HOST_TOKEN to token,
            KEY_WIDTH to view.layoutParams.width,
            KEY_HEIGHT to view.layoutParams.height,
            KEY_DISPLAY_ID to view.display.displayId,
            KEY_HOST_CALLBACK to receiver,
        )
        thread(name = "StatusBarPreview") {
            val result = runCatching {
                context.contentResolver.call(AUTHORITY, METHOD_PREVIEW, null, request)
            }.onFailure { Log.w(TAG, "SystemUI status bar preview unavailable", it) }.getOrNull()
            main.post { deliver(result) }
        }
    }

    private fun deliver(result: Bundle?) {
        val rendered = result?.let { getParcelableCompat(it, KEY_SURFACE_PACKAGE, SurfacePackage::class.java) }
        val messenger = result?.let { getParcelableCompat(it, KEY_CALLBACK, Message::class.java) }?.replyTo
        if (closed) {
            messenger?.let { runCatching { it.send(Message.obtain(null, MESSAGE_DESTROY)) } }
            rendered?.release()
            return
        }
        surfacePackage = rendered
        callback = messenger
        protocol = result?.getInt(KEY_YAS_PROTOCOL) ?: 0
        available = rendered != null
        rendered?.let { host?.setChildSurfacePackage(SurfacePackage(it)) }
        // What was simulated before SystemUI answered, then the pickers' samples in that state.
        simulated?.let { send(MESSAGE_YAS_DRAFT, it) }
        requestSamples(SampleKind.entries)
    }

    private fun send(what: Int, data: Bundle? = null) {
        val messenger = callback ?: return
        runCatching { messenger.send(Message.obtain(null, what).also { it.data = data }) }
            .onFailure { Log.w(TAG, "SystemUI status bar preview went away", it) }
    }

    private companion object {
        const val TAG = "Laras"
        val AUTHORITY: Uri = Uri.parse("content://com.android.systemui.customization")
        const val METHOD_PREVIEW = "preview"
        const val KEY_YAS_SURFACE = "yas_surface"
        const val SURFACE_STATUS_BAR = "status_bar"
        const val KEY_YAS_PROTOCOL = "yas_protocol"
        const val YAS_PROTOCOL_VERSION = 3
        const val KEY_HOST_TOKEN = "host_token"
        const val KEY_WIDTH = "width"
        const val KEY_HEIGHT = "height"
        const val KEY_DISPLAY_ID = "display_id"
        const val KEY_HOST_CALLBACK = "host_callback"
        const val KEY_SURFACE_PACKAGE = "surface_package"
        const val KEY_CALLBACK = "callback"
        const val KEY_YAS_BOUNDS = "bounds"
        const val KEY_SIM = "sim"
        const val MESSAGE_YAS_DRAFT = 0x59410001
        const val MESSAGE_YAS_SAMPLE = 0x59410003
        const val MESSAGE_YAS_SAMPLE_RESULT = 0x59410102
        const val PROTOCOL_SAMPLES = 3
        const val KEY_KIND = "kind"
        const val KEY_VALUES = "values"
        const val KEY_VALUE = "value"
        const val KEY_BITMAP = "bitmap"
        const val MESSAGE_YAS_BOUNDS = 0x59410101
        const val MESSAGE_DESTROY = 0
    }
}

private const val SAMPLE_SETTLE_MS = 250L

/** The parts with states to try on the canvas. */
private val SIMULATED = setOf(Element.STATUS_BAR_BATTERY, Element.STATUS_BAR_ICONS)

/** The status bar's parts that can be tapped, by SystemUI's name for them. */
private val STATUS_BAR_PARTS = listOf(
    BarPart("clock", Element.STATUS_BAR_CLOCK),
    BarPart("status_icons", Element.STATUS_BAR_ICONS),
    BarPart("battery", Element.STATUS_BAR_BATTERY),
)

/**
 * The notification shade canvas: SystemUI's own status bar across the width at nearly its real
 * size, its parts named by callouts, and Quick Settings under it, which follow
 * once SystemUI renders them (roadmap). While the battery or the icons are picked, a card under
 * the bar tries their states on the canvas alone; the pickers' samples follow those states.
 */
@Composable
fun ShadePreview(
    device: DeviceState,
    focus: Element?,
    onSelect: (Element?) -> Unit,
    modifier: Modifier = Modifier,
    /** Anything besides the simulated states that changes how the options look. */
    samplesKey: Any? = null,
    prefs: PrefSnapshot? = null,
    fullScreen: Boolean = false,
) {
    val context = LocalContext.current
    val samples = LocalStatusBarSamples.current
    val renderer = remember(context, samples) { StatusBarRenderer(context, samples) }
    DisposableEffect(renderer) { onDispose { renderer.close() } }
    var sim by remember(renderer) { mutableStateOf(PreviewSim()) }
    LaunchedEffect(renderer, sim) { renderer.simulate(sim) }
    // The samples redraw once a simulated state settles, not on every step of a slider.
    val dark = isSystemInDarkTheme()
    LaunchedEffect(renderer, sim, samplesKey, dark) {
        delay(SAMPLE_SETTLE_MS)
        renderer.requestSamples(SampleKind.entries)
    }
    val barHeight = remember(context) {
        runCatching { SystemBarUtils.getStatusBarHeight(context) }.getOrElse {
            val resId = context.resources.getIdentifier("status_bar_height", "dimen", "android")
            if (resId != 0) context.resources.getDimensionPixelSize(resId)
            else (24f * context.resources.displayMetrics.density).toInt()
        }
    }
    val motion = MaterialTheme.motionScheme
    val rawTheme = prefs?.get(Prefs.theme)
    val qs = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "qs") }
    val blur = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "blur") }
    val qsStyle = qs.optString("style", "aosp")
    var shadePane by remember { mutableStateOf(QsShadeRenderer.PANE_CONTROL_CENTER) }

    val backdropArchId = remember(blur) {
        val v = blur.opt("backdrop")
        when (v) {
            is Number -> v.toInt().coerceIn(0, 8)
            is String -> org.yasvara.laras.ui.studio.KacaPresetParams.idFromName(v)
            else -> org.yasvara.laras.ui.studio.KacaPresetParams.ARCH_CRYSTAL_FROST
        }
    }
    val customCsv = blur.optString("custom", "")
    val backdropParams = remember(backdropArchId, customCsv, dark) {
        org.yasvara.laras.ui.studio.KacaPresetParams.fromId(backdropArchId, customCsv, isDark = dark)
    }
    val blurRadiusPx =
        with(androidx.compose.ui.platform.LocalDensity.current) {
            if (backdropParams.isOff) 0f else (24f * backdropParams.radiusScale).coerceIn(0f, 52f).dp.toPx()
        }
    val scrimAlpha =
        if (backdropParams.isOff) 0.70f else (backdropParams.tintAlpha + 0.16f).coerceIn(0.18f, 0.62f)

    Box(modifier.fillMaxSize()) {
        if (fullScreen) {
            // REAL SystemUI QS & Notification Engine Surface (HyperOS 4 / ColorOS 16 / AOSP + Live Notifications)
            // composited over hardware RenderEffect-blurred live wallpaper!
            QsShadeSurface(
                pane = shadePane,
                wallpaper = device.wallpaper,
                blurRadiusPx = blurRadiusPx,
                scrimAlpha = scrimAlpha,
                modifier = Modifier.fillMaxSize(),
            )
            // Compact Control Center <-> Notifications pane switcher tucked right under Top Bar
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f),
                contentColor = MaterialTheme.colorScheme.onSurface,
                shadowElevation = 4.dp,
                modifier =
                    Modifier.align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 60.dp),
            ) {
                Row(
                    modifier = Modifier.padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    val primaryLabel = if (qsStyle == "aosp") "Quick Settings" else "Control Center"
                    listOf(
                        QsShadeRenderer.PANE_CONTROL_CENTER to primaryLabel,
                        QsShadeRenderer.PANE_NOTIFICATIONS to "Notifications",
                    ).forEach { (paneId, label) ->
                        val active = shadePane == paneId
                        Box(
                            modifier =
                                Modifier.clip(CircleShape)
                                    .background(
                                        if (active) MaterialTheme.colorScheme.primaryContainer
                                        else Color.Transparent
                                    )
                                    .clickable { shadePane = paneId }
                                    .padding(horizontal = 12.dp, vertical = 5.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                fontSize = 11.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color =
                                    if (active) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                BarStage(renderer, barHeight, device, STATUS_BAR_PARTS, focus, onSelect)
                AnimatedContent(
                    targetState = focus.takeIf { renderer.available && it in SIMULATED },
                    transitionSpec = {
                        (fadeIn(motion.defaultEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec()))
                            .using(SizeTransform(clip = true) { _, _ -> motion.defaultSpatialSpec() })
                    },
                    label = "simCard",
                ) { part ->
                    val cardModifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                    when (part) {
                        Element.STATUS_BAR_BATTERY -> BatterySimCard(sim, { sim = it }, cardModifier)
                        Element.STATUS_BAR_ICONS -> IconSimCard(sim, { sim = it }, cardModifier)
                        else -> Box(Modifier.fillMaxWidth())
                    }
                }
                Box(
                    modifier =
                        Modifier.fillMaxWidth()
                            .weight(1f)
                            .padding(top = 8.dp)
                            .clip(RoundedCornerShape(24.dp))
                ) {
                    QsShadeSurface(
                        pane = shadePane,
                        wallpaper = device.wallpaper,
                        blurRadiusPx = blurRadiusPx,
                        scrimAlpha = scrimAlpha,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}
