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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

// kind: 0 точка, 1 снежинка-кристалл, 2 звёздочка-искра
private class Flake(val kind: Int, val x: Float, val y: Float, val radius: Float, val alpha: Float, val cycles: Int,
                    val sway: Int, val phase: Float, val amp: Float, val spin: Int)

/**
 * Снег, снежинки-кристаллы, мерцающие звёздочки и небольшой сугроб внизу.
 * Положение считается по одному таймеру прямо при рисовании: перекомпоновки нет, телефон почти не нагружается.
 * Все периоды целые, и анимация зациклена без скачка.
 */
@Composable
fun SnowLayer(modifier: Modifier, dark: Boolean) {
    val transition = rememberInfiniteTransition(label = "snow")
    val t by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(48000, easing = LinearEasing)), label = "t")
    val flakes = remember {
        val r = java.util.Random(11)
        List(46) { i ->
            val kind = when { i < 26 -> 0; i < 36 -> 1; else -> 2 }
            when (kind) {
                0 -> Flake(0, r.nextFloat(), r.nextFloat(), 1.1f + r.nextFloat() * 1.8f, 0.20f + r.nextFloat() * 0.25f,
                    3 + r.nextInt(5), 1 + r.nextInt(3), r.nextFloat(), 0.008f + r.nextFloat() * 0.02f, 0)
                1 -> Flake(1, r.nextFloat(), r.nextFloat(), 3.2f + r.nextFloat() * 2.6f, 0.35f + r.nextFloat() * 0.25f,
                    2 + r.nextInt(3), 1 + r.nextInt(2), r.nextFloat(), 0.01f + r.nextFloat() * 0.02f, 1 + r.nextInt(3))
                else -> Flake(2, r.nextFloat(), r.nextFloat() * 0.9f, 3.5f + r.nextFloat() * 3f, 0.5f,
                    0, 0, r.nextFloat(), 0f, 2 + r.nextInt(4))
            }
        }
    }
    val color = if (dark) Color.White else Color(0xFF7F9CC4)
    val starColor = if (dark) Color(0xFFFFE9A8) else Color(0xFFE0A93B)
    Canvas(modifier) {
        val time = t
        val h = size.height + 16f
        val px = density
        flakes.forEach { f ->
            when (f.kind) {
                0 -> {
                    val y = ((f.y + time * f.cycles) % 1f) * h - 8f
                    val x = (f.x + sin(2.0 * PI * (time * f.sway + f.phase)).toFloat() * f.amp) * size.width
                    drawCircle(color.copy(alpha = f.alpha), radius = f.radius * px, center = Offset(x, y))
                }
                1 -> {
                    val y = ((f.y + time * f.cycles) % 1f) * h - 8f
                    val x = (f.x + sin(2.0 * PI * (time * f.sway + f.phase)).toFloat() * f.amp) * size.width
                    val rot = 2.0 * PI * (time * f.spin + f.phase)
                    val r = f.radius * px
                    for (k in 0 until 3) {
                        val a = rot + k * PI / 3
                        val dx = (cos(a) * r).toFloat(); val dy = (sin(a) * r).toFloat()
                        drawLine(color.copy(alpha = f.alpha), Offset(x - dx, y - dy), Offset(x + dx, y + dy), strokeWidth = 1.1f * px, cap = StrokeCap.Round)
                    }
                    drawCircle(color.copy(alpha = f.alpha), radius = 0.9f * px, center = Offset(x, y))
                }
                else -> {
                    val x = f.x * size.width
                    val y = f.y * size.height
                    val twinkle = (0.5f + 0.5f * sin(2.0 * PI * (time * f.spin + f.phase)).toFloat())
                    val a = 0.12f + 0.6f * twinkle * twinkle
                    val r = f.radius * px * (0.6f + 0.4f * twinkle)
                    val c = starColor.copy(alpha = a)
                    drawLine(c, Offset(x - r, y), Offset(x + r, y), strokeWidth = 1.2f * px, cap = StrokeCap.Round)
                    drawLine(c, Offset(x, y - r), Offset(x, y + r), strokeWidth = 1.2f * px, cap = StrokeCap.Round)
                    drawCircle(c, radius = 1.2f * px, center = Offset(x, y))
                }
            }
        }
        // сугроб внизу
        val base = size.height
        val hump = 14.dp.toPx()
        val drift = Path().apply {
            moveTo(0f, base)
            lineTo(0f, base - hump * 0.5f)
            val n = 5
            val w = size.width / n
            for (i in 0 until n) {
                quadraticTo(w * i + w * 0.5f, base - hump * (if (i % 2 == 0) 1.5f else 0.8f), w * (i + 1), base - hump * 0.5f)
            }
            lineTo(size.width, base)
            close()
        }
        drawPath(drift, if (dark) Color.White.copy(alpha = 0.10f) else Color(0xFFBFD3EE).copy(alpha = 0.35f))
    }
}

private val palette = listOf(
    Color(0xFFFF4D5E), Color(0xFFFF9A3D), Color(0xFFFFD84D), Color(0xFF4DDB78),
    Color(0xFF3FD3E0), Color(0xFF4D8DFF), Color(0xFFB065FF), Color(0xFFFF6FB5),
)
private val wireColor = Color(0xFF4F8A5E)
private val socketColor = Color(0xFF2F4A38)
private val lengths = floatArrayOf(24f, 10f, 31f, 17f, 28f, 8f, 33f, 19f, 26f, 12f, 30f, 21f, 34f, 14f, 27f, 9f)
private val sways = floatArrayOf(-5f, 4f, -3f, 6f, -6f, 3f, -4f, 5f, -2f, 6f, -5f, 3f, -6f, 4f, -3f, 5f)

private fun bulbColor(i: Int, t: Float): Color {
    val n = palette.size
    val start = ((i * 0.618034f) % 1f) * n
    val speed = 1 + (i % 2)
    var pos = (start + t * n * speed) % n
    if (pos < 0) pos += n
    val a = floor(pos).toInt() % n
    val k = pos - floor(pos)
    return lerp(palette[a], palette[(a + 1) % n], k)
}

/**
 * Гирлянда-шторка под лентой недели: от провода свисают нити разной длины, на концах лампочки.
 * Цвета у каждой лампочки свои и плавно переливаются по кругу, фазы разнесены, так что одного цвета сразу
 * у многих лампочек не бывает. Яркость тихо мерцает вразнобой.
 */
@Composable
fun Garland(modifier: Modifier) {
    val transition = rememberInfiniteTransition(label = "garland")
    val t by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(16000, easing = LinearEasing), RepeatMode.Restart), label = "t")
    Canvas(modifier.fillMaxWidth().height(58.dp)) {
        val time = t
        val count = 16
        val top = 3.dp.toPx()
        val sag = 5.dp.toPx()
        val w = size.width
        fun wireY(u: Float) = top + 2 * sag * u * (1 - u)

        val wire = Path().apply {
            moveTo(0f, top)
            quadraticTo(w / 2, top + sag * 2, w, top)
        }
        drawPath(wire, wireColor, style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round))

        for (i in 0 until count) {
            val u = (i + 0.5f) / count
            val x = w * u
            val y = wireY(u)
            val len = lengths[i % lengths.size].dp.toPx()
            val sx = x + sways[i % sways.size].dp.toPx()
            val ey = y + len
            val strand = Path().apply {
                moveTo(x, y)
                cubicTo(x, y + len * 0.55f, sx, y + len * 0.25f, sx, ey)
            }
            drawPath(strand, wireColor, style = Stroke(width = 1.1.dp.toPx(), cap = StrokeCap.Round))
            val c = bulbColor(i, time)
            val twinkle = 0.78f + 0.22f * sin(2.0 * PI * ((2 + i % 3) * time + i * 0.37)).toFloat()
            val socketLen = 4.dp.toPx()
            val cy = ey + socketLen + 4.4.dp.toPx()
            drawLine(socketColor, Offset(sx, ey), Offset(sx, ey + socketLen), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Butt)
            drawCircle(c.copy(alpha = 0.16f * twinkle), radius = 11.dp.toPx(), center = Offset(sx, cy))
            drawCircle(c.copy(alpha = 0.22f * twinkle), radius = 7.5.dp.toPx(), center = Offset(sx, cy))
            drawCircle(c.copy(alpha = 0.55f + 0.45f * twinkle), radius = 4.4.dp.toPx(), center = Offset(sx, cy))
            drawCircle(Color.White.copy(alpha = 0.5f * twinkle), radius = 1.2.dp.toPx(), center = Offset(sx - 1.3.dp.toPx(), cy - 1.5.dp.toPx()))
            drawCircle(wireColor, radius = 1.6.dp.toPx(), center = Offset(x, y))
        }
        drawCircle(wireColor, radius = 2.dp.toPx(), center = Offset(0f, top))
        drawCircle(wireColor, radius = 2.dp.toPx(), center = Offset(w, top))
    }
}
