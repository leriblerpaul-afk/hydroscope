package fr.hydroscope.core.hydrology

import fr.hydroscope.core.model.DailyValue

/** Année remarquable de la chronique, avec la valeur qui la caractérise (moyenne annuelle). */
data class RemarkableYear(val year: Int, val annualMean: Double)

data class InterannualResult(
    /** Enveloppe jour par jour des années passées (null si moins de [HydroStats.MIN_YEARS] années ce jour-là). */
    val envelope: List<DayEnvelope?>,
    /** Années ayant au moins une valeur, de la plus récente à la plus ancienne. */
    val years: List<Int>,
    /** Années complètes (≤ 10 % de jours manquants) utilisées pour les années remarquables. */
    val completeYears: StatPeriod,
    /** Année complète la plus sèche / la plus humide (moyenne annuelle), null si moins de 5 années complètes. */
    val driest: RemarkableYear?,
    val wettest: RemarkableYear?,
) {
    val hasEnvelope: Boolean get() = envelope.any { it != null }
}

/**
 * Comparaison interannuelle des débits moyens journaliers (feuille de route V1.1, § 72) : enveloppe
 * des années passées et années remarquables. Année civile (janvier à décembre). Les valeurs de
 * qualification « incorrecte » sont exclues ; les jours manquants restent manquants.
 */
object Interannual {
    private const val QUALIF_INCORRECT = 8

    fun usable(daily: List<DailyValue>): List<DailyValue> =
        daily.filter { it.qualificationCode != QUALIF_INCORRECT && !it.value.isNaN() }
            .distinctBy { it.day }
            .sortedBy { it.day }

    fun compute(daily: List<DailyValue>, currentYear: Int): InterannualResult {
        val clean = usable(daily)
        val past = clean.filter { it.day.year < currentYear }
        val complete = HydroStats.completeYears(past, currentYear)
        val means = complete.mapValues { (_, l) -> l.map { it.value }.average() }
        val enough = means.size >= HydroStats.MIN_YEARS
        return InterannualResult(
            envelope = PiezoStats.envelope(past),
            years = clean.map { it.day.year }.distinct().sortedDescending(),
            completeYears = HydroStats.periodOf(complete.keys),
            driest = if (enough) means.minBy { it.value }.let { RemarkableYear(it.key, it.value) } else null,
            wettest = if (enough) means.maxBy { it.value }.let { RemarkableYear(it.key, it.value) } else null,
        )
    }

    /** Courbe d'une année (clé de jour 1..366, comme l'enveloppe). */
    fun yearCurve(daily: List<DailyValue>, year: Int): List<DayPoint> = PiezoStats.yearCurve(usable(daily), year)
}
