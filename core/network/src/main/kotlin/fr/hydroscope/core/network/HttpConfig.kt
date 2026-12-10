package fr.hydroscope.core.network

import okhttp3.Cache
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

data class HttpConfig(
    /** User-Agent explicite, sans donnée personnelle. */
    val userAgent: String,
    val connectTimeoutSeconds: Long = 20,
    val readTimeoutSeconds: Long = 90,
    val callTimeoutSeconds: Long = 180,
)

object HttpClients {
    /**
     * Client OkHttp partagé. La compression gzip est négociée automatiquement par OkHttp
     * (réponses Hub'Eau environ 15 fois plus légères). [cache] = cache HTTP disque facultatif.
     */
    fun create(config: HttpConfig, cache: Cache? = null): OkHttpClient =
        OkHttpClient.Builder()
            .connectTimeout(config.connectTimeoutSeconds, TimeUnit.SECONDS)
            .readTimeout(config.readTimeoutSeconds, TimeUnit.SECONDS)
            .callTimeout(config.callTimeoutSeconds, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .apply { if (cache != null) cache(cache) }
            .addInterceptor { chain ->
                chain.proceed(
                    chain.request().newBuilder()
                        .header("User-Agent", config.userAgent)
                        .header("Accept", "application/json")
                        .build(),
                )
            }
            .build()
}
