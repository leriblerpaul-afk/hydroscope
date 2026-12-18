package fr.hydroscope.core.hydrology

import fr.hydroscope.core.model.i18n.tr
import fr.hydroscope.core.model.DailyValue
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Reprise de Débits Doubs-Loue (calculs identiques).
 *
 * Classes de niveau des nappes, sur le modèle de l'Indicateur Piézométrique Standardisé (IPS)
 * des bulletins de situation du BRGM : bornes aux quantiles 10, 20, 40, 60, 80 et 90 %
 * (soit z = ±1,28, ±0,84, ±0,25 pour une loi normale).
 */
enum class NappeClass(val label: String) {
    TRES_BAS(tr("très bas", "very low")),
    BAS(tr("bas", "low")),
    MOD_BAS(tr("modérément bas", "moderately low")),
    NORMAL(tr("autour de la normale", "around normal")),
    MOD_HAUT(tr("modérément haut", "moderately high")),
    HAUT(tr("haut", "high")),
    TRES_HAUT(tr("très haut", "very high"));

    companion object {
        fun fromZ(z: Double): NappeClass = when {
            z <= -1.28 -> TRES_BAS
            z <= -0.84 -> BAS
            z <= -0.25 -> MOD_BAS
            z < 0.25 -> NORMAL
            z < 0.84 -> MOD_HAUT
            z < 1.28 -> HAUT
            else -> TRES_HAUT
        }

        /** [p] = part des années passées où le niveau était plus bas à la même date. */
        fun fromQuantile(p: Double): NappeClass = when {
            p < 0.10 -> TRES_BAS
            p < 0.20 -> BAS
            p < 0.40 -> MOD_BAS
            p < 0.60 -> NORMAL
            p < 0.80 -> MOD_HAUT
            p < 0.90 -> HAUT
            else -> TRES_HAUT
        }
    }
}

/** Enveloppe d'un jour de l'année : quantiles 0, 10, 20, 40, 60, 80, 90 et 100 %. */
data class DayEnvelope(val q: List<Double>, val years: Int) {
    val min get() = q[0]
    val max get() = q[7]

    /** Part approximative des années plus basses que [x] (interpolation entre quantiles). */
    fun quantileOf(x: Double): Double {
        val ps = PiezoStats.ENVELOPE_P
        if (x <= q[0]) return 0.0
        if (x >= q[7]) return 1.0
        for (i in 0 until 7) {
            if (x <= q[i + 1]) {
                val span = q[i + 1] - q[i]
                val f = if (span <= 1e-12) 0.5 else (x - q[i]) / span
                return ps[i] + f * (ps[i + 1] - ps[i])
            }
        }
        return 1.0
    }
}

data class MonthRef(val mean: Double, val sd: Double, val years: Int)

data class YearExtreme(val year: Int, val value: Double, val date: String)

data class PiezoStatsResult(
    /** Années complètes (≥ 300 jours) avant l'année en cours. */
    val period: StatPeriod,
    /** Années (même incomplètes) utilisées pour l'enveloppe. */
    val referenceYears: Int,
    val mean: Double?,
    val recordMin: YearExtreme?,
    val recordMax: YearExtreme?,
    val meanAnnualAmplitude: Double?,
    /** Minimum de chaque année complète, du plus bas au plus haut. */
    val annualMinima: List<YearExtreme>,
    /** 366 jours (clé [PiezoStats.dayKey] − 1), null si pas assez d'années. */
    val envelope: List<DayEnvelope?>,
    /** Référence mensuelle (janvier → décembre) pour l'IPS. */
    val monthly: List<MonthRef?>,
    val firstDate: String?,
    val lastDate: String?,
)

/** Point d'une courbe annuelle : clé de jour (1–366) et niveau. */
data class DayPoint(val key: Int, val value: Double)

object PiezoStats {
    val ENVELOPE_P = listOf(0.0, 0.10, 0.20, 0.40, 0.60, 0.80, 0.90, 1.0)
    const val WINDOW = 7
    const val MIN_YEARS = 5
    /** Lissage des bandes : moyenne glissante circulaire sur ±5 jours (garde l'ordre des quantiles). */
    const val SMOOTH = 5

    fun smooth(env: List<DayEnvelope?>, half: Int): List<DayEnvelope?> = env.indices.map { i ->
        val e = env[i] ?: return@map null
        val neigh = (-half..half).mapNotNull { off -> env[Math.floorMod(i + off, env.size)] }
        DayEnvelope((0 until 8).map { q -> neigh.sumOf { it.q[q] } / neigh.size }, e.years)
    }

    /** Jour de l'année sur 366 positions (le 1er mars est toujours la clé 61, le 29 février la 60). */
    fun dayKey(d: LocalDate): Int {
        val doy = d.dayOfYear
        return if (!d.isLeapYear && doy >= 60) doy + 1 else doy
    }

    fun dateOfKey(key: Int, year: Int = 2024): LocalDate =
        LocalDate.ofYearDay(2024, key.coerceIn(1, 366)).withYear(year)

    private fun circular(a: Int, b: Int): Int { val d = abs(a - b); return min(d, 366 - d) }

    /**
     * Enveloppe des valeurs passées, jour par jour (fenêtre ±[WINDOW] jours, au moins [MIN_YEARS]
     * années par jour), lissée. Sert aux nappes et à la comparaison interannuelle des débits.
     */
    fun envelope(ref: List<DailyValue>): List<DayEnvelope?> {
        // Enveloppe par jour (fenêtre ±7 jours)
        val buckets = Array(367) { ArrayList<Double>() }
        val yearsByBucket = Array(367) { HashSet<Int>() }
        ref.forEach { val k = dayKey(it.day); buckets[k].add(it.value); yearsByBucket[k].add(it.day.year) }
        val raw = (1..366).map { k ->
            val vals = ArrayList<Double>()
            val years = HashSet<Int>()
            for (off in -WINDOW..WINDOW) {
                var kk = k + off
                if (kk < 1) kk += 366
                if (kk > 366) kk -= 366
                vals.addAll(buckets[kk]); years.addAll(yearsByBucket[kk])
            }
            if (years.size < MIN_YEARS) null else {
                vals.sort()
                DayEnvelope(ENVELOPE_P.map { Distributions.quantileSorted(vals, it) }, years.size)
            }
        }
        return smooth(raw, SMOOTH)
    }

    fun compute(daily: List<DailyValue>, currentYear: Int = LocalDate.now().year): PiezoStatsResult {
        val clean = daily.distinctBy { it.day }.sortedBy { it.day }
        val ref = clean.filter { it.day.year < currentYear }
        val byYear = ref.groupBy { it.day.year }

        val envelope = envelope(ref)

        // Référence mensuelle (moyennes mensuelles avec ≥ 15 jours)
        val monthlyMeans = monthlyMeans(ref)
        val monthly = (1..12).map { m ->
            val l = monthlyMeans.filterKeys { it.second == m }.values.toList()
            if (l.size < MIN_YEARS) null else {
                val mu = l.average()
                val sd = sqrt(l.sumOf { (it - mu) * (it - mu) } / (l.size - 1))
                MonthRef(mu, sd, l.size)
            }
        }

        val complete = byYear.filter { (_, l) -> l.size >= 300 }
        val minima = complete.map { (y, l) -> l.minBy { it.value }.let { YearExtreme(y, it.value, it.day.toString()) } }
            .sortedBy { it.value }
        val amplitudes = complete.values.map { l -> l.maxOf { it.value } - l.minOf { it.value } }
        val rMin = clean.minByOrNull { it.value }
        val rMax = clean.maxByOrNull { it.value }
        return PiezoStatsResult(
            period = HydroStats.periodOf(complete.keys),
            referenceYears = byYear.size,
            mean = if (ref.isEmpty()) null else ref.map { it.value }.average(),
            recordMin = rMin?.let { YearExtreme(it.day.year, it.value, it.day.toString()) },
            recordMax = rMax?.let { YearExtreme(it.day.year, it.value, it.day.toString()) },
            meanAnnualAmplitude = if (amplitudes.isEmpty()) null else amplitudes.average(),
            annualMinima = minima,
            envelope = envelope,
            monthly = monthly,
            firstDate = clean.firstOrNull()?.day?.toString(),
            lastDate = clean.lastOrNull()?.day?.toString(),
        )
    }

    /** Moyennes mensuelles (année, mois) avec au moins 15 jours de mesure. */
    fun monthlyMeans(values: List<DailyValue>): Map<Pair<Int, Int>, Double> =
        values.groupBy { it.day.year to it.day.monthValue }
            .filterValues { it.size >= 15 }
            .mapValues { (_, l) -> l.map { it.value }.average() }

    /** IPS d'un mois : écart à la moyenne du mois en écarts-types. */
    fun ipsZ(monthMean: Double, ref: MonthRef?): Double? =
        ref?.takeIf { it.sd > 1e-9 }?.let { (monthMean - it.mean) / it.sd }

    /** Courbe d'une année (pour la superposer à l'enveloppe). */
    fun yearCurve(daily: List<DailyValue>, year: Int): List<DayPoint> =
        daily.filter { it.day.year == year }.sortedBy { it.day }.map { DayPoint(dayKey(it.day), it.value) }

    /** Niveau d'une année à la même date (±3 jours). */
    fun valueAt(daily: List<DailyValue>, date: LocalDate): Double? {
        val k = dayKey(date)
        return daily.filter { it.day.year == date.year && circular(dayKey(it.day), k) <= 3 }
            .minByOrNull { circular(dayKey(it.day), k) }?.value
    }

    /** Situation d'un niveau à une date par rapport aux années passées. */
    fun classify(value: Double, date: LocalDate, stats: PiezoStatsResult): Pair<NappeClass, Double>? {
        val env = stats.envelope.getOrNull(dayKey(date) - 1) ?: return null
        val p = env.quantileOf(value)
        return NappeClass.fromQuantile(p) to p
    }
}
