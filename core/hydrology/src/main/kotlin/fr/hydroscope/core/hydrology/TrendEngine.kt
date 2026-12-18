package fr.hydroscope.core.hydrology

import fr.hydroscope.core.model.i18n.tr
import fr.hydroscope.core.common.FrenchDates
import fr.hydroscope.core.model.Quantity
import fr.hydroscope.core.model.TimePoint
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.max

enum class TrendDirection(val label: String, val arrow: String) {
    RISING_FAST(tr("Hausse rapide", "Rising fast"), "⇈"),
    RISING(tr("En hausse", "Rising"), "↗"),
    STABLE(tr("Stable", "Stable"), "→"),
    FALLING(tr("En baisse", "Falling"), "↘"),
    FALLING_FAST(tr("Baisse rapide", "Falling fast"), "⇊"),
}

enum class TrendDynamics { ACCELERATING, SLOWING, NONE }

/** Variation observée sur un horizon (jamais une prévision). */
data class HorizonChange(
    val horizon: Duration,
    val from: TimePoint,
    val to: TimePoint,
    val absolute: Double,
    /** null si la valeur de départ est trop proche de zéro, ou pour une hauteur (zéro d'échelle arbitraire). */
    val relative: Double?,
    val direction: TrendDirection,
)

data class TrendAnalysis(
    val quantity: Quantity,
    val latest: TimePoint,
    val noise: Double,
    val changes: Map<Duration, HorizonChange>,
    /** Tendance principale (6 h si disponible, sinon 1 h, sinon 24 h). */
    val main: HorizonChange?,
    val dynamics: TrendDynamics,
    /** Pic récent suivi d'une baisse : début de la décrue. */
    val recentPeak: TimePoint?,
    /** Depuis quand la valeur reste dans la bande de stabilité. */
    val stableSince: Instant?,
    /** Début de la montée en cours. */
    val riseStartedAt: Instant?,
)

/**
 * Moteur déterministe d'interprétation des tendances (documenté dans HYDROLOGICAL_METHODS.md).
 * Les seuils sont relatifs pour les débits, absolus pour les hauteurs, et toujours au moins égaux
 * à deux fois le bruit de mesure propre à la station.
 */
object TrendEngine {
    val HORIZONS: List<Duration> = listOf(
        Duration.ofHours(1), Duration.ofHours(6), Duration.ofHours(24), Duration.ofDays(7),
    )

    /** Débit plancher (m³/s) sous lequel aucune variation relative n'est calculée. */
    const val DISCHARGE_FLOOR_M3S = 0.01

    private data class Thresholds(val stable: Double, val fast: Double)

    /** Seuils relatifs (débit) par horizon : variation « stable » maximale, variation « rapide » minimale. */
    private fun dischargeThresholds(h: Duration): Thresholds = when {
        h <= Duration.ofHours(1) -> Thresholds(0.02, 0.10)
        h <= Duration.ofHours(6) -> Thresholds(0.05, 0.30)
        h <= Duration.ofHours(24) -> Thresholds(0.10, 0.50)
        else -> Thresholds(0.15, 1.00)
    }

    /** Seuils absolus (hauteur, m) par horizon. */
    private fun heightThresholds(h: Duration): Thresholds = when {
        h <= Duration.ofHours(1) -> Thresholds(0.01, 0.10)
        h <= Duration.ofHours(6) -> Thresholds(0.02, 0.30)
        h <= Duration.ofHours(24) -> Thresholds(0.05, 0.50)
        else -> Thresholds(0.10, 1.00)
    }

    /**
     * Sens de la variation entre deux mesures isolées (bulletin national : pas de série complète,
     * donc pas d'estimation du bruit). Mêmes seuils que les fiches. Débit en m³/s.
     */
    fun directionBetween(quantity: Quantity, horizon: Duration, from: Double, to: Double): TrendDirection =
        classify(quantity, horizon, to - from, from, 0.0, DISCHARGE_FLOOR_M3S)

    fun analyze(quantity: Quantity, raw: List<TimePoint>): TrendAnalysis? {
        val clean = SeriesTools.sortedClean(raw)
        if (clean.size < 2) return null
        val series = SeriesTools.median3(clean)
        val latest = series.last()
        val noise = SeriesTools.noise(series)
        val floor = dischargeFloor(series)

        val changes = HORIZONS.mapNotNull { h ->
            val tolerance = maxOf(Duration.ofMinutes(15), h.dividedBy(10))
            val start = SeriesTools.nearest(series, latest.time.minus(h), tolerance) ?: return@mapNotNull null
            if (start.time >= latest.time) return@mapNotNull null
            h to change(quantity, h, start, latest, noise, floor)
        }.toMap()

        val main = changes[Duration.ofHours(6)] ?: changes[Duration.ofHours(1)] ?: changes[Duration.ofHours(24)]

        return TrendAnalysis(
            quantity = quantity,
            latest = latest,
            noise = noise,
            changes = changes,
            main = main,
            dynamics = dynamics(quantity, series, noise, floor),
            recentPeak = recentPeak(series, noise),
            stableSince = stableSince(quantity, series, noise),
            riseStartedAt = riseStart(series, noise),
        )
    }

    private fun dischargeFloor(series: List<TimePoint>): Double {
        val values = series.map { it.value }.sorted()
        val median = values[values.size / 2]
        return max(DISCHARGE_FLOOR_M3S, 0.05 * median)
    }

    private fun change(q: Quantity, h: Duration, from: TimePoint, to: TimePoint, noise: Double, floor: Double): HorizonChange {
        val delta = to.value - from.value
        val relative = if (q == Quantity.DISCHARGE && abs(from.value) >= floor) delta / from.value else null
        val direction = classify(q, h, delta, from.value, noise, floor)
        return HorizonChange(h, from, to, delta, relative, direction)
    }

    private fun classify(q: Quantity, h: Duration, delta: Double, base: Double, noise: Double, floor: Double): TrendDirection {
        val (stableLimit, fastLimit) = when (q) {
            Quantity.DISCHARGE -> {
                val t = dischargeThresholds(h)
                val ref = max(abs(base), floor)
                (t.stable * ref) to (t.fast * ref)
            }
            Quantity.HEIGHT -> heightThresholds(h).let { it.stable to it.fast }
        }
        val stable = max(stableLimit, 2.0 * noise)
        val fast = max(fastLimit, 4.0 * noise)
        return when {
            abs(delta) <= stable -> TrendDirection.STABLE
            delta > 0 && delta >= fast -> TrendDirection.RISING_FAST
            delta > 0 -> TrendDirection.RISING
            delta <= -fast -> TrendDirection.FALLING_FAST
            else -> TrendDirection.FALLING
        }
    }

    /** Compare la variation des 3 dernières heures à celle des 3 heures précédentes. */
    private fun dynamics(q: Quantity, s: List<TimePoint>, noise: Double, floor: Double): TrendDynamics {
        val end = s.last()
        val tol = Duration.ofMinutes(20)
        val mid = SeriesTools.nearest(s, end.time.minus(Duration.ofHours(3)), tol) ?: return TrendDynamics.NONE
        val start = SeriesTools.nearest(s, end.time.minus(Duration.ofHours(6)), tol) ?: return TrendDynamics.NONE
        val recent = end.value - mid.value
        val before = mid.value - start.value
        val significant = when (q) {
            Quantity.DISCHARGE -> max(2.0 * noise, 0.02 * max(abs(mid.value), floor))
            Quantity.HEIGHT -> max(2.0 * noise, 0.01)
        }
        if (abs(recent) <= significant && abs(before) <= significant) return TrendDynamics.NONE
        // Seulement pour une évolution de même sens sur les deux périodes.
        if (recent * before <= 0) return TrendDynamics.NONE
        return when {
            abs(recent) > 1.5 * abs(before) && abs(recent) > significant -> TrendDynamics.ACCELERATING
            abs(recent) < 0.5 * abs(before) && abs(before) > significant -> TrendDynamics.SLOWING
            else -> TrendDynamics.NONE
        }
    }

    /**
     * Pic des 72 dernières heures, s'il est suivi d'une baisse nette et précédé d'une montée nette :
     * il marque le début de la décrue.
     */
    private fun recentPeak(s: List<TimePoint>, noise: Double): TimePoint? {
        val end = s.last()
        val window = s.filter { Duration.between(it.time, end.time) <= Duration.ofHours(72) }
        if (window.size < 3) return null
        val peak = window.maxBy { it.value }
        if (Duration.between(peak.time, end.time) < Duration.ofHours(1)) return null
        val margin = max(2.0 * noise, 0.03 * abs(peak.value))
        if (peak.value - end.value <= margin) return null
        val beforePeak = window.filter { it.time <= peak.time }
        val minBefore = beforePeak.minOf { it.value }
        if (peak.value - minBefore <= max(2.0 * margin, 0.10 * abs(peak.value))) return null
        return peak
    }

    private fun stableSince(q: Quantity, s: List<TimePoint>, noise: Double): Instant? {
        val end = s.last()
        val band = when (q) {
            Quantity.DISCHARGE -> max(2.0 * noise, 0.03 * abs(end.value))
            Quantity.HEIGHT -> max(2.0 * noise, 0.01)
        }
        var since: Instant? = null
        for (p in s.asReversed()) {
            if (abs(p.value - end.value) > band) break
            since = p.time
        }
        return since?.takeIf { it < end.time }
    }

    /** Début de la montée en cours : dernier minimum avant la valeur actuelle (tolérance au bruit). */
    private fun riseStart(s: List<TimePoint>, noise: Double): Instant? {
        if (s.size < 3) return null
        val tolerance = 2.0 * noise
        var minPoint = s.last()
        for (p in s.asReversed()) {
            if (p.value < minPoint.value) minPoint = p
            if (p.value > minPoint.value + tolerance) break
        }
        return minPoint.time.takeIf { it < s.last().time }
    }

    /**
     * Phrases grand public. Elles décrivent des observations passées, jamais une prévision.
     */
    fun publicSentences(a: TrendAnalysis, now: Instant, zone: ZoneId): List<String> {
        val subject = when (a.quantity) {
            Quantity.DISCHARGE -> tr("Le débit", "The flow")
            Quantity.HEIGHT -> tr("La hauteur d'eau", "The water level")
        }
        val main = a.main ?: return listOf(tr("Pas assez de mesures récentes pour décrire l'évolution.", "Not enough recent measurements to describe the trend."))
        val out = mutableListOf<String>()
        when (main.direction) {
            TrendDirection.STABLE -> {
                val since = a.stableSince
                out += if (since != null && Duration.between(since, a.latest.time) >= Duration.ofHours(3)) {
                    tr("{0} est stable depuis {1}.", "{0} has been stable for {1}.", subject, (FrenchDates.duration(Duration.between(since, a.latest.time))))
                } else {
                    tr("{0} est stable.", "{0} is stable.", subject)
                }
            }
            TrendDirection.RISING_FAST, TrendDirection.RISING -> {
                val fast = main.direction == TrendDirection.RISING_FAST
                val start = a.riseStartedAt
                val sinceText = start?.let { " " + sincePhrase(it, now, zone) } ?: ""
                out += if (fast) tr("Hausse rapide observée{0}.", "Rapid rise observed{0}.", sinceText) else tr("{0} augmente{1}.", "{0} has been rising{1}.", subject, sinceText)
                when (a.dynamics) {
                    TrendDynamics.ACCELERATING -> out += tr("La hausse s'accélère.", "The rise is speeding up.")
                    TrendDynamics.SLOWING -> out += tr("La hausse semble ralentir.", "The rise seems to be slowing.")
                    TrendDynamics.NONE -> Unit
                }
            }
            TrendDirection.FALLING, TrendDirection.FALLING_FAST -> {
                val peak = a.recentPeak
                out += if (peak != null) {
                    tr("Décrue observée depuis {0}, après un pic {1}.", "Falling for {0}, after a peak {1}.", (FrenchDates.duration(Duration.between(peak.time, a.latest.time))), (sincePhrase(peak.time, now, zone, prefix = false)))
                } else if (main.direction == TrendDirection.FALLING_FAST) {
                    tr("Baisse rapide observée.", "Rapid fall observed.")
                } else {
                    tr("{0} diminue.", "{0} is falling.", subject)
                }
                if (a.dynamics == TrendDynamics.SLOWING) out += tr("La baisse ralentit.", "The fall is slowing.")
            }
        }
        return out
    }

    /** « depuis ce matin », « depuis hier soir », « depuis 5 h », « depuis le 08/12 ». */
    internal fun sincePhrase(t: Instant, now: Instant, zone: ZoneId, prefix: Boolean = true): String {
        val z = t.atZone(zone)
        val today = now.atZone(zone).toLocalDate()
        val hours = Duration.between(t, now).toHours()
        if (!fr.hydroscope.core.model.i18n.Lang.isFrench) return sincePhraseEn(z, today, hours, prefix)
        val p = if (prefix) "depuis " else ""
        val moment = when (z.hour) {
            in 5..11 -> "matin"
            in 12..17 -> "après-midi"
            in 18..22 -> "soir"
            else -> "nuit"
        }
        return when {
            hours < 6 -> "${p}${max(hours, 1)} h".let { if (prefix) it else "il y a ${max(hours, 1)} h" }
            z.toLocalDate() == today && moment == "matin" -> if (prefix) "depuis ce matin" else "ce matin"
            z.toLocalDate() == today -> if (prefix) "depuis cet $moment".fixArticle() else "cet $moment".fixArticle()
            z.toLocalDate() == today.minusDays(1) -> if (prefix) "depuis hier $moment".fixHier() else "hier $moment".fixHier()
            else -> "${p}le ${z.format(FrenchDates.dayShortFmt)}"
        }
    }

    /** Autres langues : « since this morning », « since last night », « for 5 h », « since 08/12 » (texte anglais = clé). */
    private fun sincePhraseEn(z: java.time.ZonedDateTime, today: java.time.LocalDate, hours: Long, prefix: Boolean): String {
        val h = max(hours, 1)
        val day = z.toLocalDate()
        val date = z.format(FrenchDates.dayShortFmt)
        val slot = when (z.hour) { in 5..11 -> 0; in 12..17 -> 1; in 18..22 -> 2; else -> 3 }
        fun t(en: String) = tr(en, en)
        return when {
            hours < 6 -> if (prefix) tr("for {0} h", "for {0} h", h) else tr("{0} h ago", "{0} h ago", h)
            day == today -> when (slot) {
                0 -> if (prefix) t("since this morning") else t("this morning")
                1 -> if (prefix) t("since this afternoon") else t("this afternoon")
                2 -> if (prefix) t("since this evening") else t("this evening")
                else -> if (prefix) t("since last night") else t("last night")
            }
            day == today.minusDays(1) -> when (slot) {
                0 -> if (prefix) t("since yesterday morning") else t("yesterday morning")
                1 -> if (prefix) t("since yesterday afternoon") else t("yesterday afternoon")
                2 -> if (prefix) t("since yesterday evening") else t("yesterday evening")
                else -> if (prefix) t("since the night before last") else t("the night before last")
            }
            else -> if (prefix) tr("since {0}", "since {0}", date) else tr("on {0}", "on {0}", date)
        }
    }

    private fun String.fixArticle(): String = replace("cet soir", "ce soir").replace("cet nuit", "cette nuit")
    private fun String.fixHier(): String = replace("hier nuit", "la nuit dernière")
}
