package apf.mobile.infrastructure.pack.download

import apf.mobile.application.*
import apf.mobile.infrastructure.configurePublicClient
import apf.mobile.infrastructure.contract.pack.*
import apf.mobile.infrastructure.pack.local.*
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

    @Test fun interruptedChunkResumesWithSignedRangeAndWholeObjectHash() = runTest {
        val staging = MemoryChunkStaging()
        var interrupted = false
        val ranges = mutableListOf<String?>()
        val first = raw.getValue("catalog")
        val split = first.size / 2
        val http = HttpClient(MockEngine { req ->
            val path = req.url.encodedPath
            if (path.endsWith("/readiness")) respond(offerJson, headers = headersOf(HttpHeaders.ContentType, "application/json"))
            else {
                val bytes = if (path.endsWith("/manifest")) envelope else raw.getValue(path.substringAfterLast('/'))
                val range = req.headers[HttpHeaders.Range]
                val isCatalog = path.endsWith("/chunks/catalog")
                if (isCatalog) ranges += range
                val short = isCatalog && !interrupted
                if (short) interrupted = true
                val body = when {
                    short -> bytes.copyOfRange(0, split)
                    isCatalog && range != null -> {
                        assertEquals("bytes=$split-", range)
                        assertEquals(tag(bytes), req.headers[HttpHeaders.IfRange])
                        bytes.copyOfRange(split, bytes.size)
                    }
                    else -> bytes
                }
                val partial = isCatalog && range != null
                val headers = mutableListOf(
                    HttpHeaders.ContentType to listOf(if (path.endsWith("/manifest")) "application/json" else "application/gzip"),
                    HttpHeaders.ContentLength to listOf(if (partial) body.size.toString() else bytes.size.toString()),
                    HttpHeaders.ETag to listOf(tag(bytes)),
                    HttpHeaders.ContentEncoding to listOf("identity")
                )
                if (partial) headers += HttpHeaders.ContentRange to listOf("bytes $split-${bytes.size - 1}/${bytes.size}")
                respond(body, if (partial) HttpStatusCode.PartialContent else HttpStatusCode.OK, headersOf(*headers.toTypedArray()))
            }
        }) { configurePublicClient() }
        try {
            val repo = repository(http)
            suspend fun download(): CatalogResult<PilotPackDownload> {
                val offer = assertIs<PilotPackReadiness.Available>(assertIs<CatalogResult.Data<PilotPackReadiness>>(
                    repo.readiness("fixture-park", "fr")).value)
                return repo.downloadVerified(offer, { trust }, allow, { context },
                    LocalPackImportPreparer { bytes, _ -> bytes }, staging)
            }
            assertEquals(CatalogResult.NetworkError, download())
            assertContentEquals(first.copyOfRange(0, split), staging.parts["catalog"])
            val installed = assertIs<CatalogResult.Data<PilotPackDownload>>(download()).value
            assertEquals("Parc fictif", installed.prepared.catalog.name)
            assertContentEquals(first, installed.evidence.copyChunk("catalog"))
            assertEquals(listOf(null, "bytes=$split-"), ranges)
        } finally { http.close() }
    }

    @Test fun wrongRangeAndCorruptPrefixNeverReachImporter() = runTest {
        for (wrongRange in listOf(true, false)) {
            val staging = MemoryChunkStaging()
            val first = raw.getValue("catalog")
            val split = first.size / 2
            staging.parts["catalog"] = first.copyOfRange(0, split).also { if (!wrongRange) it[0] = 0 }
            val http = HttpClient(MockEngine { req ->
                val path = req.url.encodedPath
                if (path.endsWith("/readiness")) respond(offerJson, headers = headersOf(HttpHeaders.ContentType, "application/json"))
                else if (path.endsWith("/manifest")) respond(envelope, headers = headersOf(
                    HttpHeaders.ContentType to listOf("application/json"),
                    HttpHeaders.ContentLength to listOf(envelope.size.toString()), HttpHeaders.ETag to listOf(tag(envelope))))
                else {
                    assertEquals("bytes=$split-", req.headers[HttpHeaders.Range])
                    val body = first.copyOfRange(split, first.size)
                    respond(body, HttpStatusCode.PartialContent, headersOf(
                        HttpHeaders.ContentType to listOf("application/gzip"),
                        HttpHeaders.ContentLength to listOf(body.size.toString()), HttpHeaders.ETag to listOf(tag(first)),
                        HttpHeaders.ContentRange to listOf("bytes ${if (wrongRange) split - 1 else split}-${first.size - 1}/${first.size}")
                    ))
                }
            }) { configurePublicClient() }
            try {
                val repo = repository(http)
                val offer = assertIs<PilotPackReadiness.Available>(assertIs<CatalogResult.Data<PilotPackReadiness>>(
                    repo.readiness("fixture-park", "fr")).value)
                val result = repo.downloadVerified(offer, { trust }, allow, { context },
                    LocalPackImportPreparer { _, _ -> error("must not expand") }, staging)
                assertEquals(CatalogResult.InvalidResponse, result)
                assertNull(staging.parts["catalog"])
            } finally { http.close() }
        }
    }

    @Test fun installationRequiresExplicitUnchangedOfferBeforeAndAfterTransfer() = runTest {
        val confirmed = PilotPackReadiness.Available("fixture-park", "fr",
            manifest.revisionId, manifest.revisionSequence, Instant.parse(manifest.expiresAtUtc),
            Instant.parse("2026-12-08T00:00:10Z"), envelope.size.toLong(), manifest.totalTransferBytes)
        for (scenario in listOf("valid", "renewed", "changed-before", "changed-after", "lease-expired", "expired", "revoked", "metered", "low-space", "admission-changed", "mid-transfer")) {
            var readinessCalls = 0
            var objectCalls = 0
            var installs = 0
            val http = HttpClient(MockEngine { req ->
                val path = req.url.encodedPath
                if (path.endsWith("/readiness")) {
                    readinessCalls++
                    val changed = scenario == "changed-before" ||
                        scenario == "changed-after" && readinessCalls == 2
                    val body = when {
                        changed -> offerJson.replace(
                            "\"totalTransferBytes\":${manifest.totalTransferBytes}",
                            "\"totalTransferBytes\":${manifest.totalTransferBytes + 1}")
                        scenario == "renewed" -> offerJson.replace("2026-12-08T00:00:10Z", "2026-12-08T00:00:20Z")
                        else -> offerJson
                    }
                    respond(body, headers = headersOf(HttpHeaders.ContentType, "application/json"))
                } else {
                    objectCalls++
                    val isManifest = path.endsWith("/manifest")
                    val bytes = if (isManifest) envelope else raw.getValue(path.substringAfterLast('/'))
                    respond(bytes, headers = headersOf(
                        HttpHeaders.ContentType to listOf(if (isManifest) "application/json" else "application/gzip"),
                        HttpHeaders.ContentLength to listOf(bytes.size.toString()),
                        HttpHeaders.ETag to listOf(tag(bytes)),
                        HttpHeaders.ContentEncoding to listOf("identity")
                    ))
                }
            }) { configurePublicClient() }
            val preparer = LocalPackImportPreparer { bytes, _ -> bytes }
            val store = object : LocalPilotPackStore {
                override suspend fun highWater() = 0L
                override suspend fun activeIdentity(): LocalPackIdentity? = null
                override suspend fun readActive(): LocalPackCatalog? = null
                override suspend fun install(evidence: LocalPackEvidence,
                                             currentOffer: PilotPackReadiness.Available): LocalPackIdentity {
                    installs++
                    return LocalPackIdentity.from(evidence.prepare(trust, allow, context, preparer))
                }
            }
            try {
                val coordinator = PilotPackInstallCoordinator(repository(http), store, { trust }, allow,
                    { highWater -> context.copy(lastAcceptedSequence = highWater,
                        revokedRevisionIds = if (scenario == "revoked") setOf(manifest.revisionId) else emptySet()) },
                    preparer)
                val offer = when (scenario) {
                    "lease-expired" -> confirmed.copy(availableUntil = context.now)
                    "expired" -> confirmed.copy(availableUntil = context.now, expiresAt = context.now)
                    else -> confirmed
                }
                val preview = PilotPackPreview(offer, hash(payload),
                    PackChoiceOffer(PackChoiceScope(offer.parkId, offer.locale, "essential"),
                        manifest.totalTransferBytes, manifest.totalExpandedBytes, manifest.requiredFreeBytes, true),
                    manifest.rights.map { it.attribution }.distinct().sorted())
                var admissionReads = 0
                val progress = mutableListOf<PilotPackProgress>()
                val result = coordinator.install(preview, { progress += it }) {
                    admissionReads++
                    PilotPackAdmission(
                        if (scenario == "metered" || scenario == "admission-changed" && admissionReads > 1 ||
                            scenario == "mid-transfer" && objectCalls >= 2)
                            PackNetwork.METERED else PackNetwork.UNMETERED,
                        false, if (scenario == "low-space") 1L else 64L * 1024 * 1024)
                }
                if (scenario in setOf("valid", "renewed", "lease-expired")) {
                    assertEquals(manifest.revisionId, assertIs<CatalogResult.Data<LocalPackIdentity>>(result).value.revisionId)
                    assertEquals(1, installs)
                    assertEquals(PilotPackProgress.Checking, progress.first())
                    assertEquals(PilotPackProgress.Installing, progress.last())
                    val verified = progress.filterIsInstance<PilotPackProgress.Transferring>()
                    assertEquals(listOf(0L) + raw.values.map { it.size.toLong() }.runningFold(0L, Long::plus).drop(1),
                        verified.map { it.verifiedBytes })
                    assertTrue(verified.all { it.totalBytes == manifest.totalTransferBytes })
                    assertEquals(PilotPackProgress.Verifying, progress[progress.lastIndex - 1])
                } else {
                    assertEquals(CatalogResult.InvalidResponse, result, scenario)
                    assertEquals(0, installs)
                    assertFalse(PilotPackProgress.Installing in progress)
                    if (scenario == "mid-transfer") {
                        assertEquals(listOf(0L, raw.getValue("catalog").size.toLong()),
                            progress.filterIsInstance<PilotPackProgress.Transferring>().map { it.verifiedBytes })
                        assertFalse(PilotPackProgress.Verifying in progress)
                    }
                }
                assertEquals(when (scenario) {
                    "expired", "revoked" -> 0
                    "changed-before", "metered", "low-space", "admission-changed", "mid-transfer" -> 1
                    else -> 2
                }, readinessCalls)
                assertEquals(when (scenario) {
                    "valid", "renewed", "lease-expired", "changed-after" -> 5
                    "admission-changed" -> 1
                    "mid-transfer" -> 2
                    else -> 0
                }, objectCalls)
            } finally { http.close() }
        }
    }

    @Test fun signedPreviewFetchesOnlyManifestAndBindsAdmissionBeforeChunks() = runTest {
        val confirmed = PilotPackReadiness.Available("fixture-park", "fr",
            manifest.revisionId, manifest.revisionSequence, Instant.parse(manifest.expiresAtUtc),
            Instant.parse("2026-12-08T00:00:10Z"), envelope.size.toLong(), manifest.totalTransferBytes)
        var requests = 0
        val http = HttpClient(MockEngine { req ->
            requests++
            assertTrue(req.url.encodedPath.endsWith("/manifest"), "no chunk may be requested")
            respond(envelope, headers = headersOf(
                HttpHeaders.ContentType to listOf("application/json"),
                HttpHeaders.ContentLength to listOf(envelope.size.toString()),
                HttpHeaders.ETag to listOf(tag(envelope))))
        }) { configurePublicClient() }
        try {
            val repo = repository(http)
            val preview = assertIs<CatalogResult.Data<PilotPackPreview>>(
                repo.inspectVerifiedOffer(confirmed, { trust }, allow) { context }).value
            assertEquals(1, requests)
            assertEquals(hash(payload), preview.payloadSha256)
            assertEquals(manifest.requiredFreeBytes, preview.choice.requiredFreeBytes)
            assertEquals(manifest.totalExpandedBytes, preview.choice.expandedBytes)
            assertEquals(manifest.rights.map { it.attribution }.distinct().sorted(), preview.attributions)
            val preparer = LocalPackImportPreparer { _, _ -> error("no expansion") }
            assertEquals(CatalogResult.InvalidResponse, repo.downloadVerified(confirmed, { trust }, allow,
                { context }, preparer, confirmedPreview = preview.copy(payloadSha256 = "0".repeat(64)), admit = { true }))
            assertEquals(CatalogResult.InvalidResponse, repo.downloadVerified(confirmed, { trust }, allow,
                { context }, preparer, confirmedPreview = preview.copy(choice = preview.choice.copy(requiredFreeBytes = 0)), admit = { true }))
            assertEquals(CatalogResult.InvalidResponse, repo.downloadVerified(confirmed, { trust }, allow,
                { context }, preparer, confirmedPreview = preview, admit = { false }))
            assertEquals(CatalogResult.InvalidResponse, repo.downloadVerified(confirmed, { trust }, allow,
                { context }, preparer, confirmedPreview = preview.copy(offer = confirmed.copy(envelopeBytes = confirmed.envelopeBytes + 1)), admit = { true }))
            assertEquals(5, requests)
            assertEquals(CatalogResult.InvalidResponse, repo.inspectVerifiedOffer(confirmed, { trust },
                { PackSignatureVerifier { _, _, _ -> false } }) { context })
            assertEquals(6, requests)
        } finally { http.close() }
    }

    private class MemoryChunkStaging : PilotChunkStaging, PilotChunkSession {
        val parts = mutableMapOf<String, ByteArray>()
        override suspend fun <T> withManifest(manifest: PackManifestV1, block: suspend (PilotChunkSession) -> T): T =
            block(this)
        override fun readPrefix(chunk: PackManifestV1ChunksItem): ByteArray = parts[chunk.role]?.copyOf() ?: ByteArray(0)
        override fun checkpoint(chunk: PackManifestV1ChunksItem, prefix: ByteArray) {
            parts[chunk.role] = prefix.copyOf()
        }
        override fun discard(chunk: PackManifestV1ChunksItem) { parts.remove(chunk.role) }
        override suspend fun hasStaged(): Boolean = parts.isNotEmpty()
        override suspend fun clearStaged(): Boolean { parts.clear(); return true }
    }

    @Test fun productPortRequiresExactOneShotConsentAndExplicitRemoval() = runTest {
        var requests = 0
        var chunks = 0
        var installations = 0
        var removals = 0
        var pending = false
        var localCatalogue: LocalPackCatalog? = null
        var state = LocalPackActivationState("fixture-park", "fr", "essential")
        val http = HttpClient(MockEngine { req ->
            requests++
            val path = req.url.encodedPath
            if (path.endsWith("/readiness")) respond(offerJson, headers = headersOf(HttpHeaders.ContentType, "application/json"))
            else {
                val isManifest = path.endsWith("/manifest")
                if (!isManifest) chunks++
                val bytes = if (isManifest) envelope else raw.getValue(path.substringAfterLast('/'))
                respond(bytes, headers = headersOf(
                    HttpHeaders.ContentType to listOf(if (isManifest) "application/json" else "application/gzip"),
                    HttpHeaders.ContentLength to listOf(bytes.size.toString()),
                    HttpHeaders.ETag to listOf(tag(bytes)),
                    HttpHeaders.ContentEncoding to listOf("identity")
                ))
            }
        }) { configurePublicClient() }
        val preparer = LocalPackImportPreparer { bytes, _ -> bytes }
        val store = object : ManagedLocalPilotPackStore {
            override suspend fun highWater() = state.highWater
            override suspend fun activeIdentity() = state.active
            override suspend fun readActive(): LocalPackCatalog? = localCatalogue
            override suspend fun readActiveFor(expected: LocalPackActivationState): LocalPackCatalog? =
                if (state == expected && state.active != null) localCatalogue else null
            override suspend fun removalSnapshot() = state
            override suspend fun managementSnapshot() = PilotPackManagementSnapshot(state, pending)
            override suspend fun install(evidence: LocalPackEvidence, currentOffer: PilotPackReadiness.Available): LocalPackIdentity {
                installations++
                val prepared = evidence.prepare(trust, allow, context, preparer)
                localCatalogue = prepared.catalog
                val identity = LocalPackIdentity.from(prepared)
                state = state.copy(highWater = identity.revisionSequence, active = identity)
                return identity
            }
            override suspend fun remove(confirmed: LocalPackActivationState): PilotPackRemovalResult {
                assertEquals(state, confirmed)
                removals++
                val detached = state.active == null && state.previous == null
                state = state.copy(active = null, previous = null)
                localCatalogue = null
                pending = !detached
                return PilotPackRemovalResult(if (detached) PackRemovalDecision.NOTHING_INSTALLED else PackRemovalDecision.READY, pending)
            }
        }
        try {
            val repository = repository(http)
            val coordinator = PilotPackInstallCoordinator(repository, store, { trust }, allow,
                { context.copy(lastAcceptedSequence = it) }, preparer)
            var clockRefreshes = 0
            var clockAccepted = false
            var historyRestored = true
            var stagingClears = 0
            var stagingLeft = false
            val port = PilotOfflineDownloads("fixture-park", "Parc fictif", repository, coordinator, store,
                admission = { PilotPackAdmission(PackNetwork.UNMETERED, it, 64L * 1024 * 1024) },
                refreshTrustedTime = { clockRefreshes++; clockAccepted },
                restoreTrustedTime = { historyRestored },
                stagingPending = { stagingLeft },
                clearStaging = { stagingClears++; stagingLeft = false; true })
            assertEquals(CatalogResult.InvalidResponse, port.inspect())
            assertEquals(1, clockRefreshes)
            assertEquals(0, requests)
            clockAccepted = true
            assertEquals(0, requests)
            assertNull(assertIs<CatalogResult.Data<OfflineInstalledCopy?>>(port.installed()).value)
            val offer = assertNotNull(assertIs<CatalogResult.Data<OfflineDownloadOffer?>>(port.inspect()).value)
            assertEquals(2, requests)
            assertEquals(2, clockRefreshes)
            assertEquals(0, chunks)
            assertEquals(0, installations)
            assertEquals(manifest.totalTransferBytes + envelope.size, offer.transferBytes)
            assertEquals(manifest.requiredFreeBytes + PILOT_LOCAL_RESERVE_BYTES, offer.requiredFreeBytes)
            assertEquals(CatalogResult.InvalidResponse, port.download(offer.copy(), false) {})
            assertEquals(CatalogResult.InvalidResponse, port.download(offer, false) {})
            assertEquals(2, requests)
            val renewed = assertNotNull(assertIs<CatalogResult.Data<OfflineDownloadOffer?>>(port.inspect()).value)
            val beforeRejectedDownload = requests
            clockAccepted = false
            assertEquals(CatalogResult.InvalidResponse, port.download(renewed, false) {})
            assertEquals(beforeRejectedDownload, requests)
            assertEquals(0, installations)
            clockAccepted = true
            assertEquals(CatalogResult.InvalidResponse, port.download(renewed, false) {})
            assertEquals(beforeRejectedDownload, requests)
            val confirmed = assertNotNull(assertIs<CatalogResult.Data<OfflineDownloadOffer?>>(port.inspect()).value)
            val progress = mutableListOf<OfflineDownloadProgress>()
            assertIs<CatalogResult.Data<Unit>>(port.download(confirmed, false) { progress += it })
            assertEquals(4, chunks)
            assertEquals(1, installations)
            assertEquals(OfflineDownloadProgress.Installing, progress.last())
            stagingLeft = true // staged chunks remain after install
            assertEquals(CatalogResult.InvalidResponse, port.download(renewed, false) {})
            val installed = assertNotNull(assertIs<CatalogResult.Data<OfflineInstalledCopy?>>(port.installed()).value)
            assertTrue(installed.usable)
            val beforeOpenRequests = requests
            assertEquals(CatalogResult.InvalidResponse, port.openInstalled(installed.copy()))
            val selected = assertNotNull(assertIs<CatalogResult.Data<OfflineInstalledCopy?>>(port.installed()).value)
            val opened = assertIs<CatalogResult.Data<OfflineParkSummary>>(port.openInstalled(selected)).value
            assertEquals("Parc fictif", opened.name)
            assertEquals("fixture-park", opened.parkId)
            assertEquals("fr", opened.language)
            assertEquals(0, opened.itemCount)
            assertEquals(emptyList(), opened.items)
            assertEquals(emptyList(), opened.zones)
            assertEquals(beforeOpenRequests, requests)
            assertEquals(CatalogResult.InvalidResponse, port.openInstalled(selected))
            // Unproven withdrawal history: inspection stays available, the
            // copy is unusable (never empty-withdrawals fallback) and opening
            // is refused, including when history is lost after inspection.
            historyRestored = false
            val unproven = assertNotNull(assertIs<CatalogResult.Data<OfflineInstalledCopy?>>(port.installed()).value)
            assertFalse(unproven.usable)
            assertEquals(OfflineInstalledRefusal.RECONNECT, unproven.refusal)
            assertEquals(CatalogResult.InvalidResponse, port.openInstalled(unproven))
            historyRestored = true
            val reselected = assertNotNull(assertIs<CatalogResult.Data<OfflineInstalledCopy?>>(port.installed()).value)
            assertTrue(reselected.usable)
            historyRestored = false
            assertEquals(CatalogResult.InvalidResponse, port.openInstalled(reselected))
            historyRestored = true
            val stale = assertNotNull(assertIs<CatalogResult.Data<OfflineInstalledCopy?>>(port.installed()).value)
            val originalState = state
            state = state.copy(active = null)
            assertEquals(CatalogResult.InvalidResponse, port.openInstalled(stale))
            state = originalState // test double only; production never resets a ledger
            assertEquals(CatalogResult.InvalidResponse, port.remove(installed.copy()))
            assertEquals(0, removals)
            // Removal stays available while the withdrawal history is unproven.
            historyRestored = false
            val current = assertNotNull(assertIs<CatalogResult.Data<OfflineInstalledCopy?>>(port.installed()).value)
            assertFalse(current.usable)
            assertEquals(OfflineInstalledRefusal.RECONNECT, current.refusal)
            assertEquals(CatalogResult.Data(true), port.remove(current))
            historyRestored = true
            assertEquals(1, removals)
            assertEquals(1L, state.highWater)
            val residual = assertNotNull(assertIs<CatalogResult.Data<OfflineInstalledCopy?>>(port.installed()).value)
            assertTrue(residual.cleanupPending)
            assertFalse(residual.usable)
            assertEquals("", residual.expiresAtUtc)
            assertEquals(CatalogResult.InvalidResponse, port.openInstalled(residual))
            assertEquals(CatalogResult.InvalidResponse, port.remove(current))
            val retry = assertNotNull(assertIs<CatalogResult.Data<OfflineInstalledCopy?>>(port.installed()).value)
            assertEquals(CatalogResult.InvalidResponse, port.remove(retry.copy()))
            val exactRetry = assertNotNull(assertIs<CatalogResult.Data<OfflineInstalledCopy?>>(port.installed()).value)
            assertEquals(CatalogResult.Data(false), port.remove(exactRetry))
            assertEquals(2, removals)
            // Removal also clears the staged chunks copy.
            assertTrue(stagingClears >= 1)
            assertFalse(stagingLeft)
            assertEquals(1L, state.highWater)
            assertNull(assertIs<CatalogResult.Data<OfflineInstalledCopy?>>(port.installed()).value)
        } finally { http.close() }
    }

    @Test fun unavailableIndependentClockBlocksDiscoveryBeforeNetwork() = runTest {
        var requests = 0
        val http = HttpClient(MockEngine {
            requests++
            error("no request with untrusted clock")
        }) { configurePublicClient() }
        try {
            val repo = OfflinePackPilotRepository(http, base, PilotPackClient("android", "0.2.0")) {
                error("pilot_clock_untrusted")
            }
            assertEquals(CatalogResult.InvalidResponse, repo.readiness("fixture-park", "fr"))
            assertEquals(CatalogResult.InvalidResponse, repo.catalogue("fr", 1))
            assertEquals(0, requests)
        } finally { http.close() }
    }

    private fun repository(http: HttpClient) =
        OfflinePackPilotRepository(http, base, PilotPackClient("android", "0.2.0")) { context.now }
}
