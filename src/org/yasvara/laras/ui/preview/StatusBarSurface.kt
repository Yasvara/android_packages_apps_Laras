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
                        bundle.getParcelable(key, Rect::class.java)?.let { key to it }
                    }.toMap()
                }
                MESSAGE_YAS_SAMPLE_RESULT -> {
                    val data = message.data
                    val kind = data.getString(KEY_KIND)
                    val value = data.getString(KEY_VALUE)
                    val bitmap = data.getParcelable(KEY_BITMAP, Bitmap::class.java)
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
        val rendered = result?.getParcelable(KEY_SURFACE_PACKAGE, SurfacePackage::class.java)
        val messenger = result?.getParcelable(KEY_CALLBACK, Message::class.java)?.replyTo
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
    val barHeight = remember(context) { SystemBarUtils.getStatusBarHeight(context) }
    val motion = MaterialTheme.motionScheme
    val rawTheme = prefs?.get(Prefs.theme)
    val qs = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "qs") }
    val blur = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "blur") }
    val qsStyle = qs.optString("style", "aosp")
    val blurArch = blur.optString("backdrop", "stock_aosp")
    val wordless = qs.optBoolean("wordlessTiles", true)
    val showBright = prefs?.get(Prefs.qsBrightnessSlider) ?: true

    val blurRadiusDp =
        when (blurArch) {
            "off" -> 0.dp
            "liquid_glass_clear" -> 10.dp
            "stock_aosp" -> 14.dp
            "liquid_glass_regular" -> 22.dp
            "fluent_acrylic" -> 26.dp
            "hyper_frost" -> 28.dp
            "prismatic_crown" -> 32.dp
            "frosted_haze" -> 38.dp
            else -> 16.dp
        }

    Box(modifier.fillMaxSize()) {
        if (fullScreen) {
            // Crisp real wallpaper behind, smoothly GPU-blurred according to active Kaca Glass preset!
            device.wallpaper?.let { bmp ->
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier =
                        Modifier.fillMaxSize()
                            .then(
                                if (blurRadiusDp > 0.dp) {
                                    Modifier.blur(blurRadiusDp, BlurredEdgeTreatment.Rectangle)
                                } else Modifier
                            ),
                )
            }
            val scrimAlpha =
                when (blurArch) {
                    "off" -> 0.86f
                    "liquid_glass_clear" -> 0.24f
                    "liquid_glass_regular" -> 0.34f
                    "hyper_frost" -> 0.42f
                    "prismatic_crown" -> 0.36f
                    "fluent_acrylic" -> 0.48f
                    "frosted_haze" -> 0.54f
                    else -> 0.52f
                }
            val scrimTint =
                when (blurArch) {
                    "prismatic_crown" -> Color(0xFF1A102B)
                    "hyper_frost" -> Color(0xFF0B1324)
                    "fluent_acrylic" -> Color(0xFF111526)
                    else -> Color(0xFF0A0D14)
                }
            Box(
                Modifier.fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                scrimTint.copy(alpha = scrimAlpha),
                                MaterialTheme.colorScheme.surface.copy(alpha = (scrimAlpha + 0.12f).coerceAtMost(0.92f)),
                            )
                        )
                    )
            )
        }
        Column(
            Modifier.fillMaxSize()
                .then(
                    if (fullScreen) {
                        Modifier.statusBarsPadding().padding(top = 64.dp, start = 14.dp, end = 14.dp)
                    } else Modifier
                )
        ) {
            // Only show BarStage in non-fullscreen embedded mode; in Full-Screen Studio the REAL
            // OS status bar at the very top updates live in <16ms (zero redundant duplicate bar!).
            if (!fullScreen) {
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
            }
            LiveQuickSettingsStage(
                qsStyle = qsStyle,
                blurArch = blurArch,
                wordless = wordless,
                showBrightness = showBright,
                selected = focus == Element.QUICK_SETTINGS,
                onClick = { onSelect(Element.QUICK_SETTINGS) },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
        }
    }
}

/** Live visual Quick Settings / Control Center preview matching the active skin & real Kaca Glass optical look. */
@Composable
private fun LiveQuickSettingsStage(
    qsStyle: String,
    blurArch: String,
    wordless: Boolean,
    showBrightness: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val borderBrush =
        when {
            selected -> Brush.linearGradient(listOf(colors.primary, colors.tertiary))
            blurArch == "prismatic_crown" ->
                Brush.linearGradient(listOf(Color(0xAAF472B6), Color(0xAA38BDF8), Color(0xAAA78BFA)))
            blurArch == "liquid_glass_clear" || blurArch == "liquid_glass_regular" ->
                Brush.linearGradient(listOf(Color.White.copy(alpha = 0.55f), Color.White.copy(alpha = 0.14f)))
            else -> Brush.linearGradient(listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.08f)))
        }
    val panelColor =
        when (blurArch) {
            "off" -> colors.surfaceContainerHigh
            "liquid_glass_clear" -> Color.White.copy(alpha = 0.10f)
            "liquid_glass_regular" -> Color.White.copy(alpha = 0.18f)
            "hyper_frost" -> colors.surfaceContainerHigh.copy(alpha = 0.44f)
            "prismatic_crown" -> Color(0xFF1F1633).copy(alpha = 0.42f)
            "fluent_acrylic" -> colors.surfaceContainerHigh.copy(alpha = 0.56f)
            "frosted_haze" -> colors.surfaceContainerHigh.copy(alpha = 0.62f)
            else -> colors.surfaceContainerHigh.copy(alpha = 0.72f)
        }
    Column(
        modifier
            .clip(RoundedCornerShape(28.dp))
            .background(panelColor)
            .border(1.5.dp, borderBrush, RoundedCornerShape(28.dp))
            .selectable(selected, onClick = onClick, role = Role.Button)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when (qsStyle) {
            "hyperos4" -> {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LiveQsBigTile("Wi-Fi", Icons.Rounded.Wifi, colors.primary, colors.onPrimary, Modifier.weight(1f), 20.dp)
                    LiveQsBigTile("5G Data", Icons.Rounded.SignalCellular4Bar, Color(0xFF22C55E), Color.White, Modifier.weight(1f), 20.dp)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(
                        Triple(Icons.Rounded.Bluetooth, "BT", true),
                        Triple(Icons.Rounded.FlashlightOn, "Torch", false),
                        Triple(Icons.Rounded.DoNotDisturbOn, "DND", false),
                        Triple(Icons.Rounded.ScreenRotation, "Rotate", true),
                    ).forEach { (ic, lbl, on) ->
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(
                                Modifier.size(52.dp)
                                    .clip(CircleShape)
                                    .background(if (on) colors.secondaryContainer else Color.White.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(ic, null, Modifier.size(22.dp), tint = if (on) colors.onSecondaryContainer else Color.White)
                            }
                            if (!wordless) Text(lbl, fontSize = 10.sp, color = Color.White.copy(alpha = 0.8f))
                        }
                    }
                }
            }
            "coloros" -> {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LiveQsBigTile("Wi-Fi", Icons.Rounded.Wifi, colors.primary, colors.onPrimary, Modifier.weight(1.2f), 16.dp)
                    LiveQsBigTile("5G", Icons.Rounded.SignalCellular4Bar, colors.tertiary, colors.onTertiary, Modifier.weight(1f), 16.dp)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(Icons.Rounded.Bluetooth, Icons.Rounded.FlashlightOn, Icons.Rounded.Flight, Icons.Rounded.DoNotDisturbOn).forEachIndexed { i, ic ->
                        Box(
                            Modifier.weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (i == 0) colors.secondaryContainer else Color.White.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(ic, null, Modifier.size(20.dp), tint = if (i == 0) colors.onSecondaryContainer else Color.White)
                        }
                    }
                }
            }
            else -> {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LiveQsBigTile("Internet", Icons.Rounded.Wifi, colors.primary, colors.onPrimary, Modifier.weight(1f), 99.dp)
                    LiveQsBigTile("Bluetooth", Icons.Rounded.Bluetooth, colors.secondaryContainer, colors.onSecondaryContainer, Modifier.weight(1f), 99.dp)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LiveQsBigTile("Flashlight", Icons.Rounded.FlashlightOn, Color.White.copy(alpha = 0.14f), Color.White, Modifier.weight(1f), 99.dp)
                    LiveQsBigTile("Do Not Disturb", Icons.Rounded.DoNotDisturbOn, Color.White.copy(alpha = 0.14f), Color.White, Modifier.weight(1f), 99.dp)
                }
            }
        }
        if (showBrightness) {
            Box(
                Modifier.fillMaxWidth()
                    .height(34.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.14f)),
                contentAlignment = Alignment.CenterStart,
            ) {
                Box(
                    Modifier.fillMaxWidth(0.72f)
                        .height(34.dp)
                        .clip(CircleShape)
                        .background(colors.primary),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Icon(
                        Icons.Rounded.Brightness6,
                        null,
                        Modifier.padding(end = 10.dp).size(18.dp),
                        tint = colors.onPrimary,
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveQsBigTile(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    bg: Color,
    fg: Color,
    modifier: Modifier,
    radius: androidx.compose.ui.unit.Dp,
) {
    Row(
        modifier
            .height(54.dp)
            .clip(RoundedCornerShape(radius))
            .background(bg)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = fg)
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = fg, maxLines = 1)
    }
}
