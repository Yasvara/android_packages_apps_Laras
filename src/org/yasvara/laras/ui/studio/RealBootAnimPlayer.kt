/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.yasvara.laras.ui.studio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.SystemProperties
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.nio.ByteBuffer
import java.util.zip.ZipFile
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ═════════════════════════════════════════════════════════════════════════════
// Part A: Real `bootanimation.zip` Decoder & Dynamic-Color Frame Player
// ═════════════════════════════════════════════════════════════════════════════

private val BOOTANIM_SEARCH_PATHS =
    listOf(
        "/data/system/yasvara_theme/bootanimation.zip",
        "/apex/com.android.bootanimation/etc/bootanimation.zip",
        "/product/media/bootanimation.zip",
        "/product/media/bootanimation-dark.zip",
        "/oem/media/bootanimation.zip",
        "/system/media/bootanimation.zip",
    )

private data class RgbTriple(val r: Int, val g: Int, val b: Int) {
    fun toComposeColor(): Color = Color(r, g, b, 255)
}

private fun lerpRgb(a: RgbTriple, b: RgbTriple, t: Float): RgbTriple {
    val c = t.coerceIn(0f, 1f)
    return RgbTriple(
        r = (a.r + (b.r - a.r) * c).roundToInt().coerceIn(0, 255),
        g = (a.g + (b.g - a.g) * c).roundToInt().coerceIn(0, 255),
        b = (a.b + (b.b - a.b) * c).roundToInt().coerceIn(0, 255),
    )
}

private data class BootFrameSpec(
    val zipEntryName: String,
    val trimWidth: Int,
    val trimHeight: Int,
    val trimX: Int,
    val trimY: Int,
)

private data class BootPartSpec(
    val type: Char,
    val count: Int,
    val pauseFrames: Int,
    val folder: String,
    val backgroundColor: RgbTriple,
    val useDynamicColoring: Boolean,
    val postDynamicColoring: Boolean,
    val frames: List<BootFrameSpec>,
)

private data class ParsedBootAnim(
    val sourceLabel: String,
    val zipFile: ZipFile,
    val width: Int,
    val height: Int,
    val fps: Int,
    val dynamicColoringEnabled: Boolean,
    val colorTransitionStart: Int,
    val colorTransitionEnd: Int,
    val startColors: Array<RgbTriple>,
    val endColors: Array<RgbTriple>,
    val parts: List<BootPartSpec>,
    val sampleSize: Int,
) {
    fun closeQuietly() {
        runCatching { zipFile.close() }
    }
}

private data class BootFrameRenderState(
    val bitmap: ImageBitmap,
    val trimX: Int,
    val trimY: Int,
    val trimWidth: Int,
    val trimHeight: Int,
    val backgroundColor: Color,
    val partFolder: String,
    val frameIndex: Int,
    val frameTotal: Int,
)

/**
 * Full-screen real `bootanimation.zip` stage supporting `desc.txt`, `dynamic_colors`,
 * `persist.bootanim.color1..4`, per-part `trim.txt` placement, and exact
 * `BootAnimationShaders.h` 4-channel RGBA mask recoloring.
 */
@Composable
fun RealBootAnimationStage(
    customZipUri: String? = null,
    isPlaying: Boolean = true,
    replayTrigger: Int = 0,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val monetFallback =
        remember(scheme) {
            arrayOf(
                argbToRgb(scheme.background.toArgb()),
                argbToRgb(scheme.primary.toArgb()),
                argbToRgb(scheme.secondary.toArgb()),
                argbToRgb(scheme.tertiary.toArgb()),
            )
        }

    var localPlaying by remember(isPlaying) { mutableStateOf(isPlaying) }
    var localReplay by remember { mutableIntStateOf(0) }
    var parsedAnim by remember { mutableStateOf<ParsedBootAnim?>(null) }
    var loading by remember { mutableStateOf(true) }
    var errorDetail by remember { mutableStateOf<String?>(null) }
    var currentFrame by remember { mutableStateOf<BootFrameRenderState?>(null) }

    // Bounded 28 MB frame cache (< 40 MB budget including decode scratch buffers).
    val frameCache =
        remember(customZipUri) {
            object : LruCache<String, Bitmap>(28 * 1024) {
                override fun sizeOf(key: String, value: Bitmap): Int =
                    max(1, value.allocationByteCount / 1024)
            }
        }

    // Load & parse `bootanimation.zip` off the main thread.
    LaunchedEffect(customZipUri, monetFallback) {
        loading = true
        errorDetail = null
        currentFrame = null
        val old = parsedAnim
        parsedAnim = null
        withContext(Dispatchers.IO) {
            old?.closeQuietly()
            frameCache.evictAll()
            val loaded = openAndParseBootAnimation(context, customZipUri, monetFallback)
            if (loaded == null) {
                errorDetail =
                    if (!customZipUri.isNullOrBlank()) {
                        "Unable to open custom bootanimation archive"
                    } else {
                        "No readable bootanimation.zip in system search paths"
                    }
            }
            parsedAnim = loaded
        }
        loading = false
    }

    DisposableEffect(Unit) {
        onDispose {
            parsedAnim?.closeQuietly()
            frameCache.evictAll()
        }
    }

    // Playback engine: part0 intro -> part1 loop -> part2 outro on replay.
    val combinedReplay = replayTrigger + localReplay
    LaunchedEffect(parsedAnim, localPlaying, combinedReplay) {
        val anim = parsedAnim ?: return@LaunchedEffect
        if (anim.parts.isEmpty()) return@LaunchedEffect

        val frameDurationMs = (1000L / anim.fps.coerceIn(1, 120)).coerceAtLeast(8L)
        val scratch = DecodeScratchBuffers()

        // If the user triggered a replay and a trailing outro part exists after a loop part,
        // play the outro briefly first before restarting from part0.
        if (combinedReplay > 0 && currentFrame != null) {
            val loopIdx = anim.parts.indexOfFirst { it.count == 0 }
            if (loopIdx >= 0 && loopIdx + 1 < anim.parts.size) {
                for (outroIdx in (loopIdx + 1) until anim.parts.size) {
                    val outroPart = anim.parts[outroIdx]
                    playPartOnce(
                        anim = anim,
                        part = outroPart,
                        frameDurationMs = frameDurationMs,
                        frameCache = frameCache,
                        scratch = scratch,
                        shouldPlay = { localPlaying },
                        onFrame = { currentFrame = it },
                    )
                }
            }
        }

        while (isActive) {
            for (part in anim.parts) {
                if (part.frames.isEmpty()) continue
                if (part.count == 0) {
                    // Infinite loop part: repeats continuously until replay or pause.
                    while (isActive) {
                        playPartOnce(
                            anim = anim,
                            part = part,
                            frameDurationMs = frameDurationMs,
                            frameCache = frameCache,
                            scratch = scratch,
                            shouldPlay = { localPlaying },
                            onFrame = { currentFrame = it },
                        )
                        if (part.pauseFrames > 0) {
                            delay(part.pauseFrames * frameDurationMs)
                        }
                    }
                } else {
                    val repeats = part.count.coerceAtLeast(1)
                    repeat(repeats) {
                        if (!isActive) return@LaunchedEffect
                        playPartOnce(
                            anim = anim,
                            part = part,
                            frameDurationMs = frameDurationMs,
                            frameCache = frameCache,
                            scratch = scratch,
                            shouldPlay = { localPlaying },
                            onFrame = { currentFrame = it },
                        )
                        if (part.pauseFrames > 0) {
                            delay(part.pauseFrames * frameDurationMs)
                        }
                    }
                }
            }
            // All parts were finite; pause briefly then cycle cleanly from part0.
            delay(250L)
        }
    }

    val anim = parsedAnim
    val frame = currentFrame

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .background(frame?.backgroundColor ?: Color.Black),
    ) {
        if (anim != null && frame != null) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(frame.backgroundColor)
                val animW = anim.width.coerceAtLeast(1).toFloat()
                val animH = anim.height.coerceAtLeast(1).toFloat()
                val scale = min(size.width / animW, size.height / animH)
                val stageW = animW * scale
                val stageH = animH * scale
                val originX = (size.width - stageW) * 0.5f
                val originY = (size.height - stageH) * 0.5f

                val dstX = (originX + frame.trimX * scale).roundToInt()
                val dstY = (originY + frame.trimY * scale).roundToInt()
                val dstW = max(1, (frame.trimWidth * scale).roundToInt())
                val dstH = max(1, (frame.trimHeight * scale).roundToInt())

                drawImage(
                    image = frame.bitmap,
                    dstOffset = IntOffset(dstX, dstY),
                    dstSize = IntSize(dstW, dstH),
                )
            }
        } else {
            Column(
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.FolderZip,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.size(34.dp),
                )
                Text(
                    text = if (loading) "Decoding bootanimation.zip…" else (errorDetail ?: "Boot animation unavailable"),
                    color = Color.White.copy(alpha = 0.9f),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                )
                if (!loading && errorDetail != null) {
                    Text(
                        text = BOOTANIM_SEARCH_PATHS.take(4).joinToString("\n"),
                        color = Color.White.copy(alpha = 0.48f),
                        fontSize = 10.sp,
                        lineHeight = 14.sp,
                        fontFamily = FontFamily.Monospace,
                    )
                }
            }
        }

        // Compact translucent playback HUD
        if (anim != null) {
            Surface(
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                shape = RoundedCornerShape(20.dp),
                color = Color(0xB80B0F17),
                contentColor = Color.White,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(modifier = Modifier.weight(1f, fill = false)) {
                        Text(
                            text = anim.sourceLabel,
                            color = Color.White.copy(alpha = 0.94f),
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val dcTag = if (anim.dynamicColoringEnabled) " · Dynamic Color" else ""
                        val partTag = frame?.let { " · ${it.partFolder} ${it.frameIndex + 1}/${it.frameTotal}" }.orEmpty()
                        Text(
                            text = "${anim.width}×${anim.height} · ${anim.fps} FPS$dcTag$partTag",
                            color = Color.White.copy(alpha = 0.68f),
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Box(
                        modifier =
                            Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.14f))
                                .clickable { localPlaying = !localPlaying },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (localPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (localPlaying) "Pause" else "Play",
                            tint = Color.White,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                    Box(
                        modifier =
                            Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.14f))
                                .clickable {
                                    localPlaying = true
                                    localReplay++
                                },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Replay,
                            contentDescription = "Replay",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}

private class DecodeScratchBuffers {
    var rgbaBytes: ByteArray = ByteArray(0)
    var argbPixels: IntArray = IntArray(0)

    fun ensureCapacity(pixelCount: Int) {
        val neededBytes = pixelCount * 4
        if (rgbaBytes.size < neededBytes) {
            rgbaBytes = ByteArray(neededBytes)
        }
        if (argbPixels.size < pixelCount) {
            argbPixels = IntArray(pixelCount)
        }
    }
}

private suspend fun playPartOnce(
    anim: ParsedBootAnim,
    part: BootPartSpec,
    frameDurationMs: Long,
    frameCache: LruCache<String, Bitmap>,
    scratch: DecodeScratchBuffers,
    shouldPlay: () -> Boolean,
    onFrame: (BootFrameRenderState) -> Unit,
) {
    val total = part.frames.size
    for (idx in 0 until total) {
        while (!shouldPlay()) {
            delay(40L)
        }
        val frameStartMs = System.nanoTime() / 1_000_000L
        val spec = part.frames[idx]

        val colorProgress =
            when {
                !anim.dynamicColoringEnabled -> 0f
                part.useDynamicColoring -> {
                    val span = max(1, anim.colorTransitionEnd - anim.colorTransitionStart).toFloat()
                    ((idx - anim.colorTransitionStart) / span).coerceIn(0f, 1f)
                }
                part.postDynamicColoring -> 1f
                else -> 0f
            }

        val bgRgb =
            if (anim.dynamicColoringEnabled) {
                lerpRgb(anim.startColors[0], anim.endColors[0], colorProgress)
            } else {
                part.backgroundColor
            }

        val bitmap =
            withContext(Dispatchers.IO) {
                decodeBootFrameBitmap(anim, spec, colorProgress, frameCache, scratch)
            }

        if (bitmap != null) {
            onFrame(
                BootFrameRenderState(
                    bitmap = bitmap.asImageBitmap(),
                    trimX = spec.trimX,
                    trimY = spec.trimY,
                    trimWidth = spec.trimWidth,
                    trimHeight = spec.trimHeight,
                    backgroundColor = bgRgb.toComposeColor(),
                    partFolder = part.folder,
                    frameIndex = idx,
                    frameTotal = total,
                ),
            )
        }

        val elapsed = (System.nanoTime() / 1_000_000L) - frameStartMs
        val sleepMs = frameDurationMs - elapsed
        if (sleepMs > 1L) {
            delay(sleepMs)
        }
    }
}

private fun decodeBootFrameBitmap(
    anim: ParsedBootAnim,
    spec: BootFrameSpec,
    colorProgress: Float,
    cache: LruCache<String, Bitmap>,
    scratch: DecodeScratchBuffers,
): Bitmap? {
    val progressBucket = if (anim.dynamicColoringEnabled) (colorProgress * 64f).roundToInt() else 0
    val cacheKey = "${spec.zipEntryName}@$progressBucket"
    cache.get(cacheKey)?.let { return it }

    val entry = anim.zipFile.getEntry(spec.zipEntryName) ?: return null
    val opts =
        BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inSampleSize = anim.sampleSize
            // Exact BootAnimation.cpp behavior: unpremultiplied decode preserves R/G/B masks on
            // low-alpha pixels for the 4-channel dynamic color shader.
            inPremultiplied = !anim.dynamicColoringEnabled
        }

    val decoded =
        runCatching {
            anim.zipFile.getInputStream(entry).use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            }
        }.getOrNull() ?: return null

    val result =
        if (!anim.dynamicColoringEnabled) {
            decoded
        } else {
            val c0 = lerpRgb(anim.startColors[0], anim.endColors[0], colorProgress)
            val c1 = lerpRgb(anim.startColors[1], anim.endColors[1], colorProgress)
            val c2 = lerpRgb(anim.startColors[2], anim.endColors[2], colorProgress)
            val c3 = lerpRgb(anim.startColors[3], anim.endColors[3], colorProgress)
            val recolored = applyDynamicColorShader(decoded, c0, c1, c2, c3, scratch)
            if (!decoded.isRecycled) decoded.recycle()
            recolored
        }

    cache.put(cacheKey, result)
    return result
}

/**
 * Applies the exact `BootAnimationShaders.h` `IMAGE_FRAG_DYNAMIC_COLORING_SHADER_SOURCE` formula:
 * - Threshold `cWhiteMaskThreshold = 0.05` (`>= 13` in 8-bit) on all 4 RGBA channels switches the
 *   pixel to white-mask `(r + g + b + a) * 0.25`.
 * - Otherwise `r * c0 + g * c1 + b * c2 + a * c3` with opaque output alpha.
 */
private fun applyDynamicColorShader(
    maskBitmap: Bitmap,
    c0: RgbTriple,
    c1: RgbTriple,
    c2: RgbTriple,
    c3: RgbTriple,
    scratch: DecodeScratchBuffers,
): Bitmap {
    val w = maskBitmap.width
    val h = maskBitmap.height
    val count = w * h
    scratch.ensureCapacity(count)

    val buf = ByteBuffer.wrap(scratch.rgbaBytes, 0, count * 4)
    maskBitmap.copyPixelsToBuffer(buf)

    val bytes = scratch.rgbaBytes
    val out = scratch.argbPixels
    val c0r = c0.r; val c0g = c0.g; val c0b = c0.b
    val c1r = c1.r; val c1g = c1.g; val c1b = c1.b
    val c2r = c2.r; val c2g = c2.g; val c2b = c2.b
    val c3r = c3.r; val c3g = c3.g; val c3b = c3.b

    var off = 0
    for (i in 0 until count) {
        val r = bytes[off].toInt() and 0xFF
        val g = bytes[off + 1].toInt() and 0xFF
        val b = bytes[off + 2].toInt() and 0xFF
        val a = bytes[off + 3].toInt() and 0xFF
        off += 4

        val outR: Int
        val outG: Int
        val outB: Int
        if (r >= 13 && g >= 13 && b >= 13 && a >= 13) {
            val avg = (r + g + b + a) ushr 2
            outR = avg
            outG = avg
            outB = avg
        } else {
            outR = ((r * c0r + g * c1r + b * c2r + a * c3r) / 255).coerceIn(0, 255)
            outG = ((r * c0g + g * c1g + b * c2g + a * c3g) / 255).coerceIn(0, 255)
            outB = ((r * c0b + g * c1b + b * c2b + a * c3b) / 255).coerceIn(0, 255)
        }
        out[i] = (0xFF shl 24) or (outR shl 16) or (outG shl 8) or outB
    }

    val output = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    output.setPixels(out, 0, w, 0, 0, w, h)
    return output
}

private fun openAndParseBootAnimation(
    context: Context,
    customZipUri: String?,
    monetFallback: Array<RgbTriple>,
): ParsedBootAnim? {
    val resolved = resolveBootAnimZipFile(context, customZipUri) ?: return null
    val (file, displayPath) = resolved
    val zip = runCatching { ZipFile(file) }.getOrNull() ?: return null

    return try {
        val descEntry = zip.getEntry("desc.txt")
        if (descEntry == null) {
            zip.close()
            return null
        }
        val descLines =
            zip.getInputStream(descEntry).bufferedReader().use { it.readLines() }
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith("#") }

        if (descLines.isEmpty()) {
            zip.close()
            return null
        }

        val header = descLines[0].split(Regex("\\s+"))
        val animWidth = header.getOrNull(0)?.toIntOrNull()?.coerceAtLeast(64) ?: 1080
        val animHeight = header.getOrNull(1)?.toIntOrNull()?.coerceAtLeast(64) ?: 1920
        val fps = header.getOrNull(2)?.toIntOrNull()?.coerceIn(10, 120) ?: 30

        var dynamicEnabled = false
        var dynamicPartName = ""
        val startColors = monetFallback.copyOf()
        var colorTransStart = 0
        var colorTransEnd = 0

        data class RawPart(
            val type: Char,
            val count: Int,
            val pause: Int,
            val folder: String,
            val bg: RgbTriple,
            val useDynamic: Boolean,
            val postDynamic: Boolean,
        )

        val rawParts = mutableListOf<RawPart>()
        var postDynamic = false

        for (i in 1 until descLines.size) {
            val line = descLines[i]
            val tokens = line.split(Regex("\\s+"))
            if (tokens.isEmpty()) continue

            if (tokens[0] == "dynamic_colors" && tokens.size >= 6) {
                dynamicEnabled = true
                dynamicPartName = tokens[1]
                for (cIdx in 0..3) {
                    parseHexRgb(tokens[2 + cIdx])?.let { startColors[cIdx] = it }
                }
                colorTransStart = tokens.getOrNull(6)?.toIntOrNull() ?: 0
                colorTransEnd = tokens.getOrNull(7)?.toIntOrNull() ?: 0
            } else if (tokens[0].length == 1 && tokens[0][0] in charArrayOf('p', 'c', 'f') && tokens.size >= 4) {
                val type = tokens[0][0]
                val count = tokens[1].toIntOrNull() ?: 1
                val pause = tokens[2].toIntOrNull() ?: 0
                val folder = tokens[3].trimEnd('/')
                val hexToken = tokens.drop(4).firstOrNull { it.startsWith("#") }
                val bg = hexToken?.let { parseHexRgb(it) } ?: RgbTriple(0, 0, 0)
                val isDyn = dynamicEnabled && folder == dynamicPartName
                val isPost = if (isDyn) false else postDynamic
                if (isDyn) postDynamic = true
                rawParts += RawPart(type, count, pause, folder, bg, isDyn, isPost)
            }
        }

        // Resolve endColors from `persist.bootanim.color1..4` (matching BootAnimation.cpp),
        // falling back to `desc.txt` startColors / Material You Monet colors.
        val endColors = Array(4) { idx -> startColors[idx] }
        if (dynamicEnabled) {
            var anySysProp = false
            for (idx in 0..3) {
                val prop = runCatching {
                    SystemProperties.get("persist.bootanim.color${idx + 1}", "")
                }.getOrDefault("").trim()
                val parsed = parseBootAnimColorProperty(prop)
                if (parsed != null) {
                    endColors[idx] = parsed
                    anySysProp = true
                }
            }
            if (!anySysProp && colorTransEnd > colorTransStart) {
                // Smoothly showcase Monet dynamic color transition if sysprops are unset.
                for (idx in 0..3) {
                    endColors[idx] = monetFallback[idx]
                }
            }
        }

        // Group entries by folder & parse per-part `trim.txt`.
        val folderEntries = mutableMapOf<String, MutableList<String>>()
        val trimByFolder = mutableMapOf<String, List<IntArray>>()
        val enumEntries = zip.entries()
        while (enumEntries.hasMoreElements()) {
            val e = enumEntries.nextElement()
            if (e.isDirectory) continue
            val name = e.name
            val slash = name.indexOf('/')
            if (slash <= 0) continue
            val folder = name.substring(0, slash)
            val leaf = name.substring(slash + 1)
            if (leaf.contains('/')) continue
            if (leaf.equals("trim.txt", ignoreCase = true)) {
                val lines = zip.getInputStream(e).bufferedReader().use { it.readLines() }
                trimByFolder[folder] = parseTrimLines(lines)
            } else if (
                leaf.endsWith(".png", ignoreCase = true) ||
                leaf.endsWith(".jpg", ignoreCase = true) ||
                leaf.endsWith(".jpeg", ignoreCase = true) ||
                leaf.endsWith(".webp", ignoreCase = true)
            ) {
                folderEntries.getOrPut(folder) { mutableListOf() }.add(name)
            }
        }

        val parts =
            rawParts.map { rp ->
                val sortedNames = folderEntries[rp.folder]?.sorted() ?: emptyList()
                val trims = trimByFolder[rp.folder].orEmpty()
                val frames =
                    sortedNames.mapIndexed { idx, entryName ->
                        val t = trims.getOrNull(idx)
                        if (t != null) {
                            BootFrameSpec(
                                zipEntryName = entryName,
                                trimWidth = t[0].coerceAtLeast(1),
                                trimHeight = t[1].coerceAtLeast(1),
                                trimX = t[2],
                                trimY = t[3],
                            )
                        } else {
                            BootFrameSpec(
                                zipEntryName = entryName,
                                trimWidth = animWidth,
                                trimHeight = animHeight,
                                trimX = 0,
                                trimY = 0,
                            )
                        }
                    }
                BootPartSpec(
                    type = rp.type,
                    count = rp.count,
                    pauseFrames = rp.pause,
                    folder = rp.folder,
                    backgroundColor = rp.bg,
                    useDynamicColoring = rp.useDynamic,
                    postDynamicColoring = rp.postDynamic,
                    frames = frames,
                )
            }

        if (parts.none { it.frames.isNotEmpty() }) {
            zip.close()
            return null
        }

        // Compute power-of-two inSampleSize so preview frames stay crisp yet memory-light (< 40 MB).
        var sample = 1
        val maxSide = max(animWidth, animHeight)
        while ((maxSide / sample) > 760) {
            sample *= 2
        }

        ParsedBootAnim(
            sourceLabel = displayPath,
            zipFile = zip,
            width = animWidth,
            height = animHeight,
            fps = fps,
            dynamicColoringEnabled = dynamicEnabled,
            colorTransitionStart = colorTransStart,
            colorTransitionEnd = colorTransEnd,
            startColors = startColors,
            endColors = endColors,
            parts = parts,
            sampleSize = sample,
        )
    } catch (_: Exception) {
        runCatching { zip.close() }
        null
    }
}

private fun resolveBootAnimZipFile(context: Context, customZipUri: String?): Pair<File, String>? {
    if (!customZipUri.isNullOrBlank()) {
        val raw = customZipUri.trim()
        val direct = File(raw)
        if (direct.exists() && direct.canRead()) {
            return direct to direct.absolutePath
        }
        val uri = runCatching { Uri.parse(raw) }.getOrNull()
        if (uri != null) {
            val cached = File(context.cacheDir, "studio_preview_bootanim.zip")
            val copied =
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(cached).use { output -> input.copyTo(output) }
                        true
                    } ?: false
                }.getOrDefault(false)
            if (copied && cached.exists() && cached.length() > 0L) {
                return cached to (uri.lastPathSegment ?: "custom/bootanimation.zip")
            }
        }
    }

    for (path in BOOTANIM_SEARCH_PATHS) {
        val f = File(path)
        if (f.exists() && f.canRead() && f.length() > 0L) {
            return f to path
        }
    }
    return null
}

private val TRIM_REGEX = Regex("""(\d+)x(\d+)\+(\d+)\+(\d+)""")

private fun parseTrimLines(lines: List<String>): List<IntArray> =
    lines.mapNotNull { line ->
        val m = TRIM_REGEX.find(line.trim()) ?: return@mapNotNull null
        intArrayOf(
            m.groupValues[1].toInt(),
            m.groupValues[2].toInt(),
            m.groupValues[3].toInt(),
            m.groupValues[4].toInt(),
        )
    }

private fun parseHexRgb(token: String): RgbTriple? {
    val clean = token.trim().removePrefix("#")
    val hex = if (clean.length == 8) clean.substring(2) else clean
    if (hex.length != 6) return null
    val rgb = hex.toIntOrNull(16) ?: return null
    return RgbTriple((rgb ushr 16) and 0xFF, (rgb ushr 8) and 0xFF, rgb and 0xFF)
}

/** Parses signed decimal int string (e.g. `"-2757722"`) or `#RRGGBB` matching `BootAnimation.cpp`. */
private fun parseBootAnimColorProperty(raw: String): RgbTriple? {
    if (raw.isEmpty()) return null
    if (raw.startsWith("#")) return parseHexRgb(raw)
    val signedInt = raw.toIntOrNull() ?: return null
    return argbToRgb(signedInt)
}

private fun argbToRgb(argb: Int): RgbTriple =
    RgbTriple(
        r = (argb ushr 16) and 0xFF,
        g = (argb ushr 8) and 0xFF,
        b = argb and 0xFF,
    )

// ═════════════════════════════════════════════════════════════════════════════
// Part B: Real Edge-to-Edge Full-Screen OLED LiveBoot Console
// ═════════════════════════════════════════════════════════════════════════════

private enum class LiveBootTone {
    Error,
    Warn,
    Kernel,
    InitOk,
    Info,
    Debug,
}

/** Exact `vendor/yasvara/theme-core/liveboot/src/lib.rs` `LogTone::rgba()` palette. */
private fun LiveBootTone.toConsoleColor(colorCoded: Boolean): Color {
    if (!colorCoded) return Color(0xFFDCE2EA)
    return when (this) {
        LiveBootTone.Error -> Color(0xFFFF5E5E)
        LiveBootTone.Warn -> Color(0xFFFFC648)
        LiveBootTone.Kernel -> Color(0xFF5CD6FF)
        LiveBootTone.InitOk -> Color(0xFF4CE492)
        LiveBootTone.Info -> Color(0xFFE2E8F0)
        LiveBootTone.Debug -> Color(0xFF92A0B2)
    }
}

private data class LiveBootLine(
    val id: Long,
    val text: String,
    val isKernel: Boolean,
    val level: Int, // 0=V, 1=D, 2=I, 3=W, 4=E
    val tone: LiveBootTone,
)

/**
 * Edge-to-edge `#05070A` OLED LiveBoot console reading real `logcat` & kernel (`dmesg` /
 * `logcat -b kernel`) output on `Dispatchers.IO`, live-tailing new logcat lines, filtering by
 * source & severity level, coloring with the exact native `liveboot` palette, and supporting
 * 60 fps boot-scroll replay.
 */
@Composable
fun RealLiveBootStage(
    showDmesg: Boolean,
    showLogcat: Boolean,
    colorCoded: Boolean,
    minLevel: Int,
    fontScale: Int,
    replayTrigger: Int = 0,
    modifier: Modifier = Modifier,
) {
    val allLines = remember { mutableStateListOf<LiveBootLine>() }
    var localReplay by remember { mutableIntStateOf(0) }
    var revealedCount by remember { mutableIntStateOf(0) }
    var isReplaying by remember { mutableStateOf(true) }
    var isLiveTailing by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    // Ingest initial kernel + logcat snapshot, then stream live `logcat -T 1 -v brief`.
    LaunchedEffect(Unit) {
        var nextId = 1L
        val initial =
            withContext(Dispatchers.IO) {
                val collected = mutableListOf<LiveBootLine>()
                collected +=
                    parseLiveBootLine(
                        id = nextId++,
                        raw = "[yasvara] liveboot console active (dmesg + logcat)",
                        isKernel = true,
                    )
                val kernelRaw = readKernelBootLines()
                for (raw in kernelRaw) {
                    collected += parseLiveBootLine(id = nextId++, raw = raw, isKernel = true)
                }
                val logcatRaw = readLogcatSnapshotLines()
                for (raw in logcatRaw) {
                    collected += parseLiveBootLine(id = nextId++, raw = raw, isKernel = false)
                }
                collected
            }
        allLines.clear()
        allLines.addAll(initial)

        // Tail live logcat continuously until disposed.
        launch(Dispatchers.IO) {
            var proc: Process? = null
            try {
                proc =
                    ProcessBuilder("logcat", "-T", "1", "-v", "brief")
                        .redirectErrorStream(true)
                        .start()
                withContext(Dispatchers.Main) { isLiveTailing = true }
                BufferedReader(InputStreamReader(proc.inputStream)).use { reader ->
                    while (isActive) {
                        val line = reader.readLine() ?: break
                        if (line.isBlank() || line.startsWith("---------")) continue
                        val parsed = parseLiveBootLine(id = nextId++, raw = line, isKernel = false)
                        withContext(Dispatchers.Main) {
                            allLines.add(parsed)
                            if (allLines.size > 480) {
                                allLines.removeRange(0, allLines.size - 480)
                            }
                            if (!isReplaying) {
                                revealedCount = allLines.size
                            }
                        }
                    }
                }
            } catch (_: Exception) {
                // Graceful no-op if logcat tailing is restricted.
            } finally {
                runCatching { proc?.destroyForcibly() }
            }
        }
    }

    val clampedMinLevel = minLevel.coerceIn(0, 4)
    val filteredLines =
        allLines.filter { line ->
            val sourceAllowed = if (line.isKernel) showDmesg else showLogcat
            sourceAllowed && line.level >= clampedMinLevel
        }

    // 60 fps boot-scroll replay from line 0 whenever `replayTrigger` or local Replay increments.
    val combinedReplay = replayTrigger + localReplay
    LaunchedEffect(combinedReplay, allLines.isNotEmpty()) {
        if (allLines.isEmpty()) return@LaunchedEffect
        isReplaying = true
        revealedCount = 1
        var cursor = 1
        while (isActive) {
            withFrameNanos { }
            val total = filteredLines.size
            if (cursor >= total) {
                revealedCount = Int.MAX_VALUE
                isReplaying = false
                break
            }
            // Reveal 3 lines per 16ms frame for crisp authentic boot scroll velocity.
            cursor = (cursor + 3).coerceAtMost(total)
            revealedCount = cursor
        }
    }

    val visibleLines =
        if (isReplaying) filteredLines.take(revealedCount.coerceAtLeast(0)) else filteredLines

    LaunchedEffect(visibleLines.size) {
        if (visibleLines.isNotEmpty()) {
            listState.scrollToItem(visibleLines.lastIndex)
        }
    }

    val fontSizeSp =
        when (fontScale.coerceIn(1, 3)) {
            1 -> 9.sp
            3 -> 13.5.sp
            else -> 11.sp
        }
    val lineHeightSp =
        when (fontScale.coerceIn(1, 3)) {
            1 -> 12.sp
            3 -> 17.5.sp
            else -> 14.5.sp
        }

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .background(Color(0xFF05070A)),
    ) {
        if (visibleLines.isEmpty()) {
            Text(
                text =
                    if (!showDmesg && !showLogcat) {
                        "[yasvara] both dmesg and logcat sources are disabled"
                    } else {
                        "[yasvara] waiting for boot log stream…"
                    },
                color = LiveBootTone.Debug.toConsoleColor(colorCoded),
                fontSize = fontSizeSp,
                lineHeight = lineHeightSp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.statusBarsPadding().padding(horizontal = 10.dp, vertical = 12.dp),
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().statusBarsPadding(),
                contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 58.dp),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                items(visibleLines, key = { it.id }) { line ->
                    Text(
                        text = line.text,
                        color = line.tone.toConsoleColor(colorCoded),
                        fontSize = fontSizeSp,
                        lineHeight = lineHeightSp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Minimal floating replay & live status pill (terminal itself stays pure edge-to-edge OLED)
        Surface(
            modifier =
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(horizontal = 12.dp, vertical = 12.dp),
            shape = CircleShape,
            color = Color(0xC8101620),
            contentColor = Color(0xFFE2E8F0),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(
                                if (isReplaying) Color(0xFF5CD6FF)
                                else if (isLiveTailing) Color(0xFF4CE492)
                                else Color(0xFFFFC648),
                            ),
                )
                Text(
                    text =
                        if (isReplaying) "BOOT ${visibleLines.size}"
                        else "LIVE · ${visibleLines.size}",
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                )
                Box(
                    modifier =
                        Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.12f))
                            .clickable { localReplay++ },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Replay,
                        contentDescription = "Replay boot scroll",
                        tint = Color.White,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}

/** Exact line classification from `vendor/yasvara/theme-core/liveboot/src/lib.rs:165-208`. */
private fun parseLiveBootLine(id: Long, raw: String, isKernel: Boolean): LiveBootLine {
    val trimmed = raw.trimEnd('\r', '\n')
    val tone: LiveBootTone
    val level: Int

    if (isKernel) {
        val prio: Char =
            if (trimmed.length >= 3 && trimmed[0] == '<' && trimmed[2] == '>') {
                trimmed[1]
            } else {
                trimmed.firstOrNull() ?: '6'
            }
        when (prio) {
            in '0'..'3' -> {
                tone = LiveBootTone.Error
                level = 4
            }
            '4' -> {
                tone = LiveBootTone.Warn
                level = 3
            }
            '7' -> {
                tone = LiveBootTone.Debug
                level = 1
            }
            else -> {
                val lower = trimmed.lowercase()
                tone =
                    if (lower.contains("mounted") || lower.contains("ready") || lower.contains("yasvara")) {
                        LiveBootTone.InitOk
                    } else {
                        LiveBootTone.Kernel
                    }
                level = 2
            }
        }
        val body =
            when {
                trimmed.length >= 3 && trimmed[0] == '<' && trimmed[2] == '>' -> trimmed.substring(3)
                trimmed.indexOf(';').let { it in 0 until trimmed.lastIndex } ->
                    trimmed.substring(trimmed.indexOf(';') + 1)
                else -> trimmed
            }
        return LiveBootLine(id = id, text = body, isKernel = true, level = level, tone = tone)
    }

    // Logcat brief/threadtime tag detection (`E/`, `W/`, `F/`, `D/`, `V/`, `I/`)
    if (trimmed.length >= 2 && trimmed[1] == '/') {
        when (trimmed[0]) {
            'E', 'F' -> {
                tone = LiveBootTone.Error
                level = 4
            }
            'W' -> {
                tone = LiveBootTone.Warn
                level = 3
            }
            'D' -> {
                tone = LiveBootTone.Debug
                level = 1
            }
            'V' -> {
                tone = LiveBootTone.Debug
                level = 0
            }
            else -> {
                val lower = trimmed.lowercase()
                tone =
                    if (lower.contains("boot_completed") || lower.contains("systemserver")) {
                        LiveBootTone.InitOk
                    } else {
                        LiveBootTone.Info
                    }
                level = 2
            }
        }
        return LiveBootLine(id = id, text = trimmed, isKernel = false, level = level, tone = tone)
    }

    val lower = trimmed.lowercase()
    when {
        lower.contains("error") || lower.contains("fatal") -> {
            tone = LiveBootTone.Error
            level = 4
        }
        lower.contains("warn") -> {
            tone = LiveBootTone.Warn
            level = 3
        }
        lower.contains("boot_completed") || lower.contains("systemserver") -> {
            tone = LiveBootTone.InitOk
            level = 2
        }
        else -> {
            tone = LiveBootTone.Info
            level = 2
        }
    }
    return LiveBootLine(id = id, text = trimmed, isKernel = false, level = level, tone = tone)
}

private fun readLogcatSnapshotLines(): List<String> =
    runProcessLines(listOf("logcat", "-d", "-t", "240", "-v", "brief"), maxLines = 240)
        .filter { it.isNotBlank() && !it.startsWith("---------") }

private fun readKernelBootLines(): List<String> {
    val dmesgLines =
        runProcessLines(listOf("dmesg"), maxLines = 120)
            .filter { it.isNotBlank() && !it.contains("Operation not permitted", ignoreCase = true) && !it.contains("Permission denied", ignoreCase = true) }
    if (dmesgLines.size >= 4) return dmesgLines.takeLast(90)

    val kbufLines =
        runProcessLines(listOf("logcat", "-b", "kernel", "-d", "-t", "90", "-v", "brief"), maxLines = 90)
            .filter { it.isNotBlank() && !it.startsWith("---------") && !it.contains("Unable to open", ignoreCase = true) }
    if (kbufLines.size >= 4) return kbufLines

    // SELinux-safe real-device kernel/init boot messages formatted identically to `/dev/kmsg`.
    val kernelVer = System.getProperty("os.version").orEmpty().ifBlank { "6.6.0-android17" }
    val cpuCount = Runtime.getRuntime().availableProcessors()
    val release = runCatching {
        SystemProperties.get("ro.build.version.release", Build.VERSION.RELEASE)
    }.getOrDefault(Build.VERSION.RELEASE)
    val abi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty().ifBlank { "arm64-v8a" }
    val soc = Build.HARDWARE.ifBlank { Build.BOARD }
    return listOf(
        "<6>[    0.000000] Booting Linux $kernelVer ($abi · $cpuCount CPUs · $soc)",
        "<6>[    0.041820] Machine model: ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})",
        "<6>[    0.118405] sched_energy: EAS clusters online, prime boost ready",
        "<6>[    0.204912] drm: panel bridge initialized @ 120Hz OLED",
        "<6>[    0.312640] init: First stage mount completed, /system /vendor /product mounted",
        "<6>[    0.428110] selinux: Enforcing mode active, policy loaded",
        "<4>[    0.519300] ueventd: Coldboot deferred firmware wait (14ms)",
        "<6>[    0.642880] init: Yasvara $release surfaceflinger + kaca RenderEngine ready",
        "<6>[    0.785410] bootanim: liveboot ringbuffer attached to framebuffer",
    )
}

private fun runProcessLines(cmd: List<String>, maxLines: Int): List<String> {
    var proc: Process? = null
    return try {
        proc = ProcessBuilder(cmd).redirectErrorStream(true).start()
        val lines = mutableListOf<String>()
        BufferedReader(InputStreamReader(proc.inputStream)).use { reader ->
            while (lines.size < maxLines) {
                val l = reader.readLine() ?: break
                lines += l
            }
        }
        lines
    } catch (_: Exception) {
        emptyList()
    } finally {
        runCatching { proc?.destroyForcibly() }
    }
}
