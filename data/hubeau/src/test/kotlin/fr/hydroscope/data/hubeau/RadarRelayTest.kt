package fr.hydroscope.data.hubeau

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.Instant

/** Index fictif (structure produite par tools/radar-relay/relay.py ; valeurs de test). */
class RadarRelayTest {
    private val body = """
        {"version":1,"kind":"observation","product":"lame d'eau","source":"Météo-France (Licence Ouverte Etalab)",
         "projection":"EPSG:3857","bounds":[-9.97,35.6,20.2,53.67],
         "legend":[{"min":0.1,"color":"#A6DCF2","label":"0,1"},{"min":1.0,"color":"#4FB3E8","label":"1"},{"min":2,"color":"mauvais"}],
         "nodata":{"color":"#9AA3AD","alpha":90,"label":"Pas de donnée radar"},
         "unit":"mm/h","generated":"2026-12-10T18:20:01Z",
         "frames":[{"time":"2026-12-10T18:15:00Z","url":"frames/202612101815.png"},
                   {"time":"2026-12-10T18:10:00Z","url":"frames/202612101810.png"},
                   {"time":"pas une date","url":"frames/x.png"}]}
    """.trimIndent()

    @Test fun parsesFramesSortedWithAbsoluteUrls() {
        val i = RadarRelayApi.parse(body, "https://1-2-3-4.sslip.io")
        assertEquals(listOf("2026-12-10T18:10:00Z", "2026-12-10T18:15:00Z"), i.frames.map { it.time.toString() })
        assertEquals("https://1-2-3-4.sslip.io/frames/202612101815.png", i.frames.last().url)
        assertEquals(-9.97, i.west, 0.0); assertEquals(53.67, i.north, 0.0)
        assertEquals("observation", i.kind)
    }

    @Test fun legendSkipsInvalidColours() {
        val i = RadarRelayApi.parse(body, "https://x.example/")
        assertEquals(listOf("0,1", "1"), i.legend.map { it.label })
        assertEquals(0xFFA6DCF2L, i.legend[0].color)
        assertEquals(0xFF9AA3ADL, i.noDataColor)
    }

    @Test fun ageOfLatestImage() {
        val i = RadarRelayApi.parse(body, "https://x.example/")
        assertEquals(25L, i.latestAgeMinutes(Instant.parse("2026-12-10T18:40:00Z")))
        assertNull(i.copy(frames = emptyList()).latestAgeMinutes(Instant.EPOCH))
    }

    @Test fun missingBoundsIsAnError() {
        assertThrows(IllegalArgumentException::class.java) { RadarRelayApi.parse("""{"frames":[]}""", "https://x.example/") }
    }
}
