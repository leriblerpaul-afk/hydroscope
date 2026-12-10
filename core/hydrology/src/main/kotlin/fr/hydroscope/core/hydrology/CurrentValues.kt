package fr.hydroscope.core.hydrology

import fr.hydroscope.core.model.Aggregation
import fr.hydroscope.core.model.TimePoint
import java.time.Duration
import java.time.Instant

/** Valeur actuelle retenue pour la comparaison saisonnière, avec sa nature exacte. */
data class CurrentValue(val value: Double, val aggregation: Aggregation, val time: Instant, val coverage: Double?)

object CurrentValues {
    /** Couverture minimale de la fenêtre de 24 h pour utiliser la moyenne glissante. */
    const val MIN_COVERAGE_24H = 0.75

    /**
     * Pour comparer aux débits moyens journaliers, on utilise de préférence la moyenne glissante sur
     * 24 h des mesures instantanées ; à défaut (trop de lacunes), la dernière valeur instantanée,
     * en signalant la différence de nature.
     */
    fun forSeasonalComparison(series: List<TimePoint>): CurrentValue? {
        val clean = SeriesTools.sortedClean(series)
        val last = clean.lastOrNull() ?: return null
        val mean = SeriesTools.timeWeightedMean(clean, Duration.ofHours(24))
        return if (mean != null && mean.coverage >= MIN_COVERAGE_24H) {
            CurrentValue(mean.mean, Aggregation.ROLLING_24H_MEAN, last.time, mean.coverage)
        } else {
            CurrentValue(last.value, Aggregation.INSTANTANEOUS, last.time, null)
        }
    }
}
