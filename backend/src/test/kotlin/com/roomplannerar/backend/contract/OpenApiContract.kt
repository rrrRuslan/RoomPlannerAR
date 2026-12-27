package com.roomplannerar.backend.contract

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.node.ObjectNode
import com.fasterxml.jackson.dataformat.yaml.YAMLMapper
import com.networknt.schema.InputFormat
import com.networknt.schema.JsonSchema
import com.networknt.schema.JsonSchemaFactory
import com.networknt.schema.SchemaValidatorsConfig
import com.networknt.schema.SpecVersion
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import java.io.File

/**
 * Перевірка HTTP-відповіді за `contracts/openapi.yaml`: статус описаний для операції, обовʼязкові заголовки є і
 * відповідають своїм схемам, `Content-Type` дозволений, тіло відповідає схемі (JSON Schema 2020-12, діалект OpenAPI 3.1),
 * а для відповідей без `content` (304) тіла немає.
 */
class OpenApiContract(
    file: File = File("../contracts/openapi.yaml").canonicalFile,
) {
    private val json = ObjectMapper()
    private val root: JsonNode = YAMLMapper().readTree(file)
    private val factory = JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V202012)
    private val config = SchemaValidatorsConfig.builder().formatAssertionsEnabled(true).build()

    fun assertResponse(
        path: String,
        method: String,
        status: Int,
        headers: HttpHeaders,
        body: String?,
    ) {
        val operation = root["paths"][path]?.get(method.lowercase()) ?: error("$method $path is not in openapi.yaml")
        val spec =
            operation["responses"][status.toString()]?.let(::resolve)
                ?: error("Status $status is not documented for $method $path")
        assertHeaders(spec, headers)
        assertBody(spec, headers, body)
    }

    /** Для відповідей, яких операція не описує (405, 406): тіло має відповідати схемі `Problem` з `components`. */
    fun assertProblem(
        status: Int,
        headers: HttpHeaders,
        body: String?,
    ) {
        check(headers.contentType?.isCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON) == true) { "Content-Type is not problem+json" }
        check(headers.getFirst("X-Content-Type-Options") == "nosniff") { "X-Content-Type-Options must be nosniff" }
        validate(json.readTree(body), schemaOf(mapOf("\$ref" to "#/components/schemas/Problem")))
        check(json.readTree(body)["status"].asInt() == status) { "Problem.status differs from the HTTP status" }
    }

    /** Значення з розділу `examples` схем (`value`) мають відповідати схемі: захищає від розходження прикладів і схем. */
    fun assertValid(
        schemaName: String,
        instance: JsonNode,
    ) = validate(instance, schemaOf(mapOf("\$ref" to "#/components/schemas/$schemaName")))

    private fun assertHeaders(
        spec: JsonNode,
        actual: HttpHeaders,
    ) {
        val declared = spec["headers"] ?: return
        declared.properties().forEach { (name, rawHeader) ->
            val header = resolve(rawHeader)
            val value = actual.getFirst(name)
            if (header["required"]?.asBoolean() == true) check(value != null) { "Required header $name is missing" }
            val schema = header["schema"]
            if (value != null && schema != null) validate(typed(value, schema), schemaOf(schema), "header $name")
        }
    }

    private fun assertBody(
        spec: JsonNode,
        headers: HttpHeaders,
        body: String?,
    ) {
        val content = spec["content"]
        if (content == null) {
            check(body.isNullOrEmpty()) { "Response without content in the contract has a body" }
            return
        }
        val type = headers.contentType ?: error("Response has no Content-Type")
        val media =
            content.fieldNames().asSequence().firstOrNull { MediaType.parseMediaType(it).isCompatibleWith(type) }
                ?: error("Content-Type $type is not documented; documented: ${content.fieldNames().asSequence().toList()}")
        val schema = content[media]["schema"] ?: return
        // Бінарне тіло файлу JSON Schema не перевіряє; байти звіряють самі тести.
        if (type.subtype.endsWith("json")) {
            validate(json.readTree(body), schemaOf(schema))
        } else {
            check(!body.isNullOrEmpty()) { "Binary response has no body" }
        }
    }

    private fun typed(
        value: String,
        schema: JsonNode,
    ): JsonNode =
        if (schema["type"]?.asText() == "integer") json.nodeFactory.numberNode(value.toLong()) else json.nodeFactory.textNode(value)

    /** Схема як кореневий документ із `components` поруч, щоб `$ref: '#/components/...'` розвʼязувалися. */
    private fun schemaOf(schema: Any): JsonSchema {
        val node: ObjectNode = json.valueToTree<JsonNode>(schema).deepCopy<ObjectNode>()
        node.set<JsonNode>("components", root["components"])
        return factory.getSchema(json.writeValueAsString(node), InputFormat.JSON, config)
    }

    private fun validate(
        instance: JsonNode,
        schema: JsonSchema,
        what: String = "body",
    ) {
        val errors = schema.validate(instance)
        check(errors.isEmpty()) { "Invalid $what: ${errors.joinToString("; ") { it.message }}" }
    }

    private fun resolve(node: JsonNode): JsonNode {
        val ref = node["\$ref"]?.asText() ?: return node
        require(ref.startsWith("#/")) { "Only local refs are supported: $ref" }
        return resolve(root.at(ref.removePrefix("#")).takeIf { !it.isMissingNode } ?: error("Unresolved $ref"))
    }
}
