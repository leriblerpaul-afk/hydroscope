package fr.hydroscope.core.hydrology

import org.junit.Assert.assertEquals
import org.junit.Test

class PercentilesTest {
    private fun arr(vararg v: Double) = v.sortedArray()

    @Test fun rankUsesMidRankForTies() {
        val s = arr(0.0, 0.0, 0.0, 0.0, 1.0, 2.0, 3.0, 4.0, 5.0, 6.0)
        // 4 zéros ex æquo : rang moyen = (0 + 0,5 × 4) / 10 = 20 %
        assertEquals(20.0, Percentiles.rank(s, 0.0), 1e-9)
        assertEquals(45.0, Percentiles.rank(s, 1.0), 1e-9)
        assertEquals(100.0, Percentiles.rank(s, 10.0), 1e-9)
        assertEquals(0.0, Percentiles.rank(s, -1.0), 1e-9)
    }

    @Test fun rankBetweenValues() {
        val s = arr(1.0, 2.0, 3.0, 4.0)
        assertEquals(50.0, Percentiles.rank(s, 2.5), 1e-9)
    }

    @Test fun quantileType7() {
        val s = arr(1.0, 2.0, 3.0, 4.0, 5.0)
        assertEquals(3.0, Percentiles.median(s), 1e-9)
        assertEquals(1.4, Percentiles.quantile(s, 0.1), 1e-9)
        assertEquals(5.0, Percentiles.quantile(s, 1.0), 1e-9)
    }
}
