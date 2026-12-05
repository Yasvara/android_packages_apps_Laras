/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.yasvara.laras.ui.studio

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SignalCellular4Bar
import androidx.compose.material.icons.rounded.SpaceBar
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.yasvara.laras.catalog.Element
import org.yasvara.laras.catalog.Surface as StudioSurface

data class HierarchyNode(
    val id: String,
    val title: String,
    val meta: String,
    val icon: ImageVector,
    val depth: Int = 0,
    val element: Element? = null,
)

fun hierarchyNodesFor(surface: StudioSurface): List<HierarchyNode> =
    when (surface) {
        StudioSurface.LOCK_SCREEN ->
            listOf(
                HierarchyNode("lock_wall", "Wallpaper & Depth", "Subject layer", Icons.Rounded.Wallpaper, 0, Element.LOCK_WALLPAPER),
                HierarchyNode("lock_clock", "Clock", "Resize · rotate · drag", Icons.Rounded.Schedule, 1, Element.LOCK_CLOCK),
                HierarchyNode("lock_notif", "Notifications", "Messages · scale · drag", Icons.Rounded.Notifications, 1, Element.LOCK_NOTIFICATIONS),
                HierarchyNode("lock_charging", "Lock Charging", "Live wattage & style", Icons.Rounded.BatteryChargingFull, 1, null),
                HierarchyNode("lock_udfps", "UDFPS Sensor", "Icon & 12 unlock FX", Icons.Rounded.Fingerprint, 1, null),
            )
        StudioSurface.SHADE ->
            listOf(
                HierarchyNode("sb_clock", "Status Clock", "Drag L / C / R", Icons.Rounded.Schedule, 0, Element.STATUS_BAR_CLOCK),
                HierarchyNode("sb_icons", "Status Icons", "Pack & per-icon", Icons.Rounded.SignalCellular4Bar, 0, Element.STATUS_BAR_ICONS),
                HierarchyNode("sb_bat", "Battery", "Style & %", Icons.Rounded.BatteryChargingFull, 0, Element.STATUS_BAR_BATTERY),
                HierarchyNode("qs_panel", "Quick Settings", "Layout · columns · tiles", Icons.Rounded.Tune, 0, Element.QUICK_SETTINGS),
                HierarchyNode("qs_power", "Power & Volume", "Skins & restart", Icons.Rounded.PowerSettingsNew, 1, Element.QUICK_SETTINGS),
            )
        StudioSurface.GLASS_BLUR ->
            listOf(
                HierarchyNode("glass_backdrop", "Backdrop Blur", "Wallpaper optical blur", Icons.Rounded.BlurOn, 0, null),
                HierarchyNode("glass_surface", "Liquid Glass Surface", "Bevel · dispersion · rim", Icons.Rounded.BlurOn, 1, null),
            )
        StudioSurface.HOME_SCREEN ->
            listOf(
                HierarchyNode("home_icons", "App Icons", "Shape · pack · themed", Icons.Rounded.Apps, 0, Element.HOME_ICONS),
                HierarchyNode("home_wallpaper", "Home Wallpaper", "Parallax depth", Icons.Rounded.GridView, 1, Element.HOME_ICONS),
            )
        StudioSurface.NAVBAR_IME ->
            listOf(
                HierarchyNode("nav_ime", "System Keyboard", "Live IME chin & arrows", Icons.Rounded.Keyboard, 0, null),
                HierarchyNode("nav_pill", "Navigation Bar", "6 styles · 2D resize · hint", Icons.Rounded.SpaceBar, 0, null),
            )
        StudioSurface.FONTS_EMOJI ->
            listOf(
                HierarchyNode("fe_font", "System Font", "Unicode symbols & scale", Icons.Rounded.FontDownload, 0, null),
                HierarchyNode("fe_emoji", "Color Emoji", "Searchable explorer & packs", Icons.Rounded.Apps, 0, null),
            )
        StudioSurface.ALWAYS_ON ->
            listOf(
                HierarchyNode("aod_master", "Always-On Display", "Real AOD · Morph · Layers", Icons.Rounded.Schedule, 0, Element.AOD_DISPLAY),
                HierarchyNode("aod_edge", "AOD Edge Lighting", "Notification perimeter glow", Icons.Rounded.BlurOn, 1, Element.AOD_DISPLAY),
            )
        StudioSurface.SCREEN_TRANSITIONS ->
            listOf(
                HierarchyNode("tr_off", "Screen-Off Shaders", "120 Hz GLSL ColorFade", Icons.Rounded.BlurOn, 0, null),
                HierarchyNode("tr_on", "Screen-On Wake Bloom", "Radial & curtain reveals", Icons.Rounded.PowerSettingsNew, 1, null),
            )
        StudioSurface.BOOT_LIVEBOOT ->
            listOf(
                HierarchyNode("boot_anim", "BootAnimation", "Real bootanimation.zip player", Icons.Rounded.Terminal, 0, null),
                HierarchyNode("boot_live", "LiveBoot Console", "Real dmesg + logcat console", Icons.Rounded.Terminal, 1, null),
            )
        StudioSurface.CHARGING_EFFECTS ->
            listOf(
                HierarchyNode("chg_offline", "Offline Charging", "Powered-off charger screen", Icons.Rounded.BatteryChargingFull, 0, null),
            )
        StudioSurface.SYSTEM_SOUNDS ->
            listOf(
                HierarchyNode("snd_suite", "System Audio Suite", "Wake · Sleep · Charging", Icons.Rounded.VolumeUp, 0, null),
            )
    }

/**
 * Floating Material You Expressive Component Hierarchy (Layers) popover for Full-Screen Studio.
 */
@Composable
fun StudioHierarchyPanel(
    surface: StudioSurface,
    selectedNodeId: String?,
    onSelectNode: (HierarchyNode) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val nodes = hierarchyNodesFor(surface)
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.width(268.dp),
        shape = RoundedCornerShape(26.dp),
        color = colors.surfaceContainerHigh.copy(alpha = 0.96f),
        contentColor = colors.onSurface,
        shadowElevation = 10.dp,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.Layers, null, Modifier.size(18.dp), tint = colors.primary)
                Text(
                    "Layers",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Rounded.Close, "Close", Modifier.size(16.dp))
                }
            }
            nodes.forEach { node ->
                val isSelected = selectedNodeId == node.id
                Row(
                    modifier =
                        Modifier.fillMaxWidth()
                            .padding(start = (node.depth * 14).dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (isSelected) colors.primaryContainer
                                else colors.surfaceContainerHighest.copy(alpha = 0.55f)
                            )
                            .clickable { onSelectNode(node) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier =
                            Modifier.size(28.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isSelected) colors.primary else colors.surfaceContainerHigh
                                ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            node.icon,
                            null,
                            Modifier.size(16.dp),
                            tint = if (isSelected) colors.onPrimary else colors.onSurfaceVariant,
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            node.title,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isSelected) colors.onPrimaryContainer else colors.onSurface,
                            maxLines = 1,
                        )
                        Text(
                            node.meta,
                            style = MaterialTheme.typography.labelSmall,
                            color =
                                if (isSelected) colors.onPrimaryContainer.copy(alpha = 0.78f)
                                else colors.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
            Spacer(Modifier.height(2.dp))
        }
    }
}
