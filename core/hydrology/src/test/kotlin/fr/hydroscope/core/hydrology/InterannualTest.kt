package fr.hydroscope.core.hydrology

import fr.hydroscope.core.model.DailyValue
import java.time.LocalDate
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue

/** Données fictives de test uniquement. */
class InterannualTest {
    private fun year(y: Int, level: Double, qualif: Int? = null): List<DailyValue> {
        var d = LocalDate.of(y, 1, 1)
        val out = ArrayList<DailyValue>()
        while (d.year == y) { out += DailyValue(d, level, qualif); d = d.plusDays(1) }
        return out
    }

    @Test fun remarkableYearsAndEnvelope() {
        val data = (2015..2022).flatMap { year(it, 10.0 + (it - 2015)) } + year(2023, 1.0) + year(2026, 5.0).take(100)
        val r = Interannual.compute(data, currentYear = 2026)
        assertEquals(2023, r.driest?.year)
        assertEquals(2022, r.wettest?.year)
        assertEquals(9, r.completeYears.years)
        assertTrue(r.hasEnvelope)
        assertEquals(2026, r.years.first())
        // L'année en cours n'entre pas dans l'enveloppe : le minimum vient de 2023.
        assertEquals(1.0, r.envelope[100]!!.min, 1e-9)
    }

    @Test fun incorrectValuesExcludedAndTooFewYears() {
        val data = (2020..2023).flatMap { year(it, 10.0) } + year(2024, 999.0, qualif = 8)
        val r = Interannual.compute(data, currentYear = 2026)
        assertNull(r.driest)
        assertNull(r.wettest)
        assertTrue(!r.hasEnvelope)
        assertTrue(2024 !in r.years)
        assertTrue(Interannual.yearCurve(data, 2024).isEmpty())
    }
}
