package com.cyberlap.btprint.ui.home

import com.cyberlap.btprint.bt.PrinterPhase
import com.cyberlap.btprint.ui.components.StatusTone
import org.junit.Assert.assertEquals
import org.junit.Test

/** Unit tests verifying the exact 7-state priority order of the Início printer card. */
class HomeUiStateTest {

    private val macA = "00:11:22:33:44:55"
    private val macB = "66:77:88:99:AA:BB"

    @Test
    fun missingPermissionWinsOverEverything() {
        assertEquals(
            PrinterCardState.MissingPermission,
            resolvePrinterCardState(
                hasPermission = false,
                bluetoothEnabled = false,
                printerMac = null,
                phase = PrinterPhase.Printing,
                connectedMac = macA,
                hasError = true,
            ),
        )
    }

    @Test
    fun bluetoothOffWinsWhenPermissionGranted() {
        assertEquals(
            PrinterCardState.BluetoothOff,
            resolvePrinterCardState(
                hasPermission = true,
                bluetoothEnabled = false,
                printerMac = null,
                phase = PrinterPhase.Connecting,
                connectedMac = null,
                hasError = true,
            ),
        )
    }

    @Test
    fun noPrinterWinsWhenBluetoothOnAndNoSavedMac() {
        assertEquals(
            PrinterCardState.NoPrinter,
            resolvePrinterCardState(
                hasPermission = true,
                bluetoothEnabled = true,
                printerMac = null,
                phase = PrinterPhase.Idle,
                connectedMac = null,
                hasError = true,
            ),
        )
    }

    @Test
    fun connectingKeepsCurrentTone() {
        assertEquals(
            PrinterCardState.Connecting(tone = StatusTone.Success, fromError = false),
            resolvePrinterCardState(
                hasPermission = true,
                bluetoothEnabled = true,
                printerMac = macA,
                phase = PrinterPhase.Connecting,
                connectedMac = null,
                hasError = false,
            ),
        )
        assertEquals(
            PrinterCardState.Connecting(tone = StatusTone.Danger, fromError = true),
            resolvePrinterCardState(
                hasPermission = true,
                bluetoothEnabled = true,
                printerMac = macA,
                phase = PrinterPhase.Connecting,
                connectedMac = null,
                hasError = true,
            ),
        )
    }

    @Test
    fun printingBeatsErrorAndReady() {
        assertEquals(
            PrinterCardState.Printing,
            resolvePrinterCardState(
                hasPermission = true,
                bluetoothEnabled = true,
                printerMac = macA,
                phase = PrinterPhase.Printing,
                connectedMac = macA,
                hasError = true,
            ),
        )
    }

    @Test
    fun errorStaysUntilSuccessOrPrinterSwitch() {
        assertEquals(
            PrinterCardState.Error,
            resolvePrinterCardState(
                hasPermission = true,
                bluetoothEnabled = true,
                printerMac = macA,
                phase = PrinterPhase.Idle,
                connectedMac = null,
                hasError = true,
            ),
        )
    }

    @Test
    fun readyReportsConnectedOnlyWhenSelectedMacIsActuallyOpen() {
        assertEquals(
            PrinterCardState.Ready(connected = true),
            resolvePrinterCardState(
                hasPermission = true,
                bluetoothEnabled = true,
                printerMac = macA,
                phase = PrinterPhase.Idle,
                connectedMac = macA,
                hasError = false,
            ),
        )
        assertEquals(
            PrinterCardState.Ready(connected = false),
            resolvePrinterCardState(
                hasPermission = true,
                bluetoothEnabled = true,
                printerMac = macA,
                phase = PrinterPhase.Idle,
                connectedMac = null,
                hasError = false,
            ),
        )
        assertEquals(
            PrinterCardState.Ready(connected = false),
            resolvePrinterCardState(
                hasPermission = true,
                bluetoothEnabled = true,
                printerMac = macA,
                phase = PrinterPhase.Idle,
                connectedMac = macB,
                hasError = false,
            ),
        )
    }
}
