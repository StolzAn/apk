package com.mycinema

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/**
 * Новогодние темы. Нужная тема выбирается кнопкой «Тема» в приложении.
 * Ненужные темы можно удалить: достаточно убрать пункт из enum и его функцию Background.
 */
enum class NyTheme(val title: String, val glyph: String) {
    CLASSIC("Классика", "★"),
    AURORA("Северное сияние", "✦"),
    SNOWFALL("Снегопад", "❄"),
    COZY("Уютный вечер", "✿"),
    FIREWORKS("Салют", "✹")
}

private val NyGold = Color(0xFFE0AE68)
private val NySnow = Color(0xFFF3F7FA)
private val NySnowShadow = Color(0xFFD5E2EC)

// ---------------------------------------------------------------------------------------------
// Общие вещи
// ---------------------------------------------------------------------------------------------

/** Таймер анимации в секундах. Ограничен по FPS, чтобы не грузить слабые ТВ. Читать только в draw. */
@Composable
internal fun rememberAnimTime(maxFps: Int = 30): State<Float> {
    val time = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        val minStep = 1f / maxFps
        while (true) {
            withFrameNanos { now ->
                val s = (now - start) / 1_000_000_000f
                if (s - time.floatValue >= minStep) time.floatValue = s
            }
        }
    }
    return time
}

private class Flake(val x: Float, val y0: Float, val size: Float, val speed: Float, val sway: Float, val phase: Float)

private fun makeFlakes(n: Int, seed: Int, sizeMin: Float, sizeMax: Float, speedMin: Float, speedMax: Float): List<Flake> {
    val r = Random(seed)
    return List(n) {
        Flake(
            x = r.nextFloat(),
            y0 = r.nextFloat(),
            size = sizeMin + r.nextFloat() * (sizeMax - sizeMin),
            speed = speedMin + r.nextFloat() * (speedMax - speedMin),
            sway = 8f + r.nextFloat() * 26f,
            phase = r.nextFloat() * 6.28f
        )
    }
}

private fun DrawScope.drawFlakes(flakes: List<Flake>, t: Float, color: Color) {
    val w = size.width
    val h = size.height
    val pad = 12.dp.toPx()
    for (f in flakes) {
        val prog = (f.y0 + t * f.speed) % 1f
        val y = prog * (h + pad * 2) - pad
        val x = f.x * w + sin(t * 0.8f + f.phase) * f.sway.dp.toPx()
        drawCircle(color, f.size.dp.toPx(), Offset(x, y))
    }
}

private class Star(val x: Float, val y: Float, val r: Float, val phase: Float, val rate: Float)

private fun makeStars(n: Int, seed: Int, yMax: Float): List<Star> {
    val r = Random(seed)
    return List(n) {
        Star(r.nextFloat(), r.nextFloat() * yMax, 0.6f + r.nextFloat() * 1.3f, r.nextFloat() * 6.28f, 0.8f + r.nextFloat() * 2.2f)
    }
}

private fun DrawScope.drawStars(stars: List<Star>, t: Float, maxAlpha: Float = 0.9f) {
    val w = size.width
    val h = size.height
    for (s in stars) {
        val a = (0.2f + 0.8f * (0.5f + 0.5f * sin(t * s.rate + s.phase))) * maxAlpha
        drawCircle(Color.White.copy(alpha = a), s.r.dp.toPx(), Offset(s.x * w, s.y * h))
    }
}

private fun DrawScope.drawHills(back: Color, front: Color) {
    val w = size.width
    val h = size.height
    val base = h - 18.dp.toPx()
    val p1 = Path().apply {
        moveTo(0f, base + 8.dp.toPx())
        quadraticTo(w * 0.20f, base - 10.dp.toPx(), w * 0.42f, base + 4.dp.toPx())
        quadraticTo(w * 0.68f, base + 16.dp.toPx(), w * 0.88f, base - 4.dp.toPx())
        quadraticTo(w * 0.95f, base - 10.dp.toPx(), w, base + 2.dp.toPx())
        lineTo(w, h)
        lineTo(0f, h)
        close()
    }
    drawPath(p1, back)
    val p2 = Path().apply {
        moveTo(0f, base + 14.dp.toPx())
        quadraticTo(w * 0.28f, base + 24.dp.toPx(), w * 0.52f, base + 8.dp.toPx())
        quadraticTo(w * 0.78f, base - 6.dp.toPx(), w, base + 12.dp.toPx())
        lineTo(w, h)
        lineTo(0f, h)
        close()
    }
    drawPath(p2, front)
}

// ---------------------------------------------------------------------------------------------
// Точки входа
// ---------------------------------------------------------------------------------------------

/** Фон всего экрана. Для CLASSIC ничего не рисует (классика рисуется в MainActivity). */
@Composable
internal fun NyBackground(theme: NyTheme, modifier: Modifier = Modifier) {
    when (theme) {
        NyTheme.AURORA -> AuroraBackground(modifier)
        NyTheme.SNOWFALL -> SnowfallBackground(modifier)
        NyTheme.COZY -> CozyBackground(modifier)
        NyTheme.FIREWORKS -> FireworksBackground(modifier)
        NyTheme.CLASSIC -> Unit
    }
}

/** Верхняя полоска: гирлянда (уютный вечер) или обратный отсчёт (салют). */
@Composable
internal fun NyTopBar(theme: NyTheme) {
    when (theme) {
        NyTheme.COZY -> {
            CozyGarland()
            Spacer(Modifier.height(4.dp))
        }
        NyTheme.FIREWORKS -> {
            val text = remember { newYearCountdownText() }
            Text(
                text,
                color = NyGold,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
            )
        }
        else -> Unit
    }
}

/** Небольшое статичное украшение верхнего края карточки (без анимации, чтобы не грузить сетку). */
@Composable
internal fun NyCardDecor(theme: NyTheme, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        when (theme) {
            NyTheme.AURORA -> drawRect(
                Brush.horizontalGradient(listOf(Color(0xFF2EE6A6), Color(0xFF38B6FF), Color(0xFFB36BFF))),
                size = Size(w, 3.dp.toPx()),
                alpha = 0.85f
            )
            NyTheme.SNOWFALL -> {
                val cap = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(w, 0f)
                    lineTo(w, h * 0.55f)
                    quadraticTo(w * 0.82f, h * 0.95f, w * 0.62f, h * 0.50f)
                    quadraticTo(w * 0.42f, h * 0.15f, w * 0.22f, h * 0.68f)
                    quadraticTo(w * 0.10f, h * 0.92f, 0f, h * 0.48f)
                    close()
                }
                drawPath(cap, NySnow.copy(alpha = 0.92f))
            }
            NyTheme.COZY -> {
                drawRect(
                    Brush.verticalGradient(listOf(Color(0xFFFFB45A).copy(alpha = 0.35f), Color.Transparent)),
                    size = Size(w, h)
                )
                drawRect(
                    Brush.horizontalGradient(listOf(Color.Transparent, NyGold, Color.Transparent)),
                    size = Size(w, 2.dp.toPx())
                )
            }
            NyTheme.FIREWORKS -> drawRect(
                Brush.horizontalGradient(listOf(Color(0xFFFF5C7A), Color(0xFFFFD166), Color(0xFF60A5FA))),
                size = Size(w, 3.dp.toPx()),
                alpha = 0.85f
            )
            NyTheme.CLASSIC -> Unit
        }
    }
}

// ---------------------------------------------------------------------------------------------
// 1. Северное сияние
// ---------------------------------------------------------------------------------------------

@Composable
private fun AuroraBackground(modifier: Modifier) {
    val time = rememberAnimTime()
    val stars = remember { makeStars(70, 11, 0.55f) }
    val flakes = remember { makeFlakes(30, 5, 1.0f, 2.2f, 0.025f, 0.06f) }
    Canvas(modifier = modifier) {
        val t = time.value
        drawRect(Brush.verticalGradient(listOf(Color(0xFF040F1F), Color(0xFF0A1D2E), Color(0xFF10090C))))
        drawStars(stars, t)
        drawAurora(t)
        drawShootingStar(t)
        drawHills(NySnowShadow.copy(alpha = 0.55f), NySnow.copy(alpha = 0.9f))
        drawFlakes(flakes, t, NySnow.copy(alpha = 0.55f))
    }
}

private fun DrawScope.drawAurora(t: Float) {
    val w = size.width
    val h = size.height
    val bands = listOf(
        Triple(0.20f, Color(0xFF2EE6A6), 0.0f),
        Triple(0.30f, Color(0xFF38B6FF), 1.9f),
        Triple(0.25f, Color(0xFFB36BFF), 3.4f)
    )
    val steps = 32
    val ys = FloatArray(steps + 1)
    for ((idx, b) in bands.withIndex()) {
        val baseY = h * b.first
        val amp = h * (0.045f + 0.012f * idx)
        val curtain = h * 0.20f
        for (i in 0..steps) {
            val fx = i / steps.toFloat()
            ys[i] = baseY +
                sin(fx * 5.2f + t * (0.30f + 0.08f * idx) + b.third) * amp +
                sin(fx * 11f - t * 0.55f + b.third) * amp * 0.35f
        }
        val path = Path().apply {
            moveTo(0f, ys[0] - curtain)
            for (i in 1..steps) lineTo(w * i / steps, ys[i] - curtain)
            for (i in steps downTo 0) lineTo(w * i / steps, ys[i])
            close()
        }
        val pulse = 0.30f + 0.10f * sin(t * 0.7f + b.third)
        drawPath(
            path,
            Brush.verticalGradient(
                listOf(b.second.copy(alpha = 0f), b.second.copy(alpha = pulse)),
                startY = baseY - curtain - amp,
                endY = baseY + amp
            )
        )
    }
}

private fun DrawScope.drawShootingStar(t: Float) {
    val p = (t % 11f) / 1.2f
    if (p in 0f..1f) {
        val head = Offset(size.width * (0.85f - 0.35f * p), size.height * (0.06f + 0.22f * p))
        val tail = Offset(head.x + 70.dp.toPx(), head.y - 30.dp.toPx())
        drawLine(Color.White.copy(alpha = (1f - p) * 0.9f), tail, head, 2.dp.toPx())
        drawCircle(Color.White.copy(alpha = 1f - p), 2.5.dp.toPx(), head)
    }
}

// ---------------------------------------------------------------------------------------------
// 2. Снегопад (три слоя снега, ёлки с мигающими огоньками)
// ---------------------------------------------------------------------------------------------

private class Pine(val x: Float, val hDp: Float, val phase: Float)

private fun makePines(n: Int, seed: Int): List<Pine> {
    val r = Random(seed)
    return List(n) { i -> Pine((i + 0.2f + r.nextFloat() * 0.6f) / n, 22f + r.nextFloat() * 14f, r.nextFloat() * 6.28f) }
}

private val PineLights = listOf(Color(0xFFFF4D4D), Color(0xFFE0AE68), Color(0xFF60A5FA), Color(0xFF4ADE80))

private fun DrawScope.drawPines(pines: List<Pine>, t: Float) {
    val w = size.width
    val ground = size.height - 10.dp.toPx()
    for ((i, p) in pines.withIndex()) {
        val cx = p.x * w
        val ph = p.hDp.dp.toPx()
        for (k in 0..2) {
            val topY = ground - ph + k * ph * 0.24f
            val botY = topY + ph * 0.42f
            val halfW = ph * (0.20f + 0.10f * k)
            val tri = Path().apply {
                moveTo(cx, topY)
                lineTo(cx - halfW, botY)
                lineTo(cx + halfW, botY)
                close()
            }
            drawPath(tri, Color(0xFF0E2A1C))
            val blink = 0.35f + 0.65f * (0.5f + 0.5f * sin(t * 2.2f + p.phase + k * 1.3f))
            drawCircle(
                PineLights[(i + k) % PineLights.size].copy(alpha = blink),
                1.8.dp.toPx(),
                Offset(cx + (k - 1) * halfW * 0.45f, botY - 3.dp.toPx())
            )
        }
    }
}

@Composable
private fun SnowfallBackground(modifier: Modifier) {
    val time = rememberAnimTime()
    val far = remember { makeFlakes(30, 1, 0.8f, 1.4f, 0.02f, 0.035f) }
    val mid = remember { makeFlakes(22, 2, 1.5f, 2.6f, 0.04f, 0.07f) }
    val near = remember { makeFlakes(12, 3, 2.8f, 4.5f, 0.07f, 0.12f) }
    val pines = remember { makePines(18, 9) }
    Canvas(modifier = modifier) {
        val t = time.value
        drawRect(Brush.verticalGradient(listOf(Color(0xFF0B1730), Color(0xFF16263F), Color(0xFF10090C))))
        drawFlakes(far, t, NySnow.copy(alpha = 0.30f))
        drawPines(pines, t)
        drawHills(NySnowShadow.copy(alpha = 0.8f), NySnow.copy(alpha = 0.95f))
        drawFlakes(mid, t, NySnow.copy(alpha = 0.55f))
        drawFlakes(near, t, NySnow.copy(alpha = 0.85f))
    }
}

// ---------------------------------------------------------------------------------------------
// 3. Уютный вечер (тёплые огоньки, камин, мигающая гирлянда)
// ---------------------------------------------------------------------------------------------

private class Bokeh(val x: Float, val y0: Float, val rDp: Float, val speed: Float, val phase: Float, val color: Color)

private val BokehColors = listOf(
    Color(0xFFE0AE68), Color(0xFFFFC875), Color(0xFFFF7A59), Color(0xFFFFE3A3), Color(0xFFB5384F)
)

private fun makeBokeh(n: Int, seed: Int): List<Bokeh> {
    val r = Random(seed)
    return List(n) {
        Bokeh(
            x = r.nextFloat(),
            y0 = r.nextFloat(),
            rDp = 10f + r.nextFloat() * 34f,
            speed = 0.008f + r.nextFloat() * 0.02f,
            phase = r.nextFloat() * 6.28f,
            color = BokehColors[r.nextInt(BokehColors.size)]
        )
    }
}

@Composable
private fun CozyBackground(modifier: Modifier) {
    val time = rememberAnimTime()
    val bokeh = remember { makeBokeh(22, 4) }
    Canvas(modifier = modifier) {
        val t = time.value
        val w = size.width
        val h = size.height
        drawRect(Brush.verticalGradient(listOf(Color(0xFF1C0B0E), Color(0xFF2B1411), Color(0xFF10090C))))
        val flicker = 0.20f + 0.05f * sin(t * 7f) + 0.03f * sin(t * 13.3f)
        drawRect(
            Brush.radialGradient(
                listOf(Color(0xFFFF8A3D).copy(alpha = flicker), Color.Transparent),
                center = Offset(w * 0.5f, h),
                radius = w * 0.7f
            )
        )
        for (b in bokeh) {
            val prog = (((b.y0 - t * b.speed) % 1f) + 1f) % 1f
            val center = Offset(b.x * w + sin(t * 0.4f + b.phase) * 20.dp.toPx(), prog * h)
            val a = 0.10f + 0.14f * (0.5f + 0.5f * sin(t * 0.9f + b.phase))
            val r = b.rDp.dp.toPx()
            drawCircle(
                Brush.radialGradient(
                    listOf(b.color.copy(alpha = a), b.color.copy(alpha = a * 0.4f), Color.Transparent),
                    center = center,
                    radius = r
                ),
                r,
                center
            )
        }
    }
}

private val WarmBulbs = listOf(Color(0xFFFFC875), Color(0xFFFF7A59), Color(0xFFFFE3A3), Color(0xFFE0AE68))

@Composable
private fun CozyGarland() {
    val time = rememberAnimTime()
    Canvas(modifier = Modifier.fillMaxWidth().height(22.dp)) {
        val t = time.value
        val n = 18
        val step = size.width / n
        var prev: Offset? = null
        for (i in 0 until n) {
            val x = step * i + step / 2f
            val sag = sin(PI.toFloat() * (i + 0.5f) / n)
            val y = 4.dp.toPx() + sag * 8.dp.toPx() + sin(t * 1.2f + i * 0.7f) * 1.2f.dp.toPx()
            val pv = prev
            if (pv != null) drawLine(Color(0xFF4E4246), pv, Offset(x, y), 1.5.dp.toPx())
            prev = Offset(x, y)
            val flick = 0.65f + 0.35f * sin(t * (1.5f + (i % 3) * 0.4f) + i * 1.3f)
            val c = WarmBulbs[i % WarmBulbs.size]
            val bulb = Offset(x, y + 4.dp.toPx())
            drawCircle(
                Brush.radialGradient(
                    listOf(c.copy(alpha = 0.5f * flick), Color.Transparent),
                    center = bulb,
                    radius = 9.dp.toPx()
                ),
                9.dp.toPx(),
                bulb
            )
            drawCircle(c.copy(alpha = 0.55f + 0.45f * flick), 3.dp.toPx(), bulb)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// 4. Салют (залпы над городом + обратный отсчёт)
// ---------------------------------------------------------------------------------------------

private val FwColors = listOf(
    Color(0xFFFF5C7A), Color(0xFFFFD166), Color(0xFF4ADE80),
    Color(0xFF60A5FA), Color(0xFFC084FC), Color(0xFFFFFFFF)
)

private class Tower(val x: Float, val wFrac: Float, val hDp: Float, val seed: Int)

private fun makeSkyline(seed: Int): List<Tower> {
    val r = Random(seed)
    val out = ArrayList<Tower>()
    var x = 0f
    while (x < 1f) {
        val wd = 0.035f + r.nextFloat() * 0.04f
        out.add(Tower(x, wd, 12f + r.nextFloat() * 18f, r.nextInt(1000)))
        x += wd
    }
    return out
}

private fun DrawScope.drawSkyline(towers: List<Tower>, t: Float) {
    val w = size.width
    val h = size.height
    for (tw in towers) {
        val bw = tw.wFrac * w
        val bh = tw.hDp.dp.toPx()
        val x = tw.x * w
        drawRect(Color(0xFF0A0E1C), Offset(x, h - bh), Size(bw + 1f, bh))
        val rows = (bh / 8.dp.toPx()).toInt().coerceAtLeast(1)
        for (c in 0 until 3) {
            for (r in 0 until rows) {
                val hsh = (tw.seed + c * 31 + r * 17) % 10
                if (hsh < 4 && sin(t * 0.4f + hsh * 1.7f + c + r) > -0.3f) {
                    drawRect(
                        Color(0xFFFFD166).copy(alpha = 0.6f),
                        Offset(x + bw * (0.18f + 0.28f * c), h - bh + 4.dp.toPx() + r * 8.dp.toPx()),
                        Size(bw * 0.14f, 3.dp.toPx())
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawFirework(t: Float, slot: Int, offset: Float) {
    val period = 5.0f
    val tt = t + offset
    val cycle = floor(tt / period).toInt()
    val local = tt - cycle * period
    val r = Random(cycle * 131 + slot * 17 + 7)
    val w = size.width
    val h = size.height
    val cx = w * (0.12f + 0.76f * r.nextFloat())
    val cy = h * (0.14f + 0.34f * r.nextFloat())
    val color = FwColors[r.nextInt(FwColors.size)]
    val maxR = minOf(w, h) * (0.16f + 0.10f * r.nextFloat())
    val riseT = 0.7f
    if (local < riseT) {
        val p = local / riseT
        val y = h - (h - cy) * (1f - (1f - p) * (1f - p))
        drawCircle(NySnow.copy(alpha = 0.9f), 2.dp.toPx(), Offset(cx, y))
        return
    }
    val e = (local - riseT) / 2.2f
    if (e > 1f) return
    val n = 34
    val rad = maxR * (1f - (1f - e).pow(3))
    val fall = h * 0.10f * e * e
    val alpha = (1f - e).coerceIn(0f, 1f)
    for (k in 0 until n) {
        val a = k * (2f * PI.toFloat() / n)
        drawCircle(
            color.copy(alpha = alpha),
            (2.4f * (1f - 0.5f * e)).dp.toPx(),
            Offset(cx + cos(a) * rad, cy + sin(a) * rad + fall)
        )
        val rad2 = rad * 0.86f
        drawCircle(
            color.copy(alpha = alpha * 0.45f),
            1.6f.dp.toPx(),
            Offset(cx + cos(a) * rad2, cy + sin(a) * rad2 + fall * 0.8f)
        )
    }
    if (e < 0.12f) {
        drawCircle(Color.White.copy(alpha = (0.12f - e) / 0.12f * 0.6f), maxR * 0.25f, Offset(cx, cy))
    }
}

@Composable
private fun FireworksBackground(modifier: Modifier) {
    val time = rememberAnimTime()
    val stars = remember { makeStars(50, 21, 0.6f) }
    val towers = remember { makeSkyline(8) }
    Canvas(modifier = modifier) {
        val t = time.value
        drawRect(Brush.verticalGradient(listOf(Color(0xFF050A1A), Color(0xFF1A1030), Color(0xFF10090C))))
        drawStars(stars, t, 0.7f)
        drawFirework(t, 0, 0f)
        drawFirework(t, 1, 1.3f)
        drawFirework(t, 2, 2.6f)
        drawFirework(t, 3, 3.8f)
        drawSkyline(towers, t)
    }
}

// ---------------------------------------------------------------------------------------------
// Обратный отсчёт до Нового года
// ---------------------------------------------------------------------------------------------

internal fun newYearCountdownText(): String {
    val now = Calendar.getInstance()
    if (now.get(Calendar.MONTH) != Calendar.DECEMBER) return "С Новым годом!"
    val ny = Calendar.getInstance().apply {
        set(now.get(Calendar.YEAR) + 1, Calendar.JANUARY, 1, 0, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val days = ceil((ny.timeInMillis - now.timeInMillis) / 86_400_000.0).toInt().coerceAtLeast(1)
    val word = when {
        days % 100 in 11..14 -> "дней"
        days % 10 == 1 -> "день"
        days % 10 in 2..4 -> "дня"
        else -> "дней"
    }
    return "До Нового года: $days $word"
}
