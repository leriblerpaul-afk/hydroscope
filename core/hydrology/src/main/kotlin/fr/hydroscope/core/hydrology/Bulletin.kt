package fr.hydroscope.core.hydrology

import fr.hydroscope.core.model.Quantity
import fr.hydroscope.core.model.TimePoint
import java.time.Duration
import kotlin.math.abs

/** Variation du débit d'une station sur 24 h, entre deux mesures publiées. */
data class StationMove(
    val code: String,
    val before: TimePoint,
    val now: TimePoint,
    val direction: TrendDirection,
    /** Variation relative (0,25 = +25 %), absente sous le débit plancher. */
    val relative: Double?,
)

/** Nombre de stations par sens de variation. */
data class MoveCounts(val byDirection: Map<TrendDirection, Int>) {
    val total: Int get() = byDirection.values.sum()
    fun of(d: TrendDirection): Int = byDirection[d] ?: 0
    val rising: Int get() = of(TrendDirection.RISING) + of(TrendDirection.RISING_FAST)
    val falling: Int get() = of(TrendDirection.FALLING) + of(TrendDirection.FALLING_FAST)
    val stable: Int get() = of(TrendDirection.STABLE)
}

/**
 * Calculs du bulletin « météo des rivières ». Uniquement des comparaisons de mesures publiées :
 * une station sans mesure récente ou sans mesure 24 h plus tôt n'est pas comptée (jamais de zéro).
 */
object Bulletin {
    val HORIZON: Duration = Duration.ofHours(24)

    /**
     * Fenêtre des « dernières mesures ». Constaté en CI le 15/12/2026 : une partie des producteurs
     * (ex. bassin Doubs-Saône, ≈ 140 stations) publie par lots horaires, jusqu'à ~1 h 30 après la
     * mesure ; une fenêtre de 30 min les excluait selon l'heure de consultation.
     */
    val RECENT_WINDOW: Duration = Duration.ofMinutes(100)

    /** Lot de stations dont on demande la mesure d'il y a 24 h, sur une fenêtre commune. */
    data class PastBatch(val codes: List<String>, val from: java.time.Instant, val to: java.time.Instant)

    /**
     * Regroupe les stations par instant cible (dernière mesure − 24 h) en lots de [size] codes,
     * chacun sur la fenêtre couvrant ses cibles ± [tolerance] : peu de données à télécharger.
     */
    fun pastBatches(latest: Map<String, java.time.Instant>, size: Int = 50, tolerance: Duration = Duration.ofMinutes(20)): List<PastBatch> =
        latest.entries.sortedBy { it.value }.chunked(size).map { chunk ->
            PastBatch(
                chunk.map { it.key },
                chunk.first().value.minus(HORIZON).minus(tolerance),
                chunk.last().value.minus(HORIZON).plus(tolerance),
            )
        }

    /**
     * Pour chaque station : dernière mesure de [recent], comparée à la mesure de [past] la plus
     * proche de 24 h avant (écart toléré : [tolerance]). Débits en m³/s.
     */
    fun moves(
        recent: Map<String, List<TimePoint>>,
        past: Map<String, List<TimePoint>>,
        tolerance: Duration = Duration.ofMinutes(30),
    ): List<StationMove> = recent.mapNotNull { (code, points) ->
        val now = points.maxByOrNull { it.time } ?: return@mapNotNull null
        val target = now.time.minus(HORIZON)
        val before = past[code].orEmpty()
            .filter { abs(Duration.between(it.time, target).seconds) <= tolerance.seconds }
            .minByOrNull { abs(Duration.between(it.time, target).seconds) } ?: return@mapNotNull null
        if (now.value < 0 || before.value < 0) return@mapNotNull null
        val dir = TrendEngine.directionBetween(Quantity.DISCHARGE, HORIZON, before.value, now.value)
        val rel = if (before.value >= TrendEngine.DISCHARGE_FLOOR_M3S) (now.value - before.value) / before.value else null
        StationMove(code, before, now, dir, rel)
    }

    fun counts(moves: List<StationMove>): MoveCounts = MoveCounts(moves.groupingBy { it.direction }.eachCount())

    /** Plus fortes hausses relatives (débit de départ au-dessus de [minFlow] m³/s pour éviter les filets d'eau). */
    fun strongestRises(moves: List<StationMove>, n: Int = 5, minFlow: Double = 1.0): List<StationMove> =
        moves.filter { (it.relative ?: 0.0) > 0 && it.before.value >= minFlow && it.direction != TrendDirection.STABLE }
            .sortedByDescending { it.relative }
            .take(n)

    /** Phrase de synthèse, à partir des seuls décomptes. */
    fun movesSentence(c: MoveCounts): String? {
        if (c.total == 0) return null
        fun pct(n: Int) = Math.round(100.0 * n / c.total).toInt()
        val main = when {
            pct(c.rising) >= 50 -> "Les débits sont majoritairement en hausse"
            pct(c.falling) >= 50 -> "Les débits sont majoritairement en baisse"
            pct(c.stable) >= 50 -> "Les débits sont majoritairement stables"
            else -> "Les évolutions des débits sont contrastées"
        }
        return "$main sur 24 h : ${pct(c.rising)} % des stations en hausse, ${pct(c.stable)} % stables, ${pct(c.falling)} % en baisse " +
            "(${c.total} stations comparées)."
    }
}
