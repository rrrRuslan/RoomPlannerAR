package com.roomplannerar.backend.feature.launch.domain

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.node.ObjectNode
import org.slf4j.LoggerFactory
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/** Опублікований документ: перевірений вміст і `ETag` за вмістом (сильний валідатор, у лапках). */
data class PublishedDocument(
    val kind: LaunchDocumentKind,
    val content: JsonNode,
    val etag: String,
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
) {
    private val published = ConcurrentHashMap<LaunchDocumentKind, PublishedDocument>()

    fun published(kind: LaunchDocumentKind): PublishedDocument? = published[kind]

    /** Перечитує джерело й публікує валідні документи. Повертає перелік типів, що не пройшли перевірку. */
    fun refresh(): Set<LaunchDocumentKind> {
        val raw = LaunchDocumentKind.entries.associateWith { kind -> runCatching { source.load(kind) } }
        val references = ReferenceData(CatalogTagsRules.tagIds(tagsInEffect(raw.getValue(LaunchDocumentKind.CATALOG_TAGS))))
        val rejected = LinkedHashSet<LaunchDocumentKind>()
        raw.forEach { (kind, result) ->
            val problems =
                result.fold(
                    { validator.validate(kind, it, references) },
                    { listOf("source failed: ${it.javaClass.simpleName}") },
                )
            if (problems.isEmpty()) {
                publish(kind, result.getOrThrow())
            } else {
                rejected += kind
                log.warn("Launch document {} is not published: {}", kind, problems.joinToString("; "))
            }
        }
        return rejected
    }

    /** Теги, які клієнт побачить після цього оновлення: нові, якщо вони валідні, інакше ті, що вже опубліковані. */
    private fun tagsInEffect(loaded: Result<JsonNode>): JsonNode? =
        loaded.getOrNull()?.takeIf { validator.validate(LaunchDocumentKind.CATALOG_TAGS, it).isEmpty() }
            ?: published(LaunchDocumentKind.CATALOG_TAGS)?.content

    private fun publish(
        kind: LaunchDocumentKind,
        content: JsonNode,
    ) {
        val canonical = canonicalize(content)
        val etag = "\"" + sha256Hex(objectMapper.writeValueAsBytes(canonical)).take(ETAG_HEX_LENGTH) + "\""
        published.compute(kind) { _, current -> if (current?.etag == etag) current else PublishedDocument(kind, canonical, etag) }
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
        val log = LoggerFactory.getLogger(LaunchDocumentPublisher::class.java)
    }
}
