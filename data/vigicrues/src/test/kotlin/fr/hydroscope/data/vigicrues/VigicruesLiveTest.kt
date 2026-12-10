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
}
