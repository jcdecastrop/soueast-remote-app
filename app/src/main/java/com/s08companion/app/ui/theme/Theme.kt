package com.s08companion.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Paleta sobria, casi monocromática, con un solo color de acento. Fondo casi negro en oscuro y
 * gris muy claro en claro; las tarjetas apenas se separan del fondo.
 */
@Immutable
data class S08Colors(
    val background: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val text: Color,
    val textMuted: Color,
    val divider: Color,
    val accent: Color,
    val ev: Color,
    val warning: Color,
    val danger: Color,
    val carBody: Color,
    val carGlass: Color,
    val carShade: Color,
    val isDark: Boolean,
)

private val DarkPalette = S08Colors(
    background = Color(0xFF0A0A0B),
    surface = Color(0xFF161618),
    surfaceHigh = Color(0xFF222225),
    text = Color(0xFFF2F2F2),
    textMuted = Color(0xFF8E8E93),
    divider = Color(0xFF2A2A2D),
    accent = Color(0xFF4F7DF3),
    ev = Color(0xFF34C77B),
    warning = Color(0xFFFFB020),
    danger = Color(0xFFFF453A),
    carBody = Color(0xFFD9DCE1),
    carGlass = Color(0xFF1C1F24),
    carShade = Color(0xFF8C9199),
    isDark = true,
)

private val LightPalette = S08Colors(
    background = Color(0xFFF4F4F5),
    surface = Color(0xFFFFFFFF),
    surfaceHigh = Color(0xFFECECEE),
    text = Color(0xFF111113),
    textMuted = Color(0xFF6E6E73),
    divider = Color(0xFFE2E2E5),
    accent = Color(0xFF3563E9),
    ev = Color(0xFF1FA463),
    warning = Color(0xFFD98A00),
    danger = Color(0xFFE5342B),
    carBody = Color(0xFF2B2E33),
    carGlass = Color(0xFF9FB3C8),
    carShade = Color(0xFF15171A),
    isDark = false,
)

val LocalS08Colors = staticCompositionLocalOf { DarkPalette }

object S08 {
    val colors: S08Colors
        @Composable get() = LocalS08Colors.current
}

private val S08Typography = Typography(
    displayLarge = TextStyle(fontSize = 72.sp, fontWeight = FontWeight.Light, letterSpacing = (-2).sp),
    displayMedium = TextStyle(fontSize = 48.sp, fontWeight = FontWeight.Light, letterSpacing = (-1).sp),
    displaySmall = TextStyle(fontSize = 34.sp, fontWeight = FontWeight.Light),
    headlineMedium = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.5).sp),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Medium),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Normal),
    bodyMedium = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Normal),
    bodySmall = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Normal),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.2.sp),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.4.sp),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.8.sp),
)

@Composable
fun isDarkFor(mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun S08Theme(dark: Boolean, content: @Composable () -> Unit) {
    val palette = if (dark) DarkPalette else LightPalette
    val scheme = if (dark) {
        darkColorScheme(
            primary = palette.accent, onPrimary = Color.White,
            background = palette.background, onBackground = palette.text,
            surface = palette.surface, onSurface = palette.text,
            surfaceVariant = palette.surfaceHigh, onSurfaceVariant = palette.textMuted,
            surfaceContainer = palette.surface, surfaceContainerHigh = palette.surfaceHigh,
            outline = palette.divider, outlineVariant = palette.divider, error = palette.danger,
        )
    } else {
        lightColorScheme(
            primary = palette.accent, onPrimary = Color.White,
            background = palette.background, onBackground = palette.text,
            surface = palette.surface, onSurface = palette.text,
            surfaceVariant = palette.surfaceHigh, onSurfaceVariant = palette.textMuted,
            surfaceContainer = palette.surface, surfaceContainerHigh = palette.surfaceHigh,
            outline = palette.divider, outlineVariant = palette.divider, error = palette.danger,
        )
    }
    CompositionLocalProvider(LocalS08Colors provides palette) {
        MaterialTheme(colorScheme = scheme, typography = S08Typography, content = content)
    }
}
