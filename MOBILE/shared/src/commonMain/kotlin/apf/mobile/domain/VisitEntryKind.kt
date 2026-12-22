package apf.mobile.domain

/**
 * Explicit type of one journal entry (IMP-030, MOB-VIS-04). The type is
 * part of the stored fact, not a display hint: only a [RIDE] ever feeds
 * the ride counter, and a meal, a show, a shop visit or a service is
 * NEVER converted into a ride. Types outside the future PASS contract
 * stay strictly local; nothing here is projected to a server.
 */
enum class VisitEntryKind(val stored: String) {
    RIDE("ride"),
    SHOW("show"),
    MEAL("meal"),
    SHOP("shop"),
    SERVICE("service");

    companion object {
        fun fromStored(value: String?): VisitEntryKind? = entries.firstOrNull { it.stored == value }

        /**
         * The journal kind of a verified pack item category, or null when
         * the category is not recordable locally. An unknown or
         * unsupported category is refused, never guessed and never
         * defaulted to a ride.
         */
        fun fromPackCategory(category: String): VisitEntryKind? = when (category) {
            "Attraction" -> RIDE
            "Spectacle" -> SHOW
            "Restaurant" -> MEAL
            "Boutique" -> SHOP
            "Service" -> SERVICE
            else -> null
        }
    }
}
