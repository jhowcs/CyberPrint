package com.cyberlap.btprint.ui.home

import com.cyberlap.btprint.bt.PrinterPhase
import com.cyberlap.btprint.ui.components.StatusTone

/**
 * The 7 printer card states from the design handoff, resolved in strict priority order.
 * Only one state is active at a time.
 */
sealed class PrinterCardState {
    /** Android 12+ Nearby-devices (BLUETOOTH_CONNECT) permission missing. */
    data object MissingPermission : PrinterCardState()

    /** Bluetooth adapter is off or unavailable. */
    data object BluetoothOff : PrinterCardState()

    /** No printer saved yet. */
    data object NoPrinter : PrinterCardState()

    /** A Bluetooth RFCOMM connection is currently being opened. Keeps the prior card tone. */
    data class Connecting(
        val tone: StatusTone,
        val fromError: Boolean,
    ) : PrinterCardState()

    /** ESC/POS bytes are actively being written to the printer. */
    data object Printing : PrinterCardState()

    /** Last connection or send failed. Stays until a success or printer switch. */
    data object Error : PrinterCardState()

    /** Printer is selected and ready. [connected] is true only while a live socket is open. */
    data class Ready(val connected: Boolean) : PrinterCardState()
}

/** Immutable UI state for the Compose Início screen. */
data class HomeUiState(
    val cardState: PrinterCardState,
    val printerName: String?,
    val printerMac: String?,
    val paperMm: Int,
    val alwaysReady: Boolean,
    /** Non-null on Android 13+ when PrintManager.isPrintServiceEnabled is available. */
    val printServiceEnabled: Boolean?,
    val showTestQuestion: Boolean,
    val primaryActionInFlight: Boolean = false,
    val versionName: String,
    val versionCode: Int,
)

/**
 * Pure priority resolver for the printer status card:
 * 1. MissingPermission
 * 2. BluetoothOff
 * 3. NoPrinter
 * 4. Connecting (keeps current tone: Danger if retrying from error, else Success)
 * 5. Printing
 * 6. Error (stays until a success or printer switch)
 * 7. Ready (connected iff connectedMac == printerMac)
 */
fun resolvePrinterCardState(
    hasPermission: Boolean,
    bluetoothEnabled: Boolean,
    printerMac: String?,
    phase: PrinterPhase,
    connectedMac: String?,
    hasError: Boolean,
): PrinterCardState = when {
    !hasPermission -> PrinterCardState.MissingPermission
    !bluetoothEnabled -> PrinterCardState.BluetoothOff
    printerMac == null -> PrinterCardState.NoPrinter
    phase == PrinterPhase.Connecting -> PrinterCardState.Connecting(
        tone = if (hasError) StatusTone.Danger else StatusTone.Success,
        fromError = hasError,
    )
    phase == PrinterPhase.Printing -> PrinterCardState.Printing
    hasError -> PrinterCardState.Error
    else -> PrinterCardState.Ready(connected = connectedMac == printerMac)
}
