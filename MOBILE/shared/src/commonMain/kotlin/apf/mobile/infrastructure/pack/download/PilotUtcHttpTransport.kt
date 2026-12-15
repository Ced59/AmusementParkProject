package apf.mobile.infrastructure.pack.download

import apf.mobile.infrastructure.contract.pack.PackContractReader
import apf.mobile.infrastructure.contract.pack.PackStrictJson
import apf.mobile.infrastructure.contract.pack.PilotUtcResponse
import apf.mobile.infrastructure.contract.pack.PilotWithdrawalReceipt
import apf.mobile.infrastructure.contract.pack.PilotWithdrawalResponse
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
    suspend fun exchange(nonce: String): PilotUtcResponse? =
        challenge(http, authority.endpoint.baseUrl + "/mobile/pilot-utc/v1", nonce,
            1024, 256, ::PilotUtcResponse)
}

/** One independently pinned FR Essential scope. Only send the nonce. */
internal class PilotWithdrawalHttpTransport(
    private val http: HttpClient,
    private val authority: PilotWithdrawalAuthority,
) {
    suspend fun exchange(nonce: String): PilotWithdrawalResponse? =
        challenge(http, authority.endpoint.baseUrl + "/mobile/pilot-withdrawals/v1", nonce,
            23 * 1024, PilotWithdrawalReceipt.maximumPayloadBytes, ::PilotWithdrawalResponse)
}

private suspend fun <T> challenge(http: HttpClient, url: String, nonce: String,
                                  maxBody: Int, maxPayload: Int, decode: (ByteArray, ByteArray) -> T): T? {
    return try {
        require(PackContractReader.decodeBase64Url(nonce, 43).size == 32)
        http.prepareGet(url) {
            parameter("nonce", nonce)
            header(HttpHeaders.Accept, "application/json")
            header(HttpHeaders.AcceptEncoding, "identity")
            header(HttpHeaders.CacheControl, "no-store")
        }.execute { response ->
            if (response.status.value != 200 || response.call.request.url.toString() != "$url?nonce=$nonce") return@execute null
            val headers = response.headers
            require(headers.getAll(HttpHeaders.ContentType)?.singleOrNull() == "application/json")
            val encoding = headers.getAll(HttpHeaders.ContentEncoding)
            require(encoding == null || encoding.singleOrNull() == "identity")
            val length = headers.getAll(HttpHeaders.ContentLength)
            val declared = length?.let { requireNotNull(it.singleOrNull()?.toLongOrNull()) }
            require(declared == null || declared in 1L..maxBody.toLong())
            require(headers.getAll(HttpHeaders.CacheControl)?.flatMap { it.split(',') }
                ?.any { it.trim().equals("no-store", ignoreCase = true) } == true)
            val body = response.bodyAsChannel().readRemaining(maxBody + 1L).readByteArray()
            require(body.size in 1..maxBody && (declared == null || declared == body.size.toLong()))
            val root = PackStrictJson.parse(body, maxBody) as? JsonObject ?: return@execute null
            require(root.keys == setOf("payloadBase64Url", "signatureBase64Url"))
            val payload = PackContractReader.decodeBase64Url(root.string("payloadBase64Url"), (maxPayload * 4 + 2) / 3)
            val signature = PackContractReader.decodeBase64Url(root.string("signatureBase64Url"), 86)
            require(payload.size in 1..maxPayload && signature.size == 64)
            decode(payload, signature)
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
