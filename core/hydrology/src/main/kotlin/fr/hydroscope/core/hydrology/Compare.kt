package fr.hydroscope.core.hydrology

import fr.hydroscope.core.model.i18n.tr
import fr.hydroscope.core.model.DailyValue
import java.time.LocalDate
import kotlin.math.sqrt

enum class CompareScale(val label: String, val unit: String) {
    RAW(tr("Débit", "Flow"), "m³/s"),
    MODULE(tr("Débit ÷ module", "Flow ÷ mean annual flow"), tr("× module", "× mean flow")),
    SPECIFIC(tr("Débit spécifique", "Specific flow"), "l/s/km²"),
}

/** Décalage pour lequel la station comparée ressemble le plus à la référence (corrélation des débits journaliers). */
data class LagResult(
    /** > 0 : la station comparée réagit [lagDays] jours APRÈS la référence ; < 0 : avant. */
    val lagDays: Int,
    val correlation: Double,
    val overlapDays: Int,
)

/**
 * Comparateur multistation (feuille de route V1.1). Débits seulement : les hauteurs de stations
 * différentes ne sont pas comparables (zéros d'échelle différents).
 */
object Compare {
    const val MIN_OVERLAP = 365

    /** Série mise à l'échelle ; null si l'échelle n'est pas calculable (module ou surface inconnus). */
    fun scaled(daily: List<DailyValue>, scale: CompareScale, module: Double?, areaKm2: Double?): List<DailyValue>? {
        val clean = Interannual.usable(daily)
        return when (scale) {
            CompareScale.RAW -> clean
            CompareScale.MODULE -> module?.takeIf { it > 0 }?.let { m -> clean.map { it.copy(value = it.value / m) } }
            CompareScale.SPECIFIC -> areaKm2?.takeIf { it > 0 }?.let { a -> clean.map { it.copy(value = it.value * 1000.0 / a) } }
        }
    }

    /**
     * Décalage (en jours, de −[maxLag] à +[maxLag]) qui maximise la corrélation entre la référence
     * au jour t et la station comparée au jour t + décalage. Corrélation sur les logarithmes (les
     * crues ne dominent pas tout). null si moins de [MIN_OVERLAP] jours communs.
     */
    fun lag(reference: List<DailyValue>, other: List<DailyValue>, maxLag: Int = 10, from: LocalDate? = null): LagResult? {
        val ref = Interannual.usable(reference).filter { it.value > 0 && (from == null || !it.day.isBefore(from)) }
            .associate { it.day.toEpochDay() to kotlin.math.ln(it.value) }
        val oth = Interannual.usable(other).filter { it.value > 0 }.associate { it.day.toEpochDay() to kotlin.math.ln(it.value) }
        var best: LagResult? = null
        for (k in -maxLag..maxLag) {
            val xs = ArrayList<Double>()
            val ys = ArrayList<Double>()
            for ((d, x) in ref) {
                val y = oth[d + k] ?: continue
                xs += x; ys += y
            }
            if (xs.size < MIN_OVERLAP) continue
            val r = pearson(xs, ys) ?: continue
            if (best == null || r > best.correlation) best = LagResult(k, r, xs.size)
        }
        return best
    }

    fun pearson(x: List<Double>, y: List<Double>): Double? {
        val n = x.size
        if (n < 3) return null
        val mx = x.average(); val my = y.average()
        var sxy = 0.0; var sxx = 0.0; var syy = 0.0
        for (i in 0 until n) {
            val dx = x[i] - mx; val dy = y[i] - my
            sxy += dx * dy; sxx += dx * dx; syy += dy * dy
        }
        if (sxx <= 0 || syy <= 0) return null
        return sxy / sqrt(sxx * syy)
    }
}
