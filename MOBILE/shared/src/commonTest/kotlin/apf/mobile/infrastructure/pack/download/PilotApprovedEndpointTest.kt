package apf.mobile.infrastructure.pack.download

import kotlin.test.*

class PilotApprovedEndpointTest {
    @Test fun exactHttpsApiOnlyNoProductionFallback() {
        for (url in listOf("https://pilot.example.invalid/api", "https://pilot.example.invalid:8443/api")) {
            assertEquals(url, PilotApprovedEndpoint(url).baseUrl)
        }
        for (url in listOf("http://pilot.example.invalid/api", "https://amusement-parks.fun/api",
            "https://www.amusement-parks.fun/api", "https://pilot.example.invalid/api/",
            "https://pilot.example.invalid/api?x=1", "https://pilot.example.invalid/api#x",
            "https://pilot.example.invalid@amusement-parks.fun/api", "https://pilot.example.invalid:99999/api",
            "https://pilot..invalid/api", "https://-pilot.example.invalid/api",
            "https://127.0.0.1/api", "https://localhost/api", "https://pilot.example.invalid/other")) {
            assertFails("expected rejection: $url") { PilotApprovedEndpoint(url) }
        }
    }
}
