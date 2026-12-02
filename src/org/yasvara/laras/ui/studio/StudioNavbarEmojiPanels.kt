/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.yasvara.laras.ui.studio

import android.net.Uri
import android.view.HapticFeedbackConstants
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.KeyboardHide
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.yasvara.laras.catalog.Prefs
import org.yasvara.laras.data.PrefSnapshot
import org.yasvara.laras.data.theme.EmojiFontApplier
import org.yasvara.laras.data.theme.YasThemeJson

private val UPPER_CHARS = ('A'..'Z').map { it.toString() }
private val LOWER_CHARS = ('a'..'z').map { it.toString() }
private val DIGIT_CHARS = ('0'..'9').map { it.toString() }
private val SYMBOL_CHARS =
    listOf("!", "@", "#", "$", "%", "&", "*", "+", "-", "=", "€", "¥", "£", "°", "±", "×", "÷", "?", "§", "∞")
private val EXTENDED_CHARS =
    listOf("Á", "É", "Í", "Ó", "Ú", "Ñ", "Ü", "Ç", "é", "ñ", "ü", "ß", "Ø", "Æ")
private val EMOJI_GLYPHS =
    listOf(
        "😀", "😃", "😄", "😁", "😂", "🤣", "🥰", "😍", "🤩", "🥹",
        "😎", "🥳", "😤", "🤯", "👍", "👏", "🙌", "🙏", "🫶", "🫡",
        "🔥", "❤️", "🧡", "💛", "💚", "💙", "💜", "💯", "✨", "🚀",
        "⚡", "🎧", "📱", "🎮", "🎵", "🌈", "🌙", "☕", "🍕", "🫠",
    )

private val FONT_SIZE_PRESETS =
    listOf(
        "XS" to 0.85f,
        "S" to 0.95f,
        "M" to 1.00f,
        "L" to 1.15f,
        "XL" to 1.30f,
        "XXL" to 1.50f,
    )

private val FONT_PACK_SLOTS =
    listOf(
        "aosp" to "Roboto",
        "inter" to "Inter",
        "mi_sans" to "MiSans",
        "one_sans" to "OneSans",
        "sf_style" to "SF Pro",
        "mono" to "Mono",
        "custom" to "Custom",
    )

/**
 * 100% Full-Screen Navbar & Open Keyboard (IME) Live Studio Canvas.
 */
@Composable
fun NavbarImeLiveCanvas(
    prefs: PrefSnapshot,
    modifier: Modifier = Modifier,
    fullScreen: Boolean = true,
) {
    val context = LocalContext.current
    val resolver = context.contentResolver
    val view = LocalView.current
    val density = LocalDensity.current
    val rawTheme = prefs[Prefs.theme]
    val nav = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "navbar") }
    val emoji = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "emoji") }

    val pillLen = nav.optInt("pillLengthDp", 108).coerceIn(48, 220)
    val pillThick = nav.optInt("pillThicknessDp", 4).coerceIn(2, 8)
    val pillAlpha = (nav.optInt("pillOpacity", 85).coerceIn(0, 100)) / 100f
    val hideImeSpace = nav.optBoolean("hideImeSpace", false)
    val activeEmojiPack = emoji.optString("pack", "noto")
    val liveEmojiTf =
        remember(activeEmojiPack, emoji.optString("customPath", "")) {
            FontFamily(
                EmojiFontApplier.loadTypeface(
                    context,
                    activeEmojiPack,
                    emoji.optString("customPath", ""),
                    isEmoji = true,
                )
            )
        }

    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    var sampleText by remember { mutableStateOf("Ketik disini · Test IME chin & emoji 😀🔥🚀✨") }

    LaunchedEffect(fullScreen) {
        if (fullScreen) {
            delay(160L)
            runCatching {
                focusRequester.requestFocus()
                keyboard?.show()
            }
        }
    }

    Surface(
        modifier = modifier.fillMaxSize().imePadding(),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier =
                Modifier.fillMaxSize()
                    .then(if (fullScreen) Modifier.statusBarsPadding().padding(top = 60.dp) else Modifier)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "Live Keyboard Test",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilledTonalButton(
                                    onClick = {
                                        focusRequester.requestFocus()
                                        keyboard?.show()
                                    },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                ) {
                                    Icon(Icons.Rounded.Keyboard, null, Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Show", fontSize = 12.sp)
                                }
                                FilledTonalButton(
                                    onClick = { keyboard?.hide() },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Icon(Icons.Rounded.KeyboardHide, null, Modifier.size(16.dp))
                                }
                            }
                        }

                        Box(
                            modifier =
                                Modifier.fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                                    .border(
                                        1.dp,
                                        MaterialTheme.colorScheme.outlineVariant,
                                        RoundedCornerShape(14.dp),
                                    )
                                    .padding(12.dp)
                        ) {
                            BasicTextField(
                                value = sampleText,
                                onValueChange = { sampleText = it },
                                textStyle =
                                    TextStyle(
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 16.sp,
                                        fontFamily = liveEmojiTf,
                                    ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "Hide IME Bottom Space & Arrow",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    if (hideImeSpace) "Chin & down-arrow hidden (reopen IME to verify)"
                                    else "System default IME bar",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = hideImeSpace,
                                onCheckedChange = { v ->
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    YasThemeJson.mutateSection(resolver, "navbar") { it.put("hideImeSpace", v) }
                                },
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    "Drag pill edge · ${pillLen} × ${pillThick} dp · ${(pillAlpha * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.primary,
                )
                Box(
                    modifier =
                        Modifier.fillMaxWidth()
                            .height(38.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .pointerInput(pillLen) {
                                var dragAccum = 0f
                                detectHorizontalDragGestures(
                                    onDragStart = { dragAccum = 0f },
                                    onHorizontalDrag = { change, amount ->
                                        change.consume()
                                        dragAccum += amount
                                        val deltaDp = (dragAccum / density.density).roundToInt() * 2
                                        if (deltaDp != 0) {
                                            dragAccum = 0f
                                            val next = (pillLen + deltaDp).coerceIn(48, 220)
                                            if (next != pillLen) {
                                                YasThemeJson.mutateSection(resolver, "navbar") {
                                                    it.put("pillLengthDp", next)
                                                }
                                            }
                                        }
                                    },
                                )
                            },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier =
                            Modifier.width(pillLen.dp)
                                .height(pillThick.dp)
                                .alpha(pillAlpha)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.onSurface)
                    )
                }
            }
        }
    }
}

@Composable
fun StudioNavbarImeControls(prefs: PrefSnapshot) {
    val context = LocalContext.current
    val resolver = context.contentResolver
    val view = LocalView.current
    val rawTheme = prefs[Prefs.theme]
    val nav = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "navbar") }

    fun tick() = view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        StudioCard("Gesture Navbar Pill") {
            val pillLen = nav.optInt("pillLengthDp", 108)
            Row(Modifier.fillMaxWidth()) {
                Text("Pill Width", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text("${pillLen} dp", style = MaterialTheme.typography.labelMedium)
            }
            Slider(
                value = pillLen.toFloat(),
                onValueChange = { f ->
                    val v = f.roundToInt()
                    YasThemeJson.mutateSection(resolver, "navbar") { it.put("pillLengthDp", v) }
                },
                valueRange = 48f..220f,
            )

            val pillThick = nav.optInt("pillThicknessDp", 4)
            Row(Modifier.fillMaxWidth()) {
                Text("Pill Height", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text("${pillThick} dp", style = MaterialTheme.typography.labelMedium)
            }
            Slider(
                value = pillThick.toFloat(),
                onValueChange = { f ->
                    val v = f.roundToInt().coerceIn(2, 8)
                    if (v != pillThick) {
                        tick()
                        YasThemeJson.mutateSection(resolver, "navbar") { it.put("pillThicknessDp", v) }
                    }
                },
                valueRange = 2f..8f,
                steps = 5,
            )

            val pillOpacity = nav.optInt("pillOpacity", 85)
            Row(Modifier.fillMaxWidth()) {
                Text("Pill Opacity", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text("$pillOpacity%", style = MaterialTheme.typography.labelMedium)
            }
            Slider(
                value = pillOpacity.toFloat(),
                onValueChange = { f ->
                    val v = f.roundToInt().coerceIn(0, 100)
                    YasThemeJson.mutateSection(resolver, "navbar") { it.put("pillOpacity", v) }
                },
                valueRange = 0f..100f,
            )

            StudioSwitchRow(
                title = "Hide IME Bottom Space & Arrow",
                subtitle = "Remove chin & dismiss down-arrow beneath keyboard",
                checked = nav.optBoolean("hideImeSpace", false),
                onCheckedChange = { v ->
                    tick()
                    YasThemeJson.mutateSection(resolver, "navbar") { it.put("hideImeSpace", v) }
                },
            )
            StudioSwitchRow(
                title = "IME Cursor Arrows",
                subtitle = "Left/right cursor buttons while typing",
                checked = nav.optBoolean("showImeArrows", false),
                onCheckedChange = { v ->
                    tick()
                    YasThemeJson.mutateSection(resolver, "navbar") { it.put("showImeArrows", v) }
                },
            )
        }
    }
}

/**
 * 100% Full-Screen Fonts & Emoji Live Canvas:
 * - Expressive Font Size selector: `XS / S / M / L / XL / XXL` pills + numeric `%` / `sp` stepper + slider!
 * - Complete `A–Z`, `a–z`, `0–9`, Symbols, Extended Latin, & Color Emoji Glyph Coverage Inspector!
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FontsEmojiLiveCanvas(
    prefs: PrefSnapshot,
    modifier: Modifier = Modifier,
    fullScreen: Boolean = true,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val rawTheme = prefs[Prefs.theme]
    val fonts = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "fonts") }
    val emoji = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "emoji") }

    val fontPack = fonts.optString("pack", "aosp")
    val fontPath = fonts.optString("customPath", "")
    val emojiPack = emoji.optString("pack", "noto")
    val emojiPath = emoji.optString("customPath", "")

    val uiTypeface =
        remember(fontPack, fontPath, fonts.optLong("revision", 0L)) {
            EmojiFontApplier.loadTypeface(context, fontPack, fontPath, isEmoji = false)
        }
    val emojiTypeface =
        remember(emojiPack, emojiPath, emoji.optLong("revision", 0L)) {
            EmojiFontApplier.loadTypeface(context, emojiPack, emojiPath, isEmoji = true)
        }

    val allTextGlyphs = remember { UPPER_CHARS + LOWER_CHARS + DIGIT_CHARS + SYMBOL_CHARS + EXTENDED_CHARS }
    val textCoverage = remember(uiTypeface) { EmojiFontApplier.checkCoverage(uiTypeface, allTextGlyphs) }
    val emojiCoverage = remember(emojiTypeface) { EmojiFontApplier.checkCoverage(emojiTypeface, EMOJI_GLYPHS) }

    var liveScale by remember { mutableFloatStateOf(EmojiFontApplier.readFontScale(context)) }
    val uiFamily = remember(uiTypeface) { FontFamily(uiTypeface) }
    val emojiFamily = remember(emojiTypeface) { FontFamily(emojiTypeface) }
    val colors = MaterialTheme.colorScheme

    fun applyScale(next: Float) {
        val clamped = ((next * 20f).roundToInt() / 20f).coerceIn(0.85f, 1.50f)
        if (abs(clamped - liveScale) > 0.005f) {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            liveScale = clamped
            EmojiFontApplier.writeFontScale(context, clamped)
        }
    }

    val currentPresetLabel =
        FONT_SIZE_PRESETS.minByOrNull { abs(it.second - liveScale) }?.first ?: "M"

    Surface(
        modifier = modifier.fillMaxSize(),
        color = colors.surface,
        contentColor = colors.onSurface,
    ) {
        LazyColumn(
            modifier =
                Modifier.fillMaxSize()
                    .then(if (fullScreen) Modifier.statusBarsPadding().padding(top = 60.dp) else Modifier),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 110.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 1. Live 1:1 Size & Specimen Card with XS/S/M/L/XL/XXL + Numeric % / sp Controls
            item(key = "specimen") {
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = colors.surfaceContainerHigh,
                    contentColor = colors.onSurface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "09:24",
                                fontSize = (34f * liveScale).sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = uiFamily,
                            )
                            CoverageBadge(
                                label = "Font ${textCoverage.percent}%",
                                missingCount = textCoverage.missing.size,
                            )
                        }
                        Text(
                            "Size $currentPresetLabel · ${(liveScale * 100).roundToInt()}% (${"%.1f".format(14f * liveScale)} sp)",
                            fontSize = (15f * liveScale).sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = uiFamily,
                            color = colors.primary,
                        )
                        Text(
                            "Sphinx of black quartz, judge my vow — 0123456789",
                            fontSize = (13.5f * liveScale).sp,
                            fontFamily = uiFamily,
                            color = colors.onSurfaceVariant,
                        )

                        // Expressive XS / S / M / L / XL / XXL Presets
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(FONT_SIZE_PRESETS, key = { it.first }) { (tag, factor) ->
                                val isSel = abs(liveScale - factor) < 0.03f
                                FilterChip(
                                    selected = isSel,
                                    onClick = { applyScale(factor) },
                                    label = {
                                        Text(
                                            "$tag · ${(factor * 100).roundToInt()}%",
                                            fontSize = 12.sp,
                                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                        )
                                    },
                                )
                            }
                        }

                        // Numeric Stepper (- / 100% / +) + Fine Slider
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilledTonalIconButton(
                                onClick = { applyScale(liveScale - 0.05f) },
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(Icons.Rounded.Remove, "Smaller", Modifier.size(18.dp))
                            }
                            Slider(
                                value = liveScale,
                                onValueChange = { s ->
                                    liveScale = s
                                    EmojiFontApplier.writeFontScale(context, s)
                                },
                                valueRange = 0.85f..1.50f,
                                modifier = Modifier.weight(1f),
                            )
                            FilledTonalIconButton(
                                onClick = { applyScale(liveScale + 0.05f) },
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(Icons.Rounded.Add, "Larger", Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            // 2. Complete Character Coverage Grid (A–Z, a–z, 0–9, Symbols, Accents)
            item(key = "upper") {
                GlyphMapCard("A – Z", UPPER_CHARS, uiFamily, textCoverage.missing, 16f * liveScale)
            }
            item(key = "lower") {
                GlyphMapCard("a – z", LOWER_CHARS, uiFamily, textCoverage.missing, 16f * liveScale)
            }
            item(key = "digits_symbols") {
                GlyphMapCard(
                    "0 – 9 & Symbols",
                    DIGIT_CHARS + SYMBOL_CHARS + EXTENDED_CHARS,
                    uiFamily,
                    textCoverage.missing,
                    15f * liveScale,
                )
            }

            // 3. Complete Color Emoji Grid + Missing Emoji Detector
            item(key = "emoji_grid") {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = colors.surfaceContainerHigh,
                    contentColor = colors.onSurface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "Emoji · ${emojiPack.uppercase()}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            CoverageBadge(
                                label = "Emoji ${emojiCoverage.percent}%",
                                missingCount = emojiCoverage.missing.size,
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            EMOJI_GLYPHS.forEach { glyph ->
                                val isMissing = glyph in emojiCoverage.missing
                                Box(
                                    modifier =
                                        Modifier.size(38.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(
                                                if (isMissing) colors.errorContainer
                                                else colors.surfaceContainerLowest
                                            )
                                            .border(
                                                width = if (isMissing) 1.5.dp else 0.dp,
                                                color = if (isMissing) colors.error else Color.Transparent,
                                                shape = RoundedCornerShape(12.dp),
                                            ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = if (isMissing) "□" else glyph,
                                        fontSize = 20.sp,
                                        fontFamily = emojiFamily,
                                        color = if (isMissing) colors.onErrorContainer else colors.onSurface,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CoverageBadge(label: String, missingCount: Int) {
    val colors = MaterialTheme.colorScheme
    val ok = missingCount == 0
    Surface(
        shape = CircleShape,
        color = if (ok) colors.primaryContainer else colors.errorContainer,
        contentColor = if (ok) colors.onPrimaryContainer else colors.onErrorContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                null,
                Modifier.size(14.dp),
                tint = if (ok) colors.onPrimaryContainer else colors.onErrorContainer,
            )
            Text(
                text = if (ok) "$label · OK" else "$missingCount missing □",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = if (ok) colors.onPrimaryContainer else colors.onErrorContainer,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GlyphMapCard(
    title: String,
    chars: List<String>,
    family: FontFamily,
    missing: Set<String>,
    fontSizeSp: Float,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = colors.surfaceContainerHigh,
        contentColor = colors.onSurface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = colors.primary,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                chars.forEach { ch ->
                    val isMiss = ch in missing
                    Box(
                        modifier =
                            Modifier.size(30.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(
                                    if (isMiss) colors.errorContainer else colors.surfaceContainerLowest
                                )
                                .border(
                                    if (isMiss) 1.5.dp else 0.dp,
                                    if (isMiss) colors.error else Color.Transparent,
                                    RoundedCornerShape(9.dp),
                                ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (isMiss) "□" else ch,
                            fontSize = fontSizeSp.coerceIn(13f, 22f).sp,
                            fontFamily = family,
                            textAlign = TextAlign.Center,
                            color = if (isMiss) colors.onErrorContainer else colors.onSurface,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Fonts & Emoji Studio Inspector Sheet:
 * - 1-tap direct online download for latest Emoji packs (`iOS 26.4`, `OneUI 8.5`, `WhatsApp 2.26`,
 *   `Fluent 3D 26H2`, `Twemoji 17.0`, `OpenMoji 17.0`, `Noto 3D U18`, `JoyPixels 11`)
 * - Rust SFNT verification + `head.fontRevision` re-stamping + system-wide `FontManager` apply
 */
@Composable
fun StudioFontsEmojiControls(prefs: PrefSnapshot) {
    val context = LocalContext.current
    val resolver = context.contentResolver
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val rawTheme = prefs[Prefs.theme]
    val fonts = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "fonts") }
    val emoji = remember(rawTheme) { YasThemeJson.readSection(rawTheme, "emoji") }

    var pendingFontSlot by remember { mutableStateOf("custom") }
    var pendingEmojiSlot by remember { mutableStateOf("custom") }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var downloadingPack by remember { mutableStateOf<String?>(null) }
    var downloadPct by remember { mutableIntStateOf(0) }
    var refreshKey by remember { mutableIntStateOf(0) }

    fun tick() = view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)

    val fontPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri == null) return@rememberLauncherForActivityResult
            scope.launch {
                val out =
                    withContext(Dispatchers.IO) {
                        EmojiFontApplier.importAndApply(context, uri, pendingFontSlot, isEmoji = false)
                    }
                statusMsg = out.message
                refreshKey++
            }
        }

    val emojiPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri == null) return@rememberLauncherForActivityResult
            scope.launch {
                val out =
                    withContext(Dispatchers.IO) {
                        EmojiFontApplier.importAndApply(context, uri, pendingEmojiSlot, isEmoji = true)
                    }
                statusMsg = out.message
                refreshKey++
            }
        }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        downloadingPack?.let { packName ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Downloading $packName · $downloadPct%",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    LinearProgressIndicator(
                        progress = { (downloadPct / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        statusMsg?.let { msg ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        StudioCard("Color Emoji Packs (Latest U17/U18 · 1-Tap Download)") {
            val activeEmoji = emoji.optString("pack", "noto")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(EmojiFontApplier.ONLINE_EMOJI_CATALOG, key = { it.id }) { entry ->
                    val installedFile = remember(entry.id, refreshKey) {
                        EmojiFontApplier.installedPackFile(context, entry.id, true)
                    }
                    val isBuiltIn = entry.id == "noto"
                    val isActive = activeEmoji == entry.id
                    val isBusy = downloadingPack == entry.label
                    PackTile(
                        title = entry.label,
                        sample = "😀",
                        badge =
                            when {
                                isBusy -> "$downloadPct%"
                                isActive -> "Active"
                                isBuiltIn || installedFile != null -> "Ready"
                                else -> "Get · ${entry.version}"
                            },
                        showDownloadIcon = !isBuiltIn && installedFile == null && !isBusy,
                        selected = isActive,
                        onClick = {
                            if (downloadingPack != null) return@PackTile
                            tick()
                            if (isBuiltIn) {
                                YasThemeJson.mutateSection(resolver, "emoji") {
                                    it.put("pack", "noto")
                                    it.remove("customPath")
                                }
                                statusMsg = "Switched to built-in Noto Emoji"
                            } else if (installedFile != null) {
                                YasThemeJson.mutateSection(resolver, "emoji") {
                                    it.put("pack", entry.id)
                                    it.put("customPath", installedFile.absolutePath)
                                    it.put("revision", System.currentTimeMillis())
                                }
                                statusMsg = "Applied ${entry.label}"
                            } else {
                                downloadingPack = entry.label
                                downloadPct = 0
                                statusMsg = null
                                scope.launch {
                                    val out =
                                        withContext(Dispatchers.IO) {
                                            EmojiFontApplier.downloadAndApplyEmojiPack(context, entry) { pct ->
                                                downloadPct = pct
                                            }
                                        }
                                    downloadingPack = null
                                    statusMsg = out.message
                                    refreshKey++
                                }
                            }
                        },
                    )
                }
            }
            Button(
                onClick = {
                    pendingEmojiSlot = "custom"
                    emojiPicker.launch(arrayOf("font/ttf", "application/zip", "application/octet-stream"))
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.FileUpload, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Import Custom Emoji (.ttf / .zip)")
            }
        }

        StudioCard("System Font Pack") {
            val activeFont = fonts.optString("pack", "aosp")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(FONT_PACK_SLOTS, key = { it.first }) { (id, label) ->
                    val installedFile = remember(id, refreshKey) { EmojiFontApplier.installedPackFile(context, id, false) }
                    val isBuiltIn = id == "aosp"
                    val isActive = activeFont == id
                    PackTile(
                        title = label,
                        sample = "Aa",
                        badge =
                            when {
                                isActive -> "Active"
                                isBuiltIn || installedFile != null -> "Ready"
                                else -> "Import"
                            },
                        showDownloadIcon = false,
                        selected = isActive,
                        onClick = {
                            tick()
                            if (isBuiltIn) {
                                YasThemeJson.mutateSection(resolver, "fonts") {
                                    it.put("pack", "aosp")
                                    it.remove("customPath")
                                }
                            } else if (installedFile != null) {
                                YasThemeJson.mutateSection(resolver, "fonts") {
                                    it.put("pack", id)
                                    it.put("customPath", installedFile.absolutePath)
                                }
                            } else {
                                pendingFontSlot = id
                                fontPicker.launch(arrayOf("font/ttf", "font/otf", "application/zip", "application/octet-stream"))
                            }
                        },
                    )
                }
            }
            FilledTonalButton(
                onClick = {
                    pendingFontSlot = "custom"
                    fontPicker.launch(arrayOf("font/ttf", "font/otf", "application/zip", "application/octet-stream"))
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.FileUpload, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Import Font (.ttf / .otf / .zip)")
            }
        }
    }
}

@Composable
private fun PackTile(
    title: String,
    sample: String,
    badge: String,
    showDownloadIcon: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier =
            Modifier.width(92.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(
                    if (selected) colors.primaryContainer.copy(alpha = 0.58f)
                    else colors.surfaceContainerHighest.copy(alpha = 0.72f)
                )
                .border(
                    2.dp,
                    if (selected) colors.primary else Color.Transparent,
                    RoundedCornerShape(18.dp),
                )
                .clickable(onClick = onClick)
                .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(sample, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            if (showDownloadIcon) {
                Icon(Icons.Rounded.CloudDownload, null, Modifier.size(11.dp), tint = colors.primary)
            }
            Text(
                badge,
                fontSize = 10.sp,
                color = if (selected || showDownloadIcon) colors.primary else colors.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}
