package apf.mobile.infrastructure.pack.download

import kotlin.test.*

class PilotApprovedEndpointTest {
    @Test fun productionPackAcceptsOnlyCanonicalHttpsOrigin() {
        val canonical = "https://amusement-parks.fun/api"
        val endpoint = PilotApprovedEndpoint.forProductionPack(canonical)
        assertEquals(canonical, endpoint.baseUrl)
        assertEquals("amusement-parks.fun", endpoint.host)
        for (url in listOf(
            "http://amusement-parks.fun/api", "https://www.amusement-parks.fun/api",
            "https://amusement-parks.fun:443/api", "https://amusement-parks.fun/api/",
            "https://amusement-parks.fun/api?x=1", "https://amusement-parks.fun/api#x",
            "https://amusement-parks.fun.evil.invalid/api", "https://pilot.example.invalid/api",
            "https://amusement-parks.fun@pilot.example.invalid/api",
            "https://AMUSEMENT-PARKS.FUN/api", "https://amusement-parks.fun/other"
        )) assertFails("expected rejection: $url") { PilotApprovedEndpoint.forProductionPack(url) }
        // DEC-020 option A: the generic syntax guard also accepts the pack
        // origin, because the pinned authority documents use the same host.
        // Exact-origin equality is enforced by the authority reader, not here.
        assertEquals(canonical, PilotApprovedEndpoint(canonical).baseUrl)
    }

    @Test fun exactHttpsApiOnly() {
        for (url in listOf("https://pilot.example.invalid/api", "https://pilot.example.invalid:8443/api",
            "https://amusement-parks.fun/api", "https://www.amusement-parks.fun/api")) {
            assertEquals(url, PilotApprovedEndpoint(url).baseUrl)
        }
        for (url in listOf("http://pilot.example.invalid/api", "https://pilot.example.invalid/api/",
            "https://pilot.example.invalid/api?x=1", "https://pilot.example.invalid/api#x",
            "https://pilot.example.invalid@amusement-parks.fun/api", "https://pilot.example.invalid:99999/api",
            "https://pilot..invalid/api", "https://-pilot.example.invalid/api",
            "https://127.0.0.1/api", "https://localhost/api", "https://pilot.example.invalid/other")) {
            assertFails("expected rejection: $url") { PilotApprovedEndpoint(url) }
        }
    }
}
