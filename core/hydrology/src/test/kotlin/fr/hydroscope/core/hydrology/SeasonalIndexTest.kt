package fr.hydroscope.core.hydrology

import fr.hydroscope.core.model.Aggregation
import fr.hydroscope.core.model.DailyValue
import fr.hydroscope.core.model.Quantity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Données synthétiques de test uniquement (jamais utilisées en production). */
class SeasonalIndexTest {

    /** [years] années complètes ; chaque jour de l'année y vaut f(y). */
    private fun history(firstYear: Int, years: Int, f: (Int) -> Double): List<DailyValue> =
        (firstYear until firstYear + years).flatMap { y ->
            var d = LocalDate.of(y, 1, 1)
            val out = ArrayList<DailyValue>()
            while (d.year == y) {
                out += DailyValue(d, f(y), qualificationCode = 20, statusCode = 16)
                d = d.plusDays(1)
            }
            out
        }

    private fun assess(date: LocalDate, v: Double?, h: List<DailyValue>, agg: Aggregation = Aggregation.DAILY_MEAN) =
        SeasonalIndex.assess(Quantity.DISCHARGE, date, v, agg, h)

    @Test fun medianValueIsNormal() {
        val h = history(1990, 30) { (it - 1989).toDouble() } // 1..30
        val a = assess(LocalDate.of(2026, 6, 15), 15.5, h) as SeasonalAssessment.Available
        assertEquals(50.0, a.percentile, 1e-9)
        assertEquals(SeasonalClass.NORMAL, a.seasonalClass)
        assertEquals(30, a.yearCount)
        assertEquals(1990, a.referenceFirstYear)
        assertEquals(2019, a.referenceLastYear)
        assertEquals(Robustness.HIGH, a.robustness)
        assertEquals(1.0, a.validatedShare!!, 1e-9)
        assertFalse(a.approximateComparison)
    }

    @Test fun extremeValues() {
        val h = history(1990, 30) { (it - 1989).toDouble() }
        val low = assess(LocalDate.of(2026, 6, 15), 0.5, h) as SeasonalAssessment.Available
        assertEquals(SeasonalClass.EXCEPTIONALLY_LOW, low.seasonalClass)
        val high = assess(LocalDate.of(2026, 6, 15), 99.0, h) as SeasonalAssessment.Available
        assertEquals(SeasonalClass.EXCEPTIONALLY_HIGH, high.seasonalClass)
    }

    @Test fun insufficientHistoryGivesNoClassification() {
        val h = history(2015, 5) { 10.0 }
        val a = assess(LocalDate.of(2026, 6, 15), 10.0, h)
        assertTrue(a is SeasonalAssessment.Unavailable)
        assertEquals(SeasonalAssessment.Unavailable.Reason.INSUFFICIENT_HISTORY, (a as SeasonalAssessment.Unavailable).reason)
        assertEquals(5, a.yearCount)
    }

    @Test fun incompleteYearsAreExcluded() {
        val full = history(2000, 10) { 10.0 }
        // 2010 : seulement 10 jours sur 31 dans la fenêtre du 15 juin → exclue
        val partial = (1..10).map { DailyValue(LocalDate.of(2010, 6, it), 1000.0) }
        val a = assess(LocalDate.of(2026, 6, 15), 10.0, full + partial) as SeasonalAssessment.Available
        assertEquals(10, a.yearCount)
        assertEquals(2009, a.referenceLastYear)
    }

    @Test fun currentYearIsNotPartOfReference() {
        val h = history(2000, 27) { 10.0 } // 2000..2026, 2026 inclus dans la chronique
        val a = assess(LocalDate.of(2026, 6, 15), 10.0, h) as SeasonalAssessment.Available
        assertEquals(2025, a.referenceLastYear)
        assertEquals(26, a.yearCount)
    }

    @Test fun windowCrossesNewYear() {
        val h = history(2000, 26) { 10.0 } // 2000..2025
        val a = assess(LocalDate.of(2026, 1, 3), 10.0, h) as SeasonalAssessment.Available
        // La fenêtre de 2000 (19/12/1999–18/01/2000) n'a que 18 jours : exclue. 2001..2025 retenues.
        assertEquals(2001, a.referenceFirstYear)
        assertEquals(2025, a.referenceLastYear)
    }

    @Test fun lateDecemberKeepsPreviousYearWindow() {
        val h = history(2000, 26) { 10.0 } // 2000..2025
        val a = assess(LocalDate.of(2026, 12, 25), 10.0, h) as SeasonalAssessment.Available
        // La fenêtre 2025 déborde sur janvier 2026 (non disponible) mais garde 22 jours sur 31 ? Non :
        // 10/12/2025–09/01/2026 → 22 jours en 2025 < 25 requis → exclue.
        assertEquals(2024, a.referenceLastYear)
    }

    @Test fun leapDayIsMappedToFebruary28() {
        val h = history(1995, 30) { 10.0 }
        val a = assess(LocalDate.of(2028, 2, 29), 10.0, h)
        assertTrue(a is SeasonalAssessment.Available)
    }

    @Test fun repeatedZeroFlowsUseMidRank() {
        val h = history(1990, 20) { 0.0 }
        val a = assess(LocalDate.of(2026, 8, 15), 0.0, h) as SeasonalAssessment.Available
        assertEquals(50.0, a.percentile, 1e-9)
        assertEquals(SeasonalClass.NORMAL, a.seasonalClass)
    }

    @Test fun invalidQualificationsAreExcluded() {
        val good = history(1990, 10) { 10.0 }
        val bad = history(2000, 10) { 1000.0 }.map { it.copy(qualificationCode = 8) }
        val a = assess(LocalDate.of(2026, 6, 15), 10.0, good + bad) as SeasonalAssessment.Available
        assertEquals(10, a.yearCount)
        assertEquals(10.0, a.max, 1e-9)
    }

    @Test fun approximateComparisonIsFlagged() {
        val h = history(1990, 30) { 10.0 }
        val a = assess(LocalDate.of(2026, 6, 15), 10.0, h, Aggregation.ROLLING_24H_MEAN) as SeasonalAssessment.Available
        assertTrue(a.approximateComparison)
        assertTrue(SeasonalIndex.methodSummary(a).contains("approchée"))
    }

    @Test fun heightIsNotSupported() {
        val a = SeasonalIndex.assess(Quantity.HEIGHT, LocalDate.of(2026, 1, 1), 1.0, Aggregation.DAILY_MEAN, emptyList())
        assertEquals(SeasonalAssessment.Unavailable.Reason.UNSUPPORTED_QUANTITY, (a as SeasonalAssessment.Unavailable).reason)
    }

    @Test fun missingCurrentValue() {
        val a = assess(LocalDate.of(2026, 1, 1), null, history(1990, 30) { 1.0 })
        assertEquals(SeasonalAssessment.Unavailable.Reason.NO_CURRENT_VALUE, (a as SeasonalAssessment.Unavailable).reason)
    }

    @Test fun classBoundsAreExplicit() {
        assertEquals(SeasonalClass.EXCEPTIONALLY_LOW, SeasonalClass.fromPercentile(4.99))
        assertEquals(SeasonalClass.VERY_LOW, SeasonalClass.fromPercentile(5.0))
        assertEquals(SeasonalClass.LOW, SeasonalClass.fromPercentile(20.0))
        assertEquals(SeasonalClass.NORMAL, SeasonalClass.fromPercentile(35.0))
        assertEquals(SeasonalClass.NORMAL, SeasonalClass.fromPercentile(65.0))
        assertEquals(SeasonalClass.HIGH, SeasonalClass.fromPercentile(65.01))
        assertEquals(SeasonalClass.VERY_HIGH, SeasonalClass.fromPercentile(95.0))
        assertEquals(SeasonalClass.EXCEPTIONALLY_HIGH, SeasonalClass.fromPercentile(95.01))
    }

    @Test fun publicSentenceUsesMonthElision() {
        val h = history(1990, 30) { (it - 1989).toDouble() }
        val a = assess(LocalDate.of(2026, 8, 15), 0.1, h) as SeasonalAssessment.Available
        assertEquals("La rivière est exceptionnellement basse pour un mois d'août.", SeasonalIndex.publicSentence(a, 8))
    }
}
