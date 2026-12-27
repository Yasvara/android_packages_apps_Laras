/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.laras.ui.unduh

import android.app.DownloadManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.media.ThumbnailUtils
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.text.format.Formatter
import android.util.LruCache
import android.util.Size
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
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
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import java.io.File
import java.util.Locale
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
    var deleteGroupTarget by remember { mutableStateOf<UnduhListEntry.MultiPartGroup?>(null) }
    var groupMultiParts by rememberSaveable { mutableStateOf(true) }
    val expandedGroups = remember { mutableStateMapOf<String, Boolean>() }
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

    val groupedEntries = remember(filteredTasks) { buildDisplayEntries(filteredTasks, grouped = true) }
    val hasMultiPartGroups = remember(groupedEntries) {
        groupedEntries.any { it is UnduhListEntry.MultiPartGroup }
    }
    val displayEntries = remember(filteredTasks, groupedEntries, groupMultiParts) {
        if (groupMultiParts) groupedEntries else buildDisplayEntries(filteredTasks, grouped = false)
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            if (hasMultiPartGroups) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (groupMultiParts) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                                    },
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { groupMultiParts = !groupMultiParts },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            Icons.Rounded.Layers,
                                            contentDescription = null,
                                            modifier = Modifier.size(13.dp),
                                            tint = if (groupMultiParts) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                        )
                                        Text(
                                            text = stringResource(
                                                if (groupMultiParts) R.string.unduh_group_toggle_on
                                                else R.string.unduh_group_toggle_off,
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Medium,
                                            color = if (groupMultiParts) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                        )
                                    }
                                }
                            }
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
                }

                if (displayEntries.isEmpty()) {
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
                        items = displayEntries,
                        key = { _, entry -> entry.stableKey },
                    ) { index, entry ->
                        val itemShape = groupedShape(index, displayEntries.size)
                        val openDownloadsFolder: () -> Unit = {
                            runCatching {
                                context.startActivity(
                                    Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            }
                        }
                        when (entry) {
                            is UnduhListEntry.Single -> {
                                val task = entry.task
                                UnduhTaskRow(
                                    task = task,
                                    shape = itemShape,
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
                                    onOpenFile = { openDownloadedFile(context, task, forceChooser = false) },
                                    onOpenWith = { openDownloadedFile(context, task, forceChooser = true) },
                                    onOpenDownloads = openDownloadsFolder,
                                )
                            }

                            is UnduhListEntry.MultiPartGroup -> {
                                val isExpanded = expandedGroups[entry.groupKey] ?: false
                                UnduhPartGroupCard(
                                    group = entry,
                                    shape = itemShape,
                                    expanded = isExpanded,
                                    onToggleExpand = { expandedGroups[entry.groupKey] = !isExpanded },
                                    onPauseAll = {
                                        scope.launch {
                                            withContext(Dispatchers.IO) {
                                                entry.parts.filter { it.task.isRunning }.forEach { repo.pause(it.task.id) }
                                            }
                                            triggerRefresh()
                                        }
                                    },
                                    onResumeAll = {
                                        scope.launch {
                                            withContext(Dispatchers.IO) {
                                                entry.parts.filter { it.task.isPaused }.forEach { repo.resume(it.task.id) }
                                            }
                                            UnduhNotificationService.startMonitoring(context)
                                            triggerRefresh()
                                        }
                                    },
                                    onRetryFailed = {
                                        entry.parts
                                            .filter { !it.task.isActive && !it.task.isCompleted && it.task.uri.isNotBlank() }
                                            .forEach { submitUri(it.task.uri, settings.segments) }
                                    },
                                    onOpenPart = { partTask -> openDownloadedFile(context, partTask, forceChooser = false) },
                                    onOpenPartWith = { partTask -> openDownloadedFile(context, partTask, forceChooser = true) },
                                    onPausePart = { partTask ->
                                        scope.launch {
                                            withContext(Dispatchers.IO) { repo.pause(partTask.id) }
                                            triggerRefresh()
                                        }
                                    },
                                    onResumePart = { partTask ->
                                        scope.launch {
                                            withContext(Dispatchers.IO) { repo.resume(partTask.id) }
                                            UnduhNotificationService.startMonitoring(context)
                                            triggerRefresh()
                                        }
                                    },
                                    onRetryPart = { partTask ->
                                        if (partTask.uri.isNotBlank()) submitUri(partTask.uri, settings.segments)
                                    },
                                    onCancelPart = { partTask ->
                                        scope.launch {
                                            withContext(Dispatchers.IO) { repo.cancel(partTask.id) }
                                            triggerRefresh()
                                        }
                                    },
                                    onCopyPartLink = { partTask ->
                                        val cm = context.getSystemService(ClipboardManager::class.java)
                                        cm?.setPrimaryClip(ClipData.newPlainText("Unduh link", partTask.uri))
                                        Toast.makeText(context, R.string.unduh_toast_link_copied, Toast.LENGTH_SHORT).show()
                                    },
                                    onRequestDeletePart = { partTask -> deleteTarget = partTask },
                                    onRequestDeleteGroup = { deleteGroupTarget = entry },
                                    onOpenDownloads = openDownloadsFolder,
                                )
                            }
                        }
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

    deleteGroupTarget?.let { group ->
        val deletableParts = group.parts.map { it.task }.filter { !it.isActive }
        val fileDeletableCount = deletableParts.count { t ->
            !t.isTorrent && t.output.trimEnd('/').let { out ->
                out.isNotEmpty() && !out.endsWith("/Download") && !out.endsWith("/Downloads")
            }
        }
        var alsoDeleteFiles by remember(group.groupKey) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { deleteGroupTarget = null },
            title = { Text(stringResource(R.string.unduh_delete_group_title, deletableParts.size)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.unduh_delete_group_body, deletableParts.size, group.title))
                    if (fileDeletableCount > 0) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { alsoDeleteFiles = !alsoDeleteFiles }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Checkbox(
                                checked = alsoDeleteFiles,
                                onCheckedChange = { alsoDeleteFiles = it },
                            )
                            Text(
                                text = stringResource(R.string.unduh_delete_group_also_files, fileDeletableCount),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val delFiles = fileDeletableCount > 0 && alsoDeleteFiles
                        deleteGroupTarget = null
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                deletableParts.forEach { repo.removeTask(it, delFiles) }
                            }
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
                TextButton(onClick = { deleteGroupTarget = null }) {
                    Text(stringResource(R.string.unduh_action_cancel))
                }
            },
        )
    }
}

private data class PartEntry(
    val task: UnduhTask,
    val partNumber: Int,
    val partBadge: String,
)

private sealed interface UnduhListEntry {
    val stableKey: String

    data class Single(val task: UnduhTask) : UnduhListEntry {
        override val stableKey: String = "s_${task.id}_${task.fromHistory}_${task.uri.hashCode()}"
    }

    data class MultiPartGroup(
        val groupKey: String,
        val title: String,
        val extBadge: String,
        val parts: List<PartEntry>,
        val missingParts: List<Int>,
    ) : UnduhListEntry {
        override val stableKey: String = "g_$groupKey"

        val totalBytes: Long get() = parts.sumOf { it.task.total.coerceAtLeast(0L) }
        val downloadedBytes: Long get() = parts.sumOf { it.task.downloaded.coerceAtLeast(0L) }
        val speedBps: Long get() = parts.sumOf { if (it.task.isRunning) it.task.speedBps else 0L }
        val completedCount: Int get() = parts.count { it.task.isCompleted }
        val runningCount: Int get() = parts.count { it.task.isRunning }
        val pausedCount: Int get() = parts.count { it.task.isPaused }
        val failedCount: Int get() = parts.count { !it.task.isActive && !it.task.isCompleted }
        val isAllCompleted: Boolean get() = parts.isNotEmpty() && completedCount == parts.size && missingParts.isEmpty()
        val firstPartCompleted: UnduhTask? get() = parts.firstOrNull { it.task.isCompleted }?.task
        val aggregateProgress: Float?
            get() = when {
                totalBytes > 0L -> (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                parts.isNotEmpty() -> completedCount.toFloat() / parts.size.toFloat()
                else -> null
            }
    }
}

private data class MultiPartMatch(
    val groupKey: String,
    val baseTitle: String,
    val extBadge: String,
    val partNumber: Int,
    val partBadge: String,
)

private val REGEX_PART_WORD = Regex(
    """(?i)^(.+?)[._\-\s(\[]*part[._\-\s]*0*(\d+)[)\]]?(\.(?:rar|zip|7z|tar|gz|tgz|xz|bz2|zst|iso|bin|img|exe|apk|apks|xapk|mp4|mkv))?$""",
)
private val REGEX_SPLIT_NUMERIC = Regex(
    """(?i)^(.+?)(?:\.(7z|zip|rar|tar\.gz|tar\.xz|tar\.bz2|tar|gz|iso|bin|img|mp4|mkv))?\.(\d{3})$""",
)
private val REGEX_CLASSIC_RAR_VOL = Regex("""(?i)^(.+)\.r(\d{2})$""")
private val REGEX_CLASSIC_ZIP_VOL = Regex("""(?i)^(.+)\.z(\d{2})$""")

private fun parseMultiPartInfo(rawName: String): MultiPartMatch? {
    val name = rawName.substringAfterLast('/').substringBefore('?').trim()
    if (name.length < 5) return null

    REGEX_PART_WORD.matchEntire(name)?.let { m ->
        val base = m.groupValues[1].trimEnd('.', '_', '-', ' ', '(', '[')
        val num = m.groupValues[2].toIntOrNull() ?: return null
        val ext = m.groupValues[3]
        if (base.isEmpty() || num <= 0 || num > 999) return null
        val cleanExt = ext.removePrefix(".").uppercase(Locale.US).take(4).ifEmpty { "PART" }
        val title = if (ext.isNotEmpty()) "$base$ext" else base
        val key = "${base.lowercase(Locale.US)}|${ext.lowercase(Locale.US)}"
        return MultiPartMatch(key, title, cleanExt, num, "P$num")
    }

    REGEX_SPLIT_NUMERIC.matchEntire(name)?.let { m ->
        val base = m.groupValues[1].trimEnd('.', '_', '-', ' ')
        val innerExt = m.groupValues[2]
        val num = m.groupValues[3].toIntOrNull() ?: return null
        if (base.isEmpty() || num <= 0 || num > 999) return null
        val extDisplay = if (innerExt.isNotEmpty()) ".$innerExt" else ""
        val badge = innerExt.substringAfterLast('.').uppercase(Locale.US).take(4).ifEmpty { "VOL" }
        val title = "$base$extDisplay"
        val key = "${base.lowercase(Locale.US)}|split|${innerExt.lowercase(Locale.US)}"
        return MultiPartMatch(key, title, badge, num, String.format(Locale.US, "%03d", num))
    }

    REGEX_CLASSIC_RAR_VOL.matchEntire(name)?.let { m ->
        val base = m.groupValues[1].trim()
        val vol = m.groupValues[2].toIntOrNull() ?: return null
        if (base.isEmpty()) return null
        val num = vol + 2 // .rar is part 1, .r00 is part 2
        return MultiPartMatch("${base.lowercase(Locale.US)}|classic_rar", "$base.rar", "RAR", num, "R${m.groupValues[2]}")
    }

    REGEX_CLASSIC_ZIP_VOL.matchEntire(name)?.let { m ->
        val base = m.groupValues[1].trim()
        val vol = m.groupValues[2].toIntOrNull() ?: return null
        if (base.isEmpty() || vol <= 0) return null
        return MultiPartMatch("${base.lowercase(Locale.US)}|classic_zip", "$base.zip", "ZIP", vol + 1, "Z${m.groupValues[2]}")
    }

    return null
}

private fun buildDisplayEntries(tasks: List<UnduhTask>, grouped: Boolean): List<UnduhListEntry> {
    if (!grouped || tasks.size < 2) {
        return tasks.map { UnduhListEntry.Single(it) }
    }

    val classicRarBases = mutableSetOf<String>()
    val classicZipBases = mutableSetOf<String>()
    val parsed = HashMap<UnduhTask, MultiPartMatch>(tasks.size)
    for (task in tasks) {
        if (task.isTorrent) continue
        val m = parseMultiPartInfo(task.displayName.ifBlank { task.output })
        if (m != null) {
            parsed[task] = m
            if (m.groupKey.endsWith("|classic_rar")) classicRarBases += m.groupKey.removeSuffix("|classic_rar")
            if (m.groupKey.endsWith("|classic_zip")) classicZipBases += m.groupKey.removeSuffix("|classic_zip")
        }
    }
    // Pair root .rar / .zip with .r00+ / .z01+ volumes as Part 1
    if (classicRarBases.isNotEmpty() || classicZipBases.isNotEmpty()) {
        for (task in tasks) {
            if (task.isTorrent || parsed.containsKey(task)) continue
            val clean = task.displayName.ifBlank { task.output }.substringAfterLast('/').substringBefore('?').trim()
            val lower = clean.lowercase(Locale.US)
            if (lower.endsWith(".rar")) {
                val base = clean.dropLast(4)
                if (base.lowercase(Locale.US) in classicRarBases) {
                    parsed[task] = MultiPartMatch("${base.lowercase(Locale.US)}|classic_rar", clean, "RAR", 1, "P1")
                }
            } else if (lower.endsWith(".zip")) {
                val base = clean.dropLast(4)
                if (base.lowercase(Locale.US) in classicZipBases) {
                    parsed[task] = MultiPartMatch("${base.lowercase(Locale.US)}|classic_zip", clean, "ZIP", 1, "P1")
                }
            }
        }
    }

    val bucketMap = LinkedHashMap<String, MutableList<Pair<UnduhTask, MultiPartMatch>>>()
    for (task in tasks) {
        val m = parsed[task] ?: continue
        bucketMap.getOrPut(m.groupKey) { mutableListOf() }.add(task to m)
    }
    val validGroupKeys = bucketMap.filterValues { it.size >= 2 }.keys
    if (validGroupKeys.isEmpty()) {
        return tasks.map { UnduhListEntry.Single(it) }
    }

    val emittedGroups = HashSet<String>(validGroupKeys.size)
    val result = ArrayList<UnduhListEntry>(tasks.size)
    for (task in tasks) {
        val m = parsed[task]
        if (m == null || m.groupKey !in validGroupKeys) {
            result.add(UnduhListEntry.Single(task))
            continue
        }
        if (!emittedGroups.add(m.groupKey)) continue
        val items = bucketMap[m.groupKey] ?: continue
        val sortedParts = items
            .sortedBy { it.second.partNumber }
            .map { (t, match) -> PartEntry(t, match.partNumber, match.partBadge) }
        val presentNums = sortedParts.map { it.partNumber }.toSet()
        val maxPart = sortedParts.maxOf { it.partNumber }
        val missing = if (maxPart <= 50) (1..maxPart).filter { it !in presentNums } else emptyList()
        val firstMatch = items.first().second
        result.add(
            UnduhListEntry.MultiPartGroup(
                groupKey = m.groupKey,
                title = firstMatch.baseTitle,
                extBadge = firstMatch.extBadge,
                parts = sortedParts,
                missingParts = missing,
            ),
        )
    }
    return result
}

private val fileThumbnailCache = LruCache<String, ImageBitmap>(64)

private fun normalizeLocalStoragePath(rawPath: String): String {
    val trimmed = rawPath.trimEnd('/')
    return if (trimmed.startsWith("/data/media/0/")) {
        "/storage/emulated/0/" + trimmed.removePrefix("/data/media/0/")
    } else {
        trimmed
    }
}

private fun fileExtensionLower(nameOrPath: String): String {
    val clean = nameOrPath.substringAfterLast('/').substringBefore('?')
    val dot = clean.lastIndexOf('.')
    if (dot < 0 || dot == clean.lastIndex) return ""
    return clean.substring(dot + 1).lowercase(Locale.US)
}

private fun inferFileMimeType(nameOrPath: String): String {
    val cleanLower = nameOrPath.substringAfterLast('/').substringBefore('?').lowercase(Locale.US)
    val ext = fileExtensionLower(cleanLower)
    if (ext.length == 3 && ext.all { it.isDigit() }) {
        return when {
            cleanLower.endsWith(".7z.$ext") -> "application/x-7z-compressed"
            cleanLower.endsWith(".zip.$ext") -> "application/zip"
            cleanLower.endsWith(".rar.$ext") -> "application/x-rar-compressed"
            else -> "application/octet-stream"
        }
    }
    if (ext.length == 3 && ext[0] == 'r' && ext[1].isDigit() && ext[2].isDigit()) {
        return "application/x-rar-compressed"
    }
    if (ext.length == 3 && ext[0] == 'z' && ext[1].isDigit() && ext[2].isDigit()) {
        return "application/zip"
    }
    return when (ext) {
        "apk" -> "application/vnd.android.package-archive"
        "apks", "xapk", "apkm" -> "application/octet-stream"
        "pdf" -> "application/pdf"
        "doc" -> "application/msword"
        "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        "xls" -> "application/vnd.ms-excel"
        "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        "ppt" -> "application/vnd.ms-powerpoint"
        "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
        "zip" -> "application/zip"
        "rar" -> "application/x-rar-compressed"
        "7z" -> "application/x-7z-compressed"
        "tar" -> "application/x-tar"
        "gz", "tgz" -> "application/gzip"
        "bz2" -> "application/x-bzip2"
        "xz" -> "application/x-xz"
        "iso" -> "application/x-iso9660-image"
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        "mp4", "m4v" -> "video/mp4"
        "mkv" -> "video/x-matroska"
        "webm" -> "video/webm"
        "mp3" -> "audio/mpeg"
        "flac" -> "audio/flac"
        "wav" -> "audio/wav"
        "ogg", "opus" -> "audio/ogg"
        "txt", "log", "md" -> "text/plain"
        else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
    }
}

private fun resolveShareableContentUri(context: Context, file: File): Uri? {
    // Tier 1: Laras FileProvider (primary, works for all paths once manifest provider is active)
    runCatching {
        FileProvider.getUriForFile(context, "org.yasvara.laras.fileprovider", file)
    }.getOrNull()?.let { return it }

    // Tier 2: MediaStore.Files lookup (works immediately even before priv-app reboot)
    val canonical = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
    val candidates = linkedSetOf(file.absolutePath, canonical)
    if (canonical.startsWith("/storage/emulated/0/")) {
        candidates += "/sdcard/" + canonical.removePrefix("/storage/emulated/0/")
    }
    for (candidate in candidates) {
        val mediaUri = runCatching {
            val table = MediaStore.Files.getContentUri("external")
            context.contentResolver.query(
                table,
                arrayOf(MediaStore.Files.FileColumns._ID),
                "${MediaStore.MediaColumns.DATA}=?",
                arrayOf(candidate),
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    ContentUris.withAppendedId(table, cursor.getLong(0))
                } else {
                    null
                }
            }
        }.getOrNull()
        if (mediaUri != null) return mediaUri
    }

    // Tier 3: ExternalStorageProvider document URI (natively supported by ZArchiver, MT Manager, Files, etc.)
    val primaryPrefix = "/storage/emulated/0/"
    if (canonical.startsWith(primaryPrefix)) {
        val rel = canonical.removePrefix(primaryPrefix)
        return DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:$rel")
    }
    return null
}

private fun openDownloadedFile(context: Context, task: UnduhTask, forceChooser: Boolean = false) {
    val path = normalizeLocalStoragePath(task.output)
    val file = if (path.isNotBlank()) File(path) else null
    if (file == null || !file.isFile) {
        android.util.Log.w("UnduhOpen", "File missing: raw='${task.output}' norm='$path'")
        Toast.makeText(context, R.string.unduh_toast_file_missing, Toast.LENGTH_SHORT).show()
        return
    }
    val label = task.displayName.ifBlank { file.name }
    val ext = fileExtensionLower(label)
    val mime = inferFileMimeType(label)
    val uri = resolveShareableContentUri(context, file)
    if (uri == null) {
        android.util.Log.w("UnduhOpen", "No shareable URI for ${file.absolutePath}")
        Toast.makeText(context, R.string.unduh_toast_no_app, Toast.LENGTH_SHORT).show()
        return
    }

    val canGrantRead = uri.authority == "org.yasvara.laras.fileprovider"

    fun buildViewIntent(type: String, grantRead: Boolean): Intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, type)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (grantRead) {
            clipData = ClipData.newRawUri(label, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun tryStart(intent: Intent, tag: String): Boolean = runCatching {
        context.startActivity(intent)
        true
    }.onFailure { e ->
        android.util.Log.w("UnduhOpen", "$tag failed for uri=$uri mime=${intent.type}: ${e.javaClass.simpleName}: ${e.message}")
    }.getOrDefault(false)

    fun launchWithChooser(type: String, grantRead: Boolean): Boolean = runCatching {
        val base = buildViewIntent(type, grantRead)
        val chooser = Intent.createChooser(base, label).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (grantRead) addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(chooser)
        true
    }.onFailure { e ->
        android.util.Log.w("UnduhOpen", "chooser($type, grant=$grantRead) failed for uri=$uri: ${e.javaClass.simpleName}: ${e.message}")
    }.getOrDefault(false)

    // Special handling for APK installation
    if (ext == "apk" && !forceChooser) {
        if (tryStart(buildViewIntent("application/vnd.android.package-archive", canGrantRead), "viewApk")) return
        if (canGrantRead && tryStart(buildViewIntent("application/vnd.android.package-archive", false), "viewApkNoGrant")) return

        @Suppress("DEPRECATION")
        val installApk = Intent(Intent.ACTION_INSTALL_PACKAGE).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            putExtra(Intent.EXTRA_RETURN_RESULT, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (canGrantRead) {
                clipData = ClipData.newRawUri(label, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        if (tryStart(installApk, "installApk")) return
    }

    if (forceChooser) {
        if (launchWithChooser(mime, canGrantRead)) return
        if (canGrantRead && launchWithChooser(mime, false)) return
        if (launchWithChooser("*/*", canGrantRead)) return
        if (canGrantRead && launchWithChooser("*/*", false)) return
        Toast.makeText(context, R.string.unduh_toast_no_app, Toast.LENGTH_SHORT).show()
        return
    }

    if (tryStart(buildViewIntent(mime, canGrantRead), "viewPrimary")) return
    if (canGrantRead && tryStart(buildViewIntent(mime, false), "viewPrimaryNoGrant")) return

    // Fallback 1: chooser with inferred MIME
    if (launchWithChooser(mime, canGrantRead)) return
    if (canGrantRead && launchWithChooser(mime, false)) return
    // Fallback 2: generic */* chooser so ZArchiver / MT Manager / Files / any viewer can handle it
    if (launchWithChooser("*/*", canGrantRead)) return
    if (canGrantRead && launchWithChooser("*/*", false)) return

    Toast.makeText(context, R.string.unduh_toast_no_app, Toast.LENGTH_SHORT).show()
}

private enum class FileVisualKind(val label: String) {
    APK("APK"),
    PDF("PDF"),
    WORD("DOC"),
    SHEET("XLS"),
    SLIDE("PPT"),
    ARCHIVE("ZIP"),
    IMAGE("IMG"),
    VIDEO("VID"),
    AUDIO("MP3"),
    TORRENT("P2P"),
    GENERIC("FILE"),
}

private fun classifyFileVisual(task: UnduhTask): Pair<FileVisualKind, String> {
    if (task.isTorrent) return FileVisualKind.TORRENT to "TOR"
    val ext = fileExtensionLower(task.displayName.ifBlank { task.output })
    val upper = ext.uppercase(Locale.US).take(4)
    return when (ext) {
        "apk", "apks", "xapk" -> FileVisualKind.APK to (upper.ifEmpty { "APK" })
        "pdf" -> FileVisualKind.PDF to "PDF"
        "doc", "docx", "odt", "rtf", "txt", "md" -> FileVisualKind.WORD to (upper.ifEmpty { "DOC" })
        "xls", "xlsx", "ods", "csv" -> FileVisualKind.SHEET to (upper.ifEmpty { "XLS" })
        "ppt", "pptx", "odp" -> FileVisualKind.SLIDE to (upper.ifEmpty { "PPT" })
        "zip", "rar", "7z", "tar", "gz", "tgz", "bz2", "xz" -> FileVisualKind.ARCHIVE to (upper.ifEmpty { "ZIP" })
        "jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif" -> FileVisualKind.IMAGE to (upper.ifEmpty { "IMG" })
        "mp4", "mkv", "webm", "mov", "avi", "m4v", "3gp" -> FileVisualKind.VIDEO to (upper.ifEmpty { "VID" })
        "mp3", "flac", "wav", "ogg", "m4a", "aac", "opus" -> FileVisualKind.AUDIO to (upper.ifEmpty { "MP3" })
        else -> FileVisualKind.GENERIC to (upper.ifEmpty { "FILE" })
    }
}

private fun loadFileThumbnail(context: Context, rawPath: String, kind: FileVisualKind): ImageBitmap? {
    val path = normalizeLocalStoragePath(rawPath)
    if (path.isEmpty()) return null
    val file = File(path)
    if (!file.isFile || file.length() <= 0L) return null
    val cacheKey = "${kind.name}:$path:${file.lastModified()}:${file.length()}"
    synchronized(fileThumbnailCache) {
        fileThumbnailCache.get(cacheKey)?.let { return it }
    }
    val bmp: Bitmap = when (kind) {
        FileVisualKind.APK -> runCatching {
            val pm = context.packageManager
            val pkgInfo = pm.getPackageArchiveInfo(path, 0) ?: return null
            val appInfo = pkgInfo.applicationInfo ?: return null
            appInfo.sourceDir = path
            appInfo.publicSourceDir = path
            val drawable = appInfo.loadIcon(pm) ?: return null
            val sizePx = 112
            val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            drawable.setBounds(0, 0, sizePx, sizePx)
            drawable.draw(canvas)
            out
        }.getOrNull()

        FileVisualKind.IMAGE -> runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
            val sample = if (maxDim > 128) (maxDim / 128).coerceAtLeast(1) else 1
            BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
        }.getOrNull()

        FileVisualKind.VIDEO -> runCatching {
            ThumbnailUtils.createVideoThumbnail(file, Size(128, 128), null)
        }.getOrNull()

        FileVisualKind.PDF -> runCatching {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    if (renderer.pageCount <= 0) return@use null
                    renderer.openPage(0).use { page ->
                        val sizePx = 128
                        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
                        out.eraseColor(AndroidColor.WHITE)
                        page.render(out, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        out
                    }
                }
            }
        }.getOrNull()

        else -> null
    } ?: return null

    val img = bmp.asImageBitmap()
    synchronized(fileThumbnailCache) {
        fileThumbnailCache.put(cacheKey, img)
    }
    return img
}

@Composable
private fun UnduhPartGroupCard(
    group: UnduhListEntry.MultiPartGroup,
    shape: androidx.compose.ui.graphics.Shape,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onPauseAll: () -> Unit,
    onResumeAll: () -> Unit,
    onRetryFailed: () -> Unit,
    onOpenPart: (UnduhTask) -> Unit,
    onOpenPartWith: (UnduhTask) -> Unit,
    onPausePart: (UnduhTask) -> Unit,
    onResumePart: (UnduhTask) -> Unit,
    onRetryPart: (UnduhTask) -> Unit,
    onCancelPart: (UnduhTask) -> Unit,
    onCopyPartLink: (UnduhTask) -> Unit,
    onRequestDeletePart: (UnduhTask) -> Unit,
    onRequestDeleteGroup: () -> Unit,
    onOpenDownloads: () -> Unit,
) {
    val context = LocalContext.current
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(220),
        label = "unduh_group_chevron",
    )

    val sizeLine = buildString {
        when {
            group.totalBytes > 0L -> append(
                "${Formatter.formatShortFileSize(context, group.downloadedBytes)} / ${Formatter.formatShortFileSize(context, group.totalBytes)}",
            )
            group.downloadedBytes > 0L -> append(Formatter.formatShortFileSize(context, group.downloadedBytes))
            else -> append("0 B")
        }
        if (group.speedBps > 0L) {
            append(" · ")
            append(UnduhNotificationService.formatSpeed(group.speedBps))
            if (group.totalBytes > group.downloadedBytes) {
                append(" · ")
                append(UnduhNotificationService.formatEta((group.totalBytes - group.downloadedBytes) / group.speedBps))
            }
        }
    }

    val statusText = when {
        group.missingParts.isNotEmpty() -> {
            val missingList = group.missingParts.take(3).joinToString(", ") +
                if (group.missingParts.size > 3) "…" else ""
            "${stringResource(R.string.unduh_group_progress, group.completedCount, group.parts.size)} · " +
                stringResource(R.string.unduh_group_missing_parts, missingList)
        }
        group.isAllCompleted -> stringResource(R.string.unduh_group_all_ready, group.parts.size)
        group.runningCount > 0 -> "${stringResource(R.string.unduh_group_progress, group.completedCount, group.parts.size)} · " +
            "${group.runningCount} ${stringResource(R.string.unduh_status_running).lowercase(Locale.getDefault())}"
        group.pausedCount > 0 -> "${stringResource(R.string.unduh_group_progress, group.completedCount, group.parts.size)} · " +
            stringResource(R.string.unduh_status_paused)
        group.failedCount > 0 -> "${stringResource(R.string.unduh_group_progress, group.completedCount, group.parts.size)} · " +
            stringResource(R.string.unduh_status_failed)
        else -> stringResource(R.string.unduh_group_progress, group.completedCount, group.parts.size)
    }

    val statusColor = when {
        group.missingParts.isNotEmpty() -> MaterialTheme.colorScheme.error
        group.failedCount > 0 && group.runningCount == 0 -> MaterialTheme.colorScheme.error
        group.isAllCompleted || group.runningCount > 0 -> MaterialTheme.colorScheme.primary
        group.pausedCount > 0 -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val pctLabel = group.aggregateProgress?.let { "${(it * 100f).roundToInt().coerceIn(0, 100)}%" } ?: ""

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape),
        shape = shape,
        color = LarasSurfaces.card,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Header row (tap to expand/collapse)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand)
                    .padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // 44dp stacked multi-part archive badge
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (group.missingParts.isNotEmpty()) MaterialTheme.colorScheme.errorContainer
                            else Color(0xFFFFF3DC),
                        )
                        .border(
                            width = 0.75.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(12.dp),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                    ) {
                        Text(
                            text = group.extBadge,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.5.sp,
                                letterSpacing = 0.3.sp,
                            ),
                            color = if (group.missingParts.isNotEmpty()) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                Color(0xFFB26A00)
                            },
                            maxLines = 1,
                        )
                        Text(
                            text = "×${group.parts.size}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 9.sp,
                            ),
                            color = if (group.missingParts.isNotEmpty()) {
                                MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.8f)
                            } else {
                                Color(0xFF8C5200)
                            },
                            maxLines = 1,
                        )
                    }
                }

                // Center: base title + aggregate size/speed + status + segmented part bar
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = group.title,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                lineHeight = 18.sp,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f),
                        ) {
                            Text(
                                text = stringResource(R.string.unduh_group_parts_badge, group.parts.size),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                maxLines = 1,
                            )
                        }
                    }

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
                            text = statusText,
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

                    // Segmented per-part progress bar (up to 12 parts) or smooth aggregate bar
                    if (group.parts.size <= 12) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            group.parts.forEach { part ->
                                val t = part.task
                                val segTarget = when {
                                    t.isCompleted -> 1f
                                    t.progressFraction != null -> t.progressFraction!!
                                    else -> 0f
                                }
                                val segColor = when (t.status) {
                                    "running", "completed" -> MaterialTheme.colorScheme.primary
                                    "paused" -> MaterialTheme.colorScheme.tertiary
                                    "failed" -> MaterialTheme.colorScheme.error
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                }
                                LinearProgressIndicator(
                                    progress = { segTarget },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(3.5.dp)
                                        .clip(RoundedCornerShape(2.dp)),
                                    color = segColor,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                    strokeCap = StrokeCap.Round,
                                )
                            }
                        }
                    } else {
                        val anim by animateFloatAsState(
                            targetValue = group.aggregateProgress ?: 0f,
                            animationSpec = tween(220),
                            label = "unduh_group_progress",
                        )
                        LinearProgressIndicator(
                            progress = { anim },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.5.dp)
                                .clip(RoundedCornerShape(2.dp)),
                            color = if (group.failedCount > 0 && group.runningCount == 0) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                            trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            strokeCap = StrokeCap.Round,
                        )
                    }
                }

                // Trailing 1-tap group action + expand chevron
                Row(verticalAlignment = Alignment.CenterVertically) {
                    when {
                        group.runningCount > 0 -> {
                            IconButton(onClick = onPauseAll, modifier = Modifier.size(34.dp)) {
                                Icon(
                                    Icons.Rounded.Pause,
                                    contentDescription = stringResource(R.string.unduh_action_pause_all),
                                    modifier = Modifier.size(19.dp),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        group.pausedCount > 0 -> {
                            IconButton(onClick = onResumeAll, modifier = Modifier.size(34.dp)) {
                                Icon(
                                    Icons.Rounded.PlayArrow,
                                    contentDescription = stringResource(R.string.unduh_action_resume_all),
                                    modifier = Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        group.firstPartCompleted != null -> {
                            val part1 = group.firstPartCompleted!!
                            IconButton(
                                onClick = { onOpenPart(part1) },
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.PlayArrow,
                                    contentDescription = stringResource(R.string.unduh_action_extract_part1),
                                    modifier = Modifier.size(19.dp),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        group.failedCount > 0 -> {
                            IconButton(onClick = onRetryFailed, modifier = Modifier.size(34.dp)) {
                                Icon(
                                    Icons.Rounded.Refresh,
                                    contentDescription = stringResource(R.string.unduh_action_retry_failed),
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }

                    IconButton(onClick = onToggleExpand, modifier = Modifier.size(30.dp)) {
                        Icon(
                            Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            modifier = Modifier
                                .size(20.dp)
                                .rotate(chevronRotation),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Expanded part list + batch quick actions
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                exit = shrinkVertically(tween(180)) + fadeOut(tween(140)),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    )
                    // Batch action pills
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val part1 = group.firstPartCompleted
                        if (part1 != null) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onOpenPart(part1) },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Rounded.OpenInNew,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                    Text(
                                        text = stringResource(R.string.unduh_action_extract_part1),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                }
                            }
                        }
                        if (group.runningCount > 0) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(onClick = onPauseAll),
                            ) {
                                Text(
                                    text = stringResource(R.string.unduh_action_pause_all),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        } else if (group.pausedCount > 0) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(onClick = onResumeAll),
                            ) {
                                Text(
                                    text = stringResource(R.string.unduh_action_resume_all),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }
                        if (group.failedCount > 0) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(onClick = onRetryFailed),
                            ) {
                                Text(
                                    text = stringResource(R.string.unduh_action_retry_failed),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        if (group.parts.any { !it.task.isActive }) {
                            IconButton(onClick = onRequestDeleteGroup, modifier = Modifier.size(30.dp)) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = stringResource(R.string.unduh_action_delete_group),
                                    modifier = Modifier.size(17.dp),
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }

                    // Individual parts
                    group.parts.forEachIndexed { partIdx, part ->
                        val t = part.task
                        var partMenu by remember(t.id) { mutableStateOf(false) }
                        val partSize = when {
                            t.total > 0L -> "${Formatter.formatShortFileSize(context, t.downloaded)} / ${Formatter.formatShortFileSize(context, t.total)}"
                            t.downloaded > 0L -> Formatter.formatShortFileSize(context, t.downloaded)
                            else -> "0 B"
                        }
                        val partMeta = buildString {
                            append(partSize)
                            if (t.isRunning && t.speedBps > 0L) {
                                append(" · ")
                                append(UnduhNotificationService.formatSpeed(t.speedBps))
                            } else if (t.isCompleted) {
                                append(" · ")
                                append(stringResource(R.string.unduh_status_completed))
                            } else if (t.isPaused) {
                                append(" · ")
                                append(stringResource(R.string.unduh_status_paused))
                            } else if (t.status == "failed") {
                                append(" · ")
                                append(stringResource(R.string.unduh_status_failed))
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (t.isCompleted) onOpenPart(t) else partMenu = true
                                }
                                .padding(
                                    start = 14.dp,
                                    end = 4.dp,
                                    top = 6.dp,
                                    bottom = if (partIdx == group.parts.lastIndex) 10.dp else 6.dp,
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(7.dp),
                                color = when (t.status) {
                                    "completed" -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.8f)
                                    "running" -> MaterialTheme.colorScheme.primaryContainer
                                    "failed" -> MaterialTheme.colorScheme.errorContainer
                                    else -> MaterialTheme.colorScheme.surfaceVariant
                                },
                                modifier = Modifier.width(34.dp),
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 4.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = part.partBadge,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.sp,
                                        ),
                                        color = when (t.status) {
                                            "completed", "running" -> MaterialTheme.colorScheme.onPrimaryContainer
                                            "failed" -> MaterialTheme.colorScheme.onErrorContainer
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 1,
                                    )
                                }
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = t.displayName,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = partMeta,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (t.status == "failed") MaterialTheme.colorScheme.error
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (!t.isCompleted) {
                                    val frac = t.progressFraction
                                    if (t.isRunning && frac == null) {
                                        LinearProgressIndicator(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(2.5.dp)
                                                .clip(RoundedCornerShape(2.dp)),
                                            strokeCap = StrokeCap.Round,
                                        )
                                    } else {
                                        LinearProgressIndicator(
                                            progress = { frac ?: 0f },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(2.5.dp)
                                                .clip(RoundedCornerShape(2.dp)),
                                            color = if (t.status == "failed") MaterialTheme.colorScheme.error
                                            else MaterialTheme.colorScheme.primary,
                                            trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                            strokeCap = StrokeCap.Round,
                                        )
                                    }
                                }
                            }

                            Box {
                                IconButton(onClick = { partMenu = true }, modifier = Modifier.size(28.dp)) {
                                    Icon(
                                        Icons.Rounded.MoreVert,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                DropdownMenu(
                                    expanded = partMenu,
                                    onDismissRequest = { partMenu = false },
                                ) {
                                    if (t.isRunning) {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.unduh_action_pause)) },
                                            leadingIcon = { Icon(Icons.Rounded.Pause, null, Modifier.size(18.dp)) },
                                            onClick = {
                                                partMenu = false
                                                onPausePart(t)
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.unduh_action_cancel)) },
                                            leadingIcon = { Icon(Icons.Rounded.Close, null, Modifier.size(18.dp)) },
                                            onClick = {
                                                partMenu = false
                                                onCancelPart(t)
                                            },
                                        )
                                    } else if (t.isPaused) {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.unduh_action_resume)) },
                                            leadingIcon = { Icon(Icons.Rounded.PlayArrow, null, Modifier.size(18.dp)) },
                                            onClick = {
                                                partMenu = false
                                                onResumePart(t)
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.unduh_action_cancel)) },
                                            leadingIcon = { Icon(Icons.Rounded.Close, null, Modifier.size(18.dp)) },
                                            onClick = {
                                                partMenu = false
                                                onCancelPart(t)
                                            },
                                        )
                                    } else if (t.isCompleted) {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.unduh_action_open)) },
                                            leadingIcon = { Icon(Icons.Rounded.PlayArrow, null, Modifier.size(18.dp)) },
                                            onClick = {
                                                partMenu = false
                                                onOpenPart(t)
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.unduh_action_open_with)) },
                                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.size(18.dp)) },
                                            onClick = {
                                                partMenu = false
                                                onOpenPartWith(t)
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.unduh_action_open_folder)) },
                                            leadingIcon = { Icon(Icons.Rounded.FolderOpen, null, Modifier.size(18.dp)) },
                                            onClick = {
                                                partMenu = false
                                                onOpenDownloads()
                                            },
                                        )
                                    } else if (t.uri.isNotBlank()) {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.unduh_action_resume)) },
                                            leadingIcon = { Icon(Icons.Rounded.Refresh, null, Modifier.size(18.dp)) },
                                            onClick = {
                                                partMenu = false
                                                onRetryPart(t)
                                            },
                                        )
                                    }
                                    if (t.uri.isNotBlank()) {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.unduh_action_copy_link)) },
                                            leadingIcon = { Icon(Icons.Rounded.ContentCopy, null, Modifier.size(18.dp)) },
                                            onClick = {
                                                partMenu = false
                                                onCopyPartLink(t)
                                            },
                                        )
                                    }
                                    if (!t.isActive) {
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
                                                partMenu = false
                                                onRequestDeletePart(t)
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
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
    onOpenFile: () -> Unit,
    onOpenWith: () -> Unit,
    onOpenDownloads: () -> Unit,
) {
    val context = LocalContext.current
    var menuExpanded by remember { mutableStateOf(false) }

    val (visualKind, extBadge) = remember(task.displayName, task.output, task.isTorrent) {
        classifyFileVisual(task)
    }
    val isApk = visualKind == FileVisualKind.APK
    val supportsPreview = visualKind == FileVisualKind.APK ||
        visualKind == FileVisualKind.IMAGE ||
        visualKind == FileVisualKind.VIDEO ||
        visualKind == FileVisualKind.PDF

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

    val badgeContainerColor = when {
        task.status == "failed" -> MaterialTheme.colorScheme.errorContainer
        visualKind == FileVisualKind.PDF -> Color(0xFFFDE8E8)
        visualKind == FileVisualKind.WORD -> Color(0xFFE3F0FF)
        visualKind == FileVisualKind.SHEET -> Color(0xFFE2F6E9)
        visualKind == FileVisualKind.SLIDE -> Color(0xFFFFEDE0)
        visualKind == FileVisualKind.ARCHIVE -> Color(0xFFFFF3DC)
        visualKind == FileVisualKind.APK -> Color(0xFFE2F5E9)
        visualKind == FileVisualKind.AUDIO -> Color(0xFFF2E7FE)
        visualKind == FileVisualKind.TORRENT -> MaterialTheme.colorScheme.tertiaryContainer
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    val badgeContentColor = when {
        task.status == "failed" -> MaterialTheme.colorScheme.onErrorContainer
        visualKind == FileVisualKind.PDF -> Color(0xFFC62828)
        visualKind == FileVisualKind.WORD -> Color(0xFF1565C0)
        visualKind == FileVisualKind.SHEET -> Color(0xFF2E7D32)
        visualKind == FileVisualKind.SLIDE -> Color(0xFFD84315)
        visualKind == FileVisualKind.ARCHIVE -> Color(0xFFB26A00)
        visualKind == FileVisualKind.APK -> Color(0xFF1B7E43)
        visualKind == FileVisualKind.AUDIO -> Color(0xFF6A1B9A)
        visualKind == FileVisualKind.TORRENT -> MaterialTheme.colorScheme.onTertiaryContainer
        else -> MaterialTheme.colorScheme.onPrimaryContainer
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable {
                if (task.isCompleted && !task.isTorrent) {
                    onOpenFile()
                } else {
                    menuExpanded = true
                }
            },
        shape = shape,
        color = LarasSurfaces.card,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 44dp rich thumbnail (APK icon, Image, Video frame, PDF page 1) or color-coded extension badge
            val fileThumb by produceState<ImageBitmap?>(
                initialValue = null,
                key1 = task.output,
                key2 = task.isCompleted,
                key3 = visualKind,
            ) {
                value = if (supportsPreview && task.isCompleted && task.output.isNotBlank()) {
                    withContext(Dispatchers.IO) { loadFileThumbnail(context, task.output, visualKind) }
                } else {
                    null
                }
            }
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (fileThumb != null) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                        else badgeContainerColor,
                    )
                    .border(
                        width = 0.75.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(12.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                val thumb = fileThumb
                if (thumb != null) {
                    Image(
                        bitmap = thumb,
                        contentDescription = null,
                        contentScale = if (visualKind == FileVisualKind.APK) ContentScale.Fit else ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(if (visualKind == FileVisualKind.APK) 2.dp else 0.dp),
                    )
                    if (visualKind == FileVisualKind.VIDEO) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.55f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = Color.White,
                            )
                        }
                    }
                } else if (visualKind == FileVisualKind.APK || visualKind == FileVisualKind.TORRENT || visualKind == FileVisualKind.GENERIC) {
                    Icon(
                        imageVector = when (visualKind) {
                            FileVisualKind.TORRENT -> Icons.Rounded.Share
                            FileVisualKind.APK -> Icons.Rounded.Android
                            else -> Icons.Rounded.Download
                        },
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                        tint = badgeContentColor,
                    )
                } else {
                    Text(
                        text = extBadge,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            letterSpacing = 0.3.sp,
                        ),
                        color = badgeContentColor,
                        maxLines = 1,
                    )
                }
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
                        IconButton(
                            onClick = if (task.isTorrent) onOpenDownloads else onOpenFile,
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                imageVector = if (task.isTorrent) Icons.Rounded.FolderOpen else Icons.Rounded.PlayArrow,
                                contentDescription = stringResource(
                                    if (isApk) R.string.unduh_action_install
                                    else if (task.isTorrent) R.string.unduh_action_open_folder
                                    else R.string.unduh_action_open,
                                ),
                                modifier = Modifier.size(19.dp),
                                tint = MaterialTheme.colorScheme.primary,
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
                                if (!task.isTorrent) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                stringResource(
                                                    if (isApk) R.string.unduh_action_install
                                                    else R.string.unduh_action_open,
                                                ),
                                            )
                                        },
                                        leadingIcon = { Icon(Icons.Rounded.PlayArrow, null, Modifier.size(18.dp)) },
                                        onClick = {
                                            menuExpanded = false
                                            onOpenFile()
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.unduh_action_open_with)) },
                                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.size(18.dp)) },
                                        onClick = {
                                            menuExpanded = false
                                            onOpenWith()
                                        },
                                    )
                                }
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
