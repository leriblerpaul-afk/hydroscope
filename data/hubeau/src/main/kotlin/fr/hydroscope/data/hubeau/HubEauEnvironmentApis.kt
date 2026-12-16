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

// ---------------------------------------------------------------------------------------------
// Hub'Eau Température des cours d'eau (v1) : https://hubeau.eaufrance.fr/page/api-temperature-continu
// Champs repris de la documentation (modèle « station » et « chronique »).
// ---------------------------------------------------------------------------------------------

@Serializable
data class TempStationDto(
    @SerialName("code_station") val code: String? = null,
    @SerialName("libelle_station") val libelle: String? = null,
    @SerialName("localisation") val localisation: String? = null,
    @SerialName("longitude") val longitude: Double? = null,
    @SerialName("latitude") val latitude: Double? = null,
    @SerialName("libelle_commune") val commune: String? = null,
    @SerialName("code_departement") val departement: String? = null,
    @SerialName("libelle_departement") val nomDepartement: String? = null,
    @SerialName("code_cours_eau") val codeCoursEau: String? = null,
    @SerialName("libelle_cours_eau") val coursEau: String? = null,
    @SerialName("libelle_masse_eau") val masseEau: String? = null,
    @SerialName("libelle_bassin") val bassin: String? = null,
    @SerialName("altitude") val altitude: Double? = null,
    @SerialName("date_maj_infos") val dateMaj: String? = null,
)

@Serializable
data class TempMesureDto(
    @SerialName("code_station") val code: String? = null,
    @SerialName("date_mesure_temp") val date: String? = null,
    @SerialName("heure_mesure_temp") val heure: String? = null,
    @SerialName("resultat") val resultat: Double? = null,
    @SerialName("symbole_unite") val unite: String? = null,
    @SerialName("code_qualification") val codeQualification: String? = null,
    @SerialName("libelle_qualification") val qualification: String? = null,
)

class HubEauTemperatureApi(private val http: JsonHttp, private val baseUrl: String = BASE_URL, private val json: Json = HubEauJson) {
    companion object {
        const val BASE_URL = "https://hubeau.eaufrance.fr/api/v1/temperature/"
        const val PAGE_SIZE = 5_000
        const val MAX_PAGES = 40
    }

    private suspend fun <T> page(url: String, ser: KSerializer<HubEauPage<T>>): HubEauPage<T> {
        val body = http.getString(url)
        return withContext(Dispatchers.Default) {
            try { json.decodeFromString(ser, body) } catch (e: Exception) { throw ApiError.Parse(url, e) }
        }
    }

    private suspend fun <T> collect(first: String, ser: KSerializer<HubEauPage<T>>, maxPages: Int = MAX_PAGES): List<T> {
        val out = ArrayList<T>()
        var url: String? = first
        var n = 0
        while (url != null && n++ < maxPages) {
            val p = page(url, ser)
            out += p.data
            url = p.nextUrl
        }
        return out
    }

    /** Toutes les stations de mesure en continu de la température (France entière). */
    suspend fun stations(departement: String? = null): List<TempStationDto> = collect(
        buildUrl(baseUrl, "station", mapOf("format" to "json", "size" to PAGE_SIZE.toString(), "code_departement" to departement)),
        HubEauPage.serializer(TempStationDto.serializer()),
    )

    /** Mesures d'une station entre deux dates (les plus récentes d'abord). */
    suspend fun chronique(code: String, from: LocalDate?, to: LocalDate? = null, maxPages: Int = 4): List<TempMesureDto> = collect(
        buildUrl(
            baseUrl, "chronique",
            mapOf(
                // Constaté le 10/12/2026 : sans « format=json », l'API Température répond HTTP 500.
                "format" to "json",
                "code_station" to code,
                "date_debut_mesure" to from?.toString(),
                "date_fin_mesure" to to?.toString(),
                "size" to PAGE_SIZE.toString(),
                "sort" to "desc",
                "fields" to "code_station,date_mesure_temp,heure_mesure_temp,resultat,symbole_unite,code_qualification,libelle_qualification",
            ),
        ),
        HubEauPage.serializer(TempMesureDto.serializer()),
        maxPages,
    )

    /**
     * Première mesure publiée d'une station (tri croissant, une seule ligne) : début de la chronique.
     * Constaté le 16/12/2026 : « sort=asc » est accepté par l'API Température.
     */
    suspend fun earliest(code: String): TempMesureDto? = page(
        buildUrl(
            baseUrl, "chronique",
            mapOf(
                "format" to "json",
                "code_station" to code,
                "size" to "1",
                "sort" to "asc",
                "fields" to "code_station,date_mesure_temp,heure_mesure_temp,resultat",
            ),
        ),
        HubEauPage.serializer(TempMesureDto.serializer()),
    ).data.firstOrNull()

    /** Les [n] dernières mesures publiées d'une station (accueil : valeur récente sans tout télécharger). */
    suspend fun latest(code: String, n: Int = 24): List<TempMesureDto> = page(
        buildUrl(
            baseUrl, "chronique",
            mapOf(
                "format" to "json",
                "code_station" to code,
                "size" to n.toString(),
                "sort" to "desc",
                "fields" to "code_station,date_mesure_temp,heure_mesure_temp,resultat,code_qualification",
            ),
        ),
        HubEauPage.serializer(TempMesureDto.serializer()),
    ).data

    /**
     * Codes des stations ayant au moins une mesure publiée le jour [day] (toutes stations, champ
     * code_station seul). Sert à repérer les stations encore en service : d'après la fiche de
     * l'API, une cinquantaine seulement des ~760 stations sont actives.
     */
    suspend fun stationCodesOn(day: LocalDate): Set<String> = collect(
        buildUrl(
            baseUrl, "chronique",
            mapOf(
                "format" to "json",
                "date_debut_mesure" to day.toString(),
                "date_fin_mesure" to day.toString(),
                "size" to PAGE_SIZE.toString(),
                "fields" to "code_station",
            ),
        ),
        HubEauPage.serializer(TempMesureDto.serializer()),
        maxPages = 4,
    ).mapNotNull { it.code?.takeIf { c -> c.isNotBlank() } }.toSet()

    /** Réponse brute (diagnostic CI). */
    suspend fun raw(path: String, params: Map<String, String?>): String = http.getString(buildUrl(baseUrl, path, params))
}

// ---------------------------------------------------------------------------------------------
// Hub'Eau Écoulement des cours d'eau (ONDE, OFB) v1 : https://hubeau.eaufrance.fr/page/api-ecoulement
// Observations visuelles d'été : écoulement visible, faible, non visible, assec.
// ---------------------------------------------------------------------------------------------

@Serializable
data class OndeObservationDto(
    @SerialName("code_station") val code: String? = null,
    @SerialName("libelle_station") val libelle: String? = null,
    @SerialName("date_observation") val date: String? = null,
    @SerialName("code_ecoulement") val codeEcoulement: String? = null,
    @SerialName("libelle_ecoulement") val libelleEcoulement: String? = null,
    @SerialName("code_campagne") val campagne: String? = null,
    @SerialName("libelle_type_campagne") val typeCampagne: String? = null,
    @SerialName("libelle_cours_eau") val coursEau: String? = null,
    @SerialName("libelle_commune") val commune: String? = null,
    @SerialName("code_departement") val departement: String? = null,
    @SerialName("longitude") val longitude: Double? = null,
    @SerialName("latitude") val latitude: Double? = null,
)

class HubEauEcoulementApi(private val http: JsonHttp, private val baseUrl: String = BASE_URL, private val json: Json = HubEauJson) {
    companion object {
        const val BASE_URL = "https://hubeau.eaufrance.fr/api/v1/ecoulement/"
        const val FIELDS = "code_station,libelle_station,date_observation,code_ecoulement,libelle_ecoulement,code_campagne," +
            "libelle_type_campagne,libelle_cours_eau,libelle_commune,code_departement,longitude,latitude"
    }

    private suspend fun page(url: String): HubEauPage<OndeObservationDto> {
        val body = http.getString(url)
        return withContext(Dispatchers.Default) {
            try { json.decodeFromString(HubEauPage.serializer(OndeObservationDto.serializer()), body) } catch (e: Exception) { throw ApiError.Parse(url, e) }
        }
    }

    /**
     * Observations depuis [from], les plus récentes d'abord, au plus [max] lignes (profondeur
     * Hub'Eau : 20 000). Pour la carte : la plus récente de chaque station suffit.
     */
    suspend fun observations(from: LocalDate, code: String? = null, max: Int = 20_000): List<OndeObservationDto> {
        val out = ArrayList<OndeObservationDto>()
        var url: String? = buildUrl(
            baseUrl, "observations",
            mapOf(
                "format" to "json",
                "code_station" to code,
                "date_observation_min" to from.toString(),
                "sort" to "desc",
                // Pages de 5 000 lignes : réponses plus courtes, plus sûres sur réseau mobile.
                "size" to "5000",
                "fields" to FIELDS,
            ),
        )
        var n = 0
        while (url != null && out.size < max && n++ < 8) {
            val p = page(url)
            out += p.data
            url = p.nextUrl
        }
        return out
    }

    suspend fun raw(path: String, params: Map<String, String?>): String = http.getString(buildUrl(baseUrl, path, params))
}
