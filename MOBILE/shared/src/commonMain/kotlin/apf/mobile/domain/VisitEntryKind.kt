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
         * the category is not recordable locally. The matched values are
         * the category identifiers of the pack contract
         * (`items-records-v1.schema.json`, preserved unchanged by the
         * local pack decoder): `Show` and `Shop`, NOT their French
         * display labels — mapping the labels made shows and shops
         * unreachable for every valid pack (IMP-030 review). An unknown
         * or unsupported category is refused, never guessed and never
         * defaulted to a ride.
         */
        fun fromPackCategory(category: String): VisitEntryKind? = when (category) {
            "Attraction" -> RIDE
            "Show" -> SHOW
            "Restaurant" -> MEAL
            "Shop" -> SHOP
            "Service" -> SERVICE
            else -> null
        }
    }
}
