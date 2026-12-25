package com.cyberlap.btprint.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf

val LocalIOrderColors = staticCompositionLocalOf { LightIOrderColors }
val LocalIOrderTypography = staticCompositionLocalOf { DefaultIOrderTypography }

private fun IOrderColors.toMaterialColorScheme(darkTheme: Boolean) = if (darkTheme) {
    darkColorScheme(
        primary = primary,
        onPrimary = primaryFg,
        primaryContainer = primaryTint,
        onPrimaryContainer = text,
        secondary = accent,
        onSecondary = accentFg,
        background = bg,
        onBackground = text,
        surface = surface,
        onSurface = text,
        surfaceVariant = surfaceAlt,
        onSurfaceVariant = textMuted,
        outline = borderStrong,
        outlineVariant = border,
        error = dangerFill,
        onError = dangerFillFg,
        errorContainer = dangerBg,
        onErrorContainer = dangerFg,
        scrim = scrim,
    )
} else {
    lightColorScheme(
        primary = primary,
        onPrimary = primaryFg,
        primaryContainer = primaryTint,
        onPrimaryContainer = text,
        secondary = accent,
        onSecondary = accentFg,
        background = bg,
        onBackground = text,
        surface = surface,
        onSurface = text,
        surfaceVariant = surfaceAlt,
        onSurfaceVariant = textMuted,
        outline = borderStrong,
        outlineVariant = border,
        error = dangerFill,
        onError = dangerFillFg,
        errorContainer = dangerBg,
        onErrorContainer = dangerFg,
        scrim = scrim,
    )
}

private fun IOrderTypography.toMaterialTypography() = Typography(
    headlineSmall = screenTitle,
    titleLarge = sheetTitle,
    titleMedium = cardTitle,
    titleSmall = rowTitle,
    bodyLarge = screenIntro,
    bodyMedium = body,
    bodySmall = secondLine,
    labelLarge = mainButton,
    labelMedium = captionBold,
    labelSmall = sectionLabel,
)

/**
 * Root Compose theme for iOrder Print.
 * Follows the system light/dark setting and intentionally disables Material dynamic colour.
 */
@Composable
fun IOrderTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) DarkIOrderColors else LightIOrderColors
    val typography = DefaultIOrderTypography

    CompositionLocalProvider(
        LocalIOrderColors provides colors,
        LocalIOrderTypography provides typography,
    ) {
        MaterialTheme(
            colorScheme = colors.toMaterialColorScheme(darkTheme),
            typography = typography.toMaterialTypography(),
            content = content,
        )
    }
}

object IOrderTheme {
    val colors: IOrderColors
        @Composable
        @ReadOnlyComposable
        get() = LocalIOrderColors.current

    val typography: IOrderTypography
        @Composable
        @ReadOnlyComposable
        get() = LocalIOrderTypography.current
}
