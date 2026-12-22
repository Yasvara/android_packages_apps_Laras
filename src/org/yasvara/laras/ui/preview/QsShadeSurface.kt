/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.yasvara.laras.ui.preview

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.Shader
import android.net.Uri
import android.os.Bundle
import android.os.Message
import android.os.Messenger
import android.os.RemoteException
import android.view.SurfaceControlViewHost.SurfacePackage
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.os.bundleOf
import kotlin.concurrent.thread
import kotlin.math.max

/**
 * 1:1 Control Center layout geometry constants mirrored from SystemUI's `ColorOsQsRenderer`
 * and `HyperOs4QsRenderer` for preview sizing and aspect coordination.
 */
object QsPreviewGeometry {
    /** ColorOS 16: 2-zone 4x4 paged grid + 2x1 hero + 2x2 media + 2 vertical sliders + 3-stage ringer. */
    object ColorOs16 {
        const val SCROLL_MODE = "paged"
        const val COLUMNS = 4
        const val PAGE_ROWS = 4
        const val PAGE_TILE_CAPACITY = COLUMNS * PAGE_ROWS
        const val HERO_COUNT = 2
        const val HERO_COL_SPAN = 2
        const val HERO_ROW_SPAN = 1
        const val MEDIA_COL_SPAN = 2
        const val MEDIA_ROW_SPAN = 2
        const val VERTICAL_SLIDER_COUNT = 2
        const val SLIDER_COL_SPAN = 1
        const val SLIDER_ROW_SPAN = 2
        const val RINGER_STAGES = 3
        const val RINGER_COL_SPAN = 2
        const val RINGER_ROW_SPAN = 1
        const val HERO_CORNER_DP = 32f
        const val SLIDER_CORNER_DP = 32f
        const val GRID_GAP_DP = 12f
    }

    /** HyperOS 4: vertical spring 4-col grid + 2x1 semantic hero + 2x2 media + 2 vertical sliders. */
    object HyperOs4 {
        const val SCROLL_MODE = "vertical_spring"
        const val COLUMNS = 4
        const val HERO_COUNT = 2
        const val HERO_COL_SPAN = 2
        const val HERO_ROW_SPAN = 1
        const val MEDIA_COL_SPAN = 2
        const val MEDIA_ROW_SPAN = 2
        const val VERTICAL_SLIDER_COUNT = 2
        const val SLIDER_COL_SPAN = 1
        const val SLIDER_ROW_SPAN = 2
        const val RINGER_STAGES = 0
        const val HERO_CORNER_DP = 24f
        const val SLIDER_CORNER_DP = 28f
        const val GRID_GAP_DP = 12f
    }
}

/**
 * Holds one live SystemUI `QsShadePreviewRenderer` session: embeds the REAL SystemUI QS Engine
 * (`HyperOs4QsRenderer`, `ColorOsQsRenderer`, or AOSP `TileGrid` + `BrightnessSliderContainer`)
 * and REAL live Notification Engine into Laras via `SurfaceControlViewHost`.
 */
class QsShadeRenderer(private val context: Context) {
    var available by mutableStateOf(false)
        private set

    private var surfacePackage: SurfacePackage? = null
    private var callback: Messenger? = null
    private var host: QsBackdropSurfaceView? = null
    private var requested = false
    private var closed = false
    private var currentPane: String = PANE_CONTROL_CENTER

    internal fun attach(view: QsBackdropSurfaceView, width: Int, height: Int) {
        host = view
        val rendered = surfacePackage
        if (rendered != null) {
            view.embed(rendered)
        } else if (width > 0 && height > 0) {
            request(view, width, height)
        }
    }

    internal fun detach(view: QsBackdropSurfaceView) {
        if (host === view) host = null
    }

    fun setPane(pane: String) {
        currentPane = pane
        val target = callback ?: return
        try {
            target.send(
                Message.obtain(null, MESSAGE_YAS_SHADE_MODE).apply {
                    data = bundleOf(KEY_SHADE_PANE to pane)
                }
            )
        } catch (_: RemoteException) {
        }
    }

    fun close() {
        closed = true
        try {
            callback?.send(Message.obtain(null, MESSAGE_DESTROY))
        } catch (_: RemoteException) {
        }
        surfacePackage?.release()
        surfacePackage = null
        callback = null
    }

    private fun request(view: SurfaceView, width: Int, height: Int) {
        if (requested) return
        val token = view.hostToken ?: return
        requested = true
        val displayId = view.display?.displayId ?: 0
        val req =
            bundleOf(
                KEY_YAS_SURFACE to SURFACE_QS_SHADE,
                KEY_HOST_TOKEN to token,
                KEY_WIDTH to width,
                KEY_HEIGHT to height,
                KEY_DISPLAY_ID to displayId,
                KEY_SHADE_PANE to currentPane,
            )
        thread(name = "QsShadePreview") {
            val result =
                runCatching {
                    context.contentResolver.call(AUTHORITY, METHOD_PREVIEW, null, req)
                }.getOrNull()
            val rendered = result?.let { getParcelableCompat(it, KEY_SURFACE_PACKAGE, SurfacePackage::class.java) }
            val reply = result?.let { getParcelableCompat(it, KEY_CALLBACK, Message::class.java) }?.replyTo
            view.post {
                if (closed) {
                    rendered?.release()
                    try {
                        reply?.send(Message.obtain(null, MESSAGE_DESTROY))
                    } catch (_: RemoteException) {
                    }
                    return@post
                }
                if (rendered == null) {
                    requested = false
                    return@post
                }
                surfacePackage = rendered
                callback = reply
                available = true
                host?.embed(rendered)
                setPane(currentPane)
            }
        }
    }

    companion object {
        const val PANE_CONTROL_CENTER = "control_center"
        const val PANE_NOTIFICATIONS = "notifications"
        private val AUTHORITY: Uri = Uri.parse("content://com.android.systemui.customization")
        private const val METHOD_PREVIEW = "preview"
        private const val KEY_YAS_SURFACE = "yas_surface"
        private const val SURFACE_QS_SHADE = "qs_shade"
        private const val KEY_HOST_TOKEN = "host_token"
        private const val KEY_WIDTH = "width"
        private const val KEY_HEIGHT = "height"
        private const val KEY_DISPLAY_ID = "display_id"
        private const val KEY_SHADE_PANE = "shade_pane"
        private const val KEY_SURFACE_PACKAGE = "surface_package"
        private const val KEY_CALLBACK = "callback"
        private const val MESSAGE_YAS_SHADE_MODE = 0x59410201
        private const val MESSAGE_DESTROY = 0x59419999
    }
}

/**
 * Hardware-blurred wallpaper [SurfaceView] that sits underneath SystemUI's transparent
 * [SurfacePackage] (`QsShadePreviewRenderer`), keeping Compose chrome cleanly on top!
 */
internal class QsBackdropSurfaceView(
    context: Context,
    private val renderer: QsShadeRenderer,
) : SurfaceView(context), SurfaceHolder.Callback {

    var wallpaper: Bitmap? = null
        set(value) {
            if (field === value) return
            field = value
            drawBackdrop()
        }

    var blurRadiusPx: Float = 42f
        set(value) {
            if (field == value) return
            field = value
            drawBackdrop()
        }

    var scrimAlpha: Float = 0.42f
        set(value) {
            if (field == value) return
            field = value
            drawBackdrop()
        }

    private var embedded = false
    private val blurNode = RenderNode("QsBackdropBlur")
    private val scrimPaint = Paint()

    init {
        holder.addCallback(this)
    }

    fun embed(rendered: SurfacePackage) {
        if (embedded) return
        embedded = true
        setChildSurfacePackage(SurfacePackage(rendered))
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        val frame = holder.surfaceFrame
        if (frame.width() > 0 && frame.height() > 0) {
            renderer.attach(this, frame.width(), frame.height())
            drawBackdrop()
        }
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        renderer.attach(this, width, height)
        drawBackdrop()
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        renderer.detach(this)
    }

    private fun drawBackdrop() {
        val surface = holder.surface
        if (!surface.isValid) return
        val w = holder.surfaceFrame.width()
        val h = holder.surfaceFrame.height()
        if (w <= 0 || h <= 0) return
        val canvas = holder.lockHardwareCanvas() ?: return
        try {
            canvas.drawColor(android.graphics.Color.rgb(12, 15, 22))
            val bmp = wallpaper
            if (bmp != null && !bmp.isRecycled) {
                val scale = max(w.toFloat() / bmp.width, h.toFloat() / bmp.height)
                val matrix = Matrix().apply {
                    setScale(scale, scale)
                    postTranslate((w - bmp.width * scale) * 0.5f, (h - bmp.height * scale) * 0.5f)
                }
                if (blurRadiusPx > 1f) {
                    blurNode.setPosition(0, 0, w, h)
                    blurNode.setRenderEffect(
                        RenderEffect.createBlurEffect(
                            blurRadiusPx,
                            blurRadiusPx,
                            Shader.TileMode.CLAMP,
                        )
                    )
                    val rec = blurNode.beginRecording(w, h)
                    rec.drawBitmap(bmp, matrix, null)
                    blurNode.endRecording()
                    canvas.drawRenderNode(blurNode)
                } else {
                    canvas.drawBitmap(bmp, matrix, null)
                }
            }
            scrimPaint.color =
                android.graphics.Color.argb(
                    (scrimAlpha.coerceIn(0f, 0.92f) * 255f).toInt(),
                    10,
                    13,
                    20,
                )
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), scrimPaint)
        } finally {
            holder.unlockCanvasAndPost(canvas)
        }
    }
}

/**
 * Full-bleed live SystemUI Quick Settings & Notification Engine surface — ZERO fake Compose tiles!
 */
@Composable
fun QsShadeSurface(
    pane: String,
    wallpaper: Bitmap?,
    blurRadiusPx: Float,
    scrimAlpha: Float,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val renderer = remember(context) { QsShadeRenderer(context) }
    DisposableEffect(renderer) { onDispose { renderer.close() } }
    LaunchedEffect(renderer, pane) { renderer.setPane(pane) }

    BoxWithConstraints(modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx ->
                QsBackdropSurfaceView(ctx, renderer).apply {
                    this.wallpaper = wallpaper
                    this.blurRadiusPx = blurRadiusPx
                    this.scrimAlpha = scrimAlpha
                }
            },
            update = { view ->
                view.wallpaper = wallpaper
                view.blurRadiusPx = blurRadiusPx
                view.scrimAlpha = scrimAlpha
            },
            modifier = Modifier.fillMaxSize(),
        )
    }
}
