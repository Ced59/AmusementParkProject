@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package apf.spike

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitView

@Composable
internal actual fun rememberDemoInstaller(): OfflinePackInstaller? =
    remember { OfflinePackInstaller(IosPackDigest, IosOfflinePackStore()) }

@Composable
internal actual fun PlatformMapSurface(pack: DemoPack, modifier: Modifier) {
    val factory = LocalIosMapFactory.current
    if (factory == null) {
        Text("Carte native indisponible. La liste locale reste accessible.")
        return
    }
    val style = remember(pack) { demoMapStyle(pack) }
    val latitude = remember(pack) { pack.points.map { it.latitude }.average() }
    val longitude = remember(pack) { pack.points.map { it.longitude }.average() }
    var reset by remember(pack) { mutableIntStateOf(0) }
    Column {
        key(factory, pack, reset) {
            UIKitView(factory = { factory.create(style, latitude, longitude) }, modifier = modifier)
        }
        OutlinedButton(onClick = { reset++ }) { Text("Recentrer la scène") }
    }
}

@Composable
internal actual fun rememberInterruptedReplacementProbe(): (() -> Boolean)? = null
