package fr.hydroscope.core.common

import fr.hydroscope.core.model.Quantity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class CommonTest {
    @Test fun dischargeDecimals() {
        assertEquals("0,123 m³/s", FrenchFormat.valueWithUnit(Quantity.DISCHARGE, 0.1234))
        assertEquals("5,43 m³/s", FrenchFormat.valueWithUnit(Quantity.DISCHARGE, 5.432))
        assertEquals("128,0 m³/s", FrenchFormat.valueWithUnit(Quantity.DISCHARGE, 128.0))
        assertEquals("1 520 m³/s", FrenchFormat.valueWithUnit(Quantity.DISCHARGE, 1520.0))
        assertEquals("—", FrenchFormat.valueWithUnit(Quantity.DISCHARGE, null))
    }

    @Test fun signedValues() {
        assertEquals("+12 %", FrenchFormat.signedPercent(0.12))
        assertEquals("−3,5 %", FrenchFormat.signedPercent(-0.035))
        assertEquals("−0,05 m", FrenchFormat.signedValueWithUnit(Quantity.HEIGHT, -0.05))
    }

    @Test fun placeNames() {
        assertEquals("Champagne-sur-Loue", FrenchFormat.placeName("CHAMPAGNE-SUR-LOUE"))
        assertEquals("Dole", FrenchFormat.placeName("DOLE"))
        assertEquals("Déjà Correct", FrenchFormat.placeName("Déjà Correct"))
    }

    @Test fun searchNormalization() {
        assertEquals("l ognon a montessaux", TextSearch.normalize("L'Ognon à Montessaux"))
        assertEquals("la veze", TextSearch.normalize("La Vèze"))
        assertEquals(listOf("veze"), TextSearch.tokens("la vèze"))
        assertTrue(TextSearch.matches(TextSearch.normalize("La Vèze à Mamirolle 25"), TextSearch.tokens("veze mamir")))
        assertFalse(TextSearch.matches(TextSearch.normalize("La Loue à Ornans"), TextSearch.tokens("veze")))
    }

    @Test fun overseasZones() {
        assertEquals(ZoneId.of("Indian/Reunion"), Zones.forDepartment("974"))
        assertEquals(Zones.PARIS, Zones.forDepartment("39"))
        assertEquals(Zones.PARIS, Zones.forDepartment(null))
    }

    @Test fun monthElision() {
        assertEquals("d'août", FrenchDates.ofMonth(8))
        assertEquals("de décembre", FrenchDates.ofMonth(12))
        assertEquals("d'avril", FrenchDates.ofMonth(4))
    }

    @Test fun freshness() {
        val now = Instant.parse("2026-12-10T12:00:00Z")
        assertEquals(Freshness.CURRENT, Freshness.of(now.minusSeconds(3600), now))
        assertEquals(Freshness.OLD, Freshness.of(now.minusSeconds(86_400), now))
        assertEquals("il y a 12 min", FrenchDates.relative(now.minusSeconds(720), now, Zones.PARIS))
    }
}
