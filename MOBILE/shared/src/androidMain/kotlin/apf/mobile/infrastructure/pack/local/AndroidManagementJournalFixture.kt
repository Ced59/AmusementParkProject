package apf.mobile.infrastructure.pack.local

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.security.MessageDigest

/** Anonymous fixture only, outside the two catalogue revision slots. Never opens
 * a real journal, account or outbox; no recursive cleanup and no telemetry. */
internal class AndroidManagementJournalFixture(context: Context) {
    private val directory = File(context.noBackupFilesDir, "imp020-private-fixture-only")
    private val file = File(directory, "sentinel.db")

    init {
        require(context.packageName in setOf("fun.amusementparks.dev", "fun.amusementparks.dev.debug"))
        check(directory.isDirectory || directory.mkdir())
        if (!file.exists()) {
            check(file.createNewFile())
            val db = SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READWRITE)
            try {
                db.beginTransaction()
                try {
                    db.execSQL("CREATE TABLE journal_ref (id TEXT PRIMARY KEY, park_id TEXT, item_id TEXT)")
                    db.execSQL("CREATE TABLE outbox (id TEXT PRIMARY KEY, payload TEXT)")
                    db.execSQL("INSERT INTO journal_ref VALUES ('j1','fixture-park','ride-1')")
                    db.execSQL("INSERT INTO outbox VALUES ('event-1','pending')")
                    db.setTransactionSuccessful()
                } finally { db.endTransaction() }
            } finally { db.close() }
        }
        check(file.isFile && file.length() in 1L..2_097_152L)
        val db = SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        try {
            db.rawQuery("SELECT id,park_id,item_id FROM journal_ref", null).use {
                check(it.moveToFirst() && it.getString(0) == "j1" && it.getString(1) == "fixture-park" &&
                    it.getString(2) == "ride-1" && !it.moveToNext())
            }
            db.rawQuery("SELECT id,payload FROM outbox", null).use {
                check(it.moveToFirst() && it.getString(0) == "event-1" && it.getString(1) == "pending" && !it.moveToNext())
            }
        } finally { db.close() }
    }

    fun digest(): ByteArray {
        require(file.isFile && file.length() in 1L..2_097_152L)
        require(listOf("-wal", "-shm", "-journal").none { File(file.path + it).exists() })
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { stream ->
            val buffer = ByteArray(8192)
            var total = 0L
            while (true) {
                val n = stream.read(buffer)
                if (n < 0) break
                require(n > 0)
                total += n
                require(total <= 2_097_152L)
                digest.update(buffer, 0, n)
            }
        }
        return digest.digest()
    }
}
