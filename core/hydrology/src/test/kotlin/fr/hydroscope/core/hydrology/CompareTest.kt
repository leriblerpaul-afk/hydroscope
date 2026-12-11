package fr.hydroscope.core.hydrology

import fr.hydroscope.core.model.DailyValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.math.exp
import kotlin.math.sin

/** Données fictives de test uniquement. */
class CompareTest {
    private val d0 = LocalDate.of(2018, 1, 1)
    private fun wave(n: Int, shift: Int = 0, scale: Double = 1.0) = (0 until n).map { i ->
        val t = (i - shift).toDouble()
        DailyValue(d0.plusDays(i.toLong()), scale * exp(sin(t / 9.0) + 0.5 * sin(t / 37.0)))
    }

    @Test fun findsDownstreamDelay() {
        val up = wave(1500)
        val down = wave(1500, shift = 3, scale = 4.0)
        val r = Compare.lag(up, down)!!
        assertEquals(3, r.lagDays)
        assertTrue(r.correlation > 0.99)
        assertEquals(-3, Compare.lag(down, up)!!.lagDays)
    }

    @Test fun tooShortOverlapAndScales() {
        assertNull(Compare.lag(wave(200), wave(200)))
        val v = listOf(DailyValue(d0, 10.0))
        assertEquals(2.0, Compare.scaled(v, CompareScale.MODULE, 5.0, null)!![0].value, 1e-9)
        assertEquals(100.0, Compare.scaled(v, CompareScale.SPECIFIC, null, 100.0)!![0].value, 1e-9)
        assertNull(Compare.scaled(v, CompareScale.SPECIFIC, 5.0, null))
    }
}
