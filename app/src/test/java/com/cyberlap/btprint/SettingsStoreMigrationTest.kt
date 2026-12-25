package com.cyberlap.btprint

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/**
 * Verifies 1.0.0 SharedPreferences ("iorder_print") migration, defaults/clamps,
 * rapid non-blocking Prefs writes, interrupted-thread safety, and corrupt-file recovery.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SettingsStoreMigrationTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun migratesAll100KeysFromSharedPreferences() = runTest {
        val ctx = RuntimeEnvironment.getApplication()
        val legacy = ctx.getSharedPreferences(SettingsStore.LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
        legacy.edit()
            .clear()
            .putString("mac", "00:11:22:33:44:55")
            .putString("name", "Balcao 80mm")
            .putInt("paper", 58)
            .putInt("dark", 220)
            .putInt("feed", 9)
            .putBoolean("dither", true)
            .putBoolean("cut", false)
            .putBoolean("drawer", true)
            .putBoolean("slow", true)
            .putInt("margin", 16)
            .putBoolean("alwaysReady", false)
            .putBoolean("keepConn", false)
            .putBoolean("singleRaster", false)
            .putString("lastError", "Sample error")
            .putInt("raster", 1)
            .commit()

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
        try {
            val ds = PreferenceDataStoreFactory.create(
                migrations = listOf(SharedPreferencesMigration(ctx, SettingsStore.LEGACY_PREFS_NAME)),
                scope = scope,
                produceFile = { File(tempFolder.newFolder(), "migrated.preferences_pb") },
            )
            val store = SettingsStore(ds, scope)
            val s = store.snapshot()

            assertEquals("00:11:22:33:44:55", s.printerMac)
            assertEquals("Balcao 80mm", s.printerName)
            assertEquals(58, s.paperMm)
            assertEquals(Prefs.DOTS_58, s.dots)
            assertEquals(220, s.darkness)
            assertEquals(9, s.feedLines)
            assertEquals(true, s.dither)
            assertEquals(false, s.autoCut)
            assertEquals(true, s.cashDrawer)
            assertEquals(true, s.slowMode)
            assertEquals(16, s.marginDots)
            assertEquals(false, s.alwaysReady)
            assertEquals(false, s.keepConnection)
            assertEquals(false, s.singleRaster)
            assertEquals("Sample error", s.lastError)
            assertEquals(1, s.rasterMode)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun freshInstallUsesExact100DefaultsAndClampsRanges() = runTest {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
        try {
            val ds = PreferenceDataStoreFactory.create(
                scope = scope,
                produceFile = { File(tempFolder.newFolder(), "fresh.preferences_pb") },
            )
            val store = SettingsStore(ds, scope)
            val defaults = store.snapshot()

            assertNull(defaults.printerMac)
            assertNull(defaults.printerName)
            assertEquals(80, defaults.paperMm)
            assertEquals(Prefs.DOTS_80, defaults.dots)
            assertEquals(160, defaults.darkness)
            assertEquals(5, defaults.feedLines)
            assertEquals(false, defaults.dither)
            assertEquals(true, defaults.autoCut)
            assertEquals(false, defaults.cashDrawer)
            assertEquals(false, defaults.slowMode)
            assertEquals(0, defaults.marginDots)
            assertEquals(true, defaults.alwaysReady)
            assertEquals(true, defaults.keepConnection)
            assertEquals(true, defaults.singleRaster)
            assertNull(defaults.lastError)
            assertEquals(0, defaults.rasterMode)

            store.setDarkness(10)
            assertEquals(40, store.snapshot().darkness)
            store.setDarkness(999)
            assertEquals(230, store.snapshot().darkness)

            store.setMarginDots(-5)
            assertEquals(0, store.snapshot().marginDots)
            store.setMarginDots(100)
            assertEquals(48, store.snapshot().marginDots)

            store.setFeedLines(-1)
            assertEquals(0, store.snapshot().feedLines)
            store.setFeedLines(99)
            assertEquals(12, store.snapshot().feedLines)

            store.setPrinterMac("AA:BB:CC:DD:EE:FF")
            assertEquals("AA:BB:CC:DD:EE:FF", store.snapshot().printerMac)
            store.setPrinterMac(null)
            assertNull(store.snapshot().printerMac)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun rapidSequentialPrefsWritesKeepReadYourOwnWritesAndOrderedConvergence() = runTest {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
        try {
            val ds = PreferenceDataStoreFactory.create(
                scope = scope,
                produceFile = { File(tempFolder.newFolder(), "rapid.preferences_pb") },
            )
            val store = SettingsStore(ds, scope)
            val prefs = Prefs(store)

            // Simulate dragging the darkness slider across every step plus selecting a printer.
            for (v in 40..230 step 5) {
                prefs.darkness = v
                assertEquals(v, prefs.darkness)
            }
            prefs.printerMac = "11:22:33:44:55:66"
            prefs.printerName = "Cozinha"
            assertEquals("11:22:33:44:55:66", prefs.printerMac)
            assertEquals("Cozinha", prefs.printerName)

            val persisted = store.readPersisted()
            assertEquals(230, persisted.darkness)
            assertEquals("11:22:33:44:55:66", persisted.printerMac)
            assertEquals("Cozinha", persisted.printerName)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun interruptedThreadCanReadAndWritePrefsWithoutThrowing() = runTest {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
        try {
            val ds = PreferenceDataStoreFactory.create(
                scope = scope,
                produceFile = { File(tempFolder.newFolder(), "interrupted.preferences_pb") },
            )
            val store = SettingsStore(ds, scope)
            val prefs = Prefs(store)

            var readPaper = -1
            var wasStillInterrupted = false
            val worker = Thread {
                Thread.currentThread().interrupt()
                readPaper = prefs.paperMm
                prefs.lastError = "Cancelled job error"
                wasStillInterrupted = Thread.currentThread().isInterrupted
            }
            worker.start()
            worker.join(5_000)

            assertEquals(80, readPaper)
            assertTrue(wasStillInterrupted)
            assertEquals("Cancelled job error", store.readPersisted().lastError)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun corruptDataStoreFileRecoversToDefaults() = runTest {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
        try {
            val file = File(tempFolder.newFolder(), "corrupt.preferences_pb")
            file.writeBytes(byteArrayOf(0xFF.toByte(), 0x00, 0x7F, 0x42, 0x13))

            val ds = PreferenceDataStoreFactory.create(
                corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
                scope = scope,
                produceFile = { file },
            )
            val store = SettingsStore(ds, scope)
            val s = store.snapshot()

            assertNull(s.printerMac)
            assertEquals(80, s.paperMm)
            assertEquals(160, s.darkness)
            assertEquals(true, s.autoCut)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun concurrentMultiThreadWritesConvergeBetweenMemoryAndDisk() = runTest {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
        try {
            val ds = PreferenceDataStoreFactory.create(
                scope = scope,
                produceFile = { File(tempFolder.newFolder(), "concurrent.preferences_pb") },
            )
            val store = SettingsStore(ds, scope)
            val prefs = Prefs(store)
            // Ensure initialized first
            assertNull(store.snapshot().lastError)

            val t1 = Thread {
                for (i in 1..100) prefs.lastError = if (i % 2 == 0) null else "err-a-$i"
            }
            val t2 = Thread {
                for (i in 1..100) prefs.lastError = if (i % 3 == 0) null else "err-b-$i"
            }
            t1.start()
            t2.start()
            t1.join(5_000)
            t2.join(5_000)

            val inMemory = store.snapshot().lastError
            val onDisk = store.readPersisted().lastError
            assertEquals(inMemory, onDisk)
        } finally {
            scope.cancel()
        }
    }
}
