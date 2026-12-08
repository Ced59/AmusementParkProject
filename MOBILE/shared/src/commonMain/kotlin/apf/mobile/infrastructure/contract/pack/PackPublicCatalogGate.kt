package apf.mobile.infrastructure.contract.pack

import kotlinx.serialization.json.*

/** Minimal v1 public park record, after chunk integrity verification. The importer is not
 * connected yet. Never use a record's own visibility claim as the server authorization gate.
 */
internal object PackPublicCatalogGate {
    fun validate(bytes: ByteArray, expectedParkId: String) {
        val record = PackStrictJson.parse(bytes, 4096)
        require(record is JsonObject && record.keys == setOf("parkId", "isVisible", "name")) { "catalog_members" }
        val id = record["parkId"] as? JsonPrimitive ?: throw IllegalArgumentException("catalog_id")
        val name = record["name"] as? JsonPrimitive ?: throw IllegalArgumentException("catalog_name")
        require(id.isString && id.content == expectedParkId &&
            Regex("[A-Za-z0-9][A-Za-z0-9_-]{0,95}").matches(id.content)) { "catalog_scope" }
        require(record["isVisible"] == JsonPrimitive(true)) { "catalog_visibility" }
        require(name.isString && name.content.isNotBlank()) { "catalog_name" }
        // Count Unicode scalar values consistently with the JSON Schema.
        var count = 0
        var i = 0
        while (i < name.content.length) {
            val c = name.content[i++]
            if (c in '\uD800'..'\uDBFF') {
                require(i < name.content.length && name.content[i++] in '\uDC00'..'\uDFFF') { "unicode" }
            } else require(c !in '\uDC00'..'\uDFFF') { "unicode" }
            count++
        }
        require(count <= 500) { "catalog_name" }
    }
}
