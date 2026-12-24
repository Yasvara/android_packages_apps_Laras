/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.laras.data.integrity

import android.os.Build
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.yasvara.laras.data.root.RootRepository
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.math.BigInteger
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.util.Locale
import javax.net.ssl.HttpsURLConnection

/**
 * Issues one RKP ECDSA keybox through the device's KeyMint TA (the v2 path).
 *
 * This is the in-tree port of Duck-ToolBox's `duck-rkp-device` V2 flow (MIT). The private
 * key never leaves this process: the TA only sees a public COSE key and returns an
 * `AuthenticatedRequest` bound to the server challenge, which Google RKP signs. The helper
 * binary owns the vendor ABI call; everything else (challenge, HTTP, certificate
 * assembly, keybox XML) lives here so `keystore2`/system_server never gain a network path.
 *
 * Prerequisites: a pre-fix KeyMint TA (`0x3122` accepted), the root service for the TA
 * helper, and network.
 */
class RkpProvisioner(private val root: RootRepository) {
    sealed interface Outcome {
        class Issued(val keyboxXml: String) : Outcome
        class Failed(val code: String, val message: String) : Outcome
    }

    private class ProvisionException(val code: String, message: String) : Exception(message)

    suspend fun provision(): Outcome = withContext(Dispatchers.IO) {
        try {
            val challenge = fetchChallenge()
            val keyPair = generateKeyPair()
            val publicKey = keyPair.public as ECPublicKey
            val authenticatedRequest = exchangeWithTa(challenge, publicKey)
            val chainDer = submitCsr(authenticatedRequest, challenge)
            val certificates = parseCertificates(chainDer)
            verifyChainContains(certificates, publicKey)
            Outcome.Issued(buildKeyboxXml(keyPair.private, orderChain(certificates)))
        } catch (e: ProvisionException) {
            Outcome.Failed(e.code, e.message ?: e.code)
        } catch (e: IllegalArgumentException) {
            Outcome.Failed("invalid_response", "Malformed RKP response")
        } catch (e: java.security.cert.CertificateException) {
            Outcome.Failed("invalid_chain", "Malformed certificate chain")
        } catch (e: Exception) {
            // Never surface vendor output or key material: only the failure class.
            Outcome.Failed("unexpected", e.javaClass.simpleName)
        }
    }

    private fun fetchChallenge(): ByteArray {
        val request = RkpCbor.encode(
            linkedMapOf<Any?, Any?>("fingerprint" to Build.FINGERPRINT, "id" to 42L),
        )
        val items = RkpCbor.decode(post(FETCH_EEK_URL, request)) as? List<*>
            ?: throw ProvisionException("invalid_response", "RKP EEK response is not an array")
        val challenge = items.getOrNull(1) as? ByteArray
            ?: throw ProvisionException("invalid_response", "RKP EEK response has no challenge")
        if (challenge.isEmpty() || challenge.size > MAX_CHALLENGE_LEN) {
            throw ProvisionException("invalid_response", "RKP challenge has an invalid length")
        }
        return challenge
    }

    private fun generateKeyPair(): KeyPair {
        val generator = KeyPairGenerator.getInstance("EC")
        generator.initialize(ECGenParameterSpec("secp256r1"))
        return generator.generateKeyPair()
    }

    private suspend fun exchangeWithTa(challenge: ByteArray, key: ECPublicKey): ByteArray {
        val result = root.provisionRkpTa(
            challengeHex = hex(challenge),
            xHex = hex(fixed32(key.w.affineX)),
            yHex = hex(fixed32(key.w.affineY)),
        )
        val line = result.output.lineSequence()
            .map { it.trim() }
            .lastOrNull { it.startsWith("{") && it.endsWith("}") }
        if (line == null) {
            val detail = result.output.lineSequence()
                .map { it.trim() }
                .firstOrNull { it.isNotEmpty() }
                ?.take(160)
            Log.w(
                "RkpProvisioner",
                "KeyMint helper returned no JSON (exit=${result.exitCode}): ${detail ?: "<empty>"}",
            )
            throw ProvisionException(
                "ta_transport_error",
                detail ?: "KeyMint helper returned no result (exit ${result.exitCode})",
            )
        }
        val json = try {
            JSONObject(line)
        } catch (e: Exception) {
            throw ProvisionException("ta_transport_error", "KeyMint helper returned malformed output")
        }
        if (!json.optBoolean("ok", false)) {
            throw ProvisionException(
                json.optString("code", "ta_transport_error"),
                json.optString("message", "KeyMint request failed"),
            )
        }
        return decodeHex(json.optString("payload_hex"))
            ?: throw ProvisionException("invalid_ta_response", "KeyMint returned no CSR")
    }

    private fun submitCsr(csr: ByteArray, challenge: ByteArray): ByteArray {
        val encoded = Base64.encodeToString(
            challenge,
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING,
        )
        val response = post("$SIGN_CERTIFICATES_URL?challenge=$encoded", csr)
        val top = RkpCbor.decode(response) as? List<*>
            ?: throw ProvisionException("invalid_response", "RKP certificate response is not an array")
        if (top.isEmpty()) {
            throw ProvisionException("invalid_response", "RKP certificate response is empty")
        }
        val inner = (top[0] as? List<*>) ?: top
        val shared = inner.getOrNull(0) as? ByteArray
            ?: throw ProvisionException("invalid_response", "RKP response has no shared chain")
        val unique = (inner.getOrNull(1) as? List<*>)?.firstOrNull() as? ByteArray
            ?: throw ProvisionException("invalid_response", "RKP response has no unique chain")
        return shared + unique
    }

    /** Splits the concatenated DER stream `signCertificates` returns. */
    private fun parseCertificates(chain: ByteArray): List<X509Certificate> {
        val factory = CertificateFactory.getInstance("X.509")
        val certificates = mutableListOf<X509Certificate>()
        var offset = 0
        while (offset < chain.size) {
            if (chain[offset] != 0x30.toByte()) {
                throw ProvisionException("invalid_chain", "Certificate chain has trailing data")
            }
            val (header, length) = derLength(chain, offset)
                ?: throw ProvisionException("invalid_chain", "Certificate chain has a bad length")
            val end = offset + header + length
            if (end > chain.size) {
                throw ProvisionException("invalid_chain", "Certificate chain is truncated")
            }
            val certificate = factory.generateCertificate(chain.copyOfRange(offset, end).inputStream())
                as X509Certificate
            certificates += certificate
            offset = end
        }
        if (certificates.isEmpty()) {
            throw ProvisionException("invalid_chain", "Certificate chain is empty")
        }
        return certificates
    }

    private fun derLength(bytes: ByteArray, offset: Int): Pair<Int, Int>? {
        if (offset + 2 > bytes.size) return null
        val first = bytes[offset + 1].toInt() and 0xff
        if (first < 0x80) return 2 to first
        val count = first and 0x7f
        if (count == 0 || count > 4 || offset + 2 + count > bytes.size) return null
        var length = 0
        for (i in 0 until count) length = (length shl 8) or (bytes[offset + 2 + i].toInt() and 0xff)
        return (2 + count) to length
    }

    private fun verifyChainContains(certificates: List<X509Certificate>, expected: ECPublicKey) {
        val matches = certificates.any { certificate ->
            (certificate.publicKey as? ECPublicKey)?.w == expected.w
        }
        if (!matches) {
            throw ProvisionException("key_mismatch", "Issued chain does not match the generated key")
        }
    }

    /** Leaf first, each following entry the issuer of the one before it. */
    private fun orderChain(certificates: List<X509Certificate>): List<X509Certificate> {
        val leaf = certificates.firstOrNull { candidate ->
            certificates.none { other ->
                other.subjectX500Principal != other.issuerX500Principal &&
                    other.issuerX500Principal == candidate.subjectX500Principal
            }
        } ?: throw ProvisionException("invalid_chain", "Certificate chain has no leaf")

        val ordered = mutableListOf(leaf)
        var current = leaf
        while (current.subjectX500Principal != current.issuerX500Principal) {
            current = certificates.firstOrNull {
                it.subjectX500Principal == current.issuerX500Principal
            } ?: throw ProvisionException("invalid_chain", "Certificate chain is missing an issuer")
            if (ordered.any { it == current }) {
                throw ProvisionException("invalid_chain", "Certificate chain contains a cycle")
            }
            ordered += current
        }
        return ordered
    }

    private fun buildKeyboxXml(privateKey: PrivateKey, chain: List<X509Certificate>): String =
        buildString {
            appendLine("<?xml version=\"1.0\"?>")
            appendLine("<AndroidAttestation>")
            appendLine("    <NumberOfKeyboxes>1</NumberOfKeyboxes>")
            appendLine("    <Keybox DeviceID=\"$DEVICE_ID\">")
            appendLine("        <Key algorithm=\"ecdsa\">")
            appendLine("            <PrivateKey format=\"pem\">")
            append(indent(pem("PRIVATE KEY", privateKey.encoded), "                "))
            appendLine("            </PrivateKey>")
            appendLine("            <CertificateChain>")
            appendLine("                <NumberOfCertificates>${chain.size}</NumberOfCertificates>")
            for (certificate in chain) {
                appendLine("                <Certificate format=\"pem\">")
                append(indent(pem("CERTIFICATE", certificate.encoded), "                    "))
                appendLine("                </Certificate>")
            }
            appendLine("            </CertificateChain>")
            appendLine("        </Key>")
            appendLine("    </Keybox>")
            appendLine("</AndroidAttestation>")
        }

    private fun pem(label: String, der: ByteArray): String = buildString {
        appendLine("-----BEGIN $label-----")
        Base64.encodeToString(der, Base64.NO_WRAP).chunked(64).forEach { appendLine(it) }
        appendLine("-----END $label-----")
    }

    private fun indent(block: String, prefix: String): String =
        block.trimEnd('\n').lineSequence().joinToString("\n") { prefix + it } + "\n"

    private fun post(url: String, body: ByteArray): ByteArray {
        val connection = (URL(url).openConnection() as HttpsURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            doOutput = true
            useCaches = false
            setRequestProperty("Content-Type", "application/cbor")
            setRequestProperty("Accept", "application/cbor")
            setRequestProperty("User-Agent", USER_AGENT)
        }
        try {
            connection.outputStream.use { it.write(body) }
            val status = connection.responseCode
            if (status != HttpURLConnection.HTTP_OK) {
                val code = if (status == HTTP_DEVICE_NOT_REGISTERED) {
                    "device_not_registered"
                } else {
                    "http_$status"
                }
                throw ProvisionException(code, "RKP server returned HTTP $status")
            }
            return connection.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    if (out.size() + count > MAX_RESPONSE_BYTES) {
                        throw ProvisionException("invalid_response", "RKP response is too large")
                    }
                    out.write(buffer, 0, count)
                }
                out.toByteArray()
            }
        } catch (e: IOException) {
            throw ProvisionException("network", "RKP request failed: ${e.javaClass.simpleName}")
        } finally {
            connection.disconnect()
        }
    }

    private fun fixed32(value: BigInteger): ByteArray {
        val raw = value.toByteArray()
        val out = ByteArray(32)
        val count = minOf(raw.size, out.size)
        val start = raw.size - count
        raw.copyInto(out, out.size - count, start, start + count)
        return out
    }

    private fun hex(bytes: ByteArray): String =
        bytes.joinToString("") { String.format(Locale.US, "%02x", it) }

    private fun decodeHex(text: String): ByteArray? {
        if (text.isEmpty() || text.length % 2 != 0) return null
        val out = ByteArray(text.length / 2)
        for (i in out.indices) {
            val high = Character.digit(text[i * 2], 16)
            val low = Character.digit(text[i * 2 + 1], 16)
            if (high < 0 || low < 0) return null
            out[i] = ((high shl 4) or low).toByte()
        }
        return out
    }

    private companion object {
        const val SERVER = "https://remoteprovisioning.googleapis.com/v1"
        const val FETCH_EEK_URL = "$SERVER:fetchEekChain"
        const val SIGN_CERTIFICATES_URL = "$SERVER:signCertificates"
        const val DEVICE_ID = "Yasvara-RKP"
        const val USER_AGENT = "Yasvara-Laras"
        const val TIMEOUT_MS = 15_000
        const val MAX_RESPONSE_BYTES = 256 * 1024
        const val MAX_CHALLENGE_LEN = 64
        const val HTTP_DEVICE_NOT_REGISTERED = 444
    }
}
