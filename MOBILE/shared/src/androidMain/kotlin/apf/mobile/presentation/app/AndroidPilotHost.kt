package apf.mobile.presentation.app

import android.content.Context
import androidx.compose.runtime.*
import apf.mobile.application.OfflineDownloads
import apf.mobile.infrastructure.pack.download.AndroidPilotComposition
import apf.mobile.infrastructure.pack.download.DevPilotProvisioning

/** Optional Dev-only composition, owned by the UI host, never by a lazy item. */
@Composable
fun rememberAndroidPilotDownloads(context: Context, environment: String, version: String): OfflineDownloads? {
    val app = context.applicationContext
    val pilot = remember(app, environment, version) {
        if (environment != "dev" || app.packageName !in setOf("fun.amusementparks.dev", "fun.amusementparks.dev.debug")) null
        else try {
            DevPilotProvisioning.load(version)?.let { AndroidPilotComposition.create(app, it) }
        } catch (_: Exception) { null }
    }
    DisposableEffect(pilot) { onDispose { pilot?.close() } }
    return pilot?.downloads
}
