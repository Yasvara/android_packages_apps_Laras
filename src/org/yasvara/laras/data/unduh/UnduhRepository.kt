/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.laras.data.unduh

import android.content.Context
import android.net.LocalSocket
import android.net.LocalSocketAddress
import android.net.Uri
import android.os.Environment
import android.os.SystemProperties
import android.provider.OpenableColumns
import android.provider.Settings
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

data class UnduhTask(
    val id: Long,
    val kind: String, // "http" | "torrent"
    val uri: String,
    val output: String,
    val status: String, // "running" | "paused" | "completed" | "canceled" | "failed"
    val downloaded: Long,
    val total: Long,
    val speedBps: Long,
    val activeWorkers: Int,
    val elapsedMs: Long,
    val error: String = "",
    val fromHistory: Boolean = false,
) {
    val isTorrent: Boolean
        get() = kind.equals("torrent", ignoreCase = true) ||
            uri.startsWith("magnet:", ignoreCase = true) ||
            uri.endsWith(".torrent", ignoreCase = true)

    val isActive: Boolean
        get() = status == "running" || status == "paused"

    val isRunning: Boolean
        get() = status == "running"

    val isPaused: Boolean
        get() = status == "paused"

    val isCompleted: Boolean
        get() = status == "completed"

    val progressFraction: Float?
        get() = when {
            isCompleted -> 1f
            total > 0L -> (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
            else -> null
        }

    val displayName: String
        get() {
            if (isTorrent && uri.startsWith("magnet:", ignoreCase = true)) {
                val dn = Regex("[?&]dn=([^&]+)").find(uri)?.groupValues?.getOrNull(1)
                if (!dn.isNullOrBlank()) {
                    return runCatching { URLDecoder.decode(dn, "UTF-8") }.getOrDefault(dn)
                }
            }
            val cleanOut = output.trimEnd('/')
            val outName = cleanOut.substringAfterLast('/')
            if (outName.isNotBlank() && !outName.equals("Download", ignoreCase = true)) {
                return outName
            }
            val fromUri = uri.substringBefore('?').substringAfterLast('/')
            if (fromUri.isNotBlank()) {
                return runCatching { URLDecoder.decode(fromUri, "UTF-8") }.getOrDefault(fromUri)
            }
            return if (isTorrent) "Torrent #$id" else "Download #$id"
        }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("kind", kind)
        put("uri", uri)
        put("output", output)
        put("status", status)
        put("downloaded", downloaded)
        put("total", total)
        put("speed_bps", speedBps)
        put("active_workers", activeWorkers)
        put("elapsed_ms", elapsedMs)
        if (error.isNotEmpty()) put("error", error)
    }

    companion object {
        fun fromJson(obj: JSONObject, fromHistory: Boolean = false): UnduhTask = UnduhTask(
            id = obj.optLong("id", 0L),
            kind = obj.optString("kind", "http"),
            uri = obj.optString("uri", ""),
            output = obj.optString("output", ""),
            status = obj.optString("status", "running"),
            downloaded = obj.optLong("downloaded", 0L),
            total = obj.optLong("total", 0L),
            speedBps = obj.optLong("speed_bps", 0L),
            activeWorkers = obj.optInt("active_workers", 0),
            elapsedMs = obj.optLong("elapsed_ms", 0L),
            error = obj.optString("error", ""),
            fromHistory = fromHistory,
        )
    }
}

data class UnduhSettings(
    val enabled: Boolean,
    val browserHook: Boolean,
    val segments: Int,
    val minOffloadBytes: Long,
)

data class UnduhStartResult(
    val ok: Boolean,
    val id: Long = 0L,
    val error: String = "",
)

/**
 * Direct client for Yasvara's native `#![no_std]` `unduhd` daemon over `/dev/socket/unduhd`,
 * plus live system-property controls and lightweight completed-history persistence.
 */
class UnduhRepository(private val context: Context) {

    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    /**
     * Reads Unduh settings from `Settings.Secure` (with fallback to `SystemProperties`)
     * because Yasvara's integrity hook (`prop_policy.rs`) hides `persist.yasvara.*` reads
     * from app UIDs while still allowing `SystemProperties.set()` to `property_service`.
     */
    fun readSettings(): UnduhSettings {
        val cr = context.contentResolver
        val enabled = runCatching {
            val v = Settings.Secure.getInt(cr, SECURE_ENABLED, -1)
            if (v == -1) SystemProperties.getBoolean(PROP_ENABLED, true) else v != 0
        }.getOrDefault(true)
        val browserHook = runCatching {
            val v = Settings.Secure.getInt(cr, SECURE_BROWSER_HOOK, -1)
            if (v == -1) SystemProperties.getBoolean(PROP_BROWSER_HOOK, true) else v != 0
        }.getOrDefault(true)
        val segments = runCatching {
            val v = Settings.Secure.getInt(cr, SECURE_SEGMENTS, -1)
            if (v == -1) SystemProperties.getInt(PROP_SEGMENTS, DEFAULT_SEGMENTS) else v
        }.getOrDefault(DEFAULT_SEGMENTS).coerceIn(1, 16)
        val minOffloadBytes = runCatching {
            val v = Settings.Secure.getLong(cr, SECURE_MIN_BYTES, -1L)
            if (v < 0L) SystemProperties.getLong(PROP_MIN_BYTES, DEFAULT_MIN_BYTES) else v
        }.getOrDefault(DEFAULT_MIN_BYTES).coerceAtLeast(0L)
        return UnduhSettings(
            enabled = enabled,
            browserHook = browserHook,
            segments = segments,
            minOffloadBytes = minOffloadBytes,
        )
    }

    fun setEnabled(enabled: Boolean) {
        runCatching {
            Settings.Secure.putInt(context.contentResolver, SECURE_ENABLED, if (enabled) 1 else 0)
        }
        setPropSafe(PROP_ENABLED, if (enabled) "true" else "false")
    }

    fun setBrowserHook(enabled: Boolean) {
        runCatching {
            Settings.Secure.putInt(context.contentResolver, SECURE_BROWSER_HOOK, if (enabled) 1 else 0)
        }
        setPropSafe(PROP_BROWSER_HOOK, if (enabled) "true" else "false")
    }

    fun setSegments(segments: Int) {
        val clamped = segments.coerceIn(1, 16)
        runCatching {
            Settings.Secure.putInt(context.contentResolver, SECURE_SEGMENTS, clamped)
        }
        setPropSafe(PROP_SEGMENTS, clamped.toString())
    }

    fun setMinOffloadBytes(bytes: Long) {
        val clamped = bytes.coerceAtLeast(0L)
        runCatching {
            Settings.Secure.putLong(context.contentResolver, SECURE_MIN_BYTES, clamped)
        }
        setPropSafe(PROP_MIN_BYTES, clamped.toString())
    }

    fun ping(): Boolean {
        val resp = sendCommand("PING") ?: return false
        return runCatching { JSONObject(resp).optBoolean("pong", false) }.getOrDefault(false)
    }

    fun listLiveTasks(): Pair<Boolean, List<UnduhTask>> {
        val resp = sendCommand("LIST") ?: return false to emptyList()
        return runCatching {
            val root = JSONObject(resp)
            if (!root.optBoolean("ok", false)) return false to emptyList()
            val arr = root.optJSONArray("tasks") ?: JSONArray()
            val list = ArrayList<UnduhTask>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                list.add(UnduhTask.fromJson(obj, fromHistory = false))
            }
            true to list.sortedByDescending { it.id }
        }.getOrElse {
            Log.w(TAG, "Failed to parse LIST response: $resp", it)
            false to emptyList()
        }
    }

    fun listCombinedTasks(): Pair<Boolean, List<UnduhTask>> {
        val (online, live) = listLiveTasks()
        if (live.isNotEmpty()) {
            recordTerminalTasks(live)
        }
        val history = loadHistory()
        val liveKeys = live.mapTo(HashSet()) { "${it.id}:${it.uri}" }
        val merged = ArrayList<UnduhTask>(live.size + history.size)
        merged.addAll(live)
        for (h in history) {
            if ("${h.id}:${h.uri}" !in liveKeys) {
                merged.add(h)
            }
        }
        return online to merged
    }

    fun startDownload(rawUri: String, segments: Int = readSettings().segments): UnduhStartResult {
        val trimmed = rawUri.trim()
        if (trimmed.isEmpty()) {
            return UnduhStartResult(ok = false, error = "Empty URI")
        }
        val isTorrent = trimmed.startsWith("magnet:", ignoreCase = true) ||
            trimmed.endsWith(".torrent", ignoreCase = true) ||
            (!trimmed.startsWith("http://", ignoreCase = true) &&
                !trimmed.startsWith("https://", ignoreCase = true) &&
                File(trimmed).isFile)

        val downloadDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        if (!downloadDir.exists()) downloadDir.mkdirs()

        val outputPath = if (isTorrent) {
            downloadDir.absolutePath
        } else {
            val fileName = deriveFilename(trimmed)
            uniqueOutputFile(downloadDir, fileName).absolutePath
        }

        val segs = segments.coerceIn(1, 16)
        val cmd = "START $segs ${sanitize(trimmed)}\t${sanitize(outputPath)}"
        val resp = sendCommand(cmd)
            ?: return UnduhStartResult(ok = false, error = "unduhd socket unavailable")

        return runCatching {
            val obj = JSONObject(resp)
            if (obj.optBoolean("ok", false)) {
                UnduhStartResult(ok = true, id = obj.optLong("id", 0L))
            } else {
                UnduhStartResult(ok = false, error = obj.optString("error", "Unknown error"))
            }
        }.getOrElse {
            UnduhStartResult(ok = false, error = it.message ?: "Invalid response")
        }
    }

    /**
     * Copies a SAF/content:// `.torrent` URI into `/sdcard/Download/.unduh_torrents/` so `unduhd`
     * can read it directly, then submits it to the BitTorrent engine.
     */
    fun startTorrentFromContentUri(contentUri: Uri, segments: Int = readSettings().segments): UnduhStartResult {
        val stagingDir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            ".unduh_torrents",
        )
        if (!stagingDir.exists()) stagingDir.mkdirs()

        val rawName = queryDisplayName(contentUri) ?: "download_${System.currentTimeMillis()}.torrent"
        val safeName = rawName.replace(Regex("[^A-Za-z0-9._-]"), "_").let {
            if (it.endsWith(".torrent", ignoreCase = true)) it else "$it.torrent"
        }
        val stagedFile = File(stagingDir, safeName)

        return try {
            val input = context.contentResolver.openInputStream(contentUri)
                ?: return UnduhStartResult(ok = false, error = "Cannot open torrent file")
            input.use { src ->
                FileOutputStream(stagedFile).use { dst ->
                    src.copyTo(dst)
                }
            }
            startDownload(stagedFile.absolutePath, segments)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to stage .torrent URI $contentUri", e)
            UnduhStartResult(ok = false, error = e.message ?: "Failed to read .torrent file")
        }
    }

    fun pause(id: Long): Boolean {
        val resp = sendCommand("PAUSE $id") ?: return false
        return runCatching { JSONObject(resp).optBoolean("ok", false) }.getOrDefault(false)
    }

    fun resume(id: Long): Boolean {
        val resp = sendCommand("RESUME $id") ?: return false
        return runCatching { JSONObject(resp).optBoolean("ok", false) }.getOrDefault(false)
    }

    fun cancel(id: Long): Boolean {
        val resp = sendCommand("CANCEL $id") ?: return false
        return runCatching { JSONObject(resp).optBoolean("ok", false) }.getOrDefault(false)
    }

    fun recordTerminalTasks(tasks: List<UnduhTask>) {
        val terminal = tasks.filter { !it.isActive }
        if (terminal.isEmpty()) return
        val existing = loadHistory().toMutableList()
        var changed = false
        for (t in terminal) {
            val idx = existing.indexOfFirst { it.id == t.id && it.uri == t.uri }
            val entry = t.copy(fromHistory = true, speedBps = 0L, activeWorkers = 0)
            if (idx >= 0) {
                if (existing[idx].status != entry.status || existing[idx].downloaded != entry.downloaded) {
                    existing[idx] = entry
                    changed = true
                }
            } else {
                existing.add(0, entry)
                changed = true
            }
        }
        if (changed) {
            saveHistory(existing.take(MAX_HISTORY))
        }
    }

    fun removeTask(task: UnduhTask, deleteFile: Boolean) {
        if (!task.fromHistory) {
            val cmd = if (deleteFile) "REMOVE_FILE ${task.id}" else "REMOVE ${task.id}"
            sendCommand(cmd)
        }
        if (deleteFile) {
            deleteLocalOutput(task.output)
        }
        removeFromHistory(task)
    }

    private fun deleteLocalOutput(rawPath: String) {
        val trimmed = rawPath.trimEnd('/')
        if (trimmed.isEmpty()) return
        val normalized = if (trimmed.startsWith("/data/media/0/")) {
            "/storage/emulated/0/" + trimmed.removePrefix("/data/media/0/")
        } else {
            trimmed
        }
        if (normalized == "/storage/emulated/0/Download" ||
            normalized == "/sdcard/Download" ||
            normalized.endsWith("/Download") ||
            normalized.endsWith("/Downloads")
        ) {
            return
        }
        runCatching {
            val f = File(normalized)
            if (f.isFile) f.delete()
            val sidecar = File("$normalized.unduh_state")
            if (sidecar.isFile) sidecar.delete()
        }
    }

    fun removeFromHistory(task: UnduhTask) {
        val filtered = loadHistory().filterNot { it.id == task.id && it.uri == task.uri }
        saveHistory(filtered)
    }

    fun clearHistory() {
        sendCommand("CLEAR")
        prefs.edit().remove(KEY_HISTORY).apply()
    }

    fun loadHistory(): List<UnduhTask> {
        val raw = prefs.getString(KEY_HISTORY, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val list = ArrayList<UnduhTask>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                list.add(UnduhTask.fromJson(obj, fromHistory = true))
            }
            list
        }.getOrDefault(emptyList())
    }

    private fun saveHistory(list: List<UnduhTask>) {
        val arr = JSONArray()
        for (item in list) arr.put(item.toJson())
        prefs.edit().putString(KEY_HISTORY, arr.toString()).apply()
    }

    private fun sendCommand(line: String): String? {
        var sock: LocalSocket? = null
        return try {
            sock = LocalSocket()
            sock.connect(LocalSocketAddress(SOCKET_NAME, LocalSocketAddress.Namespace.RESERVED))
            sock.soTimeout = SOCKET_TIMEOUT_MS
            val writer = BufferedWriter(OutputStreamWriter(sock.outputStream, StandardCharsets.UTF_8))
            writer.write(line)
            writer.write('\n'.code)
            writer.flush()
            val reader = BufferedReader(InputStreamReader(sock.inputStream, StandardCharsets.UTF_8))
            reader.readLine()
        } catch (e: Exception) {
            Log.d(TAG, "unduhd RPC '$line' failed: ${e.message}")
            null
        } finally {
            runCatching { sock?.close() }
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')
    }

    private fun extractQueryDispositionFilename(url: String): String? {
        val query = url.substringAfter('?', "").substringBefore('#')
        if (query.isEmpty()) return null
        for (pair in query.split('&')) {
            val eq = pair.indexOf('=')
            if (eq <= 0) continue
            val key = pair.substring(0, eq)
            if (!key.equals("rscd", ignoreCase = true) &&
                !key.equals("response-content-disposition", ignoreCase = true)
            ) {
                continue
            }
            val rawVal = pair.substring(eq + 1)
            val decoded = runCatching { URLDecoder.decode(rawVal, "UTF-8") }.getOrDefault(rawVal)
            var extName: String? = null
            var plainName: String? = null
            for (part in decoded.split(';')) {
                val p = part.trim()
                val peq = p.indexOf('=')
                if (peq <= 0) continue
                val pk = p.substring(0, peq).trim()
                var pv = p.substring(peq + 1).trim().trim('"')
                if (pk.equals("filename*", ignoreCase = true)) {
                    val idx = pv.indexOf("''")
                    if (idx >= 0) pv = pv.substring(idx + 2)
                    extName = runCatching { URLDecoder.decode(pv, "UTF-8") }.getOrDefault(pv)
                } else if (pk.equals("filename", ignoreCase = true)) {
                    plainName = pv
                }
            }
            val candidate = extName?.takeIf { it.isNotBlank() } ?: plainName?.takeIf { it.isNotBlank() }
            if (candidate != null) return candidate
        }
        return null
    }

    private fun deriveFilename(url: String): String {
        val fromQuery = extractQueryDispositionFilename(url)
        val raw = fromQuery ?: run {
            val pathPart = url.substringBefore('?').substringBefore('#')
            pathPart.substringAfterLast('/').trim()
        }
        val decoded = runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)
        val base = decoded.substringAfterLast('/').substringAfterLast('\\')
        val cleaned = base.replace(Regex("[^A-Za-z0-9._ -]"), "_").trim()
        return if (cleaned.isNotEmpty() && cleaned != "." && cleaned != "..") {
            cleaned
        } else {
            "unduh_${System.currentTimeMillis()}.bin"
        }
    }

    private fun uniqueOutputFile(dir: File, name: String): File {
        var candidate = File(dir, name)
        if (!candidate.exists()) return candidate
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        for (i in 1..999) {
            candidate = File(dir, "${base}_$i$ext")
            if (!candidate.exists()) return candidate
        }
        return File(dir, "${base}_${System.currentTimeMillis()}$ext")
    }

    private fun setPropSafe(key: String, value: String) {
        runCatching { SystemProperties.set(key, value) }
            .onFailure { Log.w(TAG, "SystemProperties.set($key=$value) failed", it) }
    }

    private fun sanitize(s: String): String = s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ')

    companion object {
        private const val TAG = "UnduhRepo"
        private const val SOCKET_NAME = "unduhd"
        private const val SOCKET_TIMEOUT_MS = 2500
        private const val PREFS_NAME = "unduh_history"
        private const val KEY_HISTORY = "tasks_v1"
        private const val MAX_HISTORY = 40

        const val PROP_ENABLED = "persist.yasvara.unduh.enabled"
        const val PROP_BROWSER_HOOK = "persist.yasvara.unduh.browser_hook"
        const val PROP_SEGMENTS = "persist.yasvara.unduh.segments"
        const val PROP_MIN_BYTES = "persist.yasvara.unduh.min_bytes"
        const val SECURE_ENABLED = "yasvara_unduh_enabled"
        const val SECURE_BROWSER_HOOK = "yasvara_unduh_browser_hook"
        const val SECURE_SEGMENTS = "yasvara_unduh_segments"
        const val SECURE_MIN_BYTES = "yasvara_unduh_min_bytes"
        const val DEFAULT_SEGMENTS = 8
        const val DEFAULT_MIN_BYTES = 1024L * 1024L
    }
}
