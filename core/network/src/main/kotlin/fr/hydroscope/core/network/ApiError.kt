package fr.hydroscope.core.network

/** Erreurs d'acquisition. Elles sont remontées telles quelles : jamais masquées par une valeur fictive. */
sealed class ApiError(message: String, cause: Throwable? = null) : Exception(message, cause) {
    /** Réponse HTTP non exploitable (4xx hors 429, ou 5xx après épuisement des tentatives). */
    class Http(val code: Int, val url: String) : ApiError("HTTP $code sur $url")

    /** Trop de requêtes : le service a demandé de ralentir. */
    class RateLimited(val url: String, val retryAfterSeconds: Long?) : ApiError("Limite de requêtes atteinte sur $url")

    /** Pas de réseau, délai dépassé, connexion interrompue. */
    class Network(val url: String, cause: Throwable) : ApiError("Erreur réseau sur $url : ${cause.message}", cause)

    /** Réponse reçue mais illisible (JSON incomplet, structure inattendue). */
    class Parse(val url: String, cause: Throwable) : ApiError("Réponse illisible depuis $url : ${cause.message}", cause)

    /** Service momentanément coupé par le disjoncteur après des échecs répétés. */
    class CircuitOpen(val host: String) : ApiError("Service $host momentanément indisponible")
}
