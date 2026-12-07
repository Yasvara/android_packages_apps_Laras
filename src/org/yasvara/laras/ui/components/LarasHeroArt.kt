/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.laras.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Unified 10-module Yasvara × Laras flat rounded monoline brand marks.
 * Every mark shares a consistent ~2.15–2.30 optical stroke weight on a 24×24 grid.
 */
enum class LarasMarkKind {
    LARAS,
    AKAR,
    KAIT,
    NADA,
    INTEGRITY,
    SARING,
    LELAP,
    PADAT,
    UPDATES,
    SAMAR,
}

private class CachedMarkGeometry(
    val kind: LarasMarkKind,
    val ox: Float,
    val oy: Float,
    val unit: Float,
    val primaryPath: Path,
    val secondaryPath: Path? = null,
    val primaryStroke: Stroke,
    val secondaryStroke: Stroke = primaryStroke,
)

private fun buildCachedMarkGeometry(
    kind: LarasMarkKind,
    center: Offset,
    boxSize: Float,
): CachedMarkGeometry {
    val unit = boxSize / 24f
    val ox = center.x - 12f * unit
    val oy = center.y - 12f * unit

    fun px(x: Float) = ox + x * unit
    fun py(y: Float) = oy + y * unit

    val stdStroke = Stroke(width = 2.15f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val boldStroke = Stroke(width = 2.30f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round)

    return when (kind) {
        LarasMarkKind.LARAS -> {
            // Laras × Yasvara (#11): Y tuning fork with twin harmonic resonance arcs
            val fork = Path().apply {
                moveTo(px(7.2f), py(3.8f))
                lineTo(px(7.2f), py(9.2f))
                cubicTo(px(7.2f), py(12.2f), px(9.3f), py(14.2f), px(12.0f), py(14.2f))
                cubicTo(px(14.7f), py(14.2f), px(16.8f), py(12.2f), px(16.8f), py(9.2f))
                lineTo(px(16.8f), py(3.8f))
                moveTo(px(12.0f), py(14.2f))
                lineTo(px(12.0f), py(20.4f))
            }
            val arcs = Path().apply {
                moveTo(px(3.8f), py(6.2f))
                cubicTo(px(2.8f), py(7.9f), px(2.8f), py(10.1f), px(3.8f), py(11.8f))
                moveTo(px(20.2f), py(6.2f))
                cubicTo(px(21.2f), py(7.9f), px(21.2f), py(10.1f), px(20.2f), py(11.8f))
            }
            val arcStroke = Stroke(width = 2.0f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round)
            CachedMarkGeometry(
                kind = kind,
                ox = ox,
                oy = oy,
                unit = unit,
                primaryPath = fork,
                secondaryPath = arcs,
                primaryStroke = stdStroke,
                secondaryStroke = arcStroke,
            )
        }

        LarasMarkKind.AKAR -> {
            // Akar (#1): M3E rounded mathematical radical (√) embracing superuser hash (#)
            val radical = Path().apply {
                moveTo(px(2.8f), py(13.0f))
                lineTo(px(4.6f), py(12.2f))
                lineTo(px(6.8f), py(18.2f))
                lineTo(px(10.3f), py(6.0f))
                lineTo(px(20.6f), py(6.0f))
            }
            val hash = Path().apply {
                moveTo(px(14.4f), py(9.6f))
                lineTo(px(12.8f), py(17.8f))
                moveTo(px(18.4f), py(9.6f))
                lineTo(px(16.8f), py(17.8f))
                moveTo(px(11.8f), py(11.9f))
                lineTo(px(20.0f), py(11.9f))
                moveTo(px(11.0f), py(15.5f))
                lineTo(px(19.2f), py(15.5f))
            }
            val hashStroke = Stroke(width = 2.0f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round)
            CachedMarkGeometry(
                kind = kind,
                ox = ox,
                oy = oy,
                unit = unit,
                primaryPath = radical,
                secondaryPath = hash,
                primaryStroke = boldStroke,
                secondaryStroke = hashStroke,
            )
        }

        LarasMarkKind.KAIT -> {
            // Interlocking rounded monoline capsule links (rotated -45° in drawCachedMark)
            val leftLink = Path().apply {
                moveTo(px(13.6f), py(10.2f))
                cubicTo(px(13.0f), py(8.5f), px(11.4f), py(7.4f), px(9.5f), py(7.4f))
                lineTo(px(7.4f), py(7.4f))
                cubicTo(px(5.0f), py(7.4f), px(3.0f), py(9.5f), px(3.0f), py(12.0f))
                cubicTo(px(3.0f), py(14.5f), px(5.0f), py(16.6f), px(7.4f), py(16.6f))
                lineTo(px(9.5f), py(16.6f))
                cubicTo(px(10.6f), py(16.6f), px(11.6f), py(16.1f), px(12.3f), py(15.3f))
            }
            val rightLink = Path().apply {
                moveTo(px(10.4f), py(13.8f))
                cubicTo(px(11.0f), py(15.5f), px(12.6f), py(16.6f), px(14.5f), py(16.6f))
                lineTo(px(16.6f), py(16.6f))
                cubicTo(px(19.0f), py(16.6f), px(21.0f), py(14.5f), px(21.0f), py(12.0f))
                cubicTo(px(21.0f), py(9.5f), px(19.0f), py(7.4f), px(16.6f), py(7.4f))
                lineTo(px(14.5f), py(7.4f))
                cubicTo(px(13.4f), py(7.4f), px(12.4f), py(7.9f), px(11.7f), py(8.7f))
            }
            CachedMarkGeometry(kind, ox, oy, unit, primaryPath = leftLink, secondaryPath = rightLink, primaryStroke = boldStroke)
        }

        LarasMarkKind.NADA -> {
            // 5 symmetric rounded vertical acoustic bars
            val innerBars = Path().apply {
                moveTo(px(8.25f), py(6.8f)); lineTo(px(8.25f), py(17.2f))
                moveTo(px(12.0f), py(3.8f)); lineTo(px(12.0f), py(20.2f))
                moveTo(px(15.75f), py(6.8f)); lineTo(px(15.75f), py(17.2f))
            }
            val outerBars = Path().apply {
                moveTo(px(4.5f), py(10.0f)); lineTo(px(4.5f), py(14.0f))
                moveTo(px(19.5f), py(10.0f)); lineTo(px(19.5f), py(14.0f))
            }
            CachedMarkGeometry(kind, ox, oy, unit, primaryPath = innerBars, secondaryPath = outerBars, primaryStroke = stdStroke)
        }

        LarasMarkKind.INTEGRITY -> {
            // Crisp rounded monoline hexagonal gem + verified checkmark stroke
            val gem = Path().apply {
                moveTo(px(12f), py(2.8f))
                lineTo(px(18.6f), py(6.6f))
                cubicTo(px(19.5f), py(7.1f), px(20f), py(8.1f), px(20f), py(9.1f))
                lineTo(px(20f), py(14.9f))
                cubicTo(px(20f), py(15.9f), px(19.5f), py(16.9f), px(18.6f), py(17.4f))
                lineTo(px(12f), py(21.2f))
                lineTo(px(5.4f), py(17.4f))
                cubicTo(px(4.5f), py(16.9f), px(4f), py(15.9f), px(4f), py(14.9f))
                lineTo(px(4f), py(9.1f))
                cubicTo(px(4f), py(8.1f), px(4.5f), py(7.1f), px(5.4f), py(6.6f))
                close()
            }
            val check = Path().apply {
                moveTo(px(8.4f), py(12.2f))
                lineTo(px(10.9f), py(14.7f))
                lineTo(px(15.8f), py(9.6f))
            }
            CachedMarkGeometry(kind, ox, oy, unit, primaryPath = gem, secondaryPath = check, primaryStroke = stdStroke)
        }

        LarasMarkKind.SARING -> {
            // Clean monoline shield + 3 tapered horizontal filter bars
            val shield = Path().apply {
                moveTo(px(12f), py(2.9f))
                lineTo(px(18.6f), py(5.5f))
                cubicTo(px(19.4f), py(5.8f), px(19.9f), py(6.6f), px(19.9f), py(7.5f))
                lineTo(px(19.9f), py(11.7f))
                cubicTo(px(19.9f), py(16.1f), px(16.6f), py(19.5f), px(12.6f), py(20.9f))
                cubicTo(px(12.2f), py(21.1f), px(11.8f), py(21.1f), px(11.4f), py(20.9f))
                cubicTo(px(7.4f), py(19.5f), px(4.1f), py(16.1f), px(4.1f), py(11.7f))
                lineTo(px(4.1f), py(7.5f))
                cubicTo(px(4.1f), py(6.6f), px(4.6f), py(5.8f), px(5.4f), py(5.5f))
                close()
            }
            val bars = Path().apply {
                moveTo(px(8.0f), py(9.2f)); lineTo(px(16.0f), py(9.2f))
                moveTo(px(9.4f), py(12.5f)); lineTo(px(14.6f), py(12.5f))
                moveTo(px(10.9f), py(15.8f)); lineTo(px(13.1f), py(15.8f))
            }
            CachedMarkGeometry(kind, ox, oy, unit, primaryPath = shield, secondaryPath = bars, primaryStroke = stdStroke)
        }

        LarasMarkKind.LELAP -> {
            // Crisp rounded monoline crescent moon + minimalist star glint
            val moon = Path().apply {
                moveTo(px(12.0f), py(3.8f))
                cubicTo(px(7.4f), py(4.1f), px(3.8f), py(7.9f), px(4.1f), py(12.6f))
                cubicTo(px(4.4f), py(17.2f), px(8.4f), py(20.5f), px(13.0f), py(20.1f))
                cubicTo(px(15.9f), py(19.8f), px(18.3f), py(18.2f), px(19.5f), py(15.8f))
                cubicTo(px(15.5f), py(16.8f), px(11.4f), py(13.8f), px(11.4f), py(9.4f))
                cubicTo(px(11.4f), py(7.2f), px(12.1f), py(5.2f), px(13.2f), py(3.9f))
                close()
            }
            val star = Path().apply {
                moveTo(px(17.4f), py(4.8f)); lineTo(px(17.4f), py(9.4f))
                moveTo(px(15.1f), py(7.1f)); lineTo(px(19.7f), py(7.1f))
            }
            CachedMarkGeometry(kind, ox, oy, unit, primaryPath = moon, secondaryPath = star, primaryStroke = stdStroke)
        }

        LarasMarkKind.PADAT -> {
            // Crisp monoline compression frame + inward corner arrows toward compact core
            val frame = Path().apply {
                addRoundRect(
                    RoundRect(
                        left = px(3.8f),
                        top = py(3.8f),
                        right = px(20.2f),
                        bottom = py(20.2f),
                        cornerRadius = CornerRadius(4.5f * unit, 4.5f * unit),
                    ),
                )
            }
            val inward = Path().apply {
                // Core compact square
                addRoundRect(
                    RoundRect(
                        left = px(9.5f),
                        top = py(9.5f),
                        right = px(14.5f),
                        bottom = py(14.5f),
                        cornerRadius = CornerRadius(1.6f * unit, 1.6f * unit),
                    ),
                )
                // Clean left & right compression bars
                moveTo(px(6.6f), py(10.0f)); lineTo(px(6.6f), py(14.0f))
                moveTo(px(17.4f), py(10.0f)); lineTo(px(17.4f), py(14.0f))
            }
            CachedMarkGeometry(kind, ox, oy, unit, primaryPath = frame, secondaryPath = inward, primaryStroke = stdStroke)
        }

        LarasMarkKind.UPDATES -> {
            // Crisp monoline cadence arc + arrowhead + compact version-vault outline
            val arc = Path().apply {
                arcTo(
                    rect = Rect(px(3.8f), py(3.8f), px(20.2f), py(20.2f)),
                    startAngleDegrees = -45f,
                    sweepAngleDegrees = 290f,
                    forceMoveTo = false,
                )
                moveTo(px(16.0f), py(3.8f))
                lineTo(px(18.6f), py(6.4f))
                lineTo(px(15.0f), py(7.2f))
            }
            val vault = Path().apply {
                addRoundRect(
                    RoundRect(
                        left = px(9.0f),
                        top = py(9.4f),
                        right = px(15.0f),
                        bottom = py(14.8f),
                        cornerRadius = CornerRadius(1.8f * unit, 1.8f * unit),
                    ),
                )
            }
            CachedMarkGeometry(kind, ox, oy, unit, primaryPath = arc, secondaryPath = vault, primaryStroke = stdStroke)
        }

        LarasMarkKind.SAMAR -> {
            // Crisp monoline stealth location pin + offset echo arc
            val pin = Path().apply {
                moveTo(px(14.6f), py(5.4f))
                cubicTo(px(11.4f), py(5.4f), px(8.8f), py(8.0f), px(8.8f), py(11.2f))
                cubicTo(px(8.8f), py(14.8f), px(12.4f), py(18.4f), px(14.1f), py(20.0f))
                cubicTo(px(14.4f), py(20.3f), px(14.8f), py(20.3f), px(15.1f), py(20.0f))
                cubicTo(px(16.8f), py(18.4f), px(20.4f), py(14.8f), px(20.4f), py(11.2f))
                cubicTo(px(20.4f), py(8.0f), px(17.8f), py(5.4f), px(14.6f), py(5.4f))
                close()
                addOval(Rect(px(12.6f), py(9.2f), px(16.6f), py(13.2f)))
            }
            val echo = Path().apply {
                moveTo(px(9.6f), py(18.2f))
                cubicTo(px(7.1f), py(15.8f), px(5.2f), py(13.1f), px(5.2f), py(10.2f))
                cubicTo(px(5.2f), py(6.5f), px(8.1f), py(3.6f), px(11.8f), py(3.6f))
                cubicTo(px(12.4f), py(3.6f), px(13.0f), py(3.7f), px(13.6f), py(3.9f))
            }
            CachedMarkGeometry(kind, ox, oy, unit, primaryPath = pin, secondaryPath = echo, primaryStroke = stdStroke)
        }
    }
}

private fun DrawScope.drawCachedMark(
    geom: CachedMarkGeometry,
    color: Color,
    alpha: Float = 1f,
) {
    val primaryColor = color.copy(alpha = alpha)
    val secondaryColor = color.copy(alpha = alpha * 0.78f)

    val drawBody: DrawScope.() -> Unit = {
        geom.secondaryPath?.let { path ->
            drawPath(path = path, color = secondaryColor, style = geom.secondaryStroke)
        }
        drawPath(path = geom.primaryPath, color = primaryColor, style = geom.primaryStroke)
        if (geom.kind == LarasMarkKind.LARAS) {
            drawCircle(
                color = primaryColor,
                radius = 1.55f * geom.unit,
                center = Offset(geom.ox + 12.0f * geom.unit, geom.oy + 8.6f * geom.unit),
            )
        }
    }

    if (geom.kind == LarasMarkKind.KAIT) {
        rotate(
            degrees = -45f,
            pivot = Offset(geom.ox + 12f * geom.unit, geom.oy + 12f * geom.unit),
            block = drawBody,
        )
    } else {
        drawBody()
    }
}

/**
 * Crisp flat rounded monoline brand mark for any of the 10 Yasvara × Laras modules.
 * Geometry is built once inside [drawWithCache] for zero per-frame allocations.
 */
@Composable
fun LarasMarkIcon(
    kind: LarasMarkKind,
    modifier: Modifier = Modifier,
    color: Color = LocalContentColor.current,
) {
    Spacer(
        modifier.drawWithCache {
            val box = minOf(size.width, size.height)
            val geom = buildCachedMarkGeometry(
                kind = kind,
                center = Offset(size.width / 2f, size.height / 2f),
                boxSize = box,
            )
            onDrawBehind {
                drawCachedMark(geom = geom, color = color, alpha = 1f)
            }
        },
    )
}

/**
 * Source-compatible brand icon delegating to the unified flat monoline [LarasMarkIcon].
 */
@Composable
fun LarasMascotIcon(
    modifier: Modifier = Modifier,
    color: Color = LocalContentColor.current,
    withHeadphones: Boolean = false,
    kind: LarasMarkKind = if (withHeadphones) LarasMarkKind.NADA else LarasMarkKind.LARAS,
) {
    LarasMarkIcon(kind = kind, modifier = modifier, color = color)
}

/**
 * Pure flat Material 3 Expressive tonal icon container for flat monoline marks.
 */
@Composable
fun LarasHeroBadge(
    kind: LarasMarkKind,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 24.dp,
    shape: Shape = RoundedCornerShape(14.dp),
    containerColor: Color = MaterialTheme.colorScheme.surface.copy(alpha = 0.56f),
    contentColor: Color = LocalContentColor.current,
) {
    Surface(
        modifier = modifier.size(size),
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
    ) {
        Box(contentAlignment = Alignment.Center) {
            LarasMarkIcon(
                kind = kind,
                modifier = Modifier.size(iconSize),
                color = contentColor,
            )
        }
    }
}

/**
 * Pure flat Material 3 Expressive Hero surface — opaque tonal container matching [LarasShapes.Hero],
 * zero gradients, zero glows, zero glass borders, zero decorative backdrops.
 */
@Composable
fun LarasHeroSurface(
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    shape: Shape = LarasShapes.Hero,
    content: @Composable BoxScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
    ) {
        Box(Modifier.fillMaxWidth()) {
            content()
        }
    }
}
