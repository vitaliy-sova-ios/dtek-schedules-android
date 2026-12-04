package com.example.dtek.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColors = darkColorScheme(
    primary = Color(0xFF419CFF),
    background = Color.Black,
    surface = Color(0xFF1C1C1E),
    onSurface = Color.White,
    onSurfaceVariant = Color(0xFFADADB6),
    surfaceVariant = Color(0xFF2C2C2E),
    outlineVariant = Color(0xFF38383A),
    tertiary = Color(0xFFFFA635),
    error = Color(0xFFFF453A),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF007AFF),
    background = Color(0xFFF2F2F7),
    surface = Color.White,
    onSurface = Color.Black,
    onSurfaceVariant = Color(0xFF636369),
    surfaceVariant = Color(0xFFE5E5EA),
    outlineVariant = Color(0xFFE2E2E7),
    tertiary = Color(0xFFC65C00),
    error = Color(0xFFFF3B30),
)

@Composable
fun DTEKTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        typography = Typography,
        content = content,
    )
}
