/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.laras.data.sound

import org.yasvara.laras.NadaActivity
import org.yasvara.laras.R
import org.yasvara.laras.data.LauncherShortcutEntry

/**
 * Manages Nada (Processor effects) direct entry points on the launcher: pinned home-screen shortcuts
 * (targeting [NadaActivity] in its own task) and the app-drawer launcher icon.
 */
object NadaShortcuts : LauncherShortcutEntry(
    shortcutId = "nada_home",
    launcherAlias = "org.yasvara.laras.NadaLauncherAlias",
    targetActivity = NadaActivity::class.java,
    shortLabelRes = R.string.nada_title,
    longLabelRes = R.string.nada_title,
    iconRes = R.mipmap.ic_nada_launcher,
    enabledByDefault = true,
)
