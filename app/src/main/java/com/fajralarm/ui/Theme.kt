package com.fajralarm.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val DarkColors = darkColorScheme(
    primary = Color(0xFFFFC857), onPrimary = Color(0xFF2B1D00),
    primaryContainer = Color(0xFF4A3300), onPrimaryContainer = Color(0xFFFFDEA0),
    secondary = Color(0xFF9DB7FF), onSecondary = Color(0xFF0B1B4D),
    secondaryContainer = Color(0xFF26325F), onSecondaryContainer = Color(0xFFDCE4FF),
    tertiary = Color(0xFF7BD3C0),
    background = Color(0xFF0E1020), onBackground = Color(0xFFE8E9F5),
    surface = Color(0xFF161934), onSurface = Color(0xFFE8E9F5),
    surfaceVariant = Color(0xFF22264A), onSurfaceVariant = Color(0xFFB9BCDA),
    outline = Color(0xFF6B6F96), outlineVariant = Color(0xFF2E3260),
    error = Color(0xFFFF8A80),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF9A5B00), onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDDB0), onPrimaryContainer = Color(0xFF301A00),
    secondary = Color(0xFF3F5BA9), onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCE4FF), onSecondaryContainer = Color(0xFF0B1B4D),
    tertiary = Color(0xFF006B5D),
    background = Color(0xFFFFF8F0), onBackground = Color(0xFF1E1B16),
    surface = Color(0xFFFFFFFF), onSurface = Color(0xFF1E1B16),
    surfaceVariant = Color(0xFFF4E8D8), onSurfaceVariant = Color(0xFF4F4538),
    outline = Color(0xFF857463), outlineVariant = Color(0xFFE3D5C2),
    error = Color(0xFFBA1A1A),
)

private val AppTypography = Typography(
    displayLarge = TextStyle(fontSize = 52.sp, fontWeight = FontWeight.Light, letterSpacing = (-1).sp),
    headlineMedium = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
    bodyMedium = TextStyle(fontSize = 15.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium),
)

@Composable
fun FajrTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = AppTypography,
        content = content,
    )
}
