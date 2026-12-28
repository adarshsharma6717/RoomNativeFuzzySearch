package com.example.roomnativefuzzysearch.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Editorial warm-paper light palette and ink-navy accents inspired by classic print dictionaries.
private val LightColors = lightColorScheme(
    primary = Color(0xFF1E3A5F),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE6EEF8),
    onPrimaryContainer = Color(0xFF102542),
    background = Color(0xFFF8F7F4),
    onBackground = Color(0xFF191B1E),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF191B1E),
    surfaceVariant = Color(0xFFEDEAE3),
    onSurfaceVariant = Color(0xFF4A4E57),
    outline = Color(0xFF74777F),
    outlineVariant = Color(0xFFE2DED5)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF93B8E8),
    onPrimary = Color(0xFF0E2440),
    primaryContainer = Color(0xFF1E334D),
    onPrimaryContainer = Color(0xFFD6E6FF),
    background = Color(0xFF111316),
    onBackground = Color(0xFFECEEEF),
    surface = Color(0xFF1A1D22),
    onSurface = Color(0xFFECEEEF),
    surfaceVariant = Color(0xFF242830),
    onSurfaceVariant = Color(0xFFA5ABB6),
    outline = Color(0xFF8C919B),
    outlineVariant = Color(0xFF262A33)
)

private val DictionaryTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.3).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Bold,
        fontSize = 19.sp,
        lineHeight = 24.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )
)

@Composable
fun DictionaryTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = DictionaryTypography,
        content = content
    )
}
