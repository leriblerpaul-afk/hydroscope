package fr.hydroscope.data.hubeau

import fr.hydroscope.core.network.ApiError
import fr.hydroscope.core.network.JsonHttp
import fr.hydroscope.core.network.buildUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDate

/** Piézomètre du référentiel ADES, tel que publié par Hub'Eau Piézométrie. */
@Serializable
data class PiezoStationDto(
    @SerialName("code_bss") val codeBss: String? = null,
    @SerialName("bss_id") val bssId: String? = null,
    @SerialName("nom_commune") val commune: String? = null,
    @SerialName("code_commune_insee") val communeCode: String? = null,
    @SerialName("code_departement") val departement: String? = null,
    @SerialName("nom_departement") val nomDepartement: String? = null,
    @SerialName("date_debut_mesure") val dateDebut: String? = null,
    @SerialName("date_fin_mesure") val dateFin: String? = null,
    @SerialName("nb_mesures_piezo") val nbMesures: Int? = null,
    @SerialName("libelle_pe") val libelle: String? = null,
    @SerialName("noms_masse_eau_edl") val massesEau: List<String>? = null,
    @SerialName("altitude_station") val altitude: String? = null,
    @SerialName("profondeur_investigation") val profondeurInvestigation: Double? = null,
    @SerialName("x") val longitude: Double? = null,
    @SerialName("y") val latitude: Double? = null,
)

/** Niveau journalier (chroniques ADES). */
@Serializable
data class PiezoChroniqueDto(
    @SerialName("bss_id") val bssId: String? = null,
    @SerialName("date_mesure") val date: String? = null,
    @SerialName("niveau_nappe_eau") val niveau: Double? = null,
    @SerialName("profondeur_nappe") val profondeur: Double? = null,
    @SerialName("statut") val statut: String? = null,
    @SerialName("qualification") val qualification: String? = null,
)

/** Niveau temps réel (piézomètres télétransmis). */
@Serializable
data class PiezoChroniqueTrDto(
    @SerialName("bss_id") val bssId: String? = null,
    @SerialName("date_mesure") val date: String? = null,
    @SerialName("niveau_eau_ngf") val niveau: Double? = null,
    @SerialName("profondeur_nappe") val profondeur: Double? = null,
)

/**
 * Client Hub'Eau Piézométrie v1 (niveaux des nappes, données ADES / BRGM).
 * Documentation : https://hubeau.eaufrance.fr/page/api-piezometrie
 * Même logique que l'API Hydrométrie : pages avec lien `next`, profondeur limitée.
 */
class HubEauPiezoApi(
    private val http: JsonHttp,
    private val baseUrl: String = BASE_URL,
    private val json: Json = HubEauJson,
) {
    companion object {
        const val BASE_URL = "https://hubeau.eaufrance.fr/api/v1/niveaux_nappes/"
        const val MAX_DEPTH = 20_000
        const val PAGE_SIZE = 5_000
        const val CHRONIQUE_PAGE_SIZE = 20_000
        const val MAX_PAGES = 100

        val STATION_FIELDS = listOf(
            "code_bss", "bss_id", "nom_commune", "code_commune_insee", "code_departement", "nom_departement",
            "date_debut_mesure", "date_fin_mesure", "nb_mesures_piezo", "libelle_pe", "noms_masse_eau_edl",
            "altitude_station", "profondeur_investigation", "x", "y",
        ).joinToString(",")
    }

    private suspend fun <T> parse(url: String, body: String, ser: KSerializer<HubEauPage<T>>): HubEauPage<T> =
        withContext(Dispatchers.Default) {
            try {
                json.decodeFromString(ser, body)
            } catch (e: Exception) {
                throw ApiError.Parse(url, e)
            }
        }

    private suspend fun <T> collect(firstUrl: String, ser: KSerializer<HubEauPage<T>>, onPage: (HubEauPage<T>) -> Unit = {}): List<T> {
        val out = ArrayList<T>()
        var url: String? = firstUrl
        var pages = 0
        while (url != null) {
            val page = parse(url, http.getString(url), ser)
            out += page.data
            onPage(page)
            if (++pages >= MAX_PAGES) break
            url = page.next?.takeIf { it.isNotBlank() && page.data.isNotEmpty() }
        }
        return out
    }

    suspend fun stationCount(departement: String? = null, since: LocalDate? = null): Int {
        val url = buildUrl(
            baseUrl, "stations",
            mapOf("format" to "json", "size" to "1", "fields" to "bss_id", "code_departement" to departement, "date_recherche" to since?.toString()),
        )
        return parse(url, http.getString(url), HubEauPage.serializer(PiezoStationDto.serializer())).count ?: 0
    }

    /** Diagnostic : début de la réponse brute de `stations` avec ces paramètres. */
    suspend fun rawCount(params: Map<String, String?>): String =
        http.getString(buildUrl(baseUrl, "stations", mapOf("format" to "json", "size" to "1", "fields" to "bss_id,date_fin_mesure") + params)).take(400)

    /**
     * Référentiel national. [since] (paramètre `date_recherche`, constaté le 10/12/2026 : 3 442
     * piézomètres mesurés depuis deux ans sur 23 415) limite aux piézomètres ayant des mesures
     * depuis cette date. Découpé par département si le total dépasse la profondeur de pagination.
     */
    suspend fun allStations(since: LocalDate? = null, onProgress: (loaded: Int, total: Int?) -> Unit = { _, _ -> }): List<PiezoStationDto> {
        val total = stationCount(since = since)
        if (total in 1 until MAX_DEPTH) return stations(null, total, since, onProgress)
        val out = ArrayList<PiezoStationDto>()
        for (d in HubEauHydrometryApi.DEPARTMENTS) {
            val before = out.size
            out += stations(d, total, since) { n, _ -> onProgress(before + n, total) }
        }
        return out.distinctBy { it.bssId ?: it.codeBss }
    }

    /** Piézomètres d'un département. */
    suspend fun allStationsOf(departement: String): List<PiezoStationDto> = stations(departement, null, null) { _, _ -> }

    private suspend fun stations(departement: String?, total: Int?, since: LocalDate?, onProgress: (Int, Int?) -> Unit): List<PiezoStationDto> {
        val url = buildUrl(
            baseUrl, "stations",
            mapOf(
                "format" to "json", "size" to PAGE_SIZE.toString(), "fields" to STATION_FIELDS,
                "code_departement" to departement, "date_recherche" to since?.toString(),
            ),
        )
        var loaded = 0
        return collect(url, HubEauPage.serializer(PiezoStationDto.serializer())) { p ->
            loaded += p.data.size
            onProgress(loaded, total)
        }
    }

    suspend fun station(bssId: String): PiezoStationDto? {
        val url = buildUrl(baseUrl, "stations", mapOf("format" to "json", "bss_id" to bssId, "size" to "1"))
        return parse(url, http.getString(url), HubEauPage.serializer(PiezoStationDto.serializer())).data.firstOrNull()
    }

    /** Niveaux journaliers d'un piézomètre depuis [from] (toute la chronique si null), ordre croissant. */
    suspend fun chroniques(bssId: String, from: LocalDate? = null): List<PiezoChroniqueDto> {
        val url = buildUrl(
            baseUrl, "chroniques",
            mapOf(
                "bss_id" to bssId,
                "date_debut_mesure" to from?.toString(),
                "size" to CHRONIQUE_PAGE_SIZE.toString(),
                "sort" to "asc",
                "fields" to "bss_id,date_mesure,niveau_nappe_eau,profondeur_nappe,statut,qualification",
            ),
        )
        return collect(url, HubEauPage.serializer(PiezoChroniqueDto.serializer()))
    }

    /** Niveaux temps réel (piézomètres télétransmis) depuis [from], ordre décroissant côté API. */
    suspend fun chroniquesTr(bssId: String, from: LocalDate): List<PiezoChroniqueTrDto> {
        val url = buildUrl(
            baseUrl, "chroniques_tr",
            mapOf(
                "bss_id" to bssId,
                "date_debut_mesure" to from.toString(),
                "size" to CHRONIQUE_PAGE_SIZE.toString(),
                "sort" to "desc",
                "fields" to "bss_id,date_mesure,niveau_eau_ngf,profondeur_nappe",
            ),
        )
        return collect(url, HubEauPage.serializer(PiezoChroniqueTrDto.serializer()))
    }
}
