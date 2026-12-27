/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.yasvara.theme

import android.util.Log

/**
 * Off-main JNI bridge to Rust `libyasvara_theme_jni.so` (`vendor/yasvara/theme-core`).
 * Never invoke on the UI thread; call from `Dispatchers.IO`.
 */
object YasThemeCoreJni {
    private const val TAG = "YasThemeCoreJni"

    @Volatile
    private var loaded: Boolean = false

    init {
        loaded =
            try {
                System.loadLibrary("yasvara_theme_jni")
                true
            } catch (t: Throwable) {
                Log.w(TAG, "libyasvara_theme_jni unavailable", t)
                false
            }
    }

    val isAvailable: Boolean
        get() = loaded

    @JvmStatic external fun nativeValidateFont(bytes: ByteArray, isEmoji: Boolean): Int

    @JvmStatic
    external fun nativeRestampEmojiRevision(bytes: ByteArray, newRevisionFixed: Long): ByteArray?

    @JvmStatic external fun nativeValidateBootAnimDesc(bytes: ByteArray): Boolean

    @JvmStatic external fun nativeValidateChargerTxt(bytes: ByteArray): Boolean

    @JvmStatic external fun nativeValidateChargerPng(bytes: ByteArray): Int

    @JvmStatic external fun nativeScanYthemeZip(bytes: ByteArray): Int

    @JvmStatic external fun nativeValidateAudio(bytes: ByteArray): Int

    @JvmStatic external fun nativeValidateSvgPath(bytes: ByteArray): Int

    @JvmStatic external fun nativeValidateIconPng(bytes: ByteArray): Int

    @JvmStatic
    external fun nativeSolveIos27WallpaperLuma(
        rgbaBytes: ByteArray,
        width: Int,
        height: Int,
        rx: Int,
        ry: Int,
        rw: Int,
        rh: Int,
    ): Long

    @JvmStatic
    external fun nativeSolveIos27DepthStretch(
        alphaBytes: ByteArray,
        width: Int,
        height: Int,
        clockTopMilli: Int,
        threshold: Int,
    ): Long
}
