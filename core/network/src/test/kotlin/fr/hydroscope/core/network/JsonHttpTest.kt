package fr.hydroscope.core.network

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class JsonHttpTest {
    private lateinit var server: MockWebServer
    private val fast = RetryPolicy(maxAttempts = 3, baseDelayMs = 1, maxDelayMs = 5)

    @Before fun setUp() { server = MockWebServer().apply { start() } }
    @After fun tearDown() { server.shutdown() }

    private fun http(retry: RetryPolicy = fast, breaker: CircuitBreaker = CircuitBreaker()) =
        JsonHttp(OkHttpClient(), retry, breaker = breaker)

    @Test fun partialContentIsSuccess() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(206).setBody("{\"data\":[]}"))
        val r = http().get(server.url("/x").toString())
        assertEquals(206, r.code)
    }

    @Test fun retriesAfter429WithRetryAfter() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(429).setHeader("Retry-After", "0"))
        server.enqueue(MockResponse().setResponseCode(200).setBody("ok"))
        assertEquals("ok", http().getString(server.url("/x").toString()))
        assertEquals(2, server.requestCount)
    }

    @Test fun retriesServerErrorsThenFails() = runBlocking {
        repeat(3) { server.enqueue(MockResponse().setResponseCode(503)) }
        try {
            http().get(server.url("/x").toString())
            fail("exception attendue")
        } catch (e: ApiError.Http) {
            assertEquals(503, e.code)
        }
        assertEquals(3, server.requestCount)
    }

    @Test fun clientErrorIsNotRetried() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(400))
        try {
            http().get(server.url("/x").toString())
            fail("exception attendue")
        } catch (e: ApiError.Http) {
            assertEquals(400, e.code)
        }
        assertEquals(1, server.requestCount)
    }

    @Test fun identicalConcurrentRequestsAreDeduplicated() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody("un").setBodyDelay(200, java.util.concurrent.TimeUnit.MILLISECONDS))
        server.enqueue(MockResponse().setResponseCode(200).setBody("deux"))
        val h = http()
        val url = server.url("/same").toString()
        val results = (1..3).map { async { h.getString(url) } }.awaitAll()
        assertTrue(results.all { it == "un" })
        assertEquals(1, server.requestCount)
    }

    @Test fun circuitOpensAfterRepeatedFailures() = runBlocking {
        val breaker = CircuitBreaker(threshold = 2, openMs = 60_000)
        repeat(2) { server.enqueue(MockResponse().setResponseCode(500)) }
        val h = http(RetryPolicy.NONE, breaker)
        repeat(2) { runCatching { h.get(server.url("/x").toString()) } }
        try {
            h.get(server.url("/x").toString())
            fail("disjoncteur attendu")
        } catch (e: ApiError.CircuitOpen) {
            // attendu
        }
        assertEquals(2, server.requestCount)
    }

    @Test fun urlEncodesParameters() {
        val u = buildUrl("https://example.org/api/", "/stations", mapOf("bss_id" to "BSS001/ABCD", "a" to null, "codes" to "A,B"))
        assertEquals("https://example.org/api/stations?bss_id=BSS001%2FABCD&codes=A%2CB", u)
    }
}
