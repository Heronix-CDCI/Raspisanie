package ru.gpt.raspisanie

import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

fun hsl(hue: Int, s: Float, l: Float) = Color.hsl((hue % 360).toFloat(), s, l)

/** Цвет кнопок и выделения в светлой теме. Жёлтые и зелёные темнее, чтобы читался белый текст. */
fun accent(hue: Int) = hsl(hue, 0.65f, if (hue in 30..200) 0.32f else 0.50f)

private fun light(h: Int) = lightColorScheme(
    primary = accent(h), onPrimary = Color.White,
    primaryContainer = hsl(h, 0.85f, 0.91f), onPrimaryContainer = hsl(h, 0.75f, 0.20f),
    secondaryContainer = hsl(h, 0.85f, 0.91f), onSecondaryContainer = hsl(h, 0.75f, 0.20f),
    background = hsl(h, 0.35f, 0.97f), surface = hsl(h, 0.35f, 0.97f),
    surfaceVariant = hsl(h, 0.25f, 0.92f), onSurfaceVariant = hsl(h, 0.08f, 0.40f),
    surfaceContainer = Color.White, surfaceContainerHighest = Color.White,
    outlineVariant = hsl(h, 0.20f, 0.85f),
)

private fun dark(h: Int) = darkColorScheme(
    primary = hsl(h, 0.90f, 0.82f), onPrimary = hsl(h, 0.80f, 0.18f),
    primaryContainer = hsl(h, 0.50f, 0.36f), onPrimaryContainer = hsl(h, 0.90f, 0.94f),
    secondaryContainer = hsl(h, 0.50f, 0.36f), onSecondaryContainer = hsl(h, 0.90f, 0.94f),
    background = hsl(h, 0.14f, 0.08f), surface = hsl(h, 0.14f, 0.08f),
    surfaceVariant = hsl(h, 0.13f, 0.19f), onSurfaceVariant = hsl(h, 0.13f, 0.74f),
    surfaceContainer = hsl(h, 0.14f, 0.13f), surfaceContainerHighest = hsl(h, 0.14f, 0.13f),
    outlineVariant = hsl(h, 0.12f, 0.27f),
)

@Composable
fun AppTheme(isDark: Boolean, hue: Int, wallpaper: Boolean, black: Boolean, content: @Composable () -> Unit) {
    var colors = if (wallpaper && Build.VERSION.SDK_INT >= 31) {
        val context = LocalContext.current
        if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        if (isDark) dark(hue) else light(hue)
    }
    if (isDark && black) colors = colors.copy(background = Color.Black, surface = Color.Black)
    MaterialTheme(colorScheme = colors, content = content)
}
