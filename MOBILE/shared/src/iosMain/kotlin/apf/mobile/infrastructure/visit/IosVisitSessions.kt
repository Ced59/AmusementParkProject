package apf.mobile.infrastructure.visit

import apf.mobile.application.VisitSessions
import apf.mobile.application.VisitStorageBlockReason
import apf.mobile.infrastructure.pack.local.IosLocalPackSqliteConnection
import apf.mobile.infrastructure.pack.local.IosPilotPrivateFile
import apf.mobile.infrastructure.pack.local.ensurePilotDirectory

/** iOS pilot composition for local visit sessions (IMP-027): a dedicated
 * app-private database in the Dev private base, never inside a pack folder.
 *
 * IMP-032: same contract as the Android composition — a session database
 * that cannot be opened safely degrades to a [BlockedVisitSessions] that
 * explains and protects the stored data instead of failing the whole
 * composition at startup; never an automatic reset. */
internal object IosVisitSessions {
    fun create(supportedParkId: String): VisitSessions {
        return try {
            val directory = IosPilotPrivateFile.devBase().child("apf-visit-sessions-v1")
            ensurePilotDirectory(directory)
            val file = directory.child(SqliteVisitSessionStore.DATABASE_NAME)
            if (!file.exists()) check(file.createNewFile()) { "visit_create" }
            val connection = IosLocalPackSqliteConnection.openVisitSessions(file.path)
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
