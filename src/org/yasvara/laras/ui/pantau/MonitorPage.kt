/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.laras.ui.pantau

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.drawable.Drawable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.util.Locale
import org.yasvara.laras.data.pantau.CoreTelemetry
import org.yasvara.laras.data.pantau.MonitorSnapshot
import org.yasvara.laras.data.pantau.PantauMonitorRepository
import org.yasvara.laras.data.pantau.ProcessEntry
import org.yasvara.laras.ui.components.LarasSpacing
import org.yasvara.laras.ui.components.LarasSurfaces

private val WarmAmber = Color(0xFFFFB74D)

@Composable
fun MonitorPage(
    contentPadding: PaddingValues,
    onOpenProcesses: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val flow = remember(context) { PantauMonitorRepository.observe(context, intervalMs = 1000L) }
    val snap by flow.collectAsStateWithLifecycle(initialValue = MonitorSnapshot())

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                start = LarasSpacing.ScreenHorizontal,
                end = LarasSpacing.ScreenHorizontal,
                top = contentPadding.calculateTopPadding() + 2.dp,
                bottom = contentPadding.calculateBottomPadding() + 8.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PowerAndSystemRow(snap)
        CpuHeroCard(snap = snap, onOpenProcesses = onOpenProcesses)
        GpuAndRamRow(snap)
    }
}

@Composable
private fun PowerAndSystemRow(snap: MonitorSnapshot) {
    val scheme = MaterialTheme.colorScheme
    val powerBg = scheme.tertiaryContainer.copy(alpha = 0.28f).compositeOver(LarasSurfaces.card)
    val socBg = scheme.secondaryContainer.copy(alpha = 0.26f).compositeOver(LarasSurfaces.card)
    val sysBg = scheme.primaryContainer.copy(alpha = 0.22f).compositeOver(LarasSurfaces.card)

    val tempColor = when {
        snap.socTempC >= 58f -> scheme.error
        snap.socTempC >= 48f -> WarmAmber
        else -> scheme.onSurface
    }
    val tempIconTint = when {
        snap.socTempC >= 58f -> scheme.error
        snap.socTempC >= 48f -> WarmAmber
        else -> scheme.secondary
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(104.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Left: Compact Power / Watt card with live sparkline
        Surface(
            modifier = Modifier
                .weight(1.06f)
                .fillMaxHeight(),
            shape = RoundedCornerShape(22.dp),
            color = powerBg,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 13.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (snap.charging) "Charging" else "Power",
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSurfaceVariant,
                    )
                    Icon(
                        imageVector = if (snap.charging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.Bolt,
                        contentDescription = null,
                        tint = scheme.tertiary,
                        modifier = Modifier.size(16.dp),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = String.format(Locale.US, "%.2f", snap.powerW),
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontSize = 23.sp,
                                lineHeight = 26.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = scheme.onSurface,
                            maxLines = 1,
                        )
                        Spacer(Modifier.width(2.dp))
                        Text(
                            text = "W",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = scheme.tertiary,
                            modifier = Modifier.padding(bottom = 2.dp),
                        )
                    }
                    PowerSparkline(
                        samples = snap.powerHistoryW,
                        strokeColor = scheme.tertiary,
                        modifier = Modifier
                            .weight(1f)
                            .height(24.dp),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.BatteryFull,
                            contentDescription = null,
                            tint = scheme.onSurfaceVariant,
                            modifier = Modifier.size(12.dp),
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            text = "${snap.batteryPct}% · ${String.format(Locale.US, "%.2f", snap.batteryVoltV)}V",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.5.sp,
                                fontFeatureSettings = "tnum",
                            ),
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    Text(
                        text = String.format(Locale.US, "%.1f°C", snap.batteryTempC),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium,
                            fontFeatureSettings = "tnum",
                        ),
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }

        // Right: Stacked SoC Temp + System/Uptime (clean, zero ellipsis)
        Column(
            modifier = Modifier
                .weight(0.94f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                shape = RoundedCornerShape(20.dp),
                color = socBg,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 13.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(verticalArrangement = Arrangement.Center) {
                        Text(
                            text = "SoC Temp",
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                        Text(
                            text = String.format(Locale.US, "%.1f°C", snap.socTempC),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontSize = 19.sp,
                                lineHeight = 22.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = tempColor,
                            maxLines = 1,
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.LocalFireDepartment,
                        contentDescription = null,
                        tint = tempIconTint,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                shape = RoundedCornerShape(20.dp),
                color = sysBg,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 13.dp, vertical = 7.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Android,
                                contentDescription = null,
                                tint = scheme.primary,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = snap.androidVersion,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.5.sp,
                                ),
                                color = scheme.onSurface,
                                maxLines = 1,
                            )
                        }
                        if (snap.kernelVersionNum.isNotBlank()) {
                            Surface(
                                shape = CircleShape,
                                color = scheme.primary.copy(alpha = 0.16f),
                            ) {
                                Text(
                                    text = snap.kernelVersionNum,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = scheme.primary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = scheme.onSurfaceVariant,
                            modifier = Modifier.size(12.dp),
                        )
                        Text(
                            text = formatUptime(snap.uptimeSec),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                fontFeatureSettings = "tnum",
                            ),
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CpuHeroCard(
    snap: MonitorSnapshot,
    onOpenProcesses: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val loadBadgeBg = when {
        snap.cpuTotalPct >= 85 -> scheme.errorContainer
        snap.cpuTotalPct >= 65 -> WarmAmber.copy(alpha = 0.22f)
        else -> scheme.primaryContainer
    }
    val loadBadgeFg = when {
        snap.cpuTotalPct >= 85 -> scheme.onErrorContainer
        snap.cpuTotalPct >= 65 -> WarmAmber
        else -> scheme.onPrimaryContainer
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = LarasSurfaces.card,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
        ) {
            // Header: SoC model + cluster layout & total CPU load pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = snap.socTitle,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    shape = CircleShape,
                    color = loadBadgeBg,
                ) {
                    Text(
                        text = "Load ${snap.cpuTotalPct}%",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = loadBadgeFg,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            // Middle split: Top 5 processes (tappable) + CPU history bar chart
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(114.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    modifier = Modifier
                        .weight(1.22f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(onClick = onOpenProcesses),
                    shape = RoundedCornerShape(16.dp),
                    color = LarasSurfaces.nestedCard,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Processes",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = scheme.primary,
                            )
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = "Open processes",
                                tint = scheme.primary,
                                modifier = Modifier.size(14.dp),
                            )
                        }

                        Spacer(Modifier.height(4.dp))

                        val topProcs = snap.processes.take(5)
                        if (topProcs.isEmpty()) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = if (snap.connected) "Idle" else "Connecting…",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                topProcs.forEach { proc ->
                                    MiniProcessRow(proc)
                                }
                            }
                        }
                    }
                }

                Surface(
                    modifier = Modifier
                        .weight(0.88f)
                        .fillMaxHeight(),
                    shape = RoundedCornerShape(16.dp),
                    color = LarasSurfaces.nestedCard,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "CPU",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                color = scheme.onSurfaceVariant,
                            )
                            Text(
                                text = "${snap.cpuTotalPct}%",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = scheme.onSurface,
                            )
                        }
                        CpuHistoryBars(
                            samples = snap.cpuHistory,
                            primaryColor = scheme.primary,
                            errorColor = scheme.error,
                            trackColor = scheme.surfaceVariant.copy(alpha = 0.35f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(top = 6.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            HorizontalDivider(
                thickness = 0.5.dp,
                color = scheme.outlineVariant.copy(alpha = 0.35f),
            )
            Spacer(Modifier.height(8.dp))

            // Compact 4x2 per-core grid (C0..C7)
            val cores = snap.cores.ifEmpty {
                List(8) { idx ->
                    CoreTelemetry(
                        index = idx,
                        loadPct = 0,
                        curMhz = 0,
                        minMhz = 0,
                        maxMhz = 0,
                        clusterIndex = 0,
                        history = emptyList(),
                    )
                }
            }
            val rows = cores.chunked(4)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                rows.forEach { rowCores ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        rowCores.forEach { core ->
                            CoreTile(core = core, modifier = Modifier.weight(1f))
                        }
                        repeat(4 - rowCores.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniProcessRow(proc: ProcessEntry) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(15.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        ProcessIconBadge(icon = proc.icon, size = 13.dp)
        Text(
            text = proc.displayName,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.5.sp,
                lineHeight = 13.sp,
            ),
            color = scheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = String.format(Locale.US, "%.1f%%", proc.cpuPct),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                lineHeight = 13.sp,
                fontWeight = if (proc.cpuPct >= 10f) FontWeight.SemiBold else FontWeight.Normal,
                fontFeatureSettings = "tnum",
            ),
            color = if (proc.cpuPct >= 10f) scheme.primary else scheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun CoreTile(
    core: CoreTelemetry,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val loadColor = when {
        core.loadPct >= 85 -> scheme.error
        core.loadPct >= 60 -> WarmAmber
        core.loadPct > 0 -> scheme.onSurface
        else -> scheme.onSurfaceVariant
    }

    Surface(
        modifier = modifier.height(78.dp),
        shape = RoundedCornerShape(14.dp),
        color = LarasSurfaces.nestedCard,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 7.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "C${core.index}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = scheme.onSurfaceVariant,
                )
                Text(
                    text = "${core.loadPct}%",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = loadColor,
                )
            }

            CoreMiniBars(
                history = core.history,
                primaryColor = scheme.primary,
                errorColor = scheme.error,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp),
            )

            Column {
                Text(
                    text = if (core.curMhz > 0) "${core.curMhz} MHz" else "—",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.5.sp,
                        lineHeight = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = scheme.onSurface,
                    maxLines = 1,
                )
                if (core.maxMhz > 0) {
                    Text(
                        text = "${core.minMhz}–${core.maxMhz}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 8.5.sp,
                            lineHeight = 10.sp,
                            fontFeatureSettings = "tnum",
                        ),
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun GpuAndRamRow(snap: MonitorSnapshot) {
    val scheme = MaterialTheme.colorScheme
    val gpuRatio by animateFloatAsState(
        targetValue = (snap.gpuLoadPct / 100f).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 320),
        label = "gpu-arc",
    )
    val ramRatio by animateFloatAsState(
        targetValue = snap.ramRatio.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 320),
        label = "ram-arc",
    )
    val zramRatio by animateFloatAsState(
        targetValue = if (snap.zramTotalGb > 0f) (snap.zramUsedGb / snap.zramTotalGb).coerceIn(0f, 1f) else 0f,
        animationSpec = tween(durationMillis = 320),
        label = "zram-bar",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(176.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // GPU card
        Surface(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            shape = RoundedCornerShape(22.dp),
            color = LarasSurfaces.card,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 13.dp, vertical = 11.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "GPU",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = scheme.onSurface,
                    )
                    Text(
                        text = "Load ${snap.gpuLoadPct}%",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = scheme.primary,
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    ArcGauge(
                        progress = gpuRatio,
                        color = scheme.primary,
                        trackColor = scheme.surfaceVariant.copy(alpha = 0.45f),
                        strokeWidth = 8.dp,
                        modifier = Modifier.size(84.dp),
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (snap.gpuCurMhz > 0) "${snap.gpuCurMhz}" else "—",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontSize = 20.sp,
                                lineHeight = 22.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = scheme.onSurface,
                        )
                        Text(
                            text = "MHz",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }

                Column {
                    Text(
                        text = snap.gpuName,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val gpuFooter = buildString {
                        append(snap.gpuSubInfo)
                        if (snap.gpuMaxMhz > 0) append(" · Max ${snap.gpuMaxMhz} MHz")
                    }
                    Text(
                        text = gpuFooter,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontFeatureSettings = "tnum",
                        ),
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // RAM card — strictly actual GB numbers (never %)
        Surface(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            shape = RoundedCornerShape(22.dp),
            color = LarasSurfaces.card,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 13.dp, vertical = 11.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "RAM",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = scheme.onSurface,
                    )
                    Text(
                        text = "Memory",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    ArcGauge(
                        progress = ramRatio,
                        color = scheme.tertiary,
                        trackColor = scheme.surfaceVariant.copy(alpha = 0.45f),
                        strokeWidth = 8.dp,
                        modifier = Modifier.size(84.dp),
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = String.format(Locale.US, "%.1f", snap.ramUsedGb),
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontSize = 20.sp,
                                    lineHeight = 22.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = scheme.onSurface,
                            )
                            Spacer(Modifier.width(2.dp))
                            Text(
                                text = "GB",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = scheme.tertiary,
                                modifier = Modifier.padding(bottom = 2.dp),
                            )
                        }
                        Text(
                            text = String.format(Locale.US, "/ %.1f GB", snap.ramTotalGb),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.5.sp,
                                fontFeatureSettings = "tnum",
                            ),
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(scheme.surfaceVariant.copy(alpha = 0.45f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(zramRatio)
                                .clip(CircleShape)
                                .background(scheme.secondary),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "ZRAM",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = scheme.onSurfaceVariant,
                        )
                        Text(
                            text = String.format(
                                Locale.US,
                                "%.1f / %.1f GB",
                                snap.zramUsedGb,
                                snap.zramTotalGb,
                            ),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                fontFeatureSettings = "tnum",
                            ),
                            color = scheme.onSurface,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PowerSparkline(
    samples: List<Float>,
    strokeColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val pts = if (samples.size >= 2) samples else listOf(0f, 0f)
        val maxVal = (pts.maxOrNull() ?: 1f).coerceAtLeast(1.5f)
        val w = size.width
        val h = size.height
        val padY = 2.dp.toPx()
        val usableH = (h - padY * 2f).coerceAtLeast(1f)
        val stepX = w / (pts.size - 1).coerceAtLeast(1)

        val linePath = Path()
        val fillPath = Path()
        pts.forEachIndexed { idx, value ->
            val x = idx * stepX
            val norm = (value / maxVal).coerceIn(0f, 1f)
            val y = h - padY - norm * usableH
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, h)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(w, h)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(strokeColor.copy(alpha = 0.24f), Color.Transparent),
            ),
        )
        drawPath(
            path = linePath,
            color = strokeColor,
            style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round),
        )
    }
}

@Composable
private fun CpuHistoryBars(
    samples: List<Int>,
    primaryColor: Color,
    errorColor: Color,
    trackColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val count = 16
        val padded = if (samples.size >= count) {
            samples.takeLast(count)
        } else {
            List(count - samples.size) { 0 } + samples
        }
        val gap = 2.5.dp.toPx()
        val barW = ((size.width - gap * (count - 1)) / count).coerceAtLeast(2f)
        val radius = CornerRadius(barW / 2f, barW / 2f)

        padded.forEachIndexed { i, pct ->
            val x = i * (barW + gap)
            val norm = (pct / 100f).coerceIn(0.05f, 1f)
            val barH = size.height * norm
            val barColor = when {
                pct >= 88 -> errorColor
                pct >= 65 -> WarmAmber
                i == count - 1 -> primaryColor
                else -> primaryColor.copy(alpha = 0.65f)
            }
            drawRoundRect(
                color = trackColor,
                topLeft = Offset(x, 0f),
                size = Size(barW, size.height),
                cornerRadius = radius,
            )
            drawRoundRect(
                color = barColor,
                topLeft = Offset(x, size.height - barH),
                size = Size(barW, barH),
                cornerRadius = radius,
            )
        }
    }
}

@Composable
private fun CoreMiniBars(
    history: List<Int>,
    primaryColor: Color,
    errorColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val count = 7
        val padded = if (history.size >= count) {
            history.takeLast(count)
        } else {
            List(count - history.size) { 0 } + history
        }
        val gap = 2.dp.toPx()
        val barW = ((size.width - gap * (count - 1)) / count).coerceAtLeast(2f)
        val radius = CornerRadius(barW / 2f, barW / 2f)

        padded.forEachIndexed { i, pct ->
            val x = i * (barW + gap)
            val norm = (pct / 100f).coerceIn(0.08f, 1f)
            val barH = size.height * norm
            val color = when {
                pct >= 85 -> errorColor
                pct >= 60 -> WarmAmber
                i == count - 1 -> primaryColor
                else -> primaryColor.copy(alpha = 0.55f)
            }
            drawRoundRect(
                color = color,
                topLeft = Offset(x, size.height - barH),
                size = Size(barW, barH),
                cornerRadius = radius,
            )
        }
    }
}

@Composable
private fun ArcGauge(
    progress: Float,
    color: Color,
    trackColor: Color,
    strokeWidth: Dp,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val strokePx = strokeWidth.toPx()
        val inset = strokePx / 2f
        val arcSize = Size(size.width - strokePx, size.height - strokePx)
        val startAngle = 135f
        val sweepMax = 270f
        drawArc(
            color = trackColor,
            startAngle = startAngle,
            sweepAngle = sweepMax,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = arcSize,
            style = Stroke(width = strokePx, cap = StrokeCap.Round),
        )
        drawArc(
            color = color,
            startAngle = startAngle,
            sweepAngle = (sweepMax * progress.coerceIn(0f, 1f)).coerceAtLeast(3f),
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = arcSize,
            style = Stroke(width = strokePx, cap = StrokeCap.Round),
        )
    }
}

@Composable
internal fun ProcessIconBadge(
    icon: Drawable?,
    size: Dp,
) {
    val scheme = MaterialTheme.colorScheme
    val bitmap = remember(icon) { icon?.toImageBitmapOrNull(64) }
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            modifier = Modifier
                .size(size)
                .clip(CircleShape),
        )
    } else {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(scheme.surfaceVariant.copy(alpha = 0.7f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Terminal,
                contentDescription = null,
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.size(size * 0.62f),
            )
        }
    }
}

private fun Drawable.toImageBitmapOrNull(px: Int): ImageBitmap? = runCatching {
    val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bmp)
    setBounds(0, 0, px, px)
    draw(canvas)
    bmp.asImageBitmap()
}.getOrNull()

private fun formatUptime(sec: Long): String {
    val total = sec.coerceAtLeast(0L)
    val days = total / 86_400L
    val hours = (total % 86_400L) / 3_600L
    val mins = (total % 3_600L) / 60L
    val secs = total % 60L
    return if (days > 0) {
        String.format(Locale.US, "%dd %02d:%02d:%02d", days, hours, mins, secs)
    } else {
        String.format(Locale.US, "%02d:%02d:%02d", hours, mins, secs)
    }
}
