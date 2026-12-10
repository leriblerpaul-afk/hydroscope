package fr.hydroscope.data.hubeau

import fr.hydroscope.core.network.HttpClients
import fr.hydroscope.core.network.HttpConfig
import fr.hydroscope.core.network.JsonHttp
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

/** Constats sur Hub'Eau Température et Écoulement réels (job CI dédié, HYDROSCOPE_LIVE=1). */
class HubEauEnvironmentLiveTest {
    private lateinit var http: JsonHttp

    @Before fun setUp() {
        assumeTrue("HYDROSCOPE_LIVE=1 requis", System.getenv("HYDROSCOPE_LIVE") == "1")
        http = JsonHttp(HttpClients.create(HttpConfig("HydroScope-CI/0.1 (tests d'integration)")))
    }

    private fun notice(msg: String) {
        println("[Hub'Eau env live] $msg")
        System.getenv("HYDROSCOPE_LIVE_REPORT")?.takeIf { it.isNotBlank() }?.let { java.io.File(it).appendText("Env | $msg\n") }
    }

    @Test fun temperature() = runBlocking {
        val api = HubEauTemperatureApi(http)
        notice("Température station brut : " + api.raw("station", mapOf("format" to "json", "size" to "1")).take(1500))
        val st = api.stations()
        notice("Température : ${st.size} stations, avec coordonnées ${st.count { it.latitude != null }}, exemple ${st.firstOrNull()}")
        val code = st.firstOrNull { it.departement == "25" }?.code ?: st.first().code!!
        notice("Chronique brut ($code) : " + api.raw("chronique", mapOf("code_station" to code, "size" to "2", "sort" to "desc")).take(1500))
        val ch = api.chronique(code, LocalDate.now().minusYears(1))
        notice("Chronique $code sur 1 an : ${ch.size} mesures, plus récente ${ch.firstOrNull()}, plus ancienne ${ch.lastOrNull()}")
        val recent = api.raw("chronique", mapOf("date_debut_mesure" to LocalDate.now().minusDays(30).toString(), "size" to "1", "fields" to "code_station"))
        notice("Mesures de moins de 30 jours (toutes stations) : ${recent.take(300)}")
    }

    @Test fun ecoulement() = runBlocking {
        val api = HubEauEcoulementApi(http)
        notice("ONDE observation brut : " + api.raw("observations", mapOf("format" to "json", "size" to "1", "sort" to "desc")).take(1500))
        notice("ONDE station brut : " + api.raw("stations", mapOf("format" to "json", "size" to "1")).take(1200))
        notice("ONDE campagne brut : " + api.raw("campagnes", mapOf("format" to "json", "size" to "1", "sort" to "desc")).take(800))
        val obs = api.observations(LocalDate.now().minusDays(400))
        val latest = obs.groupBy { it.code }.mapValues { it.value.maxBy { o -> o.date ?: "" } }
        notice("ONDE : ${obs.size} observations sur 400 j, ${latest.size} stations, plus récente ${obs.maxOfOrNull { it.date ?: "" }}, codes ${obs.groupingBy { "${it.codeEcoulement}=${it.libelleEcoulement}" }.eachCount()}")
    }
}
