package com.roomplannerar.backend.feature.assets

import com.fasterxml.jackson.databind.JsonNode
import com.roomplannerar.backend.feature.launch.LaunchApiTestBase
import com.roomplannerar.backend.feature.launch.domain.LaunchDocumentPublisher
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.http.HttpHeaders
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse

const val ASSET_PATH_TEMPLATE = "/api/v1/assets/{assetId}"

class AssetResponse(
    val status: Int,
    val headers: HttpHeaders,
    val body: ByteArray,
) {
    fun header(name: String): String? = headers.getFirst(name)
}

/** Запити без перекодування шляху й без заголовків від себе (крім заданих тестом). */
abstract class AssetApiTestBase : LaunchApiTestBase() {
    @LocalServerPort
    private var serverPort = 0

    @Autowired lateinit var publisher: LaunchDocumentPublisher

    private val client = HttpClient.newHttpClient()

    protected fun fetch(
        rawPath: String,
        vararg headers: Pair<String, String>,
        method: String = "GET",
    ): AssetResponse {
        val request =
            HttpRequest
                .newBuilder(URI.create("http://localhost:$serverPort$rawPath"))
                .method(method, HttpRequest.BodyPublishers.noBody())
        headers.forEach { (name, value) -> request.header(name, value) }
        val response = client.send(request.build(), HttpResponse.BodyHandlers.ofByteArray())
        val result = HttpHeaders()
        response.headers().map().forEach { (name, values) -> result.addAll(name, values) }
        return AssetResponse(response.statusCode(), result, response.body())
    }

    protected fun assertAssetContract(response: AssetResponse) =
        contract.assertResponse(
            ASSET_PATH_TEMPLATE,
            "get",
            response.status,
            response.headers,
            response.body.toString(Charsets.UTF_8),
        )

    protected fun models(): JsonNode = json(get("/api/v1/catalog/models"))["models"]
}
