package com.roomplannerar.backend.feature.launch.domain

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import java.util.UUID

/** Дані з інших документів знімка, потрібні для перехресних перевірок. */
data class ReferenceData(
    val tagIds: Set<UUID> = emptySet(),
)

/**
 * Перевірка правил імпорту (`contracts/openapi.yaml`: «Правила імпорту», `info`) і ліміту розміру 4 MiB.
 * Повертає порожній список, якщо документ можна публікувати. Повідомлення містять шляхи й правила, без значень.
 */
class LaunchDocumentValidator(
    publicBaseUrl: String?,
    private val objectMapper: ObjectMapper,
) {
    private val assetUrls = AssetUrlRule(publicBaseUrl)

    fun validate(
        kind: LaunchDocumentKind,
        document: JsonNode,
        references: ReferenceData = ReferenceData(),
    ): List<String> {
        val violations = Violations()
        if (objectMapper.writeValueAsBytes(document).size > MAX_DOCUMENT_BYTES) {
            violations.add("$", "document exceeds $MAX_DOCUMENT_BYTES bytes")
        } else {
            val checks = FieldChecks(violations, assetUrls)
            when (kind) {
                LaunchDocumentKind.CLIENT_CONFIG -> ClientConfigRules(checks).validate(document)
                LaunchDocumentKind.CATALOG_MENU -> CatalogMenuRules(checks).validate(document)
                LaunchDocumentKind.CATALOG_TAGS -> CatalogTagsRules(checks).validate(document)
                LaunchDocumentKind.CATALOG_MODELS -> CatalogModelsRules(checks).validate(document, references.tagIds)
                LaunchDocumentKind.GUIDE -> GuideRules(checks).validate(document)
            }
        }
        return violations.toList()
    }

    companion object {
        /** `x-max-body-bytes` у контракті: 4 MiB без стиснення. */
        const val MAX_DOCUMENT_BYTES = 4_194_304
    }
}
