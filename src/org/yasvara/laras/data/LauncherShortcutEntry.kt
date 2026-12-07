/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.laras.data

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes

/**
 * Shared implementation for standalone module launcher entry points:
 * pinned home-screen shortcuts and optional app-drawer activity-alias toggles.
 */
open class LauncherShortcutEntry(
    private val shortcutId: String,
    private val launcherAlias: String,
    private val targetActivity: Class<out Activity>,
    @StringRes private val shortLabelRes: Int,
    @StringRes private val longLabelRes: Int,
    @DrawableRes private val iconRes: Int,
    private val enabledByDefault: Boolean,
) {
    fun isPinSupported(context: Context): Boolean {
        val sm = context.getSystemService(ShortcutManager::class.java) ?: return false
        return sm.isRequestPinShortcutSupported
    }

    fun isPinned(context: Context): Boolean {
        val sm = context.getSystemService(ShortcutManager::class.java) ?: return false
        return sm.pinnedShortcuts.any { it.id == shortcutId }
    }

    fun requestPin(context: Context): Boolean {
        val sm = context.getSystemService(ShortcutManager::class.java) ?: return false
        if (!sm.isRequestPinShortcutSupported) return false
        val intent = Intent(context, targetActivity)
            .setAction(Intent.ACTION_VIEW)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val info = ShortcutInfo.Builder(context, shortcutId)
            .setShortLabel(context.getString(shortLabelRes))
            .setLongLabel(context.getString(longLabelRes))
            .setIcon(Icon.createWithResource(context, iconRes))
            .setIntent(intent)
            .build()
        return sm.requestPinShortcut(info, null)
    }

    fun isDrawerEnabled(context: Context): Boolean {
        val cn = ComponentName(context, launcherAlias)
        val state = context.packageManager.getComponentEnabledSetting(cn)
        return state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
            (enabledByDefault && state == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
    }

    fun setDrawerEnabled(context: Context, enabled: Boolean) {
        val cn = ComponentName(context, launcherAlias)
        val state = if (enabled) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        } else {
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        }
        context.packageManager.setComponentEnabledSetting(cn, state, PackageManager.DONT_KILL_APP)
    }
}
