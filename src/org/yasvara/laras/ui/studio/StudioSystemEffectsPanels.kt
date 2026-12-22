/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.yasvara.laras.ui.studio


import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.Settings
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.yasvara.laras.catalog.Prefs
import org.yasvara.laras.data.PrefSnapshot
import org.yasvara.laras.data.theme.YasThemeJson
import org.yasvara.laras.data.theme.YasStudioMediaProvider
import org.yasvara.laras.data.theme.YasUdfpsIconProvider
import org.yasvara.theme.YasThemeCoreJni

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
                val deFile = File(File(context.createDeviceProtectedStorageContext().filesDir, "udfps"), "custom_icon.png")
                val ceFile = File(File(context.filesDir, "udfps"), "custom_icon.png")
                val f = if (deFile.exists()) deFile else ceFile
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
                        val deDir = File(context.createDeviceProtectedStorageContext().filesDir, "udfps").apply { mkdirs() }
                        File(deDir, "custom_icon.png").writeBytes(pngBytes)
                        val ceDir = File(context.filesDir, "udfps").apply { mkdirs() }
                        File(ceDir, "custom_icon.png").writeBytes(pngBytes)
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
    var sysLockSoundEnabled by remember(rawTheme) {
        mutableStateOf(
            runCatching {
                Settings.System.getInt(resolver, Settings.System.LOCKSCREEN_SOUNDS_ENABLED, 1) != 0
            }.getOrDefault(true)
        )
    }
    var sysChargeSoundEnabled by remember(rawTheme) {
        mutableStateOf(
            runCatching {
                Settings.Secure.getInt(resolver, Settings.Secure.CHARGING_SOUNDS_ENABLED, 1) != 0
            }.getOrDefault(true)
        )
    }
    val activePreset = sounds.optString("preset", "aosp")
    val customWakePath = sounds.optString("customWakePath", "")
    val wakeEnabled = sounds.optBoolean("wakeEnabled", false)
    val sleepEnabled = sounds.optBoolean("sleepEnabled", true) && sysLockSoundEnabled
    val chargingEnabled = sounds.optBoolean("chargingEnabled", true) && sysChargeSoundEnabled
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
                        val servedUri =
                            YasStudioMediaProvider.saveSound(context, bytes, "custom_wake.ogg")
                                ?: return@withContext "Failed to store sound clip"
                        YasThemeJson.mutateSection(resolver, "sounds") {
                            it.put("preset", "custom")
                            it.put("wakeEnabled", true)
                            it.put("customWakePath", servedUri)
                        }
                        "Applied custom wake sound (${bytes.size / 1024} KB)"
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
                selected = activePreset,
                onSelect = { preset ->
                    tick()
                    YasThemeJson.mutateSection(resolver, "sounds") {
                        it.put("preset", preset)
                        if (preset == "aosp") {
                            it.put("wakeEnabled", false)
                            it.put("customWakePath", "")
                        }
                    }
                    if (preset == "aosp" && customWakePath.isNotBlank()) {
                        YasStudioMediaProvider.deleteSoundFile(context, "custom_wake.ogg")
                    }
                },
            )
            StudioSwitchRow(
                title = "Wake Sound",
                subtitle = "Tone when waking display",
                checked = wakeEnabled,
                onCheckedChange = { v ->
                    tick()
                    YasThemeJson.mutateSection(resolver, "sounds") { it.put("wakeEnabled", v) }
                },
            )
            StudioSwitchRow(
                title = "Sleep / Lock Sound",
                subtitle = if (sleepEnabled) "Sound on screen off / lock" else "Silences both custom & stock lock sounds",
                checked = sleepEnabled,
                onCheckedChange = { v ->
                    tick()
                    sysLockSoundEnabled = v
                    runCatching {
                        Settings.System.putInt(
                            resolver,
                            Settings.System.LOCKSCREEN_SOUNDS_ENABLED,
                            if (v) 1 else 0,
                        )
                    }
                    YasThemeJson.mutateSection(resolver, "sounds") { it.put("sleepEnabled", v) }
                },
            )
            StudioSwitchRow(
                title = "Charging Plug Sound",
                subtitle = if (chargingEnabled) "Chime on charger connect" else "Silences both custom & stock charging sounds",
                checked = chargingEnabled,
                onCheckedChange = { v ->
                    tick()
                    sysChargeSoundEnabled = v
                    runCatching {
                        Settings.Secure.putInt(
                            resolver,
                            Settings.Secure.CHARGING_SOUNDS_ENABLED,
                            if (v) 1 else 0,
                        )
                    }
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
            if (activePreset != "aosp" || customWakePath.isNotBlank() || wakeEnabled) {
                TextButton(
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                        YasStudioMediaProvider.deleteSoundFile(context, "custom_wake.ogg")
                        YasThemeJson.mutateSection(resolver, "sounds") {
                            it.put("preset", "aosp")
                            it.put("wakeEnabled", false)
                            it.put("customWakePath", "")
                        }
                        feedback = "Reset system sounds to Stock"
                    },
                    modifier = Modifier.align(Alignment.End),
                ) {
                    Icon(Icons.Rounded.RestartAlt, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Reset to Stock")
                }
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
