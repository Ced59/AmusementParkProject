package apf.mobile.infrastructure.pack.local

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LocalPackCatalogIntegrityTest {
    private val identity = LocalPackIdentity("fixture-park", "r1", 1, "fr", "essential",
        "a".repeat(64), "2027-01-01T00:00:00Z")
    private val catalog = LocalPackCatalog(identity.parkId, "Park",
        listOf(LocalPackZone("z1", "Zone", 1)),
        listOf(LocalPackItem("i1", "Ride", "z1", "Attraction", "RollerCoaster")),
        listOf(LocalPackPoint("park", identity.parkId, "position", 12, 34),
            LocalPackPoint("zone", "z1", "position", 56, 78),
            LocalPackPoint("item", "i1", "entrance", 90, 12)))

    private fun matches(changed: String? = null, replacement: List<List<String?>> = emptyList()): Boolean {
        val db = object : LocalPackSqliteConnection {
            override val readOnly = true
            override fun execute(sql: String, args: List<Any?>) = error("read only")
            override fun transaction(block: () -> Unit) = error("read only")
            override fun close() = Unit
            override fun query(sql: String, args: List<String>, maximumRows: Int): List<List<String?>> {
                val rows = when {
                    sql == "PRAGMA application_id" -> listOf(listOf("1095779907"))
                    sql == "PRAGMA user_version" -> listOf(listOf("1"))
                    sql.contains("FROM pack_identity") -> listOf(listOf(identity.parkId, identity.revisionId,
                        "1", identity.locale, identity.tier, identity.payloadSha256, identity.expiresUtc))
                    sql.contains("FROM park_point") -> listOf(listOf("12", "34"))
                    sql.contains("FROM zone_point") -> listOf(listOf("z1", "56", "78"))
                    sql.contains("FROM item_point") -> listOf(listOf("i1", "entrance", "90", "12"))
                    sql.contains("FROM park ") -> listOf(listOf("Park"))
                    sql.contains("FROM zone ") -> listOf(listOf("z1", "Zone", "1"))
                    sql.contains("FROM item ") -> listOf(listOf("i1", "Ride", "z1", "Attraction", "RollerCoaster"))
                    else -> error("unexpected SQL")
                }
                return if (changed != null && sql.contains("FROM $changed ")) replacement else rows
            }
        }
        return LocalPackCatalogReader(db, identity).matchesSignedCatalog(catalog)
    }

    @Test fun allSignedRecordsMustMatchIncludingEveryPointTable() {
        assertTrue(matches())
        assertFalse(matches("park_point", listOf(listOf("0", "34"))))
        assertFalse(matches("zone_point", listOf(listOf("z1", "56", "0"))))
        assertFalse(matches("item_point", listOf(listOf("i1", "entrance", "0", "12"))))
        assertFalse(matches("item_point", emptyList()))
        assertFalse(matches("item_point", listOf(listOf("i1", "entrance", "90", "12"),
            listOf("i1", "exit", "90", "12"))))
        assertFalse(matches("item", listOf(listOf("i1", "Changed", "z1", "Attraction", "RollerCoaster"))))
    }
}
