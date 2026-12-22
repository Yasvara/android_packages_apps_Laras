/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.laras.data.unduh

import org.yasvara.laras.R
import org.yasvara.laras.UnduhActivity
import org.yasvara.laras.data.LauncherShortcutEntry

/**
 * Manages Unduh direct entry points on the launcher: pinned home-screen shortcuts
 * (targeting [UnduhActivity] in its own task) and the app-drawer launcher icon.
 */
object UnduhShortcuts : LauncherShortcutEntry(
    shortcutId = "unduh_home",
    launcherAlias = "org.yasvara.laras.UnduhLauncherAlias",
    targetActivity = UnduhActivity::class.java,
    shortLabelRes = R.string.unduh_title,
    longLabelRes = R.string.unduh_title,
    iconRes = R.mipmap.ic_unduh_launcher,
    enabledByDefault = true,
)
