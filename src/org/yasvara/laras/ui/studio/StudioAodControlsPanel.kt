/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.yasvara.laras.ui.studio


import android.graphics.BitmapFactory
import android.net.Uri
import android.view.HapticFeedbackConstants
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
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.yasvara.laras.catalog.Prefs
import org.yasvara.laras.data.PrefSnapshot
import org.yasvara.laras.data.theme.YasThemeJson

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

