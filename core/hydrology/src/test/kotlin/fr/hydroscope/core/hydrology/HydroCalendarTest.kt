package fr.hydroscope.core.hydrology

import fr.hydroscope.core.model.DailyValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

/** Données fictives de test uniquement. */
class HydroCalendarTest {
    private fun year(y: Int, level: Double): List<DailyValue> {
        var d = LocalDate.of(y, 1, 1)
        val out = ArrayList<DailyValue>()
        while (d.year == y) { out += DailyValue(d, level); d = d.plusDays(1) }
        return out
    }

    @Test fun monthsRankedAgainstOtherYears() {
        val data = (2010..2019).flatMap { year(it, (it - 2009).toDouble()) }
        val grid = HydroCalendar.months(data)
        assertEquals(NappeClass.TRES_BAS, grid.getValue(2010)[0])
        assertEquals(NappeClass.TRES_HAUT, grid.getValue(2019)[6])
    }

    @Test fun missingDaysStayEmpty() {
        val data = (2010..2019).flatMap { year(it, (it - 2009).toDouble()) } + year(2020, 100.0).take(40)
        val env = Interannual.compute(data, 2020).envelope
        val days = HydroCalendar.year(data, env, 2020)
        assertEquals(366, days.size)
        assertEquals(NappeClass.TRES_HAUT, days[0].cls)
        assertNull(days[200].value)
        assertNull(days[200].cls)
        // Février 2020 incomplet (9 jours) : mois non classé.
        assertNull(HydroCalendar.months(data).getValue(2020)[1])
    }
}
