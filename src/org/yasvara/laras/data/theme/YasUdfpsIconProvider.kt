/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.yasvara.laras.data.theme

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.FileNotFoundException

/**
 * Serves Laras's validated 256×256 custom UDFPS PNG icon cleanly to SystemUI (`DeviceEntryIconView`
 * and `KeyguardPreviewRenderer`). Guarded in AndroidManifest by `android.permission.STATUS_BAR_SERVICE`.
 */
class YasUdfpsIconProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r") throw SecurityException("Read-only provider")
        val ctx = context ?: throw FileNotFoundException("No context")
        val file = File(File(ctx.filesDir, "udfps"), "custom_icon.png")
        if (!file.exists() || !file.isFile) {
            throw FileNotFoundException("Custom UDFPS icon not found")
        }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri): String = "image/png"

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
        const val AUTHORITY = "org.yasvara.laras.udfps"
        fun iconUri(version: Long = System.currentTimeMillis()): String =
            "content://$AUTHORITY/icon?v=$version"
    }
}
