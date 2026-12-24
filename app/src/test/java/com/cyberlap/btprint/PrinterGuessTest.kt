package com.cyberlap.btprint

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrinterGuessTest {
    private fun likely(name: String?, deviceClass: Int? = null) = PrinterGuess.isLikelyPrinter(name, deviceClass)

    @Test fun imagingClassWithThePrinterBitIsAPrinterWhateverTheName() {
        assertTrue(likely(null, 0x0680))
        assertTrue(likely("XY-9000", 0x0680))
        assertTrue(likely(null, 0x06C0)) // printer and scanner
    }

    @Test fun otherClassesAloneAreNot() {
        assertFalse(likely(null, 0x0600)) // imaging, no minor class
        assertFalse(likely(null, 0x0620)) // camera
        assertFalse(likely(null, 0x0480)) // same minor bit, audio major class
        assertFalse(likely(null, 0x1F00)) // uncategorised
    }

    @Test fun nameHintsMatchInAnyCase() {
        listOf(
            "BlueTooth Printer", "InnerPrinter", "XPRINTER XP-58", "XP-58", "XP-80", "XP-Q80I",
            "Impressora Balcão", "IMPRESSORA", "Thermal 58", "Térmica Cozinha", "TÉRMICA",
            "TÉRMICA COZINHA", "TERMICA", "POS-80", "pos58", "BT POS", "MTP-II", "MPT-3",
            "RPP02N", "RPP-02", "SPP-R200", "SPP-R310", "TSP100", "TSP-143", "PT-210",
            "TM-m30_000000", "EPSON TM", "Elgin i9", "Bematech MP", "Tanca TP-550",
        ).forEach { assertTrue(it, likely(it)) }
    }

    @Test fun ordinaryNamesDoNotMatch() {
        listOf(
            "Car Audio", "Wireless Headphones", "Kitchen Speaker", "Sprint Buds", "Posto 7", "Compose",
            "Xperia 5", "XP-Pen", "Wrapper 2", "SPP Audio", "TSP Speaker", "Thermos",
            "AirPods", "Smart TV", "Galaxy Watch", "SM-R860", "My Tempo", "Laptop", "", "   ",
        ).forEach { assertFalse(it, likely(it)) }
    }

    @Test fun missingNameAndClassDoNotCrash() = assertFalse(likely(null, null))

    private fun device(name: String?, id: Int, deviceClass: Int? = null) =
        PairedDevice(name, "00:00:00:00:00:%02d".format(id), deviceClass)

    private val car = device("Car Audio", 1)
    private val printer = device("BlueTooth Printer", 2)
    private val odd = device("XY-9000", 3)
    private val unnamed = device(null, 4)
    private val speaker = device("speaker", 5)
    private val all = listOf(unnamed, speaker, odd, printer, car)

    @Test fun likelyPrintersAreSeparatedAndNothingIsLost() {
        val g = PrinterGuess.group(all, savedAddress = null)
        assertEquals(listOf(printer), g.printers)
        assertEquals(listOf(car, speaker, odd, unnamed), g.others) // by name, unnamed last
        assertTrue(g.justPaired.isEmpty())
    }

    @Test fun theSavedPrinterIsListedAsAPrinter() =
        assertEquals(listOf(printer, odd), PrinterGuess.group(all, savedAddress = odd.address).printers)

    @Test fun newlyPairedDevicesComeFirstAndAreListedOnce() {
        val g = PrinterGuess.group(all, savedAddress = null, newAddresses = setOf(odd.address))
        assertEquals(listOf(odd), g.justPaired)
        assertEquals(all.size, g.justPaired.size + g.printers.size + g.others.size)
    }
}
