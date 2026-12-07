/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.laras.ui.pasang

import android.os.Build
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DeveloperMode
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.util.Locale
import org.yasvara.laras.R
import org.yasvara.laras.data.pasang.PasangPlan
import org.yasvara.laras.data.pasang.PasangSlotInfo
import org.yasvara.laras.data.pasang.PasangStatus
import org.yasvara.laras.ui.components.CheckSwitch
import org.yasvara.laras.ui.components.LarasBadge
import org.yasvara.laras.ui.components.LarasHeroSurface
import org.yasvara.laras.ui.components.LarasSectionHeader
import org.yasvara.laras.ui.components.LarasShapes
import org.yasvara.laras.ui.components.LarasSpacing
import org.yasvara.laras.ui.components.LarasSurfaces
import org.yasvara.laras.ui.components.UiPreviewBanner
import org.yasvara.laras.ui.components.groupedShape
import org.yasvara.laras.ui.screens.Page

private fun formatSpeed(bps: Long): String {
    if (bps <= 0L) return "…"
    val mb = bps.toDouble() / (1024.0 * 1024.0)
    return if (mb >= 10.0) String.format(Locale.US, "%.0f MB/s", mb)
    else String.format(Locale.US, "%.1f MB/s", mb)
}

private fun formatEta(sec: Long): String {
    if (sec < 0L) return "…"
    val m = sec / 60L
    val s = sec % 60L
    return if (m > 0L) "${m}m ${s}s" else "${s}s"
}

@Composable
fun PasangScreen(
    onBack: () -> Unit,
    viewModel: PasangViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var devExpanded by rememberSaveable { mutableStateOf(false) }

    val zipPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) viewModel.onPickUri(uri)
    }
    val kernelPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) viewModel.onPickKernelUri(uri)
    }

    Page(
        title = stringResource(R.string.pasang_title),
        onBack = onBack,
        actions = {
            IconButton(
                onClick = viewModel::refresh,
                enabled = !state.loading,
                modifier = Modifier.testTag("pasang_refresh"),
            ) {
                if (state.loading) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Icon(
                        Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.pasang_refresh),
                    )
                }
            }
        },
    ) {
        if (state.isPreview) {
            item(key = "ui_preview") {
                UiPreviewBanner(Modifier.padding(bottom = 8.dp))
            }
        }

        // 1. Hero System & Slot Status Card
        item(key = "hero") {
            SystemStatusHeroCard(state = state)
        }

        if (!state.daemonAvailable) {
            item(key = "unavailable") {
                DaemonUnavailableCard()
            }
        }

        // 2. Active OTA Progress OR Reboot-Ready Banner
        if (state.status.busy || state.status.rebootRequired || state.status.phase == "error" || state.slotInfo.pendingSlotSwitch) {
            item(key = "progress") {
                Spacer(Modifier.height(4.dp))
                OtaProgressCard(
                    status = state.status,
                    slotInfo = state.slotInfo,
                    onCancel = viewModel::cancelInstall,
                    onReboot = viewModel::rebootNow,
                )
            }
        }

        // 3. Local OTA Package Picker & Hyper-Flash Plan Preview
        item(key = "local-header") {
            LarasSectionHeader(stringResource(R.string.pasang_local_section))
        }
        item(key = "local-picker") {
            LocalPackageCard(
                state = state,
                onPick = { zipPicker.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) },
                onAnalyze = viewModel::reanalyzePlan,
                onInstall = viewModel::startInstall,
            )
        }

        // 4. Kernel Package Section
        item(key = "kernel-header") {
            LarasSectionHeader(stringResource(R.string.pasang_kernel_section))
        }
        item(key = "kernel-card") {
            KernelPackageCard(
                state = state,
                onPick = { kernelPicker.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) },
                onFlash = viewModel::flashKernel,
            )
            if (state.kernelPackage == null && state.kernelError == null) {
                Text(
                    text = stringResource(R.string.pasang_kernel_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                )
            }
        }

        if (state.message != null) {
            item(key = "msg") {
                Surface(
                    shape = LarasShapes.Inset,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = state.message.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        }

        // 5. Developer & Debug Options (strictly hidden on production user builds)
        if (state.isDevVisible) {
            item(key = "dev-header") {
                Spacer(Modifier.height(4.dp))
                Surface(
                    shape = LarasShapes.Card,
                    color = LarasSurfaces.card,
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateContentSize(),
                ) {
                    Column(Modifier.fillMaxWidth()) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(LarasShapes.Card)
                                .testTag("pasang_dev_toggle")
                                .clickable { devExpanded = !devExpanded }
                                .padding(horizontal = 18.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.size(36.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Rounded.DeveloperMode,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                            Text(
                                stringResource(R.string.pasang_dev_section),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(
                                if (devExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        AnimatedVisibility(visible = devExpanded) {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(LarasSpacing.ItemGap),
                            ) {
                                val devRowCount = if (state.isDebuggableBuild) 5 else 3
                                var idx = 0

                                DevSwitchRow(
                                    title = stringResource(R.string.pasang_dev_auto_clean_overlay),
                                    summary = stringResource(R.string.pasang_dev_auto_clean_overlay_summary),
                                    checked = state.devOptions.autoCleanOverlay,
                                    shape = groupedShape(idx++, devRowCount),
                                    onToggle = viewModel::setAutoCleanOverlay,
                                )

                                // Manual Clean OverlayFS Now row
                                Surface(
                                    shape = groupedShape(idx++, devRowCount),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Icon(
                                            Icons.Rounded.CleaningServices,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary,
                                        )
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                stringResource(R.string.pasang_dev_clean_now),
                                                style = MaterialTheme.typography.titleSmall,
                                            )
                                            val ovlSummary = when {
                                                state.lastOverlayClean != null -> {
                                                    val r = state.lastOverlayClean!!
                                                    stringResource(
                                                        R.string.pasang_dev_overlay_cleaned,
                                                        r.removedEntries,
                                                        Formatter.formatShortFileSize(context, r.freedBytes),
                                                    )
                                                }
                                                state.slotInfo.overlayFiles > 0L -> stringResource(
                                                    R.string.pasang_dev_overlay_files,
                                                    state.slotInfo.overlayFiles,
                                                    Formatter.formatShortFileSize(context, state.slotInfo.overlayBytes),
                                                )
                                                else -> stringResource(R.string.pasang_dev_overlay_clean)
                                            }
                                            Text(
                                                ovlSummary,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        FilledTonalButton(
                                            onClick = viewModel::cleanOverlaysNow,
                                            enabled = !state.cleaningOverlay && !state.status.busy && state.daemonAvailable,
                                        ) {
                                            if (state.cleaningOverlay) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(16.dp),
                                                    strokeWidth = 2.dp,
                                                )
                                            } else {
                                                Text(stringResource(R.string.pasang_dev_clean_now).substringBefore(' '))
                                            }
                                        }
                                    }
                                }

                                DevSwitchRow(
                                    title = stringResource(R.string.pasang_dev_extent_aliasing),
                                    summary = stringResource(R.string.pasang_dev_extent_aliasing_summary),
                                    checked = state.devOptions.enableExtentAliasing,
                                    shape = groupedShape(idx++, devRowCount),
                                    onToggle = viewModel::setExtentAliasing,
                                )

                                if (state.isDebuggableBuild) {
                                    DevSwitchRow(
                                        title = stringResource(R.string.pasang_dev_fast_verify),
                                        summary = stringResource(R.string.pasang_dev_fast_verify_summary),
                                        checked = state.devOptions.fastVerify,
                                        shape = groupedShape(idx++, devRowCount),
                                        onToggle = viewModel::setFastVerify,
                                    )
                                    DevSwitchRow(
                                        title = stringResource(R.string.pasang_dev_allow_dev_key),
                                        summary = stringResource(R.string.pasang_dev_allow_dev_key_summary),
                                        checked = state.devOptions.allowDevKey,
                                        shape = groupedShape(idx, devRowCount),
                                        onToggle = viewModel::setAllowDevKey,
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SystemStatusHeroCard(state: PasangUiState) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val slot = state.slotInfo
    val usedFrac = if (slot.superTotalBytes > 0L) {
        (slot.superUsedBytes.toDouble() / slot.superTotalBytes.toDouble()).toFloat().coerceIn(0f, 1f)
    } else 0f

    val osHeadline = if (state.buildDisplay.startsWith("Yasvara", ignoreCase = true)) {
        state.buildDisplay.substringBefore(" · ")
    } else {
        stringResource(R.string.pasang_os_android, Build.VERSION.RELEASE)
    }

    LarasHeroSurface(
        containerColor = scheme.primaryContainer,
        contentColor = scheme.onPrimaryContainer,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = scheme.surface.copy(alpha = 0.44f),
                    modifier = Modifier.size(48.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.SystemUpdate,
                            contentDescription = null,
                            tint = scheme.onPrimaryContainer,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = osHeadline,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = state.buildDisplay,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = scheme.onPrimaryContainer.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                LarasBadge(
                    text = if (state.daemonAvailable) {
                        stringResource(R.string.pasang_slot_label, slot.activeSlotLetter)
                    } else {
                        stringResource(R.string.pasang_badge_offline)
                    },
                    containerColor = if (state.daemonAvailable) scheme.primary else scheme.onPrimaryContainer.copy(alpha = 0.16f),
                    contentColor = if (state.daemonAvailable) scheme.onPrimary else scheme.onPrimaryContainer,
                )
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (state.securityPatch.isNotBlank()) {
                    HeroSpecPill(
                        icon = Icons.Rounded.Security,
                        label = "${stringResource(R.string.pasang_security_patch)} · ${state.securityPatch}",
                    )
                }
                if (state.daemonAvailable) {
                    HeroSpecPill(
                        icon = Icons.Rounded.Bolt,
                        label = if (slot.mergeStatus == "none") {
                            stringResource(R.string.pasang_merge_ready)
                        } else {
                            stringResource(R.string.pasang_merge_busy, slot.mergeStatus)
                        },
                    )
                }
            }

            if (slot.superTotalBytes > 0L) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            stringResource(R.string.pasang_super_space),
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.onPrimaryContainer,
                        )
                        Text(
                            stringResource(
                                R.string.pasang_super_free,
                                Formatter.formatShortFileSize(context, slot.superFreeBytes),
                                Formatter.formatShortFileSize(context, slot.superTotalBytes),
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.onPrimaryContainer.copy(alpha = 0.85f),
                        )
                    }
                    LinearProgressIndicator(
                        progress = { usedFrac },
                        modifier = Modifier.fillMaxWidth().height(7.dp),
                        strokeCap = StrokeCap.Round,
                        color = scheme.primary,
                        trackColor = scheme.onPrimaryContainer.copy(alpha = 0.16f),
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroSpecPill(
    icon: ImageVector,
    label: String,
) {
    val fg = MaterialTheme.colorScheme.onPrimaryContainer
    Surface(
        shape = LarasShapes.Pill,
        color = fg.copy(alpha = 0.11f),
        contentColor = fg,
    ) {
        Row(
            Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(14.dp), tint = fg.copy(alpha = 0.9f))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun DaemonUnavailableCard() {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = LarasShapes.Card,
        color = scheme.errorContainer.copy(alpha = 0.78f),
        contentColor = scheme.onErrorContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = scheme.onErrorContainer.copy(alpha = 0.14f),
                modifier = Modifier.size(36.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Rounded.Warning,
                        contentDescription = null,
                        tint = scheme.onErrorContainer,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    stringResource(R.string.pasang_service_unavailable),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onErrorContainer,
                )
                Text(
                    stringResource(R.string.pasang_service_unavailable_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onErrorContainer.copy(alpha = 0.85f),
                )
            }
        }
    }
}

@Composable
private fun OtaProgressCard(
    status: PasangStatus,
    slotInfo: PasangSlotInfo,
    onCancel: () -> Unit,
    onReboot: () -> Unit,
) {
    val context = LocalContext.current
    val readyToReboot = status.rebootRequired || (!status.busy && slotInfo.pendingSlotSwitch)
    val isError = status.phase == "error"

    Surface(
        shape = LarasShapes.Card,
        color = when {
            isError -> MaterialTheme.colorScheme.errorContainer
            readyToReboot -> MaterialTheme.colorScheme.tertiaryContainer
            else -> LarasSurfaces.card
        },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val phaseText = when (status.phase) {
                "preflight" -> stringResource(R.string.pasang_phase_preflight)
                "indexing" -> stringResource(R.string.pasang_phase_indexing)
                "planning" -> stringResource(R.string.pasang_phase_planning)
                "flashing" -> stringResource(R.string.pasang_phase_flashing, status.currentPartition)
                "verifying" -> stringResource(R.string.pasang_phase_verifying)
                "committing" -> stringResource(R.string.pasang_phase_committing)
                "cleaning_overlay" -> stringResource(R.string.pasang_phase_cleaning_overlay)
                "done" -> stringResource(R.string.pasang_phase_done)
                "cancelled" -> stringResource(R.string.pasang_phase_cancelled)
                "error" -> stringResource(R.string.pasang_phase_error)
                else -> if (readyToReboot) stringResource(R.string.pasang_reboot_ready_title) else ""
            }

            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = when {
                        isError -> Icons.Rounded.Warning
                        readyToReboot -> Icons.Rounded.CheckCircle
                        else -> Icons.Rounded.Bolt
                    },
                    contentDescription = null,
                    tint = when {
                        isError -> MaterialTheme.colorScheme.onErrorContainer
                        readyToReboot -> MaterialTheme.colorScheme.onTertiaryContainer
                        else -> MaterialTheme.colorScheme.primary
                    },
                )
                Text(
                    phaseText,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                if (status.busy) {
                    Text(
                        String.format(Locale.US, "%.0f%%", status.progressPct),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            if (status.busy) {
                LinearProgressIndicator(
                    progress = { (status.progressPct / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(8.dp),
                    strokeCap = StrokeCap.Round,
                )
                if (status.bytesToWrite > 0L) {
                    Text(
                        stringResource(
                            R.string.pasang_telemetry_line,
                            Formatter.formatShortFileSize(context, status.bytesWritten),
                            Formatter.formatShortFileSize(context, status.bytesToWrite),
                            formatSpeed(status.speedBps),
                            formatEta(status.etaSeconds),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (status.aliasPct > 0.5f) {
                    Text(
                        stringResource(
                            R.string.pasang_alias_badge,
                            String.format(Locale.US, "%.1f", status.aliasPct),
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    OutlinedButton(onClick = onCancel) {
                        Icon(Icons.Rounded.Cancel, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.pasang_cancel_action))
                    }
                }
            }

            if (isError && status.error.isNotEmpty()) {
                Text(
                    status.error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }

            if (readyToReboot) {
                val nextLetter = if (slotInfo.activeBootSlot == 0) "A" else "B"
                Text(
                    stringResource(R.string.pasang_reboot_ready_body, nextLetter),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
                Button(
                    onClick = onReboot,
                    modifier = Modifier.fillMaxWidth().testTag("pasang_reboot_now"),
                ) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.pasang_reboot_action))
                }
            }
        }
    }
}

@Composable
private fun LocalPackageCard(
    state: PasangUiState,
    onPick: () -> Unit,
    onAnalyze: () -> Unit,
    onInstall: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = LarasShapes.Card,
        color = LarasSurfaces.card,
        modifier = Modifier.fillMaxWidth().animateContentSize(),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = scheme.primaryContainer,
                    modifier = Modifier.size(44.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.FolderOpen,
                            contentDescription = null,
                            tint = scheme.onPrimaryContainer,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = state.selectedLabel ?: stringResource(R.string.pasang_local_card_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = state.selectedPath ?: stringResource(R.string.pasang_pick_zip_summary),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (state.planning) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(6.dp),
                    strokeCap = StrokeCap.Round,
                )
            }

            state.plan?.let { plan ->
                PlanSummaryBox(plan = plan)
            }

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FilledTonalButton(
                    onClick = onPick,
                    enabled = !state.status.busy && !state.planning && state.daemonAvailable,
                    shape = LarasShapes.Pill,
                    modifier = Modifier.weight(1f).testTag("pasang_pick_zip"),
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.pasang_pick_zip))
                }
                if (state.selectedPath != null && state.plan != null && state.plan.error.isEmpty()) {
                    Button(
                        onClick = onInstall,
                        enabled = !state.status.busy && !state.planning && state.daemonAvailable,
                        shape = LarasShapes.Pill,
                        modifier = Modifier.weight(1f).testTag("pasang_install_now"),
                    ) {
                        Icon(Icons.Rounded.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.pasang_install_action))
                    }
                } else if (state.selectedPath != null) {
                    OutlinedButton(
                        onClick = onAnalyze,
                        enabled = !state.status.busy && !state.planning && state.daemonAvailable,
                        shape = LarasShapes.Pill,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(stringResource(R.string.pasang_analyze_action))
                    }
                }
            }
        }
    }
}

@Composable
private fun KernelPackageCard(
    state: PasangUiState,
    onPick: () -> Unit,
    onFlash: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val pkg = state.kernelPackage
    val idle = !state.status.busy && !state.kernelPlanning && state.daemonAvailable
    Surface(
        shape = LarasShapes.Card,
        color = LarasSurfaces.card,
        modifier = Modifier.fillMaxWidth().animateContentSize(),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = scheme.tertiaryContainer,
                    modifier = Modifier.size(44.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.Memory,
                            contentDescription = null,
                            tint = scheme.onTertiaryContainer,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        stringResource(R.string.pasang_kernel_running),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = state.runningKernel,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (pkg != null) {
                Surface(
                    shape = LarasShapes.Inset,
                    color = scheme.tertiaryContainer.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            listOf(pkg.name, pkg.codename).filter { it.isNotEmpty() }.joinToString(" · "),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onTertiaryContainer,
                        )
                        Text(
                            pkg.release,
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onTertiaryContainer,
                        )
                        Text(
                            listOf(pkg.compilerShort, pkg.date, pkg.maintainer)
                                .filter { it.isNotEmpty() }.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onTertiaryContainer.copy(alpha = 0.8f),
                        )
                        if (pkg.partitions.isNotEmpty()) {
                            Text(
                                pkg.partitions.joinToString("  "),
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onTertiaryContainer.copy(alpha = 0.7f),
                            )
                        }
                        if (pkg.isRunning) {
                            Text(
                                stringResource(R.string.pasang_kernel_same),
                                style = MaterialTheme.typography.labelMedium,
                                color = scheme.tertiary,
                            )
                        }
                    }
                }
            }

            if (state.kernelPlanning) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(6.dp),
                    strokeCap = StrokeCap.Round,
                )
            }

            state.kernelError?.let { PlanSummaryBox(PasangPlan(error = it)) }
            state.kernelPlan?.let { PlanSummaryBox(plan = it) }

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FilledTonalButton(
                    onClick = onPick,
                    enabled = idle,
                    shape = LarasShapes.Pill,
                    modifier = Modifier.weight(1f).testTag("pasang_pick_kernel"),
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.pasang_kernel_pick))
                }
                val plan = state.kernelPlan
                if (state.kernelPath != null && plan != null && plan.error.isEmpty()) {
                    Button(
                        onClick = onFlash,
                        enabled = idle,
                        shape = LarasShapes.Pill,
                        modifier = Modifier.weight(1f).testTag("pasang_flash_kernel"),
                    ) {
                        Icon(Icons.Rounded.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.pasang_kernel_flash))
                    }
                }
            }
        }
    }
}

@Composable
private fun PlanSummaryBox(plan: PasangPlan) {
    val context = LocalContext.current
    if (plan.error.isNotEmpty()) {
        Surface(
            shape = LarasShapes.Inset,
            color = MaterialTheme.colorScheme.errorContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    Icons.Rounded.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                )
                Text(
                    plan.error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        }
        return
    }

    Surface(
        shape = LarasShapes.Inset,
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    if (plan.signatureVerified) Icons.Rounded.Verified else Icons.Rounded.DeveloperMode,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    stringResource(R.string.pasang_plan_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Text(
                stringResource(
                    R.string.pasang_plan_saved,
                    String.format(Locale.US, "%.1f", plan.savedPct),
                    Formatter.formatShortFileSize(context, plan.bytesToWrite),
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Text(
                stringResource(
                    R.string.pasang_plan_extents,
                    plan.dynamicPartitions,
                    plan.rawPartitions,
                    plan.totalExtents,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
            )
            if (plan.partialUpdate) {
                Text(
                    stringResource(
                        R.string.pasang_plan_partial,
                        plan.carriedPartitions,
                        Formatter.formatShortFileSize(context, plan.carriedBytesCopied),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
                )
            }
            Text(
                if (plan.signatureVerified) stringResource(R.string.pasang_plan_sig_ok)
                else stringResource(R.string.pasang_plan_sig_dev),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.75f),
            )
        }
    }
}

@Composable
private fun DevSwitchRow(
    title: String,
    summary: String,
    checked: Boolean,
    shape: Shape,
    onToggle: (Boolean) -> Unit,
) {
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .toggleable(value = checked, role = Role.Switch, onValueChange = onToggle)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(
                    summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            CheckSwitch(checked)
        }
    }
}
