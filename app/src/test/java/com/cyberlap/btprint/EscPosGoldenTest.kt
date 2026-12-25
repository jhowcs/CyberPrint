package com.cyberlap.btprint

import android.graphics.Bitmap
import android.graphics.Color
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.cyberlap.btprint.escpos.EscPos
import com.cyberlap.btprint.escpos.MonoBitmap
import com.cyberlap.btprint.print.PrintPipeline
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.security.MessageDigest

/**
 * Golden ESC/POS byte-output regression tests.
 * Proves that the same settings and bitmap input produce the exact same ESC/POS bytes
 * across the stack upgrade and UI redesign, using an isolated test DataStore.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EscPosGoldenTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun deterministicBitmap(width: Int = 32, height: Int = 40): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val shade = when {
                    y < 4 || y >= height - 6 -> 255 // white top/bottom (tests trimBottom)
                    (x + y) % 5 == 0 -> 0
                    (x * 3 + y) % 7 == 0 -> 120
                    else -> 240
                }
                bmp.setPixel(x, y, Color.rgb(shade, shade, shade))
            }
        }
        return bmp
    }

    private fun sha256(chunks: List<ByteArray>): String {
        val md = MessageDigest.getInstance("SHA-256")
        for (c in chunks) md.update(c)
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    @Test
    fun primitiveEscPosCommandsMatchExactBytes() {
        assertArrayEquals(byteArrayOf(0x1B, 0x40), EscPos.init)
        assertArrayEquals(byteArrayOf(0x1B, 0x32), EscPos.lineSpacingDefault())
        assertArrayEquals(byteArrayOf(0x1B, 0x61, 0x00), EscPos.alignLeft())
        assertArrayEquals(
            byteArrayOf(0x0A, 0x0A, 0x0A, 0x1D, 0x56, 0x01),
            EscPos.cut(),
        )
        assertArrayEquals(
            byteArrayOf(0x1B, 0x70, 0x00, 0x3C, 0x78),
            EscPos.openDrawer(),
        )
        assertArrayEquals(
            byteArrayOf(0x0A, 0x0A, 0x1B, 0x64, 0x02, 0x1B, 0x4A, 0x30),
            EscPos.feed(2),
        )
    }

    @Test
    fun rasterAndBitImageScrubRealtimeDleSequences() {
        // 16px wide (2 bytes/row), 1 row containing DLE EOT (0x10 0x04)
        val mono = MonoBitmap(16, 1, byteArrayOf(0x10, 0x04))
        val raster = EscPos.raster(mono, bandRows = 64)
        assertEquals(1, raster.size)
        // Header is 8 bytes: GS v 0 0 xL xH yL yH, then scrubbed payload 0x00 0x04
        assertArrayEquals(
            byteArrayOf(0x1D, 0x76, 0x30, 0x00, 0x02, 0x00, 0x01, 0x00, 0x00, 0x04),
            raster[0],
        )
    }

    @Test
    fun buildJobProducesIdenticalBytesAcrossSettingsProfiles() {
        val ctx = RuntimeEnvironment.getApplication()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
        val ds = PreferenceDataStoreFactory.create(
            scope = scope,
            produceFile = { File(tempFolder.newFolder(), "golden.preferences_pb") },
        )
        val prefs = Prefs(SettingsStore(ds, scope))
        val pipeline = PrintPipeline(ctx, prefs)
        val bmp = deterministicBitmap()
        try {
            // Profile 1: 1.0.0 defaults (GS v 0 single raster, dark 160, margin 0, feed 5, cut on, drawer off, dither off)
            prefs.paperMm = 80
            prefs.darkness = 160
            prefs.marginDots = 0
            prefs.feedLines = 5
            prefs.dither = false
            prefs.autoCut = true
            prefs.cashDrawer = false
            prefs.rasterMode = 0
            prefs.singleRaster = true
            prefs.slowMode = false

            val defaultChunks = pipeline.buildJob(listOf(bmp))
            // init, lineSpacingDefault, alignLeft, 1 raster chunk, feed(5), cut()
            assertEquals(6, defaultChunks.size)
            assertArrayEquals(EscPos.init, defaultChunks[0])
            assertArrayEquals(EscPos.lineSpacingDefault(), defaultChunks[1])
            assertArrayEquals(EscPos.alignLeft(), defaultChunks[2])
            assertArrayEquals(EscPos.feed(5), defaultChunks[4])
            assertArrayEquals(EscPos.cut(), defaultChunks[5])
            assertEquals(EXPECTED_DEFAULT_SHA256, sha256(defaultChunks))

            // Profile 2: Slow mode forces 32-row bands (34 trimmed rows -> 2 raster chunks)
            prefs.slowMode = true
            val slowChunks = pipeline.buildJob(listOf(bmp))
            assertEquals(7, slowChunks.size)
            assertEquals(EXPECTED_SLOW_SHA256, sha256(slowChunks))

            // Profile 3: ESC * legacy mode + dither + drawer + no cut + no feed
            prefs.slowMode = false
            prefs.rasterMode = 1
            prefs.dither = true
            prefs.autoCut = false
            prefs.cashDrawer = true
            prefs.feedLines = 0
            val legacyChunks = pipeline.buildJob(listOf(bmp))
            assertArrayEquals(EscPos.openDrawer(), legacyChunks.last())
            assertEquals(EXPECTED_LEGACY_SHA256, sha256(legacyChunks))
        } finally {
            bmp.recycle()
            scope.cancel()
        }
    }

    companion object {
        // Pinned SHA-256 digests generated from the unmodified v1.0.0 (bd25e1f) printing pipeline.
        private const val EXPECTED_DEFAULT_SHA256 =
            "8c65f2d51ad145e7d177074a027c15fb64699662240b4732e7960ecbf4d223d9"
        private const val EXPECTED_SLOW_SHA256 =
            "feb9adf7040acee2a45e23b4ad5345c95ae31526c5cdb8dbdbbf0f23cd5c017b"
        private const val EXPECTED_LEGACY_SHA256 =
            "4c37baace3e35e6339521522014589a98639440b4279fcc4941c5cc9c1dff4a1"
    }
}
