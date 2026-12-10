package fr.hydroscope.data.hubeau

import fr.hydroscope.core.model.Aggregation
import fr.hydroscope.core.model.MeasureUnit
import fr.hydroscope.core.model.Quantity

/** Grandeurs élaborées documentées par Hub'Eau (page api-hydrometrie, vérifiée le 10/12/2026). */
enum class ElabQuantity(val code: String, val quantity: Quantity, val aggregation: Aggregation, val unit: MeasureUnit) {
    QMNJ("QmnJ", Quantity.DISCHARGE, Aggregation.DAILY_MEAN, MeasureUnit.LITERS_PER_SECOND),
    QMM("QmM", Quantity.DISCHARGE, Aggregation.MONTHLY_MEAN, MeasureUnit.LITERS_PER_SECOND),
    QIXNJ("QIXnJ", Quantity.DISCHARGE, Aggregation.DAILY_MAX_INSTANT, MeasureUnit.LITERS_PER_SECOND),
    QINNJ("QINnJ", Quantity.DISCHARGE, Aggregation.DAILY_MIN_INSTANT, MeasureUnit.LITERS_PER_SECOND),
    QIXM("QIXM", Quantity.DISCHARGE, Aggregation.MONTHLY_MAX_INSTANT, MeasureUnit.LITERS_PER_SECOND),
    QINM("QINM", Quantity.DISCHARGE, Aggregation.MONTHLY_MIN_INSTANT, MeasureUnit.LITERS_PER_SECOND),
    HIXNJ("HIXnJ", Quantity.HEIGHT, Aggregation.DAILY_MAX_INSTANT, MeasureUnit.MILLIMETERS),
    HIXM("HIXM", Quantity.HEIGHT, Aggregation.MONTHLY_MAX_INSTANT, MeasureUnit.MILLIMETERS),
}

/** Conversion explicite vers les unités normalisées (m³/s, m). */
object Units {
    fun toNormalized(value: Double, unit: MeasureUnit): Double = when (unit) {
        MeasureUnit.LITERS_PER_SECOND, MeasureUnit.MILLIMETERS -> value / 1000.0
        MeasureUnit.CUBIC_METERS_PER_SECOND, MeasureUnit.METERS -> value
    }

    /** Unité d'origine des observations temps réel Hub'Eau. */
    fun trUnit(q: Quantity): MeasureUnit = when (q) {
        Quantity.DISCHARGE -> MeasureUnit.LITERS_PER_SECOND
        Quantity.HEIGHT -> MeasureUnit.MILLIMETERS
    }
}
