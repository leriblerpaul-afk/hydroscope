package fr.hydroscope.core.model

import java.time.Instant
import java.time.LocalDate

/** Grandeur physique, avec son unité normalisée dans HydroScope. */
enum class Quantity(val symbol: String, val unit: MeasureUnit, val label: String) {
    DISCHARGE("Q", MeasureUnit.CUBIC_METERS_PER_SECOND, "Débit"),
    HEIGHT("H", MeasureUnit.METERS, "Hauteur"),
}

enum class MeasureUnit(val symbol: String) {
    CUBIC_METERS_PER_SECOND("m³/s"),
    LITERS_PER_SECOND("l/s"),
    METERS("m"),
    MILLIMETERS("mm"),
}

/** Nature temporelle d'une valeur : on ne compare jamais deux natures différentes sans le signaler. */
enum class Aggregation(val label: String) {
    INSTANTANEOUS("Valeur instantanée"),
    ROLLING_24H_MEAN("Moyenne glissante sur 24 h"),
    DAILY_MEAN("Moyenne journalière"),
    MONTHLY_MEAN("Moyenne mensuelle"),
    DAILY_MAX_INSTANT("Maximum instantané journalier"),
    DAILY_MIN_INSTANT("Minimum instantané journalier"),
    MONTHLY_MAX_INSTANT("Maximum instantané mensuel"),
    MONTHLY_MIN_INSTANT("Minimum instantané mensuel"),
}

/** Code d'une nomenclature (Sandre) avec le libellé fourni par le producteur. */
data class CodedValue(val code: Int, val label: String?)

/**
 * Observation normalisée. [value] est dans l'unité normalisée de [quantity] ; la valeur
 * et l'unité d'origine sont conservées pour la traçabilité.
 */
data class Observation(
    val provider: DataProvider,
    val stationCode: String,
    val quantity: Quantity,
    val aggregation: Aggregation,
    /** Instant de l'observation (UTC). Pour une valeur journalière : minuit UTC du jour. */
    val time: Instant,
    val value: Double,
    val originalValue: Double,
    val originalUnit: MeasureUnit,
    val qualification: CodedValue? = null,
    val status: CodedValue? = null,
    val method: CodedValue? = null,
    val continuity: CodedValue? = null,
    val producedAt: Instant? = null,
    val acquiredAt: Instant,
)

/** Point d'une série instantanée (unité normalisée). */
data class TimePoint(val time: Instant, val value: Double)

/** Valeur journalière (unité normalisée). */
data class DailyValue(
    val day: LocalDate,
    val value: Double,
    val qualificationCode: Int? = null,
    val statusCode: Int? = null,
)

fun Observation.toTimePoint() = TimePoint(time, value)
