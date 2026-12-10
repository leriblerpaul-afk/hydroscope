package fr.hydroscope.core.hydrology

import fr.hydroscope.core.model.Quantity
import fr.hydroscope.core.model.TimePoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/** Séries synthétiques de test uniquement. */
class TrendEngineTest {
    private val t0 = Instant.parse("2026-12-10T00:00:00Z")
    private val paris = ZoneId.of("Europe/Paris")

    /** [hours] heures au pas de 10 min. */
    private fun series(hours: Int, f: (Double) -> Double): List<TimePoint> =
        (0..hours * 6).map { i -> TimePoint(t0.plusSeconds(i * 600L), f(i / 6.0)) }

    @Test fun risingDischarge() {
        val a = TrendEngine.analyze(Quantity.DISCHARGE, series(24) { h -> 10.0 + h * 0.3 })!!
        assertEquals(TrendDirection.RISING, a.main!!.direction)
        assertEquals(1.8, a.main!!.absolute, 1e-6)
        assertNotNull(a.main!!.relative)
    }

    @Test fun fastRiseAndAcceleration() {
        val a = TrendEngine.analyze(Quantity.DISCHARGE, series(24) { h -> if (h < 18) 10.0 else 10.0 + (h - 18) * (h - 18) * 2.0 })!!
        assertEquals(TrendDirection.RISING_FAST, a.main!!.direction)
        val sentences = TrendEngine.publicSentences(a, t0.plus(Duration.ofHours(24)), paris)
        assertTrue(sentences.first(), sentences.first().startsWith("Hausse rapide observée"))
    }

    @Test fun stableWithNoise() {
        val a = TrendEngine.analyze(Quantity.DISCHARGE, series(24) { h -> 10.0 + if ((h * 6).toInt() % 2 == 0) 0.05 else -0.05 })!!
        assertEquals(TrendDirection.STABLE, a.main!!.direction)
        val s = TrendEngine.publicSentences(a, t0.plus(Duration.ofHours(24)), paris)
        assertTrue(s.first(), s.first().startsWith("Le débit est stable depuis"))
    }

    @Test fun nearZeroFlowHasNoRelativeChange() {
        val a = TrendEngine.analyze(Quantity.DISCHARGE, series(12) { h -> 0.001 + h * 0.00005 })!! // +0,3 l/s en 6 h, sous le seuil plancher
        assertNull(a.main!!.relative)
        assertEquals(TrendDirection.STABLE, a.main!!.direction)
    }

    @Test fun heightUsesAbsoluteThresholds() {
        val up = TrendEngine.analyze(Quantity.HEIGHT, series(12) { h -> 1.0 + h * 0.018 })!!
        assertEquals(TrendDirection.RISING, up.main!!.direction)
        assertNull(up.main!!.relative)
        val flat = TrendEngine.analyze(Quantity.HEIGHT, series(12) { h -> 1.0 + h * 0.002 })!!
        assertEquals(TrendDirection.STABLE, flat.main!!.direction)
    }

    @Test fun recessionAfterPeak() {
        // Montée de 10 à 50 jusqu'à h = 12, puis baisse jusqu'à 30 à h = 24.
        val a = TrendEngine.analyze(Quantity.DISCHARGE, series(24) { h -> if (h <= 12) 10.0 + h * 40.0 / 12 else 50.0 - (h - 12) * 20.0 / 12 })!!
        assertTrue(a.main!!.direction == TrendDirection.FALLING || a.main!!.direction == TrendDirection.FALLING_FAST)
        assertNotNull(a.recentPeak)
        assertEquals(t0.plus(Duration.ofHours(12)), a.recentPeak!!.time)
        val s = TrendEngine.publicSentences(a, t0.plus(Duration.ofHours(24)), paris)
        assertTrue(s.first(), s.first().startsWith("Décrue observée depuis 12 h"))
    }

    @Test fun horizonsDependOnAvailableHistory() {
        val a = TrendEngine.analyze(Quantity.DISCHARGE, series(3) { 10.0 })!!
        assertTrue(a.changes.containsKey(Duration.ofHours(1)))
        assertTrue(!a.changes.containsKey(Duration.ofHours(6)))
        assertEquals(Duration.ofHours(1), a.main!!.horizon)
    }

    @Test fun singlePointGivesNoAnalysis() {
        assertNull(TrendEngine.analyze(Quantity.DISCHARGE, listOf(TimePoint(t0, 1.0))))
    }

    @Test fun isolatedSpikeIsIgnored() {
        val s = series(12) { 10.0 }.toMutableList()
        s[s.size - 3] = TimePoint(s[s.size - 3].time, 30.0)
        val a = TrendEngine.analyze(Quantity.DISCHARGE, s)!!
        assertEquals(TrendDirection.STABLE, a.main!!.direction)
    }
}
