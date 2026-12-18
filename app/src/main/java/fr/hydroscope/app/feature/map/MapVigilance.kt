package fr.hydroscope.app.feature.map

import fr.hydroscope.core.model.i18n.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import fr.hydroscope.core.common.FrenchDates
import fr.hydroscope.core.common.Zones
import fr.hydroscope.core.designsystem.VigilanceColors
import fr.hydroscope.core.model.VigilanceLevel
import fr.hydroscope.data.vigicrues.VigilanceShape
import java.time.Instant
import kotlin.math.abs
import kotlin.math.hypot

/** Le tronçon est-il au moins en partie à l'écran ? */
private fun VigilanceShape.visible(p: Projector): Boolean {
    val tl = p.toScreen(west, north)
    val br = p.toScreen(east, south)
    return br.x >= 0 && tl.x <= p.size.width && br.y >= 0 && tl.y <= p.size.height
}

/** Chemin écran d'un tronçon ; les points à moins de [minStep] px du précédent sont sautés. */
private fun VigilanceShape.path(p: Projector, minStep: Float): Path {
    val path = Path()
    for (l in lines) {
        var last: Offset? = null
        var i = 0
        while (i < l.size - 1) {
            val o = p.toScreen(l[i], l[i + 1])
            val isEnd = i >= l.size - 2
            if (last == null) {
                path.moveTo(o.x, o.y); last = o
            } else if (isEnd || abs(o.x - last.x) + abs(o.y - last.y) >= minStep) {
                path.lineTo(o.x, o.y); last = o
            }
            i += 2
        }
    }
    return path
}

/**
 * Tronçons Vigicrues colorés selon la vigilance OFFICIELLE publiée (jamais déduite d'un débit).
 * Vert en premier, puis jaune, orange, rouge par-dessus ; le tronçon touché est souligné.
 */
fun DrawScope.drawVigilance(shapes: List<VigilanceShape>, p: Projector, selectedCode: String?, density: Density) {
    if (shapes.isEmpty()) return
    val base = with(density) { 2.5.dp.toPx() }
    val minStep = with(density) { 1.5.dp.toPx() }
    for (s in shapes.sortedBy { it.level.code }) {
        if (!s.visible(p)) continue
        val width = when (s.level) {
            VigilanceLevel.GREEN -> base
            VigilanceLevel.YELLOW -> base * 1.6f
            else -> base * 2f
        } * if (s.sectionCode == selectedCode) 1.8f else 1f
        val path = s.path(p, minStep)
        drawPath(path, Color.White.copy(alpha = 0.85f), style = Stroke(width + with(density) { 2.dp.toPx() }, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(path, VigilanceColors.of(s.level).background, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

private fun distToSegment(p: Offset, a: Offset, b: Offset): Float {
    val dx = b.x - a.x; val dy = b.y - a.y
    val len2 = dx * dx + dy * dy
    if (len2 == 0f) return hypot(p.x - a.x, p.y - a.y)
    val t = (((p.x - a.x) * dx + (p.y - a.y) * dy) / len2).coerceIn(0f, 1f)
    return hypot(p.x - (a.x + t * dx), p.y - (a.y + t * dy))
}

/** Tronçon le plus proche du point touché, à moins de [tolPx] pixels. */
fun nearestSection(shapes: List<VigilanceShape>, p: Projector, tap: Offset, tolPx: Float): VigilanceShape? {
    var best: VigilanceShape? = null
    var bestD = tolPx
    for (s in shapes) {
        if (!s.visible(p)) continue
        for (l in s.lines) {
            var prev: Offset? = null
            var i = 0
            while (i < l.size - 1) {
                val o = p.toScreen(l[i], l[i + 1])
                prev?.let { a ->
                    val d = distToSegment(tap, a, o)
                    if (d < bestD) { bestD = d; best = s }
                }
                prev = o
                i += 2
            }
        }
    }
    return best
}

/** Légende : couleurs officielles et nombre de tronçons par niveau, avec l'heure de récupération. */
@Composable
fun VigilanceLegend(shapes: List<VigilanceShape>, at: Instant?) {
    val counts = shapes.groupingBy { it.level }.eachCount()
    Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            VigilanceLevel.entries.forEach { l ->
                Box(Modifier.size(width = 16.dp, height = 5.dp).background(VigilanceColors.of(l).background))
                Text(" ${l.label} ${counts[l] ?: 0}", style = MaterialTheme.typography.labelSmall)
                Spacer(Modifier.width(8.dp))
            }
        }
        Text(
            tr("Vigilance crues officielle Vigicrues, par tronçon", "Official Vigicrues flood warning, by section") +
                (at?.let { tr(" · récupérée ${FrenchDates.relative(it, Instant.now(), Zones.PARIS)}", " · retrieved ${FrenchDates.relative(it, Instant.now(), Zones.PARIS)}") } ?: "") +
                tr(". Touchez un tronçon pour son nom.", ". Tap a section for its name."),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
