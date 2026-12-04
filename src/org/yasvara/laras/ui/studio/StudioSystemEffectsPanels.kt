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
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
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
import kotlin.math.min
import kotlin.math.roundToInt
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

/** Reusable per-component color swatch picker (`0` = Auto theme accent, else custom ARGB). */
@Composable
fun ComponentColorPaletteRow(
    title: String,
    selectedArgb: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val accent = MaterialTheme.colorScheme.primary
    val swatches = remember {
        listOf(
            0 to "Auto",
            0xFFFFFFFF.toInt() to "White",
            0xFF7DD3FC.toInt() to "Cyan",
            0xFF60A5FA.toInt() to "Blue",
            0xFFA78BFA.toInt() to "Violet",
            0xFFF472B6.toInt() to "Rose",
            0xFFFB7185.toInt() to "Coral",
            0xFFFDE047.toInt() to "Gold",
            0xFF34D399.toInt() to "Mint",
            0xFFFDBA74.toInt() to "Peach",
            0xFF18181B.toInt() to "Ink",
        )
    }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.labelMedium)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(swatches, key = { it.first }) { (argb, label) ->
                val sel = selectedArgb == argb
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Box(
                        modifier =
                            Modifier.size(30.dp)
                                .clip(CircleShape)
                                .background(
                                    if (argb == 0) accent else Color(argb)
                                )
                                .border(
                                    width = if (sel) 2.5.dp else 1.dp,
                                    color = if (sel) MaterialTheme.colorScheme.onSurface else Color.White.copy(alpha = 0.28f),
                                    shape = CircleShape,
                                )
                                .clickable {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    onSelect(argb)
                                },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (argb == 0) {
                            Text("A", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimary)
                        }
                    }
                    Text(
                        text = label,
                        fontSize = 9.sp,
                        color = if (sel) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** Shared Live Animated UDFPS Customizer — embedded directly in BOTH Lock Screen Studio & AOD/Effects Studio! */
@Composable
fun UdfpsCustomizerSection(
    prefs: PrefSnapshot,
    transform: ClockTransformModel? = null,
    onCommitTransform: ((ClockTransformModel) -> Unit)? = null,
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
        Text("Flagship GPU Biometric Unlock Animation", style = MaterialTheme.typography.labelMedium)
        val rawAnim = udfps.optString("animation", "none").lowercase()
        val activeAnim = when (rawAnim) {
            "pulse_ring", "warp_bloom" -> "aurora_bloom"
            "prism_burst", "iris_aperture" -> "starlight_burst"
            "starlight_vortex", "energy_helix" -> "neon_vortex"
            "ripple_glass" -> "liquid_ripple"
            "cyber_scan", "radar_sweep" -> "cyber_hex"
            "aura_glow", "quantum_dots" -> "cosmos_nebula"
            else -> rawAnim
        }
        val activeColorArgb = transform?.udfpsColor?.takeIf { it != 0 } ?: udfps.optInt("color", 0)
        val previewTint = if (activeColorArgb != 0) Color(activeColorArgb) else accent
        val animOpts =
            listOf(
                "none" to "Stock",
                "aurora_bloom" to "Aurora",
                "starlight_burst" to "Starlight",
                "neon_vortex" to "Vortex",
                "liquid_ripple" to "Mercury",
                "cyber_hex" to "Matrix",
                "cosmos_nebula" to "Nebula",
            )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(animOpts, key = { it.first }) { (id, label) ->
                VisualMiniGlyphTile(
                    label = label,
                    selected = activeAnim == id,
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
                        previewTint,
                        mini = true,
                        customBitmap = customBmp,
                        modifier = Modifier.size(44.dp),
                    )
                }
            }
        }
        ComponentColorPaletteRow(
            title = "Biometric Icon & Glow Color",
            selectedArgb = activeColorArgb,
            onSelect = { argb ->
                onFocusUdfps()
                YasThemeJson.mutateSection(resolver, "udfps") { it.put("color", argb) }
                if (transform != null && onCommitTransform != null) {
                    onCommitTransform(transform.copy(udfpsColor = argb))
                }
            },
        )
    }
}

/** Dedicated Always-On Display controls: wallpaper modes (incl. custom photo), independent AOD clock & date morphing, accent & edge lighting. */
@Composable
fun AodControlsPanel(
    prefs: PrefSnapshot,
    transform: ClockTransformModel = ClockTransformModel.DEFAULT,
    onDraftTransform: ((ClockTransformModel) -> Unit)? = null,
    onCommitTransform: ((ClockTransformModel) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val resolver = context.contentResolver
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val rawTheme = prefs[Prefs.theme]
    val aod = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "aod") }
    val transitions = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "transitions") }
    var sigDraft by remember(aod.optString("signature", "")) { mutableStateOf(aod.optString("signature", "")) }
    var customWallStatus by remember { mutableStateOf<String?>(null) }
    val accent = MaterialTheme.colorScheme.primary
    fun tick() = view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)

    val aodWallPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri == null) return@rememberLauncherForActivityResult
            scope.launch {
                val contentUri = withContext(Dispatchers.IO) {
                    org.yasvara.laras.data.theme.YasStudioMediaProvider.saveAodWallpaper(context, uri)
                }
                if (contentUri != null) {
                    YasThemeJson.mutateSection(resolver, "aod") {
                        it.put("mode", "partial")
                        it.put("wallpaperMode", "custom")
                        it.put("wallpaperPath", contentUri)
                    }
                    customWallStatus = "Custom AOD wallpaper applied"
                }
            }
        }

    val aodWallpaperPath = aod.optString("wallpaperPath", "")
    var customWallThumb by remember(aodWallpaperPath) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(aodWallpaperPath) {
        if (aodWallpaperPath.isBlank()) {
            customWallThumb = null
        } else {
            customWallThumb = withContext(Dispatchers.IO) {
                runCatching {
                    val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                    val bmp =
                        if (aodWallpaperPath.startsWith("content://")) {
                            context.contentResolver.openInputStream(Uri.parse(aodWallpaperPath))?.use {
                                BitmapFactory.decodeStream(it, null, opts)
                            }
                        } else {
                            File(aodWallpaperPath).takeIf { it.exists() }?.inputStream()?.use {
                                BitmapFactory.decodeStream(it, null, opts)
                            }
                        }
                    bmp?.asImageBitmap()
                }.getOrNull()
            }
        }
    }

    val curAodColor = aod.optInt("accentColor", 0)
    val aodAccentUi = if (curAodColor != 0) Color(curAodColor) else Color.White
    val curMorph = aod.optString("clockMorph", "outline")
    val morphTransition = rememberInfiniteTransition(label = "aodMorphPreview")
    val morphPhase by morphTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "aodMorphPhase",
    )

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        StudioCard("AOD Wallpaper & Surface Mode") {
            val aodMode = aod.optString("wallpaperMode", "").ifBlank { aod.optString("mode", "partial") }
            val modeOpts = listOf(
                "partial" to "Partial OLED",
                "fullscreen" to "Dim Lock Wall",
                "depth_oled" to "Depth Cutout",
                "custom" to "Custom Photo",
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(modeOpts, key = { it.first }) { (id, label) ->
                    val sel = aodMode == id
                    Surface(
                        onClick = {
                            tick()
                            if (id == "custom" && aodWallpaperPath.isBlank()) {
                                aodWallPicker.launch(arrayOf("image/*"))
                            } else {
                                YasThemeJson.mutateSection(resolver, "aod") {
                                    it.put("mode", if (id == "fullscreen") "fullscreen" else "partial")
                                    it.put("wallpaperMode", id)
                                    if (id == "custom" && !aodWallpaperPath.startsWith("content://") && aodWallpaperPath.contains("/files/aod/")) {
                                        val fileName = File(aodWallpaperPath).name
                                        if (fileName.isNotBlank()) {
                                            org.yasvara.laras.data.theme.YasStudioMediaProvider.ensureAodWallpaperInDeviceStorage(context, fileName)
                                            it.put(
                                                "wallpaperPath",
                                                org.yasvara.laras.data.theme.YasStudioMediaProvider.aodWallpaperUri(fileName),
                                            )
                                        }
                                    }
                                }
                            }
                        },
                        shape = RoundedCornerShape(16.dp),
                        color = if (sel) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f) else Color(0xFF0A0A0D),
                        modifier =
                            Modifier.width(84.dp)
                                .border(
                                    width = if (sel) 1.8.dp else 1.dp,
                                    color = if (sel) accent else Color.White.copy(alpha = 0.12f),
                                    shape = RoundedCornerShape(16.dp),
                                ),
                    ) {
                        Column(
                            modifier = Modifier.padding(6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Box(
                                modifier =
                                    Modifier.fillMaxWidth()
                                        .height(68.dp)
                                        .clip(RoundedCornerShape(11.dp))
                                        .background(Color.Black),
                                contentAlignment = Alignment.Center,
                            ) {
                                when (id) {
                                    "fullscreen" -> {
                                        Box(
                                            Modifier.fillMaxSize().background(
                                                Brush.verticalGradient(
                                                    listOf(
                                                        accent.copy(alpha = 0.28f),
                                                        Color(0xFF1A1C26),
                                                        Color(0xFF0B0C10),
                                                    )
                                                )
                                            )
                                        )
                                    }
                                    "custom" -> {
                                        val thumb = customWallThumb
                                        if (thumb != null) {
                                            Image(
                                                bitmap = thumb,
                                                contentDescription = null,
                                                contentScale = ContentScale.Crop,
                                                alpha = 0.72f,
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                        } else {
                                            Box(
                                                Modifier.fillMaxSize().background(
                                                    Brush.linearGradient(
                                                        listOf(Color(0xFF1E293B), Color(0xFF0F172A))
                                                    )
                                                )
                                            )
                                        }
                                    }
                                    "depth_oled" -> {
                                        Canvas(Modifier.fillMaxSize()) {
                                            // Mini OLED depth cutout silhouette layered with outline clock
                                            val cx = size.width * 0.56f
                                            val headR = size.width * 0.18f
                                            drawCircle(
                                                color = accent.copy(alpha = 0.55f),
                                                radius = headR,
                                                center = Offset(cx, size.height * 0.52f),
                                            )
                                            drawOval(
                                                color = accent.copy(alpha = 0.42f),
                                                topLeft = Offset(cx - size.width * 0.28f, size.height * 0.64f),
                                                size = Size(size.width * 0.56f, size.height * 0.44f),
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = "10:00",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Light,
                                    color = aodAccentUi.copy(alpha = 0.92f),
                                )
                            }
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                maxLines = 1,
                                color = if (sel) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            FilledTonalButton(
                onClick = { aodWallPicker.launch(arrayOf("image/*")) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.Image, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Pick Custom AOD Wallpaper")
            }
            customWallStatus?.let { msg ->
                Text(msg, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
        }

        // Dedicated AOD <-> Lock Screen Sync Lock & Independent Clock + Date Positioning
        if (onCommitTransform != null) {
            val draftFn = onDraftTransform ?: onCommitTransform
            val anyCustomAod = transform.aodCustomClock || transform.aodCustomDate
            StudioCard("AOD Layout & Lock Screen Sync") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color =
                        if (!anyCustomAod) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                        else MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.40f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            if (!anyCustomAod) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                            null,
                            Modifier.size(18.dp),
                            tint = accent,
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (!anyCustomAod) "Synced with Lock Screen" else "Independent AOD Layout Active",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                if (!anyCustomAod) "Lock Screen changes keep AOD aligned automatically."
                                else "AOD Clock/Date moves smoothly from Lock Screen into custom AOD.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (anyCustomAod) {
                            TextButton(
                                onClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                                    onCommitTransform(
                                        transform
                                            .resetTarget(LockEditableTarget.CLOCK, isAod = true)
                                            .resetTarget(LockEditableTarget.DATE, isAod = true)
                                    )
                                }
                            ) {
                                Text("Sync All", fontSize = 12.sp)
                            }
                        }
                    }
                }

                StudioSwitchRow(
                    title = "Independent AOD Clock Position & Size",
                    subtitle =
                        if (transform.aodCustomClock) "Unlocked — drag clock on AOD canvas or fine-tune below"
                        else "Locked to Lock Screen clock position & size",
                    checked = transform.aodCustomClock,
                    onCheckedChange = { enable ->
                        tick()
                        if (enable) {
                            onCommitTransform(transform.updateClockForMode(isAod = true))
                        } else {
                            onCommitTransform(transform.resetTarget(LockEditableTarget.CLOCK, isAod = true))
                        }
                    },
                )
                if (transform.aodCustomClock) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("AOD Clock Height", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text("${"%.2f".format(transform.aodScaleY)}×", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium)
                    }
                    Slider(
                        value = transform.aodScaleY,
                        onValueChange = { draftFn(transform.updateClockForMode(isAod = true, sy = it)) },
                        onValueChangeFinished = { onCommitTransform(transform) },
                        valueRange = 0.35f..4.60f,
                    )
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("AOD Clock Width", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text("${"%.2f".format(transform.aodScaleX)}×", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium)
                    }
                    Slider(
                        value = transform.aodScaleX,
                        onValueChange = { draftFn(transform.updateClockForMode(isAod = true, sx = it)) },
                        onValueChangeFinished = { onCommitTransform(transform) },
                        valueRange = 0.35f..3.00f,
                    )
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("AOD Clock Offset Y", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text("${transform.aodOffsetYDp.roundToInt()} dp", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium)
                    }
                    Slider(
                        value = transform.aodOffsetYDp,
                        onValueChange = { draftFn(transform.updateClockForMode(isAod = true, oy = it)) },
                        onValueChangeFinished = { onCommitTransform(transform) },
                        valueRange = -420f..600f,
                    )
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("AOD Clock Offset X", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text("${transform.aodOffsetXDp.roundToInt()} dp", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium)
                    }
                    Slider(
                        value = transform.aodOffsetXDp,
                        onValueChange = { draftFn(transform.updateClockForMode(isAod = true, ox = it)) },
                        onValueChangeFinished = { onCommitTransform(transform) },
                        valueRange = -240f..240f,
                    )
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("AOD Clock Rotation", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text("${transform.aodRotationDeg.roundToInt()}°", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium)
                    }
                    Slider(
                        value = transform.aodRotationDeg,
                        onValueChange = { draftFn(transform.updateClockForMode(isAod = true, rot = it)) },
                        onValueChangeFinished = { onCommitTransform(transform) },
                        valueRange = -180f..180f,
                    )
                    TextButton(
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                            onCommitTransform(transform.resetTarget(LockEditableTarget.CLOCK, isAod = true))
                        },
                        modifier = Modifier.align(Alignment.End),
                    ) {
                        Icon(Icons.Rounded.Lock, null, Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Sync AOD Clock to Lock Screen")
                    }
                }

                StudioSwitchRow(
                    title = "Independent AOD Date Position & Size",
                    subtitle =
                        if (transform.aodCustomDate) "Unlocked — drag date on AOD canvas or fine-tune below"
                        else "Locked to Lock Screen date position & size",
                    checked = transform.aodCustomDate,
                    onCheckedChange = { enable ->
                        tick()
                        if (enable) {
                            onCommitTransform(transform.updateDateForMode(isAod = true))
                        } else {
                            onCommitTransform(transform.resetTarget(LockEditableTarget.DATE, isAod = true))
                        }
                    },
                )
                if (transform.aodCustomDate) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("AOD Date Offset X", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text("${transform.aodDateOffsetXDp.roundToInt()} dp", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium)
                    }
                    Slider(
                        value = transform.aodDateOffsetXDp,
                        onValueChange = { draftFn(transform.updateDateForMode(isAod = true, dx = it)) },
                        onValueChangeFinished = { onCommitTransform(transform) },
                        valueRange = -220f..220f,
                    )
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("AOD Date Offset Y", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text("${transform.aodDateOffsetYDp.roundToInt()} dp", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium)
                    }
                    Slider(
                        value = transform.aodDateOffsetYDp,
                        onValueChange = { draftFn(transform.updateDateForMode(isAod = true, dy = it)) },
                        onValueChangeFinished = { onCommitTransform(transform) },
                        valueRange = -280f..520f,
                    )
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("AOD Date Scale", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text("${(transform.aodDateScale * 100).roundToInt()}%", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium)
                    }
                    Slider(
                        value = transform.aodDateScale,
                        onValueChange = { draftFn(transform.updateDateForMode(isAod = true, sc = it)) },
                        onValueChangeFinished = { onCommitTransform(transform) },
                        valueRange = 0.55f..2.00f,
                    )
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("AOD Date Rotation", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text("${transform.aodDateRotationDeg.roundToInt()}°", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium)
                    }
                    Slider(
                        value = transform.aodDateRotationDeg,
                        onValueChange = { draftFn(transform.updateDateForMode(isAod = true, rot = it)) },
                        onValueChangeFinished = { onCommitTransform(transform) },
                        valueRange = -35f..35f,
                    )
                    TextButton(
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                            onCommitTransform(transform.resetTarget(LockEditableTarget.DATE, isAod = true))
                        },
                        modifier = Modifier.align(Alignment.End),
                    ) {
                        Icon(Icons.Rounded.Lock, null, Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Sync AOD Date to Lock Screen")
                    }
                }
            }
        }

        StudioCard("AOD Clock, Date & Morph Style") {
            Text(
                "Real-time OLED visual previews — SystemUI smoothly morphs Lock Screen into your chosen AOD clock, date, and curve.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Text("AOD Clock Face", style = MaterialTheme.typography.labelMedium)
            val curAodClock = aod.optString("clockFace", "same")
            val previewTime = remember {
                val cal = java.util.Calendar.getInstance().apply {
                    set(java.util.Calendar.HOUR_OF_DAY, 10)
                    set(java.util.Calendar.MINUTE, 0)
                    set(java.util.Calendar.SECOND, 0)
                }
                org.yasvara.clocks.ClockTime(
                    date = cal.time,
                    timeZone = android.icu.util.TimeZone.getDefault(),
                    is24Hour = true,
                    locale = Locale.getDefault(),
                )
            }
            val aodLook = when (curMorph) {
                "outline" -> org.yasvara.clocks.AodLook.OUTLINE
                "thin" -> org.yasvara.clocks.AodLook.THIN
                else -> org.yasvara.clocks.AodLook.SAME
            }
            val aodClockColors = remember(curAodColor) {
                val argb = if (curAodColor != 0) curAodColor else android.graphics.Color.WHITE
                org.yasvara.clocks.ClockColors(
                    main = argb,
                    accent = argb,
                    muted = 0xFFB0B0B0.toInt(),
                    container = android.graphics.Color.TRANSPARENT,
                    onContainer = argb,
                    mainEnd = argb,
                )
            }
            val aodClocks = remember(context) {
                buildList {
                    add(null to ("same" to "Same as Lock"))
                    org.yasvara.clocks.YasvaraClockProvider.DESIGNS.forEach { design ->
                        val name = runCatching { context.getString(design.name) }.getOrDefault(design.id)
                        add(design to (design.id to name))
                    }
                }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(aodClocks, key = { it.second.first }) { (design, meta) ->
                    val (id, label) = meta
                    val sel = curAodClock.equals(id, ignoreCase = true)
                    Surface(
                        onClick = {
                            tick()
                            YasThemeJson.mutateSection(resolver, "aod") { it.put("clockFace", id) }
                        },
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF070709),
                        modifier =
                            Modifier.width(92.dp)
                                .border(
                                    width = if (sel) 1.8.dp else 1.dp,
                                    color = if (sel) accent else Color.White.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(16.dp),
                                ),
                    ) {
                        Column(
                            modifier = Modifier.padding(7.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Box(
                                modifier =
                                    Modifier.fillMaxWidth()
                                        .height(62.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color.Black),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (design == null) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Icon(
                                            Icons.Rounded.Lock,
                                            null,
                                            Modifier.size(18.dp),
                                            tint = aodAccentUi.copy(alpha = 0.9f),
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text("Mirror", fontSize = 10.sp, color = Color.White.copy(alpha = 0.7f))
                                    }
                                } else {
                                    Canvas(Modifier.fillMaxSize().padding(6.dp)) {
                                        val frame = org.yasvara.clocks.ClockFrame(
                                            time = previewTime,
                                            previous = null,
                                            change = 1f,
                                            style = org.yasvara.clocks.ClockStyle(aod = aodLook),
                                            colors = aodClockColors,
                                            doze = 1f,
                                            isLarge = true,
                                            density = density,
                                        )
                                        val aspect = design.aspect.coerceIn(0.35f, 2.2f)
                                        val boxW = min(size.width, size.height / aspect)
                                        val boxH = boxW * aspect
                                        val left = (size.width - boxW) * 0.5f
                                        val top = (size.height - boxH) * 0.5f
                                        drawIntoCanvas { canvas ->
                                            val nc = canvas.nativeCanvas
                                            nc.save()
                                            nc.translate(left, top)
                                            runCatching { design.drawLarge(nc, frame, boxW, boxH) }
                                            nc.restore()
                                        }
                                    }
                                }
                            }
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                maxLines = 1,
                                color = if (sel) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            Text("AOD Date Style", style = MaterialTheme.typography.labelMedium)
            val curAodDate = transform.aodDateStyle.ifBlank { aod.optString("dateStyle", "same") }
            val aodDates = listOf(
                Triple("same", "Same as Lock", "Mirror"),
                Triple("stock", "Stock", "Wed, Dec 2"),
                Triple("full", "Editorial", "Wednesday, Dec 2"),
                Triple("pill", "Glass Pill", "WED · DEC 2"),
                Triple("stacked", "Cal Card", "02\nDEC"),
                Triple("slash", "Numeric", "12 / 02"),
                Triple("mono", "Tech Mono", "WED 12/02"),
                Triple("hidden", "Hidden", ""),
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(aodDates, key = { it.first }) { (id, label, sample) ->
                    val sel = curAodDate == id
                    Surface(
                        onClick = {
                            tick()
                            YasThemeJson.mutateSection(resolver, "aod") { it.put("dateStyle", id) }
                            onCommitTransform?.invoke(transform.copy(aodDateStyle = id))
                        },
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF070709),
                        modifier =
                            Modifier.border(
                                width = if (sel) 1.8.dp else 1.dp,
                                color = if (sel) accent else Color.White.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(16.dp),
                            ),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Box(
                                modifier =
                                    Modifier.height(34.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color.Black)
                                        .padding(horizontal = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                when (id) {
                                    "same" -> Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(Icons.Rounded.Lock, null, Modifier.size(12.dp), tint = aodAccentUi)
                                        Text("Mirror Lock", fontSize = 11.sp, color = aodAccentUi)
                                    }
                                    "pill" -> Box(
                                        modifier =
                                            Modifier.clip(CircleShape)
                                                .background(Color.White.copy(alpha = 0.08f))
                                                .border(1.dp, aodAccentUi.copy(alpha = 0.5f), CircleShape)
                                                .padding(horizontal = 8.dp, vertical = 3.dp),
                                    ) {
                                        Text(
                                            text = sample,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = aodAccentUi,
                                            maxLines = 1,
                                        )
                                    }
                                    "stacked" -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text("02", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = aodAccentUi, lineHeight = 12.sp)
                                        Text("DEC", fontSize = 8.sp, fontWeight = FontWeight.Medium, color = aodAccentUi.copy(alpha = 0.72f), lineHeight = 9.sp)
                                    }
                                    "hidden" -> Icon(
                                        Icons.Rounded.VisibilityOff,
                                        null,
                                        Modifier.size(16.dp),
                                        tint = Color.White.copy(alpha = 0.55f),
                                    )
                                    else -> Text(
                                        text = sample,
                                        fontSize = 11.sp,
                                        fontFamily = if (id == "mono") FontFamily.Monospace else FontFamily.SansSerif,
                                        fontWeight = if (id == "full") FontWeight.Light else FontWeight.Medium,
                                        color = aodAccentUi,
                                        maxLines = 1,
                                    )
                                }
                            }
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                color = if (sel) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            Text("Lock → AOD Morph & Curve", style = MaterialTheme.typography.labelMedium)
            val morphOpts =
                listOf("outline" to "Outline", "thin" to "Thin", "scale_glide" to "Glide", "fade" to "Fade")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                morphOpts.forEach { (id, label) ->
                    val sel = curMorph == id
                    Surface(
                        onClick = {
                            tick()
                            YasThemeJson.mutateSection(resolver, "aod") { it.put("clockMorph", id) }
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF070709),
                        modifier =
                            Modifier.weight(1f)
                                .border(
                                    width = if (sel) 1.8.dp else 1.dp,
                                    color = if (sel) accent else Color.White.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(14.dp),
                                ),
                    ) {
                        Column(
                            modifier = Modifier.padding(6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            // Live animated OLED morph preview + bezier easing curve graph!
                            Canvas(
                                modifier =
                                    Modifier.fillMaxWidth()
                                        .height(60.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(Color.Black),
                            ) {
                                val t = morphPhase
                                val smooth = t * t * (3f - 2f * t)
                                val w = size.width
                                val h = size.height
                                val accentArgb = aodAccentUi.toArgb()

                                // Top zone (0..62%): real animated "10:00" morph rendering
                                drawIntoCanvas { c ->
                                    val nc = c.nativeCanvas
                                    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                                        textAlign = android.graphics.Paint.Align.CENTER
                                        textSize = h * 0.30f
                                        color = accentArgb
                                    }
                                    val cy = h * 0.42f
                                    when (id) {
                                        "outline" -> {
                                            paint.style = android.graphics.Paint.Style.FILL
                                            paint.alpha = ((1f - smooth) * 245f).toInt().coerceIn(0, 255)
                                            nc.drawText("10:00", w * 0.5f, cy, paint)
                                            paint.style = android.graphics.Paint.Style.STROKE
                                            paint.strokeWidth = 1.4f * density
                                            paint.alpha = (smooth * 245f).toInt().coerceIn(0, 255)
                                            nc.drawText("10:00", w * 0.5f, cy, paint)
                                        }
                                        "thin" -> {
                                            paint.style = android.graphics.Paint.Style.FILL_AND_STROKE
                                            paint.strokeWidth = (1.5f * (1f - smooth)) * density
                                            paint.alpha = (255 - (smooth * 55f).toInt()).coerceIn(140, 255)
                                            nc.drawText("10:00", w * 0.5f, cy, paint)
                                        }
                                        "scale_glide" -> {
                                            nc.save()
                                            val sc = 1f - 0.22f * smooth
                                            val dy = h * 0.14f * smooth
                                            nc.translate(w * 0.5f, cy + dy)
                                            nc.scale(sc, sc)
                                            paint.style = android.graphics.Paint.Style.FILL
                                            paint.alpha = 230
                                            nc.drawText("10:00", 0f, 0f, paint)
                                            nc.restore()
                                        }
                                        else -> { // fade
                                            paint.style = android.graphics.Paint.Style.FILL
                                            paint.alpha = (245 - smooth * 145f).toInt().coerceIn(60, 255)
                                            nc.drawText("10:00", w * 0.5f, cy, paint)
                                        }
                                    }
                                }

                                // Bottom zone (66..92%): live easing curve graph + animated progress dot
                                val gx0 = w * 0.12f
                                val gx1 = w * 0.88f
                                val gyBot = h * 0.90f
                                val gyTop = h * 0.64f
                                val gw = gx1 - gx0
                                val gh = gyBot - gyTop

                                fun evalCurve(u: Float): Float = when (id) {
                                    "outline" -> u * u * (3f - 2f * u) // smoothstep
                                    "thin" -> 1f - (1f - u) * (1f - u) * (1f - u) // ease-out cubic
                                    "scale_glide" -> {
                                        // spring-like overshoot glide
                                        val s = u * u * (3f - 2f * u)
                                        (s + 0.14f * sin(u * PI.toFloat())).coerceIn(0f, 1.05f)
                                    }
                                    else -> u // linear fade
                                }

                                val curvePath = Path()
                                val steps = 20
                                for (i in 0..steps) {
                                    val u = i / steps.toFloat()
                                    val px = gx0 + gw * u
                                    val py = gyBot - gh * evalCurve(u)
                                    if (i == 0) curvePath.moveTo(px, py) else curvePath.lineTo(px, py)
                                }
                                drawPath(
                                    path = curvePath,
                                    color = (if (sel) accent else Color.White).copy(alpha = 0.55f),
                                    style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round),
                                )
                                val dotX = gx0 + gw * t
                                val dotY = gyBot - gh * evalCurve(t)
                                drawCircle(
                                    color = if (sel) accent else Color.White,
                                    radius = 2.8.dp.toPx(),
                                    center = Offset(dotX, dotY),
                                )
                            }
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                color = if (sel) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            Text("AOD Accent Color", style = MaterialTheme.typography.labelMedium)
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

/** Dedicated Offline Charging controls (strictly powered-off charger themes; Lock Screen charging lives in Lock Screen Studio). */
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
        StudioCard("Offline Charging Theme (Powered-Off)") {
            Text(
                "Displayed by the standalone charger daemon when charging while powered off. Lock Screen charging indicator is customized directly inside Lock Screen Studio.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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
    }
}

/** Lock Screen Charging Indication customizer (embedded directly inside Lock Screen Studio). */
@Composable
fun LockScreenChargingCustomizerSection(
    prefs: PrefSnapshot,
    transform: ClockTransformModel,
    onDraftTransform: (ClockTransformModel) -> Unit,
    onCommitTransform: (ClockTransformModel) -> Unit,
    modifier: Modifier = Modifier,
) {
    val resolver = LocalContext.current.contentResolver
    val view = LocalView.current
    val rawTheme = prefs[Prefs.theme]
    val charger = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "charger") }
    fun tick() = view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        StudioCard("Lock Screen Charging Style") {
            Text(
                "Drag, resize, rotate, or change layer order directly on the Lock Screen canvas.",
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
            ComponentColorPaletteRow(
                title = "Charging Text Color",
                selectedArgb = transform.chargeColor,
                onSelect = { argb -> onCommitTransform(transform.copy(chargeColor = argb)) },
            )
        }
        StudioCard("Charging Size & Rotation") {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Scale", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text("${(transform.chargeScale * 100).toInt()}%", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium)
            }
            Slider(
                value = transform.chargeScale,
                onValueChange = { onDraftTransform(transform.copy(chargeScale = it)) },
                onValueChangeFinished = { onCommitTransform(transform) },
                valueRange = 0.65f..1.60f,
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Rotation", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text("${transform.chargeRotationDeg.toInt()}°", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium)
            }
            Slider(
                value = transform.chargeRotationDeg,
                onValueChange = { onDraftTransform(transform.copy(chargeRotationDeg = it)) },
                onValueChangeFinished = { onCommitTransform(transform) },
                valueRange = -20f..20f,
            )
            TextButton(
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                    onCommitTransform(transform.resetTarget(LockEditableTarget.CHARGING))
                },
                modifier = Modifier.align(Alignment.End),
            ) {
                Icon(Icons.Rounded.RestartAlt, null, Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Reset Charging")
            }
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

/**
 * Multi-Photo Sticker Manager for BOTH Lock Screen & AOD:
 * Upload 1, 2, 3+ photos / transparent PNG stickers that become independent selectable, draggable,
 * resizable, rotatable, and Photoshop-layerable canvas components!
 */
@Composable
fun LockStickersInspectorSection(
    transform: ClockTransformModel,
    selectedStickerId: String?,
    onSelectSticker: (String?) -> Unit,
    onAddPhotoSticker: () -> Unit,
    onDraftTransform: (ClockTransformModel) -> Unit,
    onCommitTransform: (ClockTransformModel) -> Unit,
    onDeleteSticker: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    fun tick() = view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    val activeSticker =
        transform.stickers.firstOrNull { it.id == selectedStickerId }
            ?: transform.stickers.firstOrNull()

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        StudioCard("Photo Stickers (${transform.stickers.size})") {
            Text(
                "Upload 1 or more photos / PNG stickers — tap, drag, resize, rotate, and reorder in Layers on both Lock Screen & AOD.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FilledTonalButton(
                onClick = {
                    tick()
                    onAddPhotoSticker()
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.AddPhotoAlternate, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Add Photo / Sticker")
            }

            if (transform.stickers.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(transform.stickers.withIndex().toList(), key = { it.value.id }) { (idx, stk) ->
                        val selected = activeSticker?.id == stk.id
                        FilterChip(
                            selected = selected,
                            onClick = {
                                tick()
                                onSelectSticker(stk.id)
                            },
                            leadingIcon = { Icon(Icons.Rounded.Image, null, Modifier.size(15.dp)) },
                            label = { Text("Photo ${idx + 1}", fontSize = 12.sp) },
                        )
                    }
                }
            }
        }

        if (activeSticker != null) {
            StudioCard("Selected Photo Options") {
                Text("Frame Shape", style = MaterialTheme.typography.labelMedium)
                val shapes = listOf(
                    0f to "Original (PNG)",
                    22f to "Rounded",
                    999f to "Circle",
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(shapes, key = { it.first }) { (corner, label) ->
                        val sel = when (corner) {
                            0f -> activeSticker.cornerDp < 1f
                            999f -> activeSticker.cornerDp >= 500f
                            else -> activeSticker.cornerDp in 1f..499f
                        }
                        FilterChip(
                            selected = sel,
                            onClick = {
                                tick()
                                onCommitTransform(
                                    transform.updateSticker(activeSticker.id) { it.copy(cornerDp = corner) }
                                )
                            },
                            label = { Text(label, fontSize = 12.sp) },
                        )
                    }
                }

                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Opacity", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "${(activeSticker.opacity * 100).roundToInt()}%",
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
                Slider(
                    value = activeSticker.opacity,
                    onValueChange = { op ->
                        onDraftTransform(transform.updateSticker(activeSticker.id) { it.copy(opacity = op) })
                    },
                    onValueChangeFinished = { onCommitTransform(transform) },
                    valueRange = 0.15f..1f,
                )

                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Base Size", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "${activeSticker.sizeDp.roundToInt()} dp",
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
                Slider(
                    value = activeSticker.sizeDp,
                    onValueChange = { sz ->
                        onDraftTransform(transform.updateSticker(activeSticker.id) { it.copy(sizeDp = sz) })
                    },
                    onValueChangeFinished = { onCommitTransform(transform) },
                    valueRange = 64f..320f,
                )

                StudioSwitchRow(
                    title = "Show on Lock Screen",
                    subtitle = "Display this photo when display is awake",
                    checked = activeSticker.showInLock,
                    onCheckedChange = { v ->
                        tick()
                        onCommitTransform(transform.updateSticker(activeSticker.id) { it.copy(showInLock = v) })
                    },
                )
                StudioSwitchRow(
                    title = "Show on Always-On Display",
                    subtitle = "Display this photo on OLED AOD",
                    checked = activeSticker.showInAod,
                    onCheckedChange = { v ->
                        tick()
                        onCommitTransform(transform.updateSticker(activeSticker.id) { it.copy(showInAod = v) })
                    },
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilledTonalButton(
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                            onCommitTransform(
                                transform.resetTarget(LockEditableTarget.STICKER, stickerId = activeSticker.id)
                            )
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.RestartAlt, null, Modifier.size(17.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Reset Photo")
                    }
                    FilledTonalButton(
                        onClick = {
                            tick()
                            onDeleteSticker(activeSticker.id)
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, null, Modifier.size(17.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Remove")
                    }
                }
            }
        }
    }
}
