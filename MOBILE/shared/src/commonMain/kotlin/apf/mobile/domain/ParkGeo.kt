package apf.mobile.domain

/**
 * Minimal public map point of a visible park (IMP-036, MOB-EXP-03):
 * exactly what the world radar needs to place the park — an identity, a
 * name, a readable locality and a validated position. No address detail
 * beyond the city is consumed by the app at this train.
 */
data class ParkMapPoint(
    val id: String,
    val name: String,
    val city: String?,
    val countryCode: String?,
    /** Public wire values from the catalog projection; unknown future values stay legal. */
    val status: String? = null,
    val audienceClassification: String? = null,
    val latitude: Double,
    val longitude: Double,
) {
    val location: String
        get() = listOfNotNull(
            city?.takeIf { it.isNotBlank() },
            countryCode?.takeIf { it.isNotBlank() },
        ).joinToString(" · ")
}

/**
 * A park found around a search centre (IMP-036): the catalog park, its
 * wire position and its approximate straight-line distance from the
 * centre, in kilometres. The distance is a crow-flies indication, never
 * a route or a travel time.
 */
data class GeoPark(
    val park: Park,
    val latitude: Double,
    val longitude: Double,
    val distanceKm: Double,
)

data class GeoParkPage(val parks: List<GeoPark>, val page: Int, val totalPages: Int?)
