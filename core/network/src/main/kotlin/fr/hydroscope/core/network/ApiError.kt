package fr.hydroscope.core.network

import fr.hydroscope.core.model.i18n.tr
/** Erreurs d'acquisition. Elles sont remontées telles quelles : jamais masquées par une valeur fictive. */
sealed class ApiError(message: String, cause: Throwable? = null) : Exception(message, cause) {
    /** Réponse HTTP non exploitable (4xx hors 429, ou 5xx après épuisement des tentatives). */
    class Http(val code: Int, val url: String) : ApiError(tr("HTTP $code sur $url", "HTTP $code on $url"))

    /** Trop de requêtes : le service a demandé de ralentir. */
    class RateLimited(val url: String, val retryAfterSeconds: Long?) : ApiError(tr("Limite de requêtes atteinte sur $url", "Request limit reached on $url"))

    /** Pas de réseau, délai dépassé, connexion interrompue. */
    class Network(val url: String, cause: Throwable) : ApiError(tr("Erreur réseau sur $url : ${cause.message}", "Network error on $url: ${cause.message}"), cause)

    /** Réponse reçue mais illisible (JSON incomplet, structure inattendue). */
    class Parse(val url: String, cause: Throwable) : ApiError(tr("Réponse illisible depuis $url : ${cause.message}", "Unreadable response from $url: ${cause.message}"), cause)

    /** Service momentanément coupé par le disjoncteur après des échecs répétés. */
    class CircuitOpen(val host: String) : ApiError(tr("Service $host momentanément indisponible", "Service $host temporarily unavailable"))
}
