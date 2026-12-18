package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LusukaDarkColorScheme = darkColorScheme(
    primary = ElectricBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF1E3A8A),
    onPrimaryContainer = Color(0xFFDBEAFE),
    secondary = RoyalPurple,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF4C1D95),
    onSecondaryContainer = SoftLavender,
    tertiary = NeonCyan,
    onTertiary = DeepSpaceBg,
    background = DeepSpaceBg,
    onBackground = TextPrimary,
    surface = MidnightSurface,
    onSurface = TextPrimary,
    surfaceVariant = ElevatedSlate,
    onSurfaceVariant = TextSecondary,
    outline = BorderSlate,
    error = CoralError,
    onError = DeepSpaceBg
)

@Composable
fun LusukaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LusukaDarkColorScheme,
        typography = Typography,
        content = content
    )
}
