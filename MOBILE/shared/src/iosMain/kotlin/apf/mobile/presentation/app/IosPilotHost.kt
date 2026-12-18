package apf.mobile.presentation.app

import androidx.compose.runtime.*
import apf.mobile.application.OfflineDownloads
import apf.mobile.infrastructure.pack.download.DevPilotProvisioning
import apf.mobile.infrastructure.pack.download.IosPilotComposition
import platform.Foundation.NSBundle

@Composable
internal fun rememberIosPilotDownloads(environment: String, version: String): OfflineDownloads? {
    val pilot = remember(environment, version) {
        if (environment != "dev" || NSBundle.mainBundle.bundleIdentifier != "fun.amusementparks.dev") null
        else try {
            DevPilotProvisioning.load(version)?.let(IosPilotComposition::create)
        } catch (_: Exception) { null }
    }
    DisposableEffect(pilot) { onDispose { pilot?.close() } }
    return pilot?.downloads
}
