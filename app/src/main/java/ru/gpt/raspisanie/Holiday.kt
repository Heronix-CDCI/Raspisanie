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
        List(32) {
            Flake(r.nextFloat(), r.nextFloat(), 1.1f + r.nextFloat() * 1.8f, 0.20f + r.nextFloat() * 0.25f,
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

private val wireColor = Color(0xFF5E9A6B)

/**
 * Гирлянда под лентой недели: на каждый день (Пн-Сб) своё провисание с крупной свисающей лампочкой,
 * между ними на проводе мелкие огоньки. Цвета плавно переливаются, а вспышки у каждой лампочки в разное время.
 */
@Composable
fun Garland(modifier: Modifier) {
    val transition = rememberInfiniteTransition(label = "garland")
    val t by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(12000, easing = LinearEasing), RepeatMode.Restart), label = "t")
    val rnd = remember {
        val r = java.util.Random(7)
        List(18) { floatArrayOf(r.nextFloat(), 1f + r.nextInt(2), r.nextFloat(), 2f + r.nextInt(3)) }
    }
    Canvas(modifier.fillMaxWidth().height(42.dp)) {
        val days = 6
        val w = size.width / days
        val top = 3.dp.toPx()
        val sag = 11.dp.toPx()
        val time = t

        fun tone(i: Int): Pair<Color, Float> {
            val q = rnd[i]
            val mix = 0.5f + 0.5f * sin(2.0 * PI * (q[1] * time + q[0])).toFloat()
            val color = androidx.compose.ui.graphics.lerp(bulbs[i % 4], bulbs[(i + 1 + i / 4) % 4], mix)
            val flash = sin(2.0 * PI * (q[3] * time + q[2])).toFloat().coerceAtLeast(0f)
            val f = flash * flash * flash * flash
            return color to (0.62f + 0.38f * f)
        }

        for (d in 0 until days) {
            val x0 = w * d
            val x1 = w * (d + 1)
            val xm = (x0 + x1) / 2
            val wire = Path().apply {
                moveTo(x0, top)
                quadraticTo(xm, top + sag * 2, x1, top)
            }
            drawPath(wire, wireColor, style = Stroke(width = 1.3.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round))

            // мелкие огоньки на проводе
            for ((n, u) in listOf(0.22f, 0.78f).withIndex()) {
                val px = (1 - u) * (1 - u) * x0 + 2 * (1 - u) * u * xm + u * u * x1
                val py = (1 - u) * (1 - u) * top + 2 * (1 - u) * u * (top + sag * 2) + u * u * top
                val (c, a) = tone(d * 3 + 1 + n)
                drawCircle(c.copy(alpha = 0.18f * a), radius = 5.dp.toPx(), center = Offset(px, py + 2.dp.toPx()))
                drawCircle(c.copy(alpha = a), radius = 2.2.dp.toPx(), center = Offset(px, py + 2.dp.toPx()))
            }

            // крупная лампочка дня в самой нижней точке
            val (c, a) = tone(d * 3)
            val bx = xm
            val capY = top + sag
            val cy = capY + 10.dp.toPx()
            drawCircle(c.copy(alpha = 0.22f * a), radius = 13.dp.toPx(), center = Offset(bx, cy))
            drawCircle(c.copy(alpha = 0.16f * a), radius = 9.dp.toPx(), center = Offset(bx, cy))
            drawRoundRect(Color(0xFF8A8F98), topLeft = Offset(bx - 2.2.dp.toPx(), capY), size = androidx.compose.ui.geometry.Size(4.4.dp.toPx(), 4.dp.toPx()),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.dp.toPx()))
            drawOval(c.copy(alpha = 0.55f + 0.45f * a), topLeft = Offset(bx - 4.dp.toPx(), cy - 4.5.dp.toPx()),
                size = androidx.compose.ui.geometry.Size(8.dp.toPx(), 10.dp.toPx()))
            drawOval(Color.White.copy(alpha = 0.55f * a), topLeft = Offset(bx - 2.6.dp.toPx(), cy - 3.2.dp.toPx()),
                size = androidx.compose.ui.geometry.Size(2.2.dp.toPx(), 3.6.dp.toPx()))
            drawCircle(wireColor, radius = 2.dp.toPx(), center = Offset(x0, top))
        }
        drawCircle(wireColor, radius = 2.dp.toPx(), center = Offset(size.width, top))
    }
}
