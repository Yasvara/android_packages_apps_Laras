/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.laras.ui.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.FlipToBack
import androidx.compose.material.icons.rounded.FlipToFront
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * Canonical Front -> Back default layer order shared 1:1 with `LockLayout.DEFAULT_LAYER_ORDER`
 * and `KeyguardRootView.getChildDrawingOrder()`.
 */
val DEFAULT_STUDIO_LAYER_ORDER: List<String> = listOf(
    "udfps",
    "shortcuts",
    "charging",
    "notifications",
    "date",
    "depthSubject",
    "clock",
)

private data class LayerMeta(
    val id: String,
    val label: String,
    val subtitle: String,
    val icon: ImageVector,
    val isDepthPlane: Boolean = false,
)

private fun layerMetaFor(id: String, stickerNumber: Int = 1): LayerMeta = when {
    id.startsWith("sticker:") -> LayerMeta(
        id = id,
        label = "Photo Sticker $stickerNumber",
        subtitle = "Free transformable photo layer",
        icon = Icons.Rounded.Image,
    )
    id == "clock" -> LayerMeta("clock", "Clock Face", "Time display & style", Icons.Rounded.Schedule)
    id == "date" -> LayerMeta("date", "Calendar & Date", "Date badge & transform", Icons.Rounded.CalendarToday)
    id == "notifications" -> LayerMeta("notifications", "Messages & Alerts", "Lock screen notifications", Icons.Rounded.Notifications)
    id == "charging" -> LayerMeta("charging", "Charging Indication", "Battery & wattage readout", Icons.Rounded.BatteryChargingFull)
    id == "shortcuts" -> LayerMeta("shortcuts", "Bottom Shortcuts", "Quick launch actions", Icons.Rounded.FlashlightOn)
    id == "udfps" -> LayerMeta("udfps", "Fingerprint (UDFPS)", "Optical sensor icon", Icons.Rounded.Fingerprint)
    id == "depthSubject" -> LayerMeta(
        id = "depthSubject",
        label = "Depth Subject Cutout",
        subtitle = "Items above sit in front · items below tuck behind",
        icon = Icons.Rounded.Person,
        isDepthPlane = true,
    )
    else -> LayerMeta(id, id.replaceFirstChar { it.uppercase() }, "Layer", Icons.Rounded.Layers)
}

/**
 * Normalizes any persisted or partial layer list so every canonical layer and active photo sticker
 * appears exactly once in Front -> Back order.
 */
fun normalizeLayerOrder(
    raw: List<String>,
    stickerLayerIds: List<String> = emptyList(),
): List<String> {
    val valid = DEFAULT_STUDIO_LAYER_ORDER.toSet() + stickerLayerIds.toSet()
    val seen = LinkedHashSet<String>()
    for (id in raw) {
        if (id in valid) seen.add(id)
    }
    if (stickerLayerIds.isNotEmpty()) {
        seen.add("udfps")
        seen.add("shortcuts")
        for (sid in stickerLayerIds) seen.add(sid)
    }
    for (id in DEFAULT_STUDIO_LAYER_ORDER) {
        seen.add(id)
    }
    return seen.toList()
}

/**
 * Photoshop-style interactive Layer Stack Drawer for Lock Screen & AOD Studio.
 *
 * Top of list = Frontmost (drawn last, visually on top).
 * Bottom of list = Backmost (drawn first, right above Wallpaper Background).
 * Reordering any element above or below `depthSubject` immediately updates both
 * `KeyguardPreviewRenderer` and real SystemUI `KeyguardRootView.getChildDrawingOrder()`.
 */
@Composable
fun StudioLayersSheet(
    layerOrder: List<String>,
    hiddenLayers: Set<String>,
    lockedLayers: Set<String>,
    selectedLayerId: String?,
    onSelectLayer: (String) -> Unit,
    onUpdateOrder: (List<String>) -> Unit,
    onToggleHidden: (String) -> Unit,
    onToggleLocked: (String) -> Unit,
    onResetOrder: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    stickerLayerIds: List<String> = emptyList(),
    groups: List<List<String>> = emptyList(),
    onToggleGroupClockDate: (() -> Unit)? = null,
    onToggleGroupLayer: ((String) -> Unit)? = null,
    onUngroupAll: (() -> Unit)? = null,
    onDeleteStickerLayer: ((String) -> Unit)? = null,
) {
    val haptics = LocalHapticFeedback.current
    val cs = MaterialTheme.colorScheme
    val ordered = normalizeLayerOrder(layerOrder, stickerLayerIds)
    val depthIndex = ordered.indexOf("depthSubject")
    val stickerOrdinal = stickerLayerIds.withIndex().associate { (i, id) -> id to (i + 1) }
    val groupedSet = groups.flatten().toSet()
    val isClockDateGrouped = groups.any { "clock" in it && "date" in it }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = cs.surfaceContainerHigh.copy(alpha = 0.96f),
        tonalElevation = 8.dp,
        shadowElevation = 16.dp,
        border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.45f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Drag handle indicator
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(40.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(cs.onSurfaceVariant.copy(alpha = 0.35f)),
            )

            // Header row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(cs.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Layers,
                            contentDescription = null,
                            tint = cs.onPrimaryContainer,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Column {
                        Text(
                            text = "Layers (Front → Back)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.onSurface,
                        )
                        Text(
                            text = "Move items above or behind the Depth Subject",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onResetOrder()
                    }) {
                        Icon(
                            Icons.Rounded.RestartAlt,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Reset")
                    }
                    IconButton(onClick = onClose) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close layers")
                    }
                }
            }

            // Quick Component Grouping & Status Bar Visibility bar
            val statusBarHidden = "status_bar" in hiddenLayers
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(
                    selected = statusBarHidden,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleHidden("status_bar")
                    },
                    leadingIcon = {
                        Icon(
                            if (statusBarHidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            null,
                            Modifier.size(16.dp),
                        )
                    },
                    label = {
                        Text(if (statusBarHidden) "Status Bar Hidden" else "Status Bar")
                    },
                )
                if (onToggleGroupClockDate != null) {
                    FilterChip(
                        selected = isClockDateGrouped,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleGroupClockDate()
                        },
                        leadingIcon = {
                            Icon(
                                if (isClockDateGrouped) Icons.Rounded.Link else Icons.Rounded.LinkOff,
                                null,
                                Modifier.size(16.dp),
                            )
                        },
                        label = {
                            Text(if (isClockDateGrouped) "Grouped" else "Group Clock+Date")
                        },
                    )
                }
                if (groups.isNotEmpty() && onUngroupAll != null) {
                    TextButton(onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onUngroupAll()
                    }) {
                        Text("Ungroup")
                    }
                }
            }

            // Reorderable layer stack
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                itemsIndexed(ordered, key = { _, id -> id }) { index, id ->
                    val meta = layerMetaFor(id, stickerOrdinal[id] ?: 1)
                    val isSelected = selectedLayerId == id
                    val isHidden = id in hiddenLayers
                    val isLocked = id in lockedLayers
                    val isGrouped = id in groupedSet
                    val canGroup =
                        id == "clock" || id == "date" || id == "notifications" || id == "charging" || id.startsWith("sticker:")
                    val depthRelation = when {
                        isGrouped -> "GROUPED"
                        meta.isDepthPlane -> "DEPTH PLANE"
                        depthIndex < 0 -> null
                        index < depthIndex -> "In front of subject"
                        else -> "Behind subject"
                    }

                    LayerStackRow(
                        meta = meta,
                        depthRelation = depthRelation,
                        isSelected = isSelected,
                        isHidden = isHidden,
                        isLocked = isLocked,
                        isGrouped = isGrouped,
                        canMoveUp = index > 0,
                        canMoveDown = index < ordered.lastIndex,
                        onSelect = { onSelectLayer(id) },
                        onMoveUp = {
                            if (index > 0) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                val next = ordered.toMutableList()
                                val item = next.removeAt(index)
                                next.add(index - 1, item)
                                onUpdateOrder(next)
                            }
                        },
                        onMoveDown = {
                            if (index < ordered.lastIndex) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                val next = ordered.toMutableList()
                                val item = next.removeAt(index)
                                next.add(index + 1, item)
                                onUpdateOrder(next)
                            }
                        },
                        onSendToFront = {
                            if (index > 0) {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                val next = ordered.toMutableList()
                                val item = next.removeAt(index)
                                next.add(0, item)
                                onUpdateOrder(next)
                            }
                        },
                        onSendToBack = {
                            if (index < ordered.lastIndex) {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                val next = ordered.toMutableList()
                                val item = next.removeAt(index)
                                next.add(item)
                                onUpdateOrder(next)
                            }
                        },
                        onToggleHidden = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleHidden(id)
                        },
                        onToggleLocked = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleLocked(id)
                        },
                        onToggleGrouped =
                            if (canGroup && onToggleGroupLayer != null) {
                                {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleGroupLayer(id)
                                }
                            } else null,
                        onDelete =
                            if (id.startsWith("sticker:") && onDeleteStickerLayer != null) {
                                {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onDeleteStickerLayer(id.removePrefix("sticker:"))
                                }
                            } else null,
                    )
                }

                // Base Wallpaper Background (always at the very bottom)
                item(key = "wallpaper_base") {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 2.dp),
                        color = cs.outlineVariant.copy(alpha = 0.4f),
                    )
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = cs.surfaceContainerLowest.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.3f)),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                Icons.Rounded.Wallpaper,
                                contentDescription = null,
                                tint = cs.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Wallpaper Background",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = cs.onSurfaceVariant,
                                )
                                Text(
                                    "Base canvas layer (always backmost)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = cs.onSurfaceVariant.copy(alpha = 0.72f),
                                )
                            }
                            Icon(
                                Icons.Rounded.Lock,
                                contentDescription = "Base layer locked",
                                tint = cs.onSurfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LayerStackRow(
    meta: LayerMeta,
    depthRelation: String?,
    isSelected: Boolean,
    isHidden: Boolean,
    isLocked: Boolean,
    isGrouped: Boolean = false,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onSelect: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onSendToFront: () -> Unit,
    onSendToBack: () -> Unit,
    onToggleHidden: () -> Unit,
    onToggleLocked: () -> Unit,
    onToggleGrouped: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
) {
    val cs = MaterialTheme.colorScheme
    val containerColor = when {
        meta.isDepthPlane -> cs.tertiaryContainer.copy(alpha = if (isSelected) 0.92f else 0.55f)
        isSelected -> cs.primaryContainer.copy(alpha = 0.85f)
        else -> cs.surfaceContainer
    }
    val borderColor = when {
        meta.isDepthPlane -> cs.tertiary.copy(alpha = 0.75f)
        isSelected -> cs.primary
        else -> cs.outlineVariant.copy(alpha = 0.4f)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (isHidden) 0.55f else 1f)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onSelect),
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = BorderStroke(if (isSelected || meta.isDepthPlane) 1.5.dp else 1.dp, borderColor),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Layer icon badge
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (meta.isDepthPlane) cs.tertiary.copy(alpha = 0.22f)
                            else if (isSelected) cs.primary.copy(alpha = 0.22f)
                            else cs.surfaceContainerHighest,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = meta.icon,
                        contentDescription = null,
                        tint = if (meta.isDepthPlane) cs.onTertiaryContainer
                        else if (isSelected) cs.onPrimaryContainer
                        else cs.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }

                // Title & depth relation pill
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = meta.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = if (meta.isDepthPlane) cs.onTertiaryContainer
                            else if (isSelected) cs.onPrimaryContainer
                            else cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (depthRelation != null) {
                            Surface(
                                shape = CircleShape,
                                color = if (meta.isDepthPlane) cs.tertiary else cs.surface.copy(alpha = 0.65f),
                            ) {
                                Text(
                                    text = depthRelation,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (meta.isDepthPlane) cs.onTertiary else cs.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    Text(
                        text = meta.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // Quick reorder Up / Down
                IconButton(
                    onClick = onMoveUp,
                    enabled = canMoveUp,
                    modifier = Modifier.size(30.dp),
                ) {
                    Icon(
                        Icons.Rounded.ArrowUpward,
                        contentDescription = "Move layer forward",
                        modifier = Modifier.size(17.dp),
                    )
                }
                IconButton(
                    onClick = onMoveDown,
                    enabled = canMoveDown,
                    modifier = Modifier.size(30.dp),
                ) {
                    Icon(
                        Icons.Rounded.ArrowDownward,
                        contentDescription = "Move layer backward",
                        modifier = Modifier.size(17.dp),
                    )
                }

                // Visibility eye toggle
                IconButton(
                    onClick = onToggleHidden,
                    modifier = Modifier.size(30.dp),
                ) {
                    Icon(
                        imageVector = if (isHidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = if (isHidden) "Show layer" else "Hide layer",
                        tint = if (isHidden) cs.error else cs.onSurfaceVariant,
                        modifier = Modifier.size(17.dp),
                    )
                }

                if (onToggleGrouped != null) {
                    IconButton(
                        onClick = onToggleGrouped,
                        modifier = Modifier.size(30.dp),
                    ) {
                        Icon(
                            imageVector = if (isGrouped) Icons.Rounded.Link else Icons.Rounded.LinkOff,
                            contentDescription = if (isGrouped) "Remove from group" else "Link to group",
                            tint = if (isGrouped) cs.primary else cs.onSurfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                // Lock toggle (prevents accidental drag/resize on canvas)
                if (!meta.isDepthPlane) {
                    IconButton(
                        onClick = onToggleLocked,
                        modifier = Modifier.size(30.dp),
                    ) {
                        Icon(
                            imageVector = if (isLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                            contentDescription = if (isLocked) "Unlock layer" else "Lock layer",
                            tint = if (isLocked) cs.primary else cs.onSurfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                if (onDelete != null) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(30.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete photo sticker",
                            tint = cs.error,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
            }

            // Expanded quick Front / Back actions when selected
            if (isSelected) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    QuickLayerChip(
                        label = "Bring to Front",
                        icon = Icons.Rounded.FlipToFront,
                        enabled = canMoveUp,
                        onClick = onSendToFront,
                        modifier = Modifier.weight(1f),
                    )
                    QuickLayerChip(
                        label = "Send to Back",
                        icon = Icons.Rounded.FlipToBack,
                        enabled = canMoveDown,
                        onClick = onSendToBack,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickLayerChip(
    label: String,
    icon: ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.4f)
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = cs.surface.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.5f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(15.dp), tint = cs.primary)
            Spacer(Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = cs.onSurface,
                maxLines = 1,
            )
        }
    }
}
