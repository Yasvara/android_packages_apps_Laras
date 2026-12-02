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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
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
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * A user-uploaded custom photo / PNG sticker on the Lock Screen & AOD canvas, mirrored 1:1 with
 * SystemUI's `LockSticker` inside `yasvara_lock_clock_transform`.
 */
data class LockStickerModel(
    val id: String,
    val uri: String,
    val offsetXDp: Float = 0f,
    val offsetYDp: Float = 0f,
    val sizeDp: Float = 140f,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val rotationDeg: Float = 0f,
    val opacity: Float = 1f,
    val cornerDp: Float = 0f,
    val showInLock: Boolean = true,
    val showInAod: Boolean = true,
) {
    val layerId: String get() = "sticker:$id"
}

/**
 * Mirrors SystemUI's `LockLayout.ClockTransform` persisted in
 * `Settings.Secure.yasvara_lock_clock_transform`.
 *
 * Full per-element direct manipulation + multi-photo stickers + Photoshop-style Z-order layer stack.
 */
data class ClockTransformModel(
    val biasY: Float = -1f,
    val offsetXDp: Float = 0f,
    val offsetYDp: Float = 0f,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val effect: String = "solid",
    val dateOffsetXDp: Float = 0f,
    val dateOffsetYDp: Float = 0f,
    val dateScale: Float = 1f,
    val dateRotationDeg: Float = 0f,
    val notifOffsetXDp: Float = 0f,
    val notifOffsetYDp: Float = 0f,
    val notifScale: Float = 1f,
    val notifRotationDeg: Float = 0f,
    val chargeOffsetXDp: Float = 0f,
    val chargeOffsetYDp: Float = 0f,
    val chargeScale: Float = 1f,
    val chargeRotationDeg: Float = 0f,
    val shortcutScale: Float = 1f,
    val shortcutOffsetYDp: Float = 0f,
    val udfpsScale: Float = 1f,
    val rotationDeg: Float = 0f,
    val resizeMode: String = "dynamic",
    val dateStyle: String = "stock",
    val aodDateStyle: String = "same",
    val layerOrder: List<String> = DEFAULT_STUDIO_LAYER_ORDER,
    val hiddenLayers: Set<String> = emptySet(),
    val stickers: List<LockStickerModel> = emptyList(),
    val showAlarm: Boolean = true,
    val aodCustomClock: Boolean = false,
    val aodOffsetXDp: Float = 0f,
    val aodOffsetYDp: Float = 0f,
    val aodScaleX: Float = 1f,
    val aodScaleY: Float = 1f,
    val aodRotationDeg: Float = 0f,
    val aodCustomDate: Boolean = false,
    val aodDateOffsetXDp: Float = 0f,
    val aodDateOffsetYDp: Float = 0f,
    val aodDateScale: Float = 1f,
    val aodDateRotationDeg: Float = 0f,
    val aodNotifOffsetXDp: Float = 0f,
    val aodNotifOffsetYDp: Float = 0f,
    val aodNotifScale: Float = 1f,
    val aodNotifRotationDeg: Float = 0f,
    val clockColor: Int = 0,
    val dateColor: Int = 0,
    val chargeColor: Int = 0,
    val udfpsColor: Int = 0,
    val groups: List<List<String>> = emptyList(),
) {
    fun stickerLayerIds(): List<String> = stickers.map { it.layerId }

    fun updateSticker(id: String, mutate: (LockStickerModel) -> LockStickerModel): ClockTransformModel =
        copy(stickers = stickers.map { if (it.id == id) mutate(it) else it })

    fun effectiveClockOffsetX(isAod: Boolean): Float = if (isAod && aodCustomClock) aodOffsetXDp else offsetXDp
    fun effectiveClockOffsetY(isAod: Boolean): Float = if (isAod && aodCustomClock) aodOffsetYDp else offsetYDp
    fun effectiveClockScaleX(isAod: Boolean): Float = if (isAod && aodCustomClock) aodScaleX else scaleX
    fun effectiveClockScaleY(isAod: Boolean): Float = if (isAod && aodCustomClock) aodScaleY else scaleY
    fun effectiveClockRotation(isAod: Boolean): Float = if (isAod && aodCustomClock) aodRotationDeg else rotationDeg

    fun effectiveDateOffsetX(isAod: Boolean): Float = if (isAod && aodCustomDate) aodDateOffsetXDp else dateOffsetXDp
    fun effectiveDateOffsetY(isAod: Boolean): Float = if (isAod && aodCustomDate) aodDateOffsetYDp else dateOffsetYDp
    fun effectiveDateScale(isAod: Boolean): Float = if (isAod && aodCustomDate) aodDateScale else dateScale
    fun effectiveDateRotation(isAod: Boolean): Float = if (isAod && aodCustomDate) aodDateRotationDeg else dateRotationDeg

    fun effectiveNotifOffsetX(isAod: Boolean): Float = if (isAod) aodNotifOffsetXDp else notifOffsetXDp
    fun effectiveNotifOffsetY(isAod: Boolean): Float = if (isAod) aodNotifOffsetYDp else notifOffsetYDp
    fun effectiveNotifScale(isAod: Boolean): Float = if (isAod) aodNotifScale else notifScale
    fun effectiveNotifRotation(isAod: Boolean): Float = if (isAod) aodNotifRotationDeg else notifRotationDeg

    /** Updates either Lock Screen notifications or independent AOD monochrome app notification icons. */
    fun updateNotifForMode(
        isAod: Boolean,
        nx: Float? = null,
        ny: Float? = null,
        sc: Float? = null,
        rot: Float? = null,
    ): ClockTransformModel =
        if (isAod) {
            copy(
                aodNotifOffsetXDp = (nx ?: aodNotifOffsetXDp).coerceIn(-220f, 220f),
                aodNotifOffsetYDp = (ny ?: aodNotifOffsetYDp).coerceIn(-320f, 520f),
                aodNotifScale = (sc ?: aodNotifScale).coerceIn(0.60f, 2.0f),
                aodNotifRotationDeg = (rot ?: aodNotifRotationDeg).coerceIn(-35f, 35f),
            )
        } else {
            copy(
                notifOffsetXDp = (nx ?: notifOffsetXDp).coerceIn(-180f, 180f),
                notifOffsetYDp = (ny ?: notifOffsetYDp).coerceIn(-320f, 420f),
                notifScale = (sc ?: notifScale).coerceIn(0.65f, 1.35f),
                notifRotationDeg = (rot ?: notifRotationDeg).coerceIn(-15f, 15f),
            )
        }

    /** Updates either the Lock Screen date or independent AOD date (seeding AOD from Lock on first edit). */
    fun updateDateForMode(
        isAod: Boolean,
        dx: Float? = null,
        dy: Float? = null,
        sc: Float? = null,
        rot: Float? = null,
    ): ClockTransformModel =
        if (isAod) {
            val baseDx = if (aodCustomDate) aodDateOffsetXDp else dateOffsetXDp
            val baseDy = if (aodCustomDate) aodDateOffsetYDp else dateOffsetYDp
            val baseSc = if (aodCustomDate) aodDateScale else dateScale
            val baseRot = if (aodCustomDate) aodDateRotationDeg else dateRotationDeg
            copy(
                aodCustomDate = true,
                aodDateOffsetXDp = (dx ?: baseDx).coerceIn(-220f, 220f),
                aodDateOffsetYDp = (dy ?: baseDy).coerceIn(-280f, 520f),
                aodDateScale = (sc ?: baseSc).coerceIn(0.55f, 2.0f),
                aodDateRotationDeg = (rot ?: baseRot).coerceIn(-35f, 35f),
            )
        } else {
            copy(
                dateOffsetXDp = (dx ?: dateOffsetXDp).coerceIn(-220f, 220f),
                dateOffsetYDp = (dy ?: dateOffsetYDp).coerceIn(-280f, 520f),
                dateScale = (sc ?: dateScale).coerceIn(0.55f, 2.0f),
                dateRotationDeg = (rot ?: dateRotationDeg).coerceIn(-35f, 35f),
            )
        }

    /** Updates either the Lock Screen clock or independent AOD clock (seeding AOD from Lock on first edit). */
    fun updateClockForMode(
        isAod: Boolean,
        ox: Float? = null,
        oy: Float? = null,
        sx: Float? = null,
        sy: Float? = null,
        rot: Float? = null,
    ): ClockTransformModel =
        if (isAod) {
            val baseOx = if (aodCustomClock) aodOffsetXDp else offsetXDp
            val baseOy = if (aodCustomClock) aodOffsetYDp else offsetYDp
            val baseSx = if (aodCustomClock) aodScaleX else scaleX
            val baseSy = if (aodCustomClock) aodScaleY else scaleY
            val baseRot = if (aodCustomClock) aodRotationDeg else rotationDeg
            copy(
                aodCustomClock = true,
                aodOffsetXDp = (ox ?: baseOx).coerceIn(-240f, 240f),
                aodOffsetYDp = (oy ?: baseOy).coerceIn(-420f, 600f),
                aodScaleX = (sx ?: baseSx).coerceIn(0.35f, 3.0f),
                aodScaleY = (sy ?: baseSy).coerceIn(0.35f, 4.6f),
                aodRotationDeg = (rot ?: baseRot).coerceIn(-180f, 180f),
            )
        } else {
            copy(
                offsetXDp = (ox ?: offsetXDp).coerceIn(-240f, 240f),
                offsetYDp = (oy ?: offsetYDp).coerceIn(-420f, 600f),
                scaleX = (sx ?: scaleX).coerceIn(0.35f, 3.0f),
                scaleY = (sy ?: scaleY).coerceIn(0.35f, 4.6f),
                rotationDeg = (rot ?: rotationDeg).coerceIn(-180f, 180f),
            )
        }

    fun groupFor(layerId: String): List<String>? = groups.firstOrNull { layerId in it }

    fun toggleGroupPair(a: String, b: String): ClockTransformModel {
        val existing = groups.firstOrNull { a in it && b in it }
        if (existing != null) {
            val next = groups.filterNot { it === existing }
            return copy(groups = next)
        }
        val cleaned = groups.map { it.filterNot { m -> m == a || m == b } }.filter { it.size >= 2 }
        return copy(groups = cleaned + listOf(listOf(a, b)))
    }

    fun toggleLayerInPrimaryGroup(layerId: String): ClockTransformModel {
        val primary = groups.firstOrNull()
        if (primary == null) {
            val partner = if (layerId == "clock") "date" else "clock"
            return copy(groups = listOf(listOf(partner, layerId)))
        }
        val updated =
            if (layerId in primary) primary.filterNot { it == layerId }
            else primary + layerId
        val rest = groups.drop(1).map { it.filterNot { m -> m == layerId } }.filter { it.size >= 2 }
        return copy(groups = if (updated.size >= 2) listOf(updated) + rest else rest)
    }

    fun ungroupLayer(layerId: String): ClockTransformModel {
        val next = groups.map { it.filterNot { m -> m == layerId } }.filter { it.size >= 2 }
        return copy(groups = next)
    }

    /** Creates one group from the chosen [layerIds] (2+ members), cleanly detaching them from prior groups. */
    fun groupLayers(layerIds: Collection<String>): ClockTransformModel {
        val unique = layerIds.distinct()
        if (unique.size < 2) return this
        val cleaned = groups.map { it.filterNot { m -> m in unique } }.filter { it.size >= 2 }
        return copy(groups = cleaned + listOf(unique))
    }

    /** Unlinks all [layerIds] from any group they belong to. */
    fun ungroupLayers(layerIds: Collection<String>): ClockTransformModel {
        val targetSet = layerIds.toSet()
        if (targetSet.isEmpty()) return this
        val next = groups.map { it.filterNot { m -> m in targetSet } }.filter { it.size >= 2 }
        return copy(groups = next)
    }

    /** Resets ONLY the specified component back to default without touching any other component! */
    fun resetTarget(
        target: LockEditableTarget,
        stickerId: String? = null,
        isAod: Boolean = false,
    ): ClockTransformModel = when (target) {
        LockEditableTarget.CLOCK ->
            if (isAod) {
                copy(
                    aodCustomClock = false,
                    aodOffsetXDp = 0f,
                    aodOffsetYDp = 0f,
                    aodScaleX = 1f,
                    aodScaleY = 1f,
                    aodRotationDeg = 0f,
                )
            } else {
                copy(
                    biasY = -1f,
                    offsetXDp = 0f,
                    offsetYDp = 0f,
                    scaleX = 1f,
                    scaleY = 1f,
                    rotationDeg = 0f,
                    effect = "solid",
                    resizeMode = "dynamic",
                    clockColor = 0,
                )
            }
        LockEditableTarget.DATE ->
            if (isAod) {
                copy(
                    aodCustomDate = false,
                    aodDateOffsetXDp = 0f,
                    aodDateOffsetYDp = 0f,
                    aodDateScale = 1f,
                    aodDateRotationDeg = 0f,
                    aodDateStyle = "same",
                )
            } else {
                copy(
                    dateOffsetXDp = 0f,
                    dateOffsetYDp = 0f,
                    dateScale = 1f,
                    dateRotationDeg = 0f,
                    dateStyle = "stock",
                    aodDateStyle = "same",
                    showAlarm = true,
                    dateColor = 0,
                )
            }
        LockEditableTarget.NOTIFS ->
            if (isAod) {
                copy(
                    aodNotifOffsetXDp = 0f,
                    aodNotifOffsetYDp = 0f,
                    aodNotifScale = 1f,
                    aodNotifRotationDeg = 0f,
                )
            } else {
                copy(
                    notifOffsetXDp = 0f,
                    notifOffsetYDp = 0f,
                    notifScale = 1f,
                    notifRotationDeg = 0f,
                )
            }
        LockEditableTarget.CHARGING ->
            copy(
                chargeOffsetXDp = 0f,
                chargeOffsetYDp = 0f,
                chargeScale = 1f,
                chargeRotationDeg = 0f,
                chargeColor = 0,
            )
        LockEditableTarget.SHORTCUT_START, LockEditableTarget.SHORTCUT_END ->
            copy(
                shortcutScale = 1f,
                shortcutOffsetYDp = 0f,
            )
        LockEditableTarget.UDFPS ->
            copy(udfpsScale = 1f, udfpsColor = 0)
        LockEditableTarget.STICKER ->
            if (stickerId != null) {
                updateSticker(stickerId) {
                    it.copy(
                        offsetXDp = 0f,
                        offsetYDp = 0f,
                        sizeDp = 148f,
                        scaleX = 1f,
                        scaleY = 1f,
                        rotationDeg = 0f,
                        opacity = 1f,
                        cornerDp = 0f,
                        showInLock = true,
                        showInAod = true,
                    )
                }
            } else this
    }

    fun effectiveBiasY(isBottomPlacement: Boolean): Float =
        if (biasY in 0f..1f) biasY else if (isBottomPlacement) 0.86f else 0.18f

    fun toJsonString(): String =
        JSONObject()
            .apply {
                if (biasY in 0f..1f) put("by", biasY.toDouble())
                put("ox", offsetXDp.toDouble())
                if (offsetYDp != 0f) put("oy", offsetYDp.toDouble())
                put("sx", scaleX.toDouble())
                put("sy", scaleY.toDouble())
                put("ef", effect)
                // Date (write both legacy dx/dy and canonical dox/doy for full backward compat)
                if (dateOffsetXDp != 0f) {
                    put("dx", dateOffsetXDp.toDouble())
                    put("dox", dateOffsetXDp.toDouble())
                }
                if (dateOffsetYDp != 0f) {
                    put("dy", dateOffsetYDp.toDouble())
                    put("doy", dateOffsetYDp.toDouble())
                }
                if (dateScale != 1f) put("dsc", dateScale.toDouble())
                if (dateRotationDeg != 0f) put("drot", dateRotationDeg.toDouble())
                // Notifications
                if (notifOffsetXDp != 0f) put("nox", notifOffsetXDp.toDouble())
                if (notifOffsetYDp != 0f) {
                    put("ny", notifOffsetYDp.toDouble())
                    put("noy", notifOffsetYDp.toDouble())
                }
                if (notifScale != 1f) put("nsc", notifScale.toDouble())
                if (notifRotationDeg != 0f) put("nrot", notifRotationDeg.toDouble())
                // Charging indication
                if (chargeOffsetXDp != 0f) put("cox", chargeOffsetXDp.toDouble())
                if (chargeOffsetYDp != 0f) put("coy", chargeOffsetYDp.toDouble())
                if (chargeScale != 1f) put("csc", chargeScale.toDouble())
                if (chargeRotationDeg != 0f) put("crot", chargeRotationDeg.toDouble())
                // Shortcuts & UDFPS
                if (shortcutScale != 1f) put("ssc", shortcutScale.toDouble())
                if (shortcutOffsetYDp != 0f) put("soy", shortcutOffsetYDp.toDouble())
                if (udfpsScale != 1f) put("usc", udfpsScale.toDouble())
                // Clock rotation, resize mode, date styles
                if (rotationDeg != 0f) put("rot", rotationDeg.toDouble())
                if (resizeMode != "dynamic") put("rm", resizeMode)
                if (dateStyle != "stock") put("ds", dateStyle)
                if (aodDateStyle != "same") put("ads", aodDateStyle)
                // Photoshop-style layer stack
                val normOrder = normalizeLayerOrder(layerOrder, stickerLayerIds())
                if (normOrder != DEFAULT_STUDIO_LAYER_ORDER || stickers.isNotEmpty()) {
                    put("z", JSONArray(normOrder))
                }
                if (hiddenLayers.isNotEmpty()) {
                    put("hid", JSONArray(hiddenLayers.toList()))
                }
                if (stickers.isNotEmpty()) {
                    val arr = JSONArray()
                    for (s in stickers) {
                        arr.put(
                            JSONObject().apply {
                                put("id", s.id)
                                put("u", s.uri)
                                if (s.offsetXDp != 0f) put("ox", s.offsetXDp.toDouble())
                                if (s.offsetYDp != 0f) put("oy", s.offsetYDp.toDouble())
                                if (s.sizeDp != 140f) put("sz", s.sizeDp.toDouble())
                                if (s.scaleX != 1f) put("sx", s.scaleX.toDouble())
                                if (s.scaleY != 1f) put("sy", s.scaleY.toDouble())
                                if (s.rotationDeg != 0f) put("rot", s.rotationDeg.toDouble())
                                if (s.opacity != 1f) put("op", s.opacity.toDouble())
                                if (s.cornerDp != 0f) put("cr", s.cornerDp.toDouble())
                                if (!s.showInLock) put("lk", false)
                                if (!s.showInAod) put("ad", false)
                            }
                        )
                    }
                    put("stks", arr)
                }
                if (!showAlarm) put("alm", false)
                if (aodCustomClock) {
                    put("act", true)
                    if (aodOffsetXDp != 0f) put("aox", aodOffsetXDp.toDouble())
                    if (aodOffsetYDp != 0f) put("aoy", aodOffsetYDp.toDouble())
                    if (aodScaleX != 1f) put("asx", aodScaleX.toDouble())
                    if (aodScaleY != 1f) put("asy", aodScaleY.toDouble())
                    if (aodRotationDeg != 0f) put("arot", aodRotationDeg.toDouble())
                }
                if (aodCustomDate) {
                    put("adt", true)
                    if (aodDateOffsetXDp != 0f) put("adox", aodDateOffsetXDp.toDouble())
                    if (aodDateOffsetYDp != 0f) put("adoy", aodDateOffsetYDp.toDouble())
                    if (aodDateScale != 1f) put("adsc", aodDateScale.toDouble())
                    if (aodDateRotationDeg != 0f) put("adrot", aodDateRotationDeg.toDouble())
                }
                if (aodNotifOffsetXDp != 0f) put("anox", aodNotifOffsetXDp.toDouble())
                if (aodNotifOffsetYDp != 0f) put("anoy", aodNotifOffsetYDp.toDouble())
                if (aodNotifScale != 1f) put("ansc", aodNotifScale.toDouble())
                if (aodNotifRotationDeg != 0f) put("anrot", aodNotifRotationDeg.toDouble())
                if (clockColor != 0) put("cc", clockColor)
                if (dateColor != 0) put("dc", dateColor)
                if (chargeColor != 0) put("chc", chargeColor)
                if (udfpsColor != 0) put("uc", udfpsColor)
                if (groups.isNotEmpty()) {
                    val gArr = JSONArray()
                    for (g in groups) {
                        if (g.size >= 2) gArr.put(JSONArray(g))
                    }
                    if (gArr.length() > 0) put("grps", gArr)
                }
            }
            .toString()

    companion object {
        val DEFAULT = ClockTransformModel()
        private val EFFECTS = setOf("solid", "blend", "overlap", "gradient", "glass")
        private val RESIZE_MODES = setOf("dynamic", "stretch")
        private val DATE_STYLES = setOf("stock", "full", "pill", "stacked", "slash", "mono")
        private val AOD_DATE_STYLES = setOf("same", "stock", "full", "pill", "stacked", "slash", "mono", "hidden")

        fun parse(raw: String?): ClockTransformModel {
            if (raw.isNullOrBlank()) return DEFAULT
            return try {
                val j = JSONObject(raw)
                val by =
                    if (j.has("by")) j.optDouble("by", -1.0).toFloat().coerceIn(0f, 1f) else -1f
                val ox = j.optDouble("ox", 0.0).toFloat().coerceIn(-240f, 240f)
                val oy = j.optDouble("oy", 0.0).toFloat().coerceIn(-420f, 600f)
                val sx = j.optDouble("sx", 1.0).toFloat().coerceIn(0.35f, 3.0f)
                val sy = j.optDouble("sy", 1.0).toFloat().coerceIn(0.35f, 4.6f)
                val ef = j.optString("ef", "solid").takeIf { it in EFFECTS } ?: "solid"

                val dx = (if (j.has("dox")) j.optDouble("dox", 0.0) else j.optDouble("dx", 0.0))
                    .toFloat().coerceIn(-180f, 180f)
                val dy = (if (j.has("doy")) j.optDouble("doy", 0.0) else j.optDouble("dy", 0.0))
                    .toFloat().coerceIn(-280f, 420f)
                val dsc = j.optDouble("dsc", 1.0).toFloat().coerceIn(0.55f, 2.0f)
                val drot = j.optDouble("drot", 0.0).toFloat().coerceIn(-35f, 35f)

                val nox = j.optDouble("nox", 0.0).toFloat().coerceIn(-140f, 140f)
                val ny = (if (j.has("noy")) j.optDouble("noy", 0.0) else j.optDouble("ny", 0.0))
                    .toFloat().coerceIn(-240f, 380f)
                val nsc = j.optDouble("nsc", 1.0).toFloat().coerceIn(0.65f, 1.35f)
                val nrot = j.optDouble("nrot", 0.0).toFloat().coerceIn(-15f, 15f)

                val cox = j.optDouble("cox", 0.0).toFloat().coerceIn(-160f, 160f)
                val coy = j.optDouble("coy", 0.0).toFloat().coerceIn(-320f, 120f)
                val csc = j.optDouble("csc", 1.0).toFloat().coerceIn(0.65f, 1.6f)
                val crot = j.optDouble("crot", 0.0).toFloat().coerceIn(-20f, 20f)

                val ssc = j.optDouble("ssc", 1.0).toFloat().coerceIn(0.7f, 1.4f)
                val soy = j.optDouble("soy", 0.0).toFloat().coerceIn(-120f, 40f)
                val usc = j.optDouble("usc", 1.0).toFloat().coerceIn(0.75f, 1.35f)

                val rot = j.optDouble("rot", 0.0).toFloat().coerceIn(-180f, 180f)
                val rm = j.optString("rm", "dynamic").takeIf { it in RESIZE_MODES } ?: "dynamic"
                val ds = j.optString("ds", "stock").takeIf { it in DATE_STYLES } ?: "stock"
                val ads = j.optString("ads", "same").takeIf { it in AOD_DATE_STYLES } ?: "same"

                val stickers = mutableListOf<LockStickerModel>()
                j.optJSONArray("stks")?.let { arr ->
                    for (i in 0 until arr.length().coerceAtMost(12)) {
                        val o = arr.optJSONObject(i) ?: continue
                        val sid = o.optString("id", "").trim()
                        val suri = o.optString("u", "").trim()
                        if (sid.isEmpty() || suri.isEmpty()) continue
                        stickers.add(
                            LockStickerModel(
                                id = sid,
                                uri = suri,
                                offsetXDp = o.optDouble("ox", 0.0).toFloat().coerceIn(-240f, 240f),
                                offsetYDp = o.optDouble("oy", 0.0).toFloat().coerceIn(-460f, 460f),
                                sizeDp = o.optDouble("sz", 140.0).toFloat().coerceIn(48f, 360f),
                                scaleX = o.optDouble("sx", 1.0).toFloat().coerceIn(0.30f, 3.0f),
                                scaleY = o.optDouble("sy", 1.0).toFloat().coerceIn(0.30f, 3.0f),
                                rotationDeg = o.optDouble("rot", 0.0).toFloat().coerceIn(-180f, 180f),
                                opacity = o.optDouble("op", 1.0).toFloat().coerceIn(0.10f, 1.0f),
                                cornerDp = o.optDouble("cr", 0.0).toFloat().coerceIn(0f, 999f),
                                showInLock = o.optBoolean("lk", true),
                                showInAod = o.optBoolean("ad", true),
                            )
                        )
                    }
                }
                val stickerIds = stickers.map { it.layerId }

                val zList = mutableListOf<String>()
                j.optJSONArray("z")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        arr.optString(i)?.takeIf { it.isNotBlank() }?.let { zList.add(it) }
                    }
                }
                val hidSet = mutableSetOf<String>()
                j.optJSONArray("hid")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        arr.optString(i)?.takeIf { it.isNotBlank() }?.let { hidSet.add(it) }
                    }
                }

                val showAlarm = j.optBoolean("alm", true)
                val aodCustomClock = j.optBoolean("act", false)
                val aox = j.optDouble("aox", 0.0).toFloat().coerceIn(-240f, 240f)
                val aoy = j.optDouble("aoy", 0.0).toFloat().coerceIn(-420f, 600f)
                val asx = j.optDouble("asx", 1.0).toFloat().coerceIn(0.35f, 3.0f)
                val asy = j.optDouble("asy", 1.0).toFloat().coerceIn(0.35f, 4.6f)
                val arot = j.optDouble("arot", 0.0).toFloat().coerceIn(-180f, 180f)
                val aodCustomDate = j.optBoolean("adt", false)
                val adox = j.optDouble("adox", 0.0).toFloat().coerceIn(-220f, 220f)
                val adoy = j.optDouble("adoy", 0.0).toFloat().coerceIn(-280f, 520f)
                val adsc = j.optDouble("adsc", 1.0).toFloat().coerceIn(0.55f, 2.0f)
                val adrot = j.optDouble("adrot", 0.0).toFloat().coerceIn(-35f, 35f)
                val anox = j.optDouble("anox", 0.0).toFloat().coerceIn(-220f, 220f)
                val anoy = j.optDouble("anoy", 0.0).toFloat().coerceIn(-320f, 520f)
                val ansc = j.optDouble("ansc", 1.0).toFloat().coerceIn(0.60f, 2.0f)
                val anrot = j.optDouble("anrot", 0.0).toFloat().coerceIn(-35f, 35f)
                val clockColor = j.optInt("cc", 0)
                val dateColor = j.optInt("dc", 0)
                val chargeColor = j.optInt("chc", 0)
                val udfpsColor = j.optInt("uc", 0)
                val validGroupMembers = DEFAULT_STUDIO_LAYER_ORDER.toSet() + stickerIds.toSet()
                val groups = buildList<List<String>> {
                    j.optJSONArray("grps")?.let { gArr ->
                        for (i in 0 until gArr.length().coerceAtMost(8)) {
                            val sub = gArr.optJSONArray(i) ?: continue
                            val members = mutableListOf<String>()
                            for (k in 0 until sub.length()) {
                                val id = sub.optString(k, "").trim()
                                if (id in validGroupMembers && id !in members) members.add(id)
                            }
                            if (members.size >= 2) add(members)
                        }
                    }
                }

                ClockTransformModel(
                    biasY = by,
                    offsetXDp = ox,
                    offsetYDp = oy,
                    scaleX = sx,
                    scaleY = sy,
                    effect = ef,
                    dateOffsetXDp = dx,
                    dateOffsetYDp = dy,
                    dateScale = dsc,
                    dateRotationDeg = drot,
                    notifOffsetXDp = nox,
                    notifOffsetYDp = ny,
                    notifScale = nsc,
                    notifRotationDeg = nrot,
                    chargeOffsetXDp = cox,
                    chargeOffsetYDp = coy,
                    chargeScale = csc,
                    chargeRotationDeg = crot,
                    shortcutScale = ssc,
                    shortcutOffsetYDp = soy,
                    udfpsScale = usc,
                    rotationDeg = rot,
                    resizeMode = rm,
                    dateStyle = ds,
                    aodDateStyle = ads,
                    layerOrder = normalizeLayerOrder(zList, stickerIds),
                    hiddenLayers = hidSet,
                    stickers = stickers,
                    showAlarm = showAlarm,
                    aodCustomClock = aodCustomClock,
                    aodOffsetXDp = aox,
                    aodOffsetYDp = aoy,
                    aodScaleX = asx,
                    aodScaleY = asy,
                    aodRotationDeg = arot,
                    aodCustomDate = aodCustomDate,
                    aodDateOffsetXDp = adox,
                    aodDateOffsetYDp = adoy,
                    aodDateScale = adsc,
                    aodDateRotationDeg = adrot,
                    aodNotifOffsetXDp = anox,
                    aodNotifOffsetYDp = anoy,
                    aodNotifScale = ansc,
                    aodNotifRotationDeg = anrot,
                    clockColor = clockColor,
                    dateColor = dateColor,
                    chargeColor = chargeColor,
                    udfpsColor = udfpsColor,
                    groups = groups,
                )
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
    CHARGING,
    UDFPS,
    SHORTCUT_START,
    SHORTCUT_END,
    STICKER,
}

fun LockEditableTarget.toLayerId(stickerId: String? = null): String = when (this) {
    LockEditableTarget.CLOCK -> "clock"
    LockEditableTarget.DATE -> "date"
    LockEditableTarget.NOTIFS -> "notifications"
    LockEditableTarget.CHARGING -> "charging"
    LockEditableTarget.UDFPS -> "udfps"
    LockEditableTarget.SHORTCUT_START, LockEditableTarget.SHORTCUT_END -> "shortcuts"
    LockEditableTarget.STICKER -> if (stickerId != null) "sticker:$stickerId" else "sticker"
}

fun layerIdToTarget(layerId: String): LockEditableTarget? = when {
    layerId.startsWith("sticker:") -> LockEditableTarget.STICKER
    layerId == "clock" -> LockEditableTarget.CLOCK
    layerId == "date" -> LockEditableTarget.DATE
    layerId == "notifications" -> LockEditableTarget.NOTIFS
    layerId == "charging" -> LockEditableTarget.CHARGING
    layerId == "udfps" -> LockEditableTarget.UDFPS
    layerId == "shortcuts" -> LockEditableTarget.SHORTCUT_START
    else -> null
}

private enum class HandleMode {
    NONE,
    MOVE,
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
private val LockedAmber = Color(0xFFF59E0B)

/**
 * 1:1 Direct-Manipulation Overlay for Lock Screen & AOD Studio:
 * - Uniform canvas coordinate mapping matching `KeyguardPreviewRenderer` & `LockPreview`
 * - Zero-lag optimistic box preview during active drag / resize / rotate
 * - Unrestricted upward & 2D dragging for Clock, Date, Messages, Charging, and Shortcuts
 * - Corner Resize + Rotate handles on Clock, Date, Messages, Charging, Shortcuts, and UDFPS (scale)
 * - Honors `lockedLayers` & `hiddenLayers` from the Photoshop-style `StudioLayersSheet`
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
    reportedNotifBoundsPx: AndroidRect? = null,
    reportedChargingBoundsPx: AndroidRect? = null,
    reportedUdfpsBoundsPx: AndroidRect? = null,
    reportedStartShortcutPx: AndroidRect? = null,
    reportedEndShortcutPx: AndroidRect? = null,
    reportedStickerBoundsPx: Map<String, AndroidRect> = emptyMap(),
    selectedStickerId: String? = null,
    onSelectSticker: (String?) -> Unit = {},
    isAodPreview: Boolean = false,
    lockedLayers: Set<String> = emptySet(),
    onTapTarget: ((LockEditableTarget?) -> Unit)? = null,
    multiSelectedLayers: Set<String> = emptySet(),
    onToggleMultiSelectLayer: ((String) -> Unit)? = null,
    onClearMultiSelect: (() -> Unit)? = null,
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val latestTransform by rememberUpdatedState(transform)
    val latestTarget by rememberUpdatedState(activeTarget)
    val latestStickerId by rememberUpdatedState(selectedStickerId)
    val latestBottom by rememberUpdatedState(isBottomPlacement)
    val latestShowNotifs by rememberUpdatedState(showNotifications)
    val latestAod by rememberUpdatedState(isAodPreview)
    val latestLocked by rememberUpdatedState(lockedLayers)
    val latestOnTap by rememberUpdatedState(onTapTarget)
    val latestOnSelectSticker by rememberUpdatedState(onSelectSticker)
    val latestMultiSelected by rememberUpdatedState(multiSelectedLayers)
    val latestOnToggleMultiSelect by rememberUpdatedState(onToggleMultiSelectLayer)
    val latestOnClearMultiSelect by rememberUpdatedState(onClearMultiSelect)

    var activeHandle by remember { mutableStateOf(HandleMode.NONE) }
    var dragTarget by remember { mutableStateOf<LockEditableTarget?>(null) }
    var dragStickerId by remember { mutableStateOf<String?>(null) }
    var working by remember { mutableStateOf<ClockTransformModel?>(null) }
    var dragStartTransform by remember { mutableStateOf<ClockTransformModel?>(null) }
    var dragStartBaseRect by remember { mutableStateOf<Rect?>(null) }
    var snappedCenterX by remember { mutableStateOf(false) }
    var snappedAngle by remember { mutableStateOf<Float?>(null) }

    val current = working ?: transform

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val canvasW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val canvasH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        // Uniform scale matching KeyguardSurface (`scale = maxWidth / displaySize.width`, pivot 0,0)
        val dispW = displaySize.width.toFloat().coerceAtLeast(1f)
        val dispH = displaySize.height.toFloat().coerceAtLeast(1f)
        val uniformScale = min(canvasW / dispW, canvasH / dispH)
        val offsetOriginX = (canvasW - dispW * uniformScale) * 0.5f
        val offsetOriginY = (canvasH - dispH * uniformScale) * 0.5f

        val dpPx = with(density) { 1.dp.toPx() }
        val padPx = with(density) { 8.dp.toPx() }
        val topHudClearancePx = with(density) { 96.dp.toPx() }

        // Preserve exact display-mapped geometry without edge clamping so rotated/off-center boxes
        // keep their true center pivot and size instead of squishing or shifting inward.
        fun mapDisplayRect(r: AndroidRect, pad: Float): Rect = Rect(
            left = offsetOriginX + r.left * uniformScale - pad,
            top = offsetOriginY + r.top * uniformScale - pad,
            right = offsetOriginX + r.right * uniformScale + pad,
            bottom = offsetOriginY + r.bottom * uniformScale + pad,
        )

        // Apply live optimistic delta strictly against the FROZEN `dragStartBaseRect` captured on drag start!
        // Never stack optimistic deltas on top of live-updating `reportedBoundsPx` (which caused 2x shift/scale blow-up).
        fun optimisticRect(liveReported: Rect, target: LockEditableTarget): Rect {
            val w = working ?: return liveReported
            val s = dragStartTransform ?: return liveReported
            val base = dragStartBaseRect ?: return liveReported
            if (dragTarget != target) return liveReported
            val (dxDp, dyDp, sxRatio, syRatio) = when (target) {
                LockEditableTarget.CLOCK -> Quad(
                    w.effectiveClockOffsetX(latestAod) - s.effectiveClockOffsetX(latestAod),
                    w.effectiveClockOffsetY(latestAod) - s.effectiveClockOffsetY(latestAod),
                    w.effectiveClockScaleX(latestAod) / s.effectiveClockScaleX(latestAod).coerceAtLeast(0.1f),
                    w.effectiveClockScaleY(latestAod) / s.effectiveClockScaleY(latestAod).coerceAtLeast(0.1f),
                )
                LockEditableTarget.DATE -> Quad(
                    w.effectiveDateOffsetX(latestAod) - s.effectiveDateOffsetX(latestAod),
                    w.effectiveDateOffsetY(latestAod) - s.effectiveDateOffsetY(latestAod),
                    w.effectiveDateScale(latestAod) / s.effectiveDateScale(latestAod).coerceAtLeast(0.1f),
                    w.effectiveDateScale(latestAod) / s.effectiveDateScale(latestAod).coerceAtLeast(0.1f),
                )
                LockEditableTarget.NOTIFS -> Quad(
                    w.effectiveNotifOffsetX(latestAod) - s.effectiveNotifOffsetX(latestAod),
                    w.effectiveNotifOffsetY(latestAod) - s.effectiveNotifOffsetY(latestAod),
                    w.effectiveNotifScale(latestAod) / s.effectiveNotifScale(latestAod).coerceAtLeast(0.1f),
                    w.effectiveNotifScale(latestAod) / s.effectiveNotifScale(latestAod).coerceAtLeast(0.1f),
                )
                LockEditableTarget.CHARGING -> Quad(
                    w.chargeOffsetXDp - s.chargeOffsetXDp,
                    w.chargeOffsetYDp - s.chargeOffsetYDp,
                    w.chargeScale / s.chargeScale.coerceAtLeast(0.1f),
                    w.chargeScale / s.chargeScale.coerceAtLeast(0.1f),
                )
                LockEditableTarget.SHORTCUT_START, LockEditableTarget.SHORTCUT_END -> Quad(
                    0f,
                    w.shortcutOffsetYDp - s.shortcutOffsetYDp,
                    w.shortcutScale / s.shortcutScale.coerceAtLeast(0.1f),
                    w.shortcutScale / s.shortcutScale.coerceAtLeast(0.1f),
                )
                LockEditableTarget.UDFPS -> Quad(
                    0f,
                    0f,
                    w.udfpsScale / s.udfpsScale.coerceAtLeast(0.1f),
                    w.udfpsScale / s.udfpsScale.coerceAtLeast(0.1f),
                )
                LockEditableTarget.STICKER -> {
                    val sid = dragStickerId ?: return liveReported
                    val ws = w.stickers.firstOrNull { it.id == sid } ?: return liveReported
                    val ss = s.stickers.firstOrNull { it.id == sid } ?: return liveReported
                    Quad(
                        ws.offsetXDp - ss.offsetXDp,
                        ws.offsetYDp - ss.offsetYDp,
                        ws.scaleX / ss.scaleX.coerceAtLeast(0.1f),
                        ws.scaleY / ss.scaleY.coerceAtLeast(0.1f),
                    )
                }
            }
            val cx = base.center.x + dxDp * dpPx * uniformScale
            val cy = base.center.y + dyDp * dpPx * uniformScale
            val hw = (base.width * 0.5f * sxRatio).coerceAtLeast(18f * dpPx)
            val hh = (base.height * 0.5f * syRatio).coerceAtLeast(16f * dpPx)
            return Rect(cx - hw, cy - hh, cx + hw, cy + hh)
        }

        // 1. Clock bounding rect
        val rawClockRect: Rect =
            if (reportedClockBoundsPx != null && !reportedClockBoundsPx.isEmpty) {
                mapDisplayRect(reportedClockBoundsPx, padPx)
            } else {
                val baseW = with(density) { 216.dp.toPx() } * current.scaleX
                val baseH = with(density) { 104.dp.toPx() } * current.scaleY
                val topMin = canvasH * 0.11f
                val topMax = (canvasH * 0.72f - baseH).coerceAtLeast(topMin + 24f)
                val bias = current.effectiveBiasY(latestBottom)
                val cx = canvasW / 2f + current.offsetXDp * dpPx
                val top = topMin + (topMax - topMin) * bias + current.offsetYDp * dpPx
                Rect(
                    left = (cx - baseW / 2f).coerceIn(8f, (canvasW - 48f).coerceAtLeast(8f)),
                    top = top.coerceIn(8f, (canvasH - 48f).coerceAtLeast(8f)),
                    right = (cx + baseW / 2f).coerceIn(56f, canvasW - 8f),
                    bottom = (top + baseH).coerceIn(56f, canvasH - 8f),
                )
            }
        val clockRect = optimisticRect(rawClockRect, LockEditableTarget.CLOCK)

        // 2. Date / Calendar bounding rect (tight visual bounds from SystemUI)
        val rawDateRect: Rect =
            if (reportedDateBoundsPx != null && !reportedDateBoundsPx.isEmpty) {
                mapDisplayRect(reportedDateBoundsPx, 6f * dpPx)
            } else {
                val dateTop = (clockRect.bottom + 14f * dpPx + current.dateOffsetYDp * dpPx)
                    .coerceIn(topHudClearancePx, canvasH - 180f * dpPx)
                val dateLeft = (24f * dpPx + current.dateOffsetXDp * dpPx).coerceIn(8f, canvasW - 140f * dpPx)
                val w = 148f * dpPx * current.dateScale
                val h = 34f * dpPx * current.dateScale
                Rect(dateLeft, dateTop, (dateLeft + w).coerceAtMost(canvasW - 8f), dateTop + h)
            }
        val dateRect = optimisticRect(rawDateRect, LockEditableTarget.DATE)

        // 3. Notifications / Messages (Lock Screen) OR Monochrome App Icons (AOD) bounding rect
        val rawNotifRect: Rect =
            if (reportedNotifBoundsPx != null && !reportedNotifBoundsPx.isEmpty) {
                mapDisplayRect(reportedNotifBoundsPx, 6f * dpPx)
            } else if (latestAod) {
                val w = 96f * dpPx * current.aodNotifScale
                val h = 28f * dpPx * current.aodNotifScale
                val cx = canvasW * 0.5f + current.aodNotifOffsetXDp * dpPx * uniformScale
                val top = (232f * dpPx + current.aodNotifOffsetYDp * dpPx * uniformScale)
                    .coerceIn(topHudClearancePx, canvasH - 180f * dpPx)
                Rect(cx - w * 0.5f, top, cx + w * 0.5f, top + h)
            } else {
                val notifTopBase =
                    notificationTopPx?.let { offsetOriginY + it * uniformScale } ?: (dateRect.bottom + 14f * dpPx)
                val notifCenterX = canvasW * 0.5f + current.notifOffsetXDp * dpPx * uniformScale
                val notifW = (canvasW - 28f * dpPx) * current.notifScale
                val notifH = 128f * dpPx * current.notifScale
                val notifTop = (notifTopBase + current.notifOffsetYDp * dpPx * uniformScale)
                    .coerceIn(topHudClearancePx, canvasH - 180f * dpPx)
                Rect(
                    left = notifCenterX - notifW * 0.5f,
                    top = notifTop,
                    right = notifCenterX + notifW * 0.5f,
                    bottom = notifTop + notifH,
                )
            }
        val notifRect = optimisticRect(rawNotifRect, LockEditableTarget.NOTIFS)

        // 4. Charging Indication bounding rect
        val rawChargingRect: Rect =
            if (reportedChargingBoundsPx != null && !reportedChargingBoundsPx.isEmpty) {
                mapDisplayRect(reportedChargingBoundsPx, 6f * dpPx)
            } else {
                val cx = canvasW * 0.5f + current.chargeOffsetXDp * dpPx
                val cy = canvasH - 142f * dpPx + current.chargeOffsetYDp * dpPx
                val hw = 78f * dpPx * current.chargeScale
                val hh = 18f * dpPx * current.chargeScale
                Rect(cx - hw, cy - hh, cx + hw, cy + hh)
            }
        val chargingRect = optimisticRect(rawChargingRect, LockEditableTarget.CHARGING)

        // 5. UDFPS Fingerprint Sensor target rect
        val rawUdfpsRect: Rect =
            if (reportedUdfpsBoundsPx != null && !reportedUdfpsBoundsPx.isEmpty) {
                mapDisplayRect(reportedUdfpsBoundsPx, 6f * dpPx)
            } else {
                val half = 41f * dpPx * current.udfpsScale
                val cy = canvasH - (50f + 35f) * dpPx
                Rect(canvasW / 2f - half, cy - half, canvasW / 2f + half, cy + half)
            }
        val udfpsRect = optimisticRect(rawUdfpsRect, LockEditableTarget.UDFPS)

        // 6. Left & Right Lock Screen Shortcuts
        val rawStartRect: Rect =
            if (reportedStartShortcutPx != null && !reportedStartShortcutPx.isEmpty) {
                mapDisplayRect(reportedStartShortcutPx, 8f * dpPx)
            } else {
                Rect(18f * dpPx, canvasH - 108f * dpPx, 74f * dpPx, canvasH - 52f * dpPx)
            }
        val startShortcutRect = optimisticRect(rawStartRect, LockEditableTarget.SHORTCUT_START)

        val rawEndRect: Rect =
            if (reportedEndShortcutPx != null && !reportedEndShortcutPx.isEmpty) {
                mapDisplayRect(reportedEndShortcutPx, 8f * dpPx)
            } else {
                Rect(canvasW - 74f * dpPx, canvasH - 108f * dpPx, canvasW - 18f * dpPx, canvasH - 52f * dpPx)
            }
        val endShortcutRect = optimisticRect(rawEndRect, LockEditableTarget.SHORTCUT_END)

        // 7. Multi-Photo Stickers bounding rects (exact SystemUI bounds or deterministic fallback)
        val stickerRects: Map<String, Rect> = current.stickers.associate { s ->
            val reported = reportedStickerBoundsPx[s.layerId]
            val raw =
                if (reported != null && !reported.isEmpty) {
                    mapDisplayRect(reported, 6f * dpPx)
                } else {
                    val cx = canvasW * 0.5f + s.offsetXDp * dpPx * uniformScale
                    val cy = canvasH * 0.5f + s.offsetYDp * dpPx * uniformScale
                    val hw = s.sizeDp * 0.5f * s.scaleX * dpPx * uniformScale
                    val hh = s.sizeDp * 0.5f * s.scaleY * dpPx * uniformScale
                    Rect(cx - hw, cy - hh, cx + hw, cy + hh)
                }
            val rect =
                if (dragTarget == LockEditableTarget.STICKER && dragStickerId == s.id) {
                    optimisticRect(raw, LockEditableTarget.STICKER)
                } else {
                    raw
                }
            s.id to rect
        }

        fun rectFor(target: LockEditableTarget?, stickerId: String? = selectedStickerId): Rect? = when (target) {
            LockEditableTarget.CLOCK -> clockRect
            LockEditableTarget.DATE -> dateRect
            LockEditableTarget.NOTIFS -> if (latestShowNotifs) notifRect else null
            LockEditableTarget.CHARGING -> chargingRect
            LockEditableTarget.UDFPS -> udfpsRect
            LockEditableTarget.SHORTCUT_START -> startShortcutRect
            LockEditableTarget.SHORTCUT_END -> endShortcutRect
            LockEditableTarget.STICKER -> stickerId?.let { stickerRects[it] }
            null -> null
        }

        fun rotationFor(
            target: LockEditableTarget?,
            t: ClockTransformModel,
            stickerId: String? = selectedStickerId,
        ): Float = when (target) {
            LockEditableTarget.CLOCK -> t.effectiveClockRotation(latestAod)
            LockEditableTarget.DATE -> t.effectiveDateRotation(latestAod)
            LockEditableTarget.NOTIFS -> t.effectiveNotifRotation(latestAod)
            LockEditableTarget.CHARGING -> t.chargeRotationDeg
            LockEditableTarget.STICKER -> t.stickers.firstOrNull { it.id == stickerId }?.rotationDeg ?: 0f
            else -> 0f
        }

        fun supportsRotate(target: LockEditableTarget?): Boolean =
            target == LockEditableTarget.CLOCK ||
                target == LockEditableTarget.DATE ||
                target == LockEditableTarget.NOTIFS ||
                target == LockEditableTarget.CHARGING ||
                target == LockEditableTarget.STICKER

        fun supportsEdgeStretch(target: LockEditableTarget?): Boolean =
            target == LockEditableTarget.CLOCK || target == LockEditableTarget.STICKER

        fun rotateHandleFor(r: Rect): Pair<Offset, Boolean> {
            val above = r.top - 34f * dpPx >= topHudClearancePx
            val y = if (above) r.top - 26f * dpPx else (r.bottom + 26f * dpPx).coerceAtMost(canvasH - 86f * dpPx)
            return Offset(r.center.x, y) to above
        }

        val latestClockRect by rememberUpdatedState(clockRect)
        val latestDateRect by rememberUpdatedState(dateRect)
        val latestNotifRect by rememberUpdatedState(notifRect)
        val latestChargingRect by rememberUpdatedState(chargingRect)
        val latestUdfpsRect by rememberUpdatedState(udfpsRect)
        val latestStartRect by rememberUpdatedState(startShortcutRect)
        val latestEndRect by rememberUpdatedState(endShortcutRect)
        val latestStickerRects by rememberUpdatedState(stickerRects)

        fun rectOfCurrent(target: LockEditableTarget, stickerId: String? = latestStickerId): Rect? = when (target) {
            LockEditableTarget.CLOCK -> latestClockRect
            LockEditableTarget.DATE -> latestDateRect
            LockEditableTarget.NOTIFS -> latestNotifRect
            LockEditableTarget.CHARGING -> latestChargingRect
            LockEditableTarget.UDFPS -> latestUdfpsRect
            LockEditableTarget.SHORTCUT_START -> latestStartRect
            LockEditableTarget.SHORTCUT_END -> latestEndRect
            LockEditableTarget.STICKER -> stickerId?.let { latestStickerRects[it] }
        }

        /** Rotates [pt] by `-deg` around [pivot] into the box's unrotated local frame for exact hit-testing. */
        fun unrotatePoint(pt: Offset, pivot: Offset, deg: Float): Offset {
            if (abs(deg) < 0.1f) return pt
            val rad = (-deg * PI / 180.0)
            val c = cos(rad).toFloat()
            val s = sin(rad).toFloat()
            val dx = pt.x - pivot.x
            val dy = pt.y - pivot.y
            return Offset(pivot.x + dx * c - dy * s, pivot.y + dx * s + dy * c)
        }

        /**
         * Smart hit-test: returns `(target, handleMode, stickerId)`.
         * 1. Check handles of the CURRENTLY selected target FIRST in its inverse-rotated local frame!
         * 2. Adaptive handle hit radius prevents handles from swallowing compact bodies!
         * 3. Check element & sticker bodies in Front -> Back Photoshop `layerOrder`!
         */
        fun hitTest(pt: Offset, includeHandles: Boolean = true): Triple<LockEditableTarget?, HandleMode, String?> {
            val sel = latestTarget
            val selSid = latestStickerId
            if (includeHandles && sel != null && sel.toLayerId(selSid) !in latestTransform.hiddenLayers) {
                val r = rectOfCurrent(sel, selSid)
                if (r != null) {
                    val localPt = unrotatePoint(pt, r.center, rotationFor(sel, latestTransform, selSid))
                    val adaptiveR = min(24f * dpPx, (r.minDimension * 0.30f).coerceAtLeast(13f * dpPx))
                    if (supportsRotate(sel)) {
                        val (rotCenter, _) = rotateHandleFor(r)
                        if (hypot(localPt.x - rotCenter.x, localPt.y - rotCenter.y) <= 24f * dpPx) {
                            return Triple(sel, HandleMode.ROTATE, selSid)
                        }
                    }
                    val corners = listOf(
                        HandleMode.NW to r.topLeft,
                        HandleMode.NE to r.topRight,
                        HandleMode.SW to r.bottomLeft,
                        HandleMode.SE to r.bottomRight,
                    )
                    val edges = if (supportsEdgeStretch(sel)) {
                        listOf(
                            HandleMode.NORTH to Offset(r.center.x, r.top),
                            HandleMode.SOUTH to Offset(r.center.x, r.bottom),
                            HandleMode.WEST to Offset(r.left, r.center.y),
                            HandleMode.EAST to Offset(r.right, r.center.y),
                        )
                    } else emptyList()

                    val nearest = (corners + edges).minByOrNull { (_, p) -> hypot(localPt.x - p.x, localPt.y - p.y) }
                    if (nearest != null && hypot(localPt.x - nearest.second.x, localPt.y - nearest.second.y) <= adaptiveR) {
                        return Triple(sel, nearest.first, selSid)
                    }
                    // NEVER short-circuit body hits on a back layer before checking front layers!
                    // Front -> Back Photoshop layerOrder below picks the topmost visible element cleanly.
                }
            }

            // Pick topmost visible element/sticker in Photoshop Front -> Back order!
            val orderedCandidates = buildList<Pair<LockEditableTarget, String?>> {
                for (layerId in normalizeLayerOrder(latestTransform.layerOrder, latestTransform.stickerLayerIds())) {
                    if (layerId in latestTransform.hiddenLayers) continue
                    when {
                        layerId.startsWith("sticker:") -> {
                            val sid = layerId.removePrefix("sticker:")
                            val stk = latestTransform.stickers.firstOrNull { it.id == sid }
                            val visibleInMode = stk != null && (if (latestAod) stk.showInAod else stk.showInLock)
                            if (visibleInMode) add(LockEditableTarget.STICKER to sid)
                        }
                        layerId == "udfps" -> add(LockEditableTarget.UDFPS to null)
                        layerId == "shortcuts" && !latestAod -> {
                            add(LockEditableTarget.SHORTCUT_START to null)
                            add(LockEditableTarget.SHORTCUT_END to null)
                        }
                        layerId == "charging" -> add(LockEditableTarget.CHARGING to null)
                        layerId == "notifications" -> if (latestShowNotifs) add(LockEditableTarget.NOTIFS to null)
                        layerId == "date" -> add(LockEditableTarget.DATE to null)
                        layerId == "clock" -> add(LockEditableTarget.CLOCK to null)
                    }
                }
            }

            for ((tgt, sid) in orderedCandidates) {
                val r = rectOfCurrent(tgt, sid) ?: continue
                val localPt = unrotatePoint(pt, r.center, rotationFor(tgt, latestTransform, sid))
                val pad =
                    when {
                        tgt == LockEditableTarget.NOTIFS && latestAod -> 12f * dpPx
                        tgt == LockEditableTarget.DATE || tgt == LockEditableTarget.CHARGING -> 10f * dpPx
                        else -> 6f * dpPx
                    }
                if (r.inflate(pad).contains(localPt)) {
                    return Triple(tgt, HandleMode.MOVE, sid)
                }
            }
            return Triple(null, HandleMode.NONE, null)
        }

        fun isGroupableTarget(t: LockEditableTarget?): Boolean =
            t == LockEditableTarget.CLOCK ||
                t == LockEditableTarget.DATE ||
                t == LockEditableTarget.NOTIFS ||
                t == LockEditableTarget.CHARGING ||
                t == LockEditableTarget.STICKER

        val gestureMod =
            Modifier.fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(
                        onLongPress = { pos ->
                            val (tapped, _, sid) = hitTest(pos, includeHandles = false)
                            if (tapped != null && isGroupableTarget(tapped) && latestOnToggleMultiSelect != null) {
                                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                latestOnSelectSticker(if (tapped == LockEditableTarget.STICKER) sid else null)
                                onSelectTarget(tapped)
                                latestOnToggleMultiSelect?.invoke(tapped.toLayerId(sid))
                            }
                        },
                        onTap = { pos ->
                            val (tapped, _, sid) = hitTest(pos, includeHandles = false)
                            if (latestMultiSelected.isNotEmpty() && latestOnToggleMultiSelect != null) {
                                if (tapped != null && isGroupableTarget(tapped)) {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    latestOnSelectSticker(if (tapped == LockEditableTarget.STICKER) sid else null)
                                    onSelectTarget(tapped)
                                    latestOnToggleMultiSelect?.invoke(tapped.toLayerId(sid))
                                } else {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    latestOnClearMultiSelect?.invoke()
                                }
                            } else {
                                if (tapped != null) {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                }
                                latestOnSelectSticker(if (tapped == LockEditableTarget.STICKER) sid else null)
                                onSelectTarget(tapped)
                                latestOnTap?.invoke(tapped)
                            }
                        },
                    )
                }
                .pointerInput(canvasW, canvasH, dpPx, uniformScale) {
                    var startT = ClockTransformModel.DEFAULT
                    var accumDx = 0f
                    var accumDy = 0f
                    var dragStartPos = Offset.Zero
                    var startAngleDeg = 0f
                    var startCenter = Offset.Zero
                    detectDragGestures(
                        onDragStart = { startPos ->
                            if (latestMultiSelected.isNotEmpty()) {
                                activeHandle = HandleMode.NONE
                                dragTarget = null
                                dragStickerId = null
                                return@detectDragGestures
                            }
                            val (tgt, mode, sid) = hitTest(startPos)
                            if (tgt != null && mode != HandleMode.NONE) {
                                // Respect layer lock from Photoshop Layers Sheet
                                if (tgt.toLayerId(sid) in latestLocked) {
                                    latestOnSelectSticker(if (tgt == LockEditableTarget.STICKER) sid else null)
                                    onSelectTarget(tgt)
                                    view.performHapticFeedback(HapticFeedbackConstants.REJECT)
                                    activeHandle = HandleMode.NONE
                                    dragTarget = null
                                    dragStickerId = null
                                    return@detectDragGestures
                                }
                                // UDFPS optical sensor cannot move X/Y off hardware sensor — only corner scale!
                                if (tgt == LockEditableTarget.UDFPS && mode == HandleMode.MOVE) {
                                    onSelectTarget(tgt)
                                    activeHandle = HandleMode.NONE
                                    dragTarget = null
                                    dragStickerId = null
                                    return@detectDragGestures
                                }
                                val baseRect = rectOfCurrent(tgt, sid) ?: return@detectDragGestures
                                activeHandle = mode
                                dragTarget = tgt
                                dragStickerId = sid
                                latestOnSelectSticker(if (tgt == LockEditableTarget.STICKER) sid else null)
                                onSelectTarget(tgt)
                                onManipulatingChanged(true)
                                startT = latestTransform
                                dragStartTransform = startT
                                dragStartBaseRect = baseRect
                                working = startT
                                accumDx = 0f
                                accumDy = 0f
                                dragStartPos = startPos
                                startCenter = baseRect.center
                                startAngleDeg = (atan2(startPos.y - startCenter.y, startPos.x - startCenter.x) * 180.0 / PI).toFloat()
                                snappedCenterX = abs(baseRect.center.x - canvasW * 0.5f) < 3f * dpPx
                                snappedAngle = null
                                view.performHapticFeedback(HapticFeedbackConstants.GESTURE_START)
                            } else {
                                activeHandle = HandleMode.NONE
                                dragTarget = null
                                dragStickerId = null
                                dragStartBaseRect = null
                            }
                        },
                        onDragEnd = {
                            if (activeHandle != HandleMode.NONE) {
                                val finalT = working ?: latestTransform
                                onCommit(finalT)
                                view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                            }
                            activeHandle = HandleMode.NONE
                            dragTarget = null
                            dragStickerId = null
                            dragStartTransform = null
                            dragStartBaseRect = null
                            working = null
                            snappedCenterX = false
                            snappedAngle = null
                            onManipulatingChanged(false)
                        },
                        onDragCancel = {
                            activeHandle = HandleMode.NONE
                            dragTarget = null
                            dragStickerId = null
                            dragStartTransform = null
                            dragStartBaseRect = null
                            working = null
                            snappedCenterX = false
                            snappedAngle = null
                            onManipulatingChanged(false)
                        },
                        onDrag = { change, dragAmount ->
                            val tgt = dragTarget
                            val sid = dragStickerId
                            if (activeHandle == HandleMode.NONE || tgt == null) return@detectDragGestures
                            change.consume()
                            accumDx += dragAmount.x
                            accumDy += dragAmount.y
                            val dxDp = accumDx / (dpPx * uniformScale).coerceAtLeast(0.5f)
                            val dyDp = accumDy / (dpPx * uniformScale).coerceAtLeast(0.5f)

                            val next: ClockTransformModel = when (activeHandle) {
                                HandleMode.ROTATE -> {
                                    val curPos = Offset(dragStartPos.x + accumDx, dragStartPos.y + accumDy)
                                    val curAngle = (atan2(curPos.y - startCenter.y, curPos.x - startCenter.x) * 180.0 / PI).toFloat()
                                    var deltaDeg = curAngle - startAngleDeg
                                    while (deltaDeg > 180f) deltaDeg -= 360f
                                    while (deltaDeg < -180f) deltaDeg += 360f
                                    val baseRot = rotationFor(tgt, startT, sid)
                                    var rawDeg = baseRot + deltaDeg
                                    while (rawDeg > 180f) rawDeg -= 360f
                                    while (rawDeg < -180f) rawDeg += 360f
                                    val snapStops = listOf(-90f, -45f, -30f, -15f, 0f, 15f, 30f, 45f, 90f)
                                    val hit = snapStops.firstOrNull { abs(rawDeg - it) < 4f }
                                    val finalDeg = if (hit != null) {
                                        if (snappedAngle != hit) {
                                            snappedAngle = hit
                                            view.performHapticFeedback(HapticFeedbackConstants.SEGMENT_TICK)
                                        }
                                        hit
                                    } else {
                                        snappedAngle = null
                                        rawDeg
                                    }
                                    when (tgt) {
                                        LockEditableTarget.CLOCK -> startT.updateClockForMode(latestAod, rot = finalDeg.coerceIn(-180f, 180f))
                                        LockEditableTarget.DATE -> startT.updateDateForMode(latestAod, rot = finalDeg.coerceIn(-35f, 35f))
                                        LockEditableTarget.NOTIFS ->
                                            startT.updateNotifForMode(
                                                latestAod,
                                                rot = finalDeg.coerceIn(if (latestAod) -35f else -15f, if (latestAod) 35f else 15f),
                                            )
                                        LockEditableTarget.CHARGING -> startT.copy(chargeRotationDeg = finalDeg.coerceIn(-20f, 20f))
                                        LockEditableTarget.STICKER ->
                                            if (sid != null) startT.updateSticker(sid) { it.copy(rotationDeg = finalDeg.coerceIn(-180f, 180f)) }
                                            else startT
                                        else -> startT
                                    }
                                }

                                HandleMode.MOVE -> {
                                    val draggedLayerId = tgt.toLayerId(sid)
                                    val activeGroup = startT.groupFor(draggedLayerId)
                                    // True visual screen-center magnetic snap + haptic for EVERY movable element
                                    // (Clock, Date, Messages, Charging, Stickers, and Groups)!
                                    val canCenterSnap = isGroupableTarget(tgt)
                                    val scaleToCanvas = (dpPx * uniformScale).coerceAtLeast(0.01f)
                                    val predictedCenterX = startCenter.x + dxDp * scaleToCanvas
                                    val errPx = predictedCenterX - canvasW * 0.5f
                                    val exactCenterDxDp = (canvasW * 0.5f - startCenter.x) / scaleToCanvas
                                    val effectiveDxDp = if (!canCenterSnap) {
                                        dxDp
                                    } else if (snappedCenterX) {
                                        if (abs(errPx) > 12f * dpPx) {
                                            snappedCenterX = false
                                            dxDp
                                        } else {
                                            exactCenterDxDp
                                        }
                                    } else {
                                        if (abs(errPx) < 7f * dpPx) {
                                            snappedCenterX = true
                                            view.performHapticFeedback(HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE)
                                            exactCenterDxDp
                                        } else {
                                            dxDp
                                        }
                                    }

                                    fun moveSingleLayer(
                                        base: ClockTransformModel,
                                        layerId: String,
                                        allowZeroSnapY: Boolean,
                                    ): ClockTransformModel = when {
                                        layerId == "clock" -> {
                                            val startOx = startT.effectiveClockOffsetX(latestAod)
                                            val startOy = startT.effectiveClockOffsetY(latestAod)
                                            val nextOx = (startOx + effectiveDxDp).coerceIn(-240f, 240f)
                                            val rawOy = (startOy + dyDp).coerceIn(-420f, 600f)
                                            val nextOy = if (allowZeroSnapY && abs(rawOy) < 5f) 0f else rawOy
                                            base.updateClockForMode(latestAod, ox = nextOx, oy = nextOy)
                                        }
                                        layerId == "date" -> {
                                            val startDx = startT.effectiveDateOffsetX(latestAod)
                                            val startDy = startT.effectiveDateOffsetY(latestAod)
                                            val nextDx = (startDx + effectiveDxDp).coerceIn(-220f, 220f)
                                            val rawDy = (startDy + dyDp).coerceIn(-280f, 520f)
                                            base.updateDateForMode(
                                                latestAod,
                                                dx = nextDx,
                                                dy = if (allowZeroSnapY && abs(rawDy) < 5f) 0f else rawDy,
                                            )
                                        }
                                        layerId == "notifications" -> {
                                            val startNx = startT.effectiveNotifOffsetX(latestAod)
                                            val startNy = startT.effectiveNotifOffsetY(latestAod)
                                            val maxX = if (latestAod) 220f else 180f
                                            val maxY = if (latestAod) 520f else 420f
                                            val nextNx = (startNx + effectiveDxDp).coerceIn(-maxX, maxX)
                                            val rawNy = (startNy + dyDp).coerceIn(-320f, maxY)
                                            base.updateNotifForMode(
                                                latestAod,
                                                nx = nextNx,
                                                ny = if (allowZeroSnapY && abs(rawNy) < 5f) 0f else rawNy,
                                            )
                                        }
                                        layerId == "charging" -> {
                                            val nextCx = (startT.chargeOffsetXDp + effectiveDxDp).coerceIn(-180f, 180f)
                                            val rawCy = (startT.chargeOffsetYDp + dyDp).coerceIn(-360f, 140f)
                                            base.copy(
                                                chargeOffsetXDp = nextCx,
                                                chargeOffsetYDp = if (allowZeroSnapY && abs(rawCy) < 5f) 0f else rawCy,
                                            )
                                        }
                                        layerId == "shortcuts" -> {
                                            val rawSy = (startT.shortcutOffsetYDp + dyDp).coerceIn(-160f, 40f)
                                            base.copy(shortcutOffsetYDp = if (allowZeroSnapY && abs(rawSy) < 4f) 0f else rawSy)
                                        }
                                        layerId.startsWith("sticker:") -> {
                                            val stId = layerId.removePrefix("sticker:")
                                            val origStk = startT.stickers.firstOrNull { it.id == stId }
                                            if (origStk != null) {
                                                base.updateSticker(stId) { s ->
                                                    val nextX = (origStk.offsetXDp + effectiveDxDp).coerceIn(-240f, 240f)
                                                    val ry = (origStk.offsetYDp + dyDp).coerceIn(-460f, 460f)
                                                    s.copy(
                                                        offsetXDp = nextX,
                                                        offsetYDp = if (allowZeroSnapY && abs(ry) < 5f) 0f else ry,
                                                    )
                                                }
                                            } else base
                                        }
                                        else -> base
                                    }

                                    if (activeGroup != null) {
                                        var acc = startT
                                        for (memberId in activeGroup) {
                                            if (memberId !in latestLocked) {
                                                acc = moveSingleLayer(acc, memberId, allowZeroSnapY = false)
                                            }
                                        }
                                        acc
                                    } else {
                                        moveSingleLayer(startT, draggedLayerId, allowZeroSnapY = true)
                                    }
                                }

                                HandleMode.NORTH, HandleMode.SOUTH -> {
                                    val dir = if (activeHandle == HandleMode.SOUTH) 1f else -1f
                                    val deltaScale = (accumDy * dir) / (110f * dpPx)
                                    if (tgt == LockEditableTarget.STICKER && sid != null) {
                                        startT.updateSticker(sid) { s ->
                                            val sy = (s.scaleY + deltaScale).coerceIn(0.30f, 3.0f)
                                            s.copy(scaleY = if (abs(sy - 1f) < 0.02f) 1f else sy)
                                        }
                                    } else {
                                        val baseSy = startT.effectiveClockScaleY(latestAod)
                                        val sy = (baseSy + deltaScale).coerceIn(0.35f, 4.6f)
                                        startT.updateClockForMode(latestAod, sy = if (abs(sy - 1f) < 0.02f) 1f else sy)
                                    }
                                }

                                HandleMode.WEST, HandleMode.EAST -> {
                                    val dir = if (activeHandle == HandleMode.EAST) 1f else -1f
                                    val deltaScale = (accumDx * dir) / (120f * dpPx)
                                    if (tgt == LockEditableTarget.STICKER && sid != null) {
                                        startT.updateSticker(sid) { s ->
                                            val sx = (s.scaleX + deltaScale).coerceIn(0.30f, 3.0f)
                                            s.copy(scaleX = if (abs(sx - 1f) < 0.02f) 1f else sx)
                                        }
                                    } else {
                                        val baseSx = startT.effectiveClockScaleX(latestAod)
                                        val sx = (baseSx + deltaScale).coerceIn(0.35f, 3.0f)
                                        startT.updateClockForMode(latestAod, sx = if (abs(sx - 1f) < 0.02f) 1f else sx)
                                    }
                                }

                                HandleMode.NW, HandleMode.NE, HandleMode.SW, HandleMode.SE -> {
                                    val signX = if (activeHandle == HandleMode.NE || activeHandle == HandleMode.SE) 1f else -1f
                                    val signY = if (activeHandle == HandleMode.SW || activeHandle == HandleMode.SE) 1f else -1f
                                    val delta = ((accumDx * signX) + (accumDy * signY)) / (190f * dpPx)
                                    val ratio = (1f + delta).coerceIn(0.35f, 3.2f)
                                    when (tgt) {
                                        LockEditableTarget.CLOCK -> {
                                            val baseSx = startT.effectiveClockScaleX(latestAod)
                                            val baseSy = startT.effectiveClockScaleY(latestAod)
                                            startT.updateClockForMode(
                                                latestAod,
                                                sx = (baseSx * ratio).coerceIn(0.35f, 3.0f),
                                                sy = (baseSy * ratio).coerceIn(0.35f, 4.6f),
                                            )
                                        }
                                        LockEditableTarget.DATE -> {
                                            val sc = (startT.effectiveDateScale(latestAod) * ratio).coerceIn(0.55f, 2.0f)
                                            startT.updateDateForMode(
                                                latestAod,
                                                sc = if (abs(sc - 1f) < 0.02f) 1f else sc,
                                            )
                                        }
                                        LockEditableTarget.NOTIFS -> {
                                            val minSc = if (latestAod) 0.60f else 0.65f
                                            val maxSc = if (latestAod) 2.0f else 1.35f
                                            val sc = (startT.effectiveNotifScale(latestAod) * ratio).coerceIn(minSc, maxSc)
                                            startT.updateNotifForMode(
                                                latestAod,
                                                sc = if (abs(sc - 1f) < 0.02f) 1f else sc,
                                            )
                                        }
                                        LockEditableTarget.CHARGING -> {
                                            val sc = (startT.chargeScale * ratio).coerceIn(0.65f, 1.6f)
                                            startT.copy(chargeScale = if (abs(sc - 1f) < 0.02f) 1f else sc)
                                        }
                                        LockEditableTarget.SHORTCUT_START, LockEditableTarget.SHORTCUT_END -> {
                                            val sc = (startT.shortcutScale * ratio).coerceIn(0.7f, 1.4f)
                                            startT.copy(shortcutScale = if (abs(sc - 1f) < 0.02f) 1f else sc)
                                        }
                                        LockEditableTarget.UDFPS -> {
                                            val sc = (startT.udfpsScale * ratio).coerceIn(0.75f, 1.35f)
                                            startT.copy(udfpsScale = if (abs(sc - 1f) < 0.02f) 1f else sc)
                                        }
                                        LockEditableTarget.STICKER ->
                                            if (sid != null) {
                                                startT.updateSticker(sid) { s ->
                                                    s.copy(
                                                        scaleX = (s.scaleX * ratio).coerceIn(0.30f, 3.0f),
                                                        scaleY = (s.scaleY * ratio).coerceIn(0.30f, 3.0f),
                                                    )
                                                }
                                            } else startT
                                    }
                                }

                                HandleMode.NONE -> startT
                            }
                            working = next
                            onDraft(next)
                        },
                    )
                }

        Box(gestureMod) {
            val activeRect = rectFor(activeTarget, selectedStickerId)
            val activeLayerId = activeTarget?.toLayerId(selectedStickerId)
            val isLocked = activeLayerId != null && activeLayerId in lockedLayers
            val activeGroup = activeLayerId?.let { current.groupFor(it) }
            val activeRot = rotationFor(activeTarget, current, selectedStickerId)

            Canvas(Modifier.fillMaxSize()) {
                // Multi-select visual mode (triggered by long-pressing any component to Group / Unlink!)
                if (multiSelectedLayers.isNotEmpty()) {
                    val multiAccent = Color(0xFF38BDF8)
                    val corner = CornerRadius(12.dp.toPx())
                    for (layerId in multiSelectedLayers) {
                        val tgt = layerIdToTarget(layerId) ?: continue
                        val sid = if (layerId.startsWith("sticker:")) layerId.removePrefix("sticker:") else null
                        val mr = rectFor(tgt, sid) ?: continue
                        val mRot = rotationFor(tgt, current, sid)
                        rotate(degrees = mRot, pivot = mr.center) {
                            drawRoundRect(
                                color = multiAccent.copy(alpha = 0.14f),
                                topLeft = mr.topLeft,
                                size = mr.size,
                                cornerRadius = corner,
                            )
                            drawRoundRect(
                                color = multiAccent,
                                topLeft = mr.topLeft,
                                size = mr.size,
                                cornerRadius = corner,
                                style = Stroke(width = 2.4.dp.toPx()),
                            )
                            // Selection check badge at top-right corner
                            val badgeCenter = Offset(mr.right, mr.top)
                            drawCircle(color = multiAccent, radius = 9.dp.toPx(), center = badgeCenter)
                            drawCircle(
                                color = Color.White,
                                radius = 9.dp.toPx(),
                                center = badgeCenter,
                                style = Stroke(width = 1.6.dp.toPx()),
                            )
                            val checkStroke = 1.8.dp.toPx()
                            drawLine(
                                color = Color.Black,
                                start = Offset(badgeCenter.x - 3.6.dp.toPx(), badgeCenter.y + 0.3.dp.toPx()),
                                end = Offset(badgeCenter.x - 0.8.dp.toPx(), badgeCenter.y + 3.0.dp.toPx()),
                                strokeWidth = checkStroke,
                                cap = StrokeCap.Round,
                            )
                            drawLine(
                                color = Color.Black,
                                start = Offset(badgeCenter.x - 0.8.dp.toPx(), badgeCenter.y + 3.0.dp.toPx()),
                                end = Offset(badgeCenter.x + 4.0.dp.toPx(), badgeCenter.y - 2.8.dp.toPx()),
                                strokeWidth = checkStroke,
                                cap = StrokeCap.Round,
                            )
                        }
                    }
                    return@Canvas
                }

                val isActive = activeHandle != HandleMode.NONE
                val r = activeRect ?: return@Canvas
                val corner = CornerRadius(12.dp.toPx())
                val boxColor = if (isLocked) LockedAmber else AccentBlue

                // Draw unified dashed group bounding box + sibling outlines when element is Grouped!
                if (activeGroup != null && activeGroup.size >= 2) {
                    val memberRects = activeGroup.mapNotNull { memberId ->
                        val tgt = layerIdToTarget(memberId) ?: return@mapNotNull null
                        val sid = if (memberId.startsWith("sticker:")) memberId.removePrefix("sticker:") else null
                        val mr = rectFor(tgt, sid) ?: return@mapNotNull null
                        Triple(memberId, mr, rotationFor(tgt, current, sid))
                    }
                    if (memberRects.size >= 2) {
                        val dash = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                        val groupAccent = Color(0xFF38BDF8)
                        var uLeft = Float.POSITIVE_INFINITY
                        var uTop = Float.POSITIVE_INFINITY
                        var uRight = Float.NEGATIVE_INFINITY
                        var uBottom = Float.NEGATIVE_INFINITY
                        for ((mId, mr, mRot) in memberRects) {
                            uLeft = min(uLeft, mr.left)
                            uTop = min(uTop, mr.top)
                            uRight = kotlin.math.max(uRight, mr.right)
                            uBottom = kotlin.math.max(uBottom, mr.bottom)
                            if (mId != activeLayerId) {
                                rotate(degrees = mRot, pivot = mr.center) {
                                    drawRoundRect(
                                        color = groupAccent.copy(alpha = 0.65f),
                                        topLeft = mr.topLeft,
                                        size = mr.size,
                                        cornerRadius = CornerRadius(10.dp.toPx()),
                                        style = Stroke(width = 1.4.dp.toPx(), pathEffect = dash),
                                    )
                                }
                            }
                        }
                        val pad = 8.dp.toPx()
                        drawRoundRect(
                            color = groupAccent.copy(alpha = 0.78f),
                            topLeft = Offset(uLeft - pad, uTop - pad),
                            size = Size((uRight - uLeft) + pad * 2f, (uBottom - uTop) + pad * 2f),
                            cornerRadius = CornerRadius(16.dp.toPx()),
                            style = Stroke(width = 1.6.dp.toPx(), pathEffect = dash),
                        )
                    }
                }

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
                        strokeWidth = 1.2.dp.toPx(),
                    )
                    drawLine(
                        color = GuideMagenta.copy(alpha = 0.72f),
                        start = Offset(0f, r.center.y),
                        end = Offset(r.left, r.center.y),
                        strokeWidth = 1.1.dp.toPx(),
                        pathEffect = dash,
                    )
                }

                // Draw rotated selection frame & handles accurately around target center
                rotate(degrees = activeRot, pivot = r.center) {
                    drawRoundRect(
                        color = boxColor.copy(alpha = 0.92f),
                        topLeft = r.topLeft,
                        size = r.size,
                        cornerRadius = corner,
                        style = Stroke(width = 1.8.dp.toPx()),
                    )

                    if (!isLocked) {
                        // Top circular rotation handle for rotatable elements (Clock, Date, Messages, Charging)
                        if (supportsRotate(activeTarget)) {
                            val (rotCenter, above) = rotateHandleFor(r)
                            val stemStart = if (above) Offset(r.center.x, r.top) else Offset(r.center.x, r.bottom)
                            drawLine(
                                color = if (activeHandle == HandleMode.ROTATE) GuideMagenta else AccentBlue,
                                start = stemStart,
                                end = rotCenter,
                                strokeWidth = 1.6.dp.toPx(),
                            )
                            val rotR = 9.dp.toPx()
                            drawCircle(
                                color = if (activeHandle == HandleMode.ROTATE) GuideMagenta else Color.White,
                                radius = rotR,
                                center = rotCenter,
                            )
                            drawCircle(
                                color = if (activeHandle == HandleMode.ROTATE) Color.White else AccentBlue,
                                radius = rotR,
                                center = rotCenter,
                                style = Stroke(width = 1.8.dp.toPx()),
                            )
                            drawArc(
                                color = if (activeHandle == HandleMode.ROTATE) Color.White else AccentBlue,
                                startAngle = -50f,
                                sweepAngle = 250f,
                                useCenter = false,
                                topLeft = Offset(rotCenter.x - 4.2.dp.toPx(), rotCenter.y - 4.2.dp.toPx()),
                                size = Size(8.4.dp.toPx(), 8.4.dp.toPx()),
                                style = Stroke(width = 1.4.dp.toPx()),
                            )
                        }

                        // 4 Corner resize handles on ALL editable targets!
                        val cornerR = 6.dp.toPx()
                        val ringStroke = 2.dp.toPx()
                        listOf(r.topLeft, r.topRight, r.bottomLeft, r.bottomRight).forEach { pt ->
                            drawCircle(Color.White, radius = cornerR, center = pt)
                            drawCircle(AccentBlue, radius = cornerR, center = pt, style = Stroke(width = ringStroke))
                        }

                        // 4 Edge stretch pills on Clock
                        if (supportsEdgeStretch(activeTarget)) {
                            val hPillW = 26.dp.toPx()
                            val hPillH = 6.5.dp.toPx()
                            listOf(Offset(r.center.x, r.top), Offset(r.center.x, r.bottom)).forEach { pt ->
                                val tl = Offset(pt.x - hPillW / 2f, pt.y - hPillH / 2f)
                                drawRoundRect(Color.White, tl, Size(hPillW, hPillH), CornerRadius(hPillH / 2f))
                                drawRoundRect(AccentBlue, tl, Size(hPillW, hPillH), CornerRadius(hPillH / 2f), style = Stroke(1.6.dp.toPx()))
                            }
                            val vPillW = 6.5.dp.toPx()
                            val vPillH = 26.dp.toPx()
                            listOf(Offset(r.left, r.center.y), Offset(r.right, r.center.y)).forEach { pt ->
                                val tl = Offset(pt.x - vPillW / 2f, pt.y - vPillH / 2f)
                                drawRoundRect(Color.White, tl, Size(vPillW, vPillH), CornerRadius(vPillW / 2f))
                                drawRoundRect(AccentBlue, tl, Size(vPillW, vPillH), CornerRadius(vPillW / 2f), style = Stroke(1.6.dp.toPx()))
                            }
                        }
                    }
                }
            }

            // Live dimension / angle readout pill during active drag
            AnimatedVisibility(
                visible = activeHandle != HandleMode.NONE && activeRect != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 54.dp),
            ) {
                val badgeText = when (dragTarget) {
                    LockEditableTarget.CLOCK -> {
                        val prefix = if (latestAod) "AOD Clock " else ""
                        if (activeHandle == HandleMode.ROTATE) "$prefix${current.effectiveClockRotation(latestAod).roundToInt()}°"
                        else "${prefix}X ${current.effectiveClockOffsetX(latestAod).roundToInt()} · Y ${current.effectiveClockOffsetY(latestAod).roundToInt()} dp · ${(current.effectiveClockScaleX(latestAod) * 100).roundToInt()}%×${(current.effectiveClockScaleY(latestAod) * 100).roundToInt()}%"
                    }
                    LockEditableTarget.DATE -> {
                        val prefix = if (latestAod) "AOD Date " else "Date "
                        if (activeHandle == HandleMode.ROTATE) "$prefix${current.effectiveDateRotation(latestAod).roundToInt()}°"
                        else "$prefix${current.effectiveDateOffsetX(latestAod).roundToInt()},${current.effectiveDateOffsetY(latestAod).roundToInt()} dp · ${(current.effectiveDateScale(latestAod) * 100).roundToInt()}%"
                    }
                    LockEditableTarget.NOTIFS -> {
                        val prefix = if (latestAod) "AOD Notifs " else "Messages "
                        if (activeHandle == HandleMode.ROTATE) "$prefix${current.effectiveNotifRotation(latestAod).roundToInt()}°"
                        else "$prefix${current.effectiveNotifOffsetX(latestAod).roundToInt()},${current.effectiveNotifOffsetY(latestAod).roundToInt()} dp · ${(current.effectiveNotifScale(latestAod) * 100).roundToInt()}%"
                    }
                    LockEditableTarget.CHARGING ->
                        if (activeHandle == HandleMode.ROTATE) "Charging ${current.chargeRotationDeg.roundToInt()}°"
                        else "Charging ${current.chargeOffsetXDp.roundToInt()},${current.chargeOffsetYDp.roundToInt()} dp · ${(current.chargeScale * 100).roundToInt()}%"
                    LockEditableTarget.SHORTCUT_START, LockEditableTarget.SHORTCUT_END ->
                        "Shortcuts ${(current.shortcutScale * 100).roundToInt()}% · Y ${current.shortcutOffsetYDp.roundToInt()} dp"
                    LockEditableTarget.UDFPS ->
                        "UDFPS Scale ${(current.udfpsScale * 100).roundToInt()}%"
                    LockEditableTarget.STICKER -> {
                        val stk = current.stickers.firstOrNull { it.id == dragStickerId }
                        if (stk == null) ""
                        else if (activeHandle == HandleMode.ROTATE) "Photo ${stk.rotationDeg.roundToInt()}°"
                        else "Photo ${stk.offsetXDp.roundToInt()},${stk.offsetYDp.roundToInt()} dp · ${(stk.scaleX * 100).roundToInt()}%×${(stk.scaleY * 100).roundToInt()}%"
                    }
                    null -> ""
                }
                if (badgeText.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xDD111827),
                        contentColor = Color.White,
                        shadowElevation = 6.dp,
                    ) {
                        Text(
                            text = badgeText,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            // Locked layer indicator pill
            if (isLocked && activeRect != null) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = LockedAmber.copy(alpha = 0.92f),
                    contentColor = Color.Black,
                    modifier = Modifier.offset {
                        IntOffset(
                            x = (activeRect.center.x - 42f * dpPx).roundToInt().coerceIn(8, (canvasW - 96f * dpPx).roundToInt()),
                            y = (activeRect.top - 26f * dpPx).roundToInt().coerceAtLeast(topHudClearancePx.roundToInt()),
                        )
                    },
                ) {
                    Text(
                        text = "Locked Layer",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
        }
    }
}

private data class Quad(val a: Float, val b: Float, val c: Float, val d: Float)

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
