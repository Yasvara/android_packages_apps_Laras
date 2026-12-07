/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.laras.data.integrity

import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.util.concurrent.Executors
import java.util.concurrent.FutureTask
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Opt-in keybox providers:
 * - Evoker (evoker.qzz.io): direct one-tap HTTPS fetch.
 * - KOWX712 (keybox.kowx712.cc): interactive WebView verification followed by a
 *   strictly validated HTTPS download from its single-use /download/ endpoint.
 *
 * Neither provider is ever invoked by loading a screen, a timer, or a boot receiver.
 */
internal object KeyboxProvider {
    const val EVOKER_HOST = "evoker.qzz.io"
    const val EVOKER_URL = "https://evoker.qzz.io/key"

    const val KOWX_HOST = "keybox.kowx712.cc"
    const val KOWX_WEBSITE_URL = "https://keybox.kowx712.cc/"

    private const val DEFAULT_USER_AGENT = "Yasvara-Laras"
    private const val SOCKET_TIMEOUT_MS = 10_000
    private const val TOTAL_TIMEOUT_MS = 30_000L

    private val SAFE_KOWX_DOWNLOAD_PATH = Regex("^/(?:api/)?download/[A-Za-z0-9._/-]{1,160}$")

    private val executor = Executors.newSingleThreadExecutor { task ->
        Thread(task, "Laras-Keybox").apply { isDaemon = true }
    }

    /** True only for HTTPS pages on keybox.kowx712.cc without custom ports or embedded credentials. */
    fun isAllowedKowxPageUrl(raw: String): Boolean {
        val parsed = runCatching { URL(raw) }.getOrNull() ?: return false
        return parsed.protocol.equals("https", ignoreCase = true) &&
            parsed.host.equals(KOWX_HOST, ignoreCase = true) &&
            (parsed.port == -1 || parsed.port == 443) &&
            parsed.userInfo == null
    }

    /** True only for single-use keybox download endpoints on keybox.kowx712.cc. */
    fun isSafeKowxDownloadUrl(raw: String): Boolean {
        if (!isAllowedKowxPageUrl(raw)) return false
        val path = runCatching { URL(raw).path }.getOrNull() ?: return false
        return SAFE_KOWX_DOWNLOAD_PATH.matches(path) &&
            !path.contains("..") &&
            !path.contains("//")
    }

    suspend fun fetchEvoker(): String = runCancellableFetch(
        url = EVOKER_URL,
        expectedHost = EVOKER_HOST,
        cookieHeader = "",
        userAgent = DEFAULT_USER_AGENT,
        referer = null,
    )

    suspend fun fetchKowxDownload(
        url: String,
        cookieHeader: String?,
        userAgent: String?,
    ): String {
        if (!isSafeKowxDownloadUrl(url)) {
            throw FetchException(FetchFailure(FailureKind.OTHER))
        }
        return runCancellableFetch(
            url = url,
            expectedHost = KOWX_HOST,
            cookieHeader = sanitizeHeaderValue(cookieHeader, maxLength = 4096),
            userAgent = sanitizeHeaderValue(userAgent, maxLength = 256).ifEmpty { DEFAULT_USER_AGENT },
            referer = KOWX_WEBSITE_URL,
        )
    }

    private suspend fun runCancellableFetch(
        url: String,
        expectedHost: String,
        cookieHeader: String,
        userAgent: String,
        referer: String?,
    ): String = withTimeoutOrNull(TOTAL_TIMEOUT_MS) {
        suspendCancellableCoroutine { continuation ->
            val connection = AtomicReference<HttpsURLConnection?>()
            // A cancellable continuation bounds the caller even if platform DNS blocks. The
            // single worker also bounds resources; cancelled/late results can never import.
            val task = FutureTask<Unit> {
                try {
                    val text = downloadXml(
                        url = url,
                        expectedHost = expectedHost,
                        cookieHeader = cookieHeader,
                        userAgent = userAgent,
                        referer = referer,
                        connection = connection,
                    ) { continuation.isActive }
                    continuation.resume(text)
                } catch (e: Exception) {
                    continuation.resumeWithException(
                        when (e) {
                            is FetchException -> e
                            is UnknownHostException -> FetchException(FetchFailure(FailureKind.DNS))
                            is SocketTimeoutException -> FetchException(FetchFailure(FailureKind.TIMEOUT))
                            is SSLException -> FetchException(FetchFailure(FailureKind.TLS))
                            else -> FetchException(FetchFailure(FailureKind.OTHER))
                        },
                    )
                } finally {
                    connection.getAndSet(null)?.disconnect()
                }
            }
            continuation.invokeOnCancellation {
                task.cancel(true)
                connection.getAndSet(null)?.disconnect()
            }
            executor.execute(task)
        }
    } ?: throw FetchException(FetchFailure(FailureKind.TIMEOUT))

    private fun downloadXml(
        url: String,
        expectedHost: String,
        cookieHeader: String,
        userAgent: String,
        referer: String?,
        connection: AtomicReference<HttpsURLConnection?>,
        active: () -> Boolean,
    ): String {
        val parsed = URL(url)
        if (!parsed.protocol.equals("https", ignoreCase = true) ||
            !parsed.host.equals(expectedHost, ignoreCase = true) ||
            (parsed.port != -1 && parsed.port != 443) ||
            parsed.userInfo != null
        ) {
            throw FetchException(FetchFailure(FailureKind.OTHER))
        }
        val conn = (parsed.openConnection() as HttpsURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = SOCKET_TIMEOUT_MS
            readTimeout = SOCKET_TIMEOUT_MS
            instanceFollowRedirects = false
            useCaches = false
            setRequestProperty("User-Agent", userAgent)
            setRequestProperty("Accept", "application/xml, text/xml, */*")
            setRequestProperty("Accept-Encoding", "identity")
            setRequestProperty("Cache-Control", "no-cache, no-store")
            if (referer != null) {
                setRequestProperty("Referer", referer)
            }
            if (cookieHeader.isNotEmpty()) {
                setRequestProperty("Cookie", cookieHeader)
            }
        }
        connection.set(conn)
        if (!active()) throw IOException("cancelled")
        val code = conn.responseCode
        if (code != HttpsURLConnection.HTTP_OK) {
            throw FetchException(FetchFailure(FailureKind.HTTP, code.toString()))
        }
        if (conn.contentLengthLong > KeyboxPayload.MAX_BYTES) {
            throw FetchException(FetchFailure(FailureKind.TOO_LARGE))
        }
        val out = ByteArrayOutputStream()
        conn.inputStream.use { input ->
            val buffer = ByteArray(4096)
            while (true) {
                if (!active()) throw IOException("cancelled")
                val count = input.read(buffer)
                if (count < 0) break
                if (out.size() + count > KeyboxPayload.MAX_BYTES) {
                    throw FetchException(FetchFailure(FailureKind.TOO_LARGE))
                }
                out.write(buffer, 0, count)
            }
        }
        // Decoding and cryptographic validation are shared with manual import, not a
        // provider-specific shortcut. Neither the response nor exceptions are logged.
        return KeyboxPayload.utf8(out.toByteArray())
    }

    private fun sanitizeHeaderValue(raw: String?, maxLength: Int): String {
        if (raw.isNullOrBlank()) return ""
        val cleaned = buildString(raw.length.coerceAtMost(maxLength)) {
            for (ch in raw) {
                if (length >= maxLength) break
                if (ch >= ' ' && ch != '\u007F') append(ch)
            }
        }
        return cleaned.trim()
    }
}
