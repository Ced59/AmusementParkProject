package apf.mobile.infrastructure.pack.download

/**
 * Syntax guard for an independently approved isolated staging URL. It does NOT
 * establish that a server is isolated, approve a host, or replace TLS validation.
 * No URL discovery, fallback to the public API, credentials, query or fragments.
 */
internal class PilotApprovedEndpoint(val baseUrl: String) {
    val host: String

    init {
        val match = requireNotNull(pattern.matchEntire(baseUrl)) { "pilot_endpoint" }
        host = match.groupValues[1]
        require(host.length <= 253 && host.split('.').all {
            it.length in 1..63 && it.first().isLetterOrDigit() && it.last().isLetterOrDigit()
        })
        require(host !in setOf("amusement-parks.fun", "www.amusement-parks.fun"))
        val port = match.groupValues[2]
        require(port.isEmpty() || port.toIntOrNull() in 1..65535)
    }

    private companion object {
        val pattern = Regex("https://([a-z0-9-]+(?:\\.[a-z0-9-]+)*\\.[a-z]{2,63})(?::([1-9][0-9]{0,4}))?/api")
    }
}
