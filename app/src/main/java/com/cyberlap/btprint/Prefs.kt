package com.cyberlap.btprint

import android.content.Context

/**
 * Non-blocking facade over [SettingsStore] for background services and legacy callers.
 * Reads come from the coherent in-memory cache; writes update the cache immediately and
 * flush asynchronously in strict FIFO order on an IO dispatcher (never blocking the main
 * thread on fsync and never throwing InterruptedException on cancelled print threads).
 *
 * New Compose UI should collect [SettingsStore.settings] directly.
 */
class Prefs internal constructor(private val store: SettingsStore) {
    constructor(ctx: Context) : this(SettingsStore.get(ctx))

    private fun current(): AppSettings = store.currentSync()

    var printerMac: String?
        get() = current().printerMac
        set(v) = store.enqueueUpdate(
            { it.copy(printerMac = v) },
            { with(store) { it.setNullableString(SettingsStore.KEY_MAC, v) } },
        )

    var printerName: String?
        get() = current().printerName
        set(v) = store.enqueueUpdate(
            { it.copy(printerName = v) },
            { with(store) { it.setNullableString(SettingsStore.KEY_NAME, v) } },
        )

    /** 58 or 80 */
    var paperMm: Int
        get() = current().paperMm
        set(v) = store.enqueueUpdate(
            { it.copy(paperMm = v) },
            { it[SettingsStore.KEY_PAPER] = v },
        )

    val dots: Int get() = dotsFor(paperMm)

    /** 40..230 threshold; higher = darker output. Default 160. */
    var darkness: Int
        get() = current().darkness
        set(v) {
            val clamped = v.coerceIn(SettingsStore.DARKNESS_MIN, SettingsStore.DARKNESS_MAX)
            store.enqueueUpdate({ it.copy(darkness = clamped) }, { it[SettingsStore.KEY_DARK] = clamped })
        }

    var feedLines: Int
        get() = current().feedLines
        set(v) {
            val clamped = v.coerceIn(SettingsStore.FEED_MIN, SettingsStore.FEED_MAX)
            store.enqueueUpdate({ it.copy(feedLines = clamped) }, { it[SettingsStore.KEY_FEED] = clamped })
        }

    var dither: Boolean
        get() = current().dither
        set(v) = store.enqueueUpdate({ it.copy(dither = v) }, { it[SettingsStore.KEY_DITHER] = v })

    var autoCut: Boolean
        get() = current().autoCut
        set(v) = store.enqueueUpdate({ it.copy(autoCut = v) }, { it[SettingsStore.KEY_CUT] = v })

    var cashDrawer: Boolean
        get() = current().cashDrawer
        set(v) = store.enqueueUpdate({ it.copy(cashDrawer = v) }, { it[SettingsStore.KEY_DRAWER] = v })

    var slowMode: Boolean
        get() = current().slowMode
        set(v) = store.enqueueUpdate({ it.copy(slowMode = v) }, { it[SettingsStore.KEY_SLOW] = v })

    /** Side margin in dots: content is shrunk and centred so printers whose head
     *  does not reach the paper edge stop clipping the first/last characters. */
    var marginDots: Int
        get() = current().marginDots
        set(v) {
            val clamped = v.coerceIn(SettingsStore.MARGIN_MIN, SettingsStore.MARGIN_MAX)
            store.enqueueUpdate({ it.copy(marginDots = clamped) }, { it[SettingsStore.KEY_MARGIN] = clamped })
        }

    /** Keep a foreground "ready" service alive so OEM ROMs let the print spooler bind instantly. */
    var alwaysReady: Boolean
        get() = current().alwaysReady
        set(v) = store.enqueueUpdate({ it.copy(alwaysReady = v) }, { it[SettingsStore.KEY_ALWAYS_READY] = v })

    /** Keep the Bluetooth link open between jobs (closed after 60 s idle). */
    var keepConnection: Boolean
        get() = current().keepConnection
        set(v) = store.enqueueUpdate({ it.copy(keepConnection = v) }, { it[SettingsStore.KEY_KEEP_CONN] = v })

    /** Send the whole page as ONE GS v 0 command instead of horizontal bands. */
    var singleRaster: Boolean
        get() = current().singleRaster
        set(v) = store.enqueueUpdate({ it.copy(singleRaster = v) }, { it[SettingsStore.KEY_SINGLE_RASTER] = v })

    /** Last print-service failure, surfaced in MainActivity. */
    var lastError: String?
        get() = current().lastError
        set(v) = setError(v, isPrinterFailure = false)

    /** True only when [lastError] came from a printer connection or send failure. */
    val lastErrorIsPrinter: Boolean
        get() = current().lastErrorIsPrinter

    fun setError(message: String?, isPrinterFailure: Boolean) {
        val printerFlag = message != null && isPrinterFailure
        store.enqueueUpdate(
            { it.copy(lastError = message, lastErrorIsPrinter = printerFlag) },
            {
                with(store) { it.setNullableString(SettingsStore.KEY_LAST_ERROR, message) }
                it[SettingsStore.KEY_LAST_ERROR_IS_PRINTER] = printerFlag
            },
        )
    }

    /** Returns the custom name saved locally for [mac], or null if using the original Bluetooth name. */
    fun customName(mac: String): String? = current().customNames[mac]

    /** Saves or clears (when blank) the local custom name for [mac] without touching `mac` or `name`. */
    fun setCustomName(mac: String, name: String?) {
        store.enqueueUpdate(
            { it.copy(customNames = CustomPrinterNames.withCustomName(it.customNames, mac, name)) },
            { prefs ->
                val current = CustomPrinterNames.decode(prefs[SettingsStore.KEY_CUSTOM_NAMES])
                val updated = CustomPrinterNames.withCustomName(current, mac, name)
                if (updated.isEmpty()) {
                    prefs.remove(SettingsStore.KEY_CUSTOM_NAMES)
                } else {
                    prefs[SettingsStore.KEY_CUSTOM_NAMES] = CustomPrinterNames.encode(updated)
                }
            },
        )
    }

    /** 0 = GS v 0 raster (modern), 1 = ESC * bit-image (legacy/compatible). */
    var rasterMode: Int
        get() = current().rasterMode
        set(v) = store.enqueueUpdate({ it.copy(rasterMode = v) }, { it[SettingsStore.KEY_RASTER] = v })

    companion object {
        const val DOTS_58 = 384
        const val DOTS_80 = 576
        fun dotsFor(mm: Int) = if (mm <= 58) DOTS_58 else DOTS_80
    }
}
