package fr.hydroscope.core.hydrology

import fr.hydroscope.core.model.Aggregation
import fr.hydroscope.core.model.TimePoint
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.Instant

class SeriesToolsTest {
    private val t0 = Instant.parse("2026-12-01T00:00:00Z")
    private fun p(min: Long, v: Double) = TimePoint(t0.plusSeconds(min * 60), v)

    @Test fun gapsSplitSegments() {
        val pts = listOf(p(0, 1.0), p(10, 1.0), p(20, 1.0), p(200, 2.0), p(210, 2.0))
        val segs = SeriesTools.segments(pts)
        assertEquals(2, segs.size)
        assertEquals(3, segs[0].size)
    }

    @Test fun timeWeightedMeanIgnoresGaps() {
        // 12 h à 10 puis lacune de 12 h : couverture 50 %
        val pts = (0..72).map { p(it * 10L, 10.0) } + p(24 * 60, 10.0)
        val m = SeriesTools.timeWeightedMean(pts, Duration.ofHours(24))!!
        assertEquals(10.0, m.mean, 1e-9)
        assertEquals(0.5, m.coverage, 0.01)
    }

    @Test fun currentValuePrefers24hMean() {
        val pts = (0..144).map { p(it * 10L, if (it < 72) 10.0 else 20.0) }
        val c = CurrentValues.forSeasonalComparison(pts)!!
        assertEquals(Aggregation.ROLLING_24H_MEAN, c.aggregation)
        assertEquals(15.0, c.value, 0.2)
    }

    @Test fun currentValueFallsBackToInstantaneous() {
        val pts = (0..6).map { p(it * 10L, 5.0) }
        val c = CurrentValues.forSeasonalComparison(pts)!!
        assertEquals(Aggregation.INSTANTANEOUS, c.aggregation)
        assertEquals(5.0, c.value, 1e-9)
    }

    @Test fun nearestWithinTolerance() {
        val pts = listOf(p(0, 1.0), p(60, 2.0), p(120, 3.0))
        assertEquals(2.0, SeriesTools.nearest(pts, t0.plusSeconds(65 * 60), Duration.ofMinutes(10))!!.value, 1e-9)
        assertEquals(null, SeriesTools.nearest(pts, t0.plusSeconds(90 * 60), Duration.ofMinutes(10)))
    }
}
