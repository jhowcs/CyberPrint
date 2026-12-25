package com.cyberlap.btprint.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.cyberlap.btprint.R

/** Bundled offline Manrope font family (weights 400..800, SIL OFL 1.1). */
val ManropeFontFamily = FontFamily(
    Font(R.font.manrope_regular, FontWeight.Normal),
    Font(R.font.manrope_medium, FontWeight.Medium),
    Font(R.font.manrope_semibold, FontWeight.SemiBold),
    Font(R.font.manrope_bold, FontWeight.Bold),
    Font(R.font.manrope_extrabold, FontWeight.ExtraBold),
)

@Immutable
data class IOrderTypography(
    val screenTitle: TextStyle,
    val printerStatus: TextStyle,
    val sheetTitle: TextStyle,
    val cardTitle: TextStyle,
    val mainButton: TextStyle,
    val screenIntro: TextStyle,
    val rowTitle: TextStyle,
    val body: TextStyle,
    val secondLine: TextStyle,
    val captionBold: TextStyle,
    val sectionLabel: TextStyle,
    val stepperValueLarge: TextStyle,
    val stepperValueCompact: TextStyle,
    val tabularCaption: TextStyle,
    val monoLog: TextStyle,
    val monoLogBold: TextStyle,
)

val DefaultIOrderTypography = IOrderTypography(
    screenTitle = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 22.sp,
        lineHeight = 26.4.sp,
        letterSpacing = (-0.015).em,
    ),
    printerStatus = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 20.sp,
        lineHeight = 25.sp,
        letterSpacing = (-0.015).em,
    ),
    sheetTitle = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 26.4.sp,
        letterSpacing = (-0.015).em,
    ),
    cardTitle = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        lineHeight = 23.4.sp,
        letterSpacing = (-0.01).em,
    ),
    mainButton = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        lineHeight = 20.sp,
    ),
    screenIntro = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 23.2.sp,
    ),
    rowTitle = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        lineHeight = 20.25.sp,
        letterSpacing = (-0.005).em,
    ),
    body = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.3.sp,
    ),
    secondLine = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 17.4.sp,
    ),
    captionBold = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp,
        lineHeight = 16.2.sp,
        letterSpacing = 0.01.em,
    ),
    sectionLabel = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 11.sp,
        lineHeight = 14.3.sp,
        letterSpacing = 0.06.em,
    ),
    stepperValueLarge = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 24.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.02).em,
        fontFeatureSettings = "tnum",
    ),
    stepperValueCompact = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        lineHeight = 20.sp,
        fontFeatureSettings = "tnum",
    ),
    tabularCaption = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 18.sp,
        fontFeatureSettings = "tnum",
    ),
    monoLog = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.4.sp,
    ),
    monoLogBold = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp,
        lineHeight = 17.4.sp,
    ),
)
