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

    @Volatile private var fallbackThemeRaw: String? = null
    @Volatile private var fallbackIconBlacklist: String? = null

    private fun readSecure(resolver: ContentResolver, key: String, fallback: String?): String? =
        fallback ?: runCatching { Settings.Secure.getString(resolver, key) }.getOrNull()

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

    /** Atomically mutates the root `yasvara_theme` JSON object in one single Settings write. */
    fun mutateRoot(
        resolver: ContentResolver,
        block: (JSONObject) -> Unit,
    ): String {
        val currentRaw = readSecure(resolver, KEY_THEME, fallbackThemeRaw)
        val root = readRoot(currentRaw)
        block(root)
        val encoded = root.toString()
        val ok = runCatching { Settings.Secure.putString(resolver, KEY_THEME, encoded) }.isSuccess
        fallbackThemeRaw = if (ok) null else encoded
        return encoded
    }

    fun mutateSection(
        resolver: ContentResolver,
        section: String,
        block: (JSONObject) -> Unit,
    ): String {
        val currentRaw = readSecure(resolver, KEY_THEME, fallbackThemeRaw)
        val root = readRoot(currentRaw)
        val obj = root.optJSONObject(section) ?: JSONObject()
        block(obj)
        root.put(section, obj)
        val encoded = root.toString()
        val ok = runCatching { Settings.Secure.putString(resolver, KEY_THEME, encoded) }.isSuccess
        fallbackThemeRaw = if (ok) null else encoded
        return encoded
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

    fun readHiddenSlots(resolver: ContentResolver): Set<String> {
        val raw = readSecure(resolver, KEY_ICON_BLACKLIST, fallbackIconBlacklist).orEmpty()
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
