package apf.mobile.infrastructure.visit

import apf.mobile.infrastructure.pack.local.LocalPackSqliteConnection

/** In-memory fake of the session database connection for common tests.
 * It implements only the exact SQL surface of [SqliteVisitSessionStore],
 * including the partial-unique-index rule (one open session) and the
 * UNIQUE(session_id, gesture_id) ride rule, so the double-start, gesture
 * dedup and kill/recovery behaviour is proven without a real SQLite
 * engine; the real engines are covered by CI on Android/iOS. */
internal class FakeVisitSqliteConnection : LocalPackSqliteConnection {
    override val readOnly: Boolean = false
    var userVersion = 0
    var applicationId = 0
    val rows = mutableListOf<MutableList<String?>>()
    val rideRows = mutableListOf<MutableList<String?>>()
    private var inTransaction = false

    override fun execute(sql: String, args: List<Any?>) {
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
            else -> error("fake_sql:$sql")
        }
    }

    override fun query(sql: String, args: List<String>, maximumRows: Int): List<List<String?>> = when {
        sql == "PRAGMA user_version" -> listOf(listOf(userVersion.toString()))
        sql == "PRAGMA application_id" -> listOf(listOf(applicationId.toString()))
        sql == "PRAGMA quick_check(1)" -> listOf(listOf("ok"))
        sql.startsWith("SELECT name FROM sqlite_master") -> emptyList()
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
        else -> error("fake_sql:$sql")
    }

    override fun transaction(block: () -> Unit) {
        check(!inTransaction) { "sqlite_transaction" }
        inTransaction = true
        val snapshot = rows.map { it.toMutableList() }
        val rideSnapshot = rideRows.map { it.toMutableList() }
        val versionSnapshot = userVersion
        val appIdSnapshot = applicationId
        try {
            block()
        } catch (failure: Throwable) {
            rows.clear()
            rows += snapshot
            rideRows.clear()
            rideRows += rideSnapshot
            userVersion = versionSnapshot
            applicationId = appIdSnapshot
            throw failure
        } finally {
            inTransaction = false
        }
    }

    override fun close() = Unit
}
