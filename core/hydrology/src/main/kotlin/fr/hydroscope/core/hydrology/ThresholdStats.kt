package fr.hydroscope.core.hydrology

import fr.hydroscope.core.model.DailyValue
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Épisode : jours consécutifs mesurés qui remplissent la condition (un jour manquant coupe l'épisode). */
data class ThresholdEpisode(
    val start: LocalDate,
    val end: LocalDate,
    /** Valeur la plus éloignée du seuil pendant l'épisode (pic de crue, ou minimum d'étiage). */
    val extreme: Double,
    /** Étiage seulement : déficit cumulé sous le seuil, en m³ (débits en m³/s × 86 400 s). */
    val deficitM3: Double?,
) {
    val days: Int get() = (ChronoUnit.DAYS.between(start, end) + 1).toInt()
}

data class YearThreshold(
    val year: Int,
    val daysMeasured: Int,
    val daysMatching: Int,
    val episodes: Int,
    val longest: Int,
    val deficitM3: Double?,
) {
    val share: Double? get() = if (daysMeasured == 0) null else daysMatching.toDouble() / daysMeasured
}

data class ThresholdAnalysis(
    val threshold: Double,
    /** true : jours au-dessus du seuil (connexion, crue) ; false : jours en dessous (étiage). */
    val above: Boolean,
    val firstDay: LocalDate?,
    val lastDay: LocalDate?,
    val daysMeasured: Int,
    val daysMatching: Int,
    val episodes: List<ThresholdEpisode>,
    val byYear: List<YearThreshold>,
    /** Part des jours mesurés qui remplissent la condition, mois par mois (null : aucun jour mesuré ce mois-là). */
    val byMonth: List<Double?>,
) {
    val share: Double? get() = if (daysMeasured == 0) null else daysMatching.toDouble() / daysMeasured
    val meanEpisodeDays: Double? get() = if (episodes.isEmpty()) null else episodes.map { it.days }.average()
    val longest: ThresholdEpisode? get() = episodes.maxByOrNull { it.days }
    val totalDeficitM3: Double? get() = if (above) null else episodes.sumOf { it.deficitM3 ?: 0.0 }
}

/**
 * Analyse de dépassement de seuil sur les débits moyens journaliers (feuille de route V1.2 :
 * seuils de connexion hydraulique, statistiques avancées d'étiage et de crue).
 * Seuls les jours réellement mesurés comptent ; les valeurs « incorrectes » sont exclues ; aucun
 * jour manquant n'est comblé. Le dépassement d'un seuil ne prouve pas à lui seul une connexion
 * hydraulique réelle (topographie, hydraulique locale, représentativité de la station).
 */
object ThresholdStats {
    const val SECONDS_PER_DAY = 86_400.0

    fun analyse(
        daily: List<DailyValue>,
        threshold: Double,
        above: Boolean,
        from: LocalDate? = null,
        to: LocalDate? = null,
        /** Mois retenus (1..12) ; null = toute l'année. */
        months: Set<Int>? = null,
    ): ThresholdAnalysis {
        val days = Interannual.usable(daily).filter { d ->
            (from == null || !d.day.isBefore(from)) && (to == null || !d.day.isAfter(to)) &&
                (months == null || d.day.monthValue in months)
        }
        fun matches(v: Double) = if (above) v > threshold else v < threshold

        val episodes = ArrayList<ThresholdEpisode>()
        var start: DailyValue? = null
        var prev: DailyValue? = null
        var extreme = 0.0
        var deficit = 0.0
        fun close() {
            val s = start ?: return
            episodes += ThresholdEpisode(s.day, prev!!.day, extreme, if (above) null else deficit * SECONDS_PER_DAY)
            start = null
        }
        for (d in days) {
            val contiguous = prev?.let { ChronoUnit.DAYS.between(it.day, d.day) == 1L } ?: false
            if (start != null && !contiguous) close()
            if (matches(d.value)) {
                if (start == null) { start = d; extreme = d.value; deficit = 0.0 }
                extreme = if (above) maxOf(extreme, d.value) else minOf(extreme, d.value)
                if (!above) deficit += threshold - d.value
            } else if (start != null) {
                close()
            }
            prev = d
        }
        close()

        val byYear = days.groupBy { it.day.year }.toSortedMap().map { (y, l) ->
            val eps = episodes.filter { it.start.year == y }
            YearThreshold(
                year = y,
                daysMeasured = l.size,
                daysMatching = l.count { matches(it.value) },
                episodes = eps.size,
                longest = eps.maxOfOrNull { it.days } ?: 0,
                deficitM3 = if (above) null else l.filter { matches(it.value) }.sumOf { (threshold - it.value) * SECONDS_PER_DAY },
            )
        }
        val byMonth = (1..12).map { m ->
            val l = days.filter { it.day.monthValue == m }
            if (l.isEmpty()) null else l.count { matches(it.value) }.toDouble() / l.size
        }
        return ThresholdAnalysis(
            threshold = threshold,
            above = above,
            firstDay = days.firstOrNull()?.day,
            lastDay = days.lastOrNull()?.day,
            daysMeasured = days.size,
            daysMatching = days.count { matches(it.value) },
            episodes = episodes,
            byYear = byYear,
            byMonth = byMonth,
        )
    }
}
