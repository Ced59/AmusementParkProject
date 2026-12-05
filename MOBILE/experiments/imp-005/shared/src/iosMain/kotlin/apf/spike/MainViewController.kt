@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package apf.spike

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.window.ComposeUIViewController
import platform.UIKit.UIView

/** The Swift host supplies the pinned native SDK; shared code owns the offline scene. */
interface IosMapFactory {
    fun create(styleJson: String, latitude: Double, longitude: Double): UIView
}

internal val LocalIosMapFactory = staticCompositionLocalOf<IosMapFactory?> { null }

fun MainViewController(mapFactory: IosMapFactory) = ComposeUIViewController {
    CompositionLocalProvider(LocalIosMapFactory provides mapFactory) { SpikeApp() }
}
