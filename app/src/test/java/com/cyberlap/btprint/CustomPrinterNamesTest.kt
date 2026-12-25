package com.cyberlap.btprint

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class CustomPrinterNamesTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun twoPrintersWithSameBluetoothNameKeepDistinctCustomNamesByMac() {
        var map = emptyMap<String, String>()
        map = CustomPrinterNames.withCustomName(map, "00:11:22:33:44:55", "Caixa")
        map = CustomPrinterNames.withCustomName(map, "66:77:88:99:AA:BB", "Cozinha")

        val settings = AppSettings(customNames = map)
        assertEquals("Caixa", settings.displayNameFor("00:11:22:33:44:55", "BlueTooth Printer", "Unnamed"))
        assertEquals("Cozinha", settings.displayNameFor("66:77:88:99:AA:BB", "BlueTooth Printer", "Unnamed"))
        assertEquals("BlueTooth Printer", settings.displayNameFor("CC:DD:EE:FF:00:11", "BlueTooth Printer", "Unnamed"))
    }

    @Test
    fun blankNameRestoresOriginalBluetoothNameAndSanitizesControlChars() {
        val withTabs = CustomPrinterNames.withCustomName(emptyMap(), "AA:01", "  Bar\t\nBalcão\u0000\u001B\u007F\u009F  ")
        assertEquals("Bar Balcão", withTabs["AA:01"])

        val cleared = CustomPrinterNames.withCustomName(withTabs, "AA:01", "   ")
        assertNull(cleared["AA:01"])

        val settings = AppSettings(customNames = cleared)
        assertEquals("MPT-II", settings.displayNameFor("AA:01", "MPT-II", "Unnamed"))
    }

    @Test
    fun resolveRenameDraftClearsOverrideWhenUnchangedFromOriginalName() {
        assertEquals("", CustomPrinterNames.resolveRenameDraft("BlueTooth Printer", "BlueTooth Printer"))
        assertEquals("", CustomPrinterNames.resolveRenameDraft("  BlueTooth Printer  ", "BlueTooth Printer"))
        assertEquals("", CustomPrinterNames.resolveRenameDraft("   ", "BlueTooth Printer"))
        assertEquals("Caixa", CustomPrinterNames.resolveRenameDraft("Caixa", "BlueTooth Printer"))
        assertEquals("Caixa", CustomPrinterNames.resolveRenameDraft("Caixa", null))
    }

    @Test
    fun encodeDecodeRoundTripsAndIgnoresCorruptLines() {
        val original = mapOf(
            "00:11:22:33:44:55" to "Caixa 1",
            "66:77:88:99:AA:BB" to "Cozinha Quente",
        )
        val encoded = CustomPrinterNames.encode(original)
        val corrupted = "bad-line-no-tab\n\tmissing-mac\n$encoded\nAA:01\t   \n"
        assertEquals(original, CustomPrinterNames.decode(corrupted))
    }

    @Test
    fun customNameSurvivesRestartAndRenamingInactivePrinterDoesNotChangeActivePrinter() = runBlocking {
        val file = File(tempFolder.newFolder(), "settings.preferences_pb")
        val dsJob1 = SupervisorJob()
        val dsScope1 = CoroutineScope(dsJob1 + Dispatchers.IO)
        val storeJob1 = SupervisorJob()
        val ds1 = PreferenceDataStoreFactory.create(scope = dsScope1, produceFile = { file })
        val store1 = SettingsStore(ds1, CoroutineScope(storeJob1 + Dispatchers.IO.limitedParallelism(1)))

        // Active printer is AA:01
        store1.setPrinterMac("AA:01")
        store1.setPrinterName("BlueTooth Printer")

        // Rename inactive printer BB:02 (same original BT name) and active printer AA:01
        store1.setCustomName("BB:02", "Cozinha")
        assertEquals("AA:01", store1.snapshot().printerMac)
        assertEquals("BlueTooth Printer", store1.snapshot().printerName)
        assertEquals("Cozinha", store1.snapshot().customNames["BB:02"])

        store1.setCustomName("AA:01", "Caixa")
        store1.awaitPendingWrites()

        // Close first DataStore cleanly before simulating app restart
        storeJob1.cancelAndJoin()
        dsJob1.cancelAndJoin()

        // Simulate app restart with a brand-new SettingsStore instance reading the same file
        val dsJob2 = SupervisorJob()
        val dsScope2 = CoroutineScope(dsJob2 + Dispatchers.IO)
        val storeJob2 = SupervisorJob()
        val ds2 = PreferenceDataStoreFactory.create(scope = dsScope2, produceFile = { file })
        val store2 = SettingsStore(ds2, CoroutineScope(storeJob2 + Dispatchers.IO.limitedParallelism(1)))
        try {
            val reloaded = store2.snapshot()

            assertEquals("AA:01", reloaded.printerMac)
            assertEquals("BlueTooth Printer", reloaded.printerName)
            assertEquals("Caixa", reloaded.customNames["AA:01"])
            assertEquals("Cozinha", reloaded.customNames["BB:02"])

            // Clearing AA:01 custom name brings back original Bluetooth name while keeping BB:02
            store2.setCustomName("AA:01", "")
            store2.awaitPendingWrites()
            val afterClear = store2.readPersisted()
            assertNull(afterClear.customNames["AA:01"])
            assertEquals("BlueTooth Printer", afterClear.displayNameFor("AA:01", afterClear.printerName, "Unnamed"))
            assertEquals("Cozinha", afterClear.customNames["BB:02"])
        } finally {
            storeJob2.cancelAndJoin()
            dsJob2.cancelAndJoin()
        }
    }
}
