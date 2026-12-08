package apf.mobile.infrastructure.contract.pack

import kotlinx.serialization.json.*

/** Minimal v1 public park record after chunk integrity verification. The importer is not
 * connected yet. Never use a record's visibility claim as the server authorization gate.
 */
internal object PackPublicCatalogGate {
    fun validate(bytes: ByteArray, expectedParkId: String) {
        val root = PackStrictJson.parse(bytes, 4096)
        PackSchemaValidator.catalog(root)
        val record = root.jsonObject
        require(record.getValue("parkId").jsonPrimitive.content == expectedParkId) { "catalog_scope" }
        require(record.getValue("name").jsonPrimitive.content.isNotBlank()) { "catalog_name" }
    }
}
