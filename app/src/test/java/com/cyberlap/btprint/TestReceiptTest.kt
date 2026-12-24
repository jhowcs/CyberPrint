package com.cyberlap.btprint

import com.cyberlap.btprint.text.TestReceipt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class TestReceiptTest {
    @Test fun rowsFillThePaperAndKeepThePrice() {
        assertEquals("Café      R$ 7,00", TestReceipt.row("Café", "R$ 7,00", 17))
        assertEquals("A very lo R$ 7,00", TestReceipt.row("A very long item name", "R$ 7,00", 17))
    }

    @Test fun paperWidthDecidesTheColumns() {
        assertEquals(28, TestReceipt.columns(58))
        assertEquals(40, TestReceipt.columns(80))
    }

    @Test fun centerAndRule() {
        assertEquals("   ab", TestReceipt.center("ab", 8))
        assertEquals("abcdef", TestReceipt.center("abcdef", 4))
        assertEquals("----", TestReceipt.rule(4))
    }

    @Test fun theRealReceiptTextFitsNarrowPaper() {
        val cols = TestReceipt.columns(58)
        for (folder in listOf("values", "values-pt")) {
            val nodes = DocumentBuilderFactory.newInstance().newDocumentBuilder()
                .parse(File("src/main/res/$folder/strings.xml")).getElementsByTagName("string")
            val text = (0 until nodes.length).map { nodes.item(it) as Element }
                .associate { it.getAttribute("name") to it.textContent }
            val rows = listOf("item_1" to "price_1", "item_2" to "price_2", "item_3" to "price_3", "total" to "total_price")
            rows.forEach { (name, price) ->
                val left = text.getValue("receipt_$name")
                val row = TestReceipt.row(left, text.getValue("receipt_$price"), cols)
                assertEquals("$folder $name", cols, row.length)
                assertTrue("$folder $name is cut", row.startsWith(left))
            }
            listOf("receipt_brand", "receipt_title", "receipt_thanks", "receipt_accents").forEach {
                assertTrue("$folder $it", text.getValue(it).length <= cols)
            }
        }
    }
}
