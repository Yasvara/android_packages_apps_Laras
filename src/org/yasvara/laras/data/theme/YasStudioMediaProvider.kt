/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.yasvara.laras.data.theme

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.os.UserManager
import java.io.File
import java.io.FileNotFoundException
import kotlin.math.max

/**
 * Serves Laras's custom AOD wallpaper and multi-photo Lock Screen / AOD stickers cleanly across
 * process boundaries to SystemUI (`KeyguardPreviewRenderer` & `KeyguardRootView`), including
 * during Direct Boot before the first unlock after a reboot (via device-encrypted storage).
 * Guarded in `AndroidManifest.xml` by `android.permission.STATUS_BAR_SERVICE`.
 */
class YasStudioMediaProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r") throw SecurityException("Read-only provider")
        val ctx = context ?: throw FileNotFoundException("No context")
        val segments = uri.pathSegments
        if (segments.size != 2) throw FileNotFoundException("Invalid media path: $uri")
        val folder = segments[0]
        val name = segments[1]
        if (folder !in ALLOWED_FOLDERS || !SAFE_FILENAME.matches(name)) {
            throw SecurityException("Disallowed media path: $uri")
        }
        val deBase = File(storageRoot(ctx), folder).canonicalFile
        val deTarget = File(deBase, name).canonicalFile
        if (deTarget.path.startsWith(deBase.path + File.separator) && deTarget.isFile) {
            return ParcelFileDescriptor.open(deTarget, ParcelFileDescriptor.MODE_READ_ONLY)
        }
        // Fallback to legacy CE storage when unlocked, and auto-promote into DE storage for Direct Boot.
        val unlocked = ctx.getSystemService(UserManager::class.java)?.isUserUnlocked ?: true
        if (unlocked) {
            val ceBase = File(ctx.filesDir, folder).canonicalFile
            val ceTarget = File(ceBase, name).canonicalFile
            if (ceTarget.path.startsWith(ceBase.path + File.separator) && ceTarget.isFile) {
                runCatching {
                    deBase.mkdirs()
                    ceTarget.copyTo(deTarget, overwrite = true)
                }
                val resolved = if (deTarget.isFile) deTarget else ceTarget
                return ParcelFileDescriptor.open(resolved, ParcelFileDescriptor.MODE_READ_ONLY)
            }
        }
        throw FileNotFoundException("Media not found: $uri")
    }

    override fun getType(uri: Uri): String {
        val last = uri.lastPathSegment.orEmpty().lowercase()
        return when {
            last.endsWith(".png") -> "image/png"
            last.endsWith(".ogg") -> "audio/ogg"
            last.endsWith(".wav") -> "audio/wav"
            else -> "image/jpeg"
        }
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0

    companion object {
        const val AUTHORITY = "org.yasvara.laras.media"
        private val ALLOWED_FOLDERS = setOf("aod", "stickers", "sounds")
        private val SAFE_FILENAME = Regex("^[a-zA-Z0-9._-]{1,80}$")

        fun aodWallpaperUri(fileName: String = "aod_wallpaper.jpg", version: Long = System.currentTimeMillis()): String =
            "content://$AUTHORITY/aod/$fileName?v=$version"

        fun stickerUri(id: String, version: Long = System.currentTimeMillis()): String =
            "content://$AUTHORITY/stickers/$id.png?v=$version"

        fun soundUri(fileName: String = "custom_wake.ogg", version: Long = System.currentTimeMillis()): String =
            "content://$AUTHORITY/sounds/$fileName?v=$version"

        /**
         * Stores validated custom wake/lock audio bytes in device-encrypted storage and returns
         * a SystemUI-readable `content://org.yasvara.laras.media/sounds/...` URI.
         */
        fun saveSound(context: Context, bytes: ByteArray, fileName: String = "custom_wake.ogg"): String? {
            if (!SAFE_FILENAME.matches(fileName)) return null
            return runCatching {
                val dir = File(storageRoot(context), "sounds").apply { mkdirs() }
                File(dir, fileName).writeBytes(bytes)
                soundUri(fileName, System.currentTimeMillis())
            }.getOrNull()
        }

        fun deleteSoundFile(context: Context, fileName: String = "custom_wake.ogg") {
            if (!SAFE_FILENAME.matches(fileName)) return
            runCatching { File(File(storageRoot(context), "sounds"), fileName).delete() }
            runCatching { File(File(context.filesDir, "sounds"), fileName).delete() }
        }

        private fun storageRoot(context: Context): File =
            context.createDeviceProtectedStorageContext().filesDir

        /** Ensures a legacy CE AOD wallpaper file is mirrored to DE storage for Direct Boot. */
        fun ensureAodWallpaperInDeviceStorage(context: Context, fileName: String = "aod_wallpaper.jpg") {
            if (!SAFE_FILENAME.matches(fileName)) return
            runCatching {
                val deDir = File(storageRoot(context), "aod").apply { mkdirs() }
                val deFile = File(deDir, fileName)
                if (!deFile.isFile) {
                    val ceFile = File(File(context.filesDir, "aod"), fileName)
                    if (ceFile.isFile) ceFile.copyTo(deFile, overwrite = true)
                }
            }
        }

        /**
         * Copies & downscales a picked photo for custom AOD backdrop into device-encrypted storage
         * and returns a SystemUI-readable `content://org.yasvara.laras.media/aod/...` URI.
         */
        fun saveAodWallpaper(context: Context, sourceUri: Uri): String? =
            runCatching {
                val bmp = decodeSampled(context, sourceUri, maxDim = 2160) ?: return@runCatching null
                val dir = File(storageRoot(context), "aod").apply { mkdirs() }
                val out = File(dir, "aod_wallpaper.jpg")
                out.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                bmp.recycle()
                aodWallpaperUri("aod_wallpaper.jpg", System.currentTimeMillis())
            }.getOrNull()

        /**
         * Decodes & downscales a picked photo/PNG sticker (preserving alpha transparency!) into
         * DE `<filesDir>/stickers/<id>.png` and returns `(stickerId, contentUri)`.
         */
        fun saveSticker(context: Context, sourceUri: Uri): Pair<String, String>? =
            runCatching {
                val bmp = decodeSampled(context, sourceUri, maxDim = 1024) ?: return@runCatching null
                val dir = File(storageRoot(context), "stickers").apply { mkdirs() }
                val id = "stk_${System.currentTimeMillis()}"
                val out = File(dir, "$id.png")
                out.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                bmp.recycle()
                id to stickerUri(id, System.currentTimeMillis())
            }.getOrNull()

        fun deleteStickerFile(context: Context, id: String) {
            if (!SAFE_FILENAME.matches("$id.png")) return
            runCatching { File(File(storageRoot(context), "stickers"), "$id.png").delete() }
            runCatching { File(File(context.filesDir, "stickers"), "$id.png").delete() }
        }

        private fun decodeSampled(context: Context, sourceUri: Uri, maxDim: Int): Bitmap? {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(sourceUri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (max(bounds.outWidth / (sample * 2), bounds.outHeight / (sample * 2)) >= maxDim) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded =
                resolver.openInputStream(sourceUri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                    ?: return null
            val longest = max(decoded.width, decoded.height)
            if (longest <= maxDim) return decoded
            val scale = maxDim.toFloat() / longest
            val scaled = Bitmap.createScaledBitmap(
                decoded,
                (decoded.width * scale).toInt().coerceAtLeast(1),
                (decoded.height * scale).toInt().coerceAtLeast(1),
                true,
            )
            if (scaled !== decoded) decoded.recycle()
            return scaled
        }
    }
}
