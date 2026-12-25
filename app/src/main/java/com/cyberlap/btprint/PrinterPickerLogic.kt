package com.cyberlap.btprint

/** Banner state shown at the top of the printer picker sheet, ordered by priority. */
enum class PickerNotice {
    NEED_PERMISSION,
    BLUETOOTH_OFF,
    NO_BONDED,
    NONE_LIKELY,
}

/** Pure decision logic for the Compose printer picker and [MainActivity] printer selection. */
object PrinterPickerLogic {
    fun notice(
        hasPermission: Boolean,
        bluetoothOff: Boolean,
        devices: List<PairedDevice>,
        groups: DeviceGroups,
    ): PickerNotice? = when {
        !hasPermission -> PickerNotice.NEED_PERMISSION
        bluetoothOff -> PickerNotice.BLUETOOTH_OFF
        devices.isEmpty() -> PickerNotice.NO_BONDED
        groups.justPaired.isEmpty() && groups.printers.isEmpty() -> PickerNotice.NONE_LIKELY
        else -> null
    }

    /**
     * Captures already-paired addresses before opening Bluetooth settings so newly paired
     * devices can be highlighted. Returns null when permission is missing or Bluetooth is off,
     * because an empty snapshot would mark every existing device as "Just paired" once Bluetooth
     * is turned back on.
     */
    fun snapshotPairedBefore(
        hasPermission: Boolean,
        bluetoothEnabled: Boolean,
        bondedAddresses: () -> Set<String>,
    ): Set<String>? = if (hasPermission && bluetoothEnabled) bondedAddresses() else null

    /** Only drop the cached Bluetooth socket when switching from a different saved printer. */
    fun shouldDisconnectOnSelect(previousMac: String?, newMac: String): Boolean =
        previousMac != null && previousMac != newMac

    /** Clear a saved error only when switching to a different printer, not when re-tapping the active one. */
    fun shouldClearErrorOnSelect(previousMac: String?, newMac: String): Boolean =
        previousMac != newMac

    fun displayName(name: String?, unnamedLabel: String): String =
        name?.takeIf { it.isNotBlank() } ?: unnamedLabel
}
