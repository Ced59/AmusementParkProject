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
            assertNull(it.url.parameters["categories"])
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

    @Test fun globalSearchSendsTheCategoryAndRefusesAnEmptyRequest() = runTest {
        val c = client("""{"data":[],"pagination":{"currentPage":1,"totalPages":0}}""") {
            assertEquals("standaloneAttraction", it.url.parameters["categories"])
            assertNull(it.url.parameters["query"])
        }
        try {
            val repo = PublicCatalogRepository(c, base)
            assertIs<CatalogResult.Data<apf.mobile.domain.SearchPage>>(
                repo.search("", apf.mobile.application.SearchCategory.STANDALONE, 1))
            assertEquals(CatalogResult.InvalidResponse, repo.search(" ", null, 1))
            assertEquals(CatalogResult.InvalidResponse,
                BrowseParks(repo).globalSearch("", null, 1))
        } finally { c.close() }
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
}
