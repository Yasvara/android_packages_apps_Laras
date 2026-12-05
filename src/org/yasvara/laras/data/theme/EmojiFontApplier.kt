/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.yasvara.laras.data.theme

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.fonts.FontFamilyUpdateRequest
import android.graphics.fonts.FontFileUpdateRequest
import android.graphics.fonts.FontManager
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.Settings
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream
import org.yasvara.theme.YasThemeCoreJni

/**
 * Real system-wide Font & Color Emoji installer + online pack downloader + Minikin/HarfBuzz
 * glyph coverage checker.
 *
 * Uses Rust `libyasvara_theme_jni` (`sfnt.rs`) off-main to validate SFNT structure and re-stamp
 * `head.fontRevision` so Android's [FontManager] accepts live updates without reboot.
 */
object EmojiFontApplier {

    data class InstallOutcome(
        val ok: Boolean,
        val path: String?,
        val message: String,
    )

    data class GlyphCoverage(
        val total: Int,
        val missing: Set<String>,
    ) {
        val percent: Int
            get() = if (total == 0) 100 else (((total - missing.size) * 100) / total)
    }

    data class EmojiPackCatalogEntry(
        val id: String,
        val label: String,
        val version: String,
        val urls: List<String>,
    )

    /** Latest Unicode 17/18 Android CBDT/COLRv1 Emoji Packs (1-tap download & live apply). */
    val ONLINE_EMOJI_CATALOG: List<EmojiPackCatalogEntry> =
        listOf(
            EmojiPackCatalogEntry("noto", "Noto", "Built-in", emptyList()),
            EmojiPackCatalogEntry(
                id = "ios",
                label = "iOS 26.4",
                version = "U18",
                urls =
                    listOf(
                        "https://github.com/mistu01/MFFMEmoji/releases/download/mffmemoji-29082026-9b9c993/iOS_26.4_u17-u18.0-551032511-9b9c993.zip",
                        "https://github.com/samuelngs/apple-emoji-ttf/releases/download/macos-26-20260722-484daf4e/AppleColorEmoji-Linux.ttf",
                    ),
            ),
            EmojiPackCatalogEntry(
                id = "samsung",
                label = "OneUI 8.5",
                version = "U17",
                urls =
                    listOf(
                        "https://github.com/mistu01/MFFMEmoji/releases/download/mffmemoji-02082026-a7600e7/OneUI-8.5-1336197665-a7600e7.zip",
                    ),
            ),
            EmojiPackCatalogEntry(
                id = "whatsapp",
                label = "WhatsApp",
                version = "2.26",
                urls =
                    listOf(
                        "https://github.com/mistu01/MFFMEmoji/releases/download/mffmemoji-02082026-a7600e7/WhatsApp-2.26.8.72-841604186-a7600e7.zip",
                    ),
            ),
            EmojiPackCatalogEntry(
                id = "fluent",
                label = "Fluent 3D",
                version = "26H2",
                urls =
                    listOf(
                        "https://github.com/mistu01/MFFMEmoji/releases/download/mffmemoji-29082026-9b9c993/Microsoft3DFluent26H2_u17-u18.0-527813042-9b9c993.zip",
                    ),
            ),
            EmojiPackCatalogEntry(
                id = "twemoji",
                label = "Twemoji",
                version = "17.0",
                urls =
                    listOf(
                        "https://github.com/mistu01/MFFMEmoji/releases/download/mffmemoji-02082026-a7600e7/Twemoji-17.0.3-COLRv1-383604612-a7600e7.zip",
                    ),
            ),
            EmojiPackCatalogEntry(
                id = "openmoji",
                label = "OpenMoji",
                version = "17.0",
                urls =
                    listOf(
                        "https://github.com/mistu01/MFFMEmoji/releases/download/mffmemoji-02082026-a7600e7/Openmoji-17.0-COLRv1-145516500-a7600e7.zip",
                    ),
            ),
            EmojiPackCatalogEntry(
                id = "noto3d",
                label = "Noto 3D",
                version = "U18",
                urls =
                    listOf(
                        "https://github.com/mistu01/MFFMEmoji/releases/download/mffmemoji-04092026-59805d6/NotoColor3D-U18B-1421254164-59805d6.zip",
                    ),
            ),
            EmojiPackCatalogEntry(
                id = "joypixels",
                label = "JoyPixels",
                version = "11",
                urls =
                    listOf(
                        "https://github.com/mistu01/MFFMEmoji/releases/download/mffmemoji-04092026-59805d6/joypixels11stock-android-1453496007-59805d6.zip",
                    ),
            ),
        )

    val EMOJI_PACK_SLOTS = ONLINE_EMOJI_CATALOG.map { it.id to it.label }

    fun installedPackFile(context: Context, packId: String, isEmoji: Boolean): File? {
        val sub = if (isEmoji) "emoji" else "fonts"
        val f = File(File(context.filesDir, sub), "$packId.ttf")
        return f.takeIf { it.exists() && it.canRead() && it.length() > 1024L }
    }

    fun loadTypeface(context: Context, packId: String, customPath: String, isEmoji: Boolean): Typeface {
        val explicit = customPath.takeIf { it.isNotBlank() }?.let(::File)
        val candidate =
            when {
                explicit != null && explicit.exists() && explicit.canRead() -> explicit
                packId != "noto" && packId != "aosp" -> installedPackFile(context, packId, isEmoji)
                else -> null
            }
        if (candidate != null) {
            runCatching { Typeface.createFromFile(candidate) }.getOrNull()?.let { return it }
        }
        return Typeface.DEFAULT
    }

    fun checkCoverage(typeface: Typeface, chars: List<String>): GlyphCoverage {
        val paint = Paint().apply { this.typeface = typeface }
        val missing = LinkedHashSet<String>()
        for (ch in chars) {
            if (!paint.hasGlyph(ch)) missing.add(ch)
        }
        return GlyphCoverage(total = chars.size, missing = missing)
    }

    fun readFontScale(context: Context): Float =
        runCatching {
            Settings.System.getFloat(context.contentResolver, Settings.System.FONT_SCALE, 1.0f)
        }.getOrDefault(1.0f).coerceIn(0.85f, 1.50f)

    fun writeFontScale(context: Context, scale: Float) {
        runCatching {
            Settings.System.putFloat(
                context.contentResolver,
                Settings.System.FONT_SCALE,
                scale.coerceIn(0.85f, 1.50f),
            )
        }
    }

    /** Downloads an official latest Emoji Pack (.zip or .ttf) from GitHub, extracts TTF, verifies & applies. */
    fun downloadAndApplyEmojiPack(
        context: Context,
        entry: EmojiPackCatalogEntry,
        onProgress: (Int) -> Unit,
    ): InstallOutcome {
        if (entry.urls.isEmpty()) {
            YasThemeJson.mutateSection(context.contentResolver, "emoji") {
                it.put("pack", "noto")
                it.remove("customPath")
            }
            val cleared = trySystemFontManagerReset(context)
            return InstallOutcome(true, null, "Restored built-in Noto Emoji$cleared")
        }

        var lastError = "Network unavailable"
        for (urlStr in entry.urls) {
            try {
                val raw = downloadBytesFollowingRedirects(urlStr, onProgress)
                val ttfBytes =
                    if (raw.size >= 4 && raw[0] == 0x50.toByte() && raw[1] == 0x4B.toByte()) {
                        extractLargestTtfFromZip(raw)
                            ?: return InstallOutcome(false, null, "No .ttf found inside ${entry.label} archive")
                    } else {
                        raw
                    }
                return installValidatedBytes(context, ttfBytes, entry.id, isEmoji = true)
            } catch (t: Throwable) {
                lastError = t.message ?: t.javaClass.simpleName
            }
        }
        return InstallOutcome(false, null, "Download failed (${entry.label}): $lastError")
    }

    fun importAndApply(
        context: Context,
        uri: Uri,
        packId: String,
        isEmoji: Boolean,
    ): InstallOutcome {
        val rawBytes =
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return InstallOutcome(false, null, "Cannot read selected file")
        val fontBytes =
            if (rawBytes.size >= 4 && rawBytes[0] == 0x50.toByte() && rawBytes[1] == 0x4B.toByte()) {
                extractLargestTtfFromZip(rawBytes)
                    ?: return InstallOutcome(false, null, "No .ttf/.otf found inside ZIP")
            } else {
                rawBytes
            }
        return installValidatedBytes(context, fontBytes, packId, isEmoji)
    }

    /** Re-applies an already-installed local pack both to theme JSON and system-wide FontManager. */
    fun applyInstalledPack(
        context: Context,
        packId: String,
        file: File,
        isEmoji: Boolean,
    ): InstallOutcome {
        return try {
            val raw = file.readBytes()
            installValidatedBytes(context, raw, packId, isEmoji)
        } catch (t: Throwable) {
            InstallOutcome(false, null, "Apply failed: ${t.message ?: t.javaClass.simpleName}")
        }
    }

    /** Resets system emoji/font pack back to built-in default via FontManager + theme JSON. */
    fun resetToSystemDefault(context: Context, isEmoji: Boolean): InstallOutcome {
        val section = if (isEmoji) "emoji" else "fonts"
        val defPack = if (isEmoji) "noto" else "aosp"
        YasThemeJson.mutateSection(context.contentResolver, section) {
            it.put("pack", defPack)
            it.remove("customPath")
            it.put("revision", System.currentTimeMillis())
        }
        val note = trySystemFontManagerReset(context)
        val label = if (isEmoji) "built-in Noto Emoji" else "default system font"
        return InstallOutcome(true, null, "Restored $label$note")
    }

    private fun installValidatedBytes(
        context: Context,
        rawBytes: ByteArray,
        packId: String,
        isEmoji: Boolean,
    ): InstallOutcome {
        val finalBytes =
            if (YasThemeCoreJni.isAvailable) {
                val score = YasThemeCoreJni.nativeValidateFont(rawBytes, isEmoji)
                if (score <= 0) {
                    val reason =
                        when (score) {
                            -10 -> "Font too large (${rawBytes.size / (1024 * 1024)} MB)"
                            -11 -> "Corrupt or truncated SFNT font file"
                            -12 -> "Missing required OpenType tables"
                            -13 -> "Invalid Color Emoji font (missing COLR/CBDT/sbix)"
                            -14 ->
                                if (isEmoji) "Emoji font has too few Unicode emoji glyphs"
                                else "Font missing Basic Latin A-Z glyphs"
                            else ->
                                if (isEmoji) "Emoji font validation failed (code $score)"
                                else "OpenType font validation failed (code $score)"
                        }
                    return InstallOutcome(false, null, reason)
                }
                if (isEmoji) {
                    // Fixed 16.16 major revision >= 3.0 and monotonically increasing on every apply
                    // so Android UpdatableFontDir always accepts over preinstalled Noto (2.051)
                    // and across any pack switch (iOS -> OneUI -> WhatsApp -> Twemoji).
                    val monotonicMajor = 3L + ((System.currentTimeMillis() / 1000L) % 60_000L)
                    val revFixed = monotonicMajor shl 16
                    YasThemeCoreJni.nativeRestampEmojiRevision(rawBytes, revFixed) ?: rawBytes
                } else {
                    rawBytes
                }
            } else {
                rawBytes
            }

        val dir = File(context.filesDir, if (isEmoji) "emoji" else "fonts").apply { mkdirs() }
        val outFile = File(dir, "$packId.ttf")
        outFile.writeBytes(finalBytes)

        if (runCatching { Typeface.createFromFile(outFile) }.getOrNull() == null) {
            outFile.delete()
            return InstallOutcome(false, null, "Android Typeface decoder rejected font")
        }

        val section = if (isEmoji) "emoji" else "fonts"
        YasThemeJson.mutateSection(context.contentResolver, section) {
            it.put("pack", packId)
            it.put("customPath", outFile.absolutePath)
            it.put("revision", System.currentTimeMillis())
        }

        val fmNote = trySystemFontManagerUpdate(context, outFile, isEmoji)
        val mb = finalBytes.size / (1024f * 1024f)
        val sizeStr = if (mb >= 1f) "${"%.1f".format(mb)} MB" else "${(finalBytes.size / 1024).coerceAtLeast(1)} KB"
        return InstallOutcome(
            ok = true,
            path = outFile.absolutePath,
            message = "Applied $packId ($sizeStr)$fmNote",
        )
    }

    private fun downloadBytesFollowingRedirects(urlStr: String, onProgress: (Int) -> Unit): ByteArray {
        var currentUrl = urlStr
        var redirects = 0
        while (redirects < 6) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 15_000
                readTimeout = 45_000
                setRequestProperty("User-Agent", "Yasvara-Laras/17.0")
            }
            val code = conn.responseCode
            if (code in 300..399) {
                val loc = conn.getHeaderField("Location") ?: error("Redirect without Location")
                conn.disconnect()
                currentUrl = URL(URL(currentUrl), loc).toString()
                redirects++
                continue
            }
            if (code !in 200..299) {
                conn.disconnect()
                error("HTTP $code")
            }
            val total = conn.contentLengthLong
            val out = ByteArrayOutputStream()
            conn.inputStream.use { input ->
                val buf = ByteArray(32 * 1024)
                var downloaded = 0L
                var lastPct = -1
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    out.write(buf, 0, n)
                    downloaded += n
                    if (total > 0L) {
                        val pct = ((downloaded * 100L) / total).toInt().coerceIn(0, 100)
                        if (pct != lastPct) {
                            lastPct = pct
                            onProgress(pct)
                        }
                    }
                }
            }
            conn.disconnect()
            onProgress(100)
            return out.toByteArray()
        }
        error("Too many redirects")
    }

    private fun extractLargestTtfFromZip(zipBytes: ByteArray): ByteArray? {
        var bestBytes: ByteArray? = null
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                val name = entry.name.lowercase()
                if (!entry.isDirectory && (name.endsWith(".ttf") || name.endsWith(".otf"))) {
                    val data = zis.readBytes()
                    if (bestBytes == null || data.size > bestBytes!!.size) {
                        bestBytes = data
                    }
                }
                zis.closeEntry()
            }
        }
        return bestBytes
    }

    private val YASVARA_EMOJI_MARKER = "YASVARA_EMOJI_REPLACE".toByteArray(Charsets.US_ASCII)
    private val YASVARA_FONT_MARKER = "YASVARA_FONT_REPLACE".toByteArray(Charsets.US_ASCII)

    private fun trySystemFontManagerUpdate(context: Context, fontFile: File, isEmoji: Boolean): String {
        return try {
            val fm = context.getSystemService(FontManager::class.java) ?: return ""
            val cfg = fm.fontConfig
            val pfd = ParcelFileDescriptor.open(fontFile, ParcelFileDescriptor.MODE_READ_ONLY)
            try {
                val marker = if (isEmoji) YASVARA_EMOJI_MARKER else YASVARA_FONT_MARKER
                val req =
                    FontFamilyUpdateRequest.Builder()
                        .addFontFileUpdateRequest(FontFileUpdateRequest(pfd, marker))
                        .build()
                val res = fm.updateFontFamily(req, cfg.configVersion)
                if (res == FontManager.RESULT_SUCCESS) " · system-wide" else " (FM:$res)"
            } finally {
                pfd.close()
            }
        } catch (t: Throwable) {
            " (${t.javaClass.simpleName})"
        }
    }

    private fun trySystemFontManagerReset(context: Context): String {
        return try {
            val fm = context.getSystemService(FontManager::class.java) ?: return ""
            val cfg = fm.fontConfig
            val family =
                FontFamilyUpdateRequest.FontFamily.Builder(
                    "__yasvara_reset_fonts__",
                    listOf(
                        FontFamilyUpdateRequest.Font.Builder(
                            "NotoColorEmoji",
                            android.graphics.fonts.FontStyle(),
                        ).build()
                    ),
                ).build()
            val req = FontFamilyUpdateRequest.Builder().addFontFamily(family).build()
            val res = fm.updateFontFamily(req, cfg.configVersion)
            if (res == FontManager.RESULT_SUCCESS) " · system-wide" else ""
        } catch (_: Throwable) {
            ""
        }
    }
}
