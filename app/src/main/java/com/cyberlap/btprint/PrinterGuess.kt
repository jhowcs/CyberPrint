package com.cyberlap.btprint

/** A bonded Bluetooth device, reduced to what the printer picker needs. */
data class PairedDevice(val name: String?, val address: String, val deviceClass: Int?)

/** How the picker lists devices. Every device is in exactly one of the three lists. */
data class DeviceGroups(
    val justPaired: List<PairedDevice>,
    val printers: List<PairedDevice>,
    val others: List<PairedDevice>,
)

/**
 * Guesses which paired devices are printers, only to order the list. Cheap printers can report a
 * wrong class and an odd name, so a "no" must never hide a device completely.
 */
object PrinterGuess {
    // Bluetooth class of device: major class "imaging", with the "printer" bit of its minor class.
    private const val MAJOR_MASK = 0x1F00
    private const val MAJOR_IMAGING = 0x0600
    private const val PRINTER_BIT = 0x0080

    private val NAME_HINTS = listOf(
        "(?<!s)print", // Printer, XPrinter, InnerPrinter, but not "Sprint"
        "impressor", "thermal", "t[eéÉ]rmica",
        // Short model prefixes, only as a word of their own: "POS-58" but not "Posto".
        "(?<![a-z])(pos|mtp|mpt)(?![a-z])",
        "(?<![a-z])rpp-?\\d", "^pt-?\\d{3}", "^tm-[a-z]?\\d",
        "^xp-?[a-z]?\\d", "^spp-?r\\d", "^tsp-?\\d",
        // Receipt printer brands
        "bematech", "bixolon", "daruma", "elgin", "epson", "goojprt", "munbyn", "rongta", "tanca",
    ).map { Regex(it, RegexOption.IGNORE_CASE) }

    fun isLikelyPrinter(name: String?, deviceClass: Int?): Boolean {
        if (deviceClass != null && deviceClass and MAJOR_MASK == MAJOR_IMAGING && deviceClass and PRINTER_BIT != 0) return true
        return name != null && NAME_HINTS.any { it.containsMatchIn(name) }
    }

    /**
     * [savedAddress] is the printer already chosen: it counts as a printer whatever it reports.
     * [newAddresses] were paired while the picker was open and are shown first.
     */
    fun group(devices: List<PairedDevice>, savedAddress: String?, newAddresses: Set<String> = emptySet()): DeviceGroups {
        val sorted = devices.sortedWith(
            compareBy<PairedDevice> { it.name.isNullOrBlank() }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name.orEmpty() }
                .thenBy { it.address },
        )
        val (new, old) = sorted.partition { it.address in newAddresses }
        val (printers, others) = old.partition { it.address == savedAddress || isLikelyPrinter(it.name, it.deviceClass) }
        return DeviceGroups(new, printers, others)
    }
}
