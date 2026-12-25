package com.cyberlap.btprint.ui.picker

import com.cyberlap.btprint.PairedDevice
import com.cyberlap.btprint.PickerNotice
import com.cyberlap.btprint.PrinterGuess
import com.cyberlap.btprint.PrinterPickerLogic

/** One device row in the Compose printer picker sheet. */
data class PickerDeviceRow(
    val mac: String,
    val originalName: String?,
    val customName: String?,
    val displayName: String,
    val isSelected: Boolean,
    val isLikelyPrinter: Boolean,
)

/** Immutable UI state for the Compose printer picker sheet. */
data class PrinterPickerUiState(
    val notice: PickerNotice?,
    val hasPermission: Boolean,
    val justPaired: List<PickerDeviceRow>,
    val printers: List<PickerDeviceRow>,
    val others: List<PickerDeviceRow>,
    /** True when nothing looks like a printer, so all paired devices show immediately. */
    val showOthersByDefault: Boolean,
) {
    fun findRow(mac: String): PickerDeviceRow? =
        (justPaired + printers + others).firstOrNull { it.mac == mac }
}

/**
 * Builds [PrinterPickerUiState] from bonded devices, selected MAC, and per-MAC custom names.
 * Pure function so grouping, same-name disambiguation, and notices are unit-testable.
 */
fun buildPrinterPickerUiState(
    hasPermission: Boolean,
    bluetoothOff: Boolean,
    devices: List<PairedDevice>,
    selectedMac: String?,
    pairedBefore: Set<String>?,
    customNames: Map<String, String>,
    unnamedLabel: String,
): PrinterPickerUiState {
    val visibleDevices = if (hasPermission) devices else emptyList()
    val justPairedAddresses = if (hasPermission && pairedBefore != null) {
        visibleDevices.map { it.address }.toSet() - pairedBefore
    } else {
        emptySet()
    }
    val groups = PrinterGuess.group(visibleDevices, selectedMac, justPairedAddresses)
    val notice = PrinterPickerLogic.notice(hasPermission, bluetoothOff, visibleDevices, groups)
    val noneLikely = groups.justPaired.isEmpty() && groups.printers.isEmpty()

    fun PairedDevice.toRow(likely: Boolean): PickerDeviceRow {
        val custom = customNames[address]?.takeIf { it.isNotBlank() }
        val display = custom ?: PrinterPickerLogic.displayName(name, unnamedLabel)
        return PickerDeviceRow(
            mac = address,
            originalName = name,
            customName = custom,
            displayName = display,
            isSelected = address == selectedMac,
            isLikelyPrinter = likely,
        )
    }

    return PrinterPickerUiState(
        notice = notice,
        hasPermission = hasPermission,
        justPaired = groups.justPaired.map { it.toRow(PrinterGuess.isLikelyPrinter(it.name, it.deviceClass)) },
        printers = groups.printers.map { it.toRow(true) },
        others = groups.others.map { it.toRow(false) },
        showOthersByDefault = noneLikely && visibleDevices.isNotEmpty(),
    )
}
