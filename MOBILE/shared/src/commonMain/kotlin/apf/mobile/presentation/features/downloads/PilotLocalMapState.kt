package apf.mobile.presentation.features.downloads

import apf.mobile.application.OfflineLocalItem
import apf.mobile.application.OfflineLocalPoint

/** One offline map marker: an item joined with its signed "position" point
 * from the verified pack (IMP-023). Coordinates are APF data only; no tile,
 * plan or third-party geographic data is involved. */
internal data class PilotMapMarker(
    val itemId: String,
    val name: String,
    val category: String,
    val latitude: Double,
    val longitude: Double,
    val colorHex: String,
)

/** Geographic bounds of the markers, for the initial camera and recentring. */
internal data class PilotMapBounds(
    val minLatitude: Double,
    val maxLatitude: Double,
    val minLongitude: Double,
    val maxLongitude: Double,
) {
    val centerLatitude: Double get() = (minLatitude + maxLatitude) / 2.0
    val centerLongitude: Double get() = (minLongitude + maxLongitude) / 2.0

    /** True when every marker sits on (nearly) the same spot: the camera then
     * targets the centre at a fixed zoom instead of fitting empty bounds. */
    val isDegenerate: Boolean
        get() = maxLatitude - minLatitude < 0.0005 && maxLongitude - minLongitude < 0.0005
}

/** Pure marker state, testable without Compose or a native map: join items
 * with their "position" points, drop everything unknown or invalid, and
 * derive centre/bounds and selection. Items without a position point stay
 * in the list only; no position is ever invented. */
internal object PilotLocalMapState {
    fun markers(items: List<OfflineLocalItem>, points: List<OfflineLocalPoint>): List<PilotMapMarker> {
        val byId = items.associateBy { it.id }
        val seen = mutableSetOf<String>()
        return points.mapNotNull { point ->
            if (point.kind != "position" || !isUsable(point)) return@mapNotNull null
            val item = byId[point.itemId] ?: return@mapNotNull null
            if (!seen.add(item.id)) return@mapNotNull null
            PilotMapMarker(item.id, item.name, item.category,
                point.latitude, point.longitude, categoryColorHex(item.category))
        }.sortedBy { it.name.lowercase() }
    }

    fun bounds(markers: List<PilotMapMarker>): PilotMapBounds? {
        if (markers.isEmpty()) return null
        return PilotMapBounds(
            markers.minOf { it.latitude }, markers.maxOf { it.latitude },
            markers.minOf { it.longitude }, markers.maxOf { it.longitude },
        )
    }

    fun selected(markers: List<PilotMapMarker>, selectedId: String?): PilotMapMarker? =
        markers.firstOrNull { it.itemId == selectedId }

    /** Reject out-of-range or non-finite coordinates and the (0, 0) sentinel
     * the catalogue uses for "unknown": none of them is a real park place. */
    private fun isUsable(point: OfflineLocalPoint): Boolean =
        point.latitude.isFinite() && point.longitude.isFinite() &&
            point.latitude in -90.0..90.0 && point.longitude in -180.0..180.0 &&
            !(point.latitude == 0.0 && point.longitude == 0.0)

    /** Stable category colours, legible on the plain light and dark map
     * backgrounds (white stroke is added by the style). */
    fun categoryColorHex(category: String): String = when (category) {
        "Attraction" -> "#E54B28"
        "Restaurant" -> "#C2185B"
        "Hotel" -> "#6A1B9A"
        "Animal" -> "#2E7D32"
        "Show" -> "#AD1457"
        "Shop" -> "#1565C0"
        "Service" -> "#546E7A"
        "Transport" -> "#00838F"
        else -> "#6D4C41"
    }
}
