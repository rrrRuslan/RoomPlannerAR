package com.roomplannerar.core.network

import okhttp3.HttpUrl.Companion.toHttpUrl

/** Scheme, host and port of the API of this build. Stored with cached documents (design.md, section 1). */
data class ApiOrigin(
    val value: String,
) {
    companion object {
        fun of(baseUrl: String): ApiOrigin {
            val url = baseUrl.toHttpUrl()
            return ApiOrigin("${url.scheme}://${url.host}:${url.port}")
        }
    }
}
