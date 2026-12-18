package fr.hydroscope.core.hydrology

import fr.hydroscope.core.model.i18n.tr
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
     * Fenêtres des « dernières mesures ». Constaté en CI le 15/12/2026 : beaucoup de producteurs
     * (ex. tout le bassin Doubs-Saône) publient par lots horaires, jusqu'à ~1 h 30 après la mesure ;
     * les seules 30 dernières minutes ne contenaient que 850 stations sur ~2 300. Télécharger
     * 2 h complètes pour toute la France est trop lourd (≈ 90 000 lignes) : on prend le dernier
     * quart d'heure, plus quelques minutes autour des trois dernières heures pleines (les mesures
     * sont horodatées à pas fixe, l'heure pleine en fait partie).
     */
    fun recentWindows(now: java.time.Instant): List<Pair<java.time.Instant, java.time.Instant>> {
        val fresh = now.minus(Duration.ofMinutes(15))
        val out = mutableListOf(fresh to now)
        val h0 = now.truncatedTo(java.time.temporal.ChronoUnit.HOURS)
        for (k in 0L..2L) {
            val h = h0.minus(Duration.ofHours(k))
            if (h.plus(HOUR_MARGIN).isBefore(fresh)) out += h.minus(HOUR_MARGIN) to h.plus(HOUR_MARGIN)
        }
        return out
    }

    private val HOUR_MARGIN: Duration = Duration.ofMinutes(3)

    /**
     * Fenêtres nationales à interroger pour retrouver la mesure d'il y a 24 h de chaque station :
     * cibles (dernière mesure − 24 h) ± [tolerance], fusionnées quand elles se chevauchent. Les
     * dernières mesures se regroupent (temps réel, lots horaires) : peu de fenêtres, peu de données.
     */
    fun pastWindows(latest: Collection<java.time.Instant>, tolerance: Duration = Duration.ofMinutes(20)): List<Pair<java.time.Instant, java.time.Instant>> {
        val out = ArrayList<Pair<java.time.Instant, java.time.Instant>>()
        for (t in latest.map { it.minus(HORIZON) }.sorted()) {
            val from = t.minus(tolerance); val to = t.plus(tolerance)
            val last = out.lastOrNull()
            if (last != null && !from.isAfter(last.second)) out[out.size - 1] = last.first to maxOf(last.second, to) else out += from to to
        }
        return out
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
            pct(c.rising) >= 50 -> tr("Les débits sont majoritairement en hausse", "Flows are mostly rising")
            pct(c.falling) >= 50 -> tr("Les débits sont majoritairement en baisse", "Flows are mostly falling")
            pct(c.stable) >= 50 -> tr("Les débits sont majoritairement stables", "Flows are mostly stable")
            else -> tr("Les évolutions des débits sont contrastées", "Flow trends are mixed")
        }
        return tr("$main sur 24 h : ${pct(c.rising)} % des stations en hausse, ${pct(c.stable)} % stables, ${pct(c.falling)} % en baisse ", "$main over 24 h: ${pct(c.rising)}% of stations rising, ${pct(c.stable)}% stable, ${pct(c.falling)}% falling ") +
            tr("(${c.total} stations comparées).", "(${c.total} stations compared).")
    }
}
