/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.laras.ui.sound

import android.content.Context
import android.content.Intent
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Bundle
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.yasvara.laras.R
import org.yasvara.laras.ui.components.AppIcon
import org.yasvara.laras.ui.components.LarasEmptyState
import org.yasvara.laras.ui.components.LarasSearchBar
import org.yasvara.laras.ui.components.LarasSurfaces
import org.yasvara.laras.ui.components.LarasUiPreview
import org.yasvara.laras.ui.components.SwitchRow
import org.yasvara.laras.ui.components.UiPreviewBanner
import org.yasvara.laras.ui.components.groupedShape
import org.yasvara.laras.ui.components.larasStickyControls
import org.yasvara.laras.ui.screens.Page

private data class SoundApp(
    val pkg: String,
    val label: String,
    val playing: Boolean,
    val recording: Boolean,
    val rules: Bundle,
) {
    val hasRule get() = rules.getBoolean(SwaraBridge.KEY_HAS_RULE)
}

@Composable
fun SoundAppsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val service = remember { SwaraBridge.connect() }
    val previewEnabled by LarasUiPreview.enabled.collectAsStateWithLifecycle()
    val isPreview = service == null && previewEnabled
    val userId = remember { runCatching { context.userId }.getOrDefault(0) }
    var generation by remember { mutableIntStateOf(0) }
    var liveApps by remember { mutableStateOf<List<SoundApp>>(emptyList()) }
    var previewApps by remember { mutableStateOf(buildPreviewSoundApps()) }
    var query by rememberSaveable { mutableStateOf("") }
    var open by rememberSaveable { mutableStateOf<String?>(null) }

    DisposableEffect(service) {
        if (service == null) return@DisposableEffect onDispose {}
        val unregister = service.registerListener { generation++ }
        onDispose { unregister() }
    }
    LaunchedEffect(generation, service) {
        if (service != null) {
            liveApps = withContext(Dispatchers.IO) { load(context, service, userId) }
        }
    }

    val apps = if (isPreview) previewApps else liveApps
    val shown = remember(apps, query) {
        apps.filter {
            query.isBlank() || it.label.contains(query, true) || it.pkg.contains(query, true)
        }
    }

    fun updatePreviewRule(pkg: String, build: Bundle.() -> Unit) {
        previewApps = previewApps.map { app ->
            if (app.pkg != pkg) {
                app
            } else {
                val updated = Bundle(app.rules).apply(build)
                val hasRule = updated.getFloat(SwaraBridge.KEY_VOLUME, 1f) != 1f ||
                    updated.getBoolean(SwaraBridge.KEY_MUTED) ||
                    updated.getBoolean(SwaraBridge.KEY_MIC_MUTED) ||
                    updated.getFloat(SwaraBridge.KEY_MIC_GAIN, 1f) != 1f ||
                    updated.getBoolean(SwaraBridge.KEY_SHARE_MIC) ||
                    updated.getInt(SwaraBridge.KEY_OUTPUT_TYPE) != 0 ||
                    updated.getBoolean(SwaraBridge.KEY_RESET_ON_CLOSE)
                updated.putBoolean(SwaraBridge.KEY_HAS_RULE, hasRule)
                updated.putBoolean(SwaraBridge.KEY_OUTPUT_AVAILABLE, true)
                app.copy(rules = updated)
            }
        }
    }

    fun resetPreviewRule(pkg: String) {
        previewApps = previewApps.map { app ->
            if (app.pkg == pkg) app.copy(rules = Bundle()) else app
        }
    }

    Page(
        title = stringResource(R.string.swara_title),
        onBack = onBack,
        actions = {
            if (apps.any { it.hasRule }) {
                TextButton(onClick = {
                    if (isPreview) {
                        previewApps = previewApps.map { it.copy(rules = Bundle()) }
                    } else {
                        service?.resetAll(userId)
                    }
                }) {
                    Text(stringResource(R.string.swara_reset_all))
                }
            }
        },
    ) {
        if (isPreview) {
            item(key = "ui_preview") {
                UiPreviewBanner(Modifier.padding(bottom = 8.dp))
            }
        }
        item(key = "intro") {
            Text(
                stringResource(R.string.swara_intro),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
            )
            Spacer(Modifier.height(4.dp))
        }
        larasStickyControls(key = "swara_sticky_search") {
            LarasSearchBar(
                query = query,
                onQueryChange = { query = it },
                placeholder = stringResource(R.string.swara_search),
            )
        }
        if (service == null && !isPreview) {
            item(key = "missing") { LarasEmptyState(title = stringResource(R.string.swara_unavailable)) }
            return@Page
        }
        items(shown.size, key = { shown[it].pkg }) { i ->
            val app = shown[i]
            AppCard(
                app = app,
                expanded = open == app.pkg,
                shape = groupedShape(i, shown.size),
                isPreview = isPreview,
                onSendRule = { build ->
                    if (isPreview) {
                        updatePreviewRule(app.pkg, build)
                    } else {
                        service?.setRules(app.pkg, userId, Bundle().apply(build))
                    }
                },
                onResetRule = {
                    if (isPreview) resetPreviewRule(app.pkg) else service?.resetRules(app.pkg, userId)
                },
                onToggle = { open = if (open == app.pkg) null else app.pkg },
            )
        }
    }
}

@Composable
private fun AppCard(
    app: SoundApp,
    expanded: Boolean,
    shape: Shape,
    isPreview: Boolean,
    onSendRule: (Bundle.() -> Unit) -> Unit,
    onResetRule: () -> Unit,
    onToggle: () -> Unit,
) {
    val context = LocalContext.current
    val r = app.rules
    var volume by remember(app.pkg, r) { mutableFloatStateOf(r.getFloat(SwaraBridge.KEY_VOLUME, 1f)) }
    var micGain by remember(app.pkg, r) { mutableFloatStateOf(r.getFloat(SwaraBridge.KEY_MIC_GAIN, 1f)) }
    var outputMenu by remember { mutableStateOf(false) }
    val turn by animateFloatAsState(if (expanded) 180f else 0f, label = "swaraTurn")

    val muted = r.getBoolean(SwaraBridge.KEY_MUTED)
    val status = buildList {
        if (app.playing) add(stringResource(R.string.swara_playing))
        if (app.recording) add(stringResource(R.string.swara_recording))
        if (muted) add(stringResource(R.string.swara_muted))
        else if (volume < 1f) add("${(volume * 100).roundToInt()}%")
        if (r.getBoolean(SwaraBridge.KEY_MIC_MUTED)) add(stringResource(R.string.swara_mic_muted))
        if (r.getInt(SwaraBridge.KEY_OUTPUT_TYPE) != 0) add(outputName(context, r.getInt(SwaraBridge.KEY_OUTPUT_TYPE)))
    }.joinToString(" · ")

    Surface(shape = shape, color = LarasSurfaces.card, onClick = onToggle, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.animateContentSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(app.pkg, size = 38.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(app.label, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (status.isNotEmpty()) {
                        Text(
                            status,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (app.hasRule) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Icon(
                    Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp).rotate(turn),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!expanded) return@Column
            Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.swara_volume, (volume * 100).roundToInt()), style = MaterialTheme.typography.labelLarge)
                Slider(value = volume, onValueChange = { volume = it }, onValueChangeFinished = { onSendRule { putFloat(SwaraBridge.KEY_VOLUME, volume) } })
                SwitchRow(stringResource(R.string.swara_mute), muted, { v -> onSendRule { putBoolean(SwaraBridge.KEY_MUTED, v) } })
                SwitchRow(
                    stringResource(R.string.swara_mic_mute),
                    r.getBoolean(SwaraBridge.KEY_MIC_MUTED),
                    { v -> onSendRule { putBoolean(SwaraBridge.KEY_MIC_MUTED, v) } },
                    summary = stringResource(R.string.swara_mic_mute_summary),
                )
                Text(stringResource(R.string.swara_mic_gain, (micGain * 100).roundToInt()), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
                Slider(
                    value = micGain,
                    onValueChange = { micGain = it },
                    onValueChangeFinished = { onSendRule { putFloat(SwaraBridge.KEY_MIC_GAIN, micGain) } },
                    valueRange = 0f..SwaraBridge.MAX_MIC_GAIN,
                )
                SwitchRow(
                    stringResource(R.string.swara_share_mic),
                    r.getBoolean(SwaraBridge.KEY_SHARE_MIC),
                    { v -> onSendRule { putBoolean(SwaraBridge.KEY_SHARE_MIC, v) } },
                    summary = stringResource(R.string.swara_share_mic_warning),
                )
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.swara_output), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            outputName(context, r.getInt(SwaraBridge.KEY_OUTPUT_TYPE)) +
                                if (!r.getBoolean(SwaraBridge.KEY_OUTPUT_AVAILABLE, true)) " · " + stringResource(R.string.swara_output_unavailable) else "",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(onClick = { outputMenu = true }) { Text(stringResource(R.string.swara_change)) }
                    DropdownMenu(expanded = outputMenu, onDismissRequest = { outputMenu = false }) {
                        for ((type, address) in outputs(context, isPreview)) {
                            DropdownMenuItem(
                                text = { Text(outputName(context, type)) },
                                onClick = {
                                    outputMenu = false
                                    onSendRule { putInt(SwaraBridge.KEY_OUTPUT_TYPE, type); putString(SwaraBridge.KEY_OUTPUT_ADDRESS, address) }
                                },
                            )
                        }
                    }
                }
                SwitchRow(
                    stringResource(R.string.swara_reset_on_close),
                    r.getBoolean(SwaraBridge.KEY_RESET_ON_CLOSE),
                    { v -> onSendRule { putBoolean(SwaraBridge.KEY_RESET_ON_CLOSE, v) } },
                    summary = stringResource(R.string.swara_reset_on_close_summary),
                )
                if (app.hasRule) {
                    TextButton(onClick = onResetRule) {
                        Text(stringResource(R.string.swara_reset))
                    }
                }
            }
        }
    }
}

private val ROUTABLE = setOf(
    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
    AudioDeviceInfo.TYPE_WIRED_HEADSET,
    AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
    AudioDeviceInfo.TYPE_BLE_HEADSET,
    AudioDeviceInfo.TYPE_USB_HEADSET,
)

private fun outputs(context: Context, isPreview: Boolean = false): List<Pair<Int, String>> {
    val list = mutableListOf(0 to "")
    if (isPreview) {
        list.add(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER to "")
        list.add(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP to "preview-bt")
        list.add(AudioDeviceInfo.TYPE_WIRED_HEADPHONES to "")
        list.add(AudioDeviceInfo.TYPE_USB_HEADSET to "preview-usb")
        return list
    }
    val am = context.getSystemService(AudioManager::class.java) ?: return list
    for (d in am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
        if (d.type in ROUTABLE && list.none { it.first == d.type }) list.add(d.type to d.address)
    }
    return list
}

private fun buildPreviewSoundApps(): List<SoundApp> = listOf(
    SoundApp(
        pkg = "com.spotify.music",
        label = "Spotify",
        playing = true,
        recording = false,
        rules = Bundle().apply {
            putBoolean(SwaraBridge.KEY_HAS_RULE, true)
            putFloat(SwaraBridge.KEY_VOLUME, 0.85f)
            putInt(SwaraBridge.KEY_OUTPUT_TYPE, AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)
            putBoolean(SwaraBridge.KEY_OUTPUT_AVAILABLE, true)
        },
    ),
    SoundApp(
        pkg = "com.google.android.youtube",
        label = "YouTube",
        playing = true,
        recording = false,
        rules = Bundle().apply {
            putBoolean(SwaraBridge.KEY_HAS_RULE, true)
            putFloat(SwaraBridge.KEY_VOLUME, 0.70f)
            putInt(SwaraBridge.KEY_OUTPUT_TYPE, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)
            putBoolean(SwaraBridge.KEY_OUTPUT_AVAILABLE, true)
        },
    ),
    SoundApp(
        pkg = "com.discord",
        label = "Discord",
        playing = false,
        recording = true,
        rules = Bundle().apply {
            putBoolean(SwaraBridge.KEY_HAS_RULE, true)
            putFloat(SwaraBridge.KEY_VOLUME, 1f)
            putFloat(SwaraBridge.KEY_MIC_GAIN, 1.25f)
            putBoolean(SwaraBridge.KEY_SHARE_MIC, true)
            putBoolean(SwaraBridge.KEY_OUTPUT_AVAILABLE, true)
        },
    ),
    SoundApp(
        pkg = "com.instagram.android",
        label = "Instagram",
        playing = false,
        recording = false,
        rules = Bundle().apply {
            putBoolean(SwaraBridge.KEY_HAS_RULE, true)
            putBoolean(SwaraBridge.KEY_MUTED, true)
            putBoolean(SwaraBridge.KEY_RESET_ON_CLOSE, true)
            putBoolean(SwaraBridge.KEY_OUTPUT_AVAILABLE, true)
        },
    ),
    SoundApp(
        pkg = "com.android.chrome",
        label = "Chrome",
        playing = false,
        recording = false,
        rules = Bundle(),
    ),
)

private fun outputName(context: Context, type: Int): String = context.getString(
    when (type) {
        0 -> R.string.swara_output_system
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> R.string.swara_output_speaker
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET -> R.string.swara_output_bt
        AudioDeviceInfo.TYPE_USB_HEADSET -> R.string.swara_output_usb
        else -> R.string.swara_output_wired
    },
)

private fun load(context: Context, service: SwaraClient, userId: Int): List<SoundApp> {
    val pm = context.packageManager
    val live = service.getApps(userId)
        .associateBy { it.getString(SwaraBridge.KEY_PACKAGE).orEmpty() }
    val launchable = pm.queryIntentActivities(
        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0,
    ).map { it.activityInfo.packageName }.toSet()
    return (launchable + live.keys).filter { it.isNotEmpty() }.map { pkg ->
        val b = live[pkg]
        val rules = b ?: service.getRules(pkg, userId) ?: Bundle()
        SoundApp(
            pkg = pkg,
            label = runCatching { pm.getApplicationInfo(pkg, 0).loadLabel(pm).toString() }.getOrDefault(pkg),
            playing = b?.getBoolean(SwaraBridge.KEY_PLAYING) == true,
            recording = b?.getBoolean(SwaraBridge.KEY_RECORDING) == true,
            rules = rules,
        )
    }.sortedWith(
        compareBy<SoundApp>(
            { if (it.playing) 0 else if (it.recording) 1 else if (it.hasRule) 2 else 3 },
            { it.label.lowercase() },
        ),
    )
}
