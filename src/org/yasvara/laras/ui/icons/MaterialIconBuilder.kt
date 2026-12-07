/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.laras.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import java.util.concurrent.ConcurrentHashMap

private val IconFill = SolidColor(Color.Black)
private val iconCache = ConcurrentHashMap<String, ImageVector>(64)

/**
 * Lazily builds and caches a 24dp Material icon from a single SVG path string.
 * Replaces the ~83 MB `material-icons-extended` dependency with only the icons Laras uses.
 */
internal fun cachedMaterialIcon(
    name: String,
    pathData: String,
    autoMirror: Boolean = false,
): ImageVector = iconCache.computeIfAbsent(name) {
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
        autoMirror = autoMirror,
    ).addPath(
        pathData = addPathNodes(pathData),
        pathFillType = PathFillType.NonZero,
        fill = IconFill,
        fillAlpha = 1f,
        stroke = null,
        strokeAlpha = 1f,
        strokeLineWidth = 1f,
        strokeLineCap = StrokeCap.Butt,
        strokeLineJoin = StrokeJoin.Bevel,
        strokeLineMiter = 1f,
    ).build()
}

/** Lazily builds and caches a 24dp Material icon composed of multiple SVG paths. */
internal fun cachedMultiPathMaterialIcon(
    name: String,
    autoMirror: Boolean = false,
    vararg paths: String,
): ImageVector = iconCache.computeIfAbsent(name) {
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
        autoMirror = autoMirror,
    ).apply {
        for (pathData in paths) {
            addPath(
                pathData = addPathNodes(pathData),
                pathFillType = PathFillType.NonZero,
                fill = IconFill,
                fillAlpha = 1f,
                stroke = null,
                strokeAlpha = 1f,
                strokeLineWidth = 1f,
                strokeLineCap = StrokeCap.Butt,
                strokeLineJoin = StrokeJoin.Bevel,
                strokeLineMiter = 1f,
            )
        }
    }.build()
}
