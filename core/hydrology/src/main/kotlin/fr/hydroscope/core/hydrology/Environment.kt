package fr.hydroscope.core.hydrology

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Modalités d'écoulement du réseau ONDE (OFB), codes publiés par Hub'Eau Écoulement.
 * Constaté le 10/12/2026 : 1, 1a, 1f, 2, 3, 4 (et des observations sans code).
 */
enum class OndeStatus(val label: String, val severity: Int) {
    VISIBLE("Écoulement visible", 0),
    FAIBLE("Écoulement visible faible", 1),
    NON_VISIBLE("Écoulement non visible", 2),
    ASSEC("Assec", 3),
    IMPOSSIBLE("Observation impossible", -1),
    ;

    companion object {
        fun fromCode(code: String?): OndeStatus? = when (code?.trim()?.lowercase()) {
            "1", "1a" -> VISIBLE
            "1f" -> FAIBLE
            "2" -> NON_VISIBLE
            "3" -> ASSEC
            "4" -> IMPOSSIBLE
            else -> null
        }
    }
}

/** Mesure ponctuelle de température de l'eau (°C). */
data class TempPoint(val time: Instant, val celsius: Double)

/** Résumé journalier : moyenne, minimum, maximum et nombre de mesures du jour (heure locale). */
data class TempDay(val day: LocalDate, val mean: Double, val min: Double, val max: Double, val count: Int)

data class TempYearSummary(
    val year: Int,
    val days: Int,
    val max: TempDay?,
    /** Jours dont le maximum atteint au moins 20 °C, puis 25 °C. */
    val daysMaxAtLeast20: Int,
    val daysMaxAtLeast25: Int,
    val meanOfDailyMeans: Double?,
)

object TemperatureStats {
    /** Regroupe par jour local ; les valeurs aberrantes (hors −5…45 °C) sont écartées, jamais corrigées. */
    fun daily(points: List<TempPoint>, zone: ZoneId): List<TempDay> =
        points.asSequence()
            .filter { it.celsius in -5.0..45.0 }
            .groupBy { it.time.atZone(zone).toLocalDate() }
            .map { (d, l) -> TempDay(d, l.map { it.celsius }.average(), l.minOf { it.celsius }, l.maxOf { it.celsius }, l.size) }
            .sortedBy { it.day }

    fun yearSummary(days: List<TempDay>, year: Int): TempYearSummary? {
        val y = days.filter { it.day.year == year }
        if (y.isEmpty()) return null
        return TempYearSummary(
            year = year,
            days = y.size,
            max = y.maxByOrNull { it.max },
            daysMaxAtLeast20 = y.count { it.max >= 20.0 },
            daysMaxAtLeast25 = y.count { it.max >= 25.0 },
            meanOfDailyMeans = y.map { it.mean }.average(),
        )
    }
}
