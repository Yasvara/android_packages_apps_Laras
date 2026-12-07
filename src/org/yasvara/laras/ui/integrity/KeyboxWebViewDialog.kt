/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.laras.ui.integrity

import android.annotation.SuppressLint
import android.graphics.PixelFormat
import android.graphics.drawable.ColorDrawable
import android.os.Message
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import org.yasvara.laras.R
import org.yasvara.laras.data.integrity.KeyboxProvider
import java.io.ByteArrayInputStream
import java.util.Collections
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Interactive in-app WebView for keybox.kowx712.cc so the user can complete the site's
 * verification and tap Download; Laras captures the resulting single-use download URL
 * (including window.open / target="_blank" popups used by the site) and runs its
 * standard XML + attestation validation before installing.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun KeyboxWebViewDialog(
    onDismiss: () -> Unit,
    onOpenExternalBrowser: () -> Unit,
    onCapturedDownload: (url: String, cookies: String?, userAgent: String?) -> Unit,
) {
    val latestOnCaptured by rememberUpdatedState(onCapturedDownload)
    // Measure Activity's system bar insets before entering Dialog's separate window so
    // status/navigation bars never overlap the top bar on Android 15/16 edge-to-edge.
    val parentSystemBars = WindowInsets.systemBars.asPaddingValues()
    val surfaceColor = MaterialTheme.colorScheme.surface
    val surfaceArgb = surfaceColor.toArgb()
    val lightSystemBars = surfaceColor.luminance() >= 0.5f

    var progress by remember { mutableIntStateOf(0) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    val downloadCaptured = remember { AtomicBoolean(false) }
    val activePopups = remember { Collections.synchronizedList(mutableListOf<WebView>()) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        // Make the Dialog window opaque so Chromium's WebView compositor does not smear
        // tiles over backdrop-filter elements while scrolling.
        val dialogView = LocalView.current
        SideEffect {
            val window = (dialogView.parent as? DialogWindowProvider)?.window ?: return@SideEffect
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            window.setDimAmount(0f)
            window.setFormat(PixelFormat.OPAQUE)
            window.setBackgroundDrawable(ColorDrawable(surfaceArgb))
            WindowCompat.setDecorFitsSystemWindows(window, false)
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = lightSystemBars
                isAppearanceLightNavigationBars = lightSystemBars
            }
        }

        BackHandler {
            val view = webViewRef
            if (view != null && view.canGoBack()) {
                view.goBack()
            } else {
                onDismiss()
            }
        }

        Surface(
            modifier = Modifier.fillMaxSize(),
            color = surfaceColor,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(parentSystemBars),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp).testTag("keybox_webview_close"),
                    ) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.cancel),
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.keybox_webview_title),
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = KeyboxProvider.KOWX_HOST,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(
                        onClick = {
                            downloadCaptured.set(false)
                            webViewRef?.reload()
                        },
                        modifier = Modifier.size(48.dp).testTag("keybox_webview_refresh"),
                    ) {
                        Icon(
                            Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.keybox_webview_reload),
                        )
                    }
                    IconButton(
                        onClick = onOpenExternalBrowser,
                        modifier = Modifier.size(48.dp).testTag("keybox_webview_external"),
                    ) {
                        Icon(
                            Icons.Rounded.Link,
                            contentDescription = stringResource(R.string.keybox_kowx_open_browser),
                        )
                    }
                }

                // Fixed 2.dp slot so progress updates never shift the WebView bounds.
                Box(
                    modifier = Modifier.fillMaxWidth().height(2.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (progress in 1..99) {
                        LinearProgressIndicator(
                            progress = { progress / 100f },
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        HorizontalDivider()
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.keybox_webview_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clipToBounds(),
                ) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { context ->
                            WebView(context).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                )
                                setBackgroundColor(surfaceArgb)
                                overScrollMode = View.OVER_SCROLL_NEVER
                                settings.apply {
                                    // Required for the keybox.kowx712.cc SPA and interactive Turnstile widget.
                                    javaScriptEnabled = true
                                    domStorageEnabled = true
                                    useWideViewPort = true
                                    loadWithOverviewMode = true
                                    textZoom = 100
                                    layoutAlgorithm = WebSettings.LayoutAlgorithm.NORMAL
                                    // The site triggers downloads via window.open("/download/<token>");
                                    // onCreateWindow intercepts and drops everything except that path.
                                    setSupportMultipleWindows(true)
                                    javaScriptCanOpenWindowsAutomatically = true
                                    // Harden against local file/content access and mixed content.
                                    allowFileAccess = false
                                    allowContentAccess = false
                                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                    builtInZoomControls = false
                                    displayZoomControls = false
                                }
                                val webView = this
                                CookieManager.getInstance().apply {
                                    setAcceptCookie(true)
                                    setAcceptThirdPartyCookies(webView, true)
                                }

                                fun emptyNoContent() = WebResourceResponse(
                                    "text/plain",
                                    "utf-8",
                                    204,
                                    "No Content",
                                    emptyMap(),
                                    ByteArrayInputStream(ByteArray(0)),
                                )

                                fun captureOnce(url: String, explicitUa: String? = null) {
                                    if (!KeyboxProvider.isSafeKowxDownloadUrl(url)) return
                                    if (!downloadCaptured.compareAndSet(false, true)) return
                                    post {
                                        val cookies = runCatching {
                                            CookieManager.getInstance().getCookie(url)
                                        }.getOrNull()
                                        val ua = explicitUa ?: settings.userAgentString
                                        latestOnCaptured(url, cookies, ua)
                                    }
                                }

                                fun disposePopup(popup: WebView?) {
                                    if (popup == null) return
                                    activePopups.remove(popup)
                                    popup.post {
                                        runCatching {
                                            popup.stopLoading()
                                            popup.setDownloadListener(null)
                                            popup.destroy()
                                        }
                                    }
                                }

                                webChromeClient = object : WebChromeClient() {
                                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                        progress = newProgress
                                    }

                                    override fun onCreateWindow(
                                        view: WebView?,
                                        isDialog: Boolean,
                                        isUserGesture: Boolean,
                                        resultMsg: Message?,
                                    ): Boolean {
                                        val hostView = view ?: return false
                                        val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                                        // Unattached popup inspector strictly to catch window.open("/download/<token>").
                                        val popup = WebView(hostView.context).apply {
                                            settings.allowFileAccess = false
                                            settings.allowContentAccess = false
                                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                            webViewClient = object : WebViewClient() {
                                                override fun shouldOverrideUrlLoading(
                                                    popupView: WebView?,
                                                    request: WebResourceRequest?,
                                                ): Boolean {
                                                    val target = request?.url?.toString().orEmpty()
                                                    if (target.startsWith("about:")) return false
                                                    if (KeyboxProvider.isSafeKowxDownloadUrl(target)) {
                                                        captureOnce(target)
                                                    }
                                                    disposePopup(popupView)
                                                    return true
                                                }

                                                override fun shouldInterceptRequest(
                                                    popupView: WebView?,
                                                    request: WebResourceRequest?,
                                                ): WebResourceResponse? {
                                                    val target = request?.url?.toString().orEmpty()
                                                    if (target.startsWith("about:")) return null
                                                    if (request?.method.equals("GET", ignoreCase = true) &&
                                                        KeyboxProvider.isSafeKowxDownloadUrl(target)
                                                    ) {
                                                        captureOnce(target)
                                                        disposePopup(popupView)
                                                        return emptyNoContent()
                                                    }
                                                    if (request?.isForMainFrame == true) {
                                                        disposePopup(popupView)
                                                    }
                                                    return emptyNoContent()
                                                }
                                            }
                                            setDownloadListener { url, ua, _, _, _ ->
                                                captureOnce(url, ua)
                                                disposePopup(this)
                                            }
                                        }
                                        activePopups.add(popup)
                                        // Guarantee cleanup even if a script opens an empty window.
                                        popup.postDelayed({ disposePopup(popup) }, 8_000L)
                                        transport.webView = popup
                                        resultMsg.sendToTarget()
                                        return true
                                    }
                                }

                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                    ): Boolean {
                                        val url = request?.url?.toString().orEmpty()
                                        if (KeyboxProvider.isSafeKowxDownloadUrl(url)) {
                                            captureOnce(url)
                                            return true
                                        }
                                        // Confine top-level navigation strictly to https://keybox.kowx712.cc.
                                        return request?.isForMainFrame == true &&
                                            !KeyboxProvider.isAllowedKowxPageUrl(url)
                                    }

                                    override fun shouldInterceptRequest(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                    ): WebResourceResponse? {
                                        val url = request?.url?.toString().orEmpty()
                                        if (request?.method.equals("GET", ignoreCase = true) &&
                                            KeyboxProvider.isSafeKowxDownloadUrl(url)
                                        ) {
                                            // Intercept before WebView consumes the single-use download token.
                                            captureOnce(url)
                                            return emptyNoContent()
                                        }
                                        return null
                                    }
                                }

                                setDownloadListener { url, userAgent, _, _, _ ->
                                    captureOnce(url, userAgent)
                                }

                                webViewRef = this
                                loadUrl(KeyboxProvider.KOWX_WEBSITE_URL)
                            }
                        },
                    )
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            val popups = synchronized(activePopups) {
                activePopups.toList().also { activePopups.clear() }
            }
            popups.forEach { popup ->
                runCatching {
                    popup.stopLoading()
                    popup.setDownloadListener(null)
                    popup.destroy()
                }
            }
            webViewRef?.let { view ->
                view.stopLoading()
                view.setDownloadListener(null)
                view.loadUrl("about:blank")
                view.clearHistory()
                view.clearFormData()
                view.removeAllViews()
                view.destroy()
            }
            webViewRef = null
        }
    }
}
