/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.yasvara.laras.ui.studio

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.opengl.Matrix
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.max
import kotlin.math.roundToInt

/** Maps a Laras screen-off transition mode ID to its `ColorFade.java` `yasMode` uniform float. */
fun colorFadeModeToFloat(modeId: String): Float =
    when (modeId.lowercase()) {
        "cool_down", "cooldown" -> 1.0f
        "aosp", "fade" -> 2.0f
        "crt_h", "beam_h" -> 3.0f
        "crt_v", "beam_v" -> 4.0f
        "scale", "cinema_scale" -> 5.0f
        "iris", "aperture" -> 6.0f
        "shutter", "blinds" -> 7.0f
        "blur_fade", "soft_veil" -> 8.0f
        else -> 2.0f
    }

/**
 * Real 120 Hz OpenGL ES 2.0 `ColorFade` transition preview.
 *
 * Embeds a `GLSurfaceView` (`RENDERMODE_WHEN_DIRTY`) running the exact vertex & fragment shader
 * math from `ColorFade.java` (adapted from `samplerExternalOES` to `sampler2D`) over the user's
 * live wallpaper (center-cropped with `GL_LINEAR` + `GL_CLAMP_TO_EDGE`).
 */
@Composable
fun ColorFadeGlPreview(
    wallpaper: Bitmap?,
    modeId: String,
    level: Float,
    modifier: Modifier = Modifier,
) {
    val renderer = remember { ColorFadeGlRenderer() }
    val glViewHolder = remember { arrayOfNulls<GLSurfaceView>(1) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val resolvedMode = colorFadeModeToFloat(modeId)
    val clampedLevel = level.coerceIn(0f, 1f)

    // Keep wallpaper texture synchronized safely off-GL-thread preparation.
    LaunchedEffect(wallpaper) {
        renderer.setSourceBitmap(wallpaper)
        glViewHolder[0]?.requestRender()
    }

    DisposableEffect(lifecycleOwner) {
        val observer =
            LifecycleEventObserver { _, event ->
                val view = glViewHolder[0] ?: return@LifecycleEventObserver
                when (event) {
                    Lifecycle.Event.ON_RESUME -> view.onResume()
                    Lifecycle.Event.ON_PAUSE -> view.onPause()
                    else -> Unit
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            val view = glViewHolder[0]
            if (view != null) {
                view.queueEvent { renderer.releaseGl() }
                view.onPause()
            }
            renderer.releaseOwnedBitmaps()
            glViewHolder[0] = null
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { context ->
            GLSurfaceView(context).apply {
                setEGLContextClientVersion(2)
                setEGLConfigChooser(8, 8, 8, 8, 0, 0)
                setRenderer(renderer)
                renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
                preserveEGLContextOnPause = true
                glViewHolder[0] = this
                renderer.updateParams(resolvedMode, clampedLevel)
                renderer.setSourceBitmap(wallpaper)
                requestRender()
            }
        },
        update = { view ->
            glViewHolder[0] = view
            renderer.updateParams(resolvedMode, clampedLevel)
            view.requestRender()
        },
    )
}

private class ColorFadeGlRenderer : GLSurfaceView.Renderer {

    @Volatile private var yasMode: Float = 2.0f
    @Volatile private var level: Float = 1.0f

    private val bitmapLock = Any()
    private var lastSourceRef: Bitmap? = null
    private var uploadPending: Boolean = true
    private var uploadBitmap: Bitmap? = null
    private var ownsUploadBitmap: Boolean = false
    private var fallbackBitmap: Bitmap? = null

    private var program: Int = 0
    private var textureId: Int = 0
    private var texWidth: Int = 1
    private var texHeight: Int = 1
    private var viewWidth: Int = 1
    private var viewHeight: Int = 1

    private var attrPos: Int = -1
    private var attrUv: Int = -1
    private var uniProjMatrix: Int = -1
    private var uniTexMatrix: Int = -1
    private var uniTexUnit: Int = -1
    private var uniLevel: Int = -1
    private var uniYasMode: Int = -1
    private var uniAspect: Int = -1

    private val projMatrix = FloatArray(16)
    private val texMatrix = FloatArray(16)

    // Full-screen NDC quad paired with top-to-bottom UV (0,0)=top-left .. (1,1)=bottom-right
    // matching GLUtils.texImage2D bitmap row order without vertical inversion.
    private val vertexBuffer: FloatBuffer =
        ByteBuffer.allocateDirect(QUAD_POSITIONS.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(QUAD_POSITIONS)
                position(0)
            }

    private val uvBuffer: FloatBuffer =
        ByteBuffer.allocateDirect(QUAD_UVS.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(QUAD_UVS)
                position(0)
            }

    init {
        Matrix.setIdentityM(projMatrix, 0)
        Matrix.setIdentityM(texMatrix, 0)
    }

    fun updateParams(mode: Float, lv: Float) {
        yasMode = mode
        level = lv
    }

    fun setSourceBitmap(source: Bitmap?) {
        synchronized(bitmapLock) {
            if (source === lastSourceRef && !uploadPending && uploadBitmap != null) return
            lastSourceRef = source
            val previousOwned = if (ownsUploadBitmap) uploadBitmap else null
            if (source != null && !source.isRecycled) {
                val prepared = prepareGlUploadBitmap(source)
                uploadBitmap = prepared.first
                ownsUploadBitmap = prepared.second
            } else {
                val fb = fallbackBitmap ?: createProceduralFallbackWallpaper().also { fallbackBitmap = it }
                uploadBitmap = fb
                ownsUploadBitmap = false
            }
            if (previousOwned != null && previousOwned !== uploadBitmap && !previousOwned.isRecycled) {
                previousOwned.recycle()
            }
            uploadPending = true
        }
    }

    fun releaseOwnedBitmaps() {
        synchronized(bitmapLock) {
            if (ownsUploadBitmap) {
                uploadBitmap?.takeIf { !it.isRecycled }?.recycle()
            }
            uploadBitmap = null
            ownsUploadBitmap = false
            fallbackBitmap?.takeIf { !it.isRecycled }?.recycle()
            fallbackBitmap = null
            lastSourceRef = null
        }
    }

    fun releaseGl() {
        if (textureId != 0) {
            GLES20.glDeleteTextures(1, intArrayOf(textureId), 0)
            textureId = 0
        }
        if (program != 0) {
            GLES20.glDeleteProgram(program)
            program = 0
        }
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glDisable(GLES20.GL_BLEND)

        program = buildProgram(VERTEX_SHADER_SRC, FRAGMENT_SHADER_SRC)
        if (program != 0) {
            attrPos = GLES20.glGetAttribLocation(program, "position")
            attrUv = GLES20.glGetAttribLocation(program, "uv")
            uniProjMatrix = GLES20.glGetUniformLocation(program, "proj_matrix")
            uniTexMatrix = GLES20.glGetUniformLocation(program, "tex_matrix")
            uniTexUnit = GLES20.glGetUniformLocation(program, "texUnit")
            uniLevel = GLES20.glGetUniformLocation(program, "level")
            uniYasMode = GLES20.glGetUniformLocation(program, "yasMode")
            uniAspect = GLES20.glGetUniformLocation(program, "aspect")
        }

        val tex = IntArray(1)
        GLES20.glGenTextures(1, tex, 0)
        textureId = tex[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)

        synchronized(bitmapLock) {
            if (uploadBitmap == null) {
                val fb = fallbackBitmap ?: createProceduralFallbackWallpaper().also { fallbackBitmap = it }
                uploadBitmap = fb
                ownsUploadBitmap = false
            }
            uploadPending = true
        }
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewWidth = max(1, width)
        viewHeight = max(1, height)
        GLES20.glViewport(0, 0, viewWidth, viewHeight)
        Matrix.setIdentityM(projMatrix, 0)
        recomputeCenterCropMatrix()
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)

        if (program == 0 || textureId == 0) return

        uploadTextureIfNeeded()

        GLES20.glUseProgram(program)
        GLES20.glUniformMatrix4fv(uniProjMatrix, 1, false, projMatrix, 0)
        GLES20.glUniformMatrix4fv(uniTexMatrix, 1, false, texMatrix, 0)
        GLES20.glUniform1f(uniLevel, level.coerceIn(0f, 1f))
        GLES20.glUniform1f(uniYasMode, yasMode)
        GLES20.glUniform1f(uniAspect, viewWidth.toFloat() / viewHeight.toFloat())

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
        GLES20.glUniform1i(uniTexUnit, 0)

        vertexBuffer.position(0)
        GLES20.glEnableVertexAttribArray(attrPos)
        GLES20.glVertexAttribPointer(attrPos, 2, GLES20.GL_FLOAT, false, 0, vertexBuffer)

        uvBuffer.position(0)
        GLES20.glEnableVertexAttribArray(attrUv)
        GLES20.glVertexAttribPointer(attrUv, 2, GLES20.GL_FLOAT, false, 0, uvBuffer)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_FAN, 0, 4)

        GLES20.glDisableVertexAttribArray(attrPos)
        GLES20.glDisableVertexAttribArray(attrUv)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
    }

    private fun uploadTextureIfNeeded() {
        var bmpToUpload: Bitmap? = null
        synchronized(bitmapLock) {
            if (uploadPending) {
                bmpToUpload = uploadBitmap
                uploadPending = false
            }
        }
        val bmp = bmpToUpload ?: return
        if (bmp.isRecycled) return

        texWidth = max(1, bmp.width)
        texHeight = max(1, bmp.height)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
        recomputeCenterCropMatrix()
    }

    private fun recomputeCenterCropMatrix() {
        Matrix.setIdentityM(texMatrix, 0)
        val viewAspect = viewWidth.toFloat() / max(1, viewHeight).toFloat()
        val texAspect = texWidth.toFloat() / max(1, texHeight).toFloat()
        val scaleX: Float
        val scaleY: Float
        if (texAspect > viewAspect) {
            scaleX = viewAspect / texAspect
            scaleY = 1.0f
        } else {
            scaleX = 1.0f
            scaleY = texAspect / viewAspect
        }
        val offsetX = (1.0f - scaleX) * 0.5f
        val offsetY = (1.0f - scaleY) * 0.5f

        // Column-major 4x4 matrix evaluated as tex_matrix * vec4(p.x, p.y, 1.0, 1.0).
        texMatrix[0] = scaleX
        texMatrix[5] = scaleY
        texMatrix[10] = 1.0f
        texMatrix[12] = offsetX
        texMatrix[13] = offsetY
        texMatrix[15] = 1.0f
    }

    companion object {
        private const val MAX_TEXTURE_DIM = 1440

        private val QUAD_POSITIONS =
            floatArrayOf(
                -1f, 1f,
                -1f, -1f,
                1f, -1f,
                1f, 1f,
            )

        private val QUAD_UVS =
            floatArrayOf(
                0f, 0f,
                0f, 1f,
                1f, 1f,
                1f, 0f,
            )

        /** Exact vertex shader from `ColorFade.java:169-177`. */
        private const val VERTEX_SHADER_SRC = """
            uniform mat4 proj_matrix;
            attribute vec2 position;
            attribute vec2 uv;
            varying vec2 vScreen;
            void main() {
                vScreen = uv;
                gl_Position = proj_matrix * vec4(position.x, position.y, 0.0, 1.0);
            }
        """

        /**
         * Exact fragment shader math from `ColorFade.java:179-289`, plus stock `MODE_COOL_DOWN`
         * (`yasMode = 1.0`, `ColorFade.java:657-662`) and stock `MODE_FADE` (`yasMode = 2.0`),
         * adapted from `samplerExternalOES` to `sampler2D`.
         */
        private const val FRAGMENT_SHADER_SRC = """
            #ifdef GL_FRAGMENT_PRECISION_HIGH
            precision highp float;
            #else
            precision mediump float;
            #endif
            uniform sampler2D texUnit;
            uniform mat4 tex_matrix;
            uniform float level;
            uniform float yasMode;
            uniform float aspect;
            varying vec2 vScreen;
            vec2 mapUv(vec2 p) {
                vec4 t = tex_matrix * vec4(p.x, p.y, 1.0, 1.0);
                return t.st / t.q;
            }
            vec3 sampleTex(vec2 p) {
                return texture2D(texUnit, mapUv(clamp(p, 0.001, 0.999))).rgb;
            }
            void main() {
                float lv = clamp(level, 0.0, 1.0);
                if (lv >= 0.999) {
                    gl_FragColor = vec4(sampleTex(vScreen), 1.0);
                    return;
                }
                if (lv <= 0.001) {
                    gl_FragColor = vec4(0.0, 0.0, 0.0, 1.0);
                    return;
                }
                float p = 1.0 - lv;
                vec3 outCol = vec3(0.0);
                if (yasMode < 1.5) {
                    float cosVal = cos(3.14159265 * p);
                    float sgn = (cosVal < 0.0) ? -1.0 : 1.0;
                    float opacity = -p * p + 1.0;
                    float gamma = (0.5 * sgn * cosVal * cosVal + 0.5) * 0.9 + 0.1;
                    outCol = pow(max(sampleTex(vScreen) * opacity, vec3(0.0)), vec3(1.0 / gamma));
                } else if (yasMode < 2.5) {
                    outCol = sampleTex(vScreen) * lv;
                } else if (yasMode < 4.5) {
                    bool horiz = (yasMode < 3.5);
                    vec2 centered = vScreen - vec2(0.5, 0.5);
                    float perp = horiz ? centered.y : centered.x;
                    float para = horiz ? centered.x : centered.y;
                    if (p <= 0.62) {
                        float t = p / 0.62;
                        float e = 1.0 - pow(1.0 - t, 2.6);
                        float halfPerp = mix(0.5, 0.0045, e);
                        float halfPara = mix(0.5, 0.485, e);
                        float normPerp = perp / halfPerp;
                        float normPara = para / halfPara;
                        float inPerp = 1.0 - smoothstep(0.92, 1.02, abs(normPerp));
                        float inPara = 1.0 - smoothstep(0.96, 1.01, abs(normPara));
                        float mask = inPerp * inPara;
                        if (mask > 0.001) {
                            vec2 u = horiz
                                ? vec2(0.5 + normPara * 0.5, 0.5 + normPerp * 0.5)
                                : vec2(0.5 + normPerp * 0.5, 0.5 + normPara * 0.5);
                            vec3 img = sampleTex(u);
                            vec3 hot = mix(img, vec3(0.92, 0.96, 1.0), e * e * 0.68);
                            outCol = hot * mask;
                        }
                        float halo = exp(-abs(perp) * mix(95.0, 38.0, e)) * (1.0 - smoothstep(0.45, 0.51, abs(para)));
                        outCol += vec3(0.76, 0.90, 1.0) * halo * (e * e * 0.72);
                    } else {
                        float t = (p - 0.62) / 0.38;
                        float e = t * t * (3.0 - 2.0 * t);
                        float halfPara = mix(0.485, 0.003, e);
                        float fade = pow(1.0 - t, 1.35);
                        float lineCore = exp(-abs(perp) * mix(220.0, 140.0, e));
                        float lineGlow = exp(-abs(perp) * mix(42.0, 26.0, e)) * 0.48;
                        float paraMask = 1.0 - smoothstep(halfPara * 0.85, halfPara + 0.012, abs(para));
                        float distC = length(vec2(centered.x * aspect, centered.y));
                        float spark = exp(-distC * 32.0) * sin(t * 3.14159) * 0.95;
                        outCol = vec3(0.86, 0.94, 1.0) * ((lineCore + lineGlow) * paraMask + spark) * fade;
                    }
                } else if (yasMode < 5.5) {
                    float e = 1.0 - pow(1.0 - p, 2.2);
                    float s = mix(1.0, 0.64, e);
                    vec2 q = (vScreen - vec2(0.5, 0.5)) / s;
                    vec2 halfBox = vec2(0.5, 0.5);
                    float rad = mix(0.01, 0.075, e);
                    vec2 dBox = abs(q) - (halfBox - vec2(rad, rad));
                    float sdf = length(max(dBox, 0.0)) + min(max(dBox.x, dBox.y), 0.0) - rad;
                    float mask = 1.0 - smoothstep(-0.006, 0.006, sdf);
                    float fade = pow(lv, 1.35);
                    if (mask > 0.001) {
                        outCol = sampleTex(q + vec2(0.5, 0.5)) * mask * fade;
                    }
                } else if (yasMode < 6.5) {
                    vec2 dc = (vScreen - vec2(0.5, 0.5)) * vec2(aspect, 1.0);
                    float d = length(dc);
                    float maxR = length(vec2(aspect * 0.5, 0.5)) + 0.04;
                    float r = maxR * pow(lv, 1.35);
                    float mask = 1.0 - smoothstep(r - 0.020, r + 0.008, d);
                    vec2 uZoom = vec2(0.5, 0.5) + (vScreen - vec2(0.5, 0.5)) * mix(0.92, 1.0, lv);
                    vec3 img = sampleTex(uZoom) * mix(0.25, 1.0, lv);
                    float rim = exp(-abs(d - r) * 58.0) * sin(lv * 3.14159) * 0.42;
                    outCol = img * mask + vec3(0.76, 0.90, 1.0) * rim;
                } else if (yasMode < 7.5) {
                    float openHalf = 0.5 * pow(lv, 1.45);
                    float ay = abs(vScreen.y - 0.5);
                    float mask = 1.0 - smoothstep(openHalf - 0.022, openHalf + 0.006, ay);
                    float edgeGlow = exp(-abs(ay - openHalf) * 70.0) * sin(lv * 3.14159) * 0.28;
                    outCol = sampleTex(vScreen) * mask * mix(0.32, 1.0, lv) + vec3(0.82, 0.92, 1.0) * edgeGlow;
                } else {
                    float off = p * 0.009;
                    vec3 c0 = sampleTex(vScreen);
                    vec3 c1 = sampleTex(vScreen + vec2(off, off));
                    vec3 c2 = sampleTex(vScreen + vec2(-off, off));
                    vec3 c3 = sampleTex(vScreen + vec2(off, -off));
                    vec3 c4 = sampleTex(vScreen + vec2(-off, -off));
                    vec3 blurred = (c0 * 2.0 + c1 + c2 + c3 + c4) / 6.0;
                    float vig = 1.0 - p * 0.55 * length(vScreen - vec2(0.5, 0.5));
                    outCol = blurred * pow(lv, 1.4) * clamp(vig, 0.0, 1.0);
                }
                gl_FragColor = vec4(clamp(outCol, 0.0, 1.0), 1.0);
            }
        """

        private fun compileShader(type: Int, src: String): Int {
            val shader = GLES20.glCreateShader(type)
            if (shader == 0) return 0
            GLES20.glShaderSource(shader, src)
            GLES20.glCompileShader(shader)
            val status = IntArray(1)
            GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
            if (status[0] == 0) {
                GLES20.glDeleteShader(shader)
                return 0
            }
            return shader
        }

        private fun buildProgram(vertSrc: String, fragSrc: String): Int {
            val vert = compileShader(GLES20.GL_VERTEX_SHADER, vertSrc)
            if (vert == 0) return 0
            val frag = compileShader(GLES20.GL_FRAGMENT_SHADER, fragSrc)
            if (frag == 0) {
                GLES20.glDeleteShader(vert)
                return 0
            }
            val prog = GLES20.glCreateProgram()
            if (prog == 0) {
                GLES20.glDeleteShader(vert)
                GLES20.glDeleteShader(frag)
                return 0
            }
            GLES20.glAttachShader(prog, vert)
            GLES20.glAttachShader(prog, frag)
            GLES20.glLinkProgram(prog)
            val linkStatus = IntArray(1)
            GLES20.glGetProgramiv(prog, GLES20.GL_LINK_STATUS, linkStatus, 0)
            GLES20.glDeleteShader(vert)
            GLES20.glDeleteShader(frag)
            if (linkStatus[0] == 0) {
                GLES20.glDeleteProgram(prog)
                return 0
            }
            return prog
        }

        private fun prepareGlUploadBitmap(src: Bitmap): Pair<Bitmap, Boolean> {
            val maxDim = max(src.width, src.height)
            val needsScale = maxDim > MAX_TEXTURE_DIM
            val needsSoftwareCopy =
                src.config == Bitmap.Config.HARDWARE || src.config != Bitmap.Config.ARGB_8888
            if (!needsScale && !needsSoftwareCopy) {
                return src to false
            }
            val base =
                if (needsSoftwareCopy) {
                    src.copy(Bitmap.Config.ARGB_8888, false) ?: return src to false
                } else {
                    src
                }
            if (!needsScale) {
                return base to true
            }
            val ratio = MAX_TEXTURE_DIM.toFloat() / maxDim.toFloat()
            val targetW = max(1, (base.width * ratio).roundToInt())
            val targetH = max(1, (base.height * ratio).roundToInt())
            val scaled = Bitmap.createScaledBitmap(base, targetW, targetH, true)
            if (base !== src && scaled !== base && !base.isRecycled) {
                base.recycle()
            }
            return scaled to true
        }

        private fun createProceduralFallbackWallpaper(): Bitmap {
            val w = 720
            val h = 1560
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)

            // Deep celestial backdrop gradient
            paint.shader =
                LinearGradient(
                    0f,
                    0f,
                    w.toFloat(),
                    h.toFloat(),
                    intArrayOf(0xFF0A1228.toInt(), 0xFF14274E.toInt(), 0xFF281E52.toInt(), 0xFF0C1524.toInt()),
                    floatArrayOf(0f, 0.35f, 0.72f, 1f),
                    Shader.TileMode.CLAMP,
                )
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)

            // Luminous aurora orbs for clear optical motion cues across all 8 modes
            paint.shader =
                RadialGradient(
                    w * 0.28f,
                    h * 0.28f,
                    w * 0.68f,
                    intArrayOf(0xCC38BDF8.toInt(), 0x446366F1.toInt(), 0x00000000),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP,
                )
            canvas.drawCircle(w * 0.28f, h * 0.28f, w * 0.68f, paint)

            paint.shader =
                RadialGradient(
                    w * 0.78f,
                    h * 0.58f,
                    w * 0.62f,
                    intArrayOf(0xCCF472B6.toInt(), 0x448B5CF6.toInt(), 0x00000000),
                    floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP,
                )
            canvas.drawCircle(w * 0.78f, h * 0.58f, w * 0.62f, paint)

            paint.shader =
                RadialGradient(
                    w * 0.42f,
                    h * 0.82f,
                    w * 0.58f,
                    intArrayOf(0xAA2DD4BF.toInt(), 0x220EA5E9.toInt(), 0x00000000),
                    floatArrayOf(0f, 0.52f, 1f),
                    Shader.TileMode.CLAMP,
                )
            canvas.drawCircle(w * 0.42f, h * 0.82f, w * 0.58f, paint)

            // Crisp architectural horizon rings & subtle fine grid for blur/scale sharpness visibility
            paint.shader = null
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2f
            paint.color = 0x28FFFFFF
            canvas.drawCircle(w * 0.5f, h * 0.46f, w * 0.34f, paint)
            canvas.drawCircle(w * 0.5f, h * 0.46f, w * 0.48f, paint)
            paint.strokeWidth = 1.5f
            paint.color = 0x16FFFFFF
            for (i in 1..6) {
                val y = h * (i / 7f)
                canvas.drawLine(w * 0.08f, y, w * 0.92f, y, paint)
            }
            return bmp
        }
    }
}
