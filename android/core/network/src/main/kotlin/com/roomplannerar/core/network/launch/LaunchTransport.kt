package com.roomplannerar.core.network.launch

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import okhttp3.Response
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlin.coroutines.resume

/** Why a request produced no document. Only the kind is kept: messages may contain URLs or body fragments. */
enum class TransportFailure {
    /** The response had a status other than 200 or 304 (the body is never read). */
    HttpStatus,

    /** The body exceeded [MAX_BODY_BYTES]. */
    Oversize,

    /** No complete response: DNS, TLS, connection, reset in the middle of the body. */
    Network,
}

sealed interface TransportResult {
    /** 200: the body byte for byte (after decompression) and the `ETag` as sent, or null when unusable. */
    class Ok(
        val body: ByteArray,
        val etag: String?,
    ) : TransportResult

    data object NotModified : TransportResult

    data class Failed(
        val failure: TransportFailure,
        val status: Int? = null,
        val retryAfter: String? = null,
    ) : TransportResult
}

/** One call of one operation. No retries, no redirects, no HTTP cache (design.md, sections 1 and 2). */
fun interface LaunchTransport {
    suspend fun fetch(
        part: LaunchPart,
        ifNoneMatch: String?,
    ): TransportResult
}

class OkHttpLaunchTransport(
    private val client: Call.Factory,
    baseUrl: String,
) : LaunchTransport {
    private val base = baseUrl.toHttpUrl()

    override suspend fun fetch(
        part: LaunchPart,
        ifNoneMatch: String?,
    ): TransportResult {
        val url = base.resolve(part.path) ?: return TransportResult.Failed(TransportFailure.Network)
        // A value that is not plain ASCII (for example from an old or damaged cache) is simply not sent; building
        // the request must never throw out of `fetch`.
        val etag = sanitizeEtag(ifNoneMatch)
        val request =
            try {
                Request
                    .Builder()
                    .url(url)
                    .get()
                    .apply { if (etag != null) header("If-None-Match", etag) }
                    .build()
            } catch (
                @Suppress("SwallowedException") invalid: IllegalArgumentException,
            ) {
                Request
                    .Builder()
                    .url(url)
                    .get()
                    .build()
            }
        return client.newCall(request).await()
    }

    /** The body is read inside the callback, so cancelling the coroutine also cancels the body transfer. */
    private suspend fun Call.await(): TransportResult =
        suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { cancel() }
            enqueue(
                object : Callback {
                    override fun onFailure(
                        call: Call,
                        e: IOException,
                    ) {
                        continuation.resume(TransportResult.Failed(TransportFailure.Network))
                    }

                    override fun onResponse(
                        call: Call,
                        response: Response,
                    ) {
                        continuation.resume(response.use { read(it) })
                    }
                },
            )
        }

    private fun read(response: Response): TransportResult =
        when (response.code) {
            HTTP_NOT_MODIFIED -> {
                TransportResult.NotModified
            }

            HTTP_OK -> {
                readBody(response)
            }

            else -> {
                TransportResult.Failed(
                    TransportFailure.HttpStatus,
                    response.code,
                    response.header("Retry-After")?.take(RETRY_AFTER_LOG_LENGTH),
                )
            }
        }

    @Suppress("ReturnCount")
    private fun readBody(response: Response): TransportResult {
        val body = response.body
        // A header is only present when the response was not compressed (OkHttp drops it after gunzip).
        val declared = response.header("Content-Length")?.toLongOrNull()
        if (declared != null && declared > MAX_BODY_BYTES) return TransportResult.Failed(TransportFailure.Oversize)
        return try {
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(BUFFER_SIZE)
            body.byteStream().use { input ->
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    if (out.size() + count > MAX_BODY_BYTES) return TransportResult.Failed(TransportFailure.Oversize)
                    out.write(buffer, 0, count)
                }
            }
            TransportResult.Ok(out.toByteArray(), sanitizeEtag(response.header("ETag")))
        } catch (
            @Suppress("SwallowedException") failure: IOException,
        ) {
            TransportResult.Failed(TransportFailure.Network)
        }
    }

    private companion object {
        const val HTTP_OK = 200
        const val HTTP_NOT_MODIFIED = 304
        const val BUFFER_SIZE = 16 * 1024
        const val RETRY_AFTER_LOG_LENGTH = 32
    }
}

/**
 * An `ETag` that is missing, empty, longer than 256 characters or has anything but printable ASCII (0x20-0x7E) is
 * "none" (design.md, section 1). Such a value could not be sent back in `If-None-Match` anyway.
 */
fun sanitizeEtag(value: String?): String? =
    value?.takeIf { text ->
        text.isNotEmpty() && text.length <= MAX_ETAG_LENGTH && text.all { it.code in PRINTABLE_ASCII }
    }

private val PRINTABLE_ASCII = 0x20..0x7E

private const val MAX_ETAG_LENGTH = 256
