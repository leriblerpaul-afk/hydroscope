package fr.hydroscope.data.vigicrues

import fr.hydroscope.core.model.Quantity
import fr.hydroscope.core.model.VigilanceLevel
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** Structures reprises des réponses Vigicrues (valeurs d'essai). */
class VigicruesParsersTest {
    private fun j(s: String) = Json.parseToJsonElement(s)

    @Test fun vigilanceFromGeoJson() {
        val geo = j(
            """{"type":"FeatureCollection","features":[
            {"type":"Feature","properties":{"CdEntCru":"RS41","lbentcru":"Loue","typentcru":"8","dhmentcru":"2026/12/10 10:00:00.000","NivInfViCr":2},"geometry":null},
            {"type":"Feature","properties":{"CdEntCru":"CO1","lbentcru":"Golo aval","NivInfViCr":1},"geometry":null},
            {"type":"Feature","properties":{"CdEntCru":"XX1","lbentcru":"Niveau inconnu","NivInfViCr":9},"geometry":null}
            ]}""",
        )
        val v = VigicruesParsers.vigilance(geo, Instant.EPOCH)
        assertEquals(2, v.size) // le niveau inconnu est ignoré, pas converti en vert
        assertEquals(VigilanceLevel.YELLOW, v[0].level)
        assertEquals(Instant.parse("2026-12-10T09:00:00Z"), v[0].updatedAt)
        assertNull(v[1].updatedAt)
    }

    @Test fun forecastWithEnvelope() {
        val f = VigicruesParsers.forecast(
            "U263401001", Quantity.HEIGHT,
            j(
                """{"Simul":{"DtProdSimul":"2026-12-10T08:00:00+01:00","CommentSimul":" ","Prevs":[
                {"DtPrev":"2026-12-10T14:00:00+01:00","ResMinPrev":1.1,"ResMoyPrev":1.2,"ResMaxPrev":1.4},
                {"DtPrev":"2026-12-10T12:00:00+01:00","ResMoyPrev":1.0},
                {"DtPrev":"pas une date","ResMoyPrev":9.0}
                ]}}""",
            ),
        )
        assertEquals(2, f.points.size)
        assertEquals(1.0, f.points[0].mean, 1e-9) // trié par date
        assertNull(f.points[0].min)
        assertEquals(Instant.parse("2026-12-10T07:00:00Z"), f.producedAt)
        assertNull(f.comment)
        assertEquals(Instant.parse("2026-12-10T13:00:00Z"), f.horizon)
    }

    @Test fun emptyForecastOutsideFloodEpisode() {
        val f = VigicruesParsers.forecast("X", Quantity.DISCHARGE, j("{}"))
        assertTrue(f.points.isEmpty())
    }

    @Test fun stationWithHistoricFloods() {
        val s = VigicruesParsers.station(
            "U263401001",
            j(
                """{"CdStationHydro":"U263401001","LbStationHydro":"Champagne-sur-Loue","LbCoursEau":"La Loue",
                "VigilanceCrues":{"StationPrevision":"true","CruesHistoriques":[
                {"LbUsuel":"Crue du 23/01/2018","ValHauteur":3.2,"ValDebit":0},
                {"LbUsuel":"Crue de 1910","ValHauteur":"4.1"}]}}""",
            ),
        )!!
        assertTrue(s.isForecastStation)
        assertEquals(2, s.historicFloods.size)
        assertNull(s.historicFloods[0].dischargeM3s) // 0 = non renseigné
        assertEquals(4.1, s.historicFloods[1].heightM!!, 1e-9)
    }

    @Test fun sectionsAndStations() {
        val list = VigicruesParsers.sections(
            j("""{"ListEntVigiCru":[{"CdEntVigiCru":"RS41","TypEntVigiCru":"8","LbEntVigiCru":"Loue"},{"CdEntVigiCru":"5","TypEntVigiCru":"5","LbEntVigiCru":"Territoire"}]}"""),
        )
        assertEquals(1, list.size)
        val st = VigicruesParsers.sectionStations(
            j("""{"ListEntVigiCru":[{"CdEntVigiCru":"RS41","aNMoinsUn":[{"CdEntVigiCruInferieur":"U260404001","LbEntVigiCruInferieur":"Ornans"}]}]}"""),
        )
        assertEquals("U260404001" to "Ornans", st.single())
        assertFalse(VigicruesParsers.sectionStations(j("{}")).isNotEmpty())
    }
}
