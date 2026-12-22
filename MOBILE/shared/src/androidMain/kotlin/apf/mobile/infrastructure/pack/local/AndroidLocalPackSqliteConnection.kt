package apf.mobile.infrastructure.pack.local

import android.database.sqlite.SQLiteDatabase
import java.io.File

/**
 * OS SQLite, isolated from account/journal databases. Only accept an app-owned file
 * already allocated by the staging/reader lifecycle. Never open downloaded DB bytes.
 */
internal class AndroidLocalPackSqliteConnection private constructor(
    private val database: SQLiteDatabase,
) : LocalPackSqliteConnection {
    override val readOnly: Boolean get() = database.isReadOnly

    override fun execute(sql: String, args: List<Any?>) {
        check(!readOnly) { "sqlite_read_only" }
        if (sql == "PRAGMA foreign_keys = ON") {
            require(args.isEmpty())
            database.setForeignKeyConstraintsEnabled(true)
        } else if (args.isEmpty()) {
            database.execSQL(sql)
        } else {
            database.execSQL(sql, args.toTypedArray())
        }
    }

    override fun query(sql: String, args: List<String>, maximumRows: Int): List<List<String?>> {
        require(maximumRows in 1..5257)
        return database.rawQuery(sql, args.toTypedArray()).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    require(size < maximumRows) { "sqlite_row_limit" }
                    add(List(cursor.columnCount) { index -> if (cursor.isNull(index)) null else cursor.getString(index) })
                }
            }
        }
    }

    override fun transaction(block: () -> Unit) {
        check(!readOnly && !database.inTransaction()) { "sqlite_transaction" }
        database.beginTransaction()
        try {
            block()
            database.setTransactionSuccessful()
        } finally {
            database.endTransaction()
        }
    }

    override fun close() = database.close()

    companion object {
        /** App-private allocated path, not a path or URI originating in the pack. */
        /** Existing registry only, never creates a missing DB and never accepts a pack path. */
        fun openRegistry(file: File): AndroidLocalPackSqliteConnection {
            require(file.isFile && file.name == "registry.db") { "registry_file" }
            val flags = SQLiteDatabase.NO_LOCALIZED_COLLATORS or SQLiteDatabase.OPEN_READWRITE
            return AndroidLocalPackSqliteConnection(SQLiteDatabase.openDatabase(file.absolutePath, null, flags))
        }

        /** Existing visit-session database only (IMP-027); the composition
         * allocates the empty file first, this never accepts a pack path. */
        fun openVisitSessions(file: File): AndroidLocalPackSqliteConnection {
            require(file.isFile && file.name == "apf-visit-sessions.db") { "visit_file" }
            val flags = SQLiteDatabase.NO_LOCALIZED_COLLATORS or SQLiteDatabase.OPEN_READWRITE
            return AndroidLocalPackSqliteConnection(SQLiteDatabase.openDatabase(file.absolutePath, null, flags))
        }

        fun open(file: File, readOnly: Boolean): AndroidLocalPackSqliteConnection {
            require(file.isFile && (readOnly || file.length() == 0L)) { "sqlite_file" }
            val flags = SQLiteDatabase.NO_LOCALIZED_COLLATORS or
                if (readOnly) SQLiteDatabase.OPEN_READONLY else SQLiteDatabase.OPEN_READWRITE
            return AndroidLocalPackSqliteConnection(SQLiteDatabase.openDatabase(file.absolutePath, null, flags))
        }
    }
}
