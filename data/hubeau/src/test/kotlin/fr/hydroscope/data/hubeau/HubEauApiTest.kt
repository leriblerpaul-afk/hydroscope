package fr.hydroscope.data.hubeau

import fr.hydroscope.core.model.Aggregation
import fr.hydroscope.core.model.Quantity
import fr.hydroscope.core.network.JsonHttp
import fr.hydroscope.core.network.RetryPolicy
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

class HubEauApiTest {
    private lateinit var server: MockWebServer
    private lateinit var api: HubEauHydrometryApi

    private fun fixture(name: String) = javaClass.getResource("/hubeau/$name")!!.readText()

    @Before fun setUp() {
        server = MockWebServer().apply { start() }
        api = HubEauHydrometryApi(JsonHttp(OkHttpClient(), RetryPolicy(maxAttempts = 2, baseDelayMs = 1, maxDelayMs = 2)), server.url("/api/v2/hydrometrie/").toString())
    }

    @After fun tearDown() = server.shutdown()

    @Test fun followsNextLinksAndToleratesUnknownFields() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"count":3,"data":[{"code_station":"A"}]}"""))
        val next = server.url("/api/v2/hydrometrie/referentiel/stations?page=2&size=1000").toString()
        server.enqueue(MockResponse().setResponseCode(206).setBody(fixture("station_page1.json").replace("NEXT_URL", next)))
        server.enqueue(MockResponse().setBody(fixture("station_page2.json")))
        val all = api.allStations()
        assertEquals(3, all.size)
        assertEquals(3, server.requestCount) // comptage + 2 pages
        val first = server.takeRequest() // requête de comptage
        assertTrue(first.path!!.contains("size=1"))
        val page1 = server.takeRequest()
        assertTrue(page1.path!!.contains("fields="))
    }

    @Test fun mapsStationWithOfficialIdentifiers() = runBlocking {
        val dto = HubEauJson.decodeFromString(HubEauPage.serializer(StationDto.serializer()), fixture("station_page1.json")).data
        val s = HubEauMappers.station(dto[0])
        assertEquals("U255201001", s.id.code)
        assertEquals("U2552010", s.siteCode)
        assertEquals("39", s.departmentCode)
        assertEquals(47.088633379, s.location!!.latitude, 1e-9)
        assertEquals(LocalDate.of(1992, 10, 1), s.openedOn)
        assertTrue(s.active!!)
        val closed = HubEauMappers.station(dto[1])
        assertFalse(closed.active!!)
        assertEquals(LocalDate.of(2001, 5, 1), closed.closedOn)
        assertNull(closed.location)
    }

    @Test fun realtimeUnitsAndMissingValues() = runBlocking {
        server.enqueue(MockResponse().setBody(fixture("obs_tr.json")))
        val raw = api.observationsTr(listOf("U263401001"), Quantity.DISCHARGE, Instant.parse("2026-12-09T00:00:00Z"))
        val req = server.takeRequest()
        assertTrue(req.path!!.contains("grandeur_hydro=Q"))
        assertTrue(req.path!!.contains("date_debut_obs=2026-12-09T00%3A00%3A00Z") || req.path!!.contains("date_debut_obs=2026-12-09T00:00:00Z"))
        val now = Instant.parse("2026-12-10T10:00:00Z")
        val obs = raw.mapNotNull { HubEauMappers.observationTr(it, Quantity.DISCHARGE, "U263401001", now) }
        assertEquals(2, obs.size) // la valeur nulle est ignorée, jamais remplacée par 0
        assertEquals(19.1, obs[0].value, 1e-9)
        assertEquals(19100.0, obs[0].originalValue, 1e-9)
        assertEquals(Aggregation.INSTANTANEOUS, obs[0].aggregation)
        assertEquals("Brute", obs[0].status!!.label)
        assertEquals(0, obs[0].continuity!!.code)
    }

    /**
     * Constaté le 28/12/2026 : Hub'Eau refuse (HTTP 400, « date can't be < 30 day from now ») une date
     * de début antérieure à 30 jours À LA RÉCEPTION de la requête. Demander exactement 30 jours échoue
     * donc toujours : c'était le cas de toute station consultée pour la première fois.
     */
    @Test fun firstRealtimeRequestStaysInsideThirtyDays() {
        val now = Instant.parse("2026-12-28T12:18:00Z")
        val limitOnArrival = now.plus(Duration.ofMinutes(10)).minus(Duration.ofDays(30)) // requête lente ou horloge en retard
        val never = HubEauHydrometryApi.realtimeSince(now, latest = null)
        assertTrue("$never est refusé par Hub'Eau", never > limitOnArrival)
        assertTrue("profondeur inutilement réduite", never < now.minus(Duration.ofDays(29)))
        // Ancienne station revue après plus d'un mois, ou dernière mesure juste à la limite : même borne.
        assertEquals(never, HubEauHydrometryApi.realtimeSince(now, latest = now.minus(Duration.ofDays(45))))
        assertEquals(never, HubEauHydrometryApi.realtimeSince(now, latest = now.minus(Duration.ofDays(30))))
    }

    @Test fun laterRealtimeRequestsAreIncremental() {
        val now = Instant.parse("2026-12-28T12:18:00Z")
        val latest = now.minus(Duration.ofDays(2))
        assertEquals(latest.minus(Duration.ofHours(6)), HubEauHydrometryApi.realtimeSince(now, latest))
    }

    @Test fun elaboratedDailyMeans() = runBlocking {
        server.enqueue(MockResponse().setBody(fixture("obs_elab.json")))
        val raw = api.observationsElab("U2634010", ElabQuantity.QMNJ)
        assertTrue(server.takeRequest().path!!.contains("grandeur_hydro_elab=QmnJ"))
        val obs = raw.mapNotNull { HubEauMappers.observationElab(it, ElabQuantity.QMNJ, "U2634010", Instant.EPOCH) }
        assertEquals(Aggregation.DAILY_MEAN, obs[0].aggregation)
        assertEquals(49.4, obs[0].value, 1e-9)
        val d = HubEauMappers.dailyValue(obs[0])
        assertEquals(LocalDate.of(1963, 1, 1), d.day)
        assertEquals(16, d.statusCode)
        assertEquals(20, d.qualificationCode)
    }

    @Test fun departmentsCoverCorsicaAndOverseas() {
        val d = HubEauHydrometryApi.DEPARTMENTS
        assertTrue(d.containsAll(listOf("01", "2A", "2B", "95", "971", "976")))
        assertFalse(d.contains("20"))
        assertEquals(101, d.size)
    }
}
