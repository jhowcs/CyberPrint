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

    private fun result(vararg bytes: Int) =
        PrintLink.parse(link(encode(ByteArray(bytes.size) { bytes[it].toByte() })))

    @Test fun drawerAndSetupCommandsAreRefused() {
        listOf(
            intArrayOf(0x1B, 0x70, 0, 25, 250),
            intArrayOf(0x10, 0x14, 1, 0, 1),
            intArrayOf(0x1D, 0x28, 0x45, 3, 0, 1, 0x49, 0x4E),
        ).forEach { command ->
            assertEquals(PrintLink.Result.Blocked, result(*command))
            assertEquals(PrintLink.Result.Blocked, result(0x1B, 0x40, 'A'.code, *command))
            assertEquals(PrintLink.Result.Blocked, result('A'.code, *command.copyOf(if (command[0] == 0x1D) 3 else 2)))
        }
    }

    @Test fun otherCommandsWithSimilarBytesPass() {
        // A QR code (GS ( k), a lone ESC at the end and a letter p are all fine.
        assertTrue(result(0x1D, 0x28, 0x6B, 3, 0, 49, 81, 48) is PrintLink.Result.Ok)
        assertTrue(result('p'.code, 0x1B) is PrintLink.Result.Ok)
        assertTrue(result(0x1B) is PrintLink.Result.Ok)
    }

    /** Every command iorder-web's receipt encoder (escpos.ts) emits. */
    @Test fun theWebReceiptIsAccepted() {
        val job = ArrayList<Int>()
        repeat(192) { job += 0 }
        fun add(vararg b: Int) { b.forEach { job += it } }
        add(0x1B, 0x40)
        for (page in 0..255) add(0x1B, 0x74, page)
        for (align in 0..2) add(0x1B, 0x61, align)
        for (on in 0..1) add(0x1B, 0x45, on, 0x1D, 0x42, on)
        for (size in 0..7) add(0x1D, 0x21, (size shl 4) or size)
        for (c in 0x20..0xFF) add(c) // text, including every accented code page byte
        add(0x0A, 0x1B, 0x61, 0, 0x1B, 0x45, 0, 0x1D, 0x21, 0, 0x1D, 0x42, 0)
        for (feed in 2..8) add(0x1B, 0x64, feed)
        add(0x1D, 0x56, 1, 0x1D, 0x56, 0, 0x1B, 0x42, 1, 4)
        val bytes = ByteArray(job.size) { job[it].toByte() }
        assertArrayEquals(bytes, ok(link(encode(bytes))))
    }

    @Test fun oversizedBase64IsRefusedBeforeDecoding() {
        assertEquals(PrintLink.Result.TooLarge, PrintLink.parse(link(encode(ByteArray(PrintLink.MAX_BYTES + 3)))))
        assertEquals(PrintLink.Result.TooLarge, PrintLink.parse(link("!".repeat((PrintLink.MAX_BYTES + 2) / 3 * 4 + 4))))
    }

    @Test fun paddingSchemeCaseAndFragmentsAreStrict() {
        listOf(link("===="), link("S==="), "IORDERPRINT:base64,SGk=", link("SGk=#x"), link("SGk=#frag"))
            .forEach { assertEquals(it, PrintLink.Result.Malformed, PrintLink.parse(it)) }
    }
}
