package fr.hydroscope.data.hubeau

import fr.hydroscope.core.network.JsonHttp
import fr.hydroscope.core.network.RetryPolicy
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.URLDecoder
import java.time.LocalDate

/** Réponses fictives, au format constaté en CI le 11/12/2026 (valeurs de test, pas des mesures). */
class HubEauQualiteApiTest {
    private lateinit var server: MockWebServer
    private lateinit var api: HubEauQualiteApi

    @Before fun setUp() {
        server = MockWebServer().apply { start() }
        api = HubEauQualiteApi(JsonHttp(OkHttpClient(), RetryPolicy(maxAttempts = 2, baseDelayMs = 1, maxDelayMs = 2)), server.url("/api/v2/qualite_rivieres/").toString())
    }

    @After fun tearDown() = server.shutdown()

    @Test fun analysesAreFilteredByParametersAndParsed() = runBlocking {
        server.enqueue(
            MockResponse().setBody(
                """{"count":2,"first":"x","next":null,"api_version":"2.0.6","data":[
                {"code_station":"TEST01","date_prelevement":"2026-04-03","code_parametre":"1340","libelle_parametre":"Nitrates","resultat":5.3,
                 "symbole_unite":"mg(NO3)/L","code_remarque":"1","mnemo_remarque":"Résultat > seuil de quantification et < au seuil de saturation",
                 "libelle_qualification":"Correcte","libelle_fraction":"Phase aqueuse de l'eau (filtrée, centrifugée...)","champ_inconnu":1},
                {"code_station":"TEST01","date_prelevement":"2026-04-03","code_parametre":"1335","libelle_parametre":"Ammonium","resultat":0.01,
                 "symbole_unite":"mg(NH4)/L","code_remarque":"10","mnemo_remarque":"Résultat < au seuil de quantification","libelle_qualification":"Correcte"}
                ]}""",
            ),
        )
        val list = api.analyses("TEST01", "1340,1335", LocalDate.of(2016, 1, 1))
        assertEquals(2, list.size)
        assertEquals("1340", list[0].codeParametre)
        assertEquals(5.3, list[0].resultat!!, 1e-9)
        assertEquals("10", list[1].codeRemarque)
        val path = URLDecoder.decode(server.takeRequest().path!!, "UTF-8")
        assertTrue(path, path.contains("analyse_pc"))
        assertTrue(path, path.contains("code_parametre=1340,1335"))
        assertTrue(path, path.contains("date_debut_prelevement=2016-01-01"))
        assertTrue(path, path.contains("sort=desc"))
    }

    @Test fun stationsSampledSinceAskOnlyNeededFields() = runBlocking {
        server.enqueue(
            MockResponse().setBody(
                """{"count":1,"next":null,"data":[{"code_station":"TEST02","libelle_station":"RUISSEAU A VILLAGE","longitude":6.6,"latitude":47.4,
                "libelle_commune":"Village","code_departement":"25","nom_cours_eau":"Ruisseau"}]}""",
            ),
        )
        val list = api.stationsSampledSince(LocalDate.of(2025, 12, 11))
        assertEquals("TEST02", list.single().code)
        assertEquals(47.4, list.single().latitude!!, 1e-9)
        val path = URLDecoder.decode(server.takeRequest().path!!, "UTF-8")
        assertTrue(path, path.contains("station_pc"))
        assertTrue(path, path.contains("date_debut_prelevement=2025-12-11"))
        assertTrue(path, path.contains("fields=code_station,libelle_station,longitude,latitude"))
    }
}
