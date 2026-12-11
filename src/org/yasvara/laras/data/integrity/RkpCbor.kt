/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.laras.data.integrity

import java.io.ByteArrayOutputStream

/**
 * Minimal CBOR (RFC 8949) for the RKP v2 exchange: only the major types Google's
 * `fetchEekChain` / `signCertificates` wire format uses (integers, byte and text strings,
 * arrays, maps; tags are unwrapped). Bounded like the Rust parsers: no indefinite lengths,
 * and a nesting and container limit so a hostile response cannot exhaust the heap.
 */
internal object RkpCbor {
    private const val MAX_DEPTH = 16
    private const val MAX_CONTAINER_ENTRIES = 1024
    private const val MAX_STRING_BYTES = 1 shl 20

    fun encode(value: Any?): ByteArray {
        val out = ByteArrayOutputStream()
        write(value, out)
        return out.toByteArray()
    }

    private fun write(value: Any?, out: ByteArrayOutputStream) {
        when (value) {
            is Int -> writeHead(0, value.toLong(), out)
            is Long -> if (value >= 0) writeHead(0, value, out) else writeHead(1, -1 - value, out)
            is ByteArray -> {
                writeHead(2, value.size.toLong(), out)
                out.write(value)
            }
            is String -> {
                val bytes = value.toByteArray(Charsets.UTF_8)
                writeHead(3, bytes.size.toLong(), out)
                out.write(bytes)
            }
            is List<*> -> {
                writeHead(4, value.size.toLong(), out)
                value.forEach { write(it, out) }
            }
            is Map<*, *> -> {
                writeHead(5, value.size.toLong(), out)
                value.forEach { (key, item) ->
                    write(key, out)
                    write(item, out)
                }
            }
            else -> throw IllegalArgumentException("unsupported CBOR value")
        }
    }

    private fun writeHead(major: Int, value: Long, out: ByteArrayOutputStream) {
        require(value >= 0) { "CBOR length must not be negative" }
        val head = major shl 5
        when {
            value < 24 -> out.write(head or value.toInt())
            value <= 0xff -> {
                out.write(head or 24)
                out.write(value.toInt())
            }
            value <= 0xffff -> {
                out.write(head or 25)
                out.write((value shr 8).toInt())
                out.write(value.toInt() and 0xff)
            }
            value <= 0xffff_ffffL -> {
                out.write(head or 26)
                for (shift in intArrayOf(24, 16, 8, 0)) out.write((value shr shift).toInt() and 0xff)
            }
            else -> {
                out.write(head or 27)
                for (shift in intArrayOf(56, 48, 40, 32, 24, 16, 8, 0)) {
                    out.write((value shr shift).toInt() and 0xff)
                }
            }
        }
    }

    fun decode(bytes: ByteArray): Any? {
        val reader = Reader(bytes)
        val value = reader.read(0)
        require(reader.done()) { "trailing CBOR data" }
        return value
    }

    private class Reader(private val bytes: ByteArray) {
        private var position = 0

        fun done() = position == bytes.size

        fun read(depth: Int): Any? {
            require(depth <= MAX_DEPTH) { "CBOR nesting exceeds the limit" }
            val byte = take(1)[0].toInt() and 0xff
            val major = byte shr 5
            val info = byte and 0x1f
            return when (major) {
                0 -> argument(info)
                1 -> -1L - argument(info)
                2 -> take(length(info))
                3 -> {
                    val text = take(length(info))
                    String(text, Charsets.UTF_8)
                }
                4 -> {
                    val count = boundedCount(info)
                    ArrayList<Any?>(count).apply { repeat(count) { add(read(depth + 1)) } }
                }
                5 -> {
                    val count = boundedCount(info)
                    LinkedHashMap<Any?, Any?>().apply {
                        repeat(count) { put(read(depth + 1), read(depth + 1)) }
                    }
                }
                // Tags carry no meaning here (COSE certificates may be tagged): unwrap them.
                6 -> {
                    argument(info)
                    read(depth + 1)
                }
                7 -> when (info) {
                    20 -> false
                    21 -> true
                    22, 23 -> null
                    in 24..27 -> {
                        argument(info)
                        null
                    }
                    else -> throw IllegalArgumentException("unsupported CBOR simple value")
                }
                else -> throw IllegalArgumentException("unsupported CBOR major type $major")
            }
        }

        private fun take(count: Int): ByteArray {
            require(count >= 0 && position + count <= bytes.size) { "truncated CBOR" }
            val slice = bytes.copyOfRange(position, position + count)
            position += count
            return slice
        }

        private fun argument(info: Int): Long = when (info) {
            in 0..23 -> info.toLong()
            24 -> readUnsigned(1)
            25 -> readUnsigned(2)
            26 -> readUnsigned(4)
            27 -> readUnsigned(8)
            else -> throw IllegalArgumentException("indefinite or reserved CBOR length")
        }

        private fun readUnsigned(count: Int): Long {
            var value = 0L
            for (byte in take(count)) value = (value shl 8) or (byte.toLong() and 0xff)
            return value
        }

        private fun length(info: Int): Int {
            val value = argument(info)
            require(value <= MAX_STRING_BYTES) { "CBOR string too large" }
            return value.toInt()
        }

        private fun boundedCount(info: Int): Int {
            val value = argument(info)
            require(value <= MAX_CONTAINER_ENTRIES) { "CBOR container too large" }
            return value.toInt()
        }
    }
}
