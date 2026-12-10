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
        for ((path, params) in listOf(
            "station" to mapOf("format" to "json", "size" to "2", "code_departement" to "25"),
            "station" to mapOf("format" to "json", "size" to "1"),
            "chronique" to mapOf("format" to "json", "size" to "2", "code_station" to "06462950", "sort" to "desc"),
            "chronique" to mapOf("format" to "json", "size" to "1", "date_debut_mesure" to LocalDate.now().minusDays(20).toString(), "fields" to "code_station,date_mesure_temp"),
        )) {
            val r = runCatching { api.raw(path, params) }
            notice("Température $path $params : count=" + r.fold({ it.substringAfter("\"count\":").take(8) + " " + it.substringAfter("\"data\"").take(700) }, { "ERREUR $it" }))
        }
        for (back in listOf(3L, 30L, 200L)) {
            val d = LocalDate.now().minusDays(back)
            val codes = runCatching { api.stationCodesOn(d) }
            notice("Température stations actives le $d : ${codes.getOrNull()?.size} ${codes.exceptionOrNull() ?: ""} ${codes.getOrNull()?.take(8)}")
        }
        val st = runCatching { api.stations("25") }
        notice("Température stations Doubs : ${st.getOrNull()?.size} ${st.exceptionOrNull() ?: ""} exemple ${st.getOrNull()?.firstOrNull()}")
        val code = st.getOrNull()?.firstOrNull()?.code ?: return@runBlocking
        val ch = runCatching { api.chronique(code, LocalDate.now().minusYears(1)) }
        notice("Chronique $code sur 1 an : ${ch.getOrNull()?.size} ${ch.exceptionOrNull() ?: ""} plus récente ${ch.getOrNull()?.firstOrNull()} plus ancienne ${ch.getOrNull()?.lastOrNull()}")
    }

    @Test fun ecoulement() = runBlocking {
        val api = HubEauEcoulementApi(http)
        notice("ONDE observation brut : " + api.raw("observations", mapOf("format" to "json", "size" to "1", "sort" to "desc")).take(1500))
        notice("ONDE station brut : " + api.raw("stations", mapOf("format" to "json", "size" to "1")).take(1200))
        notice("ONDE campagne brut : " + api.raw("campagnes", mapOf("format" to "json", "size" to "1", "sort" to "desc")).take(800))
        val obs = api.observations(LocalDate.now().minusDays(400))
        val latest = obs.groupBy { it.code }.mapValues { it.value.maxBy { o -> o.date ?: "" } }
        notice("ONDE exemple analysé : ${obs.firstOrNull()} ; avec coordonnées ${obs.count { it.latitude != null }}/${obs.size}")
        notice("ONDE : ${obs.size} observations sur 400 j, ${latest.size} stations, plus récente ${obs.maxOfOrNull { it.date ?: "" }}, codes ${obs.groupingBy { "${it.codeEcoulement}=${it.libelleEcoulement}" }.eachCount()}")
    }
}
