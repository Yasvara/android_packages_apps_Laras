/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.yasvara.laras.ui.studio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Brightness2
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.PathParser
import kotlinx.coroutines.delay
import org.json.JSONObject
import org.yasvara.laras.catalog.Prefs
import org.yasvara.laras.catalog.Surface as StudioSurface
import org.yasvara.laras.data.PrefSnapshot
import org.yasvara.laras.data.theme.EmojiFontApplier
import org.yasvara.laras.data.theme.YasThemeJson
import org.yasvara.laras.ui.Route
import org.yasvara.laras.ui.preview.DeviceState

/**
 * Material You Expressive Visual Bento Hub for `SystemGroup.STYLE`.
 *
 * Every card displays a live visual preview of the user's currently active customization
 * (wallpaper + Monet swatches, Lock clock stretch, Status Bar icons & QS tile, Fonts & active
 * Emoji, Navbar pill & IME state, LiveBoot console, and Gestures & Power).
 */
@Composable
fun StyleHubSection(
    prefs: PrefSnapshot,
    device: DeviceState,
    onOpen: (Route) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val rawTheme = prefs[Prefs.theme]
    val qs = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "qs") }
    val sbPro = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "statusBarPro") }
    val nav = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "navbar") }
    val emoji = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "emoji") }
    val liveboot = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "liveboot") }
    val aod = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "aod") }
    val udfps = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "udfps") }
    val transitions = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "transitions") }
    val charger = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "charger") }
    val sounds = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "sounds") }

    val activeIconSet = prefs[Prefs.statusIcons].id
    val activeVolte = sbPro.optString("volteStyle", "hyperos_hd")
    val activeEmojiPack = emoji.optString("pack", "noto")
    val activeEmojiTf = remember(activeEmojiPack, emoji.optString("customPath", "")) {
        FontFamily(
            EmojiFontApplier.loadTypeface(
                context,
                activeEmojiPack,
                emoji.optString("customPath", ""),
                isEmoji = true,
            )
        )
    }

    val colors = MaterialTheme.colorScheme

    Column(
        modifier = modifier.fillMaxWidth().padding(bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // 0. 1-Tap Full OS Theme Pack Switcher (AOSP / iOS 27 / HyperOS 4 / ColorOS + Undo)
        ThemeSuiteCard(prefs = prefs)

        // 1. Full-Width Hero Card: Color & Wallpaper (Real Wallpaper Backdrop + Monet Swatches)
        Surface(
            onClick = { onOpen(Route.Color) },
            shape = RoundedCornerShape(30.dp),
            color = colors.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth().height(132.dp),
        ) {
            Box(Modifier.fillMaxSize()) {
                device.wallpaper?.let { bmp ->
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Box(
                    Modifier.fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Black.copy(alpha = 0.28f),
                                    Color.Black.copy(alpha = 0.62f),
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Color",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                        )
                        Surface(
                            shape = CircleShape,
                            color = colors.primaryContainer.copy(alpha = 0.92f),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.AutoAwesome,
                                    null,
                                    Modifier.size(14.dp),
                                    tint = colors.onPrimaryContainer,
                                )
                                Text(
                                    "Palette",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.onPrimaryContainer,
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().height(38.dp).clip(RoundedCornerShape(16.dp)),
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        listOf(colors.primary, colors.secondary, colors.tertiary, colors.surfaceContainerHighest)
                            .forEach { swatch ->
                                Box(Modifier.weight(1f).fillMaxSize().background(swatch))
                            }
                    }
                }
            }
        }

        // 2. Row 1: Lock Screen + Home Screen (Top Primary Surfaces right under Color)
        val themeRoot = remember(rawTheme) {
            rawTheme?.let { runCatching { JSONObject(it) }.getOrNull() }
        }
        val activeIconMask = remember(themeRoot) {
            themeRoot?.optString("iconMask")?.takeIf { it.isNotBlank() }
        }
        val activeIconShapeLabel = remember(themeRoot) {
            themeRoot?.optString("iconShape")?.takeIf { it.isNotBlank() }
                ?.replace('_', ' ')
                ?.replaceFirstChar { it.uppercase() }
                ?: "Stock"
        }
        val homeMaskPath = remember(activeIconMask) {
            activeIconMask?.let { runCatching { PathParser.createPathFromPathData(it).asComposePath() }.getOrNull() }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BentoCard(
                title = "Lock Screen",
                modifier = Modifier.weight(1f),
                onClick = { onOpen(Route.Editor(StudioSurface.LOCK_SCREEN)) },
            ) {
                Box(
                    modifier =
                        Modifier.fillMaxWidth()
                            .height(86.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(colors.surfaceContainerLowest),
                    contentAlignment = Alignment.Center,
                ) {
                    device.wallpaper?.let { bmp ->
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.25f)))
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "09:24",
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Black,
                            color = Color.White,
                        )
                        Text(
                            text = "Charged",
                            fontSize = 9.sp,
                            color = Color.White.copy(alpha = 0.8f),
                        )
                    }
                }
            }

            BentoCard(
                title = "Home Screen",
                subtitle = "$activeIconShapeLabel · Icons",
                modifier = Modifier.weight(1f).testTag("style_home_screen_card"),
                onClick = { onOpen(Route.Editor(StudioSurface.HOME_SCREEN)) },
            ) {
                Box(
                    modifier =
                        Modifier.fillMaxWidth()
                            .height(86.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(colors.surfaceContainerLowest),
                ) {
                    (device.homeWallpaper ?: device.wallpaper)?.let { bmp ->
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.28f)))
                    Column(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            listOf(
                                colors.primaryContainer,
                                colors.secondaryContainer,
                                colors.tertiaryContainer,
                                colors.primary,
                            ).forEach { tint ->
                                Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
                                    Spacer(
                                        Modifier.fillMaxSize().drawWithCache {
                                            val scaled = homeMaskPath?.let { mask ->
                                                Path().apply {
                                                    addPath(mask)
                                                    transform(Matrix().apply { scale(size.width / 100f, size.height / 100f) })
                                                }
                                            }
                                            onDrawBehind {
                                                if (scaled != null) drawPath(scaled, tint) else drawCircle(tint)
                                            }
                                        },
                                    )
                                }
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.76f)
                                .height(16.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.24f))
                                .border(0.75.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                        )
                    }
                }
            }
        }

        // 3. Row 2: Status & QS + Glass & Blur
        val blurSec = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "blur") }
        val blurName =
            remember(blurSec) {
                val sid = blurSec.optInt("surface", KacaPresetParams.ARCH_CRYSTAL_FROST)
                KacaPresetParams.fromId(sid, blurSec.optString("custom", ""), isDark = true).label
            }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BentoCard(
                title = "Status & QS",
                modifier = Modifier.weight(1f),
                onClick = { onOpen(Route.Editor(StudioSurface.SHADE)) },
            ) {
                Column(
                    modifier =
                        Modifier.fillMaxWidth()
                            .height(86.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(colors.surfaceContainerLowest)
                            .padding(8.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("9:24", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            VolteVectorPreview(activeVolte, colors.onSurface, Modifier.height(11.dp))
                            SignalVectorPreview(activeIconSet, colors.onSurface, Modifier.size(14.dp, 11.dp))
                            WifiVectorPreview(activeIconSet, colors.onSurface, Modifier.size(14.dp, 11.dp))
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier =
                                Modifier.weight(1f)
                                    .height(30.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(colors.primary),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                qs.optString("style", "aosp").uppercase(),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.onPrimary,
                                maxLines = 1,
                            )
                        }
                        Box(
                            modifier =
                                Modifier.weight(1f)
                                    .height(30.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(colors.secondaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "5G",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.onSecondaryContainer,
                            )
                        }
                    }
                }
            }

            BentoCard(
                title = "Glass & Blur",
                subtitle = blurName,
                modifier = Modifier.weight(1f),
                onClick = { onOpen(Route.Editor(StudioSurface.GLASS_BLUR)) },
            ) {
                Box(
                    modifier =
                        Modifier.fillMaxWidth()
                            .height(86.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(0xFF1E3A5F), Color(0xFF4C1D95), Color(0xFF0F766E))
                                )
                            )
                            .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier.size(width = 78.dp, height = 38.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.16f))
                            .border(1.dp, Color.White.copy(alpha = 0.45f), RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.BlurOn, null, Modifier.size(22.dp), tint = Color.White)
                    }
                }
            }
        }

        // 3. Row 2: Fonts & Emoji + Navbar & Keyboard
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BentoCard(
                title = "Fonts & Emoji",
                modifier = Modifier.weight(1f),
                onClick = { onOpen(Route.Editor(StudioSurface.FONTS_EMOJI)) },
            ) {
                Column(
                    modifier =
                        Modifier.fillMaxWidth()
                            .height(86.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(colors.surfaceContainerLowest)
                            .padding(10.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        Text(
                            text = "Aa Bb",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.onSurface,
                        )
                        Text(
                            text = "${(EmojiFontApplier.readFontScale(context) * 100).toInt()}%",
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            color = colors.primary,
                        )
                    }
                    Text(
                        text = "😀🔥❤️🚀✨",
                        fontSize = 15.sp,
                        fontFamily = activeEmojiTf,
                        maxLines = 1,
                    )
                }
            }

            BentoCard(
                title = "Navbar & IME",
                modifier = Modifier.weight(1f),
                onClick = { onOpen(Route.Editor(StudioSurface.NAVBAR_IME)) },
            ) {
                val pillDp = nav.optInt("pillLengthDp", 108).coerceIn(48, 220)
                val hideChin = nav.optBoolean("hideImeSpace", false)
                Column(
                    modifier =
                        Modifier.fillMaxWidth()
                            .height(86.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(colors.surfaceContainerLowest)
                            .padding(8.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        repeat(6) {
                            Box(
                                Modifier.weight(1f)
                                    .height(14.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(colors.surfaceContainerHighest)
                            )
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        repeat(5) {
                            Box(
                                Modifier.weight(1f)
                                    .height(14.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(colors.surfaceContainerHigh)
                            )
                        }
                    }
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        val frac = ((pillDp - 48f) / 172f).coerceIn(0.25f, 0.85f)
                        Box(
                            Modifier.fillMaxWidth(frac)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(if (hideChin) colors.primary else colors.onSurface)
                        )
                    }
                }
            }
        }

        // 4. Dedicated Section: Biometrics, Ambient & System Effects (each in its own clean Studio!)
        HubSectionTitle("Display & Ambient")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BentoCard(
                title = "Always-On Display",
                subtitle =
                    if (prefs[Prefs.alwaysOn])
                        if (aod.optString("mode", "partial") == "fullscreen") "Full-Screen · On" else "Partial OLED · On"
                    else "Off",
                modifier = Modifier.weight(1f),
                onClick = { onOpen(Route.Editor(StudioSurface.ALWAYS_ON)) },
            ) {
                Box(
                    modifier =
                        Modifier.fillMaxWidth()
                            .height(74.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xFF040508))
                            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "09:24",
                            fontSize = 24.sp,
                            fontWeight = FontWeight.ExtraLight,
                            color = if (prefs[Prefs.alwaysOn]) Color.White else Color.White.copy(alpha = 0.45f),
                        )
                        Text(
                            aod.optString("clockMorph", "outline").uppercase(),
                            fontSize = 8.5.sp,
                            fontFamily = FontFamily.Monospace,
                            color = colors.primary,
                        )
                    }
                }
            }

            BentoCard(
                title = "Screen Transitions",
                subtitle = transitions.optString("screenOff", "aosp").uppercase(),
                modifier = Modifier.weight(1f),
                onClick = { onOpen(Route.Editor(StudioSurface.SCREEN_TRANSITIONS)) },
            ) {
                Box(
                    modifier =
                        Modifier.fillMaxWidth()
                            .height(74.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xFF080B12))
                            .border(1.dp, colors.primary.copy(alpha = 0.25f), RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(Modifier.fillMaxSize().padding(14.dp)) {
                        drawRoundRect(
                            color = colors.primary.copy(alpha = 0.25f),
                            cornerRadius = CornerRadius(10.dp.toPx()),
                        )
                        drawLine(
                            color = Color(0xFFD6ECFF),
                            start = Offset(0f, size.height / 2f),
                            end = Offset(size.width, size.height / 2f),
                            strokeWidth = 2.5.dp.toPx(),
                        )
                    }
                    Icon(Icons.Rounded.BlurOn, null, Modifier.size(22.dp), tint = Color.White)
                }
            }
        }

        HubSectionTitle("Boot, Offline Charging & Audio")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BentoCard(
                title = "Boot & LiveBoot",
                subtitle = if (liveboot.optBoolean("enabled", false)) "LiveBoot On" else "BootAnimation",
                modifier = Modifier.weight(1f),
                onClick = { onOpen(Route.Editor(StudioSurface.BOOT_LIVEBOOT)) },
            ) {
                val isLiveBoot = liveboot.optBoolean("enabled", false)
                var tick by remember { mutableIntStateOf(0) }
                LaunchedEffect(isLiveBoot) {
                    if (!isLiveBoot) return@LaunchedEffect
                    while (true) {
                        delay(700L)
                        tick = (tick + 1) % 4
                    }
                }
                Box(
                    modifier =
                        Modifier.fillMaxWidth()
                            .height(74.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xFF06080C))
                            .border(
                                1.dp,
                                if (isLiveBoot) Color(0xFF34D399).copy(alpha = 0.45f)
                                else Color.White.copy(alpha = 0.1f),
                                RoundedCornerShape(18.dp),
                            )
                            .padding(8.dp),
                ) {
                    if (isLiveBoot) {
                        val lines =
                            listOf(
                                "[0.12] yasvara: ok",
                                "[0.45] sm8735: 120Hz",
                                "I/Kaca: ThinLTO ready",
                                "I/Init: boot_completed",
                            )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            for (i in 0 until 3) {
                                val line = lines[(tick + i) % lines.size]
                                Text(
                                    text = line,
                                    fontSize = 8.5.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = if (i == 0) Color(0xFF34D399) else Color(0xFF7DD3FC),
                                    maxLines = 1,
                                    overflow = TextOverflow.Clip,
                                )
                            }
                        }
                    } else {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                "YASVARA",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 2.sp,
                                color = Color.White,
                            )
                        }
                    }
                }
            }

            BentoCard(
                title = "Offline Charging",
                subtitle = charger.optString("style", "aosp").replace('_', ' '),
                modifier = Modifier.weight(1f),
                onClick = { onOpen(Route.Editor(StudioSurface.CHARGING_EFFECTS)) },
            ) {
                Box(
                    modifier =
                        Modifier.fillMaxWidth()
                            .height(74.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xFF060B0A))
                            .border(1.dp, Color(0xFF34D399).copy(alpha = 0.35f), RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Rounded.BatteryChargingFull, null, Modifier.size(24.dp), tint = Color(0xFF34D399))
                        Text("OFFLINE", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }
        }

        BentoCard(
            title = "System Sounds",
            subtitle = sounds.optString("preset", "aosp").replaceFirstChar { it.uppercase() },
            modifier = Modifier.fillMaxWidth(),
            onClick = { onOpen(Route.Editor(StudioSurface.SYSTEM_SOUNDS)) },
        ) {
            Box(
                modifier =
                    Modifier.fillMaxWidth()
                        .height(64.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(colors.surfaceContainerLowest),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Rounded.VolumeUp, null, Modifier.size(22.dp), tint = colors.primary)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        listOf(12.dp, 24.dp, 18.dp, 28.dp, 14.dp, 22.dp, 16.dp).forEach { h ->
                            Box(Modifier.width(4.dp).height(h).clip(CircleShape).background(colors.primary))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HubSectionTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 6.dp, top = 6.dp, bottom = 0.dp),
    )
}

@Composable
private fun BentoCard(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    preview: @Composable () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            preview()
            Column(Modifier.padding(horizontal = 4.dp, vertical = 2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
