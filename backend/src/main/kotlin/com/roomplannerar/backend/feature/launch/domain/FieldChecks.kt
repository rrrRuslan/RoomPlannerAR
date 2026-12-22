package com.roomplannerar.backend.feature.launch.domain

import com.fasterxml.jackson.databind.JsonNode
import java.net.URI
import java.util.UUID

/** Список порушень правил імпорту. Містить лише шляхи й назви правил, без значень з документа. */
class Violations {
    private val items = ArrayList<String>()

    fun add(
        path: String,
        rule: String,
    ) {
        if (items.size < MAX_REPORTED) items += "$path: $rule"
    }

    val isEmpty: Boolean get() = items.isEmpty()

    fun toList(): List<String> = items.toList()

    private companion object {
        const val MAX_REPORTED = 50
    }
}

/**
 * Хост, на який мають вказувати URL файлів: налаштований публічний HTTPS-хост API (`HttpsUrl` у контракті).
 * Порожня база означає, що жоден URL не приймається.
 */
class AssetUrlRule(
    publicBaseUrl: String?,
) {
    private val authority: String? =
        publicBaseUrl
            ?.takeIf { it.isNotBlank() }
            ?.let { runCatching { URI(it.trim()) }.getOrNull() }
            ?.takeIf {
                it.scheme == "https" &&
                    it.rawAuthority != null &&
                    it.rawPath
                        .orEmpty()
                        .trim('/')
                        .isEmpty()
            }?.rawAuthority
            ?.lowercase()

    fun isValid(value: String): Boolean {
        val uri = runCatching { URI(value) }.getOrNull()
        return authority != null &&
            value.length <= MAX_URL_LENGTH &&
            value.all { it.code in ASCII_PRINTABLE } &&
            uri != null &&
            uri.scheme == "https" &&
            uri.rawAuthority?.lowercase() == authority &&
            uri.rawUserInfo == null &&
            uri.rawQuery == null &&
            uri.rawFragment == null &&
            ASSET_PATH.matches(uri.rawPath.orEmpty())
    }

    private companion object {
        const val MAX_URL_LENGTH = 512
        val ASCII_PRINTABLE = 0x21..0x7E
        val ASSET_PATH = Regex("^/api/v1/assets/[0-9A-Fa-f]{8}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{12}$")
    }
}

/** Поле задане й не `null` (для `null` значення необовʼязкове поле вважається відсутнім). */
fun isPresent(value: JsonNode?): Boolean = value != null && !value.isNull

/** Перевірки типів і меж полів JSON-документа (рівень 1 і 2 валідації з `info` контракту). */
class FieldChecks(
    val violations: Violations,
    private val assetUrls: AssetUrlRule,
) {
    fun obj(
        node: JsonNode?,
        path: String,
    ): JsonNode? {
        val ok = node != null && node.isObject
        if (!ok) violations.add(path, "must be an object")
        return node.takeIf { ok }
    }

    /** Обовʼязковий масив обʼєктів не довший за [max]; елементи не-обʼєкти — порушення. */
    fun objectArray(
        parent: JsonNode,
        field: String,
        path: String,
        max: Int,
    ): List<JsonNode> {
        val node = parent.get(field)
        val items = if (node != null && node.isArray) node.toList() else emptyList()
        when {
            node == null || !node.isArray -> violations.add("$path.$field", "must be an array")
            items.size > max -> violations.add("$path.$field", "at most $max items")
        }
        return items.filterIndexed {
            index,
            item,
            ->
            item.isObject.also { if (!it) violations.add("$path.$field[$index]", "must be an object") }
        }
    }

    fun id(
        node: JsonNode,
        path: String,
        seen: MutableSet<UUID>,
    ): UUID? {
        val id = uuid(node, "id", path, required = true)
        if (id != null && !seen.add(id)) violations.add("$path.id", "must be unique")
        return id
    }

    fun uuid(
        node: JsonNode,
        field: String,
        path: String,
        required: Boolean,
    ): UUID? {
        val value = node.get(field)
        val parsed = if (value != null && value.isTextual) parseUuid(value.asText()) else null
        if (parsed == null && (required || isPresent(value))) violations.add("$path.$field", "must be a UUID")
        return parsed
    }

    fun uuidList(
        node: JsonNode,
        field: String,
        path: String,
        max: Int,
    ): List<UUID> {
        val value = node.get(field)
        if (!isPresent(value)) return emptyList()
        val items = if (value!!.isArray) value.toList() else null
        val parsed = items?.mapNotNull { if (it.isTextual) parseUuid(it.asText()) else null }.orEmpty()
        when {
            items == null || parsed.size != items.size -> violations.add("$path.$field", "must be an array of UUIDs")
            items.size > max -> violations.add("$path.$field", "at most $max items")
            parsed.toSet().size != parsed.size -> violations.add("$path.$field", "must not contain duplicates")
        }
        return parsed
    }

    fun text(
        node: JsonNode,
        field: String,
        path: String,
        lengths: IntRange,
        required: Boolean = true,
    ): String? {
        val value = node.get(field)
        val text = if (value != null && value.isTextual) value.asText() else null
        val length = text?.let { it.codePointCount(0, it.length) }
        val missing = text == null && (required || isPresent(value))
        if (missing || (length != null && length !in lengths)) {
            violations.add("$path.$field", "must be a string of ${lengths.first}-${lengths.last} characters")
        }
        return text
    }

    fun url(
        node: JsonNode,
        field: String,
        path: String,
        required: Boolean,
    ) {
        val value = node.get(field)
        val valid = value != null && value.isTextual && assetUrls.isValid(value.asText())
        if (!valid && (required || isPresent(value))) violations.add("$path.$field", "must be an https asset URL of the configured host")
    }

    fun boolean(
        node: JsonNode,
        field: String,
        path: String,
    ): Boolean? {
        val value = node.get(field)
        if (isPresent(value) && !value!!.isBoolean) violations.add("$path.$field", "must be a boolean")
        return value?.takeIf { it.isBoolean }?.asBoolean()
    }

    fun integer(
        node: JsonNode,
        field: String,
        path: String,
        range: LongRange,
    ): Long? {
        val value = node.get(field)
        val number = if (value != null && value.isIntegralNumber && value.canConvertToLong()) value.asLong() else null
        if (number == null || number !in range) violations.add("$path.$field", "must be an integer in ${range.first}..${range.last}")
        return number
    }

    private fun parseUuid(value: String): UUID? =
        value.takeIf { UUID_FORMAT.matches(it) }?.let { runCatching { UUID.fromString(it) }.getOrNull() }

    private companion object {
        val UUID_FORMAT = Regex("^[0-9A-Fa-f]{8}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{12}$")
    }
}
