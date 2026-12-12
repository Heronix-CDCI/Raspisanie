package ru.gpt.raspisanie

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val light = lightColorScheme(
    primary = Color(0xFF3F51D9), onPrimary = Color.White,
    primaryContainer = Color(0xFFE1E4FF), onPrimaryContainer = Color(0xFF10196B),
    secondaryContainer = Color(0xFFE1E4FF), onSecondaryContainer = Color(0xFF10196B),
    background = Color(0xFFF5F6FB), surface = Color(0xFFF5F6FB),
    surfaceVariant = Color(0xFFE7E8F2), onSurfaceVariant = Color(0xFF5B5D6E),
    surfaceContainer = Color.White, surfaceContainerHighest = Color.White,
    outlineVariant = Color(0xFFD3D5E3),
)
private val dark = darkColorScheme(
    primary = Color(0xFFBAC2FF), onPrimary = Color(0xFF0D1878),
    primaryContainer = Color(0xFF2E3BA8), onPrimaryContainer = Color(0xFFE1E4FF),
    secondaryContainer = Color(0xFF2E3BA8), onSecondaryContainer = Color(0xFFE1E4FF),
    background = Color(0xFF111218), surface = Color(0xFF111218),
    surfaceVariant = Color(0xFF2A2C36), onSurfaceVariant = Color(0xFFB4B6C6),
    surfaceContainer = Color(0xFF1C1D26), surfaceContainerHighest = Color(0xFF1C1D26),
    outlineVariant = Color(0xFF3A3C49),
)

@Composable
fun AppTheme(isDark: Boolean, content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = if (isDark) dark else light, content = content)
