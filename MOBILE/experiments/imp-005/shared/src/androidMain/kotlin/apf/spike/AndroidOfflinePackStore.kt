package apf.spike

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.security.MessageDigest

internal object AndroidPackDigest : PackDigest {
    override fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 0xff) }
}

/** App-private, disposable spike database, unrelated to future user visit data. */
internal class AndroidOfflinePackStore(context: Context, databaseName: String = "imp006-demo.db") :
    SQLiteOpenHelper(context.applicationContext, databaseName, null, 1), DemoPackStore {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE active_pack (id INTEGER PRIMARY KEY CHECK(id = 1), payload BLOB NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        error("Unsupported demo database migration: $oldVersion to $newVersion")
    }

    override fun replace(bytes: ByteArray) = replaceTransaction(bytes, interrupt = false)

    /** Spike-only fault injection: write different bytes, then force SQLite to roll back. */
    fun simulateInterruptedReplacement(): Boolean {
        val before = read() ?: return false
        try {
            replaceTransaction(byteArrayOf(0, 1, 2), interrupt = true)
            return false
        } catch (_: SimulatedInterruption) {
            return read()?.contentEquals(before) == true
        }
    }

    private class SimulatedInterruption : RuntimeException()

    private fun replaceTransaction(bytes: ByteArray, interrupt: Boolean) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val values = ContentValues().apply {
                put("id", 1)
                put("payload", bytes)
            }
            check(db.insertWithOnConflict("active_pack", null, values, SQLiteDatabase.CONFLICT_REPLACE) != -1L)
            if (interrupt) throw SimulatedInterruption()
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    override fun read(): ByteArray? =
        readableDatabase.query("active_pack", arrayOf("payload"), "id = 1", null, null, null, null)
            .use { cursor -> if (cursor.moveToFirst()) cursor.getBlob(0) else null }
}
