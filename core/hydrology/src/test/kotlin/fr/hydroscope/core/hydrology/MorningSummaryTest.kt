package fr.hydroscope.core.hydrology

import fr.hydroscope.core.model.Quantity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

class MorningSummaryTest {
    private val paris = ZoneId.of("Europe/Paris")

    @Test fun nothingWithoutFavorites() {
        assertNull(MorningSummary.compose(emptyList(), mapOf(2 to 1)))
    }

    @Test fun missingMeasureIsNeverZero() {
        val t = MorningSummary.line(MorningSummary.Line("La Loue à Ornans", Quantity.DISCHARGE, null, null))
        assertEquals("La Loue à Ornans : pas de mesure récente", t)
    }

    @Test fun lineWithValueAndChange() {
        val t = MorningSummary.line(MorningSummary.Line("La Loue à Ornans", Quantity.DISCHARGE, 12.34, 0.05))
        assertTrue(t, t.startsWith("La Loue à Ornans : 12,3"))
        assertTrue(t, t.contains("+5,0 % en 24 h"))
    }

    @Test fun vigilanceAndOverflow() {
        val lines = (1..8).map { MorningSummary.Line("Station $it", Quantity.HEIGHT, 1.0, null) }
        val text = MorningSummary.compose(lines, mapOf(2 to 3, 3 to 1))!!
        assertTrue(text.title.contains("vigilance"))
        assertTrue(text.body.contains("et 2 autres stations"))
        assertTrue(text.body.contains("1 tronçon en orange, 3 tronçons en jaune"))
        assertEquals(MorningSummary.MAX_LINES + 2, text.body.lines().size)
    }

    @Test fun noVigilance() {
        val text = MorningSummary.compose(listOf(MorningSummary.Line("A", Quantity.HEIGHT, 1.0, null)), emptyMap())!!
        assertEquals("Vos rivières ce matin", text.title)
        assertTrue(text.body.endsWith("Aucune vigilance crues en cours (Vigicrues)."))
    }

    @Test fun nextRunIsTodayOrTomorrowAtHalfPastSeven() {
        val before = Instant.parse("2026-12-16T05:00:00Z") // 6 h à Paris
        assertEquals(Duration.ofMinutes(90), MorningSummary.delayUntilNext(before, paris))
        val after = Instant.parse("2026-12-16T08:00:00Z") // 9 h à Paris
        assertEquals(Duration.ofHours(22).plusMinutes(30), MorningSummary.delayUntilNext(after, paris))
    }
}
