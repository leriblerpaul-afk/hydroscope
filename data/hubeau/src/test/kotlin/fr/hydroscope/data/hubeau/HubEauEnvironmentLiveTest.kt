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
        val rec25 = get("station_pc", "format=json&size=3&code_departement=25&fields=code_station,libelle_station,nom_cours_eau&date_debut_prelevement=" + LocalDate.now().minusDays(365))
        notice("Qualité stations dép. 25 prélevées depuis 1 an : ${rec25.substringAfter("\"count\":").take(6)} ${rec25.substringAfter("\"data\"").take(400)}")
        val code = Regex("\"code_station\":\"([^\"]+)\"").find(rec25)?.groupValues?.get(1)
        if (code != null) {
            val an = get("analyse_pc", "format=json&size=400&sort=desc&code_station=$code&date_debut_prelevement=" + LocalDate.now().minusDays(400) +
                "&fields=code_parametre,libelle_parametre,symbole_unite,date_prelevement,resultat,code_remarque,mnemo_remarque,code_qualification,libelle_qualification,code_fraction,libelle_fraction,code_groupe_parametres")
            notice("Qualité analyse_pc $code depuis 400 j : count=${an.substringAfter("\"count\":").take(8)}")
            val o = runCatching { kotlinx.serialization.json.Json.parseToJsonElement(an) as kotlinx.serialization.json.JsonObject }.getOrNull()
            val data = (o?.get("data") as? kotlinx.serialization.json.JsonArray).orEmpty()
            notice("Qualité clés analyse : ${(data.firstOrNull() as? kotlinx.serialization.json.JsonObject)?.keys}")
            val dates = data.mapNotNull { (it as kotlinx.serialization.json.JsonObject)["date_prelevement"]?.toString() }.distinct()
            notice("Qualité dates de prélèvement $code : ${dates.take(15)}")
            val byParam = data.groupBy { (it as kotlinx.serialization.json.JsonObject)["code_parametre"].toString().trim('"') }
            for (pc in listOf("1340", "1311", "1312", "1433", "1350", "1335", "1339", "1313", "1302", "1303", "1301", "1305", "1841")) {
                val first = byParam[pc]?.firstOrNull() as? kotlinx.serialization.json.JsonObject
                notice("Qualité $code param $pc : ${byParam[pc]?.size ?: 0} analyses ; dernière=${first?.let { f -> listOf("libelle_parametre", "resultat", "symbole_unite", "date_prelevement", "code_remarque", "mnemo_remarque", "libelle_qualification", "libelle_fraction").joinToString(" | ") { k -> f[k].toString() } }}")
            }
            notice("Qualité groupes $code : ${data.groupingBy { (it as kotlinx.serialization.json.JsonObject)["code_groupe_parametres"].toString() }.eachCount().entries.take(10)}")
            val multi = get("analyse_pc", "format=json&size=5&sort=desc&code_station=$code&code_parametre=1340,1311,1433,1335&date_debut_prelevement=" +
                LocalDate.now().minusDays(3650) + "&fields=code_parametre,date_prelevement,heure_prelevement,resultat,symbole_unite,code_remarque,code_qualification,code_statut,libelle_statut")
            notice("Qualité liste de paramètres $code sur 10 ans : count=${multi.substringAfter("\"count\":").take(8)} ${multi.substringAfter("\"data\"").take(900)}")
        }
        val t0 = System.currentTimeMillis()
        val map = get("station_pc", "format=json&size=20000&fields=code_station,libelle_station,longitude,latitude,nom_cours_eau,libelle_commune,code_departement&date_debut_prelevement=" + LocalDate.now().minusDays(365))
        notice("Qualité stations carte (1 an) : ${map.length} octets en ${System.currentTimeMillis() - t0} ms, count=${map.substringAfter("\"count\":").take(8)} next=${map.substringAfter("\"next\":").take(60)}")
        val big = get("analyse_pc", "format=json&size=3&sort=desc&code_station=06017100&fields=date_prelevement,code_parametre,resultat")
        notice("Qualité 06017100 toutes analyses : count=${big.substringAfter("\"count\":").take(10)} ${big.substringAfter("\"data\"").take(300)}")
    }

    /** Hydrobiologie, poissons et bactériologie : champs et volumes (sonde du 11/12/2026). */
    @Test fun biologieEtBacterio() = runBlocking {
        val api = "https://hubeau.eaufrance.fr/api/"
        suspend fun get(path: String, q: String): String = runCatching { http.getString(api + path + "?" + q) }.getOrElse { "ERREUR $it" }
        fun count(b: String) = b.substringAfter("\"count\":").take(9)
        fun data(b: String, n: Int) = b.substringAfter("\"data\"").take(n)
        val since = LocalDate.now().minusYears(6)
        val sh = get("v1/hydrobio/stations_hydrobio", "format=json&size=1&code_departement=25")
        notice("Bio stations_hydrobio dép. 25 : count=${count(sh)} ${data(sh, 1500)}")
        notice("Bio stations_hydrobio France : count=${count(get("v1/hydrobio/stations_hydrobio", "format=json&size=1&fields=code_station_hydrobio"))}")
        val ind = get("v1/hydrobio/indices", "format=json&size=2&sort=desc&code_indice=7613&code_departement=25")
        notice("Bio indices I2M2 dép. 25 : count=${count(ind)} ${data(ind, 1800)}")
        for (c in listOf("7613", "5910", "5856", "2928")) {
            notice("Bio indice $c depuis $since : count=${count(get("v1/hydrobio/indices", "format=json&size=1&fields=code_station_hydrobio&code_indice=$c&date_debut_prelevement=$since"))}")
        }
        val t0 = System.currentTimeMillis()
        val big = get("v1/hydrobio/indices", "format=json&size=20000&fields=code_station_hydrobio,code_indice,date_prelevement,resultat_indice,longitude,latitude&code_indice=7613,5910&date_debut_prelevement=$since")
        notice("Bio indices I2M2+IBGN 6 ans : ${big.length} octets en ${System.currentTimeMillis() - t0} ms, count=${count(big)} next=${big.substringAfter("\"next\":").take(40)} ${data(big, 300)}")
        val ps = get("v1/etat_piscicole/stations", "format=json&size=1&code_departement=25")
        notice("Poissons stations dép. 25 : count=${count(ps)} ${data(ps, 1500)}")
        val pi = get("v1/etat_piscicole/indicateurs", "format=json&size=1&code_departement=25")
        notice("Poissons indicateurs dép. 25 : count=${count(pi)} ${data(pi, 1800)}")
        notice("Poissons indicateurs France depuis $since : count=${count(get("v1/etat_piscicole/indicateurs", "format=json&size=1&fields=code_station&date_operation_min=$since"))}")
        val t1 = System.currentTimeMillis()
        val fbig = get("v1/etat_piscicole/indicateurs", "format=json&size=20000&fields=code_station,date_operation,ipr_note,ipr_code_classe,ipr_libelle_classe,longitude,latitude,libelle_station&date_operation_min=$since")
        notice("Poissons indicateurs 6 ans : ${fbig.length} octets en ${System.currentTimeMillis() - t1} ms, count=${count(fbig)} ${data(fbig, 400)}")
        for (c in listOf("1449", "6455", "1447", "1448")) {
            val b = get("v2/qualite_rivieres/analyse_pc", "format=json&size=1&code_parametre=$c&date_debut_prelevement=" + LocalDate.now().minusYears(1) +
                "&fields=code_station,libelle_parametre,resultat,symbole_unite,code_remarque,date_prelevement")
            notice("Bactério $c depuis 1 an : count=${count(b)} ${data(b, 400)}")
        }
        val b25 = get("v2/qualite_rivieres/analyse_pc", "format=json&size=3&code_parametre=1449,6455&code_departement=25&sort=desc&fields=code_station,libelle_station,libelle_parametre,resultat,symbole_unite,date_prelevement")
        notice("Bactério dép. 25 : count=${count(b25)} ${data(b25, 700)}")
    }

    /** Appels exacts de l'application pour la carte et les fiches biologie (11/12/2026). */
    @Test fun biologieAppels() = runBlocking {
        val since = LocalDate.now().minusYears(3)
        val t0 = System.currentTimeMillis()
        val bio = runCatching { HubEauHydrobioApi(http).indicesSince("7613", since) }
        notice("BioApp I2M2 depuis $since : ${bio.getOrNull()?.size} lignes, ${bio.getOrNull()?.map { it.code }?.toSet()?.size} stations, ${System.currentTimeMillis() - t0} ms, ${bio.exceptionOrNull()} ; ex. ${bio.getOrNull()?.firstOrNull()}")
        val one = runCatching { HubEauHydrobioApi(http).indices("06018200", "7613,5910,5856,2928") }
        notice("BioApp 06018200 : ${one.getOrNull()?.size} indices ${one.exceptionOrNull()} ; ${one.getOrNull()?.groupingBy { it.codeIndice }?.eachCount()}")
        val t1 = System.currentTimeMillis()
        val fish = runCatching { HubEauFishApi(http).indicateursSince(LocalDate.now().minusYears(4)) }
        notice("FishApp depuis 4 ans : ${fish.getOrNull()?.size} pêches, ${fish.getOrNull()?.map { it.code }?.toSet()?.size} stations, ${System.currentTimeMillis() - t1} ms, ${fish.exceptionOrNull()} ; ex. ${fish.getOrNull()?.firstOrNull()}")
        val f1 = runCatching { HubEauFishApi(http).indicateurs("06001318") }
        notice("FishApp 06001318 : ${f1.getOrNull()?.map { "${it.date?.take(10)} ${it.ipr} ${it.iprClasse}" }} ${f1.exceptionOrNull()}")
        val q = HubEauQualiteApi(http)
        val lib = runCatching { q.analyses("06003100", "1319,1314,1439,1295", LocalDate.now().minusYears(10)).map { "${it.codeParametre}=${it.libelleParametre} ${it.unite}" }.distinct() }
        notice("Libellés 1319,1314,1439,1295 : ${lib.getOrNull()} ${lib.exceptionOrNull()}")
        val lib2 = runCatching { q.analyses("06017100", "1319,1314,1439,1295", LocalDate.now().minusYears(10)).map { "${it.codeParametre}=${it.libelleParametre} ${it.unite}" }.distinct() }
        notice("Libellés (06017100) : ${lib2.getOrNull()} ${lib2.exceptionOrNull()}")
    }

    /** Bulletin national : volume des observations temps réel de toutes les stations sur une fenêtre courte. */
    @Test fun bulletinDebits() = runBlocking {
        val base = HubEauHydrometryApi.BASE_URL
        val now = java.time.Instant.now().truncatedTo(java.time.temporal.ChronoUnit.MINUTES)
        for ((label, from, to) in listOf(
            Triple("derniere heure", now.minusSeconds(3600), null),
            Triple("il y a 24 h (+-1 h)", now.minusSeconds(25 * 3600), now.minusSeconds(23 * 3600)),
        )) {
            for (g in listOf("Q", "H")) {
                val t0 = System.currentTimeMillis()
                var url: String? = fr.hydroscope.core.network.buildUrl(base, "observations_tr", mapOf(
                    "grandeur_hydro" to g,
                    "date_debut_obs" to from.toString(),
                    "date_fin_obs" to to?.toString(),
                    "fields" to "code_station,date_obs,resultat_obs",
                    "size" to "20000",
                ))
                var rows = 0; var bytes = 0L; var pages = 0; val stations = HashSet<String>(); var err: Throwable? = null
                while (url != null && pages < 12) {
                    val body = runCatching { http.getString(url!!) }.onFailure { err = it }.getOrNull() ?: break
                    pages++; bytes += body.length
                    Regex("\"code_station\":\"([^\"]+)\"").findAll(body).forEach { stations += it.groupValues[1]; rows++ }
                    url = Regex("\"next\":\"([^\"]+)\"").find(body)?.groupValues?.get(1)?.replace("\\/", "/")
                }
                notice("Bulletin obs_tr $g $label : lignes=$rows stations=${stations.size} pages=$pages octets=$bytes temps=${System.currentTimeMillis() - t0} ms ${err ?: ""}")
            }
        }
        val first = runCatching { http.getString(fr.hydroscope.core.network.buildUrl(base, "observations_tr", mapOf("grandeur_hydro" to "Q", "date_debut_obs" to now.minusSeconds(1800).toString(), "size" to "2"))) }
        notice("Bulletin obs_tr exemple : " + first.fold({ it.take(600) }, { "ERREUR $it" }))
    }
}
