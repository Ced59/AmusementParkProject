package apf.mobile.infrastructure

import apf.mobile.application.CatalogRepository
import apf.mobile.application.CatalogResult
import apf.mobile.application.ParkFilters
import apf.mobile.application.SearchCategory
import apf.mobile.domain.AccessCondition
import apf.mobile.domain.AttractionFacts
import apf.mobile.domain.CreditOffer
import apf.mobile.domain.GeoMath
import apf.mobile.domain.GeoPark
import apf.mobile.domain.GeoParkPage
import apf.mobile.domain.OpeningDay
import apf.mobile.domain.OpeningDayState
import apf.mobile.domain.OpeningRange
import apf.mobile.domain.Park
import apf.mobile.domain.ParkImage
import apf.mobile.domain.ParkItem
import apf.mobile.domain.ParkItemPage
import apf.mobile.domain.ParkItemSummary
import apf.mobile.domain.ParkMapPoint
import apf.mobile.domain.ParkOpeningHours
import apf.mobile.domain.ParkPage
import apf.mobile.domain.ParkDetail
import apf.mobile.domain.ParkPricing
import apf.mobile.domain.PriceOffer
import apf.mobile.domain.PriceOfferKind
import apf.mobile.domain.PriceValue
import apf.mobile.domain.SearchHit
import apf.mobile.domain.SearchPage
import apf.mobile.domain.SearchTargetKind
import apf.mobile.domain.StandaloneAttraction
import apf.mobile.domain.VisitLocalDate
import apf.mobile.domain.WeeklyHoursRule
import apf.mobile.infrastructure.contract.AccessConditionDto
import apf.mobile.infrastructure.contract.AdmissionOfferDto
import apf.mobile.infrastructure.contract.AnnualPassOfferDto
import apf.mobile.infrastructure.contract.AttractionDetailsDto
import apf.mobile.infrastructure.contract.CreditOfferDto
import apf.mobile.infrastructure.contract.ItemDto
import apf.mobile.infrastructure.contract.ItemPageDto
import apf.mobile.infrastructure.contract.LocalizedTextDto
import apf.mobile.infrastructure.contract.MapPointDto
import apf.mobile.infrastructure.contract.OpeningDayDto
import apf.mobile.infrastructure.contract.OpeningHoursDto
import apf.mobile.infrastructure.contract.ParkDto
import apf.mobile.infrastructure.contract.PageDto
import apf.mobile.infrastructure.contract.DetailDto
import apf.mobile.infrastructure.contract.ParkingOfferDto
import apf.mobile.infrastructure.contract.PriceValueDto
import apf.mobile.infrastructure.contract.PricingDto
import apf.mobile.infrastructure.contract.SearchHitDto
import apf.mobile.infrastructure.contract.SearchPageDto
import apf.mobile.infrastructure.contract.StandaloneDto
import apf.mobile.infrastructure.contract.TimeRangeDto
import apf.mobile.infrastructure.contract.WeeklyRuleDto
import io.ktor.client.HttpClient
import kotlin.time.Clock
import kotlinx.serialization.builtins.ListSerializer

private const val PAGE_SIZE = 20

/** IMP-036: the geo-search page is fetched at the contract's maximum size
 * so the radar can rank the whole answer by distance; the bounded
 * transport still caps the payload. */
private const val GEO_PAGE_SIZE = 100

/** IMP-036: sanity bound for the world point set; the transport byte cap
 * remains the real limit. */
private const val MAX_MAP_POINTS = 5000
private val safeId = Regex("[A-Za-z0-9_-]{1,128}")

/**
 * The full category set of the public search contract, sent by the
 * "everything" mode (recipe fix, IMP-037). The contract requires a term
 * or at least one category and normalizes each of these values; sending
 * them all makes an empty-term browse legal and keeps the server's
 * kind-priority order: parks first, then park items, standalone places
 * and the reference kinds.
 */
private const val ALL_SEARCH_CATEGORIES = "park,parkItem,standaloneAttraction,operator,manufacturer,founder"

/**
 * The standalone contract carries editorial rich text (the public web page
 * renders the same field as HTML). The app renders plain Compose text, so
 * the mapping converts the markup to readable text: block-level closings
 * and line breaks become line breaks, every other tag is dropped and HTML
 * entities are decoded (Codex review, IMP-035).
 */
internal fun richTextToPlainText(raw: String): String {
    val withBreaks = raw
        .replace(Regex("(?i)<br\\s*/?>"), "\n")
        .replace(Regex("(?i)</(p|div|li|ul|ol|h[1-6]|tr|section|article)\\s*>"), "\n\n")
        .replace(Regex("(?i)<li[^>]*>"), "\n- ")
    val withoutTags = withBreaks.replace(Regex("<[^>]+>"), "")
    val decoded = decodeHtmlEntities(withoutTags)
    return decoded.lines().joinToString("\n") { it.trim() }
        .replace(Regex("\n{3,}"), "\n\n").trim()
}

private fun decodeHtmlEntities(text: String): String =
    text.replace(Regex("&#x([0-9a-fA-F]+);")) {
            it.groupValues[1].toIntOrNull(16)?.toChar()?.toString() ?: it.value
        }
        .replace(Regex("&#(\\d+);")) {
            it.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: it.value
        }
        .replace("&nbsp;", " ")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        // Ampersand last, so an escaped entity (e.g. &amp;lt;) decodes once.
        .replace("&amp;", "&")

private fun ParkDto.toDomain(): Park {
    require(isVisible && id != null && safeId.matches(id) && !name.isNullOrBlank())
    return Park(id, name, city, countryCode, type, status, audienceClassification)
}

private fun SearchHitDto.toDomain(): SearchHit {
    val rawId = originalId
    require(!rawId.isNullOrBlank() && !title.isNullOrBlank())
    val (kind, target) = when {
        rawId.startsWith("park_") -> SearchTargetKind.PARK to rawId.removePrefix("park_")
        rawId.startsWith("standaloneAttraction_") ->
            SearchTargetKind.STANDALONE to rawId.removePrefix("standaloneAttraction_")
        rawId.startsWith("parkItem_") -> SearchTargetKind.PARK_ITEM to rawId.removePrefix("parkItem_")
        else -> SearchTargetKind.OTHER to rawId
    }
    // A hit whose target id cannot be opened safely degrades to display-only,
    // never to a navigation toward an unvalidated identifier.
    val openable = kind == SearchTargetKind.OTHER || safeId.matches(target)
    return SearchHit(
        id = if (openable) target else rawId,
        kind = if (openable) kind else SearchTargetKind.OTHER,
        category = category,
        title = title,
        subtitle = subtitle,
        description = description,
        city = city,
        countryCode = countryCode,
        parentParkId = parentParkId?.takeIf { safeId.matches(it) },
        parentParkName = parentParkName,
        parkStatus = parkStatus,
        attractionCount = attractionCount?.takeIf { it >= 0 },
    )
}

internal class PublicCatalogRepository(
    client: HttpClient,
    private val baseUrl: String?,
    private val language: String? = null,
    private val todayUtc: () -> String = { VisitLocalDate.of(Clock.System.now(), 0) },
) : CatalogRepository {
    private val http = PublicHttpClient(client, baseUrl)

    /**
     * One text of a localized list, in the app language when the contract
     * provides it. Match on the primary language subtag: a regional device
     * tag (fr-CA) must still select the French text, and English stays the
     * fallback for genuinely missing translations only (IMP-035 pattern,
     * shared by every IMP-037 section).
     */
    private fun selectLocalized(texts: List<LocalizedTextDto>): String? {
        val wantedLanguage = language?.substringBefore('-')?.lowercase()
        return texts.firstOrNull {
            wantedLanguage != null && it.languageCode.substringBefore('-')
                .equals(wantedLanguage, ignoreCase = true) && !it.value.isNullOrBlank()
        }?.value ?: texts.firstOrNull {
            it.languageCode.startsWith("en", ignoreCase = true) && !it.value.isNullOrBlank()
        }?.value ?: texts.firstOrNull { !it.value.isNullOrBlank() }?.value
    }

    /** Public binary URL of a projected image (web convention: /images/binary/{id}). */
    private fun imageUrl(imageId: String): String? =
        baseUrl?.takeIf { safeId.matches(imageId) }?.let { "$it/images/binary/$imageId" }

    private fun TimeRangeDto.toDomain(): OpeningRange? {
        val opens = opensAt?.takeIf { it.isNotBlank() } ?: return null
        val closes = closesAt?.takeIf { it.isNotBlank() } ?: return null
        return OpeningRange(opens, closes, closesNextDay, lastAdmissionAt?.takeIf { it.isNotBlank() })
    }

    private fun OpeningDayDto.toDomain(): OpeningDay = OpeningDay(
        localDate = localDate.orEmpty(),
        state = when {
            !isDefined -> OpeningDayState.UNKNOWN
            isClosed -> OpeningDayState.CLOSED
            else -> OpeningDayState.OPEN
        },
        label = selectLocalized(labels),
        reason = selectLocalized(reasons),
        ranges = timeRanges.mapNotNull { it.toDomain() },
    )

    private fun WeeklyRuleDto.toDomain(): WeeklyHoursRule = WeeklyHoursRule(
        daysOfWeek = daysOfWeek,
        closed = isClosed,
        label = selectLocalized(labels),
        reason = selectLocalized(reasons),
        ranges = timeRanges.mapNotNull { it.toDomain() },
    )

    private fun OpeningHoursDto.toDomain(parkId: String): ParkOpeningHours {
        val mappedDays = days.map { it.toDomain() }
        val mappedRules = weeklyRules.map { it.toDomain() }
        return ParkOpeningHours(
            parkId = parkId,
            timeZoneId = timeZoneId?.takeIf { it.isNotBlank() },
            sourceUrl = sourceUrl?.takeIf {
                it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true)
            },
            days = mappedDays,
            weeklyRules = mappedRules,
            // The server bounds describe the whole schedule, not the
            // requested window: they separate "hours exist" from "never
            // published" even when every published day is older than any
            // window the client would ask for (Codex review).
            hasPublishedHours = firstDate != null || lastDate != null ||
                mappedDays.any { it.state != OpeningDayState.UNKNOWN } || mappedRules.isNotEmpty(),
        )
    }

    private fun PriceValueDto.toDomain(): PriceValue = PriceValue(mode, amount, minimumAmount, maximumAmount)

    /** Credit prices are published as plain amounts: a fixed price value. */
    private fun Double.toFixedPrice(): PriceValue = PriceValue(mode = null, amount = this, minimum = null, maximum = null)

    private fun conditionTexts(texts: List<LocalizedTextDto>): List<String> =
        listOfNotNull(selectLocalized(texts)?.takeIf { it.isNotBlank() })

    private fun AdmissionOfferDto.toDomain(): PriceOffer = PriceOffer(
        id = id?.takeIf { it.isNotBlank() },
        kind = PriceOfferKind.ADMISSION,
        label = selectLocalized(labels),
        audienceCategory = audienceCategory?.takeIf { it.isNotBlank() },
        onlinePrice = onlinePrice?.toDomain(),
        gatePrice = gatePrice?.toDomain(),
        validFrom = validFrom, validTo = validTo,
        purchaseUrl = purchaseUrl?.takeIf { it.isNotBlank() },
        conditions = conditionTexts(conditions),
    )

    private fun AnnualPassOfferDto.toDomain(): PriceOffer = PriceOffer(
        id = id?.takeIf { it.isNotBlank() },
        kind = PriceOfferKind.ANNUAL_PASS,
        label = selectLocalized(names),
        audienceCategory = null,
        onlinePrice = onlinePrice?.toDomain(),
        gatePrice = gatePrice?.toDomain(),
        validFrom = validFrom, validTo = validTo,
        purchaseUrl = purchaseUrl?.takeIf { it.isNotBlank() },
        conditions = conditionTexts(conditions),
    )

    private fun ParkingOfferDto.toDomain(): PriceOffer = PriceOffer(
        id = id?.takeIf { it.isNotBlank() },
        kind = PriceOfferKind.PARKING,
        label = selectLocalized(labels),
        audienceCategory = null,
        onlinePrice = onlinePrice?.toDomain(),
        gatePrice = gatePrice?.toDomain(),
        validFrom = validFrom, validTo = validTo,
        purchaseUrl = purchaseUrl?.takeIf { it.isNotBlank() },
        conditions = conditionTexts(conditions),
    )

    private fun CreditOfferDto.toDomain(): CreditOffer = CreditOffer(
        id = id?.takeIf { it.isNotBlank() },
        label = selectLocalized(labels),
        quantity = quantity,
        unitCode = unitCode?.takeIf { it.isNotBlank() },
        onlinePrice = prices?.onlinePrice?.toFixedPrice(),
        gatePrice = prices?.gatePrice?.toFixedPrice(),
        validFrom = validFrom, validTo = validTo,
        purchaseUrl = purchaseUrl?.takeIf { it.isNotBlank() },
        conditions = conditionTexts(conditions),
    )

    private fun PricingDto.toDomain(parkId: String): ParkPricing = ParkPricing(
        parkId = parkId,
        currencyCode = currencyCode?.takeIf { it.isNotBlank() },
        sourceUrl = sourceUrl?.takeIf { it.isNotBlank() },
        purchaseUrl = purchaseUrl?.takeIf { it.isNotBlank() },
        notes = conditionTexts(notes),
        offers = admissionOffers.map { it.toDomain() } +
            annualPasses.map { it.toDomain() } +
            parkingOffers.map { it.toDomain() },
        creditOffers = creditOffers.orEmpty().map { it.toDomain() },
    )

    private fun AccessConditionDto.toDomain(): AccessCondition = AccessCondition(
        type = type?.takeIf { it.isNotBlank() },
        customTypeLabel = customTypeLabel?.let { selectLocalized(it) },
        value = value,
        unit = unit?.takeIf { it.isNotBlank() },
        requiresAccompaniment = requiresAccompaniment,
        minimumCompanionAge = minimumCompanionAge,
        label = label?.let { selectLocalized(it) },
        description = description?.let { selectLocalized(it) },
    )

    private fun AttractionDetailsDto.toDomain(): AttractionFacts = AttractionFacts(
        model = model, status = status, materialType = materialType, seatingType = seatingType,
        launchType = launchType, restraintType = restraintType, isLaunched = isLaunched,
        openingDate = openingDate, closingDate = closingDate,
        openingDateText = openingDateText, closingDateText = closingDateText,
        durationInSeconds = durationInSeconds, capacityPerHour = capacityPerHour,
        heightMeters = heightInMeters, heightFeet = heightInFeet,
        lengthMeters = lengthInMeters, lengthFeet = lengthInFeet,
        speedKmH = speedInKmH, speedMph = speedInMph,
        dropMeters = dropInMeters, dropFeet = dropInFeet,
        inversionCount = inversionCount, trainCount = trainCount,
        carsPerTrain = carsPerTrain, ridersPerVehicle = ridersPerVehicle,
        hasSingleRider = hasSingleRider, hasFastPass = hasFastPass,
        accessibleForReducedMobility = isAccessibleForReducedMobility,
        isIndoor = isIndoor, waterExposureLevel = waterExposureLevel,
        accessConditions = accessConditions.orEmpty().map { it.toDomain() },
    )

    private fun ItemDto.toSummary(): ParkItemSummary {
        require(id != null && safeId.matches(id) && !name.isNullOrBlank())
        return ParkItemSummary(id, name, category, type, subtype?.takeIf { it.isNotBlank() })
    }

    override suspend fun parks(query: String, filters: ParkFilters, page: Int): CatalogResult<ParkPage> {
        require(page in 1..100000 && query.length <= 80)
        val parameters = buildMap {
            put("page", page.toString())
            put("size", PAGE_SIZE.toString())
            put("visibleOnly", "true")
            put("cardView", "true")
            if (query.isNotBlank()) put("query", query)
            filters.type?.let { put("type", it.wire) }
            filters.region?.let { put("region", it.wire) }
            filters.countryCode?.let { put("countryCode", it) }
            filters.audience?.let { put("audienceClassification", it.wire) }
            filters.status?.let { put("status", it.wire) }
            filters.closed.wire?.let { put("closedFilter", it) }
        }
        return http.get("/parks", PageDto.serializer(), parameters, language) { dto ->
            require(dto.data.size <= PAGE_SIZE)
            val parks = dto.data.map { it.toDomain() }
            require(parks.map { it.id }.distinct().size == parks.size)
            val meta = dto.pagination
            require(meta?.currentPage == null || meta.currentPage == page)
            require(meta?.totalPages == null || meta.totalPages >= 0)
            ParkPage(parks, page, meta?.totalPages)
        }
    }

    override suspend fun detail(id: String): CatalogResult<ParkDetail> {
        if (!safeId.matches(id)) return CatalogResult.InvalidResponse
        return http.get("/parks/$id/detail-summary", DetailDto.serializer(), language = language) { dto ->
            val park = dto.park.toDomain()
            require(park.id.equals(id, ignoreCase = true))
            val s = dto.stats
            val counts = listOf(s?.attractionCount, s?.showCount, s?.restaurantCount, s?.shopCount)
            require(counts.all { it == null || it >= 0 })
            val image = dto.mainImage?.let { candidate ->
                val imageId = candidate.id?.takeIf { it.isNotBlank() } ?: return@let null
                imageUrl(imageId)?.let { url -> ParkImage(imageId, url, selectLocalized(candidate.altTexts)) }
            }
            ParkDetail(park, s?.attractionCount, s?.showCount, s?.restaurantCount, s?.shopCount,
                mainImage = image, hasCurrentPricing = dto.hasCurrentPricing)
        }
    }

    override suspend fun search(query: String, category: SearchCategory?, page: Int): CatalogResult<SearchPage> {
        require(page in 1..100000 && query.length <= 80)
        val parameters = buildMap {
            put("page", page.toString())
            put("size", PAGE_SIZE.toString())
            if (query.isNotBlank()) put("query", query)
            // The "everything" mode (no category) always names the full
            // category set: the contract requires a term or a category,
            // and with a term the set changes nothing — the server
            // already orders the mixed stream parks first, then items.
            put("categories", category?.wire ?: ALL_SEARCH_CATEGORIES)
        }
        return http.get("/search", SearchPageDto.serializer(), parameters, language) { dto ->
            require(dto.data.size <= PAGE_SIZE)
            val hits = dto.data.map { it.toDomain() }
            val meta = dto.pagination
            require(meta?.currentPage == null || meta.currentPage == page)
            require(meta?.totalPages == null || meta.totalPages >= 0)
            SearchPage(hits, page, meta?.totalPages)
        }
    }

    override suspend fun standalone(id: String): CatalogResult<StandaloneAttraction> {
        if (!safeId.matches(id)) return CatalogResult.InvalidResponse
        return http.get("/standalone-attractions/$id", StandaloneDto.serializer(), language = language) { dto ->
            require(dto.isVisible && dto.id != null && safeId.matches(dto.id))
            require(dto.id.equals(id, ignoreCase = true) && !dto.name.isNullOrBlank())
            val plainDescription = selectLocalized(dto.descriptions)
                ?.let { richTextToPlainText(it) }?.takeIf { it.isNotBlank() }
            StandaloneAttraction(
                id = dto.id,
                name = dto.name,
                type = dto.type,
                subtype = dto.subtype,
                city = dto.city,
                countryCode = dto.countryCode,
                websiteUrl = dto.websiteUrl?.takeIf {
                    it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true)
                },
                description = plainDescription,
            )
        }
    }

    /** One calendar consultation; a 404 means the park has no schedule
     * document at all and becomes the empty content state (R4). */
    private suspend fun fetchOpeningHours(
        parkId: String, fromEpochDays: Long, toEpochDays: Long,
    ): CatalogResult<ParkOpeningHours> {
        val parameters = mapOf(
            "from" to VisitLocalDate.fromEpochDays(fromEpochDays),
            "to" to VisitLocalDate.fromEpochDays(toEpochDays),
        )
        val result = http.get("/parks/$parkId/opening-hours", OpeningHoursDto.serializer(), parameters, language) { dto ->
            dto.toDomain(parkId)
        }
        return if (result is CatalogResult.HttpError && result.status == 404) {
            CatalogResult.Data(ParkOpeningHours.empty(parkId))
        } else result
    }

    override suspend fun openingHours(parkId: String): CatalogResult<ParkOpeningHours> {
        if (!safeId.matches(parkId)) return CatalogResult.InvalidResponse
        // A bounded window around today (UTC): yesterday for late-evening
        // arrivals, four weeks ahead for planning. The park calendar itself
        // is expressed in the park's own time zone by the contract.
        val today = VisitLocalDate.epochDaysOf(todayUtc())
        val near = fetchOpeningHours(parkId, today - 1, today + 28)
        val nearData = near as? CatalogResult.Data ?: return near
        if (nearData.value.days.isNotEmpty() || nearData.value.weeklyRules.isNotEmpty()) return near
        // The near window is empty: that alone does not mean the park has
        // published nothing. A seasonal park between seasons has a past
        // season and possibly a published next one beyond the four weeks.
        // One widened consultation (a year each way; a full season is a
        // few dozen kilobytes) separates the three honest states: next
        // opening known, season over with hours on record, or no hours
        // published at all (recipe fix, IMP-037).
        val wide = fetchOpeningHours(parkId, today - 371, today + 371)
        val wideData = wide as? CatalogResult.Data ?: return wide
        val todayText = todayUtc()
        val nextOpening = wideData.value.days
            .filter { it.state == OpeningDayState.OPEN && it.localDate >= todayText }
            .minByOrNull { it.localDate }
        return CatalogResult.Data(nearData.value.copy(
            timeZoneId = nearData.value.timeZoneId ?: wideData.value.timeZoneId,
            sourceUrl = nearData.value.sourceUrl ?: wideData.value.sourceUrl,
            nextOpening = nextOpening,
            hasPublishedHours = nearData.value.hasPublishedHours || wideData.value.hasPublishedHours,
        ))
    }

    override suspend fun pricing(parkId: String): CatalogResult<ParkPricing> {
        if (!safeId.matches(parkId)) return CatalogResult.InvalidResponse
        val result = http.get("/parks/$parkId/pricing", PricingDto.serializer(), language = language) { dto ->
            dto.toDomain(parkId)
        }
        return if (result is CatalogResult.HttpError && result.status == 404) {
            CatalogResult.Data(ParkPricing.empty(parkId))
        } else result
    }

    override suspend fun parkItems(parkId: String, page: Int): CatalogResult<ParkItemPage> {
        if (!safeId.matches(parkId)) return CatalogResult.InvalidResponse
        require(page in 1..100000)
        val parameters = mapOf("page" to page.toString(), "size" to PAGE_SIZE.toString())
        return http.get("/park-items/park/$parkId", ItemPageDto.serializer(), parameters, language) { dto ->
            require(dto.data.size <= PAGE_SIZE)
            val items = dto.data.filter { it.isVisible }.map { it.toSummary() }
            require(items.map { it.id }.distinct().size == items.size)
            val meta = dto.pagination
            require(meta?.currentPage == null || meta.currentPage == page)
            require(meta?.totalPages == null || meta.totalPages >= 0)
            ParkItemPage(items, page, meta?.totalPages)
        }
    }

    override suspend fun parkItem(id: String): CatalogResult<ParkItem> {
        if (!safeId.matches(id)) return CatalogResult.InvalidResponse
        return http.get("/park-items/$id", ItemDto.serializer(), language = language) { dto ->
            require(dto.isVisible && dto.id != null && safeId.matches(dto.id))
            require(dto.id.equals(id, ignoreCase = true) && !dto.name.isNullOrBlank())
            require(dto.parkId != null && safeId.matches(dto.parkId))
            val plainDescription = selectLocalized(dto.descriptions)
                ?.let { richTextToPlainText(it) }?.takeIf { it.isNotBlank() }
            ParkItem(
                id = dto.id,
                parkId = dto.parkId,
                name = dto.name,
                category = dto.category,
                type = dto.type,
                subtype = dto.subtype?.takeIf { it.isNotBlank() },
                description = plainDescription,
                facts = dto.attractionDetails?.toDomain(),
                mainImageId = dto.mainImageId?.takeIf { safeId.matches(it) },
            )
        }
    }

    override suspend fun mapPoints(query: String): CatalogResult<List<ParkMapPoint>> {
        require(query.length <= 80)
        val parameters = if (query.isBlank()) emptyMap() else mapOf("query" to query)
        return http.get("/parks/map-visible", ListSerializer(MapPointDto.serializer()), parameters, language) { dtos ->
            require(dtos.size <= MAX_MAP_POINTS)
            val points = dtos.map { it.toDomain() }
            require(points.map { it.id }.distinct().size == points.size)
            points
        }
    }

    override suspend fun geoSearch(
        latitude: Double, longitude: Double, radiusKm: Int, page: Int,
    ): CatalogResult<GeoParkPage> {
        require(page in 1..100000)
        val parameters = mapOf(
            "latitude" to latitude.toString(),
            "longitude" to longitude.toString(),
            "radiusKilometers" to radiusKm.toString(),
            "page" to page.toString(),
            "size" to GEO_PAGE_SIZE.toString(),
        )
        val result = http.get("/parks/geo-search", PageDto.serializer(), parameters, language) { dto ->
            require(dto.data.size <= GEO_PAGE_SIZE)
            val parks = dto.data.map { parkDto ->
                val park = parkDto.toDomain()
                require(GeoMath.isValidPosition(parkDto.latitude, parkDto.longitude))
                GeoPark(
                    park, parkDto.latitude, parkDto.longitude,
                    GeoMath.haversineKm(latitude, longitude, parkDto.latitude, parkDto.longitude),
                )
            }
            require(parks.map { it.park.id }.distinct().size == parks.size)
            val meta = dto.pagination
            require(meta?.currentPage == null || meta.currentPage == page)
            require(meta?.totalPages == null || meta.totalPages >= 0)
            GeoParkPage(parks, page, meta?.totalPages)
        }
        // The server answers 404 when no visible park lies in the
        // location at all (application error park.geo-search.empty):
        // for a geographic search that is the honest empty result, not
        // an error state — the radar says "nothing around here" the way
        // the opening-hours route says "nothing published" (IMP-037).
        return if (result is CatalogResult.HttpError && result.status == 404) {
            CatalogResult.Data(GeoParkPage(emptyList(), page, 0))
        } else {
            result
        }
    }

    private fun MapPointDto.toDomain(): ParkMapPoint {
        require(id != null && safeId.matches(id) && !name.isNullOrBlank())
        require(GeoMath.isValidPosition(latitude, longitude))
        return ParkMapPoint(
            id = id,
            name = name,
            city = city?.takeIf { it.isNotBlank() },
            countryCode = countryCode?.takeIf { it.isNotBlank() },
            status = status,
            audienceClassification = audienceClassification,
            latitude = latitude,
            longitude = longitude,
        )
    }
}
