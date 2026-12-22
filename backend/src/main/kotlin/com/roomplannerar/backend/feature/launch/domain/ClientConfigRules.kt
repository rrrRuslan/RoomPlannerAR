package com.roomplannerar.backend.feature.launch.domain

import com.fasterxml.jackson.databind.JsonNode

/**
 * Правила імпорту `ClientConfig`: для кожного з трьох клієнтів (ADR-009) версії `MAJOR.MINOR.PATCH` до 32 символів
 * і `storeUrl` до 2048 символів з дозволеним початком. Записи клієнтів необовʼязкові; порожній `clients` валідний.
 * `flutterAndroid` не має сторінки в магазині, тому `storeUrl` для нього не задається.
 */
internal class ClientConfigRules(
    private val checks: FieldChecks,
) {
    fun validate(document: JsonNode) {
        val clients = checks.obj(document.get("clients"), "$") ?: return
        CLIENTS.forEach { (name, storeAllowed) ->
            val policy = clients.get(name)
            if (isPresent(policy)) {
                checks.obj(policy, "$.clients.$name")?.let { validatePolicy(it, "$.clients.$name", storeAllowed) }
            }
        }
    }

    private fun validatePolicy(
        policy: JsonNode,
        path: String,
        storeAllowed: Boolean,
    ) {
        listOf("minVersion", "recommendedVersion").forEach { field ->
            val value = policy.get(field)
            if (isPresent(value) && !isValidVersion(value)) {
                checks.violations.add("$path.$field", "must be a valid version up to $MAX_VERSION_LENGTH characters")
            }
        }
        val store = policy.get("storeUrl")
        if (isPresent(store) && !(storeAllowed && isValidStoreUrl(store))) {
            checks.violations.add(
                "$path.storeUrl",
                "must be an allowed store link up to $MAX_STORE_URL_LENGTH characters (not for flutterAndroid)",
            )
        }
    }

    private fun isValidVersion(node: JsonNode?): Boolean {
        val value = node?.takeIf { it.isTextual }?.asText()
        return value != null && value.length <= MAX_VERSION_LENGTH && VERSION.matches(value)
    }

    private fun isValidStoreUrl(node: JsonNode?): Boolean {
        val value = node?.takeIf { it.isTextual }?.asText()
        return value != null && value.length <= MAX_STORE_URL_LENGTH && STORE_PREFIXES.any { value.startsWith(it) }
    }

    private companion object {
        const val MAX_VERSION_LENGTH = 32
        const val MAX_STORE_URL_LENGTH = 2048

        /** Ім'я запису клієнта -> чи може мати `storeUrl`. */
        val CLIENTS = mapOf("androidNative" to true, "flutterIos" to true, "flutterAndroid" to false)
        val STORE_PREFIXES =
            listOf(
                "https://play.google.com/store/apps/details?",
                "market://details?",
                "https://apps.apple.com/",
                "itms-apps://apps.apple.com/",
            )

        /** `MAJOR[.MINOR[.PATCH]]`, суфікс після `-` чи `+` ігнорується (контракт, `Version`). */
        val VERSION = Regex("^\\d{1,9}(\\.\\d{1,9}){0,2}([-+][0-9A-Za-z.+-]*)?$")
    }
}
