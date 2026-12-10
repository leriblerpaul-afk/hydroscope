package fr.hydroscope.core.hydrology

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Valeurs fictives réservées aux tests. */
class EnvironmentTest {
    @Test fun ondeCodes() {
        assertEquals(OndeStatus.VISIBLE, OndeStatus.fromCode("1a"))
        assertEquals(OndeStatus.VISIBLE, OndeStatus.fromCode("1"))
        assertEquals(OndeStatus.FAIBLE, OndeStatus.fromCode("1f"))
        assertEquals(OndeStatus.NON_VISIBLE, OndeStatus.fromCode("2"))
        assertEquals(OndeStatus.ASSEC, OndeStatus.fromCode(" 3 "))
        assertEquals(OndeStatus.IMPOSSIBLE, OndeStatus.fromCode("4"))
        assertNull(OndeStatus.fromCode(null))
        assertNull(OndeStatus.fromCode("9"))
    }

    @Test fun dailyTemperatureAndYearSummary() {
        val zone = ZoneId.of("Europe/Paris")
        // 2 juillet 2026 : 18, 22, 26 °C ; 3 juillet : 19 °C ; une valeur aberrante écartée.
        val pts = listOf(
            TempPoint(Instant.parse("2026-07-02T04:00:00Z"), 18.0),
            TempPoint(Instant.parse("2026-07-02T10:00:00Z"), 22.0),
            TempPoint(Instant.parse("2026-07-02T14:00:00Z"), 26.0),
            TempPoint(Instant.parse("2026-07-03T10:00:00Z"), 19.0),
            TempPoint(Instant.parse("2026-07-03T11:00:00Z"), 99.0),
        )
        val d = TemperatureStats.daily(pts, zone)
        assertEquals(2, d.size)
        assertEquals(22.0, d[0].mean, 1e-9)
        assertEquals(26.0, d[0].max, 1e-9)
        assertEquals(1, d[1].count)
        val y = TemperatureStats.yearSummary(d, 2026)!!
        assertEquals(1, y.daysMaxAtLeast20)
        assertEquals(1, y.daysMaxAtLeast25)
        assertEquals(LocalDate.of(2026, 7, 2), y.max?.day)
        assertNull(TemperatureStats.yearSummary(d, 2025))
    }
}
