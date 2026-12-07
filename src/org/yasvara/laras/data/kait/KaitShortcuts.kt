/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.laras.data.kait

import org.yasvara.laras.KaitActivity
import org.yasvara.laras.R
import org.yasvara.laras.data.LauncherShortcutEntry

/**
 * Manages Kait's direct entry points on the launcher: pinned home-screen shortcuts
 * (targeting [KaitActivity] in its own task) and the optional app-drawer launcher icon.
 */
object KaitShortcuts : LauncherShortcutEntry(
    shortcutId = "kait_home",
    launcherAlias = "org.yasvara.laras.KaitLauncherAlias",
    targetActivity = KaitActivity::class.java,
    shortLabelRes = R.string.group_modules,
    longLabelRes = R.string.kait_hero_title,
    iconRes = R.mipmap.ic_kait_launcher,
    enabledByDefault = false,
)
