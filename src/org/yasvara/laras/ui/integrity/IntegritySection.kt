/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.laras.ui.integrity

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import org.yasvara.laras.R
import org.yasvara.laras.data.integrity.KeyboxProvider

private enum class OpenSheet { PROFILE, PIXEL_PICKER, SAVED_PROFILES, CUSTOM_PIF, KEYBOX, KEY_ATTESTATION }

/** The Integrity group: keybox attestation & revocation status, then PIF, keybox and target apps. */
@Composable
fun IntegritySection(onOpenTargets: () -> Unit, viewModel: IntegrityViewModel = viewModel()) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.reload() }
    var sheet by rememberSaveable { mutableStateOf<OpenSheet?>(null) }
    var showProviderWebView by rememberSaveable { mutableStateOf(false) }

    val openKowxExternal = {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(KeyboxProvider.KOWX_WEBSITE_URL)))
        }
        Unit
    }

    val profilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        it?.let(viewModel::importProfile)
    }
    val keyboxPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        it?.let(viewModel::importKeybox)
    }
    val certPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        it?.let(viewModel::inspectImportedCert)
    }
    var pendingExportContent by remember { mutableStateOf<String?>(null) }
    val documentSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        val payload = pendingExportContent
        pendingExportContent = null
        if (uri != null && payload != null) {
            viewModel.writeTextToUri(uri, payload) { ok ->
                Toast.makeText(
                    context,
                    if (ok) R.string.pif_export_saved else R.string.pif_export_save_failed,
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }
    val launchExport: (String, String, String) -> Unit = { fileName, _, content ->
        pendingExportContent = content
        documentSaver.launch(fileName)
    }
    val anyFile = arrayOf("*/*")

    Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
        IntegrityHero(
            state = state,
            onRunCheck = { viewModel.runCheck(forceRevocation = true) },
            onRestart = viewModel::restartPlayServices,
            onFix = { issue ->
                when (issue) {
                    Issue.WEAK_VERDICT -> viewModel.smartFindProfile(forceProbe = false)
                    Issue.STALE_PROFILE -> viewModel.smartFindProfile(forceProbe = true)
                    Issue.KEYBOX_REVOKED, Issue.KEYBOX_EXPIRED -> sheet = OpenSheet.KEYBOX
                }
            },
        )
        ProtectionList(
            state = state,
            onProfile = { sheet = OpenSheet.PROFILE },
            onPifEnabled = viewModel::setPifEnabled,
            onKeybox = { sheet = OpenSheet.KEYBOX },
            onKeyboxEnabled = viewModel::setKeyboxEnabled,
            onKeyAttestation = { sheet = OpenSheet.KEY_ATTESTATION },
            onTargets = onOpenTargets,
        )
    }

    when (sheet) {
        OpenSheet.PROFILE -> ProfileSheet(
            ui = state.pif,
            onDismiss = { sheet = null },
            onSmartFind = { viewModel.smartFindProfile(forceProbe = false) },
            onCancelSmartFind = viewModel::cancelSmartFind,
            onUpdate = viewModel::updateProfile,
            onOpenDevicePicker = { sheet = OpenSheet.PIXEL_PICKER },
            onOpenSavedProfiles = { sheet = OpenSheet.SAVED_PROFILES },
            onOpenManualEditor = { sheet = OpenSheet.CUSTOM_PIF },
            onImport = { profilePicker.launch(anyFile) },
            onExportActive = { state.pif.stored?.profile?.let(viewModel::preparePifExport) },
            onReset = viewModel::resetProfile,
            onCustomUrl = viewModel::setCustomUrl,
            onChannel = viewModel::setChannel,
            onAutoRotate = viewModel::setPifAutoRotate,
        )
        OpenSheet.PIXEL_PICKER -> PixelDevicePickerSheet(
            ui = state.pif,
            exportUi = state.pifExport,
            onDismiss = { sheet = OpenSheet.PROFILE },
            onSelect = viewModel::setGoogleDevice,
            onExportDevice = viewModel::preparePifExportForGoogleDevice,
            onRefresh = viewModel::refreshGoogleDevices,
        )
        OpenSheet.SAVED_PROFILES -> SavedProfilesSheet(
            ui = state.pif,
            onDismiss = { sheet = OpenSheet.PROFILE },
            onActivate = viewModel::activateDevice,
            onExport = viewModel::preparePifExport,
            onExportAll = {
                val bundle = org.yasvara.laras.data.integrity.PifProfile.exportBundleJson(
                    state.pif.devices,
                )
                launchExport("yasvara_pif_library.json", "application/json", bundle)
            },
            onDelete = viewModel::removeLibraryProfile,
        )
        OpenSheet.CUSTOM_PIF -> CustomPifEditorSheet(
            activeProfile = state.pif.stored?.profile,
            onDismiss = { sheet = OpenSheet.PROFILE },
            onSaveFields = viewModel::saveManualProfile,
            onSaveRaw = viewModel::importProfileText,
        )
        OpenSheet.KEYBOX -> KeyboxSheet(
            ui = state.keybox.copy(busy = state.keybox.busy || !state.loaded || state.check.running),
            onDismiss = { sheet = null },
            onImport = { keyboxPicker.launch(anyFile) },
            onCheck = viewModel::checkRevocation,
            onDelete = viewModel::deleteKeybox,
            onSyncEvoker = viewModel::syncEvoker,
            onOpenKowx = { showProviderWebView = true },
            onCancelSync = viewModel::cancelKeyboxSync,
            onOpenKowxExternal = openKowxExternal,
            onRenew = viewModel::renewRkpKeybox,
            onAutoRotate = viewModel::setRkpAutoRotate,
        )
        OpenSheet.KEY_ATTESTATION -> KeyAttestationSheet(
            ui = state.attestation,
            onDismiss = { sheet = null },
            onRun = { mode, idx, alg, idProps, challenge ->
                viewModel.runKeyAttestation(
                    mode = mode,
                    chainIndex = idx,
                    forceCrl = true,
                    algorithm = alg,
                    includeDeviceProps = idProps,
                    customChallenge = challenge,
                )
            },
            onImportCert = { certPicker.launch(anyFile) },
            onInstallKeybox = { rawXml ->
                viewModel.installInspectedKeybox(rawXml) { ok ->
                    Toast.makeText(
                        context,
                        if (ok) R.string.keybox_imported else R.string.keybox_problem_invalid_key,
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            },
            onExportJson = { fname, content -> launchExport(fname, "application/json", content) },
            onExportPem = { fname, content -> launchExport(fname, "application/x-pem-file", content) },
        )
        null -> Unit
    }

    state.pifExport.readyProfile?.let { exportProfile ->
        PifExportDialog(
            profile = exportProfile,
            onDismiss = viewModel::dismissPifExport,
            onSaveFile = launchExport,
        )
    }

    if (showProviderWebView) {
        KeyboxWebViewDialog(
            onDismiss = { showProviderWebView = false },
            onOpenExternalBrowser = {
                showProviderWebView = false
                openKowxExternal()
            },
            onCapturedDownload = { url, cookies, userAgent ->
                showProviderWebView = false
                viewModel.downloadFromKowx(url, cookies, userAgent)
            },
        )
    }
}
