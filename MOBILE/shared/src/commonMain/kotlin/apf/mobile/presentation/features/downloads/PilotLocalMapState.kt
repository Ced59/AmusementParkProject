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

/** Screen-space point in pixels, for label placement and tap tolerance. */
internal data class PilotMapScreenPoint(val x: Float, val y: Float)

/** A decluttered label: marker id and top-left screen position in pixels. */
internal data class PilotMapLabelPlacement(val itemId: String, val x: Float, val y: Float)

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

    /** Declutter labels in screen space: priority categories first, a label
     * is placed only if its estimated box overlaps no placed label and fits
     * the surface. At low zoom only attractions/shows are labelled, so the
     * overview stays readable and names appear as the user zooms in. */
    fun placeLabels(
        candidates: List<Pair<PilotMapMarker, PilotMapScreenPoint>>,
        zoom: Double,
        widthPx: Int,
        heightPx: Int,
        density: Float,
    ): List<PilotMapLabelPlacement> {
        if (widthPx <= 0 || heightPx <= 0) return emptyList()
        val priority = mapOf("Attraction" to 0, "Show" to 1, "Restaurant" to 2,
            "Shop" to 3, "Transport" to 4, "Animal" to 5, "Hotel" to 6, "Service" to 7)
        val eligible = candidates.filter { (marker, _) ->
            zoom >= 16.5 || marker.category == "Attraction" || marker.category == "Show"
        }.sortedWith(compareBy({ priority[it.first.category] ?: 8 }, { it.first.name.lowercase() }))
        val placed = mutableListOf<FloatArray>()
        val result = mutableListOf<PilotMapLabelPlacement>()
        for ((marker, point) in eligible) {
            if (result.size >= 16) break
            val w = minOf(150f * density, (28f + marker.name.length * 6.2f) * density)
            val h = 18f * density
            val x = point.x + 9f * density
            val y = point.y - 9f * density
            if (x < 0 || y < 0 || x + w > widthPx || y + h > heightPx) continue
            val overlaps = placed.any { r ->
                x < r[0] + r[2] && x + w > r[0] && y < r[1] + r[3] && y + h > r[1]
            }
            if (overlaps) continue
            placed += floatArrayOf(x, y, w, h)
            result += PilotMapLabelPlacement(marker.itemId, x, y)
        }
        return result
    }

    /** Nearest marker within a generous tap tolerance, in screen pixels.
     * Pure arithmetic over the projected markers: no rendered-feature query,
     * so the tap answers immediately even between dense markers. */
    fun nearestMarkerId(
        candidates: List<Pair<PilotMapMarker, PilotMapScreenPoint>>,
        tap: PilotMapScreenPoint,
        tolerancePx: Float,
    ): String? = candidates
        .map { (marker, point) ->
            val dx = point.x - tap.x
            val dy = point.y - tap.y
            marker.itemId to dx * dx + dy * dy
        }
        .filter { it.second <= tolerancePx * tolerancePx }
        .minByOrNull { it.second }?.first

    /** Local reference grid (latitude/longitude lines every ~55 m) around
     * the marker bounds, derived only from APF coordinates: honest spatial
     * repères without any third-party tile or plan. Each line is a pair of
     * (latitude, longitude) endpoints. */
    fun referenceGrid(bounds: PilotMapBounds): List<Pair<Pair<Double, Double>, Pair<Double, Double>>> {
        val latMargin = maxOf(0.0006, (bounds.maxLatitude - bounds.minLatitude) * 0.25)
        val lonMargin = maxOf(0.0009, (bounds.maxLongitude - bounds.minLongitude) * 0.25)
        val minLat = bounds.minLatitude - latMargin
        val maxLat = bounds.maxLatitude + latMargin
        val minLon = bounds.minLongitude - lonMargin
        val maxLon = bounds.maxLongitude + lonMargin
        val latStep = 0.0005
        val lonStep = 0.0008
        val lines = mutableListOf<Pair<Pair<Double, Double>, Pair<Double, Double>>>()
        var lat = kotlin.math.floor(minLat / latStep) * latStep
        while (lat <= maxLat && lines.size < 40) {
            lines += (lat to minLon) to (lat to maxLon)
            lat += latStep
        }
        var lon = kotlin.math.floor(minLon / lonStep) * lonStep
        while (lon <= maxLon && lines.size < 80) {
            lines += (minLat to lon) to (maxLat to lon)
            lon += lonStep
        }
        return lines
    }

    /** Convex hull of the marker positions: the honest extent of the
     * downloaded catalogue, drawn as a dashed outline. Not a park boundary. */
    fun extentHull(markers: List<PilotMapMarker>): List<Pair<Double, Double>> {
        val points = markers.map { it.latitude to it.longitude }.distinct()
            .sortedWith(compareBy({ it.second }, { it.first }))
        if (points.size < 3) return points
        fun cross(o: Pair<Double, Double>, a: Pair<Double, Double>, b: Pair<Double, Double>) =
            (a.second - o.second) * (b.first - o.first) - (a.first - o.first) * (b.second - o.second)
        val lower = mutableListOf<Pair<Double, Double>>()
        for (point in points) {
            while (lower.size >= 2 && cross(lower[lower.size - 2], lower.last(), point) <= 0) {
                lower.removeAt(lower.lastIndex)
            }
            lower += point
        }
        val upper = mutableListOf<Pair<Double, Double>>()
        for (point in points.asReversed()) {
            while (upper.size >= 2 && cross(upper[upper.size - 2], upper.last(), point) <= 0) {
                upper.removeAt(upper.lastIndex)
            }
            upper += point
        }
        return (lower.dropLast(1) + upper.dropLast(1))
    }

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
