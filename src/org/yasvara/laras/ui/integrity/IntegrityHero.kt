/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.laras.ui.integrity

import android.content.ClipData
import android.content.ClipboardManager
import android.text.format.DateUtils
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import org.yasvara.laras.R
import org.yasvara.laras.data.integrity.CheckState
import org.yasvara.laras.data.integrity.IntegrityReport
import org.yasvara.laras.data.integrity.PlayProtectCert
import org.yasvara.laras.data.integrity.PlayStoreVerdict
import org.yasvara.laras.data.integrity.Revocation
import org.yasvara.laras.data.integrity.Tier
import org.yasvara.laras.ui.components.LarasHeroBadge
import org.yasvara.laras.ui.components.LarasHeroSurface
import org.yasvara.laras.ui.components.LarasMarkKind
import org.yasvara.laras.ui.components.LarasSurfaces
import org.yasvara.laras.ui.components.StatusLine
import org.yasvara.laras.ui.components.Tone

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun IntegrityHero(
    state: IntegrityUiState,
    onRunCheck: () -> Unit,
    onRestart: () -> Unit,
    onFix: (Issue) -> Unit,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val container by animateColorAsState(
        when (state.health) {
            Health.READY -> colors.primaryContainer
            Health.ATTENTION -> colors.errorContainer
            Health.OFF -> colors.surfaceContainerHighest
        },
        label = "hero",
    )
    val content = when (state.health) {
        Health.READY -> colors.onPrimaryContainer
        Health.ATTENTION -> colors.onErrorContainer
        Health.OFF -> colors.onSurface
    }
    val report = state.check.report
    val verdict = state.playVerdict
    val tier = state.verdictTier
    var details by rememberSaveable { mutableStateOf(false) }

    LarasHeroSurface(
        containerColor = container,
        contentColor = content,
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                LarasHeroBadge(
                    kind = LarasMarkKind.INTEGRITY,
                    shape = MaterialShapes.Gem.toShape(),
                    containerColor = colors.surface.copy(alpha = 0.48f),
                    contentColor = content,
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(stringResource(R.string.hero_overline), style = MaterialTheme.typography.labelLarge)
                    Text(
                        when {
                            state.check.running && verdict == null -> stringResource(R.string.hero_checking)
                            tier != null -> stringResource(tier.label())
                            verdict is PlayStoreVerdict.Failure -> stringResource(R.string.hero_check_failed)
                            else -> stringResource(R.string.hero_unverified)
                        },
                        style = MaterialTheme.typography.headlineSmall,
                    )
                }
            }

            TierSteps(verdict as? PlayStoreVerdict.Success)

            if (verdict is PlayStoreVerdict.Failure) {
                Surface(
                    Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surface.copy(alpha = 0.72f),
                    contentColor = colors.error,
                ) {
                    Row(
                        Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.Error, null, Modifier.size(18.dp))
                        Text(
                            context.describe(verdict),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }

            if (state.keybox.enabled && state.keybox.info != null) {
                KeyboxRevocationPill(state.keybox.revocation)
            }

            if (verdict is PlayStoreVerdict.Success && verdict.playProtectCert != PlayProtectCert.UNKNOWN) {
                PlayProtectCertPill(verdict.playProtectCert, verdict.playProtectCertHealed)
            }

            Text(pathLine(state), style = MaterialTheme.typography.bodySmall)

            state.runtimeStatus?.let { rt ->
                val engineSummary = buildString {
                    append(if (rt.keyboxLoaded) "Keybox: loaded" else "Keybox: none")
                    append(" · BootDigest: ")
                    append(if (rt.bootDigestReady) rt.bootSource.ifEmpty { "ok" } else "missing")
                    if (rt.rkpManufacturer.isNotEmpty()) append(" · RKP: ${rt.rkpManufacturer}")
                    append(" · PurgeGen: ${rt.purgeGen}")
                }
                Text(
                    engineSummary,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            NextStep(state, onFix, onRestart, onRunCheck)

            if (report != null) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton({ details = !details }) {
                        Text(stringResource(if (details) R.string.check_hide else R.string.check_details))
                        Icon(
                            if (details) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            null,
                            Modifier.padding(start = 4.dp).size(18.dp),
                        )
                    }
                    AnimatedVisibility(details) {
                        Panel { ReportDetails(report) }
                    }
                }
            }
        }
    }
}

@Composable
private fun KeyboxRevocationPill(revocation: Revocation) {
    val colors = MaterialTheme.colorScheme
    val (bg, fg, icon, text) = when (revocation) {
        is Revocation.Valid -> Quad(
            colors.surface.copy(alpha = 0.72f),
            colors.primary,
            Icons.Rounded.VerifiedUser,
            stringResource(R.string.integrity_keybox_valid) + " · " +
                stringResource(
                    R.string.keybox_checked,
                    DateUtils.getRelativeTimeSpanString(
                        revocation.checkedAt,
                        System.currentTimeMillis(),
                        DateUtils.MINUTE_IN_MILLIS,
                    ).toString(),
                ),
        )
        is Revocation.Revoked -> Quad(
            colors.error,
            colors.onError,
            Icons.Rounded.Error,
            listOf(
                stringResource(R.string.integrity_keybox_revoked),
                revocation.reason.ifEmpty { null },
            ).filterNotNull().joinToString(" · "),
        )
        is Revocation.Unknown -> Quad(
            colors.surface.copy(alpha = 0.6f),
            colors.onSurfaceVariant,
            Icons.Rounded.Info,
            stringResource(R.string.integrity_keybox_present),
        )
    }
    Surface(shape = CircleShape, color = bg, contentColor = fg) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(icon, null, Modifier.size(16.dp))
            Text(text, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun PlayProtectCertPill(cert: PlayProtectCert, healed: Boolean) {
    val colors = MaterialTheme.colorScheme
    val (bg, fg, icon, text) = when (cert) {
        PlayProtectCert.CERTIFIED -> Quad(
            colors.surface.copy(alpha = 0.72f),
            colors.primary,
            Icons.Rounded.VerifiedUser,
            stringResource(
                if (healed) R.string.play_protect_cert_healed else R.string.play_protect_cert_certified,
            ),
        )
        PlayProtectCert.UNCERTIFIED -> Quad(
            colors.error,
            colors.onError,
            Icons.Rounded.Error,
            stringResource(R.string.play_protect_cert_uncertified),
        )
        PlayProtectCert.UNAVAILABLE, PlayProtectCert.UNKNOWN -> Quad(
            colors.surface.copy(alpha = 0.6f),
            colors.onSurfaceVariant,
            Icons.Rounded.Info,
            stringResource(R.string.play_protect_cert_unavailable),
        )
    }
    Surface(shape = CircleShape, color = bg, contentColor = fg) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(icon, null, Modifier.size(16.dp))
            Text(text, style = MaterialTheme.typography.labelMedium)
        }
    }
}

private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

@Composable
private fun pathLine(state: IntegrityUiState): String {
    val verdict = state.playVerdict
    return when {
        state.issue == Issue.KEYBOX_REVOKED -> stringResource(R.string.hero_keybox_revoked_body)
        state.issue == Issue.KEYBOX_EXPIRED -> stringResource(R.string.issue_keybox_expired)
        verdict is PlayStoreVerdict.Success -> stringResource(
            R.string.hero_play_checked,
            listOf(verdict.brand, verdict.model).filter { it.isNotEmpty() }.joinToString(" "),
            DateUtils.getRelativeTimeSpanString(
                verdict.checkedAt,
                System.currentTimeMillis(),
                DateUtils.MINUTE_IN_MILLIS,
            ).toString(),
        )
        state.path == IntegrityPath.KEYBOX -> stringResource(R.string.hero_via_keybox)
        state.path == IntegrityPath.PROFILE -> stringResource(
            R.string.hero_via_profile,
            state.pif.stored?.profile?.model.orEmpty(),
        )
        else -> stringResource(R.string.hero_via_none)
    }
}

@Composable
private fun NextStep(
    state: IntegrityUiState,
    onFix: (Issue) -> Unit,
    onRestart: () -> Unit,
    onRunCheck: () -> Unit,
) {
    val issue = state.issue
    when {
        issue != null -> Step(
            text = state.pif.probeProgress ?: stringResource(issue.message()),
            action = stringResource(issue.action()),
            busy = (issue == Issue.WEAK_VERDICT || issue == Issue.STALE_PROFILE) && state.pif.updating,
        ) { onFix(issue) }
        state.restartPending -> Step(
            stringResource(R.string.restart_pending),
            stringResource(R.string.restart_apply),
            Icons.Rounded.RestartAlt,
            onClick = onRestart,
        )
        else -> Step(
            stringResource(if (state.check.report == null) R.string.hero_verify_hint else R.string.hero_verify_again_hint),
            stringResource(if (state.check.report == null) R.string.check_run else R.string.check_run_again),
            busy = state.check.running,
            onClick = onRunCheck,
        )
    }
}

@Composable
private fun Step(
    text: String,
    action: String,
    icon: ImageVector? = null,
    busy: Boolean = false,
    onClick: () -> Unit,
) {
    Surface(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
    ) {
        Row(
            Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            FilledTonalButton(onClick, shape = CircleShape, enabled = !busy) {
                if (busy) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    icon?.let { Icon(it, null, Modifier.size(18.dp)) }
                    Text(action, Modifier.padding(start = if (icon != null) 8.dp else 0.dp))
                }
            }
        }
    }
}

private fun Issue.message() = when (this) {
    Issue.KEYBOX_REVOKED -> R.string.issue_keybox_revoked
    Issue.KEYBOX_EXPIRED -> R.string.issue_keybox_expired
    Issue.WEAK_VERDICT -> R.string.issue_weak_verdict
    Issue.STALE_PROFILE -> R.string.issue_stale_profile
}

private fun Issue.action() = when (this) {
    Issue.KEYBOX_REVOKED, Issue.KEYBOX_EXPIRED -> R.string.keybox_replace
    Issue.WEAK_VERDICT -> R.string.pif_smart_fix_action
    Issue.STALE_PROFILE -> R.string.pif_smart_fix_action
}

internal fun Tier.label() = when (this) {
    Tier.NONE -> R.string.tier_none
    Tier.BASIC -> R.string.tier_basic
    Tier.DEVICE -> R.string.tier_device
    Tier.STRONG -> R.string.tier_strong
}

@Composable
private fun TierSteps(verdict: PlayStoreVerdict.Success?) {
    val steps = listOf(
        Triple(Tier.BASIC, verdict?.meetsBasic == true, R.string.tier_basic),
        Triple(Tier.DEVICE, verdict?.meetsDevice == true, R.string.tier_device),
        Triple(Tier.STRONG, verdict?.meetsStrong == true, R.string.tier_strong),
    )
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        steps.forEachIndexed { i, (_, on, labelRes) ->
            val fill by animateColorAsState(
                if (on) colors.primary else colors.surface.copy(alpha = 0.6f),
                label = "step",
            )
            Surface(
                Modifier.weight(1f).height(38.dp),
                shape = RoundedCornerShape(
                    topStart = if (i == 0) 19.dp else 6.dp,
                    bottomStart = if (i == 0) 19.dp else 6.dp,
                    topEnd = if (i == steps.lastIndex) 19.dp else 6.dp,
                    bottomEnd = if (i == steps.lastIndex) 19.dp else 6.dp,
                ),
                color = fill,
                contentColor = if (on) colors.onPrimary else colors.onSurfaceVariant,
            ) {
                Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    if (on) Icon(Icons.Rounded.Check, null, Modifier.size(16.dp))
                    Text(
                        stringResource(labelRes),
                        Modifier.padding(start = if (on) 4.dp else 0.dp),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Composable
private fun ReportDetails(report: IntegrityReport) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when (val v = report.playVerdict) {
            is PlayStoreVerdict.Success -> {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        stringResource(R.string.play_report_section),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        var showRaw by rememberSaveable { mutableStateOf(false) }
                        TextButton(onClick = { showRaw = true }) {
                            Text(stringResource(R.string.play_raw_verdict), style = MaterialTheme.typography.labelSmall)
                        }
                        IconButton(
                            onClick = {
                                val cm = context.getSystemService(ClipboardManager::class.java)
                                cm?.setPrimaryClip(ClipData.newPlainText("Play Integrity", v.formattedReport()))
                                Toast.makeText(context, R.string.play_report_copied, Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(Icons.Rounded.ContentCopy, stringResource(R.string.play_report_copy), Modifier.size(18.dp))
                        }
                        if (showRaw) {
                            val rawJson = org.json.JSONObject().apply {
                                put("tier", v.tier.name)
                                put("labels", org.json.JSONArray(v.labels))
                                put("labelsRaw", v.labelsRaw)
                                put("fingerprint", v.fingerprint)
                                put("brand", v.brand)
                                put("device", v.device)
                                put("model", v.model)
                                put("testId", v.testId)
                                put("checkedAt", v.checkedAt)
                                put("playProtectCert", v.playProtectCert.name)
                                put("playProtectCertHealed", v.playProtectCertHealed)
                            }.toString(2)
                            androidx.compose.material3.AlertDialog(
                                onDismissRequest = { showRaw = false },
                                title = { Text(stringResource(R.string.play_raw_verdict_title)) },
                                text = {
                                    Text(
                                        rawJson,
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    )
                                },
                                confirmButton = {
                                    TextButton(onClick = {
                                        val cm = context.getSystemService(ClipboardManager::class.java)
                                        cm?.setPrimaryClip(ClipData.newPlainText("Play Integrity JSON", rawJson))
                                        Toast.makeText(context, R.string.play_report_copied, Toast.LENGTH_SHORT).show()
                                        showRaw = false
                                    }) { Text(stringResource(R.string.play_report_copy)) }
                                },
                                dismissButton = {
                                    TextButton(onClick = { showRaw = false }) { Text(stringResource(R.string.cancel)) }
                                },
                            )
                        }
                    }
                }
                ReportField(
                    stringResource(R.string.play_field_labels),
                    v.labelsRaw.ifEmpty { v.labels.toString() },
                    monospace = true,
                )
                if (v.fingerprint.isNotEmpty()) {
                    ReportField(stringResource(R.string.play_field_fingerprint), v.fingerprint, monospace = true)
                }
                val identity = listOf(v.brand, v.device, v.model).filter { it.isNotEmpty() }.joinToString(" · ")
                if (identity.isNotEmpty()) {
                    ReportField(stringResource(R.string.play_field_device), identity)
                }
                if (v.testId.isNotEmpty()) {
                    ReportField(stringResource(R.string.play_field_test_id), v.testId, monospace = true)
                }
                if (v.playProtectCert != PlayProtectCert.UNKNOWN) {
                    val certText = when (v.playProtectCert) {
                        PlayProtectCert.CERTIFIED -> stringResource(
                            if (v.playProtectCertHealed) R.string.play_protect_cert_healed
                            else R.string.play_protect_cert_certified,
                        )
                        PlayProtectCert.UNCERTIFIED -> stringResource(R.string.play_protect_cert_uncertified)
                        PlayProtectCert.UNAVAILABLE, PlayProtectCert.UNKNOWN ->
                            stringResource(R.string.play_protect_cert_unavailable)
                    }
                    ReportField(stringResource(R.string.play_field_protect_cert), certText)
                }
            }
            is PlayStoreVerdict.Failure -> {
                Text(
                    stringResource(R.string.play_report_section),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.error,
                )
                StatusLine(
                    Icons.Rounded.Error,
                    Tone.BAD,
                    context.describe(v),
                    detail = if (v.code != 0) "Code ${v.code}" else null,
                )
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

        Text(
            stringResource(R.string.check_local_section),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            report.checks.forEach { result ->
                val (icon, tone) = when (result.state) {
                    CheckState.PASS -> Icons.Rounded.CheckCircle to Tone.GOOD
                    CheckState.FAIL -> Icons.Rounded.Error to Tone.BAD
                    CheckState.UNKNOWN -> Icons.Rounded.Info to Tone.NEUTRAL
                }
                StatusLine(
                    icon,
                    tone,
                    stringResource(result.check.title()),
                    detail = context.detail(result)
                        ?: if (result.state == CheckState.UNKNOWN) stringResource(R.string.check_unknown) else null,
                )
            }
        }
    }
}

@Composable
private fun ReportField(label: String, value: String, monospace: Boolean = false) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            label,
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
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun Panel(content: @Composable () -> Unit) {
    Surface(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = LarasSurfaces.card,
    ) {
        Column(Modifier.padding(16.dp)) { content() }
    }
}
