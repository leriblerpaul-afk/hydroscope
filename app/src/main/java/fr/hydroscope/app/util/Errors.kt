package fr.hydroscope.app.util

import fr.hydroscope.core.model.i18n.tr
import fr.hydroscope.core.network.ApiError

/** Cause courte d'un échec de récupération, à afficher avec le message (aide au diagnostic). */
fun Throwable.shortCause(): String = when (this) {
    is ApiError.Http -> tr("erreur {0} du service", "service error {0}", code)
    is ApiError.RateLimited -> tr("trop de requêtes", "too many requests")
    is ApiError.Network -> if (cause is java.net.SocketTimeoutException || cause is java.io.InterruptedIOException) tr("délai dépassé", "timeout") else tr("réseau", "network")
    is ApiError.Parse -> tr("réponse illisible", "unreadable response")
    is ApiError.CircuitOpen -> tr("service coupé après plusieurs échecs, nouvel essai dans une minute", "service paused after several failures, retrying in one minute")
    else -> message?.take(80) ?: javaClass.simpleName
}
