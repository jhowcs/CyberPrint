package com.cyberlap.btprint

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.concurrent.CountDownLatch

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = SettingsStore.DATASTORE_NAME,
    corruptionHandler = ReplaceFileCorruptionHandler { ex ->
        AppLog.e("Prefs", "corrupt settings store, resetting to defaults", ex)
        emptyPreferences()
    },
    produceMigrations = { ctx -> listOf(SharedPreferencesMigration(ctx, SettingsStore.LEGACY_PREFS_NAME)) },
)

/** Immutable snapshot of all persisted app settings. */
data class AppSettings(
    val printerMac: String? = null,
    val printerName: String? = null,
    val paperMm: Int = 80,
    val darkness: Int = 160,
    val feedLines: Int = 5,
    val dither: Boolean = false,
    val autoCut: Boolean = true,
    val cashDrawer: Boolean = false,
    val slowMode: Boolean = false,
    val marginDots: Int = 0,
    val alwaysReady: Boolean = true,
    val keepConnection: Boolean = true,
    val singleRaster: Boolean = true,
    val lastError: String? = null,
    val lastErrorIsPrinter: Boolean = false,
    val rasterMode: Int = 0,
    val customNames: Map<String, String> = emptyMap(),
) {
    val dots: Int get() = Prefs.dotsFor(paperMm)

    /** Returns the custom name saved for [mac], falling back to the original Bluetooth name. */
    fun displayNameFor(mac: String, originalName: String?, unnamedLabel: String): String =
        customNames[mac]?.takeIf { it.isNotBlank() }
            ?: PrinterPickerLogic.displayName(originalName, unnamedLabel)
}

/**
 * Preferences DataStore backing all app settings.
 *
 * - Automatically migrates existing 1.0.0 SharedPreferences ("iorder_print") on first read.
 * - Maintains a coherent in-memory cache so synchronous callers ([Prefs]) never block the
 *   main thread on fsync and never throw [InterruptedException] on cancelled job threads.
 * - Serializes disk writes in strict FIFO order on a single IO lane.
 * - Recovers cleanly from corrupt files or read [IOException] by falling back to defaults.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SettingsStore internal constructor(
    private val dataStore: DataStore<Preferences>,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1)),
) {
    private class WriteOp(
        val applyToPrefs: (MutablePreferences) -> Unit,
        val done: CompletableDeferred<Unit>? = null,
    )

    private val stateLock = Any()
    private val initLatch = CountDownLatch(1)
    private val initDeferred = CompletableDeferred<Unit>()
    @Volatile
    private var initialized = false
    private val pendingStateTransforms = ArrayList<(AppSettings) -> AppSettings>()
    private val _settings = MutableStateFlow(AppSettings())
    private val writeQueue = Channel<WriteOp>(Channel.UNLIMITED)

    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    init {
        scope.launch {
            val initial = safeReadDataStore()
            synchronized(stateLock) {
                var s = initial
                for (t in pendingStateTransforms) s = t(s)
                pendingStateTransforms.clear()
                _settings.value = s
                initialized = true
            }
            initLatch.countDown()
            initDeferred.complete(Unit)

            for (op in writeQueue) {
                try {
                    dataStore.edit(op.applyToPrefs)
                } catch (e: IOException) {
                    AppLog.e("Prefs", "failed writing settings", e)
                } finally {
                    op.done?.complete(Unit)
                }
            }
        }
    }

    private suspend fun safeReadDataStore(): AppSettings {
        val prefs = dataStore.data
            .catch { ex ->
                if (ex is IOException) {
                    AppLog.e("Prefs", "failed reading settings", ex)
                    emit(emptyPreferences())
                } else {
                    throw ex
                }
            }
            .first()
        return fromPreferences(prefs)
    }

    /**
     * Returns the latest coherent [AppSettings] without blocking on fsync or throwing
     * [InterruptedException] when called from an interrupted worker thread.
     */
    internal fun currentSync(): AppSettings {
        if (!initialized) awaitInitUninterruptibly()
        return _settings.value
    }

    private fun awaitInitUninterruptibly() {
        var interrupted = false
        try {
            while (true) {
                try {
                    initLatch.await()
                    return
                } catch (_: InterruptedException) {
                    interrupted = true
                }
            }
        } finally {
            if (interrupted) Thread.currentThread().interrupt()
        }
    }

    /** Non-blocking update: updates the in-memory cache immediately and persists FIFO on IO. */
    internal fun enqueueUpdate(
        updateState: (AppSettings) -> AppSettings,
        updatePrefs: (MutablePreferences) -> Unit,
    ) {
        synchronized(stateLock) {
            if (initialized) {
                _settings.value = updateState(_settings.value)
            } else {
                pendingStateTransforms += updateState
            }
            writeQueue.trySend(WriteOp(updatePrefs))
        }
    }

    /** Suspends until initial load and all previously enqueued writes have flushed to DataStore. */
    suspend fun awaitPendingWrites() {
        initDeferred.await()
        val barrier = CompletableDeferred<Unit>()
        writeQueue.send(WriteOp({}, barrier))
        barrier.await()
    }

    /** Suspends until initialized and returns the current settings snapshot. */
    suspend fun snapshot(): AppSettings {
        initDeferred.await()
        return _settings.value
    }

    /** Reads directly from DataStore after flushing any pending writes (useful for persistence checks). */
    internal suspend fun readPersisted(): AppSettings {
        awaitPendingWrites()
        return safeReadDataStore()
    }

    private suspend fun suspendUpdate(
        updateState: (AppSettings) -> AppSettings,
        updatePrefs: (MutablePreferences) -> Unit,
    ) {
        val done = CompletableDeferred<Unit>()
        synchronized(stateLock) {
            if (initialized) {
                _settings.value = updateState(_settings.value)
            } else {
                pendingStateTransforms += updateState
            }
            writeQueue.trySend(WriteOp(updatePrefs, done))
        }
        done.await()
    }

    suspend fun setPrinterMac(value: String?) = suspendUpdate(
        { it.copy(printerMac = value) },
        { it.setNullableString(KEY_MAC, value) },
    )

    suspend fun setPrinterName(value: String?) = suspendUpdate(
        { it.copy(printerName = value) },
        { it.setNullableString(KEY_NAME, value) },
    )

    suspend fun setPaperMm(value: Int) = suspendUpdate(
        { it.copy(paperMm = value) },
        { it[KEY_PAPER] = value },
    )

    suspend fun setDarkness(value: Int) {
        val clamped = value.coerceIn(DARKNESS_MIN, DARKNESS_MAX)
        suspendUpdate({ it.copy(darkness = clamped) }, { it[KEY_DARK] = clamped })
    }

    suspend fun setFeedLines(value: Int) {
        val clamped = value.coerceIn(FEED_MIN, FEED_MAX)
        suspendUpdate({ it.copy(feedLines = clamped) }, { it[KEY_FEED] = clamped })
    }

    suspend fun setDither(value: Boolean) = suspendUpdate(
        { it.copy(dither = value) },
        { it[KEY_DITHER] = value },
    )

    suspend fun setAutoCut(value: Boolean) = suspendUpdate(
        { it.copy(autoCut = value) },
        { it[KEY_CUT] = value },
    )

    suspend fun setCashDrawer(value: Boolean) = suspendUpdate(
        { it.copy(cashDrawer = value) },
        { it[KEY_DRAWER] = value },
    )

    suspend fun setSlowMode(value: Boolean) = suspendUpdate(
        { it.copy(slowMode = value) },
        { it[KEY_SLOW] = value },
    )

    suspend fun setMarginDots(value: Int) {
        val clamped = value.coerceIn(MARGIN_MIN, MARGIN_MAX)
        suspendUpdate({ it.copy(marginDots = clamped) }, { it[KEY_MARGIN] = clamped })
    }

    suspend fun setAlwaysReady(value: Boolean) = suspendUpdate(
        { it.copy(alwaysReady = value) },
        { it[KEY_ALWAYS_READY] = value },
    )

    suspend fun setKeepConnection(value: Boolean) = suspendUpdate(
        { it.copy(keepConnection = value) },
        { it[KEY_KEEP_CONN] = value },
    )

    suspend fun setSingleRaster(value: Boolean) = suspendUpdate(
        { it.copy(singleRaster = value) },
        { it[KEY_SINGLE_RASTER] = value },
    )

    suspend fun setLastError(value: String?, isPrinterFailure: Boolean = false) {
        val printerFlag = value != null && isPrinterFailure
        suspendUpdate(
            { it.copy(lastError = value, lastErrorIsPrinter = printerFlag) },
            {
                it.setNullableString(KEY_LAST_ERROR, value)
                it[KEY_LAST_ERROR_IS_PRINTER] = printerFlag
            },
        )
    }

    suspend fun setRasterMode(value: Int) = suspendUpdate(
        { it.copy(rasterMode = value) },
        { it[KEY_RASTER] = value },
    )

    /** Saves or clears (when blank) the local custom name for [mac] without touching `mac` or `name`. */
    suspend fun setCustomName(mac: String, customName: String?) = suspendUpdate(
        { it.copy(customNames = CustomPrinterNames.withCustomName(it.customNames, mac, customName)) },
        { prefs ->
            val current = CustomPrinterNames.decode(prefs[KEY_CUSTOM_NAMES])
            val updated = CustomPrinterNames.withCustomName(current, mac, customName)
            if (updated.isEmpty()) {
                prefs.remove(KEY_CUSTOM_NAMES)
            } else {
                prefs[KEY_CUSTOM_NAMES] = CustomPrinterNames.encode(updated)
            }
        },
    )

    internal fun MutablePreferences.setNullableString(key: Preferences.Key<String>, value: String?) {
        if (value == null) remove(key) else this[key] = value
    }

    private fun fromPreferences(p: Preferences): AppSettings = AppSettings(
        printerMac = p[KEY_MAC],
        printerName = p[KEY_NAME],
        paperMm = p[KEY_PAPER] ?: 80,
        darkness = (p[KEY_DARK] ?: 160).coerceIn(DARKNESS_MIN, DARKNESS_MAX),
        feedLines = (p[KEY_FEED] ?: 5).coerceIn(FEED_MIN, FEED_MAX),
        dither = p[KEY_DITHER] ?: false,
        autoCut = p[KEY_CUT] ?: true,
        cashDrawer = p[KEY_DRAWER] ?: false,
        slowMode = p[KEY_SLOW] ?: false,
        marginDots = (p[KEY_MARGIN] ?: 0).coerceIn(MARGIN_MIN, MARGIN_MAX),
        alwaysReady = p[KEY_ALWAYS_READY] ?: true,
        keepConnection = p[KEY_KEEP_CONN] ?: true,
        singleRaster = p[KEY_SINGLE_RASTER] ?: true,
        lastError = p[KEY_LAST_ERROR],
        lastErrorIsPrinter = (p[KEY_LAST_ERROR] != null) && (p[KEY_LAST_ERROR_IS_PRINTER] ?: false),
        rasterMode = p[KEY_RASTER] ?: 0,
        customNames = CustomPrinterNames.decode(p[KEY_CUSTOM_NAMES]),
    )

    companion object {
        const val LEGACY_PREFS_NAME = "iorder_print"
        const val DATASTORE_NAME = "iorder_print_settings"

        const val DARKNESS_MIN = 40
        const val DARKNESS_MAX = 230
        const val DARKNESS_STEP = 5
        const val MARGIN_MIN = 0
        const val MARGIN_MAX = 48
        const val MARGIN_STEP = 4
        const val FEED_MIN = 0
        const val FEED_MAX = 12
        const val FEED_STEP = 1

        fun stepDarkness(current: Int, deltaSteps: Int): Int =
            (current + deltaSteps * DARKNESS_STEP).coerceIn(DARKNESS_MIN, DARKNESS_MAX)

        fun stepMargin(current: Int, deltaSteps: Int): Int =
            (current + deltaSteps * MARGIN_STEP).coerceIn(MARGIN_MIN, MARGIN_MAX)

        fun stepFeed(current: Int, deltaSteps: Int): Int =
            (current + deltaSteps * FEED_STEP).coerceIn(FEED_MIN, FEED_MAX)

        // Keep exact 1.0.0 key names so SharedPreferencesMigration maps every key 1:1.
        internal val KEY_MAC = stringPreferencesKey("mac")
        internal val KEY_NAME = stringPreferencesKey("name")
        internal val KEY_PAPER = intPreferencesKey("paper")
        internal val KEY_DARK = intPreferencesKey("dark")
        internal val KEY_FEED = intPreferencesKey("feed")
        internal val KEY_DITHER = booleanPreferencesKey("dither")
        internal val KEY_CUT = booleanPreferencesKey("cut")
        internal val KEY_DRAWER = booleanPreferencesKey("drawer")
        internal val KEY_SLOW = booleanPreferencesKey("slow")
        internal val KEY_MARGIN = intPreferencesKey("margin")
        internal val KEY_ALWAYS_READY = booleanPreferencesKey("alwaysReady")
        internal val KEY_KEEP_CONN = booleanPreferencesKey("keepConn")
        internal val KEY_SINGLE_RASTER = booleanPreferencesKey("singleRaster")
        internal val KEY_LAST_ERROR = stringPreferencesKey("lastError")
        internal val KEY_LAST_ERROR_IS_PRINTER = booleanPreferencesKey("lastErrorIsPrinter")
        internal val KEY_RASTER = intPreferencesKey("raster")
        internal val KEY_CUSTOM_NAMES = stringPreferencesKey("printer_custom_names")

        @Volatile
        private var instance: SettingsStore? = null

        fun get(ctx: Context): SettingsStore {
            val existing = instance
            if (existing != null) return existing
            return synchronized(this) {
                instance ?: SettingsStore(ctx.applicationContext.settingsDataStore).also { instance = it }
            }
        }

        internal fun resetForTest() {
            synchronized(this) {
                instance = null
            }
        }
    }
}
