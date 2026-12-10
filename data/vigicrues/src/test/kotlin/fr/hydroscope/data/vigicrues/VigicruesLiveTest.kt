package fr.hydroscope.data.vigicrues

import fr.hydroscope.core.model.Quantity
import fr.hydroscope.core.network.HttpClients
import fr.hydroscope.core.network.HttpConfig
import fr.hydroscope.core.network.JsonHttp
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test

/** Vérifications sur les services Vigicrues réels (job CI dédié, HYDROSCOPE_LIVE=1). */
class VigicruesLiveTest {
    private lateinit var api: VigicruesApi

    @Before fun setUp() {
        assumeTrue("HYDROSCOPE_LIVE=1 requis", System.getenv("HYDROSCOPE_LIVE") == "1")
        api = VigicruesApi(JsonHttp(HttpClients.create(HttpConfig("HydroScope-CI/0.1 (tests d'integration)"))))
    }

    /** Trace lisible dans le résumé du job CI (fichier HYDROSCOPE_LIVE_REPORT). */
    private fun notice(msg: String) {
        println("[Vigicrues live] $msg")
        System.getenv("HYDROSCOPE_LIVE_REPORT")?.takeIf { it.isNotBlank() }?.let { java.io.File(it).appendText("Vigicrues | $msg\n") }
    }

    @Test fun nationalVigilance() = runBlocking {
        val v = api.vigilance()
        notice("InfoVigiCru : ${v.size} tronçons, niveaux=${v.groupingBy { it.level }.eachCount()}, exemple maj=${v.firstOrNull()?.updatedAt}")
        assertTrue(v.size > 100)
        val shapes = api.vigilanceShapes()
        notice("Tracés : ${shapes.size} tronçons, ${shapes.sumOf { it.lines.sumOf { l -> l.size / 2 } }} points, emprise ${shapes.minOf { it.west }}..${shapes.maxOf { it.east }} / ${shapes.minOf { it.south }}..${shapes.maxOf { it.north }}")
        assertTrue(shapes.size > 100)
    }

    @Test fun sectionsAndStation() = runBlocking {
        val s = api.sections()
        notice("TronEntVigiCru : ${s.size} tronçons")
        assertTrue(s.size > 100)
        val st = api.sectionStations("RS41")
        notice("Stations du tronçon RS41 : $st")
        val info = api.station("U263401001")
        notice("station.json U263401001 : prevision=${info?.isForecastStation}, crues=${info?.historicFloods?.size}")
        val f = api.forecast("U263401001", Quantity.HEIGHT)
        notice("previsions.json U263401001 : ${f.points.size} points, produite=${f.producedAt}")
    }

    /** Géométrie des tronçons (type, système de coordonnées, emprise) et couches hydrographiques IGN. */
    @Test fun sectionGeometryAndIgnHydro() = runBlocking {
        val http = JsonHttp(HttpClients.create(HttpConfig("HydroScope-CI/0.1 (tests d'integration)")))
        val body = http.getString(VigicruesApi.BASE_URL + "1/InfoVigiCru.geojson")
        val root = kotlinx.serialization.json.Json.parseToJsonElement(body) as kotlinx.serialization.json.JsonObject
        notice("InfoVigiCru : clés racine=${root.keys}, crs=${root["crs"]}, taille=${body.length}")
        val feats = root["features"] as kotlinx.serialization.json.JsonArray
        val types = feats.groupingBy { ((it as kotlinx.serialization.json.JsonObject)["geometry"] as? kotlinx.serialization.json.JsonObject)?.get("type")?.toString() }.eachCount()
        notice("InfoVigiCru : types de géométrie=$types")
        val f0 = feats.first() as kotlinx.serialization.json.JsonObject
        notice("InfoVigiCru : propriétés=${(f0["properties"] as kotlinx.serialization.json.JsonObject).keys}, début géométrie=${f0["geometry"].toString().take(220)}")
        val nums = Regex("-?\\d+\\.\\d+").findAll(body.substring(body.indexOf("coordinates"))).take(4000).map { it.value.toDouble() }.toList()
        notice("InfoVigiCru : coordonnées min=${nums.minOrNull()} max=${nums.maxOrNull()} (sur ${nums.size} nombres)")
        val caps = HttpClients.create(HttpConfig("HydroScope-CI/0.1 (tests d'integration)")).newCall(
            okhttp3.Request.Builder().url("https://data.geopf.fr/wmts?SERVICE=WMTS&REQUEST=GetCapabilities").build(),
        ).execute().use { it.body?.string().orEmpty() }
        val ids = Regex("<ows:Identifier>([^<]*)</ows:Identifier>").findAll(caps).map { it.groupValues[1] }
            .filter { it.contains("HYDRO", true) || it.contains("COURS", true) || it.contains("EAU", false) }.distinct().toList()
        notice("IGN WMTS : couches hydro=${ids.take(40)}")
        val client = HttpClients.create(HttpConfig("HydroScope-CI/0.1 (tests d'integration)"))
        val layers = Regex("<Layer>(.*?)</Layer>", RegexOption.DOT_MATCHES_ALL).findAll(caps).map { it.groupValues[1] }.toList()
        for (id in listOf("HYDROGRAPHY.HYDROGRAPHY", "BDTOPO-DIFF-HYDROGRAPHIE", "MTE_MASSE-EAU-SURFACE_BASSIN-VERSANT")) {
            val block = layers.firstOrNull { it.contains("<ows:Identifier>$id</ows:Identifier>") } ?: continue
            val fmt = Regex("<Format>([^<]*)</Format>").findAll(block).map { it.groupValues[1] }.toSet()
            val tms = Regex("<TileMatrixSet>([^<]*)</TileMatrixSet>").findAll(block).map { it.groupValues[1] }.toSet()
            val style = Regex("<Style[^>]*>\\s*<ows:Title>[^<]*</ows:Title>\\s*(?:<ows:Abstract>[^<]*</ows:Abstract>\\s*)?<ows:Identifier>([^<]*)</ows:Identifier>").find(block)?.groupValues?.get(1)
                ?: Regex("<Style.*?<ows:Identifier>([^<]*)</ows:Identifier>", RegexOption.DOT_MATCHES_ALL).find(block)?.groupValues?.get(1)
            val title = Regex("<ows:Title>([^<]*)</ows:Title>").find(block)?.groupValues?.get(1)
            val tm = tms.firstOrNull() ?: "PM"
            val tile = "https://data.geopf.fr/wmts?SERVICE=WMTS&REQUEST=GetTile&VERSION=1.0.0&LAYER=$id&STYLE=${style ?: "normal"}" +
                "&TILEMATRIXSET=$tm&TILEMATRIX=10&TILEROW=361&TILECOL=530&FORMAT=${fmt.firstOrNull() ?: "image/png"}"
            val res = runCatching { client.newCall(okhttp3.Request.Builder().url(tile).build()).execute().use { r -> "HTTP ${r.code} ${r.header("Content-Type")} ${r.body?.bytes()?.size} o" } }
            notice("IGN WMTS $id ($title) : formats=$fmt matrices=$tms style=$style ; tuile z10 Besançon : ${res.getOrElse { it.toString() }}")
        }
    }
}
