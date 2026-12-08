package apf.mobile.infrastructure.pack.local

import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.*
import kotlin.test.*

@OptIn(ExperimentalForeignApi::class)
class IosLocalPackSqliteConnectionTest {
    private fun withFile(block: (String) -> Unit) {
        val path = NSTemporaryDirectory() + "apf-catalog-" + NSUUID().UUIDString + ".db"
        val files = NSFileManager.defaultManager
        check(files.createFileAtPath(path, contents = null, attributes = null))
        try { block(path) } finally {
            listOf(path, path + "-journal", path + "-wal", path + "-shm").forEach {
                files.removeItemAtPath(it, error = null)
            }
        }
    }

    @Test fun transactionalWriteThenReadOnlyIndexedQueries() = withFile { path ->
        val pack = LocalPackDatabaseFixture.prepared()
        val writer = IosLocalPackSqliteConnection.open(path, false)
        val identity = try { LocalPackCatalogWriter.write(writer, pack) } finally { writer.close() }
        val connection = IosLocalPackSqliteConnection.open(path, true)
        try {
            val reader = LocalPackCatalogReader(connection, identity)
            assertEquals("Parc fictif", reader.parkName())
            assertEquals("z1", reader.zones().single().id)
            assertEquals(25, reader.items("Attraction", "z1", 25, 100).size)
            assertEquals("ride-0100", reader.items("Attraction", "z1", 25, 100).first().id)
            assertEquals("Attraction 0899", reader.item("ride-0899")?.name)
            assertNull(reader.item("missing"))
            assertTrue(reader.items("Other").isEmpty())
            assertFailsWith<IllegalArgumentException> { reader.items(limit = 101) }
            assertFailsWith<IllegalArgumentException> { LocalPackCatalogReader(connection, identity.copy(locale = "en")) }
            assertFails { connection.execute("DELETE FROM item") }
            val plan = connection.query("EXPLAIN QUERY PLAN SELECT id,name FROM item WHERE zone_id=? AND category=? ORDER BY name COLLATE BINARY,id LIMIT ?", listOf("z1","Attraction","25"), 10)
            assertTrue(plan.flatten().any { it?.contains("item_zone_category_name") == true })
        } finally { connection.close() }
    }

    @Test fun failedImportRollsBackSchemaAndRows() = withFile { path ->
        val connection = IosLocalPackSqliteConnection.open(path, false)
        try {
            val interrupted = object : LocalPackSqliteConnection by connection {
                override fun execute(sql: String, args: List<Any?>) {
                    if (sql.startsWith("INSERT INTO item VALUES")) error("synthetic interruption")
                    connection.execute(sql, args)
                }
            }
            assertFailsWith<IllegalStateException> {
                LocalPackCatalogWriter.write(interrupted, LocalPackDatabaseFixture.prepared())
            }
            assertEquals(listOf(listOf("0")), connection.query("PRAGMA user_version", maximumRows = 1))
            assertTrue(connection.query("SELECT name FROM sqlite_master LIMIT 1", maximumRows = 1).isEmpty())
        } finally { connection.close() }
    }
}
