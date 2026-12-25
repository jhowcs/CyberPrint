package com.cyberlap.btprint.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Semantic colour tokens from the iOrder Design System (Midnight + Honey).
 * Screens must read these via [IOrderTheme.colors] instead of hardcoding hex values.
 * Material dynamic colour is intentionally disabled so Android never replaces the brand palette.
 */
@Immutable
data class IOrderColors(
    val bg: Color,
    val surface: Color,
    val surfaceAlt: Color,
    val surfaceMuted: Color,
    val border: Color,
    val borderStrong: Color,
    val divider: Color,
    val hover: Color,
    val scrim: Color,
    val text: Color,
    val textMuted: Color,
    val textSubtle: Color,
    val textInverse: Color,
    val primary: Color,
    val primaryFg: Color,
    val primaryTint: Color,
    /** Honey accent for fills (e.g. active switch knob). Never use as text on light surfaces. */
    val accent: Color,
    val accentFg: Color,
    val switchOff: Color,
    val switchKnobOff: Color,
    val successBg: Color,
    val successFg: Color,
    val warningBg: Color,
    val warningFg: Color,
    val dangerBg: Color,
    val dangerFg: Color,
    val dangerFill: Color,
    val dangerFillFg: Color,
    val focus: Color,
)

val LightIOrderColors = IOrderColors(
    bg = Color(0xFFFBF8F1),
    surface = Color(0xFFFFFFFF),
    surfaceAlt = Color(0xFFF5EFE2),
    surfaceMuted = Color(0xFFEFE5D0),
    border = Color(0x1414120C),       // #14120C at 8%
    borderStrong = Color(0x2914120C), // #14120C at 16%
    divider = Color(0x0F14120C),      // #14120C at 6%
    hover = Color(0x0914120C),
    scrim = Color(0x7A0C0B08),        // #0C0B08 at 48%
    text = Color(0xFF15130F),
    textMuted = Color(0xFF4E4A40),
    textSubtle = Color(0xFF6E685B),
    textInverse = Color(0xFFFFFFFF),
    primary = Color(0xFF0E2538),
    primaryFg = Color(0xFFFFFFFF),
    primaryTint = Color(0xFFECEEEF),
    accent = Color(0xFFF39B3F),
    accentFg = Color(0xFF15130F),
    switchOff = Color(0xFF948B7A),
    switchKnobOff = Color(0xFFFFFFFF),
    successBg = Color(0xFFE6F4EA),
    successFg = Color(0xFF1B5C32),
    warningBg = Color(0xFFFFF4E0),
    warningFg = Color(0xFF9A5C0A),
    dangerBg = Color(0xFFFCE9E5),
    dangerFg = Color(0xFF8B2D1A),
    dangerFill = Color(0xFFC8442A),
    dangerFillFg = Color(0xFFFFFFFF),
    focus = Color(0xFF0E2538),
)

val DarkIOrderColors = IOrderColors(
    bg = Color(0xFF15130F),
    surface = Color(0xFF221E18),
    surfaceAlt = Color(0xFF2A251D),
    surfaceMuted = Color(0xFF332D24),
    border = Color(0x14F5EFE2),       // #F5EFE2 at 8%
    borderStrong = Color(0x29F5EFE2), // #F5EFE2 at 16%
    divider = Color(0x0FF5EFE2),      // #F5EFE2 at 6%
    hover = Color(0x0AF5EFE2),
    scrim = Color(0x7A0C0B08),        // #0C0B08 at 48%
    text = Color(0xFFF5EFE2),
    textMuted = Color(0xFFA89878),
    textSubtle = Color(0xFF9A8F7B),
    textInverse = Color(0xFF15130F),
    primary = Color(0xFF7B8792),
    primaryFg = Color(0xFF0C0B08),
    primaryTint = Color(0xFF08141F),
    accent = Color(0xFFF4A552),
    accentFg = Color(0xFF0C0B08),
    switchOff = Color(0xFF756B5C),
    switchKnobOff = Color(0xFFFFFFFF),
    successBg = Color(0xFF13301E),
    successFg = Color(0xFF9ED5AC),
    warningBg = Color(0xFF3A2410),
    warningFg = Color(0xFFFFC881),
    dangerBg = Color(0xFF391812),
    dangerFg = Color(0xFFF2A899),
    dangerFill = Color(0xFFC8442A),
    dangerFillFg = Color(0xFFFFFFFF),
    focus = Color(0xFFF4A552),
)
