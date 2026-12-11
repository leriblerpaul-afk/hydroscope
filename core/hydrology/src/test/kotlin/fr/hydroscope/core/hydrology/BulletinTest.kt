package fr.hydroscope.core.hydrology

import fr.hydroscope.core.model.TimePoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class BulletinTest {
    private val t = Instant.parse("2026-12-11T10:00:00Z")
    private fun p(hoursAgo: Double, v: Double) = TimePoint(t.minusSeconds((hoursAgo * 3600).toLong()), v)

    @Test fun comparesLatestWithValue24hEarlier() {
        val m = Bulletin.moves(
            recent = mapOf("A" to listOf(p(0.5, 9.0), p(0.0, 20.0)), "B" to listOf(p(0.0, 10.0)), "C" to listOf(p(0.0, 5.0))),
            past = mapOf("A" to listOf(p(24.0, 10.0), p(24.4, 1.0)), "B" to listOf(p(24.1, 10.5)), "C" to listOf(p(26.0, 1.0))),
        ).associateBy { it.code }
        assertEquals(TrendDirection.RISING_FAST, m["A"]!!.direction)
        assertEquals(1.0, m["A"]!!.relative!!, 1e-9)
        assertEquals(TrendDirection.STABLE, m["B"]!!.direction)
        // Pas de mesure 24 h plus tôt (à 30 min près) : station non comptée.
        assertNull(m["C"])
    }

    @Test fun countsAndSentence() {
        val m = Bulletin.moves(
            recent = mapOf("A" to listOf(p(0.0, 13.0)), "B" to listOf(p(0.0, 8.0)), "C" to listOf(p(0.0, 10.0)), "D" to listOf(p(0.0, 12.0))),
            past = mapOf("A" to listOf(p(24.0, 10.0)), "B" to listOf(p(24.0, 10.0)), "C" to listOf(p(24.0, 10.0)), "D" to listOf(p(24.0, 10.0))),
        )
        val c = Bulletin.counts(m)
        assertEquals(4, c.total)
        assertEquals(2, c.rising)
        assertEquals(1, c.falling)
        assertEquals(1, c.stable)
        assertTrue(Bulletin.movesSentence(c)!!.startsWith("Les débits sont majoritairement en hausse"))
        assertEquals(listOf("A", "D"), Bulletin.strongestRises(m).map { it.code })
        assertNull(Bulletin.movesSentence(Bulletin.counts(emptyList())))
    }
}
