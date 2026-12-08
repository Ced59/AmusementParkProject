package apf.mobile.infrastructure

import apf.mobile.application.*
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
}
