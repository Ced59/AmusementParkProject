package apf.mobile.infrastructure.pack.download

import apf.mobile.application.CatalogResult
import apf.mobile.infrastructure.PublicHttpClient
import apf.mobile.infrastructure.contract.pack.*
import apf.mobile.infrastructure.pack.local.LocalPackEvidence
import apf.mobile.infrastructure.pack.local.LocalPackImportPreparer
import apf.mobile.infrastructure.pack.local.PreparedLocalPack
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.utils.io.readRemaining
import kotlinx.coroutines.CancellationException
import kotlinx.io.readByteArray
import kotlinx.serialization.Serializable
import kotlin.time.Instant

private const val OBJECT_LIMIT = 256 * 1024
private const val TOTAL_LIMIT = 4L * OBJECT_LIMIT
private val safeId = Regex("[A-Za-z0-9][A-Za-z0-9_-]{0,95}")
private val safeVersion = Regex("(0|[1-9][0-9]{0,5})\\.(0|[1-9][0-9]{0,5})\\.(0|[1-9][0-9]{0,5})")
private val locales = setOf("fr", "en", "de", "es", "it", "nl", "pl", "pt")
private val roles = setOf("catalog", "items", "points", "zones")

internal data class PilotPackClient(val platform: String, val appVersion: String) {
    fun isValid() = platform in setOf("android", "ios") && safeVersion.matches(appVersion)
    // Current native importer supports the Essential four-role catalogue only.
    val parameters: Map<String, String> get() = mapOf("platform" to platform, "appVersion" to appVersion, "capabilities" to "catalog")
    val query: String get() = "?platform=$platform&appVersion=$appVersion&capabilities=catalog"
}

internal sealed interface PilotPackReadiness {
    val parkId: String
    val locale: String

    data class OnlineOnly(override val parkId: String, override val locale: String) : PilotPackReadiness

    /** Discovery is a short-lived offer, NOT authenticated pack data or install permission. */
    data class Available(
        override val parkId: String, override val locale: String,
        val revisionId: String, val revisionSequence: Long,
        val expiresAt: Instant, val availableUntil: Instant,
        val envelopeBytes: Long, val transferBytes: Long,
    ) : PilotPackReadiness
}

internal data class PilotPackPage(val items: List<PilotPackReadiness>, val nextPage: Int?)

@Serializable
private data class PilotPackReadinessDto(
    val parkId: String, val locale: String, val tier: String, val status: String,
    val revisionId: String? = null, val revisionSequence: Long? = null,
    val expiresAtUtc: String? = null, val availabilityExpiresAtUtc: String? = null,
    val manifestUrl: String? = null, val chunksUrlPrefix: String? = null, val chunksUrlQuery: String? = null,
    val totalTransferBytes: Long? = null, val envelopeBytes: Long? = null,
    val readiness: PackManifestV1Readiness? = null,
)

@Serializable
private data class PilotPackPageDto(val items: List<PilotPackReadinessDto>, val nextPage: Int? = null)

/**
 * Real IMP-016 wire adapter, not a fixture source. No network request at construction.
 * All paths are derived from independently validated scope/identifiers, never from an
 * arbitrary URL returned by a server. An available offer is not authority: the signed
 * manifest and every chunk are verified before LocalPackImportPreparer is invoked.
 *
 * The result is ephemeral staging only; this class does not activate a registry,
 * persist trust, run unattended downloads or silently fall back to another revision.
 */
internal class OfflinePackPilotRepository(
    private val httpClient: HttpClient,
    private val baseUrl: String?,
    private val client: PilotPackClient,
    private val now: () -> Instant,
) {
    private val http = PublicHttpClient(httpClient, baseUrl)

    suspend fun readiness(parkId: String, locale: String): CatalogResult<PilotPackReadiness> {
        if (!client.isValid() || !safeId.matches(parkId) || locale !in locales) return CatalogResult.InvalidResponse
        return http.get("/mobile/offline-packs/$parkId/$locale/essential/readiness",
            PilotPackReadinessDto.serializer(), client.parameters) { dto ->
            require(dto.parkId == parkId)
            map(dto, locale)
        }
    }

    suspend fun catalogue(locale: String, page: Int): CatalogResult<PilotPackPage> {
        if (!client.isValid() || locale !in locales || page !in 1..4) return CatalogResult.InvalidResponse
        return http.get("/mobile/offline-packs/catalogue", PilotPackPageDto.serializer(),
            client.parameters + mapOf("locale" to locale, "tier" to "essential", "page" to page.toString())) { dto ->
            require(dto.items.size <= 1 && (dto.nextPage == null || page < 4 && dto.nextPage == page + 1))
            PilotPackPage(dto.items.map { map(it, locale) }, dto.nextPage)
        }
    }

    private fun map(dto: PilotPackReadinessDto, locale: String): PilotPackReadiness {
        require(safeId.matches(dto.parkId) && dto.locale == locale && dto.tier == "essential")
        if (dto.status == "onlineOnly") {
            require(listOf(dto.revisionId, dto.revisionSequence, dto.expiresAtUtc, dto.availabilityExpiresAtUtc,
                dto.manifestUrl, dto.chunksUrlPrefix, dto.chunksUrlQuery, dto.totalTransferBytes,
                dto.envelopeBytes, dto.readiness).all { it == null })
            return PilotPackReadiness.OnlineOnly(dto.parkId, locale)
        }
        require(dto.status == "available")
        val revision = requireNotNull(dto.revisionId)
        val sequence = requireNotNull(dto.revisionSequence)
        val expires = Instant.parse(requireNotNull(dto.expiresAtUtc))
        val available = Instant.parse(requireNotNull(dto.availabilityExpiresAtUtc))
        val envelope = requireNotNull(dto.envelopeBytes)
        val transfer = requireNotNull(dto.totalTransferBytes)
        val r = requireNotNull(dto.readiness)
        require(safeId.matches(revision) && sequence in 1L..2147483647L &&
            envelope in 1L..OBJECT_LIMIT.toLong() && transfer in 1L..TOTAL_LIMIT &&
            now() < available && available <= expires && catalogueOnly(r))
        val prefix = "mobile/offline-packs/${dto.parkId}/$locale/essential/$revision"
        // Server contract must describe exactly this scope and the original validated
        // client context. Even after checking it, never use it as a network target.
        require(dto.manifestUrl == "$prefix/manifest${client.query}" &&
            dto.chunksUrlPrefix == "$prefix/chunks/" && dto.chunksUrlQuery == client.query)
        return PilotPackReadiness.Available(dto.parkId, locale, revision, sequence, expires, available, envelope, transfer)
    }

    /** Fetches the real signed envelope and all four bounded objects sequentially.
     * Reuses contract verification and the existing import preparer. Caller supplies
     * independent trust and a fresh policy provider (including local high-water).
     * A later atomic installer must again revalidate before publishing local pointers.
     */
    suspend fun downloadAndPrepare(
        offer: PilotPackReadiness.Available,
        trust: PackTrustSnapshot,
        verifierFactory: (Map<String, ByteArray>) -> PackSignatureVerifier,
        policy: () -> PackValidationContext,
        preparer: LocalPackImportPreparer,
    ): CatalogResult<PreparedLocalPack> = when (val result =
        downloadVerified(offer, { trust }, verifierFactory, policy, preparer)) {
        is CatalogResult.Data -> CatalogResult.Data(result.value.prepared)
        is CatalogResult.HttpError -> result
        CatalogResult.NetworkError -> CatalogResult.NetworkError
        CatalogResult.InvalidResponse -> CatalogResult.InvalidResponse
        CatalogResult.Unconfigured -> CatalogResult.Unconfigured
        is CatalogResult.Restricted -> result
    }

    /** Preserve authenticated original bytes for durable storage and restart verification.
     * The trust provider is read again after network IO; no fixed fixture clock or trust.
     */
    suspend fun downloadVerified(
        offer: PilotPackReadiness.Available,
        trust: () -> PackTrustSnapshot,
        verifierFactory: (Map<String, ByteArray>) -> PackSignatureVerifier,
        policy: () -> PackValidationContext,
        preparer: LocalPackImportPreparer,
    ): CatalogResult<PilotPackDownload> {
        if (!client.isValid() || !safeId.matches(offer.parkId) || offer.locale !in locales ||
            !safeId.matches(offer.revisionId) || offer.revisionSequence !in 1L..2147483647L ||
            offer.envelopeBytes !in 1L..OBJECT_LIMIT.toLong() || offer.transferBytes !in 1L..TOTAL_LIMIT ||
            now() >= offer.availableUntil || offer.availableUntil > offer.expiresAt) return CatalogResult.InvalidResponse
        return try {
            val context = policy()
            require(matchesPolicy(context, offer))
            val path = "/mobile/offline-packs/${offer.parkId}/${offer.locale}/essential/${offer.revisionId}"
            val envelope = when (val result = readBytes("$path/manifest", offer.envelopeBytes, "application/json", null)) {
                is CatalogResult.Data -> result.value
                is CatalogResult.HttpError -> return result
                CatalogResult.NetworkError -> return CatalogResult.NetworkError
                CatalogResult.InvalidResponse -> return CatalogResult.InvalidResponse
                CatalogResult.Unconfigured -> return CatalogResult.Unconfigured
                is CatalogResult.Restricted -> return result
            }
            val manifest = PackContractReader.read(envelope, trust(), verifierFactory, policy().also {
                require(matchesPolicy(it, offer))
            })
            require(manifest.revisionId == offer.revisionId && manifest.revisionSequence == offer.revisionSequence &&
                Instant.parse(manifest.expiresAtUtc) == offer.expiresAt && manifest.totalTransferBytes == offer.transferBytes &&
                catalogueOnly(manifest.readiness) && manifest.chunks.size == 4 &&
                manifest.chunks.map { it.role }.toSet() == roles &&
                manifest.chunks.all {
                    it.id == it.role && it.path == it.role + ".json.gz" && it.format == "json-gzip" &&
                        it.contentType == "application/gzip" && it.transferBytes in 1L..OBJECT_LIMIT.toLong() &&
                        it.expandedBytes in 1L..(if (it.role == "catalog") 4096L else OBJECT_LIMIT.toLong())
                })
            val chunks = mutableMapOf<String, ByteArray>()
            for (chunk in manifest.chunks) {
                val result = readBytes("$path/chunks/${chunk.id}", chunk.transferBytes, chunk.contentType, chunk.etag)
                when (result) {
                    is CatalogResult.Data -> chunks[chunk.id] = result.value
                    is CatalogResult.HttpError -> return result
                    CatalogResult.NetworkError -> return CatalogResult.NetworkError
                    CatalogResult.InvalidResponse -> return CatalogResult.InvalidResponse
                    CatalogResult.Unconfigured -> return CatalogResult.Unconfigured
                    is CatalogResult.Restricted -> return result
                }
            }
            val current = policy()
            require(matchesPolicy(current, offer))
            val evidence = LocalPackEvidence(envelope, manifest.chunks.associate { it.role to chunks.getValue(it.id) })
            val prepared = evidence.prepare(trust(), verifierFactory, current, preparer)
            CatalogResult.Data(PilotPackDownload(evidence, prepared))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            CatalogResult.InvalidResponse
        }
    }

    private fun matchesPolicy(context: PackValidationContext, offer: PilotPackReadiness.Available): Boolean =
        context.clockTrusted && context.parkId == offer.parkId && context.locale == offer.locale &&
            context.tier == "essential" && context.platform == client.platform && context.appVersion == client.appVersion &&
            context.capabilities == setOf("catalog") && context.lastAcceptedSequence >= 0 &&
            context.lastAcceptedSequence < offer.revisionSequence && offer.revisionId !in context.revokedRevisionIds &&
            context.now < offer.expiresAt

    private suspend fun readBytes(path: String, size: Long, type: String, signedEtag: String?): CatalogResult<ByteArray> {
        val base = baseUrl ?: return CatalogResult.Unconfigured
        return try {
            httpClient.prepareGet(base + path) {
                header(HttpHeaders.Accept, type)
                header(HttpHeaders.AcceptEncoding, "identity")
                client.parameters.forEach { (key, value) -> parameter(key, value) }
            }.execute { response ->
                if (response.status.value != 200) return@execute CatalogResult.HttpError(response.status.value)
                val etag = response.headers[HttpHeaders.ETag] ?: return@execute CatalogResult.InvalidResponse
                val length = response.headers[HttpHeaders.ContentLength]?.toLongOrNull() ?: return@execute CatalogResult.InvalidResponse
                val mime = response.headers[HttpHeaders.ContentType]?.substringBefore(';')?.trim()
                if (mime != type || size !in 1L..OBJECT_LIMIT.toLong()) return@execute CatalogResult.InvalidResponse
                try {
                    PackResumePolicy.plan(size, signedEtag ?: etag, 0, response.status.value,
                        etag, length, response.headers[HttpHeaders.ContentRange], response.headers[HttpHeaders.ContentEncoding])
                } catch (_: IllegalArgumentException) {
                    return@execute CatalogResult.InvalidResponse
                }
                val bytes = response.bodyAsChannel().readRemaining(size + 1).readByteArray()
                if (bytes.size.toLong() != size || etag != "\"" + digest(bytes) + "\"") {
                    return@execute CatalogResult.InvalidResponse
                }
                CatalogResult.Data(bytes)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            CatalogResult.NetworkError
        }
    }

    private fun catalogueOnly(r: PackManifestV1Readiness) =
        r.catalog && !r.map && !r.plan && !r.hours && !r.pricing && !r.restrictions && !r.live && !r.routing

    private fun digest(bytes: ByteArray) = packSha256 { update -> update(bytes, bytes.size) }
        .joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
}
