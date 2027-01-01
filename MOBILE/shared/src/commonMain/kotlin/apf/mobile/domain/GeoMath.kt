package apf.mobile.domain

import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure spherical geometry for the geo consumer (IMP-036). Distances are
 * great-circle approximations on a spherical earth: good enough to rank
 * parks around a centre and to label an "as the crow flies" distance,
 * never a route.
 */
internal object GeoMath {
    private const val EARTH_RADIUS_KM = 6371.0

    fun isValidLatitude(value: Double): Boolean = value.isFinite() && value >= -90.0 && value <= 90.0

    fun isValidLongitude(value: Double): Boolean = value.isFinite() && value >= -180.0 && value <= 180.0

    fun isValidPosition(latitude: Double, longitude: Double): Boolean =
        isValidLatitude(latitude) && isValidLongitude(longitude)

    fun haversineKm(latitude1: Double, longitude1: Double, latitude2: Double, longitude2: Double): Double {
        val deltaLatitude = toRadians(latitude2 - latitude1)
        val deltaLongitude = toRadians(longitude2 - longitude1)
        val a = sin(deltaLatitude / 2) * sin(deltaLatitude / 2) +
            cos(toRadians(latitude1)) * cos(toRadians(latitude2)) *
            sin(deltaLongitude / 2) * sin(deltaLongitude / 2)
        return 2 * EARTH_RADIUS_KM * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }

    private fun toRadians(degrees: Double): Double = degrees * PI / 180.0
}
