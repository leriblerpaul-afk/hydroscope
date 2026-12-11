package fr.hydroscope.core.hydrology

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Valeurs fictives de test. */
class QualityTest {
    private fun r(p: QualityParam, d: String, v: Double, lq: Boolean = false, q: String? = "Correcte", unit: String? = null) =
        QualityResult(p, LocalDate.parse(d), v, unit, lq, q)

    @Test fun catalogueCodes() {
        assertEquals(QualityParam.NITRATES, QualityParam.fromCode(" 1340 "))
        assertNull(QualityParam.fromCode("9999"))
        assertTrue(QualityParam.codes.startsWith("1340,1433"))
        assertEquals(BioIndex.I2M2, BioIndex.fromCode("7613"))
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

    @Test fun dceBoundariesAreLowerIncludedUpperExcluded() {
        val dce = QualityGrid.DCE
        assertEquals(QualityClass.BON, r(QualityParam.AMMONIUM, "2026-01-01", 0.1).classIn(dce))
        assertEquals(QualityClass.MOYEN, r(QualityParam.AMMONIUM, "2026-01-01", 0.5).classIn(dce))
        assertEquals(QualityClass.BON, r(QualityParam.OXYGENE, "2026-01-01", 6.0).classIn(dce))
        assertEquals(QualityClass.MOYEN, r(QualityParam.OXYGENE, "2026-01-01", 5.9).classIn(dce))
        assertEquals(QualityClass.MAUVAIS, r(QualityParam.OXYGENE, "2026-01-01", 2.0).classIn(dce))
        // Nitrates : seulement « très bon » / « bon » / au-delà de 50.
        assertEquals(QualityClass.TRES_BON, r(QualityParam.NITRATES, "2026-01-01", 5.3).classIn(dce))
        assertEquals(QualityClass.MOYEN, r(QualityParam.NITRATES, "2026-01-01", 80.0).classIn(dce))
        assertEquals("Moins que bon", dce.label(QualityClass.MOYEN, QualityParam.NITRATES))
        // pH : la plus défavorable des deux bornes.
        assertEquals(QualityClass.TRES_BON, r(QualityParam.PH, "2026-01-01", 7.5).classIn(dce))
        assertEquals(QualityClass.BON, r(QualityParam.PH, "2026-01-01", 8.4).classIn(dce))
        assertEquals(QualityClass.MOYEN, r(QualityParam.PH, "2026-01-01", 5.8).classIn(dce))
        assertNull(r(QualityParam.CONDUCTIVITE, "2026-01-01", 400.0).classIn(dce))
    }

    @Test fun seqEauDiffersFromDce() {
        assertEquals(QualityClass.BON, r(QualityParam.NITRATES, "2026-01-01", 5.3).classIn(QualityGrid.SEQ_EAU))
        assertEquals(QualityClass.BON, r(QualityParam.NITRITES, "2026-01-01", 0.05).classIn(QualityGrid.SEQ_EAU))
        assertEquals(QualityClass.TRES_BON, r(QualityParam.NITRITES, "2026-01-01", 0.05).classIn(QualityGrid.DCE))
    }

    @Test fun unitsAndBelowLq() {
        // Autre unité que celle de la grille : pas de classe.
        assertNull(r(QualityParam.NITRATES, "2026-01-01", 60.0, unit = "mg(N)/L").classIn(QualityGrid.DCE))
        assertEquals(QualityClass.MOYEN, r(QualityParam.NITRATES, "2026-01-01", 60.0, unit = "mg(NO3)/L").classIn(QualityGrid.DCE))
        // « < 0,01 » d'ammonium : très bon ; « < 8 » d'oxygène : on ne peut pas conclure.
        assertEquals(QualityClass.TRES_BON, r(QualityParam.AMMONIUM, "2026-01-01", 0.01, lq = true).classIn(QualityGrid.DCE))
        assertNull(r(QualityParam.OXYGENE, "2026-01-01", 8.0, lq = true).classIn(QualityGrid.DCE))
    }

    @Test fun bathing() {
        val g = QualityGrid.BAIGNADE
        assertEquals(QualityClass.TRES_BON, r(QualityParam.E_COLI, "2026-01-01", 459.0, unit = "n/(100mL)").classIn(g))
        assertEquals(QualityClass.BON, r(QualityParam.E_COLI, "2026-01-01", 500.0, unit = "n/(100mL)").classIn(g))
        assertEquals(QualityClass.MOYEN, r(QualityParam.ENTEROCOQUES, "2026-01-01", 450.0).classIn(g))
        assertEquals(QualityClass.MAUVAIS, g.displayClass(QualityClass.MOYEN))
        assertEquals("Excellente", g.label(QualityClass.TRES_BON, QualityParam.E_COLI))
    }

    @Test fun yearClassRules() {
        val year = (1..12).map { m -> r(QualityParam.NITRATES, "2025-%02d-01".format(m), m.toDouble() * 5) } // 5 … 60
        // 90e percentile par rang de 12 valeurs : rang 11 → 55 → DCE « moins que bon ».
        val dce = QualityStats.yearClass(QualityGrid.DCE, QualityParam.NITRATES, year)!!
        assertEquals(55.0, dce.retained!!, 0.0)
        assertEquals(QualityClass.MOYEN, dce.cls)
        // SEQ-Eau, moins de 10 analyses : la plus défavorable.
        val few = year.take(4)
        assertEquals(20.0, QualityStats.yearClass(QualityGrid.SEQ_EAU, QualityParam.NITRATES, few)!!.retained!!, 0.0)
        // Oxygène : 10e percentile ; en DCE un « < seuil » compte pour la moitié.
        val o2 = listOf(9.0, 7.0, 10.0).mapIndexed { i, v -> r(QualityParam.OXYGENE, "2025-0${i + 1}-01", v) }
        assertEquals(7.0, QualityStats.yearClass(QualityGrid.DCE, QualityParam.OXYGENE, o2)!!.retained!!, 0.0)
        val nh4 = listOf(r(QualityParam.AMMONIUM, "2025-01-01", 0.12, lq = true))
        assertEquals(0.06, QualityStats.yearClass(QualityGrid.DCE, QualityParam.AMMONIUM, nh4)!!.retained!!, 1e-9)
        assertEquals(2, QualityStats.years(QualityGrid.DCE, QualityParam.NITRATES, year + r(QualityParam.NITRATES, "2026-01-01", 3.0)).size)
    }

    @Test fun biologyClasses() {
        assertEquals(QualityClass.BON, BioIndex.I2M2.classOf(0.548))
        assertEquals(QualityClass.TRES_BON, BioIndex.I2M2.classOf(0.665))
        // Grille DRIEAT d'après l'arrêté du 25 janvier 2010 (vérifiée le 11/12/2026).
        assertEquals(QualityClass.BON, BioIndex.IBD.classOf(15.0))
        assertEquals(QualityClass.TRES_BON, BioIndex.IBD.classOf(17.0))
        assertEquals(QualityClass.MAUVAIS, BioIndex.IBD.classOf(5.9))
        // IBMR : « 20 à 14,1 » très bon, « 14 à 12,1 » bon.
        assertEquals(QualityClass.BON, BioIndex.IBMR.classOf(14.0))
        assertEquals(QualityClass.TRES_BON, BioIndex.IBMR.classOf(14.1))
        assertEquals(QualityClass.MAUVAIS, BioIndex.IBMR.classOf(8.0))
        // IBG : deux grilles selon la taille du cours d'eau.
        assertEquals(QualityClass.TRES_BON, BioIndex.IBGN.classOf(17.0))
        assertNull(BioIndex.IBGN.classOf(15.0))
        assertEquals(listOf(QualityClass.TRES_BON, QualityClass.BON), BioIndex.IBGN.classes(15.0).map { it.second })
        assertEquals(QualityClass.MOYEN, FishResult.IPR_LIMITS.classOf(16.0))
        assertEquals(QualityClass.BON, FishResult.IPR_LIMITS.classOf(5.0))
        assertEquals(QualityClass.MAUVAIS, FishResult.classOf("5"))
        assertEquals(QualityClass.BON, FishResult.classOf("2.0"))
        assertNull(FishResult.classOf(null))
    }
}
