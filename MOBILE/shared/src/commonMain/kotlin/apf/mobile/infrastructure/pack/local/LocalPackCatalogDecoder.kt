package apf.mobile.infrastructure.pack.local

import apf.mobile.infrastructure.contract.pack.PackPublicCatalogGate
import apf.mobile.infrastructure.contract.pack.PackStrictJson
import kotlinx.serialization.json.*

/**
 * Closed v1 pilot record projection. Call ONLY after authenticating the manifest and verifying
 * compressed chunk hashes and bounded expansion. This parser alone does not establish trust.
 * No disk, network or platform dependency. An unsupported role must never become readiness.
 */
internal object LocalPackCatalogDecoder {
    private const val roleBytes = 256 * 1024
    private val idPattern = Regex("[A-Za-z0-9][A-Za-z0-9_-]{0,95}")
    private val categories = setOf("Attraction", "Restaurant", "Hotel", "Animal", "Show", "Shop", "Service", "Transport", "Other")
    private val types = setOf(
        "Attraction", "RollerCoaster", "WaterRide", "FlatRide", "DarkRide", "FamilyRide", "ThrillRide",
        "TransportRide", "WalkThrough", "Playground", "InteractiveExperience", "ObservationRide",
        "AnimalExhibit", "Restaurant", "Snack", "Hotel", "Show", "Shop", "Game", "MeetAndGreet", "Service",
        "Toilets", "FirstAid", "Information", "Locker", "Parking", "Transport", "Station", "Other", "Cinema", "DropTower",
    )
    private val itemKinds = setOf("position", "entrance", "exit", "fastPassEntrance", "reducedMobilityEntrance")

    fun decode(parkId: String, catalog: ByteArray, zones: ByteArray, items: ByteArray, points: ByteArray): LocalPackCatalog {
        require(idPattern.matches(parkId)) { "catalog_scope" }
        PackPublicCatalogGate.validate(catalog, parkId)
        val name = name(record(PackStrictJson.parse(catalog, 4096), setOf("parkId", "isVisible", "name")), "name")
        val zoneRecords = array(zones, 256).map {
            val row = record(it, setOf("id", "name", "sortOrder"))
            LocalPackZone(id(row, "id"), name(row, "name"), number(row, "sortOrder", Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong()).toInt())
        }
        val zoneIds = zoneRecords.map { it.id }.toSet()
        require(zoneIds.size == zoneRecords.size) { "duplicate_zone" }
        val itemRecords = array(items, 1000).map {
            val row = record(it, setOf("id", "name", "zoneId", "category", "type"))
            val zoneId = if (row.getValue("zoneId") == JsonNull) null else id(row, "zoneId")
            val category = string(row, "category")
            val type = string(row, "type")
            require(zoneId == null || zoneId in zoneIds) { "item_zone" }
            require(category in categories && type in types) { "item_enum" }
            LocalPackItem(id(row, "id"), name(row, "name"), zoneId, category, type)
        }
        val itemIds = itemRecords.map { it.id }.toSet()
        require(itemIds.size == itemRecords.size) { "duplicate_item" }
        val pointRecords = array(points, 5257).map {
            val row = record(it, setOf("entityKind", "entityId", "kind", "latitudeE6", "longitudeE6"))
            val entity = string(row, "entityKind")
            val entityId = id(row, "entityId")
            val kind = string(row, "kind")
            require(when (entity) {
                "park" -> entityId == parkId && kind == "position"
                "zone" -> entityId in zoneIds && kind == "position"
                "item" -> entityId in itemIds && kind in itemKinds
                else -> false
            }) { "point_reference" }
            LocalPackPoint(entity, entityId, kind,
                number(row, "latitudeE6", -90_000_000L..90_000_000L),
                number(row, "longitudeE6", -180_000_000L..180_000_000L))
        }
        require(pointRecords.map { Triple(it.entityKind, it.entityId, it.kind) }.toSet().size == pointRecords.size) { "duplicate_point" }
        return LocalPackCatalog(parkId, name, zoneRecords, itemRecords, pointRecords)
    }

    private fun array(bytes: ByteArray, max: Int): JsonArray {
        val value = PackStrictJson.parse(bytes, roleBytes)
        require(value is JsonArray && value.size <= max) { "record_count" }
        return value
    }

    private fun record(value: JsonElement, keys: Set<String>): JsonObject {
        require(value is JsonObject && value.keys == keys) { "record_fields" }
        return value
    }

    private fun string(row: JsonObject, key: String): String {
        val value = row.getValue(key)
        require(value is JsonPrimitive && value.isString) { "record_string" }
        return value.content
    }

    private fun id(row: JsonObject, key: String): String =
        string(row, key).also { require(idPattern.matches(it)) { "record_id" } }

    private fun name(row: JsonObject, key: String): String =
        string(row, key).also { require(it.isNotBlank() && it.length <= 500 && '\u0000' !in it) { "record_name" } }

    private fun number(row: JsonObject, key: String, range: LongRange): Long {
        val value = row.getValue(key)
        require(value is JsonPrimitive && !value.isString) { "record_integer" }
        val n = value.longOrNull
        require(n != null && n in range) { "record_integer" }
        return n
    }
}
