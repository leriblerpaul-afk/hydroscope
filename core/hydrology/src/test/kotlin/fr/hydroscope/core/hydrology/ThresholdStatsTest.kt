package fr.hydroscope.core.hydrology

import fr.hydroscope.core.model.DailyValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

/** Données fictives de test uniquement. */
class ThresholdStatsTest {
    private val d0 = LocalDate.of(2024, 3, 1)
    private fun series(vararg v: Double?) = v.mapIndexedNotNull { i, x -> x?.let { DailyValue(d0.plusDays(i.toLong()), it) } }

    @Test fun episodesAboveAndMissingDayBreaksEpisode() {
        // 2 jours au-dessus, 1 en dessous, 2 au-dessus, 1 manquant, 1 au-dessus
        val a = ThresholdStats.analyse(series(12.0, 15.0, 5.0, 11.0, 13.0, null, 20.0), threshold = 10.0, above = true)
        assertEquals(6, a.daysMeasured)
        assertEquals(5, a.daysMatching)
        assertEquals(listOf(2, 2, 1), a.episodes.map { it.days })
        assertEquals(15.0, a.episodes[0].extreme, 1e-9)
        assertEquals(2, a.longest?.days)
        assertNull(a.totalDeficitM3)
        assertEquals(5.0 / 6, a.share!!, 1e-9)
    }

    @Test fun lowFlowDeficitAndSeason() {
        val a = ThresholdStats.analyse(series(3.0, 1.0, 2.0, 5.0), threshold = 2.5, above = false)
        assertEquals(1, a.episodes.size)
        // (2,5 − 1) + (2,5 − 2) = 2 m³/s·jour
        assertEquals(2.0 * 86_400, a.totalDeficitM3!!, 1e-6)
        assertEquals(1.0, a.episodes[0].extreme, 1e-9)
        val none = ThresholdStats.analyse(series(3.0, 1.0), threshold = 2.5, above = false, months = setOf(8))
        assertEquals(0, none.daysMeasured)
        assertNull(none.share)
    }

    @Test fun incorrectValuesIgnored() {
        val v = listOf(DailyValue(d0, 50.0, qualificationCode = 8), DailyValue(d0.plusDays(1), 5.0))
        val a = ThresholdStats.analyse(v, threshold = 10.0, above = true)
        assertEquals(1, a.daysMeasured)
        assertEquals(0, a.daysMatching)
    }
}
