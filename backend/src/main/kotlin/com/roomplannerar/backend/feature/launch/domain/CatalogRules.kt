package com.roomplannerar.backend.feature.launch.domain

import com.fasterxml.jackson.databind.JsonNode
import java.util.UUID

/** Правила імпорту `CatalogMenu`: кімнати й категорії (ліміти 100 і 500, імена 1–100 символів). */
internal class CatalogMenuRules(
    private val checks: FieldChecks,
) {
    fun validate(document: JsonNode) {
        val root = checks.obj(document, "$") ?: return
        val rooms = checks.objectArray(root, "rooms", "$", MAX_ROOMS)
        val categories = checks.objectArray(root, "categories", "$", MAX_CATEGORIES)
        val categoryIds = HashSet<UUID>()
        categories.forEachIndexed { i, category ->
            val path = "$.categories[$i]"
            checks.id(category, path, categoryIds)
            checks.text(category, "name", path, NAME_LENGTH)
            checks.url(category, "posterUrl", path, required = false)
            checks.boolean(category, "active", path)
        }
        val roomIds = HashSet<UUID>()
        rooms.forEachIndexed { i, room ->
            val path = "$.rooms[$i]"
            checks.id(room, path, roomIds)
            checks.text(room, "name", path, NAME_LENGTH)
            checks.url(room, "posterUrl", path, required = false)
            checks.url(room, "iconUrl", path, required = false)
            checks.boolean(room, "active", path)
            checks.uuid(room, "tagId", path, required = false)
            val refs = checks.uuidList(room, "categoryIds", path, MAX_ROOM_CATEGORIES)
            if (refs.any { it !in categoryIds }) checks.violations.add("$path.categoryIds", "must reference existing categories")
        }
    }

    private companion object {
        const val MAX_ROOMS = 100
        const val MAX_CATEGORIES = 500
        const val MAX_ROOM_CATEGORIES = 50
        val NAME_LENGTH = 1..100
    }
}

/** Правила імпорту `CatalogTags`: типи тегів (до 50) і теги (до 1000), імена 1–50 символів. */
internal class CatalogTagsRules(
    private val checks: FieldChecks,
) {
    fun validate(document: JsonNode) {
        val root = checks.obj(document, "$") ?: return
        val types = checks.objectArray(root, "tagTypes", "$", MAX_TYPES)
        val tags = checks.objectArray(root, "tags", "$", MAX_TAGS)
        val typeIds = HashSet<UUID>()
        types.forEachIndexed { i, type ->
            val path = "$.tagTypes[$i]"
            checks.id(type, path, typeIds)
            checks.text(type, "name", path, NAME_LENGTH)
            checks.boolean(type, "isRoom", path)
        }
        val tagIds = HashSet<UUID>()
        tags.forEachIndexed { i, tag ->
            val path = "$.tags[$i]"
            checks.id(tag, path, tagIds)
            checks.text(tag, "name", path, NAME_LENGTH)
            checks.uuid(tag, "typeId", path, required = false)
            checks.url(tag, "iconUrl", path, required = false)
        }
    }

    companion object {
        private const val MAX_TYPES = 50
        private const val MAX_TAGS = 1000
        private val NAME_LENGTH = 1..50

        /** Ідентифікатори тегів документа (для перевірки `CatalogModel.tagIds`); невалідні елементи пропускаються. */
        fun tagIds(document: JsonNode?): Set<UUID> =
            document
                ?.get("tags")
                ?.takeIf { it.isArray }
                ?.mapNotNull { node ->
                    node.get("id")?.takeIf { it.isTextual }?.let { runCatching { UUID.fromString(it.asText()) }.getOrNull() }
                }?.toSet()
                .orEmpty()
    }
}
