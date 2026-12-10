package fr.hydroscope.data.hubeau

import fr.hydroscope.core.network.ApiError
import fr.hydroscope.core.network.JsonHttp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import java.time.Instant

// ---------------------------------------------------------------------------------------------
// Relais radar HydroScope (tools/radar-relay) : le serveur du propriétaire récupère la lame d'eau
// radar de Météo-France (clé gardée sur le serveur) et publie des images PNG Web Mercator datées
// + un index.json. L'application ne contient aucune clé.
// ---------------------------------------------------------------------------------------------

data class RadarFrame(
    /** Heure réelle de fin d'observation de l'image (UTC), lue dans le fichier Météo-France. */
    val time: Instant,
    /** Adresse absolue de l'image PNG. */
    val url: String,
)

data class RadarLegendClass(val min: Double, val color: Long, val label: String)

data class RadarIndex(
    /** « observation » : seules des images observées sont publiées (pas de prévision). */
    val kind: String,
    val product: String?,
    val source: String,
    /** Emprise ouest, sud, est, nord (degrés) de chaque image. */
    val west: Double, val south: Double, val east: Double, val north: Double,
    val legend: List<RadarLegendClass>,
    val noDataColor: Long?,
    val noDataLabel: String?,
    val unit: String?,
    val generated: Instant?,
    /** Images de la plus ancienne à la plus récente. */
    val frames: List<RadarFrame>,
)

class RadarRelayApi(private val http: JsonHttp, private val baseUrl: String, private val json: Json = HubEauJson) {
    companion object {
        private fun JsonElement?.str(): String? = (this as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

        /** « #RRGGBB » → 0xFFRRGGBB (alpha opaque, la transparence est réglée par l'écran). */
        fun parseColor(s: String?): Long? {
            val h = s?.removePrefix("#") ?: return null
            if (h.length != 6) return null
            return h.toLongOrNull(16)?.let { 0xFF000000L or it }
        }

        fun parse(body: String, baseUrl: String, json: Json = HubEauJson): RadarIndex {
            val o = json.parseToJsonElement(body) as JsonObject
            val b = (o["bounds"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.doubleOrNull }
            require(b != null && b.size == 4) { "emprise absente" }
            val base = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
            val frames = (o["frames"] as? JsonArray).orEmpty().mapNotNull { f ->
                val fo = f as? JsonObject ?: return@mapNotNull null
                val t = fo["time"].str()?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: return@mapNotNull null
                val u = fo["url"].str() ?: return@mapNotNull null
                RadarFrame(t, if (u.startsWith("https://")) u else base + u.removePrefix("/"))
            }.sortedBy { it.time }
            val legend = (o["legend"] as? JsonArray).orEmpty().mapNotNull { l ->
                val lo = l as? JsonObject ?: return@mapNotNull null
                val min = (lo["min"] as? JsonPrimitive)?.doubleOrNull ?: return@mapNotNull null
                val c = parseColor(lo["color"].str()) ?: return@mapNotNull null
                RadarLegendClass(min, c, lo["label"].str() ?: min.toString())
            }
            val nd = o["nodata"] as? JsonObject
            return RadarIndex(
                kind = o["kind"].str() ?: "observation",
                product = o["product"].str(),
                source = o["source"].str() ?: "Météo-France",
                west = b[0], south = b[1], east = b[2], north = b[3],
                legend = legend,
                noDataColor = parseColor(nd?.get("color").str()),
                noDataLabel = nd?.get("label").str(),
                unit = o["unit"].str(),
                generated = o["generated"].str()?.let { runCatching { Instant.parse(it) }.getOrNull() },
                frames = frames,
            )
        }
    }

    suspend fun index(): RadarIndex {
        val url = (if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/") + "index.json"
        val body = http.getString(url)
        return withContext(Dispatchers.Default) {
            try { parse(body, baseUrl, json) } catch (e: Exception) { throw ApiError.Parse(url, e) }
        }
    }
}

/** Âge de la dernière image, pour avertir quand le relais ne se met plus à jour. */
fun RadarIndex.latestAgeMinutes(now: Instant): Long? = frames.lastOrNull()?.let { (now.epochSecond - it.time.epochSecond) / 60 }

