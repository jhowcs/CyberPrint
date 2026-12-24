package com.cyberlap.btprint

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class StringsTest {
    private fun strings(folder: String): Map<String, String> {
        val xml = File("src/main/res/$folder/strings.xml")
        val nodes = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(xml).getElementsByTagName("string")
        return (0 until nodes.length).map { nodes.item(it) as Element }
            .associate { it.getAttribute("name") to it.textContent }
    }

    private fun placeholders(s: String) = Regex("%(\\d+\\$)?[a-z]").findAll(s).map { it.value }.sorted().toList()

    @Test fun englishAndPortugueseHaveTheSameKeysAndPlaceholders() {
        val en = strings("values")
        val pt = strings("values-pt")
        assertTrue(en.isNotEmpty())
        assertEquals(en.keys.sorted(), pt.keys.sorted())
        en.forEach { (key, value) -> assertEquals(key, placeholders(value), placeholders(pt.getValue(key))) }
    }
}
