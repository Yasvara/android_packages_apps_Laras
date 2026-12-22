/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.yasvara.laras

import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.service.quicksettings.TileService
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.yasvara.laras.catalog.Surface
import org.yasvara.laras.catalog.SystemGroup
import org.yasvara.laras.data.integrity.KeyboxRotationJobService
import org.yasvara.laras.debug.ColorDebug
import org.yasvara.laras.debug.SeamSpike
import org.yasvara.laras.samar.SamarTile
import org.yasvara.laras.tempel.TempelTile
import org.yasvara.laras.tiles.ResikTile
import org.yasvara.laras.ui.LarasApp
import org.yasvara.laras.ui.Route
import org.yasvara.laras.ui.theme.LarasTheme

class LarasActivity : ComponentActivity() {
    private var startRoute by mutableStateOf<Route>(Route.Home)
    private var launchSeq by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Idempotent: the renewal job re-checks the shared expiry policy on every run.
        KeyboxRotationJobService.syncSchedule(this)
        SeamSpike.handle(this, intent)
        ColorDebug.handle(this, intent)
        startRoute = routeFromIntent(intent)
        setContent { LarasTheme { LarasApp(start = startRoute, launchSeq = launchSeq) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        startRoute = routeFromIntent(intent)
        launchSeq++
    }

    private fun routeFromIntent(intent: Intent?): Route = when (intent?.action) {
        ACTION_APP_UPDATES -> Route.AppUpdates(intent.getStringExtra(EXTRA_PACKAGE))
        // A refused root request's notification opens Akar on that app.
        ACTION_AKAR -> Route.Akar(intent.getStringExtra(EXTRA_PACKAGE)?.takeIf { it.isNotEmpty() })
        ACTION_KAIT -> Route.Kait(intent.getStringExtra(EXTRA_PACKAGE)?.takeIf { it.isNotEmpty() })
        ACTION_NADA -> Route.Nada
        // The Volume Panel's "Manage" line.
        ACTION_SOUND_APPS -> Route.SoundApps
        ACTION_WIFI_REGION -> Route.WifiRegion
        ACTION_PADAT -> Route.Padat(intent.getStringExtra(EXTRA_PACKAGE)?.takeIf { it.isNotEmpty() })
        ACTION_PASANG -> Route.Pasang
        ACTION_RESIK -> Route.Resik(intent.getStringExtra(EXTRA_PACKAGE)?.takeIf { it.isNotEmpty() })
        ACTION_LAYANG -> Route.Group(SystemGroup.MULTITASKING)
        ACTION_SAMAR -> Route.Samar
        ACTION_TEMPEL -> Route.Tempel
        ACTION_UNDUH -> Route.Unduh(intent.getStringExtra(UnduhActivity.EXTRA_URI))
        ACTION_LAUNCHER -> Route.Editor(Surface.HOME_SCREEN)
        TileService.ACTION_QS_TILE_PREFERENCES -> {
            val comp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_COMPONENT_NAME, ComponentName::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_COMPONENT_NAME)
            }
            when (comp?.className) {
                SamarTile::class.java.name -> Route.Samar
                TempelTile::class.java.name -> Route.Tempel
                ResikTile::class.java.name -> Route.Resik()
                else -> Route.Akar()
            }
        }
        else -> Route.Home
    }

    companion object {
        const val ACTION_LAUNCHER = "org.yasvara.laras.action.LAUNCHER"
        const val ACTION_SAMAR = "org.yasvara.laras.action.SAMAR"
        const val ACTION_TEMPEL = "org.yasvara.laras.action.TEMPEL"
        const val ACTION_UNDUH = "org.yasvara.laras.action.UNDUH"
        private const val ACTION_APP_UPDATES = "org.yasvara.laras.action.APP_UPDATES"
        private const val ACTION_AKAR = "org.yasvara.laras.action.AKAR"
        private const val ACTION_KAIT = "org.yasvara.laras.action.KAIT"
        private const val ACTION_NADA = "org.yasvara.laras.action.NADA"
        private const val ACTION_SOUND_APPS = "org.yasvara.laras.action.SOUND_APPS"
        private const val ACTION_WIFI_REGION = "org.yasvara.laras.action.WIFI_REGION"
        private const val ACTION_PADAT = "org.yasvara.laras.action.PADAT"
        private const val ACTION_PASANG = "org.yasvara.laras.action.PASANG"
        const val ACTION_RESIK = "org.yasvara.laras.action.RESIK"
        private const val ACTION_LAYANG = "org.yasvara.laras.action.LAYANG"
        private const val EXTRA_PACKAGE = "package"
    }
}
