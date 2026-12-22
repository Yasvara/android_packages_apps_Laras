/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.laras.ui.unduh

import android.app.DownloadManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.yasvara.laras.R
import org.yasvara.laras.data.unduh.UnduhNotificationService
import org.yasvara.laras.data.unduh.UnduhRepository
import org.yasvara.laras.data.unduh.UnduhSettings
import org.yasvara.laras.data.unduh.UnduhTask
import org.yasvara.laras.data.unduh.UnduhShortcuts
import org.yasvara.laras.ui.components.LarasBadge
import org.yasvara.laras.ui.components.LarasEmptyState
import org.yasvara.laras.ui.components.LarasIconCircle
import org.yasvara.laras.ui.components.LarasModalSheet
import org.yasvara.laras.ui.components.LarasSectionHeader
import org.yasvara.laras.ui.components.LarasShapes
import org.yasvara.laras.ui.components.LarasSpacing
import org.yasvara.laras.ui.components.LarasSurfaces
import org.yasvara.laras.ui.components.LarasSwitchRow
import org.yasvara.laras.ui.components.LarasTabBar
import org.yasvara.laras.ui.components.Tone
import org.yasvara.laras.ui.components.groupedShape
import org.yasvara.laras.ui.components.larasStickyControls
import org.yasvara.laras.ui.screens.Page
import kotlin.math.roundToInt

enum class UnduhTab {
    DOWNLOADS,
    SETTINGS,
}

enum class UnduhFilter(val icon: ImageVector) {
    ALL(Icons.Rounded.GridView),
    ACTIVE(Icons.Rounded.Download),
    TORRENTS(Icons.Rounded.Share),
    DONE(Icons.Rounded.CheckCircle),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UnduhScreen(
    onBack: () -> Unit,
    pendingUri: String? = null,
    onPendingConsumed: () -> Unit = {},
) {
    val context = LocalContext.current
    val repo = remember { UnduhRepository(context) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var tab by rememberSaveable { mutableStateOf(UnduhTab.DOWNLOADS) }
    var filter by rememberSaveable { mutableStateOf(UnduhFilter.ALL) }
    var daemonOnline by remember { mutableStateOf(false) }
    var tasks by remember { mutableStateOf<List<UnduhTask>>(emptyList()) }
    var settings by remember { mutableStateOf(repo.readSettings()) }
    var drawerEnabled by remember { mutableStateOf(UnduhShortcuts.isDrawerEnabled(context)) }
    var showAddSheet by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<UnduhTask?>(null) }
    var refreshTick by remember { mutableIntStateOf(0) }

    fun triggerRefresh() {
        refreshTick++
    }

    fun submitUri(rawUri: String, segments: Int = settings.segments) {
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                if (rawUri.startsWith("content://", ignoreCase = true)) {
                    repo.startTorrentFromContentUri(Uri.parse(rawUri), segments)
                } else {
                    repo.startDownload(rawUri, segments)
                }
            }
            if (res.ok) {
                UnduhNotificationService.startMonitoring(context)
                triggerRefresh()
                snackbar.showSnackbar(context.getString(R.string.unduh_toast_started))
            } else {
                snackbar.showSnackbar(context.getString(R.string.unduh_toast_failed, res.error))
            }
        }
    }

    val torrentPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            submitUri(uri.toString(), settings.segments)
        }
    }

    // Auto-start any magnet: / .torrent / shared URL handed to UnduhActivity.
    LaunchedEffect(pendingUri) {
        if (!pendingUri.isNullOrBlank()) {
            onPendingConsumed()
            submitUri(pendingUri, settings.segments)
        }
    }

    // Lifecycle-aware polling: completely paused in background (0% CPU),
    // 750ms while a download is actively running, 5s when idle/paused on screen.
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner, refreshTick) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                val (online, merged) = withContext(Dispatchers.IO) { repo.listCombinedTasks() }
                daemonOnline = online
                tasks = merged
                val hasRunning = merged.any { it.isRunning }
                if (hasRunning) {
                    UnduhNotificationService.startMonitoring(context)
                }
                delay(if (hasRunning) 750L else 5000L)
            }
        }
    }

    val activeTasks = remember(tasks) { tasks.filter { it.isActive } }
    val torrentTasks = remember(tasks) { tasks.filter { it.isTorrent } }
    val completedTasks = remember(tasks) { tasks.filter { it.isCompleted } }
    val totalSpeed = remember(activeTasks) { activeTasks.sumOf { if (it.isRunning) it.speedBps else 0L } }

    val filteredTasks = remember(tasks, filter) {
        when (filter) {
            UnduhFilter.ALL -> tasks
            UnduhFilter.ACTIVE -> tasks.filter { it.isActive }
            UnduhFilter.TORRENTS -> tasks.filter { it.isTorrent }
            UnduhFilter.DONE -> tasks.filter { it.isCompleted }
        }
    }

    Page(
        title = if (tab == UnduhTab.SETTINGS) {
            stringResource(R.string.unduh_tab_settings)
        } else {
            stringResource(R.string.unduh_title)
        },
        onBack = {
            if (tab == UnduhTab.SETTINGS) {
                tab = UnduhTab.DOWNLOADS
            } else {
                onBack()
            }
        },
        snackbarHostState = snackbar,
        actions = {
            if (tab == UnduhTab.DOWNLOADS) {
                IconButton(onClick = { showAddSheet = true }) {
                    Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.unduh_action_new))
                }
                IconButton(onClick = {
                    torrentPicker.launch(arrayOf("application/x-bittorrent", "application/octet-stream", "*/*"))
                }) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = stringResource(R.string.unduh_action_open_torrent))
                }
                IconButton(onClick = { tab = UnduhTab.SETTINGS }) {
                    Icon(Icons.Rounded.Settings, contentDescription = stringResource(R.string.unduh_tab_settings))
                }
                if (UnduhShortcuts.isPinSupported(context)) {
                    IconButton(onClick = {
                        if (UnduhShortcuts.requestPin(context)) {
                            Toast.makeText(context, R.string.unduh_toast_pinned, Toast.LENGTH_SHORT).show()
                        }
                    }) {
                        Icon(Icons.Rounded.Star, contentDescription = stringResource(R.string.unduh_action_pin))
                    }
                }
            }
        },
    ) {
        when (tab) {
            UnduhTab.DOWNLOADS -> {
                larasStickyControls(key = "unduh_filter_tabs") {
                    LarasTabBar(
                        tabs = UnduhFilter.entries,
                        selected = filter,
                        label = { f ->
                            when (f) {
                                UnduhFilter.ALL -> stringResource(R.string.unduh_filter_all)
                                UnduhFilter.ACTIVE -> stringResource(R.string.unduh_filter_active)
                                UnduhFilter.TORRENTS -> stringResource(R.string.unduh_filter_torrents)
                                UnduhFilter.DONE -> stringResource(R.string.unduh_filter_done)
                            }
                        },
                        onSelect = { filter = it },
                    )
                }

                item(key = "unduh_summary_bar") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        val headerText = buildString {
                            append(
                                when (filter) {
                                    UnduhFilter.ALL -> stringResource(R.string.unduh_tab_downloads)
                                    UnduhFilter.ACTIVE -> stringResource(R.string.unduh_filter_active)
                                    UnduhFilter.TORRENTS -> stringResource(R.string.unduh_filter_torrents)
                                    UnduhFilter.DONE -> stringResource(R.string.unduh_filter_done)
                                },
                            )
                            append(" (${filteredTasks.size})")
                            if (totalSpeed > 0L) {
                                append(" · ")
                                append(UnduhNotificationService.formatSpeed(totalSpeed))
                            }
                        }
                        Text(
                            text = headerText,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (tasks.any { !it.isActive }) {
                            Text(
                                text = stringResource(R.string.unduh_action_clear_done),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        scope.launch {
                                            withContext(Dispatchers.IO) { repo.clearHistory() }
                                            triggerRefresh()
                                        }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }

                if (filteredTasks.isEmpty()) {
                    item(key = "unduh_empty") {
                        LarasEmptyState(
                            title = stringResource(R.string.unduh_empty_title),
                            body = stringResource(R.string.unduh_empty_body),
                            icon = Icons.Rounded.Download,
                            actionLabel = stringResource(R.string.unduh_action_new),
                            onAction = { showAddSheet = true },
                        )
                    }
                } else {
                    itemsIndexed(
                        items = filteredTasks,
                        key = { _, it -> "${it.id}_${it.fromHistory}_${it.uri.hashCode()}" },
                    ) { index, task ->
                        UnduhTaskRow(
                            task = task,
                            shape = groupedShape(index, filteredTasks.size),
                            onPause = {
                                scope.launch {
                                    withContext(Dispatchers.IO) { repo.pause(task.id) }
                                    triggerRefresh()
                                }
                            },
                            onResume = {
                                scope.launch {
                                    withContext(Dispatchers.IO) { repo.resume(task.id) }
                                    UnduhNotificationService.startMonitoring(context)
                                    triggerRefresh()
                                }
                            },
                            onRetry = {
                                if (task.uri.isNotBlank()) {
                                    submitUri(task.uri, settings.segments)
                                }
                            },
                            onCancel = {
                                scope.launch {
                                    withContext(Dispatchers.IO) { repo.cancel(task.id) }
                                    triggerRefresh()
                                }
                            },
                            onCopyLink = {
                                val cm = context.getSystemService(ClipboardManager::class.java)
                                cm?.setPrimaryClip(ClipData.newPlainText("Unduh link", task.uri))
                                Toast.makeText(context, R.string.unduh_toast_link_copied, Toast.LENGTH_SHORT).show()
                            },
                            onRequestDelete = { deleteTarget = task },
                            onOpenDownloads = {
                                runCatching {
                                    context.startActivity(
                                        Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                    )
                                }
                            },
                        )
                    }
                }
            }

            UnduhTab.SETTINGS -> {
                item(key = "unduh_set_engine_hdr") {
                    LarasSectionHeader(title = stringResource(R.string.unduh_tab_settings))
                }

                item(key = "unduh_set_toggles") {
                    Column(verticalArrangement = Arrangement.spacedBy(LarasSpacing.ItemGap)) {
                        LarasSwitchRow(
                            title = stringResource(R.string.unduh_setting_enabled),
                            summary = stringResource(R.string.unduh_setting_enabled_sub),
                            checked = settings.enabled,
                            onCheckedChange = { v ->
                                repo.setEnabled(v)
                                settings = repo.readSettings()
                            },
                            leading = {
                                LarasIconCircle(
                                    icon = Icons.Rounded.Bolt,
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            },
                            shape = groupedShape(0, 3),
                        )
                        LarasSwitchRow(
                            title = stringResource(R.string.unduh_setting_browser_hook),
                            summary = stringResource(R.string.unduh_setting_browser_hook_sub),
                            checked = settings.browserHook,
                            onCheckedChange = { v ->
                                repo.setBrowserHook(v)
                                settings = repo.readSettings()
                            },
                            leading = {
                                LarasIconCircle(
                                    icon = Icons.Rounded.Share,
                                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                )
                            },
                            shape = groupedShape(1, 3),
                        )
                        LarasSwitchRow(
                            title = stringResource(R.string.unduh_setting_drawer),
                            summary = stringResource(R.string.unduh_setting_drawer_sub),
                            checked = drawerEnabled,
                            onCheckedChange = { v ->
                                UnduhShortcuts.setDrawerEnabled(context, v)
                                drawerEnabled = v
                            },
                            leading = {
                                LarasIconCircle(
                                    icon = Icons.Rounded.Apps,
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                            },
                            shape = groupedShape(2, 3),
                        )
                    }
                }

                item(key = "unduh_set_segments") {
                    Surface(modifier = Modifier.fillMaxWidth(), shape = LarasShapes.Card, color = LarasSurfaces.card) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        Icons.Rounded.Tune,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                    Text(
                                        stringResource(R.string.unduh_setting_segments),
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                }
                                LarasBadge(text = "${settings.segments}×", tone = Tone.GOOD)
                            }
                            Text(
                                stringResource(R.string.unduh_setting_segments_sub, settings.segments),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            var sliderSegs by remember(settings.segments) {
                                mutableIntStateOf(settings.segments)
                            }
                            Slider(
                                value = sliderSegs.toFloat(),
                                onValueChange = { raw ->
                                    val segs = raw.roundToInt().coerceIn(1, 16)
                                    if (segs != sliderSegs) {
                                        sliderSegs = segs
                                        settings = settings.copy(segments = segs)
                                    }
                                },
                                onValueChangeFinished = {
                                    val committed = sliderSegs
                                    scope.launch(Dispatchers.IO) {
                                        repo.setSegments(committed)
                                    }
                                },
                                valueRange = 1f..16f,
                                steps = 14,
                            )
                        }
                    }
                }

                item(key = "unduh_set_min_bytes") {
                    val presets = listOf(
                        256L * 1024L to "256 KB",
                        1024L * 1024L to "1 MB",
                        5L * 1024L * 1024L to "5 MB",
                        10L * 1024L * 1024L to "10 MB",
                    )
                    Surface(modifier = Modifier.fillMaxWidth(), shape = LarasShapes.Card, color = LarasSurfaces.card) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                stringResource(R.string.unduh_setting_min_bytes),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                stringResource(R.string.unduh_setting_min_bytes_sub),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                presets.forEach { (bytes, label) ->
                                    FilterChip(
                                        selected = settings.minOffloadBytes == bytes,
                                        onClick = {
                                            repo.setMinOffloadBytes(bytes)
                                            settings = repo.readSettings()
                                        },
                                        label = { Text(label) },
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "unduh_set_diag") {
                    Surface(modifier = Modifier.fillMaxWidth(), shape = LarasShapes.Card, color = LarasSurfaces.card) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    stringResource(R.string.unduh_setting_engine_title),
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                LarasBadge(
                                    text = stringResource(
                                        if (daemonOnline) R.string.unduh_daemon_online
                                        else R.string.unduh_daemon_idle,
                                    ),
                                    tone = if (daemonOnline) Tone.GOOD else Tone.NEUTRAL,
                                )
                            }
                            Text(
                                stringResource(R.string.unduh_setting_engine_sub),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            FilledTonalButton(
                                onClick = {
                                    scope.launch {
                                        val ok = withContext(Dispatchers.IO) { repo.ping() }
                                        daemonOnline = ok
                                        snackbar.showSnackbar(
                                            context.getString(
                                                if (ok) R.string.unduh_daemon_ping_ok
                                                else R.string.unduh_daemon_ping_fail,
                                            ),
                                        )
                                    }
                                },
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.unduh_action_ping))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddSheet) {
        UnduhAddSheet(
            defaultSegments = settings.segments,
            onDismiss = { showAddSheet = false },
            onPickTorrent = {
                showAddSheet = false
                torrentPicker.launch(arrayOf("application/x-bittorrent", "application/octet-stream", "*/*"))
            },
            onSubmit = { uri, segs ->
                val trimmed = uri.trim()
                val valid = trimmed.startsWith("http://", ignoreCase = true) ||
                    trimmed.startsWith("https://", ignoreCase = true) ||
                    trimmed.startsWith("magnet:", ignoreCase = true) ||
                    trimmed.endsWith(".torrent", ignoreCase = true)
                if (!valid) {
                    Toast.makeText(context, R.string.unduh_toast_invalid_uri, Toast.LENGTH_SHORT).show()
                } else {
                    showAddSheet = false
                    submitUri(trimmed, segs)
                }
            },
        )
    }

    deleteTarget?.let { target ->
        val canDeleteFile = !target.isTorrent &&
            target.output.trimEnd('/').let { out ->
                out.isNotEmpty() && !out.endsWith("/Download") && !out.endsWith("/Downloads")
            }
        var alsoDeleteFile by remember(target.id) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(stringResource(R.string.unduh_delete_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.unduh_delete_body, target.displayName))
                    if (canDeleteFile) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { alsoDeleteFile = !alsoDeleteFile }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Checkbox(
                                checked = alsoDeleteFile,
                                onCheckedChange = { alsoDeleteFile = it },
                            )
                            Text(
                                text = stringResource(R.string.unduh_delete_also_file),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val delFile = canDeleteFile && alsoDeleteFile
                        deleteTarget = null
                        scope.launch {
                            withContext(Dispatchers.IO) { repo.removeTask(target, delFile) }
                            triggerRefresh()
                            Toast.makeText(context, R.string.unduh_toast_deleted, Toast.LENGTH_SHORT).show()
                        }
                    },
                ) {
                    Text(
                        stringResource(R.string.unduh_action_delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(stringResource(R.string.unduh_action_cancel))
                }
            },
        )
    }
}

@Composable
private fun UnduhTaskRow(
    task: UnduhTask,
    shape: androidx.compose.ui.graphics.Shape,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
    onCopyLink: () -> Unit,
    onRequestDelete: () -> Unit,
    onOpenDownloads: () -> Unit,
) {
    val context = LocalContext.current
    var menuExpanded by remember { mutableStateOf(false) }

    val statusColor = when (task.status) {
        "running" -> MaterialTheme.colorScheme.primary
        "completed" -> MaterialTheme.colorScheme.primary
        "paused" -> MaterialTheme.colorScheme.tertiary
        "failed" -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val statusLabel = when (task.status) {
        "running" -> if (task.total == 0L && task.downloaded == 0L && task.isTorrent) {
            stringResource(R.string.unduh_status_metadata)
        } else {
            stringResource(R.string.unduh_status_running)
        }
        "paused" -> stringResource(R.string.unduh_status_paused)
        "completed" -> stringResource(R.string.unduh_status_completed)
        "canceled" -> stringResource(R.string.unduh_status_canceled)
        "failed" -> if (task.error.isNotBlank()) {
            "${stringResource(R.string.unduh_status_failed)} · ${task.error}"
        } else {
            stringResource(R.string.unduh_status_failed)
        }
        else -> task.status
    }

    val sizeLine = buildString {
        when {
            task.total > 0L -> append(
                "${Formatter.formatShortFileSize(context, task.downloaded)} / ${Formatter.formatShortFileSize(context, task.total)}",
            )
            task.downloaded > 0L -> append(Formatter.formatShortFileSize(context, task.downloaded))
            else -> append("0 B")
        }
        if (task.isRunning && task.speedBps > 0L) {
            append(" · ")
            append(UnduhNotificationService.formatSpeed(task.speedBps))
            if (task.total > task.downloaded) {
                append(" · ")
                append(UnduhNotificationService.formatEta((task.total - task.downloaded) / task.speedBps))
            }
        } else if (task.isTorrent) {
            append(" · ")
            append(stringResource(R.string.unduh_kind_torrent))
        }
    }

    val pctInt = task.progressFraction?.let { (it * 100f).roundToInt().coerceIn(0, 100) }
    val pctLabel = when {
        task.isCompleted -> "100%"
        pctInt != null -> "$pctInt%"
        else -> ""
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable { menuExpanded = true },
        shape = shape,
        color = LarasSurfaces.card,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Compact 36dp type badge
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        when {
                            task.status == "failed" -> MaterialTheme.colorScheme.errorContainer
                            task.isTorrent -> MaterialTheme.colorScheme.tertiaryContainer
                            else -> MaterialTheme.colorScheme.primaryContainer
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (task.isTorrent) Icons.Rounded.Share else Icons.Rounded.Download,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = when {
                        task.status == "failed" -> MaterialTheme.colorScheme.onErrorContainer
                        task.isTorrent -> MaterialTheme.colorScheme.onTertiaryContainer
                        else -> MaterialTheme.colorScheme.onPrimaryContainer
                    },
                )
            }

            // Center: 2-line readable title + size/speed + status/pct + 3dp progress bar
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = task.displayName,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Medium,
                        lineHeight = 18.sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                Text(
                    text = sizeLine,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (pctLabel.isNotEmpty()) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = pctLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }

                // Thin 3dp progress bar
                val frac = task.progressFraction
                if (task.isRunning && frac == null) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        strokeCap = StrokeCap.Round,
                    )
                } else {
                    val target = when {
                        task.isCompleted -> 1f
                        frac != null -> frac
                        else -> 0f
                    }
                    val anim by animateFloatAsState(
                        targetValue = target,
                        animationSpec = tween(220),
                        label = "unduh_row_progress",
                    )
                    val barColor = when (task.status) {
                        "running", "completed" -> MaterialTheme.colorScheme.primary
                        "failed" -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                    }
                    LinearProgressIndicator(
                        progress = { anim },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = barColor,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        strokeCap = StrokeCap.Round,
                    )
                }
            }

            // Compact trailing primary action + overflow menu
            Row(verticalAlignment = Alignment.CenterVertically) {
                when {
                    task.isRunning -> {
                        IconButton(onClick = onPause, modifier = Modifier.size(34.dp)) {
                            Icon(
                                Icons.Rounded.Pause,
                                contentDescription = stringResource(R.string.unduh_action_pause),
                                modifier = Modifier.size(19.dp),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    task.isPaused -> {
                        IconButton(onClick = onResume, modifier = Modifier.size(34.dp)) {
                            Icon(
                                Icons.Rounded.PlayArrow,
                                contentDescription = stringResource(R.string.unduh_action_resume),
                                modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    task.isCompleted -> {
                        IconButton(onClick = onOpenDownloads, modifier = Modifier.size(34.dp)) {
                            Icon(
                                Icons.Rounded.FolderOpen,
                                contentDescription = stringResource(R.string.unduh_action_open_folder),
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    task.uri.isNotBlank() -> {
                        IconButton(onClick = onRetry, modifier = Modifier.size(34.dp)) {
                            Icon(
                                Icons.Rounded.Refresh,
                                contentDescription = stringResource(R.string.unduh_action_resume),
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }

                Box {
                    IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(30.dp)) {
                        Icon(
                            Icons.Rounded.MoreVert,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        if (task.isRunning) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.unduh_action_pause)) },
                                leadingIcon = { Icon(Icons.Rounded.Pause, null, Modifier.size(18.dp)) },
                                onClick = {
                                    menuExpanded = false
                                    onPause()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.unduh_action_cancel)) },
                                leadingIcon = { Icon(Icons.Rounded.Close, null, Modifier.size(18.dp)) },
                                onClick = {
                                    menuExpanded = false
                                    onCancel()
                                },
                            )
                        } else if (task.isPaused) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.unduh_action_resume)) },
                                leadingIcon = { Icon(Icons.Rounded.PlayArrow, null, Modifier.size(18.dp)) },
                                onClick = {
                                    menuExpanded = false
                                    onResume()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.unduh_action_cancel)) },
                                leadingIcon = { Icon(Icons.Rounded.Close, null, Modifier.size(18.dp)) },
                                onClick = {
                                    menuExpanded = false
                                    onCancel()
                                },
                            )
                        } else {
                            if (task.isCompleted) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.unduh_action_open_folder)) },
                                    leadingIcon = { Icon(Icons.Rounded.FolderOpen, null, Modifier.size(18.dp)) },
                                    onClick = {
                                        menuExpanded = false
                                        onOpenDownloads()
                                    },
                                )
                            } else if (task.uri.isNotBlank()) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.unduh_action_resume)) },
                                    leadingIcon = { Icon(Icons.Rounded.Refresh, null, Modifier.size(18.dp)) },
                                    onClick = {
                                        menuExpanded = false
                                        onRetry()
                                    },
                                )
                            }
                        }
                        if (task.uri.isNotBlank()) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.unduh_action_copy_link)) },
                                leadingIcon = { Icon(Icons.Rounded.ContentCopy, null, Modifier.size(18.dp)) },
                                onClick = {
                                    menuExpanded = false
                                    onCopyLink()
                                },
                            )
                        }
                        if (!task.isActive) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        stringResource(R.string.unduh_action_delete),
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        null,
                                        Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onRequestDelete()
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnduhAddSheet(
    defaultSegments: Int,
    onDismiss: () -> Unit,
    onPickTorrent: () -> Unit,
    onSubmit: (uri: String, segments: Int) -> Unit,
) {
    val context = LocalContext.current
    var url by rememberSaveable { mutableStateOf("") }
    var segments by rememberSaveable { mutableIntStateOf(defaultSegments) }

    LarasModalSheet(onDismiss = onDismiss) {
        Text(
            text = stringResource(R.string.unduh_sheet_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = stringResource(R.string.unduh_sheet_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        OutlinedTextField(
            value = url,
            onValueChange = { url = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.unduh_sheet_url_label)) },
            placeholder = { Text(stringResource(R.string.unduh_sheet_url_placeholder)) },
            singleLine = false,
            maxLines = 3,
            trailingIcon = {
                IconButton(onClick = {
                    val cm = context.getSystemService(ClipboardManager::class.java)
                    val clip = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim()
                    if (!clip.isNullOrEmpty()) url = clip
                }) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = stringResource(R.string.unduh_action_paste))
                }
            },
        )

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = stringResource(R.string.unduh_sheet_segments_label),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(4, 8, 12, 16).forEach { seg ->
                    FilterChip(
                        selected = segments == seg,
                        onClick = { segments = seg },
                        label = { Text("${seg}×") },
                    )
                }
            }
        }

        Text(
            text = stringResource(R.string.unduh_sheet_dest_label),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FilledTonalButton(
                onClick = onPickTorrent,
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.unduh_action_open_torrent))
            }
            Button(
                onClick = { onSubmit(url, segments) },
                enabled = url.isNotBlank(),
                modifier = Modifier.weight(1f),
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.unduh_action_start))
            }
        }
    }
}
