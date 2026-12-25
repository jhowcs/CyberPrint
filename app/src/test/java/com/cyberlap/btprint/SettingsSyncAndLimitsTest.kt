package com.cyberlap.btprint

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.cyberlap.btprint.ui.components.darknessToPercent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Verifies PR 5 requirements:
 * - Stepper limits, steps, and clamping for darkness (40..230 step 5), margin (0..48 step 4),
 *   and feed (0..12 step 1), with raw darkness stored and percentage displayed.
 * - Saved values survive a simulated app restart.
 * - Both "Problemas na impressão" and "Todos os ajustes" observe the same SettingsStore state
 *   and stay immediately in sync when either screen writes a value.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SettingsSyncAndLimitsTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun stepperLimitsAndClampingMatchOriginalRanges() {
        // Darkness: 40..230, step 5
        assertEquals(40, SettingsStore.stepDarkness(40, -1))
        assertEquals(45, SettingsStore.stepDarkness(40, +1))
        assertEquals(225, SettingsStore.stepDarkness(230, -1))
        assertEquals(230, SettingsStore.stepDarkness(230, +1))
        assertEquals(40, SettingsStore.stepDarkness(42, -5))
        assertEquals(230, SettingsStore.stepDarkness(228, +5))

        // Darkness percentage display matches round((value - min) * 100 / (max - min))
        assertEquals(0, darknessToPercent(40, SettingsStore.DARKNESS_MIN, SettingsStore.DARKNESS_MAX))
        assertEquals(63, darknessToPercent(160, SettingsStore.DARKNESS_MIN, SettingsStore.DARKNESS_MAX))
        assertEquals(95, darknessToPercent(220, SettingsStore.DARKNESS_MIN, SettingsStore.DARKNESS_MAX))
        assertEquals(100, darknessToPercent(230, SettingsStore.DARKNESS_MIN, SettingsStore.DARKNESS_MAX))

        // Side margin: 0..48, step 4
        assertEquals(0, SettingsStore.stepMargin(0, -1))
        assertEquals(4, SettingsStore.stepMargin(0, +1))
        assertEquals(44, SettingsStore.stepMargin(48, -1))
        assertEquals(48, SettingsStore.stepMargin(48, +1))

        // Feed after print: 0..12, step 1
        assertEquals(0, SettingsStore.stepFeed(0, -1))
        assertEquals(1, SettingsStore.stepFeed(0, +1))
        assertEquals(11, SettingsStore.stepFeed(12, -1))
        assertEquals(12, SettingsStore.stepFeed(12, +1))
    }

    @Test
    fun settingsEditedFromProblemsAndAllSettingsStayInSyncAndSurviveRestart() = runBlocking {
        val file = File(tempFolder.newFolder(), "settings.preferences_pb")
        val dsJob1 = SupervisorJob()
        val storeJob1 = SupervisorJob()
        val ds1 = PreferenceDataStoreFactory.create(scope = CoroutineScope(dsJob1 + Dispatchers.IO), produceFile = { file })
        val store1 = SettingsStore(ds1, CoroutineScope(storeJob1 + Dispatchers.IO.limitedParallelism(1)))
        val prefs1 = Prefs(store1)

        // Simulate edits made in "Problemas na impressão"
        prefs1.darkness = SettingsStore.stepDarkness(prefs1.darkness, +12) // 160 + 60 = 220 (raw stored)
        prefs1.marginDots = SettingsStore.stepMargin(prefs1.marginDots, +3) // 12
        prefs1.feedLines = SettingsStore.stepFeed(prefs1.feedLines, +2) // 7
        prefs1.slowMode = true
        prefs1.dither = true

        // Both screens collect store1.settings — confirm immediate sync
        val afterProblems = store1.settings.value
        assertEquals(220, afterProblems.darkness)
        assertEquals(95, darknessToPercent(afterProblems.darkness, SettingsStore.DARKNESS_MIN, SettingsStore.DARKNESS_MAX))
        assertEquals(12, afterProblems.marginDots)
        assertEquals(7, afterProblems.feedLines)
        assertTrue(afterProblems.slowMode)
        assertTrue(afterProblems.dither)

        // Simulate edits made in "Todos os ajustes" (including clamping out-of-range attempts)
        prefs1.darkness = 999 // clamped to 230
        prefs1.marginDots = -20 // clamped to 0
        prefs1.feedLines = 99 // clamped to 12
        prefs1.autoCut = false
        prefs1.cashDrawer = true
        prefs1.keepConnection = false
        prefs1.alwaysReady = false
        prefs1.rasterMode = 1
        prefs1.singleRaster = false

        val afterAllSettings = store1.settings.value
        assertEquals(230, afterAllSettings.darkness)
        assertEquals(0, afterAllSettings.marginDots)
        assertEquals(12, afterAllSettings.feedLines)
        assertFalse(afterAllSettings.autoCut)
        assertTrue(afterAllSettings.cashDrawer)
        assertFalse(afterAllSettings.keepConnection)
        assertFalse(afterAllSettings.alwaysReady)
        assertEquals(1, afterAllSettings.rasterMode)
        assertFalse(afterAllSettings.singleRaster)

        store1.awaitPendingWrites()
        storeJob1.cancelAndJoin()
        dsJob1.cancelAndJoin()

        // Simulate app restart with a fresh SettingsStore reading the same file
        val dsJob2 = SupervisorJob()
        val storeJob2 = SupervisorJob()
        val ds2 = PreferenceDataStoreFactory.create(scope = CoroutineScope(dsJob2 + Dispatchers.IO), produceFile = { file })
        val store2 = SettingsStore(ds2, CoroutineScope(storeJob2 + Dispatchers.IO.limitedParallelism(1)))
        try {
            val reloaded = store2.snapshot()
            assertEquals(230, reloaded.darkness)
            assertEquals(0, reloaded.marginDots)
            assertEquals(12, reloaded.feedLines)
            assertTrue(reloaded.slowMode)
            assertTrue(reloaded.dither)
            assertFalse(reloaded.autoCut)
            assertTrue(reloaded.cashDrawer)
            assertFalse(reloaded.keepConnection)
            assertFalse(reloaded.alwaysReady)
            assertEquals(1, reloaded.rasterMode)
            assertFalse(reloaded.singleRaster)
        } finally {
            storeJob2.cancelAndJoin()
            dsJob2.cancelAndJoin()
        }
    }
}
