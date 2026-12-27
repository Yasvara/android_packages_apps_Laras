/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.yasvara.laras.ui.studio

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas as AndroidCanvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Exact optical parameters mirroring `vendor/yasvara/theme-core/kaca/src/lib.rs`
 * (`YasKacaArchetype` 0..8 and custom 8-float CSV format).
 */
data class KacaPresetParams(
    val archId: Int,
    val label: String,
    val vibrancy: Float,
    val bevelScale: Float,
    val dispersion: Float,
    val rimIntensity: Float,
    val lumaCeiling: Float,
    val tintAlpha: Float,
    val squircleN: Float,
    val radiusScale: Float,
    val isOff: Boolean = false,
    val isRefractive: Boolean = false,
    val refractMult: Float = 1.18f,
    val falloffP: Float = 2.2f,
    val rimSharpMix: Float = 0.38f,
    val lumaFloor: Float = 0.0f,
    val labClampMix: Float = 0.0f,
    val linearLightAlpha: Float = 0.0f,
) {
    fun toCustomCsv(): String = companionToCsv(this)

    companion object {
        const val ARCH_OFF = 0
        const val ARCH_STOCK = 1
        const val ARCH_FROSTED_HAZE = 2
        const val ARCH_CRYSTAL_FROST = 3
        const val ARCH_LIQUID_GLASS_REGULAR = 4
        const val ARCH_LIQUID_GLASS_CLEAR = 5
        const val ARCH_SATIN_ACRYLIC = 6
        const val ARCH_PRISMATIC_CROWN = 7
        const val ARCH_CUSTOM = 8
        const val ARCH_IOS27_GLASS = 9
        const val ARCH_IOS27_PASSCODE = 10

        private const val CONTINUOUS_EXTENT_COEFF = 0.52866483f

        /** Maps string archetype keys used in theme JSON to numeric IDs `0..10`. */
        fun idFromName(name: String): Int =
            when (name.lowercase(Locale.US).trim()) {
                "off", "none", "0" -> ARCH_OFF
                "stock", "stock_aosp", "1" -> ARCH_STOCK
                "frosted_haze", "haze", "2" -> ARCH_FROSTED_HAZE
                "hyper_frost", "crystal_frost", "perceptual_frost", "3" -> ARCH_CRYSTAL_FROST
                "liquid_glass_regular", "liquid_glass", "liquid", "4" -> ARCH_LIQUID_GLASS_REGULAR
                "liquid_glass_clear", "clear_glass", "clear", "5" -> ARCH_LIQUID_GLASS_CLEAR
                "fluent_acrylic", "satin_acrylic", "acrylic", "6" -> ARCH_SATIN_ACRYLIC
                "prismatic_crown", "prismatic", "7" -> ARCH_PRISMATIC_CROWN
                "custom", "8" -> ARCH_CUSTOM
                "ios27_glass", "ios_glass", "9" -> ARCH_IOS27_GLASS
                "ios27_passcode", "ios_passcode", "10" -> ARCH_IOS27_PASSCODE
                else -> ARCH_STOCK
            }

        /** Builds exact Kaca preset parameters for archetype ID `0..10` matching `YasKacaController`. */
        fun fromId(
            archId: Int,
            customCsv: String = "",
            isDark: Boolean = true,
        ): KacaPresetParams =
            when (archId.coerceIn(ARCH_OFF, ARCH_IOS27_PASSCODE)) {
                ARCH_OFF ->
                    KacaPresetParams(
                        archId = ARCH_OFF,
                        label = "Off",
                        vibrancy = 1.0f,
                        bevelScale = 0.0f,
                        dispersion = 0.0f,
                        rimIntensity = 0.0f,
                        lumaCeiling = 1.0f,
                        tintAlpha = 0.0f,
                        squircleN = 2.0f,
                        radiusScale = 0.0f,
                        isOff = true,
                        isRefractive = false,
                    )
                ARCH_STOCK ->
                    KacaPresetParams(
                        archId = ARCH_STOCK,
                        label = "Stock Blur",
                        vibrancy = 1.0f,
                        bevelScale = 0.0f,
                        dispersion = 0.0f,
                        rimIntensity = 0.0f,
                        lumaCeiling = 1.0f,
                        tintAlpha = 0.14f,
                        squircleN = 2.0f,
                        radiusScale = 1.0f,
                        isRefractive = false,
                    )
                ARCH_FROSTED_HAZE ->
                    KacaPresetParams(
                        archId = ARCH_FROSTED_HAZE,
                        label = "Frosted Haze",
                        vibrancy = 1.42f,
                        bevelScale = 0.0f,
                        dispersion = 0.0f,
                        rimIntensity = 0.0f,
                        lumaCeiling = if (isDark) 0.20f else 0.84f,
                        tintAlpha = 0.24f,
                        squircleN = 2.0f,
                        radiusScale = 1.05f,
                        isRefractive = false,
                    )
                ARCH_CRYSTAL_FROST ->
                    KacaPresetParams(
                        archId = ARCH_CRYSTAL_FROST,
                        label = "Crystal Frost",
                        vibrancy = 1.18f,
                        bevelScale = 0.0f,
                        dispersion = 0.0f,
                        rimIntensity = 0.18f,
                        lumaCeiling = 0.588f,
                        tintAlpha = 0.14f,
                        squircleN = 2.4f,
                        radiusScale = 1.12f,
                        isRefractive = false,
                        lumaFloor = 0.071f,
                        labClampMix = 1.0f,
                        linearLightAlpha = 0.70f,
                    )
                ARCH_LIQUID_GLASS_REGULAR ->
                    KacaPresetParams(
                        archId = ARCH_LIQUID_GLASS_REGULAR,
                        label = "Liquid Glass",
                        vibrancy = 1.45f,
                        bevelScale = 1.0f,
                        dispersion = 0.048f,
                        rimIntensity = 0.75f,
                        lumaCeiling = 0.22f,
                        tintAlpha = 0.20f,
                        squircleN = 4.0f,
                        radiusScale = 1.0f,
                        isRefractive = true,
                        refractMult = 1.18f,
                        falloffP = 2.2f,
                        rimSharpMix = 0.38f,
                    )
                ARCH_LIQUID_GLASS_CLEAR ->
                    KacaPresetParams(
                        archId = ARCH_LIQUID_GLASS_CLEAR,
                        label = "Clear Glass",
                        vibrancy = 1.38f,
                        bevelScale = 1.18f,
                        dispersion = 0.055f,
                        rimIntensity = 0.88f,
                        lumaCeiling = 0.28f,
                        tintAlpha = 0.12f,
                        squircleN = 4.0f,
                        radiusScale = 0.82f,
                        isRefractive = true,
                        refractMult = 1.40f,
                        falloffP = 2.6f,
                        rimSharpMix = 0.55f,
                    )
                ARCH_SATIN_ACRYLIC ->
                    KacaPresetParams(
                        archId = ARCH_SATIN_ACRYLIC,
                        label = "Satin Acrylic",
                        vibrancy = 1.50f,
                        bevelScale = 0.55f,
                        dispersion = 0.018f,
                        rimIntensity = 0.45f,
                        lumaCeiling = 0.16f,
                        tintAlpha = 0.30f,
                        squircleN = 2.8f,
                        radiusScale = 1.25f,
                        isRefractive = true,
                        refractMult = 0.72f,
                        falloffP = 1.8f,
                        rimSharpMix = 0.15f,
                    )
                ARCH_PRISMATIC_CROWN ->
                    KacaPresetParams(
                        archId = ARCH_PRISMATIC_CROWN,
                        label = "Prismatic Crown",
                        vibrancy = 1.52f,
                        bevelScale = 1.27f,
                        dispersion = 0.085f,
                        rimIntensity = 0.82f,
                        lumaCeiling = 0.22f,
                        tintAlpha = 0.18f,
                        squircleN = 4.0f,
                        radiusScale = 0.95f,
                        isRefractive = true,
                        refractMult = 1.52f,
                        falloffP = 2.4f,
                        rimSharpMix = 0.46f,
                    )
                ARCH_IOS27_GLASS ->
                    KacaPresetParams(
                        archId = ARCH_IOS27_GLASS,
                        label = "iOS 27 Glass",
                        vibrancy = 1.48f,
                        bevelScale = 1.12f,
                        dispersion = 0.052f,
                        rimIntensity = 0.84f,
                        lumaCeiling = 0.26f,
                        tintAlpha = 0.18f,
                        squircleN = 4.2f,
                        radiusScale = 1.0f,
                        isRefractive = true,
                        refractMult = 1.28f,
                        falloffP = 2.3f,
                        rimSharpMix = 0.48f,
                    )
                ARCH_IOS27_PASSCODE ->
                    KacaPresetParams(
                        archId = ARCH_IOS27_PASSCODE,
                        label = "iOS 27 Passcode",
                        vibrancy = 1.40f,
                        bevelScale = 1.04f,
                        dispersion = 0.044f,
                        rimIntensity = 0.80f,
                        lumaCeiling = 0.30f,
                        tintAlpha = 0.22f,
                        squircleN = 4.0f,
                        radiusScale = 1.05f,
                        isRefractive = true,
                        refractMult = 1.15f,
                        falloffP = 2.2f,
                        rimSharpMix = 0.42f,
                    )
                else -> parseCustomCsv(customCsv)
            }

        fun fromName(
            name: String,
            customCsv: String = "",
            isDark: Boolean = true,
        ): KacaPresetParams = fromId(idFromName(name), customCsv, isDark)

        /**
         * Parses `"vibrancy,bevel,disp,rim,lumaCeil,tintAlpha,squircleN,radiusScale"` with the
         * exact bounds clamping from `vendor/yasvara/theme-core/kaca/src/lib.rs:514-527`.
         */
        fun parseCustomCsv(csv: String): KacaPresetParams {
            val defaults = floatArrayOf(1.42f, 1.0f, 0.048f, 0.75f, 0.22f, 0.20f, 4.0f, 1.0f)
            if (csv.isNotBlank()) {
                val parts = csv.split(',')
                for (i in 0 until min(parts.size, 8)) {
                    parts[i].trim().toFloatOrNull()?.takeIf { it.isFinite() }?.let { defaults[i] = it }
                }
            }
            val vibrancy = defaults[0].coerceIn(0.80f, 1.80f)
            val bevelScale = defaults[1].coerceIn(0.0f, 1.50f)
            val dispersion = defaults[2].coerceIn(0.0f, 0.10f)
            val rimIntensity = defaults[3].coerceIn(0.0f, 1.0f)
            val lumaCeiling = defaults[4].coerceIn(0.14f, 0.40f)
            val tintAlpha = defaults[5].coerceIn(0.0f, 0.60f)
            val squircleN = defaults[6].coerceIn(2.0f, 4.0f)
            val radiusScale = defaults[7].coerceIn(0.25f, 2.0f)
            return KacaPresetParams(
                archId = ARCH_CUSTOM,
                label = "Custom Studio",
                vibrancy = vibrancy,
                bevelScale = bevelScale,
                dispersion = dispersion,
                rimIntensity = rimIntensity,
                lumaCeiling = lumaCeiling,
                tintAlpha = tintAlpha,
                squircleN = squircleN,
                radiusScale = radiusScale,
                isOff = false,
                isRefractive = bevelScale > 0.025f,
                refractMult = 1.18f * bevelScale.coerceIn(0.5f, 1.4f),
                falloffP = 2.2f,
                rimSharpMix = (0.38f * bevelScale).coerceIn(0.0f, 0.60f),
            )
        }

        fun toCustomCsv(params: KacaPresetParams): String = companionToCsv(params)

        private fun companionToCsv(p: KacaPresetParams): String =
            String.format(
                Locale.US,
                "%.2f,%.2f,%.3f,%.2f,%.2f,%.2f,%.2f,%.2f",
                p.vibrancy.coerceIn(0.80f, 1.80f),
                p.bevelScale.coerceIn(0.0f, 1.50f),
                p.dispersion.coerceIn(0.0f, 0.10f),
                p.rimIntensity.coerceIn(0.0f, 1.0f),
                p.lumaCeiling.coerceIn(0.14f, 0.40f),
                p.tintAlpha.coerceIn(0.0f, 0.60f),
                p.squircleN.coerceIn(2.0f, 4.0f),
                p.radiusScale.coerceIn(0.25f, 2.0f),
            )

        internal fun computeUniforms(
            w: Float,
            h: Float,
            cornerRadiusPx: Float,
            params: KacaPresetParams,
            isDark: Boolean,
        ): SolvedKacaUniforms {
            val shortSide = max(min(w, h), 1f)
            val halfMin = 0.5f * shortSide
            val clampedR = cornerRadiusPx.coerceIn(0f, halfMin)
            val rawSmoothing =
                if (clampedR > 0.5f && clampedR < halfMin) {
                    ((halfMin / clampedR - 1f) / CONTINUOUS_EXTENT_COEFF).coerceIn(0f, 1f)
                } else {
                    0f
                }
            val smoothCap = ((params.squircleN - 2f) * 0.5f).coerceIn(0f, 1f)
            val effSmoothing = min(rawSmoothing, smoothCap)
            val cornerExtent = clampedR * (1f + CONTINUOUS_EXTENT_COEFF * effSmoothing)
            val cornerExponent = 2f + 2f * effSmoothing

            val bevelRatio = if (params.isRefractive) 0.22f * params.bevelScale else 0f
            val bevelWidth =
                if (params.isRefractive && bevelRatio > 0.005f) {
                    (shortSide * bevelRatio).coerceIn(10f, 76f)
                } else {
                    0f
                }
            val refractionPx = bevelWidth * params.refractMult
            val k = max(bevelWidth * 0.25f, 0.5f)
            val invBevelK = 1f / k
            val endP = 5f.pow(-params.falloffP)
            val invOneMinusEndP = 1f / max(1f - endP, 0.0001f)
            val invMedialDenom = 1f / max(0.35f * shortSide, 1f)

            val tintR = if (isDark) 0.06f else 0.94f
            val tintG = if (isDark) 0.08f else 0.96f
            val tintB = if (isDark) 0.12f else 0.99f

            return SolvedKacaUniforms(
                cornerExtent = cornerExtent,
                cornerExponent = cornerExponent,
                bevelWidth = bevelWidth,
                invBevelK = invBevelK,
                refractionPx = refractionPx,
                falloffP = params.falloffP,
                endP = endP,
                invOneMinusEndP = invOneMinusEndP,
                invMedialDenom = invMedialDenom,
                rimSharpMix = params.rimSharpMix,
                dispersion = params.dispersion,
                saturation = params.vibrancy,
                rimIntensity = params.rimIntensity,
                lumaFloor = params.lumaFloor,
                lumaCeiling = params.lumaCeiling,
                labClampMix = params.labClampMix,
                linearLightAlpha = params.linearLightAlpha,
                tintR = tintR,
                tintG = tintG,
                tintB = tintB,
                tintA = params.tintAlpha,
            )
        }
    }
}

internal data class SolvedKacaUniforms(
    val cornerExtent: Float,
    val cornerExponent: Float,
    val bevelWidth: Float,
    val invBevelK: Float,
    val refractionPx: Float,
    val falloffP: Float,
    val endP: Float,
    val invOneMinusEndP: Float,
    val invMedialDenom: Float,
    val rimSharpMix: Float,
    val dispersion: Float,
    val saturation: Float,
    val rimIntensity: Float,
    val lumaFloor: Float,
    val lumaCeiling: Float,
    val labClampMix: Float,
    val linearLightAlpha: Float,
    val tintR: Float,
    val tintG: Float,
    val tintB: Float,
    val tintA: Float,
)

/**
 * Reusable real GPU AGSL `RuntimeShader` glass surface modifier for Quick Settings tiles,
 * notification cards, and studio previews.
 *
 * Draws the optical superellipse SDF glass surface strictly behind child content (keeping icons
 * and typography razor-sharp). When [backdropBitmap], [offsetInBackdrop], and [backdropSize] are
 * supplied, performs live optical bevel refraction, RGB chromatic dispersion, and vibrancy directly
 * against the wallpaper pixels; otherwise renders an optical crystal bevel + rim + tint shader.
 */
fun Modifier.kacaLiveGlass(
    params: KacaPresetParams,
    cornerRadius: Dp = 24.dp,
    blurRadiusDp: Dp = 26.dp,
    isDark: Boolean = true,
    backdropBitmap: Bitmap? = null,
    offsetInBackdrop: Offset = Offset.Zero,
    backdropSize: IntSize = IntSize.Zero,
): Modifier =
    composed {
        val density = LocalDensity.current
        val cornerPx = with(density) { cornerRadius.toPx() }
        val blurPx = with(density) { (blurRadiusDp.toPx() * params.radiusScale.coerceIn(0f, 2f)).coerceIn(0f, 84f) }
        val safeBmp = remember(backdropBitmap) { backdropBitmap?.let { ensureSoftwareBitmap(it) } }

        val surfaceShader =
            remember(safeBmp != null) {
                runCatching {
                    RuntimeShader(
                        if (safeBmp != null) KACA_STANDALONE_REFRACT_AGSL else KACA_STANDALONE_OVERLAY_AGSL,
                    )
                }.getOrNull()
            }

        this.clip(RoundedCornerShape(cornerRadius)).drawWithCache {
            val w = size.width.coerceAtLeast(1f)
            val h = size.height.coerceAtLeast(1f)

            if (params.isOff || surfaceShader == null) {
                val fallbackColor =
                    if (params.isOff) {
                        if (isDark) Color(0xE6141923) else Color(0xEBEEF2F8)
                    } else {
                        if (isDark) Color(0x99121824) else Color(0xA6F4F7FC)
                    }
                onDrawBehind {
                    drawRoundRect(
                        color = fallbackColor,
                        cornerRadius = CornerRadius(cornerPx, cornerPx),
                    )
                }
            } else {
                val u = KacaPresetParams.computeUniforms(w, h, cornerPx, params, isDark)
                surfaceShader.setFloatUniform("uRectCenterHalf", w * 0.5f, h * 0.5f, w * 0.5f, h * 0.5f)
                surfaceShader.setFloatUniform(
                    "uSdfBevel",
                    u.cornerExtent,
                    u.cornerExponent,
                    u.bevelWidth,
                    u.invBevelK,
                )
                surfaceShader.setFloatUniform(
                    "uLensParams",
                    u.refractionPx,
                    u.falloffP,
                    u.endP,
                    u.invOneMinusEndP,
                )
                surfaceShader.setFloatUniform(
                    "uOpticalParams",
                    u.invMedialDenom,
                    u.rimSharpMix,
                    u.dispersion,
                    u.rimIntensity,
                )
                surfaceShader.setFloatUniform(
                    "uColorParams",
                    u.saturation,
                    u.lumaFloor,
                    u.lumaCeiling,
                    u.labClampMix,
                )
                surfaceShader.setFloatUniform("uTintRgba", u.tintR, u.tintG, u.tintB, u.tintA)
                surfaceShader.setFloatUniform("uBlurStep", max(1.5f, blurPx * 0.22f))

                if (safeBmp != null && !safeBmp.isRecycled) {
                    val parentW = if (backdropSize.width > 0) backdropSize.width.toFloat() else w
                    val parentH = if (backdropSize.height > 0) backdropSize.height.toFloat() else h
                    val bmpShader =
                        createAlignedBitmapShader(
                            bmp = safeBmp,
                            canvasW = parentW,
                            canvasH = parentH,
                            cardLeft = offsetInBackdrop.x,
                            cardTop = offsetInBackdrop.y,
                        )
                    surfaceShader.setInputShader("originalInput", bmpShader)
                }

                val brush = ShaderBrush(surfaceShader)
                onDrawBehind {
                    drawRect(brush = brush)
                }
            }
        }
    }

/**
 * Full-screen interactive hardware AGSL `RuntimeShader` + `RenderEffect.createBlurEffect` Kaca
 * Liquid Glass canvas.
 *
 * Renders the user's live [wallpaper] edge-to-edge with hardware blur driven by [backdropId] +
 * [customCsv] `radiusScale`, topped with three draggable optical glass cards (Notification Card,
 * 2×2 Quick Settings Glass Tile Cluster, and Media/Volume Glass Pill) that refract, disperse, and
 * rim-light live wallpaper pixels at 120 Hz as the user drags them across bright and dark zones.
 */
@Composable
fun KacaGlassLiveCanvas(
    wallpaper: Bitmap?,
    backdropId: Int,
    surfaceId: Int,
    customCsv: String,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val backdropParams = remember(backdropId, customCsv) { KacaPresetParams.fromId(backdropId, customCsv, isDark = true) }
    val surfaceParams = remember(surfaceId, customCsv) { KacaPresetParams.fromId(surfaceId, customCsv, isDark = true) }

    val activeWallpaper =
        remember(wallpaper) {
            wallpaper?.takeIf { !it.isRecycled }?.let { ensureSoftwareBitmap(it) }
                ?: createHighContrastGlassWallpaper()
        }

    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var notifDrag by remember { mutableStateOf(Offset.Zero) }
    var qsDrag by remember { mutableStateOf(Offset.Zero) }
    var mediaDrag by remember { mutableStateOf(Offset.Zero) }
    var hasDragged by remember { mutableStateOf(false) }

    // Interactive toggle states inside the live QS & Media glass cards.
    var wifiOn by remember { mutableStateOf(true) }
    var btOn by remember { mutableStateOf(true) }
    var torchOn by remember { mutableStateOf(false) }
    var rotateOn by remember { mutableStateOf(false) }
    var mediaPlaying by remember { mutableStateOf(true) }
    var volumeLevel by remember { mutableFloatStateOf(0.72f) }

    val backdropBlurPx =
        with(density) {
            if (backdropParams.isOff) {
                0f
            } else {
                val baseDp =
                    when (backdropParams.archId) {
                        KacaPresetParams.ARCH_STOCK -> 18f
                        KacaPresetParams.ARCH_FROSTED_HAZE -> 24f
                        KacaPresetParams.ARCH_CRYSTAL_FROST -> 28f
                        KacaPresetParams.ARCH_LIQUID_GLASS_CLEAR -> 14f
                        KacaPresetParams.ARCH_SATIN_ACRYLIC -> 32f
                        else -> 22f
                    }
                (baseDp * backdropParams.radiusScale.coerceIn(0.25f, 2f)).dp.toPx().coerceIn(0f, 110f)
            }
        }

    val surfaceBlurPx =
        with(density) {
            if (surfaceParams.isOff) {
                0f
            } else {
                val baseDp =
                    when (surfaceParams.archId) {
                        KacaPresetParams.ARCH_STOCK -> 22f
                        KacaPresetParams.ARCH_FROSTED_HAZE -> 30f
                        KacaPresetParams.ARCH_CRYSTAL_FROST -> 34f
                        KacaPresetParams.ARCH_LIQUID_GLASS_REGULAR -> 24f
                        KacaPresetParams.ARCH_LIQUID_GLASS_CLEAR -> 14f
                        KacaPresetParams.ARCH_SATIN_ACRYLIC -> 36f
                        KacaPresetParams.ARCH_PRISMATIC_CROWN -> 22f
                        KacaPresetParams.ARCH_IOS27_GLASS -> 26f
                        KacaPresetParams.ARCH_IOS27_PASSCODE -> 30f
                        else -> 24f
                    }
                (baseDp * surfaceParams.radiusScale.coerceIn(0.25f, 2f)).dp.toPx().coerceIn(0f, 110f)
            }
        }

    val backdropEffect =
        remember(backdropBlurPx, backdropParams.isOff) {
            if (backdropParams.isOff || backdropBlurPx < 0.5f) {
                null
            } else {
                runCatching {
                    RenderEffect.createBlurEffect(
                        backdropBlurPx,
                        backdropBlurPx,
                        Shader.TileMode.CLAMP,
                    ).asComposeRenderEffect()
                }.getOrNull()
            }
        }

    val cardHorizPadPx = with(density) { 18.dp.toPx() }
    val baseNotifTopPx = with(density) { 68.dp.toPx() }
    val baseQsTopPx = with(density) { 174.dp.toPx() }
    val baseMediaTopPx = with(density) { 354.dp.toPx() }

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .background(Color(0xFF060911))
                .onSizeChanged { canvasSize = it },
    ) {
        // 1. Edge-to-edge real hardware-blurred live wallpaper backdrop
        Canvas(
            modifier =
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        if (backdropEffect != null) {
                            renderEffect = backdropEffect
                        }
                    },
        ) {
            val shader =
                createAlignedBitmapShader(
                    bmp = activeWallpaper,
                    canvasW = size.width,
                    canvasH = size.height,
                    cardLeft = 0f,
                    cardTop = 0f,
                )
            drawRect(brush = ShaderBrush(shader))
        }

        // Subtle scrim when backdrop blur is active (matches RenderEngine backdrop tint)
        if (!backdropParams.isOff && backdropParams.tintAlpha > 0.01f) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .background(Color(0xFF0A0F1A).copy(alpha = (backdropParams.tintAlpha * 0.45f).coerceIn(0f, 0.28f))),
            )
        }

        val cw = canvasSize.width.toFloat().coerceAtLeast(1f)
        val ch = canvasSize.height.toFloat().coerceAtLeast(1f)
        val cardWidthPx = (cw - cardHorizPadPx * 2f).coerceAtLeast(180f)
        val cardWidthDp = with(density) { cardWidthPx.toDp() }

        // 2. Draggable Live Notification Glass Card
        val notifLeft = (cardHorizPadPx + notifDrag.x).coerceIn(8f, max(8f, cw - cardWidthPx - 8f))
        val notifTop = (baseNotifTopPx + notifDrag.y).coerceIn(20f, max(20f, ch - 180f))
        DraggableKacaGlassCard(
            wallpaper = activeWallpaper,
            canvasSize = canvasSize,
            cardOffsetPx = Offset(notifLeft, notifTop),
            widthDp = cardWidthDp,
            heightDp = 88.dp,
            cornerRadius = 26.dp,
            params = surfaceParams,
            blurPx = surfaceBlurPx,
            onDrag = { delta ->
                notifDrag += delta
                hasDragged = true
            },
        ) {
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.NotificationsActive,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Yasvara Kaca Engine",
                            color = Color.White,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "now",
                            color = Color.White.copy(alpha = 0.68f),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                    Text(
                        text = "Drag cards over bright & dark zones to inspect optical bevel refraction",
                        color = Color.White.copy(alpha = 0.82f),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // 3. Draggable 2×2 Quick Settings Glass Tile Cluster
        val qsLeft = (cardHorizPadPx + qsDrag.x).coerceIn(8f, max(8f, cw - cardWidthPx - 8f))
        val qsTop = (baseQsTopPx + qsDrag.y).coerceIn(20f, max(20f, ch - 260f))
        val tileGapDp = 10.dp
        val tileGapPx = with(density) { tileGapDp.toPx() }
        val tileW = ((cardWidthPx - tileGapPx) * 0.5f).coerceAtLeast(80f)
        val tileWDp = with(density) { tileW.toDp() }
        val tileHDp = 74.dp
        val tileHPx = with(density) { tileHDp.toPx() }

        Box(
            modifier =
                Modifier
                    .offset { IntOffset(qsLeft.roundToInt(), qsTop.roundToInt()) }
                    .width(cardWidthDp)
                    .height(tileHDp * 2 + tileGapDp)
                    .pointerInput(Unit) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            qsDrag += dragAmount
                            hasDragged = true
                        }
                    },
        ) {
            val tiles =
                listOf(
                    Triple(Icons.Rounded.Wifi, "Wi-Fi" to (if (wifiOn) "Yasvara 6E" else "Off"), wifiOn to { wifiOn = !wifiOn }),
                    Triple(Icons.Rounded.Bluetooth, "Bluetooth" to (if (btOn) "Buds Pro" else "Off"), btOn to { btOn = !btOn }),
                    Triple(Icons.Rounded.FlashlightOn, "Flashlight" to (if (torchOn) "On" else "Off"), torchOn to { torchOn = !torchOn }),
                    Triple(Icons.Rounded.ScreenRotation, "Auto-rotate" to (if (rotateOn) "On" else "Locked"), rotateOn to { rotateOn = !rotateOn }),
                )
            tiles.forEachIndexed { index, (icon, labels, statePair) ->
                val col = index % 2
                val row = index / 2
                val localX = col * (tileW + tileGapPx)
                val localY = row * (tileHPx + tileGapPx)
                val (active, toggle) = statePair
                KacaRefractiveSurfaceBox(
                    wallpaper = activeWallpaper,
                    canvasSize = canvasSize,
                    cardOffsetPx = Offset(qsLeft + localX, qsTop + localY),
                    cornerRadius = 24.dp,
                    params = surfaceParams,
                    blurPx = surfaceBlurPx,
                    modifier =
                        Modifier
                            .offset { IntOffset(localX.roundToInt(), localY.roundToInt()) }
                            .width(tileWDp)
                            .height(tileHDp)
                            .clickable(onClick = toggle),
                ) {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .background(
                                    if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
                                    else Color.Transparent,
                                )
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier =
                                Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (active) MaterialTheme.colorScheme.primary
                                        else Color.White.copy(alpha = 0.14f),
                                    ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = labels.first,
                                tint = if (active) MaterialTheme.colorScheme.onPrimary else Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = labels.first,
                                color = Color.White,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = labels.second,
                                color = Color.White.copy(alpha = 0.72f),
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        // 4. Draggable Media / Volume Glass Pill
        val mediaLeft = (cardHorizPadPx + mediaDrag.x).coerceIn(8f, max(8f, cw - cardWidthPx - 8f))
        val mediaTop = (baseMediaTopPx + mediaDrag.y).coerceIn(20f, max(20f, ch - 160f))
        DraggableKacaGlassCard(
            wallpaper = activeWallpaper,
            canvasSize = canvasSize,
            cardOffsetPx = Offset(mediaLeft, mediaTop),
            widthDp = cardWidthDp,
            heightDp = 76.dp,
            cornerRadius = 38.dp,
            params = surfaceParams,
            blurPx = surfaceBlurPx,
            onDrag = { delta ->
                mediaDrag += delta
                hasDragged = true
            },
        ) {
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color(0x5538BDF8)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Nocturne in Glass",
                            color = Color.White,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VolumeUp,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.78f),
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = "${(volumeLevel * 100).roundToInt()}%",
                                color = Color.White.copy(alpha = 0.78f),
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                            )
                        }
                    }
                    // Interactive capsule volume bar
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.18f))
                                .clickable {
                                    volumeLevel = if (volumeLevel >= 0.9f) 0.35f else (volumeLevel + 0.2f).coerceAtMost(1f)
                                },
                    ) {
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxWidth(volumeLevel)
                                    .height(8.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.88f)),
                        )
                    }
                }
                Box(
                    modifier =
                        Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.18f))
                            .clickable { mediaPlaying = !mediaPlaying },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (mediaPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (mediaPlaying) "Pause" else "Play",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        // 5. Compact telemetry & reset pill at bottom
        Surface(
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 14.dp, vertical = 14.dp),
            shape = CircleShape,
            color = Color(0xBD090E17),
            contentColor = Color.White,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text =
                        "BG: ${backdropParams.label} · Card: ${surfaceParams.label} · " +
                            "n=${"%.1f".format(Locale.US, surfaceParams.squircleN)} · " +
                            "${surfaceBlurPx.roundToInt()}px",
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    color = Color.White.copy(alpha = 0.88f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (hasDragged) {
                    Box(
                        modifier =
                            Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.16f))
                                .clickable {
                                    notifDrag = Offset.Zero
                                    qsDrag = Offset.Zero
                                    mediaDrag = Offset.Zero
                                    hasDragged = false
                                },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Reset card positions",
                            tint = Color.White,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DraggableKacaGlassCard(
    wallpaper: Bitmap,
    canvasSize: IntSize,
    cardOffsetPx: Offset,
    widthDp: Dp,
    heightDp: Dp,
    cornerRadius: Dp,
    params: KacaPresetParams,
    blurPx: Float,
    onDrag: (Offset) -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    var dragging by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(targetValue = if (dragging) 1.025f else 1f, label = "kacaDragScale")

    KacaRefractiveSurfaceBox(
        wallpaper = wallpaper,
        canvasSize = canvasSize,
        cardOffsetPx = cardOffsetPx,
        cornerRadius = cornerRadius,
        params = params,
        blurPx = blurPx,
        modifier =
            Modifier
                .offset { IntOffset(cardOffsetPx.x.roundToInt(), cardOffsetPx.y.roundToInt()) }
                .width(widthDp)
                .height(heightDp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { dragging = true },
                        onDragEnd = { dragging = false },
                        onDragCancel = { dragging = false },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            onDrag(dragAmount)
                        },
                    )
                },
        content = content,
    )
}

/**
 * Real two-pass hardware GPU Kaca surface:
 * 1. Backdrop `Canvas` draws the wallpaper aligned to [cardOffsetPx], processed through chained
 *    `RenderEffect.createBlurEffect` → `RenderEffect.createRuntimeShaderEffect(KACA_DUAL_INPUT_AGSL, "composable")`
 *    with `originalInput` bound to the sharp aligned wallpaper `BitmapShader` for true bevel refraction
 *    and RGB chromatic dispersion.
 * 2. Foreground [content] draws on top in a sibling layer, 100% sharp.
 */
@Composable
private fun KacaRefractiveSurfaceBox(
    wallpaper: Bitmap,
    canvasSize: IntSize,
    cardOffsetPx: Offset,
    cornerRadius: Dp,
    params: KacaPresetParams,
    blurPx: Float,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val density = LocalDensity.current
    val cornerPx = with(density) { cornerRadius.toPx() }
    var cardSize by remember { mutableStateOf(IntSize.Zero) }
    val runtimeShader = remember { runCatching { RuntimeShader(KACA_DUAL_INPUT_AGSL) }.getOrNull() }

    val shape = RoundedCornerShape(cornerRadius)

    val composedRenderEffect =
        if (params.isOff || runtimeShader == null || cardSize.width <= 0 || cardSize.height <= 0) {
            null
        } else {
            val w = cardSize.width.toFloat()
            val h = cardSize.height.toFloat()
            val u = KacaPresetParams.computeUniforms(w, h, cornerPx, params, isDark = true)
            val sharpShader =
                createAlignedBitmapShader(
                    bmp = wallpaper,
                    canvasW = canvasSize.width.toFloat().coerceAtLeast(w),
                    canvasH = canvasSize.height.toFloat().coerceAtLeast(h),
                    cardLeft = cardOffsetPx.x,
                    cardTop = cardOffsetPx.y,
                )

            runtimeShader.setInputShader("originalInput", sharpShader)
            runtimeShader.setFloatUniform("uRectCenterHalf", w * 0.5f, h * 0.5f, w * 0.5f, h * 0.5f)
            runtimeShader.setFloatUniform("uSdfBevel", u.cornerExtent, u.cornerExponent, u.bevelWidth, u.invBevelK)
            runtimeShader.setFloatUniform("uLensParams", u.refractionPx, u.falloffP, u.endP, u.invOneMinusEndP)
            runtimeShader.setFloatUniform("uOpticalParams", u.invMedialDenom, u.rimSharpMix, u.dispersion, u.rimIntensity)
            runtimeShader.setFloatUniform("uColorParams", u.saturation, u.lumaFloor, u.lumaCeiling, u.labClampMix)
            runtimeShader.setFloatUniform("uTintRgba", u.tintR, u.tintG, u.tintB, u.tintA)
            runtimeShader.setFloatUniform("uLinearLightAlpha", u.linearLightAlpha)

            runCatching {
                val agslEffect = RenderEffect.createRuntimeShaderEffect(runtimeShader, "composable")
                val chained =
                    if (blurPx >= 0.5f) {
                        val blurEffect = RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP)
                        RenderEffect.createChainEffect(agslEffect, blurEffect)
                    } else {
                        agslEffect
                    }
                chained.asComposeRenderEffect()
            }.getOrNull()
        }

    Box(
        modifier =
            modifier
                .clip(shape)
                .onSizeChanged { cardSize = it },
    ) {
        if (params.isOff) {
            Box(Modifier.fillMaxSize().background(Color(0xEB151A24)))
        } else {
            Canvas(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            if (composedRenderEffect != null) {
                                renderEffect = composedRenderEffect
                            }
                        },
            ) {
                val shader =
                    createAlignedBitmapShader(
                        bmp = wallpaper,
                        canvasW = canvasSize.width.toFloat().coerceAtLeast(size.width),
                        canvasH = canvasSize.height.toFloat().coerceAtLeast(size.height),
                        cardLeft = cardOffsetPx.x,
                        cardTop = cardOffsetPx.y,
                    )
                drawRect(brush = ShaderBrush(shader))
            }
        }
        content()
    }
}

private fun createAlignedBitmapShader(
    bmp: Bitmap,
    canvasW: Float,
    canvasH: Float,
    cardLeft: Float,
    cardTop: Float,
): BitmapShader {
    val shader = BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
    val bw = bmp.width.coerceAtLeast(1).toFloat()
    val bh = bmp.height.coerceAtLeast(1).toFloat()
    val scale = max(canvasW / bw, canvasH / bh)
    val dx = (canvasW - bw * scale) * 0.5f
    val dy = (canvasH - bh * scale) * 0.5f
    val matrix = Matrix()
    matrix.setScale(scale, scale)
    matrix.postTranslate(dx - cardLeft, dy - cardTop)
    shader.setLocalMatrix(matrix)
    return shader
}

private fun ensureSoftwareBitmap(src: Bitmap): Bitmap {
    val maxDim = max(src.width, src.height)
    val needsScale = maxDim > 1440
    val needsCopy = src.config == Bitmap.Config.HARDWARE || src.config != Bitmap.Config.ARGB_8888
    if (!needsScale && !needsCopy) return src
    val base = if (needsCopy) (src.copy(Bitmap.Config.ARGB_8888, false) ?: return src) else src
    if (!needsScale) return base
    val ratio = 1440f / maxDim.toFloat()
    val targetW = max(1, (base.width * ratio).roundToInt())
    val targetH = max(1, (base.height * ratio).roundToInt())
    val scaled = Bitmap.createScaledBitmap(base, targetW, targetH, true)
    if (base !== src && scaled !== base && !base.isRecycled) base.recycle()
    return scaled
}

private fun createHighContrastGlassWallpaper(): Bitmap {
    val w = 720
    val h = 1560
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bmp)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    // Split dark/bright optical backdrop so bevel refraction & luma governor are unmistakable.
    paint.shader =
        LinearGradient(
            0f,
            0f,
            w.toFloat(),
            h.toFloat(),
            intArrayOf(0xFF0A1429.toInt(), 0xFF1E3A8A.toInt(), 0xFF7C3AED.toInt(), 0xFF0F172A.toInt()),
            floatArrayOf(0f, 0.34f, 0.68f, 1f),
            Shader.TileMode.CLAMP,
        )
    canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)

    // Luminous chromatic highlights for RGB dispersion visibility
    paint.shader =
        RadialGradient(
            w * 0.22f,
            h * 0.22f,
            w * 0.52f,
            intArrayOf(0xFFFDE047.toInt(), 0xCCFB7185.toInt(), 0x00000000),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP,
        )
    canvas.drawCircle(w * 0.22f, h * 0.22f, w * 0.52f, paint)

    paint.shader =
        RadialGradient(
            w * 0.80f,
            h * 0.48f,
            w * 0.55f,
            intArrayOf(0xFF38BDF8.toInt(), 0xAA2DD4BF.toInt(), 0x00000000),
            floatArrayOf(0f, 0.48f, 1f),
            Shader.TileMode.CLAMP,
        )
    canvas.drawCircle(w * 0.80f, h * 0.48f, w * 0.55f, paint)

    paint.shader =
        RadialGradient(
            w * 0.32f,
            h * 0.78f,
            w * 0.58f,
            intArrayOf(0xFFF472B6.toInt(), 0x996366F1.toInt(), 0x00000000),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP,
        )
    canvas.drawCircle(w * 0.32f, h * 0.78f, w * 0.58f, paint)

    // Crisp diagonal light ribs so refractive bending at glass edges pops immediately
    paint.shader = null
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = 10f
    paint.color = 0x55FFFFFF
    for (i in 0..5) {
        val y = h * (0.12f + i * 0.16f)
        canvas.drawLine(-40f, y, w + 40f, y - 160f, paint)
    }
    return bmp
}

// ═════════════════════════════════════════════════════════════════════════════
// Hardware AGSL Shaders (mirroring RenderEngine BlurFilter.cpp & kaca/src/lib.rs)
// ═════════════════════════════════════════════════════════════════════════════

/**
 * Dual-input AGSL Liquid Glass shader:
 * - `composable`: hardware-blurred backdrop from `RenderEffect.createBlurEffect`
 * - `originalInput`: sharp aligned wallpaper `BitmapShader` for optical bevel refraction & RGB dispersion
 */
private const val KACA_DUAL_INPUT_AGSL = """
    uniform shader composable;
    uniform shader originalInput;
    uniform float4 uRectCenterHalf;    // (cx, cy, halfW, halfH)
    uniform float4 uSdfBevel;          // (cornerExtent, cornerExp, bevelWidth, invBevelK)
    uniform float4 uLensParams;        // (refractionPx, falloffP, endP, invOneMinusEndP)
    uniform float4 uOpticalParams;     // (invMedialDenom, rimSharpMix, dispersion, rimIntensity)
    uniform float4 uColorParams;       // (saturation, lumaFloor, lumaCeil, labClampMix)
    uniform float4 uTintRgba;          // (tintR, tintG, tintB, tintA)
    uniform float uLinearLightAlpha;

    const half3 kBt709 = half3(0.2126, 0.7152, 0.0722);
    const half2 kLightDir = half2(0.8660254, 0.5);

    half3 applyColorPipeline(half3 rgb, half lensWeight) {
        half luma = dot(rgb, kBt709);
        half3 chroma = rgb - half3(luma);
        half sat2 = min(dot(chroma, chroma) * half(3.0), half(1.0));
        half hiProtect = half(1.0) - smoothstep(half(0.72), half(1.0), luma);
        half gain = half(1.0) + (half(uColorParams.x) - half(1.0)) * (half(1.0) - sat2) * hiProtect;
        half bGain = half(1.0) + (gain - half(1.0)) * half(0.88);
        rgb = clamp(half3(luma + chroma.r * gain, luma + chroma.g * gain, luma + chroma.b * bGain),
                    half3(0.0), half3(1.0));

        if (uLinearLightAlpha > 0.001) {
            half3 llDelta = half3(-0.02);
            rgb = clamp(rgb + half(uLinearLightAlpha) * llDelta, half3(0.0), half3(1.0));
        }

        half curY = max(dot(rgb, kBt709), half(0.0001));
        half ceiling = half(uColorParams.z);
        half kneeY = ceiling * (curY / (curY + half(0.55) * ceiling));
        half labY = clamp(curY, half(uColorParams.y), ceiling);
        half targetY = mix(kneeY, labY, half(uColorParams.w));
        half scaleY = clamp(targetY / curY, half(0.18), half(1.25));
        half govMix = half(1.0) - half(0.55) * lensWeight;
        rgb = clamp(rgb * (half(1.0) - govMix * (half(1.0) - scaleY)), half3(0.0), half3(1.0));
        return mix(rgb, half3(uTintRgba.rgb), half(uTintRgba.a));
    }

    half3 applyDither(float2 xy, half3 rgb) {
        half ign = half(fract(52.9829189 * fract(dot(xy, float2(0.06711056, 0.00583715)))));
        half r2  = half(fract(dot(xy, float2(0.754877666, 0.569840291))));
        return clamp(rgb + half3((ign + r2 - half(1.0)) * half(0.00255)), half3(0.0), half3(1.0));
    }

    half4 main(float2 xy) {
        float2 halfSize = uRectCenterHalf.zw;
        float2 p = xy - uRectCenterHalf.xy;
        float2 absP = abs(p);
        float e = uSdfBevel.x;
        float n = uSdfBevel.y;
        float bevelW = uSdfBevel.z;

        // 1. Superellipse SDF (circle n=2 & quartic n=4 fast paths)
        float2 q = absP - halfSize + e;
        float2 qPos = max(q, float2(0.0));
        bool inCorner = (qPos.x > 0.0001 && qPos.y > 0.0001);
        bool isCircle = abs(n - 2.0) < 0.05;
        bool isQuartic = abs(n - 4.0) < 0.05;

        float d;
        if (inCorner) {
            if (isCircle) {
                d = length(qPos) - e;
            } else if (isQuartic) {
                float2 q2 = qPos * qPos;
                d = sqrt(sqrt(q2.x * q2.x + q2.y * q2.y)) - e;
            } else {
                d = pow(pow(max(qPos.x, 0.0001), n) + pow(max(qPos.y, 0.0001), n), 1.0 / n) - e;
            }
        } else {
            d = min(max(q.x, q.y), 0.0) + length(qPos) - e;
        }

        half edgeAlpha = half(1.0 - smoothstep(-0.75, 0.75, d));
        if (edgeAlpha <= half(0.001)) {
            return half4(0.0);
        }

        float distFromEdge = max(-d, 0.0);

        // 2. Interior 1-tap fast path (and non-refractive frost path when bevelW <= 0)
        if (bevelW <= 0.5 || distFromEdge >= bevelW) {
            half3 rgb = composable.eval(xy).rgb;
            rgb = applyColorPipeline(rgb, half(0.0));
            if (uOpticalParams.w > 0.01 && distFromEdge < 4.0) {
                half rim = (half(1.0) - smoothstep(half(0.0), half(2.0), half(abs(distFromEdge - 1.0))))
                           * half(uOpticalParams.w * 0.45);
                rgb += (half3(1.0) - rgb) * clamp(rim, half(0.0), half(0.6));
            }
            rgb = applyDither(xy, rgb);
            return half4(rgb * edgeAlpha, edgeAlpha);
        }

        // 3. Bevel analytical normal gradient
        float2 s = sign(p);
        float2 normal;
        if (inCorner) {
            float2 grad = isCircle
                ? (s * qPos)
                : (isQuartic
                    ? (s * qPos * qPos * qPos)
                    : (s * float2(pow(max(qPos.x, 0.0001), n - 1.0), pow(max(qPos.y, 0.0001), n - 1.0))));
            normal = grad * inversesqrt(max(dot(grad, grad), 1e-10));
        } else if (dot(qPos, qPos) > 1e-8) {
            normal = s * (qPos * inversesqrt(dot(qPos, qPos)));
        } else {
            normal = s * step(q.yx, q.xy);
        }

        // 4. Inverse-power optical lens profile + medial-axis fade
        float medialDist = min(halfSize.x - absP.x, halfSize.y - absP.y);
        float medialFade = clamp(medialDist * uOpticalParams.x, 0.0, 1.0);
        float invP = pow(max(1.0 + distFromEdge * uSdfBevel.w, 0.001), -uLensParams.y);
        float slope = clamp((invP - uLensParams.z) * uLensParams.w, 0.0, 1.0);
        float edgeGuard = smoothstep(0.0, 2.0, distFromEdge);
        float lensProfile = slope * edgeGuard * medialFade;

        // 5. Normal-aligned refraction + RGB chromatic dispersion + 3x3 CIE spectral matrix
        float2 baseOffset = -normal * (uLensParams.x * lensProfile);
        float dispShift = uOpticalParams.z * lensProfile * 3.5;
        float2 uvG = xy + baseOffset;
        float2 uvR = xy + baseOffset * (1.0 - dispShift);
        float2 uvB = xy + baseOffset * (1.0 + dispShift);

        half3 blurG = composable.eval(uvG).rgb;
        half3 sR = originalInput.eval(uvR).rgb;
        half3 sG = originalInput.eval(uvG).rgb;
        half3 sB = originalInput.eval(uvB).rgb;

        half3 sharpDisp = half3(
            half(0.78) * sR.r + half(0.22) * sG.r,
            half(0.16) * sR.g + half(0.68) * sG.g + half(0.16) * sB.g,
            half(0.22) * sG.b + half(0.78) * sB.b
        );

        half3 rgb = mix(blurG, sharpDisp, half(uOpticalParams.y * lensProfile));
        rgb = applyColorPipeline(rgb, half(lensProfile));

        // 6. Dual-lobe algebraic specular crystal rim (x^4 * sqrt(x))
        half2 nH = half2(normal);
        half df = max(half(0.0), dot(nH, -kLightDir));
        half db = max(half(0.0), dot(nH,  kLightDir));
        half df2 = df * df;
        half db2 = db * db;
        half lobeFront = (df2 * df2) * sqrt(df);
        half lobeBack  = (db2 * db2) * sqrt(db);
        half rimLine = half(1.0) - smoothstep(half(0.0), half(2.2), half(abs(distFromEdge - 1.0)));
        half g = clamp(half(1.0) - half(distFromEdge * 0.153846), half(0.0), half(1.0));
        half innerGlow = g * sqrt(g);
        half rimLight = ((lobeFront + lobeBack) * rimLine + half(0.35) * lobeFront * innerGlow)
                        * half(uOpticalParams.w);

        rgb += (half3(1.0) - rgb) * clamp(rimLight, half(0.0), half(0.95));
        rgb = applyDither(xy, rgb);
        return half4(rgb * edgeAlpha, edgeAlpha);
    }
"""

/**
 * Single-pass AGSL shader for `Modifier.kacaLiveGlass` when a wallpaper `BitmapShader` is provided:
 * performs a fast 5-tap Kawase optical blur + exact bevel refraction + chromatic dispersion + rim.
 */
private const val KACA_STANDALONE_REFRACT_AGSL = """
    uniform shader originalInput;
    uniform float4 uRectCenterHalf;
    uniform float4 uSdfBevel;
    uniform float4 uLensParams;
    uniform float4 uOpticalParams;
    uniform float4 uColorParams;
    uniform float4 uTintRgba;
    uniform float uBlurStep;

    const half3 kBt709 = half3(0.2126, 0.7152, 0.0722);
    const half2 kLightDir = half2(0.8660254, 0.5);

    half3 sampleBlurred(float2 uv, float s) {
        half3 c0 = originalInput.eval(uv).rgb;
        half3 c1 = originalInput.eval(uv + float2( s,  s)).rgb;
        half3 c2 = originalInput.eval(uv + float2(-s,  s)).rgb;
        half3 c3 = originalInput.eval(uv + float2( s, -s)).rgb;
        half3 c4 = originalInput.eval(uv + float2(-s, -s)).rgb;
        return (c0 * half(2.0) + c1 + c2 + c3 + c4) * half(0.1666667);
    }

    half4 main(float2 xy) {
        float2 halfSize = uRectCenterHalf.zw;
        float2 p = xy - uRectCenterHalf.xy;
        float2 absP = abs(p);
        float e = uSdfBevel.x;
        float n = uSdfBevel.y;
        float bevelW = uSdfBevel.z;

        float2 q = absP - halfSize + e;
        float2 qPos = max(q, float2(0.0));
        bool inCorner = (qPos.x > 0.0001 && qPos.y > 0.0001);
        float d = inCorner
            ? (pow(pow(max(qPos.x, 0.0001), n) + pow(max(qPos.y, 0.0001), n), 1.0 / n) - e)
            : (min(max(q.x, q.y), 0.0) + length(qPos) - e);

        half edgeAlpha = half(1.0 - smoothstep(-0.75, 0.75, d));
        if (edgeAlpha <= half(0.001)) return half4(0.0);

        float distFromEdge = max(-d, 0.0);
        float2 s = sign(p);
        float2 normal = inCorner
            ? (s * float2(pow(max(qPos.x, 0.0001), n - 1.0), pow(max(qPos.y, 0.0001), n - 1.0)))
            : (dot(qPos, qPos) > 1e-8 ? s * qPos : s * step(q.yx, q.xy));
        normal *= inversesqrt(max(dot(normal, normal), 1e-10));

        float lensProfile = 0.0;
        half3 rgb;
        if (bevelW > 0.5 && distFromEdge < bevelW) {
            float medialDist = min(halfSize.x - absP.x, halfSize.y - absP.y);
            float medialFade = clamp(medialDist * uOpticalParams.x, 0.0, 1.0);
            float invP = pow(max(1.0 + distFromEdge * uSdfBevel.w, 0.001), -uLensParams.y);
            float slope = clamp((invP - uLensParams.z) * uLensParams.w, 0.0, 1.0);
            lensProfile = slope * smoothstep(0.0, 2.0, distFromEdge) * medialFade;

            float2 baseOffset = -normal * (uLensParams.x * lensProfile);
            float dispShift = uOpticalParams.z * lensProfile * 3.5;
            half3 bG = sampleBlurred(xy + baseOffset, uBlurStep);
            half3 sR = originalInput.eval(xy + baseOffset * (1.0 - dispShift)).rgb;
            half3 sG = originalInput.eval(xy + baseOffset).rgb;
            half3 sB = originalInput.eval(xy + baseOffset * (1.0 + dispShift)).rgb;
            half3 sharpDisp = half3(
                half(0.78) * sR.r + half(0.22) * sG.r,
                half(0.16) * sR.g + half(0.68) * sG.g + half(0.16) * sB.g,
                half(0.22) * sG.b + half(0.78) * sB.b
            );
            rgb = mix(bG, sharpDisp, half(uOpticalParams.y * lensProfile));
        } else {
            rgb = sampleBlurred(xy, uBlurStep);
        }

        half luma = dot(rgb, kBt709);
        half3 chroma = rgb - half3(luma);
        half gain = half(1.0) + (half(uColorParams.x) - half(1.0)) * (half(1.0) - min(dot(chroma, chroma) * half(3.0), half(1.0)));
        rgb = clamp(half3(luma) + chroma * gain, half3(0.0), half3(1.0));
        half curY = max(dot(rgb, kBt709), half(0.0001));
        half ceiling = half(uColorParams.z);
        half targetY = ceiling * (curY / (curY + half(0.55) * ceiling));
        rgb = clamp(rgb * clamp(targetY / curY, half(0.2), half(1.2)), half3(0.0), half3(1.0));
        rgb = mix(rgb, half3(uTintRgba.rgb), half(uTintRgba.a));

        half2 nH = half2(normal);
        half df = max(half(0.0), dot(nH, -kLightDir));
        half db = max(half(0.0), dot(nH,  kLightDir));
        half rimLine = half(1.0) - smoothstep(half(0.0), half(2.2), half(abs(distFromEdge - 1.0)));
        half rimLight = (pow(df, half(4.0)) + pow(db, half(4.0))) * rimLine * half(uOpticalParams.w);
        rgb += (half3(1.0) - rgb) * clamp(rimLight, half(0.0), half(0.9));

        return half4(rgb * edgeAlpha, edgeAlpha);
    }
"""

/**
 * Self-contained AGSL optical glass surface shader (no external bitmap needed) for
 * `Modifier.kacaLiveGlass` reuse on arbitrary Quick Settings tiles or overlays.
 */
private const val KACA_STANDALONE_OVERLAY_AGSL = """
    uniform float4 uRectCenterHalf;
    uniform float4 uSdfBevel;
    uniform float4 uLensParams;
    uniform float4 uOpticalParams;
    uniform float4 uColorParams;
    uniform float4 uTintRgba;
    uniform float uBlurStep;

    const half2 kLightDir = half2(0.8660254, 0.5);

    half4 main(float2 xy) {
        float2 halfSize = uRectCenterHalf.zw;
        float2 p = xy - uRectCenterHalf.xy;
        float2 absP = abs(p);
        float e = uSdfBevel.x;
        float n = uSdfBevel.y;
        float bevelW = max(uSdfBevel.z, 12.0);

        float2 q = absP - halfSize + e;
        float2 qPos = max(q, float2(0.0));
        bool inCorner = (qPos.x > 0.0001 && qPos.y > 0.0001);
        float d = inCorner
            ? (pow(pow(max(qPos.x, 0.0001), n) + pow(max(qPos.y, 0.0001), n), 1.0 / n) - e)
            : (min(max(q.x, q.y), 0.0) + length(qPos) - e);

        half edgeAlpha = half(1.0 - smoothstep(-0.75, 0.75, d));
        if (edgeAlpha <= half(0.001)) return half4(0.0);

        float distFromEdge = max(-d, 0.0);
        float2 s = sign(p);
        float2 normal = inCorner
            ? (s * float2(pow(max(qPos.x, 0.0001), n - 1.0), pow(max(qPos.y, 0.0001), n - 1.0)))
            : (dot(qPos, qPos) > 1e-8 ? s * qPos : s * step(q.yx, q.xy));
        normal *= inversesqrt(max(dot(normal, normal), 1e-10));

        half2 nH = half2(normal);
        half df = max(half(0.0), dot(nH, -kLightDir));
        half db = max(half(0.0), dot(nH,  kLightDir));

        half bevelBand = half(1.0) - smoothstep(half(0.0), half(bevelW), half(distFromEdge));
        half rimLine = half(1.0) - smoothstep(half(0.0), half(2.2), half(abs(distFromEdge - 1.0)));

        // Subtle chromatic edge sheen scaled by dispersion
        half disp = half(uOpticalParams.z * 6.0) * bevelBand;
        half3 prism = half3(df * disp, half(0.35) * (df + db) * disp, db * disp);

        half3 baseCol = mix(half3(uTintRgba.rgb), half3(0.18, 0.24, 0.34), half(0.28 * uColorParams.z)) + prism;
        half rimSpec = ((df * df * df * df) + (db * db * db * db)) * rimLine * half(uOpticalParams.w);
        half innerSheen = df * bevelBand * half(0.18 * uOpticalParams.w);
        half3 col = clamp(baseCol + half3(rimSpec + innerSheen), half3(0.0), half3(1.0));
        half alpha = clamp(half(uTintRgba.a + 0.32) + rimSpec * half(0.55) + bevelBand * half(0.10), half(0.18), half(0.94)) * edgeAlpha;
        return half4(col * alpha, alpha);
    }
"""
