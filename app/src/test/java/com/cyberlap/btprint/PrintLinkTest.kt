package com.cyberlap.btprint

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class PrintLinkTest {
    private fun link(data: String) = "iorderprint:base64,$data"
    private fun encode(bytes: ByteArray) = Base64.getEncoder().encodeToString(bytes)
    private fun ok(raw: String) = (PrintLink.parse(raw) as PrintLink.Result.Ok).bytes

    @Test fun validPayloadIsReturnedUnchanged() {
        val bytes = byteArrayOf(0x1B, 0x40, 'O'.code.toByte(), 'i'.code.toByte(), 0x0A, 0x1D, 0x56, 1)
        assertArrayEquals(bytes, ok(link(encode(bytes))))
    }

    @Test fun plusSlashAndEqualsSurvive() {
        val bytes = byteArrayOf(0xFB.toByte(), 0xEF.toByte(), 0xFF.toByte(), 0xFF.toByte())
        val data = encode(bytes)
        assertTrue('+' in data && '/' in data && '=' in data)
        assertArrayEquals(bytes, ok(link(data)))
        assertArrayEquals(bytes, ok(link(data.replace("+", "%2B").replace("/", "%2F").replace("=", "%3D"))))
    }

    @Test fun malformedInputIsRejected() {
        listOf(
            "iorderprint:text,SGk=",
            "cyberprint:base64,SGk=",
            "iorderprint://print?text=hi",
            link("SGk"),
            link("SG k="),
            link("SG-_"),
            link("S=Gk"),
            link("SGk%3"),
            link("SGk%zz"),
        ).forEach { assertEquals(it, PrintLink.Result.Malformed, PrintLink.parse(it)) }
    }

    @Test fun emptyInputIsRejected() {
        listOf(null, "", link("")).forEach { assertEquals(PrintLink.Result.Empty, PrintLink.parse(it)) }
    }

    @Test fun theCapIsInclusive() {
        assertEquals(PrintLink.MAX_BYTES, ok(link(encode(ByteArray(PrintLink.MAX_BYTES)))).size)
        listOf(PrintLink.MAX_BYTES + 1, PrintLink.MAX_BYTES * 4).forEach {
            assertEquals(PrintLink.Result.TooLarge, PrintLink.parse(link(encode(ByteArray(it)))))
        }
    }
}
