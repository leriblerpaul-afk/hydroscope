package fr.hydroscope.data.hubeau

import fr.hydroscope.core.network.HttpClients
import fr.hydroscope.core.network.HttpConfig
import fr.hydroscope.core.network.JsonHttp
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

/** Vérifications sur Hub'Eau Piézométrie réel (job CI dédié, HYDROSCOPE_LIVE=1). */
class HubEauPiezoLiveTest {
    private lateinit var api: HubEauPiezoApi

    @Before fun setUp() {
        assumeTrue("HYDROSCOPE_LIVE=1 requis", System.getenv("HYDROSCOPE_LIVE") == "1")
        api = HubEauPiezoApi(JsonHttp(HttpClients.create(HttpConfig("HydroScope-CI/0.1 (tests d'integration)"))))
    }

    private fun notice(msg: String) {
        println("[Hub'Eau piézo live] $msg")
        System.getenv("HYDROSCOPE_LIVE_REPORT")?.takeIf { it.isNotBlank() }?.let { java.io.File(it).appendText("Piézo | $msg\n") }
    }

    @Test fun referentialAndChronicles() = runBlocking {
        val since = LocalDate.now().minusYears(2).toString()
        notice("Paramètre date_recherche=$since : " + api.rawCount(mapOf("date_recherche" to since)))
        val total = api.stationCount()
        notice("Référentiel piézo national : $total stations (profondeur max ${HubEauPiezoApi.MAX_DEPTH})")
        assertTrue(total > 1000)
        val d25 = api.allStationsOf("25")
        val recent = d25.count { s -> s.dateFin?.take(10)?.let { LocalDate.parse(it) }?.isAfter(LocalDate.now().minusYears(1)) == true }
        notice("Doubs (25) : ${d25.size} piézomètres, $recent avec mesure depuis moins d'un an, avec coordonnées : ${d25.count { it.latitude != null }}")
        val s = api.station("BSS001KWDK")
        notice("BSS001KWDK : $s")
        assertTrue(s != null)
        val all = api.chroniques("BSS001KWDK")
        notice("Chronique BSS001KWDK : ${all.size} jours, ${all.firstOrNull()?.date} → ${all.lastOrNull()?.date}, dernier=${all.lastOrNull()}")
        assertTrue(all.size > 1000)
        val tr = api.chroniquesTr("BSS001KWDK", LocalDate.now().minusDays(4))
        notice("Temps réel BSS001KWDK sur 4 j : ${tr.size} valeurs, premier=${tr.firstOrNull()}, dernier=${tr.lastOrNull()}")
    }
}
