/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.laras.data.root

import org.yasvara.laras.AkarActivity
import org.yasvara.laras.R
import org.yasvara.laras.data.LauncherShortcutEntry

/**
 * Manages Akar's direct entry points on the launcher: pinned home-screen shortcuts
 * (always enabled, targeting [AkarActivity] in its own task) and the optional app-drawer icon.
 */
object AkarShortcuts : LauncherShortcutEntry(
    shortcutId = "akar_home",
    launcherAlias = "org.yasvara.laras.AkarLauncherAlias",
    targetActivity = AkarActivity::class.java,
    shortLabelRes = R.string.akar_title,
    longLabelRes = R.string.akar_hero_title,
    iconRes = R.mipmap.ic_akar_launcher,
    enabledByDefault = true,
)
