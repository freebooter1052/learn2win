package com.learn2win.app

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

private val Light = lightColorScheme(
    primary = Color(0xFF0F5C4D), onPrimary = Color.White, primaryContainer = Color(0xFFD3EBE3), onPrimaryContainer = Color(0xFF07352C),
    secondary = Color(0xFF4A625B), onSecondary = Color.White, secondaryContainer = Color(0xFFDDE8E3), onSecondaryContainer = Color(0xFF1B322C),
    tertiary = Color(0xFF80560A), onTertiary = Color.White, tertiaryContainer = Color(0xFFFBE7C2), onTertiaryContainer = Color(0xFF4A3000),
    error = Color(0xFFA93A25), onError = Color.White, errorContainer = Color(0xFFFADFD8), onErrorContainer = Color(0xFF5E1809),
    background = Color(0xFFF7F8F6), onBackground = Color(0xFF17201D), surface = Color(0xFFF7F8F6), onSurface = Color(0xFF17201D),
    surfaceVariant = Color(0xFFE6EBE8), onSurfaceVariant = Color(0xFF4A5652), outline = Color(0xFF76837E), outlineVariant = Color(0xFFCFD7D3),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White, surfaceContainer = Color(0xFFEEF2EF), surfaceContainerHigh = Color(0xFFE8EDEA), surfaceContainerHighest = Color(0xFFE2E8E5),
)
private val Dark = darkColorScheme(
    primary = Color(0xFF86D3BE), onPrimary = Color(0xFF00382D), primaryContainer = Color(0xFF14473B), onPrimaryContainer = Color(0xFFC6EEE1),
    secondary = Color(0xFFB2CCC3), onSecondary = Color(0xFF1D352E), secondaryContainer = Color(0xFF2C4239), onSecondaryContainer = Color(0xFFD5E7DF),
    tertiary = Color(0xFFF0C070), onTertiary = Color(0xFF442C00), tertiaryContainer = Color(0xFF4D3710), onTertiaryContainer = Color(0xFFFBE2B4),
    error = Color(0xFFFFB4A3), onError = Color(0xFF611202), errorContainer = Color(0xFF5B2417), onErrorContainer = Color(0xFFFFDAD1),
    background = Color(0xFF101413), onBackground = Color(0xFFE1E7E4), surface = Color(0xFF101413), onSurface = Color(0xFFE1E7E4),
    surfaceVariant = Color(0xFF2B3330), onSurfaceVariant = Color(0xFFB4C0BB), outline = Color(0xFF87948F), outlineVariant = Color(0xFF3B4541),
    surfaceContainerLowest = Color(0xFF0B0F0E), surfaceContainerLow = Color(0xFF181D1B), surfaceContainer = Color(0xFF1C2220), surfaceContainerHigh = Color(0xFF262D2A), surfaceContainerHighest = Color(0xFF313835),
)
private val Type = Typography(
    headlineMedium = TextStyle(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontSize = 21.sp, lineHeight = 27.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 17.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 17.sp, lineHeight = 25.sp),
    bodyMedium = TextStyle(fontSize = 15.sp, lineHeight = 22.sp),
    bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 18.sp),
)

@Composable
fun Learn2WinTheme(content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, typography = Type, content = content)
