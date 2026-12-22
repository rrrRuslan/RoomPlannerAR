package com.roomplannerar.backend.feature.launch.domain

import com.fasterxml.jackson.databind.JsonNode
import java.util.UUID

/**
 * Правила імпорту `CatalogModels` (`CatalogModel`, `Placement`, `Dimensions`, `ModelFile` у контракті).
 * Порожній масив `models` валідний. Для публікації модель має `name`, `version`, `categoryId`, `placement.surface`,
 * габарити й щонайменше один повний файл (iOS `usdz` або Android `glb`).
 */
internal class CatalogModelsRules(
    private val checks: FieldChecks,
) {
    fun validate(
        document: JsonNode,
        knownTagIds: Set<UUID>,
    ) {
        val root = checks.obj(document, "$") ?: return
        val seen = HashSet<UUID>()
        checks.objectArray(root, "models", "$", MAX_MODELS).forEachIndexed { i, model ->
            val path = "$.models[$i]"
            checks.id(model, path, seen)
            checks.text(model, "name", path, NAME_LENGTH)
            checks.url(model, "previewUrl", path, required = false)
            checks.integer(model, "version", path, VERSION_RANGE)
            checks.uuid(model, "categoryId", path, required = true)
            val tags = checks.uuidList(model, "tagIds", path, MAX_TAGS_PER_MODEL)
            if (tags.any { it !in knownTagIds }) checks.violations.add("$path.tagIds", "must reference existing tags")
            validatePlacement(model, path)
            validateDimensions(model, path)
            validateFiles(model, path)
        }
    }

    private fun validatePlacement(
        model: JsonNode,
        path: String,
    ) {
        val placement = checks.obj(model.get("placement"), "$path.placement") ?: return
        val surface = placement.get("surface")?.takeIf { it.isTextual }?.asText()
        val known = surface in SURFACES
        if (!known) checks.violations.add("$path.placement.surface", "must be one of ${SURFACES.joinToString()}")
        val flags = listOf("canHoldItems", "canBePlacedOnItem").mapNotNull { checks.boolean(placement, it, "$path.placement") }
        if (flags.any { it } && surface != "floor") {
            checks.violations.add("$path.placement", "canHoldItems and canBePlacedOnItem are allowed only for floor")
        }
    }

    private fun validateDimensions(
        model: JsonNode,
        path: String,
    ) {
        val dimensions = checks.obj(model.get("dimensions"), "$path.dimensions") ?: return
        listOf("width", "height", "depth").forEach { axis ->
            val value = dimensions.get(axis)
            val valid = value != null && value.isNumber && value.asDouble() > 0.0 && value.asDouble() <= MAX_DIMENSION_METERS
            if (!valid) checks.violations.add("$path.dimensions.$axis", "must be a number greater than 0 and at most $MAX_DIMENSION_METERS")
        }
    }

    private fun validateFiles(
        model: JsonNode,
        path: String,
    ) {
        val files = checks.obj(model.get("files"), "$path.files") ?: return
        val platforms = FORMATS.filter { (platform, _) -> isPresent(files.get(platform)) }
        if (platforms.isEmpty()) checks.violations.add("$path.files", "must contain a file for at least one platform")
        platforms.forEach { (platform, format) ->
            val filePath = "$path.files.$platform"
            checks.obj(files.get(platform), filePath)?.let { file ->
                checks.url(file, "url", filePath, required = true)
                val declared = file.get("format")
                if (declared == null || !declared.isTextual || declared.asText() != format) {
                    checks.violations.add("$filePath.format", "must be $format")
                }
                checks.integer(file, "sizeBytes", filePath, SIZE_RANGE)
                val sha = file.get("sha256")
                if (sha == null || !sha.isTextual || !SHA256.matches(sha.asText())) {
                    checks.violations.add("$filePath.sha256", "must be 64 lowercase hex characters")
                }
            }
        }
    }

    companion object {
        private const val MAX_MODELS = 1000
        private const val MAX_TAGS_PER_MODEL = 20
        private const val MAX_DIMENSION_METERS = 20.0
        private val NAME_LENGTH = 1..100
        private val VERSION_RANGE = 1L..2_147_483_647L
        private val SIZE_RANGE = 1L..209_715_200L
        private val SURFACES = listOf("floor", "wall", "ceiling")

        /** Платформа -> формат файлу (контракт, `ModelFile`). */
        private val FORMATS = mapOf("ios" to "usdz", "android" to "glb")
        private val SHA256 = Regex("^[0-9a-f]{64}$")

        /** Ідентифікатори тегів, на які посилаються моделі опублікованого (отже, валідного) документа. */
        fun usedTagIds(document: JsonNode?): Set<UUID> =
            document
                ?.get("models")
                ?.flatMap { model -> model.get("tagIds")?.toList().orEmpty() }
                ?.map { UUID.fromString(it.asText()) }
                ?.toSet()
                .orEmpty()
    }
}
