package apf.mobile.infrastructure

import apf.mobile.application.BrowseParks
import apf.mobile.application.CatalogResult
import apf.mobile.application.Environment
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
            val value = assertIs<CatalogResult.Data<apf.mobile.domain.ParkPage>>(BrowseParks(PublicCatalogRepository(c, base)).search(" Fleury & été ", 2)).value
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
            try { assertEquals(CatalogResult.InvalidResponse, PublicCatalogRepository(c, base).parks("", 1)) }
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
            assertEquals(CatalogResult.HttpError(302), PublicCatalogRepository(c, base).parks("", 1))
            assertEquals(CatalogResult.Unconfigured, PublicCatalogRepository(c, Environment.STAGING.baseUrl).parks("", 1))
        } finally { c.close() }
    }
    @Test fun cancellationPropagates() = runTest {
        val c = HttpClient(MockEngine { throw CancellationException("cancelled") }) { configurePublicClient() }
        try { assertFailsWith<CancellationException> { PublicCatalogRepository(c, base).parks("", 1) } }
        finally { c.close() }
    }
    @Test fun offline() = runTest {
        val c = HttpClient(MockEngine { throw IllegalStateException("offline") }) { configurePublicClient() }
        try { assertEquals(CatalogResult.NetworkError, PublicCatalogRepository(c, base).parks("", 1)) }
        finally { c.close() }
    }

    @Test fun publicHttpErrorsRemainDistinctAndNeverDecodeAsSuccess() = runTest {
        for (code in listOf(HttpStatusCode.Unauthorized, HttpStatusCode.Forbidden,
            HttpStatusCode.TooManyRequests, HttpStatusCode.InternalServerError, HttpStatusCode.ServiceUnavailable)) {
            val c = client("""{"type":"about:blank","title":"Erreur","status":${code.value},"detail":"untrusted server text"}""", code)
            try {
                val repo = PublicCatalogRepository(c, base)
                assertEquals(CatalogResult.HttpError(code.value), repo.parks("", 1))
                assertEquals(CatalogResult.HttpError(code.value), repo.detail("park-1"))
            } finally { c.close() }
        }
    }

    @Test fun unicodeNullableAndFutureFieldsAreCompatible() = runTest {
        val c = client("""{"data":[{"id":"park-1","name":"Été – 日本","isVisible":true,"city":null,"countryCode":null,"futureEnum":"NEW_VALUE"}],"pagination":{"currentPage":1,"totalPages":null},"futureProperty":true}""")
        try {
            val value = assertIs<CatalogResult.Data<apf.mobile.domain.ParkPage>>(PublicCatalogRepository(c, base).parks("", 1)).value
            assertEquals("Été – 日本", value.parks.single().name)
            assertNull(value.totalPages)
        } finally { c.close() }
    }

    @Test fun inconsistentPaginationAndNegativeStatisticsAreRejected() = runTest {
        val wrongPage = client("""{"data":[$park],"pagination":{"currentPage":2,"totalPages":3}}""")
        try {
            assertEquals(CatalogResult.InvalidResponse, PublicCatalogRepository(wrongPage, base).parks("", 1))
        } finally { wrongPage.close() }
        val negative = client("""{"park":$park,"stats":{"attractionCount":-1}}""")
        try {
            assertEquals(CatalogResult.InvalidResponse, PublicCatalogRepository(negative, base).detail("park-1"))
        } finally { negative.close() }
    }
}
