package fr.hydroscope.core.hydrology

import fr.hydroscope.core.model.i18n.tr
import fr.hydroscope.core.common.FrenchDates
import fr.hydroscope.core.model.Aggregation
import fr.hydroscope.core.model.DailyValue
import fr.hydroscope.core.model.Quantity
import java.time.LocalDate
import java.time.Month
import java.time.temporal.ChronoUnit

/**
 * Situation hydrologique saisonnière : indicateur propre à HydroScope, PAS une vigilance officielle.
 * Bornes : P < 5 ; 5 ≤ P < 20 ; 20 ≤ P < 35 ; 35 ≤ P ≤ 65 ; 65 < P ≤ 80 ; 80 < P ≤ 95 ; P > 95.
 */
enum class SeasonalClass(val label: String, val shortLabel: String) {
    EXCEPTIONALLY_LOW(tr("Exceptionnellement basse", "Exceptionally low"), tr("Exc. basse", "Exc. low")),
    VERY_LOW(tr("Très basse", "Very low"), tr("Très basse", "Very low")),
    LOW(tr("Basse", "Low"), tr("Basse", "Low")),
    NORMAL(tr("Habituelle", "Usual"), tr("Habituelle", "Usual")),
    HIGH(tr("Élevée", "High"), tr("Élevée", "High")),
    VERY_HIGH(tr("Très élevée", "Very high"), tr("Très élevée", "Very high")),
    EXCEPTIONALLY_HIGH(tr("Exceptionnellement élevée", "Exceptionally high"), tr("Exc. élevée", "Exc. high")),
    ;

    companion object {
        fun fromPercentile(p: Double): SeasonalClass = when {
            p < 5.0 -> EXCEPTIONALLY_LOW
            p < 20.0 -> VERY_LOW
            p < 35.0 -> LOW
            p <= 65.0 -> NORMAL
            p <= 80.0 -> HIGH
            p <= 95.0 -> VERY_HIGH
            else -> EXCEPTIONALLY_HIGH
        }
    }
}

/** Robustesse statistique, selon le nombre d'années de référence. */
enum class Robustness(val label: String) {
    LOW(tr("Faible (10 à 19 ans de référence)", "Low (10 to 19 reference years)")),
    MEDIUM(tr("Moyenne (20 à 29 ans de référence)", "Medium (20 to 29 reference years)")),
    HIGH(tr("Bonne (30 ans ou plus de référence)", "Good (30 or more reference years)")),
}

data class SeasonalConfig(
    /** Demi-largeur de la fenêtre calendaire glissante (± jours autour de la date). */
    val halfWindowDays: Int = 15,
    /** Nombre minimal d'années complètes avant de produire une classification. */
    val minYears: Int = 10,
    /** Part minimale de jours valides dans la fenêtre pour qu'une année soit retenue. */
    val minYearCoverage: Double = 0.8,
    /** Codes de qualification exclus (8 = « Incorrecte » dans Hub'Eau). */
    val excludedQualifications: Set<Int> = setOf(8),
)

sealed interface SeasonalAssessment {
    data class Available(
        val percentile: Double,
        val seasonalClass: SeasonalClass,
        val currentValue: Double,
        val currentAggregation: Aggregation,
        val median: Double,
        /** Quantiles de la distribution saisonnière : clé = probabilité (0,05 ; 0,20 ; …). */
        val quantiles: Map<Double, Double>,
        val min: Double,
        val max: Double,
        val referenceFirstYear: Int,
        val referenceLastYear: Int,
        val yearCount: Int,
        val valueCount: Int,
        val windowHalfDays: Int,
        val robustness: Robustness,
        /** Part des valeurs de référence au statut « validée » (code 16), si connue. */
        val validatedShare: Double?,
        /** Vrai si la valeur actuelle n'est pas une moyenne journalière (comparaison approchée). */
        val approximateComparison: Boolean,
    ) : SeasonalAssessment {
        val deviationFromMedian: Double get() = currentValue - median
        val relativeDeviationFromMedian: Double? get() = if (median > 0.0) (currentValue - median) / median else null
    }

    data class Unavailable(val reason: Reason, val yearCount: Int = 0) : SeasonalAssessment {
        enum class Reason(val message: String) {
            NO_CURRENT_VALUE(tr("Aucune mesure actuelle exploitable.", "No usable current measurement.")),
            INSUFFICIENT_HISTORY(tr("Chronique trop courte pour situer la valeur par rapport à la saison.", "Record too short to place the value against the season.")),
            UNSUPPORTED_QUANTITY(tr("Indicateur calculé uniquement sur les débits.", "Indicator computed on discharge only.")),
        }
    }
}

object SeasonalIndex {

    val REPORTED_QUANTILES = listOf(0.05, 0.10, 0.20, 0.35, 0.50, 0.65, 0.80, 0.90, 0.95)

    /**
     * Situe [currentValue] (débit, m³/s) observé le [date] par rapport aux débits moyens journaliers
     * historiques [history] dans une fenêtre de ± [SeasonalConfig.halfWindowDays] jours autour de la
     * même date, pour chaque année antérieure à celle de [date].
     *
     * Seules les fenêtres des années antérieures à celle de [date] sont retenues, afin que la situation
     * actuelle ne se compare pas à elle-même (une fenêtre de fin décembre peut inclure le début janvier
     * suivant, soit plus de onze mois avant [date]). Le 29 février est rapproché du 28 février les années non bissextiles.
     */
    fun assess(
        quantity: Quantity,
        date: LocalDate,
        currentValue: Double?,
        currentAggregation: Aggregation,
        history: List<DailyValue>,
        config: SeasonalConfig = SeasonalConfig(),
    ): SeasonalAssessment {
        if (quantity != Quantity.DISCHARGE) {
            return SeasonalAssessment.Unavailable(SeasonalAssessment.Unavailable.Reason.UNSUPPORTED_QUANTITY)
        }
        if (currentValue == null || currentValue.isNaN() || currentValue < 0.0) {
            return SeasonalAssessment.Unavailable(SeasonalAssessment.Unavailable.Reason.NO_CURRENT_VALUE)
        }

        val valid = history.filter { d ->
            !d.value.isNaN() && d.value >= 0.0 &&
                (d.qualificationCode == null || d.qualificationCode !in config.excludedQualifications)
        }
        val byYear = valid.groupBy { it.day.year }
        val windowDays = 2 * config.halfWindowDays + 1
        val minDays = kotlin.math.ceil(config.minYearCoverage * windowDays).toInt()

        val sample = ArrayList<DailyValue>()
        val keptYears = ArrayList<Int>()
        // Une fenêtre autour du 3 janvier déborde sur l'année précédente : on collecte par « année de
        // la date centrale » en cherchant dans l'année y et ses voisines.
        val candidateYears = byYear.keys.flatMap { listOf(it - 1, it, it + 1) }.toSortedSet()
        for (y in candidateYears) {
            if (y >= date.year) continue
            val center = sameDayInYear(date, y)
            val from = center.minusDays(config.halfWindowDays.toLong())
            val to = center.plusDays(config.halfWindowDays.toLong())
            val inWindow = (from.year..to.year).flatMap { byYear[it].orEmpty() }
                .filter { !it.day.isBefore(from) && !it.day.isAfter(to) }
                .distinctBy { it.day }
            if (inWindow.size >= minDays) {
                sample += inWindow
                keptYears += y
            }
        }

        if (keptYears.size < config.minYears) {
            return SeasonalAssessment.Unavailable(SeasonalAssessment.Unavailable.Reason.INSUFFICIENT_HISTORY, keptYears.size)
        }

        val sorted = sample.map { it.value }.toDoubleArray().also { it.sort() }
        val p = Percentiles.rank(sorted, currentValue)
        val withStatus = sample.filter { it.statusCode != null }
        val validatedShare = if (withStatus.isEmpty()) null else withStatus.count { it.statusCode == 16 }.toDouble() / withStatus.size

        return SeasonalAssessment.Available(
            percentile = p,
            seasonalClass = SeasonalClass.fromPercentile(p),
            currentValue = currentValue,
            currentAggregation = currentAggregation,
            median = Percentiles.median(sorted),
            quantiles = REPORTED_QUANTILES.associateWith { Percentiles.quantile(sorted, it) },
            min = sorted.first(),
            max = sorted.last(),
            referenceFirstYear = keptYears.min(),
            referenceLastYear = keptYears.max(),
            yearCount = keptYears.size,
            valueCount = sorted.size,
            windowHalfDays = config.halfWindowDays,
            robustness = when {
                keptYears.size >= 30 -> Robustness.HIGH
                keptYears.size >= 20 -> Robustness.MEDIUM
                else -> Robustness.LOW
            },
            validatedShare = validatedShare,
            approximateComparison = currentAggregation != Aggregation.DAILY_MEAN,
        )
    }

    private fun sameDayInYear(date: LocalDate, year: Int): LocalDate =
        if (date.month == Month.FEBRUARY && date.dayOfMonth == 29 && !java.time.Year.isLeap(year.toLong())) {
            LocalDate.of(year, 2, 28)
        } else {
            date.withYear(year)
        }

    /** Phrase grand public, descriptive, sans terme technique. */
    fun publicSentence(a: SeasonalAssessment.Available, month: Int): String {
        val ofMonth = FrenchDates.ofMonth(month)
        return when (a.seasonalClass) {
            SeasonalClass.EXCEPTIONALLY_LOW -> tr("La rivière est exceptionnellement basse pour un mois $ofMonth.", "The river is exceptionally low for the month $ofMonth.")
            SeasonalClass.VERY_LOW -> tr("La rivière est particulièrement basse pour un mois $ofMonth.", "The river is particularly low for the month $ofMonth.")
            SeasonalClass.LOW -> tr("Le débit est un peu bas pour cette période de l'année.", "The flow is a little low for this time of year.")
            SeasonalClass.NORMAL -> tr("Le débit est habituel pour cette période de l'année.", "The flow is usual for this time of year.")
            SeasonalClass.HIGH -> tr("Le débit est un peu élevé pour cette période de l'année.", "The flow is a little high for this time of year.")
            SeasonalClass.VERY_HIGH -> tr("Le débit est élevé pour la saison : il dépasse la grande majorité des débits habituellement observés à cette période.", "The flow is high for the season: it exceeds the vast majority of flows usually observed at this time.")
            SeasonalClass.EXCEPTIONALLY_HIGH -> tr("Le débit est exceptionnellement élevé pour un mois $ofMonth.", "The flow is exceptionally high for the month $ofMonth.")
        }
    }

    /** Explication de la méthode, affichée en mode expert. */
    fun methodSummary(a: SeasonalAssessment.Available): String = buildString {
        append(tr("Comparaison avec ${a.valueCount} débits moyens journaliers observés entre ", "Compared with ${a.valueCount} daily mean flows observed between "))
        append(tr("${a.referenceFirstYear} et ${a.referenceLastYear} (${a.yearCount} années), ", "${a.referenceFirstYear} and ${a.referenceLastYear} (${a.yearCount} years), "))
        append(tr("dans une fenêtre de ± ${a.windowHalfDays} jours autour de la même date. ", "within ± ${a.windowHalfDays} days of the same date. "))
        append(tr("Rang percentile calculé par la méthode du rang moyen (ex æquo, dont débits nuls, au rang moyen). ", "Percentile rank computed by the mean-rank method (ties, including zero flows, at the mean rank). "))
        if (a.approximateComparison) {
            append(tr("La valeur actuelle est une ${a.currentAggregation.label.lowercase()} et non une moyenne journalière validée : la comparaison est approchée. ", "The current value is a ${a.currentAggregation.label.lowercase()}, not a validated daily mean: the comparison is approximate. "))
        }
        append(tr("Indicateur HydroScope, distinct de toute vigilance officielle.", "HydroScope indicator, separate from any official warning."))
    }

    /** Nombre de jours entre deux dates (utilitaire de test et d'affichage). */
    internal fun daysBetween(a: LocalDate, b: LocalDate) = ChronoUnit.DAYS.between(a, b)
}
