package fr.hydroscope.core.hydrology

import fr.hydroscope.core.model.i18n.tr
import fr.hydroscope.core.model.DailyValue
import java.time.LocalDate
import java.time.Year
import java.time.YearMonth
import kotlin.math.abs
import kotlin.math.min

/**
 * Statistiques hydrologiques « à la Débits Doubs-Loue » (module, étiages, crues, débits classés),
 * calculées uniquement à partir des chroniques réelles publiées par le producteur. Aucune valeur
 * n'est inventée : chaque grandeur vaut null quand les données ne suffisent pas.
 */
data class StatPeriod(val firstYear: Int, val lastYear: Int, val years: Int) {
    val label: String get() = if (years == 0) tr("aucune année complète", "no complete year") else tr("$firstYear–$lastYear, $years an${if (years > 1) "s" else ""}", "$firstYear–$lastYear, $years year${if (years > 1) "s" else ""}")
}

data class ReturnValue(
    val period: Int,
    val value: Double,
    val low: Double? = null,
    val high: Double? = null,
    /** Période de retour supérieure à deux fois la longueur de la chronique. */
    val extrapolated: Boolean = false,
)

data class LowFlowStats(
    val period: StatPeriod,
    val qmnaByYear: Map<Int, Double>,
    val qmna2: Double?,
    val qmna5: Double?,
    val vcn3: List<ReturnValue>,
    val vcn10: List<ReturnValue>,
)

data class FloodStats(
    /** « QJXA » (maxima des débits journaliers) ou « QIXA » (maxima instantanés). */
    val kind: String,
    val period: StatPeriod,
    val annualMax: Map<Int, Double>,
    val quantiles: List<ReturnValue>,
)

data class DurationStats(
    /** (pourcentage du temps, valeur dépassée ce pourcentage du temps). */
    val table: List<Pair<Int, Double>>,
    /** Courbe des valeurs classées : (pourcentage de dépassement, valeur). */
    val curve: List<Pair<Double, Double>>,
    val count: Int,
)

data class DischargeStats(
    val period: StatPeriod,
    val module: Double?,
    /** Débits mensuels moyens interannuels, janvier → décembre (null si aucun mois exploitable). */
    val monthlyMeans: List<Double?>,
    val lowFlow: LowFlowStats?,
    val floodDaily: FloodStats?,
    val floodInstant: FloodStats?,
    val duration: DurationStats?,
    val firstDate: LocalDate?,
    val lastDate: LocalDate?,
    val valueCount: Int,
    /** Part des valeurs journalières au statut « validé » (16). */
    val validatedShare: Double?,
)

data class HeightStats(
    val period: StatPeriod,
    val annualMax: Map<Int, Double>,
    val maxValue: Double?,
    val maxDate: LocalDate?,
    val meanAnnualMax: Double?,
    val duration: DurationStats?,
    val firstDate: LocalDate?,
    val lastDate: LocalDate?,
)

/** Débit actuel replacé dans la chronique. */
data class FlowSituation(
    /** Part du temps où ce débit est dépassé (0–1), toutes saisons. */
    val exceedanceGlobal: Double,
    /** Même chose sur ±15 jours autour de la date du jour ; null si moins de 60 valeurs. */
    val exceedanceSeason: Double?,
    /** Rapport au module. */
    val ratioToModule: Double?,
)

/**
 * État hydrologique calculé (repère statistique HydroScope, jamais une vigilance officielle).
 * Couleurs propres, distinctes du jaune / orange / rouge de Vigicrues.
 */
enum class FlowState(val label: String, val description: String) {
    BELOW_QMNA5(tr("sous QMNA5", "below QMNA5"), tr("Débit inférieur au débit mensuel sec de fréquence quinquennale (QMNA5).", "Flow below the 5-year dry monthly flow (QMNA5).")),
    LOW(tr("basses eaux", "low water"), tr("Débit dépassé plus de 75 % du temps.", "Flow exceeded more than 75% of the time.")),
    NORMAL("normal", tr("Débit compris entre les valeurs dépassées 75 % et 10 % du temps.", "Flow between the values exceeded 75% and 10% of the time.")),
    HIGH(tr("hautes eaux", "high water"), tr("Débit dépassé moins de 10 % du temps.", "Flow exceeded less than 10% of the time.")),
    FLOOD(tr("> crue biennale", "> 2-year flood"), tr("Débit supérieur à la crue de période de retour 2 ans calculée.", "Flow above the calculated 2-year return period flood.")),
}

/** Valeurs de référence retenues pour les repères et les lignes des graphiques. */
data class RefValues(
    val module: Double?,
    val qmna5: Double?,
    val q2: Double?,
    val q5: Double?,
    val q10: Double?,
    /** Débit dépassé 75 % du temps (limite des basses eaux). */
    val q75: Double?,
    /** Débit dépassé 10 % du temps (limite des hautes eaux). */
    val q10pct: Double?,
) {
    val isEmpty: Boolean get() = listOf(module, qmna5, q2, q5, q10, q75, q10pct).all { it == null }
}

object HydroStats {
    const val MAX_MISSING = 0.10

    /**
     * Seuils de validité scientifique (cahier des charges V1.0 § 19) : en dessous, la valeur n'est
     * pas calculée et l'application affiche « Données insuffisantes pour le calcul ».
     * - module, moyennes mensuelles, débits classés, situation saisonnière, QMNA2, VCN biennaux : 5 années complètes ;
     * - QMNA5 et VCN quinquennaux : 10 années exploitables ;
     * - crues : 5 maxima annuels au moins, et aucune période de retour au-delà de 2 × le nombre d'années.
     */
    const val MIN_YEARS = 5
    const val MIN_YEARS_RARE = 10
    val INSUFFICIENT: String get() = fr.hydroscope.core.model.i18n.tr("Données insuffisantes pour le calcul", "Not enough data for the calculation")
    val RETURN_PERIODS = listOf(2, 5, 10, 20, 50)
    val DURATION_PERCENTS = listOf(10, 25, 50, 75, 90, 95)

    /** Qualification Sandre « incorrecte » : valeur exclue des statistiques. */
    private const val QUALIF_INCORRECT = 8
    private const val STATUS_VALIDATED = 16

    private fun usable(values: List<DailyValue>): List<DailyValue> =
        values.filter { it.qualificationCode != QUALIF_INCORRECT && !it.value.isNaN() }
            .distinctBy { it.day }
            .sortedBy { it.day }

    /** Années civiles terminées (avant [currentYear]) avec au plus 10 % de jours manquants. */
    fun completeYears(
        values: List<DailyValue>,
        currentYear: Int,
        maxMissing: Double = MAX_MISSING,
    ): Map<Int, List<DailyValue>> =
        values.distinctBy { it.day }
            .groupBy { it.day.year }
            .filter { (year, list) ->
                if (year >= currentYear) return@filter false
                val days = if (Year.isLeap(year.toLong())) 366 else 365
                list.size >= days * (1 - maxMissing)
            }
            .mapValues { (_, l) -> l.sortedBy { it.day } }
            .toSortedMap()

    fun periodOf(years: Collection<Int>): StatPeriod =
        if (years.isEmpty()) StatPeriod(0, 0, 0) else StatPeriod(years.min(), years.max(), years.size)

    /** Moyenne mensuelle si au moins 80 % des jours du mois sont présents. */
    fun monthlyMeansOfYear(year: Int, list: List<DailyValue>): Map<Int, Double> =
        list.groupBy { it.day.monthValue }.mapNotNull { (m, l) ->
            val days = YearMonth.of(year, m).lengthOfMonth()
            if (l.size >= days * 0.8) m to l.map { it.value }.average() else null
        }.toMap()

    /** Minimum annuel des moyennes glissantes sur [window] jours consécutifs (les trous coupent la fenêtre). */
    fun vcn(list: List<DailyValue>, window: Int): Double? {
        val sorted = list.sortedBy { it.day }
        var best: Double? = null
        var runStart = 0
        var sum = 0.0
        for (i in sorted.indices) {
            if (i > 0 && sorted[i].day != sorted[i - 1].day.plusDays(1)) {
                runStart = i
                sum = 0.0
            }
            sum += sorted[i].value
            if (i - runStart + 1 > window) sum -= sorted[i - window].value
            if (i - runStart + 1 >= window) {
                val m = sum / window
                best = if (best == null) m else min(best, m)
            }
        }
        return best
    }

    private fun lowReturn(values: List<Double>): List<ReturnValue> {
        if (values.size < MIN_YEARS) return emptyList()
        val fit = Distributions.fitLogNormal(values) ?: return emptyList()
        return listOf(2, 5)
            .filter { t -> values.size >= if (t >= 5) MIN_YEARS_RARE else MIN_YEARS }
            .map { ReturnValue(it, fit.lowFlow(it)) }
    }

    fun lowFlow(byYear: Map<Int, List<DailyValue>>): LowFlowStats? {
        if (byYear.isEmpty()) return null
        val qmna = byYear.mapNotNull { (y, l) ->
            val months = monthlyMeansOfYear(y, l)
            if (months.size >= 10) y to months.values.min() else null
        }.toMap().toSortedMap()
        val fit = if (qmna.size >= MIN_YEARS) Distributions.fitLogNormal(qmna.values.toList()) else null
        val vcn3 = byYear.values.mapNotNull { vcn(it, 3) }
        val vcn10 = byYear.values.mapNotNull { vcn(it, 10) }
        return LowFlowStats(
            period = periodOf(qmna.keys),
            qmnaByYear = qmna,
            qmna2 = fit?.lowFlow(2),
            qmna5 = fit?.takeIf { qmna.size >= MIN_YEARS_RARE }?.lowFlow(5),
            vcn3 = lowReturn(vcn3),
            vcn10 = lowReturn(vcn10),
        )
    }

    fun flood(kind: String, byYear: Map<Int, List<DailyValue>>): FloodStats? {
        if (byYear.isEmpty()) return null
        val maxima = byYear.mapValues { (_, l) -> l.maxOf { it.value } }.toSortedMap()
        val fit = Distributions.fitGumbel(maxima.values.toList())
        val n = maxima.size
        // Jamais d'extrapolation au-delà de 2 × n années : la valeur n'est pas produite.
        val q = fit?.let { g ->
            RETURN_PERIODS.filter { t -> t <= 2 * n }.map { t ->
                val v = g.quantile(t)
                val se = g.standardError(t)
                ReturnValue(t, v, (v - 1.96 * se).coerceAtLeast(0.0), v + 1.96 * se, extrapolated = t > 2 * n)
            }
        } ?: emptyList()
        return FloodStats(kind, periodOf(maxima.keys), maxima, q)
    }

    fun duration(values: List<Double>): DurationStats? {
        if (values.isEmpty()) return null
        val sorted = values.sorted()
        val table = DURATION_PERCENTS.map { p -> p to Distributions.quantileSorted(sorted, 1 - p / 100.0) }
        val curve = (0..100).map { p -> p.toDouble() to Distributions.quantileSorted(sorted, 1 - p / 100.0) }
        return DurationStats(table, curve, sorted.size)
    }

    /**
     * Statistiques de débit à partir des débits moyens journaliers (QmnJ, m³/s) et, si disponibles,
     * des débits instantanés maximaux journaliers (QIXnJ, m³/s).
     */
    fun discharge(daily: List<DailyValue>, instantMax: List<DailyValue> = emptyList(), today: LocalDate = LocalDate.now()): DischargeStats {
        val clean = usable(daily)
        val byYear = completeYears(clean, today.year)
        val annualMeans = byYear.values.map { l -> l.map { it.value }.average() }
        val module = if (annualMeans.size < MIN_YEARS) null else annualMeans.average()

        val monthly = Array(12) { mutableListOf<Double>() }
        byYear.forEach { (y, l) -> monthlyMeansOfYear(y, l).forEach { (m, v) -> monthly[m - 1] += v } }

        val usedValues = byYear.values.flatten().map { it.value }
        return DischargeStats(
            period = periodOf(byYear.keys),
            module = module,
            monthlyMeans = monthly.map { if (it.size < MIN_YEARS) null else it.average() },
            lowFlow = lowFlow(byYear),
            floodDaily = flood("QJXA", byYear),
            floodInstant = flood("QIXA", completeYears(usable(instantMax), today.year)),
            duration = if (byYear.size >= MIN_YEARS) duration(usedValues) else null,
            firstDate = clean.firstOrNull()?.day,
            lastDate = clean.lastOrNull()?.day,
            valueCount = clean.size,
            validatedShare = if (clean.isEmpty()) null else clean.count { it.statusCode == STATUS_VALIDATED }.toDouble() / clean.size,
        )
    }

    /** Statistiques simples de hauteur à partir des hauteurs maximales journalières (HIXnJ, m). */
    fun height(dailyMax: List<DailyValue>, today: LocalDate = LocalDate.now()): HeightStats {
        val clean = usable(dailyMax)
        val byYear = completeYears(clean, today.year)
        val maxima = byYear.mapValues { (_, l) -> l.maxOf { it.value } }.toSortedMap()
        val record = clean.maxByOrNull { it.value }
        return HeightStats(
            period = periodOf(byYear.keys),
            annualMax = maxima,
            maxValue = record?.value,
            maxDate = record?.day,
            meanAnnualMax = if (maxima.isEmpty()) null else maxima.values.average(),
            duration = duration(clean.map { it.value }),
            firstDate = clean.firstOrNull()?.day,
            lastDate = clean.lastOrNull()?.day,
        )
    }

    /** Part des valeurs strictement supérieures à [q]. */
    fun exceedance(values: List<Double>, q: Double): Double =
        if (values.isEmpty()) Double.NaN else values.count { it > q }.toDouble() / values.size

    private fun circularDayDistance(a: Int, b: Int): Int {
        val d = abs(a - b)
        return min(d, 366 - d)
    }

    fun situation(daily: List<DailyValue>, q: Double, today: LocalDate, module: Double?): FlowSituation? {
        val clean = usable(daily)
        if (clean.isEmpty()) return null
        // Situation saisonnière : seulement sur une chronique représentative (5 années complètes).
        if (completeYears(clean, today.year).size < MIN_YEARS) return null
        val all = clean.map { it.value }
        val doy = today.dayOfYear
        val season = clean.filter { circularDayDistance(it.day.dayOfYear, doy) <= 15 }.map { it.value }
        return FlowSituation(
            exceedanceGlobal = exceedance(all, q),
            exceedanceSeason = if (season.size >= 60) exceedance(season, q) else null,
            ratioToModule = module?.takeIf { it > 0 }?.let { q / it },
        )
    }

    /** Repères retenus : crues instantanées si disponibles, sinon journalières. */
    fun refValues(s: DischargeStats?): RefValues {
        val flood = s?.floodInstant?.takeIf { it.quantiles.isNotEmpty() } ?: s?.floodDaily
        fun q(t: Int) = flood?.quantiles?.firstOrNull { it.period == t }?.value
        return RefValues(
            module = s?.module,
            qmna5 = s?.lowFlow?.qmna5,
            q2 = q(2),
            q5 = q(5),
            q10 = q(10),
            q75 = s?.duration?.table?.firstOrNull { it.first == 75 }?.second,
            q10pct = s?.duration?.table?.firstOrNull { it.first == 10 }?.second,
        )
    }

    /** null tant que les repères nécessaires ne sont pas calculés. */
    fun classify(q: Double, ref: RefValues): FlowState? {
        ref.q2?.let { if (q >= it) return FlowState.FLOOD }
        ref.qmna5?.let { if (q < it) return FlowState.BELOW_QMNA5 }
        ref.q10pct?.let { if (q > it) return FlowState.HIGH }
        ref.q75?.let { if (q < it) return FlowState.LOW }
        return if (ref.q10pct != null || ref.q75 != null) FlowState.NORMAL else null
    }
}
