package com.cyberlap.btprint.ui

import com.cyberlap.btprint.SettingsStore
import com.cyberlap.btprint.ui.components.darknessToPercent
import com.cyberlap.btprint.ui.theme.DarkIOrderColors
import com.cyberlap.btprint.ui.theme.LightIOrderColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** Unit tests for design system helpers and semantic token invariants. */
class DesignSystemTest {

    @Test
    fun darknessToPercentMapsBoundsAndDefaultAccurately() {
        val min = SettingsStore.DARKNESS_MIN // 40
        val max = SettingsStore.DARKNESS_MAX // 230

        assertEquals(0, darknessToPercent(min, min, max))
        assertEquals(100, darknessToPercent(max, min, max))
        // Default 160 -> round((160 - 40) * 100 / 190) = round(63.157...) = 63
        assertEquals(63, darknessToPercent(160, min, max))
        // 220 (from real store log) -> round(180 * 100 / 190) = 95
        assertEquals(95, darknessToPercent(220, min, max))

        // Clamps out-of-range inputs safely
        assertEquals(0, darknessToPercent(0, min, max))
        assertEquals(100, darknessToPercent(300, min, max))
    }

    @Test
    fun lightAndDarkPalettesPreserveBrandSemantics() {
        // Light mode primary is Midnight (#0E2538) with white text
        assertEquals(0xFF0E2538.toInt(), LightIOrderColors.primary.toArgbInt())
        assertEquals(0xFFFFFFFF.toInt(), LightIOrderColors.primaryFg.toArgbInt())
        // Honey accent is distinct from text in both themes (never used as text)
        assertNotEquals(LightIOrderColors.accent, LightIOrderColors.text)
        assertNotEquals(DarkIOrderColors.accent, DarkIOrderColors.text)
        // Danger fill stays #C8442A with white foreground in both light and dark
        assertEquals(0xFFC8442A.toInt(), LightIOrderColors.dangerFill.toArgbInt())
        assertEquals(LightIOrderColors.dangerFill, DarkIOrderColors.dangerFill)
        assertEquals(LightIOrderColors.dangerFillFg, DarkIOrderColors.dangerFillFg)
    }

    private fun androidx.compose.ui.graphics.Color.toArgbInt(): Int =
        ((alpha * 255f + 0.5f).toInt() shl 24) or
            ((red * 255f + 0.5f).toInt() shl 16) or
            ((green * 255f + 0.5f).toInt() shl 8) or
            (blue * 255f + 0.5f).toInt()
}
