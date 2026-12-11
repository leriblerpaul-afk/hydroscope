package fr.hydroscope.core.hydrology

import fr.hydroscope.core.model.DailyValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.sin

/** Données fictives réservées aux tests (séries synthétiques), jamais utilisées en production. */
class HydroStatsTest {

    private fun day(s: String) = LocalDate.parse(s)

    @Test fun normalInverseKnownValues() {
        assertEquals(0.0, Distributions.normalInv(0.5), 1e-9)
        assertEquals(1.959964, Distributions.normalInv(0.975), 1e-6)
        assertEquals(-0.841621, Distributions.normalInv(0.2), 1e-6)
        assertEquals(-2.326348, Distributions.normalInv(0.01), 1e-6)
    }

    @Test fun gumbelLMomentsOnOneToTen() {
        // Calcul à la main : b0 = 5,5 ; b1 = 3,6667 ; l2 = 1,8333 ; α = 2,64494 ; u = 3,97330
        val g = Distributions.fitGumbel((1..10).map { it.toDouble() })!!
        assertEquals(2.64494, g.alpha, 1e-4)
        assertEquals(3.97330, g.u, 1e-4)
        assertEquals(4.94270, g.quantile(2), 1e-3)
        assertTrue(g.quantile(10) > g.quantile(5))
        assertNull(Distributions.fitGumbel(listOf(1.0, 2.0, 3.0, 4.0)))
    }

    @Test fun logNormalMedianIsGeometricMean() {
        val fit = Distributions.fitLogNormal(listOf(1.0, 2.0, 4.0, 8.0, 16.0))!!
        assertEquals(4.0, fit.lowFlow(2), 1e-9)
        assertTrue(fit.lowFlow(5) < fit.lowFlow(2))
        assertNull(Distributions.fitLogNormal(listOf(1.0, 2.0, 0.0, -1.0, 3.0)))
    }

    @Test fun vcnRespectsGaps() {
        val l = listOf(
            DailyValue(day("2020-01-01"), 5.0),
            DailyValue(day("2020-01-02"), 1.0),
            DailyValue(day("2020-01-04"), 1.0), // trou le 03 : la fenêtre repart
            DailyValue(day("2020-01-05"), 1.0),
            DailyValue(day("2020-01-06"), 4.0),
        )
        assertEquals(2.0, HydroStats.vcn(l, 3)!!, 1e-9)
        assertNull(HydroStats.vcn(l.take(2), 3))
    }

    @Test fun completeYearsDropsGappyAndCurrentYears() {
        val full2019 = (0 until 365).map { DailyValue(day("2019-01-01").plusDays(it.toLong()), 1.0) }
        val gappy2018 = (0 until 300).map { DailyValue(day("2018-01-01").plusDays(it.toLong()), 1.0) }
        val ok2017 = (0 until 330).map { DailyValue(day("2017-01-01").plusDays(it.toLong()), 1.0) }
        val current = (0 until 365).map { DailyValue(day("2020-01-01").plusDays(it.toLong()), 1.0) }
        val years = HydroStats.completeYears(full2019 + gappy2018 + ok2017 + current, currentYear = 2020)
        assertEquals(listOf(2017, 2019), years.keys.toList())
    }

    @Test fun classifyOrder() {
        val ref = RefValues(module = 10.0, qmna5 = 1.0, q2 = 50.0, q5 = 80.0, q10 = 100.0, q75 = 3.0, q10pct = 25.0)
        assertEquals(FlowState.FLOOD, HydroStats.classify(60.0, ref))
        assertEquals(FlowState.HIGH, HydroStats.classify(30.0, ref))
        assertEquals(FlowState.NORMAL, HydroStats.classify(10.0, ref))
        assertEquals(FlowState.LOW, HydroStats.classify(2.0, ref))
        assertEquals(FlowState.BELOW_QMNA5, HydroStats.classify(0.5, ref))
        assertNull(HydroStats.classify(10.0, RefValues(null, null, null, null, null, null, null)))
    }

    /** Série synthétique de 15 ans : sinusoïde annuelle + variation interannuelle. */
    private fun synthetic(years: IntRange): List<DailyValue> {
        val out = ArrayList<DailyValue>()
        var d = LocalDate.of(years.first, 1, 1)
        val end = LocalDate.of(years.last, 12, 31)
        while (!d.isAfter(end)) {
            val yearFactor = 1.0 + 0.3 * sin(d.year * 1.7)
            val v = (10.0 + 8.0 * sin(2 * PI * d.dayOfYear / 365.0)) * yearFactor
            out += DailyValue(d, v, statusCode = 16)
            d = d.plusDays(1)
        }
        return out
    }

    /** Seuils de validité (§ 19) : « Données insuffisantes » plutôt qu'une estimation trompeuse. */
    @Test fun validityThresholds() {
        val short = HydroStats.discharge(synthetic(2016..2019), today = LocalDate.of(2020, 6, 1))
        assertEquals(4, short.period.years)
        assertNull("module sur moins de 5 ans", short.module)
        assertNull("débits classés sur moins de 5 ans", short.duration)
        assertTrue(short.monthlyMeans.all { it == null })
        assertNull(short.lowFlow?.qmna2)
        assertTrue(short.lowFlow?.vcn3.orEmpty().isEmpty())
        assertNull(HydroStats.situation(synthetic(2016..2019), 10.0, LocalDate.of(2020, 6, 1), null))

        val mid = HydroStats.discharge(synthetic(2013..2019), today = LocalDate.of(2020, 6, 1))
        assertEquals(7, mid.period.years)
        assertNotNull(mid.module)
        assertNotNull(mid.lowFlow?.qmna2)
        assertNull("QMNA5 : 10 années nécessaires", mid.lowFlow?.qmna5)
        assertEquals(listOf(2), mid.lowFlow!!.vcn3.map { it.period })
        // Crues : jamais au-delà de 2 × 7 = 14 ans.
        assertEquals(listOf(2, 5, 10), mid.floodDaily!!.quantiles.map { it.period })
        assertNotNull(HydroStats.situation(synthetic(2013..2019), 10.0, LocalDate.of(2020, 6, 1), mid.module))
    }

    @Test fun dischargeStatsOnSyntheticSeries() {
        val daily = synthetic(2005..2019)
        val s = HydroStats.discharge(daily, today = LocalDate.of(2020, 6, 1))
        assertEquals(15, s.period.years)
        val module = s.module!!
        assertTrue("module plausible : $module", module in 8.0..13.0)
        assertTrue(s.monthlyMeans.all { it != null })
        val lf = s.lowFlow!!
        assertTrue(lf.qmna5!! < lf.qmna2!!)
        val q = s.floodDaily!!.quantiles.map { it.value }
        assertEquals(q.sorted(), q)
        val table = s.duration!!.table.map { it.second }
        assertEquals(table.sortedDescending(), table)
        assertEquals(1.0, s.validatedShare!!, 1e-9)
        assertNull("pas de QIXnJ fourni", s.floodInstant)
        val ref = HydroStats.refValues(s)
        assertNotNull(ref.q2)
        assertNotNull(HydroStats.classify(module, ref))
    }

    @Test fun incorrectValuesAreExcluded() {
        val daily = synthetic(2010..2016).map { if (it.day == LocalDate.of(2012, 3, 3)) it.copy(value = 1e6, qualificationCode = 8) else it }
        val s = HydroStats.discharge(daily, today = LocalDate.of(2020, 1, 1))
        assertTrue(s.floodDaily!!.annualMax.values.all { it < 1000.0 })
    }

    @Test fun emptySeriesGivesNoInventedValue() {
        val s = HydroStats.discharge(emptyList(), today = LocalDate.of(2020, 1, 1))
        assertNull(s.module)
        assertNull(s.lowFlow)
        assertNull(s.floodDaily)
        assertNull(s.duration)
        assertTrue(s.monthlyMeans.all { it == null })
        assertTrue(HydroStats.refValues(s).isEmpty)
        assertNull(HydroStats.situation(emptyList(), 3.0, LocalDate.of(2020, 1, 1), null))
    }

    @Test fun situationExceedance() {
        val daily = synthetic(2005..2019)
        val sit = HydroStats.situation(daily, 10.0, LocalDate.of(2020, 4, 1), 10.0)!!
        assertTrue(sit.exceedanceGlobal in 0.0..1.0)
        assertNotNull(sit.exceedanceSeason)
        assertEquals(1.0, sit.ratioToModule!!, 1e-9)
    }

    @Test fun heightStats() {
        val h = HydroStats.height(synthetic(2010..2015).map { it.copy(value = it.value / 10) }, today = LocalDate.of(2020, 1, 1))
        assertEquals(6, h.period.years)
        assertNotNull(h.maxValue)
        assertEquals(h.annualMax.values.max(), h.maxValue!!, 1e-9)
    }
}
