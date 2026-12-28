package fr.hydroscope.data.hubeau

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import fr.hydroscope.core.model.Quantity
import fr.hydroscope.core.network.ApiError
import fr.hydroscope.core.network.JsonHttp
import fr.hydroscope.core.network.buildUrl
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Client Hub'Eau Hydrométrie v2. Documentation : https://hubeau.eaufrance.fr/page/api-hydrometrie
 *
 * Constats (documentation et réponses réelles) :
 * - référentiel : pagination `page`/`size`, profondeur limitée à 20 000 enregistrements ;
 * - observations_tr : un mois d'historique, pagination par curseur (`next`), tri décroissant ;
 * - obs_elab : code site ou station, pagination par curseur, tri croissant ;
 * - réponses 206 lorsqu'une page suivante existe.
 */
class HubEauHydrometryApi(
    private val http: JsonHttp,
    private val baseUrl: String = BASE_URL,
    private val json: Json = HubEauJson,
) {
    companion object {
        const val BASE_URL = "https://hubeau.eaufrance.fr/api/v2/hydrometrie/"
        const val MAX_DEPTH = 20_000
        const val REFERENTIAL_PAGE_SIZE = 1_000
        const val OBS_PAGE_SIZE = 20_000

        /** Garde-fou contre une pagination qui ne se terminerait pas. */
        const val MAX_PAGES = 200

        /**
         * Profondeur demandée à observations_tr : 30 jours moins une marge d'une heure. Constaté le
         * 28/12/2026 (api_version 2.1.0) : une date de début antérieure à 30 jours au moment où Hub'Eau
         * REÇOIT la requête est refusée (HTTP 400, « date can't be < 30 day from now »). Demander
         * exactement 30 jours échoue donc toujours ; la marge couvre aussi les nouvelles tentatives
         * et un téléphone dont l'horloge retarde.
         */
        val REALTIME_DEPTH: Duration = Duration.ofDays(30).minusHours(1)

        /** Recouvrement à chaque actualisation pour intégrer les corrections du producteur. */
        val REALTIME_OVERLAP: Duration = Duration.ofHours(6)

        /** Début de la période à demander à observations_tr, selon la dernière mesure déjà enregistrée. */
        fun realtimeSince(now: Instant, latest: Instant?): Instant {
            val floor = now.minus(REALTIME_DEPTH)
            return latest?.minus(REALTIME_OVERLAP)?.takeIf { it > floor } ?: floor
        }

        val STATION_FIELDS = listOf(
            "code_station", "libelle_station", "code_site", "libelle_site", "type_station",
            "longitude_station", "latitude_station", "altitude_ref_alti_station", "influence_locale_station",
            "commentaire_station", "code_commune_station", "libelle_commune", "code_departement",
            "libelle_departement", "code_region", "libelle_region", "code_cours_eau", "libelle_cours_eau",
            "date_maj_station", "date_ouverture_station", "date_fermeture_station", "en_service",
            "qualification_donnees_station",
        ).joinToString(",")

        /**
         * Départements français (codes officiels INSEE), utilisés uniquement pour découper une
         * requête dépassant la profondeur de pagination autorisée.
         */
        val DEPARTMENTS: List<String> =
            (1..95).filter { it != 20 }.map { "%02d".format(it) } + listOf("2A", "2B", "971", "972", "973", "974", "976")
    }

    /** Analyse hors du fil principal (une page peut contenir 20 000 valeurs). */
    private suspend fun <T> parse(url: String, body: String, ser: KSerializer<HubEauPage<T>>): HubEauPage<T> =
        withContext(Dispatchers.Default) {
            try {
                json.decodeFromString(ser, body)
            } catch (e: Exception) {
                throw ApiError.Parse(url, e)
            }
        }

    /** Parcourt toutes les pages en suivant le lien `next` fourni par l'API. */
    private suspend fun <T> collect(firstUrl: String, ser: KSerializer<HubEauPage<T>>, onPage: (HubEauPage<T>) -> Unit = {}): List<T> {
        val out = ArrayList<T>()
        var url: String? = firstUrl
        var pages = 0
        while (url != null) {
            val page = parse(url, http.getString(url), ser)
            out += page.data
            onPage(page)
            pages++
            if (pages >= MAX_PAGES) break
            url = page.nextUrl
        }
        return out
    }

    /** Nombre de stations du référentiel (requête légère). */
    suspend fun stationCount(departement: String? = null): Int {
        val url = buildUrl(baseUrl, "referentiel/stations", mapOf("format" to "json", "size" to "1", "fields" to "code_station", "code_departement" to departement))
        return parse(url, http.getString(url), HubEauPage.serializer(StationDto.serializer())).count ?: 0
    }

    /**
     * Référentiel national complet (stations actives et fermées). Si le total dépasse la profondeur
     * de pagination, la requête est découpée par département.
     */
    suspend fun allStations(onProgress: (loaded: Int, total: Int?) -> Unit = { _, _ -> }): List<StationDto> {
        val total = stationCount()
        if (total < MAX_DEPTH) return stations(null, total, onProgress)
        val out = ArrayList<StationDto>()
        for (d in DEPARTMENTS) {
            out += stations(d, total) { n, _ -> onProgress(out.size + n, total) }
        }
        return out.distinctBy { it.codeStation }
    }

    private suspend fun stations(departement: String?, total: Int?, onProgress: (Int, Int?) -> Unit): List<StationDto> {
        val url = buildUrl(
            baseUrl, "referentiel/stations",
            mapOf("format" to "json", "size" to REFERENTIAL_PAGE_SIZE.toString(), "fields" to STATION_FIELDS, "code_departement" to departement),
        )
        var loaded = 0
        return collect(url, HubEauPage.serializer(StationDto.serializer())) { p ->
            loaded += p.data.size
            onProgress(loaded, total)
        }
    }

    suspend fun station(code: String): StationDto? {
        val url = buildUrl(baseUrl, "referentiel/stations", mapOf("format" to "json", "code_station" to code))
        return parse(url, http.getString(url), HubEauPage.serializer(StationDto.serializer())).data.firstOrNull()
    }

    suspend fun site(code: String): SiteDto? {
        val url = buildUrl(baseUrl, "referentiel/sites", mapOf("format" to "json", "code_site" to code))
        return parse(url, http.getString(url), HubEauPage.serializer(SiteDto.serializer())).data.firstOrNull()
    }

    /**
     * Observations temps réel d'une ou plusieurs stations (codes séparés par des virgules),
     * depuis [since] (au plus un mois d'historique côté Hub'Eau).
     */
    suspend fun observationsTr(stationCodes: List<String>, quantity: Quantity, since: Instant?): List<ObservationTrDto> {
        require(stationCodes.isNotEmpty())
        val url = buildUrl(
            baseUrl, "observations_tr",
            mapOf(
                "code_entite" to stationCodes.joinToString(","),
                "grandeur_hydro" to quantity.symbol,
                "date_debut_obs" to since?.let { DateTimeFormatter.ISO_INSTANT.format(it) },
                "size" to OBS_PAGE_SIZE.toString(),
            ),
        )
        return collect(url, HubEauPage.serializer(ObservationTrDto.serializer()))
    }

    /**
     * Observations temps réel de TOUTES les stations entre [from] et [to] (bulletin national).
     * Champs réduits au strict nécessaire : constaté en CI le 11/12/2026, la dernière heure de débit
     * = environ 10 500 lignes, 1 850 stations, 1,7 Mo.
     */
    suspend fun observationsAll(quantity: Quantity, from: Instant, to: Instant?): List<ObservationTrDto> {
        val url = buildUrl(
            baseUrl, "observations_tr",
            mapOf(
                "grandeur_hydro" to quantity.symbol,
                "date_debut_obs" to DateTimeFormatter.ISO_INSTANT.format(from),
                "date_fin_obs" to to?.let { DateTimeFormatter.ISO_INSTANT.format(it) },
                "fields" to "code_station,date_obs,resultat_obs",
                "size" to OBS_PAGE_SIZE.toString(),
            ),
        )
        return collect(url, HubEauPage.serializer(ObservationTrDto.serializer()))
    }

    /** Observations élaborées d'un site (ou d'une station) sur une période facultative. */
    suspend fun observationsElab(
        entityCode: String,
        quantity: ElabQuantity,
        from: LocalDate? = null,
        to: LocalDate? = null,
    ): List<ObservationElabDto> {
        val url = buildUrl(
            baseUrl, "obs_elab",
            mapOf(
                "code_entite" to entityCode,
                "grandeur_hydro_elab" to quantity.code,
                "date_debut_obs_elab" to from?.toString(),
                "date_fin_obs_elab" to to?.toString(),
                "size" to OBS_PAGE_SIZE.toString(),
            ),
        )
        return collect(url, HubEauPage.serializer(ObservationElabDto.serializer()))
    }
}

val HubEauJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    coerceInputValues = true
    isLenient = true
}
