package fr.hydroscope.core.network

import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Test

class HttpClientsTest {
    /**
     * Régression (plantage constaté sur téléphone le 10/12/2026) : OkHttp refuse un en-tête non
     * ASCII et l'exception, levée dans le fil OkHttp, fermait l'application.
     */
    @Test fun accentedUserAgentIsSentAsAscii() {
        val server = MockWebServer().apply { start() }
        try {
            server.enqueue(MockResponse().setBody("{}"))
            val client = HttpClients.create(HttpConfig(userAgent = "HydroScope/1.0 (consultation des données publiques ; « test » ½)"))
            client.newCall(Request.Builder().url(server.url("/x")).build()).execute().use { assertEquals(200, it.code) }
            assertEquals("HydroScope/1.0 (consultation des donnees publiques ; ? test ? ?)", server.takeRequest().getHeader("User-Agent"))
        } finally {
            server.shutdown()
        }
    }
}
