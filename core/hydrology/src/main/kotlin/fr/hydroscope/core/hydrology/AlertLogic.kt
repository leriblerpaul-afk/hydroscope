package fr.hydroscope.core.hydrology

import fr.hydroscope.core.model.i18n.tr
/**
 * Logique pure des alertes personnelles (reprise de Débits Doubs-Loue, étendue aux seuils bas).
 * Elle décide seulement QUAND notifier ; elle ne fabrique aucune valeur.
 */
object AlertLogic {
    /** Marge de retour (2 %) pour ne pas notifier en boucle quand la valeur oscille autour du seuil. */
    const val HYSTERESIS = 0.02

    /** Valeur la plus ancienne encore considérée comme « actuelle » (6 h). */
    const val MAX_AGE_SECONDS = 6 * 3600L

    enum class Direction(val verb: String, val symbol: String) {
        ABOVE(tr("dépasse", "exceeds"), "≥"),
        BELOW(tr("descend sous", "drops below"), "≤"),
    }

    /** Point de prévision officielle (instant epoch s, valeur moyenne). */
    data class ForecastValue(val epochSec: Long, val mean: Double)

    data class Evaluation(
        /** Condition remplie (valeur au-delà du seuil dans le sens choisi). */
        val active: Boolean,
        val notifyStart: Boolean,
        val notifyEnd: Boolean,
        /** Premier point prévu au-delà du seuil, s'il y en a un et que la condition n'est pas déjà remplie. */
        val forecastHit: ForecastValue?,
        val notifyForecast: Boolean,
    )

    /**
     * @param wasActive état mémorisé lors du contrôle précédent
     * @param latest dernière valeur observée, ou null si aucune mesure récente (l'état ne change pas)
     * @param forecast prévision officielle (seuils hauts uniquement ; vide sinon)
     * @param lastForecastNotified instant (epoch s) du dépassement prévu déjà signalé
     */
    fun evaluate(
        threshold: Double,
        direction: Direction,
        wasActive: Boolean,
        latest: Double?,
        forecast: List<ForecastValue> = emptyList(),
        lastForecastNotified: Long? = null,
    ): Evaluation {
        val active = when {
            latest == null -> wasActive
            direction == Direction.ABOVE && wasActive -> latest >= threshold * (1 - HYSTERESIS)
            direction == Direction.ABOVE -> latest >= threshold
            wasActive -> latest <= threshold * (1 + HYSTERESIS)
            else -> latest <= threshold
        }
        val hit = if (active || direction == Direction.BELOW) null else forecast.sortedBy { it.epochSec }.firstOrNull { it.mean >= threshold }
        // Une prévision n'est re-signalée que si l'heure de dépassement a nettement changé.
        val notifyFc = hit != null && (
            lastForecastNotified == null ||
                hit.epochSec < lastForecastNotified - 3 * 3600 ||
                hit.epochSec > lastForecastNotified + 12 * 3600
            )
        return Evaluation(
            active = active,
            notifyStart = active && !wasActive,
            notifyEnd = !active && wasActive && latest != null,
            forecastHit = hit,
            notifyForecast = notifyFc,
        )
    }

    /** Dernière valeur si elle est assez récente, sinon null (jamais une valeur ancienne présentée comme actuelle). */
    fun currentValue(lastEpochSec: Long?, lastValue: Double?, nowEpochSec: Long): Double? =
        if (lastEpochSec != null && lastValue != null && nowEpochSec - lastEpochSec <= MAX_AGE_SECONDS) lastValue else null
}
