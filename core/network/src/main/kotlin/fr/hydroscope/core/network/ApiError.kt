package fr.hydroscope.core.network

import fr.hydroscope.core.model.i18n.tr
/** Erreurs d'acquisition. Elles sont remontées telles quelles : jamais masquées par une valeur fictive. */
sealed class ApiError(message: String, cause: Throwable? = null) : Exception(message, cause) {
    /** Réponse HTTP non exploitable (4xx hors 429, ou 5xx après épuisement des tentatives). */
    class Http(val code: Int, val url: String) : ApiError(tr("HTTP {0} sur {1}", "HTTP {0} on {1}", code, url))

    /** Trop de requêtes : le service a demandé de ralentir. */
    class RateLimited(val url: String, val retryAfterSeconds: Long?) : ApiError(tr("Limite de requêtes atteinte sur {0}", "Request limit reached on {0}", url))

    /** Pas de réseau, délai dépassé, connexion interrompue. */
    class Network(val url: String, cause: Throwable) : ApiError(tr("Erreur réseau sur {0} : {1}", "Network error on {0}: {1}", url, cause.message), cause)

    /** Réponse reçue mais illisible (JSON incomplet, structure inattendue). */
    class Parse(val url: String, cause: Throwable) : ApiError(tr("Réponse illisible depuis {0} : {1}", "Unreadable response from {0}: {1}", url, cause.message), cause)

    /** Service momentanément coupé par le disjoncteur après des échecs répétés. */
    class CircuitOpen(val host: String) : ApiError(tr("Service {0} momentanément indisponible", "Service {0} temporarily unavailable", host))
}
