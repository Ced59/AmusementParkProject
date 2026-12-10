package apf.mobile.infrastructure.pack.download

import apf.mobile.application.CatalogResult
import apf.mobile.infrastructure.configurePublicClient
import apf.mobile.infrastructure.contract.pack.*
import apf.mobile.infrastructure.pack.local.LocalPackImportPreparer
import apf.mobile.infrastructure.pack.local.PreparedLocalPack
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.*
import kotlin.time.Instant

class OfflinePackPilotRepositoryTest {
    private val base = "https://fixture.invalid/api"
    private val context = syntheticContext()
    private val raw = linkedMapOf(
        "catalog" to """{"parkId":"fixture-park","isVisible":true,"name":"Parc fictif"}""".encodeToByteArray(),
        "zones" to "[]".encodeToByteArray(), "items" to "[]".encodeToByteArray(), "points" to "[]".encodeToByteArray(),
    )
    private val template = Json.decodeFromString<PackManifestV1>(PackSyntheticFixture.payload)
    private val manifest = template.copy(chunks = raw.map { (role, bytes) ->
        template.chunks.single().copy(id = role, role = role, path = "$role.json.gz",
            transferBytes = bytes.size.toLong(), expandedBytes = bytes.size.toLong(), sha256 = hash(bytes), etag = tag(bytes))
    }, totalTransferBytes = raw.values.sumOf { it.size.toLong() },
        totalExpandedBytes = raw.values.sumOf { it.size.toLong() }, requiredFreeBytes = raw.values.sumOf { it.size.toLong() } * 2)
    private val payload = Json.encodeToString(manifest).encodeToByteArray()
    private val envelope = syntheticEnvelope(payload)
    private val trust = PackTrustSnapshot(listOf(PackTrustedKey(PackSyntheticFixture.keyId,
        PackContractReader.decodeBase64Url(PackSyntheticFixture.publicKeySpkiBase64Url, 200),
        Instant.parse("2026-12-01T00:00:00Z"), Instant.parse("2027-01-01T00:00:00Z"))),
        emptySet(), Instant.parse("2027-01-01T00:00:00Z"))
    // Contract-order test double only; native signature verification already has separate tests.
    private val allow: (Map<String, ByteArray>) -> PackSignatureVerifier = {
        PackSignatureVerifier { key, bytes, _ -> key == PackSyntheticFixture.keyId && bytes.contentEquals(payload) }
    }
    private val prefix = "mobile/offline-packs/fixture-park/fr/essential/fixture-r1"
    private val query = "?platform=android&appVersion=0.2.0&capabilities=catalog"
    private val offerJson get() = """{"parkId":"fixture-park","locale":"fr","tier":"essential","status":"available",
        "revisionId":"fixture-r1","revisionSequence":1,"expiresAtUtc":"2027-01-01T00:00:00Z",
        "availabilityExpiresAtUtc":"2026-12-08T00:00:10Z","envelopeBytes":${envelope.size},
        "totalTransferBytes":${manifest.totalTransferBytes},"manifestUrl":"$prefix/manifest$query",
        "chunksUrlPrefix":"$prefix/chunks/","chunksUrlQuery":"$query",
        "readiness":${Json.encodeToString(manifest.readiness)}}"""

    private fun hash(bytes: ByteArray) = packSha256 { update -> update(bytes, bytes.size) }
        .joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
    private fun tag(bytes: ByteArray) = "\"" + hash(bytes) + "\""

    @Test fun metadataUsesExactScopeAndRejectsExternalStaleAndInconsistentLinks() = runTest {
        val invalid = listOf(
            offerJson.replace("$prefix/manifest", "https://elsewhere.invalid/manifest"),
            offerJson.replace("chunksUrlQuery", "unknownQuery"),
            offerJson.replace("2026-12-08T00:00:10Z", "2026-12-08T00:00:00Z"),
            offerJson.replace("fixture-park", "other-park"),
            offerJson.replace("\"envelopeBytes\":${envelope.size}", "\"envelopeBytes\":262145"),
            offerJson.replace("appVersion=0.2.0", "appVersion=0.1.0"),
        )
        for ((body, expected) in listOf(offerJson to true) + invalid.map { it to false }) {
            val http = HttpClient(MockEngine { req ->
                assertEquals("/api/mobile/offline-packs/fixture-park/fr/essential/readiness", req.url.encodedPath)
                assertEquals("android", req.url.parameters["platform"])
                assertEquals("0.2.0", req.url.parameters["appVersion"])
                assertEquals("catalog", req.url.parameters["capabilities"])
                assertNull(req.headers[HttpHeaders.Authorization])
                respond(body, headers = headersOf(HttpHeaders.ContentType, "application/json"))
            }) { configurePublicClient() }
            try {
                val result = repository(http).readiness("fixture-park", "fr")
                if (expected) assertIs<PilotPackReadiness.Available>(assertIs<CatalogResult.Data<PilotPackReadiness>>(result).value)
                else assertEquals(CatalogResult.InvalidResponse, result)
            } finally { http.close() }
        }
    }

    @Test fun cataloguePreservesHiddenEmptyPagesAndRejectsInvalidPagination() = runTest {
        for ((body, valid) in listOf(
            """{"items":[],"nextPage":2}""" to true,
            """{"items":[],"nextPage":4}""" to false,
            """{"items":[$offerJson,$offerJson],"nextPage":2}""" to false
        )) {
            val http = HttpClient(MockEngine { req ->
                assertEquals("/api/mobile/offline-packs/catalogue", req.url.encodedPath)
                assertEquals("1", req.url.parameters["page"])
                assertEquals("essential", req.url.parameters["tier"])
                respond(body, headers = headersOf(HttpHeaders.ContentType, "application/json"))
            }) { configurePublicClient() }
            try {
                val result = repository(http).catalogue("fr", 1)
                if (valid) assertEquals(PilotPackPage(emptyList(), 2), assertIs<CatalogResult.Data<PilotPackPage>>(result).value)
                else assertEquals(CatalogResult.InvalidResponse, result)
            } finally { http.close() }
        }
    }

    @Test fun sequentialVerifiedTransferUsesRealRoutesAndNeverImportsUntrustedBytes() = runTest {
        for (scenario in listOf("valid", "signature", "corrupt", "withdrawn", "highwater")) {
            val paths = mutableListOf<String>()
            val http = HttpClient(MockEngine { req ->
                val path = req.url.encodedPath
                paths += path
                assertEquals("fixture.invalid", req.url.host)
                assertEquals("catalog", req.url.parameters["capabilities"])
                assertNull(req.headers[HttpHeaders.Cookie])
                if (path.endsWith("/readiness")) respond(offerJson, headers = headersOf(HttpHeaders.ContentType, "application/json"))
                else if (scenario == "withdrawn" && path.endsWith("/chunks/catalog")) respond("", HttpStatusCode.NotFound)
                else {
                    val bytes = if (path.endsWith("/manifest")) envelope else raw.getValue(path.substringAfterLast('/'))
                    val body = if (scenario == "corrupt" && path.endsWith("/chunks/catalog"))
                        bytes.copyOf().also { it[0] = 0 } else bytes
                    respond(body, headers = headersOf(
                        HttpHeaders.ContentType to listOf(if (path.endsWith("/manifest")) "application/json" else "application/gzip"),
                        HttpHeaders.ContentLength to listOf(bytes.size.toString()),
                        HttpHeaders.ETag to listOf(tag(bytes)),
                        HttpHeaders.ContentEncoding to listOf("identity")
                    ))
                }
            }) { configurePublicClient() }
            try {
                val repo = repository(http)
                val offer = assertIs<PilotPackReadiness.Available>(assertIs<CatalogResult.Data<PilotPackReadiness>>(
                    repo.readiness("fixture-park", "fr")).value)
                var expanded = 0
                val result = repo.downloadAndPrepare(offer, trust,
                    if (scenario == "signature") ({ PackSignatureVerifier { _, _, _ -> false } }) else allow,
                    { if (scenario == "highwater") context.copy(lastAcceptedSequence = 1) else context },
                    LocalPackImportPreparer { bytes, _ -> expanded++; bytes })
                if (scenario == "valid") {
                    val pack = assertIs<CatalogResult.Data<PreparedLocalPack>>(result).value
                    assertEquals("Parc fictif", pack.catalog.name)
                    assertEquals(6, paths.size)
                    assertEquals(4, expanded)
                } else {
                    assertEquals(0, expanded)
                    assertEquals(if (scenario == "withdrawn") CatalogResult.HttpError(404) else CatalogResult.InvalidResponse, result)
                    assertEquals(when (scenario) { "highwater" -> 1; "signature" -> 2; else -> 3 }, paths.size)
                }
            } finally { http.close() }
        }
    }

    private fun repository(http: HttpClient) =
        OfflinePackPilotRepository(http, base, PilotPackClient("android", "0.2.0")) { context.now }
}
