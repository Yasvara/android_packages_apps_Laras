/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.laras.ui.display

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import org.yasvara.laras.R
import org.yasvara.laras.catalog.Prefs
import org.yasvara.laras.catalog.SystemGroup
import org.yasvara.laras.data.PrefEditor
import org.yasvara.laras.data.PrefSnapshot
import org.yasvara.laras.ui.components.EntryList
import org.yasvara.laras.ui.components.LarasSectionHeader
import org.yasvara.laras.ui.components.LarasSpacing

private val EXPERT_PREFS = setOf(
    Prefs.dfExpertEnabled,
    Prefs.dfExpertGamut,
    Prefs.dfExpertR,
    Prefs.dfExpertG,
    Prefs.dfExpertB,
    Prefs.dfExpertGamma,
    Prefs.dfExpertHue,
    Prefs.dfExpertSaturation,
    Prefs.dfExpertValue,
    Prefs.dfExpertContrast,
)

private val EXPERT_TUNING_PREFS = listOf(
    Prefs.dfExpertGamut,
    Prefs.dfExpertR,
    Prefs.dfExpertG,
    Prefs.dfExpertB,
    Prefs.dfExpertGamma,
    Prefs.dfExpertHue,
    Prefs.dfExpertSaturation,
    Prefs.dfExpertValue,
    Prefs.dfExpertContrast,
)

private val HBM_PREFS = setOf(
    Prefs.dfHbmEnabled,
    Prefs.dfHbmTimeout,
)

private val EYECARE_PREFS = setOf(
    Prefs.dfEyeCareMode,
    Prefs.dfEyeCareStrength,
)

private val PANEL_PREFS = setOf(
    Prefs.dfDarkMode,
    Prefs.dfDynElvss,
    Prefs.dfVidle,
    Prefs.dfPuMode,
)

/**
 * Hardware-verified DisplayFeature controls grouped into Material You M3 Expressive sections
 * inside Display: Expert Mode (RGB/Gamma/HSV), HBM Overdrive, Paper/Rhythmic EyeCare, and
 * panel power/display modes.
 */
@Composable
fun DisplayFeatureSection(
    prefs: PrefSnapshot,
    editor: PrefEditor,
) {
    val all = SystemGroup.DISPLAY.entries
    val expertEntries = all.filter { it.pref in EXPERT_PREFS }
    val hbmEntries = all.filter { it.pref in HBM_PREFS }
    val eyeCareEntries = all.filter { it.pref in EYECARE_PREFS }
    val panelEntries = all.filter { it.pref in PANEL_PREFS }
    val canResetExpert = prefs[Prefs.dfExpertEnabled] && EXPERT_TUNING_PREFS.any { prefs.isChanged(it) }

    Column(Modifier.fillMaxWidth()) {
        LarasSectionHeader(
            title = stringResource(R.string.df_section_expert),
            actionLabel = if (canResetExpert) stringResource(R.string.df_expert_reset) else null,
            onAction = if (canResetExpert) {
                { EXPERT_TUNING_PREFS.forEach { editor.reset(it) } }
            } else {
                null
            },
        )
        EntryList(expertEntries, prefs, editor)

        Spacer(Modifier.height(LarasSpacing.GroupGap))
        LarasSectionHeader(title = stringResource(R.string.df_section_hbm))
        EntryList(hbmEntries, prefs, editor)

        Spacer(Modifier.height(LarasSpacing.GroupGap))
        LarasSectionHeader(title = stringResource(R.string.df_section_eyecare))
        EntryList(eyeCareEntries, prefs, editor)

        Spacer(Modifier.height(LarasSpacing.GroupGap))
        LarasSectionHeader(title = stringResource(R.string.df_section_panel))
        EntryList(panelEntries, prefs, editor)
    }
}
