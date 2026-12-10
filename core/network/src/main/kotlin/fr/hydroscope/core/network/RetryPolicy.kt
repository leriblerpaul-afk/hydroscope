package fr.hydroscope.core.network

import kotlin.math.min
import kotlin.random.Random

/** Nouvelles tentatives avec attente exponentielle et gigue ; respecte Retry-After. */
data class RetryPolicy(
    val maxAttempts: Int = 4,
    val baseDelayMs: Long = 1_000,
    val maxDelayMs: Long = 30_000,
    val random: Random = Random.Default,
) {
    fun delayFor(attempt: Int, retryAfterSeconds: Long?): Long {
        if (retryAfterSeconds != null) return min(retryAfterSeconds * 1000, maxDelayMs * 4)
        val exp = baseDelayMs * (1L shl (attempt - 1).coerceIn(0, 16))
        val capped = min(exp, maxDelayMs)
        return capped / 2 + random.nextLong(capped / 2 + 1)
    }

    fun isRetryable(code: Int): Boolean = code == 408 || code == 429 || code in 500..599

    companion object {
        val NONE = RetryPolicy(maxAttempts = 1)
    }
}
