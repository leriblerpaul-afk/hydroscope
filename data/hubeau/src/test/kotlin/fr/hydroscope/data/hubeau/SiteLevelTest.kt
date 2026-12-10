package fr.hydroscope.data.hubeau

import org.junit.Assert.assertEquals
import org.junit.Test

/** Données fictives de test : reproduisent la forme des doublons site/station d'obs_elab. */
class SiteLevelTest {
    private fun row(day: String, station: String?, v: Double) =
        ObservationElabDto(codeSite = "X0000010", codeStation = station, dateObsElab = day, resultatObsElab = v)

    @Test fun siteValueWinsOverStationDuplicate() {
        val out = HubEauMappers.preferSiteLevel(
            listOf(row("2026-11-01", "X000001001", 7.0), row("2026-11-01", null, 7.1), row("2026-11-02", null, 6.0)),
        )
        assertEquals(listOf(7.1, 6.0), out.map { it.resultatObsElab })
    }

    @Test fun singleStationUsedWhenNoSiteValue() {
        val out = HubEauMappers.preferSiteLevel(listOf(row("2026-11-01", "X000001001", 5.0)))
        assertEquals(listOf(5.0), out.map { it.resultatObsElab })
    }

    @Test fun severalStationsWithoutSiteValueAreAmbiguous() {
        val out = HubEauMappers.preferSiteLevel(listOf(row("2026-11-01", "X000001001", 5.0), row("2026-11-01", "X000001002", 9.0)))
        assertEquals(0, out.size)
    }
}
