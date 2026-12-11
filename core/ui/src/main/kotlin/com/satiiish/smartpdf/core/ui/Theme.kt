package com.satiiish.smartpdf.core.ui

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
import com.satiiish.smartpdf.domain.model.ThemeMode

private val LightColors = lightColorScheme(
    primary = Color(0xFF1B4965),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD2E4F2),
    onPrimaryContainer = Color(0xFF0A2538),
    secondary = Color(0xFFD64045),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFDAD9),
    onSecondaryContainer = Color(0xFF410006),
    tertiary = Color(0xFF2D6A4F),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF7F9FC),
    onBackground = Color(0xFF161B22),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF161B22),
    surfaceVariant = Color(0xFFE9EEF5),
    onSurfaceVariant = Color(0xFF495464),
    outline = Color(0xFFC5CEDB)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8ECAE6),
    onPrimary = Color(0xFF062538),
    primaryContainer = Color(0xFF133B54),
    onPrimaryContainer = Color(0xFFD2E4F2),
    secondary = Color(0xFFFF8A8C),
    onSecondary = Color(0xFF560A10),
    secondaryContainer = Color(0xFF7A1C21),
    onSecondaryContainer = Color(0xFFFFDAD9),
    tertiary = Color(0xFF74C69D),
    onTertiary = Color(0xFF082E1E),
    background = Color(0xFF0F141A),
    onBackground = Color(0xFFE8EEF5),
    surface = Color(0xFF161D25),
    onSurface = Color(0xFFE8EEF5),
    surfaceVariant = Color(0xFF232D3B),
    onSurfaceVariant = Color(0xFFB4C0D0),
    outline = Color(0xFF3E4B5E)
)

private val PdfHelperrTypography = Typography(
    headlineMedium = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold, lineHeight = 30.sp),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold, lineHeight = 26.sp),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, lineHeight = 22.sp),
    bodyLarge = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Normal, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Normal, lineHeight = 18.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, lineHeight = 20.sp),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, lineHeight = 14.sp)
)

@Composable
fun PdfHelperrTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    MaterialTheme(
        colorScheme = if (useDark) DarkColors else LightColors,
        typography = PdfHelperrTypography,
        content = content
    )
}
