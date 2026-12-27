package com.roomplannerar.backend.feature.assets.api

import com.roomplannerar.backend.common.error.ApiException
import com.roomplannerar.backend.common.error.ProblemCodes
import com.roomplannerar.backend.common.error.Problems
import com.roomplannerar.backend.common.error.RangeNotSatisfiableException
import com.roomplannerar.backend.common.error.ServiceUnavailableException
import com.roomplannerar.backend.feature.assets.domain.AssetDownload
import com.roomplannerar.backend.feature.assets.domain.AssetService
import com.roomplannerar.backend.feature.launch.data.LaunchProperties
import com.roomplannerar.backend.generated.api.AssetsApi
import jakarta.servlet.http.HttpServletRequest
import org.springframework.core.io.InputStreamResource
import org.springframework.core.io.InputStreamSource
import org.springframework.core.io.Resource
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController
import java.io.InputStream

/** Реалізує згенерований `AssetsApi`: мапить рішення [AssetService] у статус, заголовки й потік файлу. */
@RestController
class AssetsController(
    private val service: AssetService,
    private val properties: LaunchProperties,
    private val request: HttpServletRequest,
) : AssetsApi {
    override fun getAsset(
        assetId: String,
        range: String?,
        ifNoneMatch: String?,
    ): ResponseEntity<Resource> {
        // RFC 9110 §14.2: `Range` визначено лише для GET.
        val head = request.method == HttpMethod.HEAD.name()
        return when (val download = service.download(assetId, ifNoneMatch, range.takeUnless { head })) {
            AssetDownload.NotFound -> throw ApiException(HttpStatus.NOT_FOUND, ProblemCodes.NOT_FOUND, "Resource not found.")
            AssetDownload.Unavailable -> throw ServiceUnavailableException(properties.unavailableRetryAfter.seconds)
            is AssetDownload.RangeNotSatisfiable -> throw RangeNotSatisfiableException(download.size)
            is AssetDownload.NotModified -> ResponseEntity.status(HttpStatus.NOT_MODIFIED).headers(cacheHeaders(download.etag)).build()
            is AssetDownload.Content -> content(download, head)
        }
    }

    private fun content(
        download: AssetDownload.Content,
        head: Boolean,
    ): ResponseEntity<Resource> {
        val (file, etag, range) = download
        val headers = cacheHeaders(etag)
        headers.set(HttpHeaders.CONTENT_TYPE, file.contentType)
        headers.set(HttpHeaders.ACCEPT_RANGES, "bytes")
        headers.set(Problems.HEADER_NOSNIFF, Problems.NOSNIFF)
        headers.contentLength = range?.length ?: file.sizeBytes
        range?.let { headers.set(HttpHeaders.CONTENT_RANGE, "bytes ${it.first}-${it.last}/${file.sizeBytes}") }
        // Саме InputStreamResource: для інших Resource Spring сам обробляв би `Range` всупереч контракту.
        // Файл відкривається лише під час запису тіла, тож відповідь без тіла не лишає відкритих дескрипторів.
        val body = InputStreamSource { if (head) InputStream.nullInputStream() else service.open(file, range) }
        val status = if (range == null) HttpStatus.OK else HttpStatus.PARTIAL_CONTENT
        return ResponseEntity.status(status).headers(headers).body(InputStreamResource(body))
    }

    private fun cacheHeaders(etag: String) =
        HttpHeaders().apply {
            set(HttpHeaders.ETAG, etag)
            set(HttpHeaders.CACHE_CONTROL, CACHE_CONTROL)
        }

    private companion object {
        const val CACHE_CONTROL = "public, max-age=31536000, immutable"
    }
}
