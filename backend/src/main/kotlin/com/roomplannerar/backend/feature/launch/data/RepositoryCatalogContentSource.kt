package com.roomplannerar.backend.feature.launch.data

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.roomplannerar.backend.feature.assets.domain.AssetFile
import com.roomplannerar.backend.feature.launch.domain.LaunchContentSource
import com.roomplannerar.backend.feature.launch.domain.LaunchDocumentKind
import org.slf4j.LoggerFactory
import org.springframework.core.io.DefaultResourceLoader
import org.springframework.core.io.Resource

/**
 * Каталог з репозиторію (contracts/catalog/README.md, розділ 4): три документи й `assets.json` з
 * `launch.catalog-location`, `{{assetBaseUrl}}` замінюється на публічний хост. Діє, коли задано `ASSETS_DIR`
 * і в образі є хоч один із чотирьох файлів; тоді має перевагу над dev-набором. Інакше, а також для
 * конфігурації клієнтів і гайду, відповідає [fallback].
 */
class RepositoryCatalogContentSource(
    private val properties: LaunchProperties,
    private val objectMapper: ObjectMapper,
    private val fallback: LaunchContentSource,
) : LaunchContentSource {
    private val resources = DefaultResourceLoader()
    private val active: Boolean

    init {
        val present = (CATALOG.values + ASSETS).any { resource(it).exists() }
        active = present && properties.assetsDir.isNotBlank()
        check(!active || properties.publicBaseUrl.isNotBlank()) {
            "launch.assets-dir (ASSETS_DIR) with a catalog requires launch.public-base-url (PUBLIC_BASE_URL)"
        }
        if (present && !active) log.warn("ASSETS_DIR is empty: the repository catalog is not published")
        if (!present && properties.assetsDir.isNotBlank()) log.info("ASSETS_DIR is set, but there is no repository catalog")
    }

    override fun load(kind: LaunchDocumentKind): JsonNode {
        val name = CATALOG[kind]?.takeIf { active } ?: return fallback.load(kind)
        val text = read(name).replace("{{assetBaseUrl}}", properties.publicBaseUrl.trim().trimEnd('/'))
        return objectMapper.readTree(text)
    }

    /** Записи з порушеннями формату пропускаються: документ, що на них посилається, не опублікується. */
    override fun assets(kind: LaunchDocumentKind): Map<String, AssetFile>? {
        if (!active || kind !in CATALOG) return fallback.assets(kind)
        val entries = checkNotNull(objectMapper.readTree(read(ASSETS)).get("assets")?.takeIf { it.isObject })
        return entries
            .properties()
            .mapNotNull { (id, node) -> assetFile(node)?.let { id to it } }
            .filter { (id, _) -> ASSET_ID.matches(id) }
            .toMap()
    }

    private fun assetFile(node: JsonNode): AssetFile? =
        runCatching {
            AssetFile(
                fileName = node.path("file").asText(),
                contentType = node.path("contentType").asText(),
                sizeBytes = node.path("sizeBytes").asLong(),
                sha256 = node.path("sha256").asText(),
            )
        }.getOrNull()

    private fun resource(name: String): Resource = resources.getResource("${properties.catalogLocation.trimEnd('/')}/$name.json")

    private fun read(name: String): String = resource(name).inputStream.use { it.readBytes().toString(Charsets.UTF_8) }

    private companion object {
        const val ASSETS = "assets"
        val CATALOG =
            mapOf(
                LaunchDocumentKind.CATALOG_MENU to "catalog-menu",
                LaunchDocumentKind.CATALOG_TAGS to "catalog-tags",
                LaunchDocumentKind.CATALOG_MODELS to "catalog-models",
            )
        val ASSET_ID = Regex("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$")
        val log = LoggerFactory.getLogger(RepositoryCatalogContentSource::class.java)
    }
}
