package apf.mobile.presentation.features.radar

import apf.mobile.domain.GeoMath
import apf.mobile.domain.ParkMapPoint
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.tan

/** A point as projected on the map surface, in pixels. */
internal data class RadarScreenPoint(val x: Float, val y: Float)

/**
 * One drawable element of the radar map: either a single park point or a
 * cluster of nearby points. Clustering is computed here, in pure common
 * code, from the visible viewport — the native surface only draws what
 * this state decides, and the same computation is unit-tested without a
 * map.
 */
internal sealed interface RadarMapElement {
    val latitude: Double
    val longitude: Double

    data class Single(val point: ParkMapPoint) : RadarMapElement {
        override val latitude: Double get() = point.latitude
        override val longitude: Double get() = point.longitude
    }

    data class Cluster(
        val points: List<ParkMapPoint>,
        override val latitude: Double,
        override val longitude: Double,
    ) : RadarMapElement
}

/** Geographic bounds of the visible map area. */
internal data class RadarViewport(
    val minLatitude: Double,
    val minLongitude: Double,
    val maxLatitude: Double,
    val maxLongitude: Double,
) {
    fun contains(latitude: Double, longitude: Double): Boolean =
        latitude in minLatitude..maxLatitude && longitude in minLongitude..maxLongitude
}

internal object RadarMapState {
    /** Grid cell edge, in degrees of longitude, per zoom band: wide cells
     * when zoomed out (the world view must stay readable), no clustering
     * at street level. */
    fun clusterCellDegrees(zoom: Double): Double = when {
        zoom < 4.0 -> 10.0
        zoom < 6.0 -> 5.0
        zoom < 8.0 -> 2.0
        zoom < 10.0 -> 1.0
        zoom < 12.0 -> 0.5
        zoom < 14.0 -> 0.2
        else -> 0.0
    }

    /**
     * The elements to draw for [viewport] at [zoom]: points outside the
     * viewport (plus a small margin, so a pan does not pop markers in)
     * are dropped, the rest are grouped on the zoom's grid; a group of
     * one stays a single point. Deterministic order: clusters first by
     * size, then singles by name, so rendering is stable across frames.
     */
    fun elements(points: List<ParkMapPoint>, viewport: RadarViewport, zoom: Double): List<RadarMapElement> {
        val marginLat = (viewport.maxLatitude - viewport.minLatitude) * 0.15
        val marginLon = (viewport.maxLongitude - viewport.minLongitude) * 0.15
        val visible = points.filter {
            it.latitude in (viewport.minLatitude - marginLat)..(viewport.maxLatitude + marginLat) &&
                it.longitude in (viewport.minLongitude - marginLon)..(viewport.maxLongitude + marginLon)
        }
        val cell = clusterCellDegrees(zoom)
        if (cell <= 0.0) return visible.map { RadarMapElement.Single(it) }
            .sortedBy { it.point.name }
        val groups = visible.groupBy { point ->
            floor(point.longitude / cell).toLong() to floor(point.latitude / cell).toLong()
        }
        val clusters = mutableListOf<RadarMapElement.Cluster>()
        val singles = mutableListOf<RadarMapElement.Single>()
        for (group in groups.values) {
            if (group.size == 1) {
                singles += RadarMapElement.Single(group.single())
            } else {
                clusters += RadarMapElement.Cluster(
                    points = group,
                    latitude = group.sumOf { it.latitude } / group.size,
                    longitude = group.sumOf { it.longitude } / group.size,
                )
            }
        }
        clusters.sortByDescending { it.points.size }
        singles.sortBy { it.point.name }
        return clusters + singles
    }

    /** The nearest element to a tap, within [tolerancePx] screen pixels. */
    fun nearestElementId(
        candidates: List<Pair<RadarMapElement, RadarScreenPoint>>,
        tap: RadarScreenPoint,
        tolerancePx: Float,
    ): RadarMapElement? {
        var best: RadarMapElement? = null
        var bestDistance = Double.MAX_VALUE
        for ((element, point) in candidates) {
            val dx = (point.x - tap.x).toDouble()
            val dy = (point.y - tap.y).toDouble()
            val distance = dx * dx + dy * dy
            if (distance < bestDistance) {
                bestDistance = distance
                best = element
            }
        }
        return best?.takeIf { bestDistance <= tolerancePx.toDouble() * tolerancePx }
    }

    /** Bounds framing every point, or null when there is nothing to frame. */
    fun bounds(points: List<ParkMapPoint>): RadarViewport? {
        if (points.isEmpty()) return null
        return RadarViewport(
            minLatitude = points.minOf { it.latitude },
            minLongitude = points.minOf { it.longitude },
            maxLatitude = points.maxOf { it.latitude },
            maxLongitude = points.maxOf { it.longitude },
        )
    }

    val RadarViewport.isDegenerate: Boolean
        get() = maxLatitude - minLatitude < 0.01 && maxLongitude - minLongitude < 0.01

    val RadarViewport.centerLatitude: Double get() = (minLatitude + maxLatitude) / 2
    val RadarViewport.centerLongitude: Double get() = (minLongitude + maxLongitude) / 2

    /**
     * The radius ring around the search centre, as a polygon of
     * [segments] points on the sphere — drawn by the surface so the user
     * sees exactly which area the list covers.
     */
    fun ringPolygon(latitude: Double, longitude: Double, radiusKm: Double, segments: Int = 72): List<Pair<Double, Double>> {
        val angular = radiusKm / 6371.0
        val lat = latitude * PI / 180.0
        return (0..segments).map { index ->
            val bearing = 2 * PI * index / segments
            val pointLat = kotlin.math.asin(
                kotlin.math.sin(lat) * cos(angular) +
                    cos(lat) * kotlin.math.sin(angular) * cos(bearing),
            )
            val pointLon = longitude * PI / 180.0 + kotlin.math.atan2(
                kotlin.math.sin(bearing) * kotlin.math.sin(angular) * cos(lat),
                cos(angular) - kotlin.math.sin(lat) * kotlin.math.sin(pointLat),
            )
            pointLat * 180.0 / PI to pointLon * 180.0 / PI
        }
    }

    /** Web-Mercator zoom framing [viewport] in a surface of the given
     * pixel size — used to place the camera when a centre is chosen. */
    fun zoomToFit(viewport: RadarViewport, widthPx: Int, heightPx: Int): Double {
        if (widthPx <= 0 || heightPx <= 0) return 2.0
        val lonSpan = (viewport.maxLongitude - viewport.minLongitude).coerceAtLeast(0.001)
        val zoomLon = ln(360.0 * widthPx / (256.0 * lonSpan)) / ln(2.0)
        val latRad1 = viewport.minLatitude * PI / 180.0
        val latRad2 = viewport.maxLatitude * PI / 180.0
        val merc1 = ln(tan(PI / 4 + latRad1 / 2))
        val merc2 = ln(tan(PI / 4 + latRad2 / 2))
        val latSpan = (merc2 - merc1).coerceAtLeast(0.001)
        val zoomLat = ln(2 * PI * heightPx / (256.0 * latSpan)) / ln(2.0)
        return minOf(zoomLon, zoomLat).coerceIn(2.0, 17.0)
    }

    /** Distance label parts for a straight-line distance in kilometres:
     * metres under one kilometre, else tenths of a kilometre. */
    fun distanceParts(distanceKm: Double): Pair<Int, Int> =
        if (distanceKm < 1.0) {
            (distanceKm * 1000).toInt().coerceAtLeast(0) to -1
        } else {
            val tenths = (distanceKm * 10).toInt()
            tenths / 10 to tenths % 10
        }

    fun isValidCentre(latitude: Double, longitude: Double): Boolean =
        GeoMath.isValidPosition(latitude, longitude)
}
