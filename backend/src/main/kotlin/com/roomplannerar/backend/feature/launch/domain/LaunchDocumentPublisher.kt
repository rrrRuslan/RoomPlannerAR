package com.roomplannerar.backend.feature.launch.domain

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.node.ObjectNode
import com.roomplannerar.backend.feature.assets.domain.AssetFile
import com.roomplannerar.backend.feature.assets.domain.PublishedAssets
import org.slf4j.LoggerFactory
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/** Опублікований документ: перевірений вміст і `ETag` за вмістом (сильний валідатор, у лапках). */
data class PublishedDocument(
    val kind: LaunchDocumentKind,
    val content: JsonNode,
    val etag: String,
    /** Файли, на які посилається документ (`assetId` -> файл). */
    val assets: Map<String, AssetFile> = emptyMap(),
)

/**
 * Публікує стартові документи лише після перевірки правил імпорту й ліміту розміру (`app-launch`,
 * «Launch data parts are validated independently»). Кожен документ незалежний: невалідний або недоступний
 * не публікується (залишається попередня валідна версія, якщо була) і не зачіпає решту.
 */
class LaunchDocumentPublisher(
    private val source: LaunchContentSource,
    private val validator: LaunchDocumentValidator,
    private val objectMapper: ObjectMapper,
    private val files: CatalogFilesCheck,
) : PublishedAssets {
    private val published = ConcurrentHashMap<LaunchDocumentKind, PublishedDocument>()

    fun published(kind: LaunchDocumentKind): PublishedDocument? = published[kind]

    override fun find(assetId: String): AssetFile? = published.values.firstNotNullOfOrNull { it.assets[assetId] }

    /** Перечитує джерело й публікує валідні документи. Повертає перелік типів, що не пройшли перевірку. */
    fun refresh(): Set<LaunchDocumentKind> {
        val raw = LaunchDocumentKind.entries.associateWith { kind -> runCatching { source.load(kind) } }
        val newTags = raw.getValue(LaunchDocumentKind.CATALOG_TAGS).getOrNull()?.takeIf { isValid(LaunchDocumentKind.CATALOG_TAGS, it) }
        val keepTags = newTags != null && breaksModels(newTags, raw.getValue(LaunchDocumentKind.CATALOG_MODELS).getOrNull())
        val tagsInEffect = newTags.takeUnless { keepTags } ?: published(LaunchDocumentKind.CATALOG_TAGS)?.content
        val references = ReferenceData(CatalogTagsRules.tagIds(tagsInEffect))
        val rejected = LinkedHashSet<LaunchDocumentKind>()
        raw.forEach { (kind, result) ->
            val problems =
                result.fold(
                    {
                        if (kind == LaunchDocumentKind.CATALOG_TAGS && keepTags) {
                            listOf("published models use tags that this version removes")
                        } else {
                            validator.validate(kind, it, references)
                        }
                    },
                    { listOf("source failed: ${it.javaClass.simpleName}") },
                )
            if (problems.isNotEmpty()) {
                rejected += kind
                log.error("Launch document {} is not published: {}", kind, problems.joinToString("; "))
            } else if (!publishWithFiles(kind, result.getOrThrow())) {
                rejected += kind
            }
        }
        return rejected
    }

    private fun publishWithFiles(
        kind: LaunchDocumentKind,
        content: JsonNode,
    ): Boolean {
        val checked =
            runCatching { files.check(content, source.assets(kind)) }
                .onFailure { log.error("Launch document {} is not published: asset list failed: {}", kind, it.javaClass.simpleName) }
                .getOrNull()
        val missing = checked?.missing.orEmpty()
        if (missing.isNotEmpty()) {
            log.error(
                "Launch document {} is not published: {} files are missing or differ, assetIds: {}",
                kind,
                missing.size,
                missing.take(MAX_LOGGED_ASSETS).joinToString(),
            )
        }
        val publishable = checked != null && missing.isEmpty()
        if (publishable) publish(kind, content, checked?.assets.orEmpty())
        return publishable
    }

    private fun isValid(
        kind: LaunchDocumentKind,
        content: JsonNode,
        references: ReferenceData = ReferenceData(),
    ): Boolean = validator.validate(kind, content, references).isEmpty()

    /**
     * Чи лишать нові теги опубліковані моделі з посиланням на зниклий тег. Якщо разом із тегами приходять моделі,
     * валідні проти них, обидва документи публікуються разом.
     */
    private fun breaksModels(
        newTags: JsonNode,
        newModels: JsonNode?,
    ): Boolean {
        val tagIds = CatalogTagsRules.tagIds(newTags)
        if (newModels != null && isValid(LaunchDocumentKind.CATALOG_MODELS, newModels, ReferenceData(tagIds))) return false
        val used = CatalogModelsRules.usedTagIds(published(LaunchDocumentKind.CATALOG_MODELS)?.content)
        return !tagIds.containsAll(used)
    }

    private fun publish(
        kind: LaunchDocumentKind,
        content: JsonNode,
        assets: Map<String, AssetFile>,
    ) {
        val canonical = canonicalize(content)
        val etag = "\"" + sha256Hex(objectMapper.writeValueAsBytes(canonical)).take(ETAG_HEX_LENGTH) + "\""
        published.compute(kind) { _, current ->
            if (current?.etag == etag && current.assets == assets) current else PublishedDocument(kind, canonical, etag, assets)
        }
    }

    /** Ключі обʼєктів у лексикографічному порядку: ETag не залежить від порядку полів у джерелі. */
    private fun canonicalize(node: JsonNode): JsonNode =
        when {
            node.isObject -> {
                val sorted = objectMapper.createObjectNode()
                node
                    .fieldNames()
                    .asSequence()
                    .sorted()
                    .forEach { sorted.set<JsonNode>(it, canonicalize(node.get(it))) }
                sorted as ObjectNode
            }
            node.isArray -> objectMapper.createArrayNode().also { array -> node.forEach { array.add(canonicalize(it)) } }
            else -> node
        }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private companion object {
        const val ETAG_HEX_LENGTH = 32
        const val MAX_LOGGED_ASSETS = 20
        val log = LoggerFactory.getLogger(LaunchDocumentPublisher::class.java)
    }
}
