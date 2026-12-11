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
// Hub'Eau Qualité des cours d'eau (v2, Naïades) : https://hubeau.eaufrance.fr/page/api-qualite-cours-deau
// Champs constatés en CI le 11/12/2026 (station_pc, analyse_pc).
// ---------------------------------------------------------------------------------------------

@Serializable
data class QualiteStationDto(
    @SerialName("code_station") val code: String? = null,
    @SerialName("libelle_station") val libelle: String? = null,
    @SerialName("longitude") val longitude: Double? = null,
    @SerialName("latitude") val latitude: Double? = null,
    @SerialName("libelle_commune") val commune: String? = null,
    @SerialName("code_departement") val departement: String? = null,
    @SerialName("nom_cours_eau") val coursEau: String? = null,
    @SerialName("nom_masse_deau") val masseEau: String? = null,
    @SerialName("nom_sous_bassin") val sousBassin: String? = null,
    @SerialName("localisation_precise") val localisation: String? = null,
    @SerialName("altitude_point_caracteristique") val altitude: Double? = null,
    @SerialName("date_arret") val dateArret: String? = null,
)

@Serializable
data class QualiteAnalyseDto(
    @SerialName("code_station") val code: String? = null,
    @SerialName("date_prelevement") val date: String? = null,
    @SerialName("code_parametre") val codeParametre: String? = null,
    @SerialName("libelle_parametre") val libelleParametre: String? = null,
    @SerialName("resultat") val resultat: Double? = null,
    @SerialName("symbole_unite") val unite: String? = null,
    @SerialName("code_remarque") val codeRemarque: String? = null,
    @SerialName("mnemo_remarque") val remarque: String? = null,
    @SerialName("libelle_qualification") val qualification: String? = null,
    @SerialName("libelle_fraction") val fraction: String? = null,
)

class HubEauQualiteApi(private val http: JsonHttp, private val baseUrl: String = BASE_URL, private val json: Json = HubEauJson) {
    companion object {
        const val BASE_URL = "https://hubeau.eaufrance.fr/api/v2/qualite_rivieres/"
        const val STATION_FIELDS = "code_station,libelle_station,longitude,latitude,libelle_commune,code_departement,nom_cours_eau"
        const val STATION_DETAIL_FIELDS = STATION_FIELDS + ",nom_masse_deau,nom_sous_bassin,localisation_precise,altitude_point_caracteristique,date_arret"
        const val ANALYSE_FIELDS = "code_station,date_prelevement,code_parametre,libelle_parametre,resultat,symbole_unite," +
            "code_remarque,mnemo_remarque,libelle_qualification,libelle_fraction"
        const val PAGE_SIZE = 5_000
    }

    private suspend fun <T> page(url: String, ser: KSerializer<HubEauPage<T>>): HubEauPage<T> {
        val body = http.getString(url)
        return withContext(Dispatchers.Default) {
            try { json.decodeFromString(ser, body) } catch (e: Exception) { throw ApiError.Parse(url, e) }
        }
    }

    private suspend fun <T> collect(first: String, ser: KSerializer<HubEauPage<T>>, maxPages: Int): List<T> {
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

    /**
     * Stations ayant au moins un prélèvement depuis [since] (France entière : 4 368 stations sur
     * 12 mois, ≈ 0,9 Mo, constaté le 11/12/2026).
     */
    suspend fun stationsSampledSince(since: LocalDate): List<QualiteStationDto> = collect(
        buildUrl(
            baseUrl, "station_pc",
            mapOf("format" to "json", "size" to PAGE_SIZE.toString(), "fields" to STATION_FIELDS, "date_debut_prelevement" to since.toString()),
        ),
        HubEauPage.serializer(QualiteStationDto.serializer()),
        maxPages = 6,
    )

    /** Description d'une station. */
    suspend fun station(code: String): QualiteStationDto? = page(
        buildUrl(baseUrl, "station_pc", mapOf("format" to "json", "size" to "1", "code_station" to code, "fields" to STATION_DETAIL_FIELDS)),
        HubEauPage.serializer(QualiteStationDto.serializer()),
    ).data.firstOrNull()

    /**
     * Analyses d'une station pour les paramètres [parametres] (codes Sandre séparés par des virgules),
     * les plus récentes d'abord, depuis [since]. Une grande station publie plus de 50 000 analyses
     * tous paramètres confondus : toujours filtrer par paramètre.
     */
    suspend fun analyses(code: String, parametres: String, since: LocalDate?, maxPages: Int = 4): List<QualiteAnalyseDto> = collect(
        buildUrl(
            baseUrl, "analyse_pc",
            mapOf(
                "format" to "json",
                "code_station" to code,
                "code_parametre" to parametres,
                "date_debut_prelevement" to since?.toString(),
                "size" to PAGE_SIZE.toString(),
                "sort" to "desc",
                "fields" to ANALYSE_FIELDS,
            ),
        ),
        HubEauPage.serializer(QualiteAnalyseDto.serializer()),
        maxPages,
    )

    /** Les [n] analyses les plus récentes d'une station pour ces paramètres (accueil). */
    suspend fun latest(code: String, parametres: String, n: Int = 40): List<QualiteAnalyseDto> = page(
        buildUrl(
            baseUrl, "analyse_pc",
            mapOf("format" to "json", "code_station" to code, "code_parametre" to parametres, "size" to n.toString(), "sort" to "desc", "fields" to ANALYSE_FIELDS),
        ),
        HubEauPage.serializer(QualiteAnalyseDto.serializer()),
    ).data
}
