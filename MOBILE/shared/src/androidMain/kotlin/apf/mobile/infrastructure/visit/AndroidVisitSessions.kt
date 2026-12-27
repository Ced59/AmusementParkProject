package apf.mobile.infrastructure.visit

import android.content.Context
import apf.mobile.application.VisitSessions
import apf.mobile.application.VisitStorageBlockReason
import apf.mobile.infrastructure.pack.local.AndroidLocalPackSqliteConnection
import apf.mobile.infrastructure.pack.local.AndroidPilotPrivateFile
import apf.mobile.infrastructure.pack.local.ensurePilotDirectory
import java.io.File

/** Android pilot composition for local visit sessions (IMP-027): a dedicated
 * app-private database under noBackupFilesDir, never inside a pack folder.
 *
 * IMP-032: if the durable database cannot be opened safely (newer schema,
 * failed integrity check, unreadable file), [create] does NOT throw: it
 * supplies a [BlockedVisitSessions] instead, so the rest of the pilot
 * composition (packs included) still starts, the visit surface explains
 * the protected state, and the stored visits stay strictly untouched —
 * never an automatic reset. Any other failure of the visit store at open
 * degrades the same way, as [VisitStorageBlockReason.DAMAGED]: a visit
 * storage problem must never take the whole app down at startup. */
internal object AndroidVisitSessions {
    fun create(context: Context, supportedParkId: String): VisitSessions {
        val app = context.applicationContext
        require(app.packageName in setOf("fun.amusementparks.dev", "fun.amusementparks.dev.debug"))
        return try {
            val root = AndroidPilotPrivateFile(app.noBackupFilesDir.canonicalFile)
            val directory = root.child("apf-visit-sessions-v1")
            ensurePilotDirectory(directory)
            val file = directory.child(SqliteVisitSessionStore.DATABASE_NAME)
            if (!file.exists()) check(file.createNewFile()) { "visit_create" }
            val connection = AndroidLocalPackSqliteConnection.openVisitSessions(File(file.path))
            try {
                SqliteVisitSessions(
                    SqliteVisitSessionStore(connection), SystemVisitClock, ::newVisitSessionId, supportedParkId)
            } catch (failure: Exception) {
                // The connection opened but the store refused it (or its
                // construction failed): the blocked port owns no
                // connection, so close this one here instead of leaking
                // the native handle for the composition's lifetime.
                connection.close()
                throw failure
            }
        } catch (blocked: VisitStorageBlockedException) {
            BlockedVisitSessions(SystemVisitClock, blocked.reason)
        } catch (_: Exception) {
            BlockedVisitSessions(SystemVisitClock, VisitStorageBlockReason.DAMAGED)
        }
    }
}
