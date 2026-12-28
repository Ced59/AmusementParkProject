package apf.mobile.domain

/**
 * A rights-cleared public park photo projected by the online contract
 * (IMP-037). The binary URL is built by the infrastructure layer from the
 * opaque image id; the domain only carries what the UI needs.
 */
data class ParkImage(val id: String, val url: String, val altText: String?)

/** One opening range of a day; times are the park's local `HH:MM` strings. */
data class OpeningRange(
    val opensAt: String,
    val closesAt: String,
    val closesNextDay: Boolean,
    val lastAdmissionAt: String?,
)

/** A calendar day. UNKNOWN is a day the source does not define — it is
 * never presented as closed (MOB-EXP-07). */
enum class OpeningDayState { OPEN, CLOSED, UNKNOWN }

data class OpeningDay(
    /** Civil date `yyyy-MM-dd` in the park's own time zone. */
    val localDate: String,
    val state: OpeningDayState,
    val label: String?,
    val reason: String?,
    val ranges: List<OpeningRange>,
)

data class WeeklyHoursRule(
    /** English day names as published by the contract (`Monday`, …). */
    val daysOfWeek: List<String>,
    val closed: Boolean,
    val label: String?,
    val reason: String?,
    val ranges: List<OpeningRange>,
)

data class ParkOpeningHours(
    val parkId: String,
    val timeZoneId: String?,
    val sourceUrl: String?,
    val days: List<OpeningDay>,
    val weeklyRules: List<WeeklyHoursRule>,
    /**
     * First published open day at or after today, found by the widened
     * consultation when the near window itself is empty (seasonal parks
     * between seasons). Null when no future opening is published.
     */
    val nextOpening: OpeningDay? = null,
    /**
     * Whether the park has any published hours at all: the server's
     * schedule bounds (first/last published date over the whole
     * calendar) when present, else a defined day or a weekly rule in
     * the consulted windows. The "no hours published" state is only
     * honest when this is false.
     */
    val hasPublishedHours: Boolean = false,
) {
    companion object {
        fun empty(parkId: String) = ParkOpeningHours(parkId, null, null, emptyList(), emptyList())
    }
}

/** A price as published: fixed amount, range, or dynamic (amount may be absent). */
data class PriceValue(val mode: String?, val amount: Double?, val minimum: Double?, val maximum: Double?)

enum class PriceOfferKind { ADMISSION, ANNUAL_PASS, PARKING }

data class PriceOffer(
    /** Contract identity of the offer; unique per pricing document, unlike labels. */
    val id: String?,
    val kind: PriceOfferKind,
    val label: String?,
    /**
     * Raw audience category wire value for admission offers; null
     * otherwise. Contract data only (grouping/filtering): it is never
     * displayed — the offer's localized label already names the audience
     * in the reader's language (recipe fix, IMP-037).
     */
    val audienceCategory: String?,
    val onlinePrice: PriceValue?,
    val gatePrice: PriceValue?,
    /** Validity bounds as published (`yyyy-MM-dd` or free ISO strings); null when open-ended. */
    val validFrom: String?,
    val validTo: String?,
    val purchaseUrl: String?,
    val conditions: List<String>,
)

data class CreditOffer(
    /** Contract identity of the offer; unique per pricing document, unlike labels. */
    val id: String?,
    val label: String?,
    val quantity: Int,
    val unitCode: String?,
    /** Published as plain amounts on the wire; mapped to fixed price values. */
    val onlinePrice: PriceValue?,
    val gatePrice: PriceValue?,
    val validFrom: String?,
    val validTo: String?,
    val purchaseUrl: String?,
    val conditions: List<String>,
)

data class ParkPricing(
    val parkId: String,
    val currencyCode: String?,
    val sourceUrl: String?,
    val purchaseUrl: String?,
    val notes: List<String>,
    val offers: List<PriceOffer>,
    val creditOffers: List<CreditOffer>,
) {
    companion object {
        fun empty(parkId: String) = ParkPricing(parkId, null, null, null, emptyList(), emptyList(), emptyList())
    }
}

/** One row of a park's public item list. */
data class ParkItemSummary(
    val id: String,
    val name: String,
    /** Public park-item category wire value; unknown future values stay legal. */
    val category: String?,
    /** Public park-item type wire value; unknown future values stay legal. */
    val type: String?,
    val subtype: String?,
)

data class ParkItemPage(val items: List<ParkItemSummary>, val page: Int, val totalPages: Int?)

/** Technical facts of an attraction, metric first as published by the contract. */
data class AttractionFacts(
    val model: String?,
    val status: String?,
    val materialType: String?,
    val seatingType: String?,
    val launchType: String?,
    val restraintType: String?,
    val isLaunched: Boolean?,
    /** Structured ISO date-time as published; the free text below stays
     * the fallback when no structured date exists (Codex review). */
    val openingDate: String?,
    val closingDate: String?,
    val openingDateText: String?,
    val closingDateText: String?,
    val durationInSeconds: Int?,
    val capacityPerHour: Int?,
    val heightMeters: Double?,
    val heightFeet: Double?,
    val lengthMeters: Double?,
    val lengthFeet: Double?,
    val speedKmH: Double?,
    val speedMph: Double?,
    val dropMeters: Double?,
    val dropFeet: Double?,
    val inversionCount: Int?,
    val trainCount: Int?,
    val carsPerTrain: Int?,
    val ridersPerVehicle: Int?,
    val hasSingleRider: Boolean?,
    val hasFastPass: Boolean?,
    val accessibleForReducedMobility: Boolean?,
    val isIndoor: Boolean?,
    /** Public water-exposure wire value; unknown future values stay legal. */
    val waterExposureLevel: String?,
    val accessConditions: List<AccessCondition>,
)

/** One published access condition (height, age, restriction…) of an item. */
data class AccessCondition(
    /** Public condition-type wire value; unknown future values stay legal. */
    val type: String?,
    val customTypeLabel: String?,
    val value: Double?,
    /** Public unit wire value (`Centimeter`, `Inch`, `Year`); null when unitless. */
    val unit: String?,
    val requiresAccompaniment: Boolean?,
    val minimumCompanionAge: Int?,
    val label: String?,
    val description: String?,
)

/** A park item read from its own public contract (IMP-037 item page). */
data class ParkItem(
    val id: String,
    val parkId: String,
    val name: String,
    val category: String?,
    val type: String?,
    val subtype: String?,
    val description: String?,
    val facts: AttractionFacts?,
    val mainImageId: String?,
)
