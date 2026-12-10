package fr.hydroscope.core.hydrology

import fr.hydroscope.core.hydrology.AlertLogic.Direction
import fr.hydroscope.core.hydrology.AlertLogic.ForecastValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Valeurs fictives réservées aux tests. */
class AlertLogicTest {

    @Test fun aboveCrossingNotifiesOnceThenStaysQuiet() {
        val first = AlertLogic.evaluate(100.0, Direction.ABOVE, wasActive = false, latest = 101.0)
        assertTrue(first.active && first.notifyStart)
        val second = AlertLogic.evaluate(100.0, Direction.ABOVE, wasActive = true, latest = 105.0)
        assertTrue(second.active)
        assertFalse(second.notifyStart || second.notifyEnd)
    }

    @Test fun aboveHysteresisAvoidsFlapping() {
        // 99 ≥ 98 (seuil − 2 %) : toujours actif, pas de notification de retour.
        val r = AlertLogic.evaluate(100.0, Direction.ABOVE, wasActive = true, latest = 99.0)
        assertTrue(r.active)
        assertFalse(r.notifyEnd)
        val down = AlertLogic.evaluate(100.0, Direction.ABOVE, wasActive = true, latest = 97.0)
        assertFalse(down.active)
        assertTrue(down.notifyEnd)
    }

    @Test fun belowThresholdForLowWater() {
        val r = AlertLogic.evaluate(2.0, Direction.BELOW, wasActive = false, latest = 1.9)
        assertTrue(r.active && r.notifyStart)
        val still = AlertLogic.evaluate(2.0, Direction.BELOW, wasActive = true, latest = 2.03)
        assertTrue(still.active)
        val back = AlertLogic.evaluate(2.0, Direction.BELOW, wasActive = true, latest = 2.1)
        assertFalse(back.active)
        assertTrue(back.notifyEnd)
    }

    @Test fun missingValueKeepsStateAndNeverNotifies() {
        val r = AlertLogic.evaluate(100.0, Direction.ABOVE, wasActive = true, latest = null)
        assertTrue(r.active)
        assertFalse(r.notifyStart || r.notifyEnd)
        val r2 = AlertLogic.evaluate(100.0, Direction.ABOVE, wasActive = false, latest = null)
        assertFalse(r2.active || r2.notifyStart || r2.notifyEnd)
    }

    @Test fun forecastHitNotifiedOnceUnlessTimingMoves() {
        val fc = listOf(ForecastValue(1_000L, 90.0), ForecastValue(4_600L, 110.0), ForecastValue(8_200L, 120.0))
        val r = AlertLogic.evaluate(100.0, Direction.ABOVE, false, 80.0, fc, null)
        assertEquals(4_600L, r.forecastHit?.epochSec)
        assertTrue(r.notifyForecast)
        val again = AlertLogic.evaluate(100.0, Direction.ABOVE, false, 82.0, fc, 4_600L)
        assertFalse(again.notifyForecast)
        val earlier = listOf(ForecastValue(1_000L - 4 * 3600, 105.0))
        assertTrue(AlertLogic.evaluate(100.0, Direction.ABOVE, false, 82.0, earlier, 4_600L).notifyForecast)
    }

    @Test fun noForecastForLowThresholds() {
        val fc = listOf(ForecastValue(1_000L, 0.5))
        assertNull(AlertLogic.evaluate(2.0, Direction.BELOW, false, 3.0, fc, null).forecastHit)
    }

    @Test fun staleValueIsNotCurrent() {
        assertEquals(5.0, AlertLogic.currentValue(1_000L, 5.0, 1_000L + 3600)!!, 0.0)
        assertNull(AlertLogic.currentValue(1_000L, 5.0, 1_000L + 7 * 3600))
        assertNull(AlertLogic.currentValue(null, null, 1_000L))
    }
}
