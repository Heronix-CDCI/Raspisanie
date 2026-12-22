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
        List(20) {
            Flake(r.nextFloat(), r.nextFloat(), 0.8f + r.nextFloat() * 1.3f, 0.10f + r.nextFloat() * 0.20f,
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

/**
 * Гирлянда под лентой недели: три провиса, каждый на два дня (Пн-Вт, Ср-Чт, Пт-Сб).
 * Лампочки свисают на коротких патронах, мигают волной и тихо светятся.
 */
@Composable
fun Garland(modifier: Modifier) {
    val transition = rememberInfiniteTransition(label = "garland")
    val t by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(6000, easing = LinearEasing), RepeatMode.Restart), label = "t")
    Canvas(modifier.fillMaxWidth().height(40.dp)) {
        val swags = 3
        val perSwag = 5
        val w = size.width / swags
        val top = 3.dp.toPx()
        val sag = 15.dp.toPx()
        val wireColor = Color(0xFF6FA07A)
        for (s in 0 until swags) {
            val x0 = w * s
            val x1 = w * (s + 1)
            val xm = (x0 + x1) / 2
            val wire = Path().apply {
                moveTo(x0, top)
                quadraticTo(xm, top + sag * 2, x1, top)
            }
            drawPath(wire, wireColor, style = Stroke(width = 1.4.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round))
            for (i in 0 until perSwag) {
                val u = (i + 0.5f) / perSwag
                val px = (1 - u) * (1 - u) * x0 + 2 * (1 - u) * u * xm + u * u * x1
                val py = (1 - u) * (1 - u) * top + 2 * (1 - u) * u * (top + sag * 2) + u * u * top
                val index = s * perSwag + i
                val color = bulbs[index % bulbs.size]
                val glow = 0.55f + 0.45f * sin(2.0 * PI * (t - index * 0.07)).toFloat()
                val by = py + 7.dp.toPx()
                drawLine(Color(0xFF3F5F47), Offset(px, py), Offset(px, py + 3.dp.toPx()), strokeWidth = 2.dp.toPx())
                drawCircle(color.copy(alpha = 0.20f * glow), radius = 8.dp.toPx(), center = Offset(px, by))
                drawCircle(color.copy(alpha = 0.60f + 0.40f * glow), radius = 3.4.dp.toPx(), center = Offset(px, by))
                drawCircle(Color.White.copy(alpha = 0.45f * glow), radius = 1.1.dp.toPx(), center = Offset(px - 1.dp.toPx(), by - 1.2.dp.toPx()))
            }
            drawCircle(wireColor, radius = 2.2.dp.toPx(), center = Offset(x0, top))
        }
        drawCircle(wireColor, radius = 2.2.dp.toPx(), center = Offset(size.width, top))
    }
}
