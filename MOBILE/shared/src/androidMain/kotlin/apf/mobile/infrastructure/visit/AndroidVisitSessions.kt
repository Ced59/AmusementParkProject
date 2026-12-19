package apf.mobile.infrastructure.visit

import android.content.Context
import apf.mobile.application.VisitSessions
import apf.mobile.infrastructure.pack.local.AndroidLocalPackSqliteConnection
import apf.mobile.infrastructure.pack.local.AndroidPilotPrivateFile
import apf.mobile.infrastructure.pack.local.ensurePilotDirectory
import java.io.File

/** Android pilot composition for local visit sessions (IMP-027): a dedicated
 * app-private database under noBackupFilesDir, never inside a pack folder. */
internal object AndroidVisitSessions {
    fun create(context: Context, supportedParkId: String): SqliteVisitSessions {
        val app = context.applicationContext
        require(app.packageName in setOf("fun.amusementparks.dev", "fun.amusementparks.dev.debug"))
        val root = AndroidPilotPrivateFile(app.noBackupFilesDir.canonicalFile)
        val directory = root.child("apf-visit-sessions-v1")
        ensurePilotDirectory(directory)
        val file = directory.child(SqliteVisitSessionStore.DATABASE_NAME)
        if (!file.exists()) check(file.createNewFile()) { "visit_create" }
        val connection = AndroidLocalPackSqliteConnection.openVisitSessions(File(file.path))
        return SqliteVisitSessions(
            SqliteVisitSessionStore(connection), SystemVisitClock, ::newVisitSessionId, supportedParkId)
    }
}
