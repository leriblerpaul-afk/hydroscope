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
            "chronique" to mapOf("format" to "json", "size" to "2", "code_station" to "06462950", "sort" to "desc"),
            "chronique" to mapOf("format" to "json", "size" to "1", "date_debut_mesure" to LocalDate.now().minusDays(20).toString(), "fields" to "code_station,date_mesure_temp"),
        )) {
            val r = runCatching { api.raw(path, params) }
            notice("Température $path $params : count=" + r.fold({ it.substringAfter("\"count\":").take(8) + " " + it.substringAfter("\"data\"").take(300) }, { "ERREUR $it" }))
        }
        for (back in listOf(3L, 30L, 200L)) {
            val d = LocalDate.now().minusDays(back)
            val codes = runCatching { api.stationCodesOn(d) }
            notice("Température stations actives le $d : ${codes.getOrNull()?.size} ${codes.exceptionOrNull() ?: ""} ${codes.getOrNull()?.take(5)}")
        }
        // Qualification des mesures (constat du 10/12/2026 : 41,3 °C publiés à 05191900 le 17/06/2026).
        val q = runCatching { api.chronique("05191900", LocalDate.now().minusDays(400), maxPages = 3) }
        q.getOrNull()?.let { l ->
            val byQ = l.groupBy { "${it.codeQualification}=${it.qualification}" }
            notice("Qualif 05191900 : ${l.size} mesures ; " + byQ.entries.joinToString(" ; ") { (k, v) ->
                "$k n=${v.size} max=${v.mapNotNull { it.resultat }.maxOrNull()} >30=${v.count { (it.resultat ?: 0.0) > 30 }}"
            } + " ; exemple >30 : ${l.filter { (it.resultat ?: 0.0) > 30 }.take(3)}")
        } ?: notice("Qualif 05191900 : ERREUR ${q.exceptionOrNull()}")
        val st = runCatching { api.stations("25") }
        notice("Température stations Doubs : ${st.getOrNull()?.size} ${st.exceptionOrNull() ?: ""} exemple ${st.getOrNull()?.firstOrNull()}")
        val code = st.getOrNull()?.firstOrNull()?.code ?: return@runBlocking
        val ch = runCatching { api.chronique(code, LocalDate.now().minusYears(1)) }
        notice("Chronique $code sur 1 an : ${ch.getOrNull()?.size} ${ch.exceptionOrNull() ?: ""} plus récente ${ch.getOrNull()?.firstOrNull()} plus ancienne ${ch.getOrNull()?.lastOrNull()}")
    }

    @Test fun vigieau() = runBlocking {
        val api = VigiEauApi(http)
        // Besançon (centre), Vuillafans (Loue), et un point en mer (aucune zone attendue).
        for ((lon, lat) in listOf(6.0241 to 47.2378, 6.2077 to 47.0743, -6.0 to 46.0)) {
            for (t in listOf("SUP", "SOU")) {
                val raw = runCatching { api.raw("zones", mapOf("lon" to "$lon", "lat" to "$lat", "zoneType" to t)) }
                notice("VigiEau $lon,$lat $t : " + raw.fold({ it.take(500) }, { "ERREUR $it" }))
            }
        }
        val r = runCatching { api.zonesAt(6.0241, 47.2378) }
        notice("VigiEau analysé Besançon : ${r.getOrNull() ?: r.exceptionOrNull()}".take(600))
        val noAlert = runCatching { api.raw("zones", mapOf("commune" to "25056")) }
        notice("VigiEau commune 25056 : " + noAlert.fold({ it.take(300) }, { "ERREUR $it" }))
    }

    @Test fun ecoulement() = runBlocking {
        val api = HubEauEcoulementApi(http)
        val obs = api.observations(LocalDate.now().minusDays(400))
        val latest = obs.groupBy { it.code }.mapValues { it.value.maxBy { o -> o.date ?: "" } }
        notice("ONDE exemple analysé : ${obs.firstOrNull()} ; avec coordonnées ${obs.count { it.latitude != null }}/${obs.size}")
        notice("ONDE : ${obs.size} observations sur 400 j, ${latest.size} stations, plus récente ${obs.maxOfOrNull { it.date ?: "" }}, codes ${obs.groupingBy { "${it.codeEcoulement}=${it.libelleEcoulement}" }.eachCount()}")
    }

    /** Qualité des cours d'eau (v2) : champs, volumes, délais de publication (sonde avant développement). */
    @Test fun qualiteRivieres() = runBlocking {
        val base = "https://hubeau.eaufrance.fr/api/v2/qualite_rivieres/"
        suspend fun get(path: String, q: String): String = runCatching { http.getString(base + path + "?" + q) }.getOrElse { "ERREUR $it" }
        val st = get("station_pc", "format=json&size=3&code_departement=25")
        notice("Qualité station_pc dép. 25 : count=${st.substringAfter("\"count\":").take(8)} ${st.substringAfter("\"data\"").take(1400)}")
        val all = get("station_pc", "format=json&size=1&fields=code_station")
        notice("Qualité station_pc France : count=${all.substringAfter("\"count\":").take(10)}")
        val recent = get("station_pc", "format=json&size=1&fields=code_station&date_debut_prelevement=" + LocalDate.now().minusDays(365))
        notice("Qualité stations avec prélèvement depuis 1 an : count=${recent.substringAfter("\"count\":").take(10)}")
        val code = Regex("\"code_station\":\"([^\"]+)\"").find(st)?.groupValues?.get(1)
        if (code != null) {
            val an = get("analyse_pc", "format=json&size=3&sort=desc&code_station=$code")
            notice("Qualité analyse_pc $code (3 dernières) : count=${an.substringAfter("\"count\":").take(10)} ${an.substringAfter("\"data\"").take(2200)}")
        }
        for ((p, lib) in listOf("1340" to "nitrates", "1311" to "O2 dissous", "1433" to "orthophosphates", "1350" to "P total", "1335" to "ammonium",
            "1339" to "nitrites", "1313" to "DBO5", "1302" to "pH", "1303" to "conductivité", "1301" to "température", "1312" to "saturation O2", "1305" to "MES")) {
            val r = get("analyse_pc", "format=json&size=1&sort=desc&code_parametre=$p&code_departement=25&fields=libelle_parametre,symbole_unite,date_prelevement,resultat,code_remarque,mnemo_remarque,code_station")
            notice("Qualité param $p ($lib) : count=${r.substringAfter("\"count\":").take(8)} ${r.substringAfter("\"data\"").take(330)}")
        }
        val last = get("analyse_pc", "format=json&size=1&sort=desc&fields=date_prelevement,code_station&date_debut_prelevement=" + LocalDate.now().minusDays(120))
        notice("Qualité prélèvement le plus récent (France) : ${last.substringAfter("\"data\"").take(200)}")
    }
}
