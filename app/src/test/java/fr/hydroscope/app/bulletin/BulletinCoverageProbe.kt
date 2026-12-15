package fr.hydroscope.app.bulletin

import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit

/**
 * Diagnostic réseau (journal CI) : couverture des requêtes nationales du bulletin. Ne fait
 * échouer aucune construction ; affiche ce que Hub'Eau renvoie réellement.
 */
class BulletinCoverageProbe {
    private val http = okhttp3.OkHttpClient.Builder().readTimeout(Duration.ofSeconds(90)).build()

    private fun get(url: String): Pair<Int, String> =
        http.newCall(okhttp3.Request.Builder().url(url).build()).execute().use { it.code to (it.body?.string() ?: "") }

    private var lastCodes: List<String> = emptyList()

    private fun probe(label: String, from: Instant, to: Instant?, extra: String = "") {
        var url: String? = "https://hubeau.eaufrance.fr/api/v2/hydrometrie/observations_tr?grandeur_hydro=Q" +
            "&date_debut_obs=$from" + (to?.let { "&date_fin_obs=$it" } ?: "") +
            "&fields=code_station,date_obs,resultat_obs&size=20000" + extra
        var rows = 0; var pages = 0
        val stations = HashSet<String>()
        val latest = HashMap<String, Instant>()
        var count: Int? = null
        while (url != null && pages < 10) {
            val (code, body) = get(url)
            val o = kotlinx.serialization.json.Json.parseToJsonElement(body).let { it as kotlinx.serialization.json.JsonObject }
            count = o["count"]?.toString()?.toIntOrNull()
            val data = o["data"] as? kotlinx.serialization.json.JsonArray
            data?.forEach { r ->
                val o2 = r as kotlinx.serialization.json.JsonObject
                val cs = o2["code_station"]?.toString()?.trim('"') ?: return@forEach
                stations += cs
                runCatching { Instant.parse(o2["date_obs"].toString().trim('"')) }.getOrNull()?.let { t -> if (latest[cs]?.isBefore(t) != false) latest[cs] = t }
            }
            rows += data?.size ?: 0
            pages++
            val next = o["next"]?.toString()?.trim('"')?.takeIf { it != "null" }
            println("[bulletin] $label page $pages : HTTP $code, ${data?.size} lignes, count=$count, suivante=${next != null}")
            url = next
        }
        if (latest.isNotEmpty()) {
            val now = Instant.now()
            fun hist(codes: Collection<String>) = codes.mapNotNull { latest[it] }.groupingBy { t -> (Duration.between(t, now).toMinutes() / 30) * 30 }.eachCount().toSortedMap()
            println("[bulletin] $label : retard de la dernière mesure (min, par tranches de 30) toutes : ${hist(latest.keys)}")
            println("[bulletin] $label : retard U* : ${hist(latest.keys.filter { it.startsWith("U") })}")
            lastCodes = latest.keys.filter { it.startsWith("U2") }.take(5)
        }
        if (stations.size < 50) println("[bulletin] $label : stations $stations")
        val byLetter = stations.groupingBy { it.take(1) }.eachCount().toSortedMap()
        println("[bulletin] $label : $rows lignes / count=$count, ${stations.size} stations, par bassin : $byLetter")
        println("[bulletin] $label : stations U2* = ${stations.count { it.startsWith("U2") }}, U26* = ${stations.count { it.startsWith("U26") }}")
    }

    @Test fun coverage() {
        val now = Instant.now().truncatedTo(ChronoUnit.SECONDS)
        runCatching { probe("30 min", now.minus(Duration.ofMinutes(30)), null) }.onFailure { println("[bulletin] échec 30 min : $it") }
        runCatching { probe("il y a 24 h", now.minus(Duration.ofMinutes(24 * 60 + 45)), now.minus(Duration.ofMinutes(24 * 60 - 15))) }
            .onFailure { println("[bulletin] échec 24 h : $it") }
        // Pas de temps agrégé (paramètre timestep) et fenêtre plus large.
        runCatching { probe("3 h timestep=60", now.minus(Duration.ofHours(3)), null, "&timestep=60") }.onFailure { println("[bulletin] échec timestep : $it") }
        runCatching { probe("3 h brut", now.minus(Duration.ofHours(3)), null) }.onFailure { println("[bulletin] échec 3 h : $it") }
        // Plusieurs stations dans une seule requête (code_entite séparés par des virgules) ?
        if (lastCodes.isNotEmpty()) runCatching {
            probe("liste de ${lastCodes.size} codes", now.minus(Duration.ofHours(3)), null, "&code_entite=" + lastCodes.joinToString(","))
        }.onFailure { println("[bulletin] échec liste : $it") }
        // Horodatages d'une station du Doubs : dernière mesure et filtre « 30 dernières minutes ».
        for (code in lastCodes.take(2)) runCatching {
            val t0 = Instant.now().truncatedTo(ChronoUnit.SECONDS)
            val (c1, b1) = get("https://hubeau.eaufrance.fr/api/v2/hydrometrie/observations_tr?code_entite=$code&grandeur_hydro=Q&size=4&sort=desc&fields=date_obs,resultat_obs,date_debut_serie,date_fin_serie")
            println("[bulletin] $code à $t0 dernières (HTTP $c1) : ${b1.substringAfter("\"data\"").take(400)}")
            val (c2, b2) = get("https://hubeau.eaufrance.fr/api/v2/hydrometrie/observations_tr?code_entite=$code&grandeur_hydro=Q&size=20&date_debut_obs=${t0.minus(Duration.ofMinutes(30))}&fields=date_obs")
            println("[bulletin] $code depuis 30 min (HTTP $c2) : ${b2.substringAfter("\"data\"").take(400)}")
            val (c3, b3) = get("https://hubeau.eaufrance.fr/api/v2/hydrometrie/observations_tr?code_entite=$code&grandeur_hydro=Q&size=20&date_debut_obs=${t0.minus(Duration.ofMinutes(90))}&fields=date_obs")
            println("[bulletin] $code depuis 90 min (HTTP $c3) : ${b3.substringAfter("\"data\"").take(600)}")
        }.onFailure { println("[bulletin] échec horodatage : $it") }
        // Retard de publication : dernière mesure de quelques stations du Doubs et de la Loue.
        for (code in listOf("U263401001", "U243001001", "U200001001", "U234201001")) {
            runCatching {
                val (c, body) = get("https://hubeau.eaufrance.fr/api/v2/hydrometrie/observations_tr?code_entite=$code&grandeur_hydro=Q&size=3&fields=date_obs,resultat_obs")
                println("[bulletin] dernière mesure $code (HTTP $c) à ${Instant.now()} : ${body.take(300)}")
            }
        }
    }
}
