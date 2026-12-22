package com.roomplannerar.backend.feature.launch.data

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.node.ObjectNode
import com.roomplannerar.backend.feature.launch.domain.LaunchContentSource
import com.roomplannerar.backend.feature.launch.domain.LaunchDocumentKind

/**
 * Мінімальне джерело стартових документів, доки немає імпорту каталогу (KAN-52, KAN-71):
 * - `ClientConfig` збирається з налаштувань `launch.clients.*` (версії й посилання змінюються без нової збірки застосунку);
 * - каталог і гайд: порожні валідні документи, а за `launch.seed-enabled` — dev-набір з файлів `launch/dev-seed`,
 *   де `{{assetBaseUrl}}` замінюється на `launch.public-base-url`.
 */
class ConfiguredLaunchContentSource(
    private val properties: LaunchProperties,
    private val objectMapper: ObjectMapper,
) : LaunchContentSource {
    init {
        check(!properties.seedEnabled || properties.publicBaseUrl.isNotBlank()) {
            "launch.seed-enabled requires launch.public-base-url (PUBLIC_BASE_URL)"
        }
    }

    override fun load(kind: LaunchDocumentKind): JsonNode =
        when (kind) {
            LaunchDocumentKind.CLIENT_CONFIG -> clientConfig()
            LaunchDocumentKind.CATALOG_MENU -> catalog("catalog-menu", "rooms", "categories")
            LaunchDocumentKind.CATALOG_TAGS -> catalog("catalog-tags", "tagTypes", "tags")
            LaunchDocumentKind.CATALOG_MODELS -> catalog("catalog-models", "models")
            LaunchDocumentKind.GUIDE -> catalog("guide", "topics")
        }

    private fun clientConfig(): JsonNode {
        val clients = objectMapper.createObjectNode()
        mapOf(
            "androidNative" to properties.clients.androidNative,
            "flutterIos" to properties.clients.flutterIos,
            "flutterAndroid" to properties.clients.flutterAndroid,
        ).forEach { (name, policy) ->
            val node = objectMapper.createObjectNode()
            listOf(
                "minVersion" to policy.minVersion,
                "recommendedVersion" to policy.recommendedVersion,
                "storeUrl" to policy.storeUrl,
            ).filter { it.second.isNotBlank() }.forEach { node.put(it.first, it.second.trim()) }
            if (node.size() > 0) clients.set<ObjectNode>(name, node)
        }
        return objectMapper.createObjectNode().also { it.set<ObjectNode>("clients", clients) }
    }

    private fun catalog(
        seedName: String,
        vararg emptyArrays: String,
    ): JsonNode {
        if (!properties.seedEnabled) {
            return objectMapper.createObjectNode().also { root -> emptyArrays.forEach { root.putArray(it) } }
        }
        val text =
            checkNotNull(javaClass.getResourceAsStream("/launch/dev-seed/$seedName.json")) { "Missing dev seed $seedName" }
                .use { it.readBytes().toString(Charsets.UTF_8) }
        return objectMapper.readTree(text.replace("{{assetBaseUrl}}", properties.publicBaseUrl.trim().trimEnd('/')))
    }
}
