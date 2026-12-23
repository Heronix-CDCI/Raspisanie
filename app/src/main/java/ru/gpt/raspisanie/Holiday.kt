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
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import kotlin.math.pow
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.atan2
import kotlin.math.floor
import kotlin.math.sqrt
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

private val bulbPalette = listOf(
    Color(0xFFE8484F), Color(0xFF4A86F0), Color(0xFFF6CB45), Color(0xFFF277B0), Color(0xFF4CC36B), Color(0xFF35C7C9),
)
// порядок цветов: соседние никогда не совпадают, в том числе на стыках перестановок
private val perms = listOf(intArrayOf(0, 3, 1, 4, 2, 5), intArrayOf(2, 5, 0, 3, 1, 4), intArrayOf(1, 4, 2, 5, 0, 3))
private fun colorOf(i: Int) = bulbPalette[perms[(i / 6) % 3][i % 6]]

private fun jitter(k: Int, salt: Int): Float {
    val v = sin((k * 12.9898 + salt * 78.233)) * 43758.5453
    return (v - floor(v)).toFloat()
}

/** Плоская лампочка-капля: цветная колба, белый цоколь, маленький блик. Рисуется от точки подвеса и поворачивается. */
private fun DrawScope.flatBulb(ax: Float, ay: Float, tilt: Float, c: Color) {
    val u = 1.dp.toPx()
    withTransform({ rotate(tilt * 180f / PI.toFloat(), Offset(ax, ay)) }) {
        val body = Path().apply {
            moveTo(ax - 2.3f * u, ay + 3.2f * u)
            cubicTo(ax - 6.6f * u, ay + 5.5f * u, ax - 5.6f * u, ay + 13.8f * u, ax, ay + 14.2f * u)
            cubicTo(ax + 5.6f * u, ay + 13.8f * u, ax + 6.6f * u, ay + 5.5f * u, ax + 2.3f * u, ay + 3.2f * u)
            close()
        }
        drawPath(body, c)
        drawRoundRect(Color(0xFFF2F4F7), topLeft = Offset(ax - 2.6f * u, ay - 0.4f * u), size = Size(5.2f * u, 4.2f * u), cornerRadius = CornerRadius(1f * u))
        drawRoundRect(Color(0xFFA9B2BE), topLeft = Offset(ax - 2.6f * u, ay - 0.4f * u), size = Size(5.2f * u, 4.2f * u), cornerRadius = CornerRadius(1f * u), style = Stroke(width = 0.6f * u))
        drawLine(Color(0xFFA9B2BE), Offset(ax - 2.6f * u, ay + 1.7f * u), Offset(ax + 2.6f * u, ay + 1.7f * u), strokeWidth = 0.6f * u)
        drawOval(Color.White.copy(alpha = 0.9f), topLeft = Offset(ax - 3.8f * u, ay + 6.2f * u), size = Size(1.9f * u, 3.4f * u))
    }
}

/**
 * Гирлянда под лентой недели в плоском мультяшном стиле: тонкий провод с мягкими провисами,
 * между лампочками петельки-завитки. Лампочки-капли разных цветов (соседние не совпадают) наклонены по-разному,
 * часть смотрит вверх. На узком экране 2 провиса, на широком до 5, размер лампочек не меняется.
 */
@Composable
fun Garland(modifier: Modifier) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val wire = if (dark) Color(0xFFF4F6F8) else Color(0xFF55657A)
    val pin = if (dark) Color(0xFF9AA5B1) else Color(0xFF7D8A99)
    Canvas(modifier.fillMaxWidth().height(52.dp)) {
        val u = 1.dp.toPx()
        val n = when { size.width / u < 430f -> 2; size.width / u < 560f -> 3; size.width / u < 760f -> 4; else -> 5 }
        val x0 = 22f * u
        val x1 = size.width - 22f * u
        val seg = (x1 - x0) / n
        val top = 6f * u
        val depths = floatArrayOf(21f, 17f, 22f, 18f, 20f)
        fun wy(x: Float): Float {
            val k = Math.min(n - 1, Math.max(0, ((x - x0) / seg).toInt()))
            val q = ((x - x0) / seg - k).coerceIn(0f, 1f)
            return top + depths[k] * u * 4f * q * (1f - q)
        }
        fun slope(x: Float) = atan2(wy(x + 1.5f * u) - wy(x - 1.5f * u), 3f * u)

        val nb = Math.max(3, Math.round(seg / (26f * u)))
        val slots = 2 * nb - 1
        val curls = ArrayList<Pair<Float, Float>>()
        val bulbsAt = ArrayList<Float>()
        for (k in 0 until n) for (i in 0 until slots) {
            val cx = x0 + seg * (k + (i + 1f) / (2 * nb))
            if (i % 2 == 0) bulbsAt += cx else curls += cx to Math.min(9.5f * u, seg / (2 * nb) * 0.85f)
        }

        val pts = ArrayList<Offset>()
        var x = x0
        var ci = 0
        pts += Offset(x, wy(x))
        while (x < x1) {
            if (ci < curls.size && x >= curls[ci].first - curls[ci].second / 2f - 0.01f) {
                val (cx, wd) = curls[ci]; ci++
                val ang = slope(cx)
                val a = wd / (2f * PI.toFloat())
                val b = a * 1.7f
                val ca = cos(ang); val sa = sin(ang); val py = wy(cx)
                for (st in 1..28) {
                    val ph = 2f * PI.toFloat() * st / 28f
                    val lx = a * ph - b * sin(ph) - wd / 2f
                    val ly = -b * (1f - cos(ph))
                    pts += Offset(cx + lx * ca - ly * sa, py + lx * sa + ly * ca)
                }
                x = cx + wd / 2f
            } else {
                x = Math.min(x1, x + 2f * u)
                pts += Offset(x, wy(x))
            }
        }
        val path = Path().apply { moveTo(pts[0].x, pts[0].y); for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y) }
        drawPath(path, wire, style = Stroke(width = 1.6f * u, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))

        // точки крепления и колечки на концах
        for (k in 0..n) drawCircle(pin, radius = 2.2f * u, center = Offset(x0 + seg * k, top))
        drawCircle(wire, radius = 3.4f * u, center = Offset(x0 - 3f * u, top + 2f * u), style = Stroke(width = 1.4f * u))
        drawCircle(wire, radius = 3.4f * u, center = Offset(x1 + 3f * u, top + 2f * u), style = Stroke(width = 1.4f * u))

        bulbsAt.forEachIndexed { i, bx ->
            val by = wy(bx)
            val sl = slope(bx)
            val tilt = -sl * 0.35f + (if (i % 2 == 0) 1f else -1f) * (0.18f + 0.3f * jitter(i, 5))
            flatBulb(bx, by, tilt, colorOf(i))
        }
    }
}
