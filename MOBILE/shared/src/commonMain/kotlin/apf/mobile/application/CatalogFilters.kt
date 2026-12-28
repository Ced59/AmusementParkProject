package apf.mobile.application

/**
 * The real filters of the public `GET /parks` contract (IMP-035). Each value
 * carries its exact wire spelling, so an invalid filter cannot be built:
 * the server documents tolerant parsing, the app only ever sends known values.
 */
enum class ParkTypeFilter(val wire: String) {
    THEME_PARK("ThemePark"), WATER_PARK("WaterPark"), ZOO("Zoo"),
    ANIMAL_PARK("AnimalPark"), AMUSEMENT_PARK("AmusementPark"), RESORT("Resort");

    companion object {
        fun fromWire(value: String?): ParkTypeFilter? = entries.firstOrNull { it.wire == value }
    }
}

enum class WorldRegionFilter(val wire: String) {
    EUROPE("europe"), NORTH_AMERICA("north-america"), SOUTH_AMERICA("south-america"),
    ASIA("asia"), MIDDLE_EAST("middle-east"), OCEANIA("oceania"), ORIENT("orient"), AFRICA("africa");

    companion object {
        fun fromWire(value: String?): WorldRegionFilter? = entries.firstOrNull { it.wire == value }
    }
}

enum class AudienceFilter(val wire: String) {
    INTERNATIONAL("International"), NATIONAL("National"), REGIONAL("Regional"), LOCAL("Local");

    companion object {
        fun fromWire(value: String?): AudienceFilter? = entries.firstOrNull { it.wire == value }
    }
}

enum class ParkStatusFilter(val wire: String) {
    OPERATING("Operating"), TEMPORARILY_CLOSED("TemporarilyClosed"),
    CLOSED_DEFINITIVELY("ClosedDefinitively"), PLANNED("Planned"),
    UNDER_CONSTRUCTION("UnderConstruction"), CANCELLED("Cancelled");

    companion object {
        fun fromWire(value: String?): ParkStatusFilter? = entries.firstOrNull { it.wire == value }
    }
}

/** Closed-park handling of `GET /parks`; OPEN_ONLY is the server default and sends nothing. */
enum class ClosedFilter(val wire: String?) {
    OPEN_ONLY(null), ALL("all"), CLOSED_ONLY("closed");

    companion object {
        fun fromWire(value: String?): ClosedFilter = entries.firstOrNull { it.wire == value } ?: OPEN_ONLY
    }
}

data class ParkFilters(
    val type: ParkTypeFilter? = null,
    val region: WorldRegionFilter? = null,
    /** ISO country code; normalized (trimmed, upper-case, two letters) before use. */
    val countryCode: String? = null,
    val audience: AudienceFilter? = null,
    val status: ParkStatusFilter? = null,
    val closed: ClosedFilter = ClosedFilter.OPEN_ONLY,
) {
    val isActive: Boolean
        get() = type != null || region != null || !countryCode.isNullOrBlank() ||
            audience != null || status != null || closed != ClosedFilter.OPEN_ONLY

    fun normalized(): ParkFilters = copy(
        countryCode = countryCode?.trim()?.uppercase()?.takeIf { it.matches(COUNTRY_CODE) },
    )

    companion object {
        val NONE = ParkFilters()
        private val COUNTRY_CODE = Regex("[A-Z]{2}")
    }
}

/** Coarse categories of the public `GET /search` contract exposed by the app. */
enum class SearchCategory(val wire: String) {
    PARK("park"), STANDALONE("standaloneAttraction");

    companion object {
        fun fromWire(value: String?): SearchCategory? = entries.firstOrNull { it.wire == value }
    }
}
