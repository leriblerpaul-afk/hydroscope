package fr.hydroscope.data.hubeau

import fr.hydroscope.core.model.Quantity
import fr.hydroscope.core.network.HttpClients
import fr.hydroscope.core.network.HttpConfig
import fr.hydroscope.core.network.JsonHttp
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Vérifications sur l'API réelle (job CI dédié, HYDROSCOPE_LIVE=1). Quelques requêtes seulement,
 * pour ne pas surcharger le service public.
 */
class HubEauLiveTest {
    private lateinit var api: HubEauHydrometryApi

    @Before fun setUp() {
        assumeTrue("HYDROSCOPE_LIVE=1 requis", System.getenv("HYDROSCOPE_LIVE") == "1")
        api = HubEauHydrometryApi(JsonHttp(HttpClients.create(HttpConfig("HydroScope-CI/0.1 (tests d'integration)"))))
    }

    /** Trace lisible dans le résumé du job CI (fichier HYDROSCOPE_LIVE_REPORT). */
    private fun notice(msg: String) {
        println("[Hub'Eau live] $msg")
        System.getenv("HYDROSCOPE_LIVE_REPORT")?.takeIf { it.isNotBlank() }?.let { java.io.File(it).appendText("Hub'Eau | $msg\n") }
    }

    @Test fun referentialAndSite() = runBlocking {
        val total = api.stationCount()
        notice("Référentiel : $total stations")
        assertTrue("référentiel national attendu", total > 1000)
        val s = api.station("U263401001")!!
        assertEquals("U2634010", s.codeSite)
        val site = api.site("U2634010")!!
        notice("Site U2634010 : surface_bv=${site.surfaceBv}, premier mois année hydro=${site.premierMoisAnneeHydro}")
    }

    @Test fun realtimeAndDaily() = runBlocking {
        val since = Instant.now().minus(2, ChronoUnit.DAYS)
        val tr = api.observationsTr(listOf("U263401001"), Quantity.DISCHARGE, since)
        notice("observations_tr Q U263401001 depuis 48 h : ${tr.size} valeurs, première=${tr.firstOrNull()?.dateObs}")
        assertTrue(tr.isNotEmpty())
        val el = api.observationsElab("U2634010", ElabQuantity.QMNJ, LocalDate.now().minusYears(1), LocalDate.now())
        val kept = HubEauMappers.preferSiteLevel(el)
        notice("obs_elab QmnJ U2634010 sur 1 an : ${el.size} lignes, ${kept.size} jours retenus (niveau site), dernière=${kept.lastOrNull()?.dateObsElab}")
        assertTrue(kept.size in 200..370)
    }

    /** Première consultation d'une station : la profondeur maximale demandée doit être acceptée. */
    @Test fun firstRealtimeRequestIsAccepted() = runBlocking {
        val since = HubEauHydrometryApi.realtimeSince(Instant.now(), latest = null)
        val tr = api.observationsTr(listOf("P326431001"), Quantity.HEIGHT, since)
        notice("observations_tr H P326431001 depuis $since : ${tr.size} valeurs, plus ancienne=${tr.lastOrNull()?.dateObs}")
        assertTrue(tr.isNotEmpty())
    }
}
