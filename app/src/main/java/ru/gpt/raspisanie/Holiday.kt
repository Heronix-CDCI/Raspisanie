package ru.gpt.raspisanie

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

private class Flake(val x: Float, val y: Float, val radius: Float, val alpha: Float, val cycles: Int,
                    val sway: Int, val phase: Float, val amp: Float)

/**
 * Мини-снег на фоне. Положение считается по одному таймеру прямо при рисовании: перекомпоновки нет,
 * поэтому почти не нагружает телефон. Все периоды целые, и анимация зациклена без скачка.
 */
@Composable
fun SnowLayer(modifier: Modifier, dark: Boolean) {
    val transition = rememberInfiniteTransition(label = "snow")
    val t by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(48000, easing = LinearEasing)), label = "t")
    val flakes = remember {
        val r = java.util.Random(11)
        List(34) {
            Flake(r.nextFloat(), r.nextFloat(), 1.2f + r.nextFloat() * 2.2f, 0.35f + r.nextFloat() * 0.5f,
                3 + r.nextInt(5), 1 + r.nextInt(3), r.nextFloat(), 0.008f + r.nextFloat() * 0.02f)
        }
    }
    val color = if (dark) Color.White else Color(0xFF8FA9CC)
    Canvas(modifier) {
        val time = t
        val h = size.height + 16f
        flakes.forEach { f ->
            val y = ((f.y + time * f.cycles) % 1f) * h - 8f
            val x = (f.x + sin(2.0 * PI * (time * f.sway + f.phase)).toFloat() * f.amp) * size.width
            drawCircle(color.copy(alpha = f.alpha), radius = f.radius * density, center = Offset(x, y))
        }
    }
}

private val bulbs = listOf(Color(0xFFFF4D4D), Color(0xFFFFC857), Color(0xFF4DD66B), Color(0xFF4DA6FF))

/** Гирлянда вдоль верхнего края: провисающий провод и лампочки, которые плавно мигают. */
@Composable
fun Garland(modifier: Modifier) {
    val transition = rememberInfiniteTransition(label = "garland")
    val t by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(4000, easing = LinearEasing), RepeatMode.Restart), label = "t")
    Canvas(modifier.fillMaxWidth().height(28.dp)) {
        val step = 30.dp.toPx()
        val count = (size.width / step).toInt().coerceAtLeast(4)
        val dx = size.width / count
        val top = 2.dp.toPx()
        val sag = 20.dp.toPx()
        val wire = Path().apply {
            moveTo(0f, top)
            for (i in 0 until count) quadraticTo(dx * i + dx / 2, top + sag * 2, dx * (i + 1), top)
        }
        drawPath(wire, Color(0xFF2E5A3A), style = Stroke(width = 1.6.dp.toPx()))
        for (i in 0 until count) {
            val cx = dx * i + dx / 2
            val cy = top + sag - 2.dp.toPx()
            val glow = (0.55f + 0.45f * sin(2.0 * PI * (t * 2 + i * 0.27)).toFloat())
            val c = bulbs[i % bulbs.size]
            drawCircle(c.copy(alpha = 0.22f * glow), radius = 9.dp.toPx(), center = Offset(cx, cy + 4.dp.toPx()))
            drawCircle(c.copy(alpha = 0.5f + 0.5f * glow), radius = 3.6.dp.toPx(), center = Offset(cx, cy + 4.dp.toPx()))
        }
    }
}
