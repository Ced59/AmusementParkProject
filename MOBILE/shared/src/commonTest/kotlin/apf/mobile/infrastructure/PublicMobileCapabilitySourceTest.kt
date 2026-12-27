package apf.mobile.infrastructure

import apf.mobile.application.*
import apf.mobile.domain.ParkPage
import apf.mobile.domain.ParkDetail
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class PublicMobileCapabilitySourceTest {
    private val body = """{"contractVersion":1,"minimumAppVersion":"0.1.0","minimumPackSchema":1,"maximumPackSchema":1,"maintenance":false,"catalogEnabled":true,"ttlSeconds":60,"flags":[{"key":"live","isEnabled":false}]}"""
    private val tag = "\"abc123\""

    @Test fun conditionalReadUsesExactTagAndPreviouslyValidatedBody() = runTest {
        var count = 0
        val client = HttpClient(MockEngine { request ->
            assertEquals("/api/public/mobile-capabilities", request.url.encodedPath)
            assertNull(request.headers[HttpHeaders.Authorization])
            assertNull(request.headers[HttpHeaders.Cookie])
            if (++count == 1) {
                assertNull(request.headers[HttpHeaders.IfNoneMatch])
                respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ETag, tag))
            } else {
                assertEquals(tag, request.headers[HttpHeaders.IfNoneMatch])
                respond("", HttpStatusCode.NotModified, headersOf(HttpHeaders.ETag, tag))
            }
        }) { configurePublicClient() }
        try {
            val source = PublicMobileCapabilitySource(client, "https://example.test/api")
            val initial = assertIs<CatalogResult.Data<CapabilitySnapshot>>(source.read(null)).value
            assertEquals(tag, initial.entityTag)
            assertEquals(initial, assertIs<CatalogResult.Data<CapabilitySnapshot>>(source.read(initial)).value)
            assertEquals(2, count)
        } finally { client.close() }
    }

    @Test fun malformedPolicyAndRateLimitDoNotEnableAnything() = runTest {
        var count = 0
        val client = HttpClient(MockEngine {
            if (++count == 1) respond(body.replace("\"ttlSeconds\":60", "\"ttlSeconds\":999"), HttpStatusCode.OK)
            else respond("", HttpStatusCode.TooManyRequests, headersOf(HttpHeaders.RetryAfter, "30"))
        }) { configurePublicClient() }
        try {
            val source = PublicMobileCapabilitySource(client, "https://example.test/api")
            assertEquals(CatalogResult.InvalidResponse, source.read(null))
            assertEquals(CatalogResult.HttpError(429, retryAfterSeconds = 30), source.read(null))
            assertEquals(2, count)
        } finally { client.close() }
    }
    @Test fun gateAndCatalogueUseOneLazyPolicyAndKeepLocalReadOnMaintenance() = runTest {
        var clock = 0L
        var policyRequests = 0
        var catalogueRequests = 0
        val client = HttpClient(MockEngine { request ->
            when (request.url.encodedPath) {
                "/api/public/mobile-capabilities" -> {
                    policyRequests++
                    val payload = if (policyRequests == 1) body else
                        body.replace("\"maintenance\":false", "\"maintenance\":true")
                    respond(payload, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
                }
                "/api/parks" -> {
                    catalogueRequests++
                    respond("""{"data":[{"id":"park-1","name":"Parc test","isVisible":true}]}""",
                        HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
                }
                else -> error("Unexpected request")
            }
        }) { configurePublicClient() }
        try {
            val base = "https://example.test/api"
            val gate = MobileCapabilityGate(PublicMobileCapabilitySource(client, base), "0.1.4") { clock }
            val repo = ResilientCatalogRepository(
                CapabilityCatalogRepository(PublicCatalogRepository(client, base), gate)) { clock }
            assertEquals(0, policyRequests)
            assertEquals(0, catalogueRequests)
            val initial = assertIs<CatalogResult.Data<ParkPage>>(repo.parks("", ParkFilters.NONE, 1))
            assertNull(initial.fallback)
            assertIs<CatalogResult.Data<ParkPage>>(repo.parks("", ParkFilters.NONE, 1))
            assertEquals(1, policyRequests)
            assertEquals(2, catalogueRequests)
            clock = 60000L
            val cached = assertIs<CatalogResult.Data<ParkPage>>(repo.parks("", ParkFilters.NONE, 1))
            assertEquals(initial.value, cached.value)
            assertEquals(CatalogResult.Restricted.MAINTENANCE, cached.fallback)
            assertEquals(CatalogResult.Restricted.MAINTENANCE, repo.parks("other", ParkFilters.NONE, 1))
            assertEquals(2, policyRequests)
            assertEquals(2, catalogueRequests)
        } finally { client.close() }
    }

    @Test fun legacyUnknownPolicyRoute401DoesNotBlockPublicCatalogueOrHideActualDenials() = runTest {
        var policyRequests = 0
        var catalogueRequests = 0
        var denied: HttpStatusCode? = null
        val client = HttpClient(MockEngine { request ->
            assertNull(request.headers[HttpHeaders.Authorization])
            assertNull(request.headers[HttpHeaders.Cookie])
            when (request.url.encodedPath) {
                "/api/public/mobile-capabilities" -> {
                    policyRequests++
                    respond("", HttpStatusCode.Unauthorized)
                }
                "/api/parks" -> {
                    catalogueRequests++
                    denied?.let { respond("", it) } ?: respond(
                        """{"data":[{"id":"park-1","name":"Parc test","isVisible":true}]}""",
                        HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
                }
                "/api/parks/park-1/detail-summary" -> {
                    catalogueRequests++
                    denied?.let { respond("", it) } ?: respond(
                        """{"park":{"id":"park-1","name":"Parc test","isVisible":true}}""",
                        HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
                }
                else -> error("Unexpected request")
            }
        }) { configurePublicClient() }
        try {
            val base = "https://example.test/api"
            val gate = MobileCapabilityGate(PublicMobileCapabilitySource(client, base), "0.1.4") { 0L }
            val repo = ResilientCatalogRepository(
                CapabilityCatalogRepository(PublicCatalogRepository(client, base), gate)) { 0L }
            assertIs<CatalogResult.Data<ParkPage>>(repo.parks("", ParkFilters.NONE, 1))
            assertIs<CatalogResult.Data<ParkDetail>>(repo.detail("park-1"))
            assertFalse(gate.isFlagEnabled("live"))
            denied = HttpStatusCode.Unauthorized
            assertEquals(CatalogResult.HttpError(401), repo.parks("", ParkFilters.NONE, 1))
            denied = HttpStatusCode.Forbidden
            assertEquals(CatalogResult.HttpError(403), repo.detail("park-1"))
            assertEquals(1, policyRequests)
            assertEquals(4, catalogueRequests)
        } finally { client.close() }
    }
}
