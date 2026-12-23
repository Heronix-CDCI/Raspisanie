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

private val palette = listOf(
    Color(0xFFFF4D5E), Color(0xFFFFD84D), Color(0xFF4DDB78),
    Color(0xFF4D8DFF), Color(0xFFFF9A3D), Color(0xFFB065FF), Color(0xFF3FD3E0), Color(0xFFFF6FB5),
)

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

private fun jitter(k: Int, salt: Int): Float {
    val v = sin((k * 12.9898 + salt * 78.233)) * 43758.5453
    return (v - floor(v)).toFloat()
}

/** Еловая лапа: ветка, хвоя в два слоя, шишки-ягоды и шарик. Тянется от основания к кончику, на кончике висит гирлянда. */
private fun DrawScope.fir(bx: Float, by: Float, tx: Float, ty: Float, seed: Int) {
    val u = 1.dp.toPx()
    val theta = atan2(ty - by, tx - bx)
    val steps = 30
    drawLine(Color(0xFF5B3A29), Offset(bx, by), Offset(tx, ty), strokeWidth = 2.4f * u, cap = StrokeCap.Round)
    for (layer in 0..1) {
        for (k in 0..steps) {
            val f = k / steps.toFloat()
            val px = bx + (tx - bx) * f
            val py = by + (ty - by) * f
            for (side in intArrayOf(-1, 1)) {
                val j = jitter(k * 2 + layer, seed + side)
                val len = ((17f * (1f - f) + 6f) * (if (layer == 0) 1f else 0.68f) * (0.85f + 0.3f * j)) * u
                val ang = theta + side * ((if (layer == 0) 0.95f else 0.7f) - 0.3f * f + 0.15f * (j - 0.5f))
                val color = if (layer == 0) Color(0xFF1B5E3B) else Color(0xFF3C9B62)
                drawLine(color, Offset(px, py), Offset(px + cos(ang).toFloat() * len, py + sin(ang).toFloat() * len),
                    strokeWidth = 1.7f * u, cap = StrokeCap.Round)
            }
        }
    }
    // кончик: несколько иголок вперёд
    for (side in -2..2) {
        val ang = theta + side * 0.18f
        drawLine(Color(0xFF2E7D4F), Offset(tx, ty), Offset(tx + cos(ang).toFloat() * 7 * u, ty + sin(ang).toFloat() * 7 * u),
            strokeWidth = 1.6f * u, cap = StrokeCap.Round)
    }
    // снег на ветке
    for (k in 3..steps step 4) {
        val f = k / steps.toFloat()
        val px = bx + (tx - bx) * f
        val py = by + (ty - by) * f
        drawCircle(Color.White.copy(alpha = 0.85f), radius = (1.3f + jitter(k, seed) * 0.8f) * u, center = Offset(px, py - (5f * (1f - f) + 2f) * u))
    }
    // ягоды и шарик
    val spots = listOf(0.34f to Color(0xFFE53935), 0.5f to Color(0xFFFFC107), 0.66f to Color(0xFFE53935))
    for ((i, sp) in spots.withIndex()) {
        val f = sp.first
        val px = bx + (tx - bx) * f
        val py = by + (ty - by) * f + (if (i == 1) 6f else 3f) * u
        val r = (if (i == 1) 3.4f else 2.5f) * u
        drawCircle(sp.second, radius = r, center = Offset(px, py))
        drawCircle(Color.White.copy(alpha = 0.7f), radius = r * 0.28f, center = Offset(px - r * 0.35f, py - r * 0.35f))
    }
}

/** Лампочка в форме груши: патрон, стеклянная колба, блик. Рисуется от точки подвеса, поворачивается. */
private fun DrawScope.bulb(ax: Float, ay: Float, tilt: Float, c: Color, glow: Float) {
    val u = 1.dp.toPx()
    withTransform({ rotate(tilt * 180f / PI.toFloat(), Offset(ax, ay)) }) {
        drawCircle(c.copy(alpha = 0.18f * glow), radius = 11f * u, center = Offset(ax, ay + 9f * u))
        drawRoundRect(Color(0xFFC3C8CF), topLeft = Offset(ax - 2.2f * u, ay), size = androidx.compose.ui.geometry.Size(4.4f * u, 3.6f * u),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(1f * u))
        drawLine(Color(0xFF8C939C), Offset(ax - 2.2f * u, ay + 1.6f * u), Offset(ax + 2.2f * u, ay + 1.6f * u), strokeWidth = 0.7f * u)
        val body = Path().apply {
            moveTo(ax - 2.1f * u, ay + 3.4f * u)
            cubicTo(ax - 6.4f * u, ay + 5.5f * u, ax - 5.6f * u, ay + 13.5f * u, ax, ay + 14f * u)
            cubicTo(ax + 5.6f * u, ay + 13.5f * u, ax + 6.4f * u, ay + 5.5f * u, ax + 2.1f * u, ay + 3.4f * u)
            close()
        }
        drawPath(body, c.copy(alpha = 0.6f + 0.4f * glow))
        drawOval(Color.White.copy(alpha = 0.55f * glow), topLeft = Offset(ax - 3.4f * u, ay + 6f * u),
            size = androidx.compose.ui.geometry.Size(1.8f * u, 3.6f * u))
    }
}

/**
 * Гирлянда под лентой недели: волнистый белый провод, на нём лампочки в разные стороны.
 * Провод подвешен на двух еловых лапах по краям. Цвета лампочек переливаются, фазы разнесены, мерцают вразнобой.
 */
@Composable
fun Garland(modifier: Modifier) {
    val transition = rememberInfiniteTransition(label = "garland")
    val t by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(16000, easing = LinearEasing), RepeatMode.Restart), label = "t")
    val wire = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
    Canvas(modifier.fillMaxWidth().height(58.dp)) {
        val u = 1.dp.toPx()
        val time = t
        val w = size.width
        val branch = 74f * u
        val base = 26f * u
        val amp = 5f * u
        val ax0 = branch
        val ax1 = w - branch
        val cycles = Math.max(1, Math.round((ax1 - ax0) / (44f * u)))
        fun wy(x: Float) = base + amp * sin(2.0 * PI * cycles * (x - ax0) / (ax1 - ax0)).toFloat()

        fir(-4f * u, 14f * u, ax0, base, 1)
        fir(w + 4f * u, 14f * u, ax1, base, 2)

        val path = Path()
        var x = ax0
        path.moveTo(x, wy(x))
        while (x < ax1) { x = Math.min(ax1, x + 3f * u); path.lineTo(x, wy(x)) }
        drawPath(path, wire, style = Stroke(width = 1.5f * u, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))

        val count = cycles * 3
        for (i in 0 until count) {
            val f = (i + 0.5f) / count
            val bx = ax0 + (ax1 - ax0) * f
            val by = wy(bx)
            val slope = atan2(
                (wy(bx + 1f) - wy(bx - 1f)),
                2f,
            )
            val tilt = -slope * 0.7f + (if (i % 2 == 0) 0.38f else -0.38f) * (0.7f + 0.6f * jitter(i, 5))
            val c = bulbColor(i, time)
            val glow = 0.78f + 0.22f * sin(2.0 * PI * ((2 + i % 3) * time + i * 0.37)).toFloat()
            bulb(bx, by, tilt, c, glow)
        }
    }
}

private val tinselColors = listOf(Color(0xFFFFC94D), Color(0xFFE5394B), Color(0xFFE6EEF7), Color(0xFF3DBE7A))

/**
 * Мишура, лежащая на дате: пушистая витая лента с двумя провисами и свободным концом.
 * Ворсинки разной длины и направления, цвета перетекают золото, красный, серебро, зелёный; слегка поблёскивает.
 */
@Composable
fun Tinsel(modifier: Modifier) {
    val transition = rememberInfiniteTransition(label = "tinsel")
    val t by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(8000, easing = LinearEasing), RepeatMode.Restart), label = "t")
    Canvas(modifier) {
        val u = 1.dp.toPx()
        val w = size.width
        val time = t
        val pts = ArrayList<Offset>()
        fun quad(p0: Offset, c: Offset, p1: Offset, n: Int) {
            for (k in 0 until n) {
                val q = k / n.toFloat()
                pts += Offset((1 - q) * (1 - q) * p0.x + 2 * (1 - q) * q * c.x + q * q * p1.x,
                    (1 - q) * (1 - q) * p0.y + 2 * (1 - q) * q * c.y + q * q * p1.y)
            }
        }
        val y0 = 3f * u
        val mid = w * 0.5f
        val end = Offset(w - 14f * u, y0)
        quad(Offset(-6f * u, y0), Offset(w * 0.25f, y0 + 24f * u), Offset(mid, y0 + 4f * u), 110)
        quad(Offset(mid, y0 + 4f * u), Offset(w * 0.75f, y0 + 20f * u), end, 110)
        // свободный конец свисает волнистой петлёй
        for (k in 0 until 36) {
            val q = k / 36f
            pts += Offset(end.x + sin(q * 6.0).toFloat() * 3f * u + q * 4f * u, end.y + q * 34f * u)
        }
        // сердцевина
        val core = Path().apply { moveTo(pts[0].x, pts[0].y); for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y) }
        drawPath(core, Color(0xFF9A6B14).copy(alpha = 0.9f), style = Stroke(width = 3.2f * u, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        for (i in 1 until pts.size - 1) {
            val a = pts[i - 1]; val b = pts[i + 1]
            val tx = b.x - a.x; val ty = b.y - a.y
            val len = sqrt(tx * tx + ty * ty).coerceAtLeast(0.001f)
            val nx = -ty / len; val ny = tx / len
            val pos = i / 22f
            val ci = floor(pos).toInt()
            val col = lerp(tinselColors[ci % tinselColors.size], tinselColors[(ci + 1) % tinselColors.size], pos - floor(pos))
            for (side in intArrayOf(-1, 1)) {
                val j = jitter(i, side + 40)
                val rot = (j - 0.5f) * 1.3f
                val dx = (nx * cos(rot) - ny * sin(rot)).toFloat() * side
                val dy = (nx * sin(rot) + ny * cos(rot)).toFloat() * side
                val l = (3.5f + 4.2f * jitter(i, side + 90)) * u
                val shimmer = 0.78f + 0.22f * sin(2.0 * PI * ((1 + (i + side) % 3) * time + j)).toFloat()
                drawLine(col.copy(alpha = shimmer), Offset(a.x + tx / 2, a.y + ty / 2),
                    Offset(a.x + tx / 2 + dx * l, a.y + ty / 2 + dy * l), strokeWidth = 1.2f * u, cap = StrokeCap.Round)
            }
        }
        // блёстки
        for (k in 0 until 7) {
            val q = pts[(k * 29 + 11) % pts.size]
            val tw = (sin(2.0 * PI * ((1 + k % 3) * time + k * 0.29)).toFloat()).coerceAtLeast(0f)
            val r = (2f + 2.6f * tw) * u
            val c = Color.White.copy(alpha = 0.75f * tw)
            drawLine(c, Offset(q.x - r, q.y), Offset(q.x + r, q.y), strokeWidth = 1f * u, cap = StrokeCap.Round)
            drawLine(c, Offset(q.x, q.y - r), Offset(q.x, q.y + r), strokeWidth = 1f * u, cap = StrokeCap.Round)
        }
    }
}
