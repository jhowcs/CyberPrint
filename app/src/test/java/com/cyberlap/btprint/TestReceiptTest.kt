package com.cyberlap.btprint

import com.cyberlap.btprint.text.TestReceipt
import org.junit.Assert.assertEquals
import org.junit.Test

class TestReceiptTest {
    @Test fun rowsFillThePaperAndKeepThePrice() {
        assertEquals("Café      R$ 7,00", TestReceipt.row("Café", "R$ 7,00", 17))
        assertEquals("A very lo R$ 7,00", TestReceipt.row("A very long item name", "R$ 7,00", 17))
    }
}
