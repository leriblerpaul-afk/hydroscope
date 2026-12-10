package fr.hydroscope.data.hubeau

import fr.hydroscope.core.network.ApiError
import fr.hydroscope.core.network.JsonHttp
import fr.hydroscope.core.network.buildUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

// ---------------------------------------------------------------------------------------------
// VigiEau (ministère de la Transition écologique) : restrictions d'usage de l'eau en vigueur.
// API publique sans clé : https://github.com/MTES-MCT/vigieau-api (GET /api/zones).
// Placée dans ce module « données publiques de l'eau » pour éviter un module de plus.
// ---------------------------------------------------------------------------------------------

data class VigiEauUsage(
    val nom: String,
    val thematique: String?,
    val description: String?,
    val concerneParticulier: Boolean?,
)

data class VigiEauZone(
    val nom: String?,
    val code: String?,
    /** Type de ressource : SUP (eaux superficielles), SOU (souterraines), AEP (eau potable). */
    val type: String?,
    /** vigilance, alerte, alerte_renforcee, crise (valeurs publiées par VigiEau). */
    val niveauGravite: String?,
    val departement: String?,
    val arreteDebut: String?,
    val arreteFin: String?,
    val arretePdf: String?,
    val arreteCadrePdf: String?,
    val usages: List<VigiEauUsage>,
)

/** Réponse : zone(s) en vigueur, ou aucune zone d'alerte trouvée (HTTP 404, message de VigiEau). */
sealed interface VigiEauResult {
    data class Zones(val zones: List<VigiEauZone>) : VigiEauResult
    data class NoZone(val message: String?) : VigiEauResult
}

class VigiEauApi(private val http: JsonHttp, private val baseUrl: String = BASE_URL, private val json: Json = HubEauJson) {
    companion object {
        const val BASE_URL = "https://api.vigieau.gouv.fr/api/"

        private fun JsonElement?.str(): String? = (this as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() && it != "null" }
        private fun JsonObject.s(vararg keys: String): String? = keys.firstNotNullOfOrNull { this[it].str() }

        /** Lecture tolérante : les champs absents restent null (jamais remplacés). */
        fun parseZone(o: JsonObject): VigiEauZone {
            val arrete = o["arrete"] as? JsonObject
            val usages = (o["usages"] as? JsonArray).orEmpty().mapNotNull { u ->
                val uo = u as? JsonObject ?: return@mapNotNull null
                val nom = uo.s("nom", "usage") ?: return@mapNotNull null
                VigiEauUsage(
                    nom = nom,
                    thematique = uo.s("thematique"),
                    description = uo.s("description"),
                    concerneParticulier = (uo["concerneParticulier"] as? JsonPrimitive)?.booleanOrNull,
                )
            }
            return VigiEauZone(
                nom = o.s("nom"),
                code = o.s("code"),
                type = o.s("type"),
                niveauGravite = o.s("niveauGravite"),
                departement = o.s("departement"),
                arreteDebut = arrete?.s("dateDebutValidite"),
                arreteFin = arrete?.s("dateFinValidite"),
                arretePdf = arrete?.s("cheminFichier"),
                arreteCadrePdf = arrete?.s("cheminFichierArreteCadre"),
                usages = usages,
            )
        }

        fun parse(body: String, json: Json = HubEauJson): List<VigiEauZone> = when (val e = json.parseToJsonElement(body)) {
            is JsonArray -> e.mapNotNull { (it as? JsonObject)?.let(::parseZone) }
            is JsonObject -> listOf(parseZone(e))
            else -> emptyList()
        }
    }

    /** Zone(s) d'alerte en vigueur au point donné, pour un type de ressource (SUP par défaut). */
    suspend fun zonesAt(lon: Double, lat: Double, zoneType: String? = "SUP"): VigiEauResult {
        val url = buildUrl(baseUrl, "zones", mapOf("lon" to lon.toString(), "lat" to lat.toString(), "zoneType" to zoneType))
        val body = try {
            http.getString(url)
        } catch (e: ApiError.Http) {
            if (e.code == 404) return VigiEauResult.NoZone(null)
            throw e
        }
        return withContext(Dispatchers.Default) {
            try { VigiEauResult.Zones(parse(body, json)) } catch (e: Exception) { throw ApiError.Parse(url, e) }
        }
    }

    suspend fun raw(path: String, params: Map<String, String?>): String = http.getString(buildUrl(baseUrl, path, params))
}
