package apf.mobile.infrastructure.pack.download

/**
 * Syntax guard for independently approved HTTPS endpoints. The production pack
 * origin is accepted only through the dedicated exact-origin factory, never by
 * the generic endpoint used for UTC authorities and isolated transport tests.
 * Neither syntax nor origin establishes approval, rights, readiness or trust.
 */
internal class PilotApprovedEndpoint private constructor(val baseUrl: String, productionPack: Boolean) {
    constructor(baseUrl: String) : this(baseUrl, false)
    val host: String

    init {
        val match = requireNotNull(pattern.matchEntire(baseUrl)) { "pilot_endpoint" }
        host = match.groupValues[1]
        require(host.length <= 253 && host.split('.').all {
            it.length in 1..63 && it.first().isLetterOrDigit() && it.last().isLetterOrDigit()
        })
        if (productionPack) {
            require(baseUrl == PRODUCTION_PACK_API) { "pilot_pack_origin" }
        } else {
            require(host !in setOf("amusement-parks.fun", "www.amusement-parks.fun"))
        }
        val port = match.groupValues[2]
        require(port.isEmpty() || port.toIntOrNull() in 1..65535)
    }

    companion object {
        private const val PRODUCTION_PACK_API = "https://amusement-parks.fun/api"

        fun forProductionPack(baseUrl: String): PilotApprovedEndpoint =
            PilotApprovedEndpoint(baseUrl, true)

        private val pattern = Regex("https://([a-z0-9-]+(?:\\.[a-z0-9-]+)*\\.[a-z]{2,63})(?::([1-9][0-9]{0,4}))?/api")
    }
}
