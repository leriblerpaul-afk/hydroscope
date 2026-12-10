package fr.hydroscope.app.util

import fr.hydroscope.core.network.ApiError

/** Cause courte d'un échec de récupération, à afficher avec le message (aide au diagnostic). */
fun Throwable.shortCause(): String = when (this) {
    is ApiError.Http -> "erreur $code du service"
    is ApiError.RateLimited -> "trop de requêtes"
    is ApiError.Network -> if (cause is java.net.SocketTimeoutException || cause is java.io.InterruptedIOException) "délai dépassé" else "réseau"
    is ApiError.Parse -> "réponse illisible"
    is ApiError.CircuitOpen -> "service coupé après plusieurs échecs, nouvel essai dans une minute"
    else -> message?.take(80) ?: javaClass.simpleName
}
