/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.yasvara.laras.data.theme

import android.content.ContentResolver
import android.provider.Settings
import org.json.JSONException
import org.json.JSONObject

/**
 * Clean hot-reload reader/writer for `Settings.Secure.yasvara_theme` v3 nested JSON sections
 * (`qs`, `blur`, `powerMenu`, `volumeDialog`, `statusBarPro`, `transitions`, `sounds`, `udfps`,
 * `liveboot`, `fonts`, `emoji`) and `Settings.Secure.icon_blacklist`.
 *
 * Every mutation writes atomically to `Settings.Secure` so SystemUI, RenderEngine, and Laras
 * react immediately (< 16 ms) with zero SystemUI restart.
 */
object YasThemeJson {
    const val KEY_THEME = "yasvara_theme"
    const val KEY_ICON_BLACKLIST = "icon_blacklist"
    const val SECTION_QS = "qs"
    const val KEY_QS_LAYOUTS = "layouts"

    private val DEFAULT_HIDDEN_SLOTS = setOf("rotate", "headset")

    @Volatile private var fallbackThemeRaw: String? = null
    @Volatile private var fallbackIconBlacklist: String? = null

    private fun readSecure(resolver: ContentResolver, key: String, fallback: String?): String? =
        fallback ?: runCatching { Settings.Secure.getString(resolver, key) }.getOrNull()

    private fun copyJsonObject(source: JSONObject): JSONObject =
        try {
            JSONObject(source.toString())
        } catch (_: JSONException) {
            JSONObject()
        }

    private fun normalizeQsStyle(style: String): String =
        when (style.trim().lowercase()) {
            "cos", "coloros" -> "coloros"
            "hyperos", "hyperos4" -> "hyperos4"
            "ios", "ios27" -> "ios27"
            "stock", "aosp" -> "aosp"
            else -> style.trim().lowercase()
        }

    fun readRoot(raw: String?): JSONObject =
        if (raw.isNullOrBlank()) {
            JSONObject()
        } else {
            try {
                JSONObject(raw)
            } catch (_: JSONException) {
                JSONObject()
            }
        }

    fun readSection(raw: String?, section: String): JSONObject =
        readRoot(raw).optJSONObject(section) ?: JSONObject()

    /**
     * Preserves `qs.layouts` (per-style dynamic QS layouts with `scrollMode`, `columns`, and
     * `items`) verbatim from [sourceRoot] onto [targetRoot] whenever [targetRoot] omits `qs.layouts`
     * or omits individual style entries that already existed in [sourceRoot].
     */
    fun preserveQsLayouts(targetRoot: JSONObject, sourceRoot: JSONObject): JSONObject {
        val sourceLayouts = sourceRoot.optJSONObject(SECTION_QS)?.optJSONObject(KEY_QS_LAYOUTS)
            ?: return targetRoot
        val targetQs = targetRoot.optJSONObject(SECTION_QS)
            ?: JSONObject().also { targetRoot.put(SECTION_QS, it) }
        val targetLayouts = targetQs.optJSONObject(KEY_QS_LAYOUTS)
        if (targetLayouts == null) {
            targetQs.put(KEY_QS_LAYOUTS, copyJsonObject(sourceLayouts))
        } else {
            val keys = sourceLayouts.keys()
            while (keys.hasNext()) {
                val styleKey = keys.next()
                if (!targetLayouts.has(styleKey)) {
                    sourceLayouts.optJSONObject(styleKey)?.let { existing ->
                        targetLayouts.put(styleKey, copyJsonObject(existing))
                    }
                }
            }
        }
        return targetRoot
    }

    /** String overload of [preserveQsLayouts] for theme commits and merges. */
    fun preserveQsLayouts(targetRaw: String?, sourceRaw: String?): String {
        val targetRoot = readRoot(targetRaw)
        val sourceRoot = readRoot(sourceRaw)
        return preserveQsLayouts(targetRoot, sourceRoot).toString()
    }

    /** Returns a defensive copy of `qs.layouts` from [raw], or `null` when absent. */
    fun readQsLayouts(raw: String?): JSONObject? =
        readRoot(raw)
            .optJSONObject(SECTION_QS)
            ?.optJSONObject(KEY_QS_LAYOUTS)
            ?.let(::copyJsonObject)

    /** Returns a defensive copy of `qs.layouts.<style>` from [raw], or `null` when absent. */
    fun readQsLayout(raw: String?, style: String): JSONObject? {
        val key = normalizeQsStyle(style)
        if (key.isEmpty()) return null
        return readRoot(raw)
            .optJSONObject(SECTION_QS)
            ?.optJSONObject(KEY_QS_LAYOUTS)
            ?.optJSONObject(key)
            ?.let(::copyJsonObject)
    }

    /** Reads `qs.layouts.<style>` directly from `Settings.Secure.yasvara_theme`. */
    fun readQsLayout(resolver: ContentResolver, style: String): JSONObject? =
        readQsLayout(readSecure(resolver, KEY_THEME, fallbackThemeRaw), style)

    /**
     * Atomically writes [layout] into `qs.layouts.<style>` while preserving all other `qs` fields
     * (`style`, `wordlessTiles`, `columnsPortrait`, `cards`, etc.) and other styles' layouts.
     */
    @Synchronized
    fun writeQsLayout(
        resolver: ContentResolver,
        style: String,
        layout: JSONObject,
    ): String {
        val key = normalizeQsStyle(style)
        require(key.isNotEmpty()) { "QS layout style must not be blank" }
        return mutateRootInternal(resolver, preserveLayouts = false) { root ->
            val qs = root.optJSONObject(SECTION_QS) ?: JSONObject()
            val layouts = qs.optJSONObject(KEY_QS_LAYOUTS) ?: JSONObject()
            layouts.put(key, copyJsonObject(layout))
            qs.put(KEY_QS_LAYOUTS, layouts)
            root.put(SECTION_QS, qs)
        }
    }

    /**
     * Atomically removes `qs.layouts.<style>` (falling back to SystemUI's default layout for that
     * style) without altering any other `qs` fields or other styles' saved layouts.
     */
    @Synchronized
    fun resetQsLayout(
        resolver: ContentResolver,
        style: String,
    ): String {
        val key = normalizeQsStyle(style)
        if (key.isEmpty()) {
            return readRoot(readSecure(resolver, KEY_THEME, fallbackThemeRaw)).toString()
        }
        return mutateRootInternal(resolver, preserveLayouts = false) { root ->
            val qs = root.optJSONObject(SECTION_QS) ?: return@mutateRootInternal
            val layouts = qs.optJSONObject(KEY_QS_LAYOUTS) ?: return@mutateRootInternal
            layouts.remove(key)
            if (layouts.length() == 0) {
                qs.remove(KEY_QS_LAYOUTS)
            } else {
                qs.put(KEY_QS_LAYOUTS, layouts)
            }
            root.put(SECTION_QS, qs)
        }
    }

    /**
     * Atomically mutates the root `yasvara_theme` JSON object in one single Settings write,
     * preserving any existing `qs.layouts` entries verbatim.
     */
    @Synchronized
    fun mutateRoot(
        resolver: ContentResolver,
        block: (JSONObject) -> Unit,
    ): String = mutateRootInternal(resolver, preserveLayouts = true, block = block)

    /**
     * Atomically applies a complete theme suite (`qs`, `lockscreen`, `powerMenu`, `volumeDialog`,
     * `blur.surface`, `statusIcons`, and optionally `status_bar_battery_style`) and returns the
     * previous raw JSON string for instant Undo.
     */
    @Synchronized
    fun applyThemeSuite(
        resolver: ContentResolver,
        qsStyle: String,
        lockscreenStyle: String,
        powerMenuStyle: String,
        volumeDialogStyle: String,
        blurSurfaceId: Int,
        lockscreenClockGlass: Boolean? = null,
        lockscreenAdaptiveStretch: Boolean? = null,
        lockscreenHomeIndicator: Boolean? = null,
        statusIcons: String? = null,
        batteryStyle: Int? = null,
    ): String {
        val previousRaw = readSecure(resolver, KEY_THEME, fallbackThemeRaw) ?: ""
        mutateRootInternal(resolver, preserveLayouts = true) { root ->
            val qs = root.optJSONObject(SECTION_QS) ?: JSONObject()
            qs.put("style", normalizeQsStyle(qsStyle))
            root.put(SECTION_QS, qs)

            val lockscreen = root.optJSONObject("lockscreen") ?: JSONObject()
            lockscreen.put("style", lockscreenStyle)
            lockscreenClockGlass?.let { lockscreen.put("clockGlass", it) }
            lockscreenAdaptiveStretch?.let { lockscreen.put("adaptiveStretch", it) }
            lockscreenHomeIndicator?.let { lockscreen.put("homeIndicator", it) }
            root.put("lockscreen", lockscreen)

            val power = root.optJSONObject("powerMenu") ?: JSONObject()
            power.put("style", powerMenuStyle)
            root.put("powerMenu", power)

            val vol = root.optJSONObject("volumeDialog") ?: JSONObject()
            vol.put("style", volumeDialogStyle)
            root.put("volumeDialog", vol)

            val blur = root.optJSONObject("blur") ?: JSONObject()
            blur.put("surface", blurSurfaceId)
            root.put("blur", blur)

            statusIcons?.let { root.put("statusIcons", it) }
        }
        batteryStyle?.let { writeBatteryStyle(resolver, it) }
        return previousRaw
    }

    fun readBatteryStyle(resolver: ContentResolver): Int =
        runCatching {
            Settings.System.getInt(
                resolver,
                com.android.internal.yasvara.YasvaraSettings.System.STATUS_BAR_BATTERY_STYLE,
                0,
            )
        }.getOrDefault(0)

    fun writeBatteryStyle(resolver: ContentResolver, style: Int): Boolean =
        runCatching {
            Settings.System.putInt(
                resolver,
                com.android.internal.yasvara.YasvaraSettings.System.STATUS_BAR_BATTERY_STYLE,
                style,
            )
        }.isSuccess

    /** Restores a previously snapshotted raw `yasvara_theme` JSON string atomically. */
    @Synchronized
    fun restoreRawTheme(resolver: ContentResolver, raw: String): Boolean {
        val encoded = if (raw.isBlank()) "{}" else raw
        val ok = runCatching { Settings.Secure.putString(resolver, KEY_THEME, encoded) }.isSuccess
        fallbackThemeRaw = if (ok) null else encoded
        return ok
    }

    @Synchronized
    fun mutateSection(
        resolver: ContentResolver,
        section: String,
        block: (JSONObject) -> Unit,
    ): String =
        mutateRootInternal(resolver, preserveLayouts = true) { root ->
            val obj = root.optJSONObject(section) ?: JSONObject()
            block(obj)
            root.put(section, obj)
        }

    fun mutateNested(
        resolver: ContentResolver,
        section: String,
        subSection: String,
        block: (JSONObject) -> Unit,
    ): String {
        return mutateSection(resolver, section) { obj ->
            val sub = obj.optJSONObject(subSection) ?: JSONObject()
            block(sub)
            obj.put(subSection, sub)
        }
    }

    private fun mutateRootInternal(
        resolver: ContentResolver,
        preserveLayouts: Boolean,
        block: (JSONObject) -> Unit,
    ): String {
        val currentRaw = readSecure(resolver, KEY_THEME, fallbackThemeRaw)
        val root = readRoot(currentRaw)
        val snapshotBefore =
            if (preserveLayouts) {
                root.optJSONObject(SECTION_QS)?.optJSONObject(KEY_QS_LAYOUTS)?.let(::copyJsonObject)
            } else {
                null
            }
        block(root)
        if (snapshotBefore != null) {
            val qs = root.optJSONObject(SECTION_QS) ?: JSONObject().also { root.put(SECTION_QS, it) }
            val currentLayouts = qs.optJSONObject(KEY_QS_LAYOUTS)
            if (currentLayouts == null) {
                qs.put(KEY_QS_LAYOUTS, snapshotBefore)
            } else {
                val keys = snapshotBefore.keys()
                while (keys.hasNext()) {
                    val styleKey = keys.next()
                    if (!currentLayouts.has(styleKey)) {
                        snapshotBefore.optJSONObject(styleKey)?.let { existing ->
                            currentLayouts.put(styleKey, existing)
                        }
                    }
                }
            }
        }
        val encoded = root.toString()
        val ok = runCatching { Settings.Secure.putString(resolver, KEY_THEME, encoded) }.isSuccess
        fallbackThemeRaw = if (ok) null else encoded
        return encoded
    }

    fun readHiddenSlots(resolver: ContentResolver): Set<String> {
        val raw = readSecure(resolver, KEY_ICON_BLACKLIST, fallbackIconBlacklist)
        if (raw == null) return DEFAULT_HIDDEN_SLOTS
        if (raw.isBlank()) return emptySet()
        return raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    }

    fun toggleHiddenSlot(resolver: ContentResolver, slot: String, hidden: Boolean): Set<String> {
        val next = readHiddenSlots(resolver).toMutableSet()
        if (hidden) next.add(slot) else next.remove(slot)
        val encoded = next.sorted().joinToString(",")
        val ok = runCatching { Settings.Secure.putString(resolver, KEY_ICON_BLACKLIST, encoded) }.isSuccess
        fallbackIconBlacklist = if (ok) null else encoded
        return next
    }
}
