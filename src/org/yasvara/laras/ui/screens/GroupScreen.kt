/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.laras.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.yasvara.laras.R
import org.yasvara.laras.catalog.SystemGroup
import org.yasvara.laras.data.PrefSnapshot
import org.yasvara.laras.ui.LarasViewModel
import org.yasvara.laras.ui.Route
import org.yasvara.laras.ui.apps.AppsSection
import org.yasvara.laras.ui.components.EntryRow
import org.yasvara.laras.ui.components.GroupBadge
import org.yasvara.laras.ui.components.LarasEmptyState
import org.yasvara.laras.ui.components.LarasNavRow
import org.yasvara.laras.ui.components.LarasSectionHeader
import org.yasvara.laras.ui.components.LarasSpacing
import org.yasvara.laras.ui.components.groupedShape
import org.yasvara.laras.ui.connectivity.ConnectivityExperiments
import org.yasvara.laras.ui.connectivity.ConnectivitySection
import org.yasvara.laras.ui.display.DisplayFeatureSection
import org.yasvara.laras.ui.integrity.IntegritySection
import org.yasvara.laras.ui.keyboard.KeyboardSection
import org.yasvara.laras.ui.lab.LabSection
import org.yasvara.laras.ui.preview.DeviceState
import org.yasvara.laras.ui.studio.StyleHubSection
import org.yasvara.laras.ui.superuser.SuperuserSection

private data class NavLink(val title: Int, val summary: Int, val route: Route)

@Composable
fun GroupScreen(
    group: SystemGroup,
    prefs: PrefSnapshot,
    device: DeviceState,
    viewModel: LarasViewModel,
    onOpen: (Route) -> Unit,
    onBack: () -> Unit,
) {
    val links = navLinksFor(group)
    // INTEGRITY and STYLE lead directly with their own expressive Hero/Bento layout.
    val hasOwnHero = group == SystemGroup.INTEGRITY || group == SystemGroup.STYLE

    Page(stringResource(group.title), onBack) {
        if (!hasOwnHero) {
            item(key = "header") {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    GroupBadge(group, 48.dp)
                    Text(
                        stringResource(group.summary),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        if (group.planned) {
            item(key = "planned") {
                LarasEmptyState(
                    title = stringResource(R.string.group_planned),
                    body = stringResource(R.string.group_planned_body),
                )
            }
        }
        if (links.isNotEmpty()) {
            item(key = "links") {
                Column(
                    Modifier.fillMaxWidth().padding(bottom = LarasSpacing.GroupGap),
                    verticalArrangement = Arrangement.spacedBy(LarasSpacing.ItemGap),
                ) {
                    links.forEachIndexed { i, link ->
                        LarasNavRow(
                            title = stringResource(link.title),
                            summary = stringResource(link.summary),
                            shape = groupedShape(i, links.size),
                            onClick = { onOpen(link.route) },
                        )
                    }
                }
            }
        }
        when (group) {
            SystemGroup.STYLE -> item(key = "style_hub") {
                StyleHubSection(prefs = prefs, device = device, onOpen = onOpen)
            }
            SystemGroup.DISPLAY -> item(key = "display_feature") {
                DisplayFeatureSection(prefs, viewModel)
            }
            SystemGroup.INTEGRITY -> item(key = "integrity") {
                IntegritySection(onOpenTargets = { onOpen(Route.TargetApps) })
            }
            SystemGroup.APPS -> item(key = "apps") { AppsSection() }
            SystemGroup.CONNECTIVITY -> item(key = "wifi_region") {
                ConnectivitySection(prefs, onOpenRegion = { onOpen(Route.WifiRegion) })
            }
            SystemGroup.KEYBOARD -> item(key = "keyboard") {
                KeyboardSection(
                    advanced = prefs[org.yasvara.laras.catalog.Prefs.larasAdvanced],
                    onOpenFlags = { onOpen(Route.KetikFlags) },
                )
            }
            SystemGroup.LAB -> item(key = "lab") { LabSection(prefs, viewModel, viewModel) }
            SystemGroup.SUPERUSER -> item(key = "superuser") { SuperuserSection(prefs, viewModel) }
            else -> Unit
        }
        if (group != SystemGroup.SUPERUSER && group != SystemGroup.DISPLAY && group.entries.isNotEmpty()) {
            items(group.entries.size, key = { group.entries[it].pref.toString() }) { i ->
                EntryRow(group.entries[i], prefs, viewModel, groupedShape(i, group.entries.size))
            }
        }
        if (group == SystemGroup.CONNECTIVITY) {
            item(key = "experiments") {
                Spacer(Modifier.height(4.dp))
                ConnectivityExperiments(prefs)
            }
        }
    }
}

private fun navLinksFor(group: SystemGroup): List<NavLink> = when (group) {
    SystemGroup.STYLE -> emptyList()
    SystemGroup.APPS -> listOf(
        NavLink(R.string.updates_title, R.string.updates_entry_summary, Route.AppUpdates()),
        NavLink(R.string.unduh_title, R.string.unduh_entry_summary, Route.Unduh()),
        NavLink(R.string.resik_title, R.string.resik_entry_summary, Route.Resik()),
    )
    SystemGroup.DISPLAY -> listOf(
        NavLink(R.string.pijar_title, R.string.pijar_entry_summary, Route.Brightness),
    )
    SystemGroup.POWER -> listOf(
        NavLink(R.string.lelap_apps_title, R.string.lelap_apps_entry_summary, Route.LelapApps),
        NavLink(R.string.padat_title, R.string.padat_entry_summary, Route.Padat()),
        NavLink(R.string.resik_title, R.string.resik_entry_summary, Route.Resik()),
    )
    SystemGroup.SOUND -> listOf(
        NavLink(R.string.nada_title, R.string.nada_entry_summary, Route.Nada),
        NavLink(R.string.swara_title, R.string.swara_entry_summary, Route.SoundApps),
        NavLink(R.string.raba_title, R.string.raba_entry_summary, Route.Haptics),
    )
    SystemGroup.CONNECTIVITY -> listOf(
        NavLink(R.string.unduh_title, R.string.unduh_entry_summary, Route.Unduh()),
        NavLink(R.string.tempel_title, R.string.tempel_entry_summary, Route.Tempel),
        NavLink(R.string.saring_title, R.string.saring_entry_summary, Route.Saring),
        NavLink(R.string.lelap_cuts_title, R.string.lelap_cuts_entry_summary, Route.LelapCuts),
    )
    SystemGroup.PRIVACY -> listOf(
        NavLink(R.string.samar_title, R.string.samar_entry_summary, Route.Samar),
        NavLink(R.string.saring_title, R.string.saring_entry_summary, Route.Saring),
        NavLink(R.string.lelap_cuts_title, R.string.lelap_cuts_entry_summary, Route.LelapCuts),
    )
    SystemGroup.SUPERUSER -> listOf(
        NavLink(R.string.akar_title, R.string.akar_entry_summary, Route.Akar()),
        NavLink(R.string.visibility_title, R.string.visibility_entry_summary, Route.AppVisibility),
    )
    else -> emptyList()
}
