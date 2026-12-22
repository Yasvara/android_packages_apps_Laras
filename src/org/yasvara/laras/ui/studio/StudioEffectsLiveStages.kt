/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.yasvara.laras.ui.studio


import android.graphics.BitmapFactory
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
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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
import kotlinx.coroutines.withContext
import org.yasvara.laras.catalog.Prefs
import org.yasvara.laras.data.PrefSnapshot
import org.yasvara.laras.data.theme.YasThemeJson
import org.yasvara.laras.ui.preview.DeviceState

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
    val udfpsAnim = udfps.optString("animation", "none")
    val customUdfpsUri = udfps.optString("customUri", "")
    val chargerStyle = charger.optString("style", "aosp")
    val lockChargeStyle = charger.optString("lockStyle", "none")

    var customUdfpsBmp by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(customUdfpsUri) {
        customUdfpsBmp =
            withContext(Dispatchers.IO) {
                val deFile = File(File(context.createDeviceProtectedStorageContext().filesDir, "udfps"), "custom_icon.png")
                val ceFile = File(File(context.filesDir, "udfps"), "custom_icon.png")
                val f = if (deFile.exists()) deFile else ceFile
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
                val showDmesg = liveboot.optBoolean("showDmesg", true)
                val showLogcat = liveboot.optBoolean("showLogcat", true)
                val minLevel = liveboot.optInt("minLevel", 1)
                val fontScale = liveboot.optInt("fontScale", 1)
                val customBootZip = liveboot.optString("customBootZip", "").ifBlank { null }
                if (isLiveBoot) {
                    RealLiveBootStage(
                        showDmesg = showDmesg,
                        showLogcat = showLogcat,
                        colorCoded = colorCoded,
                        minLevel = minLevel,
                        fontScale = fontScale,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    RealBootAnimationStage(
                        customZipUri = customBootZip,
                        isPlaying = true,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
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
                        Text(
                            "OFFLINE CHARGER · ${chargerStyle.uppercase()}",
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        )
                    }
                }
            }
            EffectsStageMode.MORPH -> {
                // Real 120 Hz OpenGL ES 2.0 ColorFade shader running on user's live wallpaper!
                var scrubOverride by remember { mutableStateOf<Float?>(null) }
                var autoLoop by remember { mutableStateOf(true) }
                val animatedLevel = when {
                    scrubOverride != null -> scrubOverride!!
                    !autoLoop -> 1f
                    phase < 0.45f -> (1f - (phase / 0.45f)).coerceIn(0f, 1f)
                    phase < 0.58f -> 0f
                    else -> ((phase - 0.58f) / 0.42f).coerceIn(0f, 1f)
                }
                Box(Modifier.fillMaxSize()) {
                    ColorFadeGlPreview(
                        wallpaper = device.wallpaper,
                        modeId = screenOffStyle,
                        level = animatedLevel,
                        modifier = Modifier.fillMaxSize(),
                    )
                    // Floating interactive GLSL scrubber + mode badge
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = Color(0xCC0D1117),
                        contentColor = Color.White,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .statusBarsPadding()
                            .padding(top = 66.dp, start = 16.dp, end = 16.dp)
                            .fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "GLSL ES 2.0 · ${screenOffStyle.uppercase()} · ${(animatedLevel * 100).toInt()}%",
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = Color(0xFF93C5FD),
                                )
                                FilterChip(
                                    selected = scrubOverride == null && autoLoop,
                                    onClick = {
                                        scrubOverride = null
                                        autoLoop = !autoLoop
                                    },
                                    label = { Text(if (scrubOverride == null && autoLoop) "Auto" else "Play", fontSize = 11.sp) },
                                )
                            }
                            Slider(
                                value = animatedLevel,
                                onValueChange = {
                                    autoLoop = false
                                    scrubOverride = it
                                },
                                valueRange = 0f..1f,
                            )
                        }
                    }
                }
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

internal fun normalizeUdfpsIcon(raw: String): String =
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
                    "aurora_bloom", "pulse_ring", "warp_bloom" -> {
                        val breathe = 0.5f + 0.5f * sin(phase * 2.0 * PI).toFloat()
                        val haloR = (baseR + (maxR - baseR) * (0.65f + 0.35f * breathe))
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(Color.White.copy(alpha = 0.45f), animTint.copy(alpha = 0.50f), Color(0xFFC084FC).copy(alpha = 0.25f), Color.Transparent),
                                center = c,
                                radius = haloR,
                            ),
                            radius = haloR,
                            center = c,
                        )
                        drawCircle(
                            brush = Brush.sweepGradient(listOf(animTint, Color(0xFFC084FC), Color.White, Color(0xFF34D399), animTint), center = c),
                            radius = baseR * 1.18f,
                            center = c,
                            style = Stroke(stroke * 1.15f),
                        )
                        val waveR = baseR + (maxR - baseR) * phase
                        drawCircle(Color.White.copy(alpha = (1f - phase) * 0.85f), waveR, c, style = Stroke(stroke * 0.7f))
                        for (i in 0 until 8) {
                            val u = (phase + i / 8f) % 1f
                            val pr = baseR + (maxR - baseR) * u
                            val ang = (i * 45.0 + phase * 60.0) * PI / 180.0
                            drawCircle(
                                Color.White.copy(alpha = sin(u * PI).toFloat() * 0.9f),
                                (if (mini) 1.2.dp else 2.4.dp).toPx(),
                                Offset(c.x + (pr * cos(ang)).toFloat(), c.y + (pr * sin(ang)).toFloat()),
                            )
                        }
                    }
                    "starlight_burst", "prism_burst", "iris_aperture" -> {
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(Color.White.copy(alpha = 0.55f), Color(0xFFFDE047).copy(alpha = 0.45f), Color.Transparent),
                                center = c,
                                radius = maxR,
                            ),
                            radius = maxR,
                            center = c,
                        )
                        for (i in 0 until 12) {
                            val u = (phase + if (i % 2 == 0) 0f else 0.25f) % 1f
                            val innerR = baseR * 0.88f
                            val outerR = baseR + (maxR - baseR) * (1f - (1f - u) * (1f - u))
                            val ang = (i * 30.0 + phase * 20.0) * PI / 180.0
                            val ca = cos(ang).toFloat()
                            val sa = sin(ang).toFloat()
                            val col = if (i % 2 == 0) Color(0xFFFDE047) else Color(0xFF7DD3FC)
                            drawLine(
                                color = col.copy(alpha = sin(u * PI).toFloat().coerceIn(0f, 1f)),
                                start = Offset(c.x + innerR * ca, c.y + innerR * sa),
                                end = Offset(c.x + outerR * ca, c.y + outerR * sa),
                                strokeWidth = stroke * (if (i % 2 == 0) 1.15f else 0.7f),
                                cap = StrokeCap.Round,
                            )
                        }
                    }
                    "neon_vortex", "starlight_vortex", "energy_helix" -> {
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(animTint.copy(alpha = 0.45f), Color(0xFFE879F9).copy(alpha = 0.25f), Color.Transparent),
                                center = c,
                                radius = maxR,
                            ),
                            radius = maxR,
                            center = c,
                        )
                        val spin = phase * 2.0 * PI
                        for (arm in 0 until 3) {
                            val pth = Path()
                            val col = if (arm % 2 == 0) animTint else Color(0xFFE879F9)
                            for (s in 0..16) {
                                val u = s / 16f
                                val sr = baseR * 0.9f + (maxR - baseR * 0.9f) * u
                                val ang = spin + arm * (2.0 * PI / 3.0) + u * 2.2
                                val px = c.x + (sr * cos(ang)).toFloat()
                                val py = c.y + (sr * sin(ang)).toFloat()
                                if (s == 0) pth.moveTo(px, py) else pth.lineTo(px, py)
                            }
                            drawPath(pth, col.copy(alpha = 0.85f), style = Stroke(stroke, cap = StrokeCap.Round))
                        }
                    }
                    "liquid_ripple", "ripple_glass" -> {
                        repeat(3) { k ->
                            val pk = (phase + k * 0.33f) % 1f
                            val rk = baseR + (maxR - baseR) * (1f - (1f - pk) * (1f - pk))
                            val a = sin(pk * PI).toFloat() * 0.85f
                            drawCircle(Color(0xFFBAE6FD).copy(alpha = a * 0.55f), rk, c, style = Stroke(stroke * 1.4f))
                            drawCircle(Color.White.copy(alpha = a), rk, c, style = Stroke(stroke * 0.7f))
                        }
                    }
                    "cyber_hex", "cyber_scan", "radar_sweep" -> {
                        drawCircle(
                            brush = Brush.sweepGradient(
                                listOf(Color.Transparent, Color.Transparent, Color(0xFF34D399).copy(alpha = 0.55f), Color.Transparent),
                                center = c,
                            ),
                            radius = maxR,
                            center = c,
                        )
                        repeat(2) { k ->
                            val pk = (phase + k * 0.5f) % 1f
                            val hr = baseR + (maxR - baseR) * pk
                            val hex = Path()
                            for (i in 0 until 6) {
                                val ang = (i * 60.0 - 30.0 + pk * 25.0) * PI / 180.0
                                val px = c.x + (hr * cos(ang)).toFloat()
                                val py = c.y + (hr * sin(ang)).toFloat()
                                if (i == 0) hex.moveTo(px, py) else hex.lineTo(px, py)
                            }
                            hex.close()
                            drawPath(hex, Color(0xFF34D399).copy(alpha = (1f - pk) * 0.9f), style = Stroke(stroke * 0.85f))
                        }
                    }
                    else -> { // cosmos_nebula / aura_glow / quantum_dots
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(Color.White.copy(alpha = 0.45f), Color(0xFFF472B6).copy(alpha = 0.48f), Color(0xFF6366F1).copy(alpha = 0.32f), Color.Transparent),
                                center = c,
                                radius = maxR,
                            ),
                            radius = maxR,
                            center = c,
                        )
                        val rr = baseR + (maxR - baseR) * 0.55f
                        drawArc(Color.White.copy(alpha = 0.85f), phase * 360f, 120f, false, Offset(c.x - rr, c.y - rr), Size(rr * 2f, rr * 2f), style = Stroke(stroke * 0.85f, cap = StrokeCap.Round))
                        for (i in 0 until 10) {
                            val ang = (i * 36.0 + phase * 40.0) * PI / 180.0
                            val sr = baseR + (maxR - baseR) * ((i * 29 % 100) / 100f)
                            drawCircle(Color.White.copy(alpha = 0.8f), (if (mini) 1.0.dp else 2.0.dp).toPx(), Offset(c.x + (sr * cos(ang)).toFloat(), c.y + (sr * sin(ang)).toFloat()))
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

