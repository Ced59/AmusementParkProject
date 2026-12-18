package apf.mobile.infrastructure.pack.download

import apf.mobile.infrastructure.configurePublicClient
import apf.mobile.infrastructure.contract.pack.*
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class PilotUtcHttpTransportTest {
    private val nonce = PackContractReader.encodeBase64Url(ByteArray(32) { it.toByte() })
    private val payload = "APF-PILOT-UTC-V1\n$nonce\n2026-12-11T09:00:00Z\n2026-12-11T09:00:00Z\n".encodeToByteArray()
    private val signature = ByteArray(64) { 7 }
    private val body = """{"payloadBase64Url":"${PackContractReader.encodeBase64Url(payload)}","signatureBase64Url":"${PackContractReader.encodeBase64Url(signature)}"}"""
    private fun hash(bytes: ByteArray) = packSha256 { it(bytes, bytes.size) }
        .joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
    private fun authority(): PilotUtcAuthority {
        val config = """{"schema":"apf-dev-pilot-v1","endpoint":"https://amusement-parks.fun/api","parkId":"fixture-park","parkName":"Fixture only","locale":"fr","tier":"essential","appVersion":"0.2.0","registrySha256":"${"a".repeat(64)}","revokedRevisionIds":[]}""".encodeToByteArray()
        val pack = PilotApprovedConfiguration.read(config, hash(config), "0.2.0")
        val bytes = """{"schema":"apf-dev-pilot-utc-authority-v1","endpoint":"https://amusement-parks.fun/api","keyId":"fixture-clock","spkiBase64Url":"${PackSyntheticFixture.publicKeySpkiBase64Url}","appVersion":"0.2.0"}""".encodeToByteArray()
        return PilotUtcAuthority.read(bytes, hash(bytes), pack)
    }

    @Test fun transportUsesOnlyApprovedEndpointAndNonceWithoutCredentials() = runTest {
        var requests = 0
        val http = HttpClient(MockEngine { req ->
            requests++
            assertEquals("amusement-parks.fun", req.url.host)
            assertEquals("/api/mobile/pilot-utc/v1", req.url.encodedPath)
            assertEquals(setOf("nonce"), req.url.parameters.names())
            assertEquals(nonce, req.url.parameters["nonce"])
            assertNull(req.headers[HttpHeaders.Authorization])
            assertNull(req.headers[HttpHeaders.Cookie])
            respond(body, headers = headersOf(HttpHeaders.ContentType to listOf("application/json"),
                HttpHeaders.CacheControl to listOf("no-store")))
        }) { configurePublicClient() }
        try {
            val transport = PilotUtcHttpTransport(http, authority())
            assertNull(transport.exchange("bad"))
            assertEquals(0, requests)
            val result = assertNotNull(transport.exchange(nonce))
            assertContentEquals(payload, result.payload)
            assertContentEquals(signature, result.signature)
            assertEquals(1, requests)
        } finally { http.close() }
    }

    @Test fun malformedOversizedCachedAndRedirectResponsesFailClosed() = runTest {
        for (scenario in listOf("large", "duplicate", "bad-signature", "cached", "encoding", "redirect", "type", "length")) {
            var requests = 0
            val http = HttpClient(MockEngine {
                requests++
                val text = when (scenario) {
                    "large" -> "x".repeat(1025)
                    "duplicate" -> body.replace("\"payloadBase64Url\":", "\"payloadBase64Url\":\"AA\",\"payloadBase64Url\":")
                    "bad-signature" -> body.replace(PackContractReader.encodeBase64Url(signature), "AA")
                    else -> body
                }
                respond(text, if (scenario == "redirect") HttpStatusCode.Found else HttpStatusCode.OK,
                    headersOf(HttpHeaders.ContentType to listOf(if (scenario == "type") "text/plain" else "application/json"),
                        HttpHeaders.CacheControl to listOf(if (scenario == "cached") "public" else "no-store"),
                        HttpHeaders.ContentEncoding to listOf(if (scenario == "encoding") "gzip" else "identity"),
                        HttpHeaders.Location to listOf("https://elsewhere.invalid/api"),
                        HttpHeaders.ContentLength to listOf(if (scenario == "length") "1" else text.encodeToByteArray().size.toString())))
            }) { configurePublicClient() }
            try {
                assertNull(PilotUtcHttpTransport(http, authority()).exchange(nonce), scenario)
                assertEquals(1, requests)
            } finally { http.close() }
        }
    }

    @Test fun withdrawalRequiresSeparateScopedPinAndUsesNonceOnly() = runTest {
        val config = """{"schema":"apf-dev-pilot-v1","endpoint":"https://amusement-parks.fun/api","parkId":"fixture-park","parkName":"Fixture only","locale":"fr","tier":"essential","appVersion":"0.2.0","registrySha256":"${"a".repeat(64)}","revokedRevisionIds":[]}""".encodeToByteArray()
        val pack = PilotApprovedConfiguration.read(config, hash(config), "0.2.0")
        val document = """{"schema":"apf-dev-pilot-withdrawals-v1","endpoint":"https://amusement-parks.fun/api","keyId":"fixture-withdraw","spkiBase64Url":"${PackSyntheticFixture.publicKeySpkiBase64Url}","appVersion":"0.2.0","parkId":"fixture-park","locale":"fr","tier":"essential"}"""
        val bytes = document.encodeToByteArray()
        val approved = PilotWithdrawalAuthority.read(bytes, hash(bytes), pack)
        assertFails { PilotWithdrawalAuthority.read(bytes, "a".repeat(64), pack) }
        assertFails { PilotUtcAuthority.read(bytes, hash(bytes), pack) }
        for ((from, to) in listOf("fixture-park" to "other", "essential" to "full", "\"fr\"" to "\"nl\"",
            "withdrawals-v1" to "utc-authority-v1", "amusement-parks.fun" to "withdraw.example.invalid",
            "amusement-parks.fun" to "www.amusement-parks.fun")) {
            val changed = document.replace(from, to).encodeToByteArray()
            assertFails { PilotWithdrawalAuthority.read(changed, hash(changed), pack) }
        }
        val payloadBytes = ByteArray(PilotWithdrawalReceipt.maximumPayloadBytes) { 97 }
        var responseBody = body.replace(PackContractReader.encodeBase64Url(payload),
            PackContractReader.encodeBase64Url(payloadBytes))
        var calls = 0
        val http = HttpClient(MockEngine { request ->
            calls++
            assertEquals("https://amusement-parks.fun/api/mobile/pilot-withdrawals/v1?nonce=$nonce",
                request.url.toString())
            assertNull(request.headers[HttpHeaders.Authorization])
            assertNull(request.headers[HttpHeaders.Cookie])
            respond(responseBody, headers = headersOf(HttpHeaders.ContentType to listOf("application/json"),
                HttpHeaders.CacheControl to listOf("no-store")))
        }) { configurePublicClient() }
        try {
            val transport = PilotWithdrawalHttpTransport(http, approved)
            assertNull(transport.exchange("invalid"))
            assertEquals(0, calls)
            val actual = assertNotNull(transport.exchange(nonce))
            assertContentEquals(payloadBytes, actual.payload)
            assertContentEquals(signature, actual.signature)
            responseBody = responseBody.replace(PackContractReader.encodeBase64Url(payloadBytes),
                PackContractReader.encodeBase64Url(payloadBytes + byteArrayOf(1)))
            assertNull(transport.exchange(nonce))
            responseBody = "x".repeat(23 * 1024 + 1)
            assertNull(transport.exchange(nonce))
            assertEquals(3, calls)
        } finally { http.close() }
    }
}
