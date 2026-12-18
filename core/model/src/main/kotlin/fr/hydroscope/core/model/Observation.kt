package fr.hydroscope.core.model

import fr.hydroscope.core.model.i18n.tr
import java.time.Instant
import java.time.LocalDate

/** Grandeur physique, avec son unité normalisée dans HydroScope. */
enum class Quantity(val symbol: String, val unit: MeasureUnit, val label: String) {
    DISCHARGE("Q", MeasureUnit.CUBIC_METERS_PER_SECOND, tr("Débit", "Flow")),
    HEIGHT("H", MeasureUnit.METERS, tr("Hauteur", "Level")),
}

enum class MeasureUnit(val symbol: String) {
    CUBIC_METERS_PER_SECOND("m³/s"),
    LITERS_PER_SECOND("l/s"),
    METERS("m"),
    MILLIMETERS("mm"),
}

/** Nature temporelle d'une valeur : on ne compare jamais deux natures différentes sans le signaler. */
enum class Aggregation(val label: String) {
    INSTANTANEOUS(tr("Valeur instantanée", "Instantaneous value")),
    ROLLING_24H_MEAN(tr("Moyenne glissante sur 24 h", "24-hour rolling mean")),
    DAILY_MEAN(tr("Moyenne journalière", "Daily mean")),
    MONTHLY_MEAN(tr("Moyenne mensuelle", "Monthly mean")),
    DAILY_MAX_INSTANT(tr("Maximum instantané journalier", "Daily instantaneous maximum")),
    DAILY_MIN_INSTANT(tr("Minimum instantané journalier", "Daily instantaneous minimum")),
    MONTHLY_MAX_INSTANT(tr("Maximum instantané mensuel", "Monthly instantaneous maximum")),
    MONTHLY_MIN_INSTANT(tr("Minimum instantané mensuel", "Monthly instantaneous minimum")),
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
