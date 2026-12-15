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

    private fun probe(label: String, from: Instant, to: Instant?) {
        var url: String? = "https://hubeau.eaufrance.fr/api/v2/hydrometrie/observations_tr?grandeur_hydro=Q" +
            "&date_debut_obs=$from" + (to?.let { "&date_fin_obs=$it" } ?: "") +
            "&fields=code_station,date_obs,resultat_obs&size=20000"
        var rows = 0; var pages = 0
        val stations = HashSet<String>()
        var count: Int? = null
        while (url != null && pages < 10) {
            val (code, body) = get(url)
            val o = kotlinx.serialization.json.Json.parseToJsonElement(body).let { it as kotlinx.serialization.json.JsonObject }
            count = o["count"]?.toString()?.toIntOrNull()
            val data = o["data"] as? kotlinx.serialization.json.JsonArray
            data?.forEach { r -> (r as kotlinx.serialization.json.JsonObject)["code_station"]?.toString()?.trim('"')?.let { stations += it } }
            rows += data?.size ?: 0
            pages++
            val next = o["next"]?.toString()?.trim('"')?.takeIf { it != "null" }
            println("[bulletin] $label page $pages : HTTP $code, ${data?.size} lignes, count=$count, suivante=${next != null}")
            url = next
        }
        val byLetter = stations.groupingBy { it.take(1) }.eachCount().toSortedMap()
        println("[bulletin] $label : $rows lignes / count=$count, ${stations.size} stations, par bassin : $byLetter")
        println("[bulletin] $label : stations U2* = ${stations.count { it.startsWith("U2") }}, U26* = ${stations.count { it.startsWith("U26") }}")
    }

    @Test fun coverage() {
        val now = Instant.now().truncatedTo(ChronoUnit.SECONDS)
        runCatching { probe("30 min", now.minus(Duration.ofMinutes(30)), null) }.onFailure { println("[bulletin] échec 30 min : $it") }
        runCatching { probe("il y a 24 h", now.minus(Duration.ofMinutes(24 * 60 + 45)), now.minus(Duration.ofMinutes(24 * 60 - 15))) }
            .onFailure { println("[bulletin] échec 24 h : $it") }
    }
}
