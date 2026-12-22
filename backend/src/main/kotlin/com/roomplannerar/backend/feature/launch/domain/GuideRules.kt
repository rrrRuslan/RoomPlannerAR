package com.roomplannerar.backend.feature.launch.domain

import com.fasterxml.jackson.databind.JsonNode
import java.util.UUID

/**
 * Правила імпорту `GuideContent`: до 200 тем; `title` 1–120, `section` `designs` або `scans`, `position` 0–10000,
 * `videoUrl` за правилами `HttpsUrl`, `platforms` — 1–2 різні значення з `ios`, `android` (необовʼязково).
 */
internal class GuideRules(
    private val checks: FieldChecks,
) {
    fun validate(document: JsonNode) {
        val root = checks.obj(document, "$") ?: return
        val seen = HashSet<UUID>()
        checks.objectArray(root, "topics", "$", MAX_TOPICS).forEachIndexed { i, topic ->
            val path = "$.topics[$i]"
            checks.id(topic, path, seen)
            checks.text(topic, "title", path, TITLE_LENGTH)
            val section = topic.get("section")
            if (section == null || !section.isTextual || section.asText() !in SECTIONS) {
                checks.violations.add("$path.section", "must be one of ${SECTIONS.joinToString()}")
            }
            checks.integer(topic, "position", path, POSITION_RANGE)
            checks.url(topic, "iconUrl", path, required = false)
            checks.url(topic, "videoUrl", path, required = true)
            validatePlatforms(topic, path)
        }
    }

    private fun validatePlatforms(
        topic: JsonNode,
        path: String,
    ) {
        val node = topic.get("platforms")
        if (node == null || node.isNull) return
        val values = if (node.isArray) node.map { if (it.isTextual) it.asText() else null } else null
        val valid =
            values != null && values.size in 1..PLATFORMS.size && values.all { it in PLATFORMS } && values.toSet().size == values.size
        if (!valid) checks.violations.add("$path.platforms", "must be 1-2 distinct values from ${PLATFORMS.joinToString()}")
    }

    private companion object {
        const val MAX_TOPICS = 200
        val TITLE_LENGTH = 1..120
        val POSITION_RANGE = 0L..10_000L
        val SECTIONS = listOf("designs", "scans")
        val PLATFORMS = listOf("ios", "android")
    }
}
