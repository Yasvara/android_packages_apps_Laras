/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.laras.ui.resik

import android.content.pm.PackageManager
import android.text.format.Formatter
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoDelete
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.FolderDelete
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.Rule
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.yasvara.laras.R
import org.yasvara.laras.data.resik.ResikCustomRule
import org.yasvara.laras.data.resik.ResikLiveStatus
import org.yasvara.laras.data.resik.ResikPlanItem
import org.yasvara.laras.data.resik.ResikPolicyModel
import org.yasvara.laras.data.resik.ResikRecoveryItem
import org.yasvara.laras.data.resik.ResikRepository
import org.yasvara.laras.data.resik.ResikScanPlan
import org.yasvara.laras.ui.components.AppIcon
import org.yasvara.laras.ui.components.LarasAppPickerSheet
import org.yasvara.laras.ui.components.LarasBadge
import org.yasvara.laras.ui.components.LarasCollapsibleCard
import org.yasvara.laras.ui.components.LarasEmptyState
import org.yasvara.laras.ui.components.LarasFilterRow
import org.yasvara.laras.ui.components.LarasIconCircle
import org.yasvara.laras.ui.components.LarasModalSheet
import org.yasvara.laras.ui.components.LarasNavRow
import org.yasvara.laras.ui.components.LarasPickerItem
import org.yasvara.laras.ui.components.LarasSearchBar
import org.yasvara.laras.ui.components.LarasSectionHeader
import org.yasvara.laras.ui.components.LarasShapes
import org.yasvara.laras.ui.components.LarasSpacing
import org.yasvara.laras.ui.components.LarasStatBar
import org.yasvara.laras.ui.components.LarasSurfaces
import org.yasvara.laras.ui.components.LarasSwitchRow
import org.yasvara.laras.ui.components.LarasTabBar
import org.yasvara.laras.ui.components.SectionCard
import org.yasvara.laras.ui.components.StatFigure
import org.yasvara.laras.ui.components.Tone
import org.yasvara.laras.ui.components.larasStickyControls
import org.yasvara.laras.ui.screens.Page
import java.text.DateFormat
import java.util.Date

enum class ResikTab {
    OVERVIEW,
    STORAGE,
    RECOVERY_BIN,
    PROTECTED,
    SETTINGS,
}

enum class ResikCategoryFilter(val code: String?, val icon: ImageVector) {
    ALL(null, Icons.Rounded.GridView),
    APP_CACHE("APP_CACHE", Icons.Rounded.CleaningServices),
    ORPHANED("ORPHANED_DATA", Icons.Rounded.FolderDelete),
    CLUTTER("CLUTTER_TEMP", Icons.Rounded.AutoDelete),
    DUPLICATES("EXACT_DUPLICATE", Icons.Rounded.ContentCopy),
    CUSTOM_RULES("CUSTOM_RULE", Icons.Rounded.Rule),
}

@Composable
fun ResikScreen(
    onBack: () -> Unit,
    focus: String? = null,
    onOpenPadat: () -> Unit = {},
) {
    val context = LocalContext.current
    val repo = remember(context) { ResikRepository(context) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var tab by rememberSaveable { mutableStateOf(ResikTab.OVERVIEW) }
    var filter by rememberSaveable { mutableStateOf(ResikCategoryFilter.ALL) }
    var query by rememberSaveable { mutableStateOf(focus.orEmpty()) }
    var scanning by remember { mutableStateOf(false) }
    var cleaning by remember { mutableStateOf(false) }
    var liveStatus by remember { mutableStateOf(ResikLiveStatus()) }
    var policy by remember { mutableStateOf(ResikPolicyModel()) }
    var plan by remember { mutableStateOf(ResikScanPlan()) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var recoveryItems by remember { mutableStateOf<List<ResikRecoveryItem>>(emptyList()) }
    var expandedCacheApps by remember { mutableStateOf<Set<String>>(emptySet()) }
    var expandedBinApps by remember { mutableStateOf<Set<String>>(emptySet()) }
    var reviewIndex by rememberSaveable { mutableIntStateOf(0) }
    var showConfirmSheet by remember { mutableStateOf(false) }
    var showAppProtectPicker by remember { mutableStateOf(false) }
    var showAddPathSheet by remember { mutableStateOf(false) }
    var showAddRuleSheet by remember { mutableStateOf(false) }
    var pickerApps by remember { mutableStateOf<List<LarasPickerItem>>(emptyList()) }

    val volumeUsage = remember(plan.createdEpoch, recoveryItems.size) { repo.readDataVolumeUsage() }

    LaunchedEffect(Unit) {
        policy = repo.getPolicy()
        recoveryItems = repo.listRecoveryBin()
        val saved = repo.loadLastPlan()
        if (!scanning && plan.createdEpoch == 0L && saved.createdEpoch > 0L) {
            plan = saved
            selectedIds = saved.items.filter { it.risk == "SAFE" }.map { it.id }.toSet()
        }
    }

    // Zero-idle progress polling: runs ONLY while `scanning == true`, stops immediately on completion.
    LaunchedEffect(scanning) {
        while (scanning) {
            liveStatus = repo.getLiveStatus()
            delay(250L)
        }
        liveStatus = ResikLiveStatus()
    }

    val filteredItems = remember(plan.items, filter, query) {
        val q = query.trim()
        plan.items.filter { item ->
            val catMatch = filter.code == null || item.category == filter.code
            val queryMatch = q.isEmpty() ||
                item.path.contains(q, ignoreCase = true) ||
                item.packageName.contains(q, ignoreCase = true) ||
                item.reason.contains(q, ignoreCase = true)
            catMatch && queryMatch
        }
    }

    val appGroups = remember(filteredItems) {
        filteredItems
            .filter { it.packageName.isNotBlank() }
            .groupBy { it.packageName }
            .map { (pkg, items) -> pkg to items.sortedByDescending { it.sizeBytes } }
            .sortedByDescending { (_, items) -> items.sumOf { it.sizeBytes } }
    }
    val looseItems = remember(filteredItems) {
        filteredItems.filter { it.packageName.isBlank() }.sortedByDescending { it.sizeBytes }
    }

    val selectedBytes = remember(plan.items, selectedIds) {
        plan.items.filter { it.id in selectedIds }.sumOf { it.sizeBytes }
    }

    Page(
        title = stringResource(R.string.resik_title),
        onBack = onBack,
        snackbarHostState = snackbar,
        topContent = {
            LarasTabBar(
                tabs = ResikTab.entries,
                selected = tab,
                onSelect = { tab = it },
                scrollable = true,
                label = { t ->
                    when (t) {
                        ResikTab.OVERVIEW -> stringResource(R.string.resik_tab_overview)
                        ResikTab.STORAGE -> stringResource(R.string.resik_tab_storage)
                        ResikTab.RECOVERY_BIN -> stringResource(R.string.resik_tab_recovery)
                        ResikTab.PROTECTED -> stringResource(R.string.resik_tab_protected)
                        ResikTab.SETTINGS -> stringResource(R.string.resik_tab_settings)
                    }
                },
            )
        },
    ) {
        item(key = "hero_kpis") {
            Column(verticalArrangement = Arrangement.spacedBy(LarasSpacing.ElementGap)) {
                LarasStatBar(
                    figures = listOf(
                        StatFigure(
                            value = Formatter.formatShortFileSize(context, plan.reclaimableBytes),
                            label = stringResource(R.string.resik_stat_reclaimable),
                        ),
                        StatFigure(
                            value = (if (scanning) liveStatus.scannedFiles else plan.scannedFiles).toString(),
                            label = stringResource(R.string.resik_stat_scanned),
                        ),
                        StatFigure(
                            value = Formatter.formatShortFileSize(context, policy.totalFreedBytes),
                            label = stringResource(R.string.resik_stat_lifetime),
                        ),
                    ),
                )

                Surface(shape = LarasShapes.Card, color = LarasSurfaces.card) {
                    Column(
                        Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = when {
                                scanning -> "Phase: ${liveStatus.phase} · ${liveStatus.scannedFiles} files (${Formatter.formatShortFileSize(context, liveStatus.scannedBytes)})"
                                cleaning -> "Removing the selected files…"
                                else -> stringResource(R.string.resik_hero_subtitle)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (scanning || cleaning) {
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilledTonalButton(
                                enabled = !cleaning,
                                onClick = {
                                    if (scanning) {
                                        scope.launch { repo.cancelOperation() }
                                        scanning = false
                                    } else {
                                        scanning = true
                                        scope.launch {
                                            val res = repo.scanAndPlan()
                                            plan = res
                                            reviewIndex = 0
                                            selectedIds = res.items
                                                .filter { it.risk == "SAFE" }
                                                .map { it.id }
                                                .toSet()
                                            scanning = false
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    if (scanning) stringResource(R.string.resik_action_cancel)
                                    else stringResource(R.string.resik_action_scan)
                                )
                            }
                            if (selectedIds.isNotEmpty() && !scanning) {
                                Button(
                                    onClick = { showConfirmSheet = true },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(
                                        "${stringResource(R.string.resik_action_clean)} (${
                                            Formatter.formatShortFileSize(context, selectedBytes)
                                        })"
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        when (tab) {
            ResikTab.OVERVIEW -> {
                larasStickyControls(key = "resik_sticky_controls") {
                    LarasSearchBar(
                        query = query,
                        onQueryChange = { query = it },
                        placeholder = stringResource(R.string.resik_search_hint),
                    )
                    LarasFilterRow(
                        options = ResikCategoryFilter.entries,
                        selected = filter,
                        onSelect = { filter = it },
                        leadingIcon = { it.icon },
                        count = { f ->
                            if (f.code == null) plan.items.size
                            else plan.items.count { it.category == f.code }
                        },
                        label = { f ->
                            when (f) {
                                ResikCategoryFilter.ALL -> stringResource(R.string.resik_filter_all)
                                ResikCategoryFilter.APP_CACHE -> stringResource(R.string.resik_filter_app_cache)
                                ResikCategoryFilter.ORPHANED -> stringResource(R.string.resik_filter_orphaned)
                                ResikCategoryFilter.CLUTTER -> stringResource(R.string.resik_filter_clutter)
                                ResikCategoryFilter.DUPLICATES -> stringResource(R.string.resik_filter_duplicates)
                                ResikCategoryFilter.CUSTOM_RULES -> stringResource(R.string.resik_filter_rules)
                            }
                        },
                    )
                }

                if (filteredItems.isNotEmpty()) {
                    item(key = "quick_select_bar") {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    selectedIds = plan.items.filter { it.risk == "SAFE" }.map { it.id }.toSet()
                                },
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Select Safe", maxLines = 1)
                            }
                            FilledTonalButton(
                                onClick = {
                                    selectedIds = selectedIds + filteredItems.map { it.id }
                                },
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Select Visible", maxLines = 1)
                            }
                            FilledTonalButton(
                                onClick = { selectedIds = emptySet() },
                                enabled = selectedIds.isNotEmpty(),
                            ) {
                                Text("Clear")
                            }
                        }
                    }
                }
                if (plan.omittedItems > 0) {
                    item(key = "omitted_notice") {
                        Text(
                            text = "Showing largest items first (+${plan.omittedItems} smaller items omitted for fast IPC).",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                }

                if (filteredItems.isEmpty()) {
                    item(key = "empty_state") {
                        LarasEmptyState(
                            title = if (plan.createdEpoch == 0L) stringResource(R.string.resik_empty_idle_title)
                            else stringResource(R.string.resik_empty_clean_title),
                            body = if (plan.createdEpoch == 0L) stringResource(R.string.resik_empty_idle_body)
                            else stringResource(R.string.resik_empty_clean_body),
                            icon = if (plan.createdEpoch == 0L) Icons.Rounded.CleaningServices
                            else Icons.Rounded.CheckCircle,
                        )
                    }
                } else {
                    val groupCount = appGroups.size + if (looseItems.isEmpty()) 0 else 1
                    itemsIndexed(appGroups, key = { _, (pkg, _) -> "pkg_$pkg" }) { idx, (pkg, items) ->
                        ResikAppGroupCard(
                            packageName = pkg,
                            items = items,
                            selectedIds = selectedIds,
                            expanded = pkg in expandedCacheApps,
                            shape = LarasShapes.grouped(idx, groupCount),
                            onToggleExpand = {
                                expandedCacheApps = if (pkg in expandedCacheApps) {
                                    expandedCacheApps - pkg
                                } else {
                                    expandedCacheApps + pkg
                                }
                            },
                            onCheckedChange = { checked ->
                                val ids = items.map { it.id }.toSet()
                                selectedIds = if (checked) selectedIds + ids else selectedIds - ids
                            },
                            onToggleItem = { id ->
                                selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
                            },
                        )
                    }
                    if (looseItems.isNotEmpty()) {
                        item(key = "loose_files") {
                            val expanded = "loose" in expandedCacheApps
                            val allChecked = looseItems.all { it.id in selectedIds }
                            LarasCollapsibleCard(
                                title = "Other files",
                                summary = "${looseItems.size} files · ${Formatter.formatShortFileSize(context, looseItems.sumOf { it.sizeBytes })}",
                                expanded = expanded,
                                onToggleExpand = {
                                    expandedCacheApps = if (expanded) expandedCacheApps - "loose" else expandedCacheApps + "loose"
                                },
                                leadingIcon = Icons.Rounded.FolderOpen,
                                checked = allChecked,
                                onCheckedChange = { checked ->
                                    val ids = looseItems.map { it.id }.toSet()
                                    selectedIds = if (checked) selectedIds + ids else selectedIds - ids
                                },
                                shape = LarasShapes.grouped(appGroups.size, groupCount),
                            ) {
                                ResikClusteredFiles(
                                    items = looseItems,
                                    selectedIds = selectedIds,
                                    onToggleItem = { id ->
                                        selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
                                    },
                                )
                            }
                        }
                    }
                }
            }

            ResikTab.STORAGE -> {
                item(key = "device_volume") {
                    val (used, total) = volumeUsage
                    SectionCard(
                        title = "Internal Storage",
                        subtitle = "${Formatter.formatShortFileSize(context, used)} used of ${Formatter.formatShortFileSize(context, total)}",
                    ) {
                        StorageDistributionRow("Used Partition Space (/data)", used, total)
                    }
                }

                item(key = "storage_breakdown") {
                    val b = plan.breakdown
                    SectionCard(
                        title = "Storage Breakdown",
                        subtitle = "Measured ${Formatter.formatShortFileSize(context, b.totalMeasuredBytes)} (${Formatter.formatShortFileSize(context, b.totalPhysicalBytes)} physical blocks) · ${plan.inaccessibleDirs} inaccessible folders",
                    ) {
                        StorageDistributionRow("App Cache", b.appCacheBytes, b.totalMeasuredBytes)
                        StorageDistributionRow("Media (Photos, Video, Audio)", b.mediaBytes, b.totalMeasuredBytes)
                        StorageDistributionRow("Archives & APK Bundles", b.archiveApkBytes, b.totalMeasuredBytes)
                        StorageDistributionRow("Documents", b.documentBytes, b.totalMeasuredBytes)
                        StorageDistributionRow("Other App & System Data", b.otherBytes, b.totalMeasuredBytes)
                    }
                }

                // Quick Review for Top Large Files (>= 10 MB)
                val largeFiles = plan.breakdown.largeFiles
                if (largeFiles.isNotEmpty() && reviewIndex < largeFiles.size) {
                    item(key = "quick_review") {
                        val current = largeFiles[reviewIndex]
                        SectionCard(
                            title = "Quick Review — Large Files (${reviewIndex + 1}/${largeFiles.size})",
                            subtitle = Formatter.formatShortFileSize(context, current.sizeBytes),
                        ) {
                            Text(
                                text = current.path,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilledTonalButton(
                                    onClick = { reviewIndex++ },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Rounded.SkipNext, null, Modifier.size(16.dp))
                                    Spacer(Modifier.size(4.dp))
                                    Text("Keep")
                                }
                                Button(
                                    onClick = {
                                        scope.launch {
                                            val ok = repo.quarantineQuickReviewPath(current.path)
                                            recoveryItems = repo.listRecoveryBin()
                                            reviewIndex++
                                            snackbar.showSnackbar(
                                                if (ok) "Moved to Recovery Bin" else "Could not move file"
                                            )
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("Move to Bin")
                                }
                            }
                        }
                    }
                }

                item(key = "padat_synergy") {
                    LarasNavRow(
                        title = "Compress Apps with Padat",
                        summary = "Reclaim additional space with transparent F2FS compression on app binaries",
                        leading = { LarasIconCircle(Icons.Rounded.Compress) },
                        onClick = onOpenPadat,
                    )
                }

                if (plan.breakdown.appRollups.isNotEmpty()) {
                    item(key = "app_rollups_header") {
                        LarasSectionHeader(title = "Largest Apps (${plan.breakdown.appRollups.size})")
                    }
                    itemsIndexed(plan.breakdown.appRollups, key = { _, a -> "app_${a.packageName}" }) { idx, a ->
                        Surface(
                            shape = LarasShapes.grouped(idx, plan.breakdown.appRollups.size),
                            color = LarasSurfaces.card,
                            onClick = {
                                query = a.packageName
                                filter = ResikCategoryFilter.ALL
                                tab = ResikTab.OVERVIEW
                            },
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                AppIcon(a.packageName, size = 32.dp)
                                Text(
                                    a.packageName,
                                    Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    Formatter.formatShortFileSize(context, a.sizeBytes),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }

                if (plan.breakdown.dirRollups.isNotEmpty()) {
                    item(key = "dir_rollups_header") {
                        LarasSectionHeader(title = "Largest Folders (${plan.breakdown.dirRollups.size})")
                    }
                    itemsIndexed(plan.breakdown.dirRollups, key = { _, d -> d.path }) { idx, d ->
                        Surface(
                            shape = LarasShapes.grouped(idx, plan.breakdown.dirRollups.size),
                            color = LarasSurfaces.card,
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(
                                    d.path,
                                    Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    Formatter.formatShortFileSize(context, d.sizeBytes),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }

            ResikTab.RECOVERY_BIN -> {
                item(key = "bin_actions") {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = {
                                scope.launch {
                                    val count = repo.restoreRecoveryBin()
                                    recoveryItems = repo.listRecoveryBin()
                                    snackbar.showSnackbar("Restored $count items from Recovery Bin")
                                }
                            },
                            enabled = recoveryItems.isNotEmpty(),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.RestoreFromTrash, null, Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(stringResource(R.string.resik_action_restore_all))
                        }
                        FilledTonalButton(
                            onClick = {
                                scope.launch {
                                    val count = repo.purgeRecoveryBin(expiredOnly = false)
                                    recoveryItems = repo.listRecoveryBin()
                                    snackbar.showSnackbar("Permanently removed $count files")
                                }
                            },
                            enabled = recoveryItems.isNotEmpty(),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.DeleteSweep, null, Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(stringResource(R.string.resik_action_empty_bin))
                        }
                    }
                }
                if (recoveryItems.isEmpty()) {
                    item(key = "recovery_empty") {
                        LarasEmptyState(
                            title = "Recovery Bin is Empty",
                            body = "Files moved to Recovery Bin are safely held for 7 days (up to 2 GB) before automatic cleanup.",
                            icon = Icons.Rounded.RestoreFromTrash,
                        )
                    }
                } else {
                    val recoveryGroups = recoveryItems
                        .groupBy { recoveryPackage(it.originalPath) }
                        .map { (pkg, files) -> pkg to files.sortedByDescending { it.sizeBytes } }
                        .sortedByDescending { (_, files) -> files.sumOf { it.sizeBytes } }
                    itemsIndexed(recoveryGroups, key = { _, (pkg, _) -> "bin_${pkg ?: "other"}" }) { idx, (pkg, files) ->
                        val resolved = rememberAppLabel(pkg.orEmpty())
                        val title = if (pkg == null || resolved.isBlank()) "Other files" else resolved
                        val total = files.sumOf { it.sizeBytes }
                        LarasCollapsibleCard(
                            title = title,
                            summary = "${files.size} files · ${Formatter.formatShortFileSize(context, total)}",
                            expanded = (pkg ?: "other") in expandedCacheApps,
                            onToggleExpand = {
                                val key = pkg ?: "other"
                                expandedCacheApps = if (key in expandedCacheApps) {
                                    expandedCacheApps - key
                                } else {
                                    expandedCacheApps + key
                                }
                            },
                            leading = {
                                if (pkg == null) {
                                    Icon(Icons.Rounded.FolderOpen, null, Modifier.size(40.dp))
                                } else {
                                    AppIcon(pkg, size = 40.dp)
                                }
                            },
                            shape = LarasShapes.grouped(idx, recoveryGroups.size),
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilledTonalButton(onClick = {
                                    scope.launch {
                                        repo.restoreRecoveryBin(files.map { it.id }.toSet())
                                        recoveryItems = repo.listRecoveryBin()
                                        snackbar.showSnackbar("Restored ${files.size} items")
                                    }
                                }) { Text("Restore all") }
                                FilledTonalButton(onClick = {
                                    scope.launch {
                                        repo.purgeRecoveryBin(files.map { it.id }.toSet(), expiredOnly = false)
                                        recoveryItems = repo.listRecoveryBin()
                                        snackbar.showSnackbar("Deleted ${files.size} items")
                                    }
                                }) { Text("Delete all") }
                            }
                            files.forEach { entry ->
                                Row(
                                    Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            entry.originalPath.substringAfterLast('/'),
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            entry.originalPath,
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            "${Formatter.formatShortFileSize(context, entry.sizeBytes)} · ${entry.category}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    IconButton(onClick = {
                                        scope.launch {
                                            repo.restoreRecoveryBin(setOf(entry.id))
                                            recoveryItems = repo.listRecoveryBin()
                                        }
                                    }) { Icon(Icons.Rounded.RestoreFromTrash, contentDescription = "Restore") }
                                    IconButton(onClick = {
                                        scope.launch {
                                            repo.purgeRecoveryBin(setOf(entry.id), expiredOnly = false)
                                            recoveryItems = repo.listRecoveryBin()
                                        }
                                    }) { Icon(Icons.Rounded.DeleteForever, contentDescription = "Delete permanently") }
                                }
                            }
                        }
                    }
                }
            }

            ResikTab.PROTECTED -> {
                item(key = "protected_apps_header") {
                    LarasSectionHeader(
                        title = "Protected Apps (${policy.protectedPackages.size})",
                        actionLabel = stringResource(R.string.resik_action_protect_app),
                        onAction = {
                            scope.launch {
                                pickerApps = withContext(Dispatchers.IO) {
                                    val pm = context.packageManager
                                    pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0))
                                        .map { app ->
                                            LarasPickerItem(
                                                packageName = app.packageName,
                                                label = pm.getApplicationLabel(app).toString(),
                                            )
                                        }
                                        .sortedBy { it.label.lowercase() }
                                }
                                showAppProtectPicker = true
                            }
                        },
                    )
                }
                itemsIndexed(policy.protectedPackages, key = { _, pkg -> pkg }) { idx, pkg ->
                    Surface(
                        shape = LarasShapes.grouped(idx, policy.protectedPackages.size),
                        color = LarasSurfaces.card,
                        onClick = {
                            scope.launch {
                                policy = repo.savePolicy(policy.copy(protectedPackages = policy.protectedPackages - pkg))
                            }
                        },
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            AppIcon(pkg, size = 32.dp)
                            Text(pkg, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            LarasBadge("PROTECTED", tone = Tone.GOOD)
                        }
                    }
                }

                item(key = "protected_paths_header") {
                    LarasSectionHeader(
                        title = "Protected Paths (${policy.protectedPaths.size})",
                        actionLabel = stringResource(R.string.resik_action_protect_path),
                        onAction = { showAddPathSheet = true },
                    )
                }
                itemsIndexed(policy.protectedPaths, key = { _, p -> "path_$p" }) { idx, path ->
                    Surface(
                        shape = LarasShapes.grouped(idx, policy.protectedPaths.size),
                        color = LarasSurfaces.card,
                        onClick = {
                            scope.launch {
                                policy = repo.savePolicy(policy.copy(protectedPaths = policy.protectedPaths - path))
                            }
                        },
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(path, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace))
                            LarasBadge("KEEP", tone = Tone.GOOD)
                        }
                    }
                }

                item(key = "custom_rules_header") {
                    LarasSectionHeader(
                        title = "Custom Rules (${policy.customRules.size})",
                        actionLabel = stringResource(R.string.resik_action_add_rule),
                        onAction = { showAddRuleSheet = true },
                    )
                }
                itemsIndexed(policy.customRules, key = { _, r -> r.id }) { idx, rule ->
                    LarasSwitchRow(
                        title = rule.label,
                        summary = "${rule.rootScope} · folder '${rule.requiredSegment}' · .${rule.extension}",
                        checked = rule.enabled,
                        shape = LarasShapes.grouped(idx, policy.customRules.size),
                        onCheckedChange = { enabled ->
                            val updated = policy.customRules.map { if (it.id == rule.id) it.copy(enabled = enabled) else it }
                            scope.launch { policy = repo.savePolicy(policy.copy(customRules = updated)) }
                        },
                    )
                }
            }

            ResikTab.SETTINGS -> {
                item(key = "settings_switches") {
                    Column(verticalArrangement = Arrangement.spacedBy(LarasSpacing.ItemGap)) {
                        LarasSwitchRow(
                            title = stringResource(R.string.resik_setting_app_cache),
                            summary = stringResource(R.string.resik_setting_app_cache_sub),
                            checked = policy.appCacheEnabled,
                            shape = LarasShapes.grouped(0, 8),
                            onCheckedChange = { v -> scope.launch { policy = repo.savePolicy(policy.copy(appCacheEnabled = v)) } },
                        )
                        LarasSwitchRow(
                            title = stringResource(R.string.resik_setting_orphaned),
                            summary = stringResource(R.string.resik_setting_orphaned_sub),
                            checked = policy.orphanedDataEnabled,
                            shape = LarasShapes.grouped(1, 8),
                            onCheckedChange = { v -> scope.launch { policy = repo.savePolicy(policy.copy(orphanedDataEnabled = v)) } },
                        )
                        LarasSwitchRow(
                            title = stringResource(R.string.resik_setting_clutter),
                            summary = stringResource(R.string.resik_setting_clutter_sub),
                            checked = policy.clutterEnabled,
                            shape = LarasShapes.grouped(2, 8),
                            onCheckedChange = { v -> scope.launch { policy = repo.savePolicy(policy.copy(clutterEnabled = v)) } },
                        )
                        LarasSwitchRow(
                            title = stringResource(R.string.resik_setting_empty_folders),
                            summary = stringResource(R.string.resik_setting_empty_folders_sub),
                            checked = policy.clutterEmptyFolders,
                            shape = LarasShapes.grouped(3, 8),
                            onCheckedChange = { v -> scope.launch { policy = repo.savePolicy(policy.copy(clutterEmptyFolders = v)) } },
                        )
                        LarasSwitchRow(
                            title = stringResource(R.string.resik_setting_stale_apks),
                            summary = stringResource(R.string.resik_setting_stale_apks_sub),
                            checked = policy.clutterStaleApks,
                            shape = LarasShapes.grouped(4, 8),
                            onCheckedChange = { v -> scope.launch { policy = repo.savePolicy(policy.copy(clutterStaleApks = v)) } },
                        )
                        LarasSwitchRow(
                            title = stringResource(R.string.resik_setting_duplicates),
                            summary = stringResource(R.string.resik_setting_duplicates_sub),
                            checked = policy.exactDuplicatesEnabled,
                            shape = LarasShapes.grouped(5, 8),
                            onCheckedChange = { v -> scope.launch { policy = repo.savePolicy(policy.copy(exactDuplicatesEnabled = v)) } },
                        )
                        LarasSwitchRow(
                            title = stringResource(R.string.resik_setting_recovery_bin),
                            summary = stringResource(R.string.resik_setting_recovery_bin_sub),
                            checked = policy.recoveryBinEnabled,
                            shape = LarasShapes.grouped(6, 8),
                            onCheckedChange = { v -> scope.launch { policy = repo.savePolicy(policy.copy(recoveryBinEnabled = v)) } },
                        )
                        LarasSwitchRow(
                            title = stringResource(R.string.resik_setting_auto_clean),
                            summary = stringResource(R.string.resik_setting_auto_clean_sub),
                            checked = policy.autoCleanEnabled,
                            shape = LarasShapes.grouped(7, 8),
                            onCheckedChange = { v -> scope.launch { policy = repo.savePolicy(policy.copy(autoCleanEnabled = v)) } },
                        )
                    }
                }
                if (policy.activityLog.isNotEmpty()) {
                    item(key = "activity_log_header") {
                        LarasSectionHeader(title = "Activity Log (${policy.activityLog.size})")
                    }
                    itemsIndexed(policy.activityLog, key = { idx, h -> "${h.tsEpoch}_$idx" }) { idx, h ->
                        Surface(
                            shape = LarasShapes.grouped(idx, policy.activityLog.size),
                            color = LarasSurfaces.card,
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column {
                                    Text(
                                        Formatter.formatShortFileSize(context, h.freedBytes),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        "${h.deletedCount} removed · ${h.quarantinedCount} moved to Bin",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                                        .format(Date(h.tsEpoch * 1000L)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showConfirmSheet) {
        LarasModalSheet(onDismiss = { showConfirmSheet = false }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Rounded.VerifiedUser, null, tint = MaterialTheme.colorScheme.primary)
                Text(stringResource(R.string.resik_confirm_title), style = MaterialTheme.typography.titleLarge)
            }
            Text(
                text = "${stringResource(R.string.resik_confirm_body)}\n\nPlan SHA-256: ${plan.planDigest.take(16)}… · ${selectedIds.size} items (${Formatter.formatShortFileSize(context, selectedBytes)})",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                    onClick = {
                        showConfirmSheet = false
                        scope.launch {
                            val rep = repo.executePlan(selectedIds, dryRun = true, useRecoveryBin = policy.recoveryBinEnabled)
                            snackbar.showSnackbar(
                                "Dry-run verified ${rep.deletedCount} items (${Formatter.formatShortFileSize(context, rep.freedBytes)}), ${rep.skippedToctouCount} TOCTOU skips"
                            )
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.resik_action_dry_run))
                }
                Button(
                    onClick = {
                        showConfirmSheet = false
                        cleaning = true
                        val requested = selectedIds
                        scope.launch {
                            try {
                                val rep = repo.executePlan(requested, dryRun = false, useRecoveryBin = policy.recoveryBinEnabled)
                                val removed = when {
                                    rep.removedIds.isNotEmpty() -> rep.removedIds.toSet()
                                    rep.errorCount == 0L && rep.skippedToctouCount == 0L &&
                                        (rep.deletedCount > 0L || rep.quarantinedCount > 0L) -> requested
                                    else -> emptySet()
                                }
                                if (removed.isNotEmpty()) {
                                    val removedBytes = plan.items.filter { it.id in removed }.sumOf { it.sizeBytes }
                                    plan = plan.copy(
                                        items = plan.items.filter { it.id !in removed },
                                        reclaimableBytes = (plan.reclaimableBytes - removedBytes).coerceAtLeast(0L),
                                    )
                                    selectedIds = selectedIds - removed
                                }
                                policy = repo.getPolicy()
                                recoveryItems = repo.listRecoveryBin()
                                val failure = if (rep.errorCount > 0L) {
                                    val why = rep.details.firstOrNull().orEmpty()
                                    if (why.isEmpty()) {
                                        " ${rep.errorCount} failed."
                                    } else {
                                        " ${rep.errorCount} failed: $why"
                                    }
                                } else {
                                    ""
                                }
                                val message = if (rep.freedBytes > 0L || rep.deletedCount > 0L || rep.quarantinedCount > 0L) {
                                    "Freed ${Formatter.formatShortFileSize(context, rep.freedBytes)} (${rep.deletedCount} removed, ${rep.quarantinedCount} moved to Bin)$failure"
                                } else {
                                    "Nothing removed (${rep.errorCount} errors, ${rep.skippedToctouCount} skipped). The files are still there.$failure"
                                }
                                snackbar.showSnackbar(message)
                            } finally {
                                cleaning = false
                            }
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.resik_action_clean))
                }
            }
        }
    }

    if (showAddPathSheet) {
        var newPath by remember { mutableStateOf("/data/media/0/") }
        LarasModalSheet(onDismiss = { showAddPathSheet = false }) {
            Text("Protect Folder Path", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(
                value = newPath,
                onValueChange = { newPath = it },
                label = { Text("Absolute Path") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = {
                    val cleaned = newPath.trim().trimEnd('/')
                    showAddPathSheet = false
                    if (cleaned.startsWith("/") && cleaned.length > 1 && cleaned !in policy.protectedPaths) {
                        scope.launch {
                            policy = repo.savePolicy(policy.copy(protectedPaths = policy.protectedPaths + cleaned))
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Save Protected Path")
            }
        }
    }

    if (showAddRuleSheet) {
        var label by remember { mutableStateOf("Old Download Archives") }
        var segment by remember { mutableStateOf("Download") }
        var ext by remember { mutableStateOf("zip") }
        LarasModalSheet(onDismiss = { showAddRuleSheet = false }) {
            Text("Add Custom Rule", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(
                value = label,
                onValueChange = { label = it },
                label = { Text("Rule Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = segment,
                onValueChange = { segment = it },
                label = { Text("Required Folder Segment (no *)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = ext,
                onValueChange = { ext = it },
                label = { Text("File Extension (e.g. zip, log)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = {
                    val newRule = ResikCustomRule(
                        id = "rule_${System.currentTimeMillis()}",
                        label = label.trim().ifEmpty { "Custom Rule" },
                        requiredSegment = segment.trim(),
                        extension = ext.trim().trimStart('.'),
                    )
                    showAddRuleSheet = false
                    scope.launch {
                        policy = repo.savePolicy(policy.copy(customRules = policy.customRules + newRule))
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Save Rule")
            }
        }
    }

    if (showAppProtectPicker) {
        LarasAppPickerSheet(
            apps = pickerApps,
            selected = policy.protectedPackages.toSet(),
            searchPlaceholder = "Search apps to protect…",
            title = stringResource(R.string.resik_action_protect_app),
            onDismiss = { showAppProtectPicker = false },
            onPick = { pkg ->
                val updated = if (pkg in policy.protectedPackages) {
                    policy.protectedPackages - pkg
                } else {
                    policy.protectedPackages + pkg
                }
                scope.launch { policy = repo.savePolicy(policy.copy(protectedPackages = updated)) }
            },
        )
    }
}

@Composable
private fun rememberAppLabel(packageName: String): String {
    val context = LocalContext.current
    val label by produceState(packageName, packageName) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val pm = context.packageManager
                pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
            }.getOrDefault(packageName)
        }
    }
    return label
}

private fun parentFolder(path: String): String = path.substringBeforeLast('/', "")

private fun folderTitle(folder: String): String {
    val parts = folder.split('/').filter { it.isNotEmpty() }
    return if (parts.size >= 2) parts.takeLast(2).joinToString("/") else folder.ifBlank { "Files" }
}

/**
 * Shard buckets are one cache. ExoPlayer uses `exoplayer/0` and `videocache/3`,
 * Roblox uses `rbx-storage/ff`, YouTube keeps one folder per video under `media/cache`.
 */
private fun groupingFolder(path: String): String {
    val parts = path.split('/')
    if (parts.size < 3) return parentFolder(path)
    for (i in parts.lastIndex - 1 downTo 1) {
        val name = parts[i]
        if (name.isEmpty()) continue
        val cacheRoot = name.equals("rbx-storage", ignoreCase = true) ||
            name.equals("img_cache", ignoreCase = true) ||
            name.equals("videocache", ignoreCase = true) ||
            name.contains("exoplayer", ignoreCase = true) ||
            (name == "cache" && parts.getOrNull(i - 1) == "media")
        if (cacheRoot) return parts.subList(0, i + 1).joinToString("/")
    }
    return parentFolder(path)
}

private data class FolderCluster(
    val title: String,
    val path: String,
    val items: List<ResikPlanItem>,
)

private fun commonParent(paths: List<String>): String {
    if (paths.isEmpty()) return ""
    val split = paths.map { parentFolder(it).split('/') }
    val limit = split.minOf { it.size }
    val kept = mutableListOf<String>()
    for (index in 0 until limit) {
        val segment = split[0][index]
        if (split.all { it[index] == segment }) kept += segment else break
    }
    return kept.joinToString("/")
}

private fun clusterByFolder(items: List<ResikPlanItem>): Pair<List<FolderCluster>, List<ResikPlanItem>> {
    // Group by the visible folder name, not the full parent path. WebView keeps a
    // separate Code Cache/js per profile; those should still be one folder in the app.
    // ExoPlayer buckets, Roblox rbx-storage, and YouTube media/cache collapse too.
    val grouped = items.groupBy { folderTitle(groupingFolder(it.path)) }
    val clusters = grouped
        .filter { it.value.size >= 2 }
        .map { (_, files) ->
            val sorted = files.sortedByDescending { it.sizeBytes }
            FolderCluster(folderTitle(groupingFolder(sorted.first().path)), commonParent(sorted.map { it.path }), sorted)
        }
        .sortedByDescending { it.items.sumOf { file -> file.sizeBytes } }
    val singles = grouped
        .filter { it.value.size < 2 }
        .flatMap { it.value }
        .sortedByDescending { it.sizeBytes }
    return clusters to singles
}

private fun recoveryPackage(path: String): String? {
    val parts = path.split('/').filter { it.isNotEmpty() }
    if (parts.size >= 3 && parts[0] == "data" && parts[1] == "data") return parts[2]
    if (parts.size >= 4 && parts[0] == "data" && (parts[1] == "user" || parts[1] == "user_de")) {
        return parts[3]
    }
    val android = parts.indexOf("Android")
    if (android >= 0 && android + 2 < parts.size && parts[android + 1] in setOf("data", "media", "obb")) {
        return parts[android + 2]
    }
    return null
}

@Composable
private fun ResikClusteredFiles(
    items: List<ResikPlanItem>,
    selectedIds: Set<String>,
    onToggleItem: (String) -> Unit,
) {
    val context = LocalContext.current
    val (folders, singles) = clusterByFolder(items)
    var openFolders by remember { mutableStateOf(setOf<String>()) }
    folders.forEach { folder ->
        val folderIds = folder.items.map { it.id }.toSet()
        val allChecked = folder.items.all { it.id in selectedIds }
        val open = folder.title in openFolders
        Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(LarasShapes.Inset)
                    .clickable {
                        openFolders = if (open) openFolders - folder.title else openFolders + folder.title
                    }
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    Icons.Rounded.ExpandMore,
                    contentDescription = if (open) "Hide files" else "Show files",
                    modifier = Modifier.size(20.dp).rotate(if (open) 180f else 0f),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        text = folder.title,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${folder.items.size} files · ${Formatter.formatShortFileSize(context, folder.items.sumOf { it.sizeBytes })}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (folder.path.isNotEmpty()) {
                        Text(
                            text = folder.path,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                FilledTonalButton(
                    onClick = {
                        if (allChecked) folderIds.forEach { id -> if (id in selectedIds) onToggleItem(id) }
                        else folderIds.forEach { id -> if (id !in selectedIds) onToggleItem(id) }
                    },
                ) {
                    Text(if (allChecked) "Clear" else "Select")
                }
            }
            if (open) {
                folder.items.forEach { child ->
                    ResikFileLine(
                        item = child,
                        selected = child.id in selectedIds,
                        onToggle = { onToggleItem(child.id) },
                    )
                }
            }
        }
    }
    singles.forEach { child ->
        ResikFileLine(
            item = child,
            selected = child.id in selectedIds,
            onToggle = { onToggleItem(child.id) },
        )
    }
}

@Composable
private fun ResikFileLine(
    item: ResikPlanItem,
    selected: Boolean,
    onToggle: () -> Unit,
) {
    val context = LocalContext.current
    val name = item.path.substringAfterLast('/')
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = name,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = item.path,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = Formatter.formatShortFileSize(context, item.sizeBytes),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Checkbox(checked = selected, onCheckedChange = { onToggle() })
    }
}

@Composable
private fun ResikAppGroupCard(
    packageName: String,
    items: List<ResikPlanItem>,
    selectedIds: Set<String>,
    expanded: Boolean,
    shape: androidx.compose.ui.graphics.Shape,
    onToggleExpand: () -> Unit,
    onCheckedChange: (Boolean) -> Unit,
    onToggleItem: (String) -> Unit,
) {
    val context = LocalContext.current
    val label = rememberAppLabel(packageName)
    val total = items.sumOf { it.sizeBytes }
    LarasCollapsibleCard(
        title = label,
        summary = "${items.size} files · ${Formatter.formatShortFileSize(context, total)}",
        expanded = expanded,
        onToggleExpand = onToggleExpand,
        leading = { AppIcon(packageName, size = 40.dp) },
        checked = items.all { it.id in selectedIds },
        onCheckedChange = onCheckedChange,
        shape = shape,
    ) {
        ResikClusteredFiles(items, selectedIds, onToggleItem)
    }
}

@Composable
private fun ResikPlanItemCard(
    item: ResikPlanItem,
    selected: Boolean,
    shape: androidx.compose.ui.graphics.Shape,
    onToggle: () -> Unit,
) {
    val context = LocalContext.current
    Surface(
        shape = shape,
        color = LarasSurfaces.card,
        onClick = onToggle,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (item.packageName.isNotBlank()) {
                AppIcon(item.packageName, size = 36.dp)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    LarasBadge(
                        text = item.category.replace('_', ' '),
                        tone = if (item.risk == "SAFE") Tone.GOOD else Tone.WARN,
                    )
                    Text(
                        text = Formatter.formatShortFileSize(context, item.sizeBytes),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Text(
                    text = item.path,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = item.reason,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Checkbox(checked = selected, onCheckedChange = { onToggle() })
        }
    }
}

@Composable
private fun StorageDistributionRow(label: String, bytes: Long, total: Long) {
    val context = LocalContext.current
    val fraction = if (total > 0L) (bytes.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(
                Formatter.formatShortFileSize(context, bytes),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier.fillMaxWidth().height(6.dp),
        )
    }
}
