/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.yasvara.laras.ui.studio

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.rounded.AirplanemodeActive
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DataSaverOn
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Hd
import androidx.compose.material.icons.rounded.Headset
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SignalCellular4Bar
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.NetworkCell
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import org.yasvara.laras.catalog.BatteryPercent
import org.yasvara.laras.catalog.BatteryStyle
import org.yasvara.laras.catalog.Prefs
import org.yasvara.laras.catalog.SampleKind
import org.yasvara.laras.catalog.StatusIconSet
import org.yasvara.laras.data.PrefEditor
import org.yasvara.laras.data.PrefSnapshot
import org.yasvara.laras.data.theme.YasThemeJson
import org.yasvara.laras.ui.components.ChoiceButtons
import org.yasvara.laras.ui.preview.LocalStatusBarSamples

/**
 * Clean-room visual preview renderers for Yasvara Studio.
 * Every visual option renders its real appearance BEFORE the user taps it — zero bare text chips.
 */

@Composable
fun SignalVectorPreview(
    setId: String,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val heights = listOf(0.28f, 0.50f, 0.74f, 1.0f)
        when (setId) {
            "aosp" -> {
                val p =
                    Path().apply {
                        moveTo(w * 0.08f, h * 0.92f)
                        lineTo(w * 0.92f, h * 0.92f)
                        lineTo(w * 0.92f, h * 0.12f)
                        close()
                    }
                drawPath(p, tint)
            }
            "yas-hyperos4" -> {
                // Bold rounded HyperOS 4 bars
                val barW = w * 0.19f
                val gap = (w - barW * 4f) / 3f
                heights.forEachIndexed { i, f ->
                    val bh = (h * (0.28f + 0.72f * f)).coerceAtLeast(barW)
                    drawRoundRect(
                        color = tint,
                        topLeft = Offset(i * (barW + gap), h - bh),
                        size = Size(barW, bh),
                        cornerRadius = CornerRadius(barW * 0.36f),
                    )
                }
            }
            "yas-coloros16" -> {
                // Slender semi-square bars with airy spacing
                val barW = w * 0.135f
                val gap = (w - barW * 4f) / 3f
                heights.forEachIndexed { i, f ->
                    val bh = h * (0.22f + 0.78f * f)
                    drawRoundRect(
                        color = tint,
                        topLeft = Offset(i * (barW + gap), h - bh),
                        size = Size(barW, bh),
                        cornerRadius = CornerRadius(barW * 0.2f),
                    )
                }
            }
            "yas-ios" -> {
                // Thick steep full-pill capsules
                val barW = w * 0.175f
                val gap = (w - barW * 4f) / 3f
                val iosH = listOf(0.32f, 0.52f, 0.76f, 1.0f)
                iosH.forEachIndexed { i, f ->
                    val bh = (h * f).coerceAtLeast(barW)
                    drawRoundRect(
                        color = tint,
                        topLeft = Offset(i * (barW + gap), h - bh),
                        size = Size(barW, bh),
                        cornerRadius = CornerRadius(barW / 2f),
                    )
                }
            }
            "yas-dots" -> {
                val r = w * 0.095f
                val gap = (w - r * 8f) / 3f
                repeat(4) { i ->
                    drawCircle(
                        color = tint,
                        radius = r,
                        center = Offset(r + i * (r * 2f + gap), h * 0.55f),
                    )
                }
            }
            "yas-wedge" -> {
                val barW = w * 0.16f
                val gap = (w - barW * 4f) / 3f
                heights.forEachIndexed { i, f ->
                    val bh = h * f
                    val p =
                        Path().apply {
                            val x = i * (barW + gap)
                            moveTo(x, h)
                            lineTo(x + barW, h)
                            lineTo(x + barW, h - bh)
                            lineTo(x, h - bh * 0.78f)
                            close()
                        }
                    drawPath(p, tint)
                }
            }
            "yas-outline",
            "yas-mono-thin" -> {
                val stroke = if (setId == "yas-mono-thin") 1.1f else 1.6f
                val barW = w * 0.16f
                val gap = (w - barW * 4f) / 3f
                heights.forEachIndexed { i, f ->
                    val bh = h * f
                    drawRoundRect(
                        color = tint,
                        topLeft = Offset(i * (barW + gap), h - bh),
                        size = Size(barW, bh),
                        cornerRadius = CornerRadius(barW * 0.25f),
                        style = Stroke(width = stroke.dp.toPx()),
                    )
                }
            }
            else -> {
                // yas-blocks
                val barW = w * 0.18f
                val gap = (w - barW * 4f) / 3f
                heights.forEachIndexed { i, f ->
                    val bh = h * f
                    drawRect(
                        color = tint,
                        topLeft = Offset(i * (barW + gap), h - bh),
                        size = Size(barW, bh),
                    )
                }
            }
        }
    }
}

@Composable
fun WifiVectorPreview(
    setId: String,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h * 0.84f
        val strokeWidth =
            when (setId) {
                "yas-mono-thin" -> 1.1.dp.toPx()
                "yas-coloros16" -> 1.4.dp.toPx()
                "yas-ios",
                "yas-hyperos4" -> 2.1.dp.toPx()
                else -> 1.7.dp.toPx()
            }
        val cap = if (setId == "yas-blocks" || setId == "yas-coloros16") StrokeCap.Butt else StrokeCap.Round
        if (setId == "aosp") {
            val p =
                Path().apply {
                    moveTo(cx, cy)
                    lineTo(w * 0.08f, h * 0.28f)
                    quadraticTo(cx, -h * 0.04f, w * 0.92f, h * 0.28f)
                    close()
                }
            drawPath(p, tint)
            return@Canvas
        }
        val radii = listOf(h * 0.72f, h * 0.48f)
        radii.forEach { r ->
            drawArc(
                color = tint,
                startAngle = 225f,
                sweepAngle = 90f,
                useCenter = false,
                topLeft = Offset(cx - r, cy - r),
                size = Size(r * 2f, r * 2f),
                style = Stroke(width = strokeWidth, cap = cap),
            )
        }
        drawCircle(
            color = tint,
            radius = (strokeWidth * 0.72f).coerceAtLeast(1.3.dp.toPx()),
            center = Offset(cx, cy - strokeWidth * 0.3f),
        )
    }
}

@Composable
fun VolteVectorPreview(
    styleId: String,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    val tight =
        androidx.compose.ui.text.TextStyle(
            platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false)
        )
    when (styleId) {
        "hidden" -> {
            Box(
                modifier
                    .height(16.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .border(1.dp, tint.copy(alpha = 0.4f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "OFF",
                    style = tight.copy(fontSize = 7.5.sp, lineHeight = 8.sp, fontWeight = FontWeight.Bold),
                    color = tint.copy(alpha = 0.6f),
                    maxLines = 1,
                )
            }
        }
        "filled_hd" -> {
            Box(
                modifier
                    .height(16.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(tint)
                    .padding(horizontal = 4.5.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "HD",
                    style = tight.copy(fontSize = 8.5.sp, lineHeight = 9.sp, fontWeight = FontWeight.ExtraBold),
                    color = if (tint.luminance() > 0.5f) Color.Black else Color.White,
                    maxLines = 1,
                )
            }
        }
        "coloros_hd" -> {
            Box(
                modifier
                    .height(16.dp)
                    .clip(RoundedCornerShape(3.5.dp))
                    .border(1.dp, tint, RoundedCornerShape(3.5.dp))
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "HD",
                    style = tight.copy(fontSize = 8.sp, lineHeight = 8.5.sp, fontWeight = FontWeight.SemiBold),
                    color = tint,
                    maxLines = 1,
                )
            }
        }
        "volte_box",
        "volte" -> {
            Column(
                modifier
                    .height(17.dp)
                    .clip(RoundedCornerShape(3.5.dp))
                    .border(1.dp, tint, RoundedCornerShape(3.5.dp))
                    .padding(horizontal = 3.5.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text("Vo", style = tight.copy(fontSize = 5.5.sp, lineHeight = 6.sp, fontWeight = FontWeight.Bold), color = tint, maxLines = 1)
                Text("LTE", style = tight.copy(fontSize = 5.sp, lineHeight = 5.5.sp, fontWeight = FontWeight.ExtraBold), color = tint, maxLines = 1)
            }
        }
        "hd_minimal" -> {
            Box(modifier.height(16.dp).padding(horizontal = 2.dp), contentAlignment = Alignment.Center) {
                Text(
                    "HD",
                    style = tight.copy(fontSize = 9.sp, lineHeight = 9.5.sp, fontWeight = FontWeight.Black),
                    color = tint,
                    maxLines = 1,
                )
            }
        }
        else -> {
            // hyperos_hd / pill_hd
            Box(
                modifier
                    .height(16.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .border(1.3.dp, tint, RoundedCornerShape(5.dp))
                    .padding(horizontal = 4.5.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "HD",
                    style = tight.copy(fontSize = 8.5.sp, lineHeight = 9.sp, fontWeight = FontWeight.ExtraBold),
                    color = tint,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
fun BatteryVectorPreview(
    style: BatteryStyle,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    val tight =
        androidx.compose.ui.text.TextStyle(
            platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false)
        )
    val onFill = if (tint.luminance() > 0.5f) Color.Black else Color.White
    when (style) {
        BatteryStyle.HYPEROS4 -> {
            Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(1.5.dp)) {
                Box(
                    Modifier.width(28.dp).height(15.dp).clip(RoundedCornerShape(4.5.dp)).background(tint),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "86",
                        style = tight.copy(fontSize = 9.sp, lineHeight = 9.sp, fontWeight = FontWeight.Black),
                        color = onFill,
                        maxLines = 1,
                    )
                }
                Box(Modifier.width(2.2.dp).height(6.dp).clip(RoundedCornerShape(1.dp)).background(tint.copy(alpha = 0.72f)))
            }
        }
        BatteryStyle.COLOROS16 -> {
            Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(1.5.dp)) {
                Box(
                    Modifier.width(29.dp)
                        .height(15.dp)
                        .clip(RoundedCornerShape(3.5.dp))
                        .border(1.25.dp, tint, RoundedCornerShape(3.5.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.fillMaxSize().padding(1.5.dp).clip(RoundedCornerShape(2.dp)).background(tint.copy(alpha = 0.25f)))
                    Text(
                        "86",
                        style = tight.copy(fontSize = 9.sp, lineHeight = 9.sp, fontWeight = FontWeight.Bold),
                        color = tint,
                        maxLines = 1,
                    )
                }
                Box(Modifier.width(2.dp).height(6.dp).background(tint.copy(alpha = 0.78f)))
            }
        }
        BatteryStyle.IOS,
        BatteryStyle.CAPSULE -> {
            Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(1.5.dp)) {
                Box(
                    Modifier.width(30.dp).height(15.dp).clip(CircleShape).background(tint),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "86",
                        style = tight.copy(fontSize = 9.sp, lineHeight = 9.sp, fontWeight = FontWeight.ExtraBold),
                        color = onFill,
                        maxLines = 1,
                    )
                }
                if (style == BatteryStyle.IOS) {
                    Box(Modifier.width(2.dp).height(5.5.dp).clip(CircleShape).background(tint.copy(alpha = 0.72f)))
                }
            }
        }
        BatteryStyle.RING,
        BatteryStyle.CIRCLE,
        BatteryStyle.DOTTED -> {
            Canvas(modifier.size(16.dp)) {
                val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                drawArc(tint.copy(alpha = 0.25f), 0f, 360f, false, style = stroke)
                drawArc(tint, -90f, 300f, false, style = stroke)
            }
        }
        BatteryStyle.SEGMENTS -> {
            Row(modifier, horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                repeat(4) { i ->
                    Box(
                        Modifier.width(4.5.dp)
                            .height(10.dp)
                            .clip(RoundedCornerShape(1.5.dp))
                            .background(if (i < 3) tint else tint.copy(alpha = 0.3f))
                    )
                }
            }
        }
        BatteryStyle.TEXT,
        BatteryStyle.GLYPH -> {
            Text(
                if (style == BatteryStyle.TEXT) "86%" else "⚡86",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = tint,
                modifier = modifier,
            )
        }
        else -> {
            // ICON (portrait AOSP)
            Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.width(5.dp).height(2.dp).background(tint))
                Box(
                    Modifier.width(10.dp)
                        .height(13.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .border(1.2.dp, tint, RoundedCornerShape(2.dp))
                        .padding(1.5.dp),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Box(Modifier.fillMaxWidth().height(8.dp).background(tint))
                }
            }
        }
    }
}

/**
 * Live visual Clock Effect Picker (`Solid` / `Blend` / `Overlap` / `Gradient`) — renders
 * an actual miniature `"09"` preview inside each tile so users immediately see how each effect behaves!
 */
@Composable
fun ClockEffectVisualGrid(
    selected: String,
    accent: Color,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val items =
        listOf(
            "solid" to "Solid",
            "glass" to "Glass",
            "blend" to "Blend",
            "overlap" to "Overlap",
            "gradient" to "Gradient",
        )
    Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { (id, label) ->
            val isSelected = selected == id
            val borderColor by animateColorAsState(
                if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                label = "effectBorder",
            )
            Column(
                modifier =
                    Modifier.weight(1f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            else MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f)
                        )
                        .border(2.dp, borderColor, RoundedCornerShape(18.dp))
                        .clickable { onSelect(id) }
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    modifier =
                        Modifier.fillMaxWidth()
                            .padding(horizontal = 4.dp)
                            .height(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        accent.copy(alpha = 0.55f),
                                        MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f),
                                        Color(0xFF1A1C24),
                                    )
                                )
                            ),
                    contentAlignment = Alignment.Center,
                ) {
                    when (id) {
                        "solid" -> {
                            Text("09", fontSize = 22.sp, fontWeight = FontWeight.Black, color = Color.White)
                        }
                        "glass" -> {
                            Box(
                                modifier =
                                    Modifier.clip(RoundedCornerShape(8.dp))
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(Color.White.copy(alpha = 0.32f), accent.copy(alpha = 0.18f))
                                            )
                                        )
                                        .border(
                                            1.dp,
                                            Brush.linearGradient(
                                                listOf(Color.White.copy(alpha = 0.85f), Color.White.copy(alpha = 0.22f))
                                            ),
                                            RoundedCornerShape(8.dp),
                                        )
                                        .padding(horizontal = 6.dp, vertical = 1.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    "09",
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Black,
                                    color = Color.White.copy(alpha = 0.86f),
                                )
                            }
                        }
                        "blend" -> {
                            Text(
                                "09",
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Black,
                                color = Color.White.copy(alpha = 0.52f),
                            )
                        }
                        "overlap" -> {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    "09",
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Black,
                                    color = accent.copy(alpha = 0.85f),
                                    modifier = Modifier.padding(start = 4.dp, top = 2.dp),
                                )
                                Text(
                                    "09",
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Black,
                                    color = Color.White.copy(alpha = 0.88f),
                                )
                            }
                        }
                        "gradient" -> {
                            Text(
                                "09",
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Black,
                                style =
                                    MaterialTheme.typography.headlineSmall.copy(
                                        brush = Brush.verticalGradient(listOf(Color.White, accent))
                                    ),
                            )
                        }
                    }
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

private data class SlotSpec(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val kind: SlotKind = SlotKind.BLACKLIST,
)

private enum class SlotKind { BLACKLIST, NOTIF_ICONS, NETWORK_TYPE, VOLTE, TRAFFIC, WATT }

private val ALL_STATUS_SLOTS =
    listOf(
        SlotSpec("clock", "Clock", Icons.Rounded.Schedule),
        SlotSpec("notif_icons", "Notifs", Icons.Rounded.Notifications, SlotKind.NOTIF_ICONS),
        SlotSpec("mobile", "Signal", Icons.Rounded.SignalCellular4Bar),
        SlotSpec("net_type", "5G/LTE", Icons.Rounded.NetworkCell, SlotKind.NETWORK_TYPE),
        SlotSpec("volte", "HD/VoLTE", Icons.Rounded.Hd, SlotKind.VOLTE),
        SlotSpec("wifi", "Wi-Fi", Icons.Rounded.Wifi),
        SlotSpec("battery", "Battery", Icons.Rounded.BatteryChargingFull),
        SlotSpec("bluetooth", "BT", Icons.Rounded.Bluetooth),
        SlotSpec("alarm_clock", "Alarm", Icons.Rounded.Alarm),
        SlotSpec("zen", "DND", Icons.Rounded.DoNotDisturbOn),
        SlotSpec("volume", "Ringer", Icons.Rounded.VolumeUp),
        SlotSpec("nfc", "NFC", Icons.Rounded.Nfc),
        SlotSpec("vpn", "VPN", Icons.Rounded.VpnKey),
        SlotSpec("hotspot", "Hotspot", Icons.Rounded.WifiTethering),
        SlotSpec("location", "GPS", Icons.Rounded.LocationOn),
        SlotSpec("cast", "Cast", Icons.Rounded.Cast),
        SlotSpec("headset", "Audio", Icons.Rounded.Headset),
        SlotSpec("rotate", "Auto-rotate", Icons.Rounded.ScreenRotation),
        SlotSpec("data_saver", "Saver", Icons.Rounded.DataSaverOn),
        SlotSpec("airplane", "Flight", Icons.Rounded.AirplanemodeActive),
        SlotSpec("managed_profile", "Work", Icons.Rounded.Work),
        SlotSpec("traffic", "Speed", Icons.Rounded.Speed, SlotKind.TRAFFIC),
        SlotSpec("watt", "Power (W)", Icons.Rounded.Bolt, SlotKind.WATT),
    )

/**
 * Unified, zero-redundancy visual Status Bar & QS Picker:
 * - Icon Pack Row with live vector / SystemUI GPU tiles + automatic `Custom` pack highlight
 * - Expandable `Advanced · Per Icon` visual picker (`Signal`, `Wi-Fi`, `HD/VoLTE`, `Battery`, `Slots`)
 * - Complete 23-slot Status Bar visibility matrix
 * - Visual QS Skin, Kaca Glass, Power Menu & Volume Panel tiles
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StatusBarVisualPickerPanel(
    prefs: PrefSnapshot,
    editor: PrefEditor,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val resolver = context.contentResolver
    val view = LocalView.current
    val samples = LocalStatusBarSamples.current
    val rawTheme = prefs[Prefs.theme]

    val sbPro = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "statusBarPro") }
    val perIcon = sbPro.optJSONObject("perIconTheme")
    val hasPerIconOverride =
        !perIcon?.optString("signal").isNullOrBlank() ||
            !perIcon?.optString("wifi").isNullOrBlank() ||
            !perIcon?.optString("slots").isNullOrBlank()

    var showAdvanced by rememberSaveable { mutableStateOf(hasPerIconOverride) }
    var advTab by rememberSaveable { mutableIntStateOf(0) }
    var hiddenSlots by remember { mutableStateOf(YasThemeJson.readHiddenSlots(resolver)) }

    val activeSet = prefs[Prefs.statusIcons]
    val activeVolte = sbPro.optString("volteStyle", "hyperos_hd")
    val activeBattery = prefs[Prefs.batteryStyle]

    fun tick() = view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 1. Unified Icon Pack Picker (Visual tiles, auto "Custom" badge when per-icon active)
        StudioCard("Status Bar Icons") {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 2.dp),
            ) {
                if (hasPerIconOverride) {
                    item(key = "custom-pack") {
                        val sigId = perIcon?.optString("signal").takeUnless { it.isNullOrBlank() } ?: activeSet.id
                        val wifiId = perIcon?.optString("wifi").takeUnless { it.isNullOrBlank() } ?: activeSet.id
                        VisualIconPackTile(
                            label = "Custom",
                            selected = true,
                            gpuSample = null,
                            signalId = sigId,
                            wifiId = wifiId,
                            volteId = activeVolte,
                            onClick = {
                                tick()
                                showAdvanced = true
                            },
                        )
                    }
                }
                items(StatusIconSet.entries, key = { it.id }) { set ->
                    val isSelected = !hasPerIconOverride && activeSet == set
                    VisualIconPackTile(
                        label = stringResource(set.label),
                        selected = isSelected,
                        gpuSample = samples?.get(SampleKind.ICONS, set.id),
                        signalId = set.id,
                        wifiId = set.id,
                        volteId =
                            when (set) {
                                StatusIconSet.HYPEROS4 -> "hyperos_hd"
                                StatusIconSet.COLOROS16 -> "coloros_hd"
                                else -> activeVolte
                            },
                        onClick = {
                            tick()
                            // Single atomic JSON write (no read-modify-write race between statusIcons & statusBarPro!)
                            YasThemeJson.mutateRoot(resolver) { root ->
                                if (set == StatusIconSet.DEFAULT) {
                                    root.remove("statusIcons")
                                } else {
                                    root.put("statusIcons", set.id)
                                }
                                val pro = root.optJSONObject("statusBarPro") ?: org.json.JSONObject()
                                pro.put("syncWithQs", false)
                                pro.remove("perIconTheme")
                                root.put("statusBarPro", pro)
                            }
                        },
                    )
                }
            }

            // Expandable Advanced Per-Icon & All-Slots Bar
            Surface(
                onClick = {
                    tick()
                    showAdvanced = !showAdvanced
                },
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.72f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.Tune, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                    Text(
                        text = if (hasPerIconOverride) "Per-Icon · Custom Active" else "Per-Icon & All Slots",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        if (showAdvanced) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        null,
                        Modifier.size(18.dp),
                    )
                }
            }

            AnimatedVisibility(
                visible = showAdvanced,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val tabs = listOf("Signal", "Wi-Fi", "System Group", "HD / VoLTE", "Battery", "All Slots")
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(tabs.indices.toList()) { idx ->
                            FilterChip(
                                selected = advTab == idx,
                                onClick = {
                                    tick()
                                    advTab = idx
                                },
                                label = { Text(tabs[idx]) },
                            )
                        }
                    }

                    when (advTab) {
                        0 -> {
                            val curSig = perIcon?.optString("signal").orEmpty().ifBlank { activeSet.id }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(StatusIconSet.entries, key = { "sig_${it.id}" }) { set ->
                                    VisualMiniGlyphTile(
                                        label = stringResource(set.label),
                                        selected = curSig == set.id,
                                        onClick = {
                                            tick()
                                            YasThemeJson.mutateNested(resolver, "statusBarPro", "perIconTheme") {
                                                it.put("signal", set.id)
                                            }
                                            YasThemeJson.mutateSection(resolver, "statusBarPro") {
                                                it.put("syncWithQs", false)
                                            }
                                        },
                                    ) { tint ->
                                        SignalVectorPreview(set.id, tint, Modifier.size(24.dp, 18.dp))
                                    }
                                }
                            }
                        }
                        1 -> {
                            val curWifi = perIcon?.optString("wifi").orEmpty().ifBlank { activeSet.id }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(StatusIconSet.entries, key = { "wifi_${it.id}" }) { set ->
                                    VisualMiniGlyphTile(
                                        label = stringResource(set.label),
                                        selected = curWifi == set.id,
                                        onClick = {
                                            tick()
                                            YasThemeJson.mutateNested(resolver, "statusBarPro", "perIconTheme") {
                                                it.put("wifi", set.id)
                                            }
                                            YasThemeJson.mutateSection(resolver, "statusBarPro") {
                                                it.put("syncWithQs", false)
                                            }
                                        },
                                    ) { tint ->
                                        WifiVectorPreview(set.id, tint, Modifier.size(24.dp, 18.dp))
                                    }
                                }
                            }
                        }
                        2 -> {
                            // System Status Group Icons (Alarm, DND, BT, Ringer, VPN, Hotspot, GPS)
                            val curSlots = perIcon?.optString("slots").orEmpty().ifBlank { activeSet.id }
                            val slotPacks =
                                listOf(
                                    StatusIconSet.DEFAULT,
                                    StatusIconSet.OUTLINE,
                                    StatusIconSet.THIN,
                                    StatusIconSet.HYPEROS4,
                                    StatusIconSet.COLOROS16,
                                    StatusIconSet.IOS,
                                )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(slotPacks, key = { "slots_${it.id}" }) { set ->
                                    VisualMiniGlyphTile(
                                        label = stringResource(set.label),
                                        selected = curSlots == set.id,
                                        onClick = {
                                            tick()
                                            YasThemeJson.mutateNested(resolver, "statusBarPro", "perIconTheme") {
                                                it.put("slots", set.id)
                                            }
                                            YasThemeJson.mutateSection(resolver, "statusBarPro") {
                                                it.put("syncWithQs", false)
                                            }
                                        },
                                    ) { tint ->
                                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Icon(Icons.Rounded.Alarm, null, Modifier.size(14.dp), tint = tint)
                                            Icon(Icons.Rounded.Bluetooth, null, Modifier.size(14.dp), tint = tint)
                                            Icon(Icons.Rounded.DoNotDisturbOn, null, Modifier.size(14.dp), tint = tint)
                                        }
                                    }
                                }
                            }
                        }
                        3 -> {
                            val volteStyles =
                                listOf(
                                    "hyperos_hd" to "HyperOS HD",
                                    "coloros_hd" to "ColorOS HD",
                                    "filled_hd" to "Filled HD",
                                    "volte_box" to "VoLTE Box",
                                    "hd_minimal" to "Minimal",
                                    "hidden" to "Hidden",
                                )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(volteStyles, key = { it.first }) { (id, label) ->
                                    VisualMiniGlyphTile(
                                        label = label,
                                        selected = activeVolte == id,
                                        onClick = {
                                            tick()
                                            YasThemeJson.mutateSection(resolver, "statusBarPro") {
                                                it.put("volteStyle", id)
                                            }
                                        },
                                    ) { tint ->
                                        VolteVectorPreview(id, tint, Modifier.height(18.dp))
                                    }
                                }
                            }
                        }
                        4 -> {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(BatteryStyle.entries, key = { it.name }) { style ->
                                    val gpu = samples?.get(SampleKind.BATTERY, style.value.toString())
                                    VisualMiniGlyphTile(
                                        label = stringResource(style.label),
                                        selected = activeBattery == style,
                                        onClick = {
                                            tick()
                                            editor.set(Prefs.batteryStyle, style)
                                        },
                                    ) { tint ->
                                        if (gpu != null) {
                                            Image(
                                                gpu.image,
                                                contentDescription = null,
                                                contentScale = ContentScale.Fit,
                                                modifier = Modifier.height(20.dp),
                                            )
                                        } else {
                                            BatteryVectorPreview(style, tint)
                                        }
                                    }
                                }
                            }
                            if (!activeBattery.isPercentage) {
                                ChoiceButtons(
                                    options = BatteryPercent.entries,
                                    selected = prefs[Prefs.batteryPercent],
                                    onSelect = { editor.set(Prefs.batteryPercent, it as BatteryPercent) },
                                )
                            }
                        }
                        5 -> {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                ALL_STATUS_SLOTS.forEach { slot ->
                                    val isOn =
                                        when (slot.kind) {
                                            SlotKind.BLACKLIST -> slot.id !in hiddenSlots
                                            SlotKind.NOTIF_ICONS -> !sbPro.optBoolean("hideNotifIcons", false)
                                            SlotKind.NETWORK_TYPE -> !sbPro.optBoolean("hideNetworkType", false)
                                            SlotKind.VOLTE -> activeVolte != "hidden"
                                            SlotKind.TRAFFIC -> sbPro.optString("trafficMode", "off") != "off"
                                            SlotKind.WATT -> sbPro.optBoolean("showChargingWatt", false)
                                        }
                                    FilterChip(
                                        selected = isOn,
                                        onClick = {
                                            tick()
                                            when (slot.kind) {
                                                SlotKind.BLACKLIST -> {
                                                    hiddenSlots =
                                                        YasThemeJson.toggleHiddenSlot(resolver, slot.id, hidden = isOn)
                                                }
                                                SlotKind.NOTIF_ICONS -> {
                                                    YasThemeJson.mutateSection(resolver, "statusBarPro") {
                                                        it.put("hideNotifIcons", isOn)
                                                    }
                                                }
                                                SlotKind.NETWORK_TYPE -> {
                                                    YasThemeJson.mutateSection(resolver, "statusBarPro") {
                                                        it.put("hideNetworkType", isOn)
                                                    }
                                                }
                                                SlotKind.VOLTE -> {
                                                    YasThemeJson.mutateSection(resolver, "statusBarPro") {
                                                        it.put("volteStyle", if (isOn) "hidden" else "hyperos_hd")
                                                    }
                                                }
                                                SlotKind.TRAFFIC -> {
                                                    YasThemeJson.mutateSection(resolver, "statusBarPro") {
                                                        it.put("trafficMode", if (isOn) "off" else "compact_stack")
                                                    }
                                                }
                                                SlotKind.WATT -> {
                                                    YasThemeJson.mutateSection(resolver, "statusBarPro") {
                                                        it.put("showChargingWatt", !isOn)
                                                    }
                                                }
                                            }
                                        },
                                        leadingIcon = { Icon(slot.icon, null, Modifier.size(16.dp)) },
                                        label = { Text(slot.label, fontSize = 12.sp) },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(Modifier.padding(vertical = 2.dp))

            // Complete Internet Speed & Live Power Meter Controls
            val curTrafficRaw = sbPro.optString("trafficMode", "off").lowercase()
            val curTraffic =
                when (curTrafficRaw) {
                    "dynamic" -> "compact_stack"
                    "stacked" -> "dual_stack"
                    else -> curTrafficRaw
                }
            val curDir = sbPro.optString("trafficDirection", "total")
            val curUnit = sbPro.optString("trafficUnit", "auto_bytes")
            val curInterval = sbPro.optInt("trafficIntervalMs", 1000)
            val curAutoHide = sbPro.optBoolean("trafficAutoHide", false)
            val curAutoHideKbps = sbPro.optInt("trafficAutoHideKbps", 10).coerceIn(1, 500)
            val curArrows = sbPro.optBoolean("trafficShowArrows", false)
            val tightSpeed =
                androidx.compose.ui.text.TextStyle(
                    platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false)
                )

            Text("Internet Speed Indicator", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val styles =
                    listOf(
                        "off" to "Off",
                        "compact_stack" to "Compact 1-Icon",
                        "dual_stack" to "Up + Down",
                        "single_line" to "Single Line",
                    )
                items(styles, key = { it.first }) { (id, label) ->
                    VisualMiniGlyphTile(
                        label = label,
                        selected = curTraffic == id,
                        onClick = {
                            tick()
                            YasThemeJson.mutateSection(resolver, "statusBarPro") { it.put("trafficMode", id) }
                        },
                    ) { tint ->
                        when (id) {
                            "off" -> Text("OFF", style = tightSpeed.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold), color = tint.copy(alpha = 0.55f))
                            "compact_stack" ->
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("1.20", style = tightSpeed.copy(fontSize = 9.5.sp, lineHeight = 9.5.sp, fontWeight = FontWeight.ExtraBold), color = tint)
                                    Text("MB/s", style = tightSpeed.copy(fontSize = 7.sp, lineHeight = 7.5.sp, fontWeight = FontWeight.Bold), color = tint.copy(alpha = 0.85f))
                                }
                            "dual_stack" ->
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("↓1.2M", style = tightSpeed.copy(fontSize = 7.8.sp, lineHeight = 8.2.sp, fontWeight = FontWeight.Bold), color = tint)
                                    Text("↑240K", style = tightSpeed.copy(fontSize = 7.8.sp, lineHeight = 8.2.sp, fontWeight = FontWeight.Bold), color = tint.copy(alpha = 0.82f))
                                }
                            else -> Text("1.2 MB/s", style = tightSpeed.copy(fontSize = 8.8.sp, fontWeight = FontWeight.Bold), color = tint)
                        }
                    }
                }
            }

            if (curTraffic != "off") {
                Text("Direction", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val dirs =
                        listOf(
                            "total" to "Total (↓+↑)",
                            "max" to "Active Max",
                            "download" to "Download ↓",
                            "upload" to "Upload ↑",
                            "both" to "Both ↓↑",
                        )
                    items(dirs, key = { it.first }) { (id, label) ->
                        FilterChip(
                            selected = curDir == id,
                            onClick = {
                                tick()
                                YasThemeJson.mutateSection(resolver, "statusBarPro") { it.put("trafficDirection", id) }
                            },
                            label = { Text(label, fontSize = 12.sp) },
                        )
                    }
                }

                Text("Speed Format / Unit", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val units =
                        listOf(
                            "auto_bytes" to "Auto (KB/MB/s)",
                            "auto_bits" to "Auto (Kbps/Mbps)",
                            "kbps" to "KB/s",
                            "mbps" to "MB/s",
                            "mbits" to "Mbps",
                        )
                    items(units, key = { it.first }) { (id, label) ->
                        FilterChip(
                            selected = curUnit == id,
                            onClick = {
                                tick()
                                YasThemeJson.mutateSection(resolver, "statusBarPro") { it.put("trafficUnit", id) }
                            },
                            label = { Text(label, fontSize = 12.sp) },
                        )
                    }
                }

                Text("Refresh Interval", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(500 to "0.5s", 1000 to "1.0s", 2000 to "2.0s").forEach { (ms, label) ->
                        FilterChip(
                            selected = curInterval == ms,
                            onClick = {
                                tick()
                                YasThemeJson.mutateSection(resolver, "statusBarPro") { it.put("trafficIntervalMs", ms) }
                            },
                            label = { Text(label, fontSize = 12.sp) },
                        )
                    }
                }

                StudioSwitchRow(
                    title = "Show Direction Arrows (↓ / ↑)",
                    subtitle = "Prefix single/compact speed with active direction",
                    checked = curArrows,
                    onCheckedChange = { v ->
                        tick()
                        YasThemeJson.mutateSection(resolver, "statusBarPro") { it.put("trafficShowArrows", v) }
                    },
                )

                StudioSwitchRow(
                    title = "Auto-Hide When Idle",
                    subtitle = "Off = always show live speed (even at 0 B/s)",
                    checked = curAutoHide,
                    onCheckedChange = { v ->
                        tick()
                        YasThemeJson.mutateSection(resolver, "statusBarPro") {
                            it.put("trafficAutoHide", v)
                            if (v && it.optInt("trafficAutoHideKbps", 0) <= 0) {
                                it.put("trafficAutoHideKbps", 10)
                            }
                        }
                    },
                )
                if (curAutoHide) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Idle Threshold", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        Text("${curAutoHideKbps} KB/s", style = MaterialTheme.typography.labelMedium)
                    }
                    Slider(
                        value = curAutoHideKbps.toFloat(),
                        onValueChange = { f ->
                            val v = f.roundToInt().coerceIn(1, 500)
                            if (v != curAutoHideKbps) {
                                YasThemeJson.mutateSection(resolver, "statusBarPro") { it.put("trafficAutoHideKbps", v) }
                            }
                        },
                        valueRange = 1f..500f,
                    )
                }
            }

            StudioSwitchRow(
                title = "Live System Power (Watt)",
                subtitle = "Total real-time device power draw (battery & charging)",
                checked = sbPro.optBoolean("showChargingWatt", false),
                onCheckedChange = { v ->
                    tick()
                    YasThemeJson.mutateSection(resolver, "statusBarPro") { it.put("showChargingWatt", v) }
                },
            )

            HorizontalDivider(Modifier.padding(vertical = 2.dp))

            // Quick status bar utility controls
            val barDp = sbPro.optInt("batteryBarDp", 0)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Top Battery Bar", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Text(if (barDp == 0) "Off" else "${barDp} dp", style = MaterialTheme.typography.labelMedium)
            }
            Slider(
                value = barDp.toFloat(),
                onValueChange = { f ->
                    val v = f.roundToInt().coerceIn(0, 3)
                    if (v != barDp) {
                        tick()
                        YasThemeJson.mutateSection(resolver, "statusBarPro") { it.put("batteryBarDp", v) }
                    }
                },
                valueRange = 0f..3f,
                steps = 2,
            )
            StudioSwitchRow(
                title = "Double-Tap Status Bar to Sleep",
                subtitle = "Double-tap the status bar to turn off the screen",
                checked = prefs[Prefs.doubleTapSleep],
                onCheckedChange = { v ->
                    tick()
                    editor.set(Prefs.doubleTapSleep, v)
                },
            )
            StudioSwitchRow(
                title = "Status Bar Brightness Slide",
                subtitle = "Drag horizontally on status bar to change brightness",
                checked = sbPro.optBoolean("brightnessSlide", false),
                onCheckedChange = { v ->
                    tick()
                    YasThemeJson.mutateSection(resolver, "statusBarPro") { it.put("brightnessSlide", v) }
                },
            )
            StudioSwitchRow(
                title = "Camera Cutout Battery Ring",
                subtitle = "Circular battery arc around the punch-hole camera",
                checked = sbPro.optBoolean("cutoutRing", false),
                onCheckedChange = { v ->
                    tick()
                    YasThemeJson.mutateSection(resolver, "statusBarPro") { it.put("cutoutRing", v) }
                },
            )
            StudioSwitchRow(
                title = "Clock Seconds & Glass Chip",
                subtitle = "Show live seconds inside a subtle translucent capsule",
                checked = sbPro.optBoolean("clockSeconds", false) || sbPro.optBoolean("clockChip", false),
                onCheckedChange = { v ->
                    tick()
                    YasThemeJson.mutateSection(resolver, "statusBarPro") {
                        it.put("clockSeconds", v)
                        it.put("clockChip", v)
                    }
                },
            )
        }

        // 2. Visual QS / Control Center + Kaca Glass + Power/Volume
        QsGlassVisualPickerPanel(prefs)
    }
}

/**
 * Dedicated Real-Time Kaca Glass & Blur Inspector Panel:
 * - Independent Backdrop Blur & Surface Glass archetype selection (0..8 including Custom)
 * - Live 8-parameter optical sliders writing directly to `blur.custom` CSV
 */
@Composable
fun KacaGlassControlsPanel(
    prefs: PrefSnapshot,
    modifier: Modifier = Modifier,
) {
    val resolver = LocalContext.current.contentResolver
    val view = LocalView.current
    val rawTheme = prefs[Prefs.theme]
    val blur = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "blur") }
    fun tick() = view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)

    fun readArchId(key: String, defaultId: Int): Int {
        val raw = blur.opt(key)
        return when (raw) {
            is Number -> raw.toInt().coerceIn(0, 8)
            is String -> KacaPresetParams.idFromName(raw)
            else -> defaultId
        }
    }

    val backdropId = readArchId("backdrop", KacaPresetParams.ARCH_CRYSTAL_FROST)
    val surfaceId = readArchId("surface", KacaPresetParams.ARCH_LIQUID_GLASS_REGULAR)
    val customCsv = blur.optString("custom", "")
    val customParams = remember(customCsv, surfaceId) {
        KacaPresetParams.fromId(
            if (surfaceId == KacaPresetParams.ARCH_CUSTOM) KacaPresetParams.ARCH_CUSTOM else surfaceId,
            customCsv,
            isDark = true,
        )
    }

    val archetypes = listOf(
        Triple(KacaPresetParams.ARCH_OFF, "Off", Color(0xFF0F172A)),
        Triple(KacaPresetParams.ARCH_STOCK, "Stock", Color(0xFF334155)),
        Triple(KacaPresetParams.ARCH_FROSTED_HAZE, "Haze", Color(0xFFA78BFA)),
        Triple(KacaPresetParams.ARCH_CRYSTAL_FROST, "Crystal", Color(0xFF60A5FA)),
        Triple(KacaPresetParams.ARCH_LIQUID_GLASS_REGULAR, "Liquid", Color(0xFF38BDF8)),
        Triple(KacaPresetParams.ARCH_LIQUID_GLASS_CLEAR, "Clear", Color(0xFFE0F2FE)),
        Triple(KacaPresetParams.ARCH_SATIN_ACRYLIC, "Acrylic", Color(0xFF818CF8)),
        Triple(KacaPresetParams.ARCH_PRISMATIC_CROWN, "Prismatic", Color(0xFFF472B6)),
        Triple(KacaPresetParams.ARCH_IOS27_GLASS, "iOS 27", Color(0xFF7DD3FC)),
        Triple(KacaPresetParams.ARCH_IOS27_PASSCODE, "iOS PIN", Color(0xFFCBD5E1)),
        Triple(KacaPresetParams.ARCH_CUSTOM, "Custom", Color(0xFF34D399)),
    )

    fun writeCustom(next: KacaPresetParams) {
        val csv = next.toCustomCsv()
        YasThemeJson.mutateSection(resolver, "blur") {
            it.put("backdrop", KacaPresetParams.ARCH_CUSTOM)
            it.put("surface", KacaPresetParams.ARCH_CUSTOM)
            it.put("custom", csv)
        }
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        StudioCard("Surface Glass Archetype (Real-Time AGSL)") {
            Text(
                "Drag the glass cards on the live wallpaper above to inspect bevel refraction, chromatic dispersion & rim glow at 120 Hz.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(archetypes, key = { it.first }) { (id, label, tint) ->
                    val isSel = surfaceId == id
                    Column(
                        modifier =
                            Modifier.width(78.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    if (isSel) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                    else MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f)
                                )
                                .border(
                                    2.dp,
                                    if (isSel) MaterialTheme.colorScheme.primary else Color.Transparent,
                                    RoundedCornerShape(16.dp),
                                )
                                .clickable {
                                    tick()
                                    YasThemeJson.mutateSection(resolver, "blur") {
                                        it.put("surface", id)
                                        if (id == KacaPresetParams.ARCH_OFF || id == KacaPresetParams.ARCH_CUSTOM) {
                                            it.put("backdrop", id)
                                        }
                                        if (id == KacaPresetParams.ARCH_CUSTOM && it.optString("custom", "").isBlank()) {
                                            it.put("custom", customParams.toCustomCsv())
                                        }
                                    }
                                }
                                .padding(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Box(
                            modifier =
                                Modifier.fillMaxWidth()
                                    .height(30.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Brush.linearGradient(listOf(tint.copy(alpha = 0.72f), MaterialTheme.colorScheme.surface))),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                Modifier.size(40.dp, 16.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (id == 0) Color.Black.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.28f))
                                    .border(1.dp, Color.White.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                            )
                        }
                        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
                    }
                }
            }
        }

        StudioCard("Backdrop Blur Archetype") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(archetypes, key = { "bg_${it.first}" }) { (id, label, _) ->
                    FilterChip(
                        selected = backdropId == id,
                        onClick = {
                            tick()
                            YasThemeJson.mutateSection(resolver, "blur") { it.put("backdrop", id) }
                        },
                        label = { Text(label, fontSize = 11.sp) },
                    )
                }
            }
        }

        StudioCard("Custom Optics Tuner (Live Shader)") {
            KacaSliderRow("Blur Radius Scale", customParams.radiusScale, 0.2f..2.0f, "${"%.2f".format(customParams.radiusScale)}×") {
                writeCustom(customParams.copy(radiusScale = it))
            }
            KacaSliderRow("Vibrancy", customParams.vibrancy, 0.8f..1.8f, "${"%.2f".format(customParams.vibrancy)}") {
                writeCustom(customParams.copy(vibrancy = it))
            }
            KacaSliderRow("Bevel Refraction", customParams.bevelScale, 0f..2.2f, "${"%.2f".format(customParams.bevelScale)}") {
                writeCustom(customParams.copy(bevelScale = it))
            }
            KacaSliderRow("Chromatic Dispersion", customParams.dispersion, 0f..1.5f, "${"%.2f".format(customParams.dispersion)}") {
                writeCustom(customParams.copy(dispersion = it))
            }
            KacaSliderRow("Crystal Rim Glow", customParams.rimIntensity, 0f..1.5f, "${"%.2f".format(customParams.rimIntensity)}") {
                writeCustom(customParams.copy(rimIntensity = it))
            }
            KacaSliderRow("Tint Opacity", customParams.tintAlpha, 0f..0.65f, "${(customParams.tintAlpha * 100).toInt()}%") {
                writeCustom(customParams.copy(tintAlpha = it))
            }
            KacaSliderRow("Luma Ceiling", customParams.lumaCeiling, 0.4f..1.0f, "${"%.2f".format(customParams.lumaCeiling)}") {
                writeCustom(customParams.copy(lumaCeiling = it))
            }
            KacaSliderRow("Squircle Exponent", customParams.squircleN, 2.0f..6.0f, "${"%.1f".format(customParams.squircleN)}") {
                writeCustom(customParams.copy(squircleN = it))
            }
        }
    }
}

@Composable
private fun KacaSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    readout: String,
    onChange: (Float) -> Unit,
) {
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
            Text(readout, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelSmall)
        }
        Slider(value = value.coerceIn(range.start, range.endInclusive), onValueChange = onChange, valueRange = range)
    }
}

@Composable
fun QsGlassVisualPickerPanel(
    prefs: PrefSnapshot,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val resolver = context.contentResolver
    val view = LocalView.current
    val rawTheme = prefs[Prefs.theme]
    val qs = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "qs") }
    val lockscreen = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "lockscreen") }
    val power = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "powerMenu") }
    val vol = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "volumeDialog") }
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    var brightnessMode by remember {
        mutableIntStateOf(
            runCatching {
                android.provider.Settings.Secure.getInt(
                    resolver,
                    com.android.internal.yasvara.YasvaraSettings.Secure.QS_SHOW_BRIGHTNESS_SLIDER,
                    1,
                )
            }.getOrDefault(1).coerceIn(0, 2)
        )
    }

    fun tick() = view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ThemeSuiteCard(prefs = prefs)

        // Visual QS Skin Selector & Full Layout Controls
        StudioCard("Quick Settings Layout & Grid") {
            val curQs = qs.optString("style", "aosp")
            val skins =
                listOf(
                    "aosp" to "AOSP",
                    "hyperos4" to "Control Center",
                    "coloros" to "Split Cards",
                    "ios27" to "iOS 27",
                )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                skins.forEach { (id, label) ->
                    QsSkinVisualTile(
                        id = id,
                        label = label,
                        selected = curQs == id,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            tick()
                            YasThemeJson.mutateSection(resolver, "qs") { it.put("style", id) }
                        },
                    )
                }
            }

            // Columns selector (3 / 4 / 5)
            val cols = qs.optInt("columnsPortrait", 4).coerceIn(3, 5)
            Text("Portrait Columns", style = MaterialTheme.typography.labelMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(3, 4, 5).forEach { c ->
                    FilterChip(
                        selected = cols == c,
                        onClick = {
                            tick()
                            YasThemeJson.mutateSection(resolver, "qs") { it.put("columnsPortrait", c) }
                        },
                        label = { Text("$c Cols", fontSize = 12.sp) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Tile Shape selector (Rounded / Squircle / Pill / Circle)
            val shape = qs.optString("tileShape", "rounded")
            Text("Tile Corner Shape", style = MaterialTheme.typography.labelMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("rounded" to "Rounded", "squircle" to "Squircle", "pill" to "Pill", "circle" to "Circle").forEach { (id, lbl) ->
                    FilterChip(
                        selected = shape == id,
                        onClick = {
                            tick()
                            YasThemeJson.mutateSection(resolver, "qs") { it.put("tileShape", id) }
                        },
                        label = { Text(lbl, fontSize = 11.sp) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Color mode selector
            val colorMode = qs.optString("colorMode", "yasvara_monet")
            Text("Tile Color Palette", style = MaterialTheme.typography.labelMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("yasvara_monet" to "Monet", "hyperos4_semantic" to "Semantic", "hyperos_classic" to "Classic").forEach { (id, lbl) ->
                    FilterChip(
                        selected = colorMode == id,
                        onClick = {
                            tick()
                            YasThemeJson.mutateSection(resolver, "qs") { it.put("colorMode", id) }
                        },
                        label = { Text(lbl, fontSize = 11.sp) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // 3-way Brightness Slider (Off / QS Only / QS + Quick QS)
            Text("Brightness Slider Visibility", style = MaterialTheme.typography.labelMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0 to "Hidden", 1 to "QS Only", 2 to "QS + QQS").forEach { (mode, lbl) ->
                    FilterChip(
                        selected = brightnessMode == mode,
                        onClick = {
                            tick()
                            brightnessMode = mode
                            runCatching {
                                android.provider.Settings.Secure.putInt(
                                    resolver,
                                    com.android.internal.yasvara.YasvaraSettings.Secure.QS_SHOW_BRIGHTNESS_SLIDER,
                                    mode,
                                )
                            }
                        },
                        label = { Text(lbl, fontSize = 11.sp) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Split Shade & Behavior controls
            val splitMode = qs.optString("splitMode", "auto")
            Text("Shade Split Mode", style = MaterialTheme.typography.labelMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("auto" to "Auto", "split" to "Split", "unified" to "Unified").forEach { (id, lbl) ->
                    FilterChip(
                        selected = splitMode == id,
                        onClick = {
                            tick()
                            YasThemeJson.mutateSection(resolver, "qs") {
                                it.put("splitMode", id)
                                it.put("splitSwipe", id != "unified")
                            }
                        },
                        label = { Text(lbl, fontSize = 11.sp) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            StudioSwitchRow(
                title = "Swap Split Sides",
                subtitle = "Pull left for Quick Settings, right for notifications",
                checked = qs.optBoolean("swapSplitSides", false),
                onCheckedChange = { v ->
                    tick()
                    YasThemeJson.mutateSection(resolver, "qs") { it.put("swapSplitSides", v) }
                },
            )
            StudioSwitchRow(
                title = "Icon-Only Tiles (Wordless)",
                subtitle = "Hide labels under compact Quick Settings tiles",
                checked = qs.optBoolean("wordlessTiles", false),
                onCheckedChange = { v ->
                    tick()
                    YasThemeJson.mutateSection(resolver, "qs") { it.put("wordlessTiles", v) }
                },
            )
            StudioSwitchRow(
                title = "Expand on Lock Screen",
                subtitle = "Allow pulling down Quick Settings while locked",
                checked = qs.optBoolean("lockscreenExpand", true),
                onCheckedChange = { v ->
                    tick()
                    YasThemeJson.mutateSection(resolver, "qs") { it.put("lockscreenExpand", v) }
                },
            )
        }

        // Visual Power Menu & Volume Panel
        StudioCard("Power & Volume Panel") {
            val skins =
                listOf(
                    "aosp" to "AOSP",
                    "hyperos4" to "Vertical Pill",
                    "coloros" to "Card Sheet",
                    "ios27" to "iOS 27",
                )
            Text("Power Menu", style = MaterialTheme.typography.labelMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                skins.forEach { (id, label) ->
                    val sel = power.optString("style", "aosp") == id
                    VisualMiniGlyphTile(
                        label = label,
                        selected = sel,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            tick()
                            YasThemeJson.mutateSection(resolver, "powerMenu") { it.put("style", id) }
                        },
                    ) { tint ->
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(
                                Modifier.size(
                                        if (id == "hyperos4") 12.dp else 18.dp,
                                        if (id == "hyperos4") 20.dp else 10.dp,
                                    )
                                    .clip(RoundedCornerShape(if (id == "coloros") 3.dp else 99.dp))
                                    .background(if (id == "ios27") tint.copy(alpha = 0.72f) else tint)
                            )
                            Box(
                                Modifier.size(10.dp)
                                    .clip(CircleShape)
                                    .background(tint.copy(alpha = 0.45f))
                            )
                        }
                    }
                }
            }
            StudioSwitchRow(
                title = "Advanced Restart",
                subtitle = "Recovery, Bootloader, Fastboot, SystemUI & EDL",
                checked = power.optBoolean("showAdvancedReboot", true),
                onCheckedChange = { v ->
                    tick()
                    YasThemeJson.mutateSection(resolver, "powerMenu") { it.put("showAdvancedReboot", v) }
                },
            )
            Text("Volume Panel", style = MaterialTheme.typography.labelMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                skins.forEach { (id, label) ->
                    val sel = vol.optString("style", "aosp") == id
                    VisualMiniGlyphTile(
                        label = label,
                        selected = sel,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            tick()
                            YasThemeJson.mutateSection(resolver, "volumeDialog") { it.put("style", id) }
                        },
                    ) { tint ->
                        Box(
                            Modifier.width(if (id == "hyperos4" || id == "ios27") 12.dp else 10.dp)
                                .height(22.dp)
                                .clip(RoundedCornerShape(if (id == "coloros") 4.dp else 99.dp))
                                .background(tint.copy(alpha = 0.28f)),
                            contentAlignment = Alignment.BottomCenter,
                        ) {
                            Box(
                                Modifier.fillMaxWidth()
                                    .height(14.dp)
                                    .clip(RoundedCornerShape(if (id == "coloros") 4.dp else 99.dp))
                                    .background(if (id == "ios27") tint.copy(alpha = 0.85f) else tint)
                            )
                        }
                    }
                }
            }
        }

        // iOS 27 Lock Screen & Bouncer
        StudioCard("Lock Screen & Bouncer (iOS 27)") {
            val curLock = lockscreen.optString("style", "aosp")
            val curNotifMode = lockscreen.optString("notifMode", "stack")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("aosp" to "AOSP", "ios27" to "iOS 27").forEach { (id, label) ->
                    FilterChip(
                        selected = curLock == id,
                        onClick = {
                            tick()
                            YasThemeJson.mutateSection(resolver, "lockscreen") {
                                it.put("style", id)
                            }
                        },
                        label = { Text(label, fontSize = 12.sp) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Text("Notification Presentation", style = MaterialTheme.typography.labelMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("stack" to "Stack", "count" to "Count", "list" to "List").forEach { (id, label) ->
                    FilterChip(
                        selected = curNotifMode == id,
                        onClick = {
                            tick()
                            YasThemeJson.mutateSection(resolver, "lockscreen") {
                                it.put("notifMode", id)
                            }
                        },
                        label = { Text(label, fontSize = 12.sp) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            StudioSwitchRow(
                title = "Liquid Glass Clock",
                subtitle = "Optical refraction and specular rim on Lock Screen clock",
                checked = lockscreen.optBoolean("clockGlass", true),
                onCheckedChange = { v ->
                    tick()
                    YasThemeJson.mutateSection(resolver, "lockscreen") { it.put("clockGlass", v) }
                },
            )
            StudioSwitchRow(
                title = "Adaptive Depth Stretch",
                subtitle = "Auto-fit clock height above wallpaper depth subject",
                checked = lockscreen.optBoolean("adaptiveStretch", true),
                onCheckedChange = { v ->
                    tick()
                    YasThemeJson.mutateSection(resolver, "lockscreen") { it.put("adaptiveStretch", v) }
                },
            )
            StudioSwitchRow(
                title = "Home Indicator",
                subtitle = "Show iOS-style bottom gesture bar on Lock Screen",
                checked = lockscreen.optBoolean("homeIndicator", true),
                onCheckedChange = { v ->
                    tick()
                    YasThemeJson.mutateSection(resolver, "lockscreen") { it.put("homeIndicator", v) }
                },
            )
        }
    }
}

@Composable
private fun VisualIconPackTile(
    label: String,
    selected: Boolean,
    gpuSample: org.yasvara.laras.ui.preview.StatusBarSamples.Sample?,
    signalId: String,
    wifiId: String,
    volteId: String,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val border by animateColorAsState(if (selected) colors.primary else Color.Transparent, label = "packBorder")
    Column(
        modifier =
            Modifier.width(106.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(
                    if (selected) colors.primaryContainer.copy(alpha = 0.45f)
                    else colors.surfaceContainerHighest.copy(alpha = 0.7f)
                )
                .border(2.dp, border, RoundedCornerShape(18.dp))
                .clickable(onClick = onClick)
                .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier =
                Modifier.fillMaxWidth()
                    .height(34.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(colors.surfaceContainerLowest),
            contentAlignment = Alignment.Center,
        ) {
            if (gpuSample != null) {
                Image(
                    gpuSample.image,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.padding(horizontal = 6.dp),
                )
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VolteVectorPreview(volteId, colors.onSurface, Modifier.height(12.dp))
                    SignalVectorPreview(signalId, colors.onSurface, Modifier.size(16.dp, 13.dp))
                    WifiVectorPreview(wifiId, colors.onSurface, Modifier.size(16.dp, 13.dp))
                }
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) colors.primary else colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun VisualMiniGlyphTile(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    glyph: @Composable (Color) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val border by animateColorAsState(if (selected) colors.primary else Color.Transparent, label = "miniBorder")
    Column(
        modifier =
            modifier
                .width(80.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(
                    if (selected) colors.primaryContainer.copy(alpha = 0.48f)
                    else colors.surfaceContainerHighest.copy(alpha = 0.65f)
                )
                .border(2.dp, border, RoundedCornerShape(16.dp))
                .clickable(onClick = onClick)
                .padding(vertical = 8.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.height(36.dp), contentAlignment = Alignment.Center) {
            glyph(if (selected) colors.primary else colors.onSurface)
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) colors.primary else colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private data class ThemeSuitePreset(
    val id: String,
    val label: String,
    val subtitle: String,
    val qsStyle: String,
    val lockStyle: String,
    val powerStyle: String,
    val volStyle: String,
    val blurSurfaceId: Int,
    val statusIcons: String,
    val batteryStyle: Int,
    val isIosLock: Boolean = false,
)

private val THEME_SUITE_PRESETS =
    listOf(
        ThemeSuitePreset(
            id = "aosp",
            label = "AOSP",
            subtitle = "Clean stock layout",
            qsStyle = "aosp",
            lockStyle = "aosp",
            powerStyle = "aosp",
            volStyle = "aosp",
            blurSurfaceId = KacaPresetParams.ARCH_STOCK,
            statusIcons = "aosp",
            batteryStyle = 0,
        ),
        ThemeSuitePreset(
            id = "ios27",
            label = "iOS 27",
            subtitle = "Liquid glass pack",
            qsStyle = "ios27",
            lockStyle = "ios27",
            powerStyle = "ios27",
            volStyle = "ios27",
            blurSurfaceId = KacaPresetParams.ARCH_IOS27_GLASS,
            statusIcons = "yas-ios",
            batteryStyle = 106,
            isIosLock = true,
        ),
        ThemeSuitePreset(
            id = "hyperos4",
            label = "HyperOS 4",
            subtitle = "Frosted control center",
            qsStyle = "hyperos4",
            lockStyle = "aosp",
            powerStyle = "hyperos4",
            volStyle = "hyperos4",
            blurSurfaceId = KacaPresetParams.ARCH_CRYSTAL_FROST,
            statusIcons = "yas-hyperos4",
            batteryStyle = 104,
        ),
        ThemeSuitePreset(
            id = "coloros",
            label = "ColorOS",
            subtitle = "Split satin cards",
            qsStyle = "coloros",
            lockStyle = "aosp",
            powerStyle = "coloros",
            volStyle = "coloros",
            blurSurfaceId = KacaPresetParams.ARCH_SATIN_ACRYLIC,
            statusIcons = "yas-coloros16",
            batteryStyle = 105,
        ),
    )

/**
 * Unified 1-tap OS Theme Pack switcher (`AOSP`, `iOS 27`, `HyperOS 4`, `ColorOS`) that atomically
 * updates QS, Lock Screen, Power Menu, Volume Dialog, Glass/Blur, Status Bar Icons, and Battery
 * style with instant Undo.
 */
@Composable
fun ThemeSuiteCard(
    prefs: PrefSnapshot,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val resolver = context.contentResolver
    val view = LocalView.current
    val rawTheme = prefs[Prefs.theme]
    val qs = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "qs") }
    val lockscreen = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "lockscreen") }
    val power = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "powerMenu") }
    val vol = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "volumeDialog") }
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    fun tick() = view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)

    val curQsStyle = qs.optString("style", "aosp")
    val curLockStyle = lockscreen.optString("style", "aosp")
    val curPowerStyle = power.optString("style", "aosp")
    val curVolStyle = vol.optString("style", "aosp")

    val activeSuiteId =
        when {
            curQsStyle == "aosp" &&
                curLockStyle == "aosp" &&
                curPowerStyle == "aosp" &&
                curVolStyle == "aosp" -> "aosp"
            curQsStyle == "ios27" &&
                curLockStyle == "ios27" &&
                curPowerStyle == "ios27" &&
                curVolStyle == "ios27" -> "ios27"
            curQsStyle == "hyperos4" &&
                curLockStyle == "aosp" &&
                curPowerStyle == "hyperos4" &&
                curVolStyle == "hyperos4" -> "hyperos4"
            curQsStyle == "coloros" &&
                curLockStyle == "aosp" &&
                curPowerStyle == "coloros" &&
                curVolStyle == "coloros" -> "coloros"
            else -> "custom"
        }

    val suites = THEME_SUITE_PRESETS
    val activeSuiteLabel = suites.firstOrNull { it.id == activeSuiteId }?.label ?: "Custom"

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        StudioCard("Theme Pack") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "1-tap full pack: QS, Lock Screen, Status Bar, Battery, Power, Volume & Glass",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                AnimatedContent(
                    targetState = activeSuiteId == "custom",
                    transitionSpec = {
                        (fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) +
                            scaleIn(
                                initialScale = 0.88f,
                                animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy),
                            ))
                            .togetherWith(
                                fadeOut(spring(stiffness = Spring.StiffnessMedium)) +
                                    scaleOut(targetScale = 0.88f)
                            )
                    },
                    label = "suiteBadge",
                ) { isCustom ->
                    Surface(
                        color =
                            if (isCustom) MaterialTheme.colorScheme.tertiaryContainer
                            else MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(99.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = if (isCustom) Icons.Rounded.Tune else Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint =
                                    if (isCustom) MaterialTheme.colorScheme.onTertiaryContainer
                                    else MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = if (isCustom) "Custom" else activeSuiteLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color =
                                    if (isCustom) MaterialTheme.colorScheme.onTertiaryContainer
                                    else MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
            suites.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    pair.forEach { suite ->
                        ThemeSuiteExpressiveTile(
                            suite = suite,
                            selected = activeSuiteId == suite.id,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                tick()
                                val prevBattery = YasThemeJson.readBatteryStyle(resolver)
                                val prevRaw =
                                    YasThemeJson.applyThemeSuite(
                                        resolver = resolver,
                                        qsStyle = suite.qsStyle,
                                        lockscreenStyle = suite.lockStyle,
                                        powerMenuStyle = suite.powerStyle,
                                        volumeDialogStyle = suite.volStyle,
                                        blurSurfaceId = suite.blurSurfaceId,
                                        lockscreenClockGlass = if (suite.isIosLock) true else null,
                                        lockscreenAdaptiveStretch = if (suite.isIosLock) true else null,
                                        lockscreenHomeIndicator = if (suite.isIosLock) true else null,
                                        statusIcons = suite.statusIcons,
                                        batteryStyle = suite.batteryStyle,
                                    )
                                coroutineScope.launch {
                                    snackbarHostState.currentSnackbarData?.dismiss()
                                    val result =
                                        snackbarHostState.showSnackbar(
                                            message = "Applied ${suite.label} theme pack",
                                            actionLabel = "Undo",
                                            duration = SnackbarDuration.Short,
                                        )
                                    if (result == SnackbarResult.ActionPerformed) {
                                        tick()
                                        YasThemeJson.restoreRawTheme(resolver, prevRaw)
                                        YasThemeJson.writeBatteryStyle(resolver, prevBattery)
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = snackbarHostState.currentSnackbarData != null,
            enter = fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) +
                expandVertically(spring(dampingRatio = Spring.DampingRatioLowBouncy)),
            exit = fadeOut(spring(stiffness = Spring.StiffnessMedium)) + shrinkVertically(),
        ) {
            SnackbarHost(hostState = snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    shape = RoundedCornerShape(20.dp),
                    containerColor = MaterialTheme.colorScheme.inverseSurface,
                    contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                    actionColor = MaterialTheme.colorScheme.inversePrimary,
                )
            }
        }
    }
}

@Composable
private fun ThemeSuiteExpressiveTile(
    suite: ThemeSuitePreset,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val cornerRadius by animateDpAsState(
        targetValue = if (selected) 26.dp else 18.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "suiteCorner",
    )
    val containerColor by animateColorAsState(
        targetValue =
            if (selected) colors.primaryContainer
            else colors.surfaceContainerHigh,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "suiteBg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) colors.primary else colors.outlineVariant.copy(alpha = 0.25f),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "suiteBorder",
    )
    val shape = RoundedCornerShape(cornerRadius)
    Column(
        modifier =
            modifier
                .clip(shape)
                .background(containerColor)
                .border(if (selected) 2.dp else 1.dp, borderColor, shape)
                .clickable(onClick = onClick)
                .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier =
                Modifier.fillMaxWidth()
                    .height(52.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.surfaceContainerLowest)
                    .padding(7.dp),
        ) {
            QsSkinPreviewGlyph(id = suite.id, modifier = Modifier.fillMaxSize())
            androidx.compose.animation.AnimatedVisibility(
                visible = selected,
                enter = fadeIn(spring(stiffness = Spring.StiffnessMedium)) + scaleIn(initialScale = 0.6f, animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy)),
                exit = fadeOut() + scaleOut(targetScale = 0.6f),
                modifier = Modifier.align(Alignment.TopEnd),
            ) {
                Box(
                    modifier =
                        Modifier.size(18.dp)
                            .clip(CircleShape)
                            .background(colors.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = colors.onPrimary,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
        Column(
            modifier = Modifier.padding(horizontal = 2.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(
                text = suite.label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                color = if (selected) colors.onPrimaryContainer else colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = suite.subtitle,
                style = MaterialTheme.typography.labelSmall,
                color =
                    if (selected) colors.onPrimaryContainer.copy(alpha = 0.78f)
                    else colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun QsSkinPreviewGlyph(
    id: String,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        when (id) {
            "hyperos4" -> {
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.weight(1f).fillMaxSize().clip(RoundedCornerShape(6.dp)).background(colors.primary))
                    Box(Modifier.weight(1f).fillMaxSize().clip(RoundedCornerShape(6.dp)).background(colors.tertiary))
                }
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    repeat(4) { i ->
                        Box(
                            Modifier.weight(1f)
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(if (i < 2) colors.secondary else colors.surfaceContainerHighest)
                        )
                    }
                }
            }
            "ios27" -> {
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(
                        Modifier.weight(1.2f)
                            .fillMaxSize()
                            .clip(RoundedCornerShape(7.dp))
                            .background(colors.primary.copy(alpha = 0.65f))
                    )
                    Box(
                        Modifier.weight(0.4f)
                            .fillMaxSize()
                            .clip(CircleShape)
                            .background(colors.secondary.copy(alpha = 0.72f))
                    )
                    Box(
                        Modifier.weight(0.4f)
                            .fillMaxSize()
                            .clip(CircleShape)
                            .background(colors.tertiary.copy(alpha = 0.72f))
                    )
                }
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    repeat(4) { i ->
                        Box(
                            Modifier.weight(1f)
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(
                                    if (i == 0) colors.primary.copy(alpha = 0.8f)
                                    else colors.surfaceContainerHighest
                                )
                        )
                    }
                }
            }
            "coloros" -> {
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.weight(1.3f).fillMaxSize().clip(RoundedCornerShape(5.dp)).background(colors.primary))
                    Box(Modifier.weight(0.7f).fillMaxSize().clip(RoundedCornerShape(5.dp)).background(colors.secondaryContainer))
                }
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    repeat(3) {
                        Box(Modifier.weight(1f).fillMaxSize().clip(RoundedCornerShape(5.dp)).background(colors.surfaceContainerHighest))
                    }
                }
            }
            else -> {
                repeat(2) { r ->
                    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(
                            Modifier.weight(1f)
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(if (r == 0) colors.primary else colors.surfaceContainerHighest)
                        )
                        Box(
                            Modifier.weight(1f)
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(if (r == 0) colors.secondaryContainer else colors.surfaceContainerHighest)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QsSkinVisualTile(
    id: String,
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val cornerRadius by animateDpAsState(
        targetValue = if (selected) 22.dp else 16.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "qsCorner",
    )
    val border by animateColorAsState(if (selected) colors.primary else Color.Transparent, label = "qsBorder")
    val bg by animateColorAsState(
        if (selected) colors.primaryContainer.copy(alpha = 0.6f)
        else colors.surfaceContainerHighest.copy(alpha = 0.68f),
        label = "qsBg",
    )
    Column(
        modifier =
            modifier
                .clip(RoundedCornerShape(cornerRadius))
                .background(bg)
                .border(2.dp, border, RoundedCornerShape(cornerRadius))
                .clickable(onClick = onClick)
                .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        QsSkinPreviewGlyph(
            id = id,
            modifier =
                Modifier.fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(colors.surfaceContainerLowest)
                    .padding(6.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) colors.primary else colors.onSurface,
            maxLines = 1,
        )
    }
}
