package apf.spike

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext

@Composable
internal actual fun rememberDemoInstaller(): OfflinePackInstaller? {
    val context = LocalContext.current.applicationContext
    return remember(context) {
        val store = object : DemoPackStore {
            override fun replace(bytes: ByteArray) {
                AndroidOfflinePackStore(context).use { it.replace(bytes) }
            }
            override fun read(): ByteArray? = AndroidOfflinePackStore(context).use { it.read() }
        }
        OfflinePackInstaller(AndroidPackDigest, store)
    }
}

@Composable
internal actual fun rememberInterruptedReplacementProbe(): (() -> Boolean)? {
    val context = LocalContext.current.applicationContext
    return remember(context) {
        { AndroidOfflinePackStore(context).use { it.simulateInterruptedReplacement() } }
    }
}
