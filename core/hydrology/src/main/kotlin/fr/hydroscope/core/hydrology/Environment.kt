package fr.hydroscope.core.hydrology

import fr.hydroscope.core.model.i18n.tr
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Modalités d'écoulement du réseau ONDE (OFB), codes publiés par Hub'Eau Écoulement.
 * Constaté le 10/12/2026 : 1, 1a, 1f, 2, 3, 4 (et des observations sans code).
 */
enum class OndeStatus(val label: String, val severity: Int) {
    VISIBLE(tr("Écoulement visible", "Visible flow"), 0),
    FAIBLE(tr("Écoulement visible faible", "Weak visible flow"), 1),
    NON_VISIBLE(tr("Écoulement non visible", "No visible flow"), 2),
    ASSEC(tr("Assec", "Dry"), 3),
    IMPOSSIBLE(tr("Observation impossible", "Observation impossible"), -1),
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

/** Mesure ponctuelle de température de l'eau (°C) ; [validated] : qualifiée « correcte » par le producteur. */
data class TempPoint(val time: Instant, val celsius: Double, val validated: Boolean = false)

/** Résumé journalier : moyenne, minimum, maximum et nombre de mesures du jour (heure locale). */
data class TempDay(val day: LocalDate, val mean: Double, val min: Double, val max: Double, val count: Int) {
    /**
     * Journée douteuse : la température varie de plus de [TemperatureStats.MAX_DAILY_RANGE] °C dans
     * la journée, ce qu'un cours d'eau ne fait pas (sonde probablement hors de l'eau, mesurant l'air).
     */
    val suspect: Boolean get() = max - min > TemperatureStats.MAX_DAILY_RANGE
}

data class TempYearSummary(
    val year: Int,
    val days: Int,
    val max: TempDay?,
    /** Jours dont le maximum atteint au moins 20 °C, puis 25 °C. */
    val daysMaxAtLeast20: Int,
    val daysMaxAtLeast25: Int,
    val meanOfDailyMeans: Double?,
    /** Journées douteuses de l'année, exclues des chiffres ci-dessus. */
    val suspectDays: Int = 0,
)

/**
 * Constat du 10/12/2026 : Hub'Eau Température publie des mesures brutes « non qualifiées »,
 * jusqu'à 90 °C (station 05191900). Règles HydroScope, documentées dans DATA_SOURCES.md :
 * valeurs hors [PLAUSIBLE] écartées ; journées douteuses exclues des résumés. Rien n'est corrigé.
 */
object TemperatureStats {
    /** Plage vraisemblable pour l'eau d'un cours d'eau en France (°C). */
    val PLAUSIBLE = -1.0..35.0
    const val MAX_DAILY_RANGE = 10.0

    fun plausible(points: List<TempPoint>): List<TempPoint> = points.filter { it.celsius in PLAUSIBLE }

    /** Regroupe par jour local ; les valeurs hors [PLAUSIBLE] sont écartées, jamais corrigées. */
    fun daily(points: List<TempPoint>, zone: ZoneId): List<TempDay> =
        points.asSequence()
            .filter { it.celsius in PLAUSIBLE }
            .groupBy { it.time.atZone(zone).toLocalDate() }
            .map { (d, l) -> TempDay(d, l.map { it.celsius }.average(), l.minOf { it.celsius }, l.maxOf { it.celsius }, l.size) }
            .sortedBy { it.day }

    fun yearSummary(days: List<TempDay>, year: Int): TempYearSummary? {
        val all = days.filter { it.day.year == year }
        val y = all.filter { !it.suspect }
        if (y.isEmpty()) return null
        return TempYearSummary(
            year = year,
            days = y.size,
            suspectDays = all.size - y.size,
            max = y.maxByOrNull { it.max },
            daysMaxAtLeast20 = y.count { it.max >= 20.0 },
            daysMaxAtLeast25 = y.count { it.max >= 25.0 },
            meanOfDailyMeans = y.map { it.mean }.average(),
        )
    }
}
