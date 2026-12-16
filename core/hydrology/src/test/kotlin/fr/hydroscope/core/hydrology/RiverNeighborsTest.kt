package fr.hydroscope.core.hydrology

import fr.hydroscope.core.model.DataProvider
import fr.hydroscope.core.model.GeoPoint
import fr.hydroscope.core.model.Station
import fr.hydroscope.core.model.StationId
import fr.hydroscope.core.model.StationKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class RiverNeighborsTest {
    private fun st(code: String, river: String? = "U2--0200", active: Boolean? = true, closed: LocalDate? = null, kind: StationKind = StationKind.HYDROMETRIC_STATION) =
        Station(StationId(DataProvider.HUBEAU_HYDROMETRIE, code), kind, code, riverCode = river, active = active, closedOn = closed)

    @Test fun picksUpstreamAndDownstreamByHydrographicCode() {
        val line = listOf("U2600010", "U2610010", "U2620010", "U2634010", "U2640010", "U2650010", "U2660010", "U2670010").map { st(it) }
        val n = RiverNeighbors.pick(line[3], line.shuffled(), perSide = 2)
        assertEquals(listOf("U2610010", "U2620010"), n.upstream.map { it.id.code })
        assertEquals(listOf("U2640010", "U2650010"), n.downstream.map { it.id.code })
    }

    @Test fun ignoresClosedOtherRiversAndOtherKinds() {
        val current = st("U2634010")
        val all = listOf(
            current,
            st("U2620010", active = false),
            st("U2621010", closed = LocalDate.of(2001, 1, 1)),
            st("U2630010", river = "V1--0000"),
            st("U2631010", kind = StationKind.HYDROMETRIC_SITE),
            st("U2632010"),
            st("U2640010"),
        )
        val n = RiverNeighbors.pick(current, all)
        assertEquals(listOf("U2632010"), n.upstream.map { it.id.code })
        assertEquals(listOf("U2640010"), n.downstream.map { it.id.code })
    }

    @Test fun noRiverCodeMeansNoNeighbors() {
        val current = st("U2634010", river = null)
        assertTrue(RiverNeighbors.pick(current, listOf(current, st("U2640010"))).isEmpty)
    }

    @Test fun crowFliesDistance() {
        // Besançon → Ornans : environ 20 km à vol d'oiseau.
        val d = RiverNeighbors.crowFliesKm(GeoPoint(47.2378, 6.0241), GeoPoint(47.1065, 6.1440))!!
        assertTrue("distance $d", d in 15.0..20.0)
        assertNull(RiverNeighbors.crowFliesKm(null, GeoPoint(0.0, 0.0)))
    }

    @Test fun change24hNeedsAMeasureNear24hAgo() {
        val t = Instant.parse("2026-12-16T08:00:00Z")
        val ok = listOf(t.minusSeconds(24 * 3600) to 10.0, t.minusSeconds(3600) to 11.0, t to 12.0)
        assertEquals(0.2, RiverNeighbors.change24h(ok)!!, 1e-9)
        val gap = listOf(t.minusSeconds(30 * 3600) to 10.0, t to 12.0)
        assertNull(RiverNeighbors.change24h(gap))
        assertNull(RiverNeighbors.change24h(listOf(t to 12.0)))
    }
}
