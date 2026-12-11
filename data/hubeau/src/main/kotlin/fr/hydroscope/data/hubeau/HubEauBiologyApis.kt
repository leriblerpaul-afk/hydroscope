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
// Hub'Eau Hydrobiologie (v1) et État piscicole (v1). Champs constatés en CI le 11/12/2026.
// ---------------------------------------------------------------------------------------------

@Serializable
data class BioIndiceDto(
    @SerialName("code_station_hydrobio") val code: String? = null,
    @SerialName("libelle_station_hydrobio") val libelle: String? = null,
    @SerialName("code_indice") val codeIndice: String? = null,
    @SerialName("date_prelevement") val date: String? = null,
    @SerialName("resultat_indice") val resultat: Double? = null,
    @SerialName("libelle_cours_eau") val coursEau: String? = null,
    @SerialName("libelle_commune") val commune: String? = null,
    @SerialName("code_departement") val departement: String? = null,
    @SerialName("longitude") val longitude: Double? = null,
    @SerialName("latitude") val latitude: Double? = null,
)

@Serializable
data class FishIndicateurDto(
    @SerialName("code_operation") val operation: String? = null,
    @SerialName("code_station") val code: String? = null,
    @SerialName("libelle_station") val libelle: String? = null,
    @SerialName("date_operation") val date: String? = null,
    @SerialName("ipr_note") val ipr: Double? = null,
    @SerialName("ipr_code_classe") val iprClasse: String? = null,
    @SerialName("protocole_peche") val protocole: String? = null,
    @SerialName("libelle_entite_hydrographique") val coursEau: String? = null,
    @SerialName("libelle_commune") val commune: String? = null,
    @SerialName("code_departement") val departement: String? = null,
    @SerialName("longitude") val longitude: Double? = null,
    @SerialName("latitude") val latitude: Double? = null,
)

/** Pages Hub'Eau successives (lien « next »), au plus [maxPages]. */
internal suspend fun <T> collectPages(http: JsonHttp, json: Json, first: String, ser: KSerializer<HubEauPage<T>>, maxPages: Int): List<T> {
    val out = ArrayList<T>()
    var url: String? = first
    var n = 0
    while (url != null && n++ < maxPages) {
        val u = url
        val body = http.getString(u)
        val p = withContext(Dispatchers.Default) { try { json.decodeFromString(ser, body) } catch (e: Exception) { throw ApiError.Parse(u, e) } }
        out += p.data
        url = p.nextUrl
        if (p.data.isEmpty()) break
    }
    return out
}

class HubEauHydrobioApi(private val http: JsonHttp, private val baseUrl: String = BASE_URL, private val json: Json = HubEauJson) {
    companion object {
        const val BASE_URL = "https://hubeau.eaufrance.fr/api/v1/hydrobio/"
        const val STATION_FIELDS = "code_station_hydrobio,libelle_station_hydrobio,code_indice,date_prelevement,resultat_indice," +
            "libelle_cours_eau,libelle_commune,code_departement,longitude,latitude"
        /** Constaté le 11/12/2026 : size=20000 refusé (HTTP 400) ; pages de 5 000. */
        const val PAGE_SIZE = 5_000
    }

    /** Indices d'une station (codes Sandre séparés par des virgules), tous les prélèvements publiés. */
    suspend fun indices(code: String, indices: String): List<BioIndiceDto> = collectPages(
        http, json,
        buildUrl(baseUrl, "indices", mapOf("format" to "json", "code_station_hydrobio" to code, "code_indice" to indices, "size" to PAGE_SIZE.toString(),
            "fields" to "code_station_hydrobio,code_indice,date_prelevement,resultat_indice")),
        HubEauPage.serializer(BioIndiceDto.serializer()), maxPages = 4,
    )

    /** Tous les résultats d'un indice depuis [since] (carte : stations récemment suivies). */
    suspend fun indicesSince(indice: String, since: LocalDate): List<BioIndiceDto> = collectPages(
        http, json,
        buildUrl(baseUrl, "indices", mapOf("format" to "json", "code_indice" to indice, "date_debut_prelevement" to since.toString(),
            "size" to PAGE_SIZE.toString(), "fields" to STATION_FIELDS)),
        HubEauPage.serializer(BioIndiceDto.serializer()), maxPages = 8,
    )
}

class HubEauFishApi(private val http: JsonHttp, private val baseUrl: String = BASE_URL, private val json: Json = HubEauJson) {
    companion object {
        const val BASE_URL = "https://hubeau.eaufrance.fr/api/v1/etat_piscicole/"
        const val FIELDS = "code_operation,code_station,libelle_station,date_operation,ipr_note,ipr_code_classe,protocole_peche," +
            "libelle_entite_hydrographique,libelle_commune,code_departement,longitude,latitude"
        const val PAGE_SIZE = 10_000
    }

    /** Pêches d'une station avec leur indice poissons rivière (IPR). */
    suspend fun indicateurs(code: String): List<FishIndicateurDto> = collectPages(
        http, json,
        buildUrl(baseUrl, "indicateurs", mapOf("format" to "json", "code_station" to code, "size" to "1000", "fields" to FIELDS)),
        HubEauPage.serializer(FishIndicateurDto.serializer()), maxPages = 3,
    )

    /** Toutes les pêches depuis [since] (carte ; ≈ 9 000 sur 6 ans constatées le 11/12/2026). */
    suspend fun indicateursSince(since: LocalDate): List<FishIndicateurDto> = collectPages(
        http, json,
        buildUrl(baseUrl, "indicateurs", mapOf("format" to "json", "date_operation_min" to since.toString(), "size" to PAGE_SIZE.toString(), "fields" to FIELDS)),
        HubEauPage.serializer(FishIndicateurDto.serializer()), maxPages = 4,
    )
}
