package apf.mobile.infrastructure.pack.download

import apf.mobile.infrastructure.contract.pack.PackContractReader
import apf.mobile.infrastructure.contract.pack.PackStrictJson
import apf.mobile.infrastructure.contract.pack.PilotUtcResponse
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.utils.io.readRemaining
import kotlinx.coroutines.CancellationException
import kotlinx.io.readByteArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Candidate wire protocol, not an authority or a source of authenticated time.
 * The dedicated platform client has redirects disabled. Only the nonce is sent,
 * never catalogue context or credentials. Signed response is checked by the session.
 */
internal class PilotUtcHttpTransport(
    private val http: HttpClient,
    private val authority: PilotUtcAuthority,
) {
    suspend fun exchange(nonce: String): PilotUtcResponse? {
        return try {
            require(PackContractReader.decodeBase64Url(nonce, 43).size == 32)
            http.prepareGet(authority.endpoint.baseUrl + "/mobile/pilot-utc/v1") {
                parameter("nonce", nonce)
                header(HttpHeaders.Accept, "application/json")
                header(HttpHeaders.AcceptEncoding, "identity")
                header(HttpHeaders.CacheControl, "no-store")
            }.execute { response ->
                if (response.status.value != 200) return@execute null
                val headers = response.headers
                require(headers.getAll(HttpHeaders.ContentType)?.singleOrNull() == "application/json")
                val encoding = headers.getAll(HttpHeaders.ContentEncoding)
                require(encoding == null || encoding.singleOrNull() == "identity")
                val length = headers.getAll(HttpHeaders.ContentLength)
                val declared = length?.let { requireNotNull(it.singleOrNull()?.toLongOrNull()) }
                require(declared == null || declared in 1L..1024L)
                require(headers.getAll(HttpHeaders.CacheControl)?.flatMap { it.split(',') }
                    ?.any { it.trim().equals("no-store", ignoreCase = true) } == true)
                val body = response.bodyAsChannel().readRemaining(1025L).readByteArray()
                require(body.size in 1..1024 && (declared == null || declared == body.size.toLong()))
                val root = PackStrictJson.parse(body, 1024) as? JsonObject ?: return@execute null
                require(root.keys == setOf("payloadBase64Url", "signatureBase64Url"))
                val payload = PackContractReader.decodeBase64Url(root.string("payloadBase64Url"), 342)
                val signature = PackContractReader.decodeBase64Url(root.string("signatureBase64Url"), 86)
                require(payload.size in 1..256 && signature.size == 64)
                PilotUtcResponse(payload, signature)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }

    private fun JsonObject.string(key: String): String {
        val value = getValue(key) as? JsonPrimitive ?: throw IllegalArgumentException("pilot_utc_response")
        require(value.isString)
        return value.content
    }
}
