package apf.mobile.infrastructure.pack.download

import apf.mobile.infrastructure.configurePublicClient
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.http.*
import kotlinx.coroutines.test.runTest
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import kotlin.test.*

class AndroidPilotDeviceProofTest {
    private val base = "https://amusement-parks.fun/api"
    private val client = PilotPackClient("android", "0.2.4")
    private val target = "/mobile/offline-packs/fixture/fr/essential/r1/chunks/catalog" + client.query
    private val nonce = "59".repeat(32)
    private val challenge = "X-APF-Pack-Challenge"
    private val proof = "X-APF-Pack-Proof"

    private fun headers(value: String = nonce, cache: String = "no-store, no-transform") = headersOf(
        challenge to listOf(value), HttpHeaders.WWWAuthenticate to listOf("APF-Device"),
        HttpHeaders.CacheControl to listOf(cache),
    )

    @Test fun signsExactRangeOnceAndStopsEvenOnAnotherChallenge() = runTest {
        val key = KeyPairGenerator.getInstance("EC").apply {
            initialize(ECGenParameterSpec("secp256r1"))
        }.generateKeyPair()
        var calls = 0
        var signed = 0
        val engine = MockEngine { request ->
            calls++
            assertEquals(base + target, request.url.toString())
            assertEquals("bytes=2-", request.headers[HttpHeaders.Range])
            assertEquals("\"etag\"", request.headers[HttpHeaders.IfRange])
            if (calls == 1) {
                assertNull(request.headers[challenge])
                assertNull(request.headers[proof])
            } else {
                assertEquals(2, calls)
                assertEquals(nonce, request.headers[challenge])
                val signature = assertNotNull(request.headers[proof]).chunked(2).map { it.toInt(16).toByte() }.toByteArray()
                val message = "apf-dev-pack-v1\n$nonce\nGET\n$target\nbytes=2-\n\"etag\"\n"
                assertTrue(Signature.getInstance("SHA256withECDSA").run {
                    initVerify(key.public)
                    update(message.encodeToByteArray())
                    verify(signature)
                })
            }
            respond("", HttpStatusCode.Unauthorized, headers())
        }
        val http = HttpClient(engine) { configurePublicClient() }
        try {
            http.installPilotDeviceProof(base, "fixture", client) { bytes ->
                signed++
                Signature.getInstance("SHA256withECDSA").run {
                    initSign(key.private)
                    update(bytes)
                    sign()
                }
            }
            val result = http.get(base + target) {
                header(HttpHeaders.Range, "bytes=2-")
                header(HttpHeaders.IfRange, "\"etag\"")
            }
            assertEquals(HttpStatusCode.Unauthorized, result.status)
            assertEquals(2, calls)
            assertEquals(1, signed)
        } finally { http.close() }
    }

    @Test fun neverSignsRedirectsMalformedChallengesOrAnotherScope() = runTest {
        var calls = 0
        val engine = MockEngine {
            when (++calls) {
                1 -> respond("", HttpStatusCode.Found, headers())
                2 -> respond("", HttpStatusCode.Unauthorized, headers("bad"))
                3 -> respond("", HttpStatusCode.Unauthorized, headers(cache = "public"))
                4 -> respond("", HttpStatusCode.Unauthorized, headersOf(challenge, nonce))
                else -> fail("unexpected network call")
            }
        }
        val http = HttpClient(engine) { configurePublicClient() }
        try {
            http.installPilotDeviceProof(base, "fixture", client) { fail("unexpected signature") }
            for (url in listOf("https://example.invalid/api$target", base + target.replace("fixture", "other"),
                base + target.replace("0.2.4", "0.2.5"), base + target + "&extra=1",
                base + target.replace("catalog?", "../catalog?"))) {
                assertFails { http.get(url) }
            }
            assertEquals(0, calls)
            repeat(4) { http.get(base + target) }
            assertEquals(4, calls)
        } finally { http.close() }
    }
}
