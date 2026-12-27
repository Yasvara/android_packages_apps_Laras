/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.laras.ui.pantau

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.util.Locale
import kotlinx.coroutines.launch
import org.yasvara.laras.data.pantau.PantauMonitorRepository
import org.yasvara.laras.data.pantau.ProcessDetail
import org.yasvara.laras.data.pantau.ProcessEntry
import org.yasvara.laras.data.pantau.ProcessListSnapshot
import org.yasvara.laras.ui.components.LarasSpacing
import org.yasvara.laras.ui.components.LarasSurfaces

private enum class ProcSortField(val label: String, val defaultAscending: Boolean) {
    CPU("CPU", defaultAscending = false),
    RES("RES", defaultAscending = false),
    PID("PID", defaultAscending = true),
    UID("UID", defaultAscending = true),
    NAME("Name", defaultAscending = true),
}

private enum class ProcFilter(val label: String) {
    ALL("All"),
    APPS("Apps"),
    NATIVE("Native"),
}

private data class ProcessGroup(
    val key: String,
    val displayName: String,
    val packageName: String,
    val isUserApp: Boolean,
    val primaryEntry: ProcessEntry,
    val members: List<ProcessEntry>,
    val totalCpuPct: Float,
    val totalResMb: Float,
    val minPid: Int,
    val uid: Int,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProcessesScreen(
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val flow = remember(context) { PantauMonitorRepository.observeProcesses(context, intervalMs = 1500L) }
    val snap by flow.collectAsStateWithLifecycle(initialValue = ProcessListSnapshot())

    var query by rememberSaveable { mutableStateOf("") }
    var sortField by rememberSaveable { mutableStateOf(ProcSortField.CPU) }
    var ascending by rememberSaveable { mutableStateOf(false) }
    var filter by rememberSaveable { mutableStateOf(ProcFilter.APPS) }
    var grouped by rememberSaveable { mutableStateOf(false) }
    var expandedGroups by remember { mutableStateOf(setOf<String>()) }
    var selectedProc by remember { mutableStateOf<ProcessEntry?>(null) }

    val onSelectSort: (ProcSortField) -> Unit = { clicked ->
        if (sortField == clicked) {
            ascending = !ascending
        } else {
            sortField = clicked
            ascending = clicked.defaultAscending
        }
    }

    val visibleProcs = remember(snap.processes, query, sortField, ascending, filter) {
        val needle = query.trim()
        val filtered = snap.processes.filter { proc ->
            val matchFilter = when (filter) {
                ProcFilter.ALL -> true
                ProcFilter.APPS -> proc.isUserApp
                ProcFilter.NATIVE -> !proc.isUserApp
            }
            val matchQuery = needle.isEmpty() ||
                proc.displayName.contains(needle, ignoreCase = true) ||
                proc.processName.contains(needle, ignoreCase = true) ||
                proc.packageName.contains(needle, ignoreCase = true) ||
                proc.comm.contains(needle, ignoreCase = true) ||
                proc.userLabel.contains(needle, ignoreCase = true) ||
                proc.pid.toString().contains(needle) ||
                proc.uid.toString().contains(needle)
            matchFilter && matchQuery
        }
        val comparator: Comparator<ProcessEntry> = when (sortField) {
            ProcSortField.CPU -> compareBy<ProcessEntry> { it.cpuPct }.thenBy { it.resMb }
            ProcSortField.RES -> compareBy<ProcessEntry> { it.resMb }.thenBy { it.cpuPct }
            ProcSortField.PID -> compareBy<ProcessEntry> { it.pid }
            ProcSortField.UID -> compareBy<ProcessEntry> { it.uid }.thenBy { it.pid }
            ProcSortField.NAME -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.displayName }
        }
        if (ascending) filtered.sortedWith(comparator) else filtered.sortedWith(comparator.reversed())
    }

    val groupedProcs = remember(visibleProcs, grouped, sortField, ascending) {
        if (!grouped) {
            emptyList()
        } else {
            val byKey = visibleProcs.groupBy { proc ->
                when {
                    proc.packageName.isNotBlank() -> "pkg:${proc.packageName}"
                    proc.processName.contains(':') -> "proc:${proc.processName.substringBefore(':')}"
                    else -> "raw:${proc.uid}:${proc.displayName}"
                }
            }
            val groups = byKey.map { (key, members) ->
                val lead = members.firstOrNull { it.icon != null } ?: members.first()
                ProcessGroup(
                    key = key,
                    displayName = lead.displayName,
                    packageName = lead.packageName.ifBlank { lead.processName.substringBefore(':') },
                    isUserApp = members.any { it.isUserApp },
                    primaryEntry = lead,
                    members = members,
                    totalCpuPct = members.sumOf { it.cpuPct.toDouble() }.toFloat(),
                    totalResMb = members.sumOf { it.resMb.toDouble() }.toFloat(),
                    minPid = members.minOf { it.pid },
                    uid = lead.uid,
                )
            }
            val comparator: Comparator<ProcessGroup> = when (sortField) {
                ProcSortField.CPU -> compareBy<ProcessGroup> { it.totalCpuPct }.thenBy { it.totalResMb }
                ProcSortField.RES -> compareBy<ProcessGroup> { it.totalResMb }.thenBy { it.totalCpuPct }
                ProcSortField.PID -> compareBy<ProcessGroup> { it.minPid }
                ProcSortField.UID -> compareBy<ProcessGroup> { it.uid }.thenBy { it.minPid }
                ProcSortField.NAME -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.displayName }
            }
            if (ascending) groups.sortedWith(comparator) else groups.sortedWith(comparator.reversed())
        }
    }

    val scheme = MaterialTheme.colorScheme
    val countLabel = if (grouped) "${groupedProcs.size} / ${visibleProcs.size}" else "${visibleProcs.size}"

    Scaffold(
        containerColor = LarasSurfaces.pageCanvas,
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Processes",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                        )
                        Surface(
                            shape = CircleShape,
                            color = scheme.secondaryContainer,
                        ) {
                            Text(
                                text = countLabel,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = scheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    val groupBg by animateColorAsState(
                        targetValue = if (grouped) scheme.primaryContainer else Color.Transparent,
                        label = "group-bg",
                    )
                    val groupFg by animateColorAsState(
                        targetValue = if (grouped) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                        label = "group-fg",
                    )
                    Surface(
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .clip(CircleShape)
                            .clickable { grouped = !grouped },
                        shape = CircleShape,
                        color = groupBg,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Layers,
                                contentDescription = "Group by app",
                                tint = groupFg,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "Group",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                color = groupFg,
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = LarasSurfaces.pageCanvas,
                    scrolledContainerColor = LarasSurfaces.pageCanvas,
                ),
            )
        },
        bottomBar = {
            ProcessesBottomDock(
                query = query,
                onQueryChange = { query = it },
                sortField = sortField,
                ascending = ascending,
                onSelectSortField = onSelectSort,
                onToggleDirection = { ascending = !ascending },
                filter = filter,
                onSelectFilter = { filter = it },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = LarasSpacing.ScreenHorizontal, vertical = 4.dp),
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(22.dp),
                color = LarasSurfaces.card,
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    ProcessTableHeader(
                        sortField = sortField,
                        ascending = ascending,
                        onSelectSort = onSelectSort,
                    )
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = scheme.outlineVariant.copy(alpha = 0.4f),
                    )

                    if (visibleProcs.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (!snap.connected) "Connecting to Pantau…" else "No matching processes",
                                style = MaterialTheme.typography.bodyMedium,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    } else if (grouped) {
                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                            itemsIndexed(
                                items = groupedProcs,
                                key = { _, group -> group.key },
                            ) { idx, group ->
                                val isExpanded = group.key in expandedGroups
                                ProcessGroupRow(
                                    group = group,
                                    expanded = isExpanded,
                                    query = query.trim(),
                                    onToggleExpand = {
                                        if (group.members.size == 1) {
                                            selectedProc = group.members.first()
                                        } else {
                                            expandedGroups = if (isExpanded) {
                                                expandedGroups - group.key
                                            } else {
                                                expandedGroups + group.key
                                            }
                                        }
                                    },
                                    onSelectMember = { selectedProc = it },
                                )
                                if (idx < groupedProcs.lastIndex) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(start = 48.dp, end = 12.dp),
                                        thickness = 0.5.dp,
                                        color = scheme.outlineVariant.copy(alpha = 0.22f),
                                    )
                                }
                            }
                        }
                    } else {
                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                            itemsIndexed(
                                items = visibleProcs,
                                key = { _, item -> "${item.pid}_${item.uid}_${item.processName}" },
                            ) { idx, proc ->
                                CompactProcessRow(
                                    proc = proc,
                                    query = query.trim(),
                                    onClick = { selectedProc = proc },
                                )
                                if (idx < visibleProcs.lastIndex) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(start = 48.dp, end = 12.dp),
                                        thickness = 0.5.dp,
                                        color = scheme.outlineVariant.copy(alpha = 0.22f),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val activeProc = selectedProc
    if (activeProc != null) {
        ProcessDetailBottomSheet(
            initialEntry = activeProc,
            onDismiss = { selectedProc = null },
            onAppInfo = { pkg ->
                PantauMonitorRepository.openAppInfo(context, pkg)
                selectedProc = null
            },
            onForceStop = { pkg ->
                scope.launch {
                    val ok = PantauMonitorRepository.forceStopPackage(context, pkg)
                    Toast.makeText(
                        context,
                        if (ok) "Force stopped $pkg" else "Unable to force stop $pkg",
                        Toast.LENGTH_SHORT,
                    ).show()
                    if (ok) selectedProc = null
                }
            },
            onKillPid = { pid ->
                val ok = PantauMonitorRepository.killProcessPid(pid)
                Toast.makeText(
                    context,
                    if (ok) "Killed PID $pid" else "Unable to kill PID $pid",
                    Toast.LENGTH_SHORT,
                ).show()
                if (ok) selectedProc = null
            },
        )
    }
}

@Composable
private fun ProcessTableHeader(
    sortField: ProcSortField,
    ascending: Boolean,
    onSelectSort: (ProcSortField) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(LarasSurfaces.nestedCard.copy(alpha = 0.7f))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(36.dp))
        val leftField = when (sortField) {
            ProcSortField.NAME -> ProcSortField.NAME
            ProcSortField.UID -> ProcSortField.UID
            else -> ProcSortField.PID
        }
        SortableColumnHeader(
            label = leftField.label.uppercase(Locale.US),
            active = sortField == ProcSortField.PID || sortField == ProcSortField.UID || sortField == ProcSortField.NAME,
            ascending = ascending,
            alignEnd = false,
            onClick = { onSelectSort(leftField) },
            modifier = Modifier.weight(1f),
        )
        SortableColumnHeader(
            label = "RES",
            active = sortField == ProcSortField.RES,
            ascending = ascending,
            alignEnd = true,
            onClick = { onSelectSort(ProcSortField.RES) },
            modifier = Modifier.width(64.dp),
        )
        SortableColumnHeader(
            label = "CPU",
            active = sortField == ProcSortField.CPU,
            ascending = ascending,
            alignEnd = true,
            onClick = { onSelectSort(ProcSortField.CPU) },
            modifier = Modifier.width(56.dp),
        )
    }
}

@Composable
private fun SortableColumnHeader(
    label: String,
    active: Boolean,
    ascending: Boolean,
    alignEnd: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val tint = if (active) scheme.primary else scheme.onSurfaceVariant
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 3.dp, vertical = 2.dp),
        horizontalArrangement = if (alignEnd) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.5.sp,
                fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                letterSpacing = 0.4.sp,
            ),
            color = tint,
            maxLines = 1,
        )
        if (active) {
            Spacer(Modifier.width(2.dp))
            Icon(
                imageVector = if (ascending) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                contentDescription = if (ascending) "Ascending" else "Descending",
                tint = tint,
                modifier = Modifier.size(12.dp),
            )
        }
    }
}

@Composable
private fun CompactProcessRow(
    proc: ProcessEntry,
    query: String,
    onClick: () -> Unit,
    indented: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val startPad = if (indented) 22.dp else 10.dp

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = startPad, end = 10.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProcessIconBadge(icon = proc.icon, size = if (indented) 22.dp else 28.dp)
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = highlightQuery(proc.displayName, query, scheme.onSurface, scheme.tertiary),
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.5.sp,
                        lineHeight = 15.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (proc.state == "R") {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = scheme.primary.copy(alpha = 0.16f),
                    ) {
                        Text(
                            text = "R",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = scheme.primary,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 0.5.dp),
                        )
                    }
                }
            }
            Text(
                text = formatColoredProcessName(
                    processName = proc.processName,
                    query = query,
                    pkgColor = scheme.primary,
                    subColor = scheme.onSurfaceVariant,
                    highlightColor = scheme.tertiary,
                ),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.5.sp,
                    lineHeight = 13.sp,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = buildString {
                if (proc.pid > 0) append("PID ${proc.pid}") else append("UID ${proc.uid}")
                if (proc.userLabel.isNotBlank()) append(" · ${proc.userLabel}")
                if (proc.threads > 0) append(" · ${proc.threads}T")
            }
            Text(
                text = meta,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 9.5.sp,
                    lineHeight = 12.sp,
                    fontFeatureSettings = "tnum",
                ),
                color = scheme.onSurfaceVariant.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(4.dp))
        Text(
            text = formatMemCompact(proc.resMb),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                fontFeatureSettings = "tnum",
            ),
            color = scheme.onSurface,
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.width(64.dp),
        )
        Text(
            text = String.format(Locale.US, "%.1f%%", proc.cpuPct),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = if (proc.cpuPct >= 5f) FontWeight.SemiBold else FontWeight.Normal,
                fontFeatureSettings = "tnum",
            ),
            color = when {
                proc.cpuPct >= 40f -> scheme.error
                proc.cpuPct >= 5f -> scheme.primary
                else -> scheme.onSurfaceVariant
            },
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.width(56.dp),
        )
    }
}

@Composable
private fun ProcessGroupRow(
    group: ProcessGroup,
    expanded: Boolean,
    query: String,
    onToggleExpand: () -> Unit,
    onSelectMember: (ProcessEntry) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggleExpand)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ProcessIconBadge(icon = group.primaryEntry.icon, size = 28.dp)
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        text = highlightQuery(group.displayName, query, scheme.onSurface, scheme.tertiary),
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.5.sp,
                            lineHeight = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (group.members.size > 1) {
                        Surface(
                            shape = CircleShape,
                            color = scheme.primaryContainer.copy(alpha = 0.7f),
                        ) {
                            Text(
                                text = "${group.members.size}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = scheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 0.5.dp),
                            )
                        }
                    }
                }
                Text(
                    text = highlightQuery(group.packageName, query, scheme.primary, scheme.tertiary),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.5.sp,
                        lineHeight = 13.sp,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = formatMemCompact(group.totalResMb),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    fontFeatureSettings = "tnum",
                ),
                color = scheme.onSurface,
                textAlign = TextAlign.End,
                maxLines = 1,
                modifier = Modifier.width(64.dp),
            )
            Row(
                modifier = Modifier.width(56.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = String.format(Locale.US, "%.1f%%", group.totalCpuPct),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = if (group.totalCpuPct >= 5f) FontWeight.SemiBold else FontWeight.Normal,
                        fontFeatureSettings = "tnum",
                    ),
                    color = if (group.totalCpuPct >= 5f) scheme.primary else scheme.onSurfaceVariant,
                    maxLines = 1,
                )
                if (group.members.size > 1) {
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }

        AnimatedVisibility(visible = expanded && group.members.size > 1) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(LarasSurfaces.nestedCard.copy(alpha = 0.45f)),
            ) {
                group.members.forEachIndexed { idx, member ->
                    CompactProcessRow(
                        proc = member,
                        query = query,
                        onClick = { onSelectMember(member) },
                        indented = true,
                    )
                    if (idx < group.members.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 52.dp, end = 12.dp),
                            thickness = 0.5.dp,
                            color = scheme.outlineVariant.copy(alpha = 0.18f),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProcessDetailBottomSheet(
    initialEntry: ProcessEntry,
    onDismiss: () -> Unit,
    onAppInfo: (String) -> Unit,
    onForceStop: (String) -> Unit,
    onKillPid: (Int) -> Unit,
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var detail by remember(initialEntry.pid) { mutableStateOf(ProcessDetail(entry = initialEntry)) }

    LaunchedEffect(initialEntry.pid) {
        detail = PantauMonitorRepository.loadProcessDetail(context, initialEntry)
    }

    val entry = detail.entry

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = LarasSurfaces.card,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ProcessIconBadge(icon = entry.icon, size = 40.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.displayName,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = formatColoredProcessName(
                            processName = entry.processName,
                            query = "",
                            pkgColor = scheme.primary,
                            subColor = scheme.onSurfaceVariant,
                            highlightColor = scheme.tertiary,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = scheme.secondaryContainer,
                ) {
                    Text(
                        text = entry.stateDescription,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = scheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                    )
                }
            }

            // Action buttons (App Info / Force Stop / Kill PID)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (entry.packageName.isNotBlank()) {
                    FilledTonalButton(
                        onClick = { onAppInfo(entry.packageName) },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    ) {
                        Icon(Icons.Rounded.Apps, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("App Info", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                    FilledTonalButton(
                        onClick = { onForceStop(entry.packageName) },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = scheme.errorContainer,
                            contentColor = scheme.onErrorContainer,
                        ),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    ) {
                        Icon(Icons.Rounded.StopCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Force Stop", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                }
                if (entry.pid > 1) {
                    FilledTonalButton(
                        onClick = { onKillPid(entry.pid) },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = scheme.errorContainer.copy(alpha = 0.7f),
                            contentColor = scheme.onErrorContainer,
                        ),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    ) {
                        Icon(Icons.Rounded.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Kill PID", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                }
            }

            // Telemetry Grid
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = LarasSurfaces.nestedCard,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DetailMetricRow(
                        leftLabel = "PID / PPID",
                        leftValue = "${entry.pid} / ${entry.ppid}",
                        rightLabel = "User / UID",
                        rightValue = "${entry.userLabel.ifBlank { "uid" }} (${entry.uid})",
                    )
                    DetailMetricRow(
                        leftLabel = "CPU / Threads",
                        leftValue = String.format(Locale.US, "%.1f%% · %dT", entry.cpuPct, entry.threads),
                        rightLabel = "RES Memory",
                        rightValue = formatMemCompact(entry.resMb),
                    )
                    DetailMetricRow(
                        leftLabel = "Shared (SHR)",
                        leftValue = formatMemCompact(entry.shrMb),
                        rightLabel = "Swap (ZRAM)",
                        rightValue = formatMemCompact(entry.swapMb),
                    )
                    if (detail.oomScoreAdj.isNotBlank() || detail.oomScore.isNotBlank()) {
                        DetailMetricRow(
                            leftLabel = "OOM Score Adj",
                            leftValue = detail.oomScoreAdj.ifBlank { "—" },
                            rightLabel = "OOM Score / Adj",
                            rightValue = "${detail.oomScore.ifBlank { "—" }} / ${detail.oomAdj.ifBlank { "—" }}",
                        )
                    }
                    if (detail.cpusAllowed.isNotBlank() || detail.voluntaryCtxt > 0L) {
                        DetailMetricRow(
                            leftLabel = "CPUs Allowed",
                            leftValue = detail.cpusAllowed.ifBlank { "—" },
                            rightLabel = "Context Switches",
                            rightValue = "${detail.voluntaryCtxt} / ${detail.nonvoluntaryCtxt}",
                        )
                    }
                }
            }

            // Kernel / CGroup / Cmdline details
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = LarasSurfaces.nestedCard,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    DetailMonoLine("Command", entry.comm.ifBlank { entry.displayName })
                    DetailMonoLine("Cmdline", entry.cmdline.ifBlank { entry.processName })
                    if (detail.cpuset.isNotBlank()) DetailMonoLine("Cpuset", detail.cpuset)
                    if (detail.cgroup.isNotBlank()) DetailMonoLine("CGroup", detail.cgroup)
                }
            }
        }
    }
}

@Composable
private fun DetailMetricRow(
    leftLabel: String,
    leftValue: String,
    rightLabel: String,
    rightValue: String,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = leftLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = scheme.onSurfaceVariant,
            )
            Text(
                text = leftValue,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                ),
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = rightLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = scheme.onSurfaceVariant,
            )
            Text(
                text = rightValue,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                ),
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun DetailMonoLine(label: String, value: String) {
    val scheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = scheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                lineHeight = 15.sp,
            ),
            color = scheme.onSurface,
        )
    }
}

@Composable
private fun ProcessesBottomDock(
    query: String,
    onQueryChange: (String) -> Unit,
    sortField: ProcSortField,
    ascending: Boolean,
    onSelectSortField: (ProcSortField) -> Unit,
    onToggleDirection: () -> Unit,
    filter: ProcFilter,
    onSelectFilter: (ProcFilter) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var sortMenuOpen by remember { mutableStateOf(false) }
    var filterMenuOpen by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = LarasSpacing.ScreenHorizontal, vertical = 6.dp),
        shape = RoundedCornerShape(22.dp),
        color = scheme.surfaceContainerHigh,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // Search box
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(scheme.surfaceContainerLowest.copy(alpha = 0.65f))
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(5.dp))
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(
                            text = "Search…",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodySmall.copy(color = scheme.onSurface),
                        cursorBrush = SolidColor(scheme.primary),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (query.isNotEmpty()) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Clear",
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(15.dp)
                            .clickable { onQueryChange("") },
                    )
                }
            }

            // Sort selector + ASC/DESC toggle
            Box {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = scheme.primaryContainer.copy(alpha = 0.75f),
                ) {
                    Row(
                        modifier = Modifier.height(34.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier
                                .clickable { sortMenuOpen = true }
                                .padding(start = 9.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = sortField.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = scheme.onPrimaryContainer,
                                maxLines = 1,
                            )
                            Icon(
                                imageVector = Icons.Rounded.ExpandMore,
                                contentDescription = "Sort field",
                                tint = scheme.onPrimaryContainer,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(16.dp)
                                .background(scheme.onPrimaryContainer.copy(alpha = 0.2f)),
                        )
                        Box(
                            modifier = Modifier
                                .clickable(onClick = onToggleDirection)
                                .padding(horizontal = 7.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (ascending) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                                contentDescription = if (ascending) "Ascending" else "Descending",
                                tint = scheme.onPrimaryContainer,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                }
                DropdownMenu(
                    expanded = sortMenuOpen,
                    onDismissRequest = { sortMenuOpen = false },
                ) {
                    ProcSortField.entries.forEach { field ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "By ${field.label}",
                                    fontWeight = if (field == sortField) FontWeight.SemiBold else FontWeight.Normal,
                                )
                            },
                            onClick = {
                                sortMenuOpen = false
                                onSelectSortField(field)
                            },
                        )
                    }
                }
            }

            // Filter selector
            Box {
                Surface(
                    modifier = Modifier
                        .height(34.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { filterMenuOpen = true },
                    shape = RoundedCornerShape(14.dp),
                    color = scheme.secondaryContainer,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = filter.label,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = scheme.onSecondaryContainer,
                            maxLines = 1,
                        )
                        Icon(
                            imageVector = Icons.Rounded.ExpandMore,
                            contentDescription = "Filter",
                            tint = scheme.onSecondaryContainer,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
                DropdownMenu(
                    expanded = filterMenuOpen,
                    onDismissRequest = { filterMenuOpen = false },
                ) {
                    ProcFilter.entries.forEach { item ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = item.label,
                                    fontWeight = if (item == filter) FontWeight.SemiBold else FontWeight.Normal,
                                )
                            },
                            onClick = {
                                filterMenuOpen = false
                                onSelectFilter(item)
                            },
                        )
                    }
                }
            }
        }
    }
}

private fun formatColoredProcessName(
    processName: String,
    query: String,
    pkgColor: Color,
    subColor: Color,
    highlightColor: Color,
): AnnotatedString = buildAnnotatedString {
    val colon = processName.indexOf(':')
    if (colon > 0) {
        pushStyle(SpanStyle(color = pkgColor))
        append(processName.substring(0, colon))
        pop()
        pushStyle(SpanStyle(color = subColor))
        append(processName.substring(colon))
        pop()
    } else {
        pushStyle(SpanStyle(color = if (processName.contains('.')) pkgColor else subColor))
        append(processName)
        pop()
    }
    if (query.isNotEmpty()) {
        val lower = processName.lowercase(Locale.US)
        val needle = query.lowercase(Locale.US)
        var start = lower.indexOf(needle)
        while (start >= 0) {
            addStyle(
                SpanStyle(
                    color = highlightColor,
                    fontWeight = FontWeight.Bold,
                ),
                start,
                start + needle.length,
            )
            start = lower.indexOf(needle, start + needle.length)
        }
    }
}

private fun highlightQuery(
    text: String,
    query: String,
    baseColor: Color,
    highlightColor: Color,
): AnnotatedString = buildAnnotatedString {
    pushStyle(SpanStyle(color = baseColor))
    append(text)
    pop()
    if (query.isNotEmpty()) {
        val lower = text.lowercase(Locale.US)
        val needle = query.lowercase(Locale.US)
        var start = lower.indexOf(needle)
        while (start >= 0) {
            addStyle(
                SpanStyle(color = highlightColor, fontWeight = FontWeight.Bold),
                start,
                start + needle.length,
            )
            start = lower.indexOf(needle, start + needle.length)
        }
    }
}

private fun formatMemCompact(mb: Float): String = when {
    mb >= 1024f -> String.format(Locale.US, "%.2f GB", mb / 1024f)
    mb >= 10f -> String.format(Locale.US, "%.0f MB", mb)
    mb > 0f -> String.format(Locale.US, "%.1f MB", mb)
    else -> "0 MB"
}
