package apf.mobile.infrastructure.visit

import apf.mobile.infrastructure.pack.local.IosLocalPackSqliteConnection
import apf.mobile.infrastructure.pack.local.IosPilotPrivateFile
import apf.mobile.infrastructure.pack.local.ensurePilotDirectory

/** iOS pilot composition for local visit sessions (IMP-027): a dedicated
 * app-private database in the Dev private base, never inside a pack folder. */
internal object IosVisitSessions {
    fun create(supportedParkId: String): SqliteVisitSessions {
        val directory = IosPilotPrivateFile.devBase().child("apf-visit-sessions-v1")
        ensurePilotDirectory(directory)
        val file = directory.child(SqliteVisitSessionStore.DATABASE_NAME)
        if (!file.exists()) check(file.createNewFile()) { "visit_create" }
        val connection = IosLocalPackSqliteConnection.openVisitSessions(file.path)
        return SqliteVisitSessions(
            SqliteVisitSessionStore(connection), SystemVisitClock, ::newVisitSessionId, supportedParkId)
    }
}
