package com.cyberlap.btprint

import android.content.Context
import kotlinx.coroutines.runBlocking

/**
 * Synchronous facade over [SettingsStore] for background services and legacy callers.
 * New Compose UI should collect [SettingsStore.settings] directly.
 */
class Prefs(ctx: Context) {
    private val store = SettingsStore.get(ctx)

    private fun current(): AppSettings = runBlocking { store.snapshot() }

    var printerMac: String?
        get() = current().printerMac
        set(v) = runBlocking { store.setPrinterMac(v) }

    var printerName: String?
        get() = current().printerName
        set(v) = runBlocking { store.setPrinterName(v) }

    /** 58 or 80 */
    var paperMm: Int
        get() = current().paperMm
        set(v) = runBlocking { store.setPaperMm(v) }

    val dots: Int get() = dotsFor(paperMm)

    /** 40..230 threshold; higher = darker output. Default 160. */
    var darkness: Int
        get() = current().darkness
        set(v) = runBlocking { store.setDarkness(v) }

    var feedLines: Int
        get() = current().feedLines
        set(v) = runBlocking { store.setFeedLines(v) }

    var dither: Boolean
        get() = current().dither
        set(v) = runBlocking { store.setDither(v) }

    var autoCut: Boolean
        get() = current().autoCut
        set(v) = runBlocking { store.setAutoCut(v) }

    var cashDrawer: Boolean
        get() = current().cashDrawer
        set(v) = runBlocking { store.setCashDrawer(v) }

    var slowMode: Boolean
        get() = current().slowMode
        set(v) = runBlocking { store.setSlowMode(v) }

    /** Side margin in dots: content is shrunk and centred so printers whose head
     *  does not reach the paper edge stop clipping the first/last characters. */
    var marginDots: Int
        get() = current().marginDots
        set(v) = runBlocking { store.setMarginDots(v) }

    /** Keep a foreground "ready" service alive so OEM ROMs let the print spooler bind instantly. */
    var alwaysReady: Boolean
        get() = current().alwaysReady
        set(v) = runBlocking { store.setAlwaysReady(v) }

    /** Keep the Bluetooth link open between jobs (closed after 60 s idle). */
    var keepConnection: Boolean
        get() = current().keepConnection
        set(v) = runBlocking { store.setKeepConnection(v) }

    /** Send the whole page as ONE GS v 0 command instead of horizontal bands. */
    var singleRaster: Boolean
        get() = current().singleRaster
        set(v) = runBlocking { store.setSingleRaster(v) }

    /** Last print-service failure, surfaced in MainActivity. */
    var lastError: String?
        get() = current().lastError
        set(v) = runBlocking { store.setLastError(v) }

    /** 0 = GS v 0 raster (modern), 1 = ESC * bit-image (legacy/compatible). */
    var rasterMode: Int
        get() = current().rasterMode
        set(v) = runBlocking { store.setRasterMode(v) }

    companion object {
        const val DOTS_58 = 384
        const val DOTS_80 = 576
        fun dotsFor(mm: Int) = if (mm <= 58) DOTS_58 else DOTS_80
    }
}
