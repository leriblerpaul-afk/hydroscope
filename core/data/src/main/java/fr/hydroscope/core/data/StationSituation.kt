package fr.hydroscope.core.data

import fr.hydroscope.core.common.Freshness
import fr.hydroscope.core.hydrology.CurrentValue
import fr.hydroscope.core.hydrology.CurrentValues
import fr.hydroscope.core.hydrology.SeasonalAssessment
import fr.hydroscope.core.hydrology.SeasonalIndex
import fr.hydroscope.core.hydrology.TrendAnalysis
import fr.hydroscope.core.hydrology.TrendEngine
import fr.hydroscope.core.model.Aggregation
import fr.hydroscope.core.model.DailyValue
import fr.hydroscope.core.model.Quantity
import fr.hydroscope.core.model.TimePoint
import java.time.Instant
import java.time.ZoneId

/** Situation calculée d'une grandeur (débit ou hauteur) à partir des seules données réelles disponibles. */
data class QuantitySituation(
    val quantity: Quantity,
    val series: List<TimePoint>,
    val latest: TimePoint?,
    val freshness: Freshness?,
    val trend: TrendAnalysis?,
    /** Uniquement pour le débit. */
    val seasonal: SeasonalAssessment?,
    val seasonalCurrent: CurrentValue?,
)

object SituationCalculator {
    fun compute(
        quantity: Quantity,
        series: List<TimePoint>,
        daily: List<DailyValue>,
        now: Instant,
        zone: ZoneId,
    ): QuantitySituation {
        val sorted = series.sortedBy { it.time }
        val latest = sorted.lastOrNull()
        val trend = TrendEngine.analyze(quantity, sorted)
        var current: CurrentValue? = null
        val seasonal = if (quantity == Quantity.DISCHARGE && latest != null && daily.isNotEmpty()) {
            current = CurrentValues.forSeasonalComparison(sorted)
            val c = current
            SeasonalIndex.assess(
                quantity = quantity,
                date = latest.time.atZone(zone).toLocalDate(),
                currentValue = c?.value,
                currentAggregation = c?.aggregation ?: Aggregation.INSTANTANEOUS,
                history = daily,
            )
        } else {
            null
        }
        return QuantitySituation(
            quantity = quantity,
            series = sorted,
            latest = latest,
            freshness = latest?.let { Freshness.of(it.time, now) },
            trend = trend,
            seasonal = seasonal,
            seasonalCurrent = current,
        )
    }
}
