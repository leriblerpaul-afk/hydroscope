package fr.hydroscope.core.hydrology

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Valeurs fictives de test. */
class QualityTest {
    private fun r(p: QualityParam, d: String, v: Double, lq: Boolean = false, q: String? = "Correcte") =
        QualityResult(p, LocalDate.parse(d), v, null, lq, q)

    @Test fun catalogueCodes() {
        assertEquals(QualityParam.NITRATES, QualityParam.fromCode(" 1340 "))
        assertNull(QualityParam.fromCode("9999"))
        assertTrue(QualityParam.codes.startsWith("1340,1433"))
    }

    @Test fun belowQuantificationLimit() {
        assertTrue(QualityStats.isBelowLq("10", null))
        assertTrue(QualityStats.isBelowLq(null, "Résultat < au seuil de quantification"))
        assertFalse(QualityStats.isBelowLq("1", "Résultat > seuil de quantification et < au seuil de saturation"))
    }

    @Test fun latestIgnoresIncorrectValues() {
        val l = QualityStats.latest(
            listOf(
                r(QualityParam.OXYGENE, "2026-03-01", 9.0),
                r(QualityParam.NITRATES, "2026-03-01", 12.0),
                r(QualityParam.NITRATES, "2026-04-01", 80.0, q = "Incorrecte"),
            ),
        )
        assertEquals(listOf(QualityParam.NITRATES, QualityParam.OXYGENE), l.map { it.param })
        assertEquals(12.0, l[0].value, 0.0)
    }

    @Test fun limitsInBothDirections() {
        assertEquals(true, r(QualityParam.NITRATES, "2026-01-01", 50.0).withinLimit)
        assertEquals(false, r(QualityParam.NITRATES, "2026-01-01", 50.1).withinLimit)
        assertEquals(false, r(QualityParam.OXYGENE, "2026-01-01", 5.9).withinLimit)
        assertEquals(false, r(QualityParam.PH, "2026-01-01", 9.2).withinLimit)
        assertNull(r(QualityParam.CONDUCTIVITE, "2026-01-01", 400.0).withinLimit)
        // « < 0,01 » sous un repère haut : conforme ; « < 8 » pour l'oxygène : on ne peut pas conclure.
        assertEquals(true, r(QualityParam.AMMONIUM, "2026-01-01", 0.01, lq = true).withinLimit)
        assertNull(r(QualityParam.OXYGENE, "2026-01-01", 8.0, lq = true).withinLimit)
        // Unité publiée différente de celle du repère : pas de comparaison.
        assertNull(QualityResult(QualityParam.NITRATES, LocalDate.parse("2026-01-01"), 60.0, "mg(N)/L", false, "Correcte").withinLimit)
        assertEquals(false, QualityResult(QualityParam.NITRATES, LocalDate.parse("2026-01-01"), 60.0, "mg(NO3)/L", false, "Correcte").withinLimit)
    }

    @Test fun seriesAndCounts() {
        val all = listOf(
            r(QualityParam.NITRATES, "2026-04-01", 55.0),
            r(QualityParam.NITRATES, "2026-01-01", 20.0),
            r(QualityParam.NITRATES, "2026-04-01", 56.0),
            r(QualityParam.OXYGENE, "2026-02-01", 9.0),
        )
        val s = QualityStats.series(all, QualityParam.NITRATES)
        assertEquals(listOf("2026-01-01", "2026-04-01"), s.map { it.day.toString() })
        assertEquals(1 to 2, QualityStats.outsideLimit(s))
        assertEquals(LocalDate.parse("2026-04-01"), QualityStats.lastSample(all))
    }
}
