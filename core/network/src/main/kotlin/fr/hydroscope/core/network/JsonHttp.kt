package fr.hydroscope.core.network

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Exécuteur HTTP commun à tous les fournisseurs :
 * - concurrence limitée (jamais des dizaines de requêtes simultanées) ;
 * - nouvelles tentatives avec attente exponentielle, respect de Retry-After (429, 5xx) ;
 * - déduplication des requêtes identiques en cours ;
 * - disjoncteur après des échecs consécutifs.
 */
class JsonHttp(
    private val client: OkHttpClient,
    private val retry: RetryPolicy = RetryPolicy(),
    maxConcurrentRequests: Int = 4,
    private val breaker: CircuitBreaker = CircuitBreaker(),
    private val clock: () -> Long = System::currentTimeMillis,
    /** Lecture des réponses hors du fil principal (interdit par Android pour le réseau). */
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val semaphore = Semaphore(maxConcurrentRequests)
    private val inflightLock = Mutex()
    private val inflight = HashMap<String, Deferred<HttpBody>>()

    data class HttpBody(val code: Int, val body: String)

    /** GET ; les codes 200 et 206 (contenu partiel paginé de Hub'Eau) sont des succès. */
    suspend fun get(url: String): HttpBody = coroutineScope {
        val existing = inflightLock.withLock { inflight[url] }
        if (existing != null) return@coroutineScope existing.await()
        val result = CompletableDeferred<HttpBody>()
        val owner = inflightLock.withLock {
            val again = inflight[url]
            if (again != null) {
                again
            } else {
                inflight[url] = result
                null
            }
        }
        if (owner != null) return@coroutineScope owner.await()
        try {
            val body = async { fetchWithRetry(url) }.await()
            result.complete(body)
            body
        } catch (e: Throwable) {
            result.completeExceptionally(e)
            throw e
        } finally {
            inflightLock.withLock { inflight.remove(url) }
        }
    }

    suspend fun getString(url: String): String = get(url).body

    private suspend fun fetchWithRetry(url: String): HttpBody {
        val host = url.substringAfter("://").substringBefore('/')
        if (!breaker.allow(host, clock())) throw ApiError.CircuitOpen(host)
        var attempt = 1
        while (true) {
            try {
                val r = semaphore.withPermit { execute(url) }
                breaker.onSuccess(host)
                return r
            } catch (e: ApiError) {
                val retryable = when (e) {
                    is ApiError.RateLimited -> true
                    is ApiError.Http -> retry.isRetryable(e.code)
                    is ApiError.Network -> true
                    else -> false
                }
                if (!retryable || attempt >= retry.maxAttempts) {
                    if (e !is ApiError.Http || e.code >= 500) breaker.onFailure(host, clock())
                    throw e
                }
                val retryAfter = (e as? ApiError.RateLimited)?.retryAfterSeconds
                delay(retry.delayFor(attempt, retryAfter))
                attempt++
            }
        }
    }

    private suspend fun execute(url: String): HttpBody = withContext(ioDispatcher) { executeBlocking(url) }

    private suspend fun executeBlocking(url: String): HttpBody {
        val request = Request.Builder().url(url).get().build()
        val response = try {
            client.newCall(request).await()
        } catch (e: IOException) {
            throw ApiError.Network(url, e)
        }
        response.use { r ->
            val code = r.code
            if (code == 429) {
                throw ApiError.RateLimited(url, r.header("Retry-After")?.trim()?.toLongOrNull())
            }
            if (code != 200 && code != 206) throw ApiError.Http(code, url)
            val body = try {
                r.body?.string() ?: ""
            } catch (e: IOException) {
                throw ApiError.Network(url, e)
            }
            return HttpBody(code, body)
        }
    }
}

/** Disjoncteur simple par hôte : après [threshold] échecs consécutifs, coupure pendant [openMs]. */
class CircuitBreaker(private val threshold: Int = 5, private val openMs: Long = 60_000) {
    private val failures = HashMap<String, Int>()
    private val openedAt = HashMap<String, Long>()

    @Synchronized
    fun allow(host: String, now: Long): Boolean {
        val t = openedAt[host] ?: return true
        if (now - t >= openMs) {
            openedAt.remove(host)
            failures[host] = threshold - 1 // demi-ouverture : un nouvel échec recoupe
            return true
        }
        return false
    }

    @Synchronized
    fun onSuccess(host: String) {
        failures.remove(host)
        openedAt.remove(host)
    }

    @Synchronized
    fun onFailure(host: String, now: Long) {
        val n = (failures[host] ?: 0) + 1
        failures[host] = n
        if (n >= threshold) openedAt[host] = now
    }
}

private suspend fun Call.await(): Response = suspendCancellableCoroutine { cont ->
    enqueue(object : Callback {
        override fun onResponse(call: Call, response: Response) = cont.resume(response)
        override fun onFailure(call: Call, e: IOException) {
            if (!cont.isCancelled) cont.resumeWithException(e)
        }
    })
    cont.invokeOnCancellation { runCatching { cancel() } }
}
