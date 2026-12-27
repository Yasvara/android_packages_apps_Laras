/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.laras.data.integrity

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemProperties
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PublicKey
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.interfaces.ECPublicKey
import java.security.interfaces.RSAPublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.RSAKeyGenParameterSpec
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Inspection source mode: Live TEE, Live StrongBox, Active Installed Keybox API, or Imported file. */
enum class AttestationMode { LIVE_TEE, LIVE_STRONGBOX, ACTIVE_KEYBOX, IMPORTED }

/** Cryptographic probe algorithm & KeyMint attestation flow for live probes. */
enum class AttestAlgorithm(val label: String) {
    EC_P256("EC P-256"),
    RSA_2048("RSA 2048"),
    ATTEST_KEY_EC("Attest Key (KeyMint)"),
}

/** Classification of the chain's root public key (mirrors VisionR1 KeyAttestation). */
enum class RootKeyStatus {
    GOOGLE,
    GOOGLE_RKP,
    AOSP,
    KNOX,
    OEM,
    UNKNOWN,
    FAILED,
    NULL,
}

/** Per-certificate verification status (mirrors VisionR1 CertificateInfo). */
enum class CertVerifyStatus { NORMAL, REVOKED, EXPIRED, SIGN_INVALID, UNKNOWN }

/** Audit finding severity for the extended KeyAttestation Audit engine. */
enum class AuditSeverity { PASS, WARN, FAIL, INFO }

data class AuditFinding(
    val id: String,
    val severity: AuditSeverity,
    val title: String,
    val detail: String,
)

data class RkpProvisioningInfo(
    val certsIssued: Int?,
    val manufacturer: String?,
)

data class AttestationPackageEntry(
    val packageName: String,
    val version: Long,
)

data class AttestationAppIdInfo(
    val packages: List<AttestationPackageEntry>,
    val signatureDigestsHex: List<String>,
)

data class RootOfTrustInfo(
    val verifiedBootKeyHex: String,
    val verifiedBootKeyAllZero: Boolean,
    val deviceLocked: Boolean,
    val verifiedBootState: Int,
    val verifiedBootStateName: String,
    val verifiedBootHashHex: String?,
)

/** Complete parsed AuthorizationList (TEE-enforced or Software-enforced). */
data class FullAuthList(
    val purposes: List<String> = emptyList(),
    val algorithm: String? = null,
    val keySize: Int? = null,
    val digests: List<String> = emptyList(),
    val paddings: List<String> = emptyList(),
    val ecCurve: String? = null,
    val rsaPublicExponent: Long? = null,
    val rollbackResistance: Boolean = false,
    val earlyBootOnly: Boolean = false,
    val activeDateTime: Long? = null,
    val originationExpireDateTime: Long? = null,
    val usageExpireDateTime: Long? = null,
    val usageCountLimit: Int? = null,
    val noAuthRequired: Boolean = false,
    val userAuthType: String? = null,
    val authTimeout: Int? = null,
    val allowWhileOnBody: Boolean = false,
    val trustedUserPresenceRequired: Boolean = false,
    val trustedConfirmationRequired: Boolean = false,
    val unlockedDeviceRequired: Boolean = false,
    val allApplications: Boolean = false,
    val creationDateTime: Long? = null,
    val origin: String? = null,
    val rootOfTrust: RootOfTrustInfo? = null,
    val osVersionRaw: Int? = null,
    val osVersionFormatted: String? = null,
    val osPatchLevelRaw: Int? = null,
    val osPatchLevelFormatted: String? = null,
    val vendorPatchLevelRaw: Int? = null,
    val vendorPatchLevelFormatted: String? = null,
    val bootPatchLevelRaw: Int? = null,
    val bootPatchLevelFormatted: String? = null,
    val attestationAppId: AttestationAppIdInfo? = null,
    val brand: String? = null,
    val device: String? = null,
    val product: String? = null,
    val serialNumber: String? = null,
    val imei: String? = null,
    val secondImei: String? = null,
    val meid: String? = null,
    val manufacturer: String? = null,
    val model: String? = null,
    val deviceUniqueAttestation: Boolean = false,
    val identityCredentialKey: Boolean = false,
    val moduleHashHex: String? = null,
    val extraTags: Map<Int, String> = emptyMap(),
) {
    /** Compact display pairs for the UI AuthList viewer. */
    fun toDisplayRows(): List<Pair<String, String>> = buildList {
        algorithm?.let { add("Algorithm" to it) }
        keySize?.let { add("Key Size" to "$it bits") }
        ecCurve?.let { add("EC Curve" to it) }
        rsaPublicExponent?.let { add("RSA Exponent" to it.toString()) }
        if (purposes.isNotEmpty()) add("Purposes" to purposes.joinToString(", "))
        if (digests.isNotEmpty()) add("Digests" to digests.joinToString(", "))
        if (paddings.isNotEmpty()) add("Paddings" to paddings.joinToString(", "))
        origin?.let { add("Origin" to it) }
        osVersionFormatted?.let { add("OS Version" to "$it ($osVersionRaw)") }
        osPatchLevelFormatted?.let { add("OS Patch Level" to it) }
        vendorPatchLevelFormatted?.let { add("Vendor Patch Level" to it) }
        bootPatchLevelFormatted?.let { add("Boot Patch Level" to it) }
        creationDateTime?.let { add("Creation Time" to formatUtcMillis(it)) }
        activeDateTime?.let { add("Active Time" to formatUtcMillis(it)) }
        originationExpireDateTime?.let { add("Origination Expire" to formatUtcMillis(it)) }
        usageExpireDateTime?.let { add("Usage Expire" to formatUtcMillis(it)) }
        usageCountLimit?.let { add("Usage Limit" to it.toString()) }
        if (noAuthRequired) add("No Auth Required" to "true")
        userAuthType?.let { add("User Auth Type" to it) }
        authTimeout?.let { add("Auth Timeout" to "${it}s") }
        if (rollbackResistance) add("Rollback Resistance" to "true")
        if (earlyBootOnly) add("Early Boot Only" to "true")
        if (allowWhileOnBody) add("Allow While On Body" to "true")
        if (trustedUserPresenceRequired) add("Trusted Presence" to "true")
        if (trustedConfirmationRequired) add("Trusted Confirmation" to "true")
        if (unlockedDeviceRequired) add("Unlocked Device Req" to "true")
        if (allApplications) add("All Applications" to "true")
        if (deviceUniqueAttestation) add("Device Unique Attest" to "true")
        if (identityCredentialKey) add("Identity Credential" to "true")
        brand?.let { add("Attest Brand" to it) }
        device?.let { add("Attest Device" to it) }
        product?.let { add("Attest Product" to it) }
        manufacturer?.let { add("Attest Manufacturer" to it) }
        model?.let { add("Attest Model" to it) }
        serialNumber?.let { add("Serial Number" to it) }
        imei?.let { add("IMEI" to it) }
        secondImei?.let { add("IMEI 2" to it) }
        meid?.let { add("MEID" to it) }
        moduleHashHex?.let { add("Module Hash" to it) }
        attestationAppId?.let { appId ->
            if (appId.packages.isNotEmpty()) {
                add("App Packages" to appId.packages.joinToString("\n") { "${it.packageName} (v${it.version})" })
            }
            if (appId.signatureDigestsHex.isNotEmpty()) {
                add("App Signer SHA-256" to appId.signatureDigestsHex.joinToString("\n"))
            }
        }
        extraTags.forEach { (tag, hex) -> add("Tag $tag" to hex) }
    }
}

/** Full parsed KeyDescription extension (OID 1.3.6.1.4.1.11129.2.1.17). */
data class FullAttestation(
    val attestationVersion: Int,
    val attestationSecurityLevel: Int,
    val keyMasterVersion: Int,
    val keyMasterSecurityLevel: Int,
    val challengeBytes: ByteArray,
    val uniqueIdBytes: ByteArray,
    val softwareEnforced: FullAuthList,
    val teeEnforced: FullAuthList,
) {
    val attestationSecurityLabel: String get() = KeyAttestationInspector.securityLevelName(attestationSecurityLevel)
    val keyMasterSecurityLabel: String get() = KeyAttestationInspector.securityLevelName(keyMasterSecurityLevel)
    val attestationVersionLabel: String get() = KeyAttestationInspector.versionName(attestationVersion)
    val keyMasterVersionLabel: String get() = KeyAttestationInspector.versionName(keyMasterVersion)

    val challengeDisplay: String
        get() {
            if (challengeBytes.isEmpty()) return "(empty)"
            val utf8 = String(challengeBytes, Charsets.UTF_8)
            val printable = utf8.all { it.code in 0x20..0x7E }
            return if (printable) "\"$utf8\" (${challengeBytes.size}B)"
            else "${challengeBytes.toHex()} (${challengeBytes.size}B)"
        }

    val effectiveRootOfTrust: RootOfTrustInfo?
        get() = teeEnforced.rootOfTrust ?: softwareEnforced.rootOfTrust

    val effectiveOsPatchRaw: Int?
        get() = teeEnforced.osPatchLevelRaw ?: softwareEnforced.osPatchLevelRaw

    val effectiveVendorPatchRaw: Int?
        get() = teeEnforced.vendorPatchLevelRaw ?: softwareEnforced.vendorPatchLevelRaw

    val effectiveBootPatchRaw: Int?
        get() = teeEnforced.bootPatchLevelRaw ?: softwareEnforced.bootPatchLevelRaw
}

/** Detailed inspection record for a single X.509 certificate in a chain. */
data class InspectedCert(
    val index: Int,
    val roleLabel: String,
    val subject: String,
    val issuer: String,
    val serialHex: String,
    val notBeforeMs: Long,
    val notAfterMs: Long,
    val daysUntilExpiry: Long,
    val publicKeySummary: String,
    val sigAlgName: String,
    val sha256Hex: String,
    val status: CertVerifyStatus,
    val revocationReason: String?,
    val signatureError: String?,
    val attestation: FullAttestation?,
    val provisioningInfo: RkpProvisioningInfo?,
    val pem: String,
    val basicConstraints: String = "",
    val keyUsage: List<String> = emptyList(),
    val skiHex: String? = null,
    val akiHex: String? = null,
    val extensionOids: List<String> = emptyList(),
)

/** Complete KeyAttestation + Extended Audit result for one inspection run. */
data class KeyAttestationInspection(
    val mode: AttestationMode,
    val inspectedAtMs: Long,
    val label: String,
    val rootStatus: RootKeyStatus,
    val chainOrigin: ChainOrigin?,
    val strongBoxSupported: Boolean,
    val crlChecked: Boolean,
    val certs: List<InspectedCert>,
    val leafAttestation: FullAttestation?,
    val rkpInfo: RkpProvisioningInfo?,
    val activeKeyboxInfo: AttestationService.RemoteInfo?,
    val runtimeStatus: AttestationService.RuntimeStatus?,
    val activePif: PifProfile?,
    val keyboxChainCount: Int,
    val findings: List<AuditFinding>,
    val error: String? = null,
    val algorithm: AttestAlgorithm = AttestAlgorithm.EC_P256,
    val includeDeviceProps: Boolean = false,
    val signVerifyPassed: Boolean? = null,
    val signVerifyDetail: String? = null,
    val rustValidation: AttestationService.InspectResult? = null,
    val importedRawXml: String? = null,
    val environmentAudit: EnvironmentAuditReport? = null,
) {
    val passCount get() = findings.count { it.severity == AuditSeverity.PASS }
    val warnCount get() = findings.count { it.severity == AuditSeverity.WARN }
    val failCount get() = findings.count { it.severity == AuditSeverity.FAIL }

    fun toPemChain(): String = certs.joinToString("\n") { it.pem.trim() } + "\n"

    fun toAuditReportText(): String = buildString {
        appendLine("=== Yasvara Laras KeyAttestation & Audit Report ===")
        appendLine("Timestamp: ${formatUtcMillis(inspectedAtMs)}")
        appendLine("Mode: $mode ($label)")
        appendLine("Root Key: $rootStatus")
        chainOrigin?.let { appendLine("Chain Origin: $it") }
        appendLine("StrongBox Hardware: $strongBoxSupported | CRL Checked: $crlChecked")
        appendLine("Audit Summary: $passCount PASS, $warnCount WARN, $failCount FAIL")
        error?.let { appendLine("Error: $it") }
        appendLine()

        runtimeStatus?.let { st ->
            appendLine("--- Engine Runtime API (AttestationService) ---")
            appendLine("Keybox Loaded: ${st.keyboxLoaded} | TrickyStore: ${st.trickystoreEnabled} | PIF: ${st.pifEnabled}")
            appendLine("Boot Digest Ready: ${st.bootDigestReady} (source=${st.bootSource})")
            if (st.rkpManufacturer.isNotEmpty()) appendLine("RKP Manufacturer: ${st.rkpManufacturer}")
            appendLine("Purge Generation: ${st.purgeGen}")
            appendLine()
        }

        activeKeyboxInfo?.let { kb ->
            appendLine("--- Active Keybox API ---")
            appendLine("Algorithm: ${kb.algorithm} | Chain Length: ${kb.chainLength} | Private Key: ${kb.hasPrivateKey}")
            appendLine("Serial: ${kb.serialHex}")
            appendLine("Issuer: ${kb.issuer}")
            appendLine("Expires: ${formatUtcMillis(kb.notAfter)}")
            if (kb.rkpManufacturer.isNotEmpty()) appendLine("RKP: ${kb.rkpManufacturer} (${kb.rkpCertStatus}, vb=${kb.rkpVbState})")
            appendLine()
        }

        activePif?.let { p ->
            appendLine("--- Active PIF Profile ---")
            appendLine("Model: ${p.model} (${p.device}) | Patch: ${p.securityPatch} | Release: ${p.release}")
            appendLine("Fingerprint: ${p.fingerprint}")
            appendLine()
        }

        appendLine("--- Audit Findings ---")
        for (f in findings) {
            appendLine("[${f.severity}] ${f.title}: ${f.detail}")
        }
        appendLine()

        leafAttestation?.let { att ->
            appendLine("--- Attestation Extension (KeyDescription) ---")
            appendLine("Attestation Version: ${att.attestationVersionLabel} (${att.attestationVersion})")
            appendLine("Attestation Security: ${att.attestationSecurityLabel}")
            appendLine("KeyMint/Keymaster Version: ${att.keyMasterVersionLabel} (${att.keyMasterVersion})")
            appendLine("KeyMint/Keymaster Security: ${att.keyMasterSecurityLabel}")
            appendLine("Challenge: ${att.challengeDisplay}")
            att.effectiveRootOfTrust?.let { rot ->
                appendLine("Root of Trust: locked=${rot.deviceLocked}, state=${rot.verifiedBootStateName}")
                appendLine("  VerifiedBootKey: ${rot.verifiedBootKeyHex}")
                rot.verifiedBootHashHex?.let { appendLine("  VerifiedBootHash: $it") }
            }
            val teeRows = att.teeEnforced.toDisplayRows()
            if (teeRows.isNotEmpty()) {
                appendLine("TEE Enforced:")
                teeRows.forEach { (k, v) -> appendLine("  $k: $v") }
            }
            val swRows = att.softwareEnforced.toDisplayRows()
            if (swRows.isNotEmpty()) {
                appendLine("Software Enforced:")
                swRows.forEach { (k, v) -> appendLine("  $k: $v") }
            }
            appendLine()
        }

        appendLine("--- Certificate Chain (${certs.size}) ---")
        for (c in certs) {
            appendLine("[${c.index}] ${c.roleLabel} | Status=${c.status}${c.revocationReason?.let { " ($it)" }.orEmpty()}")
            appendLine("  Subject: ${c.subject}")
            appendLine("  Issuer:  ${c.issuer}")
            appendLine("  Serial:  ${c.serialHex}")
            appendLine("  Valid:   ${formatUtcMillis(c.notBeforeMs)} -> ${formatUtcMillis(c.notAfterMs)} (${c.daysUntilExpiry}d)")
            appendLine("  Key:     ${c.publicKeySummary} | SigAlg: ${c.sigAlgName}")
            appendLine("  SHA-256: ${c.sha256Hex}")
            c.provisioningInfo?.let { p ->
                appendLine("  RKP ProvisioningInfo: manufacturer=${p.manufacturer}, certsIssued=${p.certsIssued}")
            }
            c.signatureError?.let { appendLine("  Verify Error: $it") }
        }
    }

    fun toAuditReportJson(): String {
        val root = JSONObject()
        root.put("timestamp", inspectedAtMs)
        root.put("mode", mode.name)
        root.put("label", label)
        root.put("rootStatus", rootStatus.name)
        chainOrigin?.let { root.put("chainOrigin", it.name) }
        root.put("strongBoxSupported", strongBoxSupported)
        root.put("crlChecked", crlChecked)
        root.put("summary", JSONObject().put("pass", passCount).put("warn", warnCount).put("fail", failCount))
        error?.let { root.put("error", it) }

        runtimeStatus?.let { st ->
            root.put("runtimeStatus", JSONObject()
                .put("bootDigestReady", st.bootDigestReady)
                .put("bootSource", st.bootSource)
                .put("keyboxLoaded", st.keyboxLoaded)
                .put("rkpManufacturer", st.rkpManufacturer)
                .put("pifEnabled", st.pifEnabled)
                .put("trickystoreEnabled", st.trickystoreEnabled)
                .put("purgeGen", st.purgeGen))
        }
        activeKeyboxInfo?.let { kb ->
            root.put("activeKeybox", JSONObject()
                .put("algorithm", kb.algorithm)
                .put("serialHex", kb.serialHex)
                .put("issuer", kb.issuer)
                .put("notAfter", kb.notAfter)
                .put("chainLength", kb.chainLength)
                .put("hasPrivateKey", kb.hasPrivateKey)
                .put("rkpManufacturer", kb.rkpManufacturer)
                .put("rkpCertStatus", kb.rkpCertStatus)
                .put("rkpVbState", kb.rkpVbState))
        }
        activePif?.let { p -> root.put("activePif", JSONObject(p.allFields())) }

        val findingsArr = JSONArray()
        for (f in findings) {
            findingsArr.put(JSONObject()
                .put("id", f.id)
                .put("severity", f.severity.name)
                .put("title", f.title)
                .put("detail", f.detail))
        }
        root.put("findings", findingsArr)

        val certsArr = JSONArray()
        for (c in certs) {
            certsArr.put(JSONObject()
                .put("index", c.index)
                .put("role", c.roleLabel)
                .put("subject", c.subject)
                .put("issuer", c.issuer)
                .put("serialHex", c.serialHex)
                .put("notBefore", c.notBeforeMs)
                .put("notAfter", c.notAfterMs)
                .put("daysUntilExpiry", c.daysUntilExpiry)
                .put("publicKey", c.publicKeySummary)
                .put("sigAlg", c.sigAlgName)
                .put("basicConstraints", c.basicConstraints)
                .put("keyUsage", JSONArray(c.keyUsage))
                .put("extensionOids", JSONArray(c.extensionOids))
                .put("sha256", c.sha256Hex)
                .put("status", c.status.name)
                .apply {
                    c.skiHex?.let { put("ski", it) }
                    c.akiHex?.let { put("aki", it) }
                    c.revocationReason?.let { put("revocationReason", it) }
                    c.signatureError?.let { put("signatureError", it) }
                    c.provisioningInfo?.let {
                        put("rkpProvisioningInfo", JSONObject()
                            .put("manufacturer", it.manufacturer)
                            .put("certsIssued", it.certsIssued))
                    }
                })
        }
        root.put("certificates", certsArr)
        root.put("algorithm", algorithm.name)
        root.put("includeDeviceProps", includeDeviceProps)
        signVerifyPassed?.let {
            root.put("signVerify", JSONObject().put("passed", it).put("detail", signVerifyDetail.orEmpty()))
        }
        rustValidation?.let { rv ->
            root.put("rustKeyboxValidation", JSONObject()
                .put("valid", rv.valid)
                .put("error", rv.error)
                .put("rkpManufacturer", rv.rkpManufacturer))
        }
        environmentAudit?.let { root.put("environmentAudit", it.toJson()) }
        return root.toString(2)
    }
}

/**
 * Full KeyAttestation inspector (complete VisionR1 KeyAttestation feature parity) +
 * Yasvara Extended Audit engine that cross-checks attestation claims against the live
 * `AttestationService` API, active Keybox, active PIF profile, and host system properties.
 */
class KeyAttestationInspector(
    private val context: Context,
    private val keybox: KeyboxRepository,
    private val pif: PifRepository,
) {
    private val revocationFeed = RevocationFeed(context)

    val strongBoxSupported: Boolean
        get() = context.packageManager.hasSystemFeature(PackageManager.FEATURE_STRONGBOX_KEYSTORE)

    /** Run live hardware attestation (TEE or StrongBox) and full audit. */
    suspend fun inspectLive(
        strongBox: Boolean = false,
        forceCrl: Boolean = true,
        algorithm: AttestAlgorithm = AttestAlgorithm.EC_P256,
        includeDeviceProps: Boolean = false,
        customChallenge: String = "",
    ): KeyAttestationInspection = withContext(Dispatchers.IO) {
        val mode = if (strongBox) AttestationMode.LIVE_STRONGBOX else AttestationMode.LIVE_TEE
        val suffix = buildString {
            append(algorithm.label)
            if (includeDeviceProps) append(" · ID")
        }
        val label = if (strongBox) "Live StrongBox ($suffix)" else "Live TEE ($suffix)"
        val challenge = if (customChallenge.isNotBlank()) {
            customChallenge.trim().toByteArray(Charsets.UTF_8)
        } else {
            ByteArray(32).also { SecureRandom().nextBytes(it) }
        }
        val probe = try {
            generateAttestedChain(challenge, strongBox, algorithm, includeDeviceProps)
        } catch (e: Exception) {
            return@withContext errorInspection(
                mode = mode,
                label = label,
                error = "${e.javaClass.simpleName}: ${e.message ?: "Attestation failed"}",
                algorithm = algorithm,
                includeDeviceProps = includeDeviceProps,
            )
        }
        analyzeChain(
            mode = mode,
            label = label,
            rawChain = probe.chain,
            expectedChallenge = challenge,
            expectedPubKey = probe.publicKeyEncoded,
            forceCrl = forceCrl,
            algorithm = algorithm,
            includeDeviceProps = includeDeviceProps,
            signVerifyPassed = probe.signVerifyPassed,
            signVerifyDetail = probe.signVerifyDetail,
        )
    }

    /**
     * Directly calls `AttestationService.info()`, `AttestationService.status()`, and
     * `KeyboxRepository.chains()` to inspect & audit the currently installed keybox.
     */
    suspend fun inspectActiveKeybox(
        chainIndex: Int = 0,
        forceCrl: Boolean = true,
    ): KeyAttestationInspection = withContext(Dispatchers.IO) {
        val chains = keybox.chains()
        val remoteInfo = AttestationService.info()
        if (chains.isEmpty()) {
            return@withContext errorInspection(
                mode = AttestationMode.ACTIVE_KEYBOX,
                label = "Active Keybox",
                error = if (remoteInfo == null) "No active keybox installed."
                else "Active keybox reported by service (${remoteInfo.algorithm}), but public chain XML is empty.",
            )
        }
        val safeIndex = chainIndex.coerceIn(0, chains.lastIndex)
        val chain = chains[safeIndex]
        val alg = chain.firstOrNull()?.publicKey?.algorithm ?: remoteInfo?.algorithm ?: "KEYBOX"
        val label = "Active Keybox #${safeIndex + 1}/${chains.size} ($alg)"
        analyzeChain(
            mode = AttestationMode.ACTIVE_KEYBOX,
            label = label,
            rawChain = chain,
            expectedChallenge = null,
            expectedPubKey = null,
            forceCrl = forceCrl,
            keyboxChainCountOverride = chains.size,
        )
    }

    /** Inspects an imported `keybox.xml`, `.pem`, `.cer`, `.crt`, or `.der` certificate chain. */
    suspend fun inspectImportedBytes(
        bytes: ByteArray,
        fileName: String,
        forceCrl: Boolean = true,
    ): KeyAttestationInspection = withContext(Dispatchers.IO) {
        val rawText = runCatching { String(bytes, Charsets.UTF_8) }.getOrNull()
        val isXml = rawText != null && (rawText.contains("<AndroidAttestation", ignoreCase = true) ||
            rawText.contains("<Keybox", ignoreCase = true))
        val rustVal = if (isXml && rawText != null) {
            AttestationService.inspectKeybox(rawText, requirePrivateKey = true)
        } else {
            null
        }
        val chain = parseCertificatesFromBytes(bytes)
        if (chain.isEmpty()) {
            return@withContext errorInspection(
                mode = AttestationMode.IMPORTED,
                label = fileName,
                error = "No valid X.509 certificates found in $fileName.",
            )
        }
        analyzeChain(
            mode = AttestationMode.IMPORTED,
            label = fileName,
            rawChain = chain,
            expectedChallenge = null,
            expectedPubKey = null,
            forceCrl = forceCrl,
            rustValidation = rustVal,
            importedRawXml = if (isXml) rawText else null,
        )
    }

    private suspend fun analyzeChain(
        mode: AttestationMode,
        label: String,
        rawChain: List<X509Certificate>,
        expectedChallenge: ByteArray?,
        expectedPubKey: ByteArray?,
        forceCrl: Boolean,
        keyboxChainCountOverride: Int? = null,
        algorithm: AttestAlgorithm = AttestAlgorithm.EC_P256,
        includeDeviceProps: Boolean = false,
        signVerifyPassed: Boolean? = null,
        signVerifyDetail: String? = null,
        rustValidation: AttestationService.InspectResult? = null,
        importedRawXml: String? = null,
    ): KeyAttestationInspection {
        val sorted = sortCertChain(rawChain)
        val revokedMap = revocationFeed.checkEach(sorted, force = forceCrl)
        val crlChecked = revokedMap != null
        val now = System.currentTimeMillis()

        val inspectedCerts = ArrayList<InspectedCert>(sorted.size)
        var chainSigValid = true
        // Verify root-to-leaf (same as VisionR1 CertificateInfo.parse)
        val sigErrors = arrayOfNulls<String>(sorted.size)
        for (i in sorted.lastIndex downTo 0) {
            val cert = sorted[i]
            val signer = if (i == sorted.lastIndex) cert else sorted[i + 1]
            try {
                cert.verify(signer.publicKey)
            } catch (e: Exception) {
                sigErrors[i] = e.message ?: e.javaClass.simpleName
                if (i != sorted.lastIndex) chainSigValid = false
            }
        }

        var leafAttestation: FullAttestation? = null
        var rkpInfo: RkpProvisioningInfo? = null

        for (i in sorted.indices) {
            val cert = sorted[i]
            val att = parseFullAttestation(cert)
            if (i == 0 && att != null) leafAttestation = att
            val prov = parseProvisioningInfo(cert)
            if (prov != null && rkpInfo == null) rkpInfo = prov

            val revReason = revokedMap?.get(cert.serialNumber)
            val expired = now < cert.notBefore.time || now > cert.notAfter.time
            val sigErr = sigErrors[i]
            val status = when {
                revReason != null -> CertVerifyStatus.REVOKED
                sigErr != null -> CertVerifyStatus.SIGN_INVALID
                expired -> CertVerifyStatus.EXPIRED
                else -> CertVerifyStatus.NORMAL
            }
            val role = when {
                sorted.size == 1 -> "Certificate"
                i == 0 -> "Leaf"
                i == sorted.lastIndex -> "Root CA"
                else -> "Intermediate #$i"
            }
            val daysRemaining = ChronoUnit.DAYS.between(
                LocalDate.now(),
                cert.notAfter.toInstant().atZone(java.time.ZoneOffset.UTC).toLocalDate(),
            )
            inspectedCerts += InspectedCert(
                index = i,
                roleLabel = role,
                subject = cert.subjectX500Principal.name,
                issuer = cert.issuerX500Principal.name,
                serialHex = cert.serialNumber.toString(16).lowercase(Locale.US),
                notBeforeMs = cert.notBefore.time,
                notAfterMs = cert.notAfter.time,
                daysUntilExpiry = daysRemaining,
                publicKeySummary = summarizePublicKey(cert.publicKey),
                sigAlgName = cert.sigAlgName,
                sha256Hex = sha256Hex(cert.encoded),
                status = status,
                revocationReason = revReason,
                signatureError = sigErr,
                attestation = att,
                provisioningInfo = prov,
                pem = toPem(cert),
                basicConstraints = formatBasicConstraints(cert),
                keyUsage = formatKeyUsage(cert),
                skiHex = extractKeyIdHex(cert, "2.5.29.14"),
                akiHex = extractKeyIdHex(cert, "2.5.29.35"),
                extensionOids = extractExtensionOids(cert),
            )
        }

        val rootCert = sorted.lastOrNull()
        val rootStatus = when {
            rootCert == null -> RootKeyStatus.NULL
            !chainSigValid -> RootKeyStatus.FAILED
            else -> classifyRootPublicKey(context, rootCert.publicKey)
        }

        val activeKeyboxInfo = AttestationService.info()
        val runtimeStatus = AttestationService.status()
        val activePif = pif.current()?.profile
        val keyboxChains = keybox.chains()
        val envAudit = runCatching { EnvironmentAudit.run(context) }.getOrNull()
        val chainOrigin = if (mode == AttestationMode.LIVE_TEE || mode == AttestationMode.LIVE_STRONGBOX) {
            if (isFromKeybox(sorted, keyboxChains)) ChainOrigin.KEYBOX else ChainOrigin.DEVICE
        } else if (mode == AttestationMode.ACTIVE_KEYBOX) {
            ChainOrigin.KEYBOX
        } else {
            null
        }

        val findings = buildAuditFindings(
            mode = mode,
            certs = inspectedCerts,
            rootStatus = rootStatus,
            chainOrigin = chainOrigin,
            leafAttestation = leafAttestation,
            rkpInfo = rkpInfo,
            expectedChallenge = expectedChallenge,
            expectedPubKey = expectedPubKey,
            leafCert = sorted.firstOrNull(),
            crlChecked = crlChecked,
            activeKeyboxInfo = activeKeyboxInfo,
            runtimeStatus = runtimeStatus,
            activePif = activePif,
            keyboxChains = keyboxChains,
            includeDeviceProps = includeDeviceProps,
            signVerifyPassed = signVerifyPassed,
            signVerifyDetail = signVerifyDetail,
            rustValidation = rustValidation,
            patchOverrides = envAudit?.patchOverrides.orEmpty(),
        )

        return KeyAttestationInspection(
            mode = mode,
            inspectedAtMs = now,
            label = label,
            rootStatus = rootStatus,
            chainOrigin = chainOrigin,
            strongBoxSupported = strongBoxSupported,
            crlChecked = crlChecked,
            certs = inspectedCerts,
            leafAttestation = leafAttestation,
            rkpInfo = rkpInfo,
            activeKeyboxInfo = activeKeyboxInfo,
            runtimeStatus = runtimeStatus,
            activePif = activePif,
            keyboxChainCount = keyboxChainCountOverride ?: keyboxChains.size,
            findings = findings,
            algorithm = algorithm,
            includeDeviceProps = includeDeviceProps,
            signVerifyPassed = signVerifyPassed,
            signVerifyDetail = signVerifyDetail,
            rustValidation = rustValidation,
            importedRawXml = importedRawXml,
            environmentAudit = envAudit,
        )
    }

    private fun buildAuditFindings(
        mode: AttestationMode,
        certs: List<InspectedCert>,
        rootStatus: RootKeyStatus,
        chainOrigin: ChainOrigin?,
        leafAttestation: FullAttestation?,
        rkpInfo: RkpProvisioningInfo?,
        expectedChallenge: ByteArray?,
        expectedPubKey: ByteArray?,
        leafCert: X509Certificate?,
        crlChecked: Boolean,
        activeKeyboxInfo: AttestationService.RemoteInfo?,
        runtimeStatus: AttestationService.RuntimeStatus?,
        activePif: PifProfile?,
        keyboxChains: List<List<X509Certificate>>,
        includeDeviceProps: Boolean,
        signVerifyPassed: Boolean?,
        signVerifyDetail: String?,
        rustValidation: AttestationService.InspectResult?,
        patchOverrides: Map<String, String>,
    ): List<AuditFinding> = buildList {
        // 1. Root trust & chain signature verification
        when (rootStatus) {
            RootKeyStatus.GOOGLE -> add(AuditFinding("root", AuditSeverity.PASS, "Google Hardware Root", "Chain anchors to Google Hardware Attestation Root (RSA-4096) with valid signatures."))
            RootKeyStatus.GOOGLE_RKP -> add(AuditFinding("root", AuditSeverity.PASS, "Google RKP Root (CA1)", "Chain anchors to Google P-384 Remote Key Provisioning Root (CA1) with valid signatures."))
            RootKeyStatus.AOSP -> add(AuditFinding("root", AuditSeverity.WARN, "AOSP Software Test Root", "Chain uses AOSP software test key — fails Play Integrity DEVICE/STRONG."))
            RootKeyStatus.KNOX -> add(AuditFinding("root", AuditSeverity.INFO, "Samsung Knox Root", "Chain anchors to Samsung Knox attestation root."))
            RootKeyStatus.OEM -> add(AuditFinding("root", AuditSeverity.INFO, "OEM Vendor Root", "Chain anchors to a vendor-provisioned OEM root certificate."))
            RootKeyStatus.FAILED -> add(AuditFinding("root", AuditSeverity.FAIL, "Chain Signature Broken", "One or more certificates failed cryptographic parent signature verification."))
            RootKeyStatus.UNKNOWN, RootKeyStatus.NULL -> add(AuditFinding("root", AuditSeverity.FAIL, "Unrecognized Root CA", "Root public key does not match Google Hardware, Google RKP, AOSP, or OEM roots."))
        }

        // 2. Per-cert Google CRL Revocation
        val revokedCerts = certs.filter { it.status == CertVerifyStatus.REVOKED }
        if (!crlChecked) {
            add(AuditFinding("crl", AuditSeverity.WARN, "Revocation List Unreachable", "Could not fetch Google's attestation status list; revocation status unverified."))
        } else if (revokedCerts.isNotEmpty()) {
            val detail = revokedCerts.joinToString("; ") { "[${it.index}] ${it.serialHex} (${it.revocationReason})" }
            add(AuditFinding("crl", AuditSeverity.FAIL, "Certificate Revoked by Google", detail))
        } else {
            add(AuditFinding("crl", AuditSeverity.PASS, "No Revoked Certificates", "All ${certs.size} certificates in chain are clean on Google's CRL."))
        }

        // 3. Certificate expiry & countdown
        val expiredCerts = certs.filter { it.status == CertVerifyStatus.EXPIRED }
        val minDays = certs.minOfOrNull { it.daysUntilExpiry }
        when {
            expiredCerts.isNotEmpty() -> add(AuditFinding("expiry", AuditSeverity.FAIL, "Certificate Expired", "${expiredCerts.size} certificate(s) outside validity window."))
            minDays != null && minDays < 30L -> add(AuditFinding("expiry", AuditSeverity.WARN, "Expiring Soon", "Earliest certificate expires in $minDays day(s)."))
            minDays != null -> add(AuditFinding("expiry", AuditSeverity.PASS, "Certificate Validity OK", "All certificates valid (earliest expires in $minDays days)."))
        }

        // 4. Chain Origin & Engine Runtime Cross-Check (Yasvara Extended Audit)
        if (runtimeStatus != null) {
            val engineDetail = "keyboxLoaded=${runtimeStatus.keyboxLoaded}, trickystore=${runtimeStatus.trickystoreEnabled}, pif=${runtimeStatus.pifEnabled}, bootDigest=${runtimeStatus.bootDigestReady} (${runtimeStatus.bootSource}), purgeGen=${runtimeStatus.purgeGen}"
            if (mode == AttestationMode.LIVE_TEE || mode == AttestationMode.LIVE_STRONGBOX) {
                if (runtimeStatus.trickystoreEnabled && runtimeStatus.keyboxLoaded && chainOrigin == ChainOrigin.DEVICE) {
                    add(AuditFinding("origin", AuditSeverity.WARN, "Keybox Loaded But Unused", "Keybox is active in service, yet live attestation came from raw Device TEE (check target apps or TrickyStore toggle). $engineDetail"))
                } else {
                    add(AuditFinding("origin", AuditSeverity.PASS, "Engine State Aligned (${chainOrigin ?: "N/A"})", engineDetail))
                }
            } else {
                add(AuditFinding("origin", AuditSeverity.INFO, "Yasvara Attestation Engine", engineDetail))
            }
        }

        // 5. Keybox Dual-Algorithm Parity & Custody
        if (activeKeyboxInfo != null) {
            val algs = keyboxChains.mapNotNull { it.firstOrNull()?.publicKey?.algorithm }.distinct()
            val custodyOk = activeKeyboxInfo.hasPrivateKey
            val detail = "chains=${keyboxChains.size} (${algs.joinToString("/").ifEmpty { activeKeyboxInfo.algorithm }}), privateKeyInService=$custodyOk"
            if (!custodyOk) {
                add(AuditFinding("keybox_custody", AuditSeverity.FAIL, "Keybox Missing Private Key", detail))
            } else if (algs.size < 2 && keyboxChains.size < 2) {
                add(AuditFinding("keybox_custody", AuditSeverity.WARN, "Single-Algorithm Keybox", "$detail — apps requesting RSA/EC fallback may not match."))
            } else {
                add(AuditFinding("keybox_custody", AuditSeverity.PASS, "Keybox Custody & Parity OK", detail))
            }
        }

        // 6. Attestation Claims & Hardware Security Level
        if (leafAttestation != null) {
            val secLevel = leafAttestation.attestationSecurityLevel
            if (secLevel == SECURITY_STRONGBOX || secLevel == SECURITY_TEE) {
                add(AuditFinding("security_level", AuditSeverity.PASS, "Hardware-Backed (${leafAttestation.attestationSecurityLabel})", "Attestation ${leafAttestation.attestationVersionLabel}, KeyMint ${leafAttestation.keyMasterVersionLabel}"))
            } else {
                add(AuditFinding("security_level", AuditSeverity.FAIL, "Software-Only Attestation", "Attestation security level is Software (0); fails hardware attestation."))
            }

            // 7. Verified Boot & Boot Digest Cross-Check (Extended Audit beyond VisionR1)
            val rot = leafAttestation.effectiveRootOfTrust
            if (rot == null) {
                add(AuditFinding("rot", AuditSeverity.FAIL, "Missing Root of Trust", "TEE-enforced RootOfTrust tag (704) absent from attestation extension."))
            } else {
                val bootOk = rot.deviceLocked && rot.verifiedBootState == BOOT_VERIFIED
                val hostDigest = SystemProperties.get("ro.boot.vbmeta.digest", "").trim().lowercase(Locale.US)
                val yasvaraDigest = SystemProperties.get("persist.sys.yasvara.boot_digest", "").trim().lowercase(Locale.US)
                val rotHash = rot.verifiedBootHashHex?.lowercase(Locale.US).orEmpty()
                val digestNote = when {
                    rotHash.isEmpty() -> "verifiedBootHash absent"
                    yasvaraDigest.isNotEmpty() && rotHash == yasvaraDigest -> "matches persist.sys.yasvara.boot_digest"
                    hostDigest.isNotEmpty() && rotHash == hostDigest -> "matches ro.boot.vbmeta.digest"
                    yasvaraDigest.isNotEmpty() -> "differs from persist.sys.yasvara.boot_digest"
                    else -> "hash=${rotHash.take(16)}…"
                }
                val zeroKeyWarn = if (rot.verifiedBootKeyAllZero) " · verifiedBootKey is all-zero!" else ""
                add(
                    AuditFinding(
                        id = "rot",
                        severity = if (bootOk && !rot.verifiedBootKeyAllZero) AuditSeverity.PASS
                        else if (bootOk) AuditSeverity.WARN else AuditSeverity.FAIL,
                        title = if (bootOk) "Verified Boot Green & Locked" else "Bootloader Unlocked / Unverified",
                        detail = "locked=${rot.deviceLocked}, state=${rot.verifiedBootStateName}, $digestNote$zeroKeyWarn",
                    )
                )
            }

            // 8. Patch Level Cross-Audit (Attestation vs Active PIF vs Host OS)
            val attOsPatch = leafAttestation.effectiveOsPatchRaw
            val pifPatch = activePif?.securityPatch.orEmpty()
            val hostPatch = Build.VERSION.SECURITY_PATCH.orEmpty()
            if (attOsPatch != null) {
                val attYm = parseYearMonth(attOsPatch)
                val pifYm = parsePifYearMonth(pifPatch)
                val monthsOld = attYm?.let { ChronoUnit.MONTHS.between(it, YearMonth.now()) }
                val mismatch = attYm != null && pifYm != null && attYm != pifYm
                val detail = buildString {
                    append("TEE=${formatPatchLevel(attOsPatch)}")
                    leafAttestation.effectiveVendorPatchRaw?.let { append(", Vendor=${formatPatchLevel(it)}") }
                    leafAttestation.effectiveBootPatchRaw?.let { append(", Boot=${formatPatchLevel(it)}") }
                    if (pifPatch.isNotEmpty()) append(" | PIF=$pifPatch")
                    if (hostPatch.isNotEmpty()) append(" | Host=$hostPatch")
                }
                when {
                    monthsOld != null && monthsOld >= 12L ->
                        add(AuditFinding("patch", AuditSeverity.FAIL, "Patch Level Stale (>12 months)", "$detail — Play Integrity STRONG requires patch < 1 year old."))
                    mismatch ->
                        add(AuditFinding("patch", AuditSeverity.WARN, "TEE vs PIF Patch Mismatch", detail))
                    else ->
                        add(AuditFinding("patch", AuditSeverity.PASS, "Patch Levels Aligned", detail))
                }
            }

            // 9. Challenge, Public Key & App ID Binding (for live modes)
            if (expectedChallenge != null && expectedPubKey != null && leafCert != null) {
                val challengeMatch = leafAttestation.challengeBytes.contentEquals(expectedChallenge)
                val pubMatch = leafCert.publicKey.encoded.contentEquals(expectedPubKey)
                val appId = leafAttestation.softwareEnforced.attestationAppId
                    ?: leafAttestation.teeEnforced.attestationAppId
                val pkgMatch = appId?.packages?.any { it.packageName == context.packageName } ?: true
                add(
                    AuditFinding(
                        id = "binding",
                        severity = if (challengeMatch && pubMatch && pkgMatch) AuditSeverity.PASS else AuditSeverity.FAIL,
                        title = if (challengeMatch && pubMatch) "Challenge & Key Binding Verified" else "Binding Mismatch",
                        detail = "challenge=$challengeMatch, publicKey=$pubMatch, appIdPkg=$pkgMatch",
                    )
                )
            }
        } else if (mode == AttestationMode.LIVE_TEE || mode == AttestationMode.LIVE_STRONGBOX) {
            add(AuditFinding("ext", AuditSeverity.FAIL, "Missing Attestation Extension", "Leaf certificate has no KeyDescription extension (OID $OID_KEY_ATTESTATION)."))
        }

        // 10. RKP ProvisioningInfo
        rkpInfo?.let { info ->
            add(
                AuditFinding(
                    id = "rkp",
                    severity = AuditSeverity.INFO,
                    title = "RKP Provisioning Metadata",
                    detail = "manufacturer=${info.manufacturer ?: "unknown"}, certsIssued=${info.certsIssued ?: "n/a"}",
                )
            )
        }

        // 11. Live Sign-and-Verify Cryptographic Roundtrip
        if (signVerifyPassed != null) {
            add(
                AuditFinding(
                    id = "sign_verify",
                    severity = if (signVerifyPassed) AuditSeverity.PASS else AuditSeverity.FAIL,
                    title = if (signVerifyPassed) "Live Sign-Verify Roundtrip OK" else "Sign-Verify Roundtrip Failed",
                    detail = signVerifyDetail ?: if (signVerifyPassed) {
                        "KeyStore private key signed probe payload and leaf certificate public key verified it."
                    } else {
                        "Leaf certificate public key failed to verify signature produced by KeyStore private key."
                    },
                )
            )
        }

        // 12. Device Properties (ID Attestation) Leak Check
        if (includeDeviceProps && leafAttestation != null) {
            val tee = leafAttestation.teeEnforced
            val attModel = tee.model
            val attDevice = tee.device
            val attBrand = tee.brand
            val attManuf = tee.manufacturer
            if (attModel != null || attDevice != null || attBrand != null) {
                val summary = "brand=${attBrand ?: "-"}, device=${attDevice ?: "-"}, model=${attModel ?: "-"}, manuf=${attManuf ?: "-"}"
                val pifModel = activePif?.model
                val matchesPif = pifModel != null && attModel != null && attModel.equals(pifModel, ignoreCase = true)
                val leaksHost = activePif != null && attDevice != null &&
                    attDevice.equals(Build.DEVICE, ignoreCase = true) &&
                    !attDevice.equals(activePif.device, ignoreCase = true)
                add(
                    AuditFinding(
                        id = "id_attest",
                        severity = when {
                            leaksHost -> AuditSeverity.WARN
                            matchesPif -> AuditSeverity.PASS
                            else -> AuditSeverity.INFO
                        },
                        title = when {
                            leaksHost -> "ID Attestation Exposes Host Device"
                            matchesPif -> "ID Attestation Matches Active PIF"
                            else -> "ID Attestation Present"
                        },
                        detail = summary,
                    )
                )
            } else {
                add(
                    AuditFinding(
                        id = "id_attest",
                        severity = AuditSeverity.INFO,
                        title = "ID Attestation Requested (Omitted by HAL)",
                        detail = "TEE did not emit attestationId tags (tags 710-717).",
                    )
                )
            }
        }

        // 13. TrickyStore Patch Override Cross-Check
        if (patchOverrides.isNotEmpty()) {
            val globalOv = patchOverrides["*"] ?: patchOverrides[TargetsRepository.GMS]
            val pifPatch = activePif?.securityPatch.orEmpty()
            val conflictsPif = globalOv != null && pifPatch.isNotEmpty() && globalOv != pifPatch
            add(
                AuditFinding(
                    id = "patch_override",
                    severity = if (conflictsPif) AuditSeverity.WARN else AuditSeverity.INFO,
                    title = if (conflictsPif) "Patch Override Differs From Active PIF" else "Patch Override Configured",
                    detail = patchOverrides.entries.joinToString(", ") { "${it.key}=${it.value}" } +
                        if (pifPatch.isNotEmpty()) " (PIF=$pifPatch)" else "",
                )
            )
        }

        // 14. Rust Keybox Validation (for imported XML files)
        if (rustValidation != null) {
            add(
                AuditFinding(
                    id = "rust_keybox",
                    severity = if (rustValidation.valid) AuditSeverity.PASS else AuditSeverity.FAIL,
                    title = if (rustValidation.valid) "Rust keystore2 Parser Accepted" else "Rust keystore2 Parser Rejected",
                    detail = if (rustValidation.valid) {
                        val ri = rustValidation.info
                        "valid=true, alg=${ri?.algorithm ?: "?"}, chains=${ri?.chainLength ?: 0}, hasPrivateKey=${ri?.hasPrivateKey ?: false}" +
                            if (rustValidation.rkpManufacturer.isNotEmpty()) ", rkp=${rustValidation.rkpManufacturer}" else ""
                    } else {
                        "valid=false, errorCode=${rustValidation.error}"
                    },
                )
            )
        }
    }

    private fun errorInspection(
        mode: AttestationMode,
        label: String,
        error: String,
        algorithm: AttestAlgorithm = AttestAlgorithm.EC_P256,
        includeDeviceProps: Boolean = false,
    ): KeyAttestationInspection = KeyAttestationInspection(
        mode = mode,
        inspectedAtMs = System.currentTimeMillis(),
        label = label,
        rootStatus = RootKeyStatus.NULL,
        chainOrigin = null,
        strongBoxSupported = strongBoxSupported,
        crlChecked = false,
        certs = emptyList(),
        leafAttestation = null,
        rkpInfo = null,
        activeKeyboxInfo = AttestationService.info(),
        runtimeStatus = AttestationService.status(),
        activePif = pif.current()?.profile,
        keyboxChainCount = keybox.chains().size,
        findings = listOf(AuditFinding("error", AuditSeverity.FAIL, "Inspection Failed", error)),
        error = error,
        algorithm = algorithm,
        includeDeviceProps = includeDeviceProps,
        environmentAudit = runCatching { EnvironmentAudit.run(context) }.getOrNull(),
    )

    private data class LiveProbeResult(
        val chain: List<X509Certificate>,
        val publicKeyEncoded: ByteArray,
        val signVerifyPassed: Boolean,
        val signVerifyDetail: String,
    )

    private fun generateAttestedChain(
        challenge: ByteArray,
        strongBox: Boolean,
        algorithm: AttestAlgorithm,
        includeDeviceProps: Boolean,
    ): LiveProbeResult {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val alias = if (strongBox) ALIAS_STRONGBOX else ALIAS_TEE
        val attestAlias = if (strongBox) "${ALIAS_STRONGBOX}_ak" else "${ALIAS_TEE}_ak"
        try {
            if (algorithm == AttestAlgorithm.ATTEST_KEY_EC) {
                val akBuilder = KeyGenParameterSpec.Builder(attestAlias, KeyProperties.PURPOSE_ATTEST_KEY)
                    .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                    .setDigests(KeyProperties.DIGEST_SHA256)
                    .setAttestationChallenge(challenge)
                if (strongBox) akBuilder.setIsStrongBoxBacked(true)
                KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore")
                    .apply { initialize(akBuilder.build()) }
                    .generateKeyPair()

                val leafBuilder = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN)
                    .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                    .setDigests(KeyProperties.DIGEST_SHA256)
                    .setAttestationChallenge(challenge)
                    .setAttestKeyAlias(attestAlias)
                if (strongBox) leafBuilder.setIsStrongBoxBacked(true)
                if (includeDeviceProps && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    leafBuilder.setDevicePropertiesAttestationIncluded(true)
                }
                val pair = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore")
                    .apply { initialize(leafBuilder.build()) }
                    .generateKeyPair()
                val leafChain = ks.getCertificateChain(alias)?.map { it as X509Certificate }.orEmpty()
                val akChain = ks.getCertificateChain(attestAlias)?.map { it as X509Certificate }.orEmpty()
                val combined = if (leafChain.size <= 1 && akChain.isNotEmpty()) leafChain + akChain else leafChain
                val (svOk, svDetail) = runSignVerifyRoundtrip(pair.private, combined.firstOrNull()?.publicKey, "SHA256withECDSA")
                return LiveProbeResult(combined, pair.public.encoded, svOk, svDetail)
            }

            val isRsa = algorithm == AttestAlgorithm.RSA_2048
            val builder = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN)
                .setDigests(KeyProperties.DIGEST_SHA256)
                .setAttestationChallenge(challenge)
            if (isRsa) {
                builder.setAlgorithmParameterSpec(RSAKeyGenParameterSpec(2048, RSAKeyGenParameterSpec.F4))
                builder.setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1)
            } else {
                builder.setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
            }
            if (strongBox) builder.setIsStrongBoxBacked(true)
            if (includeDeviceProps && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                builder.setDevicePropertiesAttestationIncluded(true)
            }
            val keyAlg = if (isRsa) KeyProperties.KEY_ALGORITHM_RSA else KeyProperties.KEY_ALGORITHM_EC
            val pair = KeyPairGenerator.getInstance(keyAlg, "AndroidKeyStore")
                .apply { initialize(builder.build()) }
                .generateKeyPair()
            val chain = ks.getCertificateChain(alias)?.map { it as X509Certificate }.orEmpty()
            val sigAlg = if (isRsa) "SHA256withRSA" else "SHA256withECDSA"
            val (svOk, svDetail) = runSignVerifyRoundtrip(pair.private, chain.firstOrNull()?.publicKey, sigAlg)
            return LiveProbeResult(chain, pair.public.encoded, svOk, svDetail)
        } finally {
            runCatching { ks.deleteEntry(alias) }
            runCatching { ks.deleteEntry(attestAlias) }
        }
    }

    private fun runSignVerifyRoundtrip(
        privateKey: java.security.PrivateKey,
        leafPublicKey: PublicKey?,
        sigAlg: String,
    ): Pair<Boolean, String> {
        if (leafPublicKey == null) return false to "No leaf public key available to verify signature."
        return try {
            val payload = ByteArray(32).also { SecureRandom().nextBytes(it) }
            val signer = Signature.getInstance(sigAlg).apply {
                initSign(privateKey)
                update(payload)
            }
            val sigBytes = signer.sign()
            val verifier = Signature.getInstance(sigAlg).apply {
                initVerify(leafPublicKey)
                update(payload)
            }
            val ok = verifier.verify(sigBytes)
            ok to "$sigAlg (${sigBytes.size}B) verified=$ok"
        } catch (e: Exception) {
            false to "${e.javaClass.simpleName}: ${e.message ?: "sign/verify failed"}"
        }
    }

    private fun isFromKeybox(
        chain: List<X509Certificate>,
        keyboxChains: List<List<X509Certificate>>,
    ): Boolean {
        if (chain.size < 2) return false
        val leafs = keyboxChains.mapNotNull { it.firstOrNull() }
        if (leafs.isEmpty()) return false
        if (leafs.any { it.serialNumber == chain[1].serialNumber }) return true
        return leafs.any { kb ->
            runCatching { chain.first().verify(kb.publicKey); true }.getOrDefault(false)
        }
    }

    companion object {
        private const val ALIAS_TEE = "yasvara_laras_keyattest_tee"
        private const val ALIAS_STRONGBOX = "yasvara_laras_keyattest_sb"
        private const val OID_KEY_ATTESTATION = "1.3.6.1.4.1.11129.2.1.17"
        private const val OID_PROVISIONING_INFO = "1.3.6.1.4.1.11129.2.1.30"

        const val SECURITY_SOFTWARE = 0
        const val SECURITY_TEE = 1
        const val SECURITY_STRONGBOX = 2
        const val BOOT_VERIFIED = 0

        // VisionR1 RootPublicKey.java verbatim SPKI base64 keys
        private const val GOOGLE_ROOT_SPKI =
            "MIICIjANBgkqhkiG9w0BAQEFAAOCAg8AMIICCgKCAgEAr7bHgiuxpwHsK7Qui8xU" +
            "FmOr75gvMsd/dTEDDJdSSxtf6An7xyqpRR90PL2abxM1dEqlXnf2tqw1Ne4Xwl5j" +
            "lRfdnJLmN0pTy/4lj4/7tv0Sk3iiKkypnEUtR6WfMgH0QZfKHM1+di+y9TFRtv6y" +
            "//0rb+T+W8a9nsNL/ggjnar86461qO0rOs2cXjp3kOG1FEJ5MVmFmBGtnrKpa73X" +
            "pXyTqRxB/M0n1n/W9nGqC4FSYa04T6N5RIZGBN2z2MT5IKGbFlbC8UrW0DxW7AYI" +
            "mQQcHtGl/m00QLVWutHQoVJYnFPlXTcHYvASLu+RhhsbDmxMgJJ0mcDpvsC4PjvB" +
            "+TxywElgS70vE0XmLD+OJtvsBslHZvPBKCOdT0MS+tgSOIfga+z1Z1g7+DVagf7q" +
            "uvmag8jfPioyKvxnK/EgsTUVi2ghzq8wm27ud/mIM7AY2qEORR8Go3TVB4HzWQgp" +
            "Zrt3i5MIlCaY504LzSRiigHCzAPlHws+W0rB5N+er5/2pJKnfBSDiCiFAVtCLOZ7" +
            "gLiMm0jhO2B6tUXHI/+MRPjy02i59lINMRRev56GKtcd9qO/0kUJWdZTdA2XoS82" +
            "ixPvZtXQpUpuL12ab+9EaDK8Z4RHJYYfCT3Q5vNAXaiWQ+8PTWm2QgBR/bkwSWc+" +
            "NpUFgNPN9PvQi8WEg5UmAGMCAwEAAQ=="

        private const val GOOGLE_RKP_ROOT_SPKI =
            "MHYwEAYHKoZIzj0CAQYFK4EEACIDYgAEI9ojcU7fPlsFCjxy6IRqzgeOoK0b+YsV" +
            "9FPQywiyw8EQRTkJ9u3qwfnI4DGoSLlBqClTXJfgfCcZvs60FikNMHnu4fkRzObf" +
            "gDkU2KNXezT9/RQ+XvNslxPHrHCowhGr"

        private const val AOSP_ROOT_EC_SPKI =
            "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAE7l1ex+HA220Dpn7mthvsTWpdamgu" +
            "D/9/SQ59dx9EIm29sa/6FsvHrcV30lacqrewLVQBXT5DKyqO107sSHVBpA=="

        private const val AOSP_ROOT_RSA_SPKI =
            "MIGfMA0GCSqGSIb3DQEBAQUAA4GNADCBiQKBgQCia63rbi5EYe/VDoLmt5TRdSMf" +
            "d5tjkWP/96r/C3JHTsAsQ+wzfNes7UA+jCigZtX3hwszl94OuE4TQKuvpSe/lWmg" +
            "MdsGUmX4RFlXYfC78hdLt0GAZMAoDo9Sd47b0ke2RekZyOmLw9vCkT/X11DEHTVm" +
            "+Vfkl5YLCazOkjWFmwIDAQAB"

        private const val KNOX_SAKV1_SPKI =
            "MIGbMBAGByqGSM49AgEGBSuBBAAjA4GGAAQBs9Qjr//REhkXW7jUqjY9KNwWac4r" +
            "5+kdUGk+TZjRo1YEa47Axwj6AJsbOjo4QsHiYRiWTELvFeiuBsKqyuF0xyAAKvDo" +
            "fBqrEq1/Ckxo2mz7Q4NQes3g4ahSjtgUSh0k85fYwwHjCeLyZ5kEqgHG9OpOH526" +
            "FFAK3slSUgC8RObbxys="

        private const val KNOX_SAKV2_SPKI =
            "MIGbMBAGByqGSM49AgEGBSuBBAAjA4GGAAQBhbGuLrpql5I2WJmrE5kEVZOo+dgA" +
            "46mKrVJf/sgzfzs2u7M9c1Y9ZkCEiiYkhTFE9vPbasmUfXybwgZ2EM30A1ABPd12" +
            "4n3JbEDfsB/wnMH1AcgsJyJFPbETZiy42Fhwi+2BCA5bcHe7SrdkRIYSsdBRaKBo" +
            "ZsapxB0gAOs0jSPRX5M="

        private const val KNOX_SAKMV1_SPKI =
            "MIGbMBAGByqGSM49AgEGBSuBBAAjA4GGAAQB9XeEN8lg6p5xvMVWG42P2Qi/aRKX" +
            "2rPRNgK92UlO9O/TIFCKHC1AWCLFitPVEow5W+yEgC2wOiYxgepY85TOoH0AuEkL" +
            "oiC6ldbF2uNVU3rYYSytWAJg3GFKd1l9VLDmxox58Hyw2Jmdd5VSObGiTFQ/SgKs" +
            "n2fbQPtpGlNxgEfd6Y8="

        private val PEM_RE = Regex("-----BEGIN CERTIFICATE-----[\\s\\S]*?-----END CERTIFICATE-----")

        /** Sorts an arbitrary list of certificates into leaf -> intermediate -> root order. */
        fun sortCertChain(certs: List<X509Certificate>): List<X509Certificate> {
            if (certs.size <= 1) return certs
            val remaining = certs.toMutableList()
            val issuers = certs.map { it.issuerX500Principal }.toSet()
            // Leaf is a cert whose subject is not the issuer of any other cert
            val leaf = remaining.firstOrNull { c ->
                remaining.none { other -> other !== c && other.issuerX500Principal == c.subjectX500Principal }
            } ?: remaining.first()
            val ordered = mutableListOf(leaf)
            remaining.remove(leaf)
            while (remaining.isNotEmpty()) {
                val cur = ordered.last()
                val next = remaining.firstOrNull { cand ->
                    cand.subjectX500Principal == cur.issuerX500Principal
                } ?: remaining.firstOrNull { cand ->
                    runCatching { cur.verify(cand.publicKey); true }.getOrDefault(false)
                } ?: break
                ordered += next
                remaining.remove(next)
            }
            ordered.addAll(remaining)
            return ordered
        }

        fun classifyRootPublicKey(context: Context, key: PublicKey): RootKeyStatus {
            val spki = Base64.encodeToString(key.encoded, Base64.NO_WRAP)
            return when (spki) {
                GOOGLE_ROOT_SPKI -> RootKeyStatus.GOOGLE
                GOOGLE_RKP_ROOT_SPKI -> RootKeyStatus.GOOGLE_RKP
                AOSP_ROOT_EC_SPKI, AOSP_ROOT_RSA_SPKI -> RootKeyStatus.AOSP
                KNOX_SAKV1_SPKI, KNOX_SAKV2_SPKI, KNOX_SAKMV1_SPKI -> RootKeyStatus.KNOX
                else -> if (spki in loadOemRootSpkis(context)) RootKeyStatus.OEM else RootKeyStatus.UNKNOWN
            }
        }

        private fun loadOemRootSpkis(context: Context): Set<String> {
            return try {
                val res = context.resources
                val id = res.getIdentifier("android:array/vendor_required_attestation_certificates", null, null)
                if (id == 0) return emptySet()
                val cf = CertificateFactory.getInstance("X.509")
                res.getStringArray(id).mapNotNull { raw ->
                    runCatching {
                        val norm = raw.replace(Regex("\\s+"), "\n")
                            .replace("-BEGIN\nCERTIFICATE-", "-BEGIN CERTIFICATE-")
                            .replace("-END\nCERTIFICATE-", "-END CERTIFICATE-")
                        val cert = cf.generateCertificate(ByteArrayInputStream(norm.toByteArray()))
                        Base64.encodeToString(cert.publicKey.encoded, Base64.NO_WRAP)
                    }.getOrNull()
                }.toSet()
            } catch (_: Throwable) {
                emptySet()
            }
        }

        /** Parses keybox.xml, PEM bundle, or single DER certificate bytes into X.509 certificates. */
        fun parseCertificatesFromBytes(bytes: ByteArray): List<X509Certificate> {
            val cf = CertificateFactory.getInstance("X.509")
            val text = String(bytes, Charsets.UTF_8)
            val pemMatches = PEM_RE.findAll(text).toList()
            if (pemMatches.isNotEmpty()) {
                return pemMatches.mapNotNull { m ->
                    runCatching {
                        cf.generateCertificate(ByteArrayInputStream(m.value.toByteArray(Charsets.UTF_8))) as? X509Certificate
                    }.getOrNull()
                }
            }
            return runCatching {
                cf.generateCertificates(ByteArrayInputStream(bytes))
                    .mapNotNull { it as? X509Certificate }
            }.getOrDefault(emptyList())
        }

        /** Parses RKP ProvisioningInfo CBOR extension (OID 1.3.6.1.4.1.11129.2.1.30). */
        fun parseProvisioningInfo(cert: X509Certificate): RkpProvisioningInfo? {
            val wrapped = cert.getExtensionValue(OID_PROVISIONING_INFO) ?: return null
            return try {
                val top = Der(wrapped)
                val octet = top.next()
                val cborBytes = top.bytes(octet)
                val decoded = RkpCbor.decode(cborBytes) as? Map<*, *> ?: return null
                val certsIssued = (decoded[1L] as? Number)?.toInt()
                val manufacturer = decoded[3L] as? String
                RkpProvisioningInfo(certsIssued, manufacturer)
            } catch (_: Exception) {
                null
            }
        }

        /** Full DER parser for KeyDescription (OID 1.3.6.1.4.1.11129.2.1.17). */
        fun parseFullAttestation(cert: X509Certificate): FullAttestation? {
            val wrapped = cert.getExtensionValue(OID_KEY_ATTESTATION) ?: return null
            return try {
                val top = Der(wrapped)
                val octet = top.next()
                val root = top.children(octet).next()
                val seq = top.children(root)
                val attVersion = seq.int(seq.next())
                val attSecLevel = seq.int(seq.next())
                val kmVersion = seq.int(seq.next())
                val kmSecLevel = seq.int(seq.next())
                val challenge = seq.bytes(seq.next())
                val uniqueId = seq.bytes(seq.next())
                val swList = if (seq.hasMore()) parseAuthList(seq.children(seq.next())) else FullAuthList()
                val teeList = if (seq.hasMore()) parseAuthList(seq.children(seq.next())) else FullAuthList()
                FullAttestation(
                    attestationVersion = attVersion,
                    attestationSecurityLevel = attSecLevel,
                    keyMasterVersion = kmVersion,
                    keyMasterSecurityLevel = kmSecLevel,
                    challengeBytes = challenge,
                    uniqueIdBytes = uniqueId,
                    softwareEnforced = swList,
                    teeEnforced = teeList,
                )
            } catch (_: Exception) {
                null
            }
        }

        private fun parseAuthList(entries: Der): FullAuthList {
            var purposes = emptyList<String>()
            var algorithm: String? = null
            var keySize: Int? = null
            var digests = emptyList<String>()
            var paddings = emptyList<String>()
            var ecCurve: String? = null
            var rsaPublicExponent: Long? = null
            var rollbackResistance = false
            var earlyBootOnly = false
            var activeDateTime: Long? = null
            var originationExpireDateTime: Long? = null
            var usageExpireDateTime: Long? = null
            var usageCountLimit: Int? = null
            var noAuthRequired = false
            var userAuthType: String? = null
            var authTimeout: Int? = null
            var allowWhileOnBody = false
            var trustedUserPresenceRequired = false
            var trustedConfirmationRequired = false
            var unlockedDeviceRequired = false
            var allApplications = false
            var creationDateTime: Long? = null
            var origin: String? = null
            var rootOfTrust: RootOfTrustInfo? = null
            var osVersionRaw: Int? = null
            var osPatchRaw: Int? = null
            var vendorPatchRaw: Int? = null
            var bootPatchRaw: Int? = null
            var appId: AttestationAppIdInfo? = null
            var brand: String? = null
            var device: String? = null
            var product: String? = null
            var serialNumber: String? = null
            var imei: String? = null
            var secondImei: String? = null
            var meid: String? = null
            var manufacturer: String? = null
            var model: String? = null
            var deviceUniqueAttestation = false
            var identityCredentialKey = false
            var moduleHashHex: String? = null
            val extra = LinkedHashMap<Int, String>()

            while (entries.hasMore()) {
                val entry = entries.next()
                if (entry.tagClass != Der.CONTEXT) continue
                val inner = entries.children(entry)
                if (!inner.hasMore()) continue
                val v = inner.next()
                when (entry.tag) {
                    1 -> purposes = readIntSet(inner, v).map(::purposeName)
                    2 -> algorithm = algorithmName(inner.int(v))
                    3 -> keySize = inner.int(v)
                    5 -> digests = readIntSet(inner, v).map(::digestName)
                    6 -> paddings = readIntSet(inner, v).map(::paddingName)
                    10 -> ecCurve = ecCurveName(inner.int(v))
                    200 -> rsaPublicExponent = inner.long(v)
                    303, 703 -> rollbackResistance = true
                    305 -> earlyBootOnly = true
                    400 -> activeDateTime = inner.long(v)
                    401 -> originationExpireDateTime = inner.long(v)
                    402 -> usageExpireDateTime = inner.long(v)
                    405 -> usageCountLimit = inner.int(v)
                    503 -> noAuthRequired = true
                    504 -> userAuthType = userAuthTypeName(inner.int(v))
                    505 -> authTimeout = inner.int(v)
                    506 -> allowWhileOnBody = true
                    507 -> trustedUserPresenceRequired = true
                    508 -> trustedConfirmationRequired = true
                    509 -> unlockedDeviceRequired = true
                    600 -> allApplications = true
                    701 -> creationDateTime = inner.long(v)
                    702 -> origin = originName(inner.int(v))
                    704 -> rootOfTrust = parseRootOfTrust(inner.children(v))
                    705 -> osVersionRaw = inner.int(v)
                    706 -> osPatchRaw = inner.int(v)
                    709 -> appId = parseAppId(inner.bytes(v))
                    710 -> brand = inner.utf8(v)
                    711 -> device = inner.utf8(v)
                    712 -> product = inner.utf8(v)
                    713 -> serialNumber = inner.utf8(v)
                    714 -> imei = inner.utf8(v)
                    715 -> meid = inner.utf8(v)
                    716 -> manufacturer = inner.utf8(v)
                    717 -> model = inner.utf8(v)
                    718 -> vendorPatchRaw = inner.int(v)
                    719 -> bootPatchRaw = inner.int(v)
                    720 -> deviceUniqueAttestation = true
                    721 -> identityCredentialKey = true
                    723 -> secondImei = inner.utf8(v)
                    724 -> moduleHashHex = inner.bytes(v).toHex()
                    else -> extra[entry.tag] = inner.bytes(v).toHex()
                }
            }

            return FullAuthList(
                purposes = purposes,
                algorithm = algorithm,
                keySize = keySize,
                digests = digests,
                paddings = paddings,
                ecCurve = ecCurve,
                rsaPublicExponent = rsaPublicExponent,
                rollbackResistance = rollbackResistance,
                earlyBootOnly = earlyBootOnly,
                activeDateTime = activeDateTime,
                originationExpireDateTime = originationExpireDateTime,
                usageExpireDateTime = usageExpireDateTime,
                usageCountLimit = usageCountLimit,
                noAuthRequired = noAuthRequired,
                userAuthType = userAuthType,
                authTimeout = authTimeout,
                allowWhileOnBody = allowWhileOnBody,
                trustedUserPresenceRequired = trustedUserPresenceRequired,
                trustedConfirmationRequired = trustedConfirmationRequired,
                unlockedDeviceRequired = unlockedDeviceRequired,
                allApplications = allApplications,
                creationDateTime = creationDateTime,
                origin = origin,
                rootOfTrust = rootOfTrust,
                osVersionRaw = osVersionRaw,
                osVersionFormatted = osVersionRaw?.let(::formatOsVersion),
                osPatchLevelRaw = osPatchRaw,
                osPatchLevelFormatted = osPatchRaw?.let(::formatPatchLevel),
                vendorPatchLevelRaw = vendorPatchRaw,
                vendorPatchLevelFormatted = vendorPatchRaw?.let(::formatPatchLevel),
                bootPatchLevelRaw = bootPatchRaw,
                bootPatchLevelFormatted = bootPatchRaw?.let(::formatPatchLevel),
                attestationAppId = appId,
                brand = brand,
                device = device,
                product = product,
                serialNumber = serialNumber,
                imei = imei,
                secondImei = secondImei,
                meid = meid,
                manufacturer = manufacturer,
                model = model,
                deviceUniqueAttestation = deviceUniqueAttestation,
                identityCredentialKey = identityCredentialKey,
                moduleHashHex = moduleHashHex,
                extraTags = extra,
            )
        }

        private fun readIntSet(parent: Der, setTlv: Der.Tlv): List<Int> = buildList {
            val sub = parent.children(setTlv)
            while (sub.hasMore()) add(sub.int(sub.next()))
        }

        private fun parseRootOfTrust(rot: Der): RootOfTrustInfo {
            val vbKey = rot.bytes(rot.next())
            val locked = rot.boolean(rot.next())
            val state = rot.int(rot.next())
            val vbHash = if (rot.hasMore()) rot.bytes(rot.next()).toHex() else null
            return RootOfTrustInfo(
                verifiedBootKeyHex = vbKey.toHex(),
                verifiedBootKeyAllZero = vbKey.isEmpty() || vbKey.all { it == 0.toByte() },
                deviceLocked = locked,
                verifiedBootState = state,
                verifiedBootStateName = bootStateName(state),
                verifiedBootHashHex = vbHash,
            )
        }

        private fun parseAppId(rawOctets: ByteArray): AttestationAppIdInfo? = try {
            val d = Der(rawOctets)
            val seq = d.children(d.next())
            val pkgs = mutableListOf<AttestationPackageEntry>()
            val sigs = mutableListOf<String>()
            if (seq.hasMore()) {
                val pkgSet = seq.children(seq.next())
                while (pkgSet.hasMore()) {
                    val pkgSeq = pkgSet.children(pkgSet.next())
                    val name = pkgSeq.utf8(pkgSeq.next())
                    val ver = if (pkgSeq.hasMore()) pkgSeq.long(pkgSeq.next()) else 0L
                    pkgs += AttestationPackageEntry(name, ver)
                }
            }
            if (seq.hasMore()) {
                val sigSet = seq.children(seq.next())
                while (sigSet.hasMore()) {
                    sigs += sigSet.bytes(sigSet.next()).toHex()
                }
            }
            AttestationAppIdInfo(pkgs, sigs)
        } catch (_: Exception) {
            null
        }

        private fun summarizePublicKey(pk: PublicKey): String = when (pk) {
            is RSAPublicKey -> "RSA ${pk.modulus.bitLength()}-bit"
            is ECPublicKey -> "EC ${pk.params.order.bitLength()}-bit"
            else -> pk.algorithm
        }

        private fun toPem(cert: X509Certificate): String {
            val b64 = Base64.encodeToString(cert.encoded, Base64.NO_WRAP)
            val wrapped = b64.chunked(64).joinToString("\n")
            return "-----BEGIN CERTIFICATE-----\n$wrapped\n-----END CERTIFICATE-----"
        }

        private fun sha256Hex(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).toHex()

        fun securityLevelName(level: Int) = when (level) {
            0 -> "Software"
            1 -> "TEE (Trusted Environment)"
            2 -> "StrongBox"
            else -> "Unknown ($level)"
        }

        fun versionName(ver: Int) = when (ver) {
            1 -> "Keymaster 2.0 (v1)"
            2 -> "Keymaster 3.0 (v2)"
            3 -> "Keymaster 4.0 (v3)"
            4 -> "Keymaster 4.1 (v4)"
            100 -> "KeyMint 1.0 (v100)"
            200 -> "KeyMint 2.0 (v200)"
            300 -> "KeyMint 3.0 (v300)"
            400 -> "KeyMint 4.0 (v400)"
            else -> "v$ver"
        }

        private fun bootStateName(state: Int) = when (state) {
            0 -> "VERIFIED (Green)"
            1 -> "SELF_SIGNED (Yellow)"
            2 -> "UNVERIFIED (Orange)"
            3 -> "FAILED (Red)"
            else -> "UNKNOWN ($state)"
        }

        private fun algorithmName(a: Int) = when (a) {
            1 -> "RSA"
            3 -> "EC"
            32 -> "AES"
            33 -> "3DES"
            128 -> "HMAC"
            else -> "ALG($a)"
        }

        private fun ecCurveName(c: Int) = when (c) {
            0 -> "P-224"
            1 -> "P-256"
            2 -> "P-384"
            3 -> "P-521"
            4 -> "Curve25519"
            else -> "CURVE($c)"
        }

        private fun purposeName(p: Int) = when (p) {
            0 -> "ENCRYPT"
            1 -> "DECRYPT"
            2 -> "SIGN"
            3 -> "VERIFY"
            5 -> "WRAP"
            6 -> "AGREE_KEY"
            7 -> "ATTEST_KEY"
            else -> "PURPOSE($p)"
        }

        private fun digestName(d: Int) = when (d) {
            0 -> "NONE"
            1 -> "MD5"
            2 -> "SHA-1"
            3 -> "SHA-224"
            4 -> "SHA-256"
            5 -> "SHA-384"
            6 -> "SHA-512"
            else -> "DIGEST($d)"
        }

        private fun paddingName(p: Int) = when (p) {
            1 -> "NONE"
            2 -> "RSA_OAEP"
            3 -> "RSA_PSS"
            4 -> "RSA_PKCS1_ENCRYPT"
            5 -> "RSA_PKCS1_SIGN"
            64 -> "PKCS7"
            else -> "PAD($p)"
        }

        private fun originName(o: Int) = when (o) {
            0 -> "GENERATED"
            1 -> "DERIVED"
            2 -> "IMPORTED"
            3 -> "UNKNOWN"
            4 -> "SECURELY_IMPORTED"
            else -> "ORIGIN($o)"
        }

        private fun userAuthTypeName(t: Int): String = buildList {
            if (t and 1 != 0) add("PASSWORD")
            if (t and 2 != 0) add("BIOMETRIC")
        }.joinToString(" | ").ifEmpty { "TYPE($t)" }

        private fun formatOsVersion(v: Int): String {
            val major = v / 10000
            val minor = (v / 100) % 100
            val patch = v % 100
            return "$major.$minor.$patch"
        }

        private fun formatPatchLevel(v: Int): String = when {
            v >= 10000000 -> "%04d-%02d-%02d".format(Locale.US, v / 10000, (v / 100) % 100, v % 100)
            v >= 100000 -> "%04d-%02d".format(Locale.US, v / 100, v % 100)
            else -> v.toString()
        }

        private fun parseYearMonth(patch: Int): YearMonth? = try {
            val ym = if (patch >= 10000000) patch / 100 else patch
            val year = ym / 100
            val month = ym % 100
            if (year in 2015..2100 && month in 1..12) YearMonth.of(year, month) else null
        } catch (_: Exception) {
            null
        }

        private fun parsePifYearMonth(patch: String): YearMonth? = try {
            val parts = patch.trim().split('-')
            if (parts.size >= 2) YearMonth.of(parts[0].toInt(), parts[1].toInt()) else null
        } catch (_: Exception) {
            null
        }

        private fun formatBasicConstraints(cert: X509Certificate): String {
            val bc = cert.basicConstraints
            return when {
                bc < 0 -> "End Entity (CA:false)"
                bc == Int.MAX_VALUE -> "CA:true (unlimited)"
                else -> "CA:true, pathLen=$bc"
            }
        }

        private fun formatKeyUsage(cert: X509Certificate): List<String> {
            val ku = cert.keyUsage ?: return emptyList()
            val names = arrayOf(
                "digitalSignature", "nonRepudiation", "keyEncipherment",
                "dataEncipherment", "keyAgreement", "keyCertSign",
                "cRLSign", "encipherOnly", "decipherOnly",
            )
            return buildList {
                for (i in ku.indices) {
                    if (ku[i] && i < names.size) add(names[i])
                }
            }
        }

        private fun extractKeyIdHex(cert: X509Certificate, oid: String): String? = try {
            val raw = cert.getExtensionValue(oid) ?: return null
            val outer = Der(raw)
            val innerBytes = outer.bytes(outer.next())
            val inner = Der(innerBytes)
            val t = inner.next()
            if (oid == "2.5.29.35" && t.tag == 0x30) {
                val seq = inner.children(t)
                var found: ByteArray? = null
                while (seq.hasMore()) {
                    val child = seq.next()
                    if (child.tag == 0x80) {
                        found = seq.bytes(child)
                        break
                    }
                }
                found?.toHex()
            } else {
                inner.bytes(t).toHex()
            }
        } catch (_: Exception) {
            null
        }

        private fun extractExtensionOids(cert: X509Certificate): List<String> {
            val crit = cert.criticalExtensionOIDs.orEmpty()
            val nonCrit = cert.nonCriticalExtensionOIDs.orEmpty()
            val known = mapOf(
                "2.5.29.14" to "SubjectKeyIdentifier",
                "2.5.29.15" to "KeyUsage",
                "2.5.29.19" to "BasicConstraints",
                "2.5.29.35" to "AuthorityKeyIdentifier",
                OID_KEY_ATTESTATION to "AndroidKeyAttestation",
                OID_PROVISIONING_INFO to "AndroidRkpProvisioningInfo",
                "1.3.6.1.4.1.11129.2.1.25" to "AndroidAttestationId",
            )
            return buildList {
                for (oid in crit.sorted()) {
                    val label = known[oid]?.let { "$it ($oid)" } ?: oid
                    add("$label [critical]")
                }
                for (oid in nonCrit.sorted()) {
                    val label = known[oid]?.let { "$it ($oid)" } ?: oid
                    add(label)
                }
            }
        }
    }
}

private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(Locale.US, it) }

private fun formatUtcMillis(ms: Long): String {
    val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss 'UTC'", Locale.US)
    sdf.timeZone = TimeZone.getTimeZone("UTC")
    return sdf.format(Date(ms))
}
