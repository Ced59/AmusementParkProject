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
internal class AndroidOfflinePackStore(context: Context) :
    SQLiteOpenHelper(context.applicationContext, "imp006-demo.db", null, 1), DemoPackStore {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE active_pack (id INTEGER PRIMARY KEY CHECK(id = 1), payload BLOB NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        error("Unsupported demo database migration: $oldVersion to $newVersion")
    }

    override fun replace(bytes: ByteArray) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val values = ContentValues().apply {
                put("id", 1)
                put("payload", bytes)
            }
            check(db.insertWithOnConflict("active_pack", null, values, SQLiteDatabase.CONFLICT_REPLACE) != -1L)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    override fun read(): ByteArray? =
        readableDatabase.query("active_pack", arrayOf("payload"), "id = 1", null, null, null, null)
            .use { cursor -> if (cursor.moveToFirst()) cursor.getBlob(0) else null }
}
