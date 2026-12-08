package apf.mobile.infrastructure.contract.pack

import kotlinx.serialization.json.*
import kotlin.time.Instant

/** Only the closed, generated schema subset; never load a schema from an untrusted pack. */
internal object PackSchemaValidator {
    private val supported = setOf(
        "\$schema", "\$id", "title", "type", "additionalProperties", "properties", "required",
        "const", "enum", "minLength", "maxLength", "pattern", "format", "minimum", "maximum",
        "items", "minItems", "maxItems", "uniqueItems", "anyOf",
    )
    private val integer = Regex("-?(0|[1-9][0-9]*)")
    private val utc = Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}Z")

    private val manifest by lazy { Json.parseToJsonElement(PackSchemas.manifest).jsonObject }
    private val envelope by lazy { Json.parseToJsonElement(PackSchemas.envelope).jsonObject }
    private val catalog by lazy { Json.parseToJsonElement(PackSchemas.catalog).jsonObject }
    fun catalog(value: JsonElement) = validate(value, catalog)
    fun manifest(value: JsonElement) = validate(value, manifest)
    fun envelope(value: JsonElement) = validate(value, envelope)

    fun instant(value: String): Instant {
        require(utc.matches(value) && !value.startsWith("0000")) { "date" }
        return Instant.parse(value)
    }

    private fun validate(value: JsonElement, schema: JsonObject) {
        require(schema.keys.all { it in supported }) { "schema_keyword" }
        schema["anyOf"]?.let { choices ->
            require(choices.jsonArray.any { choice ->
                try { validate(value, choice.jsonObject); true }
                catch (_: IllegalArgumentException) { false }
            }) { "union" }
            return
        }
        schema["const"]?.let { require(value == it) { "const" } }
        schema["enum"]?.let { require(value in it.jsonArray) { "enum" } }
        when (schema["type"]?.jsonPrimitive?.content) {
            "object" -> {
                require(value is JsonObject && schema.getValue("additionalProperties").jsonPrimitive.boolean == false) { "object" }
                val properties = schema.getValue("properties").jsonObject
                val required = schema.getValue("required").jsonArray.map { it.jsonPrimitive.content }.toSet()
                require(value.keys == required && required == properties.keys) { "members" }
                properties.forEach { (name, child) -> validate(value.getValue(name), child.jsonObject) }
            }
            "array" -> {
                require(value is JsonArray && value.size in schema.getValue("minItems").jsonPrimitive.int..
                    schema.getValue("maxItems").jsonPrimitive.int) { "array" }
                value.forEach { validate(it, schema.getValue("items").jsonObject) }
                if (schema["uniqueItems"]?.jsonPrimitive?.boolean == true)
                    require(value.toSet().size == value.size) { "unique" }
            }
            "integer" -> {
                require(value is JsonPrimitive && !value.isString && integer.matches(value.content)) { "integer" }
                val number = value.longOrNull ?: throw IllegalArgumentException("integer")
                require(number in schema.getValue("minimum").jsonPrimitive.long..
                    schema.getValue("maximum").jsonPrimitive.long) { "integer_range" }
            }
            "boolean" -> require(value is JsonPrimitive && !value.isString && value.booleanOrNull != null) { "boolean" }
            "null" -> require(value == JsonNull) { "null" }
            "string" -> {
                require(value is JsonPrimitive && value.isString) { "string" }
                val text = value.content
                val count = codePoints(text)
                require(count >= (schema["minLength"]?.jsonPrimitive?.int ?: 0) &&
                    count <= (schema["maxLength"]?.jsonPrimitive?.int ?: 180000)) { "string_length" }
                schema["pattern"]?.let { require(Regex(it.jsonPrimitive.content).matches(text)) { "pattern" } }
            }
            null -> Unit // schema contains a constant or enum
            else -> throw IllegalArgumentException("schema_type")
        }
        schema["format"]?.let {
            require(it.jsonPrimitive.content == "date-time") { "schema_format" }
            instant(value.jsonPrimitive.content)
        }
    }

    private fun codePoints(text: String): Int {
        var i = 0
        var count = 0
        while (i < text.length) {
            val c = text[i++]
            if (c in '\uD800'..'\uDBFF') {
                require(i < text.length && text[i++] in '\uDC00'..'\uDFFF') { "unicode" }
            } else require(c !in '\uDC00'..'\uDFFF') { "unicode" }
            count++
        }
        return count
    }
}
