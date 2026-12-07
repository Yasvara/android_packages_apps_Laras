/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.yasvara.laras.ui.preview

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.util.Log
import android.view.SurfaceControlViewHost.SurfacePackage
import android.view.SurfaceView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.PathParser
import androidx.core.os.bundleOf
import kotlin.concurrent.thread
import org.json.JSONObject
import org.yasvara.laras.catalog.Element
import org.yasvara.laras.catalog.Prefs
import org.yasvara.laras.data.PrefSnapshot

/**
 * A session with the launcher's own home screen preview: the launcher lays out
 * and draws its real workspace and dock into a surface Laras embeds, the way the stock wallpaper
 * picker does, so icon shapes and packs show exactly as they will. The launcher follows the
 * applied `yasvara_theme`, so a change shows in the preview as it lands.
 */
class HomeRenderer(context: Context) : PreviewSession {
    private val context = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private var surfacePackage: SurfacePackage? = null
    private var callback: Messenger? = null
    private var host: WallpaperSurfaceView? = null
    private var requested = false
    private var closed = false

    /** False when no launcher offers a preview; the canvas then says so. */
    var available by mutableStateOf(true)
        private set

    override fun attach(view: WallpaperSurfaceView) {
        host = view
        val rendered = surfacePackage
        if (rendered != null) view.embed(rendered) else request(view)
    }

    override fun detach(view: WallpaperSurfaceView) {
        if (host === view) host = null
    }

    fun close() {
        closed = true
        send(MESSAGE_DESTROY)
        surfacePackage?.release()
        surfacePackage = null
        callback = null
    }

    private fun request(view: SurfaceView) {
        if (requested) return
        val token = view.hostToken ?: return
        val authority = Launcher.authority(context) ?: run {
            available = false
            return
        }
        requested = true
        val bounds = view.context.getSystemService(android.view.WindowManager::class.java)
            .maximumWindowMetrics.bounds
        val request = bundleOf(
            KEY_HOST_TOKEN to token,
            KEY_WIDTH to bounds.width(),
            KEY_HEIGHT to bounds.height(),
            KEY_DISPLAY_ID to view.display.displayId,
        )
        // The launcher builds the preview before answering; keep that wait off the UI thread.
        thread(name = "HomePreview") {
            val result = runCatching {
                context.contentResolver.call(Uri.parse("content://$authority"), METHOD_PREVIEW, null, request)
            }.onFailure { Log.w(TAG, "Launcher preview unavailable", it) }.getOrNull()
            main.post { deliver(result) }
        }
    }

    private fun deliver(result: Bundle?) {
        @Suppress("DEPRECATION")
        val rendered = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            result?.getParcelable(KEY_SURFACE_PACKAGE, SurfacePackage::class.java)
        } else {
            result?.getParcelable(KEY_SURFACE_PACKAGE)
        }
        @Suppress("DEPRECATION")
        val messenger = (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            result?.getParcelable(KEY_CALLBACK, Message::class.java)
        } else {
            result?.getParcelable(KEY_CALLBACK)
        })?.replyTo
        if (closed) {
            messenger?.let { runCatching { it.send(Message.obtain(null, MESSAGE_DESTROY)) } }
            rendered?.release()
            return
        }
        surfacePackage = rendered
        callback = messenger
        available = rendered != null
        if (rendered != null) host?.embed(rendered)
    }

    private fun send(what: Int) {
        val messenger = callback ?: return
        runCatching { messenger.send(Message.obtain(null, what)) }
            .onFailure { Log.w(TAG, "Launcher preview went away", it) }
    }

    private companion object {
        const val TAG = "Laras"
        const val METHOD_PREVIEW = "get_preview"
        const val KEY_HOST_TOKEN = "host_token"
        const val KEY_WIDTH = "width"
        const val KEY_HEIGHT = "height"
        const val KEY_DISPLAY_ID = "display_id"
        const val KEY_SURFACE_PACKAGE = "surface_package"
        const val KEY_CALLBACK = "callback"

        /** The launcher ends the preview on a message it does not know. */
        const val MESSAGE_DESTROY = 0
    }
}

/** The default launcher and the customization provider it declares. */
object Launcher {
    private const val META_GRID_CONTROL = "com.android.launcher3.grid.control"

    /** The provider authority of the default launcher, or null when it has none. */
    fun authority(context: Context): String? = runCatching {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val info = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.resolveActivity(
                home, PackageManager.ResolveInfoFlags.of(PackageManager.GET_META_DATA.toLong()),
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.resolveActivity(home, PackageManager.GET_META_DATA)
        }?.activityInfo ?: return null
        info.metaData?.getString(META_GRID_CONTROL)
    }.getOrNull()
}

/**
 * The home screen canvas: the launcher's own preview over the home wallpaper. Tapping anywhere
 * picks the app icons, the one part of it Laras edits.
 */
@Composable
fun HomePreview(
    prefs: PrefSnapshot,
    device: DeviceState,
    onSelect: (Element?) -> Unit,
    modifier: Modifier = Modifier,
    fullScreen: Boolean = false,
) {
    val context = LocalContext.current
    val renderer = remember(context) { HomeRenderer(context) }
    DisposableEffect(renderer) { onDispose { renderer.close() } }
    val cornerDp = if (fullScreen) 0.dp else CanvasCorner
    val corner = with(LocalDensity.current) { cornerDp.toPx() }
    val tap = remember { MutableInteractionSource() }
    BoxWithConstraints(
        modifier.then(if (fullScreen) Modifier else Modifier.clip(RoundedCornerShape(cornerDp)))
    ) {
        val scale = constraints.maxWidth / device.displaySize.width.toFloat()
        KeyguardSurface(
            renderer = renderer,
            wallpaper = device.homeWallpaper,
            displaySize = device.displaySize,
            scale = scale,
            cornerRadius = corner,
            modifier = Modifier.fillMaxSize(),
        )
        if (!renderer.available) {
            HomeFallbackPreview(
                themeJson = prefs[Prefs.theme],
                device = device,
                modifier = Modifier.fillMaxSize(),
            )
        }
        // Over the surface, so a tap picks the icons instead of scrolling the launcher's pages.
        Box(Modifier.fillMaxSize().clickable(tap, indication = null) { onSelect(Element.HOME_ICONS) })
    }
}

private data class SampleHomeApp(val label: String, val icon: ImageVector)

@Composable
private fun HomeFallbackPreview(
    themeJson: String?,
    device: DeviceState,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val maskPath = remember(themeJson) {
        val mask = themeJson?.let { runCatching { JSONObject(it).optString("iconMask") }.getOrNull() }
            ?.takeIf { it.isNotBlank() }
        mask?.let { runCatching { PathParser.createPathFromPathData(it).asComposePath() }.getOrNull() }
    }
    val topRow = remember {
        listOf(
            SampleHomeApp("Calendar", Icons.Rounded.CalendarToday),
            SampleHomeApp("Photos", Icons.Rounded.PhotoLibrary),
            SampleHomeApp("Music", Icons.Rounded.MusicNote),
            SampleHomeApp("Weather", Icons.Rounded.WbSunny),
        )
    }
    val secondRow = remember {
        listOf(
            SampleHomeApp("Browser", Icons.Rounded.Explore),
            SampleHomeApp("Mail", Icons.Rounded.Email),
            SampleHomeApp("Camera", Icons.Rounded.CameraAlt),
            SampleHomeApp("Settings", Icons.Rounded.Settings),
        )
    }
    val dockRow = remember {
        listOf(
            Icons.Rounded.Call,
            Icons.Rounded.ChatBubble,
            Icons.Rounded.Explore,
            Icons.Rounded.CameraAlt,
        )
    }

    Box(modifier.background(colors.surfaceContainerLowest)) {
        (device.homeWallpaper ?: device.wallpaper)?.let { bmp ->
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.24f)))
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 96.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Subtle "At a Glance" header mimicking stock AOSP Launcher3
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Friday, Dec 5",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Medium,
                    color = Color.White,
                )
                Text(
                    text = "24° · Mostly clear",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.85f),
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(22.dp)) {
                SampleIconRow(topRow, maskPath, colors.primaryContainer, colors.onPrimaryContainer)
                SampleIconRow(secondRow, maskPath, colors.secondaryContainer, colors.onSecondaryContainer)
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    dockRow.forEach { ic ->
                        ShapedAppBadge(
                            icon = ic,
                            maskPath = maskPath,
                            container = colors.tertiaryContainer,
                            content = colors.onTertiaryContainer,
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceContainerHigh.copy(alpha = 0.88f))
                        .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                        .padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        Icons.Rounded.Search,
                        contentDescription = null,
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = "Search apps & web",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun SampleIconRow(
    apps: List<SampleHomeApp>,
    maskPath: Path?,
    container: Color,
    content: Color,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        apps.forEach { app ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ShapedAppBadge(app.icon, maskPath, container, content)
                Text(
                    text = app.label,
                    fontSize = 11.sp,
                    color = Color.White,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun ShapedAppBadge(
    icon: ImageVector,
    maskPath: Path?,
    container: Color,
    content: Color,
) {
    Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) {
        Spacer(
            Modifier.fillMaxSize().drawWithCache {
                val scaled = maskPath?.let { mask ->
                    Path().apply {
                        addPath(mask)
                        transform(Matrix().apply { scale(size.width / 100f, size.height / 100f) })
                    }
                }
                onDrawBehind {
                    if (scaled != null) drawPath(scaled, container) else drawCircle(container)
                }
            },
        )
        Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(24.dp))
    }
}
