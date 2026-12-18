package apf.mobile.infrastructure.pack.download

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpSend
import io.ktor.client.plugins.plugin
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

private const val challenge = "X-APF-Pack-Challenge"
private const val proof = "X-APF-Pack-Proof"
private val nonce = Regex("[0-9a-f]{64}")

/** Only installed on the dedicated Android Dev pack client. Never retry a signed request.
 * The signature binds the exact target and conditional headers and cannot enroll a device.
 */
internal fun HttpClient.installPilotDeviceProof(
    baseUrl: String,
    parkId: String,
    client: PilotPackClient,
    sign: suspend (ByteArray) -> ByteArray,
) {
    val base = PilotApprovedEndpoint.forProductionPack(baseUrl).baseUrl
    require(client.platform == "android" && client.isValid() && Regex("[A-Za-z0-9][A-Za-z0-9_-]{0,95}").matches(parkId))
    val prefix = "/mobile/offline-packs/$parkId/fr/essential/"
    val transfer = Regex("[A-Za-z0-9][A-Za-z0-9_-]{0,95}/(manifest|chunks/(catalog|items|zones|points))")
    val catalogue = "/mobile/offline-packs/catalogue" + client.query + "&locale=fr&tier=essential&page=1"
    plugin(HttpSend).intercept { request ->
        val url = request.url.build().toString()
        val target = url.removePrefix(base)
        require(url.startsWith(base + "/") && request.method == HttpMethod.Get)
        require(target == catalogue || (target.startsWith(prefix) && target.endsWith(client.query) &&
            target.removePrefix(prefix).removeSuffix(client.query).let { it == "readiness" || transfer.matches(it) }))
        val headers = request.headers
        require(listOf(challenge, proof, HttpHeaders.Authorization, HttpHeaders.Cookie).none { headers.contains(it) })
        fun value(name: String): String {
            val all = headers.getAll(name) ?: return ""
            return all.single().also { require(it.length <= 256 && '\n' !in it && '\r' !in it) }
        }
        val conditions = listOf(value(HttpHeaders.Range), value(HttpHeaders.IfRange), value(HttpHeaders.IfNoneMatch))
        val first = execute(request)
        val response = first.response
        val token = response.headers.getAll(challenge)?.singleOrNull()
        if (response.status != HttpStatusCode.Unauthorized || token == null || !nonce.matches(token) ||
            response.headers.getAll(HttpHeaders.WWWAuthenticate)?.singleOrNull() != "APF-Device" ||
            response.headers[HttpHeaders.CacheControl]?.split(',')?.none { it.trim() == "no-store" } != false) {
            first
        } else {
            val message = (listOf("apf-dev-pack-v1", token, "GET", target) + conditions).joinToString("\n")
            currentCoroutineContext().ensureActive()
            val signature = sign(message.encodeToByteArray())
            require(signature.size in 8..72)
            currentCoroutineContext().ensureActive()
            headers.append(challenge, token)
            headers.append(proof, signature.joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') })
            execute(request)
        }
    }
}
