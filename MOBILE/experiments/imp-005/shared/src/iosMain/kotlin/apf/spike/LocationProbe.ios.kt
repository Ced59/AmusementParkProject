@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package apf.spike

import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.cinterop.useContents
import kotlinx.coroutines.delay
import platform.CoreLocation.*
import platform.Foundation.*
import platform.UIKit.UIApplicationDidEnterBackgroundNotification
import platform.darwin.NSObject

private class IosLocationController(
    private val onState: (String, Boolean) -> Unit
) : NSObject(), CLLocationManagerDelegateProtocol {
    private val manager = CLLocationManager()
    private var waitingForPermission = false
    private var locating = false

    init {
        manager.delegate = this
        manager.desiredAccuracy = kCLLocationAccuracyBest
    }

    fun request() {
        if (waitingForPermission || locating) return
        when (manager.authorizationStatus) {
            kCLAuthorizationStatusNotDetermined -> {
                waitingForPermission = true
                onState("Autorisation demandée…", true)
                manager.requestWhenInUseAuthorization()
            }
            kCLAuthorizationStatusAuthorizedAlways, kCLAuthorizationStatusAuthorizedWhenInUse -> start()
            else -> onState("Autorisation refusée ou restreinte", false)
        }
    }

    private fun start() {
        waitingForPermission = false
        locating = true
        onState("Recherche de position…", true)
        manager.requestLocation()
    }

    fun cancel(message: String) {
        waitingForPermission = false
        locating = false
        manager.stopUpdatingLocation()
        onState(message, false)
    }

    fun dispose() {
        cancel("Position effacée")
        manager.delegate = null
    }

    override fun locationManagerDidChangeAuthorization(manager: CLLocationManager) {
        when (manager.authorizationStatus) {
            kCLAuthorizationStatusAuthorizedAlways, kCLAuthorizationStatusAuthorizedWhenInUse ->
                if (waitingForPermission) start()
            kCLAuthorizationStatusDenied, kCLAuthorizationStatusRestricted ->
                if (waitingForPermission || locating) cancel("Autorisation refusée ou retirée")
        }
    }

    override fun locationManager(manager: CLLocationManager, didUpdateLocations: List<*>) {
        if (!locating) return
        val location = didUpdateLocations.lastOrNull() as? CLLocation ?: return
        if (location.horizontalAccuracy < 0) return
        val coordinates = location.coordinate.useContents { "$latitude, $longitude" }
        val mode = if (manager.accuracyAuthorization == CLAccuracyAuthorizationFullAccuracy) "précise" else "approximative"
        cancel("$coordinates • précision ${location.horizontalAccuracy.toInt()} m • autorisation $mode")
    }

    override fun locationManager(manager: CLLocationManager, didFailWithError: NSError) {
        if (locating) cancel("Position indisponible")
    }
}

@Composable
internal actual fun PlatformLocationProbe() {
    var message by remember { mutableStateOf("Position non demandée") }
    var busy by remember { mutableStateOf(false) }
    val controller = remember {
        IosLocationController { value, running ->
            message = value
            busy = running
        }
    }
    DisposableEffect(controller) {
        val center = NSNotificationCenter.defaultCenter
        val observer = center.addObserverForName(
            UIApplicationDidEnterBackgroundNotification, null, NSOperationQueue.mainQueue
        ) { controller.cancel("Position effacée — écran quitté") }
        onDispose {
            center.removeObserver(observer)
            controller.dispose()
        }
    }
    LaunchedEffect(busy, message) {
        if (busy && message == "Recherche de position…") {
            delay(25_000)
            controller.cancel("Aucune position reçue en 25 secondes")
        }
    }
    Button(onClick = controller::request, enabled = !busy) { Text("Tester ma position") }
    Text(message)
}
