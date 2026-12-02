/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.yasvara.laras.ui.studio

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.view.HapticFeedbackConstants
import java.io.ByteArrayOutputStream
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipFile
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.yasvara.laras.catalog.Prefs
import org.yasvara.laras.data.PrefSnapshot
import org.yasvara.laras.data.theme.YasThemeJson
import org.yasvara.laras.data.theme.YasUdfpsIconProvider
import org.yasvara.laras.ui.preview.DeviceState
import org.yasvara.theme.YasThemeCoreJni

enum class EffectsStageMode(val label: String) {
    AOD("AOD"),
    BOOT("Boot"),
    CHARGER("Charger"),
    MORPH("Transitions"),
    UDFPS("UDFPS"),
    SOUNDS("Sounds"),
}

private val LIVEBOOT_SAMPLE_LINES =
    listOf(
        Triple("[0.084] init: Yasvara 17.0 (LA.QSSI.17.0) · onyx", Color(0xFF34D399), Color(0xFFE2E8F0)),
        Triple("[0.142] sm8735-drm: OLED 1280x2772 @ 120Hz", Color(0xFF38BDF8), Color(0xFFE2E8F0)),
        Triple("[0.268] Kaca: RenderEngine ThinLTO pipeline online", Color(0xFFA78BFA), Color(0xFFE2E8F0)),
        Triple("[0.391] selinux: enforcing · bootanim liveboot ok", Color(0xFF34D399), Color(0xFFE2E8F0)),
        Triple("[0.512] W/perf: boosting prime cluster for zygote64", Color(0xFFFBBF24), Color(0xFFE2E8F0)),
        Triple("[0.744] I/SystemServer: starting Yasvara services", Color(0xFF38BDF8), Color(0xFFE2E8F0)),
        Triple("[0.960] I/SystemUI: LockLayout + StatusBarPro ready", Color(0xFF34D399), Color(0xFFE2E8F0)),
        Triple("[1.108] init: sys.boot_completed=1 · 120fps locked", Color(0xFF34D399), Color(0xFFE2E8F0)),
    )

private data class DecodedBootAnim(
    val fps: Int,
    val frames: List<ImageBitmap>,
)

/** Decodes real AOSP `/product/media/bootanimation.zip` (or custom imported ZIP) off-main! */
private fun loadAospBootAnimation(): DecodedBootAnim? {
    val candidates =
        listOf(
            File("/data/misc/yasvara/bootanimation.zip"),
            File("/product/media/bootanimation.zip"),
            File("/system/media/bootanimation.zip"),
            File("/system_ext/media/bootanimation.zip"),
        )
    val zipPath = candidates.firstOrNull { it.exists() && it.canRead() } ?: return null
    return runCatching {
        ZipFile(zipPath).use { zip ->
            var fps = 30
            zip.getEntry("desc.txt")?.let { desc ->
                val firstLine = zip.getInputStream(desc).bufferedReader().readLine().orEmpty().trim()
                val parts = firstLine.split(Regex("\\s+"))
                if (parts.size >= 3) {
                    fps = parts[2].toIntOrNull()?.coerceIn(12, 60) ?: 30
                }
            }
            val imgEntries =
                zip.entries()
                    .toList()
                    .filter { !it.isDirectory && (it.name.endsWith(".png", true) || it.name.endsWith(".jpg", true)) }
                    .sortedBy { it.name }
            if (imgEntries.isEmpty()) return null
            // Subsample smoothly to <= 36 frames for fast zero-jank memory-safe playback
            val step = (imgEntries.size / 36).coerceAtLeast(1)
            val sampled = imgEntries.filterIndexed { idx, _ -> idx % step == 0 }.take(36)
            val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
            val bitmaps =
                sampled.mapNotNull { entry ->
                    zip.getInputStream(entry).use { stream ->
                        BitmapFactory.decodeStream(stream, null, opts)?.asImageBitmap()
                    }
                }
            if (bitmaps.isEmpty()) null else DecodedBootAnim(fps = (fps / step).coerceIn(10, 30), frames = bitmaps)
        }
    }.getOrNull()
}

/**
 * 100% Full-Screen 5-Mode Live Animated Preview Canvas:
 * - `AOD`: True OLED Always-On Display with live clock, date, notification icons & animated Edge Lighting
 * - `Boot`: Real frame-by-frame AOSP `/product/media/bootanimation.zip` player OR LiveBoot console
 * - `Charger`: Real 1:1 animated Offline Charging preview (`Stock` / `Watt Ring` / `Orb Pulse` / `Minimal`)
 * - `Morph`: Real 1:1 animated wallpaper demonstrating active Screen-Off & Screen-On Bloom transitions
 * - `UDFPS`: Real 1:1 interactive fingerprint stage playing active UDFPS Icon + Recognizing Animation
 */
@Composable
fun SystemEffectsLiveCanvas(
    prefs: PrefSnapshot,
    device: DeviceState,
    stageMode: EffectsStageMode,
    onStageMode: (EffectsStageMode) -> Unit = {},
    modifier: Modifier = Modifier,
    fullScreen: Boolean = true,
    showStageTabs: Boolean = false,
) {
    val rawTheme = prefs[Prefs.theme]
    val context = LocalContext.current
    val liveboot = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "liveboot") }
    val transitions = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "transitions") }
    val udfps = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "udfps") }
    val aod = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "aod") }
    val charger = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "charger") }
    val sounds = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "sounds") }

    val isLiveBoot = liveboot.optBoolean("enabled", false)
    val colorCoded = liveboot.optBoolean("colorCoded", true)
    val screenOffStyle = transitions.optString("screenOff", "aosp")
    val screenOnStyle = transitions.optString("screenOn", "aosp")
    val edgeLighting = transitions.optBoolean("edgeLighting", false)
    val udfpsIcon = normalizeUdfpsIcon(udfps.optString("icon", "aosp"))
    val udfpsAnim = udfps.optString("animation", "pulse_ring")
    val customUdfpsUri = udfps.optString("customUri", "")
    val chargerStyle = charger.optString("style", "ring_watt")
    val lockChargeStyle = charger.optString("lockStyle", "none")

    var customUdfpsBmp by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(customUdfpsUri) {
        customUdfpsBmp =
            withContext(Dispatchers.IO) {
                val f = File(File(context.filesDir, "udfps"), "custom_icon.png")
                if (f.exists()) BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap() else null
            }
    }

    val inf = rememberInfiniteTransition(label = "effectsLoop")
    val phase by inf.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart),
        label = "phase",
    )
    val pulse by inf.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse),
        label = "pulse",
    )

    val accent = MaterialTheme.colorScheme.primary

    Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
        // Full-Screen Live Stage Content
        when (stageMode) {
            EffectsStageMode.AOD -> {
                AodLiveStage(
                    device = device,
                    aodFullScreen = aod.optString("mode", "partial") == "fullscreen",
                    aodMorph = aod.optString("clockMorph", "outline"),
                    showBattery = aod.optBoolean("showBattery", true),
                    showNotifications = aod.optBoolean("showNotifications", true),
                    signature = aod.optString("signature", ""),
                    aodAccentArgb = aod.optInt("accentColor", 0),
                    edgeLighting = edgeLighting,
                    udfpsIcon = udfpsIcon,
                    customUdfpsBmp = customUdfpsBmp,
                    accent = accent,
                    phase = phase,
                    pulse = pulse,
                )
            }
            EffectsStageMode.BOOT -> {
                BootLiveStage(
                    isLiveBoot = isLiveBoot,
                    colorCoded = colorCoded,
                    accent = accent,
                    phase = phase,
                )
            }
            EffectsStageMode.CHARGER -> {
                Column(
                    modifier = Modifier.fillMaxSize().padding(top = 120.dp, bottom = 110.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    OfflineChargerLiveRender(
                        style = chargerStyle,
                        phase = phase,
                        pulse = pulse,
                        accent = accent,
                        mini = false,
                        modifier = Modifier.size(250.dp),
                    )
                    Spacer(Modifier.height(16.dp))
                    Surface(
                        shape = CircleShape,
                        color = Color(0xCC111827),
                        contentColor = Color.White,
                    ) {
                        val lockTag =
                            when (lockChargeStyle) {
                                "ring_watt" -> "⚡ Lock: Wattage Turbo"
                                "hyper_orb" -> "✦ Lock: Fast Charge Glow"
                                "minimal" -> "Lock: Minimal %"
                                else -> "Lock: Stock"
                            }
                        Text(
                            "Offline: ${chargerStyle.uppercase()}  ·  $lockTag",
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        )
                    }
                }
            }
            EffectsStageMode.MORPH -> {
                MorphLiveFullStage(
                    device = device,
                    screenOffStyle = screenOffStyle,
                    screenOnStyle = screenOnStyle,
                    phase = phase,
                    accent = accent,
                )
            }
            EffectsStageMode.UDFPS -> {
                Box(Modifier.fillMaxSize().background(Color(0xFF04060A))) {
                    // Render at EXACT 1:1 hardware sensor diameter (70dp) & lower-screen position
                    Column(
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 19.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            "${udfpsIcon.uppercase()} · ${udfpsAnim.uppercase()}",
                            color = Color.White.copy(alpha = 0.65f),
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                        )
                        UdfpsLiveAnimatedRender(
                            iconStyle = udfpsIcon,
                            animStyle = udfpsAnim,
                            phase = phase,
                            accent = accent,
                            mini = false,
                            customBitmap = customUdfpsBmp,
                            modifier = Modifier.size(164.dp),
                        )
                    }
                }
            }
            EffectsStageMode.SOUNDS -> {
                val preset = sounds.optString("preset", "aosp")
                Box(Modifier.fillMaxSize().background(Color(0xFF06080E)), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        Canvas(Modifier.size(220.dp, 120.dp)) {
                            val bars = 15
                            val gap = size.width / (bars + 1)
                            for (i in 0 until bars) {
                                val wave =
                                    0.22f +
                                        0.72f *
                                            kotlin.math.abs(
                                                sin((phase * 2.0 * PI) + i * 0.45).toFloat()
                                            )
                                val bh = size.height * wave
                                val x = gap * (i + 1)
                                drawLine(
                                    color = if (i % 2 == 0) accent else Color(0xFF38BDF8),
                                    start = Offset(x, (size.height - bh) / 2f),
                                    end = Offset(x, (size.height + bh) / 2f),
                                    strokeWidth = 6.dp.toPx(),
                                    cap = StrokeCap.Round,
                                )
                            }
                        }
                        Surface(
                            shape = CircleShape,
                            color = Color(0xCC111827),
                            contentColor = Color.White,
                        ) {
                            Text(
                                "AUDIO PROFILE · ${preset.uppercase()}",
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }
        }

        if (showStageTabs) {
            LazyRow(
                modifier =
                    Modifier.align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .then(if (fullScreen) Modifier.statusBarsPadding().padding(top = 98.dp) else Modifier.padding(top = 8.dp)),
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(EffectsStageMode.entries, key = { it.name }) { mode ->
                    FilterChip(
                        selected = stageMode == mode,
                        onClick = { onStageMode(mode) },
                        label = { Text(mode.label, fontSize = 12.sp) },
                    )
                }
            }
        }
    }
}

private fun normalizeUdfpsIcon(raw: String): String =
    when (raw.trim().lowercase()) {
        "hyperos" -> "prism_ridges"
        "coloros" -> "emerald_swirl"
        "neon" -> "dot_matrix"
        "minimal" -> "minimal_core"
        "cyber" -> "circuit_hex"
        else -> raw.trim().lowercase().ifBlank { "aosp" }
    }

@Composable
private fun AodLiveStage(
    device: DeviceState,
    aodFullScreen: Boolean,
    aodMorph: String,
    showBattery: Boolean,
    showNotifications: Boolean,
    signature: String,
    aodAccentArgb: Int,
    edgeLighting: Boolean,
    udfpsIcon: String,
    customUdfpsBmp: ImageBitmap?,
    accent: Color,
    phase: Float,
    pulse: Float,
) {
    val now = remember { Date() }
    val timeStr = remember { SimpleDateFormat("HH:mm", Locale.getDefault()).format(now) }
    val dateStr = remember { SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(now) }
    val clockColor = if (aodAccentArgb != 0) Color(aodAccentArgb) else Color.White.copy(alpha = 0.94f)
    // Live Lock-Screen <-> AOD Clock Morph preview cycle
    val morphT = pulse
    val clockScale = if (aodMorph == "scale_glide") 0.90f + 0.10f * morphT else 1f
    val clockAlpha =
        when (aodMorph) {
            "fade" -> 0.45f + 0.50f * morphT
            "outline" -> 0.72f + 0.24f * morphT
            else -> 0.88f
        }
    val clockWeight =
        when (aodMorph) {
            "thin" -> if (morphT > 0.5f) FontWeight.Thin else FontWeight.SemiBold
            "outline" -> FontWeight.ExtraLight
            else -> FontWeight.Light
        }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        // Full-Screen AOD preserves dimmed Lock Screen wallpaper instead of opaque black
        if (aodFullScreen && device.wallpaper != null) {
            Image(
                bitmap = device.wallpaper.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().graphicsLayer { alpha = 0.24f },
            )
        }
        if (edgeLighting) {
            Canvas(Modifier.fillMaxSize()) {
                val angle = phase * 360f
                val sweep =
                    Brush.sweepGradient(
                        colorStops =
                            arrayOf(
                                0.0f to accent.copy(alpha = 0.9f),
                                0.25f to Color(0xFF38BDF8).copy(alpha = 0.85f),
                                0.5f to Color(0xFFA855F7).copy(alpha = 0.2f),
                                0.75f to accent.copy(alpha = 0.85f),
                                1.0f to accent.copy(alpha = 0.9f),
                            ),
                        center = Offset(size.width / 2f, size.height / 2f),
                    )
                drawRoundRect(
                    brush = sweep,
                    topLeft = Offset(4.dp.toPx(), 4.dp.toPx()),
                    size = Size(size.width - 8.dp.toPx(), size.height - 8.dp.toPx()),
                    cornerRadius = CornerRadius(38.dp.toPx()),
                    style = Stroke(width = (4f + pulse * 4f).dp.toPx()),
                    alpha = 0.45f + pulse * 0.5f,
                )
                val rad = angle * PI / 180.0
                val gx = size.width / 2f + (size.width * 0.46f * cos(rad)).toFloat()
                val gy = size.height / 2f + (size.height * 0.46f * sin(rad)).toFloat()
                drawCircle(accent.copy(alpha = 0.35f), radius = 36.dp.toPx(), center = Offset(gx, gy))
            }
        }

        Column(
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 152.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                timeStr,
                color = clockColor.copy(alpha = clockAlpha),
                fontSize = 74.sp,
                fontWeight = clockWeight,
                fontFamily = FontFamily.SansSerif,
                modifier = Modifier.graphicsLayer {
                    scaleX = clockScale
                    scaleY = clockScale
                },
            )
            Text(
                dateStr,
                color = clockColor.copy(alpha = 0.72f),
                fontSize = 15.sp,
            )
            if (signature.isNotBlank()) {
                Text(
                    signature,
                    color = clockColor.copy(alpha = 0.84f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(top = 4.dp, start = 24.dp, end = 24.dp),
                )
            }
            if (showNotifications) {
                Row(
                    modifier = Modifier.padding(top = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(Icons.Rounded.Chat, null, Modifier.size(18.dp), tint = clockColor.copy(alpha = 0.78f))
                    Icon(Icons.Rounded.Notifications, null, Modifier.size(18.dp), tint = accent.copy(alpha = 0.88f))
                }
            }
            if (showBattery) {
                Text(
                    "100% · ${if (aodFullScreen) "Full-Screen AOD" else "Partial OLED AOD"}",
                    color = clockColor.copy(alpha = 0.48f),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }

        // Pure-OLED hardware-exact 70dp AOD UDFPS at exact bottom=50dp sensor position (zero gray disc!)
        Box(
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 50.dp),
            contentAlignment = Alignment.Center,
        ) {
            UdfpsLiveAnimatedRender(
                iconStyle = udfpsIcon,
                animStyle = "none",
                phase = phase,
                accent = accent,
                mini = false,
                isAod = true,
                customBitmap = customUdfpsBmp,
                modifier = Modifier.size(70.dp),
            )
        }
    }
}

@Composable
private fun BootLiveStage(
    isLiveBoot: Boolean,
    colorCoded: Boolean,
    accent: Color,
    phase: Float,
) {
    var streamIndex by remember { mutableIntStateOf(0) }
    var decoded by remember { mutableStateOf<DecodedBootAnim?>(null) }
    var frameIdx by remember { mutableIntStateOf(0) }

    LaunchedEffect(isLiveBoot) {
        if (!isLiveBoot) {
            decoded = withContext(Dispatchers.IO) { loadAospBootAnimation() }
        }
    }

    LaunchedEffect(isLiveBoot, decoded) {
        if (isLiveBoot) {
            while (true) {
                delay(480L)
                streamIndex = (streamIndex + 1) % LIVEBOOT_SAMPLE_LINES.size
            }
        } else {
            val anim = decoded ?: return@LaunchedEffect
            val frameDelay = (1000L / anim.fps.coerceAtLeast(10)).coerceAtLeast(33L)
            while (true) {
                delay(frameDelay)
                frameIdx = (frameIdx + 1) % anim.frames.size
            }
        }
    }

    Box(
        modifier = Modifier.fillMaxSize().background(Color.Black).padding(top = 112.dp, bottom = 100.dp, start = 16.dp, end = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (isLiveBoot) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color(0xFF070A10),
                contentColor = Color.White,
                modifier =
                    Modifier.fillMaxWidth()
                        .height(270.dp)
                        .border(1.dp, Color(0xFF34D399).copy(alpha = 0.5f), RoundedCornerShape(24.dp)),
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.Terminal, null, Modifier.size(14.dp), tint = Color(0xFF34D399))
                        Text(
                            "LIVEBOOT · dmesg + logcat",
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF34D399),
                        )
                    }
                    for (i in 0 until 8) {
                        val (text, col, mono) =
                            LIVEBOOT_SAMPLE_LINES[(streamIndex + i) % LIVEBOOT_SAMPLE_LINES.size]
                        Text(
                            text = text,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = if (colorCoded) col else mono,
                            maxLines = 1,
                        )
                    }
                }
            }
        } else {
            val anim = decoded
            if (anim != null && anim.frames.isNotEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Image(
                        bitmap = anim.frames[frameIdx % anim.frames.size],
                        contentDescription = "AOSP BootAnimation",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().padding(16.dp),
                    )
                    Surface(
                        shape = CircleShape,
                        color = Color(0xAA0B0E16),
                        contentColor = Color.White,
                        modifier = Modifier.align(Alignment.BottomCenter),
                    ) {
                        Text(
                            "bootanimation.zip · ${anim.fps} fps · ${anim.frames.size} frames",
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            } else {
                // Fallback animated ring if bootanimation.zip unreadable
                Box(Modifier.size(130.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) {
                        drawArc(accent.copy(alpha = 0.2f), 0f, 360f, false, style = Stroke(4.dp.toPx()))
                        drawArc(accent, phase * 360f, 110f, false, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
                    }
                    Text("YASVARA", color = Color.White, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                }
            }
        }
    }
}

/** Real Animated Offline Charging Renderer — used BOTH at full-screen 1:1 AND inside every picker tile! */
@Composable
fun OfflineChargerLiveRender(
    style: String,
    phase: Float,
    pulse: Float,
    accent: Color,
    mini: Boolean,
    modifier: Modifier = Modifier,
) {
    val pct = (64 + (phase * 36f).toInt()).coerceIn(64, 100)
    Box(modifier, contentAlignment = Alignment.Center) {
        when (style) {
            "ring_watt" -> {
                Canvas(Modifier.fillMaxSize().padding(if (mini) 3.dp else 16.dp)) {
                    val stroke = (if (mini) 3.dp else 10.dp).toPx()
                    drawArc(Color(0xFF10B981).copy(alpha = 0.22f), 0f, 360f, false, style = Stroke(stroke))
                    drawArc(
                        brush = Brush.sweepGradient(listOf(Color(0xFF34D399), Color(0xFF38BDF8), Color(0xFF34D399))),
                        startAngle = -90f + phase * 360f,
                        sweepAngle = 240f,
                        useCenter = false,
                        style = Stroke(stroke, cap = StrokeCap.Round),
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "$pct%",
                        color = Color.White,
                        fontSize = if (mini) 9.sp else 38.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    if (!mini) {
                        Text("33W Turbo", color = Color(0xFF34D399), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            "hyper_orb" -> {
                Canvas(Modifier.fillMaxSize()) {
                    val baseR = size.minDimension * (0.34f + pulse * 0.12f)
                    drawCircle(
                        brush =
                            Brush.radialGradient(
                                listOf(
                                    Color(0xFF38BDF8).copy(alpha = 0.85f),
                                    accent.copy(alpha = 0.45f),
                                    Color.Transparent,
                                )
                            ),
                        radius = baseR * 1.25f,
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.6f),
                        radius = baseR * 0.72f,
                        style = Stroke((if (mini) 1.5.dp else 3.dp).toPx()),
                    )
                }
                Text(
                    "$pct%",
                    color = Color.White,
                    fontSize = if (mini) 9.sp else 34.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
            "minimal" -> {
                Canvas(Modifier.fillMaxSize().padding(if (mini) 4.dp else 20.dp)) {
                    val stroke = (if (mini) 1.6.dp else 3.dp).toPx()
                    drawArc(Color.White.copy(alpha = 0.16f), 0f, 360f, false, style = Stroke(stroke))
                    drawArc(Color.White, -90f, 360f * (pct / 100f), false, style = Stroke(stroke, cap = StrokeCap.Round))
                }
                Text(
                    "$pct",
                    color = Color.White,
                    fontSize = if (mini) 9.sp else 36.sp,
                    fontWeight = FontWeight.Light,
                    fontFamily = FontFamily.Monospace,
                )
            }
            else -> {
                // Stock vertical green filling battery cylinder
                Canvas(Modifier.fillMaxSize().padding(if (mini) 5.dp else 44.dp)) {
                    val bw = size.width * 0.56f
                    val bh = size.height * 0.82f
                    val left = (size.width - bw) / 2f
                    val top = (size.height - bh) / 2f + size.height * 0.06f
                    val capW = bw * 0.42f
                    val capH = size.height * 0.08f
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.75f),
                        topLeft = Offset((size.width - capW) / 2f, top - capH),
                        size = Size(capW, capH),
                        cornerRadius = CornerRadius(2.dp.toPx()),
                    )
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.85f),
                        topLeft = Offset(left, top),
                        size = Size(bw, bh),
                        cornerRadius = CornerRadius((if (mini) 4.dp else 16.dp).toPx()),
                        style = Stroke((if (mini) 1.5.dp else 4.dp).toPx()),
                    )
                    val pad = (if (mini) 2.dp else 8.dp).toPx()
                    val fillFrac = (0.25f + phase * 0.72f).coerceIn(0.25f, 0.97f)
                    val fh = (bh - pad * 2f) * fillFrac
                    drawRoundRect(
                        color = Color(0xFF22C55E),
                        topLeft = Offset(left + pad, top + bh - pad - fh),
                        size = Size(bw - pad * 2f, fh),
                        cornerRadius = CornerRadius((if (mini) 2.dp else 10.dp).toPx()),
                    )
                }
                if (!mini) {
                    Text("$pct%", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** Real 1:1 Animated Wallpaper Morph Stage continuously demonstrating active Screen-Off + Screen-On Bloom! */
@Composable
private fun MorphLiveFullStage(
    device: DeviceState,
    screenOffStyle: String,
    screenOnStyle: String,
    phase: Float,
    accent: Color,
) {
    // 0..0.45 = screen-off morph, 0.45..0.55 = dark pause, 0.55..1.0 = screen-on bloom!
    val offT = if (phase < 0.45f) (phase / 0.45f) else if (phase < 0.55f) 1f else 0f
    val onT = if (phase >= 0.55f) ((phase - 0.55f) / 0.45f) else 0f
    val isOffPhase = phase < 0.55f

    val sx =
        if (isOffPhase) {
            when (screenOffStyle) {
                "crt_v" -> (1f - offT * 0.96f).coerceAtLeast(0.015f)
                "scale" -> (1f - offT * 0.88f).coerceAtLeast(0.05f)
                else -> 1f
            }
        } else {
            if (screenOnStyle == "fade_zoom") 0.86f + 0.14f * onT else 1f
        }
    val sy =
        if (isOffPhase) {
            when (screenOffStyle) {
                "crt_h" -> (1f - offT * 0.97f).coerceAtLeast(0.012f)
                "scale" -> (1f - offT * 0.88f).coerceAtLeast(0.05f)
                else -> 1f
            }
        } else {
            if (screenOnStyle == "fade_zoom") 0.86f + 0.14f * onT else 1f
        }
    val alpha =
        if (isOffPhase) {
            if (screenOffStyle == "blur_fade" || screenOffStyle == "aosp") (1f - offT).coerceIn(0f, 1f)
            else (1f - offT * 0.7f).coerceIn(0f, 1f)
        } else {
            onT.coerceIn(0f, 1f)
        }

    Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        Box(
            Modifier.fillMaxSize()
                .graphicsLayer {
                    scaleX = sx
                    scaleY = sy
                    this.alpha = alpha
                }
                .then(
                    if (isOffPhase && screenOffStyle == "blur_fade" && offT > 0.05f) {
                        Modifier.blur((offT * 24f).dp, BlurredEdgeTreatment.Rectangle)
                    } else Modifier
                )
        ) {
            device.wallpaper?.let { bmp ->
                Image(bmp.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } ?: Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(accent, Color(0xFF0F172A)))))
        }

        // Screen-Off Optical Cinema Overlays (Iris / Shutter / Phosphor Bloom)
        if (isOffPhase && (screenOffStyle == "iris" || screenOffStyle == "shutter" || screenOffStyle == "crt_h" || screenOffStyle == "crt_v")) {
            Canvas(Modifier.fillMaxSize()) {
                val lv = (1f - offT).coerceIn(0f, 1f)
                when (screenOffStyle) {
                    "iris" -> {
                        val c = Offset(size.width * 0.5f, size.height * 0.5f)
                        val maxR = kotlin.math.hypot(size.width.toDouble(), size.height.toDouble()).toFloat() * 0.55f
                        val r = (maxR * lv * lv).coerceAtLeast(2f)
                        drawCircle(
                            brush = Brush.radialGradient(
                                0.0f to Color.Transparent,
                                0.85f to Color.Transparent,
                                0.96f to Color.Black.copy(alpha = 0.88f),
                                1.0f to Color.Black,
                                center = c,
                                radius = r.coerceAtLeast(4f),
                            ),
                            radius = size.maxDimension,
                            center = c,
                        )
                        drawCircle(Color(0xFFC3E8FF).copy(alpha = sin(lv * PI).toFloat() * 0.5f), r * 0.97f, c, style = Stroke(3.dp.toPx()))
                    }
                    "shutter" -> {
                        val openHalf = size.height * 0.5f * lv * lv
                        val cy = size.height * 0.5f
                        drawRect(Color.Black, Offset.Zero, Size(size.width, (cy - openHalf).coerceAtLeast(0f)))
                        drawRect(Color.Black, Offset(0f, cy + openHalf), Size(size.width, (size.height - (cy + openHalf)).coerceAtLeast(0f)))
                    }
                    "crt_h" -> {
                        if (offT > 0.5f) {
                            val glowA = ((1f - offT) * 2f).coerceIn(0f, 1f)
                            drawRect(Color(0xFFD6ECFF).copy(alpha = glowA * 0.7f), Offset(0f, size.height * 0.5f - 2.dp.toPx()), Size(size.width, 4.dp.toPx()))
                        }
                    }
                    "crt_v" -> {
                        if (offT > 0.5f) {
                            val glowA = ((1f - offT) * 2f).coerceIn(0f, 1f)
                            drawRect(Color(0xFFD6ECFF).copy(alpha = glowA * 0.7f), Offset(size.width * 0.5f - 2.dp.toPx(), 0f), Size(4.dp.toPx(), size.height))
                        }
                    }
                }
            }
        }

        // Screen-On Radial Wake Bloom & Iris/Curtain Reveal overlay!
        if (!isOffPhase && (screenOnStyle == "bloom_power" || screenOnStyle == "bloom_udfps" || screenOnStyle == "iris_open" || screenOnStyle == "curtain_lift")) {
            Canvas(Modifier.fillMaxSize()) {
                when (screenOnStyle) {
                    "bloom_power", "bloom_udfps" -> {
                        val origin =
                            if (screenOnStyle == "bloom_power") Offset(size.width, size.height * 0.36f)
                            else Offset(size.width * 0.5f, size.height * 0.82f)
                        val r = size.maxDimension * (0.12f + onT * 1.15f)
                        drawCircle(
                            brush = Brush.radialGradient(listOf(accent.copy(alpha = (1f - onT) * 0.65f), Color.Transparent), center = origin, radius = r),
                            radius = r,
                            center = origin,
                        )
                    }
                    "iris_open" -> {
                        val c = Offset(size.width * 0.5f, size.height * 0.5f)
                        val r = (size.maxDimension * 0.6f * onT).coerceAtLeast(4f)
                        drawCircle(Color(0xFFC3E8FF).copy(alpha = (1f - onT) * 0.65f), r, c, style = Stroke(3.dp.toPx()))
                    }
                    "curtain_lift" -> {
                        val openHalf = size.height * 0.5f * onT
                        val cy = size.height * 0.5f
                        drawRect(Color.Black.copy(alpha = 0.85f), Offset.Zero, Size(size.width, (cy - openHalf).coerceAtLeast(0f)))
                        drawRect(Color.Black.copy(alpha = 0.85f), Offset(0f, cy + openHalf), Size(size.width, (size.height - (cy + openHalf)).coerceAtLeast(0f)))
                    }
                }
            }
        }

        Surface(
            shape = CircleShape,
            color = Color(0xCC0B0E16),
            contentColor = Color.White,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 110.dp),
        ) {
            Text(
                if (isOffPhase) "Screen Off · ${screenOffStyle.uppercase()}"
                else "Screen On · ${screenOnStyle.uppercase()}",
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
            )
        }
    }
}

/**
 * 1:1 Live Animated UDFPS Icon & Recognizing Effect Renderer matching SystemUI's
 * `fingerprint_bg.xml` (flat solid circle for Stock AOSP, zero white outline) and
 * `YasUdfpsOverlayView` custom vector styles identically at hardware 70dp / mini 28dp scale!
 */
@Composable
fun UdfpsLiveAnimatedRender(
    iconStyle: String,
    animStyle: String,
    phase: Float,
    accent: Color,
    mini: Boolean,
    modifier: Modifier = Modifier,
    isAod: Boolean = false,
    customBitmap: ImageBitmap? = null,
) {
    val style = normalizeUdfpsIcon(iconStyle)
    val colors = MaterialTheme.colorScheme
    val sensorSize = if (mini) 30.dp else 70.dp
    val iconSize = if (mini) 16.dp else 36.dp
    val animTint =
        when (style) {
            "emerald_swirl" -> Color(0xFF34D399)
            "dot_matrix" -> Color(0xFF38BDF8)
            "circuit_hex" -> Color(0xFF50FFBE)
            "prism_ridges",
            "star_lens" -> accent
            else -> Color.White
        }
    val sensorBg = if (isAod) Color.Transparent else colors.surfaceContainer

    Box(modifier, contentAlignment = Alignment.Center) {
        // 1. Expanding recognizing halo
        if (animStyle != "none") {
            Canvas(Modifier.fillMaxSize()) {
                val c = Offset(size.width / 2f, size.height / 2f)
                val baseR = (sensorSize.toPx() * 0.48f).coerceAtMost(size.minDimension * 0.36f)
                val maxR = size.minDimension * 0.48f
                val stroke = (if (mini) 1.5.dp else 2.6.dp).toPx()
                when (animStyle) {
                    "pulse_ring" -> {
                        val r1 = baseR + (maxR - baseR) * phase
                        drawCircle(animTint.copy(alpha = (1f - phase) * 0.9f), r1, c, style = Stroke(stroke))
                    }
                    "ripple_glass" -> {
                        repeat(2) { i ->
                            val p = (phase + i * 0.5f) % 1f
                            val ri = baseR + (maxR - baseR) * p
                            drawCircle(Color(0xFFAAE1FF).copy(alpha = (1f - p) * 0.8f), ri, c, style = Stroke(stroke))
                        }
                    }
                    "prism_burst" -> {
                        val innerR = baseR * (0.95f + phase * 0.25f)
                        val outerR = baseR + (maxR - baseR) * phase
                        val alpha = (1f - phase).coerceIn(0f, 1f)
                        for (i in 0 until 8) {
                            val ang = (i * 45.0 + phase * 28.0) * PI / 180.0
                            val cA = cos(ang).toFloat()
                            val sA = sin(ang).toFloat()
                            drawLine(
                                color = (if (i % 2 == 0) Color(0xFF7DD3FC) else Color(0xFFF0ABFC)).copy(alpha = alpha),
                                start = Offset(c.x + innerR * cA, c.y + innerR * sA),
                                end = Offset(c.x + outerR * cA, c.y + outerR * sA),
                                strokeWidth = stroke * 0.9f,
                                cap = StrokeCap.Round,
                            )
                        }
                    }
                    "cyber_scan" -> {
                        val arcR = baseR * 1.24f
                        val tl = Offset(c.x - arcR, c.y - arcR)
                        val sz = Size(arcR * 2f, arcR * 2f)
                        drawArc(Color(0xFF50FFBE), phase * 360f, 120f, false, tl, sz, style = Stroke(stroke, cap = StrokeCap.Round))
                        drawArc(Color(0xFFA855F7), phase * 360f + 180f, 95f, false, tl, sz, style = Stroke(stroke, cap = StrokeCap.Round))
                    }
                    "aura_glow" -> {
                        val rGlow = baseR + (maxR - baseR) * (0.65f + 0.35f * sin(phase * 2f * PI).toFloat())
                        drawCircle(
                            brush = Brush.radialGradient(listOf(Color(0xFF6EC3FF).copy(alpha = 0.45f), Color.Transparent), center = c, radius = rGlow),
                            radius = rGlow,
                            center = c,
                        )
                    }
                    "starlight_vortex" -> {
                        val orbitR = baseR * 1.26f
                        val dotBase = (if (mini) 1.5.dp else 3.4.dp).toPx()
                        for (i in 0 until 6) {
                            val baseAng = (phase * 360.0 + i * 60.0) * PI / 180.0
                            for (tail in 0 until 3) {
                                val a = baseAng - tail * 0.16
                                val tr = orbitR - tail * dotBase * 0.5f
                                val col = (if (i % 2 == 0) Color.White else Color(0xFF93C5FD)).copy(alpha = 0.92f - tail * 0.28f)
                                drawCircle(col, (dotBase - tail * dotBase * 0.24f).coerceAtLeast(1f), Offset(c.x + (tr * cos(a)).toFloat(), c.y + (tr * sin(a)).toFloat()))
                            }
                        }
                    }
                    "radar_sweep" -> {
                        val sweepR = (baseR * 1.32f).coerceAtMost(maxR)
                        val tl = Offset(c.x - sweepR, c.y - sweepR)
                        val sz = Size(sweepR * 2f, sweepR * 2f)
                        drawCircle(Color(0xFF34D399).copy(alpha = 0.35f), sweepR, c, style = Stroke(stroke * 0.55f))
                        drawArc(Color(0xFF34D399), phase * 360f, 68f, false, tl, sz, style = Stroke(stroke * 1.35f, cap = StrokeCap.Round))
                        val tipAng = (phase * 360.0 + 68.0) * PI / 180.0
                        drawLine(
                            Color(0xFF34D399),
                            Offset(c.x + (baseR * cos(tipAng)).toFloat(), c.y + (baseR * sin(tipAng)).toFloat()),
                            Offset(c.x + (sweepR * cos(tipAng)).toFloat(), c.y + (sweepR * sin(tipAng)).toFloat()),
                            strokeWidth = stroke * 0.8f,
                        )
                    }
                    "energy_helix" -> {
                        val midR = (baseR + maxR) * 0.5f
                        val amp = (maxR - baseR) * 0.32f
                        val rA = midR + amp * sin(phase * 2.0 * PI).toFloat()
                        val rB = midR - amp * sin(phase * 2.0 * PI).toFloat()
                        drawArc(Color(0xFF38BDF8), phase * 360f, 160f, false, Offset(c.x - rA, c.y - rA), Size(rA * 2f, rA * 2f), style = Stroke(stroke, cap = StrokeCap.Round))
                        drawArc(Color(0xFFE879F9), -phase * 360f + 90f, 160f, false, Offset(c.x - rB, c.y - rB), Size(rB * 2f, rB * 2f), style = Stroke(stroke, cap = StrokeCap.Round))
                    }
                    "quantum_dots" -> {
                        val ringR = baseR + (maxR - baseR) * phase
                        val dotR = (if (mini) 1.5.dp else 3.2.dp).toPx() * (1f - phase * 0.45f)
                        val alpha = (1f - phase).coerceIn(0f, 1f)
                        for (i in 0 until 12) {
                            val ang = (i * 30.0 + phase * 45.0) * PI / 180.0
                            val col = when (i % 3) {
                                0 -> Color(0xFF38BDF8)
                                1 -> Color(0xFFA78BFA)
                                else -> Color.White
                            }.copy(alpha = alpha)
                            drawCircle(col, dotR.coerceAtLeast(1f), Offset(c.x + (ringR * cos(ang)).toFloat(), c.y + (ringR * sin(ang)).toFloat()))
                        }
                    }
                    "iris_aperture" -> {
                        val bladeR = baseR + (maxR - baseR) * 0.55f * sin(phase * PI).toFloat()
                        for (i in 0 until 6) {
                            val a1 = (i * 60.0 + phase * 120.0) * PI / 180.0
                            val a2 = a1 + 0.85
                            drawLine(
                                Color(0xFFE0F2FE).copy(alpha = 0.88f),
                                Offset(c.x + (bladeR * cos(a1)).toFloat(), c.y + (bladeR * sin(a1)).toFloat()),
                                Offset(c.x + ((bladeR * 1.16f).coerceAtMost(maxR) * cos(a2)).toFloat(), c.y + ((bladeR * 1.16f).coerceAtMost(maxR) * sin(a2)).toFloat()),
                                strokeWidth = stroke * 0.85f,
                                cap = StrokeCap.Round,
                            )
                        }
                    }
                    "warp_bloom" -> {
                        val cols = listOf(Color(0xFF38BDF8), Color(0xFFC084FC), Color.White)
                        for (k in 0 until 3) {
                            val pk = (phase + k * 0.33f) % 1f
                            val rk = baseR + (maxR - baseR) * pk * pk
                            drawCircle(cols[k].copy(alpha = (1f - pk) * 0.9f), rk, c, style = Stroke(stroke * (1.25f - pk * 0.65f)))
                        }
                    }
                }
            }
        }

        // 2. Hardware sensor circle (flat solid surfaceContainer on Lock Screen, transparent pure OLED on AOD!)
        Box(
            modifier = Modifier.size(sensorSize).clip(CircleShape).background(sensorBg),
            contentAlignment = Alignment.Center,
        ) {
            when (style) {
                "aosp" -> {
                    Icon(
                        Icons.Rounded.Fingerprint,
                        contentDescription = "UDFPS",
                        modifier = Modifier.size(iconSize),
                        tint = if (isAod) Color.White.copy(alpha = 0.88f) else colors.onSurface,
                    )
                }
                "custom_image" -> {
                    if (customBitmap != null) {
                        Image(
                            bitmap = customBitmap,
                            contentDescription = "Custom UDFPS",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().padding(if (mini) 3.dp else 6.dp).clip(CircleShape),
                        )
                    } else {
                        Icon(
                            Icons.Rounded.Image,
                            contentDescription = "Custom UDFPS",
                            modifier = Modifier.size(iconSize),
                            tint = Color.White.copy(alpha = 0.82f),
                        )
                    }
                }
                else -> {
                    // 6 Distinct Interior Biometric Vector Glyphs matching SystemUI YasUdfpsOverlayView 1:1
                    Canvas(Modifier.fillMaxSize()) {
                        val c = Offset(size.width / 2f, size.height / 2f)
                        val r = size.minDimension * 0.45f
                        val s = (if (mini) 1.15.dp else 2.0.dp).toPx()
                        val aodAlpha = if (isAod) 0.86f else 1f
                        when (style) {
                            "prism_ridges" -> {
                                drawCircle(Color.White.copy(alpha = aodAlpha), r * 0.96f, c, style = Stroke(s))
                                drawCircle(Color.White.copy(alpha = 0.5f * aodAlpha), r * 0.80f, c, style = Stroke(s * 0.65f))
                                val scales = floatArrayOf(0.58f, 0.40f, 0.23f)
                                val starts = floatArrayOf(-150f, -162f, -145f)
                                val sweeps = floatArrayOf(120f, 144f, 110f)
                                for (i in scales.indices) {
                                    val ri = r * scales[i]
                                    val tl = Offset(c.x - ri, c.y - ri)
                                    val sz = Size(ri * 2f, ri * 2f)
                                    drawArc(Color.White.copy(alpha = aodAlpha), starts[i], sweeps[i], false, tl, sz, style = Stroke(s * 0.95f, cap = StrokeCap.Round))
                                    drawArc(Color.White.copy(alpha = aodAlpha), starts[i] + 180f, sweeps[i] * 0.86f, false, tl, sz, style = Stroke(s * 0.95f, cap = StrokeCap.Round))
                                }
                                drawCircle(Color.White.copy(alpha = aodAlpha), r * 0.09f, c)
                            }
                            "emerald_swirl" -> {
                                val green = Color(0xFF34D399).copy(alpha = aodAlpha)
                                val rOut = r * 0.94f
                                val tlO = Offset(c.x - rOut, c.y - rOut)
                                val szO = Size(rOut * 2f, rOut * 2f)
                                drawArc(green, -55f, 125f, false, tlO, szO, style = Stroke(s * 1.15f, cap = StrokeCap.Round))
                                drawArc(green, 125f, 125f, false, tlO, szO, style = Stroke(s * 1.15f, cap = StrokeCap.Round))
                                for (i in 0 until 3) {
                                    val ri = r * (0.62f - i * 0.18f)
                                    val tl = Offset(c.x - ri, c.y - ri)
                                    val sz = Size(ri * 2f, ri * 2f)
                                    val ang = i * 48f
                                    drawArc(green, ang, 145f, false, tl, sz, style = Stroke(s * 0.95f, cap = StrokeCap.Round))
                                    drawArc(green.copy(alpha = 0.7f), ang + 180f, 130f, false, tl, sz, style = Stroke(s * 0.95f, cap = StrokeCap.Round))
                                }
                                drawCircle(green, r * 0.09f, c)
                            }
                            "dot_matrix" -> {
                                val cyan = Color(0xFF38BDF8).copy(alpha = aodAlpha)
                                val violet = Color(0xFFE879F9).copy(alpha = aodAlpha)
                                val ringCounts = intArrayOf(12, 8, 5)
                                val ringRadii = floatArrayOf(0.82f, 0.54f, 0.27f)
                                val dotSizes = floatArrayOf(0.072f, 0.065f, 0.058f)
                                for (ring in ringCounts.indices) {
                                    val col = if (ring % 2 == 0) cyan else violet
                                    val rr = r * ringRadii[ring]
                                    val dr = r * dotSizes[ring]
                                    val count = ringCounts[ring]
                                    for (i in 0 until count) {
                                        val ang = (i * (360.0 / count) - 90.0) * PI / 180.0
                                        drawCircle(col, dr, Offset(c.x + (rr * cos(ang)).toFloat(), c.y + (rr * sin(ang)).toFloat()))
                                    }
                                }
                                drawCircle(Color.White.copy(alpha = aodAlpha), r * 0.09f, c)
                            }
                            "circuit_hex" -> {
                                val mint = Color(0xFF50FFBE).copy(alpha = aodAlpha)
                                val scales = floatArrayOf(0.95f, 0.64f, 0.34f)
                                scales.forEachIndexed { idx, sc ->
                                    val hex = androidx.compose.ui.graphics.Path()
                                    val hr = r * sc
                                    for (i in 0 until 6) {
                                        val ang = (i * 60.0 - 30.0) * PI / 180.0
                                        val px = c.x + (hr * cos(ang)).toFloat()
                                        val py = c.y + (hr * sin(ang)).toFloat()
                                        if (i == 0) hex.moveTo(px, py) else hex.lineTo(px, py)
                                    }
                                    hex.close()
                                    drawPath(hex, if (idx == 1) mint.copy(alpha = 0.68f) else mint, style = Stroke(s * (1.05f - idx * 0.15f)))
                                }
                                drawCircle(mint, r * 0.09f, c)
                            }
                            "minimal_core" -> {
                                drawCircle(Color.White.copy(alpha = 0.65f * aodAlpha), r * 0.90f, c, style = Stroke(s * 0.72f))
                                val ri = r * 0.48f
                                val tl = Offset(c.x - ri, c.y - ri)
                                val sz = Size(ri * 2f, ri * 2f)
                                drawArc(Color.White.copy(alpha = aodAlpha), -135f, 95f, false, tl, sz, style = Stroke(s, cap = StrokeCap.Round))
                                drawArc(Color.White.copy(alpha = aodAlpha), 45f, 95f, false, tl, sz, style = Stroke(s, cap = StrokeCap.Round))
                                drawCircle(Color.White.copy(alpha = aodAlpha), r * 0.11f, c)
                            }
                            "star_lens" -> {
                                drawCircle(Color(0xFF7DD3FC).copy(alpha = aodAlpha), r * 0.88f, c, style = Stroke(s * 0.88f))
                                val star = androidx.compose.ui.graphics.Path()
                                val outer = r * 0.64f
                                val inner = r * 0.18f
                                for (i in 0 until 8) {
                                    val rr = if (i % 2 == 0) outer else inner
                                    val ang = (i * 45.0 - 90.0) * PI / 180.0
                                    val px = c.x + (rr * cos(ang)).toFloat()
                                    val py = c.y + (rr * sin(ang)).toFloat()
                                    if (i == 0) star.moveTo(px, py) else star.lineTo(px, py)
                                }
                                star.close()
                                drawPath(star, Color.White.copy(alpha = aodAlpha))
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Shared Live Animated UDFPS Customizer — embedded directly in BOTH Lock Screen Studio & AOD/Effects Studio! */
@Composable
fun UdfpsCustomizerSection(
    prefs: PrefSnapshot,
    onFocusUdfps: () -> Unit = {},
) {
    val context = LocalContext.current
    val resolver = context.contentResolver
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val rawTheme = prefs[Prefs.theme]
    val udfps = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "udfps") }
    val activeIcon = normalizeUdfpsIcon(udfps.optString("icon", "aosp"))
    val customUri = udfps.optString("customUri", "")
    var uploadStatus by remember { mutableStateOf<String?>(null) }
    var customBmp by remember { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(customUri) {
        customBmp =
            withContext(Dispatchers.IO) {
                val f = File(File(context.filesDir, "udfps"), "custom_icon.png")
                if (f.exists()) BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap() else null
            }
    }

    val iconPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri == null) return@rememberLauncherForActivityResult
            scope.launch {
                uploadStatus =
                    withContext(Dispatchers.IO) {
                        val decoded =
                            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                                ?: return@withContext "Could not decode image"
                        // Center-crop square & resize cleanly to 256×256 RGBA PNG
                        val side = minOf(decoded.width, decoded.height).coerceAtLeast(1)
                        val x0 = (decoded.width - side) / 2
                        val y0 = (decoded.height - side) / 2
                        val cropped = Bitmap.createBitmap(decoded, x0, y0, side, side)
                        val scaled = Bitmap.createScaledBitmap(cropped, 256, 256, true)
                        if (cropped !== decoded && cropped !== scaled) cropped.recycle()
                        decoded.recycle()
                        val baos = ByteArrayOutputStream()
                        scaled.compress(Bitmap.CompressFormat.PNG, 100, baos)
                        val pngBytes = baos.toByteArray()
                        if (YasThemeCoreJni.isAvailable) {
                            val ok = YasThemeCoreJni.nativeValidateIconPng(pngBytes)
                            if (ok < 0) {
                                scaled.recycle()
                                return@withContext "Rejected invalid PNG icon"
                            }
                        }
                        val dir = File(context.filesDir, "udfps").apply { mkdirs() }
                        File(dir, "custom_icon.png").writeBytes(pngBytes)
                        val servedUri = YasUdfpsIconProvider.iconUri()
                        YasThemeJson.mutateSection(resolver, "udfps") {
                            it.put("icon", "custom_image")
                            it.put("customUri", servedUri)
                        }
                        withContext(Dispatchers.Main) {
                            customBmp = scaled.asImageBitmap()
                            onFocusUdfps()
                        }
                        "Applied custom UDFPS icon (256×256 PNG)"
                    }
            }
        }

    val inf = rememberInfiniteTransition(label = "udfpsTile")
    val phase by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing)), label = "p")
    val accent = MaterialTheme.colorScheme.primary
    fun tick() = view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)

    StudioCard("UDFPS Fingerprint Sensor") {
        uploadStatus?.let { msg ->
            Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        }
        Text("Interior Glyph Style", style = MaterialTheme.typography.labelMedium)
        val iconOpts =
            listOf(
                "aosp" to "Stock",
                "prism_ridges" to "Prism",
                "emerald_swirl" to "Emerald",
                "dot_matrix" to "Dot Matrix",
                "circuit_hex" to "Hex Core",
                "minimal_core" to "Minimal",
                "star_lens" to "Star Lens",
                "custom_image" to "Custom",
            )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(iconOpts, key = { it.first }) { (id, label) ->
                VisualMiniGlyphTile(
                    label = label,
                    selected = activeIcon == id,
                    onClick = {
                        tick()
                        onFocusUdfps()
                        if (id == "custom_image" && customBmp == null) {
                            iconPicker.launch(arrayOf("image/png", "image/webp", "image/jpeg", "image/*"))
                        } else {
                            YasThemeJson.mutateSection(resolver, "udfps") { it.put("icon", id) }
                        }
                    },
                ) { _ ->
                    UdfpsLiveAnimatedRender(
                        id,
                        "none",
                        phase,
                        accent,
                        mini = true,
                        customBitmap = customBmp,
                        modifier = Modifier.size(34.dp),
                    )
                }
            }
        }
        FilledTonalButton(
            onClick = { iconPicker.launch(arrayOf("image/png", "image/webp", "image/jpeg", "image/*")) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Rounded.Image, null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Upload Custom UDFPS Image (PNG / WebP)")
        }
        Text("Biometric Unlock Animation (12 Styles)", style = MaterialTheme.typography.labelMedium)
        val animOpts =
            listOf(
                "none" to "Off",
                "pulse_ring" to "Pulse",
                "ripple_glass" to "Ripple",
                "prism_burst" to "Prism",
                "cyber_scan" to "Orbit",
                "aura_glow" to "Aura",
                "starlight_vortex" to "Vortex",
                "radar_sweep" to "Radar",
                "energy_helix" to "Helix",
                "quantum_dots" to "Quantum",
                "iris_aperture" to "Iris",
                "warp_bloom" to "Warp",
            )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(animOpts, key = { it.first }) { (id, label) ->
                VisualMiniGlyphTile(
                    label = label,
                    selected = udfps.optString("animation", "none") == id,
                    onClick = {
                        tick()
                        onFocusUdfps()
                        YasThemeJson.mutateSection(resolver, "udfps") { it.put("animation", id) }
                    },
                ) { _ ->
                    UdfpsLiveAnimatedRender(
                        activeIcon,
                        id,
                        phase,
                        accent,
                        mini = true,
                        customBitmap = customBmp,
                        modifier = Modifier.size(36.dp),
                    )
                }
            }
        }
    }
}

/** Dedicated Always-On Display controls (strictly AOD — zero boot/charger/udfps/sound clutter). */
@Composable
fun AodControlsPanel(
    prefs: PrefSnapshot,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val resolver = context.contentResolver
    val view = LocalView.current
    val rawTheme = prefs[Prefs.theme]
    val aod = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "aod") }
    val transitions = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "transitions") }
    var sigDraft by remember(aod.optString("signature", "")) { mutableStateOf(aod.optString("signature", "")) }
    val accent = MaterialTheme.colorScheme.primary
    fun tick() = view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        StudioCard("Display Style & Clock Morph") {
            val aodMode = aod.optString("mode", "partial")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("fullscreen" to "Full-Screen AOD", "partial" to "Partial OLED").forEach { (id, label) ->
                    FilterChip(
                        selected = aodMode == id,
                        onClick = {
                            tick()
                            YasThemeJson.mutateSection(resolver, "aod") { it.put("mode", id) }
                        },
                        label = { Text(label, fontSize = 12.sp) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Text("Lock → AOD Clock Morph", style = MaterialTheme.typography.labelMedium)
            val morphOpts =
                listOf("outline" to "Outline", "thin" to "Thin", "scale_glide" to "Glide", "fade" to "Fade")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                morphOpts.forEach { (id, label) ->
                    FilterChip(
                        selected = aod.optString("clockMorph", "outline") == id,
                        onClick = {
                            tick()
                            YasThemeJson.mutateSection(resolver, "aod") { it.put("clockMorph", id) }
                        },
                        label = { Text(label, fontSize = 11.sp) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Text("AOD Accent Color", style = MaterialTheme.typography.labelMedium)
            val curAodColor = aod.optInt("accentColor", 0)
            val swatches =
                listOf(
                    0,
                    0xFFFFFFFF.toInt(),
                    0xFF93C5FD.toInt(),
                    0xFFA5B4FC.toInt(),
                    0xFFC4B5FD.toInt(),
                    0xFFF0ABFC.toInt(),
                    0xFF6EE7B7.toInt(),
                    0xFFFDE68A.toInt(),
                )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(swatches, key = { it }) { argb ->
                    val sel = curAodColor == argb
                    Box(
                        modifier =
                            Modifier.size(30.dp)
                                .clip(CircleShape)
                                .background(if (argb == 0) accent else Color(argb))
                                .border(
                                    width = if (sel) 2.5.dp else 1.dp,
                                    color = if (sel) MaterialTheme.colorScheme.onSurface else Color.White.copy(alpha = 0.3f),
                                    shape = CircleShape,
                                )
                                .clickable {
                                    tick()
                                    YasThemeJson.mutateSection(resolver, "aod") { it.put("accentColor", argb) }
                                },
                    )
                }
            }
        }

        StudioCard("Displayed Items & Edge Lighting") {
            StudioSwitchRow(
                title = "Show Battery on AOD",
                subtitle = "Display battery level on ambient screen",
                checked = aod.optBoolean("showBattery", true),
                onCheckedChange = { v ->
                    tick()
                    YasThemeJson.mutateSection(resolver, "aod") { it.put("showBattery", v) }
                },
            )
            StudioSwitchRow(
                title = "Show Notifications on AOD",
                subtitle = "Display notification icons on ambient screen",
                checked = aod.optBoolean("showNotifications", true),
                onCheckedChange = { v ->
                    tick()
                    YasThemeJson.mutateSection(resolver, "aod") { it.put("showNotifications", v) }
                },
            )
            StudioSwitchRow(
                title = "AOD Edge Lighting",
                subtitle = "Perimeter pulse when notifications arrive on AOD",
                checked = transitions.optBoolean("edgeLighting", false),
                onCheckedChange = { v ->
                    tick()
                    YasThemeJson.mutateSection(resolver, "transitions") { it.put("edgeLighting", v) }
                },
            )
            OutlinedTextField(
                value = sigDraft,
                onValueChange = { txt ->
                    val trimmed = txt.take(64)
                    sigDraft = trimmed
                    YasThemeJson.mutateSection(resolver, "aod") { it.put("signature", trimmed) }
                },
                label = { Text("AOD Signature Text") },
                placeholder = { Text("Optional signature on Always-On Display") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** Dedicated 120 Hz Screen-Off Cinema Shaders & Screen-On Wake Bloom controls (AOD ON & OFF compatible). */
@Composable
fun ScreenTransitionsControlsPanel(
    prefs: PrefSnapshot,
    modifier: Modifier = Modifier,
) {
    val resolver = LocalContext.current.contentResolver
    val view = LocalView.current
    val rawTheme = prefs[Prefs.theme]
    val transitions = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "transitions") }
    val inf = rememberInfiniteTransition(label = "trTiles")
    val phase by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(2000, easing = LinearEasing)), label = "p")
    fun tick() = view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        StudioCard("Screen-Off Cinema Shader (120 Hz GPU)") {
            Text(
                if (prefs[Prefs.alwaysOn])
                    "AOD is On — runs smoothly via 120 Hz optical scrim directly into AOD Clock Morph."
                else "AOD is Off — runs natively via hardware 120 Hz OpenGL ES ColorFade shaders (GL_LINEAR).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val offOpts =
                listOf(
                    "aosp" to "Stock",
                    "crt_h" to "Beam H",
                    "crt_v" to "Beam V",
                    "scale" to "Cinema Scale",
                    "iris" to "Iris",
                    "shutter" to "Shutter",
                    "blur_fade" to "Soft Veil",
                )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(offOpts, key = { it.first }) { (id, label) ->
                    VisualMiniGlyphTile(
                        label = label,
                        selected = transitions.optString("screenOff", "aosp") == id,
                        onClick = {
                            tick()
                            YasThemeJson.mutateSection(resolver, "transitions") { it.put("screenOff", id) }
                        },
                    ) { tint ->
                        Box(
                            Modifier.size(44.dp, 30.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(Color(0xFF0A0D14)),
                            contentAlignment = Alignment.Center,
                        ) {
                            val t = phase
                            Canvas(Modifier.fillMaxSize().padding(4.dp)) {
                                when (id) {
                                    "crt_h" -> {
                                        val h = (size.height * (1f - t * 0.92f)).coerceAtLeast(1.8.dp.toPx())
                                        drawRect(tint, Offset(0f, (size.height - h) / 2f), Size(size.width, h))
                                    }
                                    "crt_v" -> {
                                        val w = (size.width * (1f - t * 0.92f)).coerceAtLeast(1.8.dp.toPx())
                                        drawRect(tint, Offset((size.width - w) / 2f, 0f), Size(w, size.height))
                                    }
                                    "scale" -> {
                                        val s = (1f - t * 0.55f).coerceAtLeast(0.4f)
                                        val w = size.width * s
                                        val h = size.height * s
                                        drawRoundRect(tint.copy(alpha = 1f - t * 0.7f), Offset((size.width - w) / 2f, (size.height - h) / 2f), Size(w, h), CornerRadius(4.dp.toPx()))
                                    }
                                    "iris" -> {
                                        val r = (size.minDimension * 0.5f * (1f - t)).coerceAtLeast(1.5.dp.toPx())
                                        drawCircle(tint, r, Offset(size.width / 2f, size.height / 2f))
                                    }
                                    "shutter" -> {
                                        val h = (size.height * (1f - t)).coerceAtLeast(1.dp.toPx())
                                        drawRect(tint, Offset(0f, (size.height - h) / 2f), Size(size.width, h))
                                    }
                                    "blur_fade" -> drawRect(tint.copy(alpha = (1f - t).coerceIn(0.1f, 1f)))
                                    else -> drawRect(tint.copy(alpha = 0.35f + (1f - t) * 0.65f))
                                }
                            }
                        }
                    }
                }
            }
        }

        StudioCard("Screen-On Wake Reveal") {
            val onOpts =
                listOf(
                    "aosp" to "Stock",
                    "bloom_power" to "Power Bloom",
                    "bloom_udfps" to "UDFPS Bloom",
                    "fade_zoom" to "Center Zoom",
                    "iris_open" to "Iris Open",
                    "curtain_lift" to "Curtain Lift",
                )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(onOpts, key = { it.first }) { (id, label) ->
                    VisualMiniGlyphTile(
                        label = label,
                        selected = transitions.optString("screenOn", "aosp") == id,
                        onClick = {
                            tick()
                            YasThemeJson.mutateSection(resolver, "transitions") { it.put("screenOn", id) }
                        },
                    ) { tint ->
                        Box(
                            Modifier.size(44.dp, 30.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(Color(0xFF0A0D14)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Canvas(Modifier.fillMaxSize()) {
                                when (id) {
                                    "bloom_power" -> drawCircle(tint.copy(alpha = 1f - phase * 0.55f), size.maxDimension * phase * 0.85f, Offset(size.width, size.height * 0.35f))
                                    "bloom_udfps" -> drawCircle(tint.copy(alpha = 1f - phase * 0.55f), size.maxDimension * phase * 0.85f, Offset(size.width * 0.5f, size.height * 0.85f))
                                    "fade_zoom" -> {
                                        val s = 0.35f + phase * 0.65f
                                        drawRect(tint.copy(alpha = phase), Offset(size.width * (1f - s) / 2f, size.height * (1f - s) / 2f), Size(size.width * s, size.height * s))
                                    }
                                    "iris_open" -> drawCircle(tint, size.minDimension * 0.5f * phase, Offset(size.width / 2f, size.height / 2f), style = Stroke(2.dp.toPx()))
                                    "curtain_lift" -> {
                                        val h = size.height * phase
                                        drawRect(tint.copy(alpha = 0.85f), Offset(0f, (size.height - h) / 2f), Size(size.width, h))
                                    }
                                    else -> drawRect(tint.copy(alpha = phase))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Dedicated Charging Effects panel (Offline Charger + Lock Screen Live Charging style). */
@Composable
fun ChargingEffectsControlsPanel(
    prefs: PrefSnapshot,
    modifier: Modifier = Modifier,
) {
    val resolver = LocalContext.current.contentResolver
    val view = LocalView.current
    val rawTheme = prefs[Prefs.theme]
    val charger = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "charger") }
    val inf = rememberInfiniteTransition(label = "chgTiles")
    val phase by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(2000, easing = LinearEasing)), label = "p")
    val pulse by inf.animateFloat(0.2f, 1f, infiniteRepeatable(tween(950), RepeatMode.Reverse), label = "pl")
    val accent = MaterialTheme.colorScheme.primary
    fun tick() = view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        StudioCard("Powered-Off Charger Animation") {
            val chargerOpts =
                listOf("aosp" to "Stock", "ring_watt" to "Watt Ring", "hyper_orb" to "Orb Pulse", "minimal" to "Minimal")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(chargerOpts, key = { it.first }) { (id, label) ->
                    VisualMiniGlyphTile(
                        label = label,
                        selected = charger.optString("style", "aosp") == id,
                        onClick = {
                            tick()
                            YasThemeJson.mutateSection(resolver, "charger") { it.put("style", id) }
                        },
                    ) { _ ->
                        Box(
                            Modifier.size(44.dp, 32.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF06090F)),
                            contentAlignment = Alignment.Center,
                        ) {
                            OfflineChargerLiveRender(id, phase, pulse, accent, mini = true, Modifier.size(30.dp))
                        }
                    }
                }
            }
        }

        StudioCard("Lock Screen Charging Indication") {
            Text(
                "Displayed right above the fingerprint sensor on Lock Screen & Studio preview.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ChipRow(
                options =
                    listOf(
                        "none" to "Stock",
                        "ring_watt" to "⚡ Live Wattage",
                        "hyper_orb" to "✦ Accent Glow",
                        "minimal" to "Minimal %",
                    ),
                selected = charger.optString("lockStyle", "none"),
                onSelect = { style ->
                    tick()
                    YasThemeJson.mutateSection(resolver, "charger") { it.put("lockStyle", style) }
                },
            )
        }
    }
}

/** Dedicated BootAnimation & Second-0 LiveBoot Console controls. */
@Composable
fun BootLiveBootControlsPanel(
    prefs: PrefSnapshot,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val resolver = context.contentResolver
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val rawTheme = prefs[Prefs.theme]
    val liveboot = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "liveboot") }
    var feedback by remember { mutableStateOf<String?>(null) }
    fun tick() = view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)

    val ythemePicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri == null) return@rememberLauncherForActivityResult
            scope.launch {
                feedback =
                    withContext(Dispatchers.IO) {
                        val bytes =
                            resolver.openInputStream(uri)?.use { it.readBytes() }
                                ?: return@withContext "Failed to read .ytheme pack"
                        if (YasThemeCoreJni.isAvailable) {
                            val entries = YasThemeCoreJni.nativeScanYthemeZip(bytes)
                            if (entries < 0) return@withContext "Rejected invalid .ytheme ZIP"
                            "Validated .ytheme v3 ($entries entries)"
                        } else {
                            "Loaded .ytheme (${bytes.size / 1024} KB)"
                        }
                    }
            }
        }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        feedback?.let { msg ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(msg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
            }
        }

        StudioCard("BootAnimation & Second-0 LiveBoot") {
            StudioSwitchRow(
                title = "LiveBoot Kernel & Logcat Console",
                subtitle = "Streams live from second 0 (Off = plays bootanimation.zip)",
                checked = liveboot.optBoolean("enabled", false),
                onCheckedChange = { v ->
                    tick()
                    YasThemeJson.mutateSection(resolver, "liveboot") { it.put("enabled", v) }
                },
            )
            if (liveboot.optBoolean("enabled", false)) {
                StudioSwitchRow(
                    title = "Stream Kernel Ring Buffer (dmesg)",
                    subtitle = "Starts from kernel sequence 0 on first boot frame",
                    checked = liveboot.optBoolean("showDmesg", true),
                    onCheckedChange = { v ->
                        tick()
                        YasThemeJson.mutateSection(resolver, "liveboot") { it.put("showDmesg", v) }
                    },
                )
                StudioSwitchRow(
                    title = "Stream Android System Log (logcat)",
                    subtitle = "Main, System, Events & Crash buffers live",
                    checked = liveboot.optBoolean("showLogcat", true),
                    onCheckedChange = { v ->
                        tick()
                        YasThemeJson.mutateSection(resolver, "liveboot") { it.put("showLogcat", v) }
                    },
                )
                StudioSwitchRow(
                    title = "Color-Coded Log Levels",
                    subtitle = "Red errors · amber warn · cyan info · green kernel",
                    checked = liveboot.optBoolean("colorCoded", true),
                    onCheckedChange = { v ->
                        tick()
                        YasThemeJson.mutateSection(resolver, "liveboot") { it.put("colorCoded", v) }
                    },
                )
                Text("Minimum Logcat Level", style = MaterialTheme.typography.labelMedium)
                val curLvl = liveboot.optString("minLevel", "V").uppercase()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("V", "D", "I", "W", "E").forEach { lvl ->
                        FilterChip(
                            selected = curLvl == lvl,
                            onClick = {
                                tick()
                                YasThemeJson.mutateSection(resolver, "liveboot") { it.put("minLevel", lvl) }
                            },
                            label = { Text(lvl, fontSize = 12.sp) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Text("Console Font Scale", style = MaterialTheme.typography.labelMedium)
                val curScale = liveboot.optInt("fontScale", 1)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0 to "Compact", 1 to "Medium", 2 to "Large").forEach { (id, label) ->
                        FilterChip(
                            selected = curScale == id,
                            onClick = {
                                tick()
                                YasThemeJson.mutateSection(resolver, "liveboot") { it.put("fontScale", id) }
                            },
                            label = { Text(label, fontSize = 12.sp) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            FilledTonalButton(
                onClick = { ythemePicker.launch(arrayOf("application/zip", "application/octet-stream")) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.FolderZip, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Import .ytheme v3 Pack")
            }
        }
    }
}

/** Dedicated System Sounds controls. */
@Composable
fun SystemSoundsControlsPanel(
    prefs: PrefSnapshot,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val resolver = context.contentResolver
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val rawTheme = prefs[Prefs.theme]
    val sounds = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "sounds") }
    var feedback by remember { mutableStateOf<String?>(null) }
    fun tick() = view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)

    val soundPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri == null) return@rememberLauncherForActivityResult
            scope.launch {
                feedback =
                    withContext(Dispatchers.IO) {
                        val bytes =
                            resolver.openInputStream(uri)?.use { it.readBytes() }
                                ?: return@withContext "Failed to read sound clip"
                        if (YasThemeCoreJni.isAvailable) {
                            val ms = YasThemeCoreJni.nativeValidateAudio(bytes)
                            if (ms < 0) return@withContext "Rejected (must be WAV/Ogg <= 512KB & <= 3.0s)"
                        }
                        val dir = File(context.filesDir, "sounds").apply { mkdirs() }
                        val out = File(dir, "custom_wake.ogg")
                        out.writeBytes(bytes)
                        YasThemeJson.mutateSection(resolver, "sounds") {
                            it.put("preset", "custom")
                            it.put("customWakePath", out.absolutePath)
                        }
                        "Applied sound clip (${bytes.size / 1024} KB)"
                    }
            }
        }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        feedback?.let { msg ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(msg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
            }
        }
        StudioCard("System Sounds") {
            ChipRow(
                options =
                    listOf("aosp" to "Stock", "hyperos" to "Glass", "coloros" to "Nature", "ios" to "Chime", "retro" to "Retro", "custom" to "Custom"),
                selected = sounds.optString("preset", "aosp"),
                onSelect = { preset ->
                    tick()
                    YasThemeJson.mutateSection(resolver, "sounds") { it.put("preset", preset) }
                },
            )
            StudioSwitchRow(
                title = "Wake Sound",
                subtitle = "Tone when waking display",
                checked = sounds.optBoolean("wakeEnabled", false),
                onCheckedChange = { v ->
                    tick()
                    YasThemeJson.mutateSection(resolver, "sounds") { it.put("wakeEnabled", v) }
                },
            )
            StudioSwitchRow(
                title = "Sleep / Lock Sound",
                subtitle = "Sound on screen off / lock",
                checked = sounds.optBoolean("sleepEnabled", true),
                onCheckedChange = { v ->
                    tick()
                    YasThemeJson.mutateSection(resolver, "sounds") { it.put("sleepEnabled", v) }
                },
            )
            StudioSwitchRow(
                title = "Charging Plug Sound",
                subtitle = "Chime on charger connect",
                checked = sounds.optBoolean("chargingEnabled", true),
                onCheckedChange = { v ->
                    tick()
                    YasThemeJson.mutateSection(resolver, "sounds") { it.put("chargingEnabled", v) }
                },
            )
            FilledTonalButton(
                onClick = { soundPicker.launch(arrayOf("audio/ogg", "audio/wav", "audio/*")) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.AudioFile, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Import Sound (.ogg / .wav)")
            }
        }
    }
}
