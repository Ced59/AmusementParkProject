package apf.mobile.infrastructure.visit

import apf.mobile.infrastructure.pack.local.LocalPackSqliteConnection

/** In-memory fake of the session database connection for common tests.
 * It implements only the exact SQL surface of [SqliteVisitSessionStore],
 * including the partial-unique-index rule (one open session), the
 * UNIQUE(session_id, gesture_id) journal rule and the v2 -> v3 copy of
 * ride rows into the journal as `ride` entries, so the double-start,
 * gesture dedup, migration and kill/recovery behaviour is proven without
 * a real SQLite engine; the real engines are covered by CI on Android/iOS. */
internal class FakeVisitSqliteConnection : LocalPackSqliteConnection {
    override val readOnly: Boolean = false
    var userVersion = 0
    var applicationId = 0

    /** IMP-032 fault injection: the value `PRAGMA quick_check(1)`
     * reports — anything but "ok" simulates a damaged database image. */
    var quickCheckResult = "ok"

    /** IMP-032 fault injection: when set, [execute] throws BEFORE
     * applying any statement the predicate accepts — a disk-full or
     * I/O failure at exactly that write. Inside a store transaction the
     * throw rolls the whole transaction back (see [transaction]), so a
     * test proves no partial write survives. */
    var executeFailure: ((String) -> Boolean)? = null
    val rows = mutableListOf<MutableList<String?>>()
    val rideRows = mutableListOf<MutableList<String?>>()
    val journalRows = mutableListOf<MutableList<String?>>()
    private var inTransaction = false

    override fun execute(sql: String, args: List<Any?>) {
        if (executeFailure?.invoke(sql) == true) throw IllegalStateException("fake_write_failure")
        when {
            sql.startsWith("PRAGMA application_id =") ->
                applicationId = sql.substringAfter('=').trim().toInt()
            sql.startsWith("PRAGMA user_version =") ->
                userVersion = sql.substringAfter('=').trim().toInt()
            sql.startsWith("CREATE TABLE") || sql.startsWith("CREATE UNIQUE INDEX") ||
                sql.startsWith("CREATE INDEX") -> Unit
            sql.startsWith("INSERT INTO visit_session") -> {
                check(rows.none { it[3] != "finished" }) { "visit_single_open" }
                check(rows.none { it[0] == args[0] }) { "visit_pk" }
                rows += args.map { it?.toString() }.toMutableList()
            }
            sql.startsWith("UPDATE visit_session") -> {
                val row = rows.first { it[0] == args[4] }
                row[3] = args[0]?.toString()
                row[7] = args[1]?.toString()
                row[8] = args[2]?.toString()
                row[9] = args[3]?.toString()
            }
            sql.startsWith("INSERT INTO visit_ride") -> {
                check(rideRows.none { it[0] == args[0] }) { "visit_ride_pk" }
                check(rideRows.none { it[1] == args[1] && it[5] == args[5] }) { "visit_ride_gesture" }
                rideRows += args.map { it?.toString() }.toMutableList()
            }
            sql.startsWith("DELETE FROM visit_ride") -> {
                check(rideRows.removeAll { it[0] == args[0] }) { "visit_ride_missing" }
            }
            // v2 -> v3 migration copy: every ride row becomes a journal
            // entry of kind `ride`, columns reordered (kind inserted).
            sql.startsWith("INSERT INTO visit_journal") && sql.contains("SELECT") -> {
                rideRows.forEach { ride ->
                    journalRows += mutableListOf(
                        ride[0], ride[1], ride[2], ride[3], "ride", ride[4], ride[5])
                }
            }
            sql.startsWith("INSERT INTO visit_journal") -> {
                check(journalRows.none { it[0] == args[0] }) { "visit_entry_pk" }
                check(journalRows.none { it[1] == args[1] && it[6] == args[6] }) { "visit_entry_gesture" }
                journalRows += args.map { it?.toString() }.toMutableList()
            }
            sql.startsWith("DELETE FROM visit_journal") -> {
                check(journalRows.removeAll { it[0] == args[0] }) { "visit_entry_missing" }
            }
            sql.startsWith("UPDATE visit_journal") -> {
                val row = journalRows.first { it[0] == args[1] }
                row[5] = args[0]?.toString()
            }
            else -> error("fake_sql:$sql")
        }
    }

    override fun query(sql: String, args: List<String>, maximumRows: Int): List<List<String?>> = when {
        sql == "PRAGMA user_version" -> listOf(listOf(userVersion.toString()))
        sql == "PRAGMA application_id" -> listOf(listOf(applicationId.toString()))
        sql == "PRAGMA quick_check(1)" -> listOf(listOf(quickCheckResult))
        sql.startsWith("SELECT name FROM sqlite_master") -> emptyList()
        sql.contains("FROM visit_journal") && sql.contains("SELECT COUNT(*)") ->
            listOf(listOf(journalRows.count { it[1] == args[0] }.toString()))
        sql.contains("FROM visit_journal") && sql.contains("gesture_id=?") ->
            journalRows.filter { it[1] == args[0] && it[6] == args[1] }.map { it.toList() }
        sql.contains("FROM visit_journal") && sql.contains("WHERE id=?") ->
            journalRows.filter { it[0] == args[0] }.map { it.toList() }
        sql.contains("FROM visit_journal") && sql.contains("ORDER BY rowid") ->
            // ORDER BY rowid: plain insertion order; the store sorts
            // on the parsed instant itself, never on the stored TEXT.
            journalRows.filter { it[1] == args[0] }.map { it.toList() }
        sql.contains("FROM visit_journal") ->
            // Any other journal listing sorts the TEXT column
            // lexicographically, stable for equal instants.
            journalRows.filter { it[1] == args[0] }
                .sortedBy { it[5] }.map { it.toList() }
        sql.contains("FROM visit_ride") && sql.contains("SELECT COUNT(*)") ->
            listOf(listOf(rideRows.count { it[1] == args[0] }.toString()))
        sql.contains("FROM visit_ride") && sql.contains("gesture_id=?") ->
            rideRows.filter { it[1] == args[0] && it[5] == args[1] }.map { it.toList() }
        sql.contains("FROM visit_ride") && sql.contains("WHERE id=?") ->
            rideRows.filter { it[0] == args[0] }.map { it.toList() }
        sql.contains("FROM visit_ride") ->
            rideRows.filter { it[1] == args[0] }.map { it.toList() }
        sql.contains("SELECT COUNT(*)") -> listOf(listOf(rows.size.toString()))
        sql.contains("WHERE id=?") -> rows.filter { it[0] == args[0] }.map { it.toList() }
        sql.contains("state <> 'finished'") -> rows.filter { it[3] != "finished" }.map { it.toList() }
        // IMP-031 carnet listing: insertion order, the store sorts on
        // the parsed finish instant itself.
        sql.contains("state = 'finished'") -> rows.filter { it[3] == "finished" }.map { it.toList() }
        else -> error("fake_sql:$sql")
    }

    override fun transaction(block: () -> Unit) {
        check(!inTransaction) { "sqlite_transaction" }
        inTransaction = true
        val snapshot = rows.map { it.toMutableList() }
        val rideSnapshot = rideRows.map { it.toMutableList() }
        val journalSnapshot = journalRows.map { it.toMutableList() }
        val versionSnapshot = userVersion
        val appIdSnapshot = applicationId
        try {
            block()
        } catch (failure: Throwable) {
            rows.clear()
            rows += snapshot
            rideRows.clear()
            rideRows += rideSnapshot
            journalRows.clear()
            journalRows += journalSnapshot
            userVersion = versionSnapshot
            applicationId = appIdSnapshot
            throw failure
        } finally {
            inTransaction = false
        }
    }

    override fun close() = Unit
}
