package fr.hydroscope.core.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/** Point de graphique : temps en secondes epoch, valeur en unité normalisée. */
data class ChartPoint(val t: Long, val v: Double)

/**
 * Série tracée. Chaque segment est relié ; deux segments ne le sont jamais (lacune de mesure).
 * [dashed] = prévision officielle (trait discontinu), sinon observation (trait continu).
 */
data class ChartSeries(val label: String, val segments: List<List<ChartPoint>>, val color: Color, val dashed: Boolean = false)

/** Enveloppe d'incertitude (min, max) d'une prévision. */
data class ChartBand(val points: List<Triple<Long, Double, Double>>, val color: Color)

data class ChartThreshold(val value: Double, val label: String, val color: Color)

/**
 * Graphique linéaire accessible : lecture de valeur par pression ou glissement, minimum et
 * maximum signalés, seuils, lacunes non reliées. [summary] décrit le graphique pour TalkBack.
 */
@Composable
fun HydroLineChart(
    series: List<ChartSeries>,
    summary: String,
    formatValue: (Double) -> String,
    formatAxisTime: (Long) -> String,
    formatTooltipTime: (Long) -> String,
    modifier: Modifier = Modifier,
    bands: List<ChartBand> = emptyList(),
    thresholds: List<ChartThreshold> = emptyList(),
    height: Dp = 220.dp,
    showMinMax: Boolean = true,
) {
    val dark = LocalDarkTheme.current
    val measurer = rememberTextMeasurer()
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val surface = MaterialTheme.colorScheme.surface
    val onSurface = MaterialTheme.colorScheme.onSurface
    val grid = ChartColors.grid(dark)
    var selectedX by remember(series) { mutableStateOf<Float?>(null) }

    val allPoints = series.flatMap { s -> s.segments.flatten() }
    if (allPoints.isEmpty()) return
    val tMin = minOf(allPoints.minOf { it.t }, bands.flatMap { it.points }.minOfOrNull { it.first } ?: Long.MAX_VALUE)
    val tMax = maxOf(allPoints.maxOf { it.t }, bands.flatMap { it.points }.maxOfOrNull { it.first } ?: Long.MIN_VALUE)
    var vMin = minOf(allPoints.minOf { it.v }, bands.flatMap { it.points }.minOfOrNull { it.second } ?: Double.MAX_VALUE)
    var vMax = maxOf(allPoints.maxOf { it.v }, bands.flatMap { it.points }.maxOfOrNull { it.third } ?: -Double.MAX_VALUE)
    val range0 = (vMax - vMin).takeIf { it > 0 } ?: maxOf(abs(vMax) * 0.1, 0.01)
    // Un seuil n'est affiché que s'il reste lisible à l'échelle des données.
    val visibleThresholds = thresholds.filter { it.value >= vMin - range0 && it.value <= vMax + range0 }
    visibleThresholds.forEach { vMin = minOf(vMin, it.value); vMax = maxOf(vMax, it.value) }
    val pad = ((vMax - vMin).takeIf { it > 0 } ?: range0) * 0.08
    val yLo = if (vMin >= 0 && vMin - pad < 0) 0.0 else vMin - pad
    val yHi = vMax + pad
    val ticks = niceTicks(yLo, yHi, 4)
    val primary = series.firstOrNull()?.segments?.flatten().orEmpty()

    Canvas(
        modifier
            .fillMaxWidth()
            .height(height)
            .semantics { contentDescription = summary }
            .pointerInput(series) {
                detectTapGestures(onTap = { selectedX = if (selectedX == null) it.x else null })
            }
            .pointerInput(series) {
                detectDragGestures(
                    onDragStart = { selectedX = it.x },
                    onDrag = { change, _ -> selectedX = change.position.x },
                )
            },
    ) {
        val left = 52.dp.toPx()
        val bottom = 22.dp.toPx()
        val top = 8.dp.toPx()
        val right = 8.dp.toPx()
        val w = size.width - left - right
        val h = size.height - top - bottom
        val span = (tMax - tMin).coerceAtLeast(1)
        fun x(t: Long) = left + (t - tMin).toFloat() / span * w
        fun y(v: Double) = top + ((yHi - v) / (yHi - yLo)).toFloat() * h
        val small = TextStyle(fontSize = 10.sp, color = labelColor)

        // Grille et graduations
        for (tick in ticks) {
            val yy = y(tick)
            if (yy < top - 1 || yy > top + h + 1) continue
            drawLine(grid, Offset(left, yy), Offset(left + w, yy), strokeWidth = 1f)
            val layout = measurer.measure(formatValue(tick), small)
            drawText(layout, topLeft = Offset(left - layout.size.width - 4.dp.toPx(), yy - layout.size.height / 2f))
        }
        for (i in 0..3) {
            val t = tMin + span * i / 3
            val layout = measurer.measure(formatAxisTime(t), small)
            val xx = (x(t) - layout.size.width / 2f).coerceIn(left, left + w - layout.size.width)
            drawText(layout, topLeft = Offset(xx, top + h + 4.dp.toPx()))
        }

        // Enveloppes
        for (b in bands) {
            if (b.points.size < 2) continue
            val path = Path()
            b.points.forEachIndexed { i, p -> if (i == 0) path.moveTo(x(p.first), y(p.third)) else path.lineTo(x(p.first), y(p.third)) }
            b.points.asReversed().forEach { p -> path.lineTo(x(p.first), y(p.second)) }
            path.close()
            drawPath(path, b.color)
        }

        // Seuils
        for (th in visibleThresholds) {
            val yy = y(th.value)
            drawLine(th.color, Offset(left, yy), Offset(left + w, yy), strokeWidth = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
            val layout = measurer.measure(th.label, small.copy(color = th.color))
            drawText(layout, topLeft = Offset(left + 4.dp.toPx(), yy - layout.size.height - 2.dp.toPx()))
        }

        // Séries
        for (s in series) {
            val effect = if (s.dashed) PathEffect.dashPathEffect(floatArrayOf(14f, 10f)) else null
            for (seg in s.segments) {
                if (seg.isEmpty()) continue
                if (seg.size == 1) {
                    drawCircle(s.color, 2.5.dp.toPx(), Offset(x(seg[0].t), y(seg[0].v)))
                    continue
                }
                val path = Path()
                seg.forEachIndexed { i, p -> if (i == 0) path.moveTo(x(p.t), y(p.v)) else path.lineTo(x(p.t), y(p.v)) }
                drawPath(path, s.color, style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = effect))
            }
        }

        // Minimum et maximum de la série principale
        if (showMinMax && primary.size >= 3) {
            val maxP = primary.maxBy { it.v }
            val minP = primary.minBy { it.v }
            if (maxP.v > minP.v) {
                marker(measurer, "max ${formatValue(maxP.v)}", Offset(x(maxP.t), y(maxP.v)), series.first().color, small, above = true, left, left + w)
                marker(measurer, "min ${formatValue(minP.v)}", Offset(x(minP.t), y(minP.v)), series.first().color, small, above = false, left, left + w)
            }
        }

        // Lecture de valeur
        val sx = selectedX
        if (sx != null && primary.isNotEmpty()) {
            val target = tMin + ((sx - left) / w * span).toLong()
            val p = primary.minBy { abs(it.t - target) }
            val px = x(p.t)
            val py = y(p.v)
            drawLine(onSurface.copy(alpha = 0.4f), Offset(px, top), Offset(px, top + h), strokeWidth = 1.dp.toPx())
            drawCircle(series.first().color, 5.dp.toPx(), Offset(px, py))
            drawCircle(surface, 2.5.dp.toPx(), Offset(px, py))
            val text = "${formatValue(p.v)}\n${formatTooltipTime(p.t)}"
            val layout = measurer.measure(text, TextStyle(fontSize = 12.sp, color = onSurface))
            val bw = layout.size.width + 12.dp.toPx()
            val bh = layout.size.height + 8.dp.toPx()
            val bx = (px - bw / 2).coerceIn(left, left + w - bw)
            val by = (py - bh - 10.dp.toPx()).coerceAtLeast(top)
            drawRoundRect(surface, Offset(bx, by), Size(bw, bh), CornerRadius(8.dp.toPx()))
            drawRoundRect(onSurface.copy(alpha = 0.3f), Offset(bx, by), Size(bw, bh), CornerRadius(8.dp.toPx()), style = Stroke(1.dp.toPx()))
            drawText(layout, topLeft = Offset(bx + 6.dp.toPx(), by + 4.dp.toPx()))
        }
    }
}

private fun DrawScope.marker(
    measurer: androidx.compose.ui.text.TextMeasurer,
    text: String,
    at: Offset,
    color: Color,
    style: TextStyle,
    above: Boolean,
    minX: Float,
    maxX: Float,
) {
    drawCircle(color, 3.dp.toPx(), at)
    val layout = measurer.measure(text, style)
    val x = (at.x - layout.size.width / 2f).coerceIn(minX, maxX - layout.size.width)
    val y = if (above) at.y - layout.size.height - 4.dp.toPx() else at.y + 4.dp.toPx()
    drawText(layout, topLeft = Offset(x, y.coerceAtLeast(0f)))
}

/** Graduations « rondes » (1, 2, 2,5, 5 × 10^n). */
internal fun niceTicks(lo: Double, hi: Double, count: Int): List<Double> {
    val range = hi - lo
    if (range <= 0 || range.isNaN()) return listOf(lo)
    val raw = range / count
    val mag = 10.0.pow(floor(log10(raw)))
    val step = listOf(1.0, 2.0, 2.5, 5.0, 10.0).map { it * mag }.first { it >= raw }
    val start = kotlin.math.ceil(lo / step) * step
    val out = ArrayList<Double>()
    var v = start
    while (v <= hi + step * 1e-9 && out.size < 20) {
        out += if (abs(v) < step * 1e-9) 0.0 else v
        v += step
    }
    return out
}
