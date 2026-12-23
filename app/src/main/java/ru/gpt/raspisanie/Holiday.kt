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

/** Лампочка в форме груши: патрон, стеклянная колба, блик. Рисуется от точки подвеса, поворачивается. */
private fun DrawScope.bulb(ax: Float, ay: Float, tilt: Float, c: Color, glow: Float) {
    val u = 1.3.dp.toPx()
    withTransform({ rotate(tilt * 180f / PI.toFloat(), Offset(ax, ay)) }) {
        drawCircle(c.copy(alpha = 0.13f * glow), radius = 8.5f * u, center = Offset(ax, ay + 9f * u))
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
 * Гирлянда под лентой недели: четыре провиса между булавками. Внутри каждого провиса провод красиво волнится,
 * на нём лампочки, висящие под наклоном. Начало и конец гирлянды видны (не у самого края экрана).
 * Цвета лампочек переливаются, фазы разнесены, мерцают вразнобой.
 */
@Composable
fun Garland(modifier: Modifier) {
    val transition = rememberInfiniteTransition(label = "garland")
    val t by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(16000, easing = LinearEasing), RepeatMode.Restart), label = "t")
    val wire = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.95f)
    Canvas(modifier.fillMaxWidth().height(48.dp)) {
        val u = 1.dp.toPx()
        val time = t
        val inset = 26f * u
        val x0 = inset
        val x1 = size.width - inset
        val n = 4
        val seg = (x1 - x0) / n
        val top = 6f * u
        val deep = 13f * u
        val ripple = 3.6f * u
        fun wy(x: Float): Float {
            val k = Math.min(n - 1, Math.max(0, ((x - x0) / seg).toInt()))
            val q = (x - x0 - k * seg) / seg
            return top + deep * 4f * q * (1f - q) + ripple * sin(4.0 * PI * q).toFloat() * sin(PI * q).toFloat()
        }
        val path = Path()
        var x = x0
        path.moveTo(x, wy(x))
        while (x < x1) { x = Math.min(x1, x + 2.5f * u); path.lineTo(x, wy(x)) }
        drawPath(path, wire, style = Stroke(width = 1.7f * u, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))

        // булавки в начале, конце и между провисами
        for (k in 0..n) {
            val px = x0 + seg * k
            val py = top
            drawCircle(Color(0xFF8C939C), radius = 3.2f * u, center = Offset(px, py))
            drawCircle(Color(0xFFE3E7EC), radius = 2.2f * u, center = Offset(px, py))
            drawCircle(Color(0xFF8C939C), radius = 0.8f * u, center = Offset(px, py))
        }
        // колечки на концах провода
        drawCircle(wire, radius = 4.4f * u, center = Offset(x0 - 6f * u, top + 1f * u), style = Stroke(width = 1.4f * u))
        drawCircle(wire, radius = 4.4f * u, center = Offset(x1 + 6f * u, top + 1f * u), style = Stroke(width = 1.4f * u))

        val per = 5
        for (k in 0 until n) {
            for (j in 0 until per) {
                val i = k * per + j
                val bx = x0 + seg * (k + (j + 0.5f) / per)
                val by = wy(bx)
                val slope = atan2(wy(bx + 1.5f * u) - wy(bx - 1.5f * u), 3f * u)
                val tilt = -slope * 0.5f + (if (i % 2 == 0) 0.4f else -0.4f) * (0.75f + 0.5f * jitter(i, 5))
                val c = bulbColor(i, time)
                val glow = 0.8f + 0.2f * sin(2.0 * PI * ((2 + i % 3) * time + i * 0.37)).toFloat()
                bulb(bx, by, tilt, c, glow)
            }
        }
    }
}

private fun smooth(q: Float) = q * q * (3f - 2f * q)

/** Линия мишуры: провисы между опорными точками и свисающий хвост за краем даты. */
private fun tinselLines(w: Float, u: Float): Pair<List<Offset>, List<Offset>> {
    val anchors = listOf(
        Offset(-14f * u, 2f * u), Offset(w * 0.15f, 11f * u), Offset(w * 0.38f, 2f * u),
        Offset(w * 0.58f, 11f * u), Offset(w * 0.80f, 3f * u), Offset(w + 6f * u, 7f * u),
    )
    val main = ArrayList<Offset>()
    for (k in 0 until anchors.size - 1) {
        val a = anchors[k]; val b = anchors[k + 1]
        val n = Math.max(4, ((b.x - a.x) / (1.0f * u)).toInt())
        for (i in 0 until n) {
            val q = i / n.toFloat()
            main += Offset(a.x + (b.x - a.x) * q, a.y + (b.y - a.y) * smooth(q))
        }
    }
    val tail = ArrayList<Offset>()
    val start = anchors.last()
    val n = 46
    for (i in 0 until n) {
        val q = i / n.toFloat()
        tail += Offset(start.x + sin(q * 9.0).toFloat() * 3.5f * u * q + q * 6f * u, start.y + q * 42f * u)
    }
    return main to tail
}

/**
 * Пышная зелёная мишура, лежащая на дате: ширина ровно по тексту даты, провисает на нём,
 * конец свисает за стрелкой. Ворс в три слоя, серебристые и золотые крапинки, мерцающие звёздочки.
 * Ворс рисуется один раз (кэшируется), по нему отдельно мерцают звёздочки.
 */
@Composable
fun Tinsel(modifier: Modifier) {
    val transition = rememberInfiniteTransition(label = "tinsel")
    val t by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(8000, easing = LinearEasing), RepeatMode.Restart), label = "t")
    androidx.compose.foundation.layout.Box(modifier) {
        Canvas(Modifier.matchParentSize()) {
            val u = 1.dp.toPx()
            val (main, tail) = tinselLines(size.width, u)
            for (line in listOf(main, tail)) {
                val core = Path().apply { moveTo(line[0].x, line[0].y); for (i in 1 until line.size) lineTo(line[i].x, line[i].y) }
                drawPath(core, Color(0xFF0E4426), style = Stroke(width = 4.5f * u, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
                for (layer in 0..2) {
                    for (i in 1 until line.size - 1) {
                        val a = line[i - 1]; val b = line[i + 1]
                        val tx = b.x - a.x; val ty = b.y - a.y
                        val len = sqrt(tx * tx + ty * ty).coerceAtLeast(0.001f)
                        val nx = -ty / len; val ny = tx / len
                        val c = line[i]
                        for (side in intArrayOf(-1, 1)) {
                            val j = jitter(i * 3 + layer, side + 40 + layer * 7)
                            val rot = (j - 0.5f) * 1.7f
                            val dx = (nx * cos(rot) - ny * sin(rot)) * side
                            val dy = (nx * sin(rot) + ny * cos(rot)) * side
                            val l = when (layer) { 0 -> 5f + 3.5f * j; 1 -> 4f + 3.5f * j; else -> 3f + 3f * j } * u
                            var col = when (layer) { 0 -> Color(0xFF14663A); 1 -> Color(0xFF27A055); else -> Color(0xFF72DE9C) }
                            val r = jitter(i, side + 77 + layer)
                            if (layer == 2 && r > 0.93f) col = Color(0xFFFFD35A) else if (layer == 2 && r > 0.86f) col = Color(0xFFF1F8F4)
                            drawLine(col, Offset(c.x, c.y), Offset(c.x + dx * l, c.y + dy * l),
                                strokeWidth = (if (layer == 0) 1.6f else 1.3f) * u, cap = StrokeCap.Round)
                        }
                    }
                }
            }
        }
        Canvas(Modifier.matchParentSize()) {
            val u = 1.dp.toPx()
            val (main, tail) = tinselLines(size.width, u)
            val all = main + tail
            for (k in 0 until 12) {
                val q = all[(k * 37 + 13) % all.size]
                val tw = sin(2.0 * PI * ((1 + k % 3) * t + k * 0.23)).toFloat().coerceAtLeast(0f)
                val r = (2.5f + 3.5f * tw) * u
                val col = (if (k % 3 == 0) Color(0xFFFFE9A0) else Color.White).copy(alpha = 0.25f + 0.7f * tw)
                val ox = (jitter(k, 3) - 0.5f) * 8f * u
                val oy = (jitter(k, 4) - 0.5f) * 6f * u
                drawLine(col, Offset(q.x + ox - r, q.y + oy), Offset(q.x + ox + r, q.y + oy), strokeWidth = 1.2f * u, cap = StrokeCap.Round)
                drawLine(col, Offset(q.x + ox, q.y + oy - r), Offset(q.x + ox, q.y + oy + r), strokeWidth = 1.2f * u, cap = StrokeCap.Round)
                drawCircle(col, radius = 1.1f * u, center = Offset(q.x + ox, q.y + oy))
            }
        }
    }
}
