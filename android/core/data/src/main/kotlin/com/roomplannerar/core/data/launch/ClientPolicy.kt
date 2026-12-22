package com.roomplannerar.core.data.launch

import com.roomplannerar.core.network.launch.LaunchPart
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** The `androidNative` record of `clientConfig`; invalid version values are ignored one by one. */
data class ClientPolicy(
    val minVersion: AppVersion?,
    val recommendedVersion: AppVersion?,
    val storeUrl: String?,
) {
    companion object {
        /** Null when the part is unreadable or has no record for this client (the version check is skipped). */
        @Suppress("ReturnCount")
        fun fromClientConfig(body: ByteArray): ClientPolicy? {
            if (!LaunchDocumentValidator.isValid(LaunchPart.ClientConfig, body)) return null
            val record =
                try {
                    val root = Json.parseToJsonElement(body.decodeToString()) as? JsonObject
                    (root?.get("clients") as? JsonObject)?.get("androidNative") as? JsonObject
                } catch (
                    @Suppress("TooGenericExceptionCaught", "SwallowedException") failure: Exception,
                ) {
                    null
                } ?: return null

            fun text(name: String) = (record[name] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
            return ClientPolicy(
                minVersion = AppVersion.parse(text("minVersion")),
                recommendedVersion = AppVersion.parse(text("recommendedVersion")),
                storeUrl = text("storeUrl"),
            )
        }
    }
}
