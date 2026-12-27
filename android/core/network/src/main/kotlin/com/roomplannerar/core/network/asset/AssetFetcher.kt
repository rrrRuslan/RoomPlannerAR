package com.roomplannerar.core.network.asset

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.io.InputStream

/** Outcome of one download. Only the kind and the status are kept: messages may contain URLs. */
sealed interface AssetResult<out T> {
    data class Ok<T>(
        val value: T,
    ) : AssetResult<T>

    /** A status other than 200; the body is not read. */
    data class HttpStatus(
        val code: Int,
    ) : AssetResult<Nothing>

    /** No complete response: DNS, TLS, connection, a body that ended early. */
    data object Network : AssetResult<Nothing>
}

/**
 * Downloads a file by the URL given in the catalog, as is (contract, `getAsset`: the client does not build the path).
 * No HTTP cache (the caller keeps the single copy) and no redirects. Cancelling the coroutine aborts the transfer,
 * and the call returns only after [read] has finished.
 */
class AssetFetcher(
    client: OkHttpClient,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val client =
        client
            .newBuilder()
            .cache(null)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()

    suspend fun <T> fetch(
        url: String,
        read: (InputStream) -> T,
    ): AssetResult<T> {
        val request =
            try {
                Request.Builder().url(url).build()
            } catch (
                @Suppress("SwallowedException") failure: IllegalArgumentException,
            ) {
                return AssetResult.Network
            }
        val call = client.newCall(request)
        return coroutineScope {
            val canceller =
                launch(Dispatchers.Unconfined) {
                    try {
                        awaitCancellation()
                    } finally {
                        call.cancel() // also after a finished call, where it does nothing
                    }
                }
            try {
                withContext(io) {
                    try {
                        call.execute().use { response ->
                            if (response.code == HTTP_OK) {
                                AssetResult.Ok(read(response.body.byteStream()))
                            } else {
                                AssetResult.HttpStatus(response.code)
                            }
                        }
                    } catch (
                        @Suppress("SwallowedException") failure: IOException,
                    ) {
                        AssetResult.Network
                    }
                }
            } finally {
                canceller.cancel()
            }
        }
    }

    private companion object {
        const val HTTP_OK = 200
    }
}
