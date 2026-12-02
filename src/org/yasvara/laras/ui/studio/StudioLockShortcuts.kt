/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.yasvara.laras.ui.studio

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One Lock Screen shortcut option queried from SystemUI's native CustomizationProvider. */
data class LockShortcutOption(
    val id: String,
    val name: String,
    val iconResId: Int,
    val enabled: Boolean,
    val iconBitmap: Bitmap?,
)

object LockShortcutsRepository {
    private const val TAG = "LockShortcutsRepo"
    private const val SYSTEMUI_PKG = "com.android.systemui"
    const val SLOT_START = "bottom_start"
    const val SLOT_END = "bottom_end"

    private val BASE_URI: Uri =
        Uri.parse("content://com.android.systemui.customization/lockscreen_quickaffordance")
    private val AFFORDANCES_URI: Uri = BASE_URI.buildUpon().appendPath("affordances").build()
    private val SELECTIONS_URI: Uri = BASE_URI.buildUpon().appendPath("selections").build()

    fun loadAffordances(context: Context): List<LockShortcutOption> =
        runCatching {
            val sysRes =
                runCatching {
                    context.packageManager.getResourcesForApplication(SYSTEMUI_PKG)
                }.getOrNull()
            val out = mutableListOf<LockShortcutOption>()
            context.contentResolver.query(AFFORDANCES_URI, null, null, null, null)?.use { c ->
                val idIdx = c.getColumnIndex("id")
                val nameIdx = c.getColumnIndex("name")
                val iconIdx = c.getColumnIndex("icon")
                val enIdx = c.getColumnIndex("is_enabled")
                while (c.moveToNext()) {
                    val id = if (idIdx >= 0) c.getString(idIdx) ?: continue else continue
                    val name = if (nameIdx >= 0) c.getString(nameIdx) ?: id else id
                    val iconRes = if (iconIdx >= 0) c.getInt(iconIdx) else 0
                    val enabled = if (enIdx >= 0) c.getInt(enIdx) != 0 else true
                    val bmp =
                        if (sysRes != null && iconRes != 0) {
                            runCatching {
                                sysRes.getDrawable(iconRes, null)?.toBitmap(72, 72)
                            }.getOrNull()
                        } else null
                    out += LockShortcutOption(id, name, iconRes, enabled, bmp)
                }
            }
            out
        }.onFailure { Log.w(TAG, "Failed to query affordances", it) }.getOrDefault(emptyList())

    fun loadSelections(context: Context): Map<String, String> =
        runCatching {
            val out = mutableMapOf<String, String>()
            context.contentResolver.query(SELECTIONS_URI, null, null, null, null)?.use { c ->
                val slotIdx = c.getColumnIndex("slot_id")
                val affIdx = c.getColumnIndex("affordance_id")
                while (c.moveToNext()) {
                    val slot = if (slotIdx >= 0) c.getString(slotIdx) else null
                    val aff = if (affIdx >= 0) c.getString(affIdx) else null
                    if (!slot.isNullOrBlank() && !aff.isNullOrBlank()) {
                        out[slot] = aff
                    }
                }
            }
            out
        }.onFailure { Log.w(TAG, "Failed to query selections", it) }.getOrDefault(emptyMap())

    fun selectShortcut(context: Context, slotId: String, affordanceId: String?) {
        runCatching {
            if (affordanceId.isNullOrBlank() || affordanceId == "none") {
                context.contentResolver.delete(SELECTIONS_URI, null, arrayOf(slotId))
            } else {
                val values =
                    ContentValues().apply {
                        put("slot_id", slotId)
                        put("affordance_id", affordanceId)
                    }
                context.contentResolver.insert(SELECTIONS_URI, values)
            }
        }.onFailure { Log.w(TAG, "Failed to update shortcut $slotId -> $affordanceId", it) }
    }
}

/**
 * Interactive Lock Screen Shortcuts Picker (Left / Right bottom slots) backed directly by
 * SystemUI's native `CustomizationProvider` with real SystemUI icons.
 */
@Composable
fun LockShortcutsPickerPanel(
    initialSlot: String = LockShortcutsRepository.SLOT_START,
    onSlotChanged: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme

    var activeSlot by remember(initialSlot) { mutableStateOf(initialSlot) }
    var options by remember { mutableStateOf<List<LockShortcutOption>>(emptyList()) }
    var selections by remember { mutableStateOf<Map<String, String>>(emptyMap()) }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            options = LockShortcutsRepository.loadAffordances(context)
            selections = LockShortcutsRepository.loadSelections(context)
        }
    }

    val currentId = selections[activeSlot] ?: "none"

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Slot selector pill (Left / Right)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                LockShortcutsRepository.SLOT_START to "Left Shortcut",
                LockShortcutsRepository.SLOT_END to "Right Shortcut",
            ).forEach { (slotId, title) ->
                val sel = activeSlot == slotId
                FilterChip(
                    selected = sel,
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        activeSlot = slotId
                        onSlotChanged(slotId)
                    },
                    label = { Text(title) },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Visual grid of real SystemUI shortcuts (including "None")
        val allEntries =
            remember(options) {
                listOf(LockShortcutOption("none", "None", 0, true, null)) + options.filter { it.enabled }
            }
        val rows = remember(allEntries) { allEntries.chunked(3) }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            rows.forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    rowItems.forEach { opt ->
                        val isSelected = currentId == opt.id
                        Surface(
                            onClick = {
                                view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                                selections =
                                    if (opt.id == "none") selections - activeSlot
                                    else selections + (activeSlot to opt.id)
                                scope.launch(Dispatchers.IO) {
                                    LockShortcutsRepository.selectShortcut(context, activeSlot, opt.id)
                                    val fresh = LockShortcutsRepository.loadSelections(context)
                                    withContext(Dispatchers.Main) { selections = fresh }
                                }
                            },
                            shape = RoundedCornerShape(18.dp),
                            color =
                                if (isSelected) colors.primaryContainer.copy(alpha = 0.72f)
                                else colors.surfaceContainerHighest.copy(alpha = 0.72f),
                            contentColor = if (isSelected) colors.onPrimaryContainer else colors.onSurface,
                            modifier =
                                Modifier.weight(1f)
                                    .border(
                                        width = if (isSelected) 2.dp else 1.dp,
                                        color =
                                            if (isSelected) colors.primary
                                            else colors.outlineVariant.copy(alpha = 0.35f),
                                        shape = RoundedCornerShape(18.dp),
                                    ),
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(
                                    modifier =
                                        Modifier.size(38.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (isSelected) colors.primary
                                                else colors.surfaceContainerLow
                                            ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    val tint = if (isSelected) colors.onPrimary else colors.onSurface
                                    when {
                                        opt.id == "none" ->
                                            Icon(Icons.Rounded.Block, null, Modifier.size(18.dp), tint = tint)
                                        opt.iconBitmap != null ->
                                            Image(
                                                bitmap = opt.iconBitmap.asImageBitmap(),
                                                contentDescription = opt.name,
                                                colorFilter = ColorFilter.tint(tint),
                                                modifier = Modifier.size(20.dp),
                                            )
                                        else ->
                                            Icon(
                                                if (isSelected) Icons.Rounded.Check else Icons.Rounded.FlashlightOn,
                                                null,
                                                Modifier.size(18.dp),
                                                tint = tint,
                                            )
                                    }
                                }
                                Text(
                                    text = opt.name,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                    repeat(3 - rowItems.size) {
                        Spacer(Modifier.weight(1f).height(1.dp))
                    }
                }
            }
        }
    }
}
