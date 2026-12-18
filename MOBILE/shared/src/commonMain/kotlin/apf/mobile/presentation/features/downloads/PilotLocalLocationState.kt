package apf.mobile.presentation.features.downloads

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Foreground location status (IMP-024). Location is optional: every
 * non-active status keeps the offline map and the equivalent list fully
 * usable, and no status ever blocks the catalogue. */
internal enum class PilotLocationStatus {
    /** Never requested, or stopped by the user: no updates, no position kept. */
    Idle,
    /** Permission granted, waiting for the first fix. */
    Locating,
    /** A usable foreground position is available. */
    Active,
    /** Permission refused (or revoked): manual choice stays possible. */
    Denied,
    /** Device location providers are switched off. */
    ProviderOff,
    /** No fix received yet; updates continue while the map stays visible. */
    NoFix,
    /** No qualified location adapter on this platform. */
    Unavailable,
}

/** One foreground position, kept in memory only: never stored, never sent.
 * [accuracyMetres] is the platform accuracy radius when it provides one;
 * [approximate] marks a coarse-only permission grant. */
internal data class PilotUserPosition(
    val latitude: Double,
    val longitude: Double,
    val accuracyMetres: Double?,
    val approximate: Boolean,
)

/** Immutable location UI state shared by the map and the item sheet. */
internal data class PilotLocationUiState(
    val status: PilotLocationStatus = PilotLocationStatus.Idle,
    val position: PilotUserPosition? = null,
)

/** Pure foreground-location arithmetic and transitions, testable without
 * Compose or a platform adapter. Distances are straight-line
 * ("à vol d'oiseau") and are never presented as a route: no line is drawn
 * towards a marker and no crossing instruction is derived from a bearing. */
internal object PilotLocalLocationState {
    private const val EARTH_RADIUS_METRES = 6_371_000.0

    /** Reject out-of-range or non-finite coordinates and the (0, 0)
     * sentinel, exactly like pack markers: none is a real user place. */
    fun isUsable(latitude: Double, longitude: Double, accuracyMetres: Double?): Boolean =
        latitude.isFinite() && longitude.isFinite() &&
            latitude in -90.0..90.0 && longitude in -180.0..180.0 &&
            !(latitude == 0.0 && longitude == 0.0) &&
            (accuracyMetres == null || (accuracyMetres.isFinite() && accuracyMetres >= 0.0))

    /** Straight-line distance in metres (haversine). */
    fun distanceMetres(
        fromLatitude: Double, fromLongitude: Double,
        toLatitude: Double, toLongitude: Double,
    ): Double {
        val dLat = radians(toLatitude - fromLatitude)
        val dLon = radians(toLongitude - fromLongitude)
        val h = sin(dLat / 2) * sin(dLat / 2) +
            cos(radians(fromLatitude)) * cos(radians(toLatitude)) *
            sin(dLon / 2) * sin(dLon / 2)
        return 2 * EARTH_RADIUS_METRES * kotlin.math.asin(sqrt(h.coerceIn(0.0, 1.0)))
    }

    /** Initial bearing in degrees, 0 = north, clockwise, in [0, 360). */
    fun bearingDegrees(
        fromLatitude: Double, fromLongitude: Double,
        toLatitude: Double, toLongitude: Double,
    ): Double {
        val dLon = radians(toLongitude - fromLongitude)
        val y = sin(dLon) * cos(radians(toLatitude))
        val x = cos(radians(fromLatitude)) * sin(radians(toLatitude)) -
            sin(radians(fromLatitude)) * cos(radians(toLatitude)) * cos(dLon)
        val degrees = atan2(y, x) * 180.0 / kotlin.math.PI
        return (degrees + 360.0) % 360.0
    }

    /** Eight-wind cardinal index for a bearing: 0 = north, 1 = north-east,
     * then clockwise to 7 = north-west. */
    fun cardinalIndex(bearingDegrees: Double): Int {
        val normalized = ((bearingDegrees % 360.0) + 360.0) % 360.0
        return ((normalized + 22.5) / 45.0).toInt() % 8
    }

    /** Nearest marker to the user with its straight-line distance, or null
     * when the catalogue has no marker. Ties keep the first marker. */
    fun nearestMarker(
        position: PilotUserPosition,
        markers: List<PilotMapMarker>,
    ): Pair<PilotMapMarker, Double>? = markers
        .map { marker ->
            marker to distanceMetres(
                position.latitude, position.longitude,
                marker.latitude, marker.longitude,
            )
        }
        .minByOrNull { it.second }

    /** A fresh fix replaces the position and activates the state. */
    fun onFix(position: PilotUserPosition): PilotLocationUiState =
        PilotLocationUiState(PilotLocationStatus.Active, position)

    /** Permission refused or revoked: any previous position is dropped so a
     * stale place is never presented as current. */
    fun onDenied(): PilotLocationUiState =
        PilotLocationUiState(PilotLocationStatus.Denied)

    /** Providers switched off: same honesty rule as a refusal. */
    fun onProviderOff(): PilotLocationUiState =
        PilotLocationUiState(PilotLocationStatus.ProviderOff)

    /** No fix yet: only downgrades a search, never an active position. */
    fun onNoFix(state: PilotLocationUiState): PilotLocationUiState =
        if (state.status == PilotLocationStatus.Active) state
        else PilotLocationUiState(PilotLocationStatus.NoFix)

    /** Explicit stop (user, map hidden, app backgrounded for good): updates
     * cease and the position is forgotten. */
    fun onStopped(): PilotLocationUiState = PilotLocationUiState()

    private fun radians(degrees: Double): Double = degrees * kotlin.math.PI / 180.0
}
