package apf.spike

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs

class ParkProbeTest {
    private val valid = """{"park":{"id":"$PARK_ID","name":"Le Fleury","city":"Wavrechain-sous-Faulx","countryCode":"FR","isVisible":true},"stats":{}}"""

    private suspend fun probe(body: String, status: HttpStatusCode = HttpStatusCode.OK): ProbeResult {
        val engine = MockEngine { request ->
            assertEquals(PROBE_URL, request.url.toString())
            assertEquals(HttpMethod.Get, request.method)
            assertEquals(null, request.headers[HttpHeaders.Authorization])
            assertEquals(null, request.headers[HttpHeaders.Cookie])
            respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        val client = HttpClient(engine) { configureProbe() }
        return try { ParkProbe(client).read() } finally { client.close() }
    }

    @Test fun publicDto() = runTest {
        val result = assertIs<ProbeResult.Success>(probe(valid))
        assertEquals("Le Fleury", result.park.name)
    }
    @Test fun httpFailure() = runTest {
        assertEquals(ProbeResult.HttpError(503), probe("unavailable", HttpStatusCode.ServiceUnavailable))
    }
    @Test fun redirectsRejected() = runTest {
        assertEquals(ProbeResult.HttpError(302), probe("", HttpStatusCode.Found))
    }
    @Test fun invalidJson() = runTest {
        assertEquals(ProbeResult.InvalidResponse, probe("<html>error</html>"))
    }
    @Test fun wrongIdentity() = runTest {
        assertEquals(ProbeResult.InvalidResponse, probe(valid.replace(PARK_ID, "another-id")))
    }
    @Test fun hiddenPark() = runTest {
        assertEquals(ProbeResult.InvalidResponse, probe(valid.replace("true", "false")))
    }
    @Test fun oversizedResponse() = runTest {
        assertEquals(ProbeResult.InvalidResponse, probe(valid + " ".repeat(524289)))
    }
    @Test fun networkFailure() = runTest {
        val client = HttpClient(MockEngine { throw IllegalStateException("simulated offline") }) { configureProbe() }
        try { assertEquals(ProbeResult.NetworkError, ParkProbe(client).read()) } finally { client.close() }
    }
    @Test fun cancellationNotSwallowed() = runTest {
        val client = HttpClient(MockEngine { throw CancellationException("cancelled") }) { configureProbe() }
        try { assertFailsWith<CancellationException> { ParkProbe(client).read() } } finally { client.close() }
    }
}
