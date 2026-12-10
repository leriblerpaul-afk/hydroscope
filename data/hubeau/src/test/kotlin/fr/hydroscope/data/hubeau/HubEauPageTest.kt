package fr.hydroscope.data.hubeau

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HubEauPageTest {
    @Test fun nextPageIsAlwaysHttps() {
        val p = HubEauPage(next = "http://hubeau.eaufrance.fr/api/v1/ecoulement/observations?page=2", data = listOf(1))
        assertEquals("https://hubeau.eaufrance.fr/api/v1/ecoulement/observations?page=2", p.nextUrl)
        assertEquals("https://x/y", HubEauPage(next = "https://x/y", data = listOf(1)).nextUrl)
        assertNull(HubEauPage(next = "http://hubeau.eaufrance.fr/y", data = emptyList<Int>()).nextUrl)
        // Serveur de test local : laissé tel quel.
        assertEquals("http://localhost:1/y", HubEauPage(next = "http://localhost:1/y", data = listOf(1)).nextUrl)
        assertNull(HubEauPage(next = " ", data = listOf(1)).nextUrl)
    }
}
