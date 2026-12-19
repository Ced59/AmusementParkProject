package apf.mobile.infrastructure.pack.local

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.NativeSQLiteDriver

/** Uses the OS SQLite library via the version-pinned AndroidX KMP native adapter.
 * One connection, serialized by caller; app-private local file only. */
internal class IosLocalPackSqliteConnection private constructor(
    private val connection: SQLiteConnection,
    override val readOnly: Boolean,
) : LocalPackSqliteConnection {
    private var inTransaction = false

    override fun execute(sql: String, args: List<Any?>) {
        check(!readOnly) { "sqlite_read_only" }
        connection.prepare(sql).use { statement ->
            bind(statement, args)
            check(!statement.step()) { "sqlite_unexpected_rows" }
        }
    }

    override fun query(sql: String, args: List<String>, maximumRows: Int): List<List<String?>> {
        require(maximumRows in 1..5257)
        return connection.prepare(sql).use { statement ->
            bind(statement, args)
            buildList {
                while (statement.step()) {
                    require(size < maximumRows) { "sqlite_row_limit" }
                    add(List(statement.getColumnCount()) { index ->
                        if (statement.isNull(index)) null else statement.getText(index)
                    })
                }
            }
        }
    }

    override fun transaction(block: () -> Unit) {
        check(!readOnly && !inTransaction) { "sqlite_transaction" }
        execute("BEGIN IMMEDIATE")
        inTransaction = true
        try {
            block()
            execute("COMMIT")
        } catch (failure: Throwable) {
            try { execute("ROLLBACK") } catch (_: Throwable) { /* caller discards staging DB */ }
            throw failure
        } finally {
            inTransaction = false
        }
    }

    override fun close() = connection.close()

    private fun bind(statement: SQLiteStatement, args: List<Any?>) {
        args.forEachIndexed { index, value ->
            when (value) {
                null -> statement.bindNull(index + 1)
                is String -> statement.bindText(index + 1, value)
                is Int -> statement.bindLong(index + 1, value.toLong())
                is Long -> statement.bindLong(index + 1, value)
                else -> error("sqlite_bind_type")
            }
        }
    }

    companion object {
        /** File must already exist; do not allow SQLite to create a missing read target.
         * The writer separately verifies that the allocated staging DB is empty. */
        /** Existing visit-session database only (IMP-027); the composition
         * allocates the empty file first. Same no-CREATE flags as [open]. */
        fun openVisitSessions(path: String): IosLocalPackSqliteConnection = open(path, readOnly = false)

        fun open(path: String, readOnly: Boolean): IosLocalPackSqliteConnection {
            // sqlite3_open_v2 flags: READONLY=1, READWRITE=2; no CREATE or URI flag.
            val connection = NativeSQLiteDriver().open(path, if (readOnly) 1 else 2)
            return IosLocalPackSqliteConnection(connection, readOnly)
        }
    }
}
