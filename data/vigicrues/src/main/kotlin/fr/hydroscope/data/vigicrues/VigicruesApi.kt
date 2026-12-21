package fr.hydroscope.data.vigicrues

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import fr.hydroscope.core.model.FloodSection
import fr.hydroscope.core.model.FloodStationInfo
import fr.hydroscope.core.model.Forecast
import fr.hydroscope.core.model.ForecastPoint
import fr.hydroscope.core.model.HistoricFlood
import fr.hydroscope.core.model.OfficialVigilance
import fr.hydroscope.core.model.Quantity
import fr.hydroscope.core.model.VigilanceLevel
import fr.hydroscope.core.network.ApiError
import fr.hydroscope.core.network.JsonHttp
import fr.hydroscope.core.network.buildUrl
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Services publics Vigicrues, sans clé (https://www.vigicrues.gouv.fr/services/v1.1).
 * Les chemins utilisés sont ceux exploités en production par Débits Doubs-Loue et vérifiés
 * par le test d'intégration `VigicruesLiveTest`.
 */
class VigicruesApi(
    private val http: JsonHttp,
    private val baseUrl: String = BASE_URL,
    private val clock: () -> Instant = Instant::now,
) {
    companion object {
        const val BASE_URL = "https://www.vigicrues.gouv.fr/services/"
        private val json = Json { ignoreUnknownKeys = true; isLenient = true }
        private val PARIS: ZoneId = ZoneId.of("Europe/Paris")
        private val geoDate = DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm:ss.SSS")
    }

    /** Analyse hors du fil principal (le GeoJSON national pèse plusieurs Mo). */
    private suspend fun parse(url: String, body: String): JsonElement = withContext(Dispatchers.Default) {
        try {
            json.parseToJsonElement(body)
        } catch (e: Exception) {
            throw ApiError.Parse(url, e)
        }
    }

    /** Tronçons de vigilance (référentiel national). */
    suspend fun sections(): List<FloodSection> {
        val url = buildUrl(baseUrl, "TronEntVigiCru.json", emptyMap())
        return VigicruesParsers.sections(parse(url, http.getString(url)))
    }

    /** Stations rattachées à un tronçon. */
    suspend fun sectionStations(sectionCode: String): List<Pair<String, String>> {
        val url = buildUrl(baseUrl, "TronEntVigiCru.json", mapOf("CdEntVigiCru" to sectionCode, "TypEntVigiCru" to "8"))
        return VigicruesParsers.sectionStations(parse(url, http.getString(url)))
    }

    /** Vigilance en cours de tous les tronçons (GeoJSON national, environ 2 Mo). */
    suspend fun vigilance(): List<OfficialVigilance> {
        val url = buildUrl(baseUrl, "1/InfoVigiCru.geojson", emptyMap())
        return VigicruesParsers.vigilance(parse(url, http.getString(url)), clock())
    }

    /** Vigilance + tracé de chaque tronçon (même GeoJSON national), pour la carte. */
    suspend fun vigilanceShapes(): List<VigilanceShape> {
        val url = buildUrl(baseUrl, "1/InfoVigiCru.geojson", emptyMap())
        return VigicruesParsers.vigilanceShapes(parse(url, http.getString(url)))
    }

    suspend fun station(code: String): FloodStationInfo? {
        val url = buildUrl(baseUrl, "station.json/index.php", mapOf("CdStationHydro" to code))
        return VigicruesParsers.station(code, parse(url, http.getString(url)))
    }

    /** Prévision officielle ; liste de points vide hors épisode de crue. */
    suspend fun forecast(code: String, quantity: Quantity): Forecast {
        val url = buildUrl(
            baseUrl, "previsions.json/index.php",
            mapOf(
                "CdStationHydro" to code,
                "FormatDate" to "iso",
                "GrdSimul" to if (quantity == Quantity.DISCHARGE) "Q" else null,
            ),
        )
        return VigicruesParsers.forecast(code, quantity, parse(url, http.getString(url)))
    }
}

/** Lecture tolérante des réponses Vigicrues (fonctions pures, testées). */
/**
 * Tracé d'un tronçon de vigilance : [lines] = polylignes en degrés WGS84, chacune en
 * coordonnées alternées lon, lat (constaté en CI le 10/12/2026 : MultiLineString, sans « crs »).
 */
class VigilanceShape(
    val sectionCode: String,
    val sectionLabel: String,
    val level: VigilanceLevel,
    val lines: List<DoubleArray>,
) {
    val west: Double = lines.minOfOrNull { l -> (l.indices step 2).minOf { l[it] } } ?: 0.0
    val east: Double = lines.maxOfOrNull { l -> (l.indices step 2).maxOf { l[it] } } ?: 0.0
    val south: Double = lines.minOfOrNull { l -> (1 until l.size step 2).minOf { l[it] } } ?: 0.0
    val north: Double = lines.maxOfOrNull { l -> (1 until l.size step 2).maxOf { l[it] } } ?: 0.0
}

object VigicruesParsers {
    /** Polylignes d'une géométrie GeoJSON LineString ou MultiLineString (autres types ignorés). */
    fun lines(geometry: JsonObject?): List<DoubleArray> {
        val type = (geometry?.get("type") as? JsonPrimitive)?.contentOrNull ?: return emptyList()
        val coords = geometry["coordinates"] as? JsonArray ?: return emptyList()
        fun line(a: JsonArray): DoubleArray? {
            val out = DoubleArray(a.size * 2)
            var n = 0
            for (p in a) {
                val xy = p as? JsonArray ?: continue
                val x = (xy.getOrNull(0) as? JsonPrimitive)?.doubleOrNull ?: continue
                val y = (xy.getOrNull(1) as? JsonPrimitive)?.doubleOrNull ?: continue
                if (x !in -180.0..180.0 || y !in -90.0..90.0) return null // coordonnées non géographiques : ignorées
                out[n++] = x; out[n++] = y
            }
            return if (n >= 4) out.copyOf(n) else null
        }
        return when (type) {
            "LineString" -> listOfNotNull(line(coords))
            "MultiLineString" -> coords.mapNotNull { (it as? JsonArray)?.let(::line) }
            else -> emptyList()
        }
    }

    /** Tronçons avec niveau connu et tracé ; un niveau inconnu est ignoré, jamais coloré en vert. */
    fun vigilanceShapes(root: JsonElement): List<VigilanceShape> {
        val features = (root as? JsonObject)?.get("features") as? JsonArray ?: return emptyList()
        return features.mapNotNull { f ->
            val o = f as? JsonObject ?: return@mapNotNull null
            val p = o["properties"] as? JsonObject ?: return@mapNotNull null
            val code = p.str("CdEntCru") ?: return@mapNotNull null
            val level = VigilanceLevel.fromCode(p.int("NivInfViCr")) ?: return@mapNotNull null
            val lines = lines(o["geometry"] as? JsonObject)
            if (lines.isEmpty()) null else VigilanceShape(code, (p.strCi("lbentcru")?.takeIf { it.isNotBlank() } ?: code), level, lines)
        }.distinctBy { it.sectionCode }
    }

    private fun JsonObject.str(k: String): String? = (this[k] as? JsonPrimitive)?.contentOrNull

    /** Propriété lue sans tenir compte de la casse (« lbentcru » puis « LbEntCru » constaté le 19/12/2026). */
    private fun JsonObject.strCi(k: String): String? =
        str(k) ?: entries.firstOrNull { it.key.equals(k, ignoreCase = true) }?.let { (it.value as? JsonPrimitive)?.contentOrNull }
    private fun JsonObject.num(k: String): Double? = (this[k] as? JsonPrimitive)?.let { it.doubleOrNull ?: it.contentOrNull?.toDoubleOrNull() }
    private fun JsonObject.int(k: String): Int? = (this[k] as? JsonPrimitive)?.let { it.intOrNull ?: it.contentOrNull?.toIntOrNull() }

    private fun instant(s: String?): Instant? = s?.let {
        runCatching { OffsetDateTime.parse(it).toInstant() }.getOrNull()
            ?: runCatching { Instant.parse(it) }.getOrNull()
    }

    fun sections(root: JsonElement): List<FloodSection> {
        val list = (root as? JsonObject)?.get("ListEntVigiCru") as? JsonArray ?: return emptyList()
        return list.mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            if (o.str("TypEntVigiCru") != "8") return@mapNotNull null
            FloodSection(o.str("CdEntVigiCru") ?: return@mapNotNull null, o.str("LbEntVigiCru").orEmpty())
        }.sortedBy { it.label }
    }

    fun sectionStations(root: JsonElement): List<Pair<String, String>> {
        val first = ((root as? JsonObject)?.get("ListEntVigiCru") as? JsonArray)?.firstOrNull() as? JsonObject ?: return emptyList()
        val children = first["aNMoinsUn"] as? JsonArray ?: return emptyList()
        return children.mapNotNull { c ->
            val o = c as? JsonObject ?: return@mapNotNull null
            (o.str("CdEntVigiCruInferieur") ?: return@mapNotNull null) to o.str("LbEntVigiCruInferieur").orEmpty()
        }
    }

    /**
     * InfoVigiCru.geojson : propriétés `CdEntCru` (tronçon), `lbentcru` (libellé), `NivInfViCr`
     * (niveau 1 à 4), `dhmentcru` (date de modification, « yyyy/MM/dd HH:mm:ss.SSS », heure légale
     * française supposée : à confirmer). Un niveau inconnu est ignoré, jamais remplacé par « vert ».
     */
    fun vigilance(root: JsonElement, acquiredAt: Instant): List<OfficialVigilance> {
        val features = (root as? JsonObject)?.get("features") as? JsonArray ?: return emptyList()
        return features.mapNotNull { f ->
            val p = (f as? JsonObject)?.get("properties") as? JsonObject ?: return@mapNotNull null
            val code = p.str("CdEntCru") ?: return@mapNotNull null
            val level = VigilanceLevel.fromCode(p.int("NivInfViCr")) ?: return@mapNotNull null
            OfficialVigilance(
                sectionCode = code,
                sectionLabel = (p.strCi("lbentcru")?.takeIf { it.isNotBlank() } ?: code),
                level = level,
                updatedAt = p.strCi("dhmentcru")?.let { s ->
                    runCatching {
                        LocalDateTime.parse(s, DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm:ss.SSS"))
                            .atZone(ZoneId.of("Europe/Paris")).toInstant()
                    }.getOrNull()
                },
                acquiredAt = acquiredAt,
            )
        }.distinctBy { it.sectionCode }
    }

    fun station(code: String, root: JsonElement): FloodStationInfo? {
        val o = root as? JsonObject ?: return null
        val vc = o["VigilanceCrues"] as? JsonObject
        val floods = (vc?.get("CruesHistoriques") as? JsonArray)?.mapNotNull { e ->
            val f = e as? JsonObject ?: return@mapNotNull null
            HistoricFlood(
                label = f.str("LbUsuel").orEmpty(),
                heightM = f.num("ValHauteur")?.takeIf { it > 0 },
                dischargeM3s = f.num("ValDebit")?.takeIf { it > 0 },
            )
        }.orEmpty()
        return FloodStationInfo(
            code = o.str("CdStationHydro") ?: code,
            label = o.str("LbStationHydro") ?: code,
            riverLabel = o.str("LbCoursEau"),
            isForecastStation = vc?.str("StationPrevision") == "true",
            historicFloods = floods,
        )
    }

    fun forecast(code: String, quantity: Quantity, root: JsonElement): Forecast {
        val simul = (root as? JsonObject)?.get("Simul") as? JsonObject
            ?: return Forecast(code, quantity, null, emptyList(), null)
        val points = (simul["Prevs"] as? JsonArray)?.mapNotNull { e ->
            val p = e as? JsonObject ?: return@mapNotNull null
            val t = instant(p.str("DtPrev")) ?: return@mapNotNull null
            val mean = p.num("ResMoyPrev") ?: return@mapNotNull null
            ForecastPoint(t, p.num("ResMinPrev"), mean, p.num("ResMaxPrev"))
        }.orEmpty().sortedBy { it.time }
        return Forecast(
            stationCode = code,
            quantity = quantity,
            producedAt = instant(simul.str("DtProdSimul")),
            points = points,
            comment = simul.str("CommentSimul")?.takeIf { it.isNotBlank() },
        )
    }
}
