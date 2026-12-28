package apf.mobile.presentation.features.radar

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import apf.mobile.presentation.features.downloads.PilotForegroundLocation
import apf.mobile.presentation.features.downloads.PilotLocationStateHolder

/** Android binding of the radar location holder (IMP-036): the IMP-024
 * platform adapter, reused as-is, driven from the screen level so the
 * locate flow works in list mode and after a map failure too — the map
 * surface only renders the position and consumes centre requests. */
@Composable
internal actual fun RadarLocationBinding(locationHolder: PilotLocationStateHolder) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val location = remember(context, locationHolder) {
        PilotForegroundLocation(context, locationHolder) { _, _ ->
            // First fix of an explicit locate: ask for a centring; the
            // map surface consumes it when composed, the screen adopts
            // the position as the search centre either way.
            locationHolder.requestCenter()
        }
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants -> location.onPermissionResult(grants) }

    DisposableEffect(location, owner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> if (locationHolder.desired) location.start()
                Lifecycle.Event.ON_PAUSE -> location.stop()
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            locationHolder.onSurfaceHidden()
            location.stop()
        }
    }

    LaunchedEffect(locationHolder.locateRequests) {
        if (locationHolder.consumeLocateRequest()) {
            location.requestLocate {
                // Permission is asked here and only here: on the
                // explicit tap, never at launch or when a screen opens.
                permissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION,
                    ),
                )
            }
        }
    }

    LaunchedEffect(locationHolder.stopRequests) {
        if (locationHolder.consumeStopRequest()) location.stop()
    }
}
