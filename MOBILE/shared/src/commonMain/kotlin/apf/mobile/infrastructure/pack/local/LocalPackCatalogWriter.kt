package apf.mobile.infrastructure.pack.local

/** Builds a NEW staging database only. Caller owns the private directory and cleanup on failure.
 * Neither this writer nor a successful transaction may publish an active revision. */
internal object LocalPackCatalogWriter {
    fun write(db: LocalPackSqliteConnection, pack: PreparedLocalPack): LocalPackIdentity {
        require(!db.readOnly) { "staging_read_only" }
        val identity = LocalPackIdentity.from(pack)
        identity.validate()
        val data = pack.catalog
        require(data.parkId == identity.parkId && data.zones.size <= 256 &&
            data.items.size <= 1000 && data.points.size <= 5257) { "staging_scope" }
        require(db.query("PRAGMA user_version", maximumRows = 1) == listOf(listOf("0")) &&
            db.query("SELECT name FROM sqlite_master LIMIT 1", maximumRows = 1).isEmpty()) { "staging_not_empty" }
        db.execute("PRAGMA foreign_keys = ON")
        require(db.query("PRAGMA foreign_keys", maximumRows = 1) == listOf(listOf("1"))) { "foreign_keys" }
        db.transaction {
            LocalCatalogSql.statements.filterNot { it == "PRAGMA foreign_keys = ON" }.forEach { db.execute(it) }
            db.execute("INSERT INTO pack_identity VALUES (1,?,?,?,?,?,?,?)", listOf(identity.parkId,
                identity.revisionId, identity.revisionSequence, identity.locale, identity.tier,
                identity.payloadSha256, identity.expiresUtc))
            db.execute("INSERT INTO park VALUES (1,?)", listOf(data.name))
            data.zones.forEach { db.execute("INSERT INTO zone VALUES (?,?,?)", listOf(it.id, it.name, it.sortOrder)) }
            data.items.forEach { db.execute("INSERT INTO item VALUES (?,?,?,?,?)", listOf(it.id, it.name, it.zoneId, it.category, it.type)) }
            data.points.forEach { point ->
                when (point.entityKind) {
                    "park" -> db.execute("INSERT INTO park_point VALUES (1,?,?)", listOf(point.latitudeE6, point.longitudeE6))
                    "zone" -> db.execute("INSERT INTO zone_point VALUES (?,?,?)", listOf(point.entityId, point.latitudeE6, point.longitudeE6))
                    "item" -> db.execute("INSERT INTO item_point VALUES (?,?,?,?)", listOf(point.entityId, point.kind, point.latitudeE6, point.longitudeE6))
                    else -> error("staging_point")
                }
            }
            require(db.query("PRAGMA foreign_key_check", maximumRows = 1).isEmpty() &&
                db.query("PRAGMA integrity_check(1)", maximumRows = 1) == listOf(listOf("ok"))) { "staging_integrity" }
        }
        return identity
    }
}
