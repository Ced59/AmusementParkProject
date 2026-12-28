package apf.mobile.infrastructure

import apf.mobile.application.BrowseParks
import apf.mobile.application.CatalogResult
import apf.mobile.application.Environment
import apf.mobile.infrastructure.contract.ParkDto
import io.ktor.client.plugins.HttpRequestTimeoutException
import kotlinx.serialization.json.Json
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class PublicCatalogTest {
    private val base = "https://amusement-parks.fun/api"
    private val park = """{"id":"park-1","name":"Parc test","isVisible":true,"city":"Ville","countryCode":"FR"}"""
    private fun client(body: String, code: HttpStatusCode = HttpStatusCode.OK, checkRequest: (io.ktor.client.request.HttpRequestData) -> Unit = {}) =
        HttpClient(MockEngine { req ->
            assertEquals(HttpMethod.Get, req.method)
            assertNull(req.headers[HttpHeaders.Authorization])
            assertNull(req.headers[HttpHeaders.Cookie])
            checkRequest(req)
            respond(body, code, headersOf(HttpHeaders.ContentType, "application/json"))
        }) { configurePublicClient() }

    /** Answers the near opening-hours window (from 2026-12-27) and the
     * widened one (from 2025-12-22) with different bodies; today is
     * 2026-12-28 in the widening tests below. */
    private fun twoWindowClient(nearBody: String, wideBody: String) =
        HttpClient(MockEngine { req ->
            assertEquals(HttpMethod.Get, req.method)
            val body = when (req.url.parameters["from"]) {
                "2026-12-27" -> nearBody
                "2025-12-22" -> wideBody
                else -> fail("Unexpected window: ${req.url.parameters["from"]}")
            }
            respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }) { configurePublicClient() }

    @Test fun listAndSearchUsePublicCardContract() = runTest {
        val c = client("""{"data":[$park],"pagination":{"currentPage":2,"totalPages":3}}""") {
            assertEquals("/api/parks", it.url.encodedPath)
            assertEquals("2", it.url.parameters["page"])
            assertEquals("20", it.url.parameters["size"])
            assertEquals("true", it.url.parameters["visibleOnly"])
            assertEquals("true", it.url.parameters["cardView"])
            assertEquals("Fleury & été", it.url.parameters["query"])
        }
        try {
            val value = assertIs<CatalogResult.Data<apf.mobile.domain.ParkPage>>(BrowseParks(PublicCatalogRepository(c, base)).parks(" Fleury & été ", apf.mobile.application.ParkFilters.NONE, 2)).value
            assertEquals("Parc test", value.parks.single().name)
            assertEquals("Ville · FR", value.parks.single().location)
            assertEquals(3, value.totalPages)
        } finally { c.close() }
    }
    @Test fun actualDetailContract() = runTest {
        val c = client("""{"park":$park,"stats":{"attractionCount":25,"shopCount":2}}""") {
            assertEquals("/api/parks/park-1/detail-summary", it.url.encodedPath)
        }
        try {
            val value = assertIs<CatalogResult.Data<apf.mobile.domain.ParkDetail>>(PublicCatalogRepository(c, base).detail("park-1")).value
            assertEquals(25, value.attractions)
            assertNull(value.shows)
            assertEquals(2, value.shops)
        } finally { c.close() }
    }
    @Test fun hiddenInvalidDuplicateAndOversizedAreRejected() = runTest {
        for (body in listOf(
            """{"data":[${park.replace("true", "false")}]}""",
            """{"data":[$park,$park]}""", "<html>error</html>",
            """{"data":[$park]}""" + " ".repeat(524289)
        )) {
            val c = client(body)
            try { assertEquals(CatalogResult.InvalidResponse, PublicCatalogRepository(c, base).parks("", apf.mobile.application.ParkFilters.NONE, 1)) }
            finally { c.close() }
        }
    }
    @Test fun wrongIdentityAndUnsafePathAreRejected() = runTest {
        val c = client("""{"park":$park}""")
        try {
            val repo = PublicCatalogRepository(c, base)
            assertEquals(CatalogResult.InvalidResponse, repo.detail("other"))
            assertEquals(CatalogResult.InvalidResponse, repo.detail("../hidden"))
        } finally { c.close() }
    }
    @Test fun noRedirectAndStagingFailClosed() = runTest {
        val c = client("", HttpStatusCode.Found)
        try {
            assertEquals(CatalogResult.HttpError(302), PublicCatalogRepository(c, base).parks("", apf.mobile.application.ParkFilters.NONE, 1))
            assertEquals(CatalogResult.Unconfigured, PublicCatalogRepository(c, Environment.STAGING.baseUrl).parks("", apf.mobile.application.ParkFilters.NONE, 1))
        } finally { c.close() }
    }
    @Test fun cancellationPropagates() = runTest {
        val c = HttpClient(MockEngine { throw CancellationException("cancelled") }) { configurePublicClient() }
        try { assertFailsWith<CancellationException> { PublicCatalogRepository(c, base).parks("", apf.mobile.application.ParkFilters.NONE, 1) } }
        finally { c.close() }
    }
    @Test fun offline() = runTest {
        val c = HttpClient(MockEngine { throw IllegalStateException("offline") }) { configurePublicClient() }
        try { assertEquals(CatalogResult.NetworkError, PublicCatalogRepository(c, base).parks("", apf.mobile.application.ParkFilters.NONE, 1)) }
        finally { c.close() }
    }

    @Test fun publicHttpErrorsRemainDistinctAndNeverDecodeAsSuccess() = runTest {
        for (code in listOf(HttpStatusCode.Unauthorized, HttpStatusCode.Forbidden,
            HttpStatusCode.TooManyRequests, HttpStatusCode.InternalServerError, HttpStatusCode.ServiceUnavailable)) {
            val c = client("""{"type":"about:blank","title":"Erreur","status":${code.value},"detail":"untrusted server text"}""", code)
            try {
                val repo = PublicCatalogRepository(c, base)
                assertEquals(CatalogResult.HttpError(code.value), repo.parks("", apf.mobile.application.ParkFilters.NONE, 1))
                assertEquals(CatalogResult.HttpError(code.value), repo.detail("park-1"))
            } finally { c.close() }
        }
    }

    @Test fun unicodeNullableAndFutureFieldsAreCompatible() = runTest {
        val c = client("""{"data":[{"id":"park-1","name":"Été – 日本","isVisible":true,"city":null,"countryCode":null,"type":"NEW_VALUE","openingDate":"2026-01-02T03:04:05Z"}],"pagination":{"currentPage":1,"totalPages":null},"futureProperty":true}""")
        try {
            val value = assertIs<CatalogResult.Data<apf.mobile.domain.ParkPage>>(PublicCatalogRepository(c, base).parks("", apf.mobile.application.ParkFilters.NONE, 1)).value
            assertEquals("Été – 日本", value.parks.single().name)
            assertNull(value.totalPages)
        } finally { c.close() }
    }

    @Test fun inconsistentPaginationAndNegativeStatisticsAreRejected() = runTest {
        val wrongPage = client("""{"data":[$park],"pagination":{"currentPage":2,"totalPages":3}}""")
        try {
            assertEquals(CatalogResult.InvalidResponse, PublicCatalogRepository(wrongPage, base).parks("", apf.mobile.application.ParkFilters.NONE, 1))
        } finally { wrongPage.close() }
        val negative = client("""{"park":$park,"stats":{"attractionCount":-1}}""")
        try {
            assertEquals(CatalogResult.InvalidResponse, PublicCatalogRepository(negative, base).detail("park-1"))
        } finally { negative.close() }
    }

    @Test fun generatedModelRoundTripPreservesDatesIdsAndUnknownEnums() {
        val json = Json { ignoreUnknownKeys = true }
        val raw = """{"id":"park-1","name":"Été – 日本","isVisible":true,"type":"FuturePark","openingDate":"2026-01-02T03:04:05Z","city":null}"""
        val dto = json.decodeFromString(ParkDto.serializer(), raw)
        assertEquals("FuturePark", dto.type)
        assertEquals("2026-01-02T03:04:05Z", dto.openingDate)
        assertEquals("park-1", dto.id)
        assertEquals(dto, json.decodeFromString(ParkDto.serializer(), json.encodeToString(ParkDto.serializer(), dto)))
    }

    @Test fun localeIsForwardedWhenExplicitlyConfigured() = runTest {
        val c = client("""{"data":[$park]}""") {
            assertEquals("fr-FR", it.headers[HttpHeaders.AcceptLanguage])
        }
        try {
            assertIs<CatalogResult.Data<apf.mobile.domain.ParkPage>>(PublicCatalogRepository(c, base, "fr-FR").parks("", apf.mobile.application.ParkFilters.NONE, 1))
        } finally { c.close() }
    }

    @Test fun problemDetailsIsBoundedAndStatusRemainsAuthoritative() = runTest {
        for ((body, expected) in listOf(
            """{"status":429,"detail":"do not propagate","traceId":"private"}""" to true,
            """{"status":200}""" to false,
            "invalid" to false,
            """{"status":429}""" + " ".repeat(8193) to false
        )) {
            val c = HttpClient(MockEngine {
                respond(body, HttpStatusCode.TooManyRequests, headersOf(HttpHeaders.ContentType, "application/problem+json"))
            }) { configurePublicClient() }
            try {
                assertEquals(CatalogResult.HttpError(429, expected), PublicCatalogRepository(c, base).parks("", apf.mobile.application.ParkFilters.NONE, 1))
            } finally { c.close() }
        }
    }

    @Test fun retryAfterIsBoundedAndNeverTriggersAnotherRequest() = runTest {
        for ((header, expected) in listOf("60" to 60L, "0" to 0L, "-1" to null, "86401" to null, "garbage" to null)) {
            var requests = 0
            val c = HttpClient(MockEngine {
                requests++
                respond("", HttpStatusCode.TooManyRequests, headersOf(HttpHeaders.RetryAfter, header))
            }) { configurePublicClient() }
            try {
                assertEquals(CatalogResult.HttpError(429, retryAfterSeconds = expected), PublicCatalogRepository(c, base).parks("", apf.mobile.application.ParkFilters.NONE, 1))
                assertEquals(1, requests)
            } finally { c.close() }
        }
    }

    @Test fun timeoutMapsToNetworkError() = runTest {
        val c = HttpClient(MockEngine { req -> throw HttpRequestTimeoutException(req.url.toString(), 15L) }) { configurePublicClient() }
        try { assertEquals(CatalogResult.NetworkError, PublicCatalogRepository(c, base).parks("", apf.mobile.application.ParkFilters.NONE, 1)) }
        finally { c.close() }
    }

    @Test fun parkFiltersUseTheDocumentedWireParameters() = runTest {
        val filters = apf.mobile.application.ParkFilters(
            type = apf.mobile.application.ParkTypeFilter.ZOO,
            region = apf.mobile.application.WorldRegionFilter.NORTH_AMERICA,
            countryCode = "fr",
            audience = apf.mobile.application.AudienceFilter.REGIONAL,
            status = apf.mobile.application.ParkStatusFilter.OPERATING,
            closed = apf.mobile.application.ClosedFilter.ALL,
        )
        val c = client("""{"data":[$park],"pagination":{"currentPage":1,"totalPages":1}}""") {
            assertEquals("Zoo", it.url.parameters["type"])
            assertEquals("north-america", it.url.parameters["region"])
            // BrowseParks normalizes the country code before the request.
            assertEquals("FR", it.url.parameters["countryCode"])
            assertEquals("Regional", it.url.parameters["audienceClassification"])
            assertEquals("Operating", it.url.parameters["status"])
            assertEquals("all", it.url.parameters["closedFilter"])
        }
        try {
            val value = assertIs<CatalogResult.Data<apf.mobile.domain.ParkPage>>(
                BrowseParks(PublicCatalogRepository(c, base)).parks("", filters, 1)).value
            assertEquals(1, value.parks.size)
        } finally { c.close() }
        // Default filters send no filter parameter at all (server defaults).
        val plain = client("""{"data":[$park]}""") {
            assertNull(it.url.parameters["type"])
            assertNull(it.url.parameters["region"])
            assertNull(it.url.parameters["countryCode"])
            assertNull(it.url.parameters["audienceClassification"])
            assertNull(it.url.parameters["status"])
            assertNull(it.url.parameters["closedFilter"])
        }
        try {
            assertIs<CatalogResult.Data<apf.mobile.domain.ParkPage>>(
                PublicCatalogRepository(plain, base).parks("", apf.mobile.application.ParkFilters.NONE, 1))
        } finally { plain.close() }
    }

    @Test fun invalidCountryCodeIsDroppedByTheUseCase() = runTest {
        val c = client("""{"data":[$park]}""") {
            assertNull(it.url.parameters["countryCode"])
        }
        try {
            assertIs<CatalogResult.Data<apf.mobile.domain.ParkPage>>(
                BrowseParks(PublicCatalogRepository(c, base)).parks("", apf.mobile.application.ParkFilters(countryCode = "FRA"), 1))
        } finally { c.close() }
    }

    @Test fun parkWireEnumsArePreserved() = runTest {
        val body = """{"data":[{"id":"park-1","name":"Parc test","isVisible":true,"type":"WaterPark","status":"TemporarilyClosed","audienceClassification":"National"}],"pagination":{"currentPage":1,"totalPages":1}}"""
        val c = client(body)
        try {
            val park = assertIs<CatalogResult.Data<apf.mobile.domain.ParkPage>>(
                PublicCatalogRepository(c, base).parks("", apf.mobile.application.ParkFilters.NONE, 1)).value.parks.single()
            assertEquals("WaterPark", park.type)
            assertEquals("TemporarilyClosed", park.status)
            assertEquals("National", park.audienceClassification)
        } finally { c.close() }
    }

    @Test fun globalSearchMapsEveryHitKind() = runTest {
        val body = """{"data":[
            {"originalId":"park_park-1","category":"park","resourceType":"Park","title":"Parc test","parkStatus":"Operating","attractionCount":12},
            {"originalId":"standaloneAttraction_lieu-1","category":"standaloneAttraction","resourceType":"StandaloneAttraction","title":"Grande roue","city":"Lille","countryCode":"FR"},
            {"originalId":"parkItem_item-1","category":"Attraction","resourceType":"ParkItem","title":"Montagne russe","parentParkId":"park-1","parentParkName":"Parc test"},
            {"originalId":"manufacturer_maker-1","category":"manufacturers","resourceType":"Manufacturer","title":"Constructeur"}
        ],"pagination":{"currentPage":1,"totalPages":2}}"""
        val c = client(body) {
            assertEquals("/api/search", it.url.encodedPath)
            assertEquals("tour", it.url.parameters["query"])
            // The "everything" mode names the full category set of the
            // contract (recipe fix, IMP-037).
            assertEquals("park,parkItem,standaloneAttraction,operator,manufacturer,founder",
                it.url.parameters["categories"])
        }
        try {
            val page = assertIs<CatalogResult.Data<apf.mobile.domain.SearchPage>>(
                PublicCatalogRepository(c, base).search("tour", null, 1)).value
            assertEquals(2, page.totalPages)
            assertEquals(apf.mobile.domain.SearchTargetKind.PARK, page.hits[0].kind)
            assertEquals("park-1", page.hits[0].id)
            assertEquals("Operating", page.hits[0].parkStatus)
            assertEquals(12, page.hits[0].attractionCount)
            assertEquals(apf.mobile.domain.SearchTargetKind.STANDALONE, page.hits[1].kind)
            assertEquals("lieu-1", page.hits[1].id)
            assertEquals("Lille · FR", page.hits[1].location)
            assertEquals(apf.mobile.domain.SearchTargetKind.PARK_ITEM, page.hits[2].kind)
            assertEquals("park-1", page.hits[2].parentParkId)
            assertEquals(apf.mobile.domain.SearchTargetKind.OTHER, page.hits[3].kind)
        } finally { c.close() }
    }

    @Test fun globalSearchSendsTheCategoryAndBrowsesEverythingWithoutATerm() = runTest {
        val categorized = client("""{"data":[],"pagination":{"currentPage":1,"totalPages":0}}""") {
            assertEquals("standaloneAttraction", it.url.parameters["categories"])
            assertNull(it.url.parameters["query"])
        }
        try {
            assertIs<CatalogResult.Data<apf.mobile.domain.SearchPage>>(
                PublicCatalogRepository(categorized, base)
                    .search("", apf.mobile.application.SearchCategory.STANDALONE, 1))
        } finally { categorized.close() }
        // Without a term, the "everything" mode stays legal by naming the
        // full category set — the contract's term-or-category rule is met
        // by the categories (recipe fix, IMP-037).
        val everything = client("""{"data":[],"pagination":{"currentPage":1,"totalPages":0}}""") {
            assertEquals("park,parkItem,standaloneAttraction,operator,manufacturer,founder",
                it.url.parameters["categories"])
            assertNull(it.url.parameters["query"])
        }
        try {
            val repo = PublicCatalogRepository(everything, base)
            assertIs<CatalogResult.Data<apf.mobile.domain.SearchPage>>(repo.search(" ", null, 1))
            assertIs<CatalogResult.Data<apf.mobile.domain.SearchPage>>(
                BrowseParks(repo).globalSearch("", null, 1))
        } finally { everything.close() }
    }

    @Test fun standaloneDetailUsesItsOwnContract() = runTest {
        val body = """{"id":"lieu-1","name":"Grande roue de Lille","isVisible":true,"type":"ObservationRide","subtype":"Grande roue","city":"Lille","countryCode":"FR","websiteUrl":"https://example.invalid/roue","descriptions":[{"languageCode":"en","value":"A big wheel."},{"languageCode":"fr","value":"Une grande roue."}]}"""
        val c = client(body) {
            assertEquals("/api/standalone-attractions/lieu-1", it.url.encodedPath)
        }
        try {
            val place = assertIs<CatalogResult.Data<apf.mobile.domain.StandaloneAttraction>>(
                PublicCatalogRepository(c, base, "fr").standalone("lieu-1")).value
            assertEquals("Grande roue de Lille", place.name)
            assertEquals("ObservationRide", place.type)
            assertEquals("Une grande roue.", place.description)
            assertEquals("https://example.invalid/roue", place.websiteUrl)
            assertEquals("Lille · FR", place.location)
        } finally { c.close() }
    }

    @Test fun standaloneDescriptionMatchesRegionalLanguageTag() = runTest {
        val body = """{"id":"lieu-1","name":"Grande roue de Lille","isVisible":true,"type":"ObservationRide","descriptions":[{"languageCode":"en","value":"A big wheel."},{"languageCode":"fr","value":"Une grande roue."}]}"""
        val c = client(body)
        try {
            val place = assertIs<CatalogResult.Data<apf.mobile.domain.StandaloneAttraction>>(
                PublicCatalogRepository(c, base, "fr-CA").standalone("lieu-1")).value
            assertEquals("Une grande roue.", place.description)
        } finally { c.close() }
    }

    @Test fun standaloneDescriptionConvertsRichTextToPlainText() = runTest {
        val body = """{"id":"lieu-1","name":"Grande roue de Lille","isVisible":true,"type":"ObservationRide","descriptions":[{"languageCode":"fr","value":"<p>Une <strong>grande</strong> roue &amp; un manège.</p><p>Ouverte &#224; tous&nbsp;!</p>"}]}"""
        val c = client(body)
        try {
            val place = assertIs<CatalogResult.Data<apf.mobile.domain.StandaloneAttraction>>(
                PublicCatalogRepository(c, base, "fr").standalone("lieu-1")).value
            assertEquals("Une grande roue & un manège.\n\nOuverte à tous !", place.description)
        } finally { c.close() }
    }

    @Test fun standaloneRejectsHiddenWrongIdentityUnsafeIdAndNonHttpWebsite() = runTest {
        val hidden = client("""{"id":"lieu-1","name":"Lieu","isVisible":false,"type":"Attraction"}""")
        try { assertEquals(CatalogResult.InvalidResponse, PublicCatalogRepository(hidden, base).standalone("lieu-1")) }
        finally { hidden.close() }
        val wrong = client("""{"id":"lieu-2","name":"Lieu","isVisible":true,"type":"Attraction"}""")
        try { assertEquals(CatalogResult.InvalidResponse, PublicCatalogRepository(wrong, base).standalone("lieu-1")) }
        finally { wrong.close() }
        val ftp = client("""{"id":"lieu-1","name":"Lieu","isVisible":true,"type":"Attraction","websiteUrl":"ftp://example.invalid"}""")
        try {
            val place = assertIs<CatalogResult.Data<apf.mobile.domain.StandaloneAttraction>>(
                PublicCatalogRepository(ftp, base).standalone("lieu-1")).value
            assertNull(place.websiteUrl)
        } finally { ftp.close() }
        val c = client("""{}""")
        try {
            val repo = PublicCatalogRepository(c, base)
            assertEquals(CatalogResult.InvalidResponse, repo.standalone("../hidden"))
        } finally { c.close() }
        val missing = client("""{"type":"about:blank","title":"Not Found","status":404}""", HttpStatusCode.NotFound)
        try { assertEquals(CatalogResult.HttpError(404), PublicCatalogRepository(missing, base).standalone("lieu-9")) }
        finally { missing.close() }
    }

    @Test fun detailProjectsMainImageAndPricingFlag() = runTest {
        val body = """{"park":$park,"stats":{"attractionCount":25},"hasCurrentPricing":true,"mainImage":{"id":"img-1","altTexts":[{"languageCode":"en","value":"Aerial view"},{"languageCode":"fr","value":"Vue aérienne"}]}}"""
        val c = client(body)
        try {
            val value = assertIs<CatalogResult.Data<apf.mobile.domain.ParkDetail>>(
                PublicCatalogRepository(c, base, "fr").detail("park-1")).value
            assertTrue(value.hasCurrentPricing)
            assertEquals("img-1", value.mainImage?.id)
            assertEquals("https://amusement-parks.fun/api/images/binary/img-1", value.mainImage?.url)
            assertEquals("Vue aérienne", value.mainImage?.altText)
        } finally { c.close() }
    }

    @Test fun openingHoursUsesBoundedWindowAndMapsDayStates() = runTest {
        val body = """{"parkId":"park-1","timeZoneId":"Europe/Paris","fromDate":"2026-12-27","toDate":"2027-01-25","days":[
            {"localDate":"2026-12-28","isClosed":false,"isDefined":true,"labels":[],"reasons":[],"timeRanges":[{"opensAt":"09:00","closesAt":"18:00","closesNextDay":false,"lastAdmissionAt":"17:00","lastAdmissionNextDay":false}]},
            {"localDate":"2026-12-29","isClosed":true,"isDefined":true,"labels":[],"reasons":[],"timeRanges":[]},
            {"localDate":"2026-12-30","isClosed":false,"isDefined":false,"labels":[],"reasons":[],"timeRanges":[]}],
            "weeklyRules":[{"daysOfWeek":["Saturday","Sunday"],"isClosed":false,"labels":[],"reasons":[],"timeRanges":[{"opensAt":"10:00","closesAt":"19:00","closesNextDay":false}]}]}"""
        val c = client(body) {
            assertEquals("/api/parks/park-1/opening-hours", it.url.encodedPath)
            assertEquals("2026-12-27", it.url.parameters["from"])
            assertEquals("2027-01-25", it.url.parameters["to"])
        }
        try {
            val hours = assertIs<CatalogResult.Data<apf.mobile.domain.ParkOpeningHours>>(
                PublicCatalogRepository(c, base, todayUtc = { "2026-12-28" }).openingHours("park-1")).value
            assertEquals("Europe/Paris", hours.timeZoneId)
            assertEquals(apf.mobile.domain.OpeningDayState.OPEN, hours.days[0].state)
            assertEquals("09:00", hours.days[0].ranges.single().opensAt)
            assertEquals("17:00", hours.days[0].ranges.single().lastAdmissionAt)
            assertEquals(apf.mobile.domain.OpeningDayState.CLOSED, hours.days[1].state)
            // An undefined day is unknown, never closed (MOB-EXP-07).
            assertEquals(apf.mobile.domain.OpeningDayState.UNKNOWN, hours.days[2].state)
            assertEquals(listOf("Saturday", "Sunday"), hours.weeklyRules.single().daysOfWeek)
        } finally { c.close() }
    }

    @Test fun openingHoursAndPricing404BecomeEmptyContentStates() = runTest {
        val c = client("""{"type":"about:blank","title":"Not Found","status":404}""", HttpStatusCode.NotFound)
        try {
            val repo = PublicCatalogRepository(c, base)
            val hours = assertIs<CatalogResult.Data<apf.mobile.domain.ParkOpeningHours>>(repo.openingHours("park-1")).value
            assertTrue(hours.days.isEmpty() && hours.weeklyRules.isEmpty())
            val pricing = assertIs<CatalogResult.Data<apf.mobile.domain.ParkPricing>>(repo.pricing("park-1")).value
            assertTrue(pricing.offers.isEmpty() && pricing.creditOffers.isEmpty())
            assertEquals(CatalogResult.InvalidResponse, repo.openingHours("../hidden"))
            assertEquals(CatalogResult.InvalidResponse, repo.pricing("../hidden"))
        } finally { c.close() }
    }

    @Test fun openingHoursWidensToTheNextOpeningWhenTheNearWindowIsEmpty() = runTest {
        val near = """{"parkId":"park-1","timeZoneId":"Europe/Paris","fromDate":"2026-12-27","toDate":"2027-01-25","days":[],"weeklyRules":[]}"""
        val wide = """{"parkId":"park-1","timeZoneId":"Europe/Paris","fromDate":"2025-12-22","toDate":"2028-01-03","days":[
            {"localDate":"2026-11-01","isClosed":false,"isDefined":true,"labels":[],"reasons":[],"timeRanges":[{"opensAt":"10:00","closesAt":"18:00","closesNextDay":false}]},
            {"localDate":"2027-04-01","isClosed":true,"isDefined":true,"labels":[],"reasons":[],"timeRanges":[]},
            {"localDate":"2027-04-03","isClosed":false,"isDefined":true,"labels":[],"reasons":[],"timeRanges":[{"opensAt":"10:30","closesAt":"18:00","closesNextDay":false}]},
            {"localDate":"2027-04-04","isClosed":false,"isDefined":true,"labels":[],"reasons":[],"timeRanges":[{"opensAt":"10:30","closesAt":"18:00","closesNextDay":false}]}],
            "weeklyRules":[]}"""
        val c = twoWindowClient(near, wide)
        try {
            val hours = assertIs<CatalogResult.Data<apf.mobile.domain.ParkOpeningHours>>(
                PublicCatalogRepository(c, base, todayUtc = { "2026-12-28" }).openingHours("park-1")).value
            // The detailed near window itself stays empty; the widened
            // consultation only adds the honest next-opening state.
            assertTrue(hours.days.isEmpty() && hours.weeklyRules.isEmpty())
            assertEquals("2027-04-03", hours.nextOpening?.localDate)
            assertEquals("10:30", hours.nextOpening?.ranges?.single()?.opensAt)
            assertTrue(hours.hasPublishedHours)
            assertEquals("Europe/Paris", hours.timeZoneId)
        } finally { c.close() }
    }

    @Test fun openingHoursReportsAFinishedSeasonWhenOnlyPastHoursExist() = runTest {
        val near = """{"parkId":"park-1","timeZoneId":"Europe/Paris","fromDate":"2026-12-27","toDate":"2027-01-25","days":[],"weeklyRules":[]}"""
        val wide = """{"parkId":"park-1","timeZoneId":"Europe/Paris","fromDate":"2025-12-22","toDate":"2028-01-03","days":[
            {"localDate":"2026-10-31","isClosed":true,"isDefined":true,"labels":[],"reasons":[],"timeRanges":[]},
            {"localDate":"2026-11-01","isClosed":false,"isDefined":true,"labels":[],"reasons":[],"timeRanges":[{"opensAt":"10:00","closesAt":"18:00","closesNextDay":false}]}],
            "weeklyRules":[]}"""
        val c = twoWindowClient(near, wide)
        try {
            val hours = assertIs<CatalogResult.Data<apf.mobile.domain.ParkOpeningHours>>(
                PublicCatalogRepository(c, base, todayUtc = { "2026-12-28" }).openingHours("park-1")).value
            assertNull(hours.nextOpening)
            assertTrue(hours.hasPublishedHours)
        } finally { c.close() }
    }

    @Test fun openingHoursTrustsTheServerBoundsWhenEveryWindowIsEmpty() = runTest {
        // The published season is older than even the widened window, so
        // no day ever comes back — but the response still carries the
        // bounds of the whole schedule (Codex review): the park HAS
        // published hours, its season is simply over.
        val near = """{"parkId":"park-1","timeZoneId":"Europe/Paris","fromDate":"2026-12-27","toDate":"2027-01-25","firstDate":"2025-04-05","lastDate":"2025-11-02","days":[],"weeklyRules":[]}"""
        val wide = """{"parkId":"park-1","timeZoneId":"Europe/Paris","fromDate":"2025-12-22","toDate":"2028-01-03","firstDate":"2025-04-05","lastDate":"2025-11-02","days":[],"weeklyRules":[]}"""
        val c = twoWindowClient(near, wide)
        try {
            val hours = assertIs<CatalogResult.Data<apf.mobile.domain.ParkOpeningHours>>(
                PublicCatalogRepository(c, base, todayUtc = { "2026-12-28" }).openingHours("park-1")).value
            assertNull(hours.nextOpening)
            assertTrue(hours.hasPublishedHours)
        } finally { c.close() }
    }

    @Test fun openingHoursStaysUnpublishedWhenNoHoursExistAtAll() = runTest {
        val empty = """{"parkId":"park-1","timeZoneId":"Europe/Paris","fromDate":"2026-12-27","toDate":"2027-01-25","days":[],"weeklyRules":[]}"""
        val c = twoWindowClient(empty, empty)
        try {
            val hours = assertIs<CatalogResult.Data<apf.mobile.domain.ParkOpeningHours>>(
                PublicCatalogRepository(c, base, todayUtc = { "2026-12-28" }).openingHours("park-1")).value
            assertNull(hours.nextOpening)
            assertFalse(hours.hasPublishedHours)
        } finally { c.close() }
    }

    @Test fun pricingMapsOffersModesAndCredits() = runTest {
        val body = """{"parkId":"park-1","currencyCode":"EUR",
            "admissionOffers":[{"id":"offer-adult","labels":[{"languageCode":"fr","value":"Adulte"},{"languageCode":"en","value":"Adult"}],"audienceCategory":"Adult","onlinePrice":{"mode":"Fixed","amount":42.5},"gatePrice":{"mode":"Fixed","amount":45.0},"validFrom":"2026-04-01","validTo":"2026-11-02","conditions":[{"languageCode":"en","value":"Non-refundable"}]}],
            "annualPasses":[{"id":"offer-pass","names":[{"languageCode":"en","value":"Gold pass"}],"onlinePrice":{"mode":"Range","minimumAmount":99.0,"maximumAmount":129.0}}],
            "parkingOffers":[{"id":"offer-parking","labels":[{"languageCode":"en","value":"Car park"}],"gatePrice":{"mode":"Dynamic"}}],
            "creditOffers":[{"id":"offer-credits","labels":[{"languageCode":"en","value":"Game credits"}],"quantity":10,"unitCode":"credit","prices":{"onlinePrice":8.0,"gatePrice":10.0}}],
            "notes":[]}"""
        val c = client(body) {
            assertEquals("/api/parks/park-1/pricing", it.url.encodedPath)
        }
        try {
            val pricing = assertIs<CatalogResult.Data<apf.mobile.domain.ParkPricing>>(
                PublicCatalogRepository(c, base, "en").pricing("park-1")).value
            assertEquals("EUR", pricing.currencyCode)
            assertEquals(3, pricing.offers.size)
            val admission = pricing.offers[0]
            assertEquals("offer-adult", admission.id)
            assertEquals(apf.mobile.domain.PriceOfferKind.ADMISSION, admission.kind)
            assertEquals("Adult", admission.label)
            assertEquals("Adult", admission.audienceCategory)
            assertEquals(42.5, admission.onlinePrice?.amount)
            assertEquals(listOf("Non-refundable"), admission.conditions)
            val pass = pricing.offers[1]
            assertEquals(apf.mobile.domain.PriceOfferKind.ANNUAL_PASS, pass.kind)
            assertEquals("Range", pass.onlinePrice?.mode)
            assertEquals(99.0, pass.onlinePrice?.minimum)
            assertEquals(129.0, pass.onlinePrice?.maximum)
            val parking = pricing.offers[2]
            assertEquals(apf.mobile.domain.PriceOfferKind.PARKING, parking.kind)
            assertEquals("Dynamic", parking.gatePrice?.mode)
            assertNull(parking.gatePrice?.amount)
            val credit = pricing.creditOffers.single()
            assertEquals("offer-credits", credit.id)
            assertEquals(10, credit.quantity)
            assertEquals(8.0, credit.onlinePrice?.amount)
            assertEquals(10.0, credit.gatePrice?.amount)
        } finally { c.close() }
    }

    @Test fun parkItemsMapsVisibleSummariesAndPagination() = runTest {
        val body = """{"data":[
            {"id":"item-1","parkId":"park-1","name":"Grand huit","isVisible":true,"category":"Attraction","type":"RollerCoaster"},
            {"id":"item-2","parkId":"park-1","name":"Caché","isVisible":false,"category":"Attraction","type":"FlatRide"}],
            "pagination":{"currentPage":1,"totalPages":2}}"""
        val c = client(body) {
            assertEquals("/api/park-items/park/park-1", it.url.encodedPath)
            assertEquals("1", it.url.parameters["page"])
            assertEquals("20", it.url.parameters["size"])
        }
        try {
            val page = assertIs<CatalogResult.Data<apf.mobile.domain.ParkItemPage>>(
                PublicCatalogRepository(c, base).parkItems("park-1", 1)).value
            assertEquals(listOf("item-1"), page.items.map { it.id })
            assertEquals("RollerCoaster", page.items.single().type)
            assertEquals(2, page.totalPages)
        } finally { c.close() }
    }

    @Test fun parkItemMapsFactsConditionsAndPlainDescription() = runTest {
        val body = """{"id":"item-1","parkId":"park-1","name":"Grand huit","isVisible":true,"category":"Attraction","type":"RollerCoaster",
            "descriptions":[{"languageCode":"en","value":"<p>A big coaster.</p>"}],
            "attractionDetails":{"heightInMeters":42.0,"speedInKmH":96.5,"inversionCount":4,
              "accessConditions":[
                {"type":"MinHeight","value":140.0,"unit":"Centimeter","requiresAccompaniment":false},
                {"type":"MinHeightAccompanied","value":120.0,"unit":"Centimeter","requiresAccompaniment":true,"minimumCompanionAge":16}]},
            "mainImageId":"img-9"}"""
        val c = client(body) {
            assertEquals("/api/park-items/item-1", it.url.encodedPath)
        }
        try {
            val item = assertIs<CatalogResult.Data<apf.mobile.domain.ParkItem>>(
                PublicCatalogRepository(c, base, "en").parkItem("item-1")).value
            assertEquals("park-1", item.parkId)
            assertEquals("A big coaster.", item.description)
            assertEquals("img-9", item.mainImageId)
            val facts = item.facts!!
            assertEquals(42.0, facts.heightMeters)
            assertEquals(96.5, facts.speedKmH)
            assertEquals(4, facts.inversionCount)
            assertEquals(2, facts.accessConditions.size)
            assertEquals("MinHeight", facts.accessConditions[0].type)
            assertEquals(140.0, facts.accessConditions[0].value)
            assertEquals("Centimeter", facts.accessConditions[0].unit)
            assertEquals(true, facts.accessConditions[1].requiresAccompaniment)
            assertEquals(16, facts.accessConditions[1].minimumCompanionAge)
        } finally { c.close() }
        val hidden = client("""{"id":"item-1","parkId":"park-1","name":"Caché","isVisible":false}""")
        try { assertEquals(CatalogResult.InvalidResponse, PublicCatalogRepository(hidden, base).parkItem("item-1")) }
        finally { hidden.close() }
        val missing = client("""{"type":"about:blank","title":"Not Found","status":404}""", HttpStatusCode.NotFound)
        try { assertEquals(CatalogResult.HttpError(404), PublicCatalogRepository(missing, base).parkItem("item-9")) }
        finally { missing.close() }
    }

    // IMP-036: the world radar contract — map points and geo-search.
    private val geoPark = """{"id":"park-geo","name":"Parc lointain","isVisible":true,"city":"Lille","countryCode":"FR","latitude":50.6292,"longitude":3.0573}"""
    private val mapPoint = """{"id":"park-geo","name":"Parc lointain","countryCode":"FR","status":"Operating","city":"Lille","latitude":50.6292,"longitude":3.0573}"""

    @Test fun mapPointsUseTheVisiblePointContract() = runTest {
        val c = client("""[$mapPoint]""") {
            assertEquals("/api/parks/map-visible", it.url.encodedPath)
            assertEquals("Lille", it.url.parameters["query"])
        }
        try {
            val points = assertIs<CatalogResult.Data<List<apf.mobile.domain.ParkMapPoint>>>(
                PublicCatalogRepository(c, base).mapPoints("Lille")).value
            val point = points.single()
            assertEquals("park-geo", point.id)
            assertEquals("Lille · FR", point.location)
            assertEquals(50.6292, point.latitude)
            assertEquals("Operating", point.status)
        } finally { c.close() }
        val blank = client("""[]""") {
            assertNull(it.url.parameters["query"])
        }
        try {
            assertEquals(0, assertIs<CatalogResult.Data<List<apf.mobile.domain.ParkMapPoint>>>(
                PublicCatalogRepository(blank, base).mapPoints("")).value.size)
        } finally { blank.close() }
    }

    @Test fun mapPointsRejectInvalidCoordinatesDuplicatesAndOversized() = runTest {
        for (body in listOf(
            """[${mapPoint.replace("50.6292", "91.0")}]""",
            """[${mapPoint.replace("3.0573", "181.0")}]""",
            """[$mapPoint,$mapPoint]""",
            """[${mapPoint.replace("\"park-geo\"", "\"bad id!\"")}]""",
        )) {
            val c = client(body)
            try { assertEquals(CatalogResult.InvalidResponse, PublicCatalogRepository(c, base).mapPoints("")) }
            finally { c.close() }
        }
    }

    @Test fun geoSearchComputesStraightLineDistances() = runTest {
        val c = client("""{"data":[$geoPark],"pagination":{"currentPage":1,"totalPages":1}}""") {
            assertEquals("/api/parks/geo-search", it.url.encodedPath)
            assertEquals("48.8566", it.url.parameters["latitude"])
            assertEquals("2.3522", it.url.parameters["longitude"])
            assertEquals("250", it.url.parameters["radiusKilometers"])
            assertEquals("100", it.url.parameters["size"])
            assertEquals("1", it.url.parameters["page"])
        }
        try {
            val page = assertIs<CatalogResult.Data<apf.mobile.domain.GeoParkPage>>(
                PublicCatalogRepository(c, base).geoSearch(48.8566, 2.3522, 250, 1)).value
            val found = page.parks.single()
            assertEquals("park-geo", found.park.id)
            // Paris -> Lille is about 204 km as the crow flies.
            assertTrue(found.distanceKm in 195.0..215.0, "distance was ${found.distanceKm}")
            assertEquals(1, page.totalPages)
        } finally { c.close() }
    }

    @Test fun geoSearchEmptyAreaIsAnHonestEmptyPage() = runTest {
        // The server answers 404 (park.geo-search.empty) when no visible
        // park lies in the location: the radar shows "nothing around
        // here", not an error.
        val c = client("""{"type":"about:blank","title":"Not Found","status":404}""", HttpStatusCode.NotFound)
        try {
            val page = assertIs<CatalogResult.Data<apf.mobile.domain.GeoParkPage>>(
                PublicCatalogRepository(c, base).geoSearch(0.5, 0.5, 50, 1)).value
            assertTrue(page.parks.isEmpty())
            assertEquals(0, page.totalPages)
        } finally { c.close() }
    }

    @Test fun geoSearchRejectsInvalidParkPositions() = runTest {
        val c = client("""{"data":[${geoPark.replace("50.6292", "91.0")}],"pagination":{"currentPage":1,"totalPages":1}}""")
        try { assertEquals(CatalogResult.InvalidResponse, PublicCatalogRepository(c, base).geoSearch(48.8566, 2.3522, 250, 1)) }
        finally { c.close() }
    }
}
