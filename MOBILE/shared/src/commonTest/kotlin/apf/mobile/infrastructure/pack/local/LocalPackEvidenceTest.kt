package apf.mobile.infrastructure.pack.local

import apf.mobile.infrastructure.contract.pack.*
import apf.mobile.infrastructure.pack.download.PilotPackReadiness
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.*
import kotlin.time.Instant

class LocalPackEvidenceTest {
    private val context = syntheticContext()
    private val raw = linkedMapOf(
        "catalog" to """{"parkId":"fixture-park","isVisible":true,"name":"Parc fictif"}""".encodeToByteArray(),
        "zones" to "[]".encodeToByteArray(), "items" to "[]".encodeToByteArray(), "points" to "[]".encodeToByteArray()
    )
    private val template = Json.decodeFromString<PackManifestV1>(PackSyntheticFixture.payload)
    private val manifest = template.copy(chunks = raw.map { (role, bytes) ->
        val hash = packSha256 { update -> update(bytes, bytes.size) }.joinToString("") {
            (it.toInt() and 255).toString(16).padStart(2, '0')
        }
        template.chunks.single().copy(id = role, role = role, path = "$role.json.gz",
            transferBytes = bytes.size.toLong(), expandedBytes = bytes.size.toLong(),
            sha256 = hash, etag = "\"" + hash + "\"")
    }, totalTransferBytes = raw.values.sumOf { it.size.toLong() },
        totalExpandedBytes = raw.values.sumOf { it.size.toLong() }, requiredFreeBytes = raw.values.sumOf { it.size.toLong() } * 2)
    private val payload = Json.encodeToString(manifest).encodeToByteArray()
    private val end = Instant.parse("2027-01-01T00:00:00Z")
    private val key = PackTrustedKey(PackSyntheticFixture.keyId,
        PackContractReader.decodeBase64Url(PackSyntheticFixture.publicKeySpkiBase64Url, 200),
        Instant.parse("2026-12-01T00:00:00Z"), end)
    private val trust = PackTrustSnapshot(listOf(key), emptySet(), end)
    private val verifier: (Map<String, ByteArray>) -> PackSignatureVerifier = { keys ->
        // Ordering/immutability test double, not a native cryptography proof.
        PackSignatureVerifier { id, bytes, _ -> id in keys && bytes.contentEquals(payload) }
    }
    private val preparer = LocalPackImportPreparer { bytes, _ -> bytes }

    @Test fun evidenceCopiesInputsAndOutputsAndReauthenticatesOnEveryRead() {
        val envelope = syntheticEnvelope(payload)
        val evidence = LocalPackEvidence(envelope, raw)
        envelope.fill(0)
        raw.getValue("catalog").fill(0)
        evidence.copyEnvelope().fill(0)
        evidence.copyChunk("catalog").fill(0)
        val pack = evidence.prepare(trust, verifier, context, preparer)
        assertEquals("Parc fictif", pack.catalog.name)
        assertFailsWith<IllegalArgumentException> {
            evidence.prepare(PackTrustSnapshot(listOf(key), setOf(key.id), end), verifier, context, preparer)
        }
        assertFailsWith<IllegalArgumentException> {
            evidence.prepare(trust, verifier, context.copy(lastAcceptedSequence = 1), preparer)
        }
        assertFailsWith<IllegalArgumentException> {
            evidence.prepare(trust, verifier, context.copy(clockTrusted = false), preparer)
        }
        assertFailsWith<IllegalArgumentException> { LocalPackEvidence(ByteArray(0), raw) }
        assertFailsWith<IllegalArgumentException> { LocalPackEvidence(evidence.copyEnvelope(), raw - "items") }
    }

    @Test fun activationRequiresExactFreshOfferAndPersistentHighWater() {
        val evidence = LocalPackEvidence(syntheticEnvelope(payload), raw)
        val pack = evidence.prepare(trust, verifier, context, preparer)
        val offer = PilotPackReadiness.Available("fixture-park", "fr", "fixture-r1", 1, end,
            Instant.parse("2026-12-08T00:00:10Z"), evidence.envelopeBytes, evidence.transferBytes)
        assertTrue(LocalPackInstallPolicy.isCurrent(offer, pack, evidence, context, 0))
        for (invalid in listOf(offer.copy(revisionId = "other"), offer.copy(revisionSequence = 2),
            offer.copy(availableUntil = context.now), offer.copy(envelopeBytes = 1),
            offer.copy(transferBytes = 1), offer.copy(expiresAt = context.now), offer.copy(locale = "en"))) {
            assertFalse(LocalPackInstallPolicy.isCurrent(invalid, pack, evidence, context, 0))
        }
        assertFalse(LocalPackInstallPolicy.isCurrent(offer, pack, evidence, context.copy(lastAcceptedSequence = 1), 1))
        assertFalse(LocalPackInstallPolicy.isCurrent(offer, pack, evidence,
            context.copy(revokedRevisionIds = setOf("fixture-r1")), 0))
    }

    @Test fun exactReinstallAfterRemovalRequiresRetainedIdentity() {
        val evidence = LocalPackEvidence(syntheticEnvelope(payload), raw)
        val pack = evidence.prepare(trust, verifier, context, preparer)
        val offer = PilotPackReadiness.Available("fixture-park", "fr", "fixture-r1", 1, end,
            Instant.parse("2026-12-08T00:00:10Z"), evidence.envelopeBytes, evidence.transferBytes)
        val retained = LocalPackIdentity.from(pack)
        // Validation context bound is seq-1 for the exact reinstall.
        assertTrue(LocalPackInstallPolicy.isCurrent(offer, pack, evidence, context, 1, retained))
        // No retained identity, substituted identity and revoked all refuse.
        assertFalse(LocalPackInstallPolicy.isCurrent(offer, pack, evidence, context, 1))
        assertFalse(LocalPackInstallPolicy.isCurrent(offer, pack, evidence, context, 1,
            retained.copy(payloadSha256 = "b".repeat(64))))
        assertFalse(LocalPackInstallPolicy.isCurrent(offer, pack, evidence,
            context.copy(revokedRevisionIds = setOf("fixture-r1")), 1, retained))
        // Lower than high-water never reinstalls.
        assertFalse(LocalPackInstallPolicy.isCurrent(offer, pack, evidence, context, 2, retained))
    }
}
