package com.cyberlap.btprint

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PrinterPickerLogicTest {
    private val printer = PairedDevice("POS-58", "00:00:00:00:00:01", null)
    private val speaker = PairedDevice("Kitchen Speaker", "00:00:00:00:00:02", null)

    @Test fun missingPermissionBeatsEmptyListAndBluetoothOff() {
        val emptyGroups = PrinterGuess.group(emptyList(), savedAddress = null)
        assertEquals(
            PickerNotice.NEED_PERMISSION,
            PrinterPickerLogic.notice(hasPermission = false, bluetoothOff = false, devices = emptyList(), groups = emptyGroups),
        )
        assertEquals(
            PickerNotice.NEED_PERMISSION,
            PrinterPickerLogic.notice(hasPermission = false, bluetoothOff = true, devices = emptyList(), groups = emptyGroups),
        )
    }

    @Test fun bluetoothOffBeatsNoBonded() {
        val emptyGroups = PrinterGuess.group(emptyList(), savedAddress = null)
        assertEquals(
            PickerNotice.BLUETOOTH_OFF,
            PrinterPickerLogic.notice(hasPermission = true, bluetoothOff = true, devices = emptyList(), groups = emptyGroups),
        )
    }

    @Test fun noticeReportsNoBondedNoneLikelyOrNull() {
        val emptyGroups = PrinterGuess.group(emptyList(), savedAddress = null)
        assertEquals(
            PickerNotice.NO_BONDED,
            PrinterPickerLogic.notice(hasPermission = true, bluetoothOff = false, devices = emptyList(), groups = emptyGroups),
        )
        val noLikely = PrinterGuess.group(listOf(speaker), savedAddress = null)
        assertEquals(
            PickerNotice.NONE_LIKELY,
            PrinterPickerLogic.notice(hasPermission = true, bluetoothOff = false, devices = listOf(speaker), groups = noLikely),
        )
        val withPrinter = PrinterGuess.group(listOf(printer, speaker), savedAddress = null)
        assertNull(
            PrinterPickerLogic.notice(hasPermission = true, bluetoothOff = false, devices = listOf(printer, speaker), groups = withPrinter),
        )
    }

    @Test fun snapshotPairedBeforeReturnsNullWhenBluetoothOffOrPermissionMissing() {
        var readCalled = false
        val read = { readCalled = true; setOf(printer.address) }

        assertNull(PrinterPickerLogic.snapshotPairedBefore(hasPermission = true, bluetoothEnabled = false, bondedAddresses = read))
        assertNull(PrinterPickerLogic.snapshotPairedBefore(hasPermission = false, bluetoothEnabled = true, bondedAddresses = read))
        assertFalse(readCalled)
    }

    @Test fun snapshotPairedBeforeOnlyHighlightsNewlyPairedDevices() {
        val before = PrinterPickerLogic.snapshotPairedBefore(hasPermission = true, bluetoothEnabled = true) {
            setOf(speaker.address)
        }
        assertEquals(setOf(speaker.address), before)
        val newAddresses = (setOf(speaker.address, printer.address) - before.orEmpty())
        val groups = PrinterGuess.group(listOf(speaker, printer), savedAddress = null, newAddresses = newAddresses)
        assertEquals(listOf(printer), groups.justPaired)
        assertEquals(listOf(speaker), groups.others)
    }

    @Test fun shouldDisconnectOnlyWhenChangingFromAnotherSavedPrinter() {
        assertFalse(PrinterPickerLogic.shouldDisconnectOnSelect(previousMac = null, newMac = printer.address))
        assertFalse(PrinterPickerLogic.shouldDisconnectOnSelect(previousMac = printer.address, newMac = printer.address))
        assertTrue(PrinterPickerLogic.shouldDisconnectOnSelect(previousMac = printer.address, newMac = speaker.address))
    }

    @Test fun shouldClearErrorOnlyWhenSwitchingPrinters() {
        assertTrue(PrinterPickerLogic.shouldClearErrorOnSelect(previousMac = null, newMac = printer.address))
        assertFalse(PrinterPickerLogic.shouldClearErrorOnSelect(previousMac = printer.address, newMac = printer.address))
        assertTrue(PrinterPickerLogic.shouldClearErrorOnSelect(previousMac = printer.address, newMac = speaker.address))
    }

    @Test fun displayNameFallsBackForNullAndBlankNames() {
        assertEquals("Unnamed device", PrinterPickerLogic.displayName(null, "Unnamed device"))
        assertEquals("Unnamed device", PrinterPickerLogic.displayName("", "Unnamed device"))
        assertEquals("Unnamed device", PrinterPickerLogic.displayName("   ", "Unnamed device"))
        assertEquals("POS-58", PrinterPickerLogic.displayName("POS-58", "Unnamed device"))
    }
}
