package com.roomplannerar.backend.feature.launch

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.roomplannerar.backend.IntegrationTestBase
import com.roomplannerar.backend.contract.OpenApiContract
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.web.client.TestRestTemplate
import org.springframework.http.HttpEntity
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.ResponseEntity
import org.springframework.test.context.TestPropertySource

/** Dev-набір каталогу й гайду з ресурсів і конфігурація версій для трьох клієнтів. */
@TestPropertySource(
    properties = [
        NO_RATE_LIMIT,
        "launch.public-base-url=$ASSET_BASE",
        "launch.seed-enabled=true",
        "launch.clients.android-native.min-version=2.1.0",
        "launch.clients.android-native.recommended-version=2.2.0",
        "launch.clients.android-native.store-url=https://play.google.com/store/apps/details?id=com.roomplannerar.native",
        "launch.clients.flutter-ios.min-version=1.4.0",
        "launch.clients.flutter-ios.recommended-version=1.5.0",
        "launch.clients.flutter-ios.store-url=https://apps.apple.com/app/id6740000000",
        "launch.clients.flutter-android.min-version=1.4.0",
        "launch.clients.flutter-android.recommended-version=1.5.0",
    ],
)
annotation class SeededLaunchData

/** Порожній валідний каталог (без dev-набору) і конфігурація клієнтів лише для нативного Android. */
@TestPropertySource(
    properties = [
        NO_RATE_LIMIT,
        "launch.public-base-url=$ASSET_BASE",
        "launch.seed-enabled=false",
        "launch.clients.android-native.min-version=3.0.0",
    ],
)
annotation class EmptyCatalog

/** Некоректна конфігурація клієнта (`abc` — не версія): цей документ не публікується, решта так. */
@TestPropertySource(
    properties = [
        NO_RATE_LIMIT,
        "launch.public-base-url=$ASSET_BASE",
        "launch.seed-enabled=true",
        "launch.unavailable-retry-after=PT45S",
        "launch.clients.android-native.min-version=abc",
    ],
)
annotation class InvalidClientConfig

val PATHS =
    mapOf(
        "getClientConfig" to "/api/v1/client-config",
        "getCatalogMenu" to "/api/v1/catalog/menu",
        "getCatalogTags" to "/api/v1/catalog/tags",
        "getCatalogModels" to "/api/v1/catalog/models",
        "getGuide" to "/api/v1/guide",
    )

abstract class LaunchApiTestBase : IntegrationTestBase() {
    @Autowired lateinit var rest: TestRestTemplate

    @Autowired lateinit var objectMapper: ObjectMapper

    protected val contract = OpenApiContract()

    protected fun get(
        path: String,
        vararg headers: Pair<String, String>,
    ): ResponseEntity<String> = exchange(HttpMethod.GET, path, *headers)

    protected fun exchange(
        method: HttpMethod,
        path: String,
        vararg headers: Pair<String, String>,
    ): ResponseEntity<String> {
        val h = HttpHeaders()
        headers.forEach { (name, value) -> h.add(name, value) }
        return rest.exchange(path, method, HttpEntity<String>(h), String::class.java)
    }

    protected fun json(response: ResponseEntity<String>): JsonNode = objectMapper.readTree(response.body)

    protected fun assertContract(
        path: String,
        response: ResponseEntity<String>,
        method: String = "get",
    ) = contract.assertResponse(path, method, response.statusCode.value(), response.headers, response.body)
}
