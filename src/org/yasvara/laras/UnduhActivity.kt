/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.laras

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.yasvara.laras.ui.LarasApp
import org.yasvara.laras.ui.Route
import org.yasvara.laras.ui.theme.LarasTheme

/**
 * Standalone entry point for the Unduh launcher icon, pinned shortcuts, and `magnet:` / `.torrent`
 * / shared download link intents (e.g. from Chrome).
 */
class UnduhActivity : ComponentActivity() {
    private var startRoute by mutableStateOf<Route>(Route.Unduh())
    private var launchSeq by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        startRoute = routeFrom(intent)
        setContent {
            LarasTheme {
                LarasApp(start = startRoute, launchSeq = launchSeq)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        startRoute = routeFrom(intent)
        launchSeq++
    }

    private fun routeFrom(intent: Intent?): Route {
        if (intent == null) return Route.Unduh()
        val uriStr = when (intent.action) {
            Intent.ACTION_VIEW -> intent.dataString
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
                ?.trim()
                ?.takeIf {
                    it.startsWith("http://", ignoreCase = true) ||
                        it.startsWith("https://", ignoreCase = true) ||
                        it.startsWith("magnet:", ignoreCase = true)
                }
            else -> intent.getStringExtra(EXTRA_URI)
        }
        return Route.Unduh(pendingUri = uriStr?.takeIf { it.isNotBlank() })
    }

    companion object {
        const val EXTRA_URI = "uri"
    }
}
