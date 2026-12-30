package com.mohgwatch.core.api

/**
 * Stałe nagłówków HTTP wymagane przez LibreLinkUp API.
 * API jest nieoficjalne — nagłówki imitują oficjalną aplikację mobilną.
 */
object ApiHeaders {
    const val PRODUCT = "llu.android"
    const val VERSION = "4.16.0"
    const val CONTENT_TYPE = "application/json"
    const val ACCEPT = "application/json"
    const val CACHE_CONTROL = "no-cache"

    const val HEADER_PRODUCT = "product"
    const val HEADER_VERSION = "version"

    /** Adres API regionu, np. "eu2"; "global" i błędny kod dają adres ogólny. */
    fun getBaseUrl(region: String): String {
        val code = region.lowercase()
        // The region also comes from the server, so only a plain code may become part of the host name.
        return if (code == "global" || !Regex("[a-z0-9]{2,8}").matches(code)) "https://api.libreview.io"
            else "https://api-$code.libreview.io"
    }
}
