package fr.hydroscope.core.network

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

/** Construction d'URL avec encodage correct des paramètres (codes BSS avec « / », listes à virgules…). */
fun buildUrl(base: String, path: String, params: Map<String, String?>): String {
    val b: HttpUrl.Builder = (base.trimEnd('/') + "/" + path.trimStart('/')).toHttpUrl().newBuilder()
    for ((k, v) in params) if (v != null) b.addQueryParameter(k, v)
    return b.build().toString()
}
