package fr.hydroscope.app.feature.station

import fr.hydroscope.core.model.i18n.tr
import fr.hydroscope.core.designsystem.revealOnAppear
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.hydroscope.core.common.FrenchFormat
import fr.hydroscope.core.designsystem.SectionCard
import fr.hydroscope.core.designsystem.TableRow
import fr.hydroscope.core.designsystem.charts.axisLabel
import fr.hydroscope.core.designsystem.charts.niceTicks
import fr.hydroscope.core.designsystem.readableBackground
import fr.hydroscope.core.designsystem.readableOn
import fr.hydroscope.core.hydrology.Compare
import fr.hydroscope.core.hydrology.CompareScale
import fr.hydroscope.core.model.DailyValue
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.round

private val SERIES_COLORS = listOf(
    Color(0xFF1565C0), Color(0xFFC2185B), Color(0xFF2E7D32), Color(0xFFEF6C00), Color(0xFF7B1FA2),
    Color(0xFF00897B), Color(0xFF6D4C41), Color(0xFF546E7A), Color(0xFFAD1457),
)
private val tipFmt = DateTimeFormatter.ofPattern("d MMM yyyy", fr.hydroscope.core.model.i18n.Lang.locale)

private data class Series(val label: String, val color: Color, val points: List<DailyValue>, val emphasized: Boolean)

private fun shortName(c: ComparedStation) = c.station.label.let { if (it.length > 34) it.take(33) + "…" else it }

@Composable
internal fun CompareCard(vm: StationViewModel) {
    LaunchedEffect(Unit) { vm.loadCompare() }
    val cs by vm.compare.collectAsStateWithLifecycle()
    val ref = cs.reference ?: return
    var scale by rememberSaveable { mutableStateOf(CompareScale.RAW) }
    var years by rememberSaveable { mutableStateOf<Int?>(1) }
    var log by rememberSaveable { mutableStateOf(true) }

    SectionCard(tr("Comparer avec d'autres stations", "Compare with other stations"), subtitle = tr("Débits moyens journaliers superposés (jusqu'à ${MAX_COMPARED + 1} stations)", "Daily mean flows overlaid (up to ${MAX_COMPARED + 1} stations)")) {
        if (cs.candidates.isEmpty()) {
            Text(
                tr("Ajoute d'autres stations à tes favoris : elles apparaîtront ici pour être comparées à celle-ci.", "Add other stations to your favourites: they will appear here to be compared with this one."),
                style = MaterialTheme.typography.bodyMedium,
            )
            return@SectionCard
        }
        Text(tr("Stations favorites à ajouter", "Favourite stations to add"), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            cs.candidates.forEach { st ->
                val on = cs.selected.any { it.station.id == st.id }
                FilterChip(selected = on, onClick = { vm.toggleCompared(st) }, label = { Text(st.label.take(40)) })
            }
        }
        if (cs.selected.isEmpty()) return@SectionCard

        Text(tr("Échelle", "Scale"), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CompareScale.entries.forEach { sc -> FilterChip(selected = scale == sc, onClick = { scale = sc }, label = { Text("${sc.label} (${sc.unit})") }) }
        }
        Text(tr("Période", "Period"), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(1 to tr("1 an", "1 year"), 5 to tr("5 ans", "5 years"), 20 to tr("20 ans", "20 years"), null to tr("Toute la chronique", "Whole record")).forEach { (n, l) ->
                FilterChip(selected = years == n, onClick = { years = n }, label = { Text(l) })
            }
        }

        val all = listOf(ref) + cs.selected
        val onSurface = MaterialTheme.colorScheme.onSurface
        val from = years?.let { LocalDate.now().minusYears(it.toLong()) }
        val (series, excluded) = remember(all, scale, from, onSurface) {
            val out = ArrayList<String>()
            all.mapIndexedNotNull { i, c ->
                if (c.loading || c.error != null) return@mapIndexedNotNull null
                val pts = Compare.scaled(c.daily, scale, c.module, c.areaKm2) ?: run { out += shortName(c); return@mapIndexedNotNull null }
                Series(shortName(c), if (i == 0) onSurface else SERIES_COLORS[(i - 1) % SERIES_COLORS.size], pts.filter { from == null || !it.day.isBefore(from) }, i == 0)
            } to out
        }
        val loadingCount = all.count { it.loading }
        if (loadingCount > 0) Text(tr("Téléchargement de $loadingCount chronique(s)…", "Downloading $loadingCount record(s)…"), style = MaterialTheme.typography.bodySmall)
        all.filter { it.error != null }.forEach {
            Text("${shortName(it)} : ${it.error}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        if (excluded.isNotEmpty()) {
            Text(
                tr("Non affichées à cette échelle (${if (scale == CompareScale.SPECIFIC) "surface du bassin non publiée" else "module non calculable : moins de 5 années complètes"}) : ${excluded.joinToString()}.", "Not shown at this scale (${if (scale == CompareScale.SPECIFIC) "catchment area not published" else "mean annual flow not computable: fewer than 5 complete years"}): ${excluded.joinToString()}."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (series.isNotEmpty()) {
            MultiSeriesChart(series, log, scale.unit)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Échelle logarithmique", "Logarithmic scale"), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Switch(checked = log, onCheckedChange = { log = it })
            }
            Legend(series)
        }

        // Décalages temporels par rapport à la station affichée.
        val lags = remember(all) {
            if (ref.loading || ref.error != null) emptyList() else
                cs.selected.filter { !it.loading && it.error == null }.map { it to Compare.lag(ref.daily, it.daily, from = LocalDate.now().minusYears(10)) }
        }
        if (lags.isNotEmpty()) {
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Text(tr("Décalage temporel avec ${shortName(ref)}", "Time lag with ${shortName(ref)}"), style = MaterialTheme.typography.titleSmall)
            TableRow(listOf(tr("Station", "Station"), tr("Décalage", "Lag"), tr("Corrélation", "Correlation")), header = true, weights = listOf(1.8f, 1.2f, 0.9f))
            lags.forEach { (c, l) ->
                val lag = when {
                    l == null -> "—"
                    l.lagDays == 0 -> tr("même jour", "same day")
                    l.lagDays > 0 -> tr("${l.lagDays} j après", "${l.lagDays} d later")
                    else -> tr("${-l.lagDays} j avant", "${-l.lagDays} d earlier")
                }
                TableRow(
                    listOf(shortName(c), lag, l?.let { FrenchFormat.number(it.correlation, 2) } ?: "—"),
                    weights = listOf(1.8f, 1.2f, 0.9f),
                )
            }
            Text(
                tr("Décalage de 0 à 10 jours qui rend les débits journaliers des deux stations les plus ressemblants, sur les 10 dernières années ", "Lag of 0 to 10 days that makes the daily flows of the two stations most alike, over the last 10 years ") +
                    tr("(au moins ${Compare.MIN_OVERLAP} jours communs). Une station « après » réagit plus tard : souvent l'aval. C'est une ressemblance statistique au pas journalier, ", "(at least ${Compare.MIN_OVERLAP} days in common). A station marked “later” reacts later: often downstream. This is a statistical similarity at daily time step, ") +
                    tr("pas un temps de propagation mesuré ; une corrélation faible rend le décalage peu fiable.", "not a measured travel time; a weak correlation makes the lag unreliable."),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline,
            )
        }
        Text(
            tr("Seuls les débits sont comparés : les hauteurs de stations différentes ne le sont pas (zéros d'échelle différents). Valeurs « incorrectes » exclues.", "Only flows are compared: levels of different stations are not (different gauge zeros). “Incorrect” values excluded."),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

@Composable
private fun Legend(series: List<Series>) {
    val bgRef = readableBackground()
    Column(Modifier.padding(top = 4.dp)) {
        series.forEach { s ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
                Box(Modifier.size(width = 14.dp, height = if (s.emphasized) 4.dp else 3.dp).background(s.color.readableOn(bgRef, 3f), RoundedCornerShape(2.dp)))
                Spacer(Modifier.width(6.dp))
                Text(s.label, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

/** Moyenne par case de [buckets] jours : garde un tracé lisible sur des décennies de données. */
private fun decimate(points: List<DailyValue>, maxPoints: Int): List<Pair<Long, Double>> {
    if (points.size <= maxPoints) return points.map { it.day.toEpochDay() to it.value }
    val first = points.first().day.toEpochDay()
    val last = points.last().day.toEpochDay()
    val width = ((last - first + 1).toDouble() / maxPoints).coerceAtLeast(1.0)
    return points.groupBy { ((it.day.toEpochDay() - first) / width).toInt() }
        .toSortedMap()
        .map { (_, l) -> (l.first().day.toEpochDay() + l.last().day.toEpochDay()) / 2 to l.map { it.value }.average() }
}

@Composable
private fun MultiSeriesChart(series: List<Series>, logY: Boolean, unit: String) {
    val measurer = rememberTextMeasurer()
    val scheme = MaterialTheme.colorScheme
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = scheme.onSurfaceVariant, fontSize = 10.sp)
    val tipStyle = MaterialTheme.typography.labelMedium.copy(color = scheme.inverseOnSurface)
    val bgRef = readableBackground()
    val shown = remember(series, bgRef) { series.map { it.copy(color = it.color.readableOn(bgRef, 3f)) } }
    val dec = remember(shown) { shown.map { decimate(it.points, 700) } }
    var sel by remember(series) { mutableStateOf<Float?>(null) }

    Canvas(
        Modifier.fillMaxWidth().height(280.dp)
            .revealOnAppear()
            .semantics { contentDescription = tr("Débits de ${series.size} stations superposés", "Flows of ${series.size} stations overlaid") }
            .pointerInput(series) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    sel = down.position.x
                    while (true) {
                        val e = awaitPointerEvent()
                        val c = e.changes.firstOrNull { it.pressed } ?: break
                        if (abs(c.position.x - (sel ?: 0f)) > 0) { sel = c.position.x }
                    }
                }
            },
    ) {
        val left = 48.dp.toPx(); val right = 8.dp.toPx(); val top = 8.dp.toPx(); val bottom = 20.dp.toPx()
        val w = size.width - left - right; val h = size.height - top - bottom
        val xs = dec.flatten().map { it.first }
        if (xs.isEmpty() || w <= 0) return@Canvas
        val x0 = xs.min().toDouble(); val x1 = max(xs.max().toDouble(), x0 + 1)
        val vals = dec.flatten().map { it.second }
        val minPos = vals.filter { it > 0 }.minOrNull() ?: 1e-3
        fun tf(v: Double) = if (logY) log10(max(v, minPos / 2)) else v
        var lo = vals.minOf { tf(it) }; var hi = vals.maxOf { tf(it) }
        val pad = max((hi - lo) * 0.05, 0.01); lo -= pad; hi += pad
        fun px(x: Double) = (left + (x - x0) / (x1 - x0) * w).toFloat()
        fun py(v: Double) = (top + h - (tf(v) - lo) / (hi - lo) * h).toFloat()

        // Axe Y
        val ticks: List<Double> = if (logY) {
            val t = ArrayList<Double>()
            for (e in floor(lo).toInt()..ceil(hi).toInt()) for (m in listOf(1.0, 2.0, 5.0)) { val v = m * 10.0.pow(e); if (log10(v) in lo..hi) t += v }
            if (t.size > 6) t.filter { abs(log10(it) - round(log10(it))) < 1e-9 } else t
        } else niceTicks(lo, hi, 4)
        val step = if (!logY && ticks.size >= 2) ticks[1] - ticks[0] else 0.0
        ticks.forEach { v ->
            val y = py(v)
            drawLine(scheme.outlineVariant, Offset(left, y), Offset(left + w, y), 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
            val t = measurer.measure(axisLabel(v, if (logY) v else step), labelStyle)
            drawText(t, topLeft = Offset(left - t.size.width - 5.dp.toPx(), y - t.size.height / 2))
        }
        // Axe X : années (ou mois sur une courte période)
        val d0 = LocalDate.ofEpochDay(x0.toLong()); val d1 = LocalDate.ofEpochDay(x1.toLong())
        val spanYears = d1.year - d0.year
        if (spanYears >= 2) {
            val stepY = when { spanYears > 60 -> 20; spanYears > 30 -> 10; spanYears > 12 -> 5; spanYears > 5 -> 2; else -> 1 }
            var y = (d0.year / stepY + 1) * stepY
            while (y <= d1.year) {
                val x = px(LocalDate.of(y, 1, 1).toEpochDay().toDouble())
                drawLine(scheme.outline.copy(alpha = 0.25f), Offset(x, top), Offset(x, top + h), 1f)
                val t = measurer.measure(y.toString(), labelStyle)
                drawText(t, topLeft = Offset(x - t.size.width / 2, top + h + 3.dp.toPx()))
                y += stepY
            }
        } else {
            var m = d0.withDayOfMonth(1).plusMonths(1)
            var i = 0
            while (!m.isAfter(d1)) {
                val x = px(m.toEpochDay().toDouble())
                drawLine(scheme.outline.copy(alpha = 0.25f), Offset(x, top), Offset(x, top + h), 1f)
                if (i % 2 == 0) {
                    val t = measurer.measure(m.format(DateTimeFormatter.ofPattern("MMM yy", fr.hydroscope.core.model.i18n.Lang.locale)), labelStyle)
                    drawText(t, topLeft = Offset(x - t.size.width / 2, top + h + 3.dp.toPx()))
                }
                m = m.plusMonths(1); i++
            }
        }
        // Courbes (coupées sur les lacunes de plus de 5 jours ou d'une case)
        shown.zip(dec).sortedBy { it.first.emphasized }.forEach { (s, pts) ->
            if (pts.isEmpty()) return@forEach
            val gap = max(5.0, (x1 - x0) / 700 * 2.5)
            val path = Path()
            var prev: Long? = null
            pts.forEach { (x, v) ->
                if (prev == null || x - prev!! > gap) path.moveTo(px(x.toDouble()), py(v)) else path.lineTo(px(x.toDouble()), py(v))
                prev = x
            }
            drawPath(path, s.color, style = Stroke(if (s.emphasized) 2.6.dp.toPx() else 1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        // Infobulle
        sel?.let { sx ->
            val x = (x0 + ((sx - left) / w).coerceIn(0f, 1f) * (x1 - x0)).toLong()
            drawLine(scheme.onSurface.copy(alpha = 0.6f), Offset(px(x.toDouble()), top), Offset(px(x.toDouble()), top + h), 1.dp.toPx())
            val lines = ArrayList<Pair<String, Color>>()
            lines += LocalDate.ofEpochDay(x).format(tipFmt) to scheme.inverseOnSurface
            shown.zip(dec).forEach { (s, pts) ->
                val p = pts.minByOrNull { abs(it.first - x) }?.takeIf { abs(it.first - x) <= max(3.0, (x1 - x0) / 700 * 2) } ?: return@forEach
                drawCircle(s.color, 3.5.dp.toPx(), Offset(px(p.first.toDouble()), py(p.second)))
                lines += "${s.label.take(22)} : ${FrenchFormat.discharge(p.second)} $unit" to s.color.readableOn(scheme.inverseSurface, 3f)
            }
            val maxTipW = (size.width - 16.dp.toPx()).toInt().coerceAtLeast(1)
            val measured = lines.map { (t, col) -> measurer.measure(t, tipStyle.copy(color = col), constraints = androidx.compose.ui.unit.Constraints(maxWidth = maxTipW)) }
            val bw = measured.maxOf { it.size.width } + 16.dp.toPx()
            val bh = measured.sumOf { it.size.height } + 10.dp.toPx()
            val bx = (px(x.toDouble()) - bw / 2).coerceAtMost(size.width - bw).coerceAtLeast(0f)
            drawRoundRect(scheme.inverseSurface, Offset(bx, top), Size(bw, bh), CornerRadius(8.dp.toPx()))
            var yy = top + 5.dp.toPx()
            measured.forEach { drawText(it, topLeft = Offset(bx + 8.dp.toPx(), yy)); yy += it.size.height }
        }
    }
}
