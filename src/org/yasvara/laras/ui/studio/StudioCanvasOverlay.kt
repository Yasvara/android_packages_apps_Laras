/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.yasvara.laras.ui.studio

import android.graphics.Rect as AndroidRect
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt
import org.json.JSONException
import org.json.JSONObject

/**
 * Mirrors SystemUI's `LockLayout.ClockTransform` persisted in
 * `Settings.Secure.yasvara_lock_clock_transform`.
 * Controls Clock (8-point resize/dynamic-reflow + rotation + free X/Y + effect),
 * Date/Smartspace (X/Y), & Notifications (Y).
 */
data class ClockTransformModel(
    val biasY: Float = -1f,
    val offsetXDp: Float = 0f,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val effect: String = "solid",
    val dateOffsetXDp: Float = 0f,
    val dateOffsetYDp: Float = 0f,
    val notifOffsetYDp: Float = 0f,
    val rotationDeg: Float = 0f,
    val resizeMode: String = "dynamic",
    val dateStyle: String = "stock",
) {
    fun effectiveBiasY(isBottomPlacement: Boolean): Float =
        if (biasY in 0f..1f) biasY else if (isBottomPlacement) 0.86f else 0.18f

    fun toJsonString(): String =
        JSONObject()
            .apply {
                if (biasY in 0f..1f) put("by", biasY.toDouble())
                put("ox", offsetXDp.toDouble())
                put("sx", scaleX.toDouble())
                put("sy", scaleY.toDouble())
                put("ef", effect)
                if (dateOffsetXDp != 0f) put("dx", dateOffsetXDp.toDouble())
                if (dateOffsetYDp != 0f) put("dy", dateOffsetYDp.toDouble())
                if (notifOffsetYDp != 0f) put("ny", notifOffsetYDp.toDouble())
                if (rotationDeg != 0f) put("rot", rotationDeg.toDouble())
                if (resizeMode != "dynamic") put("rm", resizeMode)
                if (dateStyle != "stock") put("ds", dateStyle)
            }
            .toString()

    companion object {
        val DEFAULT = ClockTransformModel()
        private val EFFECTS = setOf("solid", "blend", "overlap", "gradient", "glass")
        private val RESIZE_MODES = setOf("dynamic", "stretch")
        private val DATE_STYLES = setOf("stock", "full", "pill", "stacked", "slash", "mono")

        fun parse(raw: String?): ClockTransformModel {
            if (raw.isNullOrBlank()) return DEFAULT
            return try {
                val j = JSONObject(raw)
                val by =
                    if (j.has("by")) j.optDouble("by", -1.0).toFloat().coerceIn(0f, 1f) else -1f
                val ox = j.optDouble("ox", 0.0).toFloat().coerceIn(-120f, 120f)
                val sx = j.optDouble("sx", 1.0).toFloat().coerceIn(0.65f, 1.55f)
                val sy = j.optDouble("sy", 1.0).toFloat().coerceIn(0.65f, 2.45f)
                val ef = j.optString("ef", "solid").takeIf { it in EFFECTS } ?: "solid"
                val dx = j.optDouble("dx", 0.0).toFloat().coerceIn(-140f, 140f)
                val dy = j.optDouble("dy", 0.0).toFloat().coerceIn(-160f, 260f)
                val ny = j.optDouble("ny", 0.0).toFloat().coerceIn(-120f, 260f)
                val rot = j.optDouble("rot", 0.0).toFloat().coerceIn(-180f, 180f)
                val rm = j.optString("rm", "dynamic").takeIf { it in RESIZE_MODES } ?: "dynamic"
                val ds = j.optString("ds", "stock").takeIf { it in DATE_STYLES } ?: "stock"
                ClockTransformModel(by, ox, sx, sy, ef, dx, dy, ny, rot, rm, ds)
            } catch (_: JSONException) {
                DEFAULT
            }
        }
    }
}

enum class LockEditableTarget {
    CLOCK,
    DATE,
    NOTIFS,
    UDFPS,
    SHORTCUT_START,
    SHORTCUT_END,
}

private enum class HandleMode {
    NONE,
    MOVE_CLOCK,
    MOVE_DATE,
    MOVE_NOTIFS,
    ROTATE,
    NW,
    NE,
    SW,
    SE,
    NORTH,
    SOUTH,
    WEST,
    EAST,
}

private val AccentBlue = Color(0xFF3B82F6)
private val GuideMagenta = Color(0xFFFF3B6B)

/**
 * 1:1 Direct-Manipulation Overlay for Lock Screen Studio:
 * - **Clock**: 8-point dynamic stretch (4 corners proportional, N/S tall stretch, W/E width stretch) + free X/Y drag
 * - **Date (`Wed, Dec 2`)**: tap/drag freely in X & Y
 * - **Notifications (`Messages`)**: tap/drag vertically in Y
 * - **UDFPS Sensor**: tap directly at bottom-center to open UDFPS customizer & test pulse
 * - Live `#FF3B6B` distance guides + HUD-safe clamped `dp` dimension badge
 */
@Composable
fun StudioSelectionBox(
    activeTarget: LockEditableTarget?,
    transform: ClockTransformModel,
    isBottomPlacement: Boolean,
    showNotifications: Boolean,
    displaySize: IntSize,
    reportedClockBoundsPx: AndroidRect?,
    notificationTopPx: Int?,
    onSelectTarget: (LockEditableTarget?) -> Unit,
    onDraft: (ClockTransformModel) -> Unit,
    onCommit: (ClockTransformModel) -> Unit,
    onManipulatingChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    reportedDateBoundsPx: AndroidRect? = null,
    reportedUdfpsBoundsPx: AndroidRect? = null,
    reportedStartShortcutPx: AndroidRect? = null,
    reportedEndShortcutPx: AndroidRect? = null,
    onTapTarget: ((LockEditableTarget?) -> Unit)? = null,
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val latestTransform by rememberUpdatedState(transform)
    val latestTarget by rememberUpdatedState(activeTarget)
    val latestBottom by rememberUpdatedState(isBottomPlacement)
    val latestShowNotifs by rememberUpdatedState(showNotifications)
    val latestOnTap by rememberUpdatedState(onTapTarget)

    var activeHandle by remember { mutableStateOf(HandleMode.NONE) }
    var working by remember { mutableStateOf<ClockTransformModel?>(null) }
    var snappedCenterX by remember { mutableStateOf(false) }
    var snappedStopY by remember { mutableStateOf<Float?>(null) }
    var snappedAngle by remember { mutableStateOf<Float?>(null) }

    val current = working ?: transform

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val canvasW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val canvasH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val scaleToCanvasX = canvasW / displaySize.width.toFloat().coerceAtLeast(1f)
        val scaleToCanvasY = canvasH / displaySize.height.toFloat().coerceAtLeast(1f)

        val dpPx = with(density) { 1.dp.toPx() }
        val handleHitRadius = with(density) { 28.dp.toPx() }
        val padPx = with(density) { 10.dp.toPx() }
        val topHudClearancePx = with(density) { 104.dp.toPx() }

        // 1. Clock bounding rect
        val clockRect: Rect =
            if (reportedClockBoundsPx != null && !reportedClockBoundsPx.isEmpty) {
                Rect(
                    left = (reportedClockBoundsPx.left * scaleToCanvasX - padPx).coerceAtLeast(8f),
                    top = (reportedClockBoundsPx.top * scaleToCanvasY - padPx).coerceAtLeast(8f),
                    right = (reportedClockBoundsPx.right * scaleToCanvasX + padPx).coerceAtMost(canvasW - 8f),
                    bottom = (reportedClockBoundsPx.bottom * scaleToCanvasY + padPx).coerceAtMost(canvasH - 8f),
                )
            } else {
                val baseW = with(density) { 216.dp.toPx() } * current.scaleX
                val baseH = with(density) { 104.dp.toPx() } * current.scaleY
                val topMin = canvasH * 0.11f
                val topMax = (canvasH * 0.72f - baseH).coerceAtLeast(topMin + 24f)
                val bias = current.effectiveBiasY(latestBottom)
                val cx = canvasW / 2f + current.offsetXDp * dpPx
                val top = topMin + (topMax - topMin) * bias
                Rect(
                    left = (cx - baseW / 2f).coerceIn(8f, (canvasW - 48f).coerceAtLeast(8f)),
                    top = top.coerceIn(8f, (canvasH - 48f).coerceAtLeast(8f)),
                    right = (cx + baseW / 2f).coerceIn(56f, canvasW - 8f),
                    bottom = (top + baseH).coerceIn(56f, canvasH - 8f),
                )
            }

        // Rotation handle sits cleanly above (or below if near top HUD) the clock selection box
        val rotateAbove = clockRect.top - 34f * dpPx >= topHudClearancePx
        val rotateHandleCenter =
            Offset(
                x = clockRect.center.x,
                y = if (rotateAbove) clockRect.top - 28f * dpPx else (clockRect.bottom + 28f * dpPx).coerceAtMost(canvasH - 96f * dpPx),
            )

        // 2. Date / Smartspace bounding rect (prefer exact SystemUI-reported rect!)
        val dateRect: Rect =
            if (reportedDateBoundsPx != null && !reportedDateBoundsPx.isEmpty) {
                val dPad = 8f * dpPx
                Rect(
                    left = (reportedDateBoundsPx.left * scaleToCanvasX - dPad).coerceAtLeast(8f),
                    top = (reportedDateBoundsPx.top * scaleToCanvasY - dPad).coerceAtLeast(8f),
                    right = (reportedDateBoundsPx.right * scaleToCanvasX + dPad).coerceAtMost(canvasW - 8f),
                    bottom = (reportedDateBoundsPx.bottom * scaleToCanvasY + dPad).coerceAtMost(canvasH - 8f),
                )
            } else {
                val dateTop = (clockRect.bottom + 14f * dpPx + current.dateOffsetYDp * dpPx)
                    .coerceIn(topHudClearancePx, canvasH - 180f * dpPx)
                val dateLeft = (22f * dpPx + current.dateOffsetXDp * dpPx).coerceIn(8f, canvasW - 140f * dpPx)
                Rect(
                    left = dateLeft,
                    top = dateTop,
                    right = (dateLeft + 168f * dpPx).coerceAtMost(canvasW - 8f),
                    bottom = dateTop + 40f * dpPx,
                )
            }

        // 3. Notification Card bounding rect (when visible)
        val notifTopBase =
            notificationTopPx?.let { it * scaleToCanvasY } ?: (dateRect.bottom + 12f * dpPx)
        val notifTop = (notifTopBase + current.notifOffsetYDp * dpPx)
            .coerceIn(topHudClearancePx, canvasH - 190f * dpPx)
        val notifRect = Rect(
            left = 14f * dpPx,
            top = notifTop,
            right = canvasW - 14f * dpPx,
            bottom = notifTop + 86f * dpPx,
        )

        // 4. UDFPS Fingerprint Sensor target rect — exact hardware sensorBounds from SystemUI!
        val udfpsRect: Rect =
            if (reportedUdfpsBoundsPx != null && !reportedUdfpsBoundsPx.isEmpty) {
                val uPad = 6f * dpPx
                Rect(
                    left = (reportedUdfpsBoundsPx.left * scaleToCanvasX - uPad).coerceAtLeast(8f),
                    top = (reportedUdfpsBoundsPx.top * scaleToCanvasY - uPad).coerceAtLeast(8f),
                    right = (reportedUdfpsBoundsPx.right * scaleToCanvasX + uPad).coerceAtMost(canvasW - 8f),
                    bottom = (reportedUdfpsBoundsPx.bottom * scaleToCanvasY + uPad).coerceAtMost(canvasH - 8f),
                )
            } else {
                // Fallback matching hardware 70dp sensor centered at bottom=50dp
                val half = 41f * dpPx
                val cy = canvasH - (50f + 35f) * dpPx
                Rect(
                    left = canvasW / 2f - half,
                    top = cy - half,
                    right = canvasW / 2f + half,
                    bottom = cy + half,
                )
            }

        // 5. Left & Right Lock Screen Shortcut target rects from SystemUI
        val startShortcutRect: Rect =
            if (reportedStartShortcutPx != null && !reportedStartShortcutPx.isEmpty) {
                val sPad = 8f * dpPx
                Rect(
                    left = (reportedStartShortcutPx.left * scaleToCanvasX - sPad).coerceAtLeast(4f),
                    top = (reportedStartShortcutPx.top * scaleToCanvasY - sPad).coerceAtLeast(4f),
                    right = (reportedStartShortcutPx.right * scaleToCanvasX + sPad).coerceAtMost(canvasW - 4f),
                    bottom = (reportedStartShortcutPx.bottom * scaleToCanvasY + sPad).coerceAtMost(canvasH - 4f),
                )
            } else {
                Rect(18f * dpPx, canvasH - 108f * dpPx, 74f * dpPx, canvasH - 52f * dpPx)
            }
        val endShortcutRect: Rect =
            if (reportedEndShortcutPx != null && !reportedEndShortcutPx.isEmpty) {
                val sPad = 8f * dpPx
                Rect(
                    left = (reportedEndShortcutPx.left * scaleToCanvasX - sPad).coerceAtLeast(4f),
                    top = (reportedEndShortcutPx.top * scaleToCanvasY - sPad).coerceAtLeast(4f),
                    right = (reportedEndShortcutPx.right * scaleToCanvasX + sPad).coerceAtMost(canvasW - 4f),
                    bottom = (reportedEndShortcutPx.bottom * scaleToCanvasY + sPad).coerceAtMost(canvasH - 4f),
                )
            } else {
                Rect(canvasW - 74f * dpPx, canvasH - 108f * dpPx, canvasW - 18f * dpPx, canvasH - 52f * dpPx)
            }

        val latestClockRect by rememberUpdatedState(clockRect)
        val latestRotateCenter by rememberUpdatedState(rotateHandleCenter)
        val latestDateRect by rememberUpdatedState(dateRect)
        val latestNotifRect by rememberUpdatedState(notifRect)
        val latestUdfpsRect by rememberUpdatedState(udfpsRect)
        val latestStartRect by rememberUpdatedState(startShortcutRect)
        val latestEndRect by rememberUpdatedState(endShortcutRect)

        fun hitTest(pt: Offset): HandleMode {
            val cr = latestClockRect
            if (latestTarget == LockEditableTarget.CLOCK || latestTarget == null) {
                if (hypot(pt.x - latestRotateCenter.x, pt.y - latestRotateCenter.y) <= handleHitRadius) {
                    return HandleMode.ROTATE
                }
                val points =
                    listOf(
                        HandleMode.NW to cr.topLeft,
                        HandleMode.NE to cr.topRight,
                        HandleMode.SW to cr.bottomLeft,
                        HandleMode.SE to cr.bottomRight,
                        HandleMode.NORTH to Offset(cr.center.x, cr.top),
                        HandleMode.SOUTH to Offset(cr.center.x, cr.bottom),
                        HandleMode.WEST to Offset(cr.left, cr.center.y),
                        HandleMode.EAST to Offset(cr.right, cr.center.y),
                    )
                val nearest = points.minByOrNull { (_, p) -> hypot(pt.x - p.x, pt.y - p.y) }
                if (nearest != null && hypot(pt.x - nearest.second.x, pt.y - nearest.second.y) <= handleHitRadius) {
                    return nearest.first
                }
            }
            if (cr.inflate(10f * dpPx).contains(pt)) return HandleMode.MOVE_CLOCK
            if (latestDateRect.inflate(8f * dpPx).contains(pt)) return HandleMode.MOVE_DATE
            if (latestShowNotifs && latestNotifRect.contains(pt)) return HandleMode.MOVE_NOTIFS
            return HandleMode.NONE
        }

        val gestureMod =
            Modifier.fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures { pos ->
                        val tapped: LockEditableTarget? =
                            when {
                                latestUdfpsRect.contains(pos) -> LockEditableTarget.UDFPS
                                latestStartRect.contains(pos) -> LockEditableTarget.SHORTCUT_START
                                latestEndRect.contains(pos) -> LockEditableTarget.SHORTCUT_END
                                else ->
                                    when (hitTest(pos)) {
                                        HandleMode.MOVE_CLOCK,
                                        HandleMode.ROTATE,
                                        HandleMode.NW, HandleMode.NE, HandleMode.SW, HandleMode.SE,
                                        HandleMode.NORTH, HandleMode.SOUTH, HandleMode.WEST, HandleMode.EAST ->
                                            LockEditableTarget.CLOCK
                                        HandleMode.MOVE_DATE -> LockEditableTarget.DATE
                                        HandleMode.MOVE_NOTIFS -> LockEditableTarget.NOTIFS
                                        HandleMode.NONE -> null
                                    }
                            }
                        if (tapped != null) {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        }
                        onSelectTarget(tapped)
                        latestOnTap?.invoke(tapped)
                    }
                }
                .pointerInput(canvasW, canvasH, dpPx) {
                    var startT = ClockTransformModel.DEFAULT
                    var accumDx = 0f
                    var accumDy = 0f
                    var dragStartPos = Offset.Zero
                    var startAngleDeg = 0f
                    detectDragGestures(
                        onDragStart = { startPos ->
                            val mode = hitTest(startPos)
                            activeHandle = mode
                            if (mode != HandleMode.NONE) {
                                val tgt =
                                    when (mode) {
                                        HandleMode.MOVE_DATE -> LockEditableTarget.DATE
                                        HandleMode.MOVE_NOTIFS -> LockEditableTarget.NOTIFS
                                        else -> LockEditableTarget.CLOCK
                                    }
                                onSelectTarget(tgt)
                                onManipulatingChanged(true)
                                startT = latestTransform
                                working = startT
                                accumDx = 0f
                                accumDy = 0f
                                dragStartPos = startPos
                                val c = latestClockRect.center
                                startAngleDeg = (atan2(startPos.y - c.y, startPos.x - c.x) * 180.0 / PI).toFloat()
                                snappedCenterX = abs(startT.offsetXDp) < 1f
                                snappedStopY = null
                                snappedAngle = null
                                view.performHapticFeedback(HapticFeedbackConstants.GESTURE_START)
                            }
                        },
                        onDragEnd = {
                            if (activeHandle != HandleMode.NONE) {
                                val finalT = working ?: latestTransform
                                onCommit(finalT)
                                view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                            }
                            activeHandle = HandleMode.NONE
                            working = null
                            snappedCenterX = false
                            snappedStopY = null
                            snappedAngle = null
                            onManipulatingChanged(false)
                        },
                        onDragCancel = {
                            activeHandle = HandleMode.NONE
                            working = null
                            snappedCenterX = false
                            snappedStopY = null
                            snappedAngle = null
                            onManipulatingChanged(false)
                        },
                        onDrag = { change, dragAmount ->
                            if (activeHandle == HandleMode.NONE) return@detectDragGestures
                            change.consume()
                            accumDx += dragAmount.x
                            accumDy += dragAmount.y

                            val next =
                                when (activeHandle) {
                                    HandleMode.ROTATE -> {
                                        val c = latestClockRect.center
                                        val curPos = Offset(dragStartPos.x + accumDx, dragStartPos.y + accumDy)
                                        val curAngle = (atan2(curPos.y - c.y, curPos.x - c.x) * 180.0 / PI).toFloat()
                                        var deltaDeg = curAngle - startAngleDeg
                                        while (deltaDeg > 180f) deltaDeg -= 360f
                                        while (deltaDeg < -180f) deltaDeg += 360f
                                        var rawDeg = startT.rotationDeg + deltaDeg
                                        while (rawDeg > 180f) rawDeg -= 360f
                                        while (rawDeg < -180f) rawDeg += 360f
                                        val snapStops = listOf(-90f, -45f, -30f, -15f, 0f, 15f, 30f, 45f, 90f)
                                        val hit = snapStops.firstOrNull { abs(rawDeg - it) < 4.5f }
                                        val finalDeg =
                                            if (hit != null) {
                                                if (snappedAngle != hit) {
                                                    snappedAngle = hit
                                                    view.performHapticFeedback(HapticFeedbackConstants.SEGMENT_TICK)
                                                }
                                                hit
                                            } else {
                                                snappedAngle = null
                                                rawDeg
                                            }
                                        startT.copy(rotationDeg = finalDeg.coerceIn(-180f, 180f))
                                    }
                                    HandleMode.MOVE_CLOCK -> {
                                        val rawOx = (startT.offsetXDp + accumDx / dpPx).coerceIn(-120f, 120f)
                                        val nextOx =
                                            if (snappedCenterX) {
                                                if (abs(rawOx) > 14f) {
                                                    snappedCenterX = false
                                                    rawOx
                                                } else 0f
                                            } else {
                                                if (abs(rawOx) < 8f) {
                                                    snappedCenterX = true
                                                    view.performHapticFeedback(
                                                        HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE
                                                    )
                                                    0f
                                                } else rawOx
                                            }
                                        val travelY = (canvasH * 0.62f).coerceAtLeast(240f)
                                        val baseBias = startT.effectiveBiasY(latestBottom)
                                        val rawBias = (baseBias + accumDy / travelY).coerceIn(0.02f, 0.96f)
                                        val stops = listOf(0.18f, 0.50f, 0.86f)
                                        val hitStop = stops.firstOrNull { abs(rawBias - it) < 0.028f }
                                        val nextBias =
                                            if (hitStop != null) {
                                                if (snappedStopY != hitStop) {
                                                    snappedStopY = hitStop
                                                    view.performHapticFeedback(HapticFeedbackConstants.SEGMENT_TICK)
                                                }
                                                hitStop
                                            } else {
                                                snappedStopY = null
                                                rawBias
                                            }
                                        startT.copy(biasY = nextBias, offsetXDp = nextOx)
                                    }
                                    HandleMode.MOVE_DATE -> {
                                        val rawDx = (startT.dateOffsetXDp + accumDx / dpPx).coerceIn(-140f, 140f)
                                        val rawDy = (startT.dateOffsetYDp + accumDy / dpPx).coerceIn(-160f, 260f)
                                        startT.copy(
                                            dateOffsetXDp = if (abs(rawDx) < 6f) 0f else rawDx,
                                            dateOffsetYDp = if (abs(rawDy) < 6f) 0f else rawDy,
                                        )
                                    }
                                    HandleMode.MOVE_NOTIFS -> {
                                        val rawNy = (startT.notifOffsetYDp + accumDy / dpPx).coerceIn(-120f, 260f)
                                        startT.copy(
                                            notifOffsetYDp = if (abs(rawNy) < 6f) 0f else rawNy
                                        )
                                    }
                                    HandleMode.NORTH,
                                    HandleMode.SOUTH -> {
                                        val dir = if (activeHandle == HandleMode.SOUTH) 1f else -1f
                                        val deltaScale = (accumDy * dir) / (150f * dpPx)
                                        val sy = (startT.scaleY + deltaScale).coerceIn(0.65f, 2.45f)
                                        startT.copy(scaleY = if (abs(sy - 1f) < 0.02f) 1f else sy)
                                    }
                                    HandleMode.WEST,
                                    HandleMode.EAST -> {
                                        val dir = if (activeHandle == HandleMode.EAST) 1f else -1f
                                        val deltaScale = (accumDx * dir) / (140f * dpPx)
                                        val sx = (startT.scaleX + deltaScale).coerceIn(0.70f, 1.55f)
                                        startT.copy(scaleX = if (abs(sx - 1f) < 0.02f) 1f else sx)
                                    }
                                    HandleMode.NW,
                                    HandleMode.NE,
                                    HandleMode.SW,
                                    HandleMode.SE -> {
                                        val signX = if (activeHandle == HandleMode.NE || activeHandle == HandleMode.SE) 1f else -1f
                                        val signY = if (activeHandle == HandleMode.SW || activeHandle == HandleMode.SE) 1f else -1f
                                        val delta = ((accumDx * signX) + (accumDy * signY)) / (280f * dpPx)
                                        val ratio = (1f + delta).coerceIn(0.65f, 1.65f)
                                        startT.copy(
                                            scaleX = (startT.scaleX * ratio).coerceIn(0.70f, 1.55f),
                                            scaleY = (startT.scaleY * ratio).coerceIn(0.65f, 2.45f),
                                        )
                                    }
                                    HandleMode.NONE -> startT
                                }
                            working = next
                            onDraft(next)
                        },
                    )
                }

        Box(gestureMod) {
            val activeRect =
                when (activeTarget) {
                    LockEditableTarget.DATE -> dateRect
                    LockEditableTarget.NOTIFS -> notifRect
                    LockEditableTarget.UDFPS -> udfpsRect
                    LockEditableTarget.SHORTCUT_START -> startShortcutRect
                    LockEditableTarget.SHORTCUT_END -> endShortcutRect
                    LockEditableTarget.CLOCK -> clockRect
                    null -> null
                }

            Canvas(Modifier.fillMaxSize()) {
                val isActive = activeHandle != HandleMode.NONE
                val r = activeRect ?: return@Canvas
                val corner = CornerRadius(14.dp.toPx())

                if (isActive) {
                    val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                    if (snappedCenterX) {
                        drawLine(
                            color = GuideMagenta.copy(alpha = 0.85f),
                            start = Offset(size.width / 2f, 0f),
                            end = Offset(size.width / 2f, size.height),
                            strokeWidth = 1.4.dp.toPx(),
                            pathEffect = dash,
                        )
                    }
                    drawLine(
                        color = GuideMagenta,
                        start = Offset(r.center.x, 0f),
                        end = Offset(r.center.x, r.top),
                        strokeWidth = 1.3.dp.toPx(),
                    )
                    drawLine(
                        color = GuideMagenta.copy(alpha = 0.75f),
                        start = Offset(0f, r.center.y),
                        end = Offset(r.left, r.center.y),
                        strokeWidth = 1.1.dp.toPx(),
                        pathEffect = dash,
                    )
                }

                // Bounding box around active target (Clock, Date, Notifs, UDFPS, or Shortcuts)
                drawRoundRect(
                    color = AccentBlue.copy(alpha = 0.92f),
                    topLeft = r.topLeft,
                    size = r.size,
                    cornerRadius = corner,
                    style = Stroke(width = 1.8.dp.toPx()),
                )

                // 8 resize/reflow handles + Circular Rotation Handle on Clock
                if (activeTarget == LockEditableTarget.CLOCK) {
                    val stemStart = if (rotateAbove) Offset(r.center.x, r.top) else Offset(r.center.x, r.bottom)
                    drawLine(
                        color = if (activeHandle == HandleMode.ROTATE) GuideMagenta else AccentBlue,
                        start = stemStart,
                        end = rotateHandleCenter,
                        strokeWidth = 1.6.dp.toPx(),
                    )
                    val rotR = 9.5.dp.toPx()
                    drawCircle(
                        color = if (activeHandle == HandleMode.ROTATE) GuideMagenta else Color.White,
                        radius = rotR,
                        center = rotateHandleCenter,
                    )
                    drawCircle(
                        color = if (activeHandle == HandleMode.ROTATE) Color.White else AccentBlue,
                        radius = rotR,
                        center = rotateHandleCenter,
                        style = Stroke(width = 1.8.dp.toPx()),
                    )
                    // Inner rotation arc glyph
                    drawArc(
                        color = if (activeHandle == HandleMode.ROTATE) Color.White else AccentBlue,
                        startAngle = -50f,
                        sweepAngle = 250f,
                        useCenter = false,
                        topLeft = Offset(rotateHandleCenter.x - 4.5.dp.toPx(), rotateHandleCenter.y - 4.5.dp.toPx()),
                        size = Size(9.dp.toPx(), 9.dp.toPx()),
                        style = Stroke(width = 1.5.dp.toPx()),
                    )

                    val cornerR = 6.5.dp.toPx()
                    val ringStroke = 2.dp.toPx()
                    listOf(r.topLeft, r.topRight, r.bottomLeft, r.bottomRight).forEach { pt ->
                        drawCircle(Color.White, radius = cornerR, center = pt)
                        drawCircle(AccentBlue, radius = cornerR, center = pt, style = Stroke(width = ringStroke))
                    }
                    val hPillW = 28.dp.toPx()
                    val hPillH = 7.dp.toPx()
                    listOf(Offset(r.center.x, r.top), Offset(r.center.x, r.bottom)).forEach { pt ->
                        val tl = Offset(pt.x - hPillW / 2f, pt.y - hPillH / 2f)
                        val hi = activeHandle == HandleMode.NORTH || activeHandle == HandleMode.SOUTH
                        drawRoundRect(
                            color = if (hi) GuideMagenta else Color.White,
                            topLeft = tl,
                            size = Size(hPillW, hPillH),
                            cornerRadius = CornerRadius(hPillH / 2f),
                        )
                        drawRoundRect(
                            color = AccentBlue,
                            topLeft = tl,
                            size = Size(hPillW, hPillH),
                            cornerRadius = CornerRadius(hPillH / 2f),
                            style = Stroke(width = 1.6.dp.toPx()),
                        )
                    }
                    val vPillW = 7.dp.toPx()
                    val vPillH = 28.dp.toPx()
                    listOf(Offset(r.left, r.center.y), Offset(r.right, r.center.y)).forEach { pt ->
                        val tl = Offset(pt.x - vPillW / 2f, pt.y - vPillH / 2f)
                        val hi = activeHandle == HandleMode.WEST || activeHandle == HandleMode.EAST
                        drawRoundRect(
                            color = if (hi) GuideMagenta else Color.White,
                            topLeft = tl,
                            size = Size(vPillW, vPillH),
                            cornerRadius = CornerRadius(vPillW / 2f),
                        )
                        drawRoundRect(
                            color = AccentBlue,
                            topLeft = tl,
                            size = Size(vPillW, vPillH),
                            cornerRadius = CornerRadius(vPillW / 2f),
                            style = Stroke(width = 1.6.dp.toPx()),
                        )
                    }
                }
            }

            // Live `dp` / Angle Callout Pill — only visible during active drag/resize/rotate!
            AnimatedVisibility(
                visible = activeRect != null && activeHandle != HandleMode.NONE,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier =
                    Modifier.offset {
                        val r = activeRect ?: clockRect
                        val preferAbove = r.top - 36f * dpPx
                        val badgeY =
                            if (preferAbove >= topHudClearancePx) preferAbove.roundToInt()
                            else (r.bottom + 10f * dpPx).roundToInt().coerceAtMost((canvasH - 110f * dpPx).roundToInt())
                        val badgeX =
                            (r.center.x - 104f * dpPx)
                                .roundToInt()
                                .coerceIn(16, (canvasW - 208f * dpPx).roundToInt().coerceAtLeast(16))
                        IntOffset(badgeX, badgeY)
                    },
            ) {
                val r = activeRect ?: clockRect
                val wDp = (r.width / dpPx).roundToInt()
                val hDp = (r.height / dpPx).roundToInt()
                val topDp = (r.top / dpPx).roundToInt()
                val modeTag = if (current.resizeMode == "dynamic") "Dyn" else "Stretch"
                val label =
                    when (activeTarget) {
                        LockEditableTarget.DATE ->
                            "Date · X ${current.dateOffsetXDp.roundToInt()} · Y ${current.dateOffsetYDp.roundToInt()} dp"
                        LockEditableTarget.NOTIFS ->
                            "Notifs · Y ${if (current.notifOffsetYDp >= 0) "+" else ""}${current.notifOffsetYDp.roundToInt()} dp"
                        LockEditableTarget.UDFPS -> "UDFPS · Tap to Customize"
                        LockEditableTarget.SHORTCUT_START -> "Left Shortcut"
                        LockEditableTarget.SHORTCUT_END -> "Right Shortcut"
                        else ->
                            when (activeHandle) {
                                HandleMode.ROTATE -> "Rotate · ${current.rotationDeg.roundToInt()}°"
                                HandleMode.MOVE_CLOCK -> "Clock · X ${current.offsetXDp.roundToInt()} · Y $topDp dp"
                                HandleMode.NORTH,
                                HandleMode.SOUTH -> "$modeTag · H ${"%.2f".format(current.scaleY)}× (${wDp}×${hDp})"
                                HandleMode.WEST,
                                HandleMode.EAST -> "$modeTag · W ${"%.2f".format(current.scaleX)}× (${wDp}×${hDp})"
                                else -> "$modeTag · ${"%.2f".format(current.scaleX)}×${"%.2f".format(current.scaleY)}"
                            }
                    }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (activeHandle != HandleMode.NONE) GuideMagenta else Color(0xE611131A),
                    contentColor = Color.White,
                    shadowElevation = 6.dp,
                ) {
                    Text(
                        text = label,
                        color = Color.White,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

/**
 * Horizontal direct drag-to-snap overlay for Status Bar clock alignment (`Left` / `Center` / `Right`)
 * directly over the top status bar strip in `Surface.SHADE`.
 */
@Composable
fun StudioStatusBarClockDragOverlay(
    currentIndex: Int,
    onCommitIndex: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val zones = listOf("Left" to 0.16f, "Center" to 0.50f, "Right" to 0.84f)
    var dragging by remember { mutableStateOf(false) }
    var activeIdx by remember(currentIndex) { mutableStateOf(currentIndex.coerceIn(0, 2)) }
    val latestIdx by rememberUpdatedState(activeIdx)

    BoxWithConstraints(
        modifier =
            modifier.pointerInput(zones) {
                var pointerX = 0f
                detectDragGestures(
                    onDragStart = { start ->
                        dragging = true
                        pointerX = start.x
                        view.performHapticFeedback(HapticFeedbackConstants.GESTURE_START)
                    },
                    onDragEnd = {
                        dragging = false
                        onCommitIndex(latestIdx)
                        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                    },
                    onDragCancel = { dragging = false },
                    onDrag = { change, amount ->
                        change.consume()
                        pointerX = (pointerX + amount.x).coerceIn(0f, size.width.toFloat())
                        val norm = (pointerX / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        val nearest = zones.indices.minByOrNull { abs(zones[it].second - norm) } ?: 0
                        if (nearest != activeIdx) {
                            activeIdx = nearest
                            view.performHapticFeedback(HapticFeedbackConstants.SEGMENT_TICK)
                        }
                    },
                )
            }
    ) {
        AnimatedVisibility(
            visible = dragging,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(Modifier.fillMaxSize()) {
                Canvas(Modifier.fillMaxSize()) {
                    val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                    zones.forEachIndexed { idx, (_, frac) ->
                        val x = size.width * frac
                        val hit = idx == activeIdx
                        drawLine(
                            color = if (hit) GuideMagenta else Color.White.copy(alpha = 0.45f),
                            start = Offset(x, 0f),
                            end = Offset(x, size.height),
                            strokeWidth = if (hit) 2.dp.toPx() else 1.dp.toPx(),
                            pathEffect = if (hit) null else dash,
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = GuideMagenta,
                    contentColor = Color.White,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp),
                ) {
                    Text(
                        text = "Clock · ${zones[activeIdx].first}",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                    )
                }
            }
        }
    }
}
