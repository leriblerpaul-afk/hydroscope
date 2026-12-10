package fr.hydroscope.core.hydrology

import fr.hydroscope.core.model.TimePoint
import java.time.Duration
import java.time.Instant
import kotlin.math.abs

/** Outils sur les séries instantanées (triées par date croissante). */
object SeriesTools {

    fun sortedClean(points: List<TimePoint>): List<TimePoint> =
        points.filter { !it.value.isNaN() && !it.value.isInfinite() }
            .sortedBy { it.time }
            .distinctBy { it.time }

    /** Pas de temps médian entre deux mesures, ou null si moins de 2 points. */
    fun medianStep(points: List<TimePoint>): Duration? {
        if (points.size < 2) return null
        val steps = points.zipWithNext { a, b -> Duration.between(a.time, b.time).seconds }.filter { it > 0 }.sorted()
        if (steps.isEmpty()) return null
        return Duration.ofSeconds(steps[steps.size / 2])
    }

    /**
     * Seuil de lacune : au-delà, deux mesures successives ne sont pas reliées sur un graphique
     * et l'intervalle ne compte pas dans les moyennes. max(4 × pas médian, 1 h).
     */
    fun gapThreshold(points: List<TimePoint>): Duration {
        val step = medianStep(points) ?: return Duration.ofHours(1)
        val four = step.multipliedBy(4)
        return if (four > Duration.ofHours(1)) four else Duration.ofHours(1)
    }

    /** Découpe la série en segments continus (pour ne pas relier les lacunes). */
    fun segments(points: List<TimePoint>, maxGap: Duration = gapThreshold(points)): List<List<TimePoint>> {
        if (points.isEmpty()) return emptyList()
        val out = mutableListOf<MutableList<TimePoint>>(mutableListOf(points[0]))
        for (i in 1 until points.size) {
            if (Duration.between(points[i - 1].time, points[i].time) > maxGap) out += mutableListOf<TimePoint>()
            out.last() += points[i]
        }
        return out
    }

    /** Valeur la plus proche de [target] dans une tolérance donnée (recherche dichotomique). */
    fun nearest(points: List<TimePoint>, target: Instant, tolerance: Duration): TimePoint? {
        if (points.isEmpty()) return null
        var lo = 0
        var hi = points.size - 1
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (points[mid].time < target) lo = mid + 1 else hi = mid
        }
        val candidates = listOfNotNull(points.getOrNull(lo - 1), points.getOrNull(lo))
        val best = candidates.minByOrNull { abs(Duration.between(it.time, target).seconds) } ?: return null
        return if (abs(Duration.between(best.time, target).seconds) <= tolerance.seconds) best else null
    }

    /** Médiane glissante sur 3 points : supprime les pics isolés sans décaler la série. */
    fun median3(points: List<TimePoint>): List<TimePoint> {
        if (points.size < 3) return points
        return points.mapIndexed { i, p ->
            if (i == 0 || i == points.lastIndex) {
                p
            } else {
                val v = doubleArrayOf(points[i - 1].value, p.value, points[i + 1].value).sorted()[1]
                TimePoint(p.time, v)
            }
        }
    }

    /**
     * Bruit de mesure estimé : médiane des écarts absolus entre mesures successives
     * (sur les dernières 24 h). Propre à chaque station.
     */
    fun noise(points: List<TimePoint>, window: Duration = Duration.ofHours(24)): Double {
        if (points.size < 3) return 0.0
        val end = points.last().time
        val recent = points.filter { Duration.between(it.time, end) <= window }
        if (recent.size < 3) return 0.0
        val diffs = recent.zipWithNext { a, b -> abs(b.value - a.value) }.sorted()
        return diffs[diffs.size / 2]
    }

    data class WindowMean(val mean: Double, val coverage: Double, val from: Instant, val to: Instant)

    /**
     * Moyenne pondérée par le temps (trapèzes) sur [to - window, to]. Les intervalles plus longs
     * que le seuil de lacune ne sont pas comptés. [coverage] = part de la fenêtre couverte (0–1).
     */
    fun timeWeightedMean(points: List<TimePoint>, window: Duration, to: Instant = points.last().time): WindowMean? {
        val from = to.minus(window)
        val inWindow = points.filter { it.time >= from && it.time <= to }
        if (inWindow.size < 2) return null
        val maxGap = gapThreshold(points)
        var area = 0.0
        var covered = 0L
        for ((a, b) in inWindow.zipWithNext()) {
            val dt = Duration.between(a.time, b.time).seconds
            if (dt <= 0 || Duration.ofSeconds(dt) > maxGap) continue
            area += (a.value + b.value) / 2.0 * dt
            covered += dt
        }
        if (covered == 0L) return null
        return WindowMean(area / covered, covered.toDouble() / window.seconds, from, to)
    }
}
