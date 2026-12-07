/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.laras.ui.lelap

import android.text.format.DateUtils
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import org.yasvara.laras.R
import org.yasvara.laras.data.lelap.CutGroup
import org.yasvara.laras.data.lelap.LelapCatalog
import org.yasvara.laras.data.lelap.Risk
import org.yasvara.laras.data.lelap.SleepApp
import org.yasvara.laras.data.lelap.WakeEvent
import org.yasvara.laras.ui.components.AppIcon
import org.yasvara.laras.ui.components.LarasBadge
import org.yasvara.laras.ui.components.LarasEmptyState
import org.yasvara.laras.ui.components.LarasFilterRow
import org.yasvara.laras.ui.components.LarasHeroSurface
import org.yasvara.laras.ui.components.LarasModalSheet
import org.yasvara.laras.ui.components.LarasRuleChip
import org.yasvara.laras.ui.components.LarasSearchBar
import org.yasvara.laras.ui.components.LarasSectionHeader
import org.yasvara.laras.ui.components.LarasShapes
import org.yasvara.laras.ui.components.LarasSplitSwitchRow
import org.yasvara.laras.ui.components.LarasSurfaces
import org.yasvara.laras.ui.components.LarasSwitchRow
import org.yasvara.laras.ui.components.LarasTabBar
import org.yasvara.laras.ui.components.StatFigure
import org.yasvara.laras.ui.components.groupedShape
import org.yasvara.laras.ui.components.larasStickyControls
import org.yasvara.laras.ui.screens.Page

private const val DETAILS_SHOWN = 6

private enum class LelapTab(val label: Int) {
    APPS(R.string.lelap_tab_apps),
    ACTIVITY(R.string.lelap_tab_activity),
}

private enum class AppFilter(val label: Int, val icon: ImageVector, val test: (SleepApp) -> Boolean) {
    ALL(R.string.lelap_filter_all, Icons.Rounded.Apps, { true }),
    AUTOSTART(R.string.lelap_filter_autostart, Icons.Rounded.PowerSettingsNew, { it.hasBootReceiver || it.noBoot }),
    NO_AUTOSTART(R.string.lelap_filter_no_autostart, Icons.Rounded.LinkOff, { it.noBoot || it.noChain }),
    ON(R.string.lelap_filter_on, Icons.Rounded.Bedtime, { it.strict }),
    SUGGESTED(R.string.lelap_filter_suggested, Icons.Rounded.AutoAwesome, { !it.strict && !it.notifications }),
    NOISY(R.string.lelap_filter_noisy, Icons.Rounded.NotificationsOff, { it.blocked > 0 }),
    USER(R.string.lelap_filter_user, Icons.Rounded.Person, { !it.system }),
    SYSTEM(R.string.lelap_filter_system, Icons.Rounded.Android, { it.system }),
}

private enum class LogFilter(val label: Int, val icon: ImageVector, val kinds: Set<String>) {
    ALL(R.string.lelap_log_all, Icons.Rounded.Apps, emptySet()),
    BOOT(R.string.lelap_log_boot, Icons.Rounded.PowerSettingsNew, setOf("boot")),
    CHAIN(R.string.lelap_log_chain, Icons.Rounded.LinkOff, setOf("chain")),
    START(R.string.lelap_log_start, Icons.Rounded.PlayArrow, setOf("start")),
    JOB(R.string.lelap_log_job, Icons.Rounded.Schedule, setOf("job")),
    PUSH(R.string.lelap_log_push, Icons.Rounded.NotificationsActive, setOf("push")),
    RESTORE(R.string.lelap_log_restore, Icons.Rounded.Restore, setOf("pin", "setting")),
}

private class LogGroup(
    val packageName: String,
    val count: Int,
    val last: Long,
    val details: List<Triple<String, String, Int>>,
)

private fun groups(events: List<WakeEvent>, filter: LogFilter): List<LogGroup> = events
    .filter { filter.kinds.isEmpty() || it.kind in filter.kinds }
    .groupBy { it.packageName }
    .map { (pkg, list) ->
        LogGroup(
            pkg,
            list.size,
            list.maxOf { it.time },
            list.groupingBy { it.kind to it.detail.substringAfterLast('.') }.eachCount()
                .map { Triple(it.key.first, it.key.second, it.value) }
                .sortedByDescending { it.third },
        )
    }
    .sortedByDescending { it.count }

private enum class AppSort(val label: Int, val shortLabel: Int, val comparator: Comparator<SleepApp>) {
    ACTIVE(
        R.string.lelap_sort_active,
        R.string.lelap_sort_active_short,
        compareByDescending<SleepApp> { it.hasAnyRule }
            .thenByDescending { it.blocked }
            .thenBy { it.label.lowercase() },
    ),
    NAME_ASC(
        R.string.lelap_sort_az,
        R.string.lelap_sort_az_short,
        compareBy<SleepApp> { it.label.lowercase() }.thenBy { it.packageName },
    ),
    NAME_DESC(
        R.string.lelap_sort_za,
        R.string.lelap_sort_za_short,
        compareByDescending<SleepApp> { it.label.lowercase() }.thenByDescending { it.packageName },
    ),
    BLOCKED(
        R.string.lelap_sort_blocked,
        R.string.lelap_sort_blocked_short,
        compareByDescending<SleepApp> { it.blocked }.thenBy { it.label.lowercase() },
    ),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LelapAppsScreen(onBack: () -> Unit, viewModel: LelapViewModel = viewModel()) {
    val ui by viewModel.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(LelapTab.APPS) }
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(AppFilter.ALL) }
    var sort by rememberSaveable { mutableStateOf(AppSort.ACTIVE) }
    var showSortMenu by remember { mutableStateOf(false) }
    var logFilter by rememberSaveable { mutableStateOf(LogFilter.ALL) }
    var expanded by rememberSaveable { mutableStateOf<String?>(null) }
    var inspectPkg by rememberSaveable { mutableStateOf<String?>(null) }
    var confirm by rememberSaveable { mutableStateOf<String?>(null) }

    val shown = remember(ui.apps, query, filter, sort) {
        ui.apps
            .filter {
                filter.test(it) &&
                    (query.isBlank() || it.label.contains(query, true) || it.packageName.contains(query, true))
            }
            .sortedWith(sort.comparator)
    }
    val log = remember(ui.events, logFilter) { groups(ui.events, logFilter) }

    Page(
        title = stringResource(R.string.lelap_apps_title),
        onBack = onBack,
        actions = {
            if (tab == LelapTab.APPS && ui.available) {
                Box {
                    Surface(
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .clip(LarasShapes.Pill)
                            .testTag("lelap_sort_button")
                            .clickable { showSortMenu = true },
                        shape = LarasShapes.Pill,
                        color = if (sort == AppSort.ACTIVE) {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer
                        },
                        contentColor = if (sort == AppSort.ACTIVE) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        },
                    ) {
                        Row(
                            Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.Sort,
                                contentDescription = stringResource(R.string.lelap_sort),
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                stringResource(sort.shortLabel),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                    DropdownMenu(
                        expanded = showSortMenu,
                        onDismissRequest = { showSortMenu = false },
                    ) {
                        for (option in AppSort.entries) {
                            DropdownMenuItem(
                                text = { Text(stringResource(option.label)) },
                                trailingIcon = if (sort == option) {
                                    { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                                } else null,
                                onClick = {
                                    sort = option
                                    showSortMenu = false
                                },
                            )
                        }
                    }
                }
            } else if (tab == LelapTab.ACTIVITY && ui.events.isNotEmpty()) {
                TextButton(viewModel::clearEvents) { Text(stringResource(R.string.lelap_events_clear)) }
            }
        },
        topContent = {
            LarasTabBar(
                tabs = LelapTab.entries,
                selected = tab,
                label = { stringResource(it.label) },
                onSelect = { tab = it },
            )
        },
    ) {
        if (!ui.available) {
            item(key = "unavailable") { LarasEmptyState(title = stringResource(R.string.lelap_unavailable)) }
            return@Page
        }
        item(key = "stats") {
            val figures = listOf(
                StatFigure(
                    value = ui.apps.count { it.strict }.toString(),
                    label = stringResource(R.string.lelap_stat_on),
                    icon = Icons.Rounded.Bedtime,
                    selected = tab == LelapTab.APPS && filter == AppFilter.ON,
                ) {
                    tab = LelapTab.APPS
                    filter = AppFilter.ON
                },
                StatFigure(
                    value = ui.apps.count { it.noBoot }.toString(),
                    label = stringResource(R.string.lelap_stat_noboot),
                    icon = Icons.Rounded.PowerSettingsNew,
                    selected = tab == LelapTab.APPS && filter == AppFilter.NO_AUTOSTART,
                ) {
                    tab = LelapTab.APPS
                    filter = AppFilter.NO_AUTOSTART
                },
                StatFigure(
                    value = ui.events.size.toString(),
                    label = stringResource(R.string.lelap_stat_blocked),
                    icon = Icons.Rounded.Block,
                    selected = tab == LelapTab.ACTIVITY,
                ) {
                    tab = LelapTab.ACTIVITY
                },
            )
            LarasHeroSurface(
                containerColor = LarasSurfaces.card,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    figures.forEachIndexed { idx, figure ->
                        val tag = when (idx) {
                            0 -> "lelap_stat_sleep_on"
                            1 -> "lelap_stat_no_autostart"
                            else -> "lelap_stat_blocked"
                        }
                        val bg = if (figure.selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent
                        val fg = if (figure.selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface
                        val sub = if (figure.selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                        val tint = if (figure.selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.primary
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(LarasShapes.Inset)
                                .testTag(tag)
                                .let { m -> if (figure.onClick != null) m.clickable(onClick = figure.onClick) else m },
                            shape = LarasShapes.Inset,
                            color = bg,
                        ) {
                            Column(
                                Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    figure.icon?.let {
                                        Icon(it, contentDescription = null, modifier = Modifier.size(18.dp), tint = tint)
                                    }
                                    Text(
                                        figure.value,
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = fg,
                                    )
                                }
                                Text(
                                    figure.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = sub,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }
        when (tab) {
            LelapTab.APPS -> {
                larasStickyControls(key = "lelap_sticky_controls") {
                    LarasSearchBar(
                        query = query,
                        onQueryChange = { query = it },
                        placeholder = stringResource(R.string.visibility_search),
                    )
                    LarasFilterRow(
                        options = AppFilter.entries,
                        selected = filter,
                        label = { stringResource(it.label) },
                        leadingIcon = { it.icon },
                        count = { f -> ui.apps.count(f.test) },
                        onSelect = { filter = it },
                    )
                }
                if (shown.isEmpty()) {
                    item(key = "empty") { LarasEmptyState(title = stringResource(R.string.lelap_apps_empty)) }
                }
                items(shown.size, key = { "app:" + shown[it].packageName }) { i ->
                    val app = shown[i]
                    LarasSplitSwitchRow(
                        title = app.label,
                        summary = appSummary(app),
                        checked = app.strict,
                        leading = { AppIcon(app.packageName, size = 38.dp) },
                        shape = groupedShape(i, shown.size),
                        footer = {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (app.hasBootReceiver || app.noBoot) {
                                    LarasRuleChip(
                                        label = stringResource(R.string.lelap_tag_noboot),
                                        active = app.noBoot,
                                        icon = Icons.Rounded.PowerSettingsNew,
                                        onToggle = { viewModel.setNoBoot(app.packageName, it) },
                                    )
                                }
                                LarasRuleChip(
                                    label = stringResource(R.string.lelap_tag_nochain),
                                    active = app.noChain,
                                    icon = Icons.Rounded.LinkOff,
                                    onToggle = { viewModel.setNoChain(app.packageName, it) },
                                )
                                if (app.noPush || app.notifications) {
                                    LarasRuleChip(
                                        label = stringResource(R.string.lelap_tag_nopush),
                                        active = app.noPush,
                                        icon = Icons.Rounded.NotificationsOff,
                                        onToggle = { viewModel.setNoPush(app.packageName, it) },
                                    )
                                }
                            }
                        },
                        onClick = { inspectPkg = app.packageName },
                        onCheckedChange = { on ->
                            if (on && app.notifications) confirm = app.packageName
                            else viewModel.setStrict(app.packageName, on)
                        },
                    )
                }
            }
            LelapTab.ACTIVITY -> {
                larasStickyControls(key = "lelap_sticky_log_filters") {
                    LarasFilterRow(
                        options = LogFilter.entries,
                        selected = logFilter,
                        label = { stringResource(it.label) },
                        leadingIcon = { it.icon },
                        count = { f -> ui.events.count { f.kinds.isEmpty() || it.kind in f.kinds } },
                        onSelect = { logFilter = it },
                    )
                }
                if (log.isEmpty()) {
                    item(key = "log_empty") { LarasEmptyState(title = stringResource(R.string.lelap_log_empty)) }
                }
                items(log.size, key = { "log:" + log[it].packageName }) { i ->
                    val group = log[i]
                    LogRow(
                        group = group,
                        label = ui.apps.firstOrNull { it.packageName == group.packageName }?.label,
                        open = expanded == group.packageName,
                        shape = groupedShape(i, log.size),
                    ) { expanded = if (expanded == group.packageName) null else group.packageName }
                }
            }
        }
    }

    inspectPkg?.let { pkg ->
        ui.apps.firstOrNull { it.packageName == pkg }?.let { app ->
            AppControlSheet(
                app = app,
                onDismiss = { inspectPkg = null },
                onStrictChange = { on ->
                    if (on && app.notifications) confirm = app.packageName
                    else viewModel.setStrict(app.packageName, on)
                },
                onNoBootChange = { viewModel.setNoBoot(app.packageName, it) },
                onNoChainChange = { viewModel.setNoChain(app.packageName, it) },
                onNoPushChange = { viewModel.setNoPush(app.packageName, it) },
            )
        }
    }

    confirm?.let { pkg ->
        val label = ui.apps.firstOrNull { it.packageName == pkg }?.label ?: pkg
        ConfirmDialog(
            title = stringResource(R.string.lelap_strict_confirm_title, label),
            body = stringResource(R.string.lelap_strict_confirm_body),
            action = stringResource(R.string.lelap_strict_confirm),
            onConfirm = { viewModel.setStrict(pkg, true); confirm = null },
            onDismiss = { confirm = null },
        )
    }
    ErrorDialog(ui, viewModel)
}

@Composable
fun LelapCutsScreen(onBack: () -> Unit, viewModel: LelapViewModel = viewModel()) {
    val ui by viewModel.state.collectAsStateWithLifecycle()
    var confirm by rememberSaveable { mutableStateOf<String?>(null) }

    Page(stringResource(R.string.lelap_cuts_title), onBack) {
        if (!ui.available) {
            item(key = "unavailable") { LarasEmptyState(title = stringResource(R.string.lelap_unavailable)) }
            return@Page
        }
        item(key = "intro") {
            Text(
                stringResource(R.string.lelap_cuts_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            )
        }
        for (group in CutGroup.entries) {
            val cuts = LelapCatalog.cuts.filter { it.group == group }
            item(key = "group:" + group.name) {
                LarasSectionHeader(
                    title = stringResource(group.title),
                    summary = stringResource(group.summary),
                )
            }
            items(cuts.size, key = { "cut:" + cuts[it].id }) { i ->
                val cut = cuts[i]
                LarasSwitchRow(
                    title = stringResource(cut.title),
                    summary = stringResource(cut.summary),
                    checked = cut.id in ui.cutsOn,
                    leading = if (cut.risk == Risk.DANGEROUS) {
                        { Icon(Icons.Rounded.Warning, stringResource(R.string.lelap_dangerous), tint = MaterialTheme.colorScheme.error) }
                    } else null,
                    shape = groupedShape(i, cuts.size),
                    onCheckedChange = { on ->
                        if (on && cut.risk == Risk.DANGEROUS) confirm = cut.id else viewModel.setCut(cut, on)
                    },
                )
            }
        }
    }

    LelapCatalog.cuts.firstOrNull { it.id == confirm }?.let { cut ->
        ConfirmDialog(
            title = stringResource(cut.title),
            body = stringResource(cut.warning),
            action = stringResource(R.string.lelap_confirm),
            onConfirm = { viewModel.setCut(cut, true); confirm = null },
            onDismiss = { confirm = null },
        )
    }
    ErrorDialog(ui, viewModel)
}

@Composable
private fun appSummary(app: SleepApp): String {
    val parts = ArrayList<String>(2)
    when {
        app.asleep && app.widget -> parts += stringResource(R.string.lelap_app_widget)
        app.asleep -> parts += stringResource(R.string.lelap_app_asleep)
        app.strict -> parts += stringResource(R.string.lelap_app_strict)
    }
    if (app.blocked > 0) parts += stringResource(R.string.lelap_app_blocked, app.blocked)
    if (parts.isNotEmpty()) return parts.joinToString(" · ")
    return stringResource(
        when {
            app.hasBootReceiver -> R.string.lelap_app_has_boot
            !app.notifications -> R.string.lelap_app_suggested
            else -> R.string.lelap_app_normal
        },
    )
}

@Composable
private fun AppControlSheet(
    app: SleepApp,
    onDismiss: () -> Unit,
    onStrictChange: (Boolean) -> Unit,
    onNoBootChange: (Boolean) -> Unit,
    onNoChainChange: (Boolean) -> Unit,
    onNoPushChange: (Boolean) -> Unit,
) {
    LarasModalSheet(onDismiss = onDismiss) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            AppIcon(app.packageName, size = 44.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    app.label,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    app.packageName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (app.hasBootReceiver) {
                LarasBadge(stringResource(R.string.lelap_badge_boot), pill = true)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            LarasSwitchRow(
                title = stringResource(R.string.lelap_sheet_noboot_title),
                summary = stringResource(R.string.lelap_sheet_noboot_summary),
                checked = app.noBoot,
                shape = groupedShape(0, 4),
                onCheckedChange = onNoBootChange,
            )
            LarasSwitchRow(
                title = stringResource(R.string.lelap_sheet_nochain_title),
                summary = stringResource(R.string.lelap_sheet_nochain_summary),
                checked = app.noChain,
                shape = groupedShape(1, 4),
                onCheckedChange = onNoChainChange,
            )
            LarasSwitchRow(
                title = stringResource(R.string.lelap_sheet_nopush_title),
                summary = stringResource(R.string.lelap_sheet_nopush_summary),
                checked = app.noPush,
                shape = groupedShape(2, 4),
                onCheckedChange = onNoPushChange,
            )
            LarasSwitchRow(
                title = stringResource(R.string.lelap_sheet_strict_title),
                summary = stringResource(R.string.lelap_sheet_strict_summary),
                checked = app.strict,
                shape = groupedShape(3, 4),
                onCheckedChange = onStrictChange,
            )
        }
    }
}

@Composable
private fun kindLabel(kind: String) = stringResource(
    when (kind) {
        "boot" -> R.string.lelap_event_boot
        "chain" -> R.string.lelap_event_chain
        "start" -> R.string.lelap_event_start
        "push" -> R.string.lelap_event_push
        "job" -> R.string.lelap_event_job
        "pin" -> R.string.lelap_event_pin
        else -> R.string.lelap_event_setting
    },
)

@Composable
private fun LogRow(group: LogGroup, label: String?, open: Boolean, shape: Shape, onToggle: () -> Unit) {
    val turn by animateFloatAsState(if (open) 180f else 0f, label = "expand")
    Surface(shape = shape, color = LarasSurfaces.card) {
        Column(Modifier.fillMaxWidth().animateContentSize()) {
            Row(
                Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (group.packageName.isNotEmpty()) AppIcon(group.packageName, size = 38.dp)
                Column(Modifier.weight(1f)) {
                    Text(
                        label ?: group.packageName.ifEmpty { stringResource(R.string.lelap_log_system) },
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        stringResource(
                            R.string.lelap_log_group,
                            group.count,
                            DateUtils.getRelativeTimeSpanString(group.last).toString(),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(
                    Icons.Rounded.ExpandMore,
                    stringResource(R.string.lelap_expand),
                    Modifier.rotate(turn),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (open) {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
                    for ((kind, detail, count) in group.details.take(DETAILS_SHOWN)) {
                        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                            Text(
                                if (detail.isEmpty()) kindLabel(kind) else "$detail · ${kindLabel(kind)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text("×$count", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    if (group.details.size > DETAILS_SHOWN) {
                        Text(
                            stringResource(R.string.lelap_log_more, group.details.size - DETAILS_SHOWN),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ConfirmDialog(title: String, body: String, action: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Warning, null, tint = MaterialTheme.colorScheme.error) },
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = { TextButton(onConfirm) { Text(action) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(android.R.string.cancel)) } },
    )
}

@Composable
private fun ErrorDialog(ui: LelapUi, viewModel: LelapViewModel) {
    val error = ui.error ?: return
    AlertDialog(
        onDismissRequest = viewModel::dismissError,
        title = { Text(stringResource(R.string.lelap_refused)) },
        text = { Text(error) },
        confirmButton = { TextButton(viewModel::dismissError) { Text(stringResource(android.R.string.ok)) } },
    )
}
