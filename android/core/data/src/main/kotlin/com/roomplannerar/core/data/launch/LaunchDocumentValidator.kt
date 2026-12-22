package com.roomplannerar.core.data.launch

import com.roomplannerar.core.network.launch.LaunchPart
import com.roomplannerar.core.network.launch.MAX_BODY_BYTES
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction

/**
 * Structure check of a launch document (design.md, section 4, steps 1 and 2). The same code checks network and cache
 * bodies. Element rules ("Правила імпорту") are not checked here: they hide single items at display time.
 */
object LaunchDocumentValidator {
    private val json = Json

    @Suppress("ReturnCount")
    fun isValid(
        part: LaunchPart,
        body: ByteArray,
    ): Boolean {
        if (body.size > MAX_BODY_BYTES) return false
        val root =
            try {
                val text =
                    Charsets.UTF_8
                        .newDecoder()
                        .onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT)
                        .decode(ByteBuffer.wrap(body))
                        .toString()
                if (!StrictJson.isWellFormed(text)) return false
                json.parseToJsonElement(text)
            } catch (
                @Suppress("TooGenericExceptionCaught", "SwallowedException") failure: Exception,
            ) {
                return false // not UTF-8, not JSON, parser failure (also nesting depth)
            }
        return root is JsonObject && schemas.getValue(part).matches(root)
    }

    private val uuid = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")

    private sealed interface Type {
        /** `null` is accepted only when the field is optional; the caller handles it. */
        fun accepts(value: JsonElement): Boolean
    }

    private data object Text : Type {
        override fun accepts(value: JsonElement) = value is JsonPrimitive && value.isString
    }

    private data object Flag : Type {
        override fun accepts(value: JsonElement) =
            value is JsonPrimitive && !value.isString && (value.content == "true" || value.content == "false")
    }

    private data object Whole : Type {
        override fun accepts(value: JsonElement) =
            value is JsonPrimitive && !value.isString && value.content.toLongOrNull() != null
    }

    private data object Real : Type {
        override fun accepts(value: JsonElement) =
            value is JsonPrimitive && !value.isString && value.content.toDoubleOrNull() != null
    }

    private data object Uuid : Type {
        override fun accepts(value: JsonElement) =
            value is JsonPrimitive && value.isString && uuid.matches(value.content)
    }

    private class ListOf(
        private val item: Type,
    ) : Type {
        // A null element inside an array is not a valid value of the item type.
        override fun accepts(value: JsonElement) = value is JsonArray && value.all { item.accepts(it) }
    }

    /** Object with known fields. [identified] objects must have a UUID `id`. Unknown fields are ignored. */
    private class Shape(
        private val fields: Map<String, Type>,
        private val identified: Boolean = false,
    ) : Type {
        @Suppress("ReturnCount")
        override fun accepts(value: JsonElement): Boolean {
            if (value !is JsonObject) return false
            if (identified && value["id"]?.let { Uuid.accepts(it) } != true) return false
            return fields.all { (name, type) ->
                val field = value[name]
                field == null || field is JsonNull || type.accepts(field)
            }
        }
    }

    private class Document(
        private val required: Map<String, Type>,
    ) {
        fun matches(root: JsonObject): Boolean =
            required.all { (name, type) ->
                val field = root[name]
                field != null && field !is JsonNull && type.accepts(field)
            }
    }

    private fun item(vararg fields: Pair<String, Type>) = ListOf(Shape(mapOf(*fields), identified = true))

    private val policy = Shape(mapOf("minVersion" to Text, "recommendedVersion" to Text, "storeUrl" to Text))
    private val fileShape = Shape(mapOf("url" to Text, "format" to Text, "sizeBytes" to Whole, "sha256" to Text))

    private val schemas: Map<LaunchPart, Document> =
        mapOf(
            LaunchPart.ClientConfig to
                Document(
                    mapOf(
                        "clients" to
                            Shape(mapOf("androidNative" to policy, "flutterIos" to policy, "flutterAndroid" to policy)),
                    ),
                ),
            LaunchPart.Menu to
                Document(
                    mapOf(
                        "rooms" to
                            item(
                                "name" to Text,
                                "posterUrl" to Text,
                                "iconUrl" to Text,
                                "active" to Flag,
                                "tagId" to Uuid,
                                "categoryIds" to ListOf(Uuid),
                            ),
                        "categories" to item("name" to Text, "posterUrl" to Text, "active" to Flag),
                    ),
                ),
            LaunchPart.Tags to
                Document(
                    mapOf(
                        "tagTypes" to item("name" to Text, "isRoom" to Flag),
                        "tags" to item("name" to Text, "typeId" to Uuid, "iconUrl" to Text),
                    ),
                ),
            LaunchPart.Models to
                Document(
                    mapOf(
                        "models" to
                            item(
                                "name" to Text,
                                "previewUrl" to Text,
                                "version" to Whole,
                                "categoryId" to Uuid,
                                "tagIds" to ListOf(Uuid),
                                "placement" to
                                    Shape(
                                        mapOf(
                                            "surface" to Text,
                                            "canHoldItems" to Flag,
                                            "canBePlacedOnItem" to Flag,
                                        ),
                                    ),
                                "dimensions" to Shape(mapOf("width" to Real, "height" to Real, "depth" to Real)),
                                "files" to Shape(mapOf("ios" to fileShape, "android" to fileShape)),
                            ),
                    ),
                ),
            LaunchPart.Guide to
                Document(
                    mapOf(
                        "topics" to
                            item(
                                "section" to Text,
                                "position" to Whole,
                                "title" to Text,
                                "iconUrl" to Text,
                                "videoUrl" to Text,
                                "platforms" to ListOf(Text),
                            ),
                    ),
                ),
        )
}
