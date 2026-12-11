package fr.hydroscope.core.hydrology

import fr.hydroscope.core.model.DailyValue
import java.time.LocalDate
import java.time.YearMonth

/** Case du calendrier journalier : classe du jour par rapport aux années passées (null : jour sans mesure ou référence insuffisante). */
data class CalendarDay(val day: LocalDate, val value: Double?, val cls: NappeClass?)

/**
 * Calendrier hydrologique (feuille de route V1.1) : chaque jour, ou chaque mois, coloré selon sa
 * position par rapport aux autres années à la même période (percentiles). Ce n'est pas une
 * vigilance officielle. Jours et mois sans mesure laissés vides.
 */
object HydroCalendar {
    /** Jours de [year] classés par rapport à l'enveloppe des années passées. */
    fun year(daily: List<DailyValue>, envelope: List<DayEnvelope?>, year: Int): List<CalendarDay> {
        val byDay = Interannual.usable(daily).filter { it.day.year == year }.associateBy { it.day }
        var d = LocalDate.of(year, 1, 1)
        val out = ArrayList<CalendarDay>()
        while (d.year == year) {
            val v = byDay[d]?.value
            val env = envelope.getOrNull(PiezoStats.dayKey(d) - 1)
            out += CalendarDay(d, v, if (v != null && env != null) NappeClass.fromQuantile(env.quantileOf(v)) else null)
            d = d.plusDays(1)
        }
        return out
    }

    /**
     * Grille pluriannuelle : pour chaque année, les 12 mois classés selon le rang de leur débit
     * moyen parmi le même mois des autres années. Un mois compte s'il a au moins 80 % de jours
     * mesurés ; un mois n'est classé que si au moins [HydroStats.MIN_YEARS] années l'ont.
     */
    fun months(daily: List<DailyValue>): Map<Int, List<NappeClass?>> {
        val clean = Interannual.usable(daily)
        val means = clean.groupBy { YearMonth.from(it.day) }
            .filter { (ym, l) -> l.size >= ym.lengthOfMonth() * 0.8 }
            .mapValues { (_, l) -> l.map { it.value }.average() }
        val byMonth = (1..12).associateWith { m -> means.filterKeys { it.monthValue == m }.values.sorted() }
        val years = clean.map { it.day.year }.distinct().sorted()
        return years.associateWith { y ->
            (1..12).map { m ->
                val v = means[YearMonth.of(y, m)] ?: return@map null
                val ref = byMonth.getValue(m)
                if (ref.size < HydroStats.MIN_YEARS) return@map null
                // Rang moyen (gère les ex æquo) ramené entre 0 et 1.
                val below = ref.count { it < v }
                val equal = ref.count { it == v }
                NappeClass.fromQuantile((below + (equal - 1) / 2.0) / (ref.size - 1).coerceAtLeast(1))
            }
        }
    }
}
