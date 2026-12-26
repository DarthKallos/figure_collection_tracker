package com.example.figfolio.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Light = lightColorScheme(
    primary = Color(0xFF1F5F74),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC9E8F2),
    onPrimaryContainer = Color(0xFF06303D),
    secondary = Color(0xFF4C626B),
    secondaryContainer = Color(0xFFD5E4EB),
    onSecondaryContainer = Color(0xFF0B1E26),
    tertiary = Color(0xFFB3412E),
    background = Color(0xFFF7FAFB),
    surface = Color(0xFFF7FAFB),
    surfaceVariant = Color(0xFFE1E9ED),
    onSurfaceVariant = Color(0xFF445258),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF1F5F7),
    surfaceContainer = Color(0xFFEBF1F4),
    surfaceContainerHigh = Color(0xFFE6EDF1),
    surfaceContainerHighest = Color(0xFFE1E9ED),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF8FCFE4),
    onPrimary = Color(0xFF053543),
    primaryContainer = Color(0xFF144B5D),
    onPrimaryContainer = Color(0xFFC9E8F2),
    secondary = Color(0xFFB5CAD3),
    secondaryContainer = Color(0xFF364A53),
    onSecondaryContainer = Color(0xFFD5E4EB),
    tertiary = Color(0xFFFFB4A5),
    background = Color(0xFF0F1518),
    surface = Color(0xFF0F1518),
    surfaceVariant = Color(0xFF263238),
    onSurfaceVariant = Color(0xFFBECAD0),
    surfaceContainerLowest = Color(0xFF0A0F12),
    surfaceContainerLow = Color(0xFF161D21),
    surfaceContainer = Color(0xFF1A2226),
    surfaceContainerHigh = Color(0xFF222B30),
    surfaceContainerHighest = Color(0xFF2B353B),
)

@Composable
fun FigfolioTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) Dark else Light,
        content = content,
    )
}
