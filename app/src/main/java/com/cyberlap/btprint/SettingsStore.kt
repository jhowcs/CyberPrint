package com.cyberlap.btprint

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = SettingsStore.DATASTORE_NAME,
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
    val rasterMode: Int = 0,
) {
    val dots: Int get() = Prefs.dotsFor(paperMm)
}

/**
 * Preferences DataStore backing all app settings.
 *
 * Automatically migrates existing 1.0.0 SharedPreferences ("iorder_print") on first read,
 * preserving every key name and value so updates never lose the chosen printer or settings.
 */
class SettingsStore internal constructor(
    private val dataStore: DataStore<Preferences>,
) {
    val settings: Flow<AppSettings> = dataStore.data.map(::fromPreferences)

    suspend fun snapshot(): AppSettings = settings.first()

    suspend fun setPrinterMac(value: String?) = update { it.setNullableString(KEY_MAC, value) }
    suspend fun setPrinterName(value: String?) = update { it.setNullableString(KEY_NAME, value) }
    suspend fun setPaperMm(value: Int) = update { it[KEY_PAPER] = value }
    suspend fun setDarkness(value: Int) = update { it[KEY_DARK] = value.coerceIn(DARKNESS_MIN, DARKNESS_MAX) }
    suspend fun setFeedLines(value: Int) = update { it[KEY_FEED] = value.coerceIn(FEED_MIN, FEED_MAX) }
    suspend fun setDither(value: Boolean) = update { it[KEY_DITHER] = value }
    suspend fun setAutoCut(value: Boolean) = update { it[KEY_CUT] = value }
    suspend fun setCashDrawer(value: Boolean) = update { it[KEY_DRAWER] = value }
    suspend fun setSlowMode(value: Boolean) = update { it[KEY_SLOW] = value }
    suspend fun setMarginDots(value: Int) = update { it[KEY_MARGIN] = value.coerceIn(MARGIN_MIN, MARGIN_MAX) }
    suspend fun setAlwaysReady(value: Boolean) = update { it[KEY_ALWAYS_READY] = value }
    suspend fun setKeepConnection(value: Boolean) = update { it[KEY_KEEP_CONN] = value }
    suspend fun setSingleRaster(value: Boolean) = update { it[KEY_SINGLE_RASTER] = value }
    suspend fun setLastError(value: String?) = update { it.setNullableString(KEY_LAST_ERROR, value) }
    suspend fun setRasterMode(value: Int) = update { it[KEY_RASTER] = value }

    suspend fun update(block: (MutablePreferences) -> Unit) {
        dataStore.edit(block)
    }

    private fun MutablePreferences.setNullableString(key: Preferences.Key<String>, value: String?) {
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
        rasterMode = p[KEY_RASTER] ?: 0,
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
        internal val KEY_RASTER = intPreferencesKey("raster")

        @Volatile
        private var instance: SettingsStore? = null

        fun get(ctx: Context): SettingsStore {
            val existing = instance
            if (existing != null) return existing
            return synchronized(this) {
                instance ?: SettingsStore(ctx.applicationContext.settingsDataStore).also { instance = it }
            }
        }
    }
}
