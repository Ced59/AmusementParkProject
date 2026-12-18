package apf.mobile.infrastructure.pack.download

import android.content.Context
import apf.mobile.infrastructure.pack.local.AndroidPilotPrivateFile
import apf.mobile.infrastructure.pack.local.PackChoiceScope

internal class AndroidPilotChunkStaging(context: Context, scope: PackChoiceScope) :
    PilotChunkStaging by androidPilotStaging(context, scope)

private fun androidPilotStaging(context: Context, scope: PackChoiceScope): PilotChunkStaging {
    val app = context.applicationContext
    require(app.packageName in setOf("fun.amusementparks.dev", "fun.amusementparks.dev.debug"))
    return DurablePilotChunkStaging(AndroidPilotPrivateFile(app.noBackupFilesDir.canonicalFile), scope)
}
