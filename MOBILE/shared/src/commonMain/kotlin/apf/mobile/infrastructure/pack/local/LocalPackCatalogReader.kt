package apf.mobile.infrastructure.pack.local

/**
 * Read-only data adapter. Not a serving/authorization layer: caller MUST hold a
 * valid reader lease, current trusted rights/time and registry identity (IMP-019).
 * The DB identity is compared on construction; no fallback to another locale.
 */
internal class LocalPackCatalogReader(
    private val db: LocalPackSqliteConnection,
    expected: LocalPackIdentity,
) {
    init {
        expected.validate()
        require(db.readOnly) { "catalog_not_read_only" }
        require(db.query("PRAGMA application_id", maximumRows = 1) == listOf(listOf("1095779907")) &&
            db.query("PRAGMA user_version", maximumRows = 1) == listOf(listOf("1"))) { "catalog_schema" }
        require(db.query("SELECT park_id,revision_id,revision_sequence,locale,tier,manifest_sha256,catalog_expires_utc FROM pack_identity WHERE singleton=1",
            maximumRows = 1) == listOf(listOf(expected.parkId, expected.revisionId, expected.revisionSequence.toString(),
                expected.locale, expected.tier, expected.payloadSha256, expected.expiresUtc))) { "catalog_identity" }
    }

    fun parkName(): String = requireNotNull(db.query("SELECT name FROM park WHERE singleton=1", maximumRows = 1).single().single())

    fun zones(): List<LocalPackZone> =
        db.query("SELECT id,name,sort_order FROM zone ORDER BY sort_order,id LIMIT 257", maximumRows = 256).map {
            LocalPackZone(requireNotNull(it[0]), requireNotNull(it[1]), requireNotNull(it[2]).toInt())
        }

    fun items(category: String? = null, zoneId: String? = null, limit: Int = 50, offset: Int = 0): List<LocalPackItem> {
        require(limit in 1..100 && offset in 0..1000) { "catalog_page" }
        require(category == null || category.length in 1..64)
        require(zoneId == null || Regex("[A-Za-z0-9][A-Za-z0-9_-]{0,95}").matches(zoneId))
        val where = when {
            category != null && zoneId != null -> " WHERE zone_id=? AND category=?"
            category != null -> " WHERE category=?"
            zoneId != null -> " WHERE zone_id=?"
            else -> ""
        }
        val args = listOfNotNull(zoneId, category) + listOf(limit.toString(), offset.toString())
        return db.query("SELECT id,name,zone_id,category,type FROM item" + where +
            " ORDER BY name COLLATE BINARY,id LIMIT ? OFFSET ?", args, limit).map {
            LocalPackItem(requireNotNull(it[0]), requireNotNull(it[1]), it[2], requireNotNull(it[3]), requireNotNull(it[4]))
        }
    }

    fun item(id: String): LocalPackItem? {
        require(Regex("[A-Za-z0-9][A-Za-z0-9_-]{0,95}").matches(id))
        return db.query("SELECT id,name,zone_id,category,type FROM item WHERE id=?", listOf(id), 1).singleOrNull()?.let {
            LocalPackItem(requireNotNull(it[0]), requireNotNull(it[1]), it[2], requireNotNull(it[3]), requireNotNull(it[4]))
        }
    }

    fun close() = db.close()
}
