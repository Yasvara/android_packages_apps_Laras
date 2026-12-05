/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.yasvara.laras.data

import android.content.ContentResolver
import android.content.Context
import android.content.SharedPreferences
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch

/** Reads, writes and observes [Pref]s in the settings providers, with local fallback when unprivileged. */
class SettingsRepository(
    private val resolver: ContentResolver,
    private val fallbackPrefs: SharedPreferences? = null,
) {
    constructor(context: Context) : this(
        context.contentResolver,
        context.applicationContext.getSharedPreferences(LOCAL_PREFS_NAME, Context.MODE_PRIVATE),
    )

    fun <T> read(pref: Pref<T>): T = pref.decode(readRaw(pref))

    fun <T> write(pref: Pref<T>, value: T) {
        if (pref is JsonFieldPref<*>) {
            // Read, merge and write as one step, so two fields changed together both stay.
            synchronized(this) {
                writeRaw(pref.namespace, pref.key, pref.merge(readRaw(pref), value))
            }
        } else {
            writeRaw(pref.namespace, pref.key, pref.encode(value))
        }
    }

    /**
     * Sets [fields] of the JSON object setting [key] together (null removes one), keeping its
     * other fields: a read, merge and write as one step ([mergeJsonFields]).
     */
    fun mergeFields(namespace: Namespace, key: String, fields: Map<String, String?>) {
        synchronized(this) {
            writeRaw(namespace, key, mergeJsonFields(readRaw(namespace, key), fields))
        }
    }

    /** Writes a setting's string as stored; null deletes it. Falls back locally if unprivileged. */
    fun writeRaw(namespace: Namespace, key: String, raw: String?) {
        val storageKey = localKey(namespace, key)
        val systemWritten = try {
            when (namespace) {
                Namespace.SYSTEM -> Settings.System.putString(resolver, key, raw)
                Namespace.SECURE -> Settings.Secure.putString(resolver, key, raw)
                Namespace.GLOBAL -> Settings.Global.putString(resolver, key, raw)
            }
            true
        } catch (e: SecurityException) {
            Log.w(TAG, "System settings write blocked for $storageKey; using local fallback", e)
            false
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "System settings refused $storageKey=$raw", e)
            false
        } catch (e: Throwable) {
            Log.w(TAG, "System settings write failed for $storageKey; using local fallback", e)
            false
        }
        if (systemWritten) {
            localOverrides.remove(storageKey)
            fallbackPrefs?.edit()?.remove(storageKey)?.apply()
        } else {
            localOverrides[storageKey] = raw ?: NULL_SENTINEL
            fallbackPrefs?.edit()?.putString(storageKey, raw ?: NULL_SENTINEL)?.apply()
            localChanges.tryEmit(Unit)
        }
    }

    fun snapshot(prefs: Collection<Pref<*>>) = PrefSnapshot(prefs.associateWith { read(it) })

    /** Emits a fresh snapshot now and after any of [prefs] changes, from any writer. */
    fun observe(prefs: Collection<Pref<*>>): Flow<PrefSnapshot> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(snapshot(prefs))
            }
        }
        prefs.map(::uriFor).distinct().forEach { uri ->
            runCatching { resolver.registerContentObserver(uri, false, observer) }
        }
        val localJob = launch {
            localChanges.collect { trySend(snapshot(prefs)) }
        }
        send(snapshot(prefs))
        awaitClose {
            localJob.cancel()
            runCatching { resolver.unregisterContentObserver(observer) }
        }
    }.conflate().flowOn(Dispatchers.IO)

    private fun readRaw(pref: Pref<*>): String? = readRaw(pref.namespace, pref.key)

    /** A setting's string as stored, or null when it is not set or unreadable. */
    fun readRaw(namespace: Namespace, key: String): String? {
        val storageKey = localKey(namespace, key)
        localOverrides[storageKey]?.let { cached ->
            return if (cached == NULL_SENTINEL) null else cached
        }
        fallbackPrefs?.takeIf { it.contains(storageKey) }?.let { prefs ->
            val stored = prefs.getString(storageKey, NULL_SENTINEL) ?: NULL_SENTINEL
            localOverrides[storageKey] = stored
            return if (stored == NULL_SENTINEL) null else stored
        }
        return try {
            when (namespace) {
                Namespace.SYSTEM -> Settings.System.getString(resolver, key)
                Namespace.SECURE -> Settings.Secure.getString(resolver, key)
                Namespace.GLOBAL -> Settings.Global.getString(resolver, key)
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "System settings read blocked for $storageKey", e)
            null
        } catch (e: Throwable) {
            Log.w(TAG, "System settings read failed for $storageKey", e)
            null
        }
    }

    private fun uriFor(pref: Pref<*>): Uri = when (pref.namespace) {
        Namespace.SYSTEM -> Settings.System.getUriFor(pref.key)
        Namespace.SECURE -> Settings.Secure.getUriFor(pref.key)
        Namespace.GLOBAL -> Settings.Global.getUriFor(pref.key)
    }

    private fun localKey(namespace: Namespace, key: String) = "${namespace.name}:$key"

    private companion object {
        const val TAG = "SettingsRepository"
        const val LOCAL_PREFS_NAME = "laras_settings_fallback"
        const val NULL_SENTINEL = "\u0000__NULL__"
        val localOverrides = ConcurrentHashMap<String, String>()
        val localChanges = MutableSharedFlow<Unit>(extraBufferCapacity = 16)
    }
}
