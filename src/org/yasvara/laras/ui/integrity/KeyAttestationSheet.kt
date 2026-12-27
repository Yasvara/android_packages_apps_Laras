/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.laras.ui.integrity

import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.yasvara.laras.R
import org.yasvara.laras.data.integrity.AttestAlgorithm
import org.yasvara.laras.data.integrity.AttestationMode
import org.yasvara.laras.data.integrity.AuditFinding
import org.yasvara.laras.data.integrity.AuditSeverity
import org.yasvara.laras.data.integrity.CertVerifyStatus
import org.yasvara.laras.data.integrity.EnvironmentAuditReport
import org.yasvara.laras.data.integrity.InspectedCert
import org.yasvara.laras.data.integrity.KeyAttestationInspection
import org.yasvara.laras.data.integrity.PifProfile
import org.yasvara.laras.data.integrity.RootKeyStatus
import org.yasvara.laras.ui.components.StatusLine
import org.yasvara.laras.ui.components.Tone
import org.yasvara.laras.ui.components.groupedShape
import java.text.DateFormat
import java.util.Date

/**
 * Full VisionR1 KeyAttestation inspector + Yasvara Extended Audit sheet.
 * Supports Live TEE, Live StrongBox, Active Keybox API inspection, and external file import,
 * plus 1-tap Copy/Export for audit reports (Text/JSON) and X.509 PEM chains.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun KeyAttestationSheet(
    ui: KeyAttestationUi,
    onDismiss: () -> Unit,
    onRun: (AttestationMode, Int, AttestAlgorithm, Boolean, String) -> Unit,
    onImportCert: () -> Unit,
    onInstallKeybox: (String) -> Unit,
    onExportJson: (String, String) -> Unit,
    onExportPem: (String, String) -> Unit,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    var showChallengeInput by rememberSaveable { mutableStateOf(ui.customChallenge.isNotEmpty()) }
    var challengeDraft by rememberSaveable { mutableStateOf(ui.customChallenge) }

    LaunchedEffect(Unit) {
        if (ui.inspection == null && !ui.running) {
            onRun(AttestationMode.LIVE_TEE, 0, ui.algorithm, ui.includeDeviceProps, ui.customChallenge)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier.fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Header
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    Modifier.size(48.dp),
                    shape = MaterialShapes.Gem.toShape(),
                    color = colors.primaryContainer,
                    contentColor = colors.onPrimaryContainer,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.VerifiedUser, null, Modifier.size(24.dp))
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.keyattest_title),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        stringResource(R.string.keyattest_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
                FilledTonalIconButton(
                    onClick = { onRun(ui.mode, ui.keyboxChainIndex, ui.algorithm, ui.includeDeviceProps, challengeDraft) },
                    enabled = !ui.running,
                ) {
                    if (ui.running) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.keyattest_rerun))
                }
            }

            // Mode selector: TEE | StrongBox | Keybox | Import
            val modes = listOf(
                AttestationMode.LIVE_TEE to R.string.keyattest_mode_tee,
                AttestationMode.LIVE_STRONGBOX to R.string.keyattest_mode_strongbox,
                AttestationMode.ACTIVE_KEYBOX to R.string.keyattest_mode_keybox,
                AttestationMode.IMPORTED to R.string.keyattest_mode_import,
            )
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                modes.forEachIndexed { idx, (mode, labelRes) ->
                    SegmentedButton(
                        selected = ui.mode == mode,
                        onClick = {
                            if (mode == AttestationMode.IMPORTED) onImportCert()
                            else onRun(mode, 0, ui.algorithm, ui.includeDeviceProps, challengeDraft)
                        },
                        enabled = !ui.running && (mode != AttestationMode.LIVE_STRONGBOX || ui.strongBoxSupported),
                        shape = SegmentedButtonDefaults.itemShape(idx, modes.size),
                    ) {
                        Text(
                            stringResource(labelRes),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }

            // Live Probe Options: EC / RSA / Attest Key + ID Attestation + Custom Challenge
            if (ui.mode == AttestationMode.LIVE_TEE || ui.mode == AttestationMode.LIVE_STRONGBOX) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AttestAlgorithm.entries.forEach { alg ->
                        FilterChip(
                            selected = ui.algorithm == alg,
                            onClick = { onRun(ui.mode, 0, alg, ui.includeDeviceProps, challengeDraft) },
                            enabled = !ui.running,
                            label = { Text(alg.label) },
                            shape = CircleShape,
                        )
                    }
                    FilterChip(
                        selected = ui.includeDeviceProps,
                        onClick = { onRun(ui.mode, 0, ui.algorithm, !ui.includeDeviceProps, challengeDraft) },
                        enabled = !ui.running,
                        label = { Text(stringResource(R.string.keyattest_opt_id_props)) },
                        shape = CircleShape,
                    )
                    FilterChip(
                        selected = showChallengeInput || challengeDraft.isNotBlank(),
                        onClick = { showChallengeInput = !showChallengeInput },
                        label = { Text(stringResource(R.string.keyattest_opt_challenge)) },
                        shape = CircleShape,
                    )
                }
                AnimatedVisibility(showChallengeInput) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = challengeDraft,
                            onValueChange = { challengeDraft = it },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            label = { Text(stringResource(R.string.keyattest_challenge_hint)) },
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        )
                        FilledTonalButton(
                            onClick = { onRun(ui.mode, 0, ui.algorithm, ui.includeDeviceProps, challengeDraft) },
                            enabled = !ui.running,
                        ) {
                            Text(stringResource(R.string.keyattest_rerun))
                        }
                    }
                }
            }

            // Keybox chain switcher when active keybox has >1 chain (e.g. ECDSA + RSA)
            val inspection = ui.inspection
            if (ui.mode == AttestationMode.ACTIVE_KEYBOX && inspection != null && inspection.keyboxChainCount > 1) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    repeat(inspection.keyboxChainCount) { idx ->
                        FilterChip(
                            selected = ui.keyboxChainIndex == idx,
                            onClick = { onRun(AttestationMode.ACTIVE_KEYBOX, idx, ui.algorithm, ui.includeDeviceProps, challengeDraft) },
                            label = { Text(stringResource(R.string.keyattest_chain_n, idx + 1)) },
                            shape = CircleShape,
                        )
                    }
                }
            }

            if (ui.running && inspection == null) {
                Surface(
                    Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    color = colors.surfaceContainerHigh,
                ) {
                    Row(
                        Modifier.padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp)
                        Text(stringResource(R.string.keyattest_running), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            } else if (inspection != null) {
                InspectionSummaryCard(inspection)

                // 1-Tap Install for Rust-validated imported keybox.xml
                val rawXml = inspection.importedRawXml
                val rustVal = inspection.rustValidation
                if (inspection.mode == AttestationMode.IMPORTED && rustVal != null && rawXml != null) {
                    Surface(
                        Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = if (rustVal.valid) colors.primaryContainer else colors.errorContainer,
                    ) {
                        Row(
                            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    if (rustVal.valid) stringResource(R.string.keyattest_rust_valid)
                                    else stringResource(R.string.keyattest_rust_invalid, rustVal.error),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (rustVal.valid) colors.onPrimaryContainer else colors.onErrorContainer,
                                )
                                rustVal.info?.let { ri ->
                                    Text(
                                        "${ri.algorithm.uppercase()} · chains=${ri.chainLength} · privKey=${ri.hasPrivateKey}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (rustVal.valid) colors.onPrimaryContainer else colors.onErrorContainer,
                                    )
                                }
                            }
                            if (rustVal.valid) {
                                FilledTonalButton(onClick = { onInstallKeybox(rawXml) }) {
                                    Text(stringResource(R.string.keyattest_install_keybox))
                                }
                            }
                        }
                    }
                }

                // Audit Findings
                AuditFindingsCard(inspection.findings)

                // Environment & Prop Leak Audit
                inspection.environmentAudit?.let { env ->
                    EnvironmentAuditCard(env)
                }

                // Active Keybox & Engine API card
                if (inspection.runtimeStatus != null || inspection.activeKeyboxInfo != null) {
                    EngineApiCard(inspection)
                }

                // Certificate Chain
                if (inspection.certs.isNotEmpty()) {
                    CertChainSection(inspection.certs)
                }

                // Authorization Lists (TEE & SW)
                inspection.leafAttestation?.let { att ->
                    AuthListSection(att)
                }

                // Export / Copy actions
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilledTonalButton(
                        onClick = {
                            copyToClipboard(context, "KeyAttestation Audit", inspection.toAuditReportText())
                            Toast.makeText(context, R.string.keyattest_copied, Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f),
                        shape = CircleShape,
                    ) {
                        Icon(Icons.Rounded.ContentCopy, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.keyattest_copy_report), maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            val fname = "keyattest_audit_${inspection.mode.name.lowercase()}.json"
                            onExportJson(fname, inspection.toAuditReportJson())
                        },
                        modifier = Modifier.weight(1f),
                        shape = CircleShape,
                    ) {
                        Icon(Icons.Rounded.Share, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.keyattest_export_json), maxLines = 1)
                    }
                }
                if (inspection.certs.isNotEmpty()) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                val fname = "attestation_chain_${inspection.mode.name.lowercase()}.pem"
                                onExportPem(fname, inspection.toPemChain())
                            },
                            modifier = Modifier.weight(1f),
                            shape = CircleShape,
                        ) {
                            Icon(Icons.Rounded.Key, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.keyattest_export_pem), maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onImportCert,
                            modifier = Modifier.weight(1f),
                            shape = CircleShape,
                        ) {
                            Icon(Icons.Rounded.UploadFile, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.keyattest_import_file), maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InspectionSummaryCard(inspection: KeyAttestationInspection) {
    val colors = MaterialTheme.colorScheme
    val isGood = inspection.failCount == 0 &&
        (inspection.rootStatus == RootKeyStatus.GOOGLE || inspection.rootStatus == RootKeyStatus.GOOGLE_RKP)
    val isWarn = inspection.failCount == 0 && !isGood
    val bg = when {
        isGood -> colors.primaryContainer
        isWarn -> colors.tertiaryContainer
        else -> colors.errorContainer
    }
    val fg = when {
        isGood -> colors.onPrimaryContainer
        isWarn -> colors.onTertiaryContainer
        else -> colors.onErrorContainer
    }
    val rot = inspection.leafAttestation?.effectiveRootOfTrust

    Surface(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = bg,
        contentColor = fg,
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    when {
                        isGood -> Icons.Rounded.CheckCircle
                        isWarn -> Icons.Rounded.Warning
                        else -> Icons.Rounded.Error
                    },
                    null,
                    Modifier.size(24.dp),
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        rootStatusTitle(inspection.rootStatus),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        "${inspection.label} · ${inspection.passCount} PASS · ${inspection.warnCount} WARN · ${inspection.failCount} FAIL",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                inspection.leafAttestation?.let { att ->
                    BadgeChip(att.attestationSecurityLabel)
                    BadgeChip(att.keyMasterVersionLabel)
                }
                rot?.let {
                    BadgeChip(if (it.deviceLocked) "Locked" else "Unlocked")
                    BadgeChip(it.verifiedBootStateName)
                }
                inspection.chainOrigin?.let { BadgeChip("Origin: ${it.name}") }
                BadgeChip("Certs: ${inspection.certs.size}")
            }
        }
    }
}

@Composable
private fun BadgeChip(text: String) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Text(
            text,
            Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
        )
    }
}

@Composable
private fun AuditFindingsCard(findings: List<AuditFinding>) {
    var expanded by rememberSaveable { mutableStateOf(true) }
    CollapsibleSection(
        title = stringResource(R.string.keyattest_audit_findings, findings.size),
        expanded = expanded,
        onToggle = { expanded = !expanded },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            findings.forEach { f ->
                val (icon, tone) = when (f.severity) {
                    AuditSeverity.PASS -> Icons.Rounded.CheckCircle to Tone.GOOD
                    AuditSeverity.WARN -> Icons.Rounded.Warning to Tone.WARN
                    AuditSeverity.FAIL -> Icons.Rounded.Error to Tone.BAD
                    AuditSeverity.INFO -> Icons.Rounded.Info to Tone.NEUTRAL
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    StatusLine(icon, tone, f.title)
                    Text(
                        f.detail,
                        Modifier.padding(start = 26.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun EngineApiCard(inspection: KeyAttestationInspection) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    CollapsibleSection(
        title = stringResource(R.string.keyattest_engine_api),
        expanded = expanded,
        onToggle = { expanded = !expanded },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            inspection.runtimeStatus?.let { st ->
                KeyValueRow("Keybox Loaded", st.keyboxLoaded.toString())
                KeyValueRow("TrickyStore", st.trickystoreEnabled.toString())
                KeyValueRow("PIF Enabled", st.pifEnabled.toString())
                KeyValueRow("Boot Digest", "${st.bootDigestReady} (${st.bootSource})")
                if (st.rkpManufacturer.isNotEmpty()) KeyValueRow("RKP Vendor", st.rkpManufacturer)
                KeyValueRow("Purge Gen", st.purgeGen.toString())
            }
            inspection.activeKeyboxInfo?.let { kb ->
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                KeyValueRow("Keybox Alg", kb.algorithm.uppercase())
                KeyValueRow("Keybox Serial", kb.serialHex, monospace = true)
                KeyValueRow("Private Key", if (kb.hasPrivateKey) "Held by service" else "Missing")
                KeyValueRow("Chain Length", kb.chainLength.toString())
                KeyValueRow("Keybox Expiry", DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(kb.notAfter)))
            }
            inspection.activePif?.let { p ->
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                KeyValueRow("Active PIF", "${p.model} (${p.device})")
                KeyValueRow("PIF Patch", p.securityPatch, monospace = true)
            }
        }
    }
}

@Composable
private fun CertChainSection(certs: List<InspectedCert>) {
    var expanded by rememberSaveable { mutableStateOf(true) }
    CollapsibleSection(
        title = stringResource(R.string.keyattest_cert_chain, certs.size),
        expanded = expanded,
        onToggle = { expanded = !expanded },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            certs.forEachIndexed { idx, cert ->
                CertItemCard(cert, idx, certs.size)
            }
        }
    }
}

@Composable
private fun CertItemCard(cert: InspectedCert, index: Int, total: Int) {
    var open by rememberSaveable(cert.serialHex, index) { mutableStateOf(index == 0) }
    val colors = MaterialTheme.colorScheme
    val statusColor = when (cert.status) {
        CertVerifyStatus.NORMAL -> colors.primary
        CertVerifyStatus.REVOKED, CertVerifyStatus.SIGN_INVALID, CertVerifyStatus.EXPIRED -> colors.error
        CertVerifyStatus.UNKNOWN -> colors.onSurfaceVariant
    }
    Surface(
        shape = groupedShape(index, total),
        color = colors.surfaceContainerHighest,
        modifier = Modifier.fillMaxWidth().clickable { open = !open },
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "[${cert.index}] ${cert.roleLabel}",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    cert.status.name,
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor,
                )
                Icon(
                    if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    null,
                    Modifier.size(18.dp),
                )
            }
            Text(
                cert.subject,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = colors.onSurfaceVariant,
                maxLines = if (open) 6 else 1,
                overflow = TextOverflow.Ellipsis,
            )
            AnimatedVisibility(open) {
                Column(
                    Modifier.padding(top = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    KeyValueRow("Issuer", cert.issuer, monospace = true)
                    KeyValueRow("Serial", cert.serialHex, monospace = true)
                    KeyValueRow("Public Key", "${cert.publicKeySummary} · ${cert.sigAlgName}")
                    val df = DateFormat.getDateInstance(DateFormat.MEDIUM)
                    KeyValueRow(
                        "Validity",
                        "${df.format(Date(cert.notBeforeMs))} → ${df.format(Date(cert.notAfterMs))} (${cert.daysUntilExpiry}d)",
                    )
                    KeyValueRow("SHA-256", cert.sha256Hex, monospace = true)
                    if (cert.basicConstraints.isNotEmpty()) KeyValueRow("BasicConstraints", cert.basicConstraints)
                    if (cert.keyUsage.isNotEmpty()) KeyValueRow("KeyUsage", cert.keyUsage.joinToString(", "))
                    cert.skiHex?.let { KeyValueRow("SKI", it, monospace = true) }
                    cert.akiHex?.let { KeyValueRow("AKI", it, monospace = true) }
                    if (cert.extensionOids.isNotEmpty()) {
                        KeyValueRow("Extensions", cert.extensionOids.joinToString("\n"), monospace = true)
                    }
                    cert.revocationReason?.let { KeyValueRow("Revocation", it) }
                    cert.signatureError?.let { KeyValueRow("Verify Error", it) }
                    cert.provisioningInfo?.let { p ->
                        KeyValueRow("RKP Vendor", "${p.manufacturer ?: "n/a"} (issued=${p.certsIssued ?: "n/a"})")
                    }
                }
            }
        }
    }
}

@Composable
private fun AuthListSection(att: org.yasvara.laras.data.integrity.FullAttestation) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    CollapsibleSection(
        title = stringResource(R.string.keyattest_auth_lists),
        expanded = expanded,
        onToggle = { expanded = !expanded },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            KeyValueRow("Attestation Ver", "${att.attestationVersionLabel} (${att.attestationVersion})")
            KeyValueRow("Attestation Sec", att.attestationSecurityLabel)
            KeyValueRow("KeyMint Ver", "${att.keyMasterVersionLabel} (${att.keyMasterVersion})")
            KeyValueRow("KeyMint Sec", att.keyMasterSecurityLabel)
            KeyValueRow("Challenge", att.challengeDisplay, monospace = true)

            att.effectiveRootOfTrust?.let { rot ->
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                Text("Root of Trust", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                KeyValueRow("Device Locked", rot.deviceLocked.toString())
                KeyValueRow("Verified Boot", rot.verifiedBootStateName)
                KeyValueRow("VerifiedBootKey", rot.verifiedBootKeyHex, monospace = true)
                rot.verifiedBootHashHex?.let { KeyValueRow("VerifiedBootHash", it, monospace = true) }
            }

            val teeRows = att.teeEnforced.toDisplayRows()
            if (teeRows.isNotEmpty()) {
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                Text("TEE Enforced (${teeRows.size})", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                teeRows.forEach { (k, v) -> KeyValueRow(k, v, monospace = v.length > 24) }
            }

            val swRows = att.softwareEnforced.toDisplayRows()
            if (swRows.isNotEmpty()) {
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                Text("Software Enforced (${swRows.size})", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                swRows.forEach { (k, v) -> KeyValueRow(k, v, monospace = v.length > 24) }
            }
        }
    }
}

@Composable
private fun CollapsibleSection(
    title: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable () -> Unit,
) {
    Surface(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                Modifier.fillMaxWidth().clickable(onClick = onToggle),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    null,
                    Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            AnimatedVisibility(expanded) {
                content()
            }
        }
    }
}

@Composable
private fun KeyValueRow(key: String, value: String, monospace: Boolean = false) {
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(
            key,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            value,
            style = if (monospace) {
                MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
            } else {
                MaterialTheme.typography.bodySmall
            },
        )
    }
}

private fun rootStatusTitle(status: RootKeyStatus): String = when (status) {
    RootKeyStatus.GOOGLE -> "Google Hardware Root"
    RootKeyStatus.GOOGLE_RKP -> "Google RKP Root (CA1)"
    RootKeyStatus.AOSP -> "AOSP Software Root"
    RootKeyStatus.KNOX -> "Samsung Knox Root"
    RootKeyStatus.OEM -> "OEM Vendor Root"
    RootKeyStatus.FAILED -> "Chain Verification Failed"
    RootKeyStatus.UNKNOWN -> "Unknown Root CA"
    RootKeyStatus.NULL -> "No Certificate Chain"
}

@Composable
private fun EnvironmentAuditCard(env: EnvironmentAuditReport) {
    val context = LocalContext.current
    var expanded by rememberSaveable { mutableStateOf(env.failCount > 0) }
    val title = "${stringResource(R.string.keyattest_env_audit)} · ${env.passCount}P/${env.warnCount}W/${env.failCount}F"
    CollapsibleSection(
        title = title,
        expanded = expanded,
        onToggle = { expanded = !expanded },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            env.items.forEach { item ->
                val (icon, tint) = when (item.severity) {
                    AuditSeverity.PASS -> Icons.Rounded.CheckCircle to MaterialTheme.colorScheme.primary
                    AuditSeverity.WARN -> Icons.Rounded.Warning to MaterialTheme.colorScheme.tertiary
                    AuditSeverity.FAIL -> Icons.Rounded.Error to MaterialTheme.colorScheme.error
                    AuditSeverity.INFO -> Icons.Rounded.Info to MaterialTheme.colorScheme.onSurfaceVariant
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(icon, null, Modifier.padding(top = 2.dp).size(16.dp), tint = tint)
                    Column(Modifier.weight(1f)) {
                        Text(
                            "${item.key} = ${item.value.ifEmpty { "(empty)" }}",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        )
                        if (item.note.isNotEmpty()) {
                            Text(
                                item.note,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            OutlinedButton(
                onClick = {
                    copyToClipboard(context, "yasvara-env-audit.txt", env.toText())
                    Toast.makeText(context, R.string.keyattest_copied, Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.ContentCopy, null, Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.keyattest_copy_env_audit))
            }
        }
    }
}

/**
 * Reusable Export dialog for any PIF profile (Active PIF, Saved Library, or fetched Google Pixel).
 * Supports previewing pif.json, pif.prop, or Osm0sis/PIF-Fork JSON, 1-tap Copy, and SAF Save.
 */
@Composable
internal fun PifExportDialog(
    profile: PifProfile,
    onDismiss: () -> Unit,
    onSaveFile: (fileName: String, mime: String, content: String) -> Unit,
) {
    val context = LocalContext.current
    var formatTab by rememberSaveable { mutableIntStateOf(0) } // 0 = JSON, 1 = pif.prop, 2 = Osm0sis
    val content = when (formatTab) {
        1 -> profile.toProp()
        2 -> profile.toOsm0sisJson()
        else -> profile.toPrettyJson()
    }
    val fileName = when (formatTab) {
        1 -> profile.exportFileName("prop")
        2 -> "custom_${profile.exportFileName("json")}"
        else -> profile.exportFileName("json")
    }
    val mime = if (formatTab == 1) "text/plain" else "application/json"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(stringResource(R.string.pif_export_title))
                Text(
                    listOf(profile.model.ifEmpty { profile.device }, profile.securityPatch)
                        .filter { it.isNotEmpty() }
                        .joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = formatTab == 0,
                        onClick = { formatTab = 0 },
                        shape = SegmentedButtonDefaults.itemShape(0, 3),
                    ) { Text("pif.json", maxLines = 1) }
                    SegmentedButton(
                        selected = formatTab == 1,
                        onClick = { formatTab = 1 },
                        shape = SegmentedButtonDefaults.itemShape(1, 3),
                    ) { Text("pif.prop", maxLines = 1) }
                    SegmentedButton(
                        selected = formatTab == 2,
                        onClick = { formatTab = 2 },
                        shape = SegmentedButtonDefaults.itemShape(2, 3),
                    ) { Text("Osm0sis", maxLines = 1) }
                }
                Surface(
                    Modifier.fillMaxWidth().height(220.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                ) {
                    Text(
                        content,
                        Modifier.verticalScroll(rememberScrollState()).padding(12.dp),
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = {
                        copyToClipboard(context, fileName, content)
                        Toast.makeText(context, R.string.pif_export_copied, Toast.LENGTH_SHORT).show()
                    },
                ) {
                    Icon(Icons.Rounded.ContentCopy, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.pif_export_copy))
                }
                FilledTonalButton(
                    onClick = {
                        onSaveFile(fileName, mime, content)
                        onDismiss()
                    },
                ) {
                    Text(stringResource(R.string.pif_export_save))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

private fun copyToClipboard(context: android.content.Context, label: String, text: String) {
    val cm = context.getSystemService(ClipboardManager::class.java) ?: return
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}
