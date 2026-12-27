/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.laras.ui.integrity

import android.app.DatePickerDialog
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import java.util.Calendar
import java.util.Locale
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import org.yasvara.laras.R
import org.yasvara.laras.data.integrity.TargetApp
import org.yasvara.laras.data.integrity.TargetsRepository
import org.yasvara.laras.ui.components.AppIcon
import org.yasvara.laras.ui.components.CheckSwitch
import org.yasvara.laras.ui.components.LarasBadge
import org.yasvara.laras.ui.components.LarasCollapsibleCard
import org.yasvara.laras.ui.components.LarasEmptyState
import org.yasvara.laras.ui.components.LarasHeroBadge
import org.yasvara.laras.ui.components.LarasHeroSurface
import org.yasvara.laras.ui.components.LarasMarkKind
import org.yasvara.laras.ui.components.LarasSearchBar
import org.yasvara.laras.ui.components.LarasShapes
import org.yasvara.laras.ui.components.LarasSurfaces
import org.yasvara.laras.ui.components.groupedShape
import org.yasvara.laras.ui.components.larasStickyControls
import org.yasvara.laras.ui.screens.Page

@Composable
fun TargetAppsScreen(onBack: () -> Unit, viewModel: TargetAppsViewModel = viewModel()) {
    val ui by viewModel.state.collectAsStateWithLifecycle()
    val visible = ui.visible

    LaunchedEffect(Unit) { viewModel.refreshStatus() }

    Page(stringResource(R.string.targets_title), onBack) {
        item("summary") {
            LarasHeroSurface(
                containerColor = LarasSurfaces.card,
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(bottom = 8.dp),
            ) {
                Row(
                    Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    LarasHeroBadge(
                        kind = LarasMarkKind.INTEGRITY,
                        size = 44.dp,
                        iconSize = 24.dp,
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        contentColor = MaterialTheme.colorScheme.primary,
                    )
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.targets_manage), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            pluralStringResource(R.plurals.targets_count, ui.selected.size, ui.selected.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        larasStickyControls(key = "targets_sticky_controls") {
            LarasSearchBar(
                query = ui.query,
                onQueryChange = viewModel::setQuery,
                placeholder = stringResource(R.string.targets_search),
            )
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = ui.showSystem,
                    onClick = { viewModel.setShowSystem(!ui.showSystem) },
                    label = { Text(stringResource(R.string.targets_show_system)) },
                    leadingIcon = { Icon(Icons.Rounded.Android, null, Modifier.size(FilterChipDefaults.IconSize)) },
                )
                Button(
                    onClick = { viewModel.setAllVisible(true) },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Text(stringResource(R.string.targets_select_all), maxLines = 1)
                }
                OutlinedButton(
                    onClick = viewModel::autoSelect,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Text(stringResource(R.string.targets_auto_select), maxLines = 1)
                }
            }
        }
        when {
            ui.loading -> item("loading") {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            visible.isEmpty() -> item("empty") {
                LarasEmptyState(title = stringResource(R.string.targets_empty))
            }
            else -> items(visible.size, key = { visible[it].packageName }) { i ->
                val app = visible[i]
                val ctx = LocalContext.current
                TargetRow(
                    app = app,
                    checked = app.packageName in ui.selected,
                    patchOverride = ui.patchOverrides[app.packageName],
                    shape = groupedShape(i, visible.size),
                    onResetRiskCache = {
                        viewModel.resetAppRiskCache(app.packageName)
                        Toast.makeText(
                            ctx,
                            ctx.getString(R.string.targets_risk_cache_reset_done, app.label),
                            Toast.LENGTH_SHORT,
                        ).show()
                    },
                ) {
                    viewModel.toggle(app.packageName, it)
                }
            }
        }
        item("advanced") { AdvancedCard(ui, viewModel) }
    }
}

@Composable
private fun TargetRow(
    app: TargetApp,
    checked: Boolean,
    patchOverride: String?,
    shape: Shape,
    onResetRiskCache: () -> Unit,
    onChange: (Boolean) -> Unit,
) {
    val required = app.packageName in TargetsRepository.REQUIRED
    val protected = checked || required
    val subtitle = when {
        !patchOverride.isNullOrEmpty() -> "${app.packageName} · $patchOverride"
        required -> stringResource(R.string.targets_required)
        else -> app.packageName
    }
    Surface(shape = shape, color = LarasSurfaces.card) {
        Row(
            Modifier
                .fillMaxWidth()
                .toggleable(protected, enabled = !required, role = Role.Switch, onValueChange = onChange)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppIcon(app.packageName, size = 38.dp)
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(app.label, style = MaterialTheme.typography.titleSmall, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
                    if (app.isSystem) LarasBadge(stringResource(R.string.targets_system_badge))
                }
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (protected) {
                IconButton(onClick = onResetRiskCache, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.targets_reset_risk_cache),
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            CheckSwitch(checked = protected, enabled = !required)
        }
    }
}

private val PATCH_DATE_RE = Regex("^\\d{4}-\\d{2}-\\d{2}$")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdvancedCard(ui: TargetAppsUi, viewModel: TargetAppsViewModel) {
    val context = LocalContext.current
    var open by rememberSaveable { mutableStateOf(false) }
    var globalScope by rememberSaveable { mutableStateOf(true) }
    var pkgInput by rememberSaveable { mutableStateOf("") }
    var dateInput by rememberSaveable { mutableStateOf("") }
    var showAppPicker by rememberSaveable { mutableStateOf(false) }

    val targetPkg = if (globalScope) "*" else pkgInput.trim()
    val dateValid = dateInput.isEmpty() || PATCH_DATE_RE.matches(dateInput)
    val canSave = targetPkg.isNotEmpty() && PATCH_DATE_RE.matches(dateInput)

    val openDatePicker = {
        val cal = Calendar.getInstance()
        if (PATCH_DATE_RE.matches(dateInput)) {
            val parts = dateInput.split("-")
            runCatching {
                cal.set(parts[0].toInt(), parts[1].toInt() - 1, parts[2].toInt())
            }
        }
        DatePickerDialog(
            context,
            { _, y, m, d ->
                dateInput = String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d)
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH),
        ).show()
    }

    LarasCollapsibleCard(
        title = stringResource(R.string.adv_title),
        summary = stringResource(R.string.adv_summary),
        leadingIcon = Icons.Rounded.Tune,
        expanded = open,
        onToggleExpand = { open = !open },
        modifier = Modifier.padding(top = 10.dp),
    ) {
        ui.status?.let { s ->
            val bootText = if (s.bootDigestReady) {
                s.bootSource.ifEmpty { "ok" }
            } else {
                stringResource(R.string.adv_status_pending)
            }
            val keyboxText = when {
                !s.keyboxLoaded -> stringResource(R.string.adv_status_none)
                s.rkpManufacturer.isNotEmpty() -> "RKP · ${s.rkpManufacturer}"
                else -> stringResource(R.string.adv_status_loaded)
            }
            Text(
                stringResource(R.string.adv_status_line, bootText, keyboxText, s.purgeGen),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(stringResource(R.string.adv_patch_label), style = MaterialTheme.typography.titleSmall)
        Text(
            stringResource(R.string.adv_patch_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = globalScope,
                onClick = { globalScope = true },
                shape = SegmentedButtonDefaults.itemShape(0, 2),
            ) { Text(stringResource(R.string.adv_patch_scope_global), maxLines = 1) }
            SegmentedButton(
                selected = !globalScope,
                onClick = { globalScope = false },
                shape = SegmentedButtonDefaults.itemShape(1, 2),
            ) { Text(stringResource(R.string.adv_patch_scope_app), maxLines = 1) }
        }
        if (!globalScope) {
            OutlinedTextField(
                value = pkgInput,
                onValueChange = { pkgInput = it.trim() },
                label = { Text(stringResource(R.string.adv_patch_package)) },
                singleLine = true,
                shape = LarasShapes.Inset,
                trailingIcon = {
                    IconButton(onClick = { showAppPicker = true }) {
                        Icon(Icons.Rounded.Apps, stringResource(R.string.adv_patch_pick_app))
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        OutlinedTextField(
            value = dateInput,
            onValueChange = { dateInput = it.trim() },
            label = { Text(stringResource(R.string.adv_patch_date)) },
            placeholder = { Text("2026-07-01") },
            isError = !dateValid,
            supportingText = if (!dateValid) {
                { Text(stringResource(R.string.adv_patch_date_invalid)) }
            } else {
                null
            },
            singleLine = true,
            shape = LarasShapes.Inset,
            trailingIcon = {
                IconButton(onClick = openDatePicker) {
                    Icon(Icons.Rounded.CalendarToday, stringResource(R.string.adv_patch_pick_date))
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    if (canSave) {
                        viewModel.setPatchOverride(targetPkg, dateInput)
                        if (!globalScope) pkgInput = ""
                        dateInput = ""
                    }
                },
                enabled = canSave,
            ) { Text(stringResource(R.string.adv_patch_add)) }
            OutlinedButton(viewModel::purgeIntegrityCache) { Text(stringResource(R.string.adv_purge_cache)) }
        }
        ui.purgedProcesses?.let {
            Text(
                stringResource(R.string.adv_purge_done),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        val appLabels = ui.apps.associate { it.packageName to it.label }
        ui.patchOverrides.entries.sortedBy { if (it.key == "*") "" else it.key }.forEach { (pkg, date) ->
            val display = if (pkg == "*") {
                stringResource(R.string.adv_patch_global_entry, date)
            } else {
                val label = appLabels[pkg]
                if (label != null) "$label ($pkg) · $date" else "$pkg · $date"
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    display,
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                IconButton({ viewModel.setPatchOverride(pkg, "") }) {
                    Icon(Icons.Rounded.Close, stringResource(R.string.adv_patch_remove))
                }
            }
        }
    }

    if (showAppPicker) {
        var filter by rememberSaveable { mutableStateOf("") }
        val filtered = ui.apps.filter {
            filter.isBlank()
                || it.label.contains(filter, ignoreCase = true)
                || it.packageName.contains(filter, ignoreCase = true)
        }
        AlertDialog(
            onDismissRequest = { showAppPicker = false },
            title = { Text(stringResource(R.string.adv_patch_pick_app)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = filter,
                        onValueChange = { filter = it },
                        placeholder = { Text(stringResource(R.string.targets_search)) },
                        singleLine = true,
                        shape = LarasShapes.Inset,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                        items(filtered, key = { it.packageName }) { app ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        pkgInput = app.packageName
                                        showAppPicker = false
                                    }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                AppIcon(app.packageName, size = 32.dp)
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        app.label,
                                        style = MaterialTheme.typography.bodyMedium,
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
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAppPicker = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }
}
