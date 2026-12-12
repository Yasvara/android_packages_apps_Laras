/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.laras.ui.sound

import androidx.annotation.StringRes
import kotlin.math.abs
import kotlin.math.roundToInt
import org.yasvara.laras.R

internal const val EFFECT_PRESET_CUSTOM = "custom"

internal data class EffectPreset(
    val id: String,
    @StringRes val labelRes: Int,
    val params: Map<String, String>,
)

private val EQ_FREQS = floatArrayOf(31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f)
private const val EQ_GRAPHIC_Q = 1.41f

private fun fmtNum(v: Float): String =
    if (v == v.roundToInt().toFloat()) v.roundToInt().toString()
    else "%.2f".format(java.util.Locale.ROOT, v)

private fun graphicEqSpec(vararg gains: Float): String =
    EQ_FREQS.mapIndexed { i, f -> "pk/${fmtNum(f)}/${fmtNum(gains[i])}/${fmtNum(EQ_GRAPHIC_Q)}" }
        .joinToString(",")

private val EQ_FLAT_SPEC = graphicEqSpec(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)

internal val EQ_EFFECT_PRESETS: List<EffectPreset> = listOf(
    EffectPreset(
        id = "eq_flat",
        labelRes = R.string.nada_ep_eq_flat,
        params = mapOf("eq.bands" to EQ_FLAT_SPEC),
    ),
    EffectPreset(
        id = "eq_harman",
        labelRes = R.string.nada_ep_eq_harman,
        params = mapOf("eq.bands" to graphicEqSpec(3.5f, 2.5f, 1f, 0f, -0.5f, 0f, 1.5f, 2.5f, 1f, 0f)),
    ),
    EffectPreset(
        id = "eq_vocal",
        labelRes = R.string.nada_ep_eq_vocal,
        params = mapOf("eq.bands" to graphicEqSpec(-2f, -1.5f, -1f, 0f, 1.5f, 2.5f, 2f, 1f, 0f, -1f)),
    ),
    EffectPreset(
        id = "eq_warm",
        labelRes = R.string.nada_ep_eq_warm,
        params = mapOf("eq.bands" to graphicEqSpec(2.5f, 2f, 1.5f, 0.5f, 0f, 0f, -0.5f, -1f, -1.5f, -2f)),
    ),
    EffectPreset(
        id = "eq_vshape",
        labelRes = R.string.nada_ep_eq_vshape,
        params = mapOf("eq.bands" to graphicEqSpec(4f, 3f, 1.5f, 0f, -1.5f, -1.5f, 0f, 1.5f, 3f, 3.5f)),
    ),
    EffectPreset(
        id = "eq_bass_focus",
        labelRes = R.string.nada_ep_eq_bass_focus,
        params = mapOf("eq.bands" to graphicEqSpec(5f, 4f, 2.5f, 0.5f, 0f, 0f, 0f, 0f, 0.5f, 0.5f)),
    ),
)

internal val BASS_EFFECT_PRESETS: List<EffectPreset> = listOf(
    EffectPreset(
        id = "bass_subtle",
        labelRes = R.string.nada_ep_bass_subtle,
        params = mapOf(
            "bass.gain" to "2.5",
            "bass.freq" to "85",
            "bass.harm" to "0",
            "bass.cut" to "0",
        ),
    ),
    EffectPreset(
        id = "bass_natural_sub",
        labelRes = R.string.nada_ep_bass_natural_sub,
        params = mapOf(
            "bass.gain" to "4.5",
            "bass.freq" to "70",
            "bass.harm" to "15",
            "bass.cut" to "0",
        ),
    ),
    EffectPreset(
        id = "bass_punchy",
        labelRes = R.string.nada_ep_bass_punchy,
        params = mapOf(
            "bass.gain" to "6",
            "bass.freq" to "110",
            "bass.harm" to "25",
            "bass.cut" to "0",
        ),
    ),
    EffectPreset(
        id = "bass_deep_club",
        labelRes = R.string.nada_ep_bass_deep_club,
        params = mapOf(
            "bass.gain" to "9",
            "bass.freq" to "95",
            "bass.harm" to "40",
            "bass.cut" to "0",
        ),
    ),
)

internal val TUBE_EFFECT_PRESETS: List<EffectPreset> = listOf(
    EffectPreset(
        id = "tube_clean_warmth",
        labelRes = R.string.nada_ep_tube_clean_warmth,
        params = mapOf(
            "tube.mode" to "0",
            "tube.drive" to "20",
        ),
    ),
    EffectPreset(
        id = "tube_triode_glow",
        labelRes = R.string.nada_ep_tube_triode_glow,
        params = mapOf(
            "tube.mode" to "0",
            "tube.drive" to "45",
        ),
    ),
    EffectPreset(
        id = "tube_vintage_drive",
        labelRes = R.string.nada_ep_tube_vintage_drive,
        params = mapOf(
            "tube.mode" to "1",
            "tube.drive" to "65",
        ),
    ),
    EffectPreset(
        id = "tube_tape_air",
        labelRes = R.string.nada_ep_tube_tape_air,
        params = mapOf(
            "tube.mode" to "0",
            "tube.drive" to "30",
        ),
    ),
)

internal val EXCITER_EFFECT_PRESETS: List<EffectPreset> = listOf(
    EffectPreset(
        id = "exc_crisp_air",
        labelRes = R.string.nada_ep_exc_crisp_air,
        params = mapOf(
            "exc.amount" to "20",
            "exc.freq" to "5000",
        ),
    ),
    EffectPreset(
        id = "exc_studio_sheen",
        labelRes = R.string.nada_ep_exc_studio_sheen,
        params = mapOf(
            "exc.amount" to "35",
            "exc.freq" to "3500",
        ),
    ),
    EffectPreset(
        id = "exc_bright_detail",
        labelRes = R.string.nada_ep_exc_bright_detail,
        params = mapOf(
            "exc.amount" to "55",
            "exc.freq" to "2500",
        ),
    ),
)

internal val MBC_EFFECT_PRESETS: List<EffectPreset> = listOf(
    EffectPreset(
        id = "mbc_gentle_glue",
        labelRes = R.string.nada_ep_mbc_gentle_glue,
        params = mapOf(
            "mbc.xlow" to "200",
            "mbc.xhigh" to "4000",
            "mbc.threshold" to "-22",
            "mbc.ratio" to "1.8",
            "mbc.attack" to "15",
            "mbc.release" to "180",
            "mbc.makeup" to "0",
            "mbc.auto_makeup" to "1",
            "mbc.adapt_rel" to "1",
        ),
    ),
    EffectPreset(
        id = "mbc_broadcast",
        labelRes = R.string.nada_ep_mbc_broadcast,
        params = mapOf(
            "mbc.xlow" to "220",
            "mbc.xhigh" to "3800",
            "mbc.threshold" to "-28",
            "mbc.ratio" to "3.5",
            "mbc.attack" to "5",
            "mbc.release" to "120",
            "mbc.makeup" to "2",
            "mbc.auto_makeup" to "1",
            "mbc.adapt_rel" to "1",
        ),
    ),
    EffectPreset(
        id = "mbc_tight_punch",
        labelRes = R.string.nada_ep_mbc_tight_punch,
        params = mapOf(
            "mbc.xlow" to "180",
            "mbc.xhigh" to "4500",
            "mbc.threshold" to "-24",
            "mbc.ratio" to "3",
            "mbc.attack" to "8",
            "mbc.release" to "90",
            "mbc.makeup" to "1",
            "mbc.auto_makeup" to "0",
            "mbc.adapt_rel" to "1",
        ),
    ),
    EffectPreset(
        id = "mbc_transparent",
        labelRes = R.string.nada_ep_mbc_transparent,
        params = mapOf(
            "mbc.xlow" to "200",
            "mbc.xhigh" to "4000",
            "mbc.threshold" to "-18",
            "mbc.ratio" to "1.5",
            "mbc.attack" to "25",
            "mbc.release" to "250",
            "mbc.makeup" to "0",
            "mbc.auto_makeup" to "0",
            "mbc.adapt_rel" to "1",
        ),
    ),
)

internal val COMP_EFFECT_PRESETS: List<EffectPreset> = listOf(
    EffectPreset(
        id = "comp_smooth_level",
        labelRes = R.string.nada_ep_comp_smooth_level,
        params = mapOf(
            "comp.threshold" to "-20",
            "comp.ratio" to "2",
            "comp.attack" to "20",
            "comp.release" to "220",
            "comp.makeup" to "0",
            "comp.auto_makeup" to "1",
            "comp.adapt_rel" to "1",
        ),
    ),
    EffectPreset(
        id = "comp_vocal_control",
        labelRes = R.string.nada_ep_comp_vocal_control,
        params = mapOf(
            "comp.threshold" to "-24",
            "comp.ratio" to "3",
            "comp.attack" to "10",
            "comp.release" to "140",
            "comp.makeup" to "1.5",
            "comp.auto_makeup" to "1",
            "comp.adapt_rel" to "1",
        ),
    ),
    EffectPreset(
        id = "comp_punchy_bus",
        labelRes = R.string.nada_ep_comp_punchy_bus,
        params = mapOf(
            "comp.threshold" to "-18",
            "comp.ratio" to "3.5",
            "comp.attack" to "30",
            "comp.release" to "100",
            "comp.makeup" to "1",
            "comp.auto_makeup" to "0",
            "comp.adapt_rel" to "1",
        ),
    ),
    EffectPreset(
        id = "comp_night_mode",
        labelRes = R.string.nada_ep_comp_night_mode,
        params = mapOf(
            "comp.threshold" to "-32",
            "comp.ratio" to "4.5",
            "comp.attack" to "8",
            "comp.release" to "180",
            "comp.makeup" to "6",
            "comp.auto_makeup" to "1",
            "comp.adapt_rel" to "1",
        ),
    ),
)

internal val XFEED_EFFECT_PRESETS: List<EffectPreset> = listOf(
    EffectPreset(
        id = "xfeed_studio_nearfield",
        labelRes = R.string.nada_ep_xfeed_studio_nearfield,
        params = mapOf(
            "xfeed.mode" to "0",
            "xfeed.level" to "4.5",
            "xfeed.freq" to "700",
        ),
    ),
    EffectPreset(
        id = "xfeed_mastering_room",
        labelRes = R.string.nada_ep_xfeed_mastering_room,
        params = mapOf(
            "xfeed.mode" to "0",
            "xfeed.level" to "6",
            "xfeed.freq" to "650",
        ),
    ),
    EffectPreset(
        id = "xfeed_cinema_externalize",
        labelRes = R.string.nada_ep_xfeed_cinema_externalize,
        params = mapOf(
            "xfeed.mode" to "1",
            "xfeed.level" to "7.5",
            "xfeed.freq" to "800",
        ),
    ),
    EffectPreset(
        id = "xfeed_wide_stage",
        labelRes = R.string.nada_ep_xfeed_wide_stage,
        params = mapOf(
            "xfeed.mode" to "1",
            "xfeed.level" to "5.5",
            "xfeed.freq" to "900",
        ),
    ),
)

internal val LOUD_EFFECT_PRESETS: List<EffectPreset> = listOf(
    EffectPreset(
        id = "loud_ref_14",
        labelRes = R.string.nada_ep_loud_ref_14,
        params = mapOf(
            "loud.target" to "-14",
            "loud.max" to "6",
            "loud.speed" to "3",
        ),
    ),
    EffectPreset(
        id = "loud_balanced_16",
        labelRes = R.string.nada_ep_loud_balanced_16,
        params = mapOf(
            "loud.target" to "-16",
            "loud.max" to "6",
            "loud.speed" to "3",
        ),
    ),
    EffectPreset(
        id = "loud_late_night",
        labelRes = R.string.nada_ep_loud_late_night,
        params = mapOf(
            "loud.target" to "-22",
            "loud.max" to "10",
            "loud.speed" to "1.5",
        ),
    ),
)

internal val LIMITER_EFFECT_PRESETS: List<EffectPreset> = listOf(
    EffectPreset(
        id = "lim_mastering",
        labelRes = R.string.nada_ep_lim_mastering,
        params = mapOf(
            "lim.ceiling" to "-1",
            "lim.release" to "80",
            "lim.adapt_rel" to "1",
        ),
    ),
    EffectPreset(
        id = "lim_safe",
        labelRes = R.string.nada_ep_lim_safe,
        params = mapOf(
            "lim.ceiling" to "-0.3",
            "lim.release" to "60",
            "lim.adapt_rel" to "0",
        ),
    ),
    EffectPreset(
        id = "lim_loud_adaptive",
        labelRes = R.string.nada_ep_lim_loud_adaptive,
        params = mapOf(
            "lim.ceiling" to "-0.5",
            "lim.release" to "50",
            "lim.adapt_rel" to "1",
        ),
    ),
)

internal fun effectPresetsFor(groupId: String): List<EffectPreset> = when (groupId) {
    "eq" -> EQ_EFFECT_PRESETS
    "bass" -> BASS_EFFECT_PRESETS
    "tube" -> TUBE_EFFECT_PRESETS
    "exc" -> EXCITER_EFFECT_PRESETS
    "mbc" -> MBC_EFFECT_PRESETS
    "comp" -> COMP_EFFECT_PRESETS
    "xfeed" -> XFEED_EFFECT_PRESETS
    "loud" -> LOUD_EFFECT_PRESETS
    "out" -> LIMITER_EFFECT_PRESETS
    else -> emptyList()
}

/**
 * Matches the current [state] against [presets] and returns the matching preset ID,
 * or [EFFECT_PRESET_CUSTOM] when user parameters diverge from all presets.
 */
internal fun matchEffectPreset(
    presets: List<EffectPreset>,
    state: Map<String, String>,
    defaults: Map<String, Float> = emptyMap(),
    supportedKeys: Set<String>? = null,
): String {
    for (preset in presets) {
        val entries = if (supportedKeys != null) {
            preset.params.entries.filter { it.key in supportedKeys }
        } else {
            preset.params.entries.toList()
        }
        if (entries.isEmpty()) continue
        val matches = entries.all { (key, expected) ->
            val actual = state[key]
            val expectedNum = expected.toFloatOrNull()
            if (expectedNum != null) {
                val actualNum = actual?.toFloatOrNull() ?: defaults[key]
                actualNum != null && abs(actualNum - expectedNum) < 1e-3f
            } else if (key == "eq.bands" && expected == EQ_FLAT_SPEC && actual.isNullOrEmpty()) {
                true
            } else {
                actual == expected
            }
        }
        if (matches) return preset.id
    }
    return EFFECT_PRESET_CUSTOM
}
