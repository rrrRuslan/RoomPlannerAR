package com.roomplannerar.backend.feature.launch.api

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.roomplannerar.backend.common.error.ServiceUnavailableException
import com.roomplannerar.backend.feature.launch.data.LaunchProperties
import com.roomplannerar.backend.feature.launch.domain.LaunchDataService
import com.roomplannerar.backend.feature.launch.domain.LaunchDocumentKind
import com.roomplannerar.backend.feature.launch.domain.LaunchLookup
import com.roomplannerar.backend.feature.launch.domain.PublishedDocument
import com.roomplannerar.backend.generated.api.CatalogApi
import com.roomplannerar.backend.generated.api.GuideApi
import com.roomplannerar.backend.generated.api.LaunchApi
import com.roomplannerar.backend.generated.model.CatalogMenu
import com.roomplannerar.backend.generated.model.CatalogModels
import com.roomplannerar.backend.generated.model.CatalogTags
import com.roomplannerar.backend.generated.model.ClientConfig
import com.roomplannerar.backend.generated.model.GuideContent
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController
import java.util.concurrent.ConcurrentHashMap

/**
 * Реалізує згенеровані `LaunchApi`, `CatalogApi`, `GuideApi`: лише мапить опублікований документ у DTO й
 * заголовки контракту (`ETag`, `Cache-Control: public, no-cache`, `Content-Language: en`, 304). Правила — у `domain/`.
 */
@RestController
class LaunchDataController(
    private val service: LaunchDataService,
    private val properties: LaunchProperties,
    private val objectMapper: ObjectMapper,
) : LaunchApi,
    CatalogApi,
    GuideApi {
    /** DTO за останнім ETag кожного документа: розбір до 3,4 MiB JSON не повторюється на кожен запит. */
    private val dtoCache = ConcurrentHashMap<LaunchDocumentKind, Pair<String, Any>>()

    override fun getClientConfig(ifNoneMatch: String?): ResponseEntity<ClientConfig> =
        respond(LaunchDocumentKind.CLIENT_CONFIG, ifNoneMatch, withLanguage = false, ClientConfig::class.java)

    override fun getCatalogMenu(ifNoneMatch: String?): ResponseEntity<CatalogMenu> =
        respond(LaunchDocumentKind.CATALOG_MENU, ifNoneMatch, withLanguage = true, CatalogMenu::class.java)

    override fun getCatalogTags(ifNoneMatch: String?): ResponseEntity<CatalogTags> =
        respond(LaunchDocumentKind.CATALOG_TAGS, ifNoneMatch, withLanguage = true, CatalogTags::class.java)

    override fun getCatalogModels(ifNoneMatch: String?): ResponseEntity<CatalogModels> =
        respond(LaunchDocumentKind.CATALOG_MODELS, ifNoneMatch, withLanguage = true, CatalogModels::class.java)

    override fun getGuide(ifNoneMatch: String?): ResponseEntity<GuideContent> =
        respond(LaunchDocumentKind.GUIDE, ifNoneMatch, withLanguage = true, GuideContent::class.java)

    private fun <T : Any> respond(
        kind: LaunchDocumentKind,
        ifNoneMatch: String?,
        withLanguage: Boolean,
        type: Class<T>,
    ): ResponseEntity<T> =
        when (val lookup = service.lookup(kind, ifNoneMatch)) {
            LaunchLookup.Unavailable -> throw ServiceUnavailableException(properties.unavailableRetryAfter.seconds)
            is LaunchLookup.NotModified -> ResponseEntity.status(HttpStatus.NOT_MODIFIED).headers(cacheHeaders(lookup.document)).build()
            is LaunchLookup.Fresh -> {
                val headers = cacheHeaders(lookup.document)
                if (withLanguage) headers.set(HttpHeaders.CONTENT_LANGUAGE, CONTENT_LANGUAGE)
                ResponseEntity.ok().headers(headers).body(dto(lookup.document, type))
            }
        }

    private fun cacheHeaders(document: PublishedDocument) =
        HttpHeaders().apply {
            set(HttpHeaders.ETAG, document.etag)
            set(HttpHeaders.CACHE_CONTROL, CACHE_CONTROL)
        }

    private fun <T : Any> dto(
        document: PublishedDocument,
        type: Class<T>,
    ): T {
        val cached = dtoCache[document.kind]
        if (cached != null && cached.first == document.etag) return type.cast(cached.second)
        val dto = objectMapper.treeToValue(document.content as JsonNode, type)
        dtoCache[document.kind] = document.etag to dto
        return dto
    }

    private companion object {
        const val CACHE_CONTROL = "public, no-cache"
        const val CONTENT_LANGUAGE = "en"
    }
}
