/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.laras.data.unduh

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Receives handoff wakeups from `YasvaraUnduhHook` (Chrome/Brave/Edge) so live download progress
 * notifications appear immediately when a `magnet:` or `.torrent` transfer begins in the browser.
 */
class UnduhActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == ACTION_NOTIFY_START) {
            UnduhNotificationService.startMonitoring(context)
        }
    }

    companion object {
        const val ACTION_NOTIFY_START = "org.yasvara.laras.action.UNDUH_NOTIFY_START"
    }
}
