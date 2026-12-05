/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.yasvara.laras.tiles

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.ServiceManager
import android.os.SystemClock
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.view.WindowManager
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import kotlin.math.abs
import kotlin.math.roundToInt
import yasvara.pantau.IPantau

/**
 * Lightweight zero-IPC shared-memory reader for `pantaud`'s sealed `memfd` seqlock snapshot.
 * Connects lazily on demand and releases immediately when the last QS tile stops listening.
 */
internal object PantauQuickReader {
    private const val SERVICE_NAME = "yasvara.pantau"
    private const val MAGIC = 0x31544E50
    private const val VERSION = 2
    private const val SNAP_SIZE = 2688
    private const val HDR_MAGIC = 0
    private const val HDR_VERSION = 4
    private const val HDR_SEQ = 12
    private const val OFF_THERM_CPU = 316
    private const val OFF_THERM_BAT = 324
    private const val OFF_PWR_MW = 388
    private const val OFF_PWR_CHG = 409
    private const val OFF_DISP_HZ = 412
    private const val OFF_FPS_CUR_X100 = 476

    const val MASK_THERMAL = 1L shl 2
    const val MASK_POWER = 1L shl 4
    const val MASK_DISPLAY = 1L shl 5
    const val MASK_FPS = 1L shl 7

    @Volatile private var service: IPantau? = null
    @Volatile private var mapped: ByteBuffer? = null
    private var activeMask = 0L

    data class Sample(
        val powerMw: Int,
        val charging: Boolean,
        val cpuDeciC: Int,
        val batDeciC: Int,
        val dispHz: Int,
        val fpsX100: Int,
    )

    @Synchronized
    fun acquire(mask: Long) {
        activeMask = activeMask or mask
        ensureConnected()
        runCatching { service?.setConsumers(activeMask) }
    }

    @Synchronized
    fun release(mask: Long) {
        activeMask = activeMask and mask.inv()
        runCatching { service?.setConsumers(activeMask) }
    }

    private fun ensureConnected() {
        if (mapped != null && service != null) return
        val binder = runCatching { ServiceManager.checkService(SERVICE_NAME) }.getOrNull() ?: return
        val iface = runCatching { IPantau.Stub.asInterface(binder) }.getOrNull() ?: return
        val pfd = runCatching { iface.snapshotFd() }.getOrNull() ?: return
        try {
            FileInputStream(pfd.fileDescriptor).use { fis ->
                val buf =
                    fis.channel
                        .map(FileChannel.MapMode.READ_ONLY, 0L, SNAP_SIZE.toLong())
                        .order(ByteOrder.LITTLE_ENDIAN)
                if (
                    buf.getInt(HDR_MAGIC) == MAGIC &&
                        (buf.getShort(HDR_VERSION).toInt() and 0xFFFF) == VERSION
                ) {
                    service = iface
                    mapped = buf
                }
            }
        } catch (_: Throwable) {
        } finally {
            runCatching { pfd.close() }
        }
    }

    fun read(): Sample? {
        val buf = mapped ?: return null
        repeat(3) {
            val s1 = buf.getInt(HDR_SEQ)
            if ((s1 and 1) != 0) return@repeat
            val powerMw = buf.getInt(OFF_PWR_MW)
            val charging = buf.get(OFF_PWR_CHG).toInt() != 0
            val cpuDeciC = buf.getShort(OFF_THERM_CPU).toInt()
            val batDeciC = buf.getShort(OFF_THERM_BAT).toInt()
            val dispHz = buf.getShort(OFF_DISP_HZ).toInt() and 0xFFFF
            val fpsX100 = buf.getInt(OFF_FPS_CUR_X100)
            val s2 = buf.getInt(HDR_SEQ)
            if (s1 == s2) {
                return Sample(powerMw, charging, cpuDeciC, batDeciC, dispHz, fpsX100)
            }
        }
        return null
    }
}

/**
 * Live UFS / Block Disk I/O QS Tile (`R 14M · W 3M/s`).
 * Polls `/proc/diskstats` ONLY while the QS panel is visibly open (0% CPU when closed).
 */
class DiskIoTile : TileService() {
    private val handler = Handler(Looper.getMainLooper())
    private var lastReadSectors = -1L
    private var lastWriteSectors = -1L
    private var lastTimeMs = 0L
    private var listening = false

    private val tick =
        object : Runnable {
            override fun run() {
                if (!listening) return
                updateSample()
                handler.postDelayed(this, 1000L)
            }
        }

    override fun onStartListening() {
        super.onStartListening()
        listening = true
        val (r, w) = readBlockSectors()
        lastReadSectors = r
        lastWriteSectors = w
        lastTimeMs = SystemClock.elapsedRealtime()
        qsTile?.apply {
            state = Tile.STATE_ACTIVE
            label = "Disk I/O"
            subtitle = "0 KB/s"
            updateTile()
        }
        handler.removeCallbacks(tick)
        handler.postDelayed(tick, 1000L)
    }

    override fun onStopListening() {
        listening = false
        handler.removeCallbacks(tick)
        super.onStopListening()
    }

    override fun onClick() {
        updateSample()
    }

    private fun updateSample() {
        val now = SystemClock.elapsedRealtime()
        val (r, w) = readBlockSectors()
        val dtMs = (now - lastTimeMs).coerceAtLeast(250L)
        val rBps =
            if (lastReadSectors >= 0 && r >= lastReadSectors) {
                ((r - lastReadSectors) * 512L * 1000L) / dtMs
            } else 0L
        val wBps =
            if (lastWriteSectors >= 0 && w >= lastWriteSectors) {
                ((w - lastWriteSectors) * 512L * 1000L) / dtMs
            } else 0L
        lastReadSectors = r
        lastWriteSectors = w
        lastTimeMs = now

        qsTile?.apply {
            state = if (rBps + wBps > 64 * 1024L) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            label = "Disk I/O"
            subtitle = "R ${fmtRate(rBps)} · W ${fmtRate(wBps)}"
            updateTile()
        }
    }

    private fun readBlockSectors(): Pair<Long, Long> {
        var readSum = 0L
        var writeSum = 0L
        try {
            File("/proc/diskstats").forEachLine { line ->
                val parts = line.trim().split(Regex("\\s+"))
                if (parts.size >= 10) {
                    val dev = parts[2]
                    // Top-level UFS / NVMe / MMC whole block devices only (avoid double-counting partitions).
                    val isWhole =
                        (dev.startsWith("sd") && dev.length == 3) ||
                            (dev.startsWith("mmcblk") && !dev.contains('p')) ||
                            (dev.startsWith("dm-") && dev.length <= 5)
                    if (isWhole) {
                        readSum += parts[5].toLongOrNull() ?: 0L
                        writeSum += parts[9].toLongOrNull() ?: 0L
                    }
                }
            }
        } catch (_: Throwable) {}
        return readSum to writeSum
    }

    private fun fmtRate(bps: Long): String =
        when {
            bps >= 1024L * 1024L -> "${(bps / (1024L * 1024L))}M"
            bps >= 1024L -> "${bps / 1024L}K"
            else -> "0K"
        }
}

/**
 * Live Charging / Drain Wattage & Battery Temp QS Tile (`⚡ 33W · 36°C`).
 * Reads `pantaud` memfd seqlock with `BatteryManager` fallback; 0% idle cost.
 */
class PowerWattTile : TileService() {
    private val handler = Handler(Looper.getMainLooper())
    private var listening = false

    private val tick =
        object : Runnable {
            override fun run() {
                if (!listening) return
                updateSample()
                handler.postDelayed(this, 1500L)
            }
        }

    override fun onStartListening() {
        super.onStartListening()
        listening = true
        PantauQuickReader.acquire(PantauQuickReader.MASK_POWER or PantauQuickReader.MASK_THERMAL)
        updateSample()
        handler.removeCallbacks(tick)
        handler.postDelayed(tick, 1500L)
    }

    override fun onStopListening() {
        listening = false
        handler.removeCallbacks(tick)
        PantauQuickReader.release(PantauQuickReader.MASK_POWER or PantauQuickReader.MASK_THERMAL)
        super.onStopListening()
    }

    override fun onClick() {
        updateSample()
    }

    private fun updateSample() {
        val snap = PantauQuickReader.read()
        val wattText: String
        val tempText: String
        val isCharging: Boolean

        if (snap != null && snap.powerMw != 0) {
            isCharging = snap.charging
            val watts = abs(snap.powerMw) / 1000f
            wattText =
                if (isCharging) "⚡ ${"%.1f".format(watts)}W" else "-${"%.1f".format(watts)}W"
            tempText = if (snap.batDeciC > 0) " · ${snap.batDeciC / 10}°C" else ""
        } else {
            val bm = getSystemService(BatteryManager::class.java)
            val intent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val plugged = intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
            isCharging = plugged != 0
            val mv = (intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 4000) ?: 4000).coerceAtLeast(3000)
            val deciC = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
            val ua = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) ?: 0
            val watts = (abs(ua.toLong()) * mv.toLong()) / 1_000_000_000f
            wattText =
                if (isCharging) "⚡ ${"%.1f".format(watts)}W" else "-${"%.1f".format(watts)}W"
            tempText = if (deciC > 0) " · ${deciC / 10}°C" else ""
        }

        qsTile?.apply {
            state = if (isCharging) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            label = "Power"
            subtitle = "$wattText$tempText"
            updateTile()
        }
    }
}

/**
 * Live FPS / Display Hz & SoC Thermal QS Tile (`120 Hz · 38°C`), backed by `pantaud` memfd.
 */
class FpsTempTile : TileService() {
    private val handler = Handler(Looper.getMainLooper())
    private var listening = false

    private val tick =
        object : Runnable {
            override fun run() {
                if (!listening) return
                updateSample()
                handler.postDelayed(this, 1000L)
            }
        }

    override fun onStartListening() {
        super.onStartListening()
        listening = true
        PantauQuickReader.acquire(
            PantauQuickReader.MASK_FPS or
                PantauQuickReader.MASK_DISPLAY or
                PantauQuickReader.MASK_THERMAL
        )
        updateSample()
        handler.removeCallbacks(tick)
        handler.postDelayed(tick, 1000L)
    }

    override fun onStopListening() {
        listening = false
        handler.removeCallbacks(tick)
        PantauQuickReader.release(
            PantauQuickReader.MASK_FPS or
                PantauQuickReader.MASK_DISPLAY or
                PantauQuickReader.MASK_THERMAL
        )
        super.onStopListening()
    }

    override fun onClick() {
        updateSample()
    }

    private fun updateSample() {
        val snap = PantauQuickReader.read()
        val wm = getSystemService(WindowManager::class.java)
        val fallbackHz = wm?.defaultDisplay?.refreshRate?.roundToInt() ?: 120
        val fpsText =
            when {
                snap != null && snap.fpsX100 > 0 -> "${snap.fpsX100 / 100} FPS"
                snap != null && snap.dispHz > 0 -> "${snap.dispHz} Hz"
                else -> "$fallbackHz Hz"
            }
        val tempText =
            if (snap != null && snap.cpuDeciC > 0) " · ${snap.cpuDeciC / 10}°C" else ""
        qsTile?.apply {
            state = Tile.STATE_ACTIVE
            label = "FPS & Temp"
            subtitle = "$fpsText$tempText"
            updateTile()
        }
    }
}

/**
 * Instant Refresh Rate Cycle QS Tile (`Auto 120 → Lock 120 → 90 → 60 Hz`), zero restart.
 */
class RefreshRateTile : TileService() {
    private data class Mode(val label: String, val minHz: Float, val peakHz: Float)

    private val modes =
        listOf(
            Mode("Auto 120 Hz", 0f, 120f),
            Mode("Lock 120 Hz", 120f, 120f),
            Mode("90 Hz", 60f, 90f),
            Mode("60 Hz", 60f, 60f),
        )

    override fun onStartListening() {
        super.onStartListening()
        refresh()
    }

    override fun onClick() {
        val cur = currentIndex()
        val next = modes[(cur + 1) % modes.size]
        runCatching {
            Settings.System.putFloat(contentResolver, Settings.System.MIN_REFRESH_RATE, next.minHz)
            Settings.System.putFloat(contentResolver, Settings.System.PEAK_REFRESH_RATE, next.peakHz)
        }
        refresh()
    }

    private fun currentIndex(): Int {
        val peak = runCatching { Settings.System.getFloat(contentResolver, Settings.System.PEAK_REFRESH_RATE, 120f) }.getOrDefault(120f)
        val min = runCatching { Settings.System.getFloat(contentResolver, Settings.System.MIN_REFRESH_RATE, 0f) }.getOrDefault(0f)
        return when {
            peak <= 65f -> 3
            peak <= 95f -> 2
            min >= 115f -> 1
            else -> 0
        }
    }

    private fun refresh() {
        val idx = currentIndex()
        qsTile?.apply {
            state = if (idx <= 1) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            label = "Refresh Rate"
            subtitle = modes[idx].label
            updateTile()
        }
    }
}

/**
 * Caffeine Keep-Screen-On QS Tile (`Off → 5m → 15m → 30m → ∞`), auto-releases on screen off.
 */
class CaffeineTile : TileService() {
    private val durationsMin = intArrayOf(0, 5, 15, 30, -1)
    private var stepIndex = 0
    private var wakeLock: PowerManager.WakeLock? = null
    private val handler = Handler(Looper.getMainLooper())
    private var receiverRegistered = false

    private val screenOffReceiver =
        object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                    releaseLock()
                }
            }
        }

    private val expire = Runnable { releaseLock() }

    override fun onStartListening() {
        super.onStartListening()
        refresh()
    }

    override fun onClick() {
        stepIndex = (stepIndex + 1) % durationsMin.size
        val mins = durationsMin[stepIndex]
        if (mins == 0) {
            releaseLock()
        } else {
            acquireLock(mins)
        }
    }

    override fun onDestroy() {
        releaseLock()
        super.onDestroy()
    }

    private fun acquireLock(minutes: Int) {
        val pm = getSystemService(PowerManager::class.java) ?: return
        if (wakeLock == null) {
            @Suppress("DEPRECATION")
            wakeLock = pm.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK, "Laras:CaffeineTile")
            wakeLock?.setReferenceCounted(false)
        }
        handler.removeCallbacks(expire)
        if (minutes > 0) {
            val ms = minutes * 60_000L
            wakeLock?.acquire(ms)
            handler.postDelayed(expire, ms)
        } else {
            wakeLock?.acquire()
        }
        if (!receiverRegistered) {
            runCatching {
                val filter = IntentFilter(Intent.ACTION_SCREEN_OFF)
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                    registerReceiver(screenOffReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
                } else {
                    @Suppress("UnspecifiedRegisterReceiverFlag")
                    registerReceiver(screenOffReceiver, filter)
                }
                receiverRegistered = true
            }
        }
        refresh()
    }

    private fun releaseLock() {
        stepIndex = 0
        handler.removeCallbacks(expire)
        try {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        } catch (_: Throwable) {}
        if (receiverRegistered) {
            try {
                unregisterReceiver(screenOffReceiver)
            } catch (_: IllegalArgumentException) {}
            receiverRegistered = false
        }
        refresh()
    }

    private fun refresh() {
        val mins = durationsMin[stepIndex]
        qsTile?.apply {
            state = if (mins == 0) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
            label = "Caffeine"
            subtitle =
                when (mins) {
                    0 -> "Off"
                    -1 -> "∞"
                    else -> "${mins} min"
                }
            updateTile()
        }
    }
}
