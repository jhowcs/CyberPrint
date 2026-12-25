package com.cyberlap.btprint.ui.picker

import com.cyberlap.btprint.PairedDevice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrinterPickerUiStateTest {

    @Test
    fun disambiguatesTwoSameNamePrintersAndCountsOtherDevices() {
        val devices = listOf(
            PairedDevice("BlueTooth Printer", "00:11:22:33:44:55", deviceClass = 0x0680),
            PairedDevice("BlueTooth Printer", "66:77:88:99:AA:BB", deviceClass = 0x0680),
            PairedDevice("Headphones", "00:00:00:00:00:01", deviceClass = 0x0418),
            PairedDevice("Car Audio", "00:00:00:00:00:02", deviceClass = 0x0420),
            PairedDevice("Watch", "00:00:00:00:00:03", deviceClass = 0x0704),
        )

        val state = buildPrinterPickerUiState(
            hasPermission = true,
            bluetoothOff = false,
            devices = devices,
            selectedMac = "00:11:22:33:44:55",
            pairedBefore = null,
            customNames = mapOf("66:77:88:99:AA:BB" to "Cozinha"),
            unnamedLabel = "Unnamed",
        )

        assertEquals(2, state.printers.size)
        assertEquals("00:11:22:33:44:55", state.printers[0].mac)
        assertEquals("BlueTooth Printer", state.printers[0].displayName)
        assertTrue(state.printers[0].isSelected)

        assertEquals("66:77:88:99:AA:BB", state.printers[1].mac)
        assertEquals("Cozinha", state.printers[1].displayName)
        assertFalse(state.printers[1].isSelected)

        assertEquals(3, state.others.size)
        assertFalse(state.showOthersByDefault)
    }

    @Test
    fun showsOthersByDefaultWhenNoLikelyPrinterExists() {
        val devices = listOf(
            PairedDevice("Headphones", "00:00:00:00:00:01", deviceClass = 0x0418),
            PairedDevice("Car Audio", "00:00:00:00:00:02", deviceClass = 0x0420),
        )

        val state = buildPrinterPickerUiState(
            hasPermission = true,
            bluetoothOff = false,
            devices = devices,
            selectedMac = null,
            pairedBefore = null,
            customNames = emptyMap(),
            unnamedLabel = "Unnamed",
        )

        assertTrue(state.printers.isEmpty())
        assertEquals(2, state.others.size)
        assertTrue(state.showOthersByDefault)
    }
}
